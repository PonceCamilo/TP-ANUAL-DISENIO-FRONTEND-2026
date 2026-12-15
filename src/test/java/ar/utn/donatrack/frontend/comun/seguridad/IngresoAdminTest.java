package ar.utn.donatrack.frontend.comun.seguridad;

import ar.utn.donatrack.frontend.autenticacion.controller.AutenticacionController;
import ar.utn.donatrack.frontend.autenticacion.services.AuthClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.time.Instant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class IngresoAdminTest {
    @Test
    void vuelveAlAreaGuardadaDespuesDelLoginYLaRedirigeAlPanel() throws Exception {
        var auth = mock(AuthClient.class);
        var controller = new AutenticacionController(auth, mock(ObjectProvider.class));
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        var interceptor = new SesionInterceptor(auth);
        var request = new org.springframework.mock.web.MockHttpServletRequest("GET", "/admin");
        var response = new org.springframework.mock.web.MockHttpServletResponse();
        assertThat(interceptor.preHandle(request, response, controller)).isFalse();
        assertThat(response.getRedirectedUrl()).isEqualTo("/admin/ingreso?sesion=expirada");
        var session = (MockHttpSession) request.getSession();
        // /admin es la puerta del área, no una página: no queda como destino del ingreso.
        assertThat(session.getAttribute(VolverA.ATRIBUTO)).isNull();
        var admin = new SesionUsuario("admin@example.test", "Admin", "ADMINISTRADOR", "token", Instant.now().plusSeconds(600));
        when(auth.ingresar("admin@example.test", "clave", "ADMINISTRADOR")).thenReturn(admin);
        mvc.perform(post("/admin/ingreso").session(session).param("email", "admin@example.test").param("password", "clave"))
                .andExpect(redirectedUrl("/admin/panel"));
        assertThat(session.getAttribute(SesionUsuario.ATRIBUTO)).isSameAs(admin);
        for (String ruta : new String[]{"/admin", "/admin/"}) {
            mvc.perform(get(ruta).session(session)).andExpect(redirectedUrl("/admin/panel"));
        }
        mvc.perform(get("/admin/ingreso").session(session)).andExpect(redirectedUrl("/admin/panel"));
        for (String ruta : new String[]{"/transporte", "/transporte/", "/chofer", "/chofer/"}) {
            mvc.perform(get(ruta)).andExpect(redirectedUrl("/chofer/panel"));
        }
        mvc.perform(get("/donante")).andExpect(redirectedUrl("/donante/panel"));
        mvc.perform(get("/entidad")).andExpect(redirectedUrl("/entidad/panel"));
        verify(auth, times(1)).ingresar("admin@example.test", "clave", "ADMINISTRADOR");
    }
}
