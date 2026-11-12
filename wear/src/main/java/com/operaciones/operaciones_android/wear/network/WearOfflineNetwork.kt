package com.operaciones.operaciones_android.wear.network

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.Wearable
import com.operaciones.operaciones_android.wear.config.WearApiConfig
import okhttp3.Headers
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Red del reloj para trabajar sin internet (enlace Ku). Todas las peticiones a la API pasan por aquí:
 * 1. Intenta llegar directo a la API, si el reloj tiene una red que la alcance.
 * 2. Si no, la pide a través del teléfono por Bluetooth, que no necesita internet.
 * 3. Si tampoco hay teléfono, las consultas responden con lo último guardado en disco.
 */
object WearOfflineNetwork {
    private const val TAG = "WearOfflineNetwork"

    lateinit var client: OkHttpClient
        private set
    private lateinit var cache: OfflineCache
    private lateinit var relay: PhoneRelay
    private val prefetchedCenters = mutableSetOf<String>()

    fun init(context: Context) {
        if (::client.isInitialized) return
        val appContext = context.applicationContext
        cache = OfflineCache(appContext)
        relay = PhoneRelay(appContext)
        client = OkHttpClient.Builder()
            .addInterceptor(OfflineInterceptor(cache, relay))
            .build()
    }

    /** Borra lo guardado de la operación al cerrar sesión; las teselas no son de un usuario y se conservan. */
    fun clearSessionData() {
        if (::cache.isInitialized) cache.clearData()
    }

    /** Devuelve los bytes de la tesela (disco, API directa o teléfono), o null si no está disponible. */
    fun fetchTile(layer: String, zoom: Int, x: Int, y: Int): ByteArray? {
        val request = Request.Builder()
            .url(WearApiConfig.absoluteUrl("tiles/$layer/$zoom/$x/$y.png"))
            .header("User-Agent", "SEDAM-Wear/1.0")
            .build()
        return client.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.bytes() else null
        }
    }

    /** Descarga en segundo plano las teselas alrededor de la zona para verlas después sin conexión. */
    fun prefetchTiles(lat: Double, lon: Double) {
        val centerKey = "%.3f,%.3f".format(java.util.Locale.US, lat, lon)
        synchronized(prefetchedCenters) { if (!prefetchedCenters.add(centerKey)) return }
        Thread {
            var consecutiveFailures = 0
            PREFETCH_RADIUS_BY_ZOOM.forEach { (zoom, radius) ->
                val scale = 1 shl zoom
                val centerX = ((lon + 180.0) / 360.0 * scale).toInt()
                val latRad = Math.toRadians(lat)
                val centerY = ((1.0 - kotlin.math.ln(kotlin.math.tan(latRad) + 1.0 / kotlin.math.cos(latRad)) / Math.PI) / 2.0 * scale).toInt()
                for (x in centerX - radius..centerX + radius) for (y in centerY - radius..centerY + radius) {
                    for (layer in listOf("satellite", "reference")) {
                        if (consecutiveFailures >= PREFETCH_MAX_FAILURES) {
                            // Sin conexión: se libera la zona para reintentar la próxima vez que se abra el mapa.
                            synchronized(prefetchedCenters) { prefetchedCenters.remove(centerKey) }
                            Log.i(TAG, "Descarga de mapa detenida: sin conexión")
                            return@Thread
                        }
                        consecutiveFailures = try {
                            fetchTile(layer, zoom, x, y)
                            0
                        } catch (_: IOException) {
                            consecutiveFailures + 1
                        }
                    }
                }
            }
            Log.i(TAG, "Mapa de la zona $centerKey disponible sin conexión")
        }.apply {
            priority = Thread.MIN_PRIORITY
            start()
        }
    }

    // Niveles que usa el mapa del reloj; cubren unos 2 km alrededor de la zona, menos en el nivel 17.
    private val PREFETCH_RADIUS_BY_ZOOM = listOf(14 to 1, 15 to 2, 16 to 4, 17 to 4)
    private const val PREFETCH_MAX_FAILURES = 3
}

