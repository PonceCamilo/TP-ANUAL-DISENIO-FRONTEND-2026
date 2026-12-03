package ar.utn.donatrack.frontend.comun.util;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Cantidades de bienes y necesidades, con las mismas reglas que servicio-donaciones: en kilos y litros
 * hasta 2 decimales (4,5 kg), en unidades solo enteros (no hay 3,4 mesas), y siempre más que cero.
 *
 * Se usa BigDecimal y no double: el servicio devuelve 4.5 o 20, el JSON lo lee como Double y 20 se vería "20.0";
 * además double no suma bien 0,1 + 0,2.
 */
public final class Cantidades {

    public static final int DECIMALES = 2;

    private static final Locale ARGENTINA = Locale.forLanguageTag("es-AR");

    private Cantidades() {}

    /** Kilos y litros se pueden fraccionar; las unidades no. Sin unidad se toma como unidades. */
    public static boolean admiteDecimales(String unidad) {
        return "kg".equals(unidad) || "litros".equals(unidad);
    }

    /**
     * Lo que escribió la persona, con coma o punto decimal ("4,5" o "4.5"). No acepta separador de miles: el campo
     * numérico del navegador manda "1250.75", y "1.250" sería ambiguo.
     *
     * @return el número, o null si no es un número positivo o negativo bien escrito
     */
    public static BigDecimal leer(String texto) {
        if (texto == null) {
            return null;
        }
        String limpio = texto.strip().replace(',', '.');
        if (!limpio.matches("-?\\d+(\\.\\d+)?")) {
            return null;
        }
        return new BigDecimal(limpio);
    }

    /**
     * Qué tiene de malo esa cantidad para esa unidad, o null si está bien. El mensaje empieza en minúscula para
     * poder ir después de "En el bien 1, ".
     */
    public static String error(String texto, String unidad) {
        if (texto == null || texto.isBlank()) {
            return "indicá la cantidad.";
        }
        BigDecimal cantidad = leer(texto);
        if (cantidad == null || cantidad.signum() <= 0) {
            return "la cantidad tiene que ser un número mayor a cero.";
        }
        if (cantidad.stripTrailingZeros().scale() > DECIMALES) {
            return "la cantidad admite hasta " + DECIMALES + " decimales.";
        }
        if (!admiteDecimales(unidad) && cantidad.stripTrailingZeros().scale() > 0) {
            return "la cantidad va sin decimales: solo los kilos y los litros se pueden fraccionar.";
        }
        return null;
    }

    /**
     * Un valor del JSON del servicio (Double, Integer o texto) como número, sin ceros de más: 20.0 queda 20 y 4.50
     * queda 4.5, así dos cantidades iguales se comparan iguales. 0 si no viene o no se entiende.
     */
    public static BigDecimal numero(Object valor) {
        BigDecimal leido;
        if (valor instanceof BigDecimal decimal) {
            leido = decimal;
        } else if (valor instanceof Number || valor instanceof String) {
            leido = leer(valor.toString());
            if (leido == null) {
                try {
                    leido = new BigDecimal(valor.toString());
                } catch (NumberFormatException e) {
                    return BigDecimal.ZERO;
                }
            }
        } else {
            return BigDecimal.ZERO;
        }
        BigDecimal sinCeros = leido.stripTrailingZeros();
        return sinCeros.scale() < 0 ? sinCeros.setScale(0) : sinCeros;
    }

    /** Para mostrar, como se escribe en Argentina y sin ceros de más: "20", "4,5", "1.250,75". */
    public static String enTexto(Object valor) {
        if (valor == null) {
            return "0";
        }
        DecimalFormat formato = new DecimalFormat("#,##0.##", DecimalFormatSymbols.getInstance(ARGENTINA));
        return formato.format(numero(valor));
    }

    /** El paso del campo numérico: de a 0,01 en kilos y litros, de a 1 en unidades. */
    public static String paso(String unidad) {
        return admiteDecimales(unidad) ? "0.01" : "1";
    }

    /** El teclado del celular: con coma en kilos y litros, solo números en unidades. */
    public static String teclado(String unidad) {
        return admiteDecimales(unidad) ? "decimal" : "numeric";
    }
}
