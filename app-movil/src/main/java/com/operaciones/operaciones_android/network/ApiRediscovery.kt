package com.operaciones.operaciones_android.network

import android.content.Context
import android.util.Log
import com.operaciones.operaciones_android.config.ApiConfig
import java.util.concurrent.Executors

/**
 * Vuelve a buscar la API cuando la dirección guardada deja de responder (la compu cambió de IP en
 * la red Ku o en el hotspot). Así el reloj sigue funcionando sin cerrar sesión en el teléfono.
 * Una sola búsqueda a la vez; tras una búsqueda sin éxito se espera [COOLDOWN_MS] antes de repetir.
 */
object ApiRediscovery {
    private const val TAG = "ApiRediscovery"
    private const val COOLDOWN_MS = 60_000L

    private val lock = Any()
    private val background = Executors.newSingleThreadExecutor()

    @Volatile
    private var lastSearchAt = 0L

    /**
     * Devuelve la nueva URL de la API si se encontró en otra dirección, o null si no cambió.
     * Bloquea hasta 15 s: llamar fuera del hilo principal.
     */
    fun rediscover(context: Context): String? {
        val appContext = context.applicationContext
        ApiConfig.load(appContext)
        val before = ApiConfig.BASE_URL
        synchronized(lock) {
            // Otra petición ya la encontró mientras esta esperaba.
            ApiConfig.load(appContext)
            if (ApiConfig.BASE_URL != before) return ApiConfig.BASE_URL

            val now = System.currentTimeMillis()
            if (now - lastSearchAt < COOLDOWN_MS) return null
            lastSearchAt = now

            val found = runCatching { ServerDiscovery.find(before) }.getOrNull()
            if (found == null || found == before) return null

            ApiConfig.adoptFoundServer(appContext, found)
            WifiNetworkBinder.refresh()
            Log.i(TAG, "La API cambió de dirección: $before -> $found")
            return found
        }
    }

    /** Igual que [rediscover], sin esperar el resultado (para errores de socket). */
    fun rediscoverAsync(context: Context) {
        val appContext = context.applicationContext
        background.execute { runCatching { rediscover(appContext) } }
    }
}
