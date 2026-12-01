package ar.utn.donatrack.frontend.logistica.controller;

import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import ar.utn.donatrack.frontend.comun.seguridad.SesionUsuario;
import ar.utn.donatrack.frontend.donaciones.services.DonacionesApi;
import ar.utn.donatrack.frontend.logistica.grpc.ActualizacionRuta;
import ar.utn.donatrack.frontend.logistica.grpc.EstadoRuta;
import ar.utn.donatrack.frontend.logistica.grpc.Posicion;
import ar.utn.donatrack.frontend.logistica.grpc.TipoActualizacion;
import ar.utn.donatrack.frontend.logistica.services.LogisticaApi;
import ar.utn.donatrack.frontend.logistica.services.SeguimientoEnVivo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Entrega 7 · el mapa en vivo: el front recibe el flujo gRPC de Logística (acá, uno de
 * prueba) y se lo pasa al navegador como Server-Sent Events.
 */
@DisplayName("Mapa en vivo: de gRPC a Server-Sent Events")
class SeguimientoEnVivoTest {

    private final LogisticaApi logistica = mock(LogisticaApi.class);
    private final DonacionesApi donaciones = mock(DonacionesApi.class);
    private final UUID ruta = UUID.randomUUID();
    private final UUID donacion = UUID.randomUUID();

