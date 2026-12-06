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
                Map.of("descripcion", "Arroz", "cantidad", 5, "unidad", "kg", "fechaVencimiento", "2028-01-01"))), new Categorias(),
                new Subtipos());
        correccion.setMotivo("Corregir cantidad");
        assertThat(correccion.getSubcategoria()).isEqualTo("Alimentos");
        assertThat(correccion.getSubtipo()).isEqualTo("Arroz");
        assertThat(unico(FormularioDonacion.cuerpo(correccion))).containsEntry("subcategoria", "Arroz");
    }

    @Test
    void cadaBienYCadaNecesidadMandanLaCategoriaElegida() {
        String fecha = LocalDate.now().plusYears(1).toString();
        var arroz = unico(FormularioDonacion.cuerpo(UUID.randomUUID(), "Colecta", "Alimentos", null,
                null, BigDecimal.TEN, "kg", null, fecha, null, "Arroz", null));
        var nueva = unico(FormularioDonacion.cuerpo(UUID.randomUUID(), "Colecta", "Bebidas", null,
                null, BigDecimal.ONE, "litros", null, fecha, null, "Otro", "Agua tónica"));
        var necesidad = FormularioNecesidad.cuerpo("Agua para el comedor", null, "Bebidas", null,
                "20", "EXTRAORDINARIA", null, "litros", "Otro", "Agua tónica");
        assertThat(arroz).containsEntry("categoria", "ALIMENTOS");
        assertThat(nueva).containsEntry("subcategoria", "Agua tónica").containsEntry("categoria", "BEBIDAS")
                .containsEntry("fechaVencimiento", fecha);
        assertThat(necesidad).containsEntry("subcategoria", "Agua tónica").containsEntry("categoria", "BEBIDAS");
    }

    @Test
    void conOtroNoSePuedeEscribirUnaSubcategoriaDeOtroTipo() {
        assertThatThrownBy(() -> subtipos.resolver("Alimentos", "Otro", "Leche"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Bebidas");
        assertThat(subtipos.resolver("Bebidas", "Agua tónica", null)).as("una recién agregada").isEqualTo("Agua tónica");
    }

    @Test
    void lasOpcionesSalenDelCatalogoDelServicio() {
        var api = new DonacionesApiFalsa();
        api.opcionesDelCatalogo = Map.of("BEBIDAS", List.of("Agua tónica", "Aguas"), "OTROS", List.of("Equipo de pesca"));
        var delServicio = new Subtipos(api);
        assertThat(delServicio.para("Bebidas")).containsExactly("Agua tónica", "Aguas", "Otro");
        assertThat(delServicio.para("Otro")).containsExactly("Equipo de pesca", "Otro");
        assertThat(delServicio.para("Muebles")).as("sin opciones en el catálogo").containsExactly("Otro");
        assertThat(new Subtipos(api).opcionIgualA("Bebidas", "AGUA TONICA")).contains("Agua tónica");
    }

    @Test
    void sinCatalogoSeOfrecenLasDeSiempre() {
        var api = new DonacionesApiFalsa();
        assertThat(new Subtipos(api).para("Bebidas")).containsExactly("Aguas", "Gaseosas", "Jugos", "Leches", "Otro");
    }

    @Test
    void alCorregirUnaSubcategoriaQueYaNoEstaSePideElegirOtraYSeMuestraCualEra() {
        var donacion = Map.<String, Object>of("subcategoria", "Agua", "categoria", "BEBIDAS", "bienes", List.of(
                Map.of("descripcion", "Botellas", "cantidad", 6, "unidad", "litros", "fechaVencimiento", "2028-01-01")));
        var correccion = CorreccionDeDonacion.de(donacion, new Categorias(), new Subtipos());
        assertThat(correccion.getSubcategoria()).isEqualTo("Bebidas");
        assertThat(correccion.getSubtipo()).isNull();
        assertThat(correccion.getSubcategoriaAnterior()).isEqualTo("Agua");

        var enLaLista = CorreccionDeDonacion.de(Map.of("subcategoria", "AGUAS", "categoria", "BEBIDAS",
                "bienes", List.of()), new Categorias(), new Subtipos());
        assertThat(enLaLista.getSubtipo()).isEqualTo("Aguas");
        assertThat(enLaLista.getSubcategoriaAnterior()).isNull();
    }

    @Test
    void alCorregirUnaDeOtrosSeOfreceTalCual() {
        var correccion = CorreccionDeDonacion.de(Map.of("subcategoria", "Martillos", "categoria", "OTROS",
                "bienes", List.of()), new Categorias(), new Subtipos());
        assertThat(correccion.getSubcategoria()).isEqualTo("Martillos");
        assertThat(correccion.getSubtipo()).isEqualTo("Martillos");
    }
}
