package ar.utn.donatrack.frontend.donaciones.controller;

import ar.utn.donatrack.frontend.comun.config.FrontendProperties;
import ar.utn.donatrack.frontend.comun.exceptions.ApiException;
import ar.utn.donatrack.frontend.comun.seguridad.SesionUsuario;
import ar.utn.donatrack.frontend.donaciones.services.ImportacionCsvClient;
import ar.utn.donatrack.frontend.donaciones.services.Pagina;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import static org.assertj.core.api.Assertions.assertThat;

/** Lo que deciden los controllers de administración antes y después de llamar al servicio. */
@DisplayName("Controllers de administración de donaciones")
class AdminControllersTest {

    private final DonacionesApiFalsa api = new DonacionesApiFalsa();
    private final RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
    private final ExtendedModelMap model = new ExtendedModelMap();

    private Object toast() {
        return flash.getFlashAttributes().get("toast");
    }

    private Object tipoDeToast() {
        return flash.getFlashAttributes().get("toastTipo");
    }

    @Nested
    @DisplayName("Donaciones")
    class Donaciones {

        private final AdminDonacionesController controller = new AdminDonacionesController(api);
        private final UUID id = UUID.randomUUID();

        @Test
        @DisplayName("El listado pasa los filtros al servicio y arma los links de página conservándolos")
        void listado() {
            api.pagina = new Pagina(List.of(Map.of("id", "d1")), 1, 3, 45);

            String vista = controller.listado("EN_DEPOSITO", "ropa", "2026-10-01", "2026-10-31", true, 1, model);

            assertThat(vista).isEqualTo("donaciones/admin/donaciones");
            assertThat(api.filtrosPedidos).containsEntry("estado", "EN_DEPOSITO")
                    .containsEntry("categoria", "ROPA")
                    .containsEntry("desde", LocalDate.of(2026, 10, 1))
                    .containsEntry("vencidas", true);
            assertThat(api.paginaPedida).isEqualTo(1);
            assertThat(model.get("urlAnterior")).isEqualTo(
                    "/admin/donaciones?estado=EN_DEPOSITO&categoria=ROPA&desde=2026-10-01&hasta=2026-10-31&vencidas=true");
            assertThat((String) model.get("urlSiguiente")).endsWith("&page=2");
            assertThat(model.get("aviso")).isNull();
        }

        @Test
        @DisplayName("Subcategorías: se agrupan por categoría y borrar una vuelve a la lista con aviso")
        void subcategorias() {
            api.subcategoriasDelCatalogo = List.of(
                    Map.of("id", 1, "nombre", "Agua", "categoria", "BEBIDAS", "nombreCategoria", "Bebidas y líquidos", "donaciones", 0),
                    Map.of("id", 2, "nombre", "Aguas", "categoria", "BEBIDAS", "nombreCategoria", "Bebidas y líquidos", "donaciones", 3),
                    Map.of("id", 3, "nombre", "Arroz", "categoria", "ALIMENTOS", "nombreCategoria", "Alimentos", "donaciones", 1));

            assertThat(controller.subcategorias(model)).isEqualTo("donaciones/admin/subcategorias");
            @SuppressWarnings("unchecked")
            var porCategoria = (Map<String, List<Map<String, Object>>>) model.get("porCategoria");
            assertThat(porCategoria).containsOnlyKeys("Bebidas y líquidos", "Alimentos");
            assertThat(porCategoria.get("Bebidas y líquidos")).hasSize(2);

            String destino = controller.borrarSubcategoria(1, "Agua", flash);
            assertThat(destino).isEqualTo("redirect:/admin/donaciones/subcategorias");
            assertThat(api.acciones).containsExactly("borrarSubcategoria 1");
            assertThat((String) toast()).contains("«Agua»");
        }

        @Test
        @DisplayName("Subcategorías: las propuestas traen con cuáles de su categoría se pueden unificar, y las de "
                + "la lista, las demás de su categoría")
        void propuestas() {
            api.opcionesDelCatalogo = Map.of("BEBIDAS", List.of("Agua", "Aguas"));
            api.subcategoriasDelCatalogo = List.of(
                    Map.of("id", 1, "nombre", "Agua", "categoria", "BEBIDAS", "nombreCategoria", "Bebidas y líquidos", "donaciones", 0));
            api.propuestas = List.of(Map.of("id", 7, "nombre", "Agua de coco", "categoria", "BEBIDAS",
                    "nombreCategoria", "Bebidas y líquidos", "estado", "PROPUESTA", "donaciones", 2, "necesidades", 0));

            controller.subcategorias(model);

            @SuppressWarnings("unchecked")
            var propuestas = (List<Map<String, Object>>) model.get("propuestas");
            assertThat(propuestas).singleElement().satisfies(p ->
                    assertThat(p).containsEntry("nombre", "Agua de coco").containsEntry("existentes", List.of("Agua", "Aguas")));
            @SuppressWarnings("unchecked")
            var porCategoria = (Map<String, List<Map<String, Object>>>) model.get("porCategoria");
            assertThat(porCategoria.get("Bebidas y líquidos").getFirst()).containsEntry("existentes", List.of("Aguas"));
        }

