package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.comun.config.FrontendProperties;
import ar.utn.donatrack.frontend.donaciones.services.DonacionesApi;
import ar.utn.donatrack.frontend.donaciones.services.Pagina;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import static org.assertj.core.api.Assertions.assertThat;

class SeleccionDonanteAdminTest {
    private static class Api extends DonacionesApi {
        UUID consultado;
        int paginaPedida;
        String emailBuscado;
        Map<String, Object> cuerpo;
        Map<String, Object> persona = Map.of("nombre", "Ana", "apellido", "Pérez");
        Api() { super(null, new FrontendProperties(new FrontendProperties.Servicios("http://donaciones", null, null, null, null))); }
        @Override public Pagina paginaDeDonantes(String estado, String email, int pagina) {
            paginaPedida = pagina;
            emailBuscado = email;
            return new Pagina(List.of(Map.of("id", UUID.randomUUID().toString(), "nombre", "Ana", "apellido", "Pérez", "email", "ana@example.test", "estado", "ACTIVO")), pagina, 1000, 20000);
        }
        @Override public Map<String, Object> donante(UUID id) { consultado = id; return persona; }
        @Override public UUID buscarDonante(String email) { throw new AssertionError("No se debe buscar por email"); }
        @Override public void crearDonacion(Map<String, Object> cuerpo) { this.cuerpo = cuerpo; }
    }

    @Test
    void elFormularioSoloCargaUnaPaginaYPresentaSoloEmails() {
        var api = new Api();
        var model = new ExtendedModelMap();
        assertThat(new AdminDonacionesController(api).nueva(model)).isEqualTo("donaciones/admin/donacion-nueva");
        assertThat(api.paginaPedida).isEqualTo(1);
        assertThat(model.get("donantes").toString()).contains("ana@example.test").doesNotContain("Ana Pérez", "nombreVisible", "numeroDocumento");
        assertThat(new AdminDonacionesController(api).donantesParaSeleccionar(2, null)).containsEntry("pagina", 2);
        assertThat(api.paginaPedida).isEqualTo(2);
    }

    @Test
    void buscaPorEmailCompletoSinRecorrerElPadron() {
        var api = new Api();
        var respuesta = new AdminDonacionesController(api).donantesParaSeleccionar(1, "  ana+donaciones@example.test  ");
        assertThat(api.emailBuscado).isEqualTo("ana+donaciones@example.test");
        assertThat(api.paginaPedida).isEqualTo(1);
        assertThat(respuesta.get("contenido").toString()).doesNotContain("apellido", "nombreVisible", "numeroDocumento");
    }

    @Test
    void registraDirectamenteParaElIdSeleccionadoSinPedirEmail() {
        var api = new Api();
        UUID id = UUID.randomUUID();
        var flash = new RedirectAttributesModelMap();
        String destino = new AdminDonacionesController(api).registrar(id, "Arroz", "Alimentos", null, null,
                "10", "kg", null, LocalDate.now().plusYears(1).toString(), null, "Arroz", null, flash);
        assertThat(destino).isEqualTo("redirect:/admin/donaciones");
        assertThat(api.consultado).isEqualTo(id);
        assertThat(api.cuerpo).containsEntry("idDonante", id);
    }

    @Test
    void siLaPersonaSeleccionadaYaNoExisteNoSeRegistraLaDonacion() {
        var api = new Api();
        api.persona = Map.of();
        var flash = new RedirectAttributesModelMap();
        String destino = new AdminDonacionesController(api).registrar(UUID.randomUUID(), "Camperas", "Abrigo", null,
                null, "2", "unidades", "false", null, null, "Camperas", null, flash);
        assertThat(destino).isEqualTo("redirect:/admin/donaciones/nueva");
        assertThat(api.cuerpo).isNull();
        assertThat(flash.getFlashAttributes().get("toast")).asString().contains("ya no está disponible");
    }
}
