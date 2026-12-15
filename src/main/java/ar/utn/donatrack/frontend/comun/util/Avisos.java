package ar.utn.donatrack.frontend.comun.util;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.util.regex.Pattern;

/**
 * El mensaje de una notificación puede traer un link (de seguimiento, por
 * ejemplo). Este bean lo arma como HTML seguro para mostrarlo con th:utext:
 * escapa todo el texto primero, y recién después convierte cualquier URL en
 * un link cliqueable, así nunca se inyecta nada que no haya mandado el
 * propio backend de notificaciones.
 *
 * Se expone como bean de Spring ("avisosUtil") para poder llamarlo desde los
 * templates como @avisosUtil.mensajeConLink(...), ya que Thymeleaf prohíbe
 * usar T(...) (acceso a clases estáticas) dentro del cuerpo de un fragmento.
 */
@Component("avisosUtil")
public class Avisos {

    private static final Pattern URL = Pattern.compile("https?://\\S+");

    public String mensajeConLink(String mensaje) {
        if (mensaje == null || mensaje.isBlank()) {
            return "";
        }
        String escapado = HtmlUtils.htmlEscape(mensaje);
        return URL.matcher(escapado).replaceAll(url ->
                "<a href=\"" + url.group() + "\" target=\"_blank\" rel=\"noopener noreferrer\">" + url.group() + "</a>");
    }
}
