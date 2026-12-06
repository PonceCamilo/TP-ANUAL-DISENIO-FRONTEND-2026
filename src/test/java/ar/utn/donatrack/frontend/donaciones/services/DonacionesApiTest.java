package ar.utn.donatrack.frontend.donaciones.services;

import ar.utn.donatrack.frontend.comun.clientes.ApiClient;
import ar.utn.donatrack.frontend.comun.config.FrontendProperties;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Qué le pide el front a servicio-donaciones.
 *
 * Los listados de ese servicio (donantes, entidades y donaciones) vienen
 * paginados: {"contenido": [...], "totalPaginas": N}. Si se leían como un array
 * fallaban todas las pantallas con sesión.
 *
 * El ApiClient se reemplaza por un doble escrito a mano en lugar de un mock,
 * para no depender de qué versiones de Java soporta la librería de mocks.
 */
@DisplayName("DonacionesApi - llamadas a servicio-donaciones")
class DonacionesApiTest {

    private static final String BASE = "http://donaciones";

    /**
     * Responde cada pedido con una página armada a partir de lo que se le cargó
     * para esa URL, y anota qué se le pidió.
     */
    private static class ApiDePrueba extends ApiClient {
        final Map<String, List<Map<String, Object>>> elementos = new HashMap<>();
        final List<String> urlsPedidas = new ArrayList<>();
        final List<Object> variablesPedidas = new ArrayList<>();
        int pedidosComoLista = 0;
        /** Páginas que dice tener el servicio; si es null, las calcula. */
        Integer totalPaginasForzado = null;
        /** Si no es null, se devuelve tal cual en lugar de armar una página. */
        Map<String, Object> respuestaFija = null;

        @Override
        public Map<String, Object> objeto(String url, Object... variables) {
            urlsPedidas.add(url);
            variablesPedidas.addAll(List.of(variables));
            if (respuestaFija != null) {
                return respuestaFija;
            }
            String ruta = url.replaceAll("[?&]page=\\d+&size=\\d+$", "");
            // servicio-donaciones numera desde 1 (Entrega 6): la página 1 es la primera tanda.
            int pagina = Integer.parseInt(url.replaceAll(".*[?&]page=(\\d+)&size=\\d+$", "$1")) - 1;
            List<Map<String, Object>> todos = elementos.getOrDefault(ruta, List.of());
            int tamanio = DonacionesApi.TAMANIO_DE_PAGINA;
            List<Map<String, Object>> contenido = totalPaginasForzado != null
                    ? todos
                    : todos.subList(Math.min(pagina * tamanio, todos.size()), Math.min((pagina + 1) * tamanio, todos.size()));
            int totalPaginas = totalPaginasForzado != null
                    ? totalPaginasForzado
                    : (int) Math.ceil((double) todos.size() / tamanio);
            return Map.of("contenido", contenido, "totalPaginas", totalPaginas);
        }

        /** Lo que devuelve lista() para cada URL (por ejemplo, las categorías con sus opciones). */
        final Map<String, List<Map<String, Object>>> listas = new HashMap<>();

        @Override
        public List<Map<String, Object>> lista(String url, Object... variables) {
            pedidosComoLista++;
            urlsPedidas.add(url);
            return listas.getOrDefault(url, List.of());
        }

        /** Lo que devuelve leer(): por ejemplo, el catálogo de subcategorías. */
        Object lectura = List.of();

        @Override
        public Object leer(String url, Object... variables) {
            urlsPedidas.add(url);
            return lectura;
        }

        /** Lo que se mandó con enviar(): "MÉTODO url", el cuerpo y las variables. */
        final List<String> envios = new ArrayList<>();
        final List<Object> cuerpos = new ArrayList<>();

        @Override
        public void enviar(org.springframework.http.HttpMethod metodo, String url, Object cuerpo, Object... variables) {
            envios.add(metodo.name() + " " + url);
            cuerpos.add(cuerpo);
            variablesPedidas.addAll(List.of(variables));
        }
    }

