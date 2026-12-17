package com.operaciones.operaciones_android.webview

import com.operaciones.operaciones_android.config.TlsConfig
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceResponse
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

/**
 * Mosaicos del mapa guardados en el teléfono para usarlos sin conexión al servidor.
 *
 * Se guardan como archivos en filesDir/mapas_offline/<capa>/<z>/<x>/<y>.(jpg|png).
 * El WebView del mapa los sirve primero desde aquí (ver [intercept]); si no están,
 * la petición sigue al servidor como siempre.
 */
object OfflineTileStore {
    private val TILE_PATH = Regex("""/tiles/([a-z0-9_-]+)/(\d{1,2})/(\d{1,8})/(\d{1,8})\.(png|jpg)$""")

    data class TileKey(val layer: String, val z: Int, val x: Int, val y: Int)

    fun root(context: Context): File = File(context.filesDir, "mapas_offline")

    private fun tileDir(context: Context, key: TileKey): File =
        File(root(context), "${key.layer}/${key.z}/${key.x}")

    private fun findTile(context: Context, key: TileKey): File? {
        val dir = tileDir(context, key)
        return listOf("jpg", "png")
            .map { File(dir, "${key.y}.$it") }
            .firstOrNull { it.isFile && it.length() > 0 }
    }

    fun hasTile(context: Context, key: TileKey): Boolean = findTile(context, key) != null

    fun parse(url: String): TileKey? {
        val path = runCatching { Uri.parse(url).path }.getOrNull() ?: return null
        val m = TILE_PATH.find(path) ?: return null
        val (layer, z, x, y) = m.destructured
        return TileKey(layer, z.toInt(), x.toInt(), y.toInt())
    }

    /** Respuesta local para una petición de mosaico, o null para dejarla ir al servidor. */
    fun intercept(context: Context, url: String): WebResourceResponse? {
        val key = parse(url) ?: return null
        val file = findTile(context, key) ?: return null
        val mime = if (file.extension == "png") "image/png" else "image/jpeg"
        return WebResourceResponse(
            mime, null, 200, "OK",
            mapOf("Access-Control-Allow-Origin" to "*", "Cache-Control" to "no-store"),
            FileInputStream(file)
        )
    }

    fun save(context: Context, key: TileKey, bytes: ByteArray, contentType: String?) {
        val ext = if (contentType?.contains("png", ignoreCase = true) == true) "png" else "jpg"
        val dir = tileDir(context, key).apply { mkdirs() }
        val tmp = File(dir, "${key.y}.$ext.tmp")
        tmp.writeBytes(bytes)
        tmp.renameTo(File(dir, "${key.y}.$ext"))
    }

    fun usedBytes(context: Context): Long =
        root(context).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun clear(context: Context) {
        root(context).deleteRecursively()
    }
}

/**
 * Descarga la zona indicada en todos los niveles de zoom instalados en el servidor,
 * para cada capa (satélite, referencias, calles), y la guarda en [OfflineTileStore].
 */