        @Test
        @DisplayName("Subcategorías: aprobar una propuesta vuelve a donde estaba, con aviso")
        void aprobarPropuesta() {
            UUID id = UUID.randomUUID();

            String destino = controller.aprobarSubcategoria(7, "Agua de coco", "/admin/donaciones/" + id, flash);

            assertThat(destino).isEqualTo("redirect:/admin/donaciones/" + id);
            assertThat(api.acciones).containsExactly("aprobarSubcategoria 7");
            assertThat((String) toast()).contains("«Agua de coco»").contains("a la lista");
        }

        @Test
        @DisplayName("Subcategorías: unificar manda la existente y avisa cuántas donaciones y necesidades cambiaron")
        void unificarPropuesta() {
            String destino = controller.unificarSubcategoria(7, "Agua de coco", " Aguas ", null, flash);

            assertThat(destino).isEqualTo("redirect:/admin/donaciones/subcategorias");
            assertThat(api.acciones).containsExactly("unificarSubcategoria 7 Aguas");
            assertThat((String) toast()).contains("«Agua de coco» quedó como «Aguas»")
                    .contains("2 donaciones").contains("1 necesidad");
        }

        @Test
        @DisplayName("Subcategorías: unificar sin elegir con cuál no llama al servicio, y no se vuelve a otro sitio")
        void unificarSinElegir() {
            String destino = controller.unificarSubcategoria(7, "Agua de coco", "", "https://otro.sitio/x", flash);

            assertThat(destino).isEqualTo("redirect:/admin/donaciones/subcategorias");
            assertThat(api.acciones).isEmpty();
            assertThat(tipoDeToast()).isEqualTo("error");
        }

        @Test
        @DisplayName("Subcategorías: si el servicio rechaza el borrado, se muestra su mensaje")
        void subcategoriaNoBorrada() {
            api.falla = new ApiException("No existe la subcategoría 9 en el catálogo, o ya se borró.", 404);

            controller.borrarSubcategoria(9, null, flash);

            assertThat((String) toast()).contains("ya se borró");
            assertThat(tipoDeToast()).isEqualTo("error");
        }

        @Test
        @DisplayName("Una categoría que no existe no se manda al servicio: se lista sin ese filtro")
        void categoriaInexistente() {
            controller.listado(null, "PESCA", null, null, false, 1, model);

            assertThat(api.filtrosPedidos.get("categoria")).isNull();
        }

        @Test
        @DisplayName("Un rango de fechas invertido no se manda: se avisa y se lista sin rango")
        void rangoInvertido() {
            controller.listado(null, null, "2026-11-10", "2026-10-01", false, 1, model);

            assertThat(api.filtrosPedidos.get("desde")).isNull();
            assertThat(api.filtrosPedidos.get("hasta")).isNull();
            assertThat((String) model.get("aviso")).contains("posterior");
        }

        @Test
        @DisplayName("Una fecha mal escrita se ignora con un aviso, en lugar de mostrar un error del servicio")
        void fechaInvalida() {
            controller.listado(null, null, "10/10/2026", null, false, 1, model);

            assertThat(api.filtrosPedidos.get("desde")).isNull();
            assertThat((String) model.get("aviso")).contains("no es válida");
        }

        @Test
        @DisplayName("El detalle ofrece solo los cambios de estado válidos y busca a quién donó")
        void detalle() {
            controller.detalle(id, model);

            // Entrega 7: sin bienes vencidos no se ofrece Vencida
            assertThat(model.get("siguientes")).isEqualTo(List.of());
            assertThat(model.get("correcciones")).isEqualTo(List.of());
            assertThat(model.get("sePuedeRepartir")).isEqualTo(true);
            assertThat(model.get("nombreDonante")).isEqualTo("Ana Pérez");
            assertThat(model.get("entidad")).isNull();
        }

        @Test
        @DisplayName("Entrega 7: con bienes vencidos, el detalle ofrece marcarla como vencida")
        void detalleConBienesVencidos() {
            Map<String, Object> vencida = new java.util.HashMap<>(api.donacion);
            vencida.put("tieneBienesVencidos", true);
            api.donacion = vencida;

            controller.detalle(id, model);

            assertThat(model.get("siguientes")).isEqualTo(List.of("VENCIDA"));
        }

        @Test
        @DisplayName("Entrega 7: un solo bien se reparte si hay más que lo mínimo que se separa")
        void sePuedeRepartir() {
            assertThat(AdminDonacionesController.sePuedeRepartir(conBienes("EN_DEPOSITO",
                    Map.of("cantidad", 1, "unidad", "unidades")))).isFalse();
            assertThat(AdminDonacionesController.sePuedeRepartir(conBienes("EN_DEPOSITO",
                    Map.of("cantidad", 2, "unidad", "unidades")))).isTrue();
            assertThat(AdminDonacionesController.sePuedeRepartir(conBienes("EN_DEPOSITO",
                    Map.of("cantidad", 0.5, "unidad", "kg")))).isTrue();
            assertThat(AdminDonacionesController.sePuedeRepartir(conBienes("EN_DEPOSITO",
                    Map.of("cantidad", 0.01, "unidad", "kg")))).isFalse();
            assertThat(AdminDonacionesController.sePuedeRepartir(conBienes("EN_DEPOSITO",
                    Map.of("cantidad", 1, "unidad", "unidades"), Map.of("cantidad", 1, "unidad", "unidades")))).isTrue();
            assertThat(AdminDonacionesController.sePuedeRepartir(conBienes("ASIGNACION_REALIZADA",
                    Map.of("cantidad", 10, "unidad", "kg")))).isFalse();
        }

