package ar.utn.donatrack.frontend.notificaciones.services;

import ar.utn.donatrack.frontend.comun.seguridad.SesionUsuario;
import ar.utn.donatrack.frontend.comun.util.Mapas;
import ar.utn.donatrack.frontend.donaciones.services.DonacionesApi;
import jakarta.servlet.http.HttpSession;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** La navegación usa el último contador conocido; la consulta se hace aparte. */
@Service
public class ContadorNotificaciones {
    private static final String ATRIBUTO = ContadorNotificaciones.class.getName();
    private final NotificacionesApi notificaciones;
    private final DonacionesApi donaciones;

    public ContadorNotificaciones(NotificacionesApi notificaciones, DonacionesApi donaciones) {
        this.notificaciones = notificaciones;
        this.donaciones = donaciones;
    }

    public long cantidadGuardada(HttpSession sesion) {
        if (sesion == null || !(sesion.getAttribute(SesionUsuario.ATRIBUTO) instanceof SesionUsuario usuario)) return 0;
        return sesion.getAttribute(ATRIBUTO) instanceof Estado estado && estado.corresponde(usuario)
                ? estado.cantidad() : 0;
    }

    public long actualizar(HttpSession sesion, SesionUsuario usuario) {
        List<String> destinatarios = new ArrayList<>();
        destinatarios.add(usuario.getEmail());
        if (usuario.getDonanteId() != null) {
            Mapas.lista(donaciones.donante(usuario.getDonanteId()).get("contactos"))
                    .forEach(c -> destinatarios.add(Mapas.texto(c, "valor")));
        } else if (usuario.getEntidadId() != null) {
            Mapas.lista(donaciones.entidad(usuario.getEntidadId()).get("contactos"))
                    .forEach(c -> destinatarios.add(Mapas.texto(c, "valor")));
        } else if (!SesionUsuario.ADMINISTRADOR.equals(usuario.getRol())) {
            return 0;
        }
        long cantidad = notificaciones.cantidadSinLeer(destinatarios);
        sesion.setAttribute(ATRIBUTO, new Estado(usuario.getEmail(), usuario.getRol(),
                usuario.getDonanteId(), usuario.getEntidadId(), cantidad));
        return cantidad;
    }

    private record Estado(String email, String rol, UUID donanteId, UUID entidadId, long cantidad) implements Serializable {
        boolean corresponde(SesionUsuario usuario) {
            return java.util.Objects.equals(email, usuario.getEmail()) && java.util.Objects.equals(rol, usuario.getRol())
                    && java.util.Objects.equals(donanteId, usuario.getDonanteId())
                    && java.util.Objects.equals(entidadId, usuario.getEntidadId());
        }
    }
}
