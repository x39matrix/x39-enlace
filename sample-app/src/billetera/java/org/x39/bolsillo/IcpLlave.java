package org.x39.bolsillo;

import java.nio.ByteBuffer;

/**
 * Identidad de ICP derivada del mnemónico de la billetera, y firma de sus envíos. SIN RED: la
 * biblioteca no abre ningún socket y solo devuelve material público (también lo firmado lo
 * es). La clave privada no sale de ella.
 */
public final class IcpLlave {
    static {
        System.loadLibrary("x39icpllave");
    }

    private IcpLlave() {}

    /**
     * {@code mnemonico}: ByteBuffer DIRECTO con las palabras en UTF-8 en [0, longitud), tal
     * como lo entrega {@code Mnemonico.usar}. Rust lo toma prestado solo durante la llamada.
     *
     * Devuelve tres líneas: principal, cuenta (64 hexadecimales) y clave pública (hex).
     * Un fallo sale como RuntimeException.
     */
    public static native String identidad(ByteBuffer mnemonico, int longitud);

    /**
     * Valida lo que ha escrito la persona. No usa la semilla.
     *
     * {@code destino}: una cuenta (64 hexadecimales) o un principal. {@code importe}: ICP con
     * coma o punto decimal y hasta ocho decimales.
     *
     * Devuelve tres líneas: cuenta de destino (64 hexadecimales), importe en e8s y forma del
     * destino ({@code cuenta} o {@code principal}). Si algo no vale sale una RuntimeException
     * cuyo mensaje termina en un código: destino, destino_suma, destino_prohibido, importe o
     * importe_cero.
     */
    public static native String revisar(String destino, String importe);

    /**
     * Firma un envío ya revisado. {@code mnemonico} y {@code longitud}, como en
     * {@link #identidad}. {@code cuentaDestino}: la cuenta que devolvió {@link #revisar}.
     * {@code momentoNs}: instante de la revisión; {@code ahoraNs}: instante de la firma (los
     * dos en nanosegundos desde 1970).
     *
     * Devuelve el paquete firmado (siete líneas, todo público), que se pasa tal cual a
     * {@code Icp.enviar}. Desde aquí no se envía nada. Un fallo sale como RuntimeException
     * con su código y no deja nada firmado.
     */
    public static native String firmarEnvio(ByteBuffer mnemonico, int longitud, String cuentaDestino,
            long e8s, long comisionE8s, long momentoNs, long ahoraNs);
}
