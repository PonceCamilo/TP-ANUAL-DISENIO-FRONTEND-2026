package ar.utn.donatrack.frontend.logistica.services;

import ar.utn.donatrack.frontend.logistica.grpc.ActualizacionRuta;

import java.util.UUID;

/**
 * Entrega 7 · el seguimiento en vivo de una ruta, sin detalles del transporte.
 *
 * La implementación real (SeguimientoEnVivoGrpc) abre un flujo gRPC con Logística; el
 * controlador solo ve esta interfaz, así se prueba sin levantar un servidor.
 */
public interface SeguimientoEnVivo {

    /** Abre el seguimiento con el JWT de la persona. Los avisos llegan por el oyente, en otro hilo. */
    Suscripcion seguir(UUID rutaId, String token, Oyente oyente);

    /** Lo que se va enterando quien sigue la ruta. */
    interface Oyente {
        void actualizacion(ActualizacionRuta actualizacion);

        /** Logística cerró el flujo (terminó la ruta o venció el tiempo máximo). */
        void termino();

        /** El flujo falló: sin permiso, sin sesión, Logística caída... */
        void fallo(Falla falla);
    }

    /** Para dejar de seguir (la persona cerró el mapa). */
    interface Suscripcion {
        void cancelar();
    }

    /** Por qué se cortó: el código de gRPC traducido a lo que entiende el front. */
    record Falla(int statusHttp, String mensaje) {}
}
