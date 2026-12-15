package ar.utn.donatrack.frontend.donaciones.services;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Categorias: la copia del catálogo del servicio que arma formularios y filtros")
class CategoriasTest {

    private final Categorias categorias = new Categorias();

    @Test
    @DisplayName("Cada subcategoría cae en su categoría, escrita como sea; lo desconocido es Otros")
    void categoriaDeUnaSubcategoria() {
        assertThat(categorias.de("Arroz").codigo()).isEqualTo("ALIMENTOS");
        assertThat(categorias.de("  ROPA   de abrigo ").codigo()).isEqualTo("ROPA");
        assertThat(categorias.de("Útiles escolares").codigo()).isEqualTo("UTILES_ESCOLARES");
        assertThat(categorias.de("Remedios").codigo()).isEqualTo("MEDICAMENTOS");
        assertThat(categorias.de("Equipo de pesca").codigo()).isEqualTo("OTROS");
        assertThat(categorias.de(null).codigo()).isEqualTo("OTROS");
    }

    @Test
    @DisplayName("Alimentos en kilos, bebidas en litros, ropa en unidades: 5 litros de remeras no va, y no hay cajas")
    void unidadSegunLaCategoria() {
        assertThat(categorias.errorDeUnidad("Alimentos", "kg")).isNull();
        assertThat(categorias.errorDeUnidad("Leche", "litros")).isNull();
        assertThat(categorias.errorDeUnidad("Remeras", "unidades")).isNull();
        assertThat(categorias.errorDeUnidad("Remeras", "litros")).isEqualTo("Ropa y abrigo se mide en unidades, no en litros.");
        assertThat(categorias.errorDeUnidad("Cuadernos", "kg")).isEqualTo("Útiles escolares se mide en unidades, no en kilos.");
        assertThat(categorias.errorDeUnidad("Jabón", "cajas")).isNotNull();
        assertThat(categorias.errorDeUnidad("Equipo de pesca", "kg")).isNull();
    }

    @Test
    @DisplayName("Los tipos de los formularios llevan las unidades que admiten, y están las 9 categorías del servicio")
    void tiposYCategorias() {
        assertThat(categorias.tipos()).extracting(Categorias.Tipo::valor)
                .containsExactly("Alimentos", "Bebidas", "Medicamentos", "Abrigo", "Útiles escolares",
                        "Higiene personal", "Juguetes", "Muebles", "Otro");
        assertThat(categorias.tipos().get(0).unidades()).isEqualTo("kg");
        assertThat(categorias.tipos().get(2).unidades()).isEqualTo("unidades");
        assertThat(categorias.tipos().get(8).unidades()).isEqualTo("unidades,kg,litros");
        assertThat(categorias.todas()).hasSize(9);
        assertThat(categorias.porCodigo("ropa").nombre()).isEqualTo("Ropa y abrigo");
        assertThat(categorias.porCodigo("PESCA")).isNull();
    }

    @Test
    @DisplayName("Cada tipo dice qué dato pide: fecha, nuevo/usado o ninguno")
    void tipoDeBien() {
        assertThat(categorias.tipos()).extracting(Categorias.Tipo::tipoDeBien)
                .containsExactly("PERECIBLE", "PERECIBLE", "PERECIBLE", "CON_ESTADO", "CON_ESTADO",
                        "GENERICO", "CON_ESTADO", "CON_ESTADO", "CON_ESTADO");
        assertThat(categorias.tipoDeBienDe("Otro")).isEqualTo("CON_ESTADO");
        assertThat(categorias.tipoDeBienDe("Leche")).isEqualTo("PERECIBLE");
    }

    @Test
    @DisplayName("Entrega 7: una subcategoría guardada se reconoce como su botón, sin importar mayúsculas ni acentos")
    void valorDeTipo() {
        assertThat(categorias.valorDeTipo("abrigo")).isEqualTo("Abrigo");
        assertThat(categorias.valorDeTipo("utiles escolares")).isEqualTo("Útiles escolares");
        assertThat(categorias.valorDeTipo("Arroz")).isNull();
        assertThat(categorias.valorDeTipo("Otro")).isNull();
        assertThat(categorias.valorDeTipo(null)).isNull();
    }

    @Test
    @DisplayName("Entrega 7: para corregir, una subcategoría que no es un botón va primero, con los datos de su categoría")
    void tiposPara() {
        assertThat(categorias.tiposPara("Abrigo")).isEqualTo(categorias.tipos());
        var tipos = categorias.tiposPara("Arroz");
        assertThat(tipos).hasSize(categorias.tipos().size() + 1);
        assertThat(tipos.getFirst().valor()).isEqualTo("Arroz");
        assertThat(tipos.getFirst().tipoDeBien()).isEqualTo("PERECIBLE");
        assertThat(tipos.getFirst().unidades()).isEqualTo("kg");
        assertThat(categorias.tiposPara("Equipo de pesca").getFirst().unidades()).isEqualTo("unidades,kg,litros");
    }

    @Test
    @DisplayName("La unidad fija se escribe junto a la cantidad; con Otro o sin tipo, no")
    void unidadFija() {
        assertThat(categorias.unidadFijaEnTexto("Alimentos")).isEqualTo("en kilos");
        assertThat(categorias.unidadFijaEnTexto("Bebidas")).isEqualTo("en litros");
        assertThat(categorias.unidadFijaEnTexto("Muebles")).isEqualTo("en unidades");
        assertThat(categorias.unidadFijaEnTexto("Otro")).isNull();
        assertThat(categorias.unidadFijaEnTexto(null)).isNull();
    }
}
