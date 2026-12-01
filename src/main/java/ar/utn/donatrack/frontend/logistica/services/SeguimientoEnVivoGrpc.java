package ar.utn.donatrack.frontend.logistica.services;

import ar.utn.donatrack.frontend.logistica.grpc.ActualizacionRuta;
import ar.utn.donatrack.frontend.logistica.grpc.SeguimientoLogisticaGrpc;
import ar.utn.donatrack.frontend.logistica.grpc.SeguirRutaRequest;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.Status;
import io.grpc.stub.ClientCallStreamObserver;
import io.grpc.stub.ClientResponseObserver;
import io.grpc.stub.MetadataUtils;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Entrega 7 · cliente gRPC del seguimiento en vivo (SeguimientoLogistica.SeguirRuta).
 *
 * Un solo canal para todo el front: gRPC multiplexa los flujos sobre la misma conexión
 * HTTP/2, así que cien mapas abiertos no son cien conexiones. El canal se conecta
 * recién con el primer pedido y se reconecta solo si Logística se reinicia.
 *
 * Cada llamada lleva el JWT de la persona en la metadata (authorization: Bearer), igual
 * que los pedidos REST: Logística aplica los mismos permisos por los dos caminos.
 */
@Service
public class SeguimientoEnVivoGrpc implements SeguimientoEnVivo {

    private static final Logger log = LoggerFactory.getLogger(SeguimientoEnVivoGrpc.class);
    private static final Metadata.Key<String> AUTORIZACION =
            Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);

    private final ManagedChannel canal;
    private final SeguimientoLogisticaGrpc.SeguimientoLogisticaStub stub;

    public SeguimientoEnVivoGrpc(@Value("${donatrack.grpc.logistica:localhost:9095}") String destino) {
        this.canal = ManagedChannelBuilder.forTarget(destino)
                // Dentro de la red de Docker, como el resto de las llamadas entre servicios.
                .usePlaintext()
                // Detecta una conexión muerta (Logística se cayó sin cerrar) sin esperar al TCP.
                .keepAliveTime(30, TimeUnit.SECONDS)
                .keepAliveTimeout(10, TimeUnit.SECONDS)
                .keepAliveWithoutCalls(false)
                .build();
        this.stub = SeguimientoLogisticaGrpc.newStub(canal);
        log.info("Seguimiento en vivo por gRPC contra {}", destino);
    }

    @Override
    public Suscripcion seguir(UUID rutaId, String token, Oyente oyente) {
        Metadata metadata = new Metadata();
        if (token != null) {
            metadata.put(AUTORIZACION, "Bearer " + token);
        }
        AtomicReference<ClientCallStreamObserver<SeguirRutaRequest>> llamada = new AtomicReference<>();
        stub.withInterceptors(MetadataUtils.newAttachHeadersInterceptor(metadata))
                .seguirRuta(SeguirRutaRequest.newBuilder().setRutaId(rutaId.toString()).build(),
                        new ClientResponseObserver<SeguirRutaRequest, ActualizacionRuta>() {
                            @Override
                            public void beforeStart(ClientCallStreamObserver<SeguirRutaRequest> observador) {
                                llamada.set(observador);
                            }

                            @Override
                            public void onNext(ActualizacionRuta actualizacion) {
                                oyente.actualizacion(actualizacion);
                            }

                            @Override
                            public void onError(Throwable error) {
                                Status estado = Status.fromThrowable(error);
                                if (estado.getCode() == Status.Code.CANCELLED) {
                                    // Lo cancelamos nosotros (la persona cerró el mapa): no es una falla.
                                    return;
                                }
                                oyente.fallo(traducir(estado));
                            }

                            @Override
                            public void onCompleted() {
                                oyente.termino();
                            }
                        });
        return () -> {
            ClientCallStreamObserver<SeguirRutaRequest> activa = llamada.get();
            if (activa != null) {
                activa.cancel("La persona dejó de seguir la ruta", null);
            }
        };
    }

    /** Códigos de gRPC a los de HTTP que ya entiende el mapa (401 recarga, 403 deja de seguir). */
    static Falla traducir(Status estado) {
        String detalle = estado.getDescription();
        return switch (estado.getCode()) {
            case UNAUTHENTICATED -> new Falla(401, "Tu sesión venció.");
            case PERMISSION_DENIED -> new Falla(403, detalle != null ? detalle : "Ya no podés seguir esta ruta.");
            case NOT_FOUND -> new Falla(404, "No encontramos la ruta.");
            case RESOURCE_EXHAUSTED -> new Falla(429, detalle != null ? detalle : "Hay demasiados seguimientos abiertos.");
            default -> new Falla(503, "El seguimiento en vivo no está disponible.");
        };
    }

    @PreDestroy
    void cerrar() {
        canal.shutdown();
        try {
            if (!canal.awaitTermination(5, TimeUnit.SECONDS)) {
                canal.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            canal.shutdownNow();
        }
    }
}
