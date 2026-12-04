package ar.utn.donatrack.frontend.incentivos.controller;

import ar.utn.donatrack.frontend.comun.config.FrontendProperties;
import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import ar.utn.donatrack.frontend.incentivos.services.IncentivosApi;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;

class RankingsParalelosTest {
    @Test
    void lasTresConsultasSeSolapanConElContextoDeAutenticacionYConservanLosResultados() {
        var contexto = new ServletRequestAttributes(new MockHttpServletRequest());
        var iniciadas = new CountDownLatch(3);
        var props = new FrontendProperties(new FrontendProperties.Servicios(null, "http://incentivos", null, null, null));
        var api = new IncentivosApi(null, props) {
            private void esperarLasOtrasConsultas() {
                assertThat(RequestContextHolder.getRequestAttributes()).isSameAs(contexto);
                iniciadas.countDown();
                try {
                    assertThat(iniciadas.await(3, TimeUnit.SECONDS)).as("Las tres consultas deben arrancar antes de terminar").isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }
            @Override public Map<String, Object> podio() {
                esperarLasOtrasConsultas();
                return Map.of("provisional", true, "puestos", List.of(Map.of("nombreVisible", "Ana")));
            }
            @Override public List<Map<String, Object>> rankingMesesDisponibles() {
                esperarLasOtrasConsultas();
                return List.of(Map.of("anio", 2025, "mes", 3));
            }
            @Override public Map<String, Object> rankingDeMes(int anio, int mes, int pagina, int tamanio) {
                esperarLasOtrasConsultas();
                assertThat(anio).isEqualTo(2025);
                assertThat(mes).isEqualTo(3);
                assertThat(pagina).isEqualTo(2);
                return Map.of("contenido", List.of(Map.of("nombreVisible", "Lucía")), "totalPaginas", 4, "totalElementos", 65);
            }
        };
        try {
            RequestContextHolder.setRequestAttributes(contexto);
            var model = new ExtendedModelMap();
            assertThat(new AdminRankingsController(api).rankings(2025, 3, 2, model)).isEqualTo("incentivos/admin-rankings");
            assertThat(model).containsEntry("rankingTotalElementos", 65L).containsEntry("rankingPagina", 2)
                    .containsEntry("anioSel", 2025).containsEntry("mesSel", 3);
            assertThat(model.get("podio").toString()).contains("Ana");
            assertThat(model.get("ranking").toString()).contains("Lucía");
            assertThat(model.get("periodosDisponibles").toString()).contains("2025-3");
            assertThat(model.get("anios").toString()).contains("2025");
            assertThat(RequestContextHolder.getRequestAttributes()).isSameAs(contexto);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void unaFallaParcialMantieneElRankingDisponible() {
        var props = new FrontendProperties(new FrontendProperties.Servicios(null, "http://incentivos", null, null, null));
        var api = new IncentivosApi(null, props) {
            @Override public Map<String, Object> podio() { throw new ApiException("No disponible", 503); }
            @Override public List<Map<String, Object>> rankingMesesDisponibles() { throw new ApiException("No disponible", 503); }
            @Override public Map<String, Object> rankingDeMes(int a, int m, int p, int t) {
                return Map.of("contenido", List.of(Map.of("nombreVisible", "Ana")));
            }
        };
        var model = new ExtendedModelMap();
        new AdminRankingsController(api).rankings(null, null, 0, model);
        assertThat(model).containsEntry("podioNoDisponible", true).containsEntry("historialNoDisponible", true)
                .containsEntry("rankingNoDisponible", false).containsEntry("anioSel", YearMonth.now().getYear());
        assertThat(model.get("ranking").toString()).contains("Ana");
    }
}
