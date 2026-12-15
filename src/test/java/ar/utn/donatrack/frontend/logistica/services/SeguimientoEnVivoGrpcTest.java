package ar.utn.donatrack.frontend.logistica.services;

import ar.utn.donatrack.frontend.logistica.grpc.ActualizacionRuta;
import ar.utn.donatrack.frontend.logistica.grpc.EstadoRuta;
import ar.utn.donatrack.frontend.logistica.grpc.SeguimientoLogisticaGrpc;
import ar.utn.donatrack.frontend.logistica.grpc.SeguirRutaRequest;
import ar.utn.donatrack.frontend.logistica.grpc.TipoActualizacion;
import io.grpc.Context;
import io.grpc.Contexts;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.stub.ServerCallStreamObserver;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Entrega 7 · el cliente gRPC del front contra un servidor gRPC real (en un puerto libre)
 * que hace de Logística: qué metadata manda, cómo recibe el flujo y cómo traduce los errores.
 */
@DisplayName("Cliente gRPC del seguimiento en vivo")
class SeguimientoEnVivoGrpcTest {

    private static final Context.Key<String> AUTORIZACION = Context.key("authorization");
    private static final Metadata.Key<String> CABECERA =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    private final List<String> autorizaciones = new CopyOnWriteArrayList<>();
    private final CompletableFuture<Void> cancelado = new CompletableFuture<>();
    private Server servidor;
    private SeguimientoEnVivoGrpc cliente;

    /** Logística de prueba: según la ruta pedida, responde de una forma distinta. */
    private final UUID rutaQueTermina = UUID.randomUUID();
    private final UUID rutaAjena = UUID.randomUUID();
    private final UUID rutaQueSigue = UUID.randomUUID();

    private void levantar() throws Exception {
        SeguimientoLogisticaGrpc.SeguimientoLogisticaImplBase logistica = new SeguimientoLogisticaGrpc.SeguimientoLogisticaImplBase() {
            @Override
            public void seguirRuta(SeguirRutaRequest pedido, StreamObserver<ActualizacionRuta> respuesta) {
                autorizaciones.add(AUTORIZACION.get());
                UUID ruta = UUID.fromString(pedido.getRutaId());
                if (ruta.equals(rutaAjena)) {
                    respuesta.onError(Status.PERMISSION_DENIED.withDescription("Esta ruta no pasa por tu entidad.")
                            .asRuntimeException());
                    return;
                }
                respuesta.onNext(ActualizacionRuta.newBuilder().setTipo(TipoActualizacion.TIPO_ESTADO_INICIAL)
                        .setEstado(EstadoRuta.ESTADO_RUTA_INICIADA).build());
                if (ruta.equals(rutaQueTermina)) {
                    respuesta.onNext(ActualizacionRuta.newBuilder().setTipo(TipoActualizacion.TIPO_ENTREGA)
                            .setEstado(EstadoRuta.ESTADO_RUTA_FINALIZADA).build());
                    respuesta.onCompleted();
                    return;
                }
                // Queda abierto, como un mapa siguiendo un camión: se entera si el cliente cancela.
                ((ServerCallStreamObserver<ActualizacionRuta>) respuesta).setOnCancelHandler(() -> cancelado.complete(null));
            }
        };
        ServerInterceptor leerToken = new ServerInterceptor() {
            @Override
            public <Q, R> ServerCall.Listener<Q> interceptCall(ServerCall<Q, R> llamada, Metadata cabeceras,
                                                               ServerCallHandler<Q, R> siguiente) {
                return Contexts.interceptCall(Context.current().withValue(AUTORIZACION, cabeceras.get(CABECERA)),
                        llamada, cabeceras, siguiente);
            }
        };
        servidor = ServerBuilder.forPort(0).addService(ServerInterceptors.intercept(logistica, leerToken)).build().start();
        cliente = new SeguimientoEnVivoGrpc("localhost:" + servidor.getPort());
    }

    @AfterEach
    void cerrar() {
        if (cliente != null) {
            cliente.cerrar();
        }
        if (servidor != null) {
            servidor.shutdownNow();
        }
    }

    /** Junta lo que va llegando por el oyente. */
    private static final class Registro implements SeguimientoEnVivo.Oyente {
        final BlockingQueue<ActualizacionRuta> actualizaciones = new LinkedBlockingQueue<>();
        final CompletableFuture<SeguimientoEnVivo.Falla> fin = new CompletableFuture<>();

        @Override
        public void actualizacion(ActualizacionRuta actualizacion) {
            actualizaciones.add(actualizacion);
        }

        @Override
        public void termino() {
            fin.complete(null);
        }

        @Override
        public void fallo(SeguimientoEnVivo.Falla falla) {
            fin.complete(falla);
        }
    }

    @Test
    @DisplayName("Manda el JWT de la persona en la metadata y recibe el flujo hasta que la ruta termina")
    void recibeElFlujo() throws Exception {
        levantar();
        Registro registro = new Registro();

        cliente.seguir(rutaQueTermina, "jwt-de-ana", registro);

        assertThat(registro.fin.get(10, TimeUnit.SECONDS)).as("terminó sin falla").isNull();
        assertThat(registro.actualizaciones).hasSize(2);
        assertThat(autorizaciones).containsExactly("Bearer jwt-de-ana");
    }

    @Test
    @DisplayName("PERMISSION_DENIED de Logística llega como 403 con su mensaje")
    void traduceElPermiso() throws Exception {
        levantar();
        Registro registro = new Registro();

        cliente.seguir(rutaAjena, "jwt", registro);

        SeguimientoEnVivo.Falla falla = registro.fin.get(10, TimeUnit.SECONDS);
        assertThat(falla.statusHttp()).isEqualTo(403);
        assertThat(falla.mensaje()).isEqualTo("Esta ruta no pasa por tu entidad.");
    }

    @Test
    @DisplayName("Cancelar corta el flujo en Logística, y no se informa como falla")
    void cancelar() throws Exception {
        levantar();
        Registro registro = new Registro();

        SeguimientoEnVivo.Suscripcion suscripcion = cliente.seguir(rutaQueSigue, "jwt", registro);
        assertThat(registro.actualizaciones.poll(10, TimeUnit.SECONDS)).isNotNull();
        suscripcion.cancelar();

        cancelado.get(10, TimeUnit.SECONDS);
        assertThat(registro.fin).isNotDone();
    }

    @Test
    @DisplayName("Si Logística está caída, la falla es 503 (el mapa vuelve a consultar cada 15 s)")
    void logisticaCaida() throws Exception {
        levantar();
        int puerto = servidor.getPort();
        servidor.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
        cliente.cerrar();
        cliente = new SeguimientoEnVivoGrpc("localhost:" + puerto);
        Registro registro = new Registro();

        cliente.seguir(rutaQueSigue, "jwt", registro);

        assertThat(registro.fin.get(15, TimeUnit.SECONDS).statusHttp()).isEqualTo(503);
    }

    @Test
    @DisplayName("UNAUTHENTICATED es 401: el mapa recarga y la persona vuelve a ingresar")
    void sinSesion() {
        assertThat(SeguimientoEnVivoGrpc.traducir(Status.UNAUTHENTICATED).statusHttp()).isEqualTo(401);
        assertThat(SeguimientoEnVivoGrpc.traducir(Status.RESOURCE_EXHAUSTED).statusHttp()).isEqualTo(429);
    }
}
