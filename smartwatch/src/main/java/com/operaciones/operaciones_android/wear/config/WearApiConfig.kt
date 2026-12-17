package com.operaciones.operaciones_android.wear.config

import android.content.Context
import android.net.Uri

/** Cómo llega el reloj a la API. */
enum class WearConnectionMode(val label: String) {
    /** El teléfono enlazado por Bluetooth hace de puente (no requiere WiFi en el reloj). */
    TELEFONO("Por teléfono (Bluetooth)"),

    /** El reloj se conecta por su cuenta a la dirección de la API (requiere una red que la alcance). */
    DIRECTO("Directo a la API")
}

object WearApiConfig {
    private const val PREFS = "sedam_wear_api_config"
    private const val KEY_BASE_URL = "base_url"
    private const val KEY_MODE = "modo_conexion"
    private const val DEFAULT_API_PORT = 3001

    const val DEFAULT_BASE_URL = "https://192.168.202.103:3001"

    var baseUrl: String = DEFAULT_BASE_URL
        private set

    @Volatile
    var connectionMode: WearConnectionMode = WearConnectionMode.TELEFONO
        private set

    fun load(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL
        baseUrl = normalizeBaseUrl(saved)
        connectionMode = prefs.getString(KEY_MODE, null)
            ?.let { name -> WearConnectionMode.entries.firstOrNull { it.name == name } }
            ?: WearConnectionMode.TELEFONO
        return baseUrl
    }

    fun saveConnectionMode(context: Context, mode: WearConnectionMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_MODE, mode.name)
            .apply()
        connectionMode = mode
    }

    fun saveBaseUrl(context: Context, rawUrl: String): String {
        val normalized = normalizeBaseUrl(rawUrl)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_BASE_URL, normalized)
            .apply()
        baseUrl = normalized
        return normalized
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        var value = rawUrl.trim().trimEnd('/')
        require(value.isNotBlank()) { "Ingresa la direccion del servidor." }

        // La API solo acepta TLS: sin esquema o con http:// se usa https:// en el puerto de la API.
        // Un https:// escrito a mano sin puerto se respeta (proxy/túnel público en el 443).
        val explicitHttps = value.startsWith("https://", ignoreCase = true)
        value = when {
            explicitHttps -> value
            value.startsWith("http://", ignoreCase = true) -> "https://" + value.substring("http://".length)
            else -> "https://$value"
        }

        val uri = Uri.parse(value)
        require(uri.scheme?.lowercase() == "https" && !uri.host.isNullOrBlank()) {
            "Direccion invalida."
        }

        val path = uri.encodedPath.orEmpty()
        if (uri.port == -1 && !explicitHttps && (path.isBlank() || path == "/")) {
            value = "$value:$DEFAULT_API_PORT"
        }

        return value.trimEnd('/')
    }

    fun absoluteUrl(pathOrUrl: String): String {
        if (pathOrUrl.startsWith("http://", true) || pathOrUrl.startsWith("https://", true)) {
            return pathOrUrl
        }
        return "${baseUrl.trimEnd('/')}/${pathOrUrl.trimStart('/')}"
    }
}
