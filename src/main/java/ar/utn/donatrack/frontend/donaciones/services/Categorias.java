package ar.utn.donatrack.frontend.donaciones.services;

import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Las categorías de servicio-donaciones (GET /publico/categorias): agrupan las
 * subcategorías, dicen qué tipo de bien es cada una y en qué se mide. Los alimentos,
 * las bebidas y los medicamentos son perecederos (piden fecha de vencimiento), la
 * higiene no pide nada (solo productos sin abrir) y el resto pide si es nuevo o usado.
 * Los alimentos en kilos, las bebidas y otros líquidos en litros, el resto en unidades.
 *
 * Es una copia del catálogo del back para armar los formularios (qué campos mostrar y
 * qué unidad usar según el tipo elegido) y el filtro por categoría sin pedirlo en cada
 * pantalla. El back es el que decide: si esta copia quedara vieja, el servicio rechaza
 * la donación con su propio mensaje y el formulario lo muestra.
 *
 * Se usa desde las plantillas como @categorias.
 */
@Component("categorias")
public class Categorias {

    public static final String KG = "kg";
    public static final String LITROS = "litros";
    public static final String UNIDADES = "unidades";

    /** Los tipos de bien del back: definen qué dato propio lleva cada bien. */
    public static final String PERECIBLE = "PERECIBLE";
    public static final String CON_ESTADO = "CON_ESTADO";
    public static final String GENERICO = "GENERICO";

    /** Las unidades que se ofrecen, con su nombre para mostrar. */
    public static final Map<String, String> UNIDADES_DEL_SISTEMA = orden(
            UNIDADES, "Unidades", KG, "Kilos", LITROS, "Litros");

    public record Categoria(String codigo, String nombre, String tipoDeBien, List<String> unidades,
                            Set<String> subcategorias) {

        public boolean admite(String unidad) {
            return unidad != null && unidades.contains(unidad.strip());
        }

        /** "kilos", "litros", "unidades, kilos o litros": para los mensajes. */
        public String unidadesEnTexto() {
            List<String> nombres = unidades.stream().map(u -> UNIDADES_DEL_SISTEMA.get(u).toLowerCase(Locale.ROOT)).toList();
            return nombres.size() == 1 ? nombres.get(0)
                    : String.join(", ", nombres.subList(0, nombres.size() - 1)) + " o " + nombres.get(nombres.size() - 1);
        }

        public boolean esOtros() {
            return "OTROS".equals(codigo);
        }
    }

    private static final List<Categoria> TODAS = List.of(
            categoria("ALIMENTOS", "Alimentos", PERECIBLE, List.of(KG),
                    "alimentos", "alimento", "alimentos no perecederos", "comida", "mercaderia", "arroz", "fideos",
                    "fideos secos", "harina", "azucar", "yerba", "legumbres", "lentejas", "porotos", "polenta",
                    "conservas", "enlatados", "galletitas", "cereales", "carne", "verduras", "frutas", "huevos"),
            categoria("BEBIDAS", "Bebidas y líquidos", PERECIBLE, List.of(LITROS),
                    "bebidas", "bebida", "liquidos", "agua", "leche", "aceite", "jugo", "jugos", "gaseosa", "gaseosas", "leches", "aguas"),
            categoria("MEDICAMENTOS", "Medicamentos", PERECIBLE, List.of(UNIDADES),
                    "medicamentos", "medicamento", "remedios", "analgesicos", "antiinflamatorios", "antihistaminicos", "antisepticos"),
            categoria("ROPA", "Ropa y abrigo", CON_ESTADO, List.of(UNIDADES),
                    "abrigo", "ropa", "ropa de abrigo", "vestimenta", "prendas", "remeras", "pantalones", "camperas",
                    "buzos", "medias", "calzado", "zapatillas", "zapatos", "frazadas", "mantas", "ropa de cama"),
            categoria("UTILES_ESCOLARES", "Útiles escolares", CON_ESTADO, List.of(UNIDADES),
                    "utiles escolares", "utiles", "cuadernos", "lapices", "mochilas", "libros", "mochila", "biromes", "cartulinas"),
            categoria("HIGIENE", "Higiene personal", GENERICO, List.of(UNIDADES),
                    "higiene personal", "higiene", "jabon", "shampoo", "pasta dental", "panales", "toallitas", "limpieza", "acondicionador", "cremas", "jabones"),
            categoria("JUGUETES", "Juguetes", CON_ESTADO, List.of(UNIDADES),
                    "juguetes", "juegos", "pelotas", "munecos", "rompecabezas", "juegos de mesa", "bloques de construccion"),
            categoria("MUEBLES", "Muebles", CON_ESTADO, List.of(UNIDADES),
                    "muebles", "mobiliario", "sillas", "mesas", "camas", "colchones", "armarios", "cajoneras", "bibliotecas"),
            categoria("OTROS", "Otros", CON_ESTADO, List.of(UNIDADES, KG, LITROS)));