    private final ApiDePrueba api = new ApiDePrueba();
    private final DonacionesApi donaciones = new DonacionesApi(api, new FrontendProperties(
            new FrontendProperties.Servicios(BASE, null, null, null, null)));

    private Map<String, Object> conId(Object id) {
        return Map.of("id", id.toString());
    }

    @Nested
    @DisplayName("Lectura de listados paginados")
    class Paginacion {

        @Test
        @DisplayName("Lee los elementos de `contenido`, no la página entera")
        void leeElContenido() {
            api.elementos.put(BASE + "/entidades", List.of(conId("a"), conId("b")));

            assertThat(donaciones.entidades()).extracting(e -> e.get("id")).containsExactly("a", "b");
            assertThat(api.urlsPedidas).containsExactly(BASE + "/entidades?page=1&size=100");
        }

        @Test
        @DisplayName("Si hay más de una página las recorre todas, desde la 1, y junta los elementos")
        void recorreTodasLasPaginas() {
            List<Map<String, Object>> muchas = new ArrayList<>();
            for (int i = 0; i < 150; i++) {
                muchas.add(conId(i));
            }
            api.elementos.put(BASE + "/entidades", muchas);

            assertThat(donaciones.entidades()).hasSize(150);
            assertThat(api.urlsPedidas).containsExactly(
                    BASE + "/entidades?page=1&size=100", BASE + "/entidades?page=2&size=100");
        }

        @Test
        @DisplayName("Conserva los filtros de la URL al agregar la página")
        void conservaFiltros() {
            donaciones.donacionesEnDeposito();

            assertThat(api.urlsPedidas).containsExactly(BASE + "/donaciones?estado=EN_DEPOSITO&page=1&size=100");
        }

        @Test
        @DisplayName("Un listado sin resultados hace un solo pedido y devuelve una lista vacía")
        void listadoVacio() {
            assertThat(donaciones.entidades()).isEmpty();
            assertThat(api.urlsPedidas).hasSize(1);
        }

        @Test
        @DisplayName("Corta en el tope de páginas aunque el servicio diga que hay más")
        void respetaElTope() {
            api.elementos.put(BASE + "/entidades", List.of(conId("x")));
            api.totalPaginasForzado = 9999;

            assertThat(donaciones.entidades()).hasSize(DonacionesApi.MAXIMO_DE_PAGINAS);
            assertThat(api.urlsPedidas).hasSize(DonacionesApi.MAXIMO_DE_PAGINAS);
        }

        @Test
        @DisplayName("Ningún listado de donaciones se pide como array")
        void nuncaUsaLista() {
            donaciones.entidades();
            donaciones.donacionesEnDeposito();
            donaciones.donacionesDe(UUID.randomUUID());
            donaciones.donacionesHaciaEntidad(UUID.randomUUID());

            assertThat(api.pedidosComoLista).isZero();
        }
    }

    @Nested
    @DisplayName("Búsqueda de una persona donante por email (solo administración)")
    class BusquedaPorEmail {

        // Entrega 6: las pantallas de donante y entidad ya no buscan por email (su
        // perfil sale del perfilId del token). La búsqueda queda para que la
        // administración registre una donación a nombre de alguien (requisito 15).

        @Test
        @DisplayName("Busca al donante por email, sin recorrer el listado completo")
        void buscaDonantePorEmail() {
            UUID id = UUID.randomUUID();
            api.elementos.put(BASE + "/donantes?email={email}", List.of(conId(id)));

            assertThat(donaciones.buscarDonante("juan@example.com")).isEqualTo(id);
            assertThat(api.variablesPedidas).containsExactly("juan@example.com");
        }

        @Test
        @DisplayName("Si nadie tiene ese email devuelve null")
        void donanteSinRegistrar() {
            assertThat(donaciones.buscarDonante("nueva@example.com")).isNull();
        }
    }