        @SafeVarargs
        private static Map<String, Object> conBienes(String estado, Map<String, Object>... bienes) {
            return Map.of("estado", estado, "bienes", List.of(bienes));
        }

        @Test
        @DisplayName("Si la persona donante ya no existe, el detalle se muestra igual")
        void detalleSinDonante() {
            DonacionesApiFalsa sinDonante = new DonacionesApiFalsa() {
                @Override
                public Map<String, Object> donante(UUID donanteId) {
                    throw new ApiException("No encontramos lo que buscabas.", 404);
                }
            };

            new AdminDonacionesController(sinDonante).detalle(id, model);

            assertThat(model.get("donante")).isNull();
        }

        @Test
        @DisplayName("Una entrega fallida sin motivo no llega al servicio")
        void fallidaSinMotivo() {
            String destino = controller.cambiarEstado(id, "ENTREGA_FALLIDA", " ", flash);

            assertThat(api.acciones).isEmpty();
            assertThat(tipoDeToast()).isEqualTo("error");
            assertThat(destino).isEqualTo("redirect:/admin/donaciones/" + id);
        }

        @Test
        @DisplayName("Marcar como vencida vuelve al detalle con un aviso")
        void vencida() {
            String destino = controller.cambiarEstado(id, "VENCIDA", null, flash);

            assertThat(api.acciones).containsExactly("cambiarEstado VENCIDA");
            assertThat(tipoDeToast()).isEqualTo("ok");
            assertThat((String) toast()).contains("Vencida");
            assertThat(destino).isEqualTo("redirect:/admin/donaciones/" + id);
        }

        @Test
        @DisplayName("Si el servicio rechaza el cambio, se muestra su mensaje")
        void rechazo() {
            api.falla = new ApiException("Transición de estado no permitida", 422);

            controller.cambiarEstado(id, "EN_TRASLADO", null, flash);

            assertThat(tipoDeToast()).isEqualTo("error");
            assertThat(toast()).isEqualTo("Transición de estado no permitida");
        }

        @Test
        @DisplayName("La baja manda el motivo y vuelve al listado")
        void baja() {
            assertThat(controller.eliminar(id, "  Llegó rota  ", flash)).isEqualTo("redirect:/admin/donaciones");
            assertThat(api.acciones).containsExactly("darDeBajaDonacion Llegó rota");
        }

        @Test
        @DisplayName("Entrega 7: sin motivo no se da de baja y se vuelve al detalle")
        void bajaSinMotivo() {
            assertThat(controller.eliminar(id, " ", flash)).isEqualTo("redirect:/admin/donaciones/" + id);
            assertThat(api.acciones).isEmpty();
            assertThat(toast()).isEqualTo("Indicá por qué se da de baja la donación.");
        }

        @Test
        @DisplayName("Entrega 7: corregir arranca con los datos actuales de la donación")
        void corregirConLosDatosActuales() {
            String vista = controller.corregir(id, model, flash);

            assertThat(vista).isEqualTo("donaciones/admin/corregir");
            CorreccionDeDonacion correccion = (CorreccionDeDonacion) model.get("correccion");
            assertThat(correccion.getSubcategoria()).isEqualTo("Abrigo");
            assertThat(correccion.getUnidad()).isEqualTo("unidades");
            assertThat(correccion.getEsNuevo()).isEqualTo("true");
            assertThat(correccion.getBienes()).singleElement().satisfies(bien -> {
                assertThat(bien.getDescripcion()).isEqualTo("Campera talle M");
                assertThat(bien.getCantidad()).isEqualTo("3");
            });
            assertThat(model.get("tiposDelFormulario")).isEqualTo(new ar.utn.donatrack.frontend.donaciones.services.Categorias().tipos());
        }

        @Test
        @DisplayName("Entrega 7: fuera del depósito no se corrige")
        void corregirFueraDelDeposito() {
            api.donacion = DonacionesApiFalsa.donacion(id, "ASIGNACION_REALIZADA");

            assertThat(controller.corregir(id, model, flash)).isEqualTo("redirect:/admin/donaciones/" + id);
            assertThat(tipoDeToast()).isEqualTo("error");
        }

