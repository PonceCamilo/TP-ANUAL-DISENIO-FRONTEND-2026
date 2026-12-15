package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.comun.seguridad.SesionUsuario;
import ar.utn.donatrack.frontend.donaciones.services.Pagina;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Las pantallas de administración se renderizan de verdad (Thymeleaf incluido)
 * con datos con la forma que devuelve servicio-donaciones. Un error en una
 * plantilla se detecta acá y no recién en el navegador.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("Pantallas de administración de donaciones")
class PantallasAdminTest {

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

    private final SesionUsuario admin = new SesionUsuario("admin@donatrack.org", "Admin Uno",
            "ADMINISTRADOR", "jwt", Instant.now().plusSeconds(600));

    @BeforeEach
    void datosBase() {
        api.pagina = new Pagina(List.of(), 1, 0, 0);
        api.donacion = DonacionesApiFalsa.donacion(UUID.randomUUID(), "EN_DEPOSITO");
        api.candidatos = Map.of("rankings", List.of(), "coincidencias", List.of());
        api.pendientes = List.of();
        api.enDeposito = List.of();
        api.paraDespachar = List.of();
        api.entidades = List.of();
        api.entidad = Map.of("id", UUID.randomUUID().toString(), "razonSocial", "Comedor Los Pibes");
        api.opcionesDelCatalogo = Map.of();
        api.subcategoriasDelCatalogo = List.of();
    }

