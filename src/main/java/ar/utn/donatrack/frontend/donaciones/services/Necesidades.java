package ar.utn.donatrack.frontend.donaciones.services;

import ar.utn.donatrack.frontend.comun.util.Cantidades;
import ar.utn.donatrack.frontend.comun.util.Mapas;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Entrega 6: las necesidades de una entidad (de todas sus campañas) listas para
 * mostrar a la administración: con la unidad, cuánto recibió, cuánto falta y el
 * porcentaje de avance.
 *
 * Entrega 7: las cantidades pueden tener decimales (12,5 litros), así que se
 * calculan con BigDecimal; el porcentaje se redondea para abajo, para no mostrar
 * 100 % a una necesidad a la que todavía le falta algo.
 */
public final class Necesidades {

    private Necesidades() {}

    public static List<Map<String, Object>> de(Map<String, Object> entidad) {
        List<Map<String, Object>> filas = new ArrayList<>();
        for (Map<String, Object> campania : Mapas.lista(entidad.get("campanias"))) {
            for (Map<String, Object> necesidad : Mapas.lista(campania.get("necesidades"))) {
                filas.add(fila(entidad, campania, necesidad));
            }
        }
        return filas;
    }

    public static Map<String, Object> fila(Map<String, Object> entidad, Map<String, Object> campania,
                                    Map<String, Object> necesidad) {
        BigDecimal objetivo = Cantidades.numero(necesidad.get("cantidadObjetivo"));
        BigDecimal recibida = Cantidades.numero(necesidad.get("cantidadRecibida"));
        String unidad = Mapas.texto(necesidad, "unidad");
        Map<String, Object> fila = new LinkedHashMap<>();
        fila.put("idEntidad", Mapas.texto(entidad, "id"));
        fila.put("razonSocial", Mapas.texto(entidad, "razonSocial"));
        fila.put("campania", Mapas.texto(campania, "descripcionGeneral"));
        fila.put("nombre", Mapas.texto(necesidad, "nombre"));
        fila.put("descripcion", Mapas.texto(necesidad, "descripcion"));
        fila.put("subcategoria", Mapas.texto(necesidad, "subcategoria"));
        fila.put("tipo", "RECURRENTE".equals(Mapas.texto(necesidad, "tipo")) ? "Recurrente" : "Extraordinaria");
        fila.put("unidad", unidad.isBlank() ? "unidades" : unidad);
        fila.put("objetivo", objetivo);
        fila.put("recibida", recibida);
        fila.put("falta", objetivo.subtract(recibida).max(BigDecimal.ZERO));
        fila.put("porcentaje", porcentaje(recibida, objetivo));
        fila.put("satisfecha", Boolean.TRUE.equals(necesidad.get("satisfecha")));
        return fila;
    }

    /** Cuánto se cubrió, de 0 a 100, redondeado para abajo. Sin objetivo, se toma como cubierta. */
    public static int porcentaje(BigDecimal recibida, BigDecimal objetivo) {
        if (objetivo.signum() <= 0) {
            return 100;
        }
        int calculado = recibida.multiply(BigDecimal.valueOf(100)).divide(objetivo, 0, RoundingMode.DOWN).intValue();
        return Math.max(0, Math.min(100, calculado));
    }
}
