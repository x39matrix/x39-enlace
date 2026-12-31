/*
 * x39 · enviar la ubicación: UN punto, una vez, y solo si se pide.
 *
 * No hay seguimiento ni ubicación en directo. El punto sale del GPS del propio
 * aparato (LocationManager del sistema; la app no lleva dentro servicios de Google),
 * se enseña antes de enviarlo y viaja como un mensaje más: cerrado a la clave del
 * contacto.
 *
 * La posición por red (Wi-Fi y antenas) es otra cosa: la calcula el servicio de
 * ubicación del móvil, que en la mayoría de los aparatos es el de Google. Por eso
 * NO se consulta de serie: solo si el usuario pulsa «Usar la red» en esa búsqueda.
 *
 * El texto del mensaje es un URI «geo:» (RFC 5870): geo:latitud,longitud;u=precisión.
 * Una versión de la app que no conozca esto lo enseña tal cual, como texto.
 *
 * Tres puertas antes de que salga nada: el interruptor de Ajustes (apagado de
 * fábrica), el permiso de Android y la confirmación con las coordenadas a la vista.
 */
package io.livekit.android.sample

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.Locale

object Ubicacion {

    /**
     * Un punto: latitud, longitud y el radio de incertidumbre en metros (0 = no se sabe).
     * `porRed` solo vale en este aparato, para decir de dónde salió antes de enviarlo:
     * no viaja en el mensaje.
     */
    data class Punto(val lat: Double, val lon: Double, val precisionM: Int, val porRed: Boolean = false)

    private const val TAG = "X39_UBI"
    private const val PREFS = "x39"
    private const val CLAVE = "ubicacion"

    /** Cuánto se espera al GPS antes de rendirse. */
    private const val ESPERA_MS = 45_000L

    /** Con esta precisión o mejor, se entrega sin esperar más. */
    private const val BUENA_M = 25f

    /** Tras el primer punto, margen corto para que el GPS afine. */
    private const val AFINAR_MS = 6_000L

    // ===== Interruptor y permisos ==============================================

    /** Interruptor de Ajustes. De fábrica, apagado: la app no toca la ubicación. */
    fun activada(ctx: Context): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(CLAVE, false)

    fun activar(ctx: Context, si: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(CLAVE, si).apply()
    }

    /** El GPS pide el permiso de ubicación PRECISA; con la aproximada no basta. */
    fun tienePermiso(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** ¿Está encendido el GPS del aparato? */
    fun gpsEncendido(ctx: Context): Boolean = try {
        (ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
            .isProviderEnabled(LocationManager.GPS_PROVIDER)
    } catch (e: Exception) {
        false
    }

    // ===== El texto del mensaje ================================================

    private val FORMATO =
        Regex("""geo:(-?\d{1,2}(?:\.\d{1,7})?),(-?\d{1,3}(?:\.\d{1,7})?)(?:;u=(\d{1,6}))?""")

    /** El punto como texto de mensaje. Cinco decimales: alrededor de un metro. */
    fun aTexto(p: Punto): String {
        val base = String.format(Locale.ROOT, "geo:%.5f,%.5f", p.lat, p.lon)
        return if (p.precisionM > 0) "$base;u=${p.precisionM}" else base
    }

    /** El punto, si el mensaje ENTERO es una ubicación; si no, null y se pinta como texto. */
    fun deTexto(texto: String): Punto? {
        val m = FORMATO.matchEntire(texto.trim()) ?: return null
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lon = m.groupValues[2].toDoubleOrNull() ?: return null
        if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) return null
        return Punto(lat, lon, m.groupValues[3].toIntOrNull() ?: 0)
    }

    /** Las coordenadas para leerlas: «37.38914, -5.98446». */
    fun coordenadas(p: Punto): String = String.format(Locale.ROOT, "%.5f, %.5f", p.lat, p.lon)

    /**
     * Para abrir el punto en la app de mapas que tenga el usuario. Se construye con los
     * números ya comprobados, nunca con el texto recibido.
     */
    fun intentMapa(p: Punto): Intent {
        val ll = String.format(Locale.ROOT, "%.5f,%.5f", p.lat, p.lon)
        return Intent(Intent.ACTION_VIEW, Uri.parse("geo:$ll?q=$ll"))
    }

    // ===== Un punto del GPS ====================================================

    /** Una búsqueda en curso. `cancelar()` la corta y suelta el GPS: ya no se avisa a nadie. */
    class Peticion {
        internal var viva = true
        internal var soltar: () -> Unit = {}

        fun cancelar() {
            if (!viva) return
            viva = false
            soltar()
        }
    }

    /**
     * Pide UNA posición y avisa UNA vez, en el hilo de pantalla: el punto, o null si no
     * hubo señal a tiempo. De serie solo se pregunta al GPS; con `conRed` se pregunta
     * además al proveedor de red del sistema y se entrega la mejor de las dos. Todo se
     * suelta en cuanto hay respuesta o se cancela; no queda nada escuchando después.
     */
    @SuppressLint("MissingPermission")
    fun pedir(ctx: Context, conRed: Boolean, listo: (Punto?) -> Unit): Peticion {
        val app = ctx.applicationContext
        val principal = Handler(Looper.getMainLooper())
        val peticion = Peticion()
        var mejor: Location? = null

        fun entregar() {
            if (!peticion.viva) return
            peticion.viva = false
            peticion.soltar()
            val l = mejor
            listo(if (l == null) null else aPunto(l))
        }

        if (!tienePermiso(app)) {
            principal.post { entregar() }
            return peticion
        }
        try {
            val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val fin = Runnable { entregar() }
            val oyente = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    val anterior = mejor
                    if (anterior == null || !anterior.hasAccuracy() ||
                        (location.hasAccuracy() && location.accuracy <= anterior.accuracy)
                    ) {
                        mejor = location
                    }
                    if (location.hasAccuracy() && location.accuracy <= BUENA_M) {
                        entregar()
                    } else if (anterior == null) {
                        // Ya hay un punto: un margen corto por si el GPS afina, y se entrega el mejor.
                        principal.removeCallbacks(fin)
                        principal.postDelayed(fin, AFINAR_MS)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

                override fun onProviderEnabled(provider: String) {}

                override fun onProviderDisabled(provider: String) {}
            }
            peticion.soltar = {
                principal.removeCallbacks(fin)
                runCatching { lm.removeUpdates(oyente) }
            }
            val proveedores = ArrayList<String>()
            proveedores.add(LocationManager.GPS_PROVIDER)
            if (conRed) proveedores.add(LocationManager.NETWORK_PROVIDER)
            var escuchando = 0
            for (proveedor in proveedores) {
                // Todo vuelve por el hilo de pantalla: el oyente, el tope de espera y la entrega.
                val ok = runCatching {
                    if (lm.isProviderEnabled(proveedor)) {
                        lm.requestLocationUpdates(proveedor, 0L, 0f, oyente, Looper.getMainLooper())
                        true
                    } else {
                        false
                    }
                }.getOrDefault(false)
                if (ok) escuchando++
            }
            if (escuchando == 0) principal.post { entregar() } else principal.postDelayed(fin, ESPERA_MS)
        } catch (e: Exception) {
            android.util.Log.e(TAG, "no se pudo pedir la posición", e)
            principal.post { entregar() }
        }
        return peticion
    }

    private fun aPunto(l: Location): Punto =
        Punto(
            l.latitude,
            l.longitude,
            if (l.hasAccuracy()) Math.round(l.accuracy).coerceAtLeast(1) else 0,
            l.provider == LocationManager.NETWORK_PROVIDER,
        )
}
