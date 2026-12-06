package ar.utn.donatrack.frontend.donaciones.services;

import ar.utn.donatrack.frontend.comun.clientes.ApiClient;
import ar.utn.donatrack.frontend.comun.config.FrontendProperties;
import ar.utn.donatrack.frontend.comun.util.Mapas;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;

/**
 * Cliente REST de servicio-donaciones: donantes, entidades, campañas,
 * necesidades y donaciones. Acá no hay reglas de negocio.
 */
@Service
public class DonacionesApi {

    /** El máximo que acepta servicio-donaciones por página: menos viajes para traer un listado. */
    static final int TAMANIO_DE_PAGINA = 100;
    /** Tope de viajes por listado, para que un listado enorme no cuelgue una pantalla. */
    static final int MAXIMO_DE_PAGINAS = 10;
    /** servicio-donaciones numera las páginas desde 1 (Entrega 6). */
    public static final int PRIMERA_PAGINA = 1;
    /** Elementos por página en las pantallas de administración. */
    public static final int TAMANIO_ADMINISTRACION = 20;

    /** Cuánto se usa el catálogo de subcategorías leído antes de volver a pedirlo. */
    static final Duration VIGENCIA_DEL_CATALOGO = Duration.ofSeconds(30);

    private final ApiClient api;
    private final String donaciones;

    /** El último catálogo leído (código de categoría → subcategorías para elegir) y cuándo. */
    private volatile Map<String, List<String>> catalogo;
    private volatile Instant catalogoLeido = Instant.MIN;

    public DonacionesApi(ApiClient api, FrontendProperties props) {
        this.api = api;
        this.donaciones = props.servicios().donaciones();
    }

    /**
     * Los listados de servicio-donaciones (donantes, entidades y donaciones)
     * vienen paginados: la respuesta es un objeto con `contenido` y
     * `totalPaginas`, no un array, así que no sirve ApiClient.lista(). Recorre
     * las páginas y devuelve todos los elementos juntos.
     */
    List<Map<String, Object>> paginado(String url, Object... variables) {
        String separador = url.contains("?") ? "&" : "?";
        List<Map<String, Object>> elementos = new ArrayList<>();
        for (int pagina = PRIMERA_PAGINA; pagina < PRIMERA_PAGINA + MAXIMO_DE_PAGINAS; pagina++) {
            Map<String, Object> respuesta =
                    api.objeto(url + separador + "page=" + pagina + "&size=" + TAMANIO_DE_PAGINA, variables);
            elementos.addAll(Mapas.lista(respuesta.get("contenido")));
            int totalPaginas = respuesta.get("totalPaginas") instanceof Number n ? n.intValue() : 0;
            if (pagina >= totalPaginas) {
                break;
            }
        }
        return elementos;
    }

    /**
     * La persona donante con ese email, o null si no está registrada. Lo usa la
     * administración para registrar una donación a nombre de alguien (requisito
     * 15): la búsqueda por email es solo de la administración en servicio-donaciones.
     * Las pantallas de donante y entidad no la usan: su perfil sale del perfilId
     * del token (SesionUsuario).
     */
    public UUID buscarDonante(String email) {
        List<Map<String, Object>> encontrados = paginado(donaciones + "/donantes?email={email}", email);
        return encontrados.isEmpty() ? null : UUID.fromString(Mapas.texto(encontrados.get(0), "id"));
    }

    public Map<String, Object> donante(UUID id) {
        return api.objeto(donaciones + "/donantes/{id}", id);
    }

    public UUID registrarDonante(Map<String, Object> cuerpo) {
        return UUID.fromString(Mapas.texto(api.crear(donaciones + "/donantes", cuerpo), "id"));
    }

    public List<Map<String, Object>> donacionesDe(UUID donanteId) {
        List<Map<String, Object>> r = new ArrayList<>(
                paginado(donaciones + "/donaciones?idDonante={id}", donanteId));
        r.sort((a, b) -> Mapas.texto(b, "fechaDonacion").compareTo(Mapas.texto(a, "fechaDonacion")));
        return r;
    }

    public Map<String, Object> donacion(UUID id) {
        return api.objeto(donaciones + "/donaciones/{id}", id);
    }

    public void crearDonacion(Map<String, Object> cuerpo) {
        api.enviar(HttpMethod.POST, donaciones + "/donaciones", cuerpo);
        olvidarCatalogo();
    }

    /**
     * Entrega 6: separa parte de una donación en depósito en una donación nueva, para
     * repartirla entre varias entidades. cantidades: id de bien → cuánto pasa a la nueva.
     * Devuelve la donación nueva.
     */
    public Map<String, Object> dividir(UUID donacionId, Map<UUID, BigDecimal> cantidades) {
        return api.crear(donaciones + "/donaciones/" + donacionId + "/division", Map.of("cantidades", cantidades));
    }

