package ar.utn.donatrack.frontend.logistica.controller;

import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import ar.utn.donatrack.frontend.comun.exceptions.SesionVencidaException;
import ar.utn.donatrack.frontend.comun.seguridad.SesionUsuario;
import ar.utn.donatrack.frontend.comun.util.Mapas;
import ar.utn.donatrack.frontend.donaciones.services.DonacionesApi;
import ar.utn.donatrack.frontend.logistica.grpc.ActualizacionRuta;
import ar.utn.donatrack.frontend.logistica.grpc.EstadoRuta;
import ar.utn.donatrack.frontend.logistica.services.LogisticaApi;
import ar.utn.donatrack.frontend.logistica.services.SeguimientoEnVivo;

import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Mapa de una ruta. No cambia estados.
 *
 * Entrega 6: pide sesión (SesionInterceptor). Logística deja ver la ruta a la
 * entidad solo si pasa por ella, y a la administración y al chofer siempre. A la
 * persona donante Logística no la puede controlar (no sabe quién donó): por eso
 * el mapa se abre desde el detalle de su donación (?donacion=), se le pregunta a
 * Donaciones con su token que esa donación sea suya (si no, 403) y se comprueba
 * que la ruta la lleve.
 *
 * Entrega 7: el mapa se actualiza EN VIVO. /en-vivo abre un flujo gRPC con Logística
 * (SeguirRuta) y le pasa cada cambio al navegador por Server-Sent Events, sin que el
 * mapa tenga que preguntar. /posicion queda como respaldo: si el navegador no soporta
 * SSE o el flujo no se puede abrir, el mapa vuelve a consultar cada 15 segundos.
 */
@Controller
public class SeguimientoController {

    private static final Logger log = LoggerFactory.getLogger(SeguimientoController.class);
    /** Más que los 55 minutos que Logística deja abierto un flujo: el que corta es Logística. */
    private static final long ESPERA_MAXIMA_MS = Duration.ofMinutes(60).toMillis();
    /**
     * Cada cuánto se manda un comentario vacío por cada mapa abierto. Si el navegador se fue
     * sin avisar, el envío falla y se cancela el flujo en Logística (sin esto quedaría abierto
     * hasta la próxima novedad de la ruta); además evita que un proxy corte la conexión ociosa.
     */
    private static final long LATIDO_SEGUNDOS = 25;

    private final LogisticaApi api;
    private final DonacionesApi donaciones;
    private final SeguimientoEnVivo enVivo;
    private final ScheduledExecutorService latidos = Executors.newSingleThreadScheduledExecutor(tarea -> {
        Thread hilo = new Thread(tarea, "latidos-del-mapa-en-vivo");
        hilo.setDaemon(true);
        return hilo;
    });

    public SeguimientoController(LogisticaApi api, DonacionesApi donaciones, SeguimientoEnVivo enVivo) {
        this.api = api;
        this.donaciones = donaciones;
        this.enVivo = enVivo;
    }

    @PreDestroy
    void cerrar() {
        latidos.shutdownNow();
    }

    @GetMapping("/tracking/ruta/{id}")
    public String ver(@PathVariable UUID id, @RequestParam(required = false) UUID donacion,
                      HttpSession sesion, Model model) {
        Map<String, Object> ruta = rutaVisible(id, donacion, sesion);
        model.addAttribute("ruta", ruta);
        model.addAttribute("camion", camionDe(ruta));
        model.addAttribute("donacion", donacion);
        return "logistica/mapa";
    }

