package io.livekit.android.sample

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.x39.bolsillo.Icp
import org.x39.bolsillo.IcpLlave
import x39.wallet.android.BaseActivity
import x39.wallet.android.BilleteraActivity
import x39.wallet.android.Estilo
import x39.wallet.android.WalletRepository
import java.text.DateFormat
import java.util.Date

/**
 * Billetera de ICP de las ediciones con billetera (`general` y `escritorio`): dirección propia
 * (recibir), saldo y la entrada a enviar, que tiene su propia pantalla ([IcpEnviarActivity]).
 *
 * La identidad de ICP sale de las MISMAS 12 palabras que la billetera Bitcoin, por la ruta
 * estándar m/44'/223'/0'/0/0 (la de keysmith, quill y dfx), así que no hay segunda copia de
 * seguridad. El módulo `:wallet` no se toca: esta pantalla hereda de su `BaseActivity` y pide
 * la semilla con `conSemilla`, igual que la pantalla de enviar.
 *
 *  - La semilla solo la ve `IcpLlave` (biblioteca sin red), en su ByteBuffer directo y durante
 *    una llamada. De ahí sale únicamente material público: principal y cuenta.
 *  - NO SE GUARDA NADA: ni el principal ni la cuenta se escriben en disco. Se recalculan cada
 *    vez que se abre la pantalla, con su autenticación. Así nunca se enseña una dirección de
 *    una semilla que ya no es la de esta billetera.
 *  - `Icp` (biblioteca con red) solo recibe el principal, y solo cuando el usuario pulsa
 *    «Consultar saldo»: la pantalla no hace ninguna petición de red por su cuenta.
 */
@RequiresApi(Build.VERSION_CODES.M) // la semilla del Keystore exige Android 6, como el resto de la billetera
class IcpActivity : BaseActivity() {

