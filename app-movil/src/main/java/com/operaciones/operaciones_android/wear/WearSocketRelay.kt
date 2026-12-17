package com.operaciones.operaciones_android.wear

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.operaciones.operaciones_android.auth.AuthManager
import com.operaciones.operaciones_android.config.ApiConfig
import com.operaciones.operaciones_android.network.ApiRediscovery
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Socket en tiempo real del reloj a través del teléfono. El reloj no se conecta a la API por IP:
 * le pide al teléfono que abra un Socket.IO en su nombre (join_operacion con source SMARTWATCH),
 * y el teléfono le reenvía los eventos por Bluetooth y emite lo que el reloj le mande.
 * El formato de los mensajes es el mismo de PhoneSocketLink en el módulo :wear.
 */
object WearSocketRelay {
    const val PATH_OPEN = "/sedam/socket/open"
    const val PATH_EMIT = "/sedam/socket/emit"
    const val PATH_CLOSE = "/sedam/socket/close"
    private const val PATH_EVENT = "/sedam/socket/event"
    private const val PATH_STATE = "/sedam/socket/state"
    private const val TAG = "WearSocketRelay"

    // Si el reloj deja de confirmar que sigue vivo, se cierra su socket para no dejarlo conectado.
    private const val STALE_MS = 60_000L
    private const val SEND_TIMEOUT_S = 10L
    private const val MAX_MESSAGE_BYTES = 90_000

    /** Eventos del servidor que le interesan al reloj (los mismos que escuchaba con su socket propio). */
    private val FORWARDED_EVENTS = listOf(
        "chat_message", "ptt_alert_update",
        "voice_call_invite", "voice_call_accept", "voice_call_reject",
        "voice_call_end", "voice_call_offer", "voice_call_answer", "voice_call_ice",
        "tracking_personal", "tracking_vehiculo", "tracking_equipo", "tracking_dispositivo", "personal_desconectado",
        "ruta_navegacion_creada", "ruta_navegacion_eliminada", "ruta_operacion_creada", "ruta_operacion_eliminada",
        "poi_creado", "poi_actualizado", "poi_eliminado", "area_creada", "area_actualizada", "area_eliminada",
        "estructura_creada", "estructura_actualizada", "estructura_eliminada", "dibujo_creado", "dibujo_eliminado",
        "cuadricula_actualizada", "cuadricula_eliminada"
    )

    /** Solo se emiten al servidor los eventos que el reloj ya enviaba; cualquier otro se descarta. */
    private val ALLOWED_EMITS = setOf(
        "tracking_personal", "signos_vitales_personal", "shake_alert_trigger", "wear_alert_trigger",
        "voice_call_accept", "voice_call_reject", "voice_call_end",
        "voice_call_offer", "voice_call_answer", "voice_call_ice"
    )

    private class Link(
        val nodeId: String,
        val clientId: String,
        val baseUrl: String,
        val operationId: Int,
        val idPersonal: Int,
        val rol: String,
        val token: String,
        val socket: Socket
    ) {
        @Volatile
        var lastSeen = System.currentTimeMillis()

        fun matches(baseUrl: String, operationId: Int, idPersonal: Int, rol: String, token: String) =
            this.baseUrl == baseUrl && this.operationId == operationId &&
                this.idPersonal == idPersonal && this.rol == rol && this.token == token
    }

    private val links = ConcurrentHashMap<String, Link>()

    // Un solo hilo de envío para que los eventos lleguen al reloj en el orden en que salieron.
    private val sender = Executors.newSingleThreadExecutor()

    fun onMessage(context: Context, event: MessageEvent) {
        val appContext = context.applicationContext
        val payload = runCatching { JSONObject(String(event.data, Charsets.UTF_8)) }.getOrNull() ?: return
        val clientId = payload.optString("client")
        if (clientId.isBlank()) return
        val key = "${event.sourceNodeId}|$clientId"
        closeStale()

        when (event.path) {
            PATH_OPEN -> open(appContext, event.sourceNodeId, clientId, key, payload)
            PATH_EMIT -> emit(key, payload)
            PATH_CLOSE -> links.remove(key)?.let(::closeLink)
        }
    }

