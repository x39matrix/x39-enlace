package io.livekit.android.sample

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.x39.bolsillo.Icp
import org.x39.bolsillo.IcpLlave
import x39.wallet.android.BaseActivity
import x39.wallet.android.Estilo
import x39.wallet.android.protegerContraCapturas
import java.util.Locale

/**
 * Un envío de ICP ya revisado en pantalla. `momentoNs` es el instante de la revisión y viaja
 * dentro del envío (`created_at_time`): mientras no cambie, el ledger reconoce un reintento
 * como el mismo envío y no lo paga dos veces.
 */
internal class IcpEnvio(
    val principal: String,
    /** Cuenta de destino: 64 hexadecimales. */
    val destino: String,
    /** `cuenta` o `principal`: cómo lo escribió la persona. */
    val forma: String,
    val escrito: String,
    val e8s: Long,
    val comision: Long,
    val saldo: Long,
    val momentoNs: Long,
) {
    /** null: aún sin intentar. [IcpEnvios.EN_CURSO], o las tres líneas que devuelve `Icp.enviar`. */
    @Volatile
    var resultado: String? = null
        private set

    /**
     * true mientras algún intento de este envío haya quedado sin confirmar. Solo la despeja un
     * intento que la red certifique como hecho (o como ya hecho antes): que un reintento se
     * rechace no dice nada del intento anterior.
     */
    @Volatile
    var enDuda = false
        private set

    fun empezar() {
        resultado = IcpEnvios.EN_CURSO
    }

    /** Anota cómo ha terminado un intento: las tres líneas de `Icp.enviar`. */
    fun anotar(texto: String) {
        when (texto.substringBefore('\n')) {
            "hecho", "duplicado" -> enDuda = false
            "rechazado" -> { }
            else -> enDuda = true
        }
        resultado = texto
    }
}

/** Último envío de ICP de esta sesión de la app. Solo en memoria: no se escribe nada en disco. */
internal object IcpEnvios {
    const val EN_CURSO = "en_curso"

    @Volatile
    var ultimo: IcpEnvio? = null
}

/**
 * Enviar ICP: formulario → revisión → desbloqueo (prompt) → firma → envío → resultado. FLAG_SECURE,
 * como la pantalla de enviar Bitcoin.
 *
 * Reparto del trabajo, igual que en [IcpActivity]:
 *  - `IcpLlave` (biblioteca SIN red) valida lo que se escribe y firma. Es la única que ve la
 *    semilla, dentro de `conSemilla` y solo lo que dura la firma.
 *  - `Icp` (biblioteca CON red) recibe lo ya firmado y, antes de enviarlo, comprueba con las
 *    bibliotecas oficiales de ICP que dice exactamente lo que aquí se revisó. Si no, no envía.
 *
 * Aquí no se decide nada sobre dinero: la pantalla enseña lo que devuelven las bibliotecas y
 * les pasa de vuelta, tal cual, los valores revisados.
 *
 * Solo hay red cuando la persona lo pide: al pulsar «Revisar» (saldo y comisión) y al firmar.
 */
@RequiresApi(Build.VERSION_CODES.M) // la semilla del Keystore exige Android 6, como el resto de la billetera
class IcpEnviarActivity : BaseActivity() {

    private lateinit var col: LinearLayout
    private var principal = ""
    private var cuenta = ""
    private var ocupado = false

