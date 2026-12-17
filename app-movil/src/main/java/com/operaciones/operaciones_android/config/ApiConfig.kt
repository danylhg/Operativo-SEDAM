package com.operaciones.operaciones_android.config

import android.content.Context
import android.net.Uri
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object ApiConfig {
    private const val PREFS = "sedam_api_config"
    private const val KEY_BASE_URL = "base_url"
    private const val KEY_RTMP_PUBLISH_BASE_URL = "rtmp_publish_base_url"
    private const val KEY_HLS_PLAYBACK_BASE_URL = "hls_playback_base_url"
    private const val DEFAULT_API_PORT = 3001
    // El HLS lo sirve la propia API (puerto TLS 3001); antes salía en texto plano por el 3000.
    private const val DEFAULT_HLS_PORT = DEFAULT_API_PORT
    private const val DEFAULT_FFMPEG_HLS_PATH = "/Operaciones/runtime/ffmpeg-streams"

    // Dirección de la API Docker que está ejecutándose en el equipo de desarrollo.
    // Las instalaciones anteriores guardaban una de las dos IP antiguas; se migran
    // automáticamente para que no dependan del botón de configuración al iniciar.
    private const val LEGACY_DEFAULT_BASE_URL = "http://192.168.100.12:3001"
    private const val PREVIOUS_DEFAULT_BASE_URL = "http://192.168.202.112:3001"
    const val DEFAULT_BASE_URL = "https://10.10.45.7:3001"
    // HLS por el puerto 3000 en texto plano (valor anterior por defecto): se migra al de la API.
    private val LEGACY_HLS_DEFAULT = Regex("^http://[^/]+:3000/Operaciones/runtime/ffmpeg-streams/?$", RegexOption.IGNORE_CASE)

    var BASE_URL: String = DEFAULT_BASE_URL
        private set
    var RTMP_PUBLISH_BASE_URL: String = defaultRtmpPublishBaseUrl(DEFAULT_BASE_URL)
        private set
    var HLS_PLAYBACK_BASE_URL: String = defaultHlsPlaybackBaseUrl(DEFAULT_BASE_URL)
        private set

    data class ServerUrls(
        val apiBaseUrl: String,
        val rtmpPublishBaseUrl: String,
        val hlsPlaybackBaseUrl: String
    )

    fun load(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedUrl = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL)
            ?: DEFAULT_BASE_URL
        val normalizedSavedUrl = savedUrl.trim().trimEnd('/')
        val isLegacyDefault = normalizedSavedUrl == LEGACY_DEFAULT_BASE_URL ||
            normalizedSavedUrl == PREVIOUS_DEFAULT_BASE_URL

        val rawToNormalize = if (isLegacyDefault) DEFAULT_BASE_URL else savedUrl
        BASE_URL = normalizeBaseUrl(rawToNormalize)
        RTMP_PUBLISH_BASE_URL = normalizeRtmpPublishBaseUrl(
            if (isLegacyDefault) "" else prefs.getString(KEY_RTMP_PUBLISH_BASE_URL, null).orEmpty(),
            BASE_URL
        )
        val savedHls = prefs.getString(KEY_HLS_PLAYBACK_BASE_URL, null).orEmpty()
        HLS_PLAYBACK_BASE_URL = normalizeHlsPlaybackBaseUrl(
            if (isLegacyDefault || LEGACY_HLS_DEFAULT.matches(savedHls.trim())) "" else savedHls,
            BASE_URL
        )
        if (isLegacyDefault ||
            BASE_URL != savedUrl.trim().trimEnd('/') ||
            HLS_PLAYBACK_BASE_URL != savedHls.trim().trimEnd('/')
        ) {
            prefs.edit()
                .putString(KEY_BASE_URL, BASE_URL)
                .putString(KEY_RTMP_PUBLISH_BASE_URL, RTMP_PUBLISH_BASE_URL)
                .putString(KEY_HLS_PLAYBACK_BASE_URL, HLS_PLAYBACK_BASE_URL)
                .apply()
        }
        return BASE_URL
    }

    fun saveBaseUrl(context: Context, rawUrl: String): String {
        return saveServerUrls(context, rawUrl, "", "").apiBaseUrl
    }

    fun saveServerUrls(
        context: Context,
        rawApiUrl: String,
        rawRtmpPublishBaseUrl: String,
        rawHlsPlaybackBaseUrl: String
    ): ServerUrls {
        val normalizedApiUrl = normalizeBaseUrl(rawApiUrl)
        val normalizedRtmpUrl = normalizeRtmpPublishBaseUrl(rawRtmpPublishBaseUrl, normalizedApiUrl)
        val normalizedHlsUrl = normalizeHlsPlaybackBaseUrl(rawHlsPlaybackBaseUrl, normalizedApiUrl)

        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_BASE_URL, normalizedApiUrl)
            .putString(KEY_RTMP_PUBLISH_BASE_URL, normalizedRtmpUrl)
            .putString(KEY_HLS_PLAYBACK_BASE_URL, normalizedHlsUrl)
            .apply()

        BASE_URL = normalizedApiUrl
        RTMP_PUBLISH_BASE_URL = normalizedRtmpUrl
        HLS_PLAYBACK_BASE_URL = normalizedHlsUrl

        return ServerUrls(normalizedApiUrl, normalizedRtmpUrl, normalizedHlsUrl)
    }

    /** Guarda la API encontrada; RTMP/HLS personalizados se conservan, los automáticos siguen a la nueva IP. */
    fun adoptFoundServer(context: Context, apiUrl: String) {
        val oldBase = BASE_URL
        val rtmp = RTMP_PUBLISH_BASE_URL.takeUnless { it == defaultRtmpPublishBaseUrl(oldBase) }.orEmpty()
        val hls = HLS_PLAYBACK_BASE_URL.takeUnless { it == defaultHlsPlaybackBaseUrl(oldBase) }.orEmpty()
        saveServerUrls(context, apiUrl, rtmp, hls)
    }

    fun normalizeBaseUrl(rawUrl: String): String {
        var value = rawUrl.trim().trimEnd('/')
        require(value.isNotBlank()) { "Ingresa la direccion del servidor." }

        // Corrige el error de captura más común en direcciones IPv4 (por ejemplo 192.168..1.20).
        value = value.replace(Regex("(?<=\\d)\\.{2,}(?=\\d)"), ".")

        // Reemplaza automáticamente el puerto web de Live Server (5500/5501) por el puerto de la API (3001)
        value = value.replace(Regex(":550[01]\\b"), ":$DEFAULT_API_PORT")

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
            "Direccion invalida. Usa una IP o URL valida."
        }

        val path = uri.encodedPath.orEmpty()
        if (uri.port == -1 && !explicitHttps && (path.isBlank() || path == "/")) {
            value = "$value:$DEFAULT_API_PORT"
        }

        require(value.toHttpUrlOrNull() != null) {
            "Direccion invalida. Usa una IP o URL valida."
        }

        return value.trimEnd('/')
    }

    fun defaultRtmpPublishBaseUrl(apiBaseUrl: String = BASE_URL): String {
        val uri = Uri.parse(normalizeBaseUrl(apiBaseUrl))
        val host = uri.host ?: Uri.parse(DEFAULT_BASE_URL).host.orEmpty()
        return "rtmp://$host/live"
    }

    fun defaultHlsPlaybackBaseUrl(apiBaseUrl: String = BASE_URL): String {
        // La API sirve /Operaciones/runtime/ffmpeg-streams por el mismo puerto TLS.
        return "${normalizeBaseUrl(apiBaseUrl)}$DEFAULT_FFMPEG_HLS_PATH"
    }

    fun normalizeRtmpPublishBaseUrl(rawUrl: String, apiBaseUrl: String = BASE_URL): String {
        var value = rawUrl.trim().trimEnd('/')
        if (value.isBlank()) return defaultRtmpPublishBaseUrl(apiBaseUrl)

        if (!value.startsWith("rtmp://", ignoreCase = true) &&
            !value.startsWith("rtmps://", ignoreCase = true)
        ) {
            value = "rtmp://$value"
        }

        val uri = Uri.parse(value)
        val scheme = uri.scheme?.lowercase()
        require((scheme == "rtmp" || scheme == "rtmps") && !uri.host.isNullOrBlank()) {
            "Direccion RTMP invalida. Usa rtmp://IP/live."
        }

        val path = uri.encodedPath.orEmpty()
        if (path.isBlank() || path == "/") value = "$value/live"

        return value.trimEnd('/')
    }

    fun normalizeHlsPlaybackBaseUrl(rawUrl: String, apiBaseUrl: String = BASE_URL): String {
        var value = rawUrl.trim().trimEnd('/')
        if (value.isBlank()) return defaultHlsPlaybackBaseUrl(apiBaseUrl)

        // Solo HLS cifrado (https://).
        value = when {
            value.startsWith("https://", ignoreCase = true) -> value
            value.startsWith("http://", ignoreCase = true) -> "https://" + value.substring("http://".length)
            else -> "https://$value"
        }

        val uri = Uri.parse(value)
        require(uri.scheme?.lowercase() == "https" && !uri.host.isNullOrBlank()) {
            "Direccion HLS invalida. Usa https://IP:$DEFAULT_HLS_PORT$DEFAULT_FFMPEG_HLS_PATH."
        }

        val path = uri.encodedPath.orEmpty()
        if (uri.port == -1 && (path.isBlank() || path == "/")) {
            value = "$value:$DEFAULT_HLS_PORT$DEFAULT_FFMPEG_HLS_PATH"
        } else if (path.isBlank() || path == "/") {
            value = "$value$DEFAULT_FFMPEG_HLS_PATH"
        }

        return value.trimEnd('/')
    }
}