    private lateinit var col: LinearLayout
    private var principal = ""
    private var cuenta = ""
    private var consulta: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        col = Estilo.columna(this)
        setContentView(Estilo.envolver(this, col))
        cerrada()
        if (savedInstanceState == null && repo.estado() == WalletRepository.Estado.LISTA) desbloquear()
    }

    /** Antes de autenticarse: no hay nada derivado; solo la explicación y el botón. */
    private fun cerrada() {
        col.removeAllViews()
        col.addView(cabecera(getString(R.string.x39_icp_titulo)))
        when (repo.estado()) {
            WalletRepository.Estado.SIN_BILLETERA -> {
                col.addView(Estilo.texto(this, getString(R.string.x39_icp_sin_billetera), 14f, Estilo.gris))
                col.addView(Estilo.boton(this, getString(R.string.x39_icp_ir_a_bitcoin)) {
                    startActivity(Intent(this, BilleteraActivity::class.java))
                    finish()
                })
            }
            WalletRepository.Estado.CLAVE_INVALIDADA -> {
                col.addView(Estilo.texto(this, getString(R.string.x39_icp_explica), 14f, Estilo.gris))
                col.addView(Estilo.boton(this, getString(R.string.x39_icp_desbloquear)) { claveInvalidada() })
            }
            WalletRepository.Estado.LISTA -> {
                col.addView(Estilo.texto(this, getString(R.string.x39_icp_explica), 14f, Estilo.gris))
                col.addView(Estilo.boton(this, getString(R.string.x39_icp_desbloquear)) { desbloquear() })
            }
        }
    }

    /** Prompt por operación; si se cancela no pasa nada y la pantalla sigue cerrada. */
    private fun desbloquear() {
        conSemilla(getString(R.string.x39_icp_auth_titulo), getString(R.string.x39_icp_auth_sub)) { m ->
            val texto = try {
                withContext(Dispatchers.Default) { m.usar { b -> IcpLlave.identidad(b, b.remaining()) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                aviso(getString(R.string.x39_icp_sin_biblioteca))
                return@conSemilla
            } catch (e: RuntimeException) {
                aviso(getString(R.string.x39_icp_fallo_derivar))
                return@conSemilla
            }
            val lineas = texto.split('\n')
            if (lineas.size != 3 || lineas[0].isEmpty() || lineas[1].length != 64) {
                aviso(getString(R.string.x39_icp_fallo_derivar))
                return@conSemilla
            }
            principal = lineas[0]
            cuenta = lineas[1]
            abierta()
        }
    }

    private fun abierta() {
        col.removeAllViews()
        col.addView(cabecera(getString(R.string.x39_icp_titulo)))
        // Compilación de laboratorio: la semilla es de pruebas, pero la red de ICP es la real.
        if (repo.ajustes.red.name != "MAINNET") {
            col.addView(Estilo.texto(this, getString(R.string.x39_icp_aviso_pruebas), 12f, Estilo.peligro))
        }

        // Saldo: solo se consulta cuando el usuario lo pide.
        val tarjeta = Estilo.tarjeta(this)
        val saldo = Estilo.texto(this, getString(R.string.x39_icp_saldo_vacio), 28f, Estilo.aviso)
            .apply { setTypeface(typeface, Typeface.BOLD) }
        val estado = Estilo.texto(this, getString(R.string.x39_icp_saldo_sin_consultar), 12f, Estilo.gris)
        tarjeta.addView(saldo)
        tarjeta.addView(estado)
        col.addView(tarjeta)
        val boton = Estilo.boton(this, getString(R.string.x39_icp_consultar)) { }
        boton.setOnClickListener { consultar(saldo, estado, boton) }
        col.addView(boton)
        // Enviar: otra pantalla. Se le pasan el principal y la cuenta recién calculados (públicos);
        // para firmar volverá a pedir la semilla, con su propio prompt.
        col.addView(Estilo.boton(this, getString(R.string.x39_icp_enviar), principal = false) {
            startActivity(IcpEnviarActivity.intencion(this, principal, cuenta))
        })

        // Recibir: las dos formas de la misma cuenta.
        col.addView(Estilo.seccion(this, getString(R.string.x39_icp_recibir)))
        col.addView(ImageView(this).apply {
            adjustViewBounds = true
            setPadding(0, Estilo.dp(this@IcpActivity, 8), 0, Estilo.dp(this@IcpActivity, 8))
            setImageBitmap(qr(cuenta, Estilo.dp(this@IcpActivity, 220)))
            contentDescription = getString(R.string.x39_icp_cuenta)
        })
        col.addView(dato(R.string.x39_icp_cuenta, R.string.x39_icp_cuenta_para, cuenta))
        col.addView(dato(R.string.x39_icp_principal, R.string.x39_icp_principal_para, principal))

        col.addView(Estilo.texto(this, getString(R.string.x39_icp_nota_enviar), 12f, Estilo.aviso))
        col.addView(Estilo.texto(this, getString(R.string.x39_icp_nota_semilla), 12f, Estilo.gris))
        col.addView(Estilo.texto(this, getString(R.string.x39_icp_nota_red), 12f, Estilo.gris))
    }

    /** Un identificador público con su explicación y su botón de copiar. */
    private fun dato(titulo: Int, para: Int, valor: String): View {
        val t = Estilo.tarjeta(this)
        t.addView(Estilo.texto(this, getString(titulo), 12f, Estilo.gris))
        t.addView(Estilo.texto(this, valor, 13f).apply {
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
        })
        t.addView(Estilo.texto(this, getString(para), 11f, Estilo.tenue))
        t.addView(Estilo.boton(this, getString(R.string.x39_icp_copiar), principal = false) {
            ContextCompat.getSystemService(this, ClipboardManager::class.java)
                ?.setPrimaryClip(ClipData.newPlainText(getString(titulo), valor))
            aviso(getString(R.string.x39_icp_copiado))
        })
        return t
    }

    private fun consultar(saldo: TextView, estado: TextView, boton: TextView) {
        if (consulta?.isActive == true) return
        boton.isEnabled = false
        estado.text = getString(R.string.x39_icp_consultando)
        consulta = lifecycleScope.launch {
            try {
                val valor = withContext(Dispatchers.IO) { Icp.saldo(principal) }
                saldo.text = getString(R.string.x39_icp_saldo_valor, valor)
                val hora = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM).format(Date())
                estado.text = getString(R.string.x39_icp_saldo_ok, hora)
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                estado.text = getString(R.string.x39_icp_sin_biblioteca)
            } catch (e: RuntimeException) {
                estado.text = getString(R.string.x39_icp_saldo_fallo, motivo(e.message))
            } finally {
                boton.isEnabled = true
            }
        }
    }

    /** La biblioteca devuelve un código fijo; el texto de pantalla se pone aquí, en el idioma de la app. */
    private fun motivo(mensaje: String?): String = when (mensaje?.removePrefix("Rust error: ")) {
        "red" -> getString(R.string.x39_icp_motivo_red)
        "tiempo" -> getString(R.string.x39_icp_motivo_tiempo)
        "autenticacion" -> getString(R.string.x39_icp_motivo_autenticacion)
        else -> getString(R.string.x39_icp_motivo_interno)
    }

    /** QR con el texto tal cual (sin prefijo): la cuenta es un dato público. */
    private fun qr(texto: String, lado: Int): Bitmap {
        val m = QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, lado, lado, mapOf(EncodeHintType.MARGIN to 1))
        val puntos = IntArray(lado * lado)
        for (y in 0 until lado) for (x in 0 until lado) puntos[y * lado + x] = if (m.get(x, y)) Color.BLACK else Color.WHITE
        return Bitmap.createBitmap(puntos, lado, lado, Bitmap.Config.RGB_565)
    }
}
