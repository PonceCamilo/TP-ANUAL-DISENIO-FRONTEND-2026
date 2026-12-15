package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import ar.utn.donatrack.frontend.comun.util.Cantidades;
import ar.utn.donatrack.frontend.comun.util.Etiquetas;
import ar.utn.donatrack.frontend.comun.util.Mapas;
import ar.utn.donatrack.frontend.donaciones.services.Candidatos;
import ar.utn.donatrack.frontend.donaciones.services.Categorias;
import ar.utn.donatrack.frontend.donaciones.services.DonacionesApi;
import ar.utn.donatrack.frontend.donaciones.services.Pagina;
import ar.utn.donatrack.frontend.donaciones.services.Subtipos;
import ar.utn.donatrack.frontend.donaciones.services.Necesidades;
import ar.utn.donatrack.frontend.donaciones.services.Transiciones;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import static ar.utn.donatrack.frontend.donaciones.controller.Administracion.error;
import static ar.utn.donatrack.frontend.donaciones.controller.Administracion.exito;

/**
 * Pantallas de la persona administradora sobre las donaciones: listado con
 * filtros, detalle con cambios de estado y baja, elección de la entidad según
 * los algoritmos, despacho a logística y alta de una donación a nombre de un
 * donante (requerimientos 15, 16 y 17).
 */
@Controller
@RequestMapping("/admin/donaciones")
public class AdminDonacionesController {

    static final String LISTADO = "/admin/donaciones";

    private final DonacionesApi api;
    private final Categorias categorias = new Categorias();
    private final Subtipos subtipos;

    public AdminDonacionesController(DonacionesApi api) {
        this.api = api;
        this.subtipos = new Subtipos(api);
    }

    @GetMapping
    public String listado(@RequestParam(required = false) String estado,
                          @RequestParam(required = false) String categoria,
                          @RequestParam(required = false) String desde,
                          @RequestParam(required = false) String hasta,
                          @RequestParam(defaultValue = "false") boolean vencidas,
                          @RequestParam(defaultValue = "1") int page,
                          Model model) {
        LocalDate fechaDesde = Administracion.fecha(desde);
        LocalDate fechaHasta = Administracion.fecha(hasta);
        String aviso = null;
        if (!Administracion.vacio(desde) && fechaDesde == null || !Administracion.vacio(hasta) && fechaHasta == null) {
            aviso = "Una de las fechas no es válida: la lista se muestra sin ese filtro.";
        } else if (fechaDesde != null && fechaHasta != null && fechaDesde.isAfter(fechaHasta)) {
            aviso = "La fecha \"desde\" es posterior a \"hasta\": la lista se muestra sin rango de fechas.";
            fechaDesde = null;
            fechaHasta = null;
        }

        Map<String, Object> filtros = new LinkedHashMap<>();
        filtros.put("estado", estado);
        // Categorías fijas (Alimentos, Ropa y abrigo…): juntan todas las subcategorías cargadas.
        Categorias.Categoria elegida = categorias.porCodigo(categoria);
        filtros.put("categoria", elegida == null ? null : elegida.codigo());
        filtros.put("desde", fechaDesde);
        filtros.put("hasta", fechaHasta);
        filtros.put("vencidas", vencidas ? Boolean.TRUE : null);
        Pagina pagina = api.paginaDeDonaciones(filtros, page);

        model.addAttribute("pagina", pagina);
        model.addAttribute("filtros", filtros);
        model.addAttribute("estados", List.of("EN_DEPOSITO", "ASIGNACION_REALIZADA", "LISTA_PARA_ENTREGAR",
                "EN_TRASLADO", "ENTREGADA", "ENTREGA_FALLIDA", "VENCIDA"));
        model.addAttribute("aviso", aviso);
        model.addAttribute("hayFiltros", filtros.values().stream().anyMatch(v -> v != null && !String.valueOf(v).isBlank()));
        model.addAttribute("urlAnterior", Administracion.url(LISTADO, filtros, pagina.getNumero() - 1));
        model.addAttribute("urlSiguiente", Administracion.url(LISTADO, filtros, pagina.getNumero() + 1));
        model.addAttribute("pestania", "donaciones");
        return "donaciones/admin/donaciones";
    }

