package ar.utn.donatrack.frontend.donaciones.services;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Candidatos y transiciones permitidas")
class CandidatosYTransicionesTest {

    @Nested
    @DisplayName("Candidatos")
    class LecturaDeCandidatos {

        private final UUID comedor = UUID.randomUUID();
        private final UUID escuela = UUID.randomUUID();
        private final UUID hogar = UUID.randomUUID();

        /** La forma real de GET /donaciones/{id}/candidatos. */
        private Map<String, Object> respuesta() {
            return Map.of(
                    "idDonacion", UUID.randomUUID().toString(),
                    "rankings", List.of(
                            Map.of("algoritmo", "COMPATIBILIDAD_SEMANTICA",
                                    "entidades", List.of(Map.of("id", comedor.toString()), Map.of("id", escuela.toString()))),
                            Map.of("algoritmo", "PRIORIDAD_SUBATENDIDOS",
                                    "entidades", List.of(Map.of("id", escuela.toString())))),
                    "coincidencias", List.of(Map.of("id", hogar.toString())));
        }

        @Test
        @DisplayName("Junta las entidades de todos los rankings y las coincidencias, sin repetir")
        void juntaSinRepetir() {
            assertThat(Candidatos.idsDeEntidades(respuesta()))
                    .containsExactly(comedor.toString(), escuela.toString(), hogar.toString());
        }

        @Test
        @DisplayName("Una entidad es candidata si aparece en algún ranking o en las coincidencias")
        void incluye() {
            assertThat(Candidatos.incluye(respuesta(), hogar)).isTrue();
            assertThat(Candidatos.incluye(respuesta(), UUID.randomUUID())).isFalse();
            assertThat(Candidatos.incluye(respuesta(), null)).isFalse();
        }

        @Test
        @DisplayName("Entrega 6: una sola lista; primero la que proponen todos, después por la suma de puestos")
        @SuppressWarnings("unchecked")
        void unificados() {
            Map<String, Object> necesidadAbrigo = Map.of("nombre", "Camperas", "subcategoria", "Abrigo",
                    "cantidadObjetivo", 20, "cantidadRecibida", 5, "unidad", "unidades", "satisfecha", false);
            Map<String, Object> necesidadOtra = Map.of("nombre", "Arroz", "subcategoria", "Alimentos",
                    "cantidadObjetivo", 10, "cantidadRecibida", 0, "satisfecha", false);
            Map<String, Object> conNecesidades = Map.of("id", escuela.toString(), "razonSocial", "Escuela 12",
                    "direccion", Map.of("localidad", Map.of("nombre", "Lanús", "provincia", Map.of("nombre", "Buenos Aires"))),
                    "campanias", List.of(Map.of("necesidades", List.of(necesidadAbrigo, necesidadOtra))));
            Map<String, Object> respuesta = Map.of(
                    "rankings", List.of(
                            Map.of("algoritmo", "COMPATIBILIDAD_SEMANTICA",
                                    "entidades", List.of(Map.of("id", comedor.toString(), "razonSocial", "Comedor"), conNecesidades)),
                            Map.of("algoritmo", "PRIORIDAD_SUBATENDIDOS",
                                    "entidades", List.of(conNecesidades))),
                    "coincidencias", List.of(conNecesidades));

            List<Map<String, Object>> filas = Candidatos.unificados(respuesta, "Abrigo");

            assertThat(filas).extracting(f -> f.get("razonSocial")).containsExactly("Escuela 12", "Comedor");
            Map<String, Object> primera = filas.getFirst();
            assertThat(primera).containsEntry("recomendada", true).containsEntry("localidad", "Lanús")
                    .containsEntry("provincia", "Buenos Aires");
            assertThat((List<Map<String, Object>>) primera.get("puestos"))
                    .extracting(p -> p.get("puesto")).containsExactly(2, 1);
            // Solo las necesidades abiertas de la misma subcategoría, con lo que falta y su unidad.
            assertThat((List<Map<String, Object>>) primera.get("necesidades")).singleElement()
                    .satisfies(n -> assertThat(n).containsEntry("nombre", "Camperas").containsEntry("falta", new BigDecimal("15"))
                            .containsEntry("unidad", "unidades"));
            assertThat((List<Map<String, Object>>) filas.get(1).get("puestos"))
                    .extracting(p -> p.get("puesto")).containsExactly(1, 0);
        }

