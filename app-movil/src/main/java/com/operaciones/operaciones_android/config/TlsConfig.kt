package com.operaciones.operaciones_android.config

import android.content.Context
import android.net.http.SslError
import android.os.Build
import android.webkit.SslErrorHandler
import android.webkit.WebView
import android.webkit.WebViewClient
import com.operaciones.operaciones_android.R
import io.socket.client.IO
import okhttp3.OkHttpClient
import okhttp3.internal.tls.OkHostnameVerifier
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier

/**
 * Toda la comunicación con la API va cifrada (HTTPS + WSS).
 *
 * - network_security_config.xml prohíbe el texto plano y confía en la CA propia del sistema
 *   (res/raw/operaciones_ca.pem, la genera api/scripts/generar-certificados.js) además de las del
 *   sistema para los mapas y servicios de internet.
 * - El servidor cambia de IP en campo (hotspot, red Ku, búsqueda automática). Si la IP no viene en
 *   el certificado, se acepta igual solo cuando el certificado lo firmó nuestra CA: nadie más
 *   tiene su llave, así que sigue siendo el servidor del sistema y la conexión sigue cifrada.
 *
 * Usar siempre [client] (o client.newBuilder()) en lugar de OkHttpClient(); Socket.IO lo usa por
 * defecto desde [init].
 */
object TlsConfig {
    @Volatile
    private var ca: X509Certificate? = null

    private val hostnameVerifier = HostnameVerifier { host, session ->
        if (OkHostnameVerifier.verify(host, session)) return@HostnameVerifier true
        val leaf = runCatching { session.peerCertificates.firstOrNull() as? X509Certificate }.getOrNull()
        isSystemServer(leaf)
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .hostnameVerifier(hostnameVerifier)
            .build()
    }

    /** true si el certificado del servidor lo firmó la CA del sistema y está vigente. */
    fun isSystemServer(cert: X509Certificate?): Boolean {
        val authority = ca ?: return false
        if (cert == null) return false
        return runCatching {
            cert.checkValidity()
            cert.verify(authority.publicKey)
            true
        }.getOrDefault(false)
    }

    /**
     * WebViewClient para páginas que cargan contenido de la API (reproductores de video):
     * acepta el certificado solo si lo firmó la CA del sistema; cualquier otro error TLS se cancela.
     */
    open class SecureWebViewClient : WebViewClient() {
        override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler, error: SslError) {
            val cert = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                error.certificate.x509Certificate
            } else {
                null
            }
            if (isSystemServer(cert)) handler.proceed() else handler.cancel()
        }
    }

    fun init(context: Context) {
        ca = context.resources.openRawResource(R.raw.operaciones_ca).use { input ->
            CertificateFactory.getInstance("X.509").generateCertificate(input) as X509Certificate
        }
        IO.setDefaultOkHttpCallFactory(client)
        IO.setDefaultOkHttpWebSocketFactory(client)
    }
}
