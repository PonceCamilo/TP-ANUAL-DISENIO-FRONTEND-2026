package ar.utn.donatrack.frontend.comun.clientes;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** Entrega 7 · los servicios limitan los pedidos: el 429 se explica en castellano. */
@DisplayName("ApiClient - respuesta 429 (límite de pedidos)")
class ApiClientLimiteTest {

    private static HttpClientErrorException demasiados(String retryAfter) {
        HttpHeaders cabeceras = new HttpHeaders();
        if (retryAfter != null) {
            cabeceras.add("Retry-After", retryAfter);
        }
        return new HttpClientErrorException(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", cabeceras,
                new byte[0], StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Con Retry-After dice cuántos segundos esperar")
    void conEspera() {
        assertThat(ApiClient.esperaDe(demasiados("12"))).isEqualTo("Hiciste muchos pedidos seguidos. Probá de nuevo en 12 segundos.");
    }

    @Test
    @DisplayName("Sin Retry-After (o con una fecha) da un mensaje general")
    void sinEspera() {
        assertThat(ApiClient.esperaDe(demasiados(null))).contains("Esperá un momento");
        assertThat(ApiClient.esperaDe(demasiados("Wed, 21 Oct 2026 07:28:00 GMT"))).contains("Esperá un momento");
    }
}