    @Nested
    @DisplayName("Entrega 6: \"Mis donaciones\" filtrada y datos públicos")
    class Entrega6 {

        @Test
        @DisplayName("Mis donaciones repite el parámetro categoria, uno por cada elegida")
        void variasCategorias() {
            api.respuestaFija = Map.of("contenido", List.of(), "pagina", 1, "totalPaginas", 0, "totalElementos", 0);
            UUID donante = UUID.randomUUID();

            donaciones.paginaDeDonacionesDe(donante, "ENTREGADA", List.of("ROPA", "UTILES_ESCOLARES"), 1);

            assertThat(api.urlsPedidas).containsExactly(BASE + "/donaciones?idDonante={idDonante}&estado={estado}"
                    + "&categoria={categoria0}&categoria={categoria1}&page=1&size=20");
            assertThat(api.variablesPedidas).containsExactly(donante, "ENTREGADA", "ROPA", "UTILES_ESCOLARES");
        }

        @Test
        @DisplayName("Sin filtros, Mis donaciones pide solo las de la persona")
        void sinFiltros() {
            api.respuestaFija = Map.of("contenido", List.of(), "pagina", 1, "totalPaginas", 0, "totalElementos", 0);
            UUID donante = UUID.randomUUID();

            donaciones.paginaDeDonacionesDe(donante, "", List.of(), 1);

            assertThat(api.urlsPedidas).containsExactly(BASE + "/donaciones?idDonante={idDonante}&page=1&size=20");
        }

        @Test
        @DisplayName("Lee los datos públicos: entidades, entregadas del último mes y el catálogo")
        void datosPublicos() {
            api.respuestaFija = Map.of("contenido", List.of(), "pagina", 2, "totalPaginas", 2, "totalElementos", 21);
            api.lectura = List.of("Abrigo", "Juguetes");

            assertThat(donaciones.entidadesPublicas(2).getNumero()).isEqualTo(2);
            donaciones.entregadasRecientes(6);
            assertThat(donaciones.subcategorias()).containsExactly("Abrigo", "Juguetes");

            assertThat(api.urlsPedidas).containsExactly(
                    BASE + "/publico/entidades?page={page}&size={size}",
                    BASE + "/publico/donaciones-entregadas?page=1&size={size}",
                    BASE + "/publico/subcategorias");
        }
    }

    @Nested
    @DisplayName("Administración")
    class Administracion {

        @Test
        @DisplayName("Pide una sola página con los filtros que tienen valor, como variables de la URL")
        void paginaConFiltros() {
            api.respuestaFija = Map.of("contenido", List.of(conId("d1")), "pagina", 2, "totalPaginas", 5, "totalElementos", 81);
            Map<String, Object> filtros = new java.util.LinkedHashMap<>();
            filtros.put("estado", "EN_DEPOSITO");
            filtros.put("subcategoria", "  ");
            filtros.put("desde", LocalDate.of(2026, 10, 10));
            filtros.put("vencidas", null);

            Pagina pagina = donaciones.paginaDeDonaciones(filtros, 2);

            assertThat(api.urlsPedidas).containsExactly(BASE + "/donaciones?estado={estado}&desde={desde}&page=2&size=20");
            assertThat(api.variablesPedidas).containsExactly("EN_DEPOSITO", LocalDate.of(2026, 10, 10));
            assertThat(pagina.getContenido()).hasSize(1);
            assertThat(pagina.getNumero()).isEqualTo(2);
            assertThat(pagina.getTotalElementos()).isEqualTo(81);
            assertThat(pagina.isHayAnterior()).isTrue();
            assertThat(pagina.isHaySiguiente()).isTrue();
        }

