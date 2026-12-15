package ar.utn.donatrack.frontend.notificaciones.controller;

import ar.utn.donatrack.frontend.comun.seguridad.SesionUsuario;
import ar.utn.donatrack.frontend.comun.util.Mapas;
import ar.utn.donatrack.frontend.donaciones.services.DonacionesApi;
import ar.utn.donatrack.frontend.notificaciones.grpc.SuscripcionNotificacionesClient;

import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Entrega 7 · el navegador se suscribe acá (Server-Sent Events) en vez de
 * hacer polling. Este controller es el puente entre el navegador (que no
 * puede hablar gRPC directo) y el Suscribir de servicio-notificaciones: abre
 * el stream gRPC con el JWT de la sesión y reenvía cada actualización como un
 * evento SSE. El navegador reconecta solo si la conexión se corta (es el
 * comportamiento nativo de EventSource).
 */
@Controller
public class NotificacionesEventosController {

    private final SuscripcionNotificacionesClient grpc;
    private final DonacionesApi donaciones;

    public NotificacionesEventosController(SuscripcionNotificacionesClient grpc, DonacionesApi donaciones) {
        this.grpc = grpc;
        this.donaciones = donaciones;
    }

    @GetMapping(value = "/notificaciones/eventos", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter eventos(HttpSession sesion) {
        SseEmitter emitter = new SseEmitter(0L); // sin timeout: el servidor igual corta a los ~55 min y el navegador reconecta.

        SesionUsuario u = sesion.getAttribute(SesionUsuario.ATRIBUTO) instanceof SesionUsuario su ? su : null;
        if (u == null) {
            emitter.complete();
            return emitter;
        }

        List<String> destinatarios = new ArrayList<>();
        destinatarios.add(u.getEmail());
        try {
            if (u.getDonanteId() != null) {
                Mapas.lista(donaciones.donante(u.getDonanteId()).get("contactos"))
                        .forEach(c -> destinatarios.add(Mapas.texto(c, "valor")));
            } else if (u.getEntidadId() != null) {
                Mapas.lista(donaciones.entidad(u.getEntidadId()).get("contactos"))
                        .forEach(c -> destinatarios.add(Mapas.texto(c, "valor")));
            }
        } catch (RuntimeException e) {
            // Si Donaciones no responde, igual nos suscribimos con el email: mejor
            // notificaciones de menos que dejar a la persona sin tiempo real.
        }

        SuscripcionNotificacionesClient.Suscripcion suscripcion = grpc.suscribir(u.getToken(), destinatarios,
                actualizacion -> {
                    try {
                        emitter.send(SseEmitter.event().name("actualizacion").data(actualizacion));
                    } catch (IOException | IllegalStateException ignorado) {
                        // El navegador ya se fue: el propio emitter se encarga de limpiar.
                    }
                },
                emitter::completeWithError,
                emitter::complete);

        emitter.onCompletion(suscripcion::cancelar);
        emitter.onTimeout(suscripcion::cancelar);
        emitter.onError(e -> suscripcion.cancelar());
        return emitter;
    }
}