    @GetMapping("/{id}")
    public String detalle(@PathVariable UUID id, Model model) {
        Map<String, Object> donacion = api.donacion(id);
        String idDonante = Mapas.texto(donacion, "idDonante");
        String idEntidad = Mapas.texto(donacion, "idEntidadBeneficiaria");
        Map<String, Object> donante = idDonante.isBlank() ? null
                : Administracion.siExiste(() -> api.donante(UUID.fromString(idDonante)));
        Map<String, Object> entidad = idEntidad.isBlank() ? null
                : Administracion.siExiste(() -> api.entidad(UUID.fromString(idEntidad)));
        String estado = Mapas.texto(donacion, "estado");

        model.addAttribute("donacion", donacion);
        model.addAttribute("historial", Mapas.lista(donacion.get("historialEstados")));
        model.addAttribute("donante", donante);
        model.addAttribute("nombreDonante", Administracion.nombreDeDonante(donante));
        model.addAttribute("entidad", entidad);
        // Entrega 7: el cuadro "Qué sigue" separa los pasos normales de las correcciones
        // manuales (lo que avisa Logística), y Vencida aparece solo si algún bien venció.
        model.addAttribute("siguientes", Transiciones.siguientesDeDonacion(estado,
                Boolean.TRUE.equals(donacion.get("tieneBienesVencidos"))));
        model.addAttribute("correcciones", Transiciones.correccionesDeDonacion(estado));
        model.addAttribute("sePuedeRepartir", sePuedeRepartir(donacion));
        if (Boolean.TRUE.equals(donacion.get("subcategoriaPropuesta"))) {
            // Escribió una subcategoría con "Otro": la administración la aprueba o la unifica desde acá.
            Map<String, Object> propuesta = propuestaLlamada(Mapas.texto(donacion, "subcategoria"));
            model.addAttribute("propuesta", propuesta);
            model.addAttribute("existentes", propuesta == null ? List.of()
                    : subtipos.deCategoria(Mapas.texto(propuesta, "categoria")));
        }
        model.addAttribute("pestania", "donaciones");
        return "donaciones/admin/detalle";
    }

    /** La propuesta pendiente con ese nombre (sin distinguir mayúsculas ni acentos), o null. */
    private Map<String, Object> propuestaLlamada(String nombre) {
        String buscada = Categorias.normalizar(nombre);
        try {
            return api.propuestasDeSubcategorias().stream()
                    .filter(p -> Categorias.normalizar(Mapas.texto(p, "nombre")).equals(buscada))
                    .findFirst().orElse(null);
        } catch (ApiException e) {
            return null;
        }
    }

    /**
     * Repartir necesita que quede algo en la original: con varios bienes siempre se
     * puede; con uno solo, si hay más que lo mínimo que se separa (1 unidad o 0,01 kg o litros).
     */
    static boolean sePuedeRepartir(Map<String, Object> donacion) {
        if (!"EN_DEPOSITO".equals(Mapas.texto(donacion, "estado"))) {
            return false;
        }
        List<Map<String, Object>> bienes = Mapas.lista(donacion.get("bienes"));
        if (bienes.size() != 1) {
            return bienes.size() > 1;
        }
        Map<String, Object> bien = bienes.getFirst();
        BigDecimal minimo = new BigDecimal(Cantidades.paso(Mapas.texto(bien, "unidad")));
        return Cantidades.numero(bien.get("cantidad")).compareTo(minimo) > 0;
    }

