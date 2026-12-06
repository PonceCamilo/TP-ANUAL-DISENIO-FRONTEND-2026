package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.comun.util.Cantidades;
import ar.utn.donatrack.frontend.donaciones.services.Categorias;
import java.util.LinkedHashMap;
import java.util.Map;

/** Campos y validaciones comunes al registro de necesidades por entidad y administracion. */
final class FormularioNecesidad {
    private FormularioNecesidad() {}

    static Map<String, Object> cuerpo(String nombre, String descripcion, String subcategoria,
            String subcategoriaOtra, String cantidadObjetivo, String tipo, String periodo, String unidad,
            String subtipo, String subtipoOtro) {
        String elegido = new ar.utn.donatrack.frontend.donaciones.services.Subtipos().resolver(subcategoria, subtipo, subtipoOtro);
        Map<String, Object> cuerpo = cuerpo(nombre, descripcion, subcategoria, subcategoriaOtra, cantidadObjetivo, tipo, periodo, unidad);
        if (elegido != null) {
            cuerpo.put("subcategoria", elegido);
            // Igual que al donar: una subcategoría nueva queda en el catálogo, en esta categoría.
            boolean esOtroTipo = "Otro".equals(subcategoria);
            cuerpo.put("categoria", new Categorias().de(esOtroTipo ? subcategoriaOtra : subcategoria).codigo());
        }
        return cuerpo;
    }

    static Map<String, Object> cuerpo(String nombre, String descripcion, String subcategoria,
            String subcategoriaOtra, String cantidadObjetivo, String tipo, String periodo, String unidad) {
        // Mismos tipos que elige el donante: el back cruza la necesidad con la
        // donación comparando estas subcategorías.
        boolean esOtroTipo = "Otro".equals(subcategoria);
        if (esOtroTipo && (subcategoriaOtra == null || subcategoriaOtra.isBlank())) {
            throw new IllegalArgumentException("Indicá qué categoría necesitás al elegir Otro.");
        }
        String unidadElegida = unidad == null || unidad.isBlank() ? Categorias.UNIDADES : unidad.strip();
        String unidadIncoherente = new Categorias().errorDeUnidad(esOtroTipo ? subcategoriaOtra : subcategoria, unidadElegida);
        if (unidadIncoherente != null) {
            throw new IllegalArgumentException(unidadIncoherente);
        }
        // Entrega 7: 12,5 litros sí; 2,5 camperas no (lo que va en unidades se pide entero).
        String cantidadInvalida = Cantidades.error(cantidadObjetivo, unidadElegida);
        if (cantidadInvalida != null) {
            throw new IllegalArgumentException(cantidadInvalida.substring(0, 1).toUpperCase() + cantidadInvalida.substring(1));
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("tipo", "RECURRENTE".equals(tipo) ? "RECURRENTE" : "EXTRAORDINARIA");
        cuerpo.put("nombre", nombre.trim());
        cuerpo.put("descripcion", descripcion == null ? "" : descripcion.trim());
        cuerpo.put("subcategoria", esOtroTipo ? subcategoriaOtra.trim() : subcategoria.trim());
        cuerpo.put("cantidadObjetivo", Cantidades.leer(cantidadObjetivo));
        // Entrega 6: en qué se mide (las mismas unidades que elige quien dona).
        cuerpo.put("unidad", unidadElegida);
        if ("RECURRENTE".equals(tipo)) {
            cuerpo.put("periodo", periodo == null || periodo.isBlank() ? "MENSUAL" : periodo);
        }
        return cuerpo;
    }
}