    public List<Map<String, Object>> entidades() {
        return paginado(donaciones + "/entidades");
    }

    public UUID crearEntidad(Map<String, Object> cuerpo) {
        return UUID.fromString(Mapas.texto(api.crear(donaciones + "/entidades", cuerpo), "id"));
    }

    public Map<String, Object> entidad(UUID id) {
        return api.objeto(donaciones + "/entidades/{id}", id);
    }

    public void crearCampania(UUID entidadId, Map<String, Object> cuerpo) {
        api.enviar(HttpMethod.POST, donaciones + "/entidades/{id}/campanias", cuerpo, entidadId);
    }

    public void crearNecesidad(UUID entidadId, UUID campaniaId, Map<String, Object> cuerpo) {
        api.enviar(HttpMethod.POST,
                donaciones + "/entidades/{e}/campanias/{c}/necesidades", cuerpo, entidadId, campaniaId);
        olvidarCatalogo();
    }

    public void eliminarNecesidad(UUID entidadId, UUID campaniaId, UUID necesidadId) {
        api.enviar(HttpMethod.DELETE,
                donaciones + "/entidades/{e}/campanias/{c}/necesidades/{n}", null, entidadId, campaniaId, necesidadId);
    }

    /** Donaciones asignadas a la entidad (en camino o recibidas). */
    public List<Map<String, Object>> donacionesHaciaEntidad(UUID entidadId) {
        List<Map<String, Object>> r = new ArrayList<>(
                paginado(donaciones + "/donaciones?idEntidad={id}", entidadId));
        r.sort((a, b) -> Mapas.texto(b, "fechaDonacion").compareTo(Mapas.texto(a, "fechaDonacion")));
        return r;
    }

    /**
     * Cuántas donaciones se hicieron desde esa fecha (incluida), para la landing
     * ("donaciones del último mes"). Pide una página de un elemento: solo
     * interesa el total, que calcula el servicio.
     */
    public long cantidadDeDonacionesDesde(LocalDate desde) {
        Map<String, Object> respuesta = api.objeto(donaciones + "/donaciones?desde={desde}&page=1&size=1", desde);
        return respuesta.get("totalElementos") instanceof Number n ? n.longValue() : 0;
    }

    public List<Map<String, Object>> donacionesEnDeposito() {
        return paginado(donaciones + "/donaciones?estado=EN_DEPOSITO");
    }

    /**
     * "Mis donaciones" de una persona donante, una página por vez y filtradas en
     * el servicio por estado y por una o más categorías (ALIMENTOS, ROPA…; requisito 5).
     * La categoría agrupa todas las subcategorías que se cargaron: "Arroz" y
     * "Alimentos" caen juntas en ALIMENTOS.
     */
    public Pagina paginaDeDonacionesDe(UUID donanteId, String estado, List<String> categorias, int numero) {
        Map<String, Object> filtros = new java.util.LinkedHashMap<>();
        filtros.put("idDonante", donanteId);
        filtros.put("estado", estado);
        filtros.put("categoria", categorias == null ? List.of() : categorias);
        return pagina("/donaciones", filtros, numero);
    }

    // ── Datos públicos (Entrega 6): no piden token y no traen datos personales ──

    /**
     * Las entregadas del último mes para la landing: la página más reciente y el
     * total del período en totalElementos (requisitos 1 y 2).
     */
    public Map<String, Object> entregadasRecientes(int cantidad) {
        return api.objeto(donaciones + "/publico/donaciones-entregadas?page=1&size={size}", cantidad);
    }

    /** Una página de las entregadas del último mes, para la galería pública de fotos (requisito 1). */
    public Pagina paginaDeEntregadas(int numero, int tamanio) {
        return Pagina.desde(api.objeto(donaciones + "/publico/donaciones-entregadas?page={page}&size={size}",
                Math.max(PRIMERA_PAGINA, numero), tamanio));
    }

    /** Las entidades con lo que necesitan hoy, para que las personas donantes las conozcan (requisito 6). */
    public Pagina entidadesPublicas(int numero) {
        return Pagina.desde(api.objeto(donaciones + "/publico/entidades?page={page}&size={size}",
                Math.max(PRIMERA_PAGINA, numero), TAMANIO_ADMINISTRACION));
    }

    /** Las subcategorías que ya tienen donaciones o necesidades, en orden alfabético. */
    public List<String> subcategorias() {
        Object respuesta = api.leer(donaciones + "/publico/subcategorias");
        return respuesta instanceof List<?> lista ? lista.stream().map(String::valueOf).toList() : List.of();
    }