    @Test
    void registrarNecesidadDentroDeUnaCampania() throws Exception {
        UUID entidadId = UUID.randomUUID();
        UUID campaniaId = UUID.randomUUID();
        api.entidad = Map.of("id", entidadId.toString(), "razonSocial", "Comedor",
                "campanias", List.of(Map.of("idCampania", campaniaId.toString(), "descripcionGeneral", "Invierno")));
        String ruta = "/admin/entidades/" + entidadId;
        mvc.perform(comoAdmin(ruta)).andExpect(status().isOk())
                .andExpect(content().string(containsString(ruta + "/campanias/" + campaniaId + "/necesidades/nueva")))
                .andExpect(content().string(containsString("Registrar necesidad")));
        mvc.perform(comoAdmin(ruta + "/campanias/" + campaniaId + "/necesidades/nueva"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"nombre\"")))
                .andExpect(content().string(containsString("name=\"subcategoria\"")))
                .andExpect(content().string(containsString("name=\"subcategoriaOtra\"")))
                .andExpect(content().string(containsString("name=\"descripcion\"")))
                .andExpect(content().string(containsString("name=\"cantidadObjetivo\"")))
                .andExpect(content().string(containsString("name=\"unidad\"")))
                .andExpect(content().string(containsString("name=\"tipo\"")))
                .andExpect(content().string(containsString("name=\"periodo\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("action=\"" + ruta + "/campanias/" + campaniaId + "/necesidades\"")));
    }

    @Test
    void crearCampaniaDesdeEntidadSinCampanias() throws Exception {
        UUID id = UUID.randomUUID();
        api.entidad = Map.of("id", id.toString(), "razonSocial", "Comedor");
        mvc.perform(comoAdmin("/admin/entidades/" + id)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Crear campaña")));
        mvc.perform(comoAdmin("/admin/entidades/" + id + "/campanias/nueva"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"descripcionGeneral\"")))
                .andExpect(content().string(containsString("name=\"fechaInicio\"")))
                .andExpect(content().string(containsString("name=\"fechaFin\"")));
    }

    @Test
    void formularioRechazaCampaniaDeOtraEntidad() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(comoAdmin("/admin/entidades/" + id + "/campanias/" + UUID.randomUUID() + "/necesidades/nueva"))
                .andExpect(redirectedUrl("/admin/entidades/" + id));
    }

    private MockHttpServletRequestBuilder comoAdmin(String ruta) {
        return get(ruta).sessionAttr(SesionUsuario.ATRIBUTO, admin);
    }

    @Nested
    @DisplayName("Acceso")
    class Acceso {

        @Test
        @DisplayName("Sin sesión no se ve ninguna pantalla de administración: lleva al ingreso de la administración")
        void sinSesion() throws Exception {
            // Con el login real (rama de Lucía), SesionInterceptor manda las rutas /admin al ingreso interno.
            mvc.perform(get("/admin/donaciones")).andExpect(redirectedUrl("/admin/ingreso?sesion=expirada"));
            mvc.perform(get("/admin/donantes/importar")).andExpect(redirectedUrl("/admin/ingreso?sesion=expirada"));
            mvc.perform(get("/admin/entidades")).andExpect(redirectedUrl("/admin/ingreso?sesion=expirada"));
        }

        @Test
        @DisplayName("Un donante que escribe la dirección a mano vuelve a su panel")
        void donante() throws Exception {
            SesionUsuario donante = new SesionUsuario("ana@example.com", "Ana", "DONANTE", "jwt",
                    Instant.now().plusSeconds(600));
            mvc.perform(get("/admin/donaciones/despachos").sessionAttr(SesionUsuario.ATRIBUTO, donante))
                    .andExpect(redirectedUrl("/donante/panel"));
        }
    }

    @Nested
    @DisplayName("Donaciones")
    class Donaciones {

        @Test
        @DisplayName("Listado con resultados, filtros y paginador")
        void listado() throws Exception {
            api.pagina = new Pagina(List.of(api.donacion), 1, 2, 21);

            mvc.perform(comoAdmin("/admin/donaciones").param("estado", "EN_DEPOSITO"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Camperas de invierno")))
                    .andExpect(content().string(containsString("21 donaciones")))
                    .andExpect(content().string(containsString("Página 1 de 2")))
                    .andExpect(content().string(containsString("aria-current=\"page\"")));
        }

        @Test
        @DisplayName("Listado vacío con su estado vacío")
        void listadoVacio() throws Exception {
            mvc.perform(comoAdmin("/admin/donaciones"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("No hay donaciones para mostrar")));
        }

        @Test
        @DisplayName("Detalle en depósito: elegir entidad y dar de baja (Vencida, solo si algún bien venció)")
        void detalleEnDeposito() throws Exception {
            mvc.perform(comoAdmin("/admin/donaciones/" + api.donacion.get("id")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Elegir entidad")))
                    .andExpect(content().string(not(containsString("value=\"VENCIDA\""))))
                    .andExpect(content().string(containsString("Ana Pérez")))
                    .andExpect(content().string(containsString("Dar de baja")))
                    .andExpect(content().string(not(containsString("Despachar con"))));
        }

        @Test
        @DisplayName("Detalle asignado: se despacha a logística y muestra la entidad")
        void detalleAsignada() throws Exception {
            api.donacion = DonacionesApiFalsa.donacion(UUID.randomUUID(), "ASIGNACION_REALIZADA");
            api.donacion.put("idEntidadBeneficiaria", api.entidad.get("id"));

            mvc.perform(comoAdmin("/admin/donaciones/" + api.donacion.get("id")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Despachar con")))
                    .andExpect(content().string(containsString("Ya tiene destino")))
                    .andExpect(content().string(containsString("Comedor Los Pibes")))
                    .andExpect(content().string(not(containsString("Corrección manual"))))
                    .andExpect(content().string(not(containsString("name=\"estado\""))));
        }

        @Test
        @DisplayName("Candidatos agrupados por algoritmo, con el puesto y el botón para asignar")
        void candidatos() throws Exception {
            api.candidatos = Map.of(
                    "rankings", List.of(Map.of("algoritmo", "PRIORIDAD_SUBATENDIDOS",
                            "entidades", List.of(Map.of("id", UUID.randomUUID().toString(), "razonSocial", "Hogar Belén")))),
                    "coincidencias", List.of());

            mvc.perform(comoAdmin("/admin/donaciones/" + api.donacion.get("id") + "/candidatos"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Prioridad a las menos atendidas")))
                    .andExpect(content().string(containsString("Hogar Belén")))
                    .andExpect(content().string(containsString("Asignar a Hogar Belén")));
        }

        @Test
        @DisplayName("Entrega 6: candidatos en una sola lista, con la recomendada y lo que le falta a cada una")
        void candidatosUnificados() throws Exception {
            Map<String, Object> hogar = Map.of("id", UUID.randomUUID().toString(), "razonSocial", "Hogar Belén",
                    "campanias", List.of(Map.of("necesidades", List.of(Map.of("nombre", "Frazadas", "subcategoria", "Abrigo",
                            "cantidadObjetivo", 30, "cantidadRecibida", 10, "unidad", "unidades", "satisfecha", false)))));
            api.candidatos = Map.of(
                    "rankings", List.of(Map.of("algoritmo", "COMPATIBILIDAD_SEMANTICA", "entidades", List.of(hogar)),
                            Map.of("algoritmo", "PRIORIDAD_SUBATENDIDOS", "entidades", List.of(hogar))),
                    "coincidencias", List.of(hogar));
            // las necesidades al día se piden a la entidad (GET /entidades/{id}), no se toman del ranking
            api.entidad = hogar;

            mvc.perform(comoAdmin("/admin/donaciones/" + api.donacion.get("id") + "/candidatos"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Recomendada")))
                    .andExpect(content().string(containsString("le faltan <span>20 unidades</span>")))
                    .andExpect(content().string(not(containsString("Entidades que piden esta subcategoría"))));
        }

        @Test
        @DisplayName("Entrega 6: el detalle en depósito permite repartir la donación")
        void detalleConDivision() throws Exception {
            mvc.perform(comoAdmin("/admin/donaciones/" + api.donacion.get("id")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Repartir entre varias entidades")))
                    .andExpect(content().string(containsString("/dividir")));
        }

        @Test
        @DisplayName("Entrega 7: 4,5 kg de un solo alimento se pueden repartir de a 0,01, con teclado decimal")
        void detalleConDivisionDecimal() throws Exception {
            Map<String, Object> donacion = new java.util.HashMap<>(api.donacion);
            Map<String, Object> arroz = new java.util.HashMap<>();
            arroz.put("id", "b1");
            arroz.put("descripcion", "Arroz");
            arroz.put("cantidad", 4.5);
            arroz.put("unidad", "kg");
            arroz.put("esNuevo", null);
            arroz.put("fechaVencimiento", "2027-01-01");
            donacion.put("bienes", List.of(arroz));
            api.donacion = donacion;

            mvc.perform(comoAdmin("/admin/donaciones/" + donacion.get("id")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("4,5 kg")))
                    .andExpect(content().string(containsString("(hay 4,5 kg)")))
                    .andExpect(content().string(containsString("max=\"4.5\" value=\"0\" step=\"0.01\"")))
                    .andExpect(content().string(containsString("inputmode=\"decimal\"")));
        }

        @Test
        @DisplayName("Entrega 7: una sola campera no se puede repartir")
        void unaSolaUnidadNoSeReparte() throws Exception {
            Map<String, Object> donacion = new java.util.HashMap<>(api.donacion);
            Map<String, Object> campera = new java.util.HashMap<>();
            campera.put("id", "b1");
            campera.put("descripcion", "Campera");
            campera.put("cantidad", 1);
            campera.put("unidad", "unidades");
            campera.put("esNuevo", true);
            campera.put("fechaVencimiento", null);
            donacion.put("bienes", List.of(campera));
            api.donacion = donacion;

            mvc.perform(comoAdmin("/admin/donaciones/" + donacion.get("id")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("Repartir entre varias entidades"))));
        }

        private org.springframework.test.web.servlet.ResultActions detalleEn(String estado, boolean conVencidos)
                throws Exception {
            Map<String, Object> donacion = new java.util.HashMap<>(DonacionesApiFalsa.donacion(UUID.randomUUID(), estado));
            donacion.put("tieneBienesVencidos", conVencidos);
            api.donacion = donacion;
            return mvc.perform(comoAdmin("/admin/donaciones/" + donacion.get("id"))).andExpect(status().isOk());
        }

        @Test
        @DisplayName("Entrega 7: Qué sigue en depósito: elegir entidad y repartir, sin Vencida ni correcciones")
        void queSigueEnDeposito() throws Exception {
            detalleEn("EN_DEPOSITO", false)
                    .andExpect(content().string(containsString("Qué sigue")))
                    .andExpect(content().string(containsString("Elegir entidad")))
                    .andExpect(content().string(containsString("<summary>Repartir entre varias entidades</summary>")))
                    .andExpect(content().string(containsString("Dar de baja")))
                    .andExpect(content().string(not(containsString("Marcar como vencida"))))
                    .andExpect(content().string(not(containsString("Corrección manual"))))
                    .andExpect(content().string(not(containsString("name=\"estado\""))));
        }

        @Test
        @DisplayName("Entrega 7: con bienes vencidos, Marcar como vencida con confirmación y sin Elegir entidad")
        void queSigueConVencidos() throws Exception {
            detalleEn("EN_DEPOSITO", true)
                    .andExpect(content().string(containsString("data-modal=\"confirmar-vencida\"")))
                    .andExpect(content().string(containsString("id=\"confirmar-vencida\"")))
                    .andExpect(content().string(containsString("name=\"estado\" value=\"VENCIDA\"")))
                    .andExpect(content().string(containsString("Tiene bienes vencidos")))
                    .andExpect(content().string(not(containsString("Elegir entidad"))));
        }

        @Test
        @DisplayName("Entrega 7: lista para entregar espera a Logística; pasar a En camino es una corrección manual")
        void queSigueListaParaEntregar() throws Exception {
            detalleEn("LISTA_PARA_ENTREGAR", false)
                    .andExpect(content().string(containsString("Esperando que Logística inicie el recorrido")))
                    .andExpect(content().string(containsString("Corrección manual (si Logística no avisó)")))
                    .andExpect(content().string(containsString("Logística no se entera")))
                    .andExpect(content().string(containsString("name=\"estado\" value=\"EN_TRASLADO\"")))
                    .andExpect(content().string(containsString("Pasar a En camino")))
                    .andExpect(content().string(not(containsString("Repartir entre varias entidades"))));
        }

        @Test
        @DisplayName("Entrega 7: en camino, Entregada o Entrega fallida a mano, y el motivo solo para la fallida")
        void queSigueEnCamino() throws Exception {
            detalleEn("EN_TRASLADO", false)
                    .andExpect(content().string(containsString("Logística informa cuando se entrega")))
                    .andExpect(content().string(containsString("value=\"ENTREGADA\" required")))
                    .andExpect(content().string(containsString("value=\"ENTREGA_FALLIDA\" required")))
                    .andExpect(content().string(containsString("data-muestra-si=\"estado=ENTREGA_FALLIDA\" hidden")));
        }

        @Test
        @DisplayName("Entrega 7: tras una entrega fallida, volver al depósito con confirmación o reenviar como corrección")
        void queSigueEntregaFallida() throws Exception {
            detalleEn("ENTREGA_FALLIDA", false)
                    .andExpect(content().string(containsString("data-modal=\"confirmar-deposito\"")))
                    .andExpect(content().string(containsString("name=\"estado\" value=\"EN_DEPOSITO\"")))
                    .andExpect(content().string(containsString("Pasar a En camino")));
        }

        @Test
        @DisplayName("Entrega 7: una donación entregada ya terminó su recorrido")
        void queSigueEntregada() throws Exception {
            detalleEn("ENTREGADA", false)
                    .andExpect(content().string(containsString("Esta donación ya terminó su recorrido.")))
                    .andExpect(content().string(not(containsString("Corrección manual"))))
                    .andExpect(content().string(not(containsString("Elegir entidad"))));
        }

        @Test
        @DisplayName("Entrega 7: en depósito se ofrece Corregir datos; la baja pide motivo")
        void corregirYBajaConMotivo() throws Exception {
            detalleEn("EN_DEPOSITO", false)
                    .andExpect(content().string(containsString("/corregir\"")))
                    .andExpect(content().string(containsString("Corregir datos")))
                    .andExpect(content().string(containsString("id=\"confirmar-baja\"")))
                    .andExpect(content().string(containsString("name=\"motivo\" maxlength=\"500\" required")))
                    .andExpect(content().string(containsString("Si solo se cargó mal, mejor corregí los datos.")));
            detalleEn("ASIGNACION_REALIZADA", false)
                    .andExpect(content().string(not(containsString("Corregir datos"))))
                    .andExpect(content().string(containsString("id=\"confirmar-baja\"")));
        }

        @Test
        @DisplayName("Entrega 7: el historial nombra la corrección por lo que hizo, no por el estado")
        void historialConCorreccion() throws Exception {
            Map<String, Object> donacion = new java.util.HashMap<>(DonacionesApiFalsa.donacion(UUID.randomUUID(), "EN_DEPOSITO"));
            Map<String, Object> correccion = new java.util.HashMap<>();
            correccion.put("estadoPrevio", "EN_DEPOSITO");
            correccion.put("estado", "EN_DEPOSITO");
            correccion.put("nombreTransicion", "Corrección de datos");
            correccion.put("fechaHora", "2026-11-06T09:00:00");
            correccion.put("justificacion", "Abrigo → Bebidas. Antes: 3 unidades de Campera. Motivo: eran botellas");
            List<Object> historial = new java.util.ArrayList<>((List<?>) donacion.get("historialEstados"));
            historial.add(correccion);
            donacion.put("historialEstados", historial);
            api.donacion = donacion;

            mvc.perform(comoAdmin("/admin/donaciones/" + donacion.get("id")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("<p class=\"item-titulo\">Corrección de datos</p>")))
                    .andExpect(content().string(containsString("Abrigo → Bebidas. Antes: 3 unidades de Campera.")));
        }

        @Test
        @DisplayName("Entrega 7: Corregir datos viene con lo cargado: Abrigo marcado, la cantidad y nuevo/usado")
        void pantallaDeCorreccion() throws Exception {
            mvc.perform(comoAdmin("/admin/donaciones/" + api.donacion.get("id") + "/corregir"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Corregir los datos")))
                    .andExpect(content().string(containsString("value=\"Abrigo\" required data-unidades=\"unidades\" data-tipo-bien=\"CON_ESTADO\" data-subtipos=\"Buzos|Camperas|Remeras|Zapatillas|Zapatos|Otro\" checked=\"checked\"")))
                    .andExpect(content().string(containsString("name=\"bienes[0].cantidad\"")))
                    .andExpect(content().string(containsString("value=\"3\"")))
                    .andExpect(content().string(containsString("value=\"Campera talle M\"")))
                    .andExpect(content().string(containsString("name=\"esNuevo\" value=\"true\" required checked=\"checked\"")))
                    .andExpect(content().string(containsString("id=\"motivo\" name=\"motivo\" required")))
                    .andExpect(content().string(containsString("name=\"_csrf\"")));
        }

        @Test
        @DisplayName("Entrega 7: Arroz queda como subcategoría de Alimentos, marcada, con su fecha")
        void correccionDeSubcategoriaLibre() throws Exception {
            Map<String, Object> donacion = new java.util.HashMap<>(DonacionesApiFalsa.donacion(UUID.randomUUID(), "EN_DEPOSITO"));
            donacion.put("subcategoria", "Arroz");
            Map<String, Object> arroz = new java.util.HashMap<>();
            arroz.put("descripcion", "Arroz largo fino");
            arroz.put("cantidad", 4.5);
            arroz.put("unidad", "kg");
            arroz.put("esNuevo", null);
            arroz.put("fechaVencimiento", "2027-03-01");
            donacion.put("bienes", List.of(arroz));
            api.donacion = donacion;

            mvc.perform(comoAdmin("/admin/donaciones/" + donacion.get("id") + "/corregir"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("value=\"Alimentos\" required data-unidades=\"kg\" data-tipo-bien=\"PERECIBLE\" data-subtipos=\"Arroz|Carne|Harina|Huevos|Polenta|Otro\" checked=\"checked\"")))
                    .andExpect(content().string(containsString("value=\"Arroz\" selected=\"selected\"")))
                    .andExpect(content().string(containsString("value=\"4.5\"")))
                    .andExpect(content().string(containsString("value=\"2027-03-01\"")))
                    .andExpect(content().string(containsString("step=\"0.01\"")));
        }

        @Test
        @DisplayName("Entrega 7: a la candidata le faltan 10,25 litros (con coma decimal)")
        void candidatosConDecimales() throws Exception {
            Map<String, Object> hogar = Map.of("id", UUID.randomUUID().toString(), "razonSocial", "Hogar Belén",
                    "campanias", List.of(Map.of("necesidades", List.of(Map.of("nombre", "Leche", "subcategoria", "Abrigo",
                            "cantidadObjetivo", 12.5, "cantidadRecibida", 2.25, "unidad", "litros", "satisfecha", false)))));
            api.candidatos = Map.of(
                    "rankings", List.of(Map.of("algoritmo", "COMPATIBILIDAD_SEMANTICA", "entidades", List.of(hogar))),
                    "coincidencias", List.of(hogar));
            api.entidad = hogar;

            mvc.perform(comoAdmin("/admin/donaciones/" + api.donacion.get("id") + "/candidatos"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("le faltan <span>10,25 litros</span>")))
                    .andExpect(content().string(containsString("(recibió 2,25 de 12,5)")));
        }

        @Test
        @DisplayName("Bandeja de por asignar")
        void porAsignar() throws Exception {
            String id = UUID.randomUUID().toString();
            api.enDeposito = List.of(Map.of("id", id, "descripcion", "Frazadas", "subcategoria", "Abrigo"));
            api.pendientes = List.of(Map.of("idDonacion", id, "fechaCalculo", "2026-11-10T03:00:00",
                    "rankings", List.of(), "coincidencias", List.of(Map.of("id", "e1"), Map.of("id", "e2"))));

            mvc.perform(comoAdmin("/admin/donaciones/por-asignar"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Frazadas")))
                    .andExpect(content().string(containsString("2 entidades sugeridas")));
        }

        @Test
        @DisplayName("Despachos con casillas para elegir y el proveedor")
        void despachos() throws Exception {
            api.entidades = List.of(Map.of("id", "e1", "razonSocial", "Escuela 12"));
            api.paraDespachar = List.of(Map.of("id", UUID.randomUUID().toString(), "descripcion", "Útiles",
                    "subcategoria", "Útiles escolares", "idEntidadBeneficiaria", "e1"));

            mvc.perform(comoAdmin("/admin/donaciones/despachos"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("type=\"checkbox\" name=\"ids\"")))
                    .andExpect(content().string(containsString("Escuela 12")));
        }

        @Test
        @DisplayName("Formulario para registrar una donación a nombre de un donante")
        void nueva() throws Exception {
            mvc.perform(comoAdmin("/admin/donaciones/nueva"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("name=\"idDonante\"")))
                    .andExpect(content().string(containsString("name=\"_csrf\"")));
        }
    }

    @Nested
    @DisplayName("Donantes y entidades")
    class DonantesYEntidades {

        @Test
        @DisplayName("Entrega 6: el detalle de una entidad muestra sus necesidades con unidad y avance")
        void detalleDeEntidad() throws Exception {
            api.entidad = Map.of("id", UUID.randomUUID().toString(), "razonSocial", "Comedor Los Pibes",
                    "direccion", Map.of("calle", "Medrano", "numero", 951, "codigoPostal", "C1179",
                            "localidad", Map.of("nombre", "Almagro", "provincia", Map.of("nombre", "Ciudad Autónoma de Buenos Aires")),
                            "latitud", -34.6, "longitud", -58.42),
                    "contactos", List.of(Map.of("tipo", "EMAIL", "valor", "contacto@comedor.org")),
                    "representantes", List.of(Map.of("nombre", "Ana", "apellido", "Pérez")),
                    "campanias", List.of(Map.of("idCampania", UUID.randomUUID().toString(), "descripcionGeneral", "Invierno", "necesidades", List.of(
                            Map.of("nombre", "Arroz", "subcategoria", "Alimentos", "cantidadObjetivo", 30,
                                    "cantidadRecibida", 10, "unidad", "kg", "satisfecha", false)))));

            mvc.perform(comoAdmin("/admin/entidades/" + api.entidad.get("id")))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Comedor Los Pibes")))
                    .andExpect(content().string(containsString("10 de 30 kg")))
                    .andExpect(content().string(containsString("20 kg")))
                    .andExpect(content().string(containsString("Almagro, Ciudad Autónoma de Buenos Aires")))
                    .andExpect(content().string(containsString("google.com/maps")));
        }

        @Test
        @DisplayName("Entrega 6: la vista de todas las necesidades")
        void todasLasNecesidades() throws Exception {
            api.entidades = List.of(Map.of("id", UUID.randomUUID().toString(), "razonSocial", "Escuela 12",
                    "campanias", List.of(Map.of("necesidades", List.of(Map.of("nombre", "Cuadernos",
                            "subcategoria", "Útiles escolares", "cantidadObjetivo", 50, "cantidadRecibida", 0, "satisfecha", false))))));

            mvc.perform(comoAdmin("/admin/entidades/necesidades"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Escuela 12")))
                    .andExpect(content().string(containsString("Cuadernos")))
                    .andExpect(content().string(containsString("0 de 50 unidades")));
        }

        @Test
        @DisplayName("Listado de donantes con nombre, estado y acciones")
        void donantes() throws Exception {
            api.pagina = new Pagina(List.of(
                    Map.of("id", UUID.randomUUID().toString(), "nombre", "Ana", "apellido", "Pérez", "email", "ana@example.com",
                            "tipoDocumento", "DNI", "numeroDocumento", "30111222", "estado", "ACTIVO"),
                    Map.of("id", UUID.randomUUID().toString(), "razonSocial", "Fundación Sur", "email", "info@sur.org",
                            "tipoDocumento", "CUIT", "numeroDocumento", "30712345678", "estado", "BLOQUEADO")), 1, 1, 2);

            mvc.perform(comoAdmin("/admin/donantes"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Ana Pérez")))
                    .andExpect(content().string(containsString("Fundación Sur")))
                    .andExpect(content().string(containsString("Bloqueada")))
                    .andExpect(content().string(containsString("Cambiar estado")));
        }

        @Test
        @DisplayName("Alta de donante con los datos de persona y de organización")
        void altaDonante() throws Exception {
            mvc.perform(comoAdmin("/admin/donantes/nuevo"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("data-muestra-si=\"tipo=JURIDICA\"")))
                    .andExpect(content().string(containsString("value=\"PASAPORTE\"")));
        }

        @Test
        @DisplayName("Importación: el formulario y el resumen con las filas que fallaron")
        void importar() throws Exception {
            Map<String, Object> resumen = Map.of("totalProcesadas", 4, "creadas", 2, "actualizadas", 1, "conError", 1,
                    "errores", List.of(Map.of("numeroLinea", 3, "email", "mal@ejemplo", "detalle", "Email inválido")),
                    "erroresOmitidos", 0);

            mvc.perform(comoAdmin("/admin/donantes/importar").flashAttr("resumen", resumen))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("enctype=\"multipart/form-data\"")))
                    .andExpect(content().string(containsString("Línea 3")))
                    .andExpect(content().string(containsString("Email inválido")));
        }

        @Test
        @DisplayName("Listado de entidades con su localidad y la baja")
        void entidades() throws Exception {
            api.pagina = new Pagina(List.of(Map.of("id", UUID.randomUUID().toString(), "razonSocial", "Comedor Los Pibes",
                    "direccion", Map.of("localidad", Map.of("nombre", "Lanús")), "campanias", List.of(Map.of()))), 1, 1, 1);

            mvc.perform(comoAdmin("/admin/entidades"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Comedor Los Pibes")))
                    .andExpect(content().string(containsString("Lanús")))
                    .andExpect(content().string(containsString("1 campaña")))
                    .andExpect(content().string(containsString("Eliminar Comedor Los Pibes")));
        }
    }

    @Test
    @DisplayName("Subcategorías: lista por categoría, con cuántas donaciones las usan y el botón para borrar")
    void pantallaDeSubcategorias() throws Exception {
        api.subcategoriasDelCatalogo = List.of(
                Map.of("id", 11, "nombre", "Agua", "categoria", "BEBIDAS", "nombreCategoria", "Bebidas y líquidos", "donaciones", 1),
                Map.of("id", 12, "nombre", "Aguas", "categoria", "BEBIDAS", "nombreCategoria", "Bebidas y líquidos", "donaciones", 0));

        mvc.perform(comoAdmin("/admin/donaciones/subcategorias"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bebidas y líquidos")))
                .andExpect(content().string(containsString("1 donación la usa")))
                .andExpect(content().string(containsString("Ninguna donación la usa")))
                .andExpect(content().string(containsString("/admin/donaciones/subcategorias/11/borrar")))
                .andExpect(content().string(containsString("aria-current=\"page\"")));
    }

    @Test
    @DisplayName("Subcategorías: las propuestas pendientes se ven arriba, con aprobar y unificar")
    void pantallaDePropuestas() throws Exception {
        api.opcionesDelCatalogo = Map.of("BEBIDAS", List.of("Aguas", "Agua tónica"));
        api.propuestas = List.of(Map.of("id", 7, "nombre", "Agua de coco", "categoria", "BEBIDAS",
                "nombreCategoria", "Bebidas y líquidos", "estado", "PROPUESTA", "donaciones", 2, "necesidades", 1));

        mvc.perform(comoAdmin("/admin/donaciones/subcategorias"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Propuestas pendientes")))
                .andExpect(content().string(containsString("Agua de coco")))
                .andExpect(content().string(containsString("2 donaciones")))
                .andExpect(content().string(containsString("/admin/donaciones/subcategorias/7/aprobar")))
                .andExpect(content().string(containsString("/admin/donaciones/subcategorias/7/unificar")))
                .andExpect(content().string(containsString("<option value=\"Agua tónica\">Agua tónica</option>")));
    }

    @Test
    @DisplayName("Detalle: una donación con una subcategoría propuesta se muestra como Otro, con los dos botones")
    void detalleConPropuesta() throws Exception {
        api.opcionesDelCatalogo = Map.of("BEBIDAS", List.of("Aguas"));
        api.propuestas = List.of(Map.of("id", 7, "nombre", "Agua de coco", "categoria", "BEBIDAS",
                "nombreCategoria", "Bebidas y líquidos", "estado", "PROPUESTA", "donaciones", 1, "necesidades", 0));
        Map<String, Object> donacion = new java.util.HashMap<>(DonacionesApiFalsa.donacion(UUID.randomUUID(), "EN_DEPOSITO"));
        donacion.put("subcategoria", "agua de coco");
        donacion.put("categoria", "BEBIDAS");
        donacion.put("subcategoriaPropuesta", true);
        api.donacion = donacion;

        mvc.perform(comoAdmin("/admin/donaciones/" + donacion.get("id")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Otro: agua de coco (propuesta)")))
                .andExpect(content().string(containsString("Subcategoría propuesta")))
                .andExpect(content().string(containsString("/admin/donaciones/subcategorias/7/aprobar")))
                .andExpect(content().string(containsString("<option value=\"Aguas\">Aguas</option>")))
                .andExpect(content().string(containsString("value=\"/admin/donaciones/" + donacion.get("id") + "\"")));
    }

    @Test
    @DisplayName("Corregir una donación con una propuesta: queda elegido Otro con lo que se escribió")
    void correccionConPropuesta() throws Exception {
        api.opcionesDelCatalogo = Map.of("BEBIDAS", List.of("Aguas"));
        Map<String, Object> donacion = new java.util.HashMap<>(DonacionesApiFalsa.donacion(UUID.randomUUID(), "EN_DEPOSITO"));
        donacion.put("subcategoria", "Agua de coco");
        donacion.put("categoria", "BEBIDAS");
        donacion.put("subcategoriaPropuesta", true);
        api.donacion = donacion;

        mvc.perform(comoAdmin("/admin/donaciones/" + donacion.get("id") + "/corregir"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"Agua de coco\"")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("que ya no está en la lista"))));
    }

    @Test
    @DisplayName("Corregir: las opciones salen del catálogo y, si la que tenía se borró, se avisa cuál era")
    void correccionConElCatalogo() throws Exception {
        api.opcionesDelCatalogo = Map.of("BEBIDAS", List.of("Aguas", "Agua tónica"));
        Map<String, Object> donacion = new java.util.HashMap<>(DonacionesApiFalsa.donacion(UUID.randomUUID(), "EN_DEPOSITO"));
        donacion.put("subcategoria", "Agua");
        donacion.put("categoria", "BEBIDAS");
        Map<String, Object> agua = new java.util.HashMap<>();
        agua.put("descripcion", "Botellas");
        agua.put("cantidad", 6);
        agua.put("unidad", "litros");
        agua.put("esNuevo", null);
        agua.put("fechaVencimiento", "2027-03-01");
        donacion.put("bienes", List.of(agua));
        api.donacion = donacion;

        mvc.perform(comoAdmin("/admin/donaciones/" + donacion.get("id") + "/corregir"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-subtipos=\"Aguas|Agua tónica|Otro\"")))
                .andExpect(content().string(containsString("<strong>Agua</strong>, que ya no está en la lista")));
    }
}
