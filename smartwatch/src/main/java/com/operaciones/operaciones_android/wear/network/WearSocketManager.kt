package com.operaciones.operaciones_android.wear.network

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import com.operaciones.operaciones_android.wear.auth.WearSession
import com.operaciones.operaciones_android.wear.config.WearApiConfig
import com.operaciones.operaciones_android.wear.config.WearConnectionMode
import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Socket en tiempo real del reloj, según el modo elegido en el reloj (WearApiConfig.connectionMode):
 * - TELEFONO: el teléfono abre el Socket.IO en su nombre (ver WearSocketRelay en :app) y los
 *   eventos van y vienen por Bluetooth.
 * - DIRECTO: el reloj abre su propio Socket.IO a la dirección de la API.
 * El modo y la dirección se fijan al crear el objeto; si cambian, matches() deja de coincidir
 * y quien lo usa crea uno nuevo.
 */
class WearSocketManager(
    context: Context,
    private val operationId: Int,
    private val idPersonal: Int,
    private val rol: String,
    private val onConnected: (() -> Unit)? = null,
    private val onDisconnected: ((String) -> Unit)? = null,
    private val onConnectionError: ((String) -> Unit)? = null,
    private val onChatMessage: ((JSONObject) -> Unit)? = null,
    private val onMapEvent: ((String, JSONObject) -> Unit)? = null,
    private val onVoiceCallEvent: ((String, JSONObject) -> Unit)? = null,
    private val onPttAlert: ((JSONObject) -> Unit)? = null
) {
    private val appContext = context.applicationContext
    private val clientId = UUID.randomUUID().toString()
    private val handler = Handler(Looper.getMainLooper())
    private val mode = WearApiConfig.connectionMode
    private val baseUrl = WearApiConfig.baseUrl

    @Volatile
    private var directSocket: Socket? = null

    @Volatile
    private var active = false

    @Volatile
    private var connected = false

    @Volatile
    private var lastPhoneReplyAt = 0L

    // Token con el que se abrió el socket directo; si la sesión se renueva, se abre otro.
    private var directToken = ""

    private val directTokenCheck = object : Runnable {
        override fun run() {
            if (!active) return
            val current = WearSession.token(appContext)
            if (current.isNotBlank() && current != directToken) {
                markDisconnected("sesión renovada")
                directSocket?.off()
                directSocket?.disconnect()
                connectDirect()
            }
            handler.postDelayed(this, KEEP_ALIVE_MS)
        }
    }

    private val keepAlive = object : Runnable {
        override fun run() {
            if (!active) return
            // El teléfono confirma cada apertura; si deja de contestar, el enlace se da por caído.
            if (connected && System.currentTimeMillis() - lastPhoneReplyAt > PHONE_SILENCE_MS) {
                markDisconnected("sin respuesta del teléfono")
            }
            sendOpen()
            handler.postDelayed(this, KEEP_ALIVE_MS)
        }
    }

    fun connect() {
        if (active) return
        if (operationId <= 0 || idPersonal <= 0) return
        active = true
        if (mode == WearConnectionMode.DIRECTO) {
            connectDirect()
            handler.removeCallbacks(directTokenCheck)
            handler.postDelayed(directTokenCheck, KEEP_ALIVE_MS)
            return
        }
        PhoneSocketLink.register(appContext, clientId, this)
        handler.removeCallbacks(keepAlive)
        handler.post(keepAlive)
    }

    fun isConnected(): Boolean = connected

    /** Modo con el que se creó este socket (el texto de estado del reloj depende de él). */
    val connectionMode: WearConnectionMode get() = mode

    fun matches(operationId: Int, idPersonal: Int): Boolean =
        this.operationId == operationId && this.idPersonal == idPersonal &&
            mode == WearApiConfig.connectionMode && baseUrl == WearApiConfig.baseUrl

    private fun connectDirect() {
        directToken = WearSession.token(appContext)
        val socket = try {
            IO.socket(baseUrl, IO.Options().apply {
                reconnection = true
                reconnectionAttempts = Int.MAX_VALUE
                reconnectionDelay = 1_000L
                reconnectionDelayMax = 10_000L
                timeout = 20_000L
                // La API no acepta sockets sin el token de sesión.
                auth = mapOf("token" to directToken)
            })
        } catch (e: Exception) {
            Log.e(TAG, "Dirección de la API inválida para el socket: $baseUrl", e)
            onConnectionError?.invoke("dirección inválida")
            return
        }
        directSocket = socket
        socket.on(Socket.EVENT_CONNECT) {
            socket.emit("join_operacion", JSONObject().apply {
                put("id_operacion", operationId)
                put("id_personal", idPersonal)
                put("rol", rol)
                put("source", "SMARTWATCH")
            })
            if (active && !connected) {
                connected = true
                onConnected?.invoke()
            }
        }
        socket.on(Socket.EVENT_DISCONNECT) { args ->
            markDisconnected(args.firstOrNull()?.toString().orEmpty().ifBlank { "socket desconectado" })
        }
        socket.on(Socket.EVENT_CONNECT_ERROR) { args ->
            val wasConnected = connected
            connected = false
            val reason = args.firstOrNull()?.toString().orEmpty()
            if (wasConnected) onDisconnected?.invoke(reason)
            onConnectionError?.invoke(reason)
            // La compu pudo cambiar de IP: se busca la API; el reloj reabre el socket en la nueva dirección.
            WearServerDiscovery.rediscoverAsync(appContext)
        }
        LISTENED_EVENTS.forEach { name ->
            socket.on(name) { args -> dispatch(name, args.firstOrNull() as? JSONObject ?: JSONObject()) }
        }
        socket.connect()
    }

    fun emitTracking(
        lat: Double,
        lon: Double,
        apodo: String,
        speedKmh: Double?,
        headingDegrees: Double?,
        accuracyMeters: Float?
    ): Boolean = emit("tracking_personal", JSONObject().apply {
        put("id_personal", idPersonal)
        put("latitud", lat)
        put("longitud", lon)
        put("apodo", apodo)
        put("nombre", apodo)
        put("rol", rol)
        put("origen", "SMARTWATCH")
        speedKmh?.let { put("velocidad_kmh", it) }
        headingDegrees?.let { put("rumbo_grados", it) }
        accuracyMeters?.let { put("precision_m", it) }
    })

    fun emitVitalSigns(
        heartRateBpm: Double?,
        steps: Long?,
        pressureHpa: Float?,
        batteryPct: Double?,
        lat: Double?,
        lon: Double?
    ): Boolean = emit("signos_vitales_personal", JSONObject().apply {
        put("id_personal", idPersonal)
        heartRateBpm?.let { put("frecuencia_cardiaca_bpm", it) }
        steps?.let { put("pasos", it) }
        pressureHpa?.let { put("presion_barometrica_hpa", it.toDouble()) }
        batteryPct?.let { put("bateria_pct", it) }
        lat?.let { put("latitud", it) }
        lon?.let { put("longitud", it) }
        put("origen", "SMARTWATCH")
    })

    fun emitVoiceCall(event: String, payload: JSONObject): Boolean = emit(event, payload)

    fun emitShakeAlert(
        senderName: String,
        deviceLabel: String,
        deviceModel: String,
        lat: Double? = null,
        lon: Double? = null
    ): Boolean = emit("shake_alert_trigger", JSONObject().apply {
        put("id_operacion", operationId)
        put("id_personal", idPersonal)
        put("sender_name", senderName)
        put("device_label", deviceLabel)
        put("device_model", deviceModel)
        if (lat != null) put("lat", lat)
        if (lon != null) put("lon", lon)
    })

    fun emitWearAlert(
        senderName: String,
        source: String,
        deviceLabel: String,
        deviceModel: String,
        heartRateBpm: Double? = null,
        lat: Double? = null,
        lon: Double? = null
    ): Boolean = emit("wear_alert_trigger", JSONObject().apply {
        put("id_operacion", operationId)
        put("id_personal", idPersonal)
        put("sender_name", senderName)
        put("source", source)
        put("device_label", deviceLabel)
        put("device_model", deviceModel)
        if (heartRateBpm != null) put("heart_rate_bpm", heartRateBpm)
        if (lat != null) put("lat", lat)
        if (lon != null) put("lon", lon)
    })

    fun disconnect() {
        if (!active) return
        active = false
        connected = false
        if (mode == WearConnectionMode.DIRECTO) {
            handler.removeCallbacks(directTokenCheck)
            directSocket?.off()
            directSocket?.disconnect()
            directSocket = null
            return
        }
        handler.removeCallbacks(keepAlive)
        PhoneSocketLink.unregister(clientId)
        PhoneSocketLink.send(appContext, PATH_CLOSE, JSONObject().put("client", clientId))
    }

    private fun emit(event: String, data: JSONObject): Boolean {
        if (!active || !connected) {
            Log.w(TAG, "$event no emitido: sin conexión (${mode.name})")
            return false
        }
        if (mode == WearConnectionMode.DIRECTO) {
            val socket = directSocket?.takeIf { it.connected() } ?: return false
            socket.emit(event, data)
            return true
        }
        PhoneSocketLink.send(appContext, PATH_EMIT, JSONObject().apply {
            put("client", clientId)
            put("event", event)
            put("data", data)
        }) { sent -> if (!sent) markDisconnected("teléfono no disponible") }
        return true
    }

    private fun sendOpen() {
        PhoneSocketLink.send(appContext, PATH_OPEN, JSONObject().apply {
            put("client", clientId)
            put("id_operacion", operationId)
            put("id_personal", idPersonal)
            put("rol", rol)
            put("token", WearSession.token(appContext))
        }) { sent -> if (!sent) markDisconnected("teléfono no conectado") }
    }

    private fun markDisconnected(reason: String) {
        if (!connected) return
        connected = false
        onDisconnected?.invoke(reason)
    }

    internal fun onPhoneState(state: String, reason: String) {
        if (!active) return
        lastPhoneReplyAt = System.currentTimeMillis()
        when (state) {
            "connected" -> if (!connected) {
                connected = true
                onConnected?.invoke()
            }
            "disconnected" -> markDisconnected(reason.ifBlank { "socket del teléfono desconectado" })
            "error" -> {
                val wasConnected = connected
                connected = false
                if (wasConnected) onDisconnected?.invoke(reason)
                onConnectionError?.invoke(reason)
            }
        }
    }

    internal fun onPhoneEvent(event: String, data: JSONObject) {
        if (!active) return
        lastPhoneReplyAt = System.currentTimeMillis()
        dispatch(event, data)
    }

    private fun dispatch(event: String, data: JSONObject) {
        if (!active) return
        when {
            event == "chat_message" -> onChatMessage?.invoke(data)
            event == "ptt_alert_update" -> onPttAlert?.invoke(data)
            event.startsWith("voice_call_") -> onVoiceCallEvent?.invoke(event, data)
            else -> onMapEvent?.invoke(event, data)
        }
    }

    internal companion object {
        private const val TAG = "WearSocket"
        const val PATH_OPEN = "/sedam/socket/open"
        const val PATH_EMIT = "/sedam/socket/emit"
        const val PATH_CLOSE = "/sedam/socket/close"
        const val PATH_EVENT = "/sedam/socket/event"
        const val PATH_STATE = "/sedam/socket/state"
        private const val KEEP_ALIVE_MS = 15_000L
        private const val PHONE_SILENCE_MS = 40_000L

        // Eventos del servidor que escucha el socket directo; misma lista que reenvía
        // WearSocketRelay en :app para el modo por teléfono.
        private val LISTENED_EVENTS = listOf(
            "chat_message", "ptt_alert_update",
            "voice_call_invite", "voice_call_accept", "voice_call_reject",
            "voice_call_end", "voice_call_offer", "voice_call_answer", "voice_call_ice",
            "tracking_personal", "tracking_vehiculo", "tracking_equipo", "tracking_dispositivo", "personal_desconectado",
            "ruta_navegacion_creada", "ruta_navegacion_eliminada", "ruta_operacion_creada", "ruta_operacion_eliminada",
            "poi_creado", "poi_actualizado", "poi_eliminado", "area_creada", "area_actualizada", "area_eliminada",
            "estructura_creada", "estructura_actualizada", "estructura_eliminada", "dibujo_creado", "dibujo_eliminado",
            "cuadricula_actualizada", "cuadricula_eliminada"
        )
    }
}