    @PostMapping("/{id}/estado")
    public String cambiarEstado(@PathVariable UUID id, @RequestParam String estado,
                                @RequestParam(required = false) String justificacion, RedirectAttributes flash) {
        String volver = LISTADO + "/" + id;
        if (Transiciones.exigeJustificacion(estado) && Administracion.vacio(justificacion)) {
            return error(flash, "Para registrar una entrega fallida hay que contar qué pasó.", volver);
        }
        try {
            api.cambiarEstado(id, estado, justificacion);
        } catch (ApiException e) {
            return error(flash, e.getMessage(), volver);
        }
        return exito(flash, "La donación pasó a \"" + Etiquetas.estado(estado) + "\".", volver);
    }

    /** Entrega 7: la baja pide motivo; el servicio lo guarda con la donación. */
    @PostMapping("/{id}/eliminar")
    public String eliminar(@PathVariable UUID id, @RequestParam(required = false) String motivo,
                           RedirectAttributes flash) {
        String volver = LISTADO + "/" + id;
        if (Administracion.vacio(motivo)) {
            return error(flash, "Indicá por qué se da de baja la donación.", volver);
        }
        if (motivo.trim().length() > 500) {
            return error(flash, "El motivo puede tener hasta 500 caracteres.", volver);
        }
        try {
            api.darDeBajaDonacion(id, motivo.trim());
        } catch (ApiException e) {
            return error(flash, e.getMessage(), volver);
        }
        return exito(flash, "Dimos de baja la donación. Queda guardada con su historial y el motivo.", LISTADO);
    }

    /**
     * Entrega 7: corregir lo que se cargó mal, con la donación en el depósito (un
     * "Abrigo" que eran botellas de agua). Arranca con los datos actuales; si vuelve con
     * un error, con lo que se había escrito.
     */
    @GetMapping("/{id}/corregir")
    public String corregir(@PathVariable UUID id, Model model, RedirectAttributes flash) {
        Map<String, Object> donacion = api.donacion(id);
        if (!"EN_DEPOSITO".equals(Mapas.texto(donacion, "estado"))) {
            return error(flash, "Solo se corrigen los datos de una donación que está en el depósito.", LISTADO + "/" + id);
        }
        if (!model.containsAttribute("correccion")) {
            model.addAttribute("correccion", CorreccionDeDonacion.de(donacion, categorias, subtipos));
        }
        model.addAttribute("donacion", donacion);
        model.addAttribute("tiposDelFormulario", categorias.tiposPara(((CorreccionDeDonacion) model.getAttribute("correccion")).getSubcategoria()));
        model.addAttribute("pestania", "donaciones");
        return "donaciones/admin/corregir";
    }

    @PostMapping("/{id}/corregir")
    public String guardarCorreccion(@PathVariable UUID id, CorreccionDeDonacion correccion, RedirectAttributes flash) {
        String volver = LISTADO + "/" + id + "/corregir";
        String invalido = FormularioDonacion.validarCorreccion(correccion);
        if (invalido != null) {
            flash.addFlashAttribute("correccion", correccion);
            return error(flash, invalido, volver);
        }
        try {
            api.corregirDonacion(id, FormularioDonacion.cuerpo(correccion));
        } catch (ApiException e) {
            flash.addFlashAttribute("correccion", correccion);
            return error(flash, e.getMessage(), volver);
        }
        return exito(flash, "Corregimos los datos de la donación. La corrección queda en el historial.",
                LISTADO + "/" + id);
    }

