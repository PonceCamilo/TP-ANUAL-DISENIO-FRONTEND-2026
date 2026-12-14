package ar.utn.donatrack.frontend.donaciones.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Formulario de donación y ubicación de la entidad (Entrega 6)")
class FormularioYUbicacionTest {

    @SuppressWarnings("unchecked")
    private static Map<String, Object> bien(Map<String, Object> cuerpo) {
        return ((List<Map<String, Object>>) cuerpo.get("bienes")).getFirst();
    }

    @Nested
    @DisplayName("FormularioDonacion")
    class Formulario {

        private static final String EN_UN_ANIO = LocalDate.now().plusYears(1).toString();

        @Test
        @DisplayName("Un alimento va con vencimiento y sin esNuevo, aunque el formulario traiga los dos")
        void perecederoSinEsNuevo() {
            Map<String, Object> cuerpo = FormularioDonacion.cuerpo(UUID.randomUUID(), "Arroz", "Alimentos", null,
                    null, BigDecimal.valueOf(6), "kg", "true", "2026-12-31", null);

            assertThat(bien(cuerpo)).containsEntry("fechaVencimiento", "2026-12-31").doesNotContainKey("esNuevo");
        }

        @Test
        @DisplayName("La ropa va con esNuevo y sin fecha, aunque se haya puesto una antes de cambiar de tipo")
        void conEstado() {
            Map<String, Object> cuerpo = FormularioDonacion.cuerpo(UUID.randomUUID(), "Camperas", "Abrigo", null,
                    null, BigDecimal.valueOf(3), "unidades", "false", "2026-12-31", null);

            assertThat(bien(cuerpo)).containsEntry("esNuevo", false).doesNotContainKey("fechaVencimiento");
        }

        @Test
        @DisplayName("La higiene no lleva ni fecha ni esNuevo")
        void higiene() {
            Map<String, Object> cuerpo = FormularioDonacion.cuerpo(UUID.randomUUID(), "Jabones", "Higiene personal",
                    null, null, BigDecimal.valueOf(10), "unidades", "true", "2026-12-31", null);

            assertThat(bien(cuerpo)).doesNotContainKey("esNuevo").doesNotContainKey("fechaVencimiento");
        }

        @Test
        @DisplayName("La foto es una URL opcional: si viene, va recortada; si no, no se manda")
        void foto() {
            Map<String, Object> conFoto = FormularioDonacion.cuerpo(UUID.randomUUID(), "Camperas", "Abrigo", null,
                    null, BigDecimal.valueOf(3), "unidades", "true", null, "  https://fotos.org/campera.jpg ");
            Map<String, Object> sinFoto = FormularioDonacion.cuerpo(UUID.randomUUID(), "Camperas", "Abrigo", null,
                    null, BigDecimal.valueOf(3), "unidades", "true", null, " ");

            assertThat(bien(conFoto)).containsEntry("foto", "https://fotos.org/campera.jpg");
            assertThat(bien(sinFoto)).doesNotContainKey("foto");
        }

        @Test
        @DisplayName("Con \"Otro\", la subcategoría es lo que escribió la persona y pide nuevo/usado")
        void otro() {
            Map<String, Object> cuerpo = FormularioDonacion.cuerpo(UUID.randomUUID(), "Cañas", "Otro", " Pesca ",
                    null, BigDecimal.valueOf(1), "unidades", "true", null, null);

            assertThat(bien(cuerpo)).containsEntry("subcategoria", "Pesca").containsEntry("esNuevo", true);
        }

        @Test
        @DisplayName("Cada categoría exige su dato: fecha para alimentos y medicamentos, nuevo/usado para la ropa")
        void datoPropioObligatorio() {
            assertThat(FormularioDonacion.validarUnico("Arroz", "Alimentos", null, null, "2", "kg", "true", null, null))
                    .isEqualTo("Indicá la fecha de vencimiento.");
            assertThat(FormularioDonacion.validarUnico("Ibuprofeno", "Medicamentos", null, null, "2", "unidades", null,
                    null, null)).isEqualTo("Indicá la fecha de vencimiento.");
            assertThat(FormularioDonacion.validarUnico("Ibuprofeno", "Medicamentos", null, null, "2", "unidades", null,
                    EN_UN_ANIO, null)).isNull();
            assertThat(FormularioDonacion.validarUnico("Camperas", "Abrigo", null, null, "2", "unidades", null,
                    EN_UN_ANIO, null)).isEqualTo("Indicá si está nuevo o usado.");
            assertThat(FormularioDonacion.validarUnico("Jabones", "Higiene personal", null, null, "2", "unidades", null,
                    null, null)).isNull();
        }

