package org.x39.bolsillo;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/** Puente al verificador de cobros de Comunicaciones. */
public final class X39Hub {
    static {
        System.loadLibrary("x39hub");
    }

    private X39Hub() {}

    public static final int CORRECTO = 0;
    public static final int FORMATO = 1;
    public static final int FIRMA = 2;
    public static final int HUELLA_NO_COINCIDE = 3;
    public static final int CLAVE_CIFRADO_INVALIDA = 4;
    public static final int CADUCADO = 5;
    public static final int REPLAY = 6;
    public static final int INCLUSION_MERKLE = 7;
    public static final int OTS = 8;
    public static final int ALTURA_SIN_MODO_SIN_RED = 9;
    public static final int TRABAJO_INSUFICIENTE = 10;
    public static final int CABECERA_NO_COINCIDE_CON_NODO = 11;
    public static final int RNG = 12;

    /** Lectura sin autenticar de los seis campos para consultar el registro de nonces. */
    public static native String cobroLeer(byte[] portable);

    /** Devuelve el código de verificación. Tras CORRECTO la app debe reservar el nonce atómicamente. */
    public static native int cobroVerificar(byte[] portable, String huellaEsperadaHex, String red,
            long ahoraUnixS, boolean nonceYaRegistrado);

    /** Firma con un nonce aleatorio y devuelve los bytes del texto portable. */
    public static native byte[] cobroFirmar(byte[] semilla, String red, String direccion,
            long satoshis, long caducaUnixS);

    private static String huella(byte[] clavePublica) throws NoSuchAlgorithmException {
        byte[] resumen = MessageDigest.getInstance("SHA-256").digest(clavePublica);
        StringBuilder hex = new StringBuilder(2 * resumen.length);
        for (byte b : resumen) {
            hex.append(Character.forDigit((b & 0xff) >>> 4, 16));
            hex.append(Character.forDigit(b & 0x0f, 16));
        }
        return hex.toString();
    }

    /**
     * Devuelve 0 al completar las cuatro comprobaciones. El primer fallo se identifica
     * con 1 (preparación y cobro válido), 2 (repetición), 3 (caducidad) o 4 (red).
     */
    public static int autoprueba() {
        int paso = 1;
        byte[] semilla = null;
        try {
            semilla = X39Core.generateSigningSeed();
            String esperada = huella(X39Core.signingPublicKey(semilla));
            long ahora = System.currentTimeMillis() / 1000L;
            long caduca = ahora + 60L;
            byte[] portable = cobroFirmar(semilla, "bitcoin",
                    "bc1qxy2kgdygjrsqtzq2n0yrf2493p83kkfjhx0wlh", 1L, caduca);

            if (cobroVerificar(portable, esperada, "bitcoin", ahora, false) != CORRECTO) return paso;
            paso = 2;
            if (cobroVerificar(portable, esperada, "bitcoin", ahora, true) != REPLAY) return paso;
            paso = 3;
            if (cobroVerificar(portable, esperada, "bitcoin", caduca + 1L, false) != CADUCADO) return paso;
            paso = 4;
            if (cobroVerificar(portable, esperada, "signet", ahora, false) != FORMATO) return paso;
            return CORRECTO;
        } catch (RuntimeException | NoSuchAlgorithmException | LinkageError error) {
            return paso;
        } finally {
            if (semilla != null) Arrays.fill(semilla, (byte) 0);
        }
    }
}
