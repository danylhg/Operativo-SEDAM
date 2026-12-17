package com.operaciones.operaciones_android.wear

import com.operaciones.operaciones_android.config.TlsConfig
import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.operaciones.operaciones_android.config.ApiConfig
import com.operaciones.operaciones_android.network.ApiRediscovery
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * El reloj pide datos a la API a través del teléfono por Bluetooth cuando no tiene red propia
 * (enlace Ku sin internet). Solo se reenvía a la API configurada en el teléfono, nunca a otra dirección.
 * El formato de los fragmentos es el mismo de RelayAssembler en el módulo :wear.
 */
object WearRelay {
    const val PATH_REQUEST = "/sedam/relay/request"
    private const val PATH_RESPONSE = "/sedam/relay/response"
    private const val TAG = "WearRelay"
    private const val CHUNK_BYTES = 60_000
    private const val MAX_BYTES = 8 * 1024 * 1024
    private const val STALE_MS = 60_000L
    private val ALLOWED_METHODS = setOf("GET", "POST", "PUT", "PATCH", "DELETE")
    private val FORWARDED_HEADERS = setOf(
        "authorization", "content-type", "x-file-name", "x-attachment-kind", "x-duration-ms"
    )

    private class Partial(val total: Int) {
        val chunks = ConcurrentHashMap<Int, ByteArray>()
        val startedAt = System.currentTimeMillis()
    }

    private val partials = ConcurrentHashMap<String, Partial>()
    private val http by lazy { TlsConfig.client }

    fun onRequestFrame(context: Context, event: MessageEvent) {
        val appContext = context.applicationContext
        try {
            val input = DataInputStream(ByteArrayInputStream(event.data))
            val id = input.readUTF()
            val index = input.readInt()
            val total = input.readInt()
            val now = System.currentTimeMillis()
            partials.entries.removeAll { now - it.value.startedAt > STALE_MS }
            val partial = partials.getOrPut(id) { Partial(total) }
            partial.chunks[index] = input.readBytes()
            if (partial.chunks.size < partial.total) return
            partials.remove(id)

            val payload = ByteArrayOutputStream().apply {
                (0 until partial.total).forEach { write(partial.chunks.getValue(it)) }
            }.toByteArray()
            val body = DataInputStream(ByteArrayInputStream(payload))
            val meta = JSONObject(body.readUTF())
            forward(appContext, event.sourceNodeId, id, meta, body.readBytes())
        } catch (e: Exception) {
            Log.e(TAG, "Petición inválida del reloj", e)
        }
    }

    private fun forward(
        context: Context,
        nodeId: String,
        id: String,
        meta: JSONObject,
        body: ByteArray,
        retried: Boolean = false
    ) {
        val method = meta.optString("method").uppercase()
        val path = meta.optString("path")
        if (method !in ALLOWED_METHODS || !path.startsWith("/") || path.startsWith("//")) {
            reply(context, nodeId, id, JSONObject().put("error", "Petición no permitida"), ByteArray(0))
            return
        }

        ApiConfig.load(context)
        val headers = meta.optJSONObject("headers") ?: JSONObject()
        val contentType = headers.optString("Content-Type").toMediaTypeOrNull()
        val builder = Request.Builder().url("${ApiConfig.BASE_URL}$path")
        headers.keys().forEach { name ->
            if (name.lowercase() in FORWARDED_HEADERS) builder.header(name, headers.optString(name))
        }
        builder.method(method, if (method == "GET") null else body.toRequestBody(contentType))

        http.newCall(builder.build()).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                // La compu pudo cambiar de IP: se busca la API en la red y se reintenta una vez.
                if (!retried && ApiRediscovery.rediscover(context) != null) {
                    forward(context, nodeId, id, meta, body, retried = true)
                    return
                }
                reply(context, nodeId, id, JSONObject().put("error", "El teléfono no llega a la API"), ByteArray(0))
            }

            override fun onResponse(call: Call, response: Response) {
                val result = response.use { runCatching { it.body?.bytes() ?: ByteArray(0) } }
                val bytes = result.getOrNull()
                if (bytes == null || bytes.size > MAX_BYTES) {
                    reply(context, nodeId, id, JSONObject().put("error", "Respuesta no disponible para el reloj"), ByteArray(0))
                    return
                }
                val responseMeta = JSONObject().apply {
                    put("code", response.code)
                    put("content_type", response.header("Content-Type").orEmpty())
                }
                reply(context, nodeId, id, responseMeta, bytes)
            }
        })
    }

    private fun reply(context: Context, nodeId: String, id: String, meta: JSONObject, body: ByteArray) {
        val client = Wearable.getMessageClient(context)
        frames(id, meta, body).forEach { frame ->
            client.sendMessage(nodeId, PATH_RESPONSE, frame)
                .addOnFailureListener { Log.e(TAG, "No se pudo responder al reloj", it) }
        }
    }

    private fun frames(id: String, meta: JSONObject, body: ByteArray): List<ByteArray> {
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