private class OfflineInterceptor(
    private val cache: OfflineCache,
    private val relay: PhoneRelay
) : Interceptor {
    // Tras lograrlo por el teléfono se le da prioridad un rato, para no esperar cada vez a que falle la vía directa.
    @Volatile
    private var preferRelayUntil = 0L

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.url.toString().startsWith(WearApiConfig.baseUrl)) return chain.proceed(request)

        val path = request.url.encodedPath + (request.url.encodedQuery?.let { "?$it" }.orEmpty())
        val isQuery = request.method == "GET"
        val isTile = isQuery && path.startsWith("/tiles/")
        if (isTile) cache.readFreshTile(path)?.let { return cachedResponse(request, it, TILE_TYPE) }

        val response = try {
            fetchOnline(chain, request, path)
        } catch (e: IOException) {
            if (isQuery && !chain.call().isCanceled()) {
                val stored = if (isTile) cache.readTile(path) else cache.readData(path)
                if (stored != null) return cachedResponse(request, stored, if (isTile) TILE_TYPE else DATA_TYPE)
            }
            throw e
        }
        if (!isQuery || !response.isSuccessful) return response

        val contentType = response.header("Content-Type").orEmpty()
        return when {
            isTile && contentType.startsWith("image/") -> saveAndRebuild(response) { cache.writeTile(path, it) }
            contentType.contains("json") -> saveAndRebuild(response) { cache.writeData(path, it) }
            else -> response
        }
    }

    private fun fetchOnline(chain: Interceptor.Chain, request: Request, path: String): Response {
        val isQuery = request.method == "GET"
        if (System.currentTimeMillis() < preferRelayUntil) {
            try {
                return relay.execute(request, path)
            } catch (e: IOException) {
                if (e is RelayUnavailableException) preferRelayUntil = 0L
                // Un envío que pudo llegar a la API no se repite, para no duplicar mensajes.
                if (!isQuery && e !is RelayUnavailableException) throw e
            }
            return chain.withConnectTimeout(DIRECT_CONNECT_TIMEOUT_S, TimeUnit.SECONDS).proceed(request)
        }

        try {
            return chain.withConnectTimeout(DIRECT_CONNECT_TIMEOUT_S, TimeUnit.SECONDS).proceed(request)
        } catch (direct: IOException) {
            if (chain.call().isCanceled() || (!isQuery && !neverReachedServer(direct))) throw direct
            try {
                val response = relay.execute(request, path)
                preferRelayUntil = System.currentTimeMillis() + PREFER_RELAY_MS
                return response
            } catch (viaPhone: IOException) {
                viaPhone.addSuppressed(direct)
                throw viaPhone
            }
        }
    }

    private fun neverReachedServer(e: IOException): Boolean =
        e is ConnectException || e is NoRouteToHostException || e is UnknownHostException ||
            (e is SocketTimeoutException && e.message.orEmpty().contains("failed to connect"))

    private fun saveAndRebuild(response: Response, save: (ByteArray) -> Unit): Response {
        val body = response.body ?: return response
        val mediaType = body.contentType()
        val bytes = body.bytes()
        runCatching { save(bytes) }.onFailure { Log.w(TAG, "No se pudo guardar sin conexión", it) }
        return response.newBuilder().body(bytes.toResponseBody(mediaType)).build()
    }

    private fun cachedResponse(request: Request, bytes: ByteArray, contentType: String): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(bytes.toResponseBody(contentType.toMediaTypeOrNull()))
            .build()

    private companion object {
        const val TAG = "WearOfflineNetwork"
        const val TILE_TYPE = "image/png"
        const val DATA_TYPE = "application/json"
        const val DIRECT_CONNECT_TIMEOUT_S = 3
        const val PREFER_RELAY_MS = 30_000L
    }
}