class OfflineAreaDownloader(
    private val context: Context,
    private val apiBase: () -> String
) {
    interface Listener {
        fun onProgress(completed: Int, total: Int)
        fun onFinished(saved: Int, failed: Int, maxZoom: Int, cancelled: Boolean)
        fun onError(message: String)
    }

    private val http = TlsConfig.client.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val main = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(false)
    private val cancelled = AtomicBoolean(false)

    val isRunning: Boolean get() = running.get()

    fun cancel() = cancelled.set(true)

    /** Límites en grados: oeste, sur, este, norte. */
    fun download(west: Double, south: Double, east: Double, north: Double, listener: Listener) {
        if (!running.compareAndSet(false, true)) {
            listener.onError("Ya hay una descarga en curso")
            return
        }
        cancelled.set(false)
        Thread {
            try {
                run(west, south, east, north, listener)
            } catch (e: Exception) {
                main.post { listener.onError("No se pudo descargar el área: ${e.message ?: "error de red"}") }
            } finally {
                running.set(false)
            }
        }.start()
    }

    private fun run(west: Double, south: Double, east: Double, north: Double, listener: Listener) {
        val base = apiBase().trimEnd('/')
        val layers = fetchLayers(base)
        if (layers.isEmpty()) {
            main.post { listener.onError("El servidor no tiene mapas instalados") }
            return
        }

        // Se baja el zoom máximo hasta que el área quepa en el límite de mosaicos.
        val serverMax = layers.values.maxOf { it.second }
        var maxZoom = serverMax
        var tiles = buildTiles(layers, maxZoom, west, south, east, north)
        while (tiles.size > MAX_TILES && maxZoom > MIN_USEFUL_ZOOM) {
            maxZoom--
            tiles = buildTiles(layers, maxZoom, west, south, east, north)
        }
        if (tiles.size > MAX_TILES) {
            main.post { listener.onError("El área es muy grande; acércate más al mapa para descargarla") }
            return
        }

        val pending = tiles.filterNot { OfflineTileStore.hasTile(context, it) }
        val total = tiles.size
        val completed = AtomicInteger(total - pending.size)
        val saved = AtomicInteger(0)
        val failed = AtomicInteger(0)
        val lastPost = AtomicLong(0)
        main.post { listener.onProgress(completed.get(), total) }

        val pool = Executors.newFixedThreadPool(WORKERS)
        pending.forEach { key ->
            pool.execute {
                if (cancelled.get()) return@execute
                val ok = downloadTile(base, key)
                if (ok) saved.incrementAndGet() else failed.incrementAndGet()
                val done = completed.incrementAndGet()
                val now = System.currentTimeMillis()
                if (now - lastPost.get() > 250 || done == total) {
                    lastPost.set(now)
                    main.post { listener.onProgress(done, total) }
                }
            }
        }
        pool.shutdown()
        pool.awaitTermination(2, TimeUnit.HOURS)

        val wasCancelled = cancelled.get()
        main.post { listener.onFinished(saved.get(), failed.get(), maxZoom, wasCancelled) }
    }

    /** capa -> (zoom mínimo, zoom máximo) según /tiles/info. */
    private fun fetchLayers(base: String): Map<String, Pair<Int, Int>> {
        val request = Request.Builder().url("$base/tiles/info").build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("servidor respondió ${response.code}")
            val layers = JSONObject(response.body?.string().orEmpty()).optJSONObject("layers")
                ?: return emptyMap()
            return layers.keys().asSequence().associateWith { name ->
                val info = layers.getJSONObject(name)
                info.optInt("minZoom", 0) to info.optInt("maxZoom", 17)
            }
        }
    }

    private fun buildTiles(
        layers: Map<String, Pair<Int, Int>>,
        maxZoom: Int,
        west: Double, south: Double, east: Double, north: Double
    ): List<OfflineTileStore.TileKey> {
        val result = ArrayList<OfflineTileStore.TileKey>()
        layers.forEach { (layer, range) ->
            val top = minOf(maxZoom, range.second)
            for (z in range.first.coerceAtLeast(0)..top) {
                val n = 1 shl z
                val minX = lonToX(west, n); val maxX = lonToX(east, n)
                val minY = latToY(north, n); val maxY = latToY(south, n)
                if ((maxX - minX + 1L) * (maxY - minY + 1L) > MAX_TILES) {
                    // Evita construir listas enormes: el llamador reducirá el zoom.
                    repeat(MAX_TILES + 1) { result.add(OfflineTileStore.TileKey(layer, z, 0, 0)) }
                    return result
                }
                for (x in minX..maxX) for (y in minY..maxY) {
                    result.add(OfflineTileStore.TileKey(layer, z, x, y))
                }
            }
        }
        return result
    }

    private fun downloadTile(base: String, key: OfflineTileStore.TileKey): Boolean {
        repeat(2) {
            if (cancelled.get()) return false
            try {
                val url = "$base/tiles/${key.layer}/${key.z}/${key.x}/${key.y}.png"
                http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    // 404 = fuera de cobertura del paquete; no tiene caso reintentar.
                    if (response.code == 404) return false
                    if (response.isSuccessful) {
                        val bytes = response.body?.bytes() ?: return false
                        if (bytes.isEmpty()) return false
                        OfflineTileStore.save(context, key, bytes, response.header("Content-Type"))
                        return true
                    }
                }
            } catch (_: Exception) {
            }
        }
        return false
    }

    private fun lonToX(lon: Double, n: Int): Int =
        floor((lon + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)

    private fun latToY(lat: Double, n: Int): Int {
        val rad = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
        return floor((1.0 - asinh(tan(rad)) / PI) / 2.0 * n).toInt().coerceIn(0, n - 1)
    }

    private companion object {
        const val MAX_TILES = 12000
        const val MIN_USEFUL_ZOOM = 13
        const val WORKERS = 6
    }
}
