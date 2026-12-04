package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.comun.util.Cantidades;
import ar.utn.donatrack.frontend.comun.util.Mapas;
import ar.utn.donatrack.frontend.donaciones.services.Categorias;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Entrega 7: lo que la persona administradora corrige de una donación en depósito
 * (/admin/donaciones/{id}/corregir). Spring completa la lista con bienes[0], bienes[1], etc.
 *
 * El tipo, la unidad y el vencimiento o la condición son de toda la donación: sus bienes
 * comparten la clave de segmentación, y el servicio rechaza mezclarlos. Cada bien tiene
 * su descripción y su cantidad, y conserva su foto.
 */
public class CorreccionDeDonacion {

    private String subcategoria;
    private String subcategoriaOtra;
    private String subtipo;
    private String subtipoOtro;
    private String unidad;
    private String esNuevo;
    private String fechaVencimiento;
    private String motivo;
    private List<Bien> bienes = new ArrayList<>();

    /** Los datos actuales de la donación, para empezar a corregir desde ahí. */
    static CorreccionDeDonacion de(Map<String, Object> donacion, Categorias categorias) {
        CorreccionDeDonacion correccion = new CorreccionDeDonacion();
        String actual = Mapas.texto(donacion, "subcategoria");
        String tipo = categorias.valorDeTipo(actual);
        correccion.subcategoria = tipo != null ? tipo : actual;
        var subtipos = new ar.utn.donatrack.frontend.donaciones.services.Subtipos();
        String tipoDelSubtipo = subtipos.tipoDe(actual);
        if (tipoDelSubtipo != null) {
            correccion.subcategoria = tipoDelSubtipo;
            correccion.subtipo = subtipos.nombreDe(tipoDelSubtipo, actual);
        }
        List<Map<String, Object>> bienes = Mapas.lista(donacion.get("bienes"));
        for (Map<String, Object> actualBien : bienes) {
            Bien bien = new Bien();
            bien.descripcion = Mapas.texto(actualBien, "descripcion");
            bien.cantidad = Cantidades.numero(actualBien.get("cantidad")).toPlainString();
            String foto = Mapas.texto(actualBien, "foto");
            bien.foto = foto.isBlank() ? null : foto;
            correccion.bienes.add(bien);
        }
        if (!bienes.isEmpty()) {
            Map<String, Object> primero = bienes.getFirst();
            String unidad = Mapas.texto(primero, "unidad");
            correccion.unidad = unidad.isBlank() ? null : unidad;
            Object esNuevo = primero.get("esNuevo");
            correccion.esNuevo = esNuevo == null ? null : String.valueOf(esNuevo);
            String vence = Mapas.texto(primero, "fechaVencimiento");
            correccion.fechaVencimiento = vence.isBlank() ? null : vence;
        }
        return correccion;
    }

    public String getSubcategoria() { return subcategoria; }
    public void setSubcategoria(String subcategoria) { this.subcategoria = subcategoria; }
    public String getSubtipo() { return subtipo; }
    public void setSubtipo(String subtipo) { this.subtipo = subtipo; }
    public String getSubtipoOtro() { return subtipoOtro; }
    public void setSubtipoOtro(String subtipoOtro) { this.subtipoOtro = subtipoOtro; }
    public String getSubcategoriaOtra() { return subcategoriaOtra; }
    public void setSubcategoriaOtra(String subcategoriaOtra) { this.subcategoriaOtra = subcategoriaOtra; }
    public String getUnidad() { return unidad; }
    public void setUnidad(String unidad) { this.unidad = unidad; }
    public String getEsNuevo() { return esNuevo; }
    public void setEsNuevo(String esNuevo) { this.esNuevo = esNuevo; }
    public String getFechaVencimiento() { return fechaVencimiento; }
    public void setFechaVencimiento(String fechaVencimiento) { this.fechaVencimiento = fechaVencimiento; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public List<Bien> getBienes() { return bienes; }
    public void setBienes(List<Bien> bienes) { this.bienes = bienes == null ? new ArrayList<>() : bienes; }

    /** Un bien corregido: qué es, cuánto hay y su foto (que no se edita acá). */
    public static class Bien {
        private String descripcion;
        private String cantidad;
        private String foto;

        public String getDescripcion() { return descripcion; }
        public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
        public String getCantidad() { return cantidad; }
        public void setCantidad(String cantidad) { this.cantidad = cantidad; }
        public String getFoto() { return foto; }
        public void setFoto(String foto) { this.foto = foto; }
    }
}