    /**
     * Entrega 6: reparte una donación en depósito. Lo que se indica de cada bien
     * (campos cantidad_{idBien}) pasa a una donación nueva, que se asigna aparte; la
     * original se queda con el resto. Después se va a elegir la entidad de la parte nueva.
     */
    @PostMapping("/{id}/dividir")
    public String dividir(@PathVariable UUID id, @RequestParam Map<String, String> parametros,
                          RedirectAttributes flash) {
        String volver = LISTADO + "/" + id;
        // Entrega 7: de kilos y litros se separan decimales (2,25 kg). Que lo que va en
        // unidades se separe entero lo controla el servicio, que conoce la unidad de cada bien.
        Map<UUID, BigDecimal> cantidades = new LinkedHashMap<>();
        for (Map.Entry<String, String> par : parametros.entrySet()) {
            if (!par.getKey().startsWith("cantidad_") || Administracion.vacio(par.getValue())) {
                continue;
            }
            UUID idBien;
            try {
                idBien = UUID.fromString(par.getKey().substring("cantidad_".length()));
            } catch (IllegalArgumentException e) {
                continue;
            }
            BigDecimal cantidad = Cantidades.leer(par.getValue());
            if (cantidad == null) {
                return error(flash, "Revisá las cantidades: tienen que ser números.", volver + "#dividir");
            }
            if (cantidad.signum() < 0) {
                return error(flash, "Las cantidades no pueden ser negativas.", volver + "#dividir");
            }
            if (cantidad.stripTrailingZeros().scale() > Cantidades.DECIMALES) {
                return error(flash, "Las cantidades admiten hasta " + Cantidades.DECIMALES + " decimales.",
                        volver + "#dividir");
            }
            if (cantidad.signum() > 0) {
                cantidades.put(idBien, cantidad);
            }
        }
        if (cantidades.isEmpty()) {
            return error(flash, "Indicá cuánto de algún bien pasa a la otra entidad.", volver + "#dividir");
        }
        Map<String, Object> parte;
        try {
            parte = api.dividir(id, cantidades);
        } catch (ApiException e) {
            return error(flash, e.getMessage(), volver + "#dividir");
        }
        String nueva = Mapas.texto(parte, "id");
        if (nueva.isBlank()) {
            return exito(flash, "Separamos la donación en dos. La parte nueva está en depósito.", LISTADO + "/por-asignar");
        }
        return exito(flash, "Separamos esa parte en una donación nueva. Elegí a qué entidad va; "
                + "la original sigue en depósito con el resto.", LISTADO + "/" + nueva + "/candidatos");
    }

    /** Las entidades que recomienda cada algoritmo, para elegir a cuál asignarla. */
    @GetMapping("/{id}/candidatos")
    public String candidatos(@PathVariable UUID id, Model model) {
        Map<String, Object> donacion = api.donacion(id);
        Map<String, Object> respuesta = api.candidatos(id);
        List<Map<String, Object>> rankings = new ArrayList<>();
        for (Map<String, Object> ranking : Mapas.lista(respuesta.get("rankings"))) {
            Map<String, Object> conNombre = new LinkedHashMap<>(ranking);
            conNombre.put("nombre", Candidatos.nombreDelAlgoritmo(Mapas.texto(ranking, "algoritmo")));
            rankings.add(conNombre);
        }
        model.addAttribute("donacion", donacion);
        model.addAttribute("rankings", rankings);
        List<Map<String, Object>> candidatas = Candidatos.unificados(respuesta, Mapas.texto(donacion, "subcategoria"));
        for (Map<String, Object> candidata : candidatas) {
            try {
                List<Map<String, Object>> necesidades = Necesidades.de(api.entidad(UUID.fromString(Mapas.texto(candidata, "id"))));
                candidata.put("todasLasNecesidades", necesidades);
                candidata.put("necesidades", necesidades.stream()
                        .filter(n -> !Boolean.TRUE.equals(n.get("satisfecha"))
                                && Mapas.igual(Mapas.texto(n, "subcategoria"), Mapas.texto(donacion, "subcategoria")))
                        .toList());
                candidata.put("necesidadesDisponibles", true);
            } catch (ApiException e) {
                candidata.put("todasLasNecesidades", List.of());
                candidata.put("necesidadesDisponibles", false);
            }
        }
        model.addAttribute("candidatas", candidatas);
        model.addAttribute("coincidencias", Mapas.lista(respuesta.get("coincidencias")));
        model.addAttribute("asignable", "EN_DEPOSITO".equals(Mapas.texto(donacion, "estado")));
        model.addAttribute("pestania", "por-asignar");
        return "donaciones/admin/candidatos";
    }