        private CorreccionDeDonacion aBebidas(String cantidad, String vence, String motivo) {
            CorreccionDeDonacion correccion = new CorreccionDeDonacion();
            correccion.setSubcategoria("Bebidas");
            correccion.setUnidad("litros");
            correccion.setFechaVencimiento(vence);
            correccion.setEsNuevo("true"); // quedó de cuando era Abrigo: no se manda
            correccion.setMotivo(motivo);
            CorreccionDeDonacion.Bien bien = new CorreccionDeDonacion.Bien();
            bien.setDescripcion("Agua mineral");
            bien.setCantidad(cantidad);
            bien.setFoto("https://fotos.example/agua.jpg");
            correccion.setBienes(new java.util.ArrayList<>(List.of(bien)));
            return correccion;
        }

        @Test
        @DisplayName("Entrega 7: de Abrigo a Bebidas manda litros, fecha y motivo, sin nuevo/usado")
        void corregirABebidas() {
            String vence = java.time.LocalDate.now().plusMonths(6).toString();

            String vista = controller.guardarCorreccion(id, aBebidas("12.5", vence, " Eran botellas de agua "), flash);

            assertThat(vista).isEqualTo("redirect:/admin/donaciones/" + id);
            assertThat(api.acciones).containsExactly("corregirDonacion");
            assertThat(api.cuerpoEnviado.get("motivo")).isEqualTo("Eran botellas de agua");
            @SuppressWarnings("unchecked")
            Map<String, Object> bien = ((List<Map<String, Object>>) api.cuerpoEnviado.get("bienes")).getFirst();
            assertThat(bien).containsEntry("subcategoria", "Bebidas").containsEntry("unidad", "litros")
                    .containsEntry("cantidad", new java.math.BigDecimal("12.5"))
                    .containsEntry("fechaVencimiento", vence).containsEntry("foto", "https://fotos.example/agua.jpg")
                    .doesNotContainKey("esNuevo");
        }

        @Test
        @DisplayName("Entrega 7: una bebida sin fecha no se manda y vuelve con lo escrito")
        void corregirSinFecha() {
            CorreccionDeDonacion correccion = aBebidas("6", null, "Eran botellas de agua");

            String vista = controller.guardarCorreccion(id, correccion, flash);

            assertThat(vista).isEqualTo("redirect:/admin/donaciones/" + id + "/corregir");
            assertThat(toast()).isEqualTo("Indicá la fecha de vencimiento.");
            assertThat(flash.getFlashAttributes().get("correccion")).isSameAs(correccion);
            assertThat(api.acciones).isEmpty();
        }

        @Test
        @DisplayName("Entrega 7: sin motivo no se corrige")
        void corregirSinMotivo() {
            String vence = java.time.LocalDate.now().plusMonths(6).toString();

            controller.guardarCorreccion(id, aBebidas("6", vence, ""), flash);

            assertThat(toast()).isEqualTo("Indicá el motivo de la corrección: queda en el historial.");
            assertThat(api.acciones).isEmpty();
        }

        @Test
        @DisplayName("Entrega 7: si el servicio rechaza la corrección, se muestra su motivo y se conserva lo escrito")
        void corregirRechazada() {
            String vence = java.time.LocalDate.now().plusMonths(6).toString();
            api.falla = new ApiException("La donación ya salió del depósito", 422);

            String vista = controller.guardarCorreccion(id, aBebidas("6", vence, "Eran botellas de agua"), flash);

            assertThat(vista).isEqualTo("redirect:/admin/donaciones/" + id + "/corregir");
            assertThat(toast()).isEqualTo("La donación ya salió del depósito");
            assertThat(flash.getFlashAttributes()).containsKey("correccion");
        }

        @Test
        @DisplayName("Asignar avisa a qué entidad fue y vuelve al detalle")
        void asignar() {
            UUID entidad = UUID.randomUUID();

            String destino = controller.asignar(id, entidad, "Comedor Los Pibes", flash);

            assertThat(api.acciones).containsExactly("asignar " + entidad);
            assertThat((String) toast()).contains("Comedor Los Pibes");
            assertThat(destino).isEqualTo("redirect:/admin/donaciones/" + id);
        }

        @Test
        @DisplayName("Los candidatos llevan el nombre de cada algoritmo y solo se asigna si sigue en depósito")
        void candidatos() {
            api.candidatos = Map.of("rankings", List.of(Map.of("algoritmo", "COMPATIBILIDAD_SEMANTICA", "entidades", List.of())),
                    "coincidencias", List.of());

            controller.candidatos(id, model);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> rankings = (List<Map<String, Object>>) model.get("rankings");
            assertThat(rankings.getFirst()).containsEntry("nombre", "Compatibilidad con sus necesidades");
            assertThat(model.get("asignable")).isEqualTo(true);
        }

        @Test
        @DisplayName("La bandeja de por asignar descarta las donaciones que ya salieron del depósito")
        void porAsignar() {
            UUID sigue = UUID.randomUUID();
            api.enDeposito = List.of(Map.of("id", sigue.toString(), "descripcion", "Frazadas"));
            api.pendientes = List.of(
                    Map.of("idDonacion", sigue.toString(), "rankings", List.of(), "coincidencias", List.of(Map.of("id", "e1"))),
                    Map.of("idDonacion", UUID.randomUUID().toString(), "rankings", List.of(), "coincidencias", List.of()));

            controller.porAsignar(model);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> pendientes = (List<Map<String, Object>>) model.get("pendientes");
            assertThat(pendientes).hasSize(1);
            assertThat(pendientes.getFirst()).containsEntry("cantidadDeCandidatas", 1);
        }

