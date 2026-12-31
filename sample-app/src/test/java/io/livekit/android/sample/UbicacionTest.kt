package io.livekit.android.sample

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** El texto de una ubicación va y vuelve igual, y solo cuenta si es el mensaje ENTERO. */
class UbicacionTest {
    @Test fun vaYVuelve() {
        val p = Ubicacion.Punto(37.38914, -5.98446, 12)
        assertEquals("geo:37.38914,-5.98446;u=12", Ubicacion.aTexto(p))
        assertEquals(p, Ubicacion.deTexto(Ubicacion.aTexto(p)))
    }

    @Test fun sinPrecision() {
        assertEquals("geo:-33.86880,151.20930", Ubicacion.aTexto(Ubicacion.Punto(-33.8688, 151.2093, 0)))
        assertEquals(Ubicacion.Punto(-33.8688, 151.2093, 0), Ubicacion.deTexto("geo:-33.8688,151.2093"))
    }

    @Test fun soloElMensajeEntero() {
        assertNull(Ubicacion.deTexto("estoy en geo:37.38914,-5.98446"))
        assertNull(Ubicacion.deTexto("geo:37.38914,-5.98446 te espero"))
        assertNull(Ubicacion.deTexto("hola"))
    }

    @Test fun fueraDeRango() {
        assertNull(Ubicacion.deTexto("geo:91.0,0.0"))
        assertNull(Ubicacion.deTexto("geo:0.0,181.0"))
    }
}