    @PostMapping("/{id}/asignar")
    public String asignar(@PathVariable UUID id, @RequestParam UUID entidadId,
                          @RequestParam(required = false) String razonSocial, RedirectAttributes flash) {
        try {
            api.asignar(id, entidadId);
        } catch (ApiException e) {
            return error(flash, e.getMessage(), LISTADO + "/" + id + "/candidatos");
        }
        String destino = Administracion.vacio(razonSocial) ? "la entidad elegida" : razonSocial.strip();
        return exito(flash, "Asignamos la donación a " + destino + ". Ya se puede despachar a logística.",
                LISTADO + "/" + id);
    }

    /**
     * Todas las donaciones en depósito, que esperan entidad. Entrega 6: antes solo
     * aparecían las que ya tenían el cálculo nocturno, así que una donación recién
     * cargada no se podía asignar desde acá hasta el día siguiente. Ahora están todas;
     * las que tienen cálculo muestran cuántas entidades se sugirieron, y "Elegir
     * entidad" calcula los candidatos en el momento para cualquiera.
     */
    @GetMapping("/por-asignar")
    public String porAsignar(Model model) {
        Map<String, Map<String, Object>> calculadas = new LinkedHashMap<>();
        try {
            for (Map<String, Object> pendiente : api.candidatosPendientes()) {
                calculadas.put(Mapas.texto(pendiente, "idDonacion"), pendiente);
            }
        } catch (ApiException e) {
            // Sin la bandeja nocturna igual se listan: los candidatos se calculan al entrar.
        }
        List<Map<String, Object>> pendientes = new ArrayList<>();
        for (Map<String, Object> donacion : api.donacionesEnDeposito()) {
            String id = Mapas.texto(donacion, "id");
            Map<String, Object> calculo = calculadas.get(id);
            Map<String, Object> fila = new LinkedHashMap<>();
            fila.put("idDonacion", id);
            fila.put("donacion", donacion);
            fila.put("calculada", calculo != null);
            fila.put("fechaCalculo", calculo == null ? null : calculo.get("fechaCalculo"));
            fila.put("cantidadDeCandidatas", calculo == null ? 0 : Candidatos.idsDeEntidades(calculo).size());
            pendientes.add(fila);
        }
        model.addAttribute("pendientes", pendientes);
        model.addAttribute("pestania", "por-asignar");
        return "donaciones/admin/por-asignar";
    }

    /**
     * Las subcategorías que se ofrecen al donar y al cargar necesidades, por categoría,
     * con cuántas donaciones usan cada una. Las nuevas las agrega cualquiera eligiendo
     * "Otro" dentro de una categoría; acá se borran las que sobran (una repetida, como
     * "Agua" si ya estaba "Aguas": primero se corrigen sus donaciones y después se borra).
     */
    @GetMapping("/subcategorias")
    public String subcategorias(Model model) {
        Map<String, List<Map<String, Object>>> porCategoria = new LinkedHashMap<>();
        for (Map<String, Object> subcategoria : api.subcategoriasDelCatalogo()) {
            // Con cuáles se puede unificar si es una repetida: las demás de su categoría.
            Map<String, Object> fila = new LinkedHashMap<>(subcategoria);
            String nombre = Categorias.normalizar(Mapas.texto(subcategoria, "nombre"));
            fila.put("existentes", subtipos.deCategoria(Mapas.texto(subcategoria, "categoria")).stream()
                    .filter(e -> !Categorias.normalizar(e).equals(nombre)).toList());
            porCategoria.computeIfAbsent(Mapas.texto(subcategoria, "nombreCategoria"), c -> new ArrayList<>())
                    .add(fila);
        }
        model.addAttribute("porCategoria", porCategoria);
        List<Map<String, Object>> propuestas = new ArrayList<>();
        for (Map<String, Object> propuesta : api.propuestasDeSubcategorias()) {
            Map<String, Object> fila = new LinkedHashMap<>(propuesta);
            fila.put("existentes", subtipos.deCategoria(Mapas.texto(propuesta, "categoria")));
            propuestas.add(fila);
        }
        model.addAttribute("propuestas", propuestas);
        model.addAttribute("pestania", "subcategorias");
        return "donaciones/admin/subcategorias";
    }