    private static final Categoria OTROS = TODAS.get(TODAS.size() - 1);

    /**
     * Un tipo para elegir en los formularios de donación y de necesidad. El valor es la
     * subcategoría que se manda al servicio (y con la que se cruzan donaciones y
     * necesidades); "Otro" pide escribirla. Trae el tipo de bien y las unidades de su
     * categoría para que el formulario muestre solo los campos que corresponden.
     */
    public record Tipo(String valor, String etiqueta, String icono, String tipoDeBien, String unidades) {
    }

    private static final List<Tipo> TIPOS = Stream.of(
                    new String[]{"Alimentos", "Alimentos", "food"},
                    new String[]{"Bebidas", "Bebidas y líquidos", "bottle"},
                    new String[]{"Medicamentos", "Medicamentos", "pill"},
                    new String[]{"Abrigo", "Ropa y abrigo", "shirt"},
                    new String[]{"Útiles escolares", "Útiles escolares", "book"},
                    new String[]{"Higiene personal", "Higiene personal", "drop"},
                    new String[]{"Juguetes", "Juguetes", "star"},
                    new String[]{"Muebles", "Muebles", "sofa"},
                    new String[]{"Otro", "Otro", "dots"})
            .map(t -> {
                Categoria categoria = "Otro".equals(t[0]) ? OTROS
                        : TODAS.stream().filter(c -> c.subcategorias().contains(normalizar(t[0]))).findFirst().orElse(OTROS);
                return new Tipo(t[0], t[1], t[2], categoria.tipoDeBien(), String.join(",", categoria.unidades()));
            })
            .toList();

    public List<Categoria> todas() {
        return TODAS;
    }

    /** Los tipos de los formularios, en el orden en que se muestran. */
    public List<Tipo> tipos() {
        return TIPOS;
    }

    /**
     * Entrega 7: el tipo del formulario que corresponde a una subcategoría guardada
     * ("abrigo" → "Abrigo"), o null si no es ninguno de los botones (una cargada como
     * "Otro", o con otro nombre, como "Arroz").
     */
    public String valorDeTipo(String subcategoria) {
        String buscada = normalizar(subcategoria);
        if (buscada.isEmpty()) {
            return null;
        }
        return TIPOS.stream().map(Tipo::valor).filter(valor -> !"Otro".equals(valor))
                .filter(valor -> normalizar(valor).equals(buscada)).findFirst().orElse(null);
    }

    /**
     * Entrega 7: los tipos para corregir una donación. Si su subcategoría no es ninguno
     * de los botones ("Arroz", "Equipo de pesca"), va primero como un botón más, con los
     * datos de su categoría: así se puede corregir la cantidad sin cambiarle el tipo.
     */
    public List<Tipo> tiposPara(String subcategoria) {
        if (subcategoria == null || subcategoria.isBlank() || valorDeTipo(subcategoria) != null) {
            return TIPOS;
        }
        Categoria categoria = de(subcategoria);
        List<Tipo> tipos = new java.util.ArrayList<>();
        tipos.add(new Tipo(subcategoria.strip(), subcategoria.strip(), "box", categoria.tipoDeBien(),
                String.join(",", categoria.unidades())));
        tipos.addAll(TIPOS);
        return tipos;
    }

    /** La categoría de una subcategoría escrita como sea (sin acentos ni mayúsculas). Desconocida: Otros. */
    public Categoria de(String subcategoria) {
        String buscada = normalizar(subcategoria);
        return TODAS.stream().filter(c -> c.subcategorias().contains(buscada)).findFirst().orElse(OTROS);
    }

