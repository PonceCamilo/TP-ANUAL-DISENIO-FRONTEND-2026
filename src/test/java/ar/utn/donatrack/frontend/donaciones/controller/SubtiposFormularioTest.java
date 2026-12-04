package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.donaciones.services.Categorias;
import ar.utn.donatrack.frontend.donaciones.services.Subtipos;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class SubtiposFormularioTest {
    private final Subtipos subtipos = new Subtipos();

    @Test
    void lasOpcionesPertenecenAlTipoYSiemprePermitenOtro() {
        var categorias = new Categorias();
        for (var tipo : categorias.tipos()) {
            assertThat(subtipos.para(tipo.valor())).last().isEqualTo("Otro");
            for (String subtipo : subtipos.para(tipo.valor())) {
                if (!"Otro".equals(subtipo)) {
                    assertThat(categorias.de(subtipo).codigo()).as(tipo.valor() + " / " + subtipo)
                            .isEqualTo(categorias.de(tipo.valor()).codigo());
                }
            }
        }
        assertThat(subtipos.para(null)).isEmpty();
        assertThat(subtipos.para("Otro")).containsExactly("Otro");
    }

    @Test
    void rechazaSubtiposDeOtroTipoYExigeTextoParaOtro() {
        assertThatThrownBy(() -> subtipos.resolver("Alimentos", "Camperas", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> subtipos.resolver("Alimentos", "", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> subtipos.resolver("Alimentos", "Otro", " ")).isInstanceOf(IllegalArgumentException.class);
        assertThat(subtipos.resolver("Alimentos", "Otro", " Fideos secos ")).isEqualTo("Fideos secos");
        assertThat(subtipos.resolver("Otro", "Otro", " Martillos ")).isEqualTo("Martillos");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> unico(Map<String, Object> cuerpo) {
        return ((List<Map<String, Object>>) cuerpo.get("bienes")).getFirst();
    }

    @Test
    void donarYNecesitarArrozEnviaLaMismaSubcategoriaConSusCamposPropios() {
        String fecha = LocalDate.now().plusYears(1).toString();
        var donacion = unico(FormularioDonacion.cuerpo(UUID.randomUUID(), "Colecta", "Alimentos", null,
                null, BigDecimal.TEN, "kg", null, fecha, null, "Arroz", null));
        var necesidad = FormularioNecesidad.cuerpo("Arroz para el comedor", null, "Alimentos", null,
                "100", "RECURRENTE", "MENSUAL", "kg", "Arroz", null);
        assertThat(donacion).containsEntry("subcategoria", "Arroz").containsEntry("fechaVencimiento", fecha)
                .doesNotContainKeys("periodo", "esNuevo");
        assertThat(necesidad).containsEntry("subcategoria", "Arroz").containsEntry("periodo", "MENSUAL")
                .doesNotContainKeys("fechaVencimiento", "esNuevo", "foto");
    }

    @Test
    void unSubtipoPersonalizadoConservaLaUnidadYLosDatosDelTipoGeneral() {
        String fecha = LocalDate.now().plusYears(1).toString();
        var alimento = unico(FormularioDonacion.cuerpo(UUID.randomUUID(), "Colecta", "Alimentos", null,
                null, BigDecimal.ONE, "kg", null, fecha, null, "Otro", "Quinoa orgánica"));
        assertThat(alimento).containsEntry("subcategoria", "Quinoa orgánica").containsEntry("fechaVencimiento", fecha)
                .doesNotContainKey("esNuevo");
        var higiene = unico(FormularioDonacion.cuerpo(UUID.randomUUID(), "Colecta", "Higiene personal", null,
                null, BigDecimal.ONE, "unidades", null, null, null, "Otro", "Cepillos dentales"));
        assertThat(higiene).containsEntry("subcategoria", "Cepillos dentales").doesNotContainKeys("fechaVencimiento", "esNuevo");
    }

    @Test
    void cadaBienMantieneSuSubtipoYElServidorValidaLaSeleccion() {
        var carga = CargaDeDonacion.vacia();
        carga.setDescripcion("Abrigo");
        var bien = carga.getBienes().getFirst();
        bien.setSubcategoria("Abrigo"); bien.setSubtipo("Camperas");
        bien.setCantidad("2"); bien.setUnidad("unidades"); bien.setEsNuevo("false");
        assertThat(FormularioDonacion.validar(carga)).isNull();
        assertThat(unico(FormularioDonacion.cuerpo(UUID.randomUUID(), carga)))
                .containsEntry("subcategoria", "Camperas").containsEntry("esNuevo", false);
        bien.setSubtipo("Arroz");
        assertThat(FormularioDonacion.validar(carga)).contains("no corresponde");
    }

    @Test
    void alCorregirSeRecuperanTipoYSubtipoGuardados() {
        var correccion = CorreccionDeDonacion.de(Map.of("subcategoria", "arroz", "bienes", List.of(
                Map.of("descripcion", "Arroz", "cantidad", 5, "unidad", "kg", "fechaVencimiento", "2028-01-01"))), new Categorias());
        correccion.setMotivo("Corregir cantidad");
        assertThat(correccion.getSubcategoria()).isEqualTo("Alimentos");
        assertThat(correccion.getSubtipo()).isEqualTo("Arroz");
        assertThat(unico(FormularioDonacion.cuerpo(correccion))).containsEntry("subcategoria", "Arroz");
    }
}
