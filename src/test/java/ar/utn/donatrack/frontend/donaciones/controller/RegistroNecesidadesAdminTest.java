package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import ar.utn.donatrack.frontend.donaciones.services.DonacionesApi;
import ar.utn.donatrack.frontend.comun.config.FrontendProperties;
import java.util.ArrayList;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import static org.assertj.core.api.Assertions.assertThat;

class RegistroNecesidadesAdminTest {
    private static class ApiRegistro extends DonacionesApi {
        Map<String, Object> entidad;
        Map<String, Object> cuerpoEnviado;
        ApiException falla;
        final List<String> acciones = new ArrayList<>();
        ApiRegistro() {
            super(null, new FrontendProperties(new FrontendProperties.Servicios("http://donaciones", null, null, null, null)));
        }
        @Override
        public Map<String, Object> entidad(UUID id) { return entidad; }
        UUID entidadEnviada;
        UUID campaniaEnviada;
        @Override
        public void crearNecesidad(UUID entidad, UUID campania, Map<String, Object> cuerpo) {
            if (falla != null) throw falla;
            cuerpoEnviado = cuerpo;
            acciones.add("crearNecesidad");
            entidadEnviada = entidad;
            campaniaEnviada = campania;
        }
        @Override
        public void crearCampania(UUID entidad, Map<String, Object> cuerpo) {
            entidadEnviada = entidad;
            cuerpoEnviado = cuerpo;
            acciones.add("crearCampania");
        }
    }
    private final ApiRegistro api = new ApiRegistro();
    private final AdminEntidadesController controller = new AdminEntidadesController(api);
    private final UUID entidad = UUID.randomUUID();
    private final UUID campania = UUID.randomUUID();
    private final RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

    @Test
    void registraParaLaEntidadYCampaniaElegidasConLasMismasUnidades() {
        String destino = controller.crearNecesidad(entidad, campania, " Arroz ", " Para el comedor ",
                "Alimentos", null, "12,5", "RECURRENTE", "SEMANAL", "kg", null, null, flash);
        assertThat(api.entidadEnviada).isEqualTo(entidad);
        assertThat(api.campaniaEnviada).isEqualTo(campania);
        assertThat(api.cuerpoEnviado).isEqualTo(Map.of("nombre", "Arroz", "descripcion", "Para el comedor",
                "subcategoria", "Alimentos", "cantidadObjetivo", new BigDecimal("12.5"), "tipo", "RECURRENTE",
                "periodo", "SEMANAL", "unidad", "kg"));
        assertThat(destino).isEqualTo("redirect:/admin/entidades/" + entidad);
    }

    @Test
    void cantidadInvalidaNoSeEnviaYVuelveAlFormulario() {
        String destino = controller.crearNecesidad(entidad, campania, "Frazadas", null,
                "Abrigo", null, "2,5", "EXTRAORDINARIA", null, "unidades", null, null, flash);
        assertThat(api.acciones).isEmpty();
        assertThat(destino).endsWith("/campanias/" + campania + "/necesidades/nueva");
        assertThat(flash.getFlashAttributes().get("toastTipo")).isEqualTo("error");
    }

    @Test
    void errorDelServicioSeMuestraSinInformarExito() {
        api.falla = new ApiException("No se pudo guardar", 400);
        String destino = controller.crearNecesidad(entidad, campania, "Arroz", null,
                "Alimentos", null, "3", "EXTRAORDINARIA", null, "kg", null, null, flash);
        assertThat(destino).endsWith("/necesidades/nueva");
        assertThat(flash.getFlashAttributes().get("toast")).isEqualTo("No se pudo guardar");
    }

    @Test
    void creaCampaniaYVuelveALaEntidad() {
        assertThat(controller.crearCampania(entidad, " Invierno ", "2026-12-05", "2027-03-01", flash))
                .isEqualTo("redirect:/admin/entidades/" + entidad);
        assertThat(api.entidadEnviada).isEqualTo(entidad);
        assertThat(api.cuerpoEnviado).isEqualTo(Map.of("descripcionGeneral", "Invierno", "fechaInicio", "2026-12-05",
                "fechaFin", "2027-03-01"));
    }

    @Test
    void formularioIdentificaLaCampaniaYEntidad() {
        api.entidad = Map.of("id", entidad, "razonSocial", "Comedor", "campanias",
                List.of(Map.of("idCampania", campania, "descripcionGeneral", "Invierno")));
        var model = new ExtendedModelMap();
        assertThat(controller.nuevaNecesidad(entidad, campania, model, flash))
                .isEqualTo("donaciones/admin/necesidad-nueva");
        assertThat(model).containsEntry("campaniaId", campania).containsKey("entidad");
    }
}
