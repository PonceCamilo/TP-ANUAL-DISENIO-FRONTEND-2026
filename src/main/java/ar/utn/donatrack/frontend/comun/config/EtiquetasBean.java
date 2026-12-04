package ar.utn.donatrack.frontend.comun.config;

import ar.utn.donatrack.frontend.comun.util.Cantidades;
import ar.utn.donatrack.frontend.comun.util.Etiquetas;

import java.util.List;

import org.springframework.stereotype.Component;

/** Wrapper para usar Etiquetas desde Thymeleaf como ${@etiquetas.estado(x)}. */
@Component("etiquetas")
public class EtiquetasBean {
    public String estado(String c) { return Etiquetas.estado(c); }
    /** Entrega 7: "En depósito", o "Corrección de datos" si el movimiento no cambió el estado. */
    public String movimiento(java.util.Map<String, Object> cambio) { return Etiquetas.movimiento(cambio); }
    public String variante(String c) { return Etiquetas.variante(c); }
    public String icono(String c) { return Etiquetas.icono(c); }
    public List<Etiquetas.Paso> recorrido(String c) { return Etiquetas.recorrido(c); }
    /** Entrega 7: "4,5", "20". */
    public String cantidad(Object valor) { return Etiquetas.cantidad(valor); }
    /** Hora UTC de un servicio, mostrada en Argentina. */
    public String hora(Object valor) { return Etiquetas.fechaHora(valor); }
    /** Entrega 7: el paso del campo de cantidad según la unidad ("0.01" en kg y litros, "1" en unidades). */
    public String paso(String unidad) { return Cantidades.paso(unidad); }
    /** Entrega 7: el teclado del celular según la unidad ("decimal" o "numeric"). */
    public String teclado(String unidad) { return Cantidades.teclado(unidad); }
}
