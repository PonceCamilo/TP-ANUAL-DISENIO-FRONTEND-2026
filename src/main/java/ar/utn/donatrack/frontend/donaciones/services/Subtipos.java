package ar.utn.donatrack.frontend.donaciones.services;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Las subcategorías para elegir dentro de cada tipo, al donar, al corregir una donación
 * y al registrar necesidades. Se usa desde las plantillas como @subtipos.
 *
 * Salen del catálogo de servicio-donaciones (GET /publico/categorias). Si una persona
 * donante o una entidad elige "Otro" y escribe la subcategoría, queda propuesta: la
 * administración decide si la suma a la lista o la unifica con una existente. Lo que
 * escribe la administración se agrega directo. Si el servicio no responde, se ofrecen
 * las de siempre (PREDETERMINADAS).
 */
@Component("subtipos")
public class Subtipos {

    private static final Logger log = LoggerFactory.getLogger(Subtipos.class);
    private static final Categorias CATEGORIAS = new Categorias();
    private static final String OTRO = "Otro";

    /** Las de siempre, por código de categoría: si el servicio no responde, o en los tests. */
    static final Map<String, List<String>> PREDETERMINADAS = Map.of(
            "ALIMENTOS", List.of("Arroz", "Carne", "Harina", "Huevos", "Polenta"),
            "BEBIDAS", List.of("Aguas", "Gaseosas", "Jugos", "Leches"),
            "MEDICAMENTOS", List.of("Analgésicos", "Antihistamínicos", "Antiinflamatorios", "Antisépticos"),
            "ROPA", List.of("Buzos", "Camperas", "Remeras", "Zapatillas", "Zapatos"),
            "UTILES_ESCOLARES", List.of("Biromes", "Cartulinas", "Lápices", "Mochila"),
            "HIGIENE", List.of("Acondicionador", "Cremas", "Jabones", "Shampoo"),
            "JUGUETES", List.of("Bloques de construcción", "Juegos de mesa", "Muñecos", "Pelotas", "Rompecabezas"),
            "MUEBLES", List.of("Armarios", "Bibliotecas", "Cajoneras", "Camas", "Mesas", "Sillas"),
            "OTROS", List.of());

    private final DonacionesApi api;

    /** Con las de siempre, sin servicio (tests y validaciones que no dependen del catálogo). */
    public Subtipos() {
        this(null);
    }

    @Autowired
    public Subtipos(DonacionesApi api) {
        this.api = api;
    }

    /**
     * Las opciones de un tipo (el valor de su botón: "Bebidas", "Abrigo", "Otro"), en
     * orden alfabético y con "Otro" al final para escribir una nueva. Un tipo que no es
     * un botón (una subcategoría guardada antes de que existieran) se ofrece tal cual.
     */
    public List<String> para(String tipo) {
        if (tipo == null || tipo.isBlank()) return List.of();
        String codigo = codigoDelTipo(tipo);
        if (codigo == null) {
            // Una subcategoría guardada anteriormente también se puede corregir.
            return List.of(tipo.strip(), OTRO);
        }
        List<String> opciones = new ArrayList<>(catalogo().getOrDefault(codigo, List.of()));
        opciones.add(OTRO);
        return opciones;
    }

    /**
     * Las que se ofrecen en una categoría (por su código, "BEBIDAS"), sin "Otro": con
     * cuáles se puede unificar una propuesta.
     */
    public List<String> deCategoria(String codigo) {
        return catalogo().getOrDefault(codigo, List.of());
    }

    /**
     * La opción de ese tipo que es la subcategoría guardada (sin distinguir mayúsculas
     * ni acentos), si sigue en la lista.
     */
    public Optional<String> opcionIgualA(String tipo, String subcategoria) {
        String buscada = Categorias.normalizar(subcategoria);
        return para(tipo).stream().filter(s -> !OTRO.equals(s))
                .filter(s -> Categorias.normalizar(s).equals(buscada)).findFirst();
    }

    /**
     * Lo que se eligió: la subcategoría de la lista o, con "Otro", lo que se escribió.
     * No hace falta que esté en la lista (puede haberse agregado recién); sí se rechaza
     * una que se sabe de otro tipo, como Camperas dentro de Alimentos. El servicio
     * vuelve a controlar con su catálogo completo.
     *
     * @return null si el formulario no trae subtipo (pedidos anteriores al selector)
     */
    public String resolver(String tipo, String subtipo, String otro) {
        // Compatibilidad con pedidos anteriores al selector de subtipos.
        if (subtipo == null) return null;
        if (subtipo.isBlank()) throw new IllegalArgumentException("Elegí la subcategoría.");
        if (!OTRO.equals(subtipo)) {
            if (esDeOtroTipo(tipo, subtipo)) {
                throw new IllegalArgumentException("La subcategoría no corresponde a la categoría elegida.");
            }
            return subtipo.strip();
        }
        if (otro == null || otro.isBlank()) throw new IllegalArgumentException("Indicá qué subcategoría es al elegir Otro.");
        if (otro.strip().length() > 60) throw new IllegalArgumentException("La subcategoría puede tener hasta 60 caracteres.");
        if (esDeOtroTipo(tipo, otro)) {
            throw new IllegalArgumentException("«" + otro.strip() + "» es de " + CATEGORIAS.de(otro).nombre()
                    + ": elegí esa categoría y buscala en la lista.");
        }
        return otro.strip();
    }

    /** El código de categoría de un tipo que es un botón (Bebidas → BEBIDAS), o null. */
    private static String codigoDelTipo(String tipo) {
        boolean esBoton = CATEGORIAS.tipos().stream().anyMatch(t -> t.valor().equals(tipo.strip()));
        return esBoton ? CATEGORIAS.de(tipo).codigo() : null;
    }

    /** Si la copia del catálogo dice que esa subcategoría es de otra categoría que la del tipo. */
    private static boolean esDeOtroTipo(String tipo, String subcategoria) {
        Categorias.Categoria suya = CATEGORIAS.de(subcategoria);
        return !suya.esOtros() && !suya.codigo().equals(CATEGORIAS.de(tipo).codigo());
    }

    private Map<String, List<String>> catalogo() {
        if (api == null) return PREDETERMINADAS;
        try {
            Map<String, List<String>> leido = api.opcionesDeSubcategorias();
            return leido.isEmpty() ? PREDETERMINADAS : leido;
        } catch (RuntimeException e) {
            log.warn("No se pudo leer el catálogo de subcategorías; se ofrecen las de siempre: {}", e.getMessage());
            return PREDETERMINADAS;
        }
    }
}