        @Test
        @DisplayName("Lo que se escribe en \"Otro\" no puede ser de una categoría conocida")
        void otroConocido() {
            assertThat(FormularioDonacion.validarUnico("Leche", "Otro", "Leche", null, "2", "litros", "true", null, null))
                    .isEqualTo("«Leche» es de Bebidas y líquidos: elegí ese tipo en lugar de Otro.");
        }

        @Test
        @DisplayName("Ya no hay cajas")
        void sinCajas() {
            assertThat(FormularioDonacion.validarUnico("Cuadernos", "Útiles escolares", null, null, "2", "cajas", "true",
                    null, null)).isEqualTo("Elegí la unidad.");
        }

        @Test
        @DisplayName("Tres camperas usadas y dos kilos de alimento salen en un solo pedido, y el alimento lleva vencimiento sin esNuevo")
        void variosBienes() {
            CargaDeDonacion carga = new CargaDeDonacion();
            carga.setDescripcion("Camperas y alimentos");
            CargaDeDonacion.Bien camperas = new CargaDeDonacion.Bien();
            camperas.setSubcategoria("Abrigo");
            camperas.setDetalle("Camperas de invierno");
            camperas.setCantidad("3");
            camperas.setUnidad("unidades");
            camperas.setEsNuevo("false");
            CargaDeDonacion.Bien alimentos = new CargaDeDonacion.Bien();
            alimentos.setSubcategoria("Alimentos");
            alimentos.setCantidad("2");
            alimentos.setUnidad("kg");
            alimentos.setEsNuevo("true");
            alimentos.setFechaVencimiento("2026-12-31");
            carga.setBienes(List.of(camperas, alimentos));

            Map<String, Object> cuerpo = FormularioDonacion.cuerpo(UUID.randomUUID(), carga);

            assertThat(cuerpo).containsEntry("descripcion", "Camperas y alimentos");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> bienes = (List<Map<String, Object>>) cuerpo.get("bienes");
            assertThat(bienes).hasSize(2);
            assertThat(bienes.get(0)).containsEntry("subcategoria", "Abrigo")
                    .containsEntry("cantidad", new BigDecimal("3"))
                    .containsEntry("esNuevo", false)
                    .doesNotContainKey("fechaVencimiento");
            assertThat(bienes.get(1)).containsEntry("subcategoria", "Alimentos")
                    .containsEntry("cantidad", new BigDecimal("2"))
                    .containsEntry("unidad", "kg")
                    .containsEntry("fechaVencimiento", "2026-12-31")
                    .doesNotContainKey("esNuevo");
        }

        @Test
        @DisplayName("Entrega 7: entran 4,5 kg (con coma o con punto) y no entran 2,5 camperas")
        void cantidadesConDecimales() {
            assertThat(FormularioDonacion.validarUnico("Arroz", "Alimentos", null, null, "4,5", "kg", null,
                    EN_UN_ANIO, null)).isNull();
            assertThat(FormularioDonacion.validarUnico("Leche", "Bebidas", null, null, "12.5", "litros", null,
                    EN_UN_ANIO, null)).isNull();
            assertThat(FormularioDonacion.validarUnico("Camperas", "Abrigo", null, null, "2,5", "unidades", "true",
                    null, null)).isEqualTo("La cantidad va sin decimales: solo los kilos y los litros se pueden fraccionar.");
            assertThat(FormularioDonacion.validarUnico("Arroz", "Alimentos", null, null, "4,555", "kg", null,
                    EN_UN_ANIO, null)).isEqualTo("La cantidad admite hasta 2 decimales.");
            assertThat(FormularioDonacion.validarUnico("Arroz", "Alimentos", null, null, "0", "kg", null,
                    EN_UN_ANIO, null)).isEqualTo("La cantidad tiene que ser un número mayor a cero.");

            CargaDeDonacion carga = new CargaDeDonacion();
            carga.setDescripcion("Arroz suelto");
            CargaDeDonacion.Bien arroz = new CargaDeDonacion.Bien();
            arroz.setSubcategoria("Alimentos");
            arroz.setCantidad("4,5");
            arroz.setUnidad("kg");
            arroz.setFechaVencimiento(EN_UN_ANIO);
            carga.setBienes(List.of(arroz));

            assertThat(FormularioDonacion.validar(carga)).isNull();
            assertThat(bien(FormularioDonacion.cuerpo(UUID.randomUUID(), carga)))
                    .containsEntry("cantidad", new BigDecimal("4.5"));
        }