        @Test
        @DisplayName("Entrega 6: también aparecen las que están en depósito y todavía no tienen cálculo nocturno")
        void porAsignarSinCalculo() {
            UUID nueva = UUID.randomUUID();
            api.enDeposito = List.of(Map.of("id", nueva.toString(), "descripcion", "Arroz"));

            controller.porAsignar(model);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> pendientes = (List<Map<String, Object>>) model.get("pendientes");
            assertThat(pendientes).singleElement().satisfies(p -> assertThat(p)
                    .containsEntry("idDonacion", nueva.toString()).containsEntry("calculada", false));
        }

        @Test
        @DisplayName("Entrega 6: dividir pasa las cantidades por bien y lleva a elegir la entidad de la parte nueva")
        void dividir() {
            UUID bien = UUID.randomUUID();
            UUID otro = UUID.randomUUID();
            Map<String, String> parametros = new java.util.LinkedHashMap<>();
            parametros.put("cantidad_" + bien, "4");
            parametros.put("cantidad_" + otro, "0");
            parametros.put("_csrf", "x");

            String destino = controller.dividir(id, parametros, flash);

            assertThat(api.acciones).containsExactly("dividir " + id);
            assertThat(api.cantidadesDivididas).containsExactly(Map.entry(bien, new BigDecimal("4")));
            assertThat(destino).isEqualTo("redirect:/admin/donaciones/" + api.parteNueva.get("id") + "/candidatos");
            assertThat(tipoDeToast()).isEqualTo("ok");
        }

        @Test
        @DisplayName("Sin ninguna cantidad no se divide: vuelve al detalle con el aviso")
        void dividirSinCantidades() {
            String destino = controller.dividir(id, Map.of("cantidad_" + UUID.randomUUID(), "0"), flash);

            assertThat(api.acciones).isEmpty();
            assertThat(destino).isEqualTo("redirect:/admin/donaciones/" + id + "#dividir");
            assertThat(tipoDeToast()).isEqualTo("error");
        }

        @Test
        @DisplayName("Si el servicio rechaza la división, se muestra su motivo")
        void dividirRechazada() {
            api.falla = new ApiException("Tiene que quedar algo en la donación original", 422);

            controller.dividir(id, Map.of("cantidad_" + UUID.randomUUID(), "3"), flash);

            assertThat(toast()).isEqualTo("Tiene que quedar algo en la donación original");
        }

        @Test
        @DisplayName("Entrega 7: de 10 kg se separan 2,25 kg (con coma o con punto)")
        void dividirConDecimales() {
            UUID arroz = UUID.randomUUID();
            UUID leche = UUID.randomUUID();
            Map<String, String> parametros = new java.util.LinkedHashMap<>();
            parametros.put("cantidad_" + arroz, "2,25");
            parametros.put("cantidad_" + leche, "1.5");

            controller.dividir(id, parametros, flash);

            assertThat(api.cantidadesDivididas).containsExactly(
                    Map.entry(arroz, new BigDecimal("2.25")), Map.entry(leche, new BigDecimal("1.5")));
            assertThat(tipoDeToast()).isEqualTo("ok");
        }

        @Test
        @DisplayName("Entrega 7: una cantidad que no es un número o con más de 2 decimales no llega al servicio")
        void dividirConCantidadesMalEscritas() {
            String destino = controller.dividir(id, Map.of("cantidad_" + UUID.randomUUID(), "dos"), flash);

            assertThat(api.acciones).isEmpty();
            assertThat(destino).isEqualTo("redirect:/admin/donaciones/" + id + "#dividir");
            assertThat((String) toast()).isEqualTo("Revisá las cantidades: tienen que ser números.");

            controller.dividir(id, Map.of("cantidad_" + UUID.randomUUID(), "2,255"), flash);

            assertThat(api.acciones).isEmpty();
            assertThat((String) toast()).isEqualTo("Las cantidades admiten hasta 2 decimales.");
        }

        @Test
        @DisplayName("Entrega 7: registrar 4,5 kg de alimento manda 4.5 al servicio; 2,5 camperas no llega")
        void nuevaConDecimales() {
            api.donanteEncontrado = UUID.randomUUID();

            controller.registrar(api.donanteEncontrado, "Camperas", "Abrigo", null, null, "2,5",
                    "unidades", "true", null, null, null, null, flash);

            assertThat(api.cuerpoEnviado).isNull();
            assertThat((String) toast()).startsWith("La cantidad va sin decimales");

            controller.registrar(api.donanteEncontrado, "Arroz", "Alimentos", null, null, "4,5",
                    "kg", null, LocalDate.now().plusMonths(6).toString(), null, null, null, flash);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> bienes = (List<Map<String, Object>>) api.cuerpoEnviado.get("bienes");
            assertThat(bienes.getFirst()).containsEntry("cantidad", new BigDecimal("4.5"));
        }