    private fun open(context: Context, nodeId: String, clientId: String, key: String, payload: JSONObject) {
        val operationId = payload.optInt("id_operacion", -1)
        val idPersonal = payload.optInt("id_personal", -1)
        val rol = payload.optString("rol")
        if (operationId <= 0 || idPersonal <= 0) return
        // La API exige la sesión: la del reloj (se renueva sola) o, si no la mandó, la del teléfono.
        val token = payload.optString("token").ifBlank { AuthManager.getToken(context) }

        ApiConfig.load(context)
        val baseUrl = ApiConfig.BASE_URL
        val existing = links[key]
        if (existing != null && existing.matches(baseUrl, operationId, idPersonal, rol, token)) {
            // Confirmación periódica del reloj: se responde con el estado actual.
            existing.lastSeen = System.currentTimeMillis()
            sendState(context, existing, if (existing.socket.connected()) "connected" else "connecting", "")
            return
        }
        existing?.let(::closeLink)

        val options = IO.Options().apply {
            reconnection = true
            reconnectionAttempts = Int.MAX_VALUE
            reconnectionDelay = 1_000L
            reconnectionDelayMax = 10_000L
            timeout = 20_000L
            auth = mapOf("token" to token)
        }
        val socket = try {
            IO.socket(baseUrl, options)
        } catch (e: Exception) {
            Log.e(TAG, "No se pudo crear el socket para el reloj", e)
            return
        }
        val link = Link(nodeId, clientId, baseUrl, operationId, idPersonal, rol, token, socket)
        links[key] = link

        socket.on(Socket.EVENT_CONNECT) {
            socket.emit("join_operacion", JSONObject().apply {
                put("id_operacion", operationId)
                put("id_personal", idPersonal)
                put("rol", rol)
                put("source", "SMARTWATCH")
            })
            sendState(context, link, "connected", "")
        }
        socket.on(Socket.EVENT_DISCONNECT) { args ->
            sendState(context, link, "disconnected", args.firstOrNull()?.toString().orEmpty())
        }
        socket.on(Socket.EVENT_CONNECT_ERROR) { args ->
            sendState(context, link, "error", args.firstOrNull()?.toString().orEmpty())
            // Si la API cambió de IP, la siguiente confirmación del reloj abre el socket en la nueva.
            ApiRediscovery.rediscoverAsync(context)
        }
        FORWARDED_EVENTS.forEach { name ->
            socket.on(name) { args ->
                val data = args.firstOrNull() as? JSONObject ?: JSONObject()
                send(context, link, PATH_EVENT, JSONObject().apply {
                    put("client", link.clientId)
                    put("event", name)
                    put("data", data)
                })
            }
        }
        socket.connect()
        sendState(context, link, "connecting", "")
    }

    private fun emit(key: String, payload: JSONObject) {
        val link = links[key] ?: return
        link.lastSeen = System.currentTimeMillis()
        val event = payload.optString("event")
        if (event !in ALLOWED_EMITS) {
            Log.w(TAG, "Evento del reloj no permitido: $event")
            return
        }
        if (!link.socket.connected()) {
            Log.w(TAG, "$event del reloj no emitido: socket del teléfono desconectado")
            return
        }
        link.socket.emit(event, payload.optJSONObject("data") ?: JSONObject())
    }

    private fun closeStale() {
        val now = System.currentTimeMillis()
        links.entries.filter { now - it.value.lastSeen > STALE_MS }.forEach { entry ->
            if (links.remove(entry.key, entry.value)) closeLink(entry.value)
        }
    }

    private fun closeLink(link: Link) {
        link.socket.off()
        link.socket.disconnect()
    }

    private fun sendState(context: Context, link: Link, state: String, reason: String) {
        send(context, link, PATH_STATE, JSONObject().apply {
            put("client", link.clientId)
            put("state", state)
            put("reason", reason)
        })
    }

    private fun send(context: Context, link: Link, path: String, payload: JSONObject) {
        val bytes = payload.toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_MESSAGE_BYTES) {
            Log.w(TAG, "Evento demasiado grande para el reloj (${bytes.size} bytes), se omite")
            return
        }
        sender.execute {
            runCatching {
                Tasks.await(
                    Wearable.getMessageClient(context).sendMessage(link.nodeId, path, bytes),
                    SEND_TIMEOUT_S,
                    TimeUnit.SECONDS
                )
            }.onFailure { Log.w(TAG, "No se pudo enviar $path al reloj", it) }
        }
    }
}
