package ar.utn.donatrack.frontend.logistica.controller;

import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import ar.utn.donatrack.frontend.comun.seguridad.SesionUsuario;
import ar.utn.donatrack.frontend.comun.util.Etiquetas;
import ar.utn.donatrack.frontend.comun.util.Mapas;
import ar.utn.donatrack.frontend.donaciones.services.DonacionesApi;
import ar.utn.donatrack.frontend.logistica.services.LogisticaExternaApi;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * Mapa de un envío externo. No consulta servicio-logistica ni el canal en vivo
 * de los camiones: el punto vive en el proveedor y el mapa lo vuelve a pedir.
 */
@Controller
public class SeguimientoExternoController {

    private final DonacionesApi donaciones;
    private final LogisticaExternaApi externa;

    public SeguimientoExternoController(DonacionesApi donaciones, LogisticaExternaApi externa) {
        this.donaciones = donaciones;
        this.externa = externa;
    }

    @GetMapping("/tracking/envio/{trackingId}")
    public String ver(@PathVariable String trackingId, @RequestParam UUID donacion, HttpSession sesion, Model model) {
        Map<String, Object> envio = visible(trackingId, donacion, sesion);
        String estado = estadoDeMapa(Mapas.texto(envio, "estado"));
        Map<String, Object> ruta = new LinkedHashMap<>();
        ruta.put("id", trackingId);
        ruta.put("estado", estado);
        model.addAttribute("externo", true);
        model.addAttribute("ruta", ruta);
        model.addAttribute("camion", camion(envio));
        model.addAttribute("donacion", donacion);
        return "logistica/mapa";
    }

    @GetMapping("/tracking/envio/{trackingId}/posicion")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> posicion(@PathVariable String trackingId,
                                                        @RequestParam UUID donacion, HttpSession sesion) {
        Map<String, Object> envio = visible(trackingId, donacion, sesion);
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("estado", estadoDeMapa(Mapas.texto(envio, "estado")));
        cuerpo.put("latitud", envio.get("latitud"));
        cuerpo.put("longitud", envio.get("longitud"));
        cuerpo.put("patente", envio.get("vehiculo"));
        cuerpo.put("actualizada", Etiquetas.fechaHora(envio.get("ubicacionActualizadaEn")));
        return ResponseEntity.ok(cuerpo);
    }

    private Map<String, Object> visible(String trackingId, UUID donacion, HttpSession sesion) {
        SesionUsuario usuario = (SesionUsuario) sesion.getAttribute(SesionUsuario.ATRIBUTO);
        if (usuario == null) {
            throw new ApiException("Tenés que ingresar para ver este envío.", 401);
        }
        Map<String, Object> datos = donaciones.donacion(donacion);
        if (!trackingId.equals(Mapas.texto(datos, "idSeguimientoLogistica"))) {
            throw new ApiException("Ese seguimiento no es de esta donación.", 403);
        }
        boolean permitida = switch (usuario.getRol()) {
            case SesionUsuario.DONANTE -> usuario.getDonanteId() != null
                    && usuario.getDonanteId().toString().equals(Mapas.texto(datos, "idDonante"));
            case SesionUsuario.ENTIDAD_BENEFICIARIA -> usuario.getEntidadId() != null
                    && usuario.getEntidadId().toString().equals(Mapas.texto(datos, "idEntidadBeneficiaria"));
            case SesionUsuario.ADMINISTRADOR, SesionUsuario.CHOFER -> true;
            default -> false;
        };
        if (!permitida) {
            throw new ApiException("No podés ver este envío.", 403);
        }
        return externa.consultar(trackingId);
    }

    /** El mapa ya entiende estos tres estados de una ruta de la flota. */
    private static String estadoDeMapa(String estado) {
        return switch (estado) {
            case "EN_CAMINO" -> "INICIADA";
            case "ENTREGADO" -> "FINALIZADA";
            default -> "PLANIFICADA";
        };
    }

    private static Map<String, Object> camion(Map<String, Object> envio) {
        if (envio.get("latitud") == null || envio.get("longitud") == null) {
            return null;
        }
        Map<String, Object> camion = new LinkedHashMap<>();
        camion.put("latitud", envio.get("latitud"));
        camion.put("longitud", envio.get("longitud"));
        camion.put("patente", envio.get("vehiculo"));
        camion.put("ubicacionActualizadaEn", envio.get("ubicacionActualizadaEn"));
        return camion;
    }
}