    /** Mientras hay una operación en curso, «atrás» no cierra la pantalla. */
    private val sinVolver = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            aviso(getString(R.string.x39_icp_env_espera))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.protegerContraCapturas()
        principal = intent.getStringExtra(EXTRA_PRINCIPAL).orEmpty()
        cuenta = intent.getStringExtra(EXTRA_CUENTA).orEmpty()
        col = Estilo.columna(this)
        setContentView(Estilo.envolver(this, col))
        if (principal.isEmpty() || cuenta.length != 64) {
            finish()
            return
        }
        onBackPressedDispatcher.addCallback(this, sinVolver)
        formulario("", "")
    }

    private fun ocupar(si: Boolean) {
        ocupado = si
        sinVolver.isEnabled = si
    }

    private fun ocultarTeclado() {
        val foco = currentFocus ?: return
        (getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
            ?.hideSoftInputFromWindow(foco.windowToken, 0)
    }

    // ------------------------------------------------------------------ 1. formulario

    private fun formulario(destinoPrevio: String, importePrevio: String) {
        ocupar(false)
        col.removeAllViews()
        col.addView(cabecera(getString(R.string.x39_icp_env_titulo)))
        // Compilación de laboratorio: la semilla es de pruebas, pero la red de ICP es la real.
        if (repo.ajustes.red.name != "MAINNET") {
            col.addView(Estilo.texto(this, getString(R.string.x39_icp_aviso_pruebas), 12f, Estilo.peligro))
        }
        pendiente()?.let { col.addView(it) }

        val destino = Estilo.campo(this, getString(R.string.x39_icp_env_destino)).apply {
            setText(destinoPrevio)
            typeface = Typeface.MONOSPACE
            textSize = 13f
        }
        val importe = Estilo.campo(this, getString(R.string.x39_icp_env_importe), numerico = true).apply {
            setText(importePrevio)
        }
        col.addView(destino)
        col.addView(importe)
        col.addView(Estilo.texto(this, getString(R.string.x39_icp_env_ayuda), 12f, Estilo.gris))

        val estado = Estilo.texto(this, "", 13f, Estilo.aviso)
        val boton = Estilo.boton(this, getString(R.string.x39_icp_env_revisar)) { }
        boton.setOnClickListener { revisar(destino, importe, estado, boton) }
        col.addView(boton)
        col.addView(estado)
    }

    /** Aviso del último envío de esta sesión, si está en curso o quedó sin confirmar. */
    private fun pendiente(): View? {
        val p = IcpEnvios.ultimo ?: return null
        if (p.principal != principal) return null
        val en = p.destino.take(8)
        val t = Estilo.tarjeta(this)
        if (p.resultado == IcpEnvios.EN_CURSO) {
            t.addView(Estilo.texto(this, getString(R.string.x39_icp_env_en_curso, icp(p.e8s), en), 13f, Estilo.aviso))
            t.addView(Estilo.boton(this, getString(R.string.x39_icp_env_actualizar), principal = false) { formulario("", "") })
            return t
        }
        if (p.enDuda) {
            t.addView(Estilo.texto(this, getString(R.string.x39_icp_env_pendiente, icp(p.e8s), en), 13f, Estilo.aviso))
            t.addView(Estilo.texto(this, getString(R.string.x39_icp_env_que_hacer), 12f, Estilo.gris))
            t.addView(Estilo.boton(this, getString(R.string.x39_icp_env_reintentar)) { revision(p) })
            return t
        }
        return null
    }

    private fun revisar(destino: EditText, importe: EditText, estado: TextView, boton: TextView) {
        if (ocupado) return
        val escrito = destino.text.toString().trim()
        val cantidad = importe.text.toString().trim()
        if (escrito.isEmpty() || cantidad.isEmpty()) {
            estado.text = getString(R.string.x39_icp_env_faltan)
            return
        }
        // Destino e importe los valida la biblioteca sin red. Aquí no se toca la semilla.
        val lineas = try {
            IcpLlave.revisar(escrito, cantidad).split('\n')
        } catch (e: LinkageError) {
            estado.text = getString(R.string.x39_icp_sin_biblioteca)
            return
        } catch (e: RuntimeException) {
            estado.text = motivoRevision(codigoDe(e))
            return
        }
        val e8s = lineas.getOrNull(1)?.toLongOrNull()
        if (lineas.size != 3 || lineas[0].length != 64 || e8s == null || e8s <= 0L) {
            estado.text = getString(R.string.x39_icp_motivo_interno)
            return
        }
        if (lineas[0] == cuenta) {
            estado.text = getString(R.string.x39_icp_env_mismo)
            return
        }
        // Saldo y comisión, de la red: se piden ahora, porque la persona ha pulsado «Revisar».
        ocupar(true)
        boton.isEnabled = false
        estado.text = getString(R.string.x39_icp_env_consultando)
        lanzar(alFallar = { e ->
            ocupar(false)
            boton.isEnabled = true
            estado.text = if (e is LinkageError) {
                getString(R.string.x39_icp_sin_biblioteca)
            } else {
                getString(R.string.x39_icp_env_fallo_consulta, motivoRed(codigoDe(e)))
            }
        }) {
            val datos = withContext(Dispatchers.IO) { Icp.preparar(principal) }.split('\n')
            val saldo = datos.getOrNull(0)?.toLongOrNull()
            val comision = datos.getOrNull(1)?.toLongOrNull()
            ocupar(false)
            boton.isEnabled = true
            if (datos.size != 2 || saldo == null || comision == null ||
                saldo < 0L || comision <= 0L || comision > COMISION_MAXIMA
            ) {
                estado.text = getString(R.string.x39_icp_env_datos_raros)
            } else if (e8s > saldo - comision) {
                estado.text = getString(R.string.x39_icp_env_sin_fondos, icp(saldo), icp(comision))
            } else {
                ocultarTeclado()
                revision(
                    IcpEnvio(
                        principal = principal,
                        destino = lineas[0],
                        forma = lineas[2],
                        escrito = escrito,
                        e8s = e8s,
                        comision = comision,
                        saldo = saldo,
                        momentoNs = System.currentTimeMillis() * 1_000_000L,
                    ),
                )
            }
        }
    }

    // ------------------------------------------------------------------ 2. revisión

    private fun revision(o: IcpEnvio) {
        ocupar(false)
        col.removeAllViews()
        col.addView(cabecera(getString(R.string.x39_icp_env_revisa)))
        // En un reintento el saldo de la primera revisión ya no es de fiar: no se enseña.
        col.addView(tarjetaDelEnvio(o, conSaldo = o.resultado == null))
        col.addView(Estilo.texto(this, getString(R.string.x39_icp_env_irreversible), 12f, Estilo.peligro))
        col.addView(Estilo.texto(this, getString(R.string.x39_icp_env_recomprueba), 12f, Estilo.gris))
        col.addView(Estilo.boton(this, getString(R.string.x39_icp_env_firmar)) { firmar(o) })
        col.addView(Estilo.boton(this, getString(R.string.x39_icp_env_corregir), principal = false) {
            formulario(o.escrito, icp(o.e8s))
        })
    }

    /** Lo que se va a firmar (o se ha firmado), tal como lo devolvió la biblioteca. */
    private fun tarjetaDelEnvio(o: IcpEnvio, conSaldo: Boolean): View {
        val t = Estilo.tarjeta(this)
        t.addView(Estilo.texto(this, getString(R.string.x39_icp_env_destino_titulo), 12f, Estilo.gris))
        t.addView(Estilo.texto(this, enGrupos(o.destino), 14f).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        })
        if (o.forma == "principal") {
            t.addView(Estilo.texto(this, getString(R.string.x39_icp_env_destino_principal, o.escrito), 11f, Estilo.tenue))
        }
        t.addView(Estilo.texto(this, getString(R.string.x39_icp_env_importe_linea, icp(o.e8s)), 16f))
        t.addView(Estilo.texto(this, getString(R.string.x39_icp_env_comision_linea, icp(o.comision)), 13f, Estilo.gris))
        t.addView(Estilo.texto(this, getString(R.string.x39_icp_env_total_linea, icp(o.e8s + o.comision)), 14f, Estilo.aviso))
        if (conSaldo) {
            t.addView(Estilo.texto(this, getString(R.string.x39_icp_env_queda_linea, icp(o.saldo - o.e8s - o.comision)), 12f, Estilo.tenue))
        }
        return t
    }

    // ------------------------------------------------------------------ 3. firma y envío

    /** Prompt por operación; si se cancela no pasa nada y la revisión sigue en pantalla. */
    private fun firmar(o: IcpEnvio) {
        if (ocupado) return
        conSemilla(
            getString(R.string.x39_icp_env_auth_titulo),
            getString(R.string.x39_icp_env_auth_sub, icp(o.e8s), o.destino.take(8)),
        ) { m ->
            if (ocupado) return@conSemilla
            ocupar(true)
            val ahoraNs = System.currentTimeMillis() * 1_000_000L
            val firmado = try {
                withContext(Dispatchers.Default) {
                    m.usar { b ->
                        IcpLlave.firmarEnvio(b, b.remaining(), o.destino, o.e8s, o.comision, o.momentoNs, ahoraNs)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                pintarResultado(o, "rechazado\nbiblioteca\n")
                return@conSemilla
            } catch (e: RuntimeException) {
                pintarResultado(o, "rechazado\nfirma\n" + codigoDe(e))
                return@conSemilla
            }
            // La semilla ya no hace falta: el envío sigue en otra corrutina y esta termina aquí,
            // con lo que `conSemilla` cierra y borra el mnemónico enseguida.
            enviar(o, firmado)
        }
    }

    private fun enviar(o: IcpEnvio, firmado: String) {
        ocupar(true)
        o.empezar()
        IcpEnvios.ultimo = o
        col.removeAllViews()
        col.addView(cabecera(getString(R.string.x39_icp_env_enviando)))
        col.addView(Estilo.texto(this, getString(R.string.x39_icp_env_enviando_texto), 14f))
        col.addView(tarjetaDelEnvio(o, conSaldo = false))
        lanzar {
            // No cancelable: si la pantalla se cierra a medias, la llamada termina igual y su
            // resultado queda anotado en IcpEnvios, donde lo encuentra la próxima visita.
            val texto = withContext(NonCancellable) {
                withContext(Dispatchers.IO) {
                    val r = try {
                        Icp.enviar(firmado, o.principal, o.destino, o.e8s, o.comision, o.momentoNs)
                    } catch (e: LinkageError) {
                        "rechazado\nbiblioteca\n"
                    } catch (e: RuntimeException) {
                        // La biblioteca solo lanza antes de enviar, y lo dice con su código; con
                        // cualquier otro fallo no se puede afirmar que no haya salido nada.
                        val c = codigoDe(e)
                        if (c.startsWith("revision_") || c == "formato") {
                            "rechazado\nrevision\n$c"
                        } else {
                            "sin_confirmar\ninterno\n$c"
                        }
                    }
                    o.anotar(r)
                    r
                }
            }
            pintarResultado(o, texto)
        }
    }

    // ------------------------------------------------------------------ 4. resultado

    /** `texto`: las tres líneas de `Icp.enviar` (estado, código y detalle), o su equivalente. */
    private fun pintarResultado(o: IcpEnvio, texto: String) {
        ocupar(false)
        val lineas = texto.split('\n')
        val estado = lineas.getOrElse(0) { "" }
        val codigo = lineas.getOrElse(1) { "" }
        val detalle = lineas.getOrElse(2) { "" }
        col.removeAllViews()
        when (estado) {
            "hecho", "duplicado" -> {
                col.addView(cabecera(getString(R.string.x39_icp_env_hecho)))
                val frase = if (estado == "hecho") {
                    getString(R.string.x39_icp_env_hecho_texto, icp(o.e8s), codigo)
                } else {
                    getString(R.string.x39_icp_env_duplicado_texto, codigo)
                }
                col.addView(Estilo.texto(this, frase, 15f, Estilo.ok))
                col.addView(tarjetaDelEnvio(o, conSaldo = false))
                col.addView(Estilo.boton(this, getString(R.string.x39_icp_env_volver)) { finish() })
            }
            "rechazado" -> {
                col.addView(cabecera(getString(R.string.x39_icp_env_no_enviado)))
                col.addView(Estilo.texto(this, motivoRechazo(codigo, detalle), 14f, Estilo.aviso))
                if (o.enDuda) {
                    // Este intento no ha salido, pero uno anterior del mismo envío sigue sin
                    // confirmar: lo único seguro sigue siendo reintentar ese mismo envío.
                    col.addView(Estilo.texto(this, getString(R.string.x39_icp_env_que_hacer), 13f))
                    col.addView(tarjetaDelEnvio(o, conSaldo = false))
                    col.addView(Estilo.boton(this, getString(R.string.x39_icp_env_reintentar)) { revision(o) })
                } else {
                    col.addView(tarjetaDelEnvio(o, conSaldo = false))
                    col.addView(Estilo.boton(this, getString(R.string.x39_icp_env_corregir)) {
                        formulario(o.escrito, icp(o.e8s))
                    })
                }
                col.addView(Estilo.boton(this, getString(R.string.x39_icp_env_volver), principal = false) { finish() })
            }
            else -> {
                // `sin_confirmar`, o cualquier cosa que no se entienda: no se afirma nada.
                col.addView(cabecera(getString(R.string.x39_icp_env_sin_confirmar)))
                col.addView(Estilo.texto(this, getString(R.string.x39_icp_env_sin_confirmar_texto, motivoDuda(codigo)), 14f, Estilo.aviso))
                if (detalle.isNotEmpty()) col.addView(Estilo.texto(this, detalle, 11f, Estilo.tenue))
                col.addView(Estilo.texto(this, getString(R.string.x39_icp_env_que_hacer), 13f))
                col.addView(tarjetaDelEnvio(o, conSaldo = false))
                col.addView(Estilo.boton(this, getString(R.string.x39_icp_env_reintentar)) { revision(o) })
                col.addView(Estilo.boton(this, getString(R.string.x39_icp_env_volver), principal = false) { finish() })
            }
        }
    }

    // ------------------------------------------------------------------ textos de los códigos

    /**
     * Las bibliotecas devuelven códigos fijos (minúsculas y guiones bajos): es la última palabra
     * del mensaje de la excepción. El texto de pantalla se pone aquí, en el idioma de la app.
     */
    private fun codigoDe(e: Throwable): String =
        Regex("[a-z]+(_[a-z]+)*").findAll(e.message.orEmpty()).lastOrNull()?.value.orEmpty()

    private fun motivoRevision(codigo: String): String = when (codigo) {
        "destino" -> getString(R.string.x39_icp_env_m_destino)
        "destino_suma" -> getString(R.string.x39_icp_env_m_destino_suma)
        "destino_prohibido" -> getString(R.string.x39_icp_env_m_destino_prohibido)
        "importe" -> getString(R.string.x39_icp_env_m_importe)
        "importe_cero" -> getString(R.string.x39_icp_env_m_importe_cero)
        else -> getString(R.string.x39_icp_motivo_interno)
    }

    private fun motivoRed(codigo: String): String = when (codigo) {
        "red" -> getString(R.string.x39_icp_motivo_red)
        "tiempo" -> getString(R.string.x39_icp_motivo_tiempo)
        "autenticacion" -> getString(R.string.x39_icp_motivo_autenticacion)
        else -> getString(R.string.x39_icp_motivo_interno)
    }

    private fun motivoRechazo(codigo: String, detalle: String): String = when (codigo) {
        "fondos" -> getString(R.string.x39_icp_env_r_fondos, detalle.toLongOrNull()?.let { icp(it) } ?: "?")
        "comision" -> getString(R.string.x39_icp_env_r_comision, detalle.toLongOrNull()?.let { icp(it) } ?: "?")
        "antiguo" -> getString(R.string.x39_icp_env_r_antiguo)
        "futuro" -> getString(R.string.x39_icp_env_r_futuro)
        "sin_conexion" -> getString(R.string.x39_icp_env_r_sin_conexion)
        "ledger" -> getString(R.string.x39_icp_env_r_ledger, detalle)
        "firma" -> getString(R.string.x39_icp_env_r_firma, detalle)
        "revision" -> getString(R.string.x39_icp_env_r_revision, detalle)
        "biblioteca" -> getString(R.string.x39_icp_sin_biblioteca)
        else -> getString(R.string.x39_icp_env_r_interno)
    }

    private fun motivoDuda(codigo: String): String = when (codigo) {
        "red" -> getString(R.string.x39_icp_env_d_red)
        "tiempo" -> getString(R.string.x39_icp_env_d_tiempo)
        "peticion" -> getString(R.string.x39_icp_env_d_peticion)
        else -> getString(R.string.x39_icp_env_d_otro, codigo)
    }

    /** La cuenta en ocho grupos de ocho: así se puede comparar a la vista. */
    private fun enGrupos(hex: String): String = hex.chunked(8).joinToString(" ")

    companion object {
        private const val EXTRA_PRINCIPAL = "x39.icp.principal"
        private const val EXTRA_CUENTA = "x39.icp.cuenta"
        private const val E8S_POR_ICP = 100_000_000L

        /** Tope de cordura de la comisión, el mismo de las bibliotecas: cien veces la actual. */
        private const val COMISION_MAXIMA = 1_000_000L

        /** `principal` y `cuenta` son los que acaba de calcular [IcpActivity]: datos públicos. */
        fun intencion(contexto: Context, principal: String, cuenta: String): Intent =
            Intent(contexto, IcpEnviarActivity::class.java)
                .putExtra(EXTRA_PRINCIPAL, principal)
                .putExtra(EXTRA_CUENTA, cuenta)

        /** e8s -> «1.23456789». Solo enteros: nada de coma flotante con dinero. */
        internal fun icp(e8s: Long): String =
            String.format(Locale.ROOT, "%d.%08d", e8s / E8S_POR_ICP, e8s % E8S_POR_ICP)
    }
}
