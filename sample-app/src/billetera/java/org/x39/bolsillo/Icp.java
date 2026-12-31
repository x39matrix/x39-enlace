package org.x39.bolsillo;

/**
 * Saldo, comisión y envío de ICP. Usa la red (https://icp-api.io) y por eso nunca recibe
 * claves: solo datos públicos y, para enviar, una petición que ya viene firmada de
 * {@link IcpLlave}.
 */
public final class Icp {
    static {
        System.loadLibrary("x39icp");
    }

    private Icp() {}

    /**
     * Saldo en ICP con ocho decimales. Llamar desde un hilo de trabajo. La respuesta solo se
     * acepta si la firma de la réplica se verifica en el teléfono. Un fallo sale como
     * RuntimeException cuyo mensaje termina en un código: formato, red, tiempo,
     * autenticacion o interno.
     */
    public static native String saldo(String principal);

    /**
     * Saldo y comisión de la red, los dos en e8s (enteros), en dos líneas. Llamar desde un
     * hilo de trabajo. Mismas garantías y mismos códigos de fallo que {@link #saldo}.
     */
    public static native String preparar(String principal);

    /**
     * Envía a la red lo que firmó {@code IcpLlave.firmarEnvio}. Antes comprueba, con las
     * bibliotecas oficiales de ICP, que lo firmado es exactamente lo revisado: ese principal,
     * esa cuenta de destino, ese importe, esa comisión y ese momento. Si no coincide NO ENVÍA
     * NADA y lanza una RuntimeException cuyo mensaje termina en un código (revision_… o
     * formato).
     *
     * Llamar desde un hilo de trabajo: lo normal son unos segundos; en el peor caso, hasta
     * cuatro minutos.
     *
     * Devuelve tres líneas: estado, código y detalle. Estados: hecho (el código es el bloque
     * del ledger), duplicado (ese mismo envío ya estaba hecho; el código es su bloque),
     * rechazado (seguro que no se ha ejecutado) y sin_confirmar (no se sabe; se puede
     * reintentar el mismo envío, con el mismo momento, sin riesgo de pagar dos veces).
     */
    public static native String enviar(String firmado, String principal, String cuentaDestino,
            long e8s, long comisionE8s, long momentoNs);
}