    /** Lo que "manda Logística" en cada prueba, y si después se canceló el flujo. */
    private Consumer<SeguimientoEnVivo.Oyente> guion = oyente -> { };
    private final List<String> tokens = new ArrayList<>();
    private boolean cancelado;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        SeguimientoEnVivo falso = (rutaId, token, oyente) -> {
            tokens.add(token);
            guion.accept(oyente);
            return () -> cancelado = true;
        };
        mvc = MockMvcBuilders.standaloneSetup(new SeguimientoController(logistica, donaciones, falso)).build();
        when(logistica.ruta(ruta)).thenReturn(Map.of("id", ruta.toString(), "estado", "INICIADA", "paradas", List.of(
                Map.of("entregas", List.of(Map.of("idDonacion", donacion.toString()))))));
    }

    private static SesionUsuario conRol(String rol) {
        return new SesionUsuario("persona@example.com", "Persona", rol, "jwt-de-la-persona",
                Instant.now().plusSeconds(600));
    }

    private static ActualizacionRuta actualizacion(EstadoRuta estado, double latitud, double longitud) {
        return ActualizacionRuta.newBuilder()
                .setTipo(TipoActualizacion.TIPO_POSICION)
                .setEstado(estado)
                .setPatente("AB123CD")
                .setPosicion(Posicion.newBuilder().setLatitud(latitud).setLongitud(longitud)
                        .setActualizadaEn("2026-11-30T10:15:42"))
                .setEntregasTotal(3).setEntregasEntregadas(1)
                .build();
    }

    private String eventos(String rol) throws Exception {
        MvcResult resultado = mvc.perform(get("/tracking/ruta/{id}/en-vivo", ruta)
                        .sessionAttr(SesionUsuario.ATRIBUTO, conRol(rol)))
                .andExpect(request().asyncStarted())
                .andReturn();
        resultado.getAsyncResult(5000);
        // Lo que hace el contenedor real cuando termina el pedido asíncrono (o el navegador
        // cierra la conexión): cierra el AsyncContext y corren los callbacks onCompletion.
        resultado.getRequest().getAsyncContext().complete();
        return resultado.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Cada actualización llega como evento 'posicion' con el formato de /posicion, y se usa el JWT de la persona")
    void reenviaLasActualizaciones() throws Exception {
        guion = oyente -> {
            oyente.actualizacion(actualizacion(EstadoRuta.ESTADO_RUTA_INICIADA, -34.6037, -58.3816));
            oyente.termino();
        };

        String cuerpo = eventos(SesionUsuario.ADMINISTRADOR);

        assertThat(cuerpo).contains("event:posicion");
        assertThat(cuerpo).contains("\"estado\":\"INICIADA\"", "\"latitud\":-34.6037", "\"patente\":\"AB123CD\"",
                "\"actualizada\":\"2026-11-30 10:15\"", "\"entregasEntregadas\":1");
        assertThat(tokens).containsExactly("jwt-de-la-persona");
    }

    @Test
    @DisplayName("Si la ruta terminó, avisa 'fin' para que el mapa deje de seguir")
    void avisaElFin() throws Exception {
        guion = oyente -> {
            oyente.actualizacion(actualizacion(EstadoRuta.ESTADO_RUTA_FINALIZADA, -34.6, -58.4));
            oyente.termino();
        };

        assertThat(eventos(SesionUsuario.ADMINISTRADOR)).contains("event:fin");
    }

    @Test
    @DisplayName("Si Logística renueva el flujo (55 min) sin que la ruta termine, NO manda 'fin': el navegador se reconecta")
    void renovacionSinFin() throws Exception {
        guion = oyente -> {
            oyente.actualizacion(actualizacion(EstadoRuta.ESTADO_RUTA_INICIADA, -34.6, -58.4));
            oyente.termino();
        };

        assertThat(eventos(SesionUsuario.ADMINISTRADOR)).doesNotContain("event:fin");
    }

    @Test
    @DisplayName("Una falla de Logística llega como evento 'falla' con el código para el mapa")
    void avisaLaFalla() throws Exception {
        guion = oyente -> oyente.fallo(new SeguimientoEnVivo.Falla(403, "Esta ruta no pasa por tu entidad."));

        String cuerpo = eventos(SesionUsuario.ENTIDAD_BENEFICIARIA);

        assertThat(cuerpo).contains("event:falla", "\"status\":403", "Esta ruta no pasa por tu entidad.");
    }

    @Test
    @DisplayName("Si el navegador se va con el flujo abierto, se cancela el flujo en Logística")
    void cancelaSiElNavegadorSeVa() throws Exception {
        guion = oyente -> oyente.actualizacion(actualizacion(EstadoRuta.ESTADO_RUTA_INICIADA, -34.6, -58.4));
        MvcResult resultado = mvc.perform(get("/tracking/ruta/{id}/en-vivo", ruta)
                        .sessionAttr(SesionUsuario.ATRIBUTO, conRol(SesionUsuario.ADMINISTRADOR)))
                .andExpect(request().asyncStarted())
                .andReturn();
        assertThat(cancelado).as("mientras el mapa está abierto el flujo sigue").isFalse();

        // El contenedor cierra el pedido asíncrono cuando el navegador corta la conexión.
        resultado.getRequest().getAsyncContext().complete();

        assertThat(cancelado).isTrue();
    }

    @Test
    @DisplayName("Si el flujo termina antes de que Spring inicialice la respuesta, igual queda cerrado")
    void cierraAunqueTermineEnseguida() throws Exception {
        guion = oyente -> oyente.fallo(new SeguimientoEnVivo.Falla(503, "El seguimiento en vivo no está disponible."));

        String cuerpo = eventos(SesionUsuario.ADMINISTRADOR);

        assertThat(cuerpo).contains("event:falla", "\"status\":503");
        assertThat(cancelado).isTrue();
    }

    @Test
    @DisplayName("La persona donante sin ?donacion= recibe 403 y no se abre ningún flujo")
    void donanteSinDonacion() throws Exception {
        mvc.perform(get("/tracking/ruta/{id}/en-vivo", ruta)
                        .sessionAttr(SesionUsuario.ATRIBUTO, conRol(SesionUsuario.DONANTE)))
                .andExpect(status().isForbidden());

        assertThat(tokens).isEmpty();
    }

    @Test
    @DisplayName("Si Logística no deja ver la ruta (403) no se abre el flujo")
    void rutaAjena() throws Exception {
        UUID ajena = UUID.randomUUID();
        when(logistica.ruta(ajena)).thenThrow(new ApiException("Esta ruta no pasa por tu entidad.", 403));

        mvc.perform(get("/tracking/ruta/{id}/en-vivo", ajena)
                        .sessionAttr(SesionUsuario.ATRIBUTO, conRol(SesionUsuario.ENTIDAD_BENEFICIARIA)))
                .andExpect(status().isForbidden());

        assertThat(tokens).isEmpty();
    }

    @Test
    @DisplayName("Sin posición informada, latitud y longitud van en null (el mapa no mueve el marcador)")
    void sinPosicion() {
        Map<String, Object> cuerpo = SeguimientoController.cuerpoDe(ActualizacionRuta.newBuilder()
                .setTipo(TipoActualizacion.TIPO_ESTADO_INICIAL)
                .setEstado(EstadoRuta.ESTADO_RUTA_PLANIFICADA)
                .build());

        assertThat(cuerpo).containsEntry("tipo", "ESTADO_INICIAL")
                .containsEntry("estado", "PLANIFICADA")
                .containsEntry("latitud", null)
                .containsEntry("patente", null);
    }
}