    public Map<String, Object> candidatos(UUID donacionId) {
        return api.objeto(donaciones + "/donaciones/{id}/candidatos", donacionId);
    }

    public void asignar(UUID donacionId, UUID entidadId) {
        api.enviar(HttpMethod.PATCH, donaciones + "/donaciones/{id}/asignar",
                Map.of("idEntidadBeneficiaria", entidadId), donacionId);
    }

    // ── Administración ──────────────────────────────────────────────────────────
    // Las pantallas de la persona administradora muestran una página por vez:
    // los listados completos pueden ser grandes y ahí no hace falta tenerlos enteros.

    /**
     * Una página del listado, con los filtros que tengan valor. Los valores van
     * como variables de la URL para que se codifiquen (un email con "+", una
     * subcategoría con espacios).
     */
    Pagina pagina(String ruta, Map<String, Object> filtros, int numero) {
        StringBuilder url = new StringBuilder(donaciones).append(ruta).append('?');
        List<Object> valores = new ArrayList<>();
        for (Map.Entry<String, Object> filtro : filtros.entrySet()) {
            Object valor = filtro.getValue();
            if (valor instanceof java.util.Collection<?> varios) {
                // Un filtro con varios valores (Entrega 6: varias subcategorías) se repite en la URL.
                int i = 0;
                for (Object uno : varios) {
                    if (uno != null && !String.valueOf(uno).isBlank()) {
                        url.append(filtro.getKey()).append("={").append(filtro.getKey()).append(i++).append("}&");
                        valores.add(String.valueOf(uno).strip());
                    }
                }
                continue;
            }
            if (valor == null || valor instanceof String texto && texto.isBlank()) {
                continue;
            }
            url.append(filtro.getKey()).append("={").append(filtro.getKey()).append("}&");
            valores.add(valor instanceof String texto ? texto.strip() : valor);
        }
        url.append("page=").append(Math.max(PRIMERA_PAGINA, numero)).append("&size=").append(TAMANIO_ADMINISTRACION);
        return Pagina.desde(api.objeto(url.toString(), valores.toArray()));
    }

    /** Filtros posibles: estado, categoria, subcategoria, desde, hasta y vencidas (ver GET /donaciones). */
    public Pagina paginaDeDonaciones(Map<String, Object> filtros, int numero) {
        return pagina("/donaciones", filtros, numero);
    }

    public Pagina paginaDeDonantes(String estado, String email, int numero) {
        Map<String, Object> filtros = new HashMap<>();
        filtros.put("estado", estado);
        filtros.put("email", email);
        return pagina("/donantes", filtros, numero);
    }

    public Pagina paginaDeEntidades(String email, int numero) {
        Map<String, Object> filtros = new HashMap<>();
        filtros.put("email", email);
        return pagina("/entidades", filtros, numero);
    }

    public List<Map<String, Object>> donacionesPorEstado(String estado) {
        return paginado(donaciones + "/donaciones?estado=" + estado);
    }

    /** Donaciones con entidad asignada que todavía no se mandaron a logística. */
    public List<Map<String, Object>> donacionesParaDespachar() {
        return paginado(donaciones + "/donaciones?estado=ASIGNACION_REALIZADA");
    }

    /** Resultado del matchmaking nocturno: donaciones en depósito con sus entidades sugeridas. */
    public List<Map<String, Object>> candidatosPendientes() {
        return api.lista(donaciones + "/donaciones/candidatos");
    }

    public void cambiarEstado(UUID donacionId, String estado, String justificacion) {
        api.enviar(HttpMethod.PATCH, donaciones + "/donaciones/{id}/estado",
                conJustificacion(estado, justificacion), donacionId);
    }

