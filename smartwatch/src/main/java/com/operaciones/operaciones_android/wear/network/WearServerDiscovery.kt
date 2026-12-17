package com.operaciones.operaciones_android.wear.network

import android.content.Context
import android.net.Uri
import android.util.Log
import com.operaciones.operaciones_android.wear.config.TlsConfig
import com.operaciones.operaciones_android.wear.config.WearApiConfig
import com.operaciones.operaciones_android.wear.config.WearConnectionMode
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Modo directo: cuando la dirección guardada deja de responder (la compu cambió de IP), el reloj
 * busca la API en su propia red Wi-Fi probando GET /health en el puerto 3001, igual que
 * ServerDiscovery del teléfono. Una sola búsqueda a la vez y, si no encuentra nada, espera
 * [COOLDOWN_MS] antes de volver a buscar para no gastar batería.
 */
object WearServerDiscovery {
    private const val TAG = "WearServerDiscovery"
    private const val API_PORT = 3001
    private const val THREADS = 16
    private const val CONNECT_TIMEOUT_MS = 900L
    private const val READ_TIMEOUT_MS = 1_500L
    private const val TOTAL_TIMEOUT_MS = 20_000L
    private const val COOLDOWN_MS = 60_000L

    // Interfaces que no son la red local: túnel VPN, datos móviles, Bluetooth, loopback.
    private val IGNORED_PREFIXES = listOf("lo", "tun", "rmnet", "dummy", "ccmni", "ipsec", "p2p", "bt")

    private val lock = Any()
    private val background = Executors.newSingleThreadExecutor()

    @Volatile
    private var lastSearchAt = 0L

    /**
     * Devuelve la nueva URL base si la API apareció en otra dirección, o null si no cambió.
     * Solo actúa en modo directo; en modo teléfono la búsqueda la hace el teléfono.
     * Bloquea hasta 20 s: llamar fuera del hilo principal.
     */
    fun rediscover(context: Context): String? {
        if (WearApiConfig.connectionMode != WearConnectionMode.DIRECTO) return null
        val before = WearApiConfig.baseUrl
        synchronized(lock) {
            // Otra petición ya la encontró mientras esta esperaba.
            if (WearApiConfig.baseUrl != before) return WearApiConfig.baseUrl

            val now = System.currentTimeMillis()
            if (now - lastSearchAt < COOLDOWN_MS) return null
            lastSearchAt = now

            val found = runCatching { find(before) }.getOrNull()
            if (found == null || found == before) return null

            WearApiConfig.saveBaseUrl(context.applicationContext, found)
            Log.i(TAG, "La API cambió de dirección: $before -> $found")
            return WearApiConfig.baseUrl
        }
    }

    /** Igual que [rediscover], sin esperar el resultado (para errores de socket). */
    fun rediscoverAsync(context: Context) {
        val appContext = context.applicationContext
        background.execute { runCatching { rediscover(appContext) } }
    }

    private fun find(preferredBaseUrl: String): String? {
        val candidates = linkedSetOf<String>()
        Uri.parse(preferredBaseUrl).host?.takeIf { it.isNotBlank() }?.let { candidates += it }
        localAddresses().forEach { own ->
            val ownInt = toInt(own)
            val base = ownInt and 0xFFFFFF00.toInt()
            // Primero la puerta de enlace (.1, la compu cuando comparte su hotspot) y luego el resto.
            (listOf(1) + (2..254)).forEach { last ->
                val ip = base or last
                if (ip != ownInt) candidates += intToIp(ip)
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
                return "https://$host:$API_PORT"
            }
            return null
        } finally {
            pool.shutdownNow()
        }
    }

    private fun localAddresses(): List<Inet4Address> = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback && IGNORED_PREFIXES.none { p -> it.name.startsWith(p) } }
            .flatMap { it.interfaceAddresses }
            .mapNotNull { it.address as? Inet4Address }
            .filter { !it.isLinkLocalAddress && !it.isLoopbackAddress }
            .distinct()
    }.getOrElse {
        Log.w(TAG, "No se pudieron leer las interfaces", it)
        emptyList()
    }

    private val probeClient by lazy {
        TlsConfig.client.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .callTimeout(READ_TIMEOUT_MS + CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    private fun isApi(host: String): Boolean {
        val request = Request.Builder().url("https://$host:$API_PORT/health").build()
        return runCatching {
            probeClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use false
                val json = JSONObject(response.body?.string().orEmpty())
                json.optBoolean("ok") && json.optString("mensaje").contains("API", ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    private fun toInt(ip: Inet4Address): Int =
        ip.address.fold(0) { acc, byte -> (acc shl 8) or (byte.toInt() and 0xFF) }

    private fun intToIp(ip: Int): String =
        "${ip ushr 24 and 0xFF}.${ip ushr 16 and 0xFF}.${ip ushr 8 and 0xFF}.${ip and 0xFF}"
}
