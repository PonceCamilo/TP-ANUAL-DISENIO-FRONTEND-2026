package ar.utn.donatrack.frontend.donaciones.services;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Necesidades con decimales (Entrega 7)")
class NecesidadesTest {

    private static Map<String, Object> entidadCon(Map<String, Object> necesidad) {
        return Map.of("id", "e1", "razonSocial", "Comedor",
                "campanias", List.of(Map.of("descripcionGeneral", "Invierno", "necesidades", List.of(necesidad))));
    }

    @Test
    @DisplayName("Una necesidad de 12,5 litros con 2,25 recibidos: faltan 10,25 y va por el 18 %")
    void litrosConDecimales() {
        Map<String, Object> fila = Necesidades.de(entidadCon(Map.of("nombre", "Leche", "subcategoria", "Bebidas",
                "cantidadObjetivo", 12.5, "cantidadRecibida", 2.25, "unidad", "litros"))).getFirst();

        assertThat(fila).containsEntry("objetivo", new BigDecimal("12.5"))
                .containsEntry("recibida", new BigDecimal("2.25"))
                .containsEntry("falta", new BigDecimal("10.25"))
                .containsEntry("porcentaje", 18)
                .containsEntry("unidad", "litros");
    }

    @Test
    @DisplayName("Un objetivo entero llega del JSON como 20.0 y se guarda como 20")
    void enteroDelJson() {
        Map<String, Object> fila = Necesidades.de(entidadCon(Map.of("nombre", "Arroz",
                "cantidadObjetivo", 20.0, "cantidadRecibida", 5.0, "unidad", "kg"))).getFirst();

        assertThat(fila).containsEntry("objetivo", new BigDecimal("20")).containsEntry("falta", new BigDecimal("15"));
    }

    @Test
    @DisplayName("El porcentaje se redondea para abajo: si falta algo, no dice 100 %")
    void porcentaje() {
        assertThat(Necesidades.porcentaje(new BigDecimal("12.49"), new BigDecimal("12.5"))).isEqualTo(99);
        assertThat(Necesidades.porcentaje(new BigDecimal("12.5"), new BigDecimal("12.5"))).isEqualTo(100);
        assertThat(Necesidades.porcentaje(new BigDecimal("30"), new BigDecimal("12.5"))).isEqualTo(100);
        assertThat(Necesidades.porcentaje(BigDecimal.ZERO, new BigDecimal("12.5"))).isZero();
        assertThat(Necesidades.porcentaje(BigDecimal.ONE, BigDecimal.ZERO)).isEqualTo(100);
    }

    @Test
    @DisplayName("Si se recibió de más, no falta nada (no da negativo)")
    void recibidoDeMas() {
        Map<String, Object> fila = Necesidades.de(entidadCon(Map.of("nombre", "Arroz",
                "cantidadObjetivo", 10, "cantidadRecibida", 12.5, "unidad", "kg"))).getFirst();

        assertThat((BigDecimal) fila.get("falta")).isEqualByComparingTo("0");
    }
}
