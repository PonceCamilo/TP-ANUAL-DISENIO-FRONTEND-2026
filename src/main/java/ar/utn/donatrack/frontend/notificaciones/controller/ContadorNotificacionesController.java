package ar.utn.donatrack.frontend.notificaciones.controller;

import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import ar.utn.donatrack.frontend.comun.exceptions.SesionVencidaException;
import ar.utn.donatrack.frontend.comun.seguridad.SesionUsuario;
import ar.utn.donatrack.frontend.notificaciones.services.ContadorNotificaciones;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Solo devuelve el contador: nunca vuelve a cargar los datos de la pantalla. */
@RestController
public class ContadorNotificacionesController {
    private final ContadorNotificaciones contador;

    public ContadorNotificacionesController(ContadorNotificaciones contador) {
        this.contador = contador;
    }

    @GetMapping("/notificaciones/no-leidas")
    public ResponseEntity<Map<String, Long>> cantidad(HttpServletRequest request) {
        HttpSession sesion = request.getSession(false);
        if (sesion == null || !(sesion.getAttribute(SesionUsuario.ATRIBUTO) instanceof SesionUsuario usuario)
                || usuario.vencida()) {
            return ResponseEntity.status(401).cacheControl(CacheControl.noStore()).build();
        }
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(Map.of("cantidad", contador.actualizar(sesion, usuario)));
        } catch (SesionVencidaException e) {
            return ResponseEntity.status(401).cacheControl(CacheControl.noStore()).build();
        } catch (ApiException e) {
            return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).build();
        }
    }
}