        @Test
        @DisplayName("Sin filtros pide la página sin parámetros extra; un número menor a 1 se toma como la primera")
        void paginaSinFiltros() {
            api.respuestaFija = Map.of("contenido", List.of(), "pagina", 1, "totalPaginas", 0, "totalElementos", 0);

            Pagina pagina = donaciones.paginaDeEntidades(null, -3);

            assertThat(api.urlsPedidas).containsExactly(BASE + "/entidades?page=1&size=20");
            assertThat(pagina.isVacia()).isTrue();
            assertThat(pagina.isHayAnterior()).isFalse();
            assertThat(pagina.isHaySiguiente()).isFalse();
        }

        @Test
        @DisplayName("Los donantes se filtran por estado y email")
        void paginaDeDonantes() {
            api.respuestaFija = Map.of("contenido", List.of());

            donaciones.paginaDeDonantes("BLOQUEADO", " ana@example.com ", 0);

            assertThat(api.urlsPedidas.getFirst()).contains("estado={estado}").contains("email={email}");
            assertThat(api.variablesPedidas).containsExactlyInAnyOrder("BLOQUEADO", "ana@example.com");
        }

        @Test
        @DisplayName("Cambiar el estado manda el estado y la justificación; una justificación en blanco va como null")
        void cambiarEstado() {
            UUID id = UUID.randomUUID();

            donaciones.cambiarEstado(id, "VENCIDA", "  ");

            assertThat(api.envios).containsExactly("PATCH " + BASE + "/donaciones/{id}/estado");
            Map<?, ?> cuerpo = (Map<?, ?>) api.cuerpos.getFirst();
            assertThat(cuerpo.get("estado")).isEqualTo("VENCIDA");
            assertThat(cuerpo.get("justificacion")).isNull();
            assertThat(api.variablesPedidas).containsExactly(id);
        }

        @Test
        @DisplayName("Despachar manda los ids y deja que el broker elija si no se indica proveedor")
        void despachar() {
            List<UUID> ids = List.of(UUID.randomUUID(), UUID.randomUUID());

            donaciones.despachar(ids, "");

            assertThat(api.envios).containsExactly("POST " + BASE + "/donaciones/envios");
            Map<?, ?> cuerpo = (Map<?, ?>) api.cuerpos.getFirst();
            assertThat(cuerpo.get("idsDonaciones")).isEqualTo(ids);
            assertThat(cuerpo.get("proveedor")).isNull();
        }

        @Test
        @DisplayName("Las bajas de donantes y entidades usan DELETE; la de una donación, POST con el motivo")
        void bajas() {
            donaciones.darDeBajaDonacion(UUID.randomUUID(), "Llegó rota");
            donaciones.eliminarDonante(UUID.randomUUID());
            donaciones.eliminarEntidad(UUID.randomUUID());

            assertThat(api.envios).containsExactly(
                    "POST " + BASE + "/donaciones/{id}/baja",
                    "DELETE " + BASE + "/donantes/{id}",
                    "DELETE " + BASE + "/entidades/{id}");
            assertThat(api.cuerpos.getFirst()).isEqualTo(Map.of("motivo", "Llegó rota"));
        }

        @Test
        @DisplayName("Entrega 7: corregir los datos usa PUT .../datos con el cuerpo armado")
        void corregir() {
            Map<String, Object> cuerpo = Map.of("bienes", List.of(), "motivo", "Eran botellas de agua");

            donaciones.corregirDonacion(UUID.randomUUID(), cuerpo);

            assertThat(api.envios).containsExactly("PUT " + BASE + "/donaciones/{id}/datos");
            assertThat(api.cuerpos.getFirst()).isEqualTo(cuerpo);
        }

        @Test
        @DisplayName("Bloquear a un donante manda el motivo")
        void bloquearDonante() {
            donaciones.cambiarEstadoDonante(UUID.randomUUID(), "BLOQUEADO", " fraude ");

            assertThat(api.envios).containsExactly("PATCH " + BASE + "/donantes/{id}/estado");
            assertThat(((Map<?, ?>) api.cuerpos.getFirst()).get("justificacion")).isEqualTo("fraude");
        }
    }

