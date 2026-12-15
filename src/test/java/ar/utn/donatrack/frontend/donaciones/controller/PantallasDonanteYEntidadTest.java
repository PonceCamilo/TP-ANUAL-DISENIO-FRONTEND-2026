package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import ar.utn.donatrack.frontend.comun.seguridad.SesionUsuario;
import ar.utn.donatrack.frontend.donaciones.services.Pagina;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Las pantallas de donante y entidad de la Entrega 6 se renderizan de verdad
 * (Thymeleaf incluido) con datos con la forma que devuelve servicio-donaciones.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("Pantallas de donante y entidad (Entrega 6)")
class PantallasDonanteYEntidadTest {

    @TestConfiguration
    static class ConServicioFalso {
        @Bean
        @Primary
        DonacionesApiFalsa donacionesApiFalsa() {
            return new DonacionesApiFalsa();
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DonacionesApiFalsa api;

    private final UUID idDonante = UUID.randomUUID();
    private SesionUsuario donante;
    private SesionUsuario entidad;

    @BeforeEach
    void datosBase() {
        api.falla = null;
        api.pagina = new Pagina(List.of(), 1, 0, 0);
        api.catalogo = List.of("Abrigo", "Juguetes");
        donante = new SesionUsuario("ana@example.com", "Ana Pérez", SesionUsuario.DONANTE, "jwt",
                Instant.now().plusSeconds(600), "HUMANA");
        donante.setDonanteId(idDonante);
        entidad = new SesionUsuario("comedor@example.org", "Comedor", SesionUsuario.ENTIDAD_BENEFICIARIA, "jwt",
                Instant.now().plusSeconds(600));
    }

    @Test
    @DisplayName("Mis donaciones pide al servicio el estado, varias categorías y la página; las que no existen se ignoran")
    void misDonacionesFiltradas() throws Exception {
        api.pagina = new Pagina(List.of(api.donacion), 2, 3, 41);

        mvc.perform(get("/donante/donaciones").sessionAttr(SesionUsuario.ATRIBUTO, donante)
                        .param("estado", "ENTREGADA").param("categoria", "ROPA").param("categoria", "juguetes")
                        .param("categoria", "PESCA").param("page", "2"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"JUGUETES\" checked")))
                .andExpect(content().string(containsString("Ropa y abrigo")))
                .andExpect(content().string(containsString("41 donaciones")))
                .andExpect(content().string(containsString("Página 2 de 3")))
                .andExpect(content().string(containsString("Quitar filtros")));

        assertThat(api.estadoPedido).isEqualTo("ENTREGADA");
        assertThat(api.categoriasPedidas).containsExactly("ROPA", "JUGUETES");
        assertThat(api.paginaPedida).isEqualTo(2);
    }

    @Test
    @DisplayName("El filtro usa las categorías fijas: aunque el catálogo de subcategorías no responda, se muestra")
    void sinCatalogo() throws Exception {
        api.falla = new ApiException("Servicio caído", 503);

        mvc.perform(get("/donante/donaciones").sessionAttr(SesionUsuario.ATRIBUTO, donante))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mis donaciones")));
    }

