package ar.utn.donatrack.frontend.comun.util;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Cantidades con decimales (Entrega 7)")
class CantidadesTest {

    @Test
    @DisplayName("Se lee con coma o con punto; lo que no es un número queda null")
    void leer() {
        assertThat(Cantidades.leer("4,5")).isEqualByComparingTo("4.5");
        assertThat(Cantidades.leer(" 4.5 ")).isEqualByComparingTo("4.5");
        assertThat(Cantidades.leer("20")).isEqualByComparingTo("20");
        assertThat(Cantidades.leer("1.250,75")).isNull();
        assertThat(Cantidades.leer("dos")).isNull();
        assertThat(Cantidades.leer("")).isNull();
        assertThat(Cantidades.leer(null)).isNull();
    }

    @Test
    @DisplayName("Kilos y litros llevan hasta 2 decimales; las unidades, solo enteros")
    void error() {
        assertThat(Cantidades.error("4,5", "kg")).isNull();
        assertThat(Cantidades.error("12,5", "litros")).isNull();
        assertThat(Cantidades.error("2,25", "kg")).isNull();
        assertThat(Cantidades.error("3", "unidades")).isNull();
        assertThat(Cantidades.error("3,0", "unidades")).isNull();

        assertThat(Cantidades.error("2,5", "unidades")).isEqualTo(
                "la cantidad va sin decimales: solo los kilos y los litros se pueden fraccionar.");
        assertThat(Cantidades.error("2,5", null)).startsWith("la cantidad va sin decimales");
        assertThat(Cantidades.error("2,255", "kg")).isEqualTo("la cantidad admite hasta 2 decimales.");
        assertThat(Cantidades.error("0", "kg")).isEqualTo("la cantidad tiene que ser un número mayor a cero.");
        assertThat(Cantidades.error("-1", "kg")).isEqualTo("la cantidad tiene que ser un número mayor a cero.");
        assertThat(Cantidades.error("dos", "kg")).isEqualTo("la cantidad tiene que ser un número mayor a cero.");
        assertThat(Cantidades.error(" ", "kg")).isEqualTo("indicá la cantidad.");
    }

    @Test
    @DisplayName("Lo que llega del JSON queda sin ceros de más, para comparar y mostrar igual")
    void numero() {
        assertThat(Cantidades.numero(20.0)).isEqualTo(new BigDecimal("20"));
        assertThat(Cantidades.numero(4.5)).isEqualTo(new BigDecimal("4.5"));
        assertThat(Cantidades.numero(3)).isEqualTo(new BigDecimal("3"));
        assertThat(Cantidades.numero(new BigDecimal("100.00"))).isEqualTo(new BigDecimal("100"));
        assertThat(Cantidades.numero("12.50")).isEqualTo(new BigDecimal("12.5"));
        assertThat(Cantidades.numero(null)).isEqualTo(BigDecimal.ZERO);
        assertThat(Cantidades.numero("nada")).isEqualTo(BigDecimal.ZERO);
    }

    @Test
    @DisplayName("Se muestra como en Argentina: coma decimal, punto de miles y sin ceros de más")
    void enTexto() {
        assertThat(Cantidades.enTexto(20.0)).isEqualTo("20");
        assertThat(Cantidades.enTexto(4.5)).isEqualTo("4,5");
        assertThat(Cantidades.enTexto(new BigDecimal("1250.75"))).isEqualTo("1.250,75");
        assertThat(Cantidades.enTexto(0.1 + 0.2)).isEqualTo("0,3");
        assertThat(Cantidades.enTexto(null)).isEqualTo("0");
        assertThat(Etiquetas.cantidad(2.25)).isEqualTo("2,25");
    }

    @Test
    @DisplayName("El campo va de a 0,01 con teclado decimal en kilos y litros, y de a 1 en unidades")
    void campo() {
        assertThat(Cantidades.paso("kg")).isEqualTo("0.01");
        assertThat(Cantidades.paso("litros")).isEqualTo("0.01");
        assertThat(Cantidades.paso("unidades")).isEqualTo("1");
        assertThat(Cantidades.paso(null)).isEqualTo("1");
        assertThat(Cantidades.teclado("kg")).isEqualTo("decimal");
        assertThat(Cantidades.teclado("unidades")).isEqualTo("numeric");
    }
}
