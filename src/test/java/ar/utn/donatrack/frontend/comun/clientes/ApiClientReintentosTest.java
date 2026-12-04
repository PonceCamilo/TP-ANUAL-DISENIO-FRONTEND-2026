package ar.utn.donatrack.frontend.comun.clientes;

import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ApiClientReintentosTest {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final ApiClient api = new ApiClient(builder.build());
    private static final String URL = "http://servicio/datos";

    @Test
    void unaConexionFallidaRapidaSeReintentaUnaVez() {
        server.expect(requestTo(URL)).andRespond(withException(new ConnectException("Conexion rechazada")));
        server.expect(requestTo(URL)).andRespond(withSuccess("{\"cantidad\":3}", MediaType.APPLICATION_JSON));
        assertThat(api.objeto(URL)).containsEntry("cantidad", 3);
        server.verify();
    }

    @Test
    void unTimeoutDeLecturaNoSeRepite() {
        server.expect(requestTo(URL)).andRespond(withException(new SocketTimeoutException("Read timed out")));
        assertThatThrownBy(() -> api.objeto(URL)).isInstanceOf(ApiException.class);
        server.verify();
    }

    @Test
    void un503RapidoTieneSoloUnReintento() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> api.objeto(URL)).isInstanceOf(ApiException.class);
        server.verify();
    }

    @Test
    void losCambiosNuncaSeReintentanParaEvitarDuplicados() {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andRespond(withException(new ConnectException("Conexion rechazada")));
        assertThatThrownBy(() -> api.crear(URL, java.util.Map.of("nombre", "Dato"))).isInstanceOf(ApiException.class);
        server.verify();
    }
}