    @Test
    @DisplayName("El detalle de una donación entregada muestra la fecha y las fotos de la recepción")
    void detalleEntregada() throws Exception {
        Map<String, Object> entregada = new HashMap<>(DonacionesApiFalsa.donacion(UUID.randomUUID(), "ENTREGADA"));
        entregada.put("idDonante", idDonante.toString());
        entregada.put("fechaEntrega", "2026-11-10T10:00:00");
        entregada.put("fotosEntrega", List.of("https://fotos.org/recepcion-1.jpg"));
        api.donacion = entregada;

        mvc.perform(get("/donante/donaciones/{id}", entregada.get("id")).sessionAttr(SesionUsuario.ATRIBUTO, donante))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("¡Llegó a destino!")))
                .andExpect(content().string(containsString("2026-11-10")))
                .andExpect(content().string(containsString("https://fotos.org/recepcion-1.jpg")));
    }

    @Test
    @DisplayName("El formulario de donación tiene el campo de foto por URL")
    void donarConFoto() throws Exception {
        mvc.perform(get("/donante/donar").sessionAttr(SesionUsuario.ATRIBUTO, donante))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"bienes[0].foto\"")))
                .andExpect(content().string(containsString("Agregar otro bien")))
                .andExpect(content().string(containsString("Bien 1")))
                .andExpect(content().string(containsString("Queda como propuesta")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("se agrega directo a la lista"))));
    }

    @Test
    @DisplayName("Donar manda un solo pedido con los dos bienes y el alimento va con vencimiento, sin esNuevo")
    @SuppressWarnings("unchecked")
    void donarVariosBienes() throws Exception {
        api.cuerpoEnviado = null;
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(SesionUsuario.ATRIBUTO, donante);
        CsrfToken csrf = (CsrfToken) mvc.perform(get("/donante/donar").session(sesion))
                .andReturn().getRequest().getAttribute(CsrfToken.class.getName());

        mvc.perform(post("/donante/donar").session(sesion)
                        .param(csrf.getParameterName(), csrf.getToken())
                        .param("descripcion", "Camperas y alimentos")
                        .param("bienes[0].subcategoria", "Abrigo")
                        .param("bienes[0].detalle", "Camperas de invierno")
                        .param("bienes[0].cantidad", "3")
                        .param("bienes[0].unidad", "unidades")
                        .param("bienes[0].esNuevo", "false")
                        .param("bienes[1].subcategoria", "Alimentos")
                        .param("bienes[1].cantidad", "2")
                        .param("bienes[1].unidad", "kg")
                        .param("bienes[1].esNuevo", "true")
                        .param("bienes[1].fechaVencimiento", "2026-12-31"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/donante/donaciones"));

        assertThat(api.acciones).contains("crearDonacion");
        assertThat(api.cuerpoEnviado).containsEntry("idDonante", idDonante)
                .containsEntry("descripcion", "Camperas y alimentos");
        List<Map<String, Object>> bienes = (List<Map<String, Object>>) api.cuerpoEnviado.get("bienes");
        assertThat(bienes).hasSize(2);
        assertThat(bienes.get(0)).containsEntry("esNuevo", false).containsEntry("cantidad", new BigDecimal("3"))
                .doesNotContainKey("fechaVencimiento");
        assertThat(bienes.get(1)).containsEntry("fechaVencimiento", "2026-12-31")
                .containsEntry("unidad", "kg").doesNotContainKey("esNuevo");
    }

    @Test
    @DisplayName("Si el servicio rechaza la carga, el formulario conserva lo escrito")
    void donarRechazadoConservaLaCarga() throws Exception {
        api.falla = new ApiException("El donante está bloqueado.", 422);
        api.cuerpoEnviado = null;
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(SesionUsuario.ATRIBUTO, donante);
        CsrfToken csrf = (CsrfToken) mvc.perform(get("/donante/donar").session(sesion))
                .andReturn().getRequest().getAttribute(CsrfToken.class.getName());

        mvc.perform(post("/donante/donar").session(sesion)
                        .param(csrf.getParameterName(), csrf.getToken())
                        .param("descripcion", "Camperas y alimentos")
                        .param("bienes[0].subcategoria", "Abrigo")
                        .param("bienes[0].cantidad", "3")
                        .param("bienes[0].unidad", "unidades")
                        .param("bienes[0].esNuevo", "false"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Camperas y alimentos")))
                .andExpect(content().string(containsString("bloqueado")))
                .andExpect(content().string(containsString(
                        "value=\"Abrigo\" required data-unidades=\"unidades\" data-tipo-bien=\"CON_ESTADO\" data-subtipos=\"Buzos|Camperas|Remeras|Zapatillas|Zapatos|Otro\" checked=\"checked\"")))
                // vuelve con los campos de la ropa: nuevo/usado (con lo elegido) y sin fecha
                .andExpect(content().string(containsString("data-segun-tipo=\"CON_ESTADO\">")))
                .andExpect(content().string(containsString("data-segun-tipo=\"PERECIBLE\" hidden=\"hidden\">")))
                .andExpect(content().string(containsString("value=\"false\" required checked=\"checked\"")))
                .andExpect(content().string(containsString("data-unidad-texto>(en unidades)<")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    @DisplayName("Sin tipo elegido no se pregunta ni la fecha ni nuevo/usado, y no hay nada marcado de entrada")
    void donarSinTipoNoMuestraCamposDelBien() throws Exception {
        mvc.perform(get("/donante/donar").sessionAttr(SesionUsuario.ATRIBUTO, donante))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-segun-tipo=\"PERECIBLE\" hidden=\"hidden\">")))
                .andExpect(content().string(containsString("data-segun-tipo=\"CON_ESTADO\" hidden=\"hidden\">")))
                .andExpect(content().string(containsString("data-segun-tipo=\"GENERICO\" hidden=\"hidden\">")))
                .andExpect(content().string(containsString("data-elegir-unidad hidden=\"hidden\">")))
                .andExpect(content().string(containsString("value=\"Medicamentos\" required data-unidades=\"unidades\" "
                        + "data-tipo-bien=\"PERECIBLE\"")))
                .andExpect(content().string(not(containsString("checked=\"checked\""))))
                .andExpect(content().string(not(containsString("Cajas"))));
    }

    @Test
    @DisplayName("Entrega 7: donar 4,5 kg de alimento manda 4.5; 2,5 camperas vuelve al formulario con el aviso")
    @SuppressWarnings("unchecked")
    void donarConDecimales() throws Exception {
        api.cuerpoEnviado = null;
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(SesionUsuario.ATRIBUTO, donante);
        CsrfToken csrf = (CsrfToken) mvc.perform(get("/donante/donar").session(sesion))
                .andReturn().getRequest().getAttribute(CsrfToken.class.getName());
        String enUnAnio = java.time.LocalDate.now().plusYears(1).toString();

        mvc.perform(post("/donante/donar").session(sesion)
                        .param(csrf.getParameterName(), csrf.getToken())
                        .param("descripcion", "Camperas")
                        .param("bienes[0].subcategoria", "Abrigo")
                        .param("bienes[0].cantidad", "2,5")
                        .param("bienes[0].unidad", "unidades")
                        .param("bienes[0].esNuevo", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("la cantidad va sin decimales")))
                // vuelve con lo escrito (con punto, que es lo que entiende el campo numérico)
                // y el campo de a 1, como corresponde a las unidades
                .andExpect(content().string(containsString("step=\"1\"")))
                .andExpect(content().string(containsString("value=\"2.5\"")));
        assertThat(api.cuerpoEnviado).isNull();

        mvc.perform(post("/donante/donar").session(sesion)
                        .param(csrf.getParameterName(), csrf.getToken())
                        .param("descripcion", "Arroz suelto")
                        .param("bienes[0].subcategoria", "Alimentos")
                        .param("bienes[0].cantidad", "4,5")
                        .param("bienes[0].unidad", "kg")
                        .param("bienes[0].fechaVencimiento", enUnAnio))
                .andExpect(status().is3xxRedirection());

        List<Map<String, Object>> bienes = (List<Map<String, Object>>) api.cuerpoEnviado.get("bienes");
        assertThat(bienes.getFirst()).containsEntry("cantidad", new BigDecimal("4.5")).containsEntry("unidad", "kg");
    }

    @Test
    @DisplayName("Entrega 7: si se vuelve al formulario con kilos, el campo de cantidad va de a 0,01 con teclado decimal")
    void donarConKilosVuelveConPasoDecimal() throws Exception {
        api.falla = new ApiException("El donante está bloqueado.", 422);
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(SesionUsuario.ATRIBUTO, donante);
        CsrfToken csrf = (CsrfToken) mvc.perform(get("/donante/donar").session(sesion))
                .andReturn().getRequest().getAttribute(CsrfToken.class.getName());

        mvc.perform(post("/donante/donar").session(sesion)
                        .param(csrf.getParameterName(), csrf.getToken())
                        .param("descripcion", "Arroz suelto")
                        .param("bienes[0].subcategoria", "Alimentos")
                        .param("bienes[0].cantidad", "4.5")
                        .param("bienes[0].unidad", "kg")
                        .param("bienes[0].fechaVencimiento", java.time.LocalDate.now().plusYears(1).toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("min=\"0.01\" step=\"0.01\"")))
                .andExpect(content().string(containsString("inputmode=\"decimal\"")))
                .andExpect(content().string(containsString("value=\"4.5\"")));
    }

    @Test
    @DisplayName("El detalle de la donación muestra las cantidades como en Argentina: 4,5 kg, 20 unidades")
    void detalleConDecimales() throws Exception {
        Map<String, Object> donacion = new HashMap<>(DonacionesApiFalsa.donacion(UUID.randomUUID(), "EN_DEPOSITO"));
        donacion.put("idDonante", idDonante.toString());
        donacion.put("fechaEntrega", null);
        // Como lo manda el servicio: el alimento trae esNuevo en null.
        Map<String, Object> arroz = new HashMap<>(Map.of("descripcion", "Arroz", "cantidad", 4.5, "unidad", "kg"));
        arroz.put("esNuevo", null);
        donacion.put("bienes", List.of(arroz,
                Map.of("descripcion", "Camperas", "cantidad", 20.0, "unidad", "unidades", "esNuevo", true)));
        api.donacion = donacion;

        mvc.perform(get("/donante/donaciones/{id}", donacion.get("id")).sessionAttr(SesionUsuario.ATRIBUTO, donante))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("4,5 kg<")))
                .andExpect(content().string(containsString("20 unidades · nuevo")))
                .andExpect(content().string(not(containsString("20.0"))))
                // el alimento no tiene nuevo/usado: no se muestra como usado
                .andExpect(content().string(not(containsString("kg · usado"))));
    }

    @Test
    @DisplayName("Entidades muestra nombre, zona y necesidades abiertas, sin datos de contacto")
    void entidades() throws Exception {
        api.paginaDeEntidadesPublicas = new Pagina(List.of(Map.of(
                "ubicacion", Map.of("idEntidad", UUID.randomUUID().toString(), "razonSocial", "Comedor Los Pibes",
                        "localidad", "Lanús", "provincia", "Buenos Aires"),
                "necesidadesAbiertas", List.of(Map.of("nombre", "Frazadas", "subcategoria", "Abrigo",
                        "cantidadObjetivo", 30, "cantidadRecibida", 10, "unidad", "kg", "campania", "Invierno")))), 1, 1, 1);

        mvc.perform(get("/donante/entidades").sessionAttr(SesionUsuario.ATRIBUTO, donante))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Comedor Los Pibes")))
                .andExpect(content().string(containsString("Lanús, Buenos Aires")))
                .andExpect(content().string(containsString("10 de 30 kg recibidas")))
                .andExpect(content().string(containsString("Campaña: Invierno")));
    }

    @Test
    @DisplayName("Entrega 7: una necesidad de 12,5 litros se ve con coma decimal")
    void entidadesConDecimales() throws Exception {
        api.paginaDeEntidadesPublicas = new Pagina(List.of(Map.of(
                "ubicacion", Map.of("idEntidad", UUID.randomUUID().toString(), "razonSocial", "Comedor Los Pibes",
                        "localidad", "Lanús", "provincia", "Buenos Aires"),
                "necesidadesAbiertas", List.of(Map.of("nombre", "Leche", "subcategoria", "Bebidas",
                        "cantidadObjetivo", 12.5, "cantidadRecibida", 2.25, "unidad", "litros",
                        "campania", "Invierno")))), 1, 1, 1);

        mvc.perform(get("/donante/entidades").sessionAttr(SesionUsuario.ATRIBUTO, donante))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("2,25 de 12,5 litros recibidas")));
    }

    @Test
    @DisplayName("El menú del donante lleva a Entidades; el de la entidad ya no tiene Disponibles")
    void menus() throws Exception {
        mvc.perform(get("/donante/donar").sessionAttr(SesionUsuario.ATRIBUTO, donante))
                .andExpect(content().string(containsString("href=\"/donante/entidades\"")));
        mvc.perform(get("/entidad/registro").sessionAttr(SesionUsuario.ATRIBUTO, entidad))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/entidad/disponibles"))));
    }

    @Test
    @DisplayName("Disponibles se eliminó: la entidad no puede autoasignarse donaciones (requisito 17)")
    void sinDisponibles() throws Exception {
        entidad.setEntidadId(UUID.randomUUID());

        mvc.perform(get("/entidad/disponibles").sessionAttr(SesionUsuario.ATRIBUTO, entidad))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Nueva necesidad: cada tipo dice sus unidades y la periodicidad empieza oculta (es solo de las recurrentes)")
    void formularioDeNecesidad() throws Exception {
        entidad.setEntidadId(UUID.randomUUID());

        mvc.perform(get("/entidad/campanias/{id}/necesidades/nueva", UUID.randomUUID())
                        .sessionAttr(SesionUsuario.ATRIBUTO, entidad))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"Alimentos\" required data-unidades=\"kg\"")))
                .andExpect(content().string(containsString("value=\"Bebidas\" required data-unidades=\"litros\"")))
                .andExpect(content().string(containsString("data-unidad")))
                // la unidad solo se elige con "Otro": de entrada el selector está oculto
                .andExpect(content().string(containsString("data-elegir-unidad hidden=\"hidden\">")))
                .andExpect(content().string(containsString("<div data-muestra-si=\"tipo=RECURRENTE\" hidden>")))
                .andExpect(content().string(containsString("data-recordar")));
    }

    @Test
    @DisplayName("Una necesidad de alimentos en litros vuelve al formulario con el aviso, sin llegar al servicio")
    void necesidadConUnidadIncoherente() throws Exception {
        entidad.setEntidadId(UUID.randomUUID());
        UUID campania = UUID.randomUUID();
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(SesionUsuario.ATRIBUTO, entidad);
        CsrfToken csrf = (CsrfToken) mvc.perform(get("/entidad/campanias/{id}/necesidades/nueva", campania).session(sesion))
                .andReturn().getRequest().getAttribute(CsrfToken.class.getName());

        mvc.perform(post("/entidad/campanias/{id}/necesidades", campania).session(sesion)
                        .param(csrf.getParameterName(), csrf.getToken())
                        .param("nombre", "Arroz").param("subcategoria", "Alimentos").param("cantidadObjetivo", "10")
                        .param("unidad", "litros").param("tipo", "EXTRAORDINARIA"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/entidad/campanias/" + campania + "/necesidades/nueva"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attribute("toast", "Alimentos se mide en kilos, no en litros."));
    }

    @Test
    @DisplayName("Entrega 7: una necesidad de 12,5 litros de leche llega al servicio; una de 2,5 camperas no")
    void necesidadConDecimales() throws Exception {
        entidad.setEntidadId(UUID.randomUUID());
        api.cuerpoEnviado = null;
        UUID campania = UUID.randomUUID();
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(SesionUsuario.ATRIBUTO, entidad);
        CsrfToken csrf = (CsrfToken) mvc.perform(get("/entidad/campanias/{id}/necesidades/nueva", campania).session(sesion))
                .andReturn().getRequest().getAttribute(CsrfToken.class.getName());

        mvc.perform(post("/entidad/campanias/{id}/necesidades", campania).session(sesion)
                        .param(csrf.getParameterName(), csrf.getToken())
                        .param("nombre", "Camperas").param("subcategoria", "Abrigo").param("cantidadObjetivo", "2,5")
                        .param("tipo", "EXTRAORDINARIA"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/entidad/campanias/" + campania + "/necesidades/nueva"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash()
                        .attribute("toast", "La cantidad va sin decimales: solo los kilos y los litros se pueden fraccionar."));
        assertThat(api.cuerpoEnviado).isNull();

        mvc.perform(post("/entidad/campanias/{id}/necesidades", campania).session(sesion)
                        .param(csrf.getParameterName(), csrf.getToken())
                        .param("nombre", "Leche").param("subcategoria", "Bebidas").param("cantidadObjetivo", "12,5")
                        .param("unidad", "litros").param("tipo", "RECURRENTE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/entidad/panel"));
        assertThat(api.cuerpoEnviado).containsEntry("cantidadObjetivo", new BigDecimal("12.5"))
                .containsEntry("unidad", "litros");
    }

    @Test
    @DisplayName("El registro de la entidad pide la ubicación (opcional) para el mapa")
    void registroConUbicacion() throws Exception {
        mvc.perform(get("/entidad/registro").sessionAttr(SesionUsuario.ATRIBUTO, entidad))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"latitud\"")))
                .andExpect(content().string(containsString("name=\"longitud\"")))
                .andExpect(content().string(containsString("Usar mi ubicación actual")));
    }

    @Test
    @DisplayName("La administración ve el menú con sus pantallas de Donaciones")
    void menuDeAdministracion() throws Exception {
        SesionUsuario admin = new SesionUsuario("admin@donatrack.org", "Admin", SesionUsuario.ADMINISTRADOR, "jwt",
                Instant.now().plusSeconds(600));

        mvc.perform(get("/admin/donaciones").sessionAttr(SesionUsuario.ATRIBUTO, admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/admin/panel\"")))
                .andExpect(content().string(containsString("href=\"/admin/donantes\"")));
    }
}