    /** proveedor: DONATRACK, EXTERNA, o null para que el broker elija. */
    public void despachar(List<UUID> donacionIds, String proveedor) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("idsDonaciones", donacionIds);
        cuerpo.put("proveedor", proveedor == null || proveedor.isBlank() ? null : proveedor);
        api.enviar(HttpMethod.POST, donaciones + "/donaciones/envios", cuerpo);
    }

    /**
     * Baja lógica: la donación queda guardada pero deja de aparecer en los listados.
     * Entrega 7: con motivo, que el servicio exige y guarda.
     */
    public void darDeBajaDonacion(UUID donacionId, String motivo) {
        api.enviar(HttpMethod.POST, donaciones + "/donaciones/{id}/baja", Map.of("motivo", motivo), donacionId);
    }

    /**
     * Entrega 7: corrige los datos de una donación en depósito (subcategoría y bienes).
     * cuerpo: {"bienes": [...], "motivo": "..."}.
     */
    public void corregirDonacion(UUID donacionId, Map<String, Object> cuerpo) {
        api.enviar(HttpMethod.PUT, donaciones + "/donaciones/{id}/datos", cuerpo, donacionId);
        olvidarCatalogo();
    }

    // ── Catálogo de subcategorías ───────────────────────────────────────────────
    // Lo que se ofrece para elegir al donar, al corregir y al cargar necesidades. Lo que
    // una persona donante o una entidad escribe con "Otro" queda propuesto hasta que la
    // administración lo apruebe o lo unifique con una existente; lo que escribe la
    // administración se agrega directo. Por eso, después de guardar algo, se vuelve a pedir.

    /**
     * Las subcategorías para elegir de cada categoría (código → nombres, en orden
     * alfabético), de GET /publico/categorias. Se pide de nuevo cada 30 segundos o
     * después de guardar una donación, una corrección o una necesidad.
     *
     * @throws RuntimeException si el servicio no responde y nunca se pudo leer
     */
    public Map<String, List<String>> opcionesDeSubcategorias() {
        Map<String, List<String>> leido = catalogo;
        if (leido != null && catalogoLeido.plus(VIGENCIA_DEL_CATALOGO).isAfter(Instant.now())) {
            return leido;
        }
        try {
            Map<String, List<String>> nuevo = new LinkedHashMap<>();
            for (Map<String, Object> categoria : api.lista(donaciones + "/publico/categorias")) {
                Object opciones = categoria.get("opciones");
                nuevo.put(Mapas.texto(categoria, "codigo"), opciones instanceof List<?> nombres
                        ? nombres.stream().map(String::valueOf).toList() : List.of());
            }
            catalogo = Map.copyOf(nuevo);
            catalogoLeido = Instant.now();
            return catalogo;
        } catch (RuntimeException e) {
            if (leido == null) {
                throw e;
            }
            // Sin servicio se sigue con lo último leído, y se reintenta en 30 segundos.
            catalogoLeido = Instant.now();
            return leido;
        }
    }

    /** Para que la próxima pantalla vea una subcategoría recién agregada. */
    public void olvidarCatalogo() {
        catalogoLeido = Instant.MIN;
    }

    /** Administración: las subcategorías del catálogo, con cuántas donaciones usan cada una. */
    public List<Map<String, Object>> subcategoriasDelCatalogo() {
        return api.lista(donaciones + "/subcategorias");
    }

    /** Administración: deja de ofrecerla. Las donaciones que ya la usan no cambian. */
    public void borrarSubcategoria(long id) {
        api.enviar(HttpMethod.DELETE, donaciones + "/subcategorias/{id}", null, id);
        olvidarCatalogo();
    }

    /** Administración: las propuestas que esperan una decisión, con cuántas donaciones y necesidades las usan. */
    public List<Map<String, Object>> propuestasDeSubcategorias() {
        return api.lista(donaciones + "/subcategorias/propuestas");
    }

    /** Administración: la propuesta pasa a la lista. */
    public void aprobarSubcategoria(long id) {
        api.enviar(HttpMethod.POST, donaciones + "/subcategorias/{id}/aprobar", null, id);
        olvidarCatalogo();
    }

    /**
     * Administración: es la misma que esa existente. Sus donaciones y necesidades pasan
     * a la existente. Devuelve cuántas cambiaron (donaciones, necesidades).
     */
    public Map<String, Object> unificarSubcategoria(long id, String existente) {
        Map<String, Object> resultado = api.crear(donaciones + "/subcategorias/" + id + "/unificar",
                Map.of("subcategoria", existente));
        olvidarCatalogo();
        return resultado;
    }

    public void cambiarEstadoDonante(UUID donanteId, String estado, String justificacion) {
        api.enviar(HttpMethod.PATCH, donaciones + "/donantes/{id}/estado",
                conJustificacion(estado, justificacion), donanteId);
    }

    public void eliminarDonante(UUID donanteId) {
        api.enviar(HttpMethod.DELETE, donaciones + "/donantes/{id}", null, donanteId);
    }

    public void eliminarEntidad(UUID entidadId) {
        api.enviar(HttpMethod.DELETE, donaciones + "/entidades/{id}", null, entidadId);
    }

    private static Map<String, Object> conJustificacion(String estado, String justificacion) {
        Map<String, Object> cuerpo = new HashMap<>();
        cuerpo.put("estado", estado);
        cuerpo.put("justificacion", justificacion == null || justificacion.isBlank() ? null : justificacion.strip());
        return cuerpo;
    }
}
