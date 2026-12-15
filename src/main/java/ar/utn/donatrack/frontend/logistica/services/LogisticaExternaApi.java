package ar.utn.donatrack.frontend.logistica.services;

import ar.utn.donatrack.frontend.comun.clientes.ApiClient;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

/**
 * Cliente del proveedor externo. No pasa por el broker: el broker sigue
 * recibiendo el aviso que ese proveedor manda al cambiar de estado.
 */
@Service
public class LogisticaExternaApi {

    private final ApiClient api;
    private final String base;

    public LogisticaExternaApi(ApiClient api,
                               @Value("${donatrack.servicios.logistica-externa:http://localhost:8086}") String base) {
        this.api = api;
        this.base = base;
    }

    public Map<String, Object> consultar(String trackingId) {
        return api.objeto(base + "/api/v1/envios/{id}", trackingId);
    }

    public void confirmar(String trackingId, List<String> fotos) {
        api.enviar(HttpMethod.POST, base + "/api/v1/envios/{id}/entrega", Map.of("fotos", fotos), trackingId);
    }
}
