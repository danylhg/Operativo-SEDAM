package com.operaciones.operaciones_android.wear.config

import android.content.Context
import com.operaciones.operaciones_android.wear.R
import io.socket.client.IO
import okhttp3.OkHttpClient
import okhttp3.internal.tls.OkHostnameVerifier
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier

/**
 * Toda la comunicación directa del reloj con la API va cifrada (HTTPS + WSS); misma regla que
 * TlsConfig de la app del teléfono.
 *
 * - network_security_config.xml prohíbe el texto plano y confía en la CA propia del sistema
 *   (res/raw/operaciones_ca.pem, la genera api/scripts/generar-certificados.js).
 * - Si la IP del servidor no viene en el certificado, se acepta solo cuando lo firmó nuestra CA.
 *
 * Usar siempre [client] (o client.newBuilder()) en lugar de OkHttpClient(); Socket.IO lo usa por
 * defecto desde [init].
 */
object TlsConfig {
    @Volatile
    private var ca: X509Certificate? = null

    private val hostnameVerifier = HostnameVerifier { host, session ->
        if (OkHostnameVerifier.verify(host, session)) return@HostnameVerifier true
        val authority = ca ?: return@HostnameVerifier false
        val leaf = runCatching { session.peerCertificates.firstOrNull() as? X509Certificate }
            .getOrNull() ?: return@HostnameVerifier false
        runCatching {
            leaf.checkValidity()
            leaf.verify(authority.publicKey)
            true
        }.getOrDefault(false)
    }

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .hostnameVerifier(hostnameVerifier)
            .build()
    }

    fun init(context: Context) {
        ca = context.resources.openRawResource(R.raw.operaciones_ca).use { input ->
            CertificateFactory.getInstance("X.509").generateCertificate(input) as X509Certificate
        }
        IO.setDefaultOkHttpCallFactory(client)
        IO.setDefaultOkHttpWebSocketFactory(client)
    }
}
