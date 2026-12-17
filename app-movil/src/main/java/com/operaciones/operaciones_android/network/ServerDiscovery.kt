package com.operaciones.operaciones_android.network

import com.operaciones.operaciones_android.config.TlsConfig
import android.net.Uri
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Busca la API de Operaciones en la red local sin internet (red Ku, hotspot de la compu o del
 * teléfono). Prueba GET /health en el puerto 3001 de cada equipo de la red del teléfono y devuelve
 * la primera dirección que responde como la API. Así no importa qué IP le dé la red a la compu.
 */
object ServerDiscovery {
    private const val TAG = "ServerDiscovery"
    private const val API_PORT = 3001
    private const val THREADS = 48
    private const val CONNECT_TIMEOUT_MS = 900L
    private const val READ_TIMEOUT_MS = 1_500L
    private const val TOTAL_TIMEOUT_MS = 15_000L

    // Interfaces que no son red local: túnel VPN, datos móviles, loopback.
    private val IGNORED_PREFIXES = listOf("lo", "tun", "rmnet", "dummy", "ccmni", "ipsec", "p2p")

    /**
     * Devuelve la URL base de la API (https://IP:3001) o null si no se encontró.
     * Bloquea el hilo: llamar fuera del hilo principal.
     */
    fun find(preferredBaseUrl: String?): String? {
        val candidates = linkedSetOf<String>()
        Uri.parse(preferredBaseUrl.orEmpty()).host?.takeIf { it.isNotBlank() }?.let { candidates += it }
        localSubnets().forEach { own ->
            val base = WifiNetworkBinder.toInt(own) and 0xFFFFFF00.toInt()
            // Primero la puerta de enlace (.1, la compu cuando comparte su hotspot) y luego el resto.
            (listOf(1) + (2..254)).forEach { last ->
                val ip = base or last
                if (ip != WifiNetworkBinder.toInt(own)) candidates += intToIp(ip)
            }
        }
        if (candidates.isEmpty()) return null
        Log.i(TAG, "Buscando la API en ${candidates.size} direcciones")

        val pool = Executors.newFixedThreadPool(THREADS)
        val completion = ExecutorCompletionService<String?>(pool)
        candidates.forEach { host -> completion.submit { if (isApi(host)) host else null } }
        try {
            val deadline = System.currentTimeMillis() + TOTAL_TIMEOUT_MS
            repeat(candidates.size) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0) return null
                val host = completion.poll(remaining, TimeUnit.MILLISECONDS)?.get() ?: return@repeat
                Log.i(TAG, "API encontrada en $host")
                return "https://$host:$API_PORT"
            }
            return null
        } finally {
            pool.shutdownNow()
        }
    }

    /**
     * IPv4 propias en redes locales (cable Ethernet, Wi-Fi, hotspot, USB), no en VPN ni datos móviles.
     * No se exige que sean IP privadas: la red Ku usa direcciones como 3.30.11.x.
     */
    private fun localSubnets(): List<Inet4Address> {
        val result = linkedSetOf<Inet4Address>()
        WifiNetworkBinder.localAddresses.forEach { (ip, _) -> result += ip }
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback && IGNORED_PREFIXES.none { p -> it.name.startsWith(p) } }
                .flatMap { it.interfaceAddresses }
                .mapNotNull { it.address as? Inet4Address }
                .filter { !it.isLinkLocalAddress && !it.isLoopbackAddress }
                .forEach { result += it }
        }.onFailure { Log.w(TAG, "No se pudieron leer las interfaces", it) }
        return result.toList()
    }

    private fun isApi(host: String): Boolean {
        // Si la IP está en el cable o en el Wi-Fi se sale directo por esa red, aunque haya una VPN
        // encendida. Si la VPN no permite saltarse el túnel, se usa la ruta normal: el perfil de la
        // VPN puede excluir la red local (route ... net_gateway) y entonces esa IP ya sale por ella.
        val wifi = WifiNetworkBinder.networkFor(host)?.takeIf { !WifiNetworkBinder.vpnBlocksWifi }
        val client = TlsConfig.client.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(READ_TIMEOUT_MS + CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .apply { wifi?.let { socketFactory(it.socketFactory) } }
            .build()
        val request = Request.Builder().url("https://$host:$API_PORT/health").build()
        return runCatching {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val json = JSONObject(response.body?.string().orEmpty())
                json.optBoolean("ok") && json.optString("mensaje").contains("API", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    private fun intToIp(ip: Int): String =
        "${ip ushr 24 and 0xFF}.${ip ushr 16 and 0xFF}.${ip ushr 8 and 0xFF}.${ip and 0xFF}"
}