        @Test
        @DisplayName("Una respuesta sin rankings no tiene candidatas")
        void sinRankings() {
            assertThat(Candidatos.idsDeEntidades(Map.of())).isEmpty();
        }

        @Test
        @DisplayName("Los algoritmos se muestran con un nombre para personas")
        void nombres() {
            assertThat(Candidatos.nombreDelAlgoritmo("PRIORIDAD_SUBATENDIDOS")).isEqualTo("Prioridad a las menos atendidas");
            assertThat(Candidatos.nombreDelAlgoritmo("OTRO_ALGORITMO")).isEqualTo("otro algoritmo");
        }
    }

    @Nested
    @DisplayName("Transiciones")
    class TransicionesPermitidas {

        @Test
        @DisplayName("Entrega 7: en depósito se ofrece Vencida solo si algún bien ya venció")
        void enDeposito() {
            assertThat(Transiciones.siguientesDeDonacion("EN_DEPOSITO", true)).containsExactly("VENCIDA");
            assertThat(Transiciones.siguientesDeDonacion("EN_DEPOSITO", false)).isEmpty();
            assertThat(Transiciones.correccionesDeDonacion("EN_DEPOSITO")).isEmpty();
        }

        @Test
        @DisplayName("Una donación asignada no ofrece cambios manuales: se despacha a logística")
        void asignada() {
            assertThat(Transiciones.siguientesDeDonacion("ASIGNACION_REALIZADA", false)).isEmpty();
            assertThat(Transiciones.correccionesDeDonacion("ASIGNACION_REALIZADA")).isEmpty();
        }

        @Test
        @DisplayName("Entrega 7: lo que informa Logística queda como corrección manual")
        void correccionesDeLogistica() {
            assertThat(Transiciones.siguientesDeDonacion("LISTA_PARA_ENTREGAR", false)).isEmpty();
            assertThat(Transiciones.correccionesDeDonacion("LISTA_PARA_ENTREGAR")).containsExactly("EN_TRASLADO");
            assertThat(Transiciones.siguientesDeDonacion("EN_TRASLADO", false)).isEmpty();
            assertThat(Transiciones.correccionesDeDonacion("EN_TRASLADO")).containsExactly("ENTREGADA", "ENTREGA_FALLIDA");
        }

        @Test
        @DisplayName("Entrega 7: tras una entrega fallida, volver al depósito es el paso normal y reenviar, la corrección")
        void entregaFallida() {
            assertThat(Transiciones.siguientesDeDonacion("ENTREGA_FALLIDA", false)).containsExactly("EN_DEPOSITO");
            assertThat(Transiciones.correccionesDeDonacion("ENTREGA_FALLIDA")).containsExactly("EN_TRASLADO");
        }

        @Test
        @DisplayName("Entregada y vencida son estados finales")
        void finales() {
            for (String estado : new String[] {"ENTREGADA", "VENCIDA", null}) {
                assertThat(Transiciones.siguientesDeDonacion(estado, true)).isEmpty();
                assertThat(Transiciones.correccionesDeDonacion(estado)).isEmpty();
            }
        }

        @Test
        @DisplayName("Un donante activo puede pasar a inactivo o bloqueado; los otros dos solo vuelven a activo")
        void donante() {
            assertThat(Transiciones.deDonante("ACTIVO")).containsExactly("INACTIVO", "BLOQUEADO");
            assertThat(Transiciones.deDonante("BLOQUEADO")).containsExactly("ACTIVO");
            assertThat(Transiciones.deDonante("INACTIVO")).containsExactly("ACTIVO");
        }

        @Test
        @DisplayName("La entrega fallida y el bloqueo piden justificación")
        void justificacion() {
            assertThat(Transiciones.exigeJustificacion("ENTREGA_FALLIDA")).isTrue();
            assertThat(Transiciones.exigeJustificacion("BLOQUEADO")).isTrue();
            assertThat(Transiciones.exigeJustificacion("VENCIDA")).isFalse();
        }
    }
}
