package ar.utn.donatrack.frontend.notificaciones.grpc;

import ar.utn.donatrack.notificaciones.grpc.generado.ActualizacionNotificacion;
import ar.utn.donatrack.notificaciones.grpc.generado.ServicioNotificacionesGrpc;
import ar.utn.donatrack.notificaciones.grpc.generado.SuscripcionRequest;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.stub.ClientCallStreamObserver;
import io.grpc.stub.ClientResponseObserver;
import io.grpc.stub.MetadataUtils;

import jakarta.annotation.PreDestroy;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Entrega 7 · cliente del gRPC Suscribir de servicio-notificaciones.
 *
 * Es la contraparte del lado del front: abre el mismo canal (texto plano,
 * entre servicios de confianza, igual que el resto de las llamadas internas)
 * y traduce cada ActualizacionNotificacion a un Map simple, para no filtrar
 * las clases generadas de protobuf fuera de este paquete.
 */
@Service
public class SuscripcionNotificacionesClient {

    private final ManagedChannel canal;
    private final String claveFrontend;

    public SuscripcionNotificacionesClient(
            @Value("${donatrack.grpc.notificaciones.host}") String host,
            @Value("${donatrack.grpc.notificaciones.puerto}") int puerto,
            @Value("${donatrack.auth.clave-frontend:}") String claveFrontend) {
        this.canal = ManagedChannelBuilder.forAddress(host, puerto).usePlaintext().build();
        this.claveFrontend = claveFrontend;
    }

    /** Lo que deja abierto una suscripción: cómo cerrarla cuando ya no hace falta. */
    public interface Suscripcion {
        void cancelar();
    }

    /**
     * Se suscribe por los destinatarios dados (vacío = los que el JWT permita:
     * los propios de la persona, o todos si es la administración).
     *
     * @param jwt            el de la persona logueada (SesionUsuario.getToken()).
     * @param destinatarios  sus medios de contacto (email, teléfonos); puede ir vacía.
     * @param alRecibir      se llama con cada actualización (ya traducida a Map).
     * @param alError        se llama una vez si el flujo corta por un error.
     * @param alCompletar    se llama si el servidor cierra el flujo normalmente.
     */
    public Suscripcion suscribir(String jwt, List<String> destinatarios,
                                 Consumer<Map<String, Object>> alRecibir,
                                 Consumer<Throwable> alError,
                                 Runnable alCompletar) {
        Metadata cabeceras = new Metadata();
        if (jwt != null && !jwt.isBlank()) {
            cabeceras.put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer " + jwt);
        }
        if (claveFrontend != null && !claveFrontend.isBlank()) {
            cabeceras.put(Metadata.Key.of("x-donatrack-frontend", Metadata.ASCII_STRING_MARSHALLER), claveFrontend);
        }

        ServicioNotificacionesGrpc.ServicioNotificacionesStub stub = ServicioNotificacionesGrpc.newStub(canal)
                .withInterceptors(MetadataUtils.newAttachHeadersInterceptor(cabeceras));

        SuscripcionRequest pedido = SuscripcionRequest.newBuilder()
                .addAllDestinatarios(destinatarios == null ? List.of() : destinatarios)
                .build();

        AtomicReference<ClientCallStreamObserver<?>> llamadaEnCurso = new AtomicReference<>();
        stub.suscribir(pedido, new ClientResponseObserver<SuscripcionRequest, ActualizacionNotificacion>() {
            @Override
            public void beforeStart(ClientCallStreamObserver<SuscripcionRequest> llamada) {
                llamadaEnCurso.set(llamada);
            }

            @Override
            public void onNext(ActualizacionNotificacion actualizacion) {
                alRecibir.accept(Map.of(
                        "id", actualizacion.getId(),
                        "destinatario", actualizacion.getDestinatario(),
                        "medio", actualizacion.getMedio(),
                        "estado", actualizacion.getEstado().name(),
                        "evento", actualizacion.getEvento(),
                        "fecha", actualizacion.getFecha()));
            }

            @Override
            public void onError(Throwable t) {
                alError.accept(t);
            }

            @Override
            public void onCompleted() {
                alCompletar.run();
            }
        });

        return () -> {
            ClientCallStreamObserver<?> llamada = llamadaEnCurso.get();
            if (llamada != null) {
                llamada.cancel("El cliente cerró la conexión", null);
            }
        };
    }

    @PreDestroy
    public void cerrar() {
        canal.shutdownNow();
    }
}