/** El teléfono no está al alcance; la petición nunca salió del reloj. */
private class RelayUnavailableException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Relevo de peticiones HTTP a través del teléfono (ver PhoneWearListenerService en :app). */
private class PhoneRelay(private val context: Context) {
    private class Pending {
        val latch = CountDownLatch(1)
        val assembler = RelayAssembler()
        @Volatile
        var result: RelayAssembler.Message? = null
    }

    private val pending = ConcurrentHashMap<String, Pending>()
    private val listening = AtomicBoolean(false)

    fun execute(request: Request, path: String): Response {
        startListening()
        val nodes = try {
            Tasks.await(Wearable.getNodeClient(context).connectedNodes, NODE_TIMEOUT_S, TimeUnit.SECONDS)
        } catch (e: Exception) {
            throw RelayUnavailableException("No se pudo localizar el teléfono", e)
        }
        val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
            ?: throw RelayUnavailableException("Teléfono no conectado")

        val requestBody = Buffer().also { request.body?.writeTo(it) }.readByteArray()
        if (requestBody.size > RelayAssembler.MAX_BYTES) throw RelayUnavailableException("Archivo demasiado grande para el Bluetooth")

        val id = UUID.randomUUID().toString()
        val meta = JSONObject().apply {
            put("method", request.method)
            put("path", path)
            put("headers", headersToJson(request))
        }
        val waiting = Pending().also { pending[id] = it }
        try {
            RelayAssembler.frames(id, meta, requestBody).forEach { frame ->
                try {
                    Tasks.await(
                        Wearable.getMessageClient(context).sendMessage(node.id, RelayAssembler.PATH_REQUEST, frame),
                        SEND_TIMEOUT_S,
                        TimeUnit.SECONDS
                    )
                } catch (e: Exception) {
                    throw RelayUnavailableException("No se pudo enviar al teléfono", e)
                }
            }
            if (!waiting.latch.await(RESPONSE_TIMEOUT_S, TimeUnit.SECONDS)) {
                throw SocketTimeoutException("El teléfono no respondió")
            }
        } finally {
            pending.remove(id)
        }

        val message = waiting.result ?: throw IOException("Respuesta incompleta del teléfono")
        val error = message.meta.optString("error")
        if (error.isNotBlank()) throw IOException(error)
        val contentType = message.meta.optString("content_type")
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(message.meta.optInt("code", 502))
            .message("Relevo por teléfono")
            .headers(Headers.headersOf("Content-Type", contentType.ifBlank { "application/octet-stream" }))
            .body(message.body.toResponseBody(contentType.toMediaTypeOrNull()))
            .build()
    }

    private fun startListening() {
        if (!listening.compareAndSet(false, true)) return
        Wearable.getMessageClient(context).addListener { event ->
            if (event.path != RelayAssembler.PATH_RESPONSE) return@addListener
            val id = RelayAssembler.idOf(event.data) ?: return@addListener
            val waiting = pending[id] ?: return@addListener
            waiting.assembler.accept(event.data)?.let { message ->
                waiting.result = message
                waiting.latch.countDown()
            }
        }
    }

    private fun headersToJson(request: Request) = JSONObject().apply {
        request.body?.contentType()?.let { put("Content-Type", it.toString()) }
        request.headers.names().forEach { name -> put(name, request.header(name)) }
    }

    private companion object {
        const val NODE_TIMEOUT_S = 3L
        const val SEND_TIMEOUT_S = 10L
        const val RESPONSE_TIMEOUT_S = 25L
    }
}

/** Parte un mensaje en fragmentos porque MessageClient admite como máximo 100 KB por envío. Igual en :app. */
internal class RelayAssembler {
    class Message(val meta: JSONObject, val body: ByteArray)

    private val chunks = mutableMapOf<Int, ByteArray>()

