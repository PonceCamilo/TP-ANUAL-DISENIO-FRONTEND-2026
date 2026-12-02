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
        assertThat(categorias.de("Equipo de pesca").codigo()).isEqualTo("OTROS");
        assertThat(categorias.de(null).codigo()).isEqualTo("OTROS");
    }

    @Test
    @DisplayName("Alimentos en kilos, bebidas en litros, ropa en unidades: 5 litros de remeras no va")
    void unidadSegunLaCategoria() {
        assertThat(categorias.errorDeUnidad("Alimentos", "kg")).isNull();
        assertThat(categorias.errorDeUnidad("Leche", "litros")).isNull();
        assertThat(categorias.errorDeUnidad("Remeras", "unidades")).isNull();
        assertThat(categorias.errorDeUnidad("Remeras", "litros")).isEqualTo("Ropa y abrigo se mide en unidades, no en litros.");
        assertThat(categorias.errorDeUnidad("Cuadernos", "kg")).isEqualTo("Útiles escolares se mide en unidades o cajas, no en kilos.");
        assertThat(categorias.errorDeUnidad("Equipo de pesca", "kg")).isNull();
    }

    @Test
    @DisplayName("Los tipos de los formularios llevan las unidades que admiten, y están las 8 categorías del servicio")
    void tiposYCategorias() {
        assertThat(categorias.tipos()).extracting(Categorias.Tipo::valor)
                .containsExactly("Alimentos", "Bebidas", "Abrigo", "Útiles escolares", "Higiene personal", "Juguetes",
                        "Muebles", "Otro");
        assertThat(categorias.tipos().get(0).unidades()).isEqualTo("kg");
        assertThat(categorias.tipos().get(2).unidades()).isEqualTo("unidades");
        assertThat(categorias.tipos().get(7).unidades()).isEqualTo("unidades,kg,litros,cajas");
        assertThat(categorias.todas()).hasSize(8);
        assertThat(categorias.porCodigo("ropa").nombre()).isEqualTo("Ropa y abrigo");
        assertThat(categorias.porCodigo("PESCA")).isNull();
    }
}