/** Canal por Bluetooth (Data Layer) entre los sockets del reloj y el teléfono. */
private object PhoneSocketLink {
    private const val TAG = "PhoneSocketLink"
    private const val NODE_TIMEOUT_S = 5L
    private const val SEND_TIMEOUT_S = 10L

    private val clients = ConcurrentHashMap<String, WearSocketManager>()
    private val listening = AtomicBoolean(false)

    // Un solo hilo de envío para que los eventos (p. ej. la señalización de llamadas) lleguen en orden.
    private val sender = Executors.newSingleThreadExecutor()

    private val listener = MessageClient.OnMessageReceivedListener { event ->
        if (event.path != WearSocketManager.PATH_EVENT && event.path != WearSocketManager.PATH_STATE) {
            return@OnMessageReceivedListener
        }
        val payload = runCatching { JSONObject(String(event.data, Charsets.UTF_8)) }.getOrNull()
            ?: return@OnMessageReceivedListener
        val client = clients[payload.optString("client")] ?: return@OnMessageReceivedListener
        if (event.path == WearSocketManager.PATH_STATE) {
            client.onPhoneState(payload.optString("state"), payload.optString("reason"))
        } else {
            client.onPhoneEvent(payload.optString("event"), payload.optJSONObject("data") ?: JSONObject())
        }
    }

    fun register(context: Context, clientId: String, manager: WearSocketManager) {
        clients[clientId] = manager
        if (listening.compareAndSet(false, true)) {
            Wearable.getMessageClient(context.applicationContext).addListener(listener)
        }
    }

    fun unregister(clientId: String) {
        clients.remove(clientId)
    }

    fun send(context: Context, path: String, payload: JSONObject, onDone: ((Boolean) -> Unit)? = null) {
        val appContext = context.applicationContext
        val bytes = payload.toString().toByteArray(Charsets.UTF_8)
        sender.execute {
            val sent = runCatching {
                val nodes = Tasks.await(
                    Wearable.getNodeClient(appContext).connectedNodes,
                    NODE_TIMEOUT_S,
                    TimeUnit.SECONDS
                )
                val node = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
                    ?: error("Teléfono no conectado")
                Tasks.await(
                    Wearable.getMessageClient(appContext).sendMessage(node.id, path, bytes),
                    SEND_TIMEOUT_S,
                    TimeUnit.SECONDS
                )
            }.onFailure { Log.w(TAG, "No se pudo enviar $path al teléfono", it) }.isSuccess
            onDone?.invoke(sent)
        }
    }
}