    /** Una propuesta pasa a la lista: sus donaciones y necesidades quedan con ella. */
    @PostMapping("/subcategorias/{id}/aprobar")
    public String aprobarSubcategoria(@PathVariable long id, @RequestParam(required = false) String nombre,
                                      @RequestParam(required = false) String volver, RedirectAttributes flash) {
        String destino = volverA(volver);
        try {
            api.aprobarSubcategoria(id);
        } catch (ApiException e) {
            return error(flash, e.getMessage(), destino);
        }
        return exito(flash, "Agregamos " + nombrada(nombre) + " a la lista: desde ahora todos la pueden elegir.",
                destino);
    }

    /**
     * La propuesta (o una repetida de la lista) es la misma que una existente: sus
     * donaciones y necesidades pasan a esa, y si alguien la vuelve a escribir se cambia sola.
     */
    @PostMapping("/subcategorias/{id}/unificar")
    public String unificarSubcategoria(@PathVariable long id, @RequestParam(required = false) String nombre,
                                       @RequestParam(required = false) String existente,
                                       @RequestParam(required = false) String volver, RedirectAttributes flash) {
        String destino = volverA(volver);
        if (existente == null || existente.isBlank()) {
            return error(flash, "Elegí con cuál subcategoría de la lista es la misma.", destino);
        }
        Map<String, Object> resultado;
        try {
            resultado = api.unificarSubcategoria(id, existente.strip());
        } catch (ApiException e) {
            return error(flash, e.getMessage(), destino);
        }
        long donaciones = Cantidades.numero(resultado.get("donaciones")).longValue();
        long necesidades = Cantidades.numero(resultado.get("necesidades")).longValue();
        return exito(flash, nombrada(nombre) + " quedó como «" + existente.strip() + "»: cambiamos "
                + cuantas(donaciones, "donación", "donaciones") + " y " + cuantas(necesidades, "necesidad", "necesidades")
                + ".", destino);
    }

    /** Solo se vuelve a una pantalla de donaciones de la administración. */
    private static String volverA(String volver) {
        return volver != null && volver.startsWith(LISTADO + "/") && !volver.contains("//")
                ? volver : LISTADO + "/subcategorias";
    }

    private static String nombrada(String nombre) {
        return nombre == null || nombre.isBlank() ? "La subcategoría" : "«" + nombre.strip() + "»";
    }

    private static String cuantas(long cantidad, String singular, String plural) {
        return cantidad + " " + (cantidad == 1 ? singular : plural);
    }

    @PostMapping("/subcategorias/{id}/borrar")
    public String borrarSubcategoria(@PathVariable long id, @RequestParam(required = false) String nombre,
                                     RedirectAttributes flash) {
        String volver = LISTADO + "/subcategorias";
        try {
            api.borrarSubcategoria(id);
        } catch (ApiException e) {
            return error(flash, e.getMessage(), volver);
        }
        String cual = nombre == null || nombre.isBlank() ? "la subcategoría" : "«" + nombre.strip() + "»";
        return exito(flash, "Borramos " + cual + " de la lista. Las donaciones que ya la usan no cambian.", volver);
    }

    @GetMapping("/despachos")
    public String despachos(Model model) {
        Map<String, Map<String, Object>> entidades = porId(api.entidades());
        List<Map<String, Object>> filas = new ArrayList<>();
        for (Map<String, Object> donacion : api.donacionesParaDespachar()) {
            Map<String, Object> fila = new LinkedHashMap<>(donacion);
            Map<String, Object> entidad = entidades.get(Mapas.texto(donacion, "idEntidadBeneficiaria"));
            fila.put("razonSocial", entidad == null ? "" : Mapas.texto(entidad, "razonSocial"));
            filas.add(fila);
        }
        model.addAttribute("donaciones", filas);
        model.addAttribute("pestania", "despachos");
        return "donaciones/admin/despachos";
    }