    /** La consulta el mapa cada 15 segundos. 401: la sesión venció; 403: ya no la puede ver. */
    @GetMapping("/tracking/ruta/{id}/posicion")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> posicion(@PathVariable UUID id,
                                                        @RequestParam(required = false) UUID donacion,
                                                        HttpSession sesion) {
        Map<String, Object> ruta;
        Map<String, Object> camion;
        try {
            ruta = rutaVisible(id, donacion, sesion);
            camion = camionDe(ruta);
        } catch (SesionVencidaException e) {
            return ResponseEntity.status(401).body(Map.of("error", "Tu sesión venció."));
        } catch (ApiException e) {
            // Entrega 7: 429 = Logística limitó los pedidos; el mapa espera y vuelve a probar.
            int status = e.getStatus() == 403 || e.getStatus() == 429 ? e.getStatus() : 502;
            return ResponseEntity.status(status).body(Map.of("error", e.getMessage()));
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("estado", ruta.get("estado"));
        cuerpo.put("patente", camion == null ? null : camion.get("patente"));
        cuerpo.put("latitud", camion == null ? null : camion.get("latitud"));
        cuerpo.put("longitud", camion == null ? null : camion.get("longitud"));
        cuerpo.put("actualizada", camion == null ? null : hora(camion.get("ubicacionActualizadaEn")));
        return ResponseEntity.ok(cuerpo);
    }

    /**
     * Entrega 7 · el mapa en vivo, por Server-Sent Events:
     *
     *   posicion  cada cambio que empuja Logística: el mismo cuerpo que /posicion, más el
     *             avance de las entregas
     *   fin       la ruta terminó: el mapa deja de seguir
     *   falla     {status, error}: 401 sesión vencida (recargar), 403 sin permiso, otro
     *             (Logística caída, demasiados mapas abiertos) = volver a consultar cada 15 s
     *
     * Los permisos se controlan igual que en /posicion antes de abrir el flujo, y Logística
     * los vuelve a controlar con el JWT de la persona. Si Logística cierra el flujo sin que
     * la ruta haya terminado (a los 55 minutos, por el vencimiento del token), la conexión
     * se cierra sin "fin" y el navegador se reconecta solo, con un flujo nuevo.
     */
    @GetMapping(value = "/tracking/ruta/{id}/en-vivo", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> enVivo(@PathVariable UUID id, @RequestParam(required = false) UUID donacion,
                                             HttpSession sesion) {
        try {
            rutaVisible(id, donacion, sesion);
        } catch (SesionVencidaException e) {
            return ResponseEntity.status(401).build();
        } catch (ApiException e) {
            return ResponseEntity.status(e.getStatus() == 403 || e.getStatus() == 429 ? e.getStatus() : 502).build();
        }
        SesionUsuario usuario = (SesionUsuario) sesion.getAttribute(SesionUsuario.ATRIBUTO);
        String token = usuario == null ? null : usuario.getToken();

        SseEmitter emisor = new SseEmitter(ESPERA_MAXIMA_MS);
        AtomicBoolean rutaTerminada = new AtomicBoolean();
        AtomicBoolean cerrado = new AtomicBoolean();
        AtomicReference<SeguimientoEnVivo.Suscripcion> suscripcion = new AtomicReference<>();
        ScheduledFuture<?> latido = latidos.scheduleAtFixedRate(() -> latir(emisor),
                LATIDO_SEGUNDOS, LATIDO_SEGUNDOS, TimeUnit.SECONDS);
        // Se corre una sola vez, la dispare quien la dispare: deja de latir y corta el flujo gRPC.
        Runnable cerrar = () -> {
            if (cerrado.compareAndSet(false, true)) {
                latido.cancel(false);
                SeguimientoEnVivo.Suscripcion activa = suscripcion.get();
                if (activa != null) {
                    activa.cancelar();
                }
            }
        };
        // La persona cerró el mapa o se cortó la conexión. Se registran ANTES de abrir el flujo:
        // si se completa antes de que Spring inicialice el emisor, estos callbacks ya no corren
        // (por eso termino() y fallo() también llaman a cerrar).
        emisor.onCompletion(cerrar);
        emisor.onTimeout(cerrar);
        emisor.onError(error -> cerrar.run());

        suscripcion.set(enVivo.seguir(id, token, new SeguimientoEnVivo.Oyente() {
            @Override
            public void actualizacion(ActualizacionRuta actualizacion) {
                if (actualizacion.getEstado() == EstadoRuta.ESTADO_RUTA_FINALIZADA) {
                    rutaTerminada.set(true);
                }
                enviar(emisor, "posicion", cuerpoDe(actualizacion));
            }

            @Override
            public void termino() {
                if (rutaTerminada.get()) {
                    enviar(emisor, "fin", Map.of("estado", "FINALIZADA"));
                }
                emisor.complete();
                cerrar.run();
            }

            @Override
            public void fallo(SeguimientoEnVivo.Falla falla) {
                enviar(emisor, "falla", Map.of("status", falla.statusHttp(), "error", falla.mensaje()));
                emisor.complete();
                cerrar.run();
            }
        }));
        if (cerrado.get()) {
            // El flujo terminó mientras se abría: no queda nada que seguir.
            suscripcion.get().cancelar();
        }
        return ResponseEntity.ok()
                .header("Cache-Control", "no-cache")
                // Que un proxy (nginx, Codespaces) no junte los eventos antes de mandarlos.
                .header("X-Accel-Buffering", "no")
                .body(emisor);
    }

    private static void latir(SseEmitter emisor) {
        try {
            emisor.send(SseEmitter.event().comment("latido"));
        } catch (IOException e) {
            emisor.completeWithError(e);
        } catch (IllegalStateException e) {
            // Ya estaba cerrado: el latido se cancela en el onCompletion.
        }
    }

    private static void enviar(SseEmitter emisor, String evento, Object datos) {
        try {
            emisor.send(SseEmitter.event().name(evento).data(datos, MediaType.APPLICATION_JSON));
        } catch (IOException e) {
            // El navegador ya no está: completeWithError dispara onError y se cancela el flujo.
            emisor.completeWithError(e);
        } catch (IllegalStateException e) {
            log.debug("El seguimiento en vivo ya estaba cerrado: {}", e.getMessage());
        }
    }

    /** Mismo formato que /posicion, para que el mapa use una sola función de dibujo. */
    static Map<String, Object> cuerpoDe(ActualizacionRuta actualizacion) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("tipo", actualizacion.getTipo().name().replace("TIPO_", ""));
        cuerpo.put("estado", actualizacion.getEstado().name().replace("ESTADO_RUTA_", ""));
        cuerpo.put("patente", actualizacion.getPatente().isBlank() ? null : actualizacion.getPatente());
        boolean conPosicion = actualizacion.hasPosicion();
        cuerpo.put("latitud", conPosicion ? actualizacion.getPosicion().getLatitud() : null);
        cuerpo.put("longitud", conPosicion ? actualizacion.getPosicion().getLongitud() : null);
        cuerpo.put("actualizada", conPosicion ? hora(actualizacion.getPosicion().getActualizadaEn()) : null);
        cuerpo.put("entregasTotal", actualizacion.getEntregasTotal());
        cuerpo.put("entregasEntregadas", actualizacion.getEntregasEntregadas());
        cuerpo.put("entregasNoRecibidas", actualizacion.getEntregasNoRecibidas());
        return cuerpo;
    }

    private Map<String, Object> rutaVisible(UUID id, UUID donacion, HttpSession sesion) {
        SesionUsuario usuario = (SesionUsuario) sesion.getAttribute(SesionUsuario.ATRIBUTO);
        if (usuario == null || !usuario.esDonante()) {
            return api.ruta(id);
        }
        if (donacion == null) {
            throw new ApiException("Abrí el mapa desde el detalle de tu donación.", 403);
        }
        donaciones.donacion(donacion);
        Map<String, Object> ruta = api.ruta(id);
        if (!llevaLaDonacion(ruta, donacion)) {
            throw new ApiException("Esta ruta no lleva tu donación.", 403);
        }
        return ruta;
    }

    static boolean llevaLaDonacion(Map<String, Object> ruta, UUID donacion) {
        return Mapas.lista(ruta.get("paradas")).stream()
                .flatMap(parada -> Mapas.lista(parada.get("entregas")).stream())
                .anyMatch(entrega -> donacion.toString().equals(Mapas.texto(entrega, "idDonacion")));
    }

    private Map<String, Object> camionDe(Map<String, Object> ruta) {
        Object camionId = ruta.get("camionId");
        if (camionId == null) {
            return null;
        }
        return api.camion(UUID.fromString(String.valueOf(camionId)));
    }

    private static String hora(Object valor) {
        if (valor == null) {
            return null;
        }
        String texto = String.valueOf(valor);
        if (texto.length() >= 16) {
            return texto.substring(0, 16).replace('T', ' ');
        }
        return texto;
    }
}