        @Test
        @DisplayName("Los despachos muestran a qué entidad va cada donación")
        void despachos() {
            api.entidades = List.of(Map.of("id", "e1", "razonSocial", "Escuela 12"));
            api.paraDespachar = List.of(Map.of("id", "d1", "idEntidadBeneficiaria", "e1"));

            controller.despachos(model);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> filas = (List<Map<String, Object>>) model.get("donaciones");
            assertThat(filas.getFirst()).containsEntry("razonSocial", "Escuela 12");
        }

        @Test
        @DisplayName("Despachar sin marcar ninguna no llega al servicio")
        void despacharSinMarcar() {
            controller.despachar(List.of(), null, flash);

            assertThat(api.acciones).isEmpty();
            assertThat(tipoDeToast()).isEqualTo("error");
        }

        @Test
        @DisplayName("Despachar manda las marcadas con el proveedor elegido")
        void despachar() {
            controller.despachar(List.of(UUID.randomUUID(), UUID.randomUUID()), "EXTERNA", flash);

            assertThat(api.acciones).containsExactly("despachar 2 EXTERNA");
            assertThat((String) toast()).contains("las 2 donaciones");
        }

        @Test
        @DisplayName("Registrar una donación exige que la persona seleccionada siga disponible")
        void nuevaSinDonante() {
            api.donante = Map.of();
            String destino = controller.registrar(UUID.randomUUID(), "Camperas", "Abrigo", null, null, "2",
                    "unidades", "true", null, null, null, null, flash);

            assertThat(api.acciones).isEmpty();
            assertThat((String) toast()).contains("ya no está disponible");
            assertThat(destino).isEqualTo("redirect:/admin/donaciones/nueva");
        }

        @Test
        @DisplayName("Registrar con una unidad que no va con el tipo (5 litros de remeras) no llega al servicio")
        void nuevaConUnidadIncoherente() {
            api.donanteEncontrado = UUID.randomUUID();

            String destino = controller.registrar(api.donanteEncontrado, "Remeras", "Abrigo", null, null, "5",
                    "litros", "true", null, null, null, null, flash);

            assertThat(api.cuerpoEnviado).isNull();
            assertThat((String) toast()).isEqualTo("Ropa y abrigo se mide en unidades, no en litros.");
            assertThat(tipoDeToast()).isEqualTo("error");
            assertThat(destino).isEqualTo("redirect:/admin/donaciones/nueva");
        }

        @Test
        @DisplayName("Registrar un alimento ya vencido avisa y no llega al servicio")
        void nuevaVencida() {
            api.donanteEncontrado = UUID.randomUUID();

            controller.registrar(api.donanteEncontrado, "Arroz", "Alimentos", null, null, "2",
                    "kg", null, LocalDate.now().minusDays(1).toString(), null, null, null, flash);

            assertThat(api.cuerpoEnviado).isNull();
            assertThat((String) toast()).isEqualTo("La fecha de vencimiento no puede ser anterior a hoy.");
        }

        @Test
        @DisplayName("Registrar una donación la crea a nombre del donante encontrado, con su foto")
        void nueva() {
            api.donanteEncontrado = UUID.randomUUID();

            String destino = controller.registrar(api.donanteEncontrado, "Camperas", "Otro", "Equipo de pesca", null, "2",
                    "unidades", "false", "2027-01-01", "https://fotos.org/equipo.jpg", null, null, flash);

            assertThat(api.cuerpoEnviado).containsEntry("idDonante", api.donanteEncontrado);
            @SuppressWarnings("unchecked")
            Map<String, Object> bien = ((List<Map<String, Object>>) api.cuerpoEnviado.get("bienes")).getFirst();
            // "Otro" pide nuevo/usado: la fecha que haya quedado cargada no se manda.
            assertThat(bien).containsEntry("subcategoria", "Equipo de pesca")
                    .containsEntry("esNuevo", false)
                    .containsEntry("foto", "https://fotos.org/equipo.jpg")
                    .doesNotContainKey("fechaVencimiento");
            assertThat(destino).isEqualTo("redirect:/admin/donaciones");
        }
    }

    @Nested
    @DisplayName("Donantes")
    class Donantes {

        private final ImportacionCsvClientFalso importacion = new ImportacionCsvClientFalso();
        private final AdminDonantesController controller = new AdminDonantesController(api, importacion);

        @Test
        @DisplayName("El listado muestra el nombre de cada persona y los estados a los que puede pasar")
        void listado() {
            api.pagina = new Pagina(List.of(
                    Map.of("id", "1", "nombre", "Ana", "apellido", "Pérez", "estado", "ACTIVO"),
                    Map.of("id", "2", "razonSocial", "Fundación Sur", "estado", "BLOQUEADO")), 1, 1, 2);

            controller.listado(null, null, 1, model);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> donantes = (List<Map<String, Object>>) model.get("donantes");
            assertThat(donantes.get(0)).containsEntry("nombreVisible", "Ana Pérez")
                    .containsEntry("destinos", List.of("INACTIVO", "BLOQUEADO"));
            assertThat(donantes.get(1)).containsEntry("nombreVisible", "Fundación Sur")
                    .containsEntry("destinos", List.of("ACTIVO"));
        }