    @PostMapping("/despachos")
    public String despachar(@RequestParam(name = "ids", required = false) List<UUID> ids,
                            @RequestParam(required = false) String proveedor, RedirectAttributes flash) {
        String volver = LISTADO + "/despachos";
        if (ids == null || ids.isEmpty()) {
            return error(flash, "Marcá al menos una donación para despachar.", volver);
        }
        try {
            api.despachar(ids, proveedor);
        } catch (ApiException e) {
            return error(flash, e.getMessage(), volver);
        }
        String cuantas = ids.size() == 1 ? "la donación" : "las " + ids.size() + " donaciones";
        return exito(flash, "Mandamos " + cuantas + " a logística. Ya están listas para entregar.", volver);
    }

    @GetMapping("/nueva")
    public String nueva(Model model) {
        var pagina = api.paginaDeDonantes(null, null, 1);
        model.addAttribute("donantes", emailsParaSeleccionar(pagina.getContenido()));
        model.addAttribute("paginaDonantes", pagina);
        model.addAttribute("pestania", "donaciones");
        return "donaciones/admin/donacion-nueva";
    }

    @GetMapping("/donantes")
    @org.springframework.web.bind.annotation.ResponseBody
    public Map<String, Object> donantesParaSeleccionar(@RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(required = false) String email) {
        var pagina = api.paginaDeDonantes(null, email == null || email.isBlank() ? null : email.strip(), page);
        return Map.of("contenido", emailsParaSeleccionar(pagina.getContenido()),
                "pagina", pagina.getNumero(), "totalPaginas", pagina.getTotalPaginas());
    }

    private static List<Map<String, Object>> emailsParaSeleccionar(List<Map<String, Object>> donantes) {
        return donantes.stream().filter(d -> !Mapas.texto(d, "email").isBlank())
                .map(d -> Map.<String, Object>of("id", d.get("id"), "email", Mapas.texto(d, "email"),
                        "estado", Mapas.texto(d, "estado"))).toList();
    }

    @PostMapping("/nueva")
    public String registrar(@RequestParam UUID idDonante,
                            @RequestParam String descripcion,
                            @RequestParam String subcategoria,
                            @RequestParam(required = false) String subcategoriaOtra,
                            @RequestParam(required = false) String detalle,
                            @RequestParam String cantidad,
                            @RequestParam String unidad,
                            @RequestParam(required = false) String esNuevo,
                            @RequestParam(required = false) String fechaVencimiento,
                            @RequestParam(required = false) String foto,
                            @RequestParam(required = false) String subtipo,
                            @RequestParam(required = false) String subtipoOtro,
                            RedirectAttributes flash) {
        String volver = LISTADO + "/nueva";
        // Las mismas reglas que el formulario de quien dona (tipo, unidad acorde, vencimiento),
        // antes de ir al servicio; el formulario recupera lo cargado y marca lo que falta.
        String invalido = FormularioDonacion.validarUnico(descripcion, subcategoria, subcategoriaOtra, detalle,
                cantidad, unidad, esNuevo, fechaVencimiento, foto, subtipo, subtipoOtro);
        if (invalido != null) {
            return error(flash, invalido, volver);
        }
        try {
            Map<String, Object> donante = api.donante(idDonante);
            if (donante == null || donante.isEmpty()) {
                return error(flash, "La persona donante seleccionada ya no está disponible. Elegí otra.", volver);
            }
            api.crearDonacion(FormularioDonacion.cuerpo(idDonante, descripcion, subcategoria, subcategoriaOtra,
                    detalle, Cantidades.leer(cantidad), unidad, esNuevo, fechaVencimiento, foto, subtipo, subtipoOtro));
        } catch (ApiException e) {
            return error(flash, e.getMessage(), volver);
        }
        return exito(flash, "Registramos la donación para la persona donante seleccionada.", LISTADO);
    }

    private static Map<String, Map<String, Object>> porId(List<Map<String, Object>> elementos) {
        return elementos.stream().collect(Collectors.toMap(
                e -> Mapas.texto(e, "id"), Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }
}