    fun accept(frame: ByteArray): Message? {
        val input = DataInputStream(ByteArrayInputStream(frame))
        input.readUTF()
        val index = input.readInt()
        val total = input.readInt()
        chunks[index] = input.readBytes()
        if (chunks.size < total) return null

        val payload = ByteArrayOutputStream().apply {
            (0 until total).forEach { write(chunks[it] ?: return null) }
        }.toByteArray()
        val body = DataInputStream(ByteArrayInputStream(payload))
        return Message(JSONObject(body.readUTF()), body.readBytes())
    }

    companion object {
        const val PATH_REQUEST = "/sedam/relay/request"
        const val PATH_RESPONSE = "/sedam/relay/response"
        const val MAX_BYTES = 8 * 1024 * 1024
        private const val CHUNK_BYTES = 60_000

        fun idOf(frame: ByteArray): String? =
            runCatching { DataInputStream(ByteArrayInputStream(frame)).readUTF() }.getOrNull()

        fun frames(id: String, meta: JSONObject, body: ByteArray): List<ByteArray> {
            val payload = ByteArrayOutputStream().also { out ->
                DataOutputStream(out).apply {
                    writeUTF(meta.toString())
                    write(body)
                }
            }.toByteArray()
            val total = (payload.size + CHUNK_BYTES - 1) / CHUNK_BYTES
            return (0 until total).map { index ->
                val start = index * CHUNK_BYTES
                val end = minOf(start + CHUNK_BYTES, payload.size)
                ByteArrayOutputStream().also { out ->
                    DataOutputStream(out).apply {
                        writeUTF(id)
                        writeInt(index)
                        writeInt(total)
                        write(payload, start, end - start)
                    }
                }.toByteArray()
            }
        }
    }
}

/** Datos en el almacenamiento privado de la app, para que el sistema no los borre como a una caché. */
private class OfflineCache(context: Context) {
    private val root = File(context.filesDir, "sin_conexion")
    private val tilesDir = File(root, "teselas").apply { mkdirs() }
    private val dataDir = File(root, "datos").apply { mkdirs() }
    private var writesSinceTrim = 0

    fun readFreshTile(path: String): ByteArray? {
        val file = fileFor(tilesDir, path)
        // La API puede haber entregado una tesela ampliada sin internet; a la semana se pide de nuevo.
        if (System.currentTimeMillis() - file.lastModified() > TILE_FRESH_MS) return null
        return readFile(file)
    }

    fun readTile(path: String): ByteArray? = readFile(fileFor(tilesDir, path))
    fun readData(path: String): ByteArray? = readFile(fileFor(dataDir, path))
    fun writeData(path: String, bytes: ByteArray) = writeFile(fileFor(dataDir, path), bytes)

    @Synchronized
    fun writeTile(path: String, bytes: ByteArray) {
        writeFile(fileFor(tilesDir, path), bytes)
        if (++writesSinceTrim >= TRIM_EVERY_WRITES) {
            writesSinceTrim = 0
            trimTiles()
        }
    }

    fun clearData() {
        dataDir.listFiles()?.forEach { it.delete() }
    }

    private fun trimTiles() {
        val files = tilesDir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var size = files.sumOf { it.length() }
        for (file in files) {
            if (size <= MAX_TILES_BYTES) return
            size -= file.length()
            file.delete()
        }
    }

    private fun readFile(file: File): ByteArray? =
        runCatching { file.takeIf { it.isFile }?.readBytes() }.getOrNull()

    private fun writeFile(file: File, bytes: ByteArray) {
        val temp = File(file.parentFile, "${file.name}.${Thread.currentThread().id}.tmp")
        temp.writeBytes(bytes)
        if (!temp.renameTo(file)) temp.delete()
    }

    private fun fileFor(dir: File, path: String): File {
        val hash = MessageDigest.getInstance("SHA-1").digest(path.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, hash)
    }

    private companion object {
        const val TILE_FRESH_MS = 7L * 24 * 60 * 60 * 1000
        const val MAX_TILES_BYTES = 300L * 1024 * 1024
        const val TRIM_EVERY_WRITES = 100
    }
}