        @Test
        @DisplayName("Entrega 7: con varios bienes, el aviso dice en cuál está la cantidad mal puesta")
        void cantidadMalEnElSegundoBien() {
            CargaDeDonacion carga = new CargaDeDonacion();
            carga.setDescripcion("Arroz y camperas");
            CargaDeDonacion.Bien arroz = new CargaDeDonacion.Bien();
            arroz.setSubcategoria("Alimentos");
            arroz.setCantidad("4,5");
            arroz.setUnidad("kg");
            arroz.setFechaVencimiento(EN_UN_ANIO);
            CargaDeDonacion.Bien camperas = new CargaDeDonacion.Bien();
            camperas.setSubcategoria("Abrigo");
            camperas.setCantidad("2,5");
            camperas.setUnidad("unidades");
            camperas.setEsNuevo("true");
            carga.setBienes(List.of(arroz, camperas));

            assertThat(FormularioDonacion.validar(carga)).startsWith("En el bien 2, la cantidad va sin decimales");
        }

        @Test
        @DisplayName("Sin tipo no se arma el pedido")
        void exigeElTipo() {
            CargaDeDonacion carga = new CargaDeDonacion();
            carga.setDescripcion("Sin tipo");
            carga.setBienes(List.of(new CargaDeDonacion.Bien()));

            assertThat(FormularioDonacion.validar(carga)).contains("elegí la categoría de la donación.");
        }
    }

    @Nested
    @DisplayName("Ubicacion")
    class Coordenadas {

        @Test
        @DisplayName("Sin coordenadas no agrega nada a la dirección")
        void sinCoordenadas() {
            assertThat(Ubicacion.desde(null, " ")).isEmpty();
        }

        @Test
        @DisplayName("Acepta la coma decimal y devuelve números")
        void conComa() {
            assertThat(Ubicacion.desde("-34,6037", "-58.3816"))
                    .containsEntry("latitud", -34.6037).containsEntry("longitud", -58.3816);
        }

        @Test
        @DisplayName("Rechaza una sola coordenada, un texto que no es número o un valor fuera de rango")
        void invalidas() {
            assertThatThrownBy(() -> Ubicacion.desde("-34.6", "")).hasMessageContaining("latitud y la longitud");
            assertThatThrownBy(() -> Ubicacion.desde("abc", "-58")).hasMessageContaining("no es un número");
            assertThatThrownBy(() -> Ubicacion.desde("-95", "-58")).hasMessageContaining("entre -90 y 90");
            assertThatThrownBy(() -> Ubicacion.desde("-34", "190")).hasMessageContaining("entre -180 y 180");
        }
    }

    @Test
    @DisplayName("Los links de \"Mis donaciones\" conservan estado, varias categorías y la página")
    void linksDeMisDonaciones() {
        assertThat(DonanteDonacionesController.urlDeMisDonaciones("ENTREGADA", List.of("UTILES_ESCOLARES", "ROPA"), 2))
                .isEqualTo("/donante/donaciones?estado=ENTREGADA&categoria=UTILES_ESCOLARES&categoria=ROPA&page=2");
        assertThat(DonanteDonacionesController.urlDeMisDonaciones("", List.of(), 1)).isEqualTo("/donante/donaciones");
    }
}