    @Nested
    @DisplayName("Listados de donaciones")
    class Listados {

        @Test
        @DisplayName("Las donaciones de un donante se piden filtradas y salen de la más nueva a la más vieja")
        void donacionesDelDonante() {
            UUID idDonante = UUID.randomUUID();
            api.elementos.put(BASE + "/donaciones?idDonante={id}", List.of(
                    Map.of("id", "vieja", "fechaDonacion", "2026-10-01T10:00:00"),
                    Map.of("id", "nueva", "fechaDonacion", "2026-11-05T10:00:00")));

            assertThat(donaciones.donacionesDe(idDonante)).extracting(d -> d.get("id")).containsExactly("nueva", "vieja");
            assertThat(api.variablesPedidas).containsExactly(idDonante);
        }

        @Test
        @DisplayName("La cantidad desde una fecha pide una sola página mínima y usa el total del servicio")
        void cantidadDesdeUnaFecha() {
            LocalDate desde = LocalDate.of(2026, 10, 10);
            api.respuestaFija = Map.of("contenido", List.of(), "totalElementos", 42, "totalPaginas", 42);

            assertThat(donaciones.cantidadDeDonacionesDesde(desde)).isEqualTo(42);
            assertThat(api.urlsPedidas).containsExactly(BASE + "/donaciones?desde={desde}&page=1&size=1");
            assertThat(api.variablesPedidas).containsExactly(desde);
        }

        @Test
        @DisplayName("Si el servicio no informa el total, la cantidad es 0")
        void cantidadSinTotal() {
            api.respuestaFija = Map.of();

            assertThat(donaciones.cantidadDeDonacionesDesde(LocalDate.of(2026, 10, 10))).isZero();
        }

        @Test
        @DisplayName("Las donaciones hacia una entidad las filtra el servicio, no el front")
        void donacionesHaciaEntidad() {
            UUID idEntidad = UUID.randomUUID();
            api.elementos.put(BASE + "/donaciones?idEntidad={id}",
                    List.of(Map.of("id", "d1", "fechaDonacion", "2026-11-05T10:00:00")));

            assertThat(donaciones.donacionesHaciaEntidad(idEntidad)).hasSize(1);
            assertThat(api.variablesPedidas).containsExactly(idEntidad);
        }
    }

    @Nested
    @DisplayName("Catálogo de subcategorías")
    class CatalogoDeSubcategorias {

        @Test
        @DisplayName("Lee las opciones de cada categoría y las reusa hasta que se guarda algo que puede agregar una")
        void opcionesConCache() {
            api.listas.put(BASE + "/publico/categorias", List.of(
                    Map.of("codigo", "BEBIDAS", "opciones", List.of("Aguas", "Agua tónica")),
                    Map.of("codigo", "OTROS", "opciones", List.of())));

            assertThat(donaciones.opcionesDeSubcategorias())
                    .containsEntry("BEBIDAS", List.of("Aguas", "Agua tónica"))
                    .containsEntry("OTROS", List.of());
            donaciones.opcionesDeSubcategorias();
            assertThat(api.pedidosComoLista).as("la segunda vez sale de lo leído").isEqualTo(1);

            donaciones.crearDonacion(Map.of());
            donaciones.opcionesDeSubcategorias();
            assertThat(api.pedidosComoLista).as("después de donar se vuelve a pedir").isEqualTo(2);
        }

        @Test
        @DisplayName("La administración lista y borra subcategorías del catálogo")
        void administracion() {
            donaciones.subcategoriasDelCatalogo();
            donaciones.borrarSubcategoria(7L);

            assertThat(api.urlsPedidas).contains(BASE + "/subcategorias");
            assertThat(api.envios).containsExactly("DELETE " + BASE + "/subcategorias/{id}");
            assertThat(api.variablesPedidas).contains(7L);
        }
    }
}
