package ar.utn.donatrack.frontend.comun.controller;

import ar.utn.donatrack.frontend.comun.config.FrontendProperties;
import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import ar.utn.donatrack.frontend.comun.seguridad.SesionUsuario;
import ar.utn.donatrack.frontend.donaciones.services.DonacionesApi;
import ar.utn.donatrack.frontend.notificaciones.controller.ContadorNotificacionesController;
import ar.utn.donatrack.frontend.notificaciones.services.ContadorNotificaciones;
import ar.utn.donatrack.frontend.notificaciones.services.NotificacionesApi;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;

import static org.assertj.core.api.Assertions.assertThat;

class NavegacionRapidaTest {
    private static final FrontendProperties PROPS = new FrontendProperties(
            new FrontendProperties.Servicios("http://donaciones", null, "http://notificaciones", null, null));

    private static class Avisos extends NotificacionesApi {
        int consultas;
        long cantidad = 3;
        boolean falla;
        List<String> destinatarios;
        Avisos() { super(null, PROPS, ""); }
        @Override public long cantidadSinLeer(List<String> destinatarios) {
            consultas++;
            this.destinatarios = destinatarios;
            if (falla) throw new ApiException("Servicio no disponible", 503);
            return cantidad;
        }
    }

    private static class Perfiles extends DonacionesApi {
        int consultas;
        Perfiles() { super(null, PROPS); }
        @Override public Map<String, Object> donante(UUID id) {
            consultas++;
            return Map.of("contactos", List.of(Map.of("valor", "+541123456789")));
        }
    }

    private final Avisos avisos = new Avisos();
    private final Perfiles perfiles = new Perfiles();
    private final ContadorNotificaciones contador = new ContadorNotificaciones(avisos, perfiles);
    private final MockHttpSession sesion = new MockHttpSession();

    private SesionUsuario ingresar(String rol) {
        var usuario = new SesionUsuario("persona@example.com", "Persona", rol, "jwt", Instant.now().plusSeconds(600));
        sesion.setAttribute(SesionUsuario.ATRIBUTO, usuario);
        return usuario;
    }

    @Test
    void cargarUnaPantallaNuncaConsultaServiciosPorLaCampanita() {
        var usuario = ingresar(SesionUsuario.DONANTE);
        usuario.setDonanteId(UUID.randomUUID());
        assertThat(new AvisosAdvice(contador).noLeidas(sesion)).isZero();
        assertThat(avisos.consultas).isZero();
        assertThat(perfiles.consultas).isZero();
        contador.actualizar(sesion, usuario);
        assertThat(new AvisosAdvice(contador).noLeidas(sesion)).isEqualTo(3);
        assertThat(avisos.consultas).isEqualTo(1);
        assertThat(perfiles.consultas).isEqualTo(1);
        assertThat(avisos.destinatarios).containsExactly("persona@example.com", "+541123456789");
    }

    @Test
    void elEndpointSoloConsultaElContadorDelUsuarioActual() {
        ingresar(SesionUsuario.ADMINISTRADOR);
        var request = new MockHttpServletRequest();
        request.setSession(sesion);
        var respuesta = new ContadorNotificacionesController(contador).cantidad(request);
        assertThat(respuesta.getStatusCode().value()).isEqualTo(200);
        assertThat(respuesta.getBody()).isEqualTo(Map.of("cantidad", 3L));
        assertThat(respuesta.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(perfiles.consultas).isZero();
        assertThat(avisos.destinatarios).containsExactly("persona@example.com");
    }

    @Test
    void sinSesionOVencidaNoSeConsultanServicios() {
        var controller = new ContadorNotificacionesController(contador);
        var request = new MockHttpServletRequest();
        assertThat(controller.cantidad(request).getStatusCode().value()).isEqualTo(401);
        assertThat(request.getSession(false)).isNull();
        request.setSession(sesion);
        sesion.setAttribute(SesionUsuario.ATRIBUTO, new SesionUsuario("a@b.com", "A", SesionUsuario.ADMINISTRADOR,
                "jwt", Instant.now().minusSeconds(1)));
        assertThat(controller.cantidad(request).getStatusCode().value()).isEqualTo(401);
        assertThat(avisos.consultas).isZero();
    }

    @Test
    void unaFallaConservaElContadorAnteriorYNoAfectaLasVistas() {
        var usuario = ingresar(SesionUsuario.ADMINISTRADOR);
        contador.actualizar(sesion, usuario);
        avisos.falla = true;
        var request = new MockHttpServletRequest();
        request.setSession(sesion);
        assertThat(new ContadorNotificacionesController(contador).cantidad(request).getStatusCode().value()).isEqualTo(503);
        assertThat(new AvisosAdvice(contador).noLeidas(sesion)).isEqualTo(3);
        assertThat(avisos.consultas).isEqualTo(2);
    }

    @Test
    void elContadorNoSeComparteEntreUsuariosOSusPerfiles() {
        var usuario = ingresar(SesionUsuario.ADMINISTRADOR);
        contador.actualizar(sesion, usuario);
        sesion.setAttribute(SesionUsuario.ATRIBUTO, new SesionUsuario("otra@example.com", "Otra", SesionUsuario.ADMINISTRADOR,
                "jwt", Instant.now().plusSeconds(600)));
        assertThat(contador.cantidadGuardada(sesion)).isZero();
        sesion.setAttribute(SesionUsuario.ATRIBUTO, usuario);
        usuario.setEntidadId(UUID.randomUUID());
        assertThat(contador.cantidadGuardada(sesion)).isZero();
    }
}
