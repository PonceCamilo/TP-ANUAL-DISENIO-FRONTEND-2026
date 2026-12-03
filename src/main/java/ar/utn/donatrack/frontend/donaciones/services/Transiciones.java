package ar.utn.donatrack.frontend.donaciones.services;

import java.util.List;
import java.util.Map;

/**
 * Qué cambios de estado puede hacer a mano la persona administradora. Repite las
 * reglas de servicio-donaciones solo para ofrecer las opciones válidas en
 * pantalla: quien decide sigue siendo el servicio.
 *
 * Donaciones: a ASIGNACION_REALIZADA no se llega cambiando el estado sino
 * asignando una entidad, y a LISTA_PARA_ENTREGAR despachando a logística (los
 * dos registran datos además del estado), así que no aparecen como opción.
 *
 * Entrega 7: se separan los pasos que da la administración de las correcciones
 * manuales. En camino, Entregada, Entrega fallida y el reintento los informa
 * Logística sola; si se cambian a mano, Logística no se entera, así que la pantalla
 * los ofrece aparte, plegados y con esa advertencia.
 */
public final class Transiciones {

    /** Lo que hace la administración en el curso normal de la donación. */
    private static final Map<String, List<String>> DONACION_NORMAL = Map.of(
            "EN_DEPOSITO", List.of("VENCIDA"),
            "ENTREGA_FALLIDA", List.of("EN_DEPOSITO"));

    /** Lo que avisa Logística y la administración corrige solo si el aviso no llegó. */
    private static final Map<String, List<String>> DONACION_CORRECCION = Map.of(
            "LISTA_PARA_ENTREGAR", List.of("EN_TRASLADO"),
            "EN_TRASLADO", List.of("ENTREGADA", "ENTREGA_FALLIDA"),
            "ENTREGA_FALLIDA", List.of("EN_TRASLADO"));

    private static final Map<String, List<String>> DONANTE = Map.of(
            "ACTIVO", List.of("INACTIVO", "BLOQUEADO"),
            "INACTIVO", List.of("ACTIVO"),
            "BLOQUEADO", List.of("ACTIVO"));

    private static final Map<String, String> ESTADOS_DONANTE = Map.of(
            "ACTIVO", "Activa",
            "INACTIVO", "Inactiva",
            "BLOQUEADO", "Bloqueada");

    private Transiciones() {}

    /**
     * Los pasos normales desde ese estado. A VENCIDA solo si algún bien ya venció
     * (el servicio lo informa en tieneBienesVencidos y rechaza el cambio si no).
     */
    public static List<String> siguientesDeDonacion(String estado, boolean tieneBienesVencidos) {
        if (estado == null) {
            return List.of();
        }
        return DONACION_NORMAL.getOrDefault(estado, List.of()).stream()
                .filter(destino -> !"VENCIDA".equals(destino) || tieneBienesVencidos)
                .toList();
    }

    /** Las correcciones manuales desde ese estado, para cuando Logística no avisó. */
    public static List<String> correccionesDeDonacion(String estado) {
        return estado == null ? List.of() : DONACION_CORRECCION.getOrDefault(estado, List.of());
    }

    public static List<String> deDonante(String estado) {
        return estado == null ? List.of() : DONANTE.getOrDefault(estado, List.of());
    }

    /** El servicio rechaza una entrega fallida o un bloqueo sin justificación. */
    public static boolean exigeJustificacion(String destino) {
        return "ENTREGA_FALLIDA".equals(destino) || "BLOQUEADO".equals(destino);
    }

    public static String estadoDonante(String codigo) {
        return codigo == null ? "" : ESTADOS_DONANTE.getOrDefault(codigo, codigo);
    }
}
