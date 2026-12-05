package ar.utn.donatrack.frontend.donaciones.services;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** El mismo catálogo de subcategorías para donar y para registrar necesidades. */
@Component("subtipos")
public class Subtipos {
    private static final Map<String, List<String>> OPCIONES = Map.of(
            "Alimentos", List.of("Arroz", "Harina", "Huevos", "Polenta", "Carne", "Otro"),
            "Bebidas", List.of("Leches", "Aguas", "Gaseosas", "Jugos", "Otro"),
            "Medicamentos", List.of("Analgésicos", "Antiinflamatorios", "Antihistamínicos", "Antisépticos", "Otro"),
            "Abrigo", List.of("Remeras", "Camperas", "Buzos", "Zapatillas", "Zapatos", "Otro"),
            "Útiles escolares", List.of("Mochila", "Lápices", "Biromes", "Cartulinas", "Otro"),
            "Higiene personal", List.of("Shampoo", "Acondicionador", "Cremas", "Jabones", "Otro"),
            "Juguetes", List.of("Muñecos", "Pelotas", "Rompecabezas", "Juegos de mesa", "Bloques de construcción", "Otro"),
            "Muebles", List.of("Sillas", "Mesas", "Camas", "Armarios", "Cajoneras", "Bibliotecas", "Otro"),
            "Otro", List.of("Otro"));

    public List<String> para(String tipo) {
        if (tipo == null || tipo.isBlank()) return List.of();
        if (OPCIONES.containsKey(tipo)) return OPCIONES.get(tipo);
        // Una subcategoría guardada anteriormente también se puede corregir.
        return List.of(tipo, "Otro");
    }

    public String resolver(String tipo, String subtipo, String otro) {
        // Compatibilidad con pedidos anteriores al selector de subtipos.
        if (subtipo == null) return null;
        if (subtipo.isBlank()) throw new IllegalArgumentException("Elegí la subcategoría.");
        if (!para(tipo).contains(subtipo)) throw new IllegalArgumentException("La subcategoría no corresponde a la categoría elegida.");
        if (!"Otro".equals(subtipo)) return subtipo;
        if (otro == null || otro.isBlank()) throw new IllegalArgumentException("Indicá qué subcategoría es al elegir Otro.");
        if (otro.strip().length() > 60) throw new IllegalArgumentException("La subcategoría puede tener hasta 60 caracteres.");
        return otro.strip();
    }

    public String tipoDe(String subtipo) {
        if (subtipo == null || "Otro".equals(subtipo)) return null;
        return OPCIONES.entrySet().stream()
                .filter(e -> e.getValue().stream().filter(s -> !"Otro".equals(s))
                        .anyMatch(s -> Categorias.normalizar(s).equals(Categorias.normalizar(subtipo))))
                .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    public String nombreDe(String tipo, String subtipo) {
        return para(tipo).stream().filter(s -> Categorias.normalizar(s).equals(Categorias.normalizar(subtipo)))
                .findFirst().orElse(subtipo);
    }
}
