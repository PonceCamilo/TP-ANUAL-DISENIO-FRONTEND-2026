package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.comun.util.Cantidades;
import ar.utn.donatrack.frontend.comun.util.Mapas;
import ar.utn.donatrack.frontend.donaciones.services.Categorias;
import ar.utn.donatrack.frontend.donaciones.services.Subtipos;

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
 *
 * Así también se cambia la subcategoría de una donación (por ejemplo, de "Agua" a
 * "Aguas", si se agregó una repetida) antes de borrar la que sobra del catálogo.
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
    /** La subcategoría guardada si ya no está en la lista de su tipo (se borró o era vieja): se avisa. */
    private String subcategoriaAnterior;
    private List<Bien> bienes = new ArrayList<>();

    /**
     * Los datos actuales de la donación, para empezar a corregir desde ahí. El tipo sale
     * de la categoría que informa el servicio; la subcategoría queda elegida si sigue en
     * la lista de ese tipo. Si es una propuesta (alguien eligió "Otro" y la administración
     * todavía no decidió), queda "Otro" con lo que se escribió. Si no (la administración
     * la borró del catálogo, o es de antes del selector), se pide elegir otra y se muestra
     * cuál era.
     */
    static CorreccionDeDonacion de(Map<String, Object> donacion, Categorias categorias, Subtipos subtipos) {
        CorreccionDeDonacion correccion = new CorreccionDeDonacion();
        String actual = Mapas.texto(donacion, "subcategoria").strip();
        Categorias.Categoria categoria = categorias.porCodigo(Mapas.texto(donacion, "categoria"));
        if (categoria == null) {
            categoria = categorias.de(actual);
        }
        String tipo = categoria.esOtros() ? null : categorias.valorDeCodigo(categoria.codigo());
        if (tipo == null) {
            // De Otros: se ofrece tal cual, como un tipo más (ver Categorias.tiposPara).
            correccion.subcategoria = actual.isEmpty() ? null : actual;
            correccion.subtipo = correccion.subcategoria;
        } else {
            correccion.subcategoria = tipo;
            correccion.subtipo = subtipos.opcionIgualA(tipo, actual).orElse(null);
            if (correccion.subtipo == null && Boolean.TRUE.equals(donacion.get("subcategoriaPropuesta"))) {
                correccion.subtipo = "Otro";
                correccion.subtipoOtro = actual;
            } else if (correccion.subtipo == null && !actual.isEmpty()) {
                correccion.subcategoriaAnterior = actual;
            }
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
    public String getSubcategoriaAnterior() { return subcategoriaAnterior; }
    public void setSubcategoriaAnterior(String subcategoriaAnterior) { this.subcategoriaAnterior = subcategoriaAnterior; }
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