    /** Por código (ALIMENTOS). Null si no existe. */
    /**
     * El valor del botón de tipo de una categoría del servicio (BEBIDAS → "Bebidas",
     * ROPA → "Abrigo", OTROS → "Otro"), o null si no hay ninguno.
     */
    public String valorDeCodigo(String codigo) {
        return TIPOS.stream().map(Tipo::valor)
                .filter(valor -> de(valor).codigo().equalsIgnoreCase(codigo == null ? "" : codigo.strip()))
                .findFirst().orElse(null);
    }

    public Categoria porCodigo(String codigo) {
        return TODAS.stream().filter(c -> c.codigo().equalsIgnoreCase(codigo == null ? "" : codigo.strip()))
                .findFirst().orElse(null);
    }

    /** Las unidades de la subcategoría separadas por coma, para el atributo data-unidades de los formularios. */
    public String unidadesDe(String subcategoria) {
        return String.join(",", de(subcategoria).unidades());
    }

    /** PERECIBLE, CON_ESTADO o GENERICO: qué dato propio pide la subcategoría elegida. */
    public String tipoDeBienDe(String subcategoria) {
        return "Otro".equals(subcategoria) ? OTROS.tipoDeBien() : de(subcategoria).tipoDeBien();
    }

    /**
     * Si la subcategoría tiene una sola unidad posible, cómo se escribe al lado de la
     * cantidad ("en kilos"). Null si se elige (Otro) o si todavía no se eligió nada.
     */
    public String unidadFijaEnTexto(String subcategoria) {
        if (subcategoria == null || subcategoria.isBlank() || "Otro".equals(subcategoria)) {
            return null;
        }
        Categoria categoria = de(subcategoria);
        return categoria.unidades().size() == 1 ? "en " + categoria.unidadesEnTexto() : null;
    }

    /**
     * El mensaje si la unidad no va con lo que se eligió, o null si está bien.
     * Ej.: "Las remeras se miden en unidades." / "Ropa y abrigo se mide en unidades, no en litros."
     */
    public String errorDeUnidad(String subcategoria, String unidad) {
        Categoria categoria = de(subcategoria);
        if (categoria.admite(unidad)) {
            return null;
        }
        String nombreUnidad = UNIDADES_DEL_SISTEMA.getOrDefault(unidad == null ? "" : unidad.strip(), unidad);
        return categoria.nombre() + " se mide en " + categoria.unidadesEnTexto()
                + (nombreUnidad == null || nombreUnidad.isBlank() ? "." : ", no en " + nombreUnidad.toLowerCase(Locale.ROOT) + ".");
    }

    public Map<String, String> unidades() {
        return UNIDADES_DEL_SISTEMA;
    }

    /** Muestra el texto guardado por la API, sin deducir una categoría. */
    public String subtipoVisible(String subcategoria) {
        return subcategoria == null || subcategoria.isBlank() ? "Sin especificar" : subcategoria.strip();
    }

    /**
     * La subcategoría de una donación o necesidad como la devuelve el servicio. Si la
     * escribió una persona donante o una entidad con "Otro" y la administración todavía
     * no decidió (subcategoriaPropuesta), se muestra así: "Otro: Agua de coco (propuesta)".
     */
    public String subcategoriaDe(java.util.Map<String, Object> item) {
        if (item == null) {
            return subtipoVisible(null);
        }
        Object subcategoria = item.get("subcategoria");
        String texto = subtipoVisible(subcategoria == null ? null : subcategoria.toString());
        return Boolean.TRUE.equals(item.get("subcategoriaPropuesta")) ? "Otro: " + texto + " (propuesta)" : texto;
    }

    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return sinAcentos.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static Categoria categoria(String codigo, String nombre, String tipoDeBien, List<String> unidades,
                                       String... subcategorias) {
        return new Categoria(codigo, nombre, tipoDeBien, unidades,
                Stream.of(subcategorias).map(Categorias::normalizar).collect(Collectors.toUnmodifiableSet()));
    }

    private static Map<String, String> orden(String... claveValor) {
        Map<String, String> mapa = new LinkedHashMap<>();
        for (int i = 0; i < claveValor.length; i += 2) {
            mapa.put(claveValor[i], claveValor[i + 1]);
        }
        return java.util.Collections.unmodifiableMap(mapa);
    }
}
