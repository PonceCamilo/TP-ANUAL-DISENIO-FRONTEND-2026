package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.comun.util.Cantidades;
import ar.utn.donatrack.frontend.donaciones.services.Categorias;
import ar.utn.donatrack.frontend.donaciones.services.Subtipos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Arma el cuerpo de POST /donaciones a partir del formulario de donación. Lo
 * usan el donante (para sí mismo, con uno o más bienes) y la persona
 * administradora (un bien, a nombre de un donante).
 *
 * Qué dato propio lleva cada bien lo decide la categoría de lo que se dona (ver
 * Categorias), igual que en el servicio: los alimentos, las bebidas y los
 * medicamentos la fecha de vencimiento, la higiene ninguno y el resto si es nuevo o
 * usado. Lo que no corresponde se ignora aunque venga en el formulario (por
 * ejemplo, una fecha puesta antes de cambiar de Alimentos a Muebles).
 *
 * La cantidad llega como texto, con coma o punto ("4,5" o "4.5"): en kilos y litros
 * admite hasta 2 decimales, en unidades va entera (ver Cantidades), igual que en el
 * servicio.
 */
final class FormularioDonacion {

    private static final Categorias CATEGORIAS = new Categorias();

    private FormularioDonacion() {}

    static Map<String, Object> cuerpo(UUID idDonante, String descripcion, String subcategoria, String subcategoriaOtra,
            String detalle, BigDecimal cantidad, String unidad, String esNuevo, String fechaVencimiento, String foto,
            String subtipo, String subtipoOtro) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("idDonante", idDonante);
        cuerpo.put("descripcion", descripcion.trim());
        cuerpo.put("bienes", List.of(bienConSubtipo(subcategoria, subcategoriaOtra, detalle, cantidad, unidad,
                esNuevo, fechaVencimiento, foto, subtipo, subtipoOtro)));
        return cuerpo;
    }

    static String validarUnico(String descripcion, String subcategoria, String subcategoriaOtra, String detalle,
            String cantidad, String unidad, String esNuevo, String fechaVencimiento, String foto, String subtipo, String subtipoOtro) {
        try {
            new Subtipos().resolver(subcategoria, subtipo, subtipoOtro);
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
        return validarUnico(descripcion, subcategoria, subcategoriaOtra, detalle, cantidad, unidad, esNuevo, fechaVencimiento, foto);
    }

    private static Map<String, Object> bienConSubtipo(String tipo, String tipoOtro, String detalle,
            BigDecimal cantidad, String unidad, String esNuevo, String fechaVencimiento, String foto,
            String subtipo, String subtipoOtro) {
        Map<String, Object> bien = bien(tipo, tipoOtro, detalle, cantidad, unidad, esNuevo, fechaVencimiento, foto);
        String elegido = new Subtipos().resolver(tipo, subtipo, subtipoOtro);
        if (elegido != null) {
            bien.put("subcategoria", elegido);
            // La categoría que se eligió: si la subcategoría es nueva ("Otro"), el servicio
            // la agrega al catálogo en esa categoría y la próxima vez aparece en la lista.
            bien.put("categoria", CATEGORIAS.de(tipoElegido(tipo, tipoOtro)).codigo());
            if (detalle == null || detalle.isBlank()) bien.put("descripcion", elegido);
        }
        return bien;
    }

    /** El cuerpo de una donación de un solo bien (la que carga la administración). */
    static Map<String, Object> cuerpo(UUID idDonante, String descripcion, String subcategoria, String subcategoriaOtra,
                                      String detalle, BigDecimal cantidad, String unidad, String esNuevo,
                                      String fechaVencimiento, String foto) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("idDonante", idDonante);
        cuerpo.put("descripcion", descripcion.trim());
        cuerpo.put("bienes", List.of(bien(subcategoria, subcategoriaOtra, detalle, cantidad, unidad, esNuevo,
                fechaVencimiento, foto)));
        return cuerpo;
    }

    /** Un solo pedido a POST /donaciones, con todos los bienes de la carga. */
    static Map<String, Object> cuerpo(UUID idDonante, CargaDeDonacion carga) {
        List<Map<String, Object>> bienes = new ArrayList<>();
        for (CargaDeDonacion.Bien item : carga.getBienes()) {
            bienes.add(bienConSubtipo(item.getSubcategoria(), item.getSubcategoriaOtra(), item.getDetalle(),
                    Cantidades.leer(item.getCantidad()), item.getUnidad(),
                    item.getEsNuevo(), item.getFechaVencimiento(), item.getFoto(), item.getSubtipo(), item.getSubtipoOtro()));
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("idDonante", idDonante);
        cuerpo.put("descripcion", carga.getDescripcion().trim());
        cuerpo.put("bienes", bienes);
        return cuerpo;
    }

    /**
     * @return el mensaje para mostrar, o null si la carga se puede enviar
     */
    static String validar(CargaDeDonacion carga) {
        if (carga == null || carga.getDescripcion() == null || carga.getDescripcion().isBlank()) {
            return "Ponele un título a la donación.";
        }
        if (carga.getDescripcion().trim().length() > 120) {
            return "El título puede tener hasta 120 caracteres.";
        }
        if (carga.getBienes() == null || carga.getBienes().isEmpty()) {
            return "Agregá al menos un bien.";
        }
        for (int i = 0; i < carga.getBienes().size(); i++) {
            String error = validarBien(carga.getBienes().get(i), i + 1);
            if (error != null) {
                return error;
            }
        }
        return null;
    }

    /**
     * La validación de una donación de un solo bien (la que carga la administración),
     * con los mensajes sin el "En el bien 1".
     *
     * @return el mensaje para mostrar, o null si se puede enviar
     */
    static String validarUnico(String descripcion, String subcategoria, String subcategoriaOtra, String detalle,
                               String cantidad, String unidad, String esNuevo, String fechaVencimiento, String foto) {
        CargaDeDonacion.Bien bien = new CargaDeDonacion.Bien();
        bien.setSubcategoria(subcategoria);
        bien.setSubcategoriaOtra(subcategoriaOtra);
        bien.setDetalle(detalle);
        bien.setCantidad(cantidad);
        bien.setUnidad(unidad);
        bien.setEsNuevo(esNuevo);
        bien.setFechaVencimiento(fechaVencimiento);
        bien.setFoto(foto);
        CargaDeDonacion carga = new CargaDeDonacion();
        carga.setDescripcion(descripcion);
        carga.setBienes(new ArrayList<>(List.of(bien)));
        return sinNumeroDeBien(validar(carga));
    }

    /** "En el bien 1, indicá la cantidad." → "Indicá la cantidad.", para cuando hay un solo bien. */
    private static String sinNumeroDeBien(String error) {
        String prefijo = "En el bien 1, ";
        return error == null || !error.startsWith(prefijo) ? error
                : error.substring(prefijo.length(), prefijo.length() + 1).toUpperCase() + error.substring(prefijo.length() + 1);
    }

    /**
     * Entrega 7: la corrección de una donación en depósito, con las mismas reglas que al
     * cargarla (tipo, unidad acorde, decimales, vencimiento o condición) para cada bien,
     * más el motivo, que queda en el historial.
     *
     * @return el mensaje para mostrar, o null si se puede enviar
     */
    static String validarCorreccion(CorreccionDeDonacion correccion) {
        if (correccion.getBienes().isEmpty()) {
            return "La donación no tiene bienes para corregir.";
        }
        CargaDeDonacion carga = new CargaDeDonacion();
        carga.setDescripcion("Corrección");
        carga.setBienes(new ArrayList<>(correccion.getBienes().stream().map(b -> comoBien(correccion, b)).toList()));
        String error = validar(carga);
        if (error != null) {
            return correccion.getBienes().size() == 1 ? sinNumeroDeBien(error) : error;
        }
        if (correccion.getMotivo() == null || correccion.getMotivo().isBlank()) {
            return "Indicá el motivo de la corrección: queda en el historial.";
        }
        if (correccion.getMotivo().trim().length() > 500) {
            return "El motivo puede tener hasta 500 caracteres.";
        }
        return null;
    }

    /** Entrega 7: el cuerpo de PUT /donaciones/{id}/datos, con todos los bienes corregidos. */
    static Map<String, Object> cuerpo(CorreccionDeDonacion correccion) {
        List<Map<String, Object>> bienes = new ArrayList<>();
        for (CorreccionDeDonacion.Bien item : correccion.getBienes()) {
            bienes.add(bienConSubtipo(correccion.getSubcategoria(), correccion.getSubcategoriaOtra(), item.getDescripcion(),
                    Cantidades.leer(item.getCantidad()), correccion.getUnidad(), correccion.getEsNuevo(),
                    correccion.getFechaVencimiento(), item.getFoto(), correccion.getSubtipo(), correccion.getSubtipoOtro()));
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("bienes", bienes);
        cuerpo.put("motivo", correccion.getMotivo().trim());
        return cuerpo;
    }

    /** Un bien corregido con los datos que comparte toda la donación, para validarlo como uno cargado. */
    private static CargaDeDonacion.Bien comoBien(CorreccionDeDonacion correccion, CorreccionDeDonacion.Bien item) {
        CargaDeDonacion.Bien bien = new CargaDeDonacion.Bien();
        bien.setSubcategoria(correccion.getSubcategoria());
        bien.setSubtipo(correccion.getSubtipo());
        bien.setSubtipoOtro(correccion.getSubtipoOtro());
        bien.setSubcategoriaOtra(correccion.getSubcategoriaOtra());
        bien.setDetalle(item.getDescripcion());
        bien.setCantidad(item.getCantidad());
        bien.setUnidad(correccion.getUnidad());
        bien.setEsNuevo(correccion.getEsNuevo());
        bien.setFechaVencimiento(correccion.getFechaVencimiento());
        bien.setFoto(item.getFoto());
        return bien;
    }

    private static String validarBien(CargaDeDonacion.Bien bien, int numero) {
        String donde = "En el bien " + numero + ", ";
        if (bien == null || bien.getSubcategoria() == null || bien.getSubcategoria().isBlank()) {
            return donde + "elegí la categoría de la donación.";
        }
        try {
            new Subtipos().resolver(bien.getSubcategoria(), bien.getSubtipo(), bien.getSubtipoOtro());
        } catch (IllegalArgumentException e) {
            return donde + e.getMessage();
        }
        boolean otro = "Otro".equals(bien.getSubcategoria());
        if (otro && (bien.getSubcategoriaOtra() == null || bien.getSubcategoriaOtra().isBlank())) {
            return donde + "indicá qué categoría es.";
        }
        if (bien.getSubcategoriaOtra() != null && bien.getSubcategoriaOtra().trim().length() > 60) {
            return donde + "el tipo puede tener hasta 60 caracteres.";
        }
        Categorias.Categoria categoria = CATEGORIAS.de(tipoElegido(bien.getSubcategoria(), bien.getSubcategoriaOtra()));
        if (otro && !categoria.esOtros()) {
            // "Leche" escrito en Otro es una bebida: tiene que llevar fecha, no nuevo/usado.
            return donde + "«" + bien.getSubcategoriaOtra().trim() + "» es de " + categoria.nombre()
                    + ": elegí ese tipo en lugar de Otro.";
        }
        if (bien.getUnidad() == null || !Categorias.UNIDADES_DEL_SISTEMA.containsKey(bien.getUnidad())) {
            return donde + "elegí la unidad.";
        }
        String unidadIncoherente = errorDeUnidad(bien.getSubcategoria(), bien.getSubcategoriaOtra(), bien.getUnidad());
        if (unidadIncoherente != null) {
            return donde + unidadIncoherente.substring(0, 1).toLowerCase() + unidadIncoherente.substring(1);
        }
        String errorDeCantidad = Cantidades.error(bien.getCantidad(), bien.getUnidad());
        if (errorDeCantidad != null) {
            return donde + errorDeCantidad;
        }
        String errorDelDatoPropio = switch (categoria.tipoDeBien()) {
            case Categorias.PERECIBLE -> errorDeVencimiento(bien.getFechaVencimiento());
            case Categorias.CON_ESTADO -> "true".equals(bien.getEsNuevo()) || "false".equals(bien.getEsNuevo())
                    ? null : "indicá si está nuevo o usado.";
            default -> null;
        };
        if (errorDelDatoPropio != null) {
            return donde + errorDelDatoPropio;
        }
        if (bien.getDetalle() != null && bien.getDetalle().trim().length() > 300) {
            return donde + "el detalle puede tener hasta 300 caracteres.";
        }
        if (bien.getFoto() != null && !bien.getFoto().isBlank()) {
            String foto = bien.getFoto().trim();
            if (foto.length() > 2048 || !foto.matches("https?://\\S+")) {
                return donde + "la foto tiene que ser un enlace http o https.";
            }
        }
        return null;
    }

    private static String errorDeVencimiento(String fecha) {
        if (fecha == null || fecha.isBlank()) {
            return "indicá la fecha de vencimiento.";
        }
        try {
            return LocalDate.parse(fecha).isBefore(LocalDate.now())
                    ? "la fecha de vencimiento no puede ser anterior a hoy." : null;
        } catch (DateTimeParseException e) {
            return "la fecha de vencimiento no es válida.";
        }
    }

    /**
     * Si la unidad no va con lo que se dona (5 litros de remeras), el mensaje para
     * mostrar; si va, null. Con "Otro" se mira lo que se escribió.
     */
    static String errorDeUnidad(String subcategoria, String subcategoriaOtra, String unidad) {
        return CATEGORIAS.errorDeUnidad(tipoElegido(subcategoria, subcategoriaOtra), unidad);
    }

    private static String tipoElegido(String subcategoria, String subcategoriaOtra) {
        return "Otro".equals(subcategoria) && subcategoriaOtra != null && !subcategoriaOtra.isBlank()
                ? subcategoriaOtra.trim()
                : subcategoria == null ? "" : subcategoria.trim();
    }

    /** El bien con el dato propio de su categoría y ningún otro. */
    private static Map<String, Object> bien(String subcategoria, String subcategoriaOtra, String detalle,
                                            BigDecimal cantidad, String unidad, String esNuevo,
                                            String fechaVencimiento, String foto) {
        String tipo = tipoElegido(subcategoria, subcategoriaOtra);
        Map<String, Object> bien = new LinkedHashMap<>();
        bien.put("subcategoria", tipo);
        bien.put("descripcion", detalle == null || detalle.isBlank() ? tipo : detalle.trim());
        bien.put("cantidad", cantidad);
        bien.put("unidad", unidad.trim());
        switch (CATEGORIAS.de(tipo).tipoDeBien()) {
            case Categorias.PERECIBLE -> bien.put("fechaVencimiento", fechaVencimiento);
            case Categorias.CON_ESTADO -> bien.put("esNuevo", Boolean.parseBoolean(esNuevo));
            default -> { }
        }
        if (foto != null && !foto.isBlank()) {
            bien.put("foto", foto.trim());
        }
        return bien;
    }
}