        @Test
        @DisplayName("Bloquear sin motivo no llega al servicio")
        void bloquearSinMotivo() {
            controller.cambiarEstado(UUID.randomUUID(), "BLOQUEADO", "", flash);

            assertThat(api.acciones).isEmpty();
            assertThat(tipoDeToast()).isEqualTo("error");
        }

        @Test
        @DisplayName("Activar a una persona avisa cómo quedó")
        void activar() {
            controller.cambiarEstado(UUID.randomUUID(), "ACTIVO", null, flash);

            assertThat(api.acciones).containsExactly("cambiarEstadoDonante ACTIVO");
            assertThat((String) toast()).contains("activa");
        }

        @Test
        @DisplayName("Si el servicio no deja eliminar (tiene donaciones), se muestra el motivo")
        void eliminarConDonaciones() {
            api.falla = new ApiException("La persona tiene donaciones registradas", 409);

            controller.eliminar(UUID.randomUUID(), flash);

            assertThat(toast()).isEqualTo("La persona tiene donaciones registradas");
        }

        @Test
        @DisplayName("El alta de una persona manda sus datos y el email como contacto predeterminado")
        void altaPersona() {
            String destino = controller.registrar("HUMANA", " ana@example.com ", "DNI", "30111222", "Ana", "Pérez",
                    "1990-05-01", "", null, null, null, "Mitre", 100, "1870", "Avellaneda", "Buenos Aires", flash);

            assertThat(api.cuerpoEnviado).containsEntry("tipo", "HUMANA")
                    .containsEntry("email", "ana@example.com")
                    .containsEntry("genero", "PREFIERO_NO_DECIR")
                    .containsEntry("medioContactoPredeterminado", Map.of("tipo", "EMAIL", "valor", "ana@example.com"));
            assertThat(destino).isEqualTo("redirect:/admin/donantes");
        }

        @Test
        @DisplayName("El alta de una organización pide razón social, rubro y tipo")
        void altaOrganizacionIncompleta() {
            String destino = controller.registrar("JURIDICA", "info@sur.org", "CUIT", "30712345678", null, null,
                    null, null, "Fundación Sur", "", "ONG", "Mitre", 100, "1870", "Avellaneda", "Buenos Aires", flash);

            assertThat(api.acciones).isEmpty();
            assertThat(destino).isEqualTo("redirect:/admin/donantes/nuevo");
        }

        @Test
        @DisplayName("El alta de una organización manda sus datos de organización")
        void altaOrganizacion() {
            controller.registrar("JURIDICA", "info@sur.org", "CUIT", "30712345678", null, null,
                    null, null, "Fundación Sur", "Alimentos", "ONG", "Mitre", 100, "1870", "Avellaneda", "Buenos Aires", flash);

            assertThat(api.cuerpoEnviado).containsEntry("tipo", "JURIDICA")
                    .containsEntry("razonSocial", "Fundación Sur")
                    .containsEntry("tipoOrganizacion", "ONG")
                    .doesNotContainKey("fechaNacimiento");
        }

        @Test
        @DisplayName("Importar sin archivo avisa sin llamar al servicio")
        void importarSinArchivo() {
            controller.subir(new MockMultipartFile("archivo", new byte[0]), new MockHttpSession(), flash);

            assertThat(importacion.subidas).isZero();
            assertThat(tipoDeToast()).isEqualTo("error");
        }

        @Test
        @DisplayName("Importar sube el archivo con el token de la sesión y deja el resumen para mostrarlo")
        void importar() {
            MockHttpSession sesion = new MockHttpSession();
            sesion.setAttribute(SesionUsuario.ATRIBUTO, new SesionUsuario("admin@donatrack.org", "Admin",
                    "ADMINISTRADOR", "jwt-admin", Instant.now().plusSeconds(600)));
            MockMultipartFile csv = new MockMultipartFile("archivo", "donantes.csv", "text/csv",
                    "TipoPersona,TipoDoc,Documento,Nombre,Email\n".getBytes());

            String destino = controller.subir(csv, sesion, flash);

            assertThat(importacion.tokenRecibido).isEqualTo("jwt-admin");
            assertThat(importacion.nombreRecibido).isEqualTo("donantes.csv");
            assertThat(flash.getFlashAttributes().get("resumen")).isEqualTo(Map.of("creadas", 3));
            assertThat(destino).isEqualTo("redirect:/admin/donantes/importar");
        }
    }

    @Nested
    @DisplayName("Entidades")
    class Entidades {

        private final AdminEntidadesController controller = new AdminEntidadesController(api);

        @Test
        @DisplayName("La búsqueda por email se conserva en los links de página")
        void listado() {
            api.pagina = new Pagina(List.of(Map.of("id", "e1")), 1, 2, 25);

            controller.listado("ana+comedor@example.com", 1, model);

            assertThat((String) model.get("urlSiguiente")).isEqualTo("/admin/entidades?email=ana%2Bcomedor%40example.com&page=2");
        }

