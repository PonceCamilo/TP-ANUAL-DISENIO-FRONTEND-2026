package ar.utn.donatrack.frontend.donaciones.services;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class ClasificacionVisibleTest {
    private final Categorias categorias = new Categorias();

    @Test
    void muestraSoloLaSubcategoriaGuardadaSinDeducirLaCategoria() {
        assertThat(categorias.subtipoVisible("Arroz")).isEqualTo("Arroz");
        assertThat(categorias.subtipoVisible("Kit de laboratorio")).isEqualTo("Kit de laboratorio");
        assertThat(categorias.subtipoVisible("Alimentos")).isEqualTo("Alimentos");
        assertThat(categorias.subtipoVisible(" fideos secos ")).isEqualTo("fideos secos");
        assertThat(categorias.subtipoVisible(null)).isEqualTo("Sin especificar");
        assertThat(categorias.subtipoVisible(" ")).isEqualTo("Sin especificar");
    }
}