        @Test
        @DisplayName("Entrega 6: la administración registra una entidad con su ubicación para el mapa")
        @SuppressWarnings("unchecked")
        void registrarConUbicacion() {
            String destino = controller.crear("Comedor Los Pibes", " contacto@comedor.org ", "Ana", "Pérez",
                    "Medrano", 951, "C1179", "CABA", "Buenos Aires", "", "-34.6037", "-58.3816", flash);

            assertThat(destino).isEqualTo("redirect:/admin/entidades");
            assertThat(api.acciones).contains("crearEntidad");
            Map<String, Object> direccion = (Map<String, Object>) api.cuerpoEnviado.get("direccion");
            assertThat(direccion).containsEntry("latitud", -34.6037).containsEntry("longitud", -58.3816);
            assertThat((List<Map<String, Object>>) api.cuerpoEnviado.get("representantes"))
                    .first().satisfies(r -> assertThat(r).containsEntry("email", "contacto@comedor.org"));
        }

        @Test
        @DisplayName("Una sola coordenada no se manda: vuelve al formulario con el aviso")
        void coordenadaIncompleta() {
            String destino = controller.crear("Comedor", "c@comedor.org", "Ana", "Pérez", "Medrano", 951, "C1179",
                    "CABA", "Buenos Aires", null, "-34.6", "", flash);

            assertThat(destino).isEqualTo("redirect:/admin/entidades/nueva");
            assertThat(tipoDeToast()).isEqualTo("error");
            assertThat(api.acciones).doesNotContain("crearEntidad");
        }

        @Test
        @DisplayName("Entrega 6: el listado cuenta las necesidades abiertas de cada entidad")
        @SuppressWarnings("unchecked")
        void cuentaNecesidadesAbiertas() {
            api.pagina = new Pagina(List.of(Map.of("id", "e1", "campanias", List.of(Map.of("necesidades", List.of(
                    Map.of("nombre", "Arroz", "satisfecha", false), Map.of("nombre", "Leche", "satisfecha", true)))))), 1, 1, 1);

            controller.listado(null, 1, model);

            assertThat((Map<String, Long>) model.get("abiertasPorEntidad")).containsEntry("e1", 1L);
        }

        @Test
        @DisplayName("Entrega 6: todas las necesidades, abiertas primero y las que más faltan arriba")
        @SuppressWarnings("unchecked")
        void necesidades() {
            api.entidades = List.of(
                    Map.of("id", "e1", "razonSocial", "Comedor", "campanias", List.of(Map.of("necesidades", List.of(
                            Map.of("nombre", "Arroz", "subcategoria", "Alimentos", "cantidadObjetivo", 10, "cantidadRecibida", 8,
                                    "unidad", "kg", "satisfecha", false),
                            Map.of("nombre", "Leche", "subcategoria", "Alimentos", "cantidadObjetivo", 5, "cantidadRecibida", 5,
                                    "satisfecha", true))))),
                    Map.of("id", "e2", "razonSocial", "Escuela", "campanias", List.of(Map.of("necesidades", List.of(
                            Map.of("nombre", "Cuadernos", "subcategoria", "Útiles escolares", "cantidadObjetivo", 50,
                                    "cantidadRecibida", 0, "satisfecha", false))))));

            controller.necesidades(false, null, model);
            List<Map<String, Object>> abiertas = (List<Map<String, Object>>) model.get("necesidades");
            assertThat(abiertas).extracting(n -> n.get("nombre")).containsExactly("Cuadernos", "Arroz");
            assertThat(abiertas.get(1)).containsEntry("falta", new BigDecimal("2")).containsEntry("unidad", "kg").containsEntry("porcentaje", 80);

            controller.necesidades(true, "alimentos", model);
            assertThat((List<Map<String, Object>>) model.get("necesidades"))
                    .extracting(n -> n.get("nombre")).containsExactly("Arroz", "Leche");
        }

        @Test
        @DisplayName("Si la entidad ya recibió donaciones, el motivo del servicio se muestra")
        void eliminarConDonaciones() {
            api.falla = new ApiException("La entidad tiene donaciones asignadas", 409);

            controller.eliminar(UUID.randomUUID(), flash);

            assertThat(toast()).isEqualTo("La entidad tiene donaciones asignadas");
        }
    }

    /** Sin red: anota lo que se subió y devuelve un resumen fijo. */
    static class ImportacionCsvClientFalso extends ImportacionCsvClient {
        int subidas;
        String tokenRecibido;
        String nombreRecibido;

        ImportacionCsvClientFalso() {
            super(new FrontendProperties(new FrontendProperties.Servicios("http://donaciones", null, null, null, null)));
        }

        @Override
        public Map<String, Object> importarDonantes(String nombreArchivo, byte[] contenido, String token) {
            subidas++;
            tokenRecibido = token;
            nombreRecibido = nombreArchivo;
            return Map.of("creadas", 3);
        }
    }
}
