package com.operaciones.operaciones_android.ui

import com.operaciones.operaciones_android.config.TlsConfig
import android.app.Dialog
import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.content.ClipData
import android.hardware.Camera
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaRecorder
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.CamcorderProfile
import android.net.Uri
import android.os.Build
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.Gravity
import android.view.WindowManager
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.SeekBar
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.operaciones.operaciones_android.R
import com.operaciones.operaciones_android.auth.AuthManager
import com.operaciones.operaciones_android.data.SedamMovilChatIds
import com.operaciones.operaciones_android.location.LocationHelper
import com.operaciones.operaciones_android.model.ChatMessage
import com.operaciones.operaciones_android.model.DispositivoItem
import com.operaciones.operaciones_android.model.EquipoItem
import com.operaciones.operaciones_android.model.MessageType
import com.operaciones.operaciones_android.model.Operation
import com.operaciones.operaciones_android.model.OperationStatus
import com.operaciones.operaciones_android.model.PersonalItem
import com.operaciones.operaciones_android.model.User
import com.operaciones.operaciones_android.model.VehiculoItem
import com.operaciones.operaciones_android.network.ChatSocketManager
import com.operaciones.operaciones_android.ui.chat.ChatNotificationController
import com.operaciones.operaciones_android.ui.chat.ChatVibrationController
import com.operaciones.operaciones_android.ui.chat.EmergencyVisualAlertController
import com.operaciones.operaciones_android.ui.chat.OperationChatController
import com.operaciones.operaciones_android.ui.call.VoiceCallManager
import com.operaciones.operaciones_android.ui.lifecycle.EmergencyServiceController
import com.operaciones.operaciones_android.emergency.EmergencyMonitorService
import com.operaciones.operaciones_android.ui.lifecycle.OperationLifecycleMonitor
import com.operaciones.operaciones_android.ui.map.MapObjectsController
import com.operaciones.operaciones_android.ui.map.OperationMapDataController
import com.operaciones.operaciones_android.ui.map.SedamListItem
import com.operaciones.operaciones_android.ui.map.SedamUnitsController
import com.operaciones.operaciones_android.ui.media.MediaStreamController
import com.operaciones.operaciones_android.ui.navigation.PanelNavigationController
import com.operaciones.operaciones_android.ui.navigation.PanelNavigationController.Panel
import com.operaciones.operaciones_android.ui.panel.MainPanelRenderer
import com.operaciones.operaciones_android.ui.panel.ChatChannelSelection
import com.operaciones.operaciones_android.ui.panel.ChatGroupMember
import com.operaciones.operaciones_android.ui.panel.PanelDataController
import com.operaciones.operaciones_android.ui.simulation.OperationSimulationController
import com.operaciones.operaciones_android.ui.socket.OperationSocketController
import com.operaciones.operaciones_android.webview.CesiumWebController
import com.operaciones.operaciones_android.webview.MainJsBridge
import com.operaciones.operaciones_android.webview.OfflineAreaDownloader
import com.operaciones.operaciones_android.webview.OfflineTileStore
import com.operaciones.operaciones_android.wear.PhoneWearListenerService
import com.operaciones.operaciones_android.streaming.MediaStreamingService
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

private var ImageButton.text: CharSequence
    get() = ""
    set(_) {}

class MainActivity : AppCompatActivity(),
    MainPanelRenderer.Host,
    PanelNavigationController.Host,
    OperationSimulationController.Host,
    OperationChatController.Host,
    MediaStreamController.Host,
    EmergencyServiceController.Host,
    OperationLifecycleMonitor.Host,
    MapObjectsController.Host,
    OperationMapDataController.Host,
    PanelDataController.Host,
    OperationSocketController.Host {

    // Map: JS localId → id_dibujo del backend

    private lateinit var webView: WebView
    private lateinit var panelContent: FrameLayout
    private lateinit var connectionBanner: TextView
    private lateinit var pttAlertBanner: TextView
    private lateinit var directedAlertStack: LinearLayout
    private val activeDirectedAlerts = linkedMapOf<String, Pair<ChatMessage, View>>()
    private lateinit var btnNavOperation: LinearLayout
    private lateinit var btnNavChat: LinearLayout
    private lateinit var chatUnreadBadge: TextView
    private lateinit var btnNavPersonal: LinearLayout
    private lateinit var btnNavVehiculos: LinearLayout
    private lateinit var btnNavEquipos: LinearLayout
    private lateinit var btnNavDispositivos: LinearLayout
    private lateinit var btnMyLocation: ImageButton
    private lateinit var btnStreamMedia: ImageButton
    private lateinit var emergencyInboxContainer: FrameLayout
    private lateinit var btnEmergencyInbox: ImageButton
    private lateinit var emergencyInboxBadge: TextView
    private val emergencyInbox = mutableListOf<ChatMessage>()
    private var emergencyUnreadCount = 0
    private lateinit var btnBluetoothMedia: ImageButton
    private lateinit var btnDeleteSelectedObject: Button
    private lateinit var btnDeleteSelectedMeasurement: ImageButton
    private lateinit var mapDownloadProgressPanel: LinearLayout
    private lateinit var mapDownloadProgressBar: ProgressBar
    private lateinit var mapDownloadProgressText: TextView
    private lateinit var tvOfflineStorage: TextView
    private lateinit var offlineStorageProgress: ProgressBar
    private val offlineAreaDownloader by lazy {
        OfflineAreaDownloader(applicationContext) { com.operaciones.operaciones_android.config.ApiConfig.BASE_URL }
    }
    private var bluetoothController: BluetoothController? = null

    private var chatSocketManager: ChatSocketManager? = null
    private var sedamUnitsController: SedamUnitsController? = null
    private val shakeAlertReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            if (intent.action == PhoneWearListenerService.ACTION_WEAR_ALERT) {
                val source = intent.getStringExtra(PhoneWearListenerService.EXTRA_WEAR_ALERT_SOURCE).orEmpty()
                val device = formatEmergencyDeviceLabel(
                    intent.getStringExtra(PhoneWearListenerService.EXTRA_WEAR_ALERT_DEVICE)
                        .orEmpty().ifBlank { "SMARTWATCH" }
                )
                if (source == "AGITAR_RELOJ") {
                    showDirectedAlertBanner(
                        ChatMessage(
                            id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
                            idPersonal = if (::currentUser.isInitialized) currentUser.id else null,
                            user = if (::currentUser.isInitialized) getMapDataCurrentUserLabel() else "Personal operativo",
                            text = "ALERTA DESDE $device",
                            type = MessageType.ALERT
                        )
                    )
                    if (::emergencyVisualAlertController.isInitialized) emergencyVisualAlertController.flashScreen()
                }
                Toast.makeText(this@MainActivity, "Alerta desde $device enviada", Toast.LENGTH_SHORT).show()
                return
            }
            if (intent.action != EmergencyMonitorService.ACTION_SHAKE_ALERT) return
            // Por si el servicio quedó activo de una sesión operativa anterior.
            if (isSupervisor()) return
            val lat = intent.takeIf { it.hasExtra(EmergencyMonitorService.EXTRA_SHAKE_LAT) }
                ?.getDoubleExtra(EmergencyMonitorService.EXTRA_SHAKE_LAT, 0.0)
            val lon = intent.takeIf { it.hasExtra(EmergencyMonitorService.EXTRA_SHAKE_LON) }
                ?.getDoubleExtra(EmergencyMonitorService.EXTRA_SHAKE_LON, 0.0)
            val sent = chatSocketManager?.emitShakeAlert(
                senderName = if (::currentUser.isInitialized) {
                    getMapDataCurrentUserLabel()
                } else {
                    intent.getStringExtra(EmergencyMonitorService.EXTRA_SHAKE_NAME).orEmpty()
                },
                deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                lat = lat,
                lon = lon,
                idPersonal = if (::currentUser.isInitialized) currentUser.id else null
            ) == true
            Toast.makeText(
                this@MainActivity,
                if (sent) "Alerta por agitación enviada" else "Sin conexión para enviar la alerta",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
    private var isMgrsActive: Boolean = false
    private data class GeoMsgState(val lat: Double, val lon: Double, var text: String, val author: String, var isPublic: Boolean = false, val ownerId: Int = -1)
    private val geoMessagesById = mutableMapOf<Int, GeoMsgState>()
    private var voiceCallManager: VoiceCallManager? = null
    private var voiceCallDialog: AlertDialog? = null
    private var activeCallId: String? = null
    private var activeCallPeerId: Int? = null
    private var activeCallPeerName: String = ""
    private var activeCallSelection: ChatChannelSelection? = null
    private var activeCallOutgoing = false
    private var activeCallConnectedAt = 0L
    private var pendingVoiceCallSelection: ChatChannelSelection? = null
    private var voiceCallMuted = false

    private val httpClient = TlsConfig.client

    private lateinit var panelRenderer: MainPanelRenderer
    private lateinit var cesiumWebController: CesiumWebController
    private lateinit var locationHelper: LocationHelper
    private lateinit var simulationController: OperationSimulationController
    private lateinit var chatController: OperationChatController
    private lateinit var chatNotificationController: ChatNotificationController
    private lateinit var emergencyVisualAlertController: EmergencyVisualAlertController
    private lateinit var mediaStreamController: MediaStreamController
    private lateinit var emergencyServiceController: EmergencyServiceController
    private lateinit var lifecycleMonitor: OperationLifecycleMonitor
    private lateinit var mapObjectsController: MapObjectsController
    private lateinit var mapDataController: OperationMapDataController
    private lateinit var panelDataController: PanelDataController

    private lateinit var panelNavigationController: PanelNavigationController

    private lateinit var currentUser: User
    private lateinit var currentOperation: Operation

    private val personalList = mutableListOf<PersonalItem>()
    private val vehiculosList = mutableListOf<VehiculoItem>()
    private val equiposList = mutableListOf<EquipoItem>()
    private val dispositivosList = mutableListOf<DispositivoItem>()
    private val livePersonalLocations = mutableMapOf<Int, Pair<Double, Double>>()
    private val liveVehiculoLocations = mutableMapOf<Int, Pair<Double, Double>>()
    private val liveEquipoLocations = mutableMapOf<Int, Pair<Double, Double>>()
    private val liveDispositivoLocations = mutableMapOf<Int, Pair<Double, Double>>()

    private var opLat = 0.0
    private var opLon = 0.0
    private var opZoom = 8000
    private var lastRouteId: Int = -1
    private var centerOnNextLocation = false
    private var followedPersonalId: Int? = null
    private var selectedVehiculoId: Int? = null
    private var pendingChatAttachmentDestination: ChatAttachmentDestination? = null
    private var pendingCameraOutputUri: Uri? = null
    private var pendingCameraKind: String = "IMAGE"
    private var pendingCropKind: String = "IMAGE"
    private var pendingCropOutputUri: Uri? = null
    private var voiceRecorder: MediaRecorder? = null
    private var voiceOutputFile: File? = null
    private var voiceStartedAt: Long = 0L
    private val voiceTimerHandler = Handler(Looper.getMainLooper())
    private val voiceTimerRunnable = object : Runnable {
        override fun run() {
            if (voiceRecorder == null || voiceStartedAt <= 0L) return
            updateVoiceRecordingIndicator()
            voiceTimerHandler.postDelayed(this, 500L)
        }
    }
    private var chatContactsVisible = false
    private var vehicleInfoPopup: PopupWindow? = null
    private var personalInfoPopup: PopupWindow? = null
    private var equipmentInfoPopup: PopupWindow? = null
    private var selectedPersonalInfoId: Int? = null
    private var lastPersonalCoordinates: Pair<Double?, Double?> = null to null
    private var lastPersonalViewport: Pair<Double?, Double?> = null to null
    private val trackingTimestampFormats = listOf(
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.US),
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssX", Locale.US),
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSSX", Locale.US),
        SimpleDateFormat("yyyy-MM-dd HH:mm:ssX", Locale.US),
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US),
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    ).onEach { it.timeZone = TimeZone.getTimeZone("UTC") }

    // Última posición conocida del usuario — se emite al socket cuando se conecta
    private var lastKnownLat: Double? = null
    private var lastKnownLon: Double? = null

    private var isCesiumReady = false

    private data class ChatAttachmentDestination(
        val destinatarioRol: String?,
        val destinoTipo: String?,
        val destinoId: String?,
        val destinoLabel: String?
    )

    private val pickChatMediaLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            result.data?.data?.let { uri ->
                runCatching {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching {
                    sendChatAttachmentUri(uri = uri, forcedKind = null, fallbackName = null)
                }.onFailure { error ->
                    android.util.Log.e("CHAT_ATTACHMENT", "No se pudo preparar la foto", error)
                    Toast.makeText(this, "No se pudo preparar la foto seleccionada", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private val captureChatMediaLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result: ActivityResult ->
        if (result.resultCode == RESULT_OK) {
            val isVideo = pendingCameraKind == "VIDEO"
            val uri = if (isVideo && result.data?.data != null) result.data!!.data else pendingCameraOutputUri ?: result.data?.data
            uri?.let {
                confirmCameraAttachment(it, pendingCameraKind)
            }
        }
        pendingCameraOutputUri = null
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            hideKeyboardIfTouchOutsideFocusedInput(event)
            swallowingDrawerDismissGesture = closeMapToolsDrawerIfTouchOutside(event)
        }
        // El toque que cierra el menú no llega al mapa (no selecciona ni mueve nada).
        if (swallowingDrawerDismissGesture) {
            if (event.actionMasked == MotionEvent.ACTION_UP ||
                event.actionMasked == MotionEvent.ACTION_CANCEL
            ) {
                swallowingDrawerDismissGesture = false
            }
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    private var swallowingDrawerDismissGesture = false

    /** Cierra el menú del mapa si se toca fuera de él (y fuera de su botón). */
    private fun closeMapToolsDrawerIfTouchOutside(event: MotionEvent): Boolean {
        val drawer = findViewById<View>(R.id.mapToolsDrawer) ?: return false
        if (drawer.visibility != View.VISIBLE) return false
        val x = event.rawX.toInt()
        val y = event.rawY.toInt()
        val bounds = Rect()
        if (drawer.getGlobalVisibleRect(bounds) && bounds.contains(x, y)) return false
        val toggle = findViewById<View>(R.id.btnMapToolsDrawer)
        if (toggle != null && toggle.getGlobalVisibleRect(bounds) && bounds.contains(x, y)) return false
        drawer.visibility = View.GONE
        return true
    }

    private fun hideKeyboardIfTouchOutsideFocusedInput(event: MotionEvent) {
        val focusedInput = currentFocus as? EditText ?: return
        val inputBounds = Rect()
        focusedInput.getGlobalVisibleRect(inputBounds)

        if (inputBounds.contains(event.rawX.toInt(), event.rawY.toInt())) return

        focusedInput.clearFocus()

        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(focusedInput.windowToken, 0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.registerReceiver(
            this,
            shakeAlertReceiver,
            IntentFilter().apply {
                addAction(EmergencyMonitorService.ACTION_SHAKE_ALERT)
                addAction(PhoneWearListenerService.ACTION_WEAR_ALERT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        currentUser = AuthManager.getCurrentUser(this) ?: run {
            goToLogin()
            return
        }
        PhoneWearListenerService.voiceCallActionHandler = { callId, action ->
            runOnUiThread {
                if (callId != activeCallId) return@runOnUiThread
                when (action) {
                    "accept" -> acceptIncomingVoiceCall()
                    "end" -> finishVoiceCall(true)
                    "reject" -> {
                        emitVoiceCall("voice_call_reject")
                        finishVoiceCall(false)
                    }
                }
            }
        }

        opLat = intent.getDoubleExtra("OP_LAT", 0.0)
        opLon = intent.getDoubleExtra("OP_LON", 0.0)
        opZoom = intent.getIntExtra("OP_ZOOM", 8000)

        val opId = intent.getIntExtra("OPERATION_ID", -1)
        currentOperation = Operation(
            id = opId,
            codigo = intent.getStringExtra("OP_CODIGO") ?: "",
            nombre = intent.getStringExtra("OP_NOMBRE") ?: "Operación",
            descripcion = intent.getStringExtra("OP_DESCRIPCION") ?: "",
            prioridad = intent.getStringExtra("OP_PRIORIDAD") ?: "MEDIA",
            status = OperationStatus.ACTIVA,
            fechaInicio = intent.getStringExtra("OP_FECHA_INICIO") ?: "",
            fechaFin = intent.getStringExtra("OP_FECHA_FIN") ?: "",
            zonaLat = opLat,
            zonaLon = opLon,
            zonaZoom = opZoom
        )
        simulationController = OperationSimulationController(
            context = this,
            httpClient = httpClient,
            host = this
        )
        chatController = OperationChatController(
            host = this,
            vibrationController = ChatVibrationController(this)
        )
        lifecycleMonitor = OperationLifecycleMonitor(
            httpClient = httpClient,
            host = this
        )
        chatNotificationController = ChatNotificationController(this)
        emergencyVisualAlertController = EmergencyVisualAlertController(this)
        emergencyServiceController = EmergencyServiceController(this, this)

        chatSocketManager = OperationSocketController(this).create()
        setContentView(R.layout.activity_main)
        requestChatNotificationPermissionIfNeeded()

        panelContent = findViewById(R.id.panelContent)
        connectionBanner = findViewById(R.id.connectionBanner)
        pttAlertBanner = findViewById(R.id.pttAlertBanner)
        directedAlertStack = findViewById(R.id.directedAlertStack)
        btnNavOperation = findViewById(R.id.btnNavOperation)
        btnNavChat = findViewById(R.id.btnNavChat)
        chatUnreadBadge = findViewById(R.id.chatUnreadBadge)
        btnNavPersonal = findViewById(R.id.btnNavPersonal)
        btnNavVehiculos = findViewById(R.id.btnNavVehiculos)
        btnNavEquipos = findViewById(R.id.btnNavEquipos)
        btnNavDispositivos = findViewById(R.id.btnNavDispositivos)
        btnMyLocation = findViewById(R.id.btnMyLocation)
        btnStreamMedia = findViewById(R.id.btnStreamMedia)
        emergencyInboxContainer = findViewById(R.id.emergencyInboxContainer)
        btnEmergencyInbox = findViewById(R.id.btnEmergencyInbox)
        emergencyInboxBadge = findViewById(R.id.emergencyInboxBadge)
        btnEmergencyInbox.setOnClickListener { showEmergencyInboxDialog() }
        btnBluetoothMedia = findViewById(R.id.btnBluetoothMedia)
        btnDeleteSelectedObject = findViewById(R.id.btnDeleteSelectedObject)
        btnDeleteSelectedMeasurement = findViewById(R.id.btnDeleteSelectedMeasurement)
        mapDownloadProgressPanel = findViewById(R.id.mapDownloadProgressPanel)
        mapDownloadProgressBar = findViewById(R.id.mapDownloadProgressBar)
        mapDownloadProgressText = findViewById(R.id.mapDownloadProgressText)
        tvOfflineStorage = findViewById(R.id.tvOfflineStorage)
        offlineStorageProgress = findViewById(R.id.offlineStorageProgress)
        // Tocar la barra de progreso permite cancelar la descarga de mapas.
        mapDownloadProgressPanel.setOnClickListener {
            if (!offlineAreaDownloader.isRunning) return@setOnClickListener
            showStyledConfirm(
                title = "Detener descarga",
                highlight = "Mapas offline",
                message = "¿Detener la descarga de mapas? Lo ya descargado se conserva.",
                confirmText = "Detener",
                cancelText = "Seguir"
            ) { offlineAreaDownloader.cancel() }
        }
        webView = findViewById(R.id.cesiumWebView)

        bluetoothController = BluetoothController(this, btnBluetoothMedia).apply {
            onPttAlertTriggered = trigger@{ active ->
                if (isSupervisor()) return@trigger
                val senderName = if (::currentUser.isInitialized) getMapDataCurrentUserLabel() else "Elemento PTT"
                chatSocketManager?.emitPttAlertToggle(
                    active = active,
                    senderName = senderName,
                    pttLabel = bluetoothController?.connectedDeviceName ?: "PTT",
                    lat = lastKnownLat,
                    lon = lastKnownLon,
                    idPersonal = if (::currentUser.isInitialized) currentUser.id else null
                )
            }
        }
        mediaStreamController = MediaStreamController(this, btnStreamMedia, this)
        panelRenderer = MainPanelRenderer(this)
        panelDataController = PanelDataController(this)

        cesiumWebController = CesiumWebController(
            webView = webView,
            jsBridge = MainJsBridge(this),
            opLat = opLat,
            opLon = opLon,
            opZoom = opZoom
        )

        mapDataController = OperationMapDataController(
            webView = webView,
            cesiumWebController = cesiumWebController,
            host = this
        ).also { controller ->
            // Waypoints/blancos nuevos o eliminados se reflejan en Recursos si está abierto.
            controller.onPoisChanged = {
                if (::panelNavigationController.isInitialized &&
                    panelNavigationController.activePanel == Panel.PERSONAL
                ) {
                    inflateResourcesPanel()
                }
            }
        }

        mapObjectsController = MapObjectsController(
            activity = this,
            cesiumWebController = cesiumWebController,
            httpClient = httpClient,
            host = this
        )

        configurePanelContentSize()

        locationHelper = LocationHelper(
            activity = this,
            onLocationUpdate = { latitude, longitude ->
                lastKnownLat = latitude
                lastKnownLon = longitude
                cesiumWebController.updateMyPosition(latitude, longitude, shouldShowSelfLocationMarker())
                if (::currentUser.isInitialized) {
                    if (recordPersonalLocation(currentUser.id, latitude, longitude)) {
                        panelRenderer.updatePersonalLocation(currentUser.id, latitude, longitude)
                    }
                    currentUser.idDispositivo?.let { idDispositivo ->
                        val dispositivo = dispositivosList.firstOrNull { it.idDispositivo == idDispositivo }
                        if (recordDispositivoLocation(idDispositivo, latitude, longitude)) {
                            panelRenderer.updateDispositivoLocation(
                                idDispositivo,
                                latitude,
                                longitude,
                                dispositivo?.numeroSerie,
                                dispositivo?.imei
                            )
                        }
                    }
                    if (followedPersonalId == currentUser.id) {
                        cesiumWebController.centerOnLocation(latitude, longitude, zoom = 500, follow = true)
                    }
                    refreshEquipmentLocationsFromAssignments()
                }
                if (centerOnNextLocation) {
                    centerOnNextLocation = false
                    cesiumWebController.centerOnLocation(latitude, longitude, follow = false)
                }
            },
            onEmitLocation = { lat, lon, speedKmh, headingDegrees, accuracyMeters ->
                lastKnownLat = lat
                lastKnownLon = lon
                // El supervisor ve su posición en el mapa, pero no la publica:
                // no forma parte de la operación.
                if (::currentUser.isInitialized && !currentUser.esSupervisor) {
                    val deviceId = currentUser.idDispositivo
                    if (deviceId != null) {
                        val dispositivo = dispositivosList.firstOrNull { it.idDispositivo == deviceId }
                        chatSocketManager?.emitTrackingDispositivo(
                            idDispositivo = deviceId,
                            lat = lat,
                            lon = lon,
                            speedKmh = speedKmh,
                            headingDegrees = headingDegrees,
                            accuracyMeters = accuracyMeters,
                            numeroSerie = dispositivo?.numeroSerie,
                            imei = dispositivo?.imei,
                            bateriaPct = getCurrentBatteryPct()
                        )
                    } else {
                        chatSocketManager?.emitTracking(
                            idPersonal = currentUser.id,
                            lat = lat,
                            lon = lon,
                            apodo = currentUser.nombreCompleto,
                            rol = currentUser.rol.name,
                            speedKmh = speedKmh,
                            headingDegrees = headingDegrees,
                            accuracyMeters = accuracyMeters
                        )
                    }
                }
            },
            onHeadingUpdate = { headingDegrees ->
                cesiumWebController.updateMyHeading(headingDegrees)
            }
        )

        panelNavigationController = PanelNavigationController(
            panelContent = panelContent,
            btnNavOperation = btnNavOperation,
            btnNavChat = btnNavChat,
            btnNavPersonal = btnNavPersonal,
            btnNavVehiculos = btnNavVehiculos,
            btnNavEquipos = btnNavEquipos,
            btnNavDispositivos = btnNavDispositivos,
            userLabel = currentUser.nombreCompleto.ifBlank { currentUser.username }.ifBlank { "Usuario" },
            host = this
        )

        setupWebView()
        setupMyLocationButton()
        setupMediaStreamButton()
        setupSelectedObjectDeleteButton()
        setupSelectedMeasurementDeleteButton()
        setupObjectToolsMenu()
        setupMapToolsDrawer()
        panelNavigationController.setupNavigation()
        setupBackPress()
        restoreActivePanel(savedInstanceState)
        // Conectar socket primero para que esté listo cuando llegue la primera ubicación
        chatSocketManager?.onPttAlertUpdate = { data ->
            val active = data.optBoolean("active", false)
            val senderName = data.optString("sender_name", "Elemento PTT")
            val lat = data.optNullableDouble("lat")
            val lon = data.optNullableDouble("lon")
            val idPersonal = if (data.has("id_personal") && !data.isNull("id_personal")) {
                data.optInt("id_personal").takeIf { it > 0 }
            } else {
                null
            }
            val isOwnAlert = idPersonal != null &&
                ::currentUser.isInitialized &&
                idPersonal == currentUser.id
            val js = "if (typeof handlePttEmergencyAlert === 'function') handlePttEmergencyAlert({ active: $active, sender_name: '${senderName.replace("'", "\\'")}' });"
            runOnUiThread {
                if (isOwnAlert) return@runOnUiThread
                showPttAlertBanner(active, senderName, lat, lon, idPersonal, isOwnAlert)
                if (::cesiumWebController.isInitialized) {
                    cesiumWebController.evaluate(js)
                }
            }
        }
        chatSocketManager?.onSedamBridge = { event -> runOnUiThread { sedamUnitsController?.handleBridgeEvent(event) } }
        chatSocketManager?.connect()
        sedamUnitsController = SedamUnitsController(this, cesiumWebController).also {
            it.onChanged = { runOnUiThread { scheduleSedamListRefresh() } }
        }
        startServerConnectionMonitor()
        locationHelper.requestLocationPermissionOrStart()

        if (currentOperation.id > 0) {
            fetchMapaData()
            fetchPersonalPanelData()
            fetchVehiculosPanelData()
            fetchEquiposPanelData()
            fetchDispositivosPanelData()
            // El servicio de emergencias publica alertas propias (sacudida,
            // reloj); un supervisor no las genera.
            if (!currentUser.esSupervisor) startEmergencyService()
        }
        if (currentUser.esSupervisor) {
            btnBluetoothMedia.visibility = View.GONE
            Toast.makeText(this, "Modo supervisor: solo observación", Toast.LENGTH_LONG).show()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        configurePanelContentSize()
        if (newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE && ::panelNavigationController.isInitialized) {
            panelNavigationController.showPanel(Panel.NONE)
        }
        if (::cesiumWebController.isInitialized) {
            cesiumWebController.resize()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupMyLocationButton() {
        btnMyLocation.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.animate().cancel()
                    view.animate()
                        .scaleX(0.9f)
                        .scaleY(0.9f)
                        .alpha(0.78f)
                        .setDuration(70L)
                        .start()
                }

                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    view.animate().cancel()
                    view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(110L)
                        .start()
                }
            }
            false
        }

        btnMyLocation.setOnClickListener {
            val lat = lastKnownLat
            val lon = lastKnownLon

            if (lat == null || lon == null) {
                centerOnNextLocation = true
                Toast.makeText(this, "Buscando tu ubicacion...", Toast.LENGTH_SHORT).show()
                locationHelper.requestLocationPermissionOrStart()
                return@setOnClickListener
            }

            cesiumWebController.updateMyPosition(lat, lon, shouldShowSelfLocationMarker())
            cesiumWebController.centerOnLocation(lat, lon, follow = false)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupMediaStreamButton() {
        mediaStreamController.setupButton()
    }

    private fun setupSelectedObjectDeleteButton() {
        mapObjectsController.setupDeleteControls(btnDeleteSelectedObject)
    }

    private fun setupSelectedMeasurementDeleteButton() {
        btnDeleteSelectedMeasurement.visibility = View.GONE
        btnDeleteSelectedMeasurement.setOnClickListener {
            cesiumWebController.deleteSelectedMobileTool()
        }
    }

    fun showSelectedMeasurementDeleteButton(show: Boolean) {
        if (::btnDeleteSelectedMeasurement.isInitialized) {
            btnDeleteSelectedMeasurement.visibility = if (show) View.VISIBLE else View.GONE
        }
    }

    fun showMapDownloadStatus(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    fun showMapDownloadProgress(completed: Int, total: Int) {
        if (!::mapDownloadProgressPanel.isInitialized) return
        if (total <= 0) {
            mapDownloadProgressPanel.visibility = View.GONE
            return
        }
        val percent = ((completed.coerceIn(0, total) * 100f) / total).toInt()
        mapDownloadProgressText.text = "Descargando mapas… $completed/$total ($percent%)"
        mapDownloadProgressBar.progress = percent
        mapDownloadProgressPanel.visibility = View.VISIBLE
        if (completed >= total) {
            mapDownloadProgressText.text = "Descarga completa · $total/$total (100%)"
            mapDownloadProgressPanel.postDelayed({ mapDownloadProgressPanel.visibility = View.GONE }, 1200)
        }
    }

    // El mapa ya no calcula el almacenamiento; se ignora el aviso antiguo del WebView.
    @Suppress("UNUSED_PARAMETER")
    fun showMapStorageUsage(percent: Int, usedBytes: Long) = Unit

    /** Tamaño real de los mapas guardados y espacio libre del teléfono. */
    private fun refreshOfflineStorageUsage() {
        if (!::tvOfflineStorage.isInitialized) return
        Thread {
            val used = OfflineTileStore.usedBytes(this)
            val free = filesDir.usableSpace
            runOnUiThread {
                val usedMb = used / (1024.0 * 1024.0)
                val freeGb = free / (1024.0 * 1024.0 * 1024.0)
                tvOfflineStorage.text = String.format(
                    Locale.US,
                    "Uso de almacenamiento\n%.1f MB guardados · %.1f GB libres",
                    usedMb, freeGb
                )
                val percent = if (used + free > 0) (used * 100.0 / (used + free)).toInt() else 0
                offlineStorageProgress.progress = if (used > 0) percent.coerceIn(1, 100) else 0
            }
        }.start()
    }

    private fun startOfflineAreaDownload() {
        if (offlineAreaDownloader.isRunning) {
            Toast.makeText(this, "Ya hay una descarga en curso", Toast.LENGTH_SHORT).show()
            return
        }
        cesiumWebController.getVisibleRectangle { rect ->
            if (rect == null) {
                showMapDownloadStatus("No se pudo calcular la zona visible del mapa")
                return@getVisibleRectangle
            }
            showMapDownloadStatus("Preparando descarga de la zona visible…")
            offlineAreaDownloader.download(rect[0], rect[1], rect[2], rect[3], object : OfflineAreaDownloader.Listener {
                override fun onProgress(completed: Int, total: Int) = showMapDownloadProgress(completed, total)

                override fun onFinished(saved: Int, failed: Int, maxZoom: Int, cancelled: Boolean) {
                    mapDownloadProgressPanel.visibility = View.GONE
                    refreshOfflineStorageUsage()
                    val message = when {
                        cancelled -> "Descarga cancelada; lo ya bajado queda guardado"
                        failed > 0 -> "Zona guardada hasta zoom $maxZoom ($failed mosaicos no disponibles)"
                        else -> "Zona guardada para usar sin servidor (hasta zoom $maxZoom)"
                    }
                    showMapDownloadStatus(message)
                }

                override fun onError(message: String) {
                    mapDownloadProgressPanel.visibility = View.GONE
                    showMapDownloadStatus(message)
                }
            })
        }
    }

    private fun configurePanelContentSize() {
        val activePanel = if (::panelNavigationController.isInitialized) {
            panelNavigationController.activePanel
        } else {
            Panel.NONE
        }
        applyPanelContentSize(
            expanded = activePanel == Panel.CHAT || activePanel == Panel.PERSONAL,
            keepNavigation = activePanel == Panel.PERSONAL
        )
    }

    private fun applyPanelContentSize(expanded: Boolean, keepNavigation: Boolean = false) {
        panelContent.post {
            val params = panelContent.layoutParams
            val parentView = panelContent.parent as? View
            val parentParams = parentView?.layoutParams

            val activePanel = if (::panelNavigationController.isInitialized) {
                panelNavigationController.activePanel
            } else {
                Panel.NONE
            }

            val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

            val streamBtn = findViewById<View>(R.id.btnStreamMedia)
            val bluetoothBtn = findViewById<View>(R.id.btnBluetoothMedia)
            val menuDrawerBtn = findViewById<View>(R.id.btnMapToolsDrawer)
            val toolsContainer = findViewById<View>(R.id.objectToolsContainer)
            val myLocationBtn = findViewById<View>(R.id.btnMyLocation)
            val navBar = findViewById<View>(R.id.navBar)

            val isMapOnly = activePanel == Panel.NONE
            menuDrawerBtn?.visibility = if (isMapOnly && !expanded) View.VISIBLE else View.GONE
            bluetoothBtn?.visibility = if (isMapOnly && !expanded && !isSupervisor()) View.VISIBLE else View.GONE

            if (expanded) {
                params.height = 0
                (params as? LinearLayout.LayoutParams)?.weight = 1f
                parentParams?.height = ViewGroup.LayoutParams.MATCH_PARENT
                parentView?.layoutParams = parentParams
                streamBtn?.visibility = View.GONE
                bluetoothBtn?.visibility = View.GONE
                menuDrawerBtn?.visibility = View.GONE
                toolsContainer?.visibility = View.GONE
                myLocationBtn?.visibility = View.GONE
                navBar?.visibility = if (keepNavigation) View.VISIBLE else View.GONE
            } else if (activePanel == Panel.NONE) {
                params.height = 0
                (params as? LinearLayout.LayoutParams)?.weight = 0f
                parentParams?.height = ViewGroup.LayoutParams.WRAP_CONTENT
                parentView?.layoutParams = parentParams
                streamBtn?.visibility = View.VISIBLE
                bluetoothBtn?.visibility = View.VISIBLE
                menuDrawerBtn?.visibility = View.VISIBLE
                toolsContainer?.visibility = View.VISIBLE
                myLocationBtn?.visibility = View.VISIBLE
                navBar?.visibility = View.VISIBLE
            } else {
                if (isLandscape) {
                    params.height = 0
                    (params as? LinearLayout.LayoutParams)?.weight = 1f
                    parentParams?.height = ViewGroup.LayoutParams.MATCH_PARENT
                    parentView?.layoutParams = parentParams
                    streamBtn?.visibility = View.GONE
                    bluetoothBtn?.visibility = View.GONE
                    menuDrawerBtn?.visibility = View.GONE
                    toolsContainer?.visibility = View.VISIBLE
                    myLocationBtn?.visibility = View.VISIBLE
                    navBar?.visibility = View.VISIBLE
                } else {
                    params.height = (resources.displayMetrics.heightPixels * 0.40).toInt()
                    (params as? LinearLayout.LayoutParams)?.weight = 0f
                    parentParams?.height = ViewGroup.LayoutParams.WRAP_CONTENT
                    parentView?.layoutParams = parentParams
                    streamBtn?.visibility = View.GONE
                    bluetoothBtn?.visibility = View.GONE
                    menuDrawerBtn?.visibility = View.GONE
                    toolsContainer?.visibility = View.VISIBLE
                    myLocationBtn?.visibility = View.VISIBLE
                    navBar?.visibility = View.VISIBLE
                }
            }
            panelContent.layoutParams = params
            panelContent.requestLayout()
            parentView?.let { p ->
                p.requestLayout()
                p.invalidate()
            }
        }
    }

    private fun restoreActivePanel(savedInstanceState: Bundle?) {
        val restoredPanel = savedInstanceState
            ?.getString(KEY_ACTIVE_PANEL)
            ?.let { value -> runCatching { Panel.valueOf(value) }.getOrNull() }
            ?: Panel.NONE
        panelNavigationController.showPanel(restoredPanel)
    }

    fun onMapObjectSelectedFromBridge(payloadJson: String) {
        showSelectedMeasurementDeleteButton(false)
        mapObjectsController.onMapObjectSelectedFromBridge(payloadJson)
    }

    fun onMapObjectMovedFromBridge(payloadJson: String) {
        mapObjectsController.onMapObjectMovedFromBridge(payloadJson)
    }

    fun clearSelectedMapObject() {
        showSelectedMeasurementDeleteButton(false)
        if (::mapObjectsController.isInitialized) {
            mapObjectsController.clearSelectedMapObject()
        }
    }

    override fun onDestroy() {
        unregisterReceiver(shakeAlertReceiver)
        PhoneWearListenerService.voiceCallActionHandler = null
        bluetoothController?.destroy()
        finishVoiceCall(notifyPeer = true)
        super.onDestroy()
        stopSimulation()
        stopServerConnectionMonitor()
        chatSocketManager?.disconnect()
        sedamUnitsController?.stop()
        if (!isChangingConfigurations) {
            stopEmergencyService()
            stopMediaStream(showToast = false)
        }
        stopVoiceMessageRecording(send = false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::panelNavigationController.isInitialized) {
            outState.putString(KEY_ACTIVE_PANEL, panelNavigationController.activePanel.name)
        }
    }

    // ── EmergencyMonitorService ──────────────────────────────────────────────

    private fun startServerConnectionMonitor() {
        lifecycleMonitor.start()
    }

    private fun stopServerConnectionMonitor() {
        if (::lifecycleMonitor.isInitialized) {
            lifecycleMonitor.stop()
        }
    }

    private fun setServerConnectionBanner(show: Boolean) {
        if (!::connectionBanner.isInitialized) return
        connectionBanner.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun showPttAlertBanner(
        active: Boolean,
        senderName: String,
        lat: Double? = null,
        lon: Double? = null,
        idPersonal: Int? = null,
        isOwnAlert: Boolean = false
    ) {
        if (!::pttAlertBanner.isInitialized) return
        runOnUiThread {
            pttAlertBanner.animate().cancel()
            if (active) {
                val name = senderName.trim().ifBlank { "ELEMENTO PTT" }.uppercase(Locale.getDefault())
                if (isOwnAlert) {
                    pttAlertBanner.setBackgroundResource(R.drawable.bg_ptt_alert_banner_own)
                    pttAlertBanner.text = "ALERTA PTT ENVIADA\nACTIVADA POR TI\nVER MI UBICACIÓN"
                } else {
                    pttAlertBanner.setBackgroundResource(R.drawable.bg_ptt_alert_banner)
                    pttAlertBanner.text = "ALERTA DE EMERGENCIA PTT\nACTIVADA POR $name\nVER UBICACIÓN"
                }
                pttAlertBanner.isClickable = true
                pttAlertBanner.isFocusable = true
                pttAlertBanner.setOnClickListener {
                    focusPttAlertLocation(lat, lon, idPersonal, if (isOwnAlert) "TI" else name)
                }
                showPttAlertZones(lat, lon, idPersonal)
                pttAlertBanner.alpha = 0f
                pttAlertBanner.translationY = -80f
                pttAlertBanner.visibility = View.VISIBLE
                pttAlertBanner.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(220L)
                    .start()
            } else if (pttAlertBanner.visibility == View.VISIBLE) {
                pttAlertBanner.isClickable = false
                pttAlertBanner.setOnClickListener(null)
                if (::cesiumWebController.isInitialized) {
                    cesiumWebController.evaluate("if(typeof clearPttEmergencyZones === 'function') clearPttEmergencyZones()")
                }
                pttAlertBanner.animate()
                    .alpha(0f)
                    .translationY(-80f)
                    .setDuration(180L)
                    .withEndAction {
                        pttAlertBanner.visibility = View.GONE
                        pttAlertBanner.alpha = 1f
                        pttAlertBanner.translationY = 0f
                    }
                    .start()
            }
        }
    }

    private fun showPttAlertZones(lat: Double?, lon: Double?, idPersonal: Int?) {
        if (!::cesiumWebController.isInitialized) return
        val location = validPair(lat, lon) ?: idPersonal?.let { livePersonalLocations[it] } ?: return
        cesiumWebController.evaluate(
            "if(typeof showPttEmergencyZones === 'function') showPttEmergencyZones(${location.first}, ${location.second}, ${idPersonal ?: "null"})"
        )
    }

    private fun focusPttAlertLocation(
        alertLat: Double?,
        alertLon: Double?,
        idPersonal: Int?,
        senderName: String
    ) {
        val alertLocation = validPair(alertLat, alertLon)
        val location = alertLocation ?: idPersonal?.let { livePersonalLocations[it] }
        if (location == null) {
            Toast.makeText(
                this,
                "La ubicación de $senderName todavía no está disponible.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        panelNavigationController.showPanel(Panel.NONE)
        val (latitude, longitude) = location
        if (idPersonal != null) {
            followedPersonalId = idPersonal
            cesiumWebController.followTrackingPersonal(idPersonal, latitude, longitude, zoom = 500)
        } else {
            followedPersonalId = null
            cesiumWebController.centerOnLocation(latitude, longitude, zoom = 500, follow = false)
        }
        cesiumWebController.evaluate(
            "if(typeof showPttEmergencyZones === 'function') showPttEmergencyZones($latitude, $longitude, ${idPersonal ?: "null"})"
        )
        Toast.makeText(this, "Ubicación de $senderName", Toast.LENGTH_SHORT).show()
    }

    private fun org.json.JSONObject.optNullableDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        return optDouble(key, Double.NaN).takeIf { !it.isNaN() && !it.isInfinite() }
    }

    // El supervisor no está asignado: no se valida su asignación (si no, el
    // monitor lo sacaría de la operación en la primera revisión).
    override fun getLifecycleUserId(): Int? =
        if (::currentUser.isInitialized && !currentUser.esSupervisor) currentUser.id else null

    override fun getLifecycleOperationId(): Int =
        if (::currentOperation.isInitialized) currentOperation.id else -1

    override fun getLifecycleToken(): String = AuthManager.getToken(this)

    override fun onServerConnectionChanged(isDisconnected: Boolean) {
        setServerConnectionBanner(isDisconnected)
        if (!isDisconnected && chatSocketManager?.isConnected() != true) {
            chatSocketManager?.connect()
        }
        if (!isDisconnected && ::chatController.isInitialized) {
            chatController.syncMissedMessages()
        }
    }

    override fun onAssignedOperationClosed(operation: Operation?) {
        leaveClosedOperation(operation)
    }

    private fun leaveClosedOperation(operation: Operation?) {
        stopSimulation()
        stopServerConnectionMonitor()
        chatSocketManager?.disconnect()
        sedamUnitsController?.stop()
        stopEmergencyService()
        stopMediaStream(showToast = false)

        val intent = Intent(this, OperationStatusActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("USER_ID", currentUser.id)
            putExtra("OPERATION_ID", operation?.id ?: currentOperation.id)
            putExtra("OP_ESTADO", operation?.status?.name ?: "CERRADA")
        }

        startActivity(intent)
        finish()
    }

    override fun getEmergencyOperation(): Operation = currentOperation

    override fun getEmergencyUser(): User = currentUser

    override fun getEmergencyToken(): String = AuthManager.getToken(this)

    private fun hasLocationPermission(): Boolean =
        ::emergencyServiceController.isInitialized && emergencyServiceController.hasLocationPermission()

    private fun startEmergencyService() {
        if (::emergencyServiceController.isInitialized) {
            emergencyServiceController.start()
        }
    }

    private fun stopEmergencyService() {
        if (::emergencyServiceController.isInitialized) {
            emergencyServiceController.stop()
        }
    }

    private fun requestMediaStreamForOperation() {
        mediaStreamController.requestForOperation()
    }

    private fun stopMediaStream(showToast: Boolean = true) {
        if (::mediaStreamController.isInitialized) {
            mediaStreamController.stop(showToast)
        }
    }

    override fun getMediaOperationId(): Int = currentOperation.id

    override fun getMediaToken(): String = AuthManager.getToken(this)

    override fun getMediaUser(): User = currentUser

    override fun onInvalidMediaSession() {
        goToLogin()
    }

    override fun shouldHideMediaControls(): Boolean {
        // El supervisor solo observa: no transmite cámara ni micrófono.
        if (isSupervisor()) return true
        return ::panelNavigationController.isInitialized &&
            panelNavigationController.activePanel != Panel.NONE
    }

    private fun isSupervisor(): Boolean =
        ::currentUser.isInitialized && currentUser.esSupervisor

    override fun getMapOperationId(): Int = currentOperation.id

    override fun getMapToken(): String = AuthManager.getToken(this)

    override fun getMapCurrentUser(): User = currentUser

    override fun addMapMessage(msg: ChatMessage) {
        addMessage(msg)
    }

    override fun openMapChatPanel() {
        openChatPanel()
    }

    override fun isMapChatPanelActive(): Boolean =
        isChatPanelActive()

    override fun selectMapPersonal(idPersonal: Int?) {
        selectedVehiculoId = null
        if (::cesiumWebController.isInitialized) cesiumWebController.setRouteVehicleId(null)
        if (::panelRenderer.isInitialized) {
            panelRenderer.selectPersonal(idPersonal)
            if (idPersonal != null) {
                panelRenderer.selectVehiculo(null)
                panelRenderer.selectEquipo(null)
                panelRenderer.selectDispositivo(null)
            }
        }
    }

    override fun selectMapVehiculo(idVehiculo: Int?) {
        selectedVehiculoId = idVehiculo
        if (::cesiumWebController.isInitialized) cesiumWebController.setRouteVehicleId(idVehiculo)
        if (::panelRenderer.isInitialized) {
            panelRenderer.selectVehiculo(idVehiculo)
            if (idVehiculo != null) {
                panelRenderer.selectPersonal(null)
                panelRenderer.selectEquipo(null)
                panelRenderer.selectDispositivo(null)
            }
        }
    }

    override fun selectMapEquipo(idEquipo: Int?) {
        selectedVehiculoId = null
        if (::cesiumWebController.isInitialized) cesiumWebController.setRouteVehicleId(null)
        if (::panelRenderer.isInitialized) {
            panelRenderer.selectEquipo(idEquipo)
            if (idEquipo != null) {
                panelRenderer.selectPersonal(null)
                panelRenderer.selectVehiculo(null)
                panelRenderer.selectDispositivo(null)
            }
        }
    }

    override fun selectMapDispositivo(idDispositivo: Int?) {
        selectedVehiculoId = null
        if (::cesiumWebController.isInitialized) cesiumWebController.setRouteVehicleId(null)
        if (::panelRenderer.isInitialized) {
            panelRenderer.selectDispositivo(idDispositivo)
            if (idDispositivo != null) {
                panelRenderer.selectPersonal(null)
                panelRenderer.selectVehiculo(null)
                panelRenderer.selectEquipo(null)
            }
        }
    }

    override fun getMapDataOperationId(): Int = currentOperation.id

    override fun getMapDataToken(): String = AuthManager.getToken(this)

    override fun getMapDataCurrentUserId(): Int = currentUser.id

    override fun getMapDataCurrentUserTabla(): String = currentUser.tabla

    override fun syncMapData(force: Boolean) {
        mapDataController.syncFromBackend(force = force)
    }

    override fun isMapDataCesiumReady(): Boolean = isCesiumReady

    override fun runMapDataOnUi(block: () -> Unit) {
        runOnUiThread(block)
    }

    override fun onMapDataOperationZoneChanged(lat: Double, lon: Double, zoom: Int) {
        opLat = lat
        opLon = lon
        opZoom = zoom
    }

    override fun onMapDataNavigationRoutesLoaded(routesJson: String) {
        updateSimulationRouteFromRoutesJson(routesJson)
    }

    override fun updateMapDataPersonalPanel(idPersonal: Int, lat: Double, lon: Double) {
        if (recordPersonalLocation(idPersonal, lat, lon)) {
            panelRenderer.updatePersonalLocation(idPersonal, lat, lon)
            refreshEquipmentLocationsFromAssignments()
        }
    }

    override fun updateMapDataVehiculoPanel(idVehiculo: Int, lat: Double, lon: Double) {
        if (recordVehiculoLocation(idVehiculo, lat, lon)) {
            panelRenderer.updateVehiculoLocation(idVehiculo, lat, lon)
            refreshEquipmentLocationsFromAssignments()
        }
    }

    override fun updateMapDataEquipoPanel(idEquipo: Int, lat: Double, lon: Double) {
        if (recordEquipoLocation(idEquipo, lat, lon)) {
            panelRenderer.updateEquipoLocation(idEquipo, lat, lon)
        }
    }

    override fun updateMapDataDispositivoPanel(
        idDispositivo: Int,
        lat: Double,
        lon: Double,
        numeroSerie: String,
        imei: String
    ) {
        val dispositivo = dispositivosList.firstOrNull { it.idDispositivo == idDispositivo }
        if (dispositivo != null && !matchesDispositivoIdentity(dispositivo, numeroSerie, imei)) return
        if (recordDispositivoLocation(idDispositivo, lat, lon)) {
            panelRenderer.updateDispositivoLocation(idDispositivo, lat, lon, numeroSerie, imei)
            refreshEquipmentLocationsFromAssignments()
        }
    }

    override fun loadMapDataDrawings(replace: Boolean) {
        loadDrawingsFromBackend(replace)
    }

    override fun onMapDataError(message: String) {
        addMessage(ChatMessage(user = "Sistema", text = message, type = MessageType.SYSTEM))
    }

    override fun getSocketOperationId(): Int = currentOperation.id

    override fun getSocketUserId(): Int = currentUser.id

    override fun getSocketToken(): String = AuthManager.getToken(this)

    override fun getSocketDeviceId(): Int? = currentUser.idDispositivo

    override fun getSocketDeviceSerial(): String? =
        currentUser.idDispositivo
            ?.let { id -> dispositivosList.firstOrNull { it.idDispositivo == id } }
            ?.numeroSerie
            ?.takeIf { it.isNotBlank() }

    override fun getSocketDeviceImei(): String? =
        currentUser.idDispositivo
            ?.let { id -> dispositivosList.firstOrNull { it.idDispositivo == id } }
            ?.imei
            ?.takeIf { it.isNotBlank() }

    override fun getSocketUserRole(): String = currentUser.rol.name

    override fun getSocketUserName(): String = currentUser.nombreCompleto

    override fun getSocketLastKnownLat(): Double? = lastKnownLat

    override fun getSocketLastKnownLon(): Double? = lastKnownLon

    override fun isSocketCesiumReady(): Boolean = isCesiumReady

    override fun runSocketOnUi(block: () -> Unit) {
        runOnUiThread(block)
    }

    override fun onSocketNewMessage(item: JSONObject) {
        chatController.addMessageFromJson(item)
    }

    override fun onSocketRemoteRouteCreated(routeJson: String, route: JSONObject) {
        updateSimulationRouteFromRouteJson(routeJson)
        mapDataController.onRemoteRouteCreated(routeJson, route)
    }

    override fun onSocketRemoteRouteDeleted(idRoute: Int) {
        if (idRoute == -1) return
        handleSimulationRouteDeleted(idRoute)
        cesiumWebController.evaluate("if(typeof removeRemoteRoute === 'function') removeRemoteRoute($idRoute)")
    }

    override fun onSocketTacticalRouteCreated(route: JSONObject) {
        mapDataController.onTacticalRouteCreated(route)
    }

    override fun onSocketTacticalRouteDeleted(idRoute: Int) {
        if (idRoute > 0 && isCesiumReady) {
            cesiumWebController.removeTacticalRouteFromMap(idRoute)
        }
    }

    override fun onSocketTrackingPersonal(id: Int, lat: Double, lon: Double, label: String, rumboGrados: Double?, speed: Double?) {
        val index = personalList.indexOfFirst { it.idPersonal == id }
        if (index != -1) {
            val person = personalList[index]
            personalList[index] = person.copy(
                lat = lat,
                lon = lon,
                rumboGrados = rumboGrados ?: person.rumboGrados,
                velocidadKmh = speed ?: person.velocidadKmh,
                ultimaActualizacion = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(java.util.Date())
            )
            if (personalInfoPopup?.isShowing == true && selectedPersonalInfoId == id) {
                showMapPersonalInfo(
                    id,
                    null,
                    lastPersonalCoordinates.first,
                    lastPersonalCoordinates.second,
                    lastPersonalViewport.first,
                    lastPersonalViewport.second
                )
            }
        }

        val person = personalList.firstOrNull { it.idPersonal == id }
        val meta = JSONObject()
            .put("rol", person?.rol ?: "")
            .put("nombre", person?.nombre ?: label)
            .put("apellido", person?.apellido ?: "")
            .put("apodo", person?.apodo ?: label)
            .put("puesto", person?.puesto ?: "")
            .put("grupoNombre", person?.grupoNombre ?: "")
            .put("grupoApodo", person?.grupoApodo ?: "")
            .put("cetNombre", person?.cetNombre ?: "")
            .apply { (rumboGrados ?: person?.rumboGrados)?.takeIf { !it.isNaN() && !it.isInfinite() }?.let { put("rumbo_grados", it) } }
            .apply { speed?.takeIf { !it.isNaN() && !it.isInfinite() }?.let { put("velocidad", it) } }
        cesiumWebController.evaluate(
            "if(typeof updateTrackingPersonal === 'function') updateTrackingPersonal($id, $lat, $lon, '${jsString(label)}', ${meta})"
        )
        if (recordPersonalLocation(id, lat, lon)) {
            panelRenderer.updatePersonalLocation(id, lat, lon)
            refreshEquipmentLocationsFromAssignments()
        }
    }

    override fun onSocketSignosVitalesPersonal(
        idPersonal: Int,
        fc: Int?,
        baro: Double?,
        battery: Double?
    ) {
        val index = personalList.indexOfFirst { it.idPersonal == idPersonal }
        if (index != -1) {
            val person = personalList[index]
            personalList[index] = person.copy(
                frecuenciaCardiacaBpm = fc ?: person.frecuenciaCardiacaBpm,
                presionBarometricaHpa = baro ?: person.presionBarometricaHpa,
                bateriaPct = battery ?: person.bateriaPct,
                ultimaActualizacion = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(java.util.Date())
            )
            if (personalInfoPopup?.isShowing == true && selectedPersonalInfoId == idPersonal) {
                showMapPersonalInfo(
                    idPersonal,
                    null,
                    lastPersonalCoordinates.first,
                    lastPersonalCoordinates.second,
                    lastPersonalViewport.first,
                    lastPersonalViewport.second
                )
            }
        }
    }

    override fun onSocketTrackingVehicle(id: Int, lat: Double, lon: Double, label: String, rumboGrados: Double?, speed: Double?) {
        val vehiculo = vehiculosList.firstOrNull { it.idVehiculo == id }
        val meta = JSONObject()
            .put("tipo", vehiculo?.tipo ?: "")
            .put("nombre", vehiculo?.nombre ?: label)
            .put("alias", vehiculo?.alias ?: label)
            .put("codigo_interno", vehiculo?.codigoInterno ?: "")
            .put("detalle", vehiculo?.detalle ?: "")
            .apply { (rumboGrados ?: vehiculo?.rumboGrados)?.takeIf { !it.isNaN() && !it.isInfinite() }?.let { put("rumbo_grados", it) } }
            .apply { speed?.takeIf { !it.isNaN() && !it.isInfinite() }?.let { put("velocidad", it) } }
        cesiumWebController.evaluate(
            "if(typeof updateTrackingVehiculo === 'function') updateTrackingVehiculo($id, $lat, $lon, '${jsString(label)}', ${meta})"
        )
        if (recordVehiculoLocation(id, lat, lon)) {
            panelRenderer.updateVehiculoLocation(id, lat, lon)
            refreshEquipmentLocationsFromAssignments()
        }
    }

    override fun onSocketTrackingEquipo(id: Int, lat: Double, lon: Double, label: String, rumboGrados: Double?) {
        val equipo = equiposList.firstOrNull { it.idEquipo == id }
        val meta = JSONObject()
            .put("categoria", equipo?.categoria ?: "")
            .put("tipo_equipo", equipo?.tipoEquipo ?: "")
            .put("nombre", equipo?.nombre ?: label)
            .put("numero_serie", equipo?.numeroSerie ?: "")
            .apply { (rumboGrados ?: equipo?.rumboGrados)?.let { put("rumbo_grados", it) } }
        cesiumWebController.evaluate(
            "if(typeof updateTrackingEquipo === 'function') updateTrackingEquipo($id, $lat, $lon, '${jsString(label)}', ${meta})"
        )
        if (recordEquipoLocation(id, lat, lon)) {
            panelRenderer.updateEquipoLocation(id, lat, lon)
        }
    }

    override fun onSocketTrackingDispositivo(
        id: Int,
        lat: Double,
        lon: Double,
        label: String,
        numeroSerie: String?,
        imei: String?,
        rumboGrados: Double?
    ) {
        val dispositivo = dispositivosList.firstOrNull { it.idDispositivo == id }
        if (dispositivo != null && !matchesDispositivoIdentity(dispositivo, numeroSerie, imei)) return
        val meta = JSONObject()
            .put("tipo", dispositivo?.tipo ?: "")
            .put("marca", dispositivo?.marca ?: "")
            .put("modelo", dispositivo?.modelo ?: "")
            .put("numero_serie", numeroSerie ?: dispositivo?.numeroSerie ?: "")
            .put("imei", imei ?: dispositivo?.imei ?: "")
            .apply { (rumboGrados ?: dispositivo?.rumboGrados)?.let { put("rumbo_grados", it) } }
        cesiumWebController.evaluate(
            "if(typeof updateTrackingDispositivo === 'function') updateTrackingDispositivo($id, $lat, $lon, '${jsString(label)}', ${meta})"
        )
        if (recordDispositivoLocation(id, lat, lon)) {
            panelRenderer.updateDispositivoLocation(id, lat, lon, numeroSerie, imei)
            refreshEquipmentLocationsFromAssignments()
        }
    }

    override fun onSocketPoiCreated(
        idPoi: Int,
        lat: Double,
        lon: Double,
        nombre: String,
        tipo: String,
        color: String,
        iconoSrc: String?,
        sidc: String?,
        visibility: String,
        creatorType: String,
        creatorUserId: Int?,
        creatorPersonalId: Int?,
        creatorLabel: String,
        creatorRank: String,
        editorLabel: String,
        velocidadKmh: Double?,
        rumboGrados: Double?
    ) {
        mapDataController.onPoiCreated(
            idPoi, lat, lon, nombre, tipo, color, iconoSrc, sidc,
            visibility, creatorType, creatorUserId, creatorPersonalId,
            editorLabel = editorLabel,
            creatorLabel = creatorLabel,
            creatorRank = creatorRank,
            velocidadKmh = velocidadKmh,
            rumboGrados = rumboGrados
        )
    }

    override fun onSocketPoiDeleted(idPoi: Int) {
        if (idPoi > 0 && isCesiumReady) {
            cesiumWebController.removePoiFromMap(idPoi)
        }
    }

    override fun onSocketAreaPolygonCreated(
        idArea: Int,
        nombre: String,
        pointsJson: String,
        color: String,
        opacity: Double,
        outlineWidth: Double
    ) {
        mapDataController.onAreaPolygonCreated(idArea, nombre, pointsJson, color, opacity, outlineWidth)
    }

    override fun onSocketCoverageCircleCreated(
        idArea: Int,
        centerLat: Double,
        centerLon: Double,
        radiusM: Double,
        nombre: String,
        color: String,
        opacity: Double,
        outlineWidth: Double
    ) {
        mapDataController.onCoverageCircleCreated(idArea, centerLat, centerLon, radiusM, nombre, color, opacity, outlineWidth)
    }

    override fun onSocketAreaDeleted(idArea: Int) {
        if (idArea > 0 && isCesiumReady) {
            cesiumWebController.removeAreaFromMap(idArea)
        }
    }

    override fun onSocketStructureCreated(
        idMarca: Int,
        lat: Double,
        lon: Double,
        nombre: String,
        tipoEstructura: String
    ) {
        mapDataController.onStructureCreated(idMarca, lat, lon, nombre, tipoEstructura)
    }

    override fun onSocketStructureDeleted(idMarca: Int) {
        if (idMarca > 0 && isCesiumReady) {
            cesiumWebController.removeStructureFromMap(idMarca)
        }
    }

    override fun onSocketDrawingCreated(dibujo: JSONObject) {
        val idDibujo = dibujo.optInt("id_dibujo", -1)
        if (idDibujo <= 0 || mapObjectsController.hasDrawingBackendId(idDibujo)) return

        val puntos = dibujo.optJSONArray("puntos") ?: JSONArray()
        val coords = JSONArray()
        for (i in 0 until puntos.length()) {
            val p = puntos.optJSONObject(i) ?: continue
            coords.put(JSONObject().put("lat", p.optDouble("lat")).put("lng", p.optDouble("lng")))
        }
        if (coords.length() < 2) return

        val draw = JSONObject()
            .put("id_dibujo", idDibujo)
            .put("color", dibujo.optString("color", "#00ffa6"))
            .put("grosor", dibujo.optDouble("grosor", 4.0))
            .put("coords", coords)
        if (isCesiumReady) cesiumWebController.loadDrawings(JSONArray().put(draw).toString())
    }

    override fun onSocketDrawingDeleted(idDibujo: Int) {
        if (idDibujo > 0 && isCesiumReady) {
            cesiumWebController.removeDrawingFromMap(idDibujo)
        }
    }

    override fun onSocketGridUpdated(grid: JSONObject) {
        mapDataController.onOperationGridUpdated(grid)
    }

    override fun onSocketGridDeleted() {
        mapDataController.onOperationGridDeleted()
    }

    override fun onSocketMgrsToggled(active: Boolean) {
        isMgrsActive = active
        if (::cesiumWebController.isInitialized) {
            cesiumWebController.evaluate("(function(){ if(typeof toggleMgrsGrid==='function') toggleMgrsGrid($active); })();")
        }
    }

    override fun onSocketGeoMsgCreated(idGeoMsg: Int, lat: Double, lon: Double, text: String, author: String, isPublic: Boolean, ownerId: Int) {
        if (idGeoMsg > 0) {
            geoMessagesById[idGeoMsg] = GeoMsgState(lat, lon, text, author, isPublic, ownerId)
        }
        if (idGeoMsg > 0 && isCesiumReady) {
            cesiumWebController.addGeoMsgToMap(idGeoMsg, lat, lon, text, author, isPublic, ownerId)
        }
    }

    override fun onSocketGeoMsgDeleted(idGeoMsg: Int) {
        geoMessagesById.remove(idGeoMsg)
        if (idGeoMsg > 0 && isCesiumReady) {
            cesiumWebController.removeGeoMsgFromMap(idGeoMsg)
        }
    }

    override fun onSocketGeoMsgUpdated(idGeoMsg: Int, lat: Double, lon: Double, text: String, author: String, isPublic: Boolean, ownerId: Int) {
        if (idGeoMsg > 0 && text.isNotBlank()) {
            geoMessagesById[idGeoMsg] = GeoMsgState(lat, lon, text, author, isPublic, ownerId)
            if (isCesiumReady) cesiumWebController.addGeoMsgToMap(idGeoMsg, lat, lon, text, author, isPublic, ownerId)
        }
    }

    override fun onSocketConnected() {
        setServerConnectionBanner(false)
        syncMapStateFromBackend()
    }

    override fun onSocketDisconnected() {
        setServerConnectionBanner(true)
    }

    override fun onSocketEmergencyAlert(event: String, data: JSONObject) {
        val senderId = data.optInt("id_personal", -1)
        if (::currentUser.isInitialized && senderId > 0 && senderId == currentUser.id) return

        val source = data.optString("source", "AGITAR_RELOJ").uppercase()
        val isLifeLine = event == "wear_alert_update" && source.contains("LINEA_DE_VIDA")
        val sender = data.optString("sender_name", "Personal operativo").trim()
            .ifBlank { "Personal operativo" }
        val deviceLabel = formatEmergencyDeviceLabel(
            data.optString("device_label", "SMARTWATCH").trim().ifBlank { "SMARTWATCH" }
        )
        val lat = data.optDouble("lat", Double.NaN)
        val lon = data.optDouble("lon", Double.NaN)
        val locationLine = if (lat.isFinite() && lon.isFinite()) "\nUBICACION: $lat, $lon" else ""
        val heartRate = data.optDouble("heart_rate_bpm", Double.NaN)
        val text = if (isLifeLine) {
            buildString {
                append("EMERGENCIA LINEA DE VIDA")
                if (heartRate.isFinite()) append("\nFRECUENCIA CARDIACA: ${heartRate.toInt()} bpm")
                append(locationLine)
            }
        } else {
            "ALERTA DESDE ${deviceLabel.uppercase()}" + locationLine
        }
        val timestamp = data.optString("timestamp", "")
        val message = ChatMessage(
            id = (timestamp.ifBlank { System.currentTimeMillis().toString() } + senderId + event).hashCode(),
            idPersonal = senderId.takeIf { it > 0 },
            user = sender,
            text = text,
            type = MessageType.ALERT,
            isMine = false,
            sentAtLabel = formatEmergencyAlertTime(timestamp)
        )

        emergencyInbox.add(0, message)
        if (emergencyInbox.size > 100) emergencyInbox.removeAt(emergencyInbox.lastIndex)
        emergencyUnreadCount++
        updateEmergencyInboxBadge()
        showDirectedAlertBanner(message)
        if (::emergencyVisualAlertController.isInitialized) emergencyVisualAlertController.flashScreen()
        if (::cesiumWebController.isInitialized) {
            if (lat.isFinite() && lon.isFinite()) {
                cesiumWebController.pulseIncomingEmergencyAtLocation(senderId, lat, lon)
            } else if (senderId > 0) {
                cesiumWebController.pulseIncomingEmergencyPersonal(senderId)
            }
        }
        if (::chatNotificationController.isInitialized && ::currentOperation.isInitialized) {
            chatNotificationController.showNewMessage(message, currentOperation.nombre)
        }
        Handler(Looper.getMainLooper()).postDelayed({ archiveDirectedAlert(message) }, 7_000L)
    }

    private fun updateEmergencyInboxBadge() {
        if (!::emergencyInboxBadge.isInitialized) return
        val hasUnreadEmergencies = emergencyUnreadCount > 0
        emergencyInboxBadge.visibility = if (hasUnreadEmergencies) View.VISIBLE else View.GONE
        emergencyInboxBadge.text = if (emergencyUnreadCount > 99) "99+" else emergencyUnreadCount.toString()
        if (::btnEmergencyInbox.isInitialized) {
            btnEmergencyInbox.backgroundTintList = if (hasUnreadEmergencies) {
                ColorStateList.valueOf(Color.parseColor("#B3D90429"))
            } else {
                null
            }
        }
    }

    private fun formatEmergencyAlertTime(timestamp: String): String {
        val date = if (timestamp.isBlank()) {
            java.util.Date()
        } else {
            trackingTimestampFormats.firstNotNullOfOrNull { format ->
                runCatching { format.parse(timestamp) }.getOrNull()
            } ?: java.util.Date()
        }
        val locale = Locale("es", "MX")
        return SimpleDateFormat("hh:mm a", locale)
            .format(date)
            .lowercase(locale)
            .replace("a. m.", "a.m.")
            .replace("p. m.", "p.m.")
    }

    private fun archiveDirectedAlert(message: ChatMessage) {
        if (!::directedAlertStack.isInitialized) return
        val key = message.id?.toString()
            ?: "${message.idPersonal ?: message.user}-${message.text.hashCode()}"
        activeDirectedAlerts.remove(key)?.let { (_, card) -> directedAlertStack.removeView(card) }
    }

    private fun showEmergencyInboxDialog() {
        emergencyUnreadCount = 0
        updateEmergencyInboxBadge()
        lateinit var dialog: AlertDialog

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.parseColor("#D9141B2A"))
                setStroke(dp(1), Color.parseColor("#66FFFFFF"))
            }
        }

        panel.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_emergency_alert)
                contentDescription = null
            }, LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                marginEnd = dp(8)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Alertas recibidas"
                setTextColor(Color.WHITE)
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@MainActivity).apply {
                text = "×"
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 25f
                typeface = Typeface.DEFAULT_BOLD
                contentDescription = "Cerrar alertas"
                isClickable = true
                isFocusable = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#26FFFFFF"))
                    setStroke(dp(1), Color.parseColor("#55FFFFFF"))
                }
                setOnClickListener { dialog.dismiss() }
            }, LinearLayout.LayoutParams(dp(36), dp(36)))
        })
        panel.addView(TextView(this).apply {
            text = "Desliza una alerta a la izquierda para eliminarla"
            setTextColor(Color.parseColor("#BFD4E4"))
            textSize = 11f
            setPadding(0, dp(4), 0, dp(14))
        })

        val emptyView = TextView(this).apply {
            text = "No hay alertas recibidas."
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#D7E3F4"))
            textSize = 14f
            setPadding(dp(8), dp(48), dp(8), dp(48))
            visibility = if (emergencyInbox.isEmpty()) View.VISIBLE else View.GONE
        }

        val recycler = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            setPadding(0, 0, 0, dp(4))
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(430)
            )
        }

        val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val card = LinearLayout(parent.context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(12), dp(12), dp(10), dp(12))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(13).toFloat()
                        setColor(Color.parseColor("#A6C30D3C"))
                        setStroke(dp(1), Color.parseColor("#B3FB7185"))
                    }
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(10) }

                    addView(ImageView(parent.context).apply {
                        setImageResource(R.drawable.ic_alert_dot)
                        contentDescription = null
                    }, LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                        marginEnd = dp(10)
                    })

                    addView(LinearLayout(parent.context).apply {
                        orientation = LinearLayout.VERTICAL

                        addView(TextView(parent.context).apply {
                            setTextColor(Color.WHITE)
                            textSize = 12f
                            setLineSpacing(dp(2).toFloat(), 1f)
                        }, LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ))

                        addView(LinearLayout(parent.context).apply {
                            gravity = Gravity.CENTER_VERTICAL
                            visibility = View.GONE

                            addView(ImageView(parent.context).apply {
                                setImageResource(R.drawable.ic_attach_location)
                                contentDescription = "Ubicacion de la alerta"
                            }, LinearLayout.LayoutParams(dp(16), dp(16)).apply {
                                marginEnd = dp(5)
                            })
                            addView(TextView(parent.context).apply {
                                setTextColor(Color.parseColor("#DCEBFA"))
                                textSize = 11f
                            }, LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ))
                            addView(ImageButton(parent.context).apply {
                                setImageResource(R.drawable.ic_copy_coordinates)
                                background = null
                                contentDescription = "Copiar coordenadas"
                                scaleType = ImageView.ScaleType.CENTER
                                setPadding(dp(4), dp(4), dp(4), dp(4))
                            }, LinearLayout.LayoutParams(dp(28), dp(28)).apply {
                                marginStart = dp(4)
                            })
                        }, LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(3) })
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

                    addView(ImageButton(parent.context).apply {
                        setImageResource(R.drawable.ic_location_pin_alert)
                        background = ContextCompat.getDrawable(parent.context, R.drawable.bg_alert_location_button)
                        contentDescription = "Ver ubicacion de la alerta"
                        scaleType = ImageView.ScaleType.CENTER_INSIDE
                        setPadding(dp(9), dp(9), dp(9), dp(9))
                    }, LinearLayout.LayoutParams(dp(38), dp(38)).apply {
                        marginStart = dp(8)
                    })
                }
                return object : RecyclerView.ViewHolder(card) {}
            }

            override fun getItemCount(): Int = emergencyInbox.size

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val alert = emergencyInbox[position]
                val card = holder.itemView as LinearLayout
                val isLifeLine = Regex("LINEA\\s+DE\\s+VIDA", RegexOption.IGNORE_CASE)
                    .containsMatchIn(alert.text)
                (card.getChildAt(0) as ImageView).setImageResource(
                    if (isLifeLine) R.drawable.ic_lifeline_alert else R.drawable.ic_alert_dot
                )
                val details = card.getChildAt(1) as LinearLayout
                (details.getChildAt(0) as TextView).text = emergencyInboxSummary(alert)
                val coordinatesRow = details.getChildAt(1) as LinearLayout
                val location = emergencyLocationFromText(alert.text)
                coordinatesRow.visibility = if (location != null) View.VISIBLE else View.GONE
                if (location != null) {
                    val coordinates = String.format(Locale.US, "%.6f, %.6f", location.first, location.second)
                    (coordinatesRow.getChildAt(1) as TextView).text = coordinates
                    (coordinatesRow.getChildAt(2) as ImageButton).setOnClickListener {
                        val clipboard = getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                            as android.content.ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Coordenadas", coordinates))
                        Toast.makeText(this@MainActivity, "Coordenadas copiadas", Toast.LENGTH_SHORT).show()
                    }
                }
                val locationButton = card.getChildAt(2) as ImageButton
                locationButton.visibility = if (location != null) View.VISIBLE else View.INVISIBLE
                locationButton.setOnClickListener {
                    if (location != null && ::cesiumWebController.isInitialized) {
                        cesiumWebController.centerOnLocation(location.first, location.second, zoom = 1_200)
                        cesiumWebController.pulseEmergencyAtLocation(
                            alert.idPersonal ?: -1,
                            location.first,
                            location.second
                        )
                        dialog.dismiss()
                    }
                }
                card.apply {
                    setOnClickListener {
                        showDirectedAlertBanner(alert)
                        Handler(Looper.getMainLooper()).postDelayed({ archiveDirectedAlert(alert) }, 7_000L)
                    }
                }
            }
        }
        recycler.adapter = adapter

        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
            private val deletePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = dp(12).toFloat()
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.RIGHT
            }
            private val deleteBackground = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E6DC2626")
            }

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.bindingAdapterPosition
                if (position !in emergencyInbox.indices) return
                val removed = emergencyInbox.removeAt(position)
                archiveDirectedAlert(removed)
                clearDirectedEmergencyPulse(removed)
                adapter.notifyItemRemoved(position)
                emptyView.visibility = if (emergencyInbox.isEmpty()) View.VISIBLE else View.GONE
            }

            override fun onChildDraw(
                canvas: Canvas,
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean
            ) {
                val item = viewHolder.itemView
                if (dX < 0f) {
                    canvas.drawRoundRect(
                        item.right.toFloat() + dX,
                        item.top.toFloat(),
                        item.right.toFloat(),
                        item.bottom.toFloat(),
                        dp(13).toFloat(),
                        dp(13).toFloat(),
                        deleteBackground
                    )
                    val baseline = item.top + (item.height - (deletePaint.descent() + deletePaint.ascent())) / 2f
                    canvas.drawText("ELIMINAR", item.right - dp(16).toFloat(), baseline, deletePaint)
                }
                super.onChildDraw(canvas, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
            }
        }).attachToRecyclerView(recycler)

        panel.addView(FrameLayout(this).apply {
            addView(recycler)
            addView(emptyView, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ))
        }, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            dp(430)
        ))

        dialog = AlertDialog.Builder(this)
            .setView(panel)
            .create()
        dialog.setOnShowListener {
            dialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setDimAmount(0.45f)
                addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        }
        dialog.show()
    }

    private fun emergencyInboxSummary(alert: ChatMessage): String {
        val content = alert.text
        val isLifeLine = Regex("LINEA\\s+DE\\s+VIDA", RegexOption.IGNORE_CASE).containsMatchIn(content)
        val device = Regex(
            "^ALERTA\\s+DESDE\\s+(.+)$",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
        ).find(content)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        fun vital(label: String): String = Regex(
            "^${Regex.escape(label)}\\s*:\\s*(.+)$",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
        ).find(content)?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { "--" }
        val heartRate = vital("FRECUENCIA CARDIACA")
        val oxygen = vital("OXIGENO EN SANGRE")
        val respiration = vital("FRECUENCIA RESPIRATORIA")
        val temperature = vital("TEMPERATURA CORPORAL")
        val bloodPressure = vital("PRESION ARTERIAL")
        val location = emergencyLocationFromText(content)
        val senderRecord = alert.idPersonal?.let { senderId ->
            personalList.firstOrNull { it.idPersonal == senderId }
        }
        val senderName = senderRecord?.let { person ->
            listOf(person.nombre, person.apellido)
                .joinToString(" ") { it.trim() }
                .ifBlank { person.apodo.trim() }
        }?.takeIf { it.isNotBlank() } ?: alertSenderName(alert.user)
        val senderRank = abbreviateRank(senderRecord?.puesto.orEmpty())
            .ifBlank { alertSenderRank(alert.user) }
        val senderWithRank = listOf(senderRank, senderName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "Personal" }
        return buildString {
            append(if (isLifeLine) "EMERGENCIA" else "ALERTA")
            alert.sentAtLabel?.takeIf { it.isNotBlank() }?.let { append("   ·   $it") }
            if (!isLifeLine && device.isNotBlank()) {
                // El servidor separa tipo y modelo con "|". En líneas distintas se leen
                // como dos datos, no como un nombre pegado.
                append("\n")
                append(formatEmergencyDeviceLabel(device))
            }
            append("\n${senderWithRank.uppercase()}")
            if (isLifeLine) {
                append("\nFC: $heartRate   ·   SpO2: $oxygen   ·   Resp.: $respiration")
                append("\nTemp.: $temperature   ·   PA: $bloodPressure")
            }
        }
    }

    /** Mantiene tipo y modelo legibles en las alertas: SMARTWATCH | SAMSUNG SM-L500. */
    private fun formatEmergencyDeviceLabel(label: String): String {
        val parts = label.split('|').map { it.trim() }.filter { it.isNotBlank() }
        val normalized = if (parts.size > 1) {
            // Sólo se separa el tipo del resto de los datos del reloj.
            "${parts.first()} | ${parts.drop(1).joinToString(" ")}"
        } else {
            label.trim()
        }
        return normalized.replace(
            Regex("^(SMARTWATCH)\\s+(.+)$", RegexOption.IGNORE_CASE),
            "$1 | $2"
        )
    }

    override fun addMessage(msg: ChatMessage) {
        chatController.addMessage(msg)
    }

    override fun openChatPanel() {
        panelNavigationController.showPanel(Panel.CHAT)
    }

    override fun selectPersonalOnMap(idPersonal: Int, lat: Double, lon: Double, label: String) {
        if (!isValidTrackingLocation(lat, lon)) {
            Toast.makeText(this, "$label sin ubicacion activa.", Toast.LENGTH_SHORT).show()
            return
        }
        followedPersonalId = idPersonal
        panelRenderer.selectPersonal(idPersonal)
        panelRenderer.selectVehiculo(null)
        panelRenderer.selectEquipo(null)
        panelRenderer.selectDispositivo(null)
        if (::currentUser.isInitialized && idPersonal == currentUser.id) {
            cesiumWebController.selectTrackingPersonal(idPersonal)
            cesiumWebController.centerOnLocation(lat, lon, zoom = 500, follow = true)
        } else {
            cesiumWebController.followTrackingPersonal(idPersonal, lat, lon, zoom = 500)
        }
        showMapPersonalInfo(idPersonal, label, null, null, null, null)
    }

    override fun selectVehiculoOnMap(idVehiculo: Int, lat: Double?, lon: Double?, label: String) {
        if (lat == null || lon == null || !isValidTrackingLocation(lat, lon)) {
            Toast.makeText(this, "$label sin ubicacion activa.", Toast.LENGTH_SHORT).show()
            return
        }
        followedPersonalId = null
        panelRenderer.selectPersonal(null)
        panelRenderer.selectVehiculo(idVehiculo)
        panelRenderer.selectEquipo(null)
        panelRenderer.selectDispositivo(null)
        cesiumWebController.followTrackingVehiculo(idVehiculo, lat, lon, zoom = 500)
        showMapVehiculoInfo(idVehiculo, null, null, null, null)
    }

    /** Lleva el mapa hasta el vehículo (cierra el panel) sin abrir el cuadro de información. */
    override fun focusVehiculoOnMap(idVehiculo: Int, lat: Double?, lon: Double?, label: String) {
        if (lat == null || lon == null || !isValidTrackingLocation(lat, lon)) {
            Toast.makeText(this, "$label sin ubicacion activa.", Toast.LENGTH_SHORT).show()
            return
        }
        followedPersonalId = null
        panelRenderer.selectPersonal(null)
        panelRenderer.selectVehiculo(idVehiculo)
        panelRenderer.selectEquipo(null)
        panelRenderer.selectDispositivo(null)
        cesiumWebController.followTrackingVehiculo(idVehiculo, lat, lon, zoom = 500)
        panelNavigationController.showPanel(PanelNavigationController.Panel.NONE)
    }

    override fun focusEquipoOnMap(idEquipo: Int, lat: Double?, lon: Double?, label: String) {
        if (lat == null || lon == null || !isValidTrackingLocation(lat, lon)) {
            Toast.makeText(this, "$label sin ubicacion activa.", Toast.LENGTH_SHORT).show()
            return
        }
        followedPersonalId = null
        panelRenderer.selectPersonal(null)
        panelRenderer.selectVehiculo(null)
        panelRenderer.selectEquipo(idEquipo)
        panelRenderer.selectDispositivo(null)
        cesiumWebController.followTrackingEquipo(idEquipo, lat, lon, zoom = 500)
        panelNavigationController.showPanel(PanelNavigationController.Panel.NONE)
    }

    override fun focusDispositivoOnMap(idDispositivo: Int, lat: Double?, lon: Double?, label: String) {
        if (lat == null || lon == null || !isValidTrackingLocation(lat, lon)) {
            Toast.makeText(this, "$label sin ubicacion activa.", Toast.LENGTH_SHORT).show()
            return
        }
        followedPersonalId = null
        panelRenderer.selectPersonal(null)
        panelRenderer.selectVehiculo(null)
        panelRenderer.selectEquipo(null)
        panelRenderer.selectDispositivo(idDispositivo)
        cesiumWebController.followTrackingDispositivo(idDispositivo, lat, lon, zoom = 500, label = label)
        panelNavigationController.showPanel(PanelNavigationController.Panel.NONE)
    }

    override fun selectEquipoOnMap(idEquipo: Int, lat: Double?, lon: Double?, label: String) {
        if (lat == null || lon == null || !isValidTrackingLocation(lat, lon)) {
            Toast.makeText(this, "$label sin ubicacion activa.", Toast.LENGTH_SHORT).show()
            return
        }
        followedPersonalId = null
        panelRenderer.selectPersonal(null)
        panelRenderer.selectVehiculo(null)
        panelRenderer.selectEquipo(idEquipo)
        panelRenderer.selectDispositivo(null)
        cesiumWebController.followTrackingEquipo(idEquipo, lat, lon, zoom = 500)
        showMapEquipoInfo(idEquipo, null, null, null, null)
    }

    override fun selectDispositivoOnMap(idDispositivo: Int, lat: Double?, lon: Double?, label: String) {
        if (lat == null || lon == null || !isValidTrackingLocation(lat, lon)) {
            Toast.makeText(this, "$label sin ubicacion activa.", Toast.LENGTH_SHORT).show()
            return
        }
        followedPersonalId = null
        panelRenderer.selectPersonal(null)
        panelRenderer.selectVehiculo(null)
        panelRenderer.selectEquipo(null)
        panelRenderer.selectDispositivo(idDispositivo)
        cesiumWebController.followTrackingDispositivo(idDispositivo, lat, lon, zoom = 500, label = label)
    }

    override fun selectPoiOnMap(idPoi: Int, lat: Double, lon: Double, label: String) {
        if (!isValidTrackingLocation(lat, lon)) {
            Toast.makeText(this, "$label sin ubicacion valida.", Toast.LENGTH_SHORT).show()
            return
        }
        followedPersonalId = null
        // Sale de Recursos y muestra el mapa antes de centrar en el punto.
        panelNavigationController.showPanel(Panel.NONE)
        cesiumWebController.focusPoi(idPoi, lat, lon, zoom = 500)
        Toast.makeText(this, "Centrando en $label", Toast.LENGTH_SHORT).show()
    }

    override fun deletePoi(idPoi: Int, label: String) {
        val operationId = currentOperation.id
        if (operationId <= 0 || idPoi <= 0) return

        val content = layoutInflater.inflate(R.layout.dialog_confirm_delete, null, false)
        content.findViewById<TextView>(R.id.tvDeleteLabel).text = label
        val dialog = AlertDialog.Builder(this).setView(content).create()

        content.findViewById<TextView>(R.id.btnCancelDelete).setOnClickListener { dialog.dismiss() }
        content.findViewById<TextView>(R.id.btnConfirmDelete).setOnClickListener {
            dialog.dismiss()
            mapObjectsController.deletePoiById(idPoi, label)
            mapDataController.removePoi(idPoi)
            inflateResourcesPanel()
        }

        dialog.setOnShowListener {
            dialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                attributes = attributes.apply { dimAmount = 0.72f }
                val widthRatio = if (
                    resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                ) 0.56f else 0.90f
                setLayout(
                    (resources.displayMetrics.widthPixels * widthRatio).toInt(),
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
        }
        dialog.show()
    }

    /** Confirmación con el mismo diseño oscuro del diálogo de eliminar. */
    private fun showStyledConfirm(
        title: String,
        highlight: String,
        message: String,
        confirmText: String,
        cancelText: String = "Cancelar",
        onConfirm: () -> Unit
    ) {
        val content = layoutInflater.inflate(R.layout.dialog_confirm_delete, null, false)
        content.findViewById<TextView>(R.id.tvDeleteTitle).text = title
        content.findViewById<TextView>(R.id.tvDeleteLabel).text = highlight
        content.findViewById<TextView>(R.id.tvDeleteMessage).text = message
        val dialog = AlertDialog.Builder(this).setView(content).create()

        content.findViewById<TextView>(R.id.btnCancelDelete).apply {
            text = cancelText
            setOnClickListener { dialog.dismiss() }
        }
        content.findViewById<TextView>(R.id.btnConfirmDelete).apply {
            text = confirmText
            setOnClickListener {
                dialog.dismiss()
                onConfirm()
            }
        }

        dialog.setOnShowListener {
            dialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                attributes = attributes.apply { dimAmount = 0.72f }
                val widthRatio = if (
                    resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                ) 0.56f else 0.90f
                setLayout(
                    (resources.displayMetrics.widthPixels * widthRatio).toInt(),
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
        }
        dialog.show()
    }

    override fun refreshPersonalPanelIfActive() {
        // El panel activo de Personal es Recursos y ResourcesPanelRenderer
        // actualiza la fila directamente. Recrearlo con cada ubicación hacía
        // que el ScrollView regresara al inicio mientras se desplazaba.
    }

    private fun isChatPanelActive(): Boolean =
        panelNavigationController.activePanel == Panel.CHAT

    private fun markVisibleChatMessagesRead() {
        if (!isChatPanelActive() || !::chatNotificationController.isInitialized) return
        chatNotificationController.cancelMessages(chatController.visibleMessages)
    }

    fun requestLocationPermissionFromBridge() {
        locationHelper.requestLocationPermissionOrStart()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (::locationHelper.isInitialized) {
            locationHelper.handlePermissionsResult(requestCode, grantResults)
        }
        if (hasLocationPermission()) {
            startEmergencyService()
        }

        if (::mediaStreamController.isInitialized) {
            mediaStreamController.handlePermissionsResult(requestCode)
        }

        if (requestCode == BluetoothController.REQUEST_BLUETOOTH_PERMISSIONS) {
            bluetoothController?.onPermissionsResult(
                grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }
            )
        }

        if (requestCode == REQUEST_CHAT_CAMERA_PERMISSION && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            chooseChatCameraMode()
        }

        if (requestCode == REQUEST_CHAT_AUDIO_PERMISSION && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            startVoiceMessageRecording()
        }

        if (requestCode == REQUEST_CHAT_VIDEO_AUDIO_PERMISSION &&
            grantResults.firstOrNull() != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Se necesita acceso al micrÃ³fono para grabar video", Toast.LENGTH_SHORT).show()
        }

        if (requestCode == REQUEST_VOICE_CALL_AUDIO_PERMISSION) {
            val selection = pendingVoiceCallSelection
            pendingVoiceCallSelection = null
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && selection != null) {
                startVoiceCall(selection)
            } else {
                Toast.makeText(this, "Se necesita acceso al micrófono para llamar", Toast.LENGTH_SHORT).show()
            }
        }

        if (requestCode == REQUEST_INCOMING_CALL_AUDIO_PERMISSION) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                acceptIncomingVoiceCall()
            } else {
                emitVoiceCall("voice_call_reject")
                finishVoiceCall(false)
                Toast.makeText(this, "Llamada rechazada: micrófono sin permiso", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun fetchMapaData() {
        mapDataController.fetchMapaData()
    }
                    
    private fun syncMapStateFromBackend(force: Boolean = false) {
        if (::mapDataController.isInitialized) {
            mapDataController.syncFromBackend(force)
        }
    }

    override fun getPanelDataOperationId(): Int = currentOperation.id

    override fun getPanelDataToken(): String = AuthManager.getToken(this)

    override fun runPanelDataOnUi(block: () -> Unit) {
        runOnUiThread(block)
    }

    override fun onPanelPersonalLoaded(items: List<PersonalItem>) {
        personalList.clear()
        personalList.addAll(items)

        if (panelNavigationController.activePanel == Panel.PERSONAL) {
            renderResourcesPanel()
        } else if (panelNavigationController.activePanel == Panel.CHAT) {
            refreshChatPanelIfActive()
        }
        refreshEquipmentLocationsFromAssignments()
    }

    override fun onPanelVehiculosLoaded(items: List<VehiculoItem>) {
        vehiculosList.clear()
        vehiculosList.addAll(items)

        if (panelNavigationController.activePanel == Panel.VEHICULOS) {
            inflateVehiculoPanel()
        } else if (panelNavigationController.activePanel == Panel.PERSONAL) {
            renderResourcesPanel()
        } else if (panelNavigationController.activePanel == Panel.CHAT) {
            refreshChatPanelIfActive()
        }
        refreshEquipmentLocationsFromAssignments()
    }

    private fun refreshChatPanelIfActive() {
        if (panelNavigationController.activePanel == Panel.CHAT) {
            panelNavigationController.showPanel(Panel.CHAT)
        }
    }

    override fun onPanelEquiposLoaded(items: List<EquipoItem>) {
        equiposList.clear()
        equiposList.addAll(items)
        equiposList.forEach { equipo ->
            validPair(equipo.lat, equipo.lon)?.let { location ->
                if (equipo.idEquipo !in liveEquipoLocations) {
                    liveEquipoLocations[equipo.idEquipo] = location
                }
            }
        }

        if (panelNavigationController.activePanel == Panel.EQUIPOS) {
            inflateEquipoPanel()
        } else if (panelNavigationController.activePanel == Panel.PERSONAL) {
            renderResourcesPanel()
        }
        refreshEquipmentLocationsFromAssignments()
    }

    override fun onPanelDispositivosLoaded(items: List<DispositivoItem>) {
        items.forEach { liveDispositivoLocations.remove(it.idDispositivo) }
        dispositivosList.clear()
        dispositivosList.addAll(items.map(::deviceWithFreshTrackingOnly))
        dispositivosList.forEach { dispositivo ->
            validPair(dispositivo.lat, dispositivo.lon)?.let { liveDispositivoLocations[dispositivo.idDispositivo] = it }
            val location = liveDispositivoLocations[dispositivo.idDispositivo] ?: return@forEach
            dispositivo.idPersonal?.let { idPersonal ->
                livePersonalLocations[idPersonal] = location
            }
        }

        if (panelNavigationController.activePanel == Panel.DISPOSITIVOS) {
            inflateDispositivoPanel()
        } else if (panelNavigationController.activePanel == Panel.PERSONAL) {
            renderResourcesPanel()
        }
        refreshEquipmentLocationsFromAssignments()
    }

    override fun onPanelDataError(message: String) {
        addMessage(ChatMessage(user = "Sistema", text = message, type = MessageType.SYSTEM))
    }

    private fun recordPersonalLocation(idPersonal: Int, lat: Double, lon: Double): Boolean {
        if (!isValidTrackingLocation(lat, lon)) return false
        livePersonalLocations[idPersonal] = lat to lon
        return true
    }

    private fun recordVehiculoLocation(idVehiculo: Int, lat: Double, lon: Double): Boolean {
        if (!isValidTrackingLocation(lat, lon)) return false
        liveVehiculoLocations[idVehiculo] = lat to lon
        return true
    }

    private fun recordEquipoLocation(idEquipo: Int, lat: Double, lon: Double): Boolean {
        if (!isValidTrackingLocation(lat, lon)) return false
        liveEquipoLocations[idEquipo] = lat to lon
        return true
    }

    private fun recordDispositivoLocation(idDispositivo: Int, lat: Double, lon: Double): Boolean {
        if (!isValidTrackingLocation(lat, lon)) return false
        liveDispositivoLocations[idDispositivo] = lat to lon
        dispositivosList.firstOrNull { it.idDispositivo == idDispositivo }?.idPersonal?.let { idPersonal ->
            livePersonalLocations[idPersonal] = lat to lon
        }
        return true
    }

    private fun refreshEquipmentLocationsFromAssignments() {
        if (equiposList.isEmpty()) return
        equiposList.forEach { equipo ->
            val location = resolveEquipoLocation(equipo) ?: return@forEach
            panelRenderer.updateEquipoLocation(equipo.idEquipo, location.first, location.second)
        }
    }

    private fun resolveEquipoLocation(equipo: EquipoItem): Pair<Double, Double>? {
        liveEquipoLocations[equipo.idEquipo]?.let { return it }
        equipo.idPersonalAsignado?.let { livePersonalLocations[it]?.let { location -> return location } }
        equipo.idVehiculoAsignado?.let { liveVehiculoLocations[it]?.let { location -> return location } }
        return validPair(equipo.lat, equipo.lon)
    }

    private fun validPair(lat: Double?, lon: Double?): Pair<Double, Double>? {
        if (lat == null || lon == null) return null
        return if (isValidTrackingLocation(lat, lon)) lat to lon else null
    }

    private fun isValidTrackingLocation(lat: Double, lon: Double): Boolean =
        !lat.isNaN() &&
            !lon.isNaN() &&
            !lat.isInfinite() &&
            !lon.isInfinite() &&
            lat in -90.0..90.0 &&
            lon in -180.0..180.0 &&
            !(lat == 0.0 && lon == 0.0)

    private fun matchesDispositivoIdentity(
        dispositivo: DispositivoItem,
        numeroSerie: String?,
        imei: String?
    ): Boolean {
        val incoming = setOf(numeroSerie, imei)
            .map { normalizeDeviceIdentity(it) }
            .filter { it.isNotBlank() }
            .toSet()
        if (incoming.isEmpty()) return false

        return setOf(dispositivo.numeroSerie, dispositivo.imei, dispositivo.identificadorApp)
            .map { normalizeDeviceIdentity(it) }
            .any { it.isNotBlank() && it in incoming }
    }

    private fun normalizeDeviceIdentity(value: String?): String =
        value?.trim()?.lowercase().orEmpty()

    private fun deviceWithFreshTrackingOnly(dispositivo: DispositivoItem): DispositivoItem {
        if (isFreshTrackingTimestamp(dispositivo.ultimaActualizacion)) return dispositivo
        return dispositivo.copy(
            lat = null,
            lon = null,
            velocidadKmh = null,
            rumboGrados = null,
            precisionM = null,
            bateriaPct = null
        )
    }

    private fun isFreshTrackingTimestamp(value: String): Boolean {
        val timestamp = parseTrackingTimestamp(value) ?: return false
        return System.currentTimeMillis() - timestamp <= TRACKING_ACTIVE_STALE_MS
    }

    private fun parseTrackingTimestamp(value: String): Long? {
        val clean = value.trim()
        if (clean.isBlank()) return null
        clean.toLongOrNull()?.let { return it }
        trackingTimestampFormats.forEach { format ->
            runCatching { format.parse(clean)?.time }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun fetchPersonalPanelData() {
        panelDataController.fetchPersonal()
    }

    private fun fetchVehiculosPanelData() {
        panelDataController.fetchVehiculos()
    }

    private fun fetchEquiposPanelData() {
        panelDataController.fetchEquipos()
    }

    private fun fetchDispositivosPanelData() {
        panelDataController.fetchDispositivos()
    }

    private fun setupWebView() {
        cesiumWebController.setup()
    }

    override fun sendChatMessage(
        text: String,
        alert: Boolean,
        destinatarioRol: String?,
        destinoTipo: String?,
        destinoId: String?,
        destinoLabel: String?
    ) {
        chatController.sendMessage(
            text = text,
            alert = alert,
            destinatarioRol = destinatarioRol,
            destinoTipo = destinoTipo,
            destinoId = destinoId,
            destinoLabel = destinoLabel
        )
    }

    override fun requestChatAttachment(
        source: String,
        destinatarioRol: String?,
        destinoTipo: String?,
        destinoId: String?,
        destinoLabel: String?
    ) {
        pendingChatAttachmentDestination = ChatAttachmentDestination(
            destinatarioRol = destinatarioRol,
            destinoTipo = destinoTipo,
            destinoId = destinoId,
            destinoLabel = destinoLabel
        )

        when (source.lowercase()) {
            "voice" -> toggleVoiceMessageRecording()
            "gallery" -> openChatGalleryPicker()
            "file" -> openChatFilePicker()
            "camera" -> chooseChatCameraMode()
            "location" -> {
                val lat = lastKnownLat
                val lon = lastKnownLon
                if (lat == null || lon == null) {
                    Toast.makeText(this, "Esperando tu ubicación actual", Toast.LENGTH_SHORT).show()
                    if (::locationHelper.isInitialized) locationHelper.requestLocationPermissionOrStart()
                } else {
                    chatController.sendMessage(
                        text = String.format(java.util.Locale.US, "LAT: %.5f, LON: %.5f\nVer ubicación", lat, lon),
                        alert = false,
                        destinatarioRol = destinatarioRol,
                        destinoTipo = destinoTipo,
                        destinoId = destinoId,
                        destinoLabel = destinoLabel
                    )
                }
            }
        }
    }

    private fun openChatGalleryPicker() {
        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI).apply {
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        pickChatMediaLauncher.launch(intent)
    }

    private val cropChatImageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) pendingCropOutputUri?.let { confirmCameraAttachment(it, pendingCropKind) }
        pendingCropOutputUri = null
    }

    private fun confirmCameraAttachment(uri: Uri, kind: String, initialCaption: String = "") {
        val uiDensity = resources.displayMetrics.density
        fun dp(value: Int) = (value * uiDensity).toInt()
        val dialog = Dialog(this)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val drawingModeControls = mutableListOf<View>()
        var preparedPlayer: MediaPlayer? = null
        var trimStart = 0
        var trimEnd = 1000
        var videoDurationMs = 0L
        val preview: View = if (kind == "VIDEO") {
            VideoView(this).apply {
                setVideoURI(uri)
                setOnPreparedListener { player ->
                    player.isLooping = true
                    player.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT)
                }
            }
        } else {
            ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageBitmap(decodeChatCameraPreview(uri))
            }
        }
        root.addView(preview, FrameLayout.LayoutParams(-1, -1))
        if (kind == "VIDEO") {
            (preview as VideoView).setOnPreparedListener { player ->
                preparedPlayer = player
                player.isLooping = true
                player.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT)
                videoDurationMs = player.duration.toLong().coerceAtLeast(0L)
                preview.post {
                    val videoWidth = player.videoWidth
                    val videoHeight = player.videoHeight
                    if (videoWidth > 0 && videoHeight > 0 && root.width > 0 && root.height > 0) {
                        val scale = minOf(root.width.toFloat() / videoWidth, root.height.toFloat() / videoHeight)
                        preview.layoutParams = FrameLayout.LayoutParams(
                            (videoWidth * scale).toInt(), (videoHeight * scale).toInt(), Gravity.CENTER
                        )
                    }
                }
            }
        }
        if (kind == "VIDEO") {
            val thumbnail = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                runCatching {
                    val retriever = MediaMetadataRetriever()
                    retriever.setDataSource(this@MainActivity, uri)
                    setImageBitmap(retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC))
                    retriever.release()
                }
            }
            root.addView(thumbnail, FrameLayout.LayoutParams(-1, -1))
            val playButton = ImageButton(this).apply {
                text = "▶"
                setImageResource(R.drawable.ic_media_play)
                scaleType = ImageView.ScaleType.CENTER
                elevation = dp(24).toFloat()
                setPadding(0, 0, 0, 0)
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
                setOnClickListener {
                    val video = preview as? VideoView ?: return@setOnClickListener
                    thumbnail.visibility = View.GONE
                    if (video.isPlaying) {
                        video.pause()
                        setImageResource(R.drawable.ic_media_play)
                        visibility = View.VISIBLE
                        text = "▶"
                    } else {
                        video.start()
                        setImageResource(R.drawable.ic_media_pause)
                        visibility = View.GONE
                        text = "Ⅱ"
                    }
                }
            }
            root.addView(playButton, FrameLayout.LayoutParams(dp(76), dp(76), Gravity.CENTER).apply { bottomMargin = dp(28) })
            (preview as? VideoView)?.setOnTouchListener { _, event ->
                if (event.action == android.view.MotionEvent.ACTION_UP && (preview as VideoView).isPlaying) {
                    playButton.setImageResource(R.drawable.ic_media_pause)
                    playButton.visibility = View.VISIBLE
                }
                true
            }
            val timelineStrip = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundColor(Color.TRANSPARENT)
                setPadding(0, 0, 0, 0)
            }
            root.addView(timelineStrip, FrameLayout.LayoutParams(-1, dp(56), Gravity.TOP).apply { leftMargin = dp(24); rightMargin = dp(24); topMargin = dp(82) })
            timelineStrip.elevation = dp(24).toFloat()
            fun formatVideoTime(milliseconds: Long): String {
                val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
                return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
            }
            val durationLabel = TextView(this).apply {
                text = "00:00 / 00:00"
                textSize = 14f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setShadowLayer(dp(3).toFloat(), 0f, 1f, Color.BLACK)
            }
            root.addView(durationLabel, FrameLayout.LayoutParams(-2, dp(28), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(140) })
            durationLabel.elevation = dp(24).toFloat()
            fun updateDurationLabel(currentMs: Long = (preview as VideoView).currentPosition.toLong()) {
                val fullDuration = videoDurationMs.coerceAtLeast((preview as VideoView).duration.toLong())
                val trimmedDuration = (fullDuration * (trimEnd - trimStart) / 1000L).coerceAtLeast(0L)
                durationLabel.text = "${formatVideoTime(currentMs)} / ${formatVideoTime(trimmedDuration)}"
            }
            val trimFrame = object : View(this) {
                private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                override fun onDraw(canvas: android.graphics.Canvas) {
                    val left = width * trimStart / 1000f
                    val right = width * trimEnd / 1000f
                    paint.color = Color.argb(125, 0, 0, 0)
                    canvas.drawRect(0f, 0f, left, height.toFloat(), paint)
                    canvas.drawRect(right, 0f, width.toFloat(), height.toFloat(), paint)
                    paint.color = Color.rgb(255, 205, 0)
                    paint.style = android.graphics.Paint.Style.STROKE
                    paint.strokeWidth = dp(4).toFloat()
                    canvas.drawRect(left + 2f, 2f, right - 2f, height - 2f, paint)
                    paint.style = android.graphics.Paint.Style.FILL
                    val mid = height / 2f
                    val arrow = dp(8).toFloat()
                    val pathLeft = android.graphics.Path().apply { moveTo(left + arrow, mid - arrow); lineTo(left, mid); lineTo(left + arrow, mid + arrow); close() }
                    val pathRight = android.graphics.Path().apply { moveTo(right - arrow, mid - arrow); lineTo(right, mid); lineTo(right - arrow, mid + arrow); close() }
                    canvas.drawPath(pathLeft, paint)
                    canvas.drawPath(pathRight, paint)
                }
            }
            root.addView(trimFrame, FrameLayout.LayoutParams(-1, dp(56), Gravity.TOP).apply { leftMargin = dp(24); rightMargin = dp(24); topMargin = dp(82) })
            trimFrame.elevation = dp(24).toFloat()
            val playhead = View(this).apply { setBackgroundColor(Color.WHITE); elevation = dp(26).toFloat() }
            root.addView(playhead, FrameLayout.LayoutParams(dp(3), dp(56), Gravity.TOP).apply { topMargin = dp(82); leftMargin = dp(24) })
            var draggingPlayhead = false
            var lastPlayheadSeekAt = 0L

            fun trimBar(initial: Int, onChange: (Int) -> Unit) = SeekBar(this).apply {
                max = 1000; progress = initial; setPadding(0, 0, 0, 0)
                progressDrawable = ColorDrawable(Color.TRANSPARENT); background = ColorDrawable(Color.TRANSPARENT)
                thumb = ColorDrawable(Color.TRANSPARENT)
                var draggingThumb = false
                setOnTouchListener { view, event ->
                    val bar = view as SeekBar
                    val thumbX = bar.width * bar.progress / bar.max.toFloat()
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            draggingThumb = kotlin.math.abs(event.x - thumbX) <= dp(24)
                            true
                        }
                        MotionEvent.ACTION_MOVE -> if (draggingThumb) {
                            bar.progress = ((event.x / bar.width) * bar.max).toInt().coerceIn(0, bar.max)
                            true
                        } else false
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            val wasDragging = draggingThumb
                            draggingThumb = false
                            wasDragging
                        }
                        else -> draggingThumb
                    }
                }
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(b: SeekBar?, v: Int, fromUser: Boolean) { if (fromUser) onChange(v) }
                    override fun onStartTrackingTouch(b: SeekBar?) {}
                    override fun onStopTrackingTouch(b: SeekBar?) {}
                })
            }
            val startBar = trimBar(0) {
                trimStart = it.coerceAtMost(trimEnd - 10)
                val video = preview as VideoView
                video.seekTo((video.duration * trimStart / 1000))
                updateDurationLabel(video.currentPosition.toLong())
            }
            val endBar = trimBar(1000) {
                trimEnd = it.coerceAtLeast(trimStart + 10)
                updateDurationLabel()
            }
            root.addView(startBar, FrameLayout.LayoutParams(-1, dp(56), Gravity.TOP).apply { leftMargin = dp(24); rightMargin = dp(24); topMargin = dp(82) })
            root.addView(endBar, FrameLayout.LayoutParams(-1, dp(56), Gravity.TOP).apply { leftMargin = dp(24); rightMargin = dp(24); topMargin = dp(82) })
            startBar.elevation = dp(24).toFloat()
            endBar.elevation = dp(24).toFloat()
            val trimTouchLayer = View(this).apply {
                var activeHandle = 0
                setOnTouchListener { view, event ->
                    val width = view.width.coerceAtLeast(1)
                    val video = preview as VideoView
                    fun position(value: Int) = width * value / 1000f
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            val startDistance = kotlin.math.abs(event.x - position(trimStart))
                            val endDistance = kotlin.math.abs(event.x - position(trimEnd))
                            val playPosition = if (video.duration > 0) video.currentPosition * 1000 / video.duration else trimStart
                            val playDistance = kotlin.math.abs(event.x - position(playPosition))
                            activeHandle = when {
                                startDistance <= dp(28) && startDistance <= endDistance -> 1
                                endDistance <= dp(28) -> 2
                                playDistance <= dp(28) -> 3
                                else -> 0
                            }
                            draggingPlayhead = activeHandle == 3
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (activeHandle == 1) {
                                trimStart = ((event.x / width) * 1000).toInt().coerceIn(0, trimEnd - 10)
                                startBar.progress = trimStart
                                trimFrame.invalidate()
                                updateDurationLabel(video.currentPosition.toLong())
                            }
                            if (activeHandle == 2) {
                                trimEnd = ((event.x / width) * 1000).toInt().coerceIn(trimStart + 10, 1000)
                                endBar.progress = trimEnd
                                trimFrame.invalidate()
                                updateDurationLabel()
                            }
                            if (activeHandle == 3 && video.duration > 0) {
                                val position = (event.x / width * video.duration).toInt().coerceIn(0, video.duration)
                                (playhead.layoutParams as FrameLayout.LayoutParams).apply {
                                    leftMargin = dp(24) + event.x.toInt()
                                }.also { playhead.layoutParams = it }
                                val now = System.currentTimeMillis()
                                if (now - lastPlayheadSeekAt >= 80L) {
                                    video.seekTo(position)
                                    lastPlayheadSeekAt = now
                                }
                                updateDurationLabel(position.toLong())
                            }
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (activeHandle == 3 && video.duration > 0) video.seekTo((event.x / width * video.duration).toInt().coerceIn(0, video.duration))
                            activeHandle = 0; draggingPlayhead = false; true
                        }
                        else -> true
                    }
                }
            }
            root.addView(trimTouchLayer, FrameLayout.LayoutParams(-1, dp(56), Gravity.TOP).apply { leftMargin = dp(24); rightMargin = dp(24); topMargin = dp(82) })
            trimTouchLayer.elevation = dp(25).toFloat()
            val playheadUpdater = object : Runnable {
                override fun run() {
                    val video = preview as VideoView
                    if (video.isPlaying && video.duration > 0) {
                        val selectedEnd = video.duration * trimEnd / 1000
                        if (video.currentPosition >= selectedEnd) {
                            video.seekTo(video.duration * trimStart / 1000)
                        }
                    }
                    updateDurationLabel(video.currentPosition.toLong())
                    if (!draggingPlayhead && video.duration > 0 && timelineStrip.width > 0) {
                        (playhead.layoutParams as FrameLayout.LayoutParams).apply {
                            leftMargin = dp(24) + (timelineStrip.width * video.currentPosition / video.duration)
                        }.also { playhead.layoutParams = it }
                    }
                    playhead.postDelayed(this, 250L)
                }
            }
            playhead.post(playheadUpdater)
            // Generar los cuadros fuera del hilo principal evita que la vista
            // previa se congele mientras se prepara la barra de recorte.
            Thread {
                val frames = mutableListOf<Bitmap>()
                val retriever = MediaMetadataRetriever()
                runCatching {
                    retriever.setDataSource(this@MainActivity, uri)
                    val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    repeat(8) { index ->
                        val frame = retriever.getFrameAtTime(
                            (duration * index / 7L) * 1000L,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        ) ?: return@repeat
                        val thumbnail = Bitmap.createScaledBitmap(frame, dp(120), dp(56), true)
                        if (thumbnail !== frame) frame.recycle()
                        frames += thumbnail
                    }
                }
                retriever.release()
                runOnUiThread {
                    frames.forEach { frame ->
                        timelineStrip.addView(
                            ImageView(this).apply {
                                setImageBitmap(frame)
                                scaleType = ImageView.ScaleType.CENTER_CROP
                            },
                            LinearLayout.LayoutParams(0, dp(56), 1f)
                        )
                    }
                }
            }.start()
            val soundButton = ImageButton(this).apply {
                text = "🔊"
                setImageResource(R.drawable.ic_volume_on)
                imageTintList = ColorStateList.valueOf(Color.WHITE)
                scaleType = ImageView.ScaleType.CENTER
                setPadding(0, 0, 0, 0)
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(175, 8, 55, 92)); setStroke(dp(1), Color.rgb(125, 205, 255)) }
                setOnClickListener {
                    val video = preview as VideoView
                    val muted = tag == true
                    preparedPlayer?.setVolume(if (muted) 1f else 0f, if (muted) 1f else 0f)
                    tag = !muted
                    setImageResource(if (muted) R.drawable.ic_volume_on else R.drawable.ic_volume_off)
                    text = if (muted) "🔊" else "🔇"
                }
            }
            root.addView(soundButton, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.RIGHT).apply { rightMargin = dp(76); topMargin = dp(24) })
            soundButton.elevation = dp(24).toFloat()
            drawingModeControls.addAll(
                listOf(playButton, timelineStrip, durationLabel, trimFrame, playhead, startBar, endBar, trimTouchLayer, soundButton)
            )
        }
        val caption = EditText(this).apply {
            hint = "Escribe un texto..."
            setText(initialCaption)
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
            setPadding(dp(18), 0, dp(18), 0)
            background = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; cornerRadius = dp(24).toFloat(); setColor(Color.argb(215, 8, 25, 40)); setStroke(dp(1), Color.rgb(120, 185, 230)) }
            visibility = View.VISIBLE
        }
        val captionParams = FrameLayout.LayoutParams(-1, dp(48), Gravity.BOTTOM)
        captionParams.bottomMargin = dp(16)
        captionParams.leftMargin = dp(16)
        captionParams.rightMargin = dp(76)
        root.addView(caption, captionParams)
        caption.elevation = dp(20).toFloat()
        val close = TextView(this).apply {
            text = "X"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            includeFontPadding = false
            typeface = android.graphics.Typeface.DEFAULT
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(175, 8, 55, 92)); setStroke(dp(1), Color.rgb(125, 205, 255)) }
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(close, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.LEFT).apply { topMargin = if (kind == "VIDEO") dp(24) else dp(12); leftMargin = dp(16) })
        close.elevation = dp(20).toFloat()
        close.elevation = dp(20).toFloat()
        var drawingColor = Color.RED
        val colors = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.TRANSPARENT)
            visibility = View.GONE
            elevation = dp(10).toFloat()
        }
        val colorViews = mutableListOf<View>()
        listOf(Color.RED, Color.YELLOW, Color.GREEN, Color.CYAN, Color.WHITE).forEach { selectedColor ->
            colors.addView(View(this).apply {
                colorViews.add(this)
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(selectedColor); setStroke(dp(1), Color.WHITE) }
                scaleX = if (selectedColor == drawingColor) 1.2f else 1f
                scaleY = if (selectedColor == drawingColor) 1.2f else 1f
                setOnClickListener {
                    drawingColor = selectedColor
                    colorViews.forEach { it.scaleX = 1f; it.scaleY = 1f; it.alpha = 0.7f }
                    scaleX = 1.2f
                    scaleY = 1.2f
                    alpha = 1f
                }
            }, LinearLayout.LayoutParams(dp(34), dp(34)).apply { topMargin = dp(8); bottomMargin = dp(8) })
        }
        root.addView(colors, FrameLayout.LayoutParams(dp(52), dp(380), Gravity.TOP or Gravity.RIGHT).apply { topMargin = dp(112); rightMargin = dp(12) })
        val drawing = object : View(this) {
            val strokes = mutableListOf<Pair<Int, android.graphics.Path>>()
            var drawingActive = false
            private var lastX = 0f
            private var lastY = 0f
            private val minPointDistance = dp(2).toFloat()
            val brush = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = dp(5).toFloat(); strokeCap = android.graphics.Paint.Cap.ROUND; strokeJoin = android.graphics.Paint.Join.ROUND }
            override fun onDraw(canvas: android.graphics.Canvas) { strokes.forEach { (c, path) -> brush.color = c; canvas.drawPath(path, brush) } }
            override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
                if (!drawingActive) return false
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        lastX = event.x; lastY = event.y
                        strokes.add(drawingColor to android.graphics.Path().apply { moveTo(event.x, event.y) })
                        postInvalidateOnAnimation()
                        return true
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val dx = event.x - lastX
                        val dy = event.y - lastY
                        if (dx * dx + dy * dy >= minPointDistance * minPointDistance) {
                            strokes.lastOrNull()?.second?.lineTo(event.x, event.y)
                            lastX = event.x; lastY = event.y
                            postInvalidateOnAnimation()
                        }
                        return true
                    }
                }
                return true
            }
        }
        drawing.visibility = View.VISIBLE
        drawing.elevation = dp(1).toFloat()
        root.addView(drawing, FrameLayout.LayoutParams(-1, -1))
        val undo = TextView(this).apply {
            text = "↶"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setOnClickListener { drawing.strokes.removeLastOrNull(); drawing.invalidate() }
        }
        colors.addView(undo, LinearLayout.LayoutParams(dp(44), dp(44)).apply { topMargin = dp(8) })
        val clear = TextView(this).apply {
            text = "⌫"
            textSize = 23f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setOnClickListener { drawing.strokes.clear(); drawing.invalidate() }
        }
        colors.addView(clear, LinearLayout.LayoutParams(dp(44), dp(44)).apply { topMargin = dp(4) })
        val drawButton = ImageButton(this).apply {
            text = "✎"
            setImageResource(R.drawable.ic_tool_pencil)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            scaleType = ImageView.ScaleType.CENTER
            setPadding(0, 0, 0, dp(3))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(175, 8, 55, 92)); setStroke(dp(1), Color.rgb(125, 205, 255)) }
            setOnClickListener {
                drawing.drawingActive = !drawing.drawingActive
                colors.visibility = if (drawing.drawingActive) View.VISIBLE else View.GONE
                val controlsVisibility = if (drawing.drawingActive) View.GONE else View.VISIBLE
                drawingModeControls.forEach { it.visibility = controlsVisibility }
            }
        }
        root.addView(drawButton, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.RIGHT).apply { topMargin = if (kind == "VIDEO") dp(24) else dp(12); rightMargin = dp(12) })
        drawButton.elevation = dp(20).toFloat()
        val cropButton = TextView(this).apply {
            text = "⛶"
            textSize = 28f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(175, 8, 55, 92)); setStroke(dp(1), Color.rgb(125, 205, 255)) }
            setOnClickListener {
                val captionText = caption.text.toString()
                var cropUri = uri
                if (kind == "IMAGE" && drawing.strokes.isNotEmpty()) {
                    composeChatDrawing(uri, drawing.strokes, root.width, root.height)?.let { cropUri = it }
                }
                dialog.dismiss()
                showInternalCropEditor(cropUri, kind, captionText)
            }
        }
        if (kind == "IMAGE") {
            root.addView(cropButton, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.RIGHT).apply { topMargin = dp(12); rightMargin = dp(76) })
            cropButton.elevation = dp(20).toFloat()
        }
        val send = Button(this).apply {
            contentDescription = "Enviar foto"
            text = "➤"
            textSize = 28f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            includeFontPadding = false
            isAllCaps = false
            minWidth = 0
            minHeight = 0
            stateListAnimator = null
            setPadding(0, 0, 0, dp(3))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.rgb(30, 105, 190)) }
            setOnClickListener {
                Toast.makeText(this@MainActivity, "Enviando foto...", Toast.LENGTH_SHORT).show()
                isEnabled = false
                val attachmentUri = runCatching {
                    var result = uri
                    if (kind == "IMAGE" && drawing.strokes.isNotEmpty()) {
                        composeChatDrawing(uri, drawing.strokes, root.width, root.height)?.let { result = it }
                    }
                    if (kind == "VIDEO" && drawing.strokes.isNotEmpty()) {
                        Toast.makeText(this@MainActivity, "Integrando dibujo al video...", Toast.LENGTH_SHORT).show()
                        result = composeVideoDrawing(uri, drawing.strokes, root.width, root.height)
                            ?: error("No se pudo integrar el dibujo al video")
                    }
                    if (kind == "VIDEO" && (trimStart > 0 || trimEnd < 1000)) {
                        val duration = MediaMetadataRetriever().runCatching { setDataSource(this@MainActivity, uri); extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L }.getOrDefault(0L)
                        trimVideo(result, duration * trimStart / 1000, duration * trimEnd / 1000)?.let { result = Uri.fromFile(it) }
                    }
                    result
                }.onFailure { error ->
                    isEnabled = true
                    drawingModeControls.forEach { it.visibility = View.VISIBLE }
                    android.util.Log.e("CHAT_ATTACHMENT", "No se pudo preparar el video para enviarlo", error)
                    Toast.makeText(this@MainActivity, "No se pudo integrar el dibujo. Intenta enviarlo de nuevo.", Toast.LENGTH_LONG).show()
                }.getOrNull() ?: return@setOnClickListener
                runCatching {
                    contentResolver.openInputStream(attachmentUri)?.use { input ->
                        check(input.read() != -1) { "La foto está vacía" }
                    } ?: error("No se pudo abrir la foto")
                    sendChatAttachmentUri(
                        attachmentUri,
                        kind,
                        if (kind == "VIDEO") "camara_video.mp4" else "camara_foto.jpg",
                        if (kind == "VIDEO") "video/mp4" else "image/jpeg",
                        caption = caption.text.toString().trim()
                    )
                    dialog.dismiss()
                }.onFailure { error ->
                    isEnabled = true
                    drawingModeControls.forEach { it.visibility = View.VISIBLE }
                    android.util.Log.e("CHAT_ATTACHMENT", "No se pudo iniciar el envío de la foto", error)
                    Toast.makeText(this@MainActivity, "No se pudo iniciar el envío de la foto", Toast.LENGTH_LONG).show()
                }
            }
            setOnTouchListener { view, event ->
                if (event.action == android.view.MotionEvent.ACTION_UP) {
                    view.performClick()
                }
                true
            }
        }
        drawingModeControls.addAll(listOf(close, cropButton, caption, send))
        root.addView(send, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.BOTTOM or Gravity.RIGHT).apply { bottomMargin = dp(16); rightMargin = dp(16) })
        send.elevation = dp(20).toFloat()
        dialog.setContentView(root)
        dialog.show()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        dialog.window?.setLayout(-1, -1)
    }

    private fun composeChatDrawing(
        uri: Uri,
        strokes: List<Pair<Int, android.graphics.Path>>,
        viewWidth: Int,
        viewHeight: Int
    ): Uri? = runCatching {
        val source = decodeChatCameraPreview(uri) ?: error("No se pudo leer la imagen")
        val scale = minOf(
            viewWidth.toFloat() / source.width,
            viewHeight.toFloat() / source.height
        ).coerceAtLeast(0.0001f)
        val imageLeft = (viewWidth - source.width * scale) / 2f
        val imageTop = (viewHeight - source.height * scale) / 2f
        val composed = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(composed)
        canvas.drawBitmap(source, 0f, 0f, null)
        val paint = android.graphics.Paint().apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 5f / scale
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeJoin = android.graphics.Paint.Join.ROUND
            isAntiAlias = true
        }
        val matrix = Matrix().apply {
            setValues(floatArrayOf(
                1f / scale, 0f, -imageLeft / scale,
                0f, 1f / scale, -imageTop / scale,
                0f, 0f, 1f
            ))
        }
        strokes.forEach { (strokeColor, path) ->
            paint.color = strokeColor
            val imagePath = android.graphics.Path(path)
            imagePath.transform(matrix)
            canvas.drawPath(imagePath, paint)
        }
        val file = createChatMediaFile("chat_edited_", ".jpg")
        file.outputStream().use { composed.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        source.recycle()
        composed.recycle()
        FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
    }.onFailure {
        android.util.Log.e("CHAT_ATTACHMENT", "No se pudo integrar el dibujo", it)
    }.getOrNull()

    private fun composeVideoDrawing(
        uri: Uri,
        strokes: List<Pair<Int, android.graphics.Path>>,
        viewWidth: Int,
        viewHeight: Int
    ): Uri? = runCatching {
        val sourceFile = createChatMediaFile("chat_video_source_", ".mp4")
        contentResolver.openInputStream(uri)?.use { input ->
            sourceFile.outputStream().use { output -> input.copyTo(output) }
        } ?: error("No se pudo leer el video")

        val metadata = MediaMetadataRetriever().apply { setDataSource(this@MainActivity, uri) }
        val rawWidth = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
        val rawHeight = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        val rotation = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        metadata.release()
        check(rawWidth > 0 && rawHeight > 0) { "El video no tiene dimensiones válidas" }

        val videoWidth = if (rotation == 90 || rotation == 270) rawHeight else rawWidth
        val videoHeight = if (rotation == 90 || rotation == 270) rawWidth else rawHeight
        val previewScale = minOf(
            viewWidth.toFloat() / videoWidth,
            viewHeight.toFloat() / videoHeight
        ).coerceAtLeast(0.0001f)
        val previewLeft = (viewWidth - videoWidth * previewScale) / 2f
        val previewTop = (viewHeight - videoHeight * previewScale) / 2f

        val overlay = Bitmap.createBitmap(videoWidth, videoHeight, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(overlay)
        val brush = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = dp(5).toFloat() / previewScale
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeJoin = android.graphics.Paint.Join.ROUND
        }
        val matrix = Matrix().apply {
            setValues(floatArrayOf(
                1f / previewScale, 0f, -previewLeft / previewScale,
                0f, 1f / previewScale, -previewTop / previewScale,
                0f, 0f, 1f
            ))
        }
        strokes.forEach { (strokeColor, path) ->
            brush.color = strokeColor
            val videoPath = android.graphics.Path(path)
            videoPath.transform(matrix)
            canvas.drawPath(videoPath, brush)
        }

        val overlayFile = createChatMediaFile("chat_video_drawing_", ".png")
        overlayFile.outputStream().use { overlay.compress(Bitmap.CompressFormat.PNG, 100, it) }
        overlay.recycle()
        val outputFile = createChatMediaFile("chat_video_edited_", ".mp4")
        fun ffmpegFile(file: File) = file.absolutePath.replace("\\", "/").replace("'", "\\'")
        val command = "-y -i '${ffmpegFile(sourceFile)}' -loop 1 -i '${ffmpegFile(overlayFile)}' " +
            "-filter_complex '[0:v][1:v]overlay=0:0:format=auto[v]' -map '[v]' -map 0:a? " +
            "-c:v mpeg4 -q:v 3 -c:a copy -shortest -movflags +faststart '${ffmpegFile(outputFile)}'"
        val session = FFmpegKit.execute(command)
        sourceFile.delete()
        overlayFile.delete()
        check(ReturnCode.isSuccess(session.returnCode) && outputFile.length() > 0L) {
            "No se pudo integrar el dibujo al video: ${session.allLogsAsString}"
        }
        Uri.fromFile(outputFile)
    }.onFailure {
        android.util.Log.e("CHAT_ATTACHMENT", "No se pudo integrar el dibujo al video", it)
    }.getOrNull()

    private fun showInternalCropEditor(uri: Uri, kind: String, captionText: String = "") {
        val bitmap = decodeChatCameraPreview(uri) ?: return
        val dp = resources.displayMetrics.density
        fun px(value: Int) = (value * dp).toInt()
        val dialog = Dialog(this)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val image = ImageView(this).apply { setImageBitmap(bitmap); scaleType = ImageView.ScaleType.CENTER_INSIDE }
        root.addView(image, FrameLayout.LayoutParams(-1, -1))
        val cropOverlay = object : View(this) {
            val imageRect = android.graphics.RectF()
            val cropRect = android.graphics.RectF()
            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            private var activeCorner = 0
            override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
                val scale = minOf(w.toFloat() / bitmap.width, h.toFloat() / bitmap.height)
                val iw = bitmap.width * scale; val ih = bitmap.height * scale
                imageRect.set((w - iw) / 2f, (h - ih) / 2f, (w + iw) / 2f, (h + ih) / 2f)
                cropRect.set(imageRect)
            }
            override fun onDraw(canvas: android.graphics.Canvas) {
                paint.style = android.graphics.Paint.Style.STROKE; paint.strokeWidth = px(2).toFloat(); paint.color = Color.WHITE
                canvas.drawRect(cropRect, paint)
                paint.style = android.graphics.Paint.Style.FILL
                listOf(cropRect.left to cropRect.top, cropRect.right to cropRect.top, cropRect.left to cropRect.bottom, cropRect.right to cropRect.bottom).forEach { canvas.drawCircle(it.first, it.second, px(7).toFloat(), paint) }
            }
            override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        val d = px(28).toFloat()
                        activeCorner = when {
                            kotlin.math.abs(event.x - cropRect.left) < d && kotlin.math.abs(event.y - cropRect.top) < d -> 1
                            kotlin.math.abs(event.x - cropRect.right) < d && kotlin.math.abs(event.y - cropRect.top) < d -> 2
                            kotlin.math.abs(event.x - cropRect.left) < d && kotlin.math.abs(event.y - cropRect.bottom) < d -> 3
                            kotlin.math.abs(event.x - cropRect.right) < d && kotlin.math.abs(event.y - cropRect.bottom) < d -> 4
                            else -> 0
                        }; return true
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        val minSize = px(70).toFloat()
                        when (activeCorner) {
                            1 -> { cropRect.left = event.x.coerceIn(imageRect.left, cropRect.right - minSize); cropRect.top = event.y.coerceIn(imageRect.top, cropRect.bottom - minSize) }
                            2 -> { cropRect.right = event.x.coerceIn(cropRect.left + minSize, imageRect.right); cropRect.top = event.y.coerceIn(imageRect.top, cropRect.bottom - minSize) }
                            3 -> { cropRect.left = event.x.coerceIn(imageRect.left, cropRect.right - minSize); cropRect.bottom = event.y.coerceIn(cropRect.top + minSize, imageRect.bottom) }
                            4 -> { cropRect.right = event.x.coerceIn(cropRect.left + minSize, imageRect.right); cropRect.bottom = event.y.coerceIn(cropRect.top + minSize, imageRect.bottom) }
                        }; invalidate(); return true
                    }
                }; return true
            }
        }
        root.addView(cropOverlay, FrameLayout.LayoutParams(-1, -1))
        val cancel = TextView(this).apply {
            text = "X"; textSize = 24f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(175, 8, 55, 92)); setStroke(px(1), Color.rgb(125, 205, 255)) }
            setOnClickListener {
                bitmap.recycle()
                dialog.dismiss()
                confirmCameraAttachment(uri, kind, captionText)
            }
        }
        root.addView(cancel, FrameLayout.LayoutParams(px(52), px(52), Gravity.BOTTOM or Gravity.LEFT).apply { leftMargin = px(42); bottomMargin = px(12) })
        val accept = TextView(this).apply {
            text = "✓"; textSize = 28f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(175, 8, 55, 92)); setStroke(px(1), Color.rgb(125, 205, 255)) }
            setOnClickListener {
                val sourceRect = cropOverlay.cropRect; val imageRect = cropOverlay.imageRect
                val left = ((sourceRect.left - imageRect.left) / imageRect.width() * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
                val top = ((sourceRect.top - imageRect.top) / imageRect.height() * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
                val right = ((sourceRect.right - imageRect.left) / imageRect.width() * bitmap.width).toInt().coerceIn(left + 1, bitmap.width)
                val bottom = ((sourceRect.bottom - imageRect.top) / imageRect.height() * bitmap.height).toInt().coerceIn(top + 1, bitmap.height)
                val cropped = Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top)
                val file = createChatMediaFile("chat_crop_", ".jpg")
                file.outputStream().use { cropped.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                bitmap.recycle(); cropped.recycle(); dialog.dismiss()
                confirmCameraAttachment(FileProvider.getUriForFile(this@MainActivity, "${packageName}.fileprovider", file), kind, captionText)
            }
        }
        root.addView(accept, FrameLayout.LayoutParams(px(52), px(52), Gravity.BOTTOM or Gravity.RIGHT).apply { rightMargin = px(42); bottomMargin = px(12) })
        dialog.setContentView(root); dialog.show(); dialog.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK)); dialog.window?.setLayout(-1, -1)
    }

    private fun trimVideo(uri: Uri, startMs: Long, endMs: Long): File? = runCatching {
        val input = contentResolver.openFileDescriptor(uri, "r") ?: return@runCatching null
        val output = createChatMediaFile("chat_trimmed_", ".mp4")
        val extractor = MediaExtractor()
        extractor.setDataSource(input.fileDescriptor)
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val rotation = MediaMetadataRetriever().runCatching {
            setDataSource(this@MainActivity, uri)
            extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        }.getOrDefault(0)
        if (rotation == 90 || rotation == 180 || rotation == 270) {
            muxer.setOrientationHint(rotation)
        }
        val map = mutableMapOf<Int, Int>()
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            if (format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true || format.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                map[i] = muxer.addTrack(format)
            }
        }
        muxer.start()
        val buffer = java.nio.ByteBuffer.allocate(1024 * 1024)
        val info = android.media.MediaCodec.BufferInfo()
        map.forEach { (sourceTrack, outputTrack) ->
            extractor.selectTrack(sourceTrack)
            extractor.seekTo(startMs * 1000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            while (true) {
                val sampleTime = extractor.sampleTime
                if (sampleTime < 0 || sampleTime > endMs * 1000L) break
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                info.presentationTimeUs = sampleTime - startMs * 1000L
                info.flags = extractor.sampleFlags
                if (info.size > 0) muxer.writeSampleData(outputTrack, buffer, info)
                if (!extractor.advance()) break
            }
            extractor.unselectTrack(sourceTrack)
        }
        muxer.stop(); muxer.release(); extractor.release(); input.close()
        output
    }.getOrNull()

    private fun openChatFilePicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        pickChatMediaLauncher.launch(intent)
    }

    private fun chooseChatCameraMode() {
        if (!hasPermission(Manifest.permission.CAMERA)) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), REQUEST_CHAT_CAMERA_PERMISSION)
            return
        }
        startChatCameraCapture("IMAGE")
    }

    private fun startChatCameraCapture(kind: String) {
        if (kind == "IMAGE") {
            openChatCameraInApp()
            return
        }
        pendingCameraKind = kind
        val isVideo = kind == "VIDEO"
        val file = createChatMediaFile(
            prefix = if (isVideo) "chat_video_" else "chat_image_",
            suffix = if (isVideo) ".mp4" else ".jpg"
        )
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        pendingCameraOutputUri = uri

        val intent = Intent(if (isVideo) MediaStore.ACTION_VIDEO_CAPTURE else MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            clipData = ClipData.newRawUri("chat_media", uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        captureChatMediaLauncher.launch(intent)
    }

    @Suppress("DEPRECATION")
    private fun openChatCameraInApp() {
        val dialog = android.app.Dialog(this)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.TRANSPARENT) }
        val drawingModeControls = mutableListOf<View>()
        val preview = SurfaceView(this)
        root.addView(preview, FrameLayout.LayoutParams(-1, -1))
        val density = resources.displayMetrics.density
        val controlSize = (44 * density).toInt()
        val controlBackground: () -> GradientDrawable = {
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(175, 8, 55, 92))
                setStroke((1 * resources.displayMetrics.density).toInt(), Color.rgb(125, 205, 255))
            }
        }
        val close = TextView(this).apply { text = "×"; textSize = 34f; setTextColor(Color.WHITE); gravity = android.view.Gravity.CENTER; setOnClickListener { dialog.dismiss() } }
        close.text = "X"
        close.textSize = 18f
        close.setTextColor(Color.WHITE)
        close.includeFontPadding = false
        close.typeface = android.graphics.Typeface.DEFAULT
        close.minWidth = 0
        close.minHeight = 0
        close.setPadding(0, 0, 0, 0)
        close.background = controlBackground()
        val closeParams = FrameLayout.LayoutParams(controlSize, controlSize, android.view.Gravity.TOP or android.view.Gravity.LEFT)
        closeParams.topMargin = (24 * density).toInt()
        closeParams.leftMargin = (16 * density).toInt()
        root.addView(close, closeParams)
        val take = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setStroke(5, Color.WHITE)
            }
            elevation = 8f
        }
        val shutterSize = (64 * resources.displayMetrics.density).toInt()
        val takeParams = FrameLayout.LayoutParams(shutterSize, shutterSize, android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL)
        takeParams.bottomMargin = (125 * resources.displayMetrics.density).toInt()
        root.addView(take, takeParams)
        val modes = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setBackgroundColor(Color.TRANSPARENT)
        }
        var selectedMode = "IMAGE"
        var recording = false
        var recorder: MediaRecorder? = null
        var videoFile: File? = null
        var videoStartedAt = 0L
        val videoTimerHandler = Handler(Looper.getMainLooper())
        val videoCounter = TextView(this).apply {
            text = "00:00"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            includeFontPadding = false
            visibility = View.GONE
        }
        root.addView(videoCounter, FrameLayout.LayoutParams(dp(90), dp(36), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(24) })
        val videoTimer = object : Runnable {
            override fun run() {
                val elapsed = ((System.currentTimeMillis() - videoStartedAt) / 1000L).toInt()
                videoCounter.text = "%02d:%02d".format(elapsed / 60, elapsed % 60)
                if (recording) videoTimerHandler.postDelayed(this, 1000L)
            }
        }
        val modeButtons = listOf("VIDEO", "FOTO").map { label ->
            TextView(this).apply {
                text = label
                textSize = 16f
                setTextColor(Color.WHITE)
                background = if (label == "FOTO") GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 28f
                    setColor(Color.argb(105, 70, 165, 235))
                    setStroke(1, Color.rgb(139, 206, 255))
                } else null
                gravity = android.view.Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, -1, 1f).apply {
                    marginStart = 8
                    marginEnd = 8
                }
                setPadding(24, 0, 24, 0)
            }.also { modes.addView(it) }
        }
        val modeParams = FrameLayout.LayoutParams(
            (resources.displayMetrics.widthPixels * 0.65f).toInt(),
            (44 * density).toInt(),
            android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
        )
        modeParams.bottomMargin = (48 * density).toInt()
        root.addView(modes, modeParams)
        dialog.setContentView(root)
        var camera: Camera? = null
        var cameraFacing = Camera.CameraInfo.CAMERA_FACING_BACK
        var flashEnabled = false
        fun configureChatCamera(activeCamera: Camera) {
            runCatching {
                val parameters = activeCamera.parameters
                val focusModes = parameters.supportedFocusModes.orEmpty()
                when {
                    focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE) ->
                        parameters.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                    focusModes.contains(Camera.Parameters.FOCUS_MODE_AUTO) ->
                        parameters.focusMode = Camera.Parameters.FOCUS_MODE_AUTO
                }
                parameters.supportedPictureSizes.maxByOrNull { it.width.toLong() * it.height }
                    ?.let { parameters.setPictureSize(it.width, it.height) }
                parameters.setJpegQuality(100)
                activeCamera.parameters = parameters
            }
        }
        val flashButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_flash_off)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            scaleType = ImageView.ScaleType.CENTER
            setPadding(0, 0, 0, 0)
            background = controlBackground()
            setOnClickListener {
                flashEnabled = !flashEnabled
                setImageResource(if (flashEnabled) R.drawable.ic_flash_on else R.drawable.ic_flash_off)
                imageTintList = ColorStateList.valueOf(if (flashEnabled) Color.rgb(100, 190, 255) else Color.WHITE)
            }
        }
        root.addView(flashButton, FrameLayout.LayoutParams(controlSize, controlSize, Gravity.TOP or Gravity.RIGHT).apply { topMargin = (24 * density).toInt(); rightMargin = (72 * density).toInt() })
        val flipButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_flip_camera)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
            scaleType = ImageView.ScaleType.CENTER
            setPadding(0, 0, 0, 0)
            background = controlBackground()
            setOnClickListener {
                runCatching {
                    camera?.stopPreview()
                    camera?.release()
                    cameraFacing = if (cameraFacing == Camera.CameraInfo.CAMERA_FACING_BACK) Camera.CameraInfo.CAMERA_FACING_FRONT else Camera.CameraInfo.CAMERA_FACING_BACK
                    camera = Camera.open(cameraFacing)
                    camera?.let(::configureChatCamera)
                    camera?.setDisplayOrientation(90)
                    camera?.setPreviewDisplay(preview.holder)
                    camera?.startPreview()
                }.onFailure { Toast.makeText(this@MainActivity, "No se pudo cambiar la cámara", Toast.LENGTH_SHORT).show() }
            }
        }
        root.addView(flipButton, FrameLayout.LayoutParams(controlSize, controlSize, Gravity.TOP or Gravity.RIGHT).apply { topMargin = (24 * density).toInt(); rightMargin = (16 * density).toInt() })
        var cameraReady = false
        preview.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                camera = runCatching { Camera.open() }.getOrNull()
                try {
                    camera?.let(::configureChatCamera)
                    camera?.setDisplayOrientation(90)
                    camera?.setPreviewDisplay(holder)
                    camera?.startPreview()
                    cameraReady = camera != null
                } catch (_: Exception) {
                    cameraReady = false
                    camera?.release()
                    camera = null
                    Toast.makeText(this@MainActivity, "No se pudo iniciar la cámara", Toast.LENGTH_SHORT).show()
                }
            }
            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
            override fun surfaceDestroyed(holder: SurfaceHolder) { cameraReady = false; camera?.release(); camera = null }
        })
        modeButtons[0].setOnClickListener {
            if (recording) return@setOnClickListener
            // En este equipo el Camera API heredado entrega fotogramas negros
            // a MediaRecorder. La cámara nativa graba un MP4 compatible y al
            // finalizar vuelve al flujo de vista previa y envío del chat.
            selectedMode = "VIDEO"
            modeButtons[0].setTextColor(Color.WHITE)
            modeButtons[0].background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 28f
                setColor(Color.argb(105, 70, 165, 235))
                setStroke(1, Color.rgb(139, 206, 255))
            }
            modeButtons[1].setTextColor(Color.WHITE)
            modeButtons[1].background = null
            take.alpha = 1f
            videoCounter.visibility = View.VISIBLE
        }
        modeButtons[1].setOnClickListener {
            if (recording) return@setOnClickListener
            selectedMode = "IMAGE"
            modeButtons[0].setTextColor(Color.WHITE)
            modeButtons[0].background = null
            modeButtons[1].setTextColor(Color.WHITE)
            modeButtons[1].background = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; cornerRadius = 28f; setColor(Color.argb(105, 70, 165, 235)); setStroke(1, Color.rgb(139, 206, 255)) }
            take.alpha = 1f
            videoCounter.visibility = View.GONE
        }
        take.setOnClickListener {
            val activeCamera = camera
            if (activeCamera == null || !cameraReady) {
                Toast.makeText(this, "La cámara todavía no está lista", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (selectedMode == "VIDEO") {
                if (!recording) {
                    if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                        ActivityCompat.requestPermissions(
                            this@MainActivity,
                            arrayOf(Manifest.permission.RECORD_AUDIO),
                            REQUEST_CHAT_VIDEO_AUDIO_PERMISSION
                        )
                        return@setOnClickListener
                    }
                    try {
                        videoFile = createChatMediaFile("chat_video_", ".mp4")
                        if (flashEnabled) runCatching {
                            activeCamera.parameters = activeCamera.parameters.apply { flashMode = Camera.Parameters.FLASH_MODE_TORCH }
                        }
                        activeCamera.unlock()
                        recorder = MediaRecorder().apply {
                            setCamera(activeCamera)
                            setAudioSource(MediaRecorder.AudioSource.CAMCORDER)
                            setVideoSource(MediaRecorder.VideoSource.CAMERA)
                            // QUALITY_LOW puede seleccionar un cÃ³dec antiguo
                            // que algunos reproductores no muestran.  480p
                            // produce MP4/H.264 compatible y conserva un
                            // tamaÃ±o razonable para el chat.
                            val profileQuality = listOf(
                                CamcorderProfile.QUALITY_480P,
                                CamcorderProfile.QUALITY_720P,
                                CamcorderProfile.QUALITY_1080P,
                                CamcorderProfile.QUALITY_HIGH,
                                CamcorderProfile.QUALITY_LOW
                            ).firstOrNull { quality ->
                                runCatching {
                                    CamcorderProfile.hasProfile(cameraFacing, quality)
                                }.getOrDefault(false)
                            } ?: CamcorderProfile.QUALITY_LOW
                            setProfile(CamcorderProfile.get(cameraFacing, profileQuality))
                            setOutputFile(videoFile!!.absolutePath)
                            setPreviewDisplay(preview.holder.surface)
                            setOrientationHint(if (cameraFacing == Camera.CameraInfo.CAMERA_FACING_BACK) 90 else 270)
                            prepare()
                            start()
                        }
                        recording = true
                        videoStartedAt = System.currentTimeMillis()
                        videoCounter.text = "00:00"
                        videoTimerHandler.post(videoTimer)
                        close.visibility = View.GONE
                        flashButton.visibility = View.GONE
                        modes.visibility = View.GONE
                        takeParams.bottomMargin = (70 * density).toInt()
                        take.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.RED); setStroke(5, Color.WHITE) }
                    } catch (error: Exception) {
                        android.util.Log.e("CHAT_VIDEO", "No se pudo iniciar MediaRecorder", error)
                        runCatching { recorder?.release() }
                        recorder = null
                        flashButton.visibility = View.VISIBLE
                        runCatching { activeCamera.lock(); activeCamera.reconnect(); activeCamera.startPreview() }
                        Toast.makeText(this, "No se pudo iniciar el video", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    try {
                        recorder?.stop()
                        recorder?.release()
                        recorder = null
                        runCatching {
                            activeCamera.parameters = activeCamera.parameters.apply { flashMode = Camera.Parameters.FLASH_MODE_OFF }
                        }
                        activeCamera.lock()
                        recording = false
                        videoTimerHandler.removeCallbacks(videoTimer)
                        dialog.dismiss()
                        val fileUri = FileProvider.getUriForFile(this@MainActivity, "${packageName}.fileprovider", videoFile!!)
                        confirmCameraAttachment(fileUri, "VIDEO")
                    } catch (_: Exception) {
                        runCatching { recorder?.release() }
                        recorder = null
                        dialog.dismiss()
                        Toast.makeText(this@MainActivity, "No se pudo guardar el video", Toast.LENGTH_SHORT).show()
                    }
                }
                return@setOnClickListener
            }
            take.isEnabled = false
            try {
                if (flashEnabled) runCatching {
                    activeCamera.parameters = activeCamera.parameters.apply { flashMode = Camera.Parameters.FLASH_MODE_TORCH }
                }
                activeCamera.takePicture(null, null) { data, cam ->
                    try {
                        val file = createChatMediaFile("chat_image_", ".jpg")
                        val source = BitmapFactory.decodeByteArray(data, 0, data.size)
                        val matrix = Matrix().apply { postRotate(90f) }
                        val rotated = android.graphics.Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
                        file.outputStream().use { rotated.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }
                        if (rotated !== source) rotated.recycle()
                        source.recycle()
                        cam.release()
                        camera = null
                        dialog.dismiss()
                        val fileUri = FileProvider.getUriForFile(this@MainActivity, "${packageName}.fileprovider", file)
                        confirmCameraAttachment(fileUri, "IMAGE")
                    } catch (_: Exception) {
                        cam.release()
                        camera = null
                        dialog.dismiss()
                        Toast.makeText(this@MainActivity, "No se pudo guardar la foto", Toast.LENGTH_SHORT).show()
                    }
                    runCatching { cam.parameters = cam.parameters.apply { flashMode = Camera.Parameters.FLASH_MODE_OFF } }
                }
            } catch (_: Exception) {
                take.isEnabled = true
                runCatching { activeCamera.startPreview() }
                Toast.makeText(this, "No se pudo tomar la foto", Toast.LENGTH_SHORT).show()
            }
        }
        dialog.setOnDismissListener {
            if (recording) runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            recorder = null
            camera?.release()
            camera = null
        }
        dialog.show()
        dialog.window?.setLayout(-1, -1)
    }

    private fun toggleVoiceMessageRecording() {
        if (voiceRecorder != null) {
            stopVoiceMessageRecording(send = true)
            return
        }

        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_CHAT_AUDIO_PERMISSION)
            return
        }

        startVoiceMessageRecording()
    }

    @Suppress("DEPRECATION")
    private fun startVoiceMessageRecording() {
        val file = createChatMediaFile(prefix = "chat_voice_", suffix = ".m4a")
        voiceOutputFile = file
        voiceStartedAt = System.currentTimeMillis()

        try {
            voiceRecorder = MediaRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
        } catch (e: Exception) {
            voiceRecorder?.release()
            voiceRecorder = null
            voiceOutputFile = null
            voiceStartedAt = 0L
            Toast.makeText(this, "No se pudo iniciar la grabacion: ${e.message}", Toast.LENGTH_SHORT).show()
            return
        }

        updateVoiceRecordingUi(recording = true)
    }

    private fun stopVoiceMessageRecording(send: Boolean) {
        val recorder = voiceRecorder ?: return
        val file = voiceOutputFile
        val duration = (System.currentTimeMillis() - voiceStartedAt).coerceAtLeast(0L)

        try {
            recorder.stop()
        } catch (_: Exception) {
        } finally {
            recorder.release()
            voiceRecorder = null
            voiceOutputFile = null
            voiceStartedAt = 0L
            updateVoiceRecordingUi(recording = false)
        }

        if (send && file != null && file.exists() && file.length() > 0) {
            sendChatAttachmentUri(
                uri = Uri.fromFile(file),
                forcedKind = "AUDIO",
                fallbackName = file.name,
                forcedMimeType = "audio/mp4",
                durationMs = duration
            )
            Toast.makeText(this, "Mensaje de voz enviado.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun startVoiceCall(selection: ChatChannelSelection) {
        val peerId = (selection.destinoSendId ?: selection.destinoId)?.toIntOrNull()
        if (peerId == null || peerId <= 0) {
            Toast.makeText(this, "No se pudo identificar al contacto", Toast.LENGTH_SHORT).show()
            return
        }
        if (activeCallId != null) {
            Toast.makeText(this, "Ya hay una llamada en curso", Toast.LENGTH_SHORT).show()
            return
        }
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            pendingVoiceCallSelection = selection
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQUEST_VOICE_CALL_AUDIO_PERMISSION
            )
            return
        }
        beginOutgoingVoiceCall(selection, peerId, selection.destinoLabel ?: "Contacto")
    }

    private fun beginOutgoingVoiceCall(
        selection: ChatChannelSelection,
        peerId: Int,
        peerName: String
    ) {
        activeCallId = UUID.randomUUID().toString()
        activeCallPeerId = peerId
        activeCallPeerName = peerName
        activeCallSelection = selection
        activeCallOutgoing = true
        activeCallConnectedAt = 0L
        emitVoiceCall("voice_call_invite", JSONObject().put("caller_name", currentUser.nombreCompleto))
        showVoiceCallDialog("Llamando a $peerName", "Esperando respuesta", incoming = false)
    }

    override fun onSocketVoiceCallEvent(event: String, data: JSONObject) {
        val callId = data.optString("call_id")
        val fromId = data.optInt("from_personal_id", -1)
        if (callId.isBlank() || fromId <= 0) return

        if (event == "voice_call_invite") {
            if (activeCallId != null) {
                chatSocketManager?.emitVoiceCall("voice_call_reject", JSONObject().apply {
                    put("call_id", callId)
                    put("to_personal_id", fromId)
                    put("reason", "busy")
                })
                return
            }
            activeCallId = callId
            activeCallPeerId = fromId
            activeCallPeerName = data.optString("caller_name", "Contacto")
            activeCallSelection = null
            activeCallOutgoing = false
            activeCallConnectedAt = 0L
            PhoneWearListenerService.sendVoiceCallToWear(this, event, data)
            showVoiceCallDialog(
                "Llamada de $activeCallPeerName",
                "Llamada de voz entrante",
                incoming = true
            )
            return
        }
        if (callId != activeCallId || fromId != activeCallPeerId) return
        when (event) {
            "voice_call_accept" -> {
                ensureVoiceCallManager()
                showVoiceCallDialog(activeCallPeerName, "Conectando llamada", incoming = false)
                voiceCallManager?.createOffer()
            }
            "voice_call_reject" -> {
                Toast.makeText(this, "La llamada fue rechazada", Toast.LENGTH_SHORT).show()
                finishVoiceCall(false)
            }
            "voice_call_end" -> {
                PhoneWearListenerService.sendVoiceCallToWear(this, event, data)
                finishVoiceCall(false)
            }
            "voice_call_offer" -> {
                ensureVoiceCallManager()
                voiceCallManager?.acceptOffer(data.optString("sdp"))
            }
            "voice_call_answer" -> voiceCallManager?.acceptAnswer(data.optString("sdp"))
            "voice_call_ice" -> voiceCallManager?.addIce(data)
        }
    }

    private fun acceptIncomingVoiceCall() {
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQUEST_INCOMING_CALL_AUDIO_PERMISSION
            )
            return
        }
        emitVoiceCall("voice_call_accept")
        showVoiceCallDialog(activeCallPeerName, "Conectando llamada", incoming = false)
        PhoneWearListenerService.sendVoiceCallToWear(
            this,
            "voice_call_accept",
            JSONObject().put("call_id", activeCallId)
        )
    }

    private fun ensureVoiceCallManager() {
        if (voiceCallManager != null) return
        voiceCallManager = VoiceCallManager(
            context = this,
            onSignal = { event, payload -> runOnUiThread { emitVoiceCall(event, payload) } },
            onConnected = {
                runOnUiThread {
                    if (activeCallConnectedAt == 0L) activeCallConnectedAt = System.currentTimeMillis()
                    showVoiceCallDialog(activeCallPeerName, "Llamada en curso", incoming = false)
                }
            },
            onFailed = {
                runOnUiThread {
                    Toast.makeText(this, "No se pudo establecer la llamada", Toast.LENGTH_SHORT).show()
                    finishVoiceCall(true)
                }
            }
        )
    }

    private fun emitVoiceCall(event: String, extras: JSONObject = JSONObject()) {
        val callId = activeCallId ?: return
        val peerId = activeCallPeerId ?: return
        extras.put("call_id", callId)
        extras.put("to_personal_id", peerId)
        chatSocketManager?.emitVoiceCall(event, extras)
    }

    private fun showVoiceCallDialog(title: String, status: String, incoming: Boolean) {
        voiceCallDialog?.dismiss()
        val content = layoutInflater.inflate(R.layout.dialog_voice_call, null)
        val titleView = content.findViewById<TextView>(R.id.voiceCallTitle)
        val statusView = content.findViewById<TextView>(R.id.voiceCallStatus)
        val avatarView = content.findViewById<TextView>(R.id.voiceCallAvatar)
        val secondary = content.findViewById<ImageButton>(R.id.voiceCallSecondary)
        val primary = content.findViewById<ImageButton>(R.id.voiceCallPrimary)
        val secondaryLabel = content.findViewById<TextView>(R.id.voiceCallSecondaryLabel)
        val primaryLabel = content.findViewById<TextView>(R.id.voiceCallPrimaryLabel)

        titleView.text = title
        statusView.text = status
        avatarView.text = activeCallPeerName
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.take(1).uppercase() }
            .ifBlank { "SE" }

        val dialog = AlertDialog.Builder(this)
            .setView(content)
            .setCancelable(false)
            .create()
        if (incoming) {
            secondaryLabel.text = "Rechazar"
            primaryLabel.text = "Aceptar"
            secondary.setImageResource(R.drawable.ic_call_end)
            secondary.setBackgroundResource(R.drawable.bg_voice_call_control_end)
            primary.setImageResource(R.drawable.ic_call)
            primary.setBackgroundResource(R.drawable.bg_voice_call_control_accept)
            secondary.setOnClickListener {
                emitVoiceCall("voice_call_reject")
                finishVoiceCall(false)
            }
            primary.setOnClickListener { acceptIncomingVoiceCall() }
        } else {
            secondaryLabel.text = if (voiceCallMuted) "Activar micrófono" else "Silenciar"
            primaryLabel.text = "Finalizar"
            secondary.setImageResource(
                if (voiceCallMuted) R.drawable.ic_mic_off else R.drawable.ic_mic
            )
            secondary.contentDescription =
                if (voiceCallMuted) "Activar micrófono" else "Silenciar"
            secondary.setOnClickListener {
                voiceCallMuted = !voiceCallMuted
                voiceCallManager?.setMuted(voiceCallMuted)
                secondary.setImageResource(
                    if (voiceCallMuted) R.drawable.ic_mic_off else R.drawable.ic_mic
                )
                secondary.contentDescription =
                    if (voiceCallMuted) "Activar micrófono" else "Silenciar"
                secondaryLabel.text =
                    if (voiceCallMuted) "Activar micrófono" else "Silenciar"
            }
            primary.setOnClickListener { finishVoiceCall(true) }
        }
        voiceCallDialog = dialog
        dialog.setOnShowListener {
            dialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setDimAmount(0.72f)
                addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                setLayout((resources.displayMetrics.widthPixels * 0.82f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            }
        }
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.82f).toInt(),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    private fun finishVoiceCall(notifyPeer: Boolean) {
        if (notifyPeer && activeCallId != null) emitVoiceCall("voice_call_end")
        saveOutgoingCallInChat()
        activeCallId?.let { callId ->
            PhoneWearListenerService.sendVoiceCallToWear(
                this,
                "voice_call_end",
                JSONObject().put("call_id", callId)
            )
        }
        voiceCallDialog?.dismiss()
        voiceCallDialog = null
        voiceCallManager?.close()
        voiceCallManager = null
        activeCallId = null
        activeCallPeerId = null
        activeCallPeerName = ""
        activeCallSelection = null
        activeCallOutgoing = false
        activeCallConnectedAt = 0L
        voiceCallMuted = false
    }

    private fun saveOutgoingCallInChat() {
        if (!activeCallOutgoing) return
        val selection = activeCallSelection ?: return
        val connectedAt = activeCallConnectedAt
        val callText = if (connectedAt > 0L) {
            val elapsedSeconds = ((System.currentTimeMillis() - connectedAt) / 1000L).coerceAtLeast(1L)
            val minutes = elapsedSeconds / 60L
            val seconds = elapsedSeconds % 60L
            "Llamada de voz · %02d:%02d".format(minutes, seconds)
        } else {
            "Llamada no contestada"
        }
        sendChatMessage(
            text = callText,
            alert = false,
            destinatarioRol = selection.destinatarioRol,
            destinoTipo = selection.destinoTipo,
            destinoId = selection.destinoSendId ?: selection.destinoId,
            destinoLabel = selection.destinoLabel
        )
    }

    private fun updateVoiceRecordingUi(recording: Boolean) {
        val input = findViewById<EditText?>(R.id.msgInput)
        val indicator = findViewById<TextView?>(R.id.voiceRecordingIndicator)
        val attachment = findViewById<ImageButton?>(R.id.attachmentBtn)
        val send = findViewById<ImageButton?>(R.id.sendBtn)
        val microphone = findViewById<ImageButton?>(R.id.voiceBtn)

        input?.visibility = if (recording) View.GONE else View.VISIBLE
        indicator?.visibility = if (recording) View.VISIBLE else View.GONE
        attachment?.visibility = if (recording) View.GONE else View.VISIBLE
        send?.visibility = if (recording) View.GONE else View.VISIBLE
        microphone?.apply {
            setColorFilter(Color.parseColor(if (recording) "#69B4FF" else "#8FB6E8"))
            contentDescription = if (recording) "Detener y enviar audio" else "Mensaje de voz"
        }

        voiceTimerHandler.removeCallbacks(voiceTimerRunnable)
        if (recording) {
            updateVoiceRecordingIndicator()
            voiceTimerHandler.postDelayed(voiceTimerRunnable, 500L)
        }
    }

    private fun updateVoiceRecordingIndicator() {
        val elapsedSeconds = ((System.currentTimeMillis() - voiceStartedAt).coerceAtLeast(0L) / 1000L)
        val minutes = elapsedSeconds / 60L
        val seconds = elapsedSeconds % 60L
        findViewById<TextView?>(R.id.voiceRecordingIndicator)?.text =
            String.format(Locale.getDefault(), "●  Grabando audio  %d:%02d", minutes, seconds)
    }

    private fun decodeChatCameraPreview(uri: Uri) = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openFileDescriptor(uri, "r")?.use {
            BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, bounds)
        }
        var sample = 1
        while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
        }
        contentResolver.openFileDescriptor(uri, "r")?.use {
            BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, options)
        }
    }.getOrNull()

    private fun copyChatCameraFile(sourceUri: Uri): Uri? = runCatching {
        val file = createChatMediaFile("chat_camera_", ".jpg")
        contentResolver.openInputStream(sourceUri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        } ?: return@runCatching null
        check(file.length() > 0L) { "La foto de cámara está vacía" }
        FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
    }.onFailure {
        android.util.Log.e("CHAT_ATTACHMENT", "No se pudo copiar la foto de cámara", it)
    }.getOrNull()

    private fun sendChatAttachmentUri(
        uri: Uri,
        forcedKind: String?,
        fallbackName: String?,
        forcedMimeType: String? = null,
        durationMs: Long? = null,
        caption: String? = null,
        preservedLocation: Pair<String?, String?>? = null,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        val mimeType = forcedMimeType ?: contentResolver.getType(uri) ?: "application/octet-stream"
        val kind = forcedKind ?: when {
            mimeType.startsWith("image/") -> "IMAGE"
            mimeType.startsWith("video/") -> "VIDEO"
            mimeType.startsWith("audio/") -> "AUDIO"
            else -> "FILE"
        }

        val destination = pendingChatAttachmentDestination
        val currentLocation = if (lastKnownLat != null && lastKnownLon != null) {
            lastKnownLat!! to lastKnownLon!!
        } else {
            null
        }
        val locationType = preservedLocation?.first?.takeIf { !it.isNullOrBlank() }
        val locationId = preservedLocation?.second?.takeIf { !it.isNullOrBlank() }
        val imageLocationId = locationId ?: currentLocation?.let { "${it.first},${it.second}" }
        val locationCaption = imageLocationId?.split(",")?.let { parts ->
            val lat = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
            val lon = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
            if (lat != null && lon != null) {
                String.format(Locale.US, "LAT: %.5f, LON: %.5f\nVer ubicación", lat, lon)
            } else {
                "$imageLocationId\nVer ubicación"
            }
        }
        val baseCaption = caption?.let { original ->
            if (locationId.isNullOrBlank()) original
            else "$original\n$locationId\nVer ubicación"
        }
        val preservedCaption = if (!locationCaption.isNullOrBlank()) {
            if (baseCaption.isNullOrBlank()) locationCaption
            else if (baseCaption.contains("Ver ubicación", ignoreCase = true)) baseCaption
            else "$baseCaption\n$locationCaption"
        } else {
            baseCaption
        }
        val fileName = queryDisplayName(uri) ?: fallbackName ?: defaultAttachmentName(kind, mimeType)
        if (kind == "VIDEO") cacheChatVideoThumbnail(uri, fileName)
        chatController.sendAttachment(
            uri = uri,
            fileName = fileName,
            mimeType = mimeType,
            attachmentKind = kind,
            destinatarioRol = destination?.destinatarioRol,
            destinoTipo = destination?.destinoTipo?.takeIf { it.isNotBlank() } ?: locationType ?: currentLocation?.let { "UBICACION" },
            destinoId = destination?.destinoId?.takeIf { it.isNotBlank() } ?: locationId ?: currentLocation?.let { "${it.first},${it.second}" },
            destinoLabel = destination?.destinoLabel?.takeIf { it.isNotBlank() } ?: locationId?.let { "UBICACION:$it" } ?: currentLocation?.let { "UBICACION:${it.first},${it.second}" },
            durationMs = durationMs,
            caption = preservedCaption,
            onComplete = onComplete
        )
    }

    private fun queryDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return File(uri.path.orEmpty()).name
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private fun defaultAttachmentName(kind: String, mimeType: String): String {
        val suffix = when {
            mimeType == "image/png" -> ".png"
            mimeType.startsWith("image/") -> ".jpg"
            mimeType.startsWith("video/") -> ".mp4"
            mimeType.startsWith("audio/") -> ".m4a"
            else -> ".bin"
        }
        return "${kind.lowercase()}_${System.currentTimeMillis()}$suffix"
    }

    private fun createChatMediaFile(prefix: String, suffix: String): File {
        val dir = File(cacheDir, "chat_media").apply { mkdirs() }
        return File.createTempFile(prefix, suffix, dir)
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun requestChatNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (hasPermission(Manifest.permission.POST_NOTIFICATIONS)) return

        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
            REQUEST_CHAT_NOTIFICATION_PERMISSION
        )
    }

    private fun loadChatHistoryIfNeeded() {
        chatController.loadHistoryIfNeeded()
    }

    override fun getChatOperationId(): Int = currentOperation.id

    override fun getChatToken(): String = AuthManager.getToken(this)

    override fun getChatCurrentUser(): User = currentUser

    override fun getChatPersonal(): List<PersonalItem> = personalList

    override fun getChatContentResolver(): android.content.ContentResolver = contentResolver
    override fun getChatLastLocation(): Pair<Double, Double>? =
        if (lastKnownLat != null && lastKnownLon != null) lastKnownLat!! to lastKnownLon!! else null

    fun openChatLocation(lat: Double, lon: Double) {
        panelNavigationController.showPanel(Panel.NONE)
        cesiumWebController.centerOnLocation(lat, lon, zoom = 500, follow = false)
    }

    private fun cacheChatVideoThumbnail(uri: Uri, fileName: String) {
        runCatching {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(this, uri)
            val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return@runCatching
            File(cacheDir, "chat_thumb_$fileName.jpg").outputStream().use {
                frame.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it)
            }
            frame.recycle()
            retriever.release()
        }
    }

    override fun forwardChatAttachment(
        file: File,
        destinations: List<ChatChannelSelection>,
        sourceMessage: ChatMessage,
        attachmentKind: String
    ) {
        if (!file.exists() || file.length() == 0L || destinations.isEmpty()) return
        val uri = Uri.fromFile(file)
        val sourceLocationId = sourceMessage.destinoId?.takeIf { it.contains(",") }
            ?: sourceMessage.destinoLabel?.removePrefix("UBICACION:")?.takeIf { it.contains(",") }
            ?: Regex(
                "LAT\\s*:\\s*(-?\\d+(?:[.,]\\d+)?)\\s*,?\\s*LON\\s*:\\s*(-?\\d+(?:[.,]\\d+)?)",
                RegexOption.IGNORE_CASE
            ).find(sourceMessage.text)?.destructured?.let { (lat, lon) -> "$lat,$lon" }
            ?: Regex("(-?\\d+(?:[.,]\\d+)?)\\s*,\\s*(-?\\d+(?:[.,]\\d+)?)")
                .find(sourceMessage.text)?.value
        destinations.forEach { destination ->
            pendingChatAttachmentDestination = ChatAttachmentDestination(
                destinatarioRol = destination.destinatarioRol,
                destinoTipo = destination.destinoTipo,
                destinoId = destination.destinoSendId ?: destination.destinoId,
                destinoLabel = destination.destinoLabel
            )
            sendChatAttachmentUri(
                uri = uri,
                forcedKind = attachmentKind,
                fallbackName = file.name,
                forcedMimeType = if (attachmentKind == "IMAGE") "image/jpeg" else "video/mp4"
                , caption = sourceMessage.text,
                preservedLocation = "UBICACION" to sourceLocationId
            )
        }
        val label = if (attachmentKind == "IMAGE") "Imagen" else if (attachmentKind == "VIDEO") "Video" else "Adjunto"
        Toast.makeText(this, "$label enviado a ${destinations.size} chats", Toast.LENGTH_SHORT).show()
    }

    override fun forwardChatMessages(
        messages: List<ChatMessage>,
        destinations: List<ChatChannelSelection>
    ) {
        if (messages.isEmpty() || destinations.isEmpty()) return
        messages.filter { it.type != MessageType.SYSTEM }.forEach { message ->
            val attachmentUrl = message.attachmentUrl?.takeIf { it.isNotBlank() }
            if (attachmentUrl == null) {
                val forwardedText = message.text.trim()
                if (forwardedText.isNotBlank()) {
                    destinations.forEach { destination ->
                        chatController.sendMessage(
                            text = forwardedText,
                            alert = message.type == MessageType.ALERT,
                            destinatarioRol = destination.destinatarioRol,
                            destinoTipo = destination.destinoTipo,
                            destinoId = destination.destinoSendId ?: destination.destinoId,
                            destinoLabel = destination.destinoLabel
                        )
                    }
                }
                return@forEach
            }

            Thread {
                val kind = message.attachmentKind.orEmpty().uppercase().ifBlank { "FILE" }
                val extension = when (kind) {
                    "IMAGE" -> ".jpg"
                    "VIDEO" -> ".mp4"
                    "AUDIO" -> ".m4a"
                    else -> message.attachmentName?.substringAfterLast('.', "bin")?.let { ".$it" } ?: ".bin"
                }
                val fullUrl = if (attachmentUrl.startsWith("http://") || attachmentUrl.startsWith("https://")) {
                    attachmentUrl
                } else {
                    "${com.operaciones.operaciones_android.config.ApiConfig.BASE_URL}${if (attachmentUrl.startsWith('/')) "" else "/"}$attachmentUrl"
                }
                val downloaded = runCatching {
                    val request = okhttp3.Request.Builder().url(fullUrl).apply {
                        AuthManager.getToken(this@MainActivity).takeIf { it.isNotBlank() }
                            ?.let { addHeader("Authorization", "Bearer $it") }
                    }.build()
                    httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) error("HTTP ${response.code}")
                        val file = File(cacheDir, "forward_${System.currentTimeMillis()}$extension")
                        response.body?.byteStream()?.use { input ->
                            file.outputStream().use { output -> input.copyTo(output) }
                        } ?: error("Adjunto vacío")
                        file.takeIf { it.length() > 0L } ?: error("Adjunto vacío")
                    }
                }.getOrNull()
                runOnUiThread {
                    if (downloaded == null) {
                        Toast.makeText(this, "No se pudo preparar un adjunto", Toast.LENGTH_SHORT).show()
                    } else {
                        forwardChatAttachment(downloaded, destinations, message, kind)
                    }
                }
            }.start()
        }
        Toast.makeText(this, "Reenviando ${messages.size} mensajes", Toast.LENGTH_SHORT).show()
    }

    override fun getChatReadMessageIds(): Set<Int> {
        val key = "${currentOperation.id}_${currentUser.tabla}_${currentUser.id}"
        return getSharedPreferences("chat_read_state", MODE_PRIVATE)
            .getStringSet(key, emptySet())
            .orEmpty()
            .mapNotNull(String::toIntOrNull)
            .toSet()
    }

    override fun saveChatReadMessageIds(ids: Set<Int>) {
        val key = "${currentOperation.id}_${currentUser.tabla}_${currentUser.id}"
        getSharedPreferences("chat_read_state", MODE_PRIVATE)
            .edit()
            .putStringSet(key, ids.map(Int::toString).toSet())
            .apply()
    }

    override fun onChatMessageAdded(message: ChatMessage, visibleInActiveChat: Boolean) {
        if (isChatPanelActive() && chatContactsVisible) {
            runOnUiThread { inflateChatPanelForSelection(null) }
        }
        if (message.isMine && message.type != MessageType.ALERT) return
        if (message.type == MessageType.SYSTEM) return

        // Las alertas se presentan mediante el aviso de emergencia, no como un
        // mensaje del chat ni como una notificaci\u00f3n de conversaci\u00f3n.
        if (!message.isMine && message.type != MessageType.ALERT &&
            ::chatNotificationController.isInitialized && ::currentOperation.isInitialized) {
            if (isChatPanelActive() && visibleInActiveChat) {
                chatNotificationController.cancelMessage(message)
            } else {
                chatNotificationController.showNewMessage(message, currentOperation.nombre)
            }
        }

        if (message.type == MessageType.ALERT && !message.isMine) {
            showDirectedAlertBanner(message)
            if (::emergencyVisualAlertController.isInitialized) {
                emergencyVisualAlertController.flashScreen()
            }
            if (::cesiumWebController.isInitialized) {
                val directedTargetId = if (message.isMine) {
                    message.destinoId
                        ?.split(',')
                        ?.firstNotNullOfOrNull { it.trim().toIntOrNull() }
                } else {
                    null
                }
                val emergencyLocation = emergencyLocationFromText(message.text)
                if (directedTargetId != null) {
                    cesiumWebController.pulseEmergencyPersonal(directedTargetId)
                } else if (emergencyLocation != null) {
                    cesiumWebController.pulseEmergencyAtLocation(
                        message.idPersonal ?: -1,
                        emergencyLocation.first,
                        emergencyLocation.second
                    )
                } else {
                    message.idPersonal?.let { idPersonal ->
                        cesiumWebController.pulseEmergencyPersonal(idPersonal)
                    }
                }
            }
        }
    }

    override fun onChatVisibleMessagesRead(messages: List<ChatMessage>) {
        if (!isChatPanelActive() || !::chatNotificationController.isInitialized) return
        chatNotificationController.cancelMessages(messages)
    }

    private fun emergencyLocationFromText(text: String): Pair<Double, Double>? {
        val match = Regex(
            """UBICACI(?:ON|.N):\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)""",
            RegexOption.IGNORE_CASE
        ).find(text) ?: return null

        val lat = match.groupValues.getOrNull(1)?.toDoubleOrNull() ?: return null
        val lon = match.groupValues.getOrNull(2)?.toDoubleOrNull() ?: return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return lat to lon
    }

    private fun jsString(value: String): String =
        value
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", " ")
            .replace("\r", " ")

    private fun shouldShowSelfLocationMarker(): Boolean =
        !::currentUser.isInitialized || currentUser.idDispositivo == null

    private fun dispositivoLabel(dispositivo: DispositivoItem?, fallback: String): String =
        dispositivo?.let {
            listOf(it.tipo, it.marca, it.modelo)
                .filter { value -> value.isNotBlank() }
                .joinToString(" ")
                .ifBlank { fallback }
        } ?: fallback

    override fun inflateOperationPanel() {
        applyPanelContentSize(expanded = false)
        panelRenderer.inflateOperationPanel(
            panelContent = panelContent,
            operation = currentOperation
        )
    }

    private fun updateSimulationRouteFromRoutesJson(routesJson: String) {
        simulationController.updateRoutesFromJson(routesJson)
    }

    private fun updateSimulationRouteFromRouteJson(routeJson: String) {
        simulationController.updateRouteFromJson(routeJson)
    }

    private fun handleSimulationRouteDeleted(idRoute: Int = -1) {
        simulationController.handleRouteDeleted(idRoute)
    }

    private fun stopSimulation() {
        if (::simulationController.isInitialized) {
            simulationController.stop()
        }
    }

    override fun shouldShowSimulationButton(): Boolean =
        ::simulationController.isInitialized && simulationController.canRun()

    override fun isSimulationActive(): Boolean =
        ::simulationController.isInitialized && simulationController.isActive

    override fun toggleSimulation() {
        simulationController.toggle()
    }

    override fun getSimulationOperation(): Operation = currentOperation

    override fun getSimulationUser(): User = currentUser

    override fun getSimulationPersonal(): List<PersonalItem> = personalList

    override fun getSimulationVehiculos(): List<VehiculoItem> = vehiculosList

    override fun getSimulationEquipos(): List<EquipoItem> = equiposList

    override fun getSimulationOperationLat(): Double = opLat

    override fun getSimulationOperationLon(): Double = opLon

    override fun getSimulationLastKnownLat(): Double? = lastKnownLat

    override fun getSimulationLastKnownLon(): Double? = lastKnownLon

    fun getLastKnownLocationPair(): Pair<Double, Double>? {
        val lat = lastKnownLat
        val lon = lastKnownLon
        return if (lat != null && lon != null) Pair(lat, lon) else null
    }

    override fun hasSimulationSocket(): Boolean = chatSocketManager != null

    override fun fetchSimulationPersonal() {
        fetchPersonalPanelData()
    }

    override fun fetchSimulationVehiculos() {
        fetchVehiculosPanelData()
    }

    override fun fetchSimulationEquipos() {
        fetchEquiposPanelData()
    }

    override fun emitSimulationPersonalTracking(
        idPersonal: Int,
        lat: Double,
        lon: Double,
        apodo: String,
        rol: String
    ) {
        chatSocketManager?.emitTracking(
            idPersonal = idPersonal,
            lat = lat,
            lon = lon,
            apodo = apodo,
            rol = rol
        )
    }

    override fun emitSimulationVehiculoTracking(
        idVehiculo: Int,
        lat: Double,
        lon: Double,
        alias: String
    ) {
        chatSocketManager?.emitTrackingVehiculo(
            idVehiculo = idVehiculo,
            lat = lat,
            lon = lon,
            alias = alias
        )
    }

    override fun emitSimulationEquipoTracking(
        idEquipo: Int,
        lat: Double,
        lon: Double,
        label: String,
        categoria: String,
        tipoEquipo: String,
        numeroSerie: String,
        altitud: Double?,
        speedKmh: Double?,
        headingDegrees: Double?,
        accuracyMeters: Float?
    ) {
        chatSocketManager?.emitTrackingEquipo(
            idEquipo = idEquipo,
            lat = lat,
            lon = lon,
            nombre = label,
            categoria = categoria,
            tipoEquipo = tipoEquipo,
            numeroSerie = numeroSerie,
            altitud = altitud,
            speedKmh = speedKmh,
            headingDegrees = headingDegrees,
            accuracyMeters = accuracyMeters
        )
    }

    override fun isSimulationCesiumReady(): Boolean = isCesiumReady

    override fun updateSimulationPersonalOnMap(idPersonal: Int, lat: Double, lon: Double, label: String) {
        cesiumWebController.evaluate(
            "if(typeof updateTrackingPersonal === 'function') updateTrackingPersonal($idPersonal, $lat, $lon, '${jsString(label)}')"
        )
    }

    override fun updateSimulationVehiculoOnMap(idVehiculo: Int, lat: Double, lon: Double, label: String) {
        cesiumWebController.evaluate(
            "if(typeof updateTrackingVehiculo === 'function') updateTrackingVehiculo($idVehiculo, $lat, $lon, '${jsString(label)}')"
        )
    }

    override fun updateSimulationEquipoOnMap(
        idEquipo: Int,
        lat: Double,
        lon: Double,
        label: String,
        categoria: String,
        tipoEquipo: String,
        numeroSerie: String,
        headingDegrees: Double?
    ) {
        val meta = JSONObject()
            .put("categoria", categoria)
            .put("tipo_equipo", tipoEquipo)
            .put("nombre", label)
            .put("numero_serie", numeroSerie)
            .apply { headingDegrees?.let { put("rumbo_grados", it) } }
        cesiumWebController.evaluate(
            "if(typeof updateTrackingEquipo === 'function') updateTrackingEquipo($idEquipo, $lat, $lon, '${jsString(label)}', ${meta})"
        )
    }

    override fun updateSimulationPersonalPanel(idPersonal: Int, lat: Double, lon: Double) {
        panelRenderer.updatePersonalLocation(idPersonal, lat, lon)
    }

    override fun updateSimulationEquipoPanel(idEquipo: Int, lat: Double, lon: Double) {
        if (recordEquipoLocation(idEquipo, lat, lon)) {
            panelRenderer.updateEquipoLocation(idEquipo, lat, lon)
        }
    }

    override fun inflateChatPanel() {
        inflateChatPanelForSelection(null)
    }

    override fun onChatUnreadCountsChanged() {
        runOnUiThread {
            val unreadCount = chatController.totalUnreadCount()
            chatUnreadBadge.text = if (unreadCount > 99) "99+" else unreadCount.toString()
            chatUnreadBadge.visibility = if (unreadCount > 0) View.VISIBLE else View.GONE
            chatUnreadBadge.contentDescription = "$unreadCount mensajes no leídos"

            if (isChatPanelActive() && chatContactsVisible) {
                inflateChatPanelForSelection(null)
            }
        }
    }

    private fun inflateChatPanelForSelection(initialSelection: ChatChannelSelection?) {
        applyPanelContentSize(expanded = true)
        initialSelection?.let { chatController.setActiveSelection(it) }
        chatController.refreshVisibleMessages(notify = false)
        lateinit var showChat: (ChatChannelSelection) -> Unit

        fun showContacts() {
            chatContactsVisible = true
            chatController.setConversationOpen(false)
            panelContent.removeAllViews()
            panelRenderer.inflateChatContacts(
                panelContent = panelContent,
                currentUser = currentUser,
                personalList = personalList,
                vehiculosList = vehiculosList,
                onBack = {
                    panelNavigationController.showPanel(PanelNavigationController.Panel.NONE)
                },
                unreadCountFor = chatController::unreadCountFor,
                lastMessageFor = chatController::lastMessagePreviewFor,
                onChannelsListed = chatController::clearUnreadOutside,
                onContactSelected = { selection ->
                    chatController.setActiveSelection(selection)
                    chatController.refreshVisibleMessages(notify = false)
                    showChat(selection)
                }
            )
        }

        fun chatTitle(selection: ChatChannelSelection): String =
            selection.destinoLabel?.takeIf { it.isNotBlank() }
                ?: selection.type.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }

        showChat = { selection ->
            chatContactsVisible = false
            chatController.setConversationOpen(true)
            panelContent.removeAllViews()

            val isGroupChat = selection.type.uppercase() in listOf("GRUPO", "FLOTILLA", "GLOBAL", "CETS")
            val membersList = if (isGroupChat) {
                val typeUpper = selection.type.uppercase()
                personalList.filter { person ->
                    when (typeUpper) {
                        "GLOBAL" -> true
                        "CETS" -> person.rol.equals("CET", ignoreCase = true)
                        "GRUPO" -> {
                            person.idGrupoOperacion?.toString() == selection.destinoId ||
                                person.grupoNombre == selection.destinoId ||
                                person.grupoNombre == selection.destinoLabel
                        }
                        "FLOTILLA" -> {
                            person.idGrupoPadre?.toString() == selection.destinoId ||
                                person.grupoPadreNombre == selection.destinoId ||
                                person.grupoPadreNombre == selection.destinoLabel ||
                                person.cetFlotilla == selection.destinoId ||
                                person.cetFlotilla == selection.destinoLabel
                        }
                        else -> false
                    }
                }.map { person ->
                    ChatGroupMember(
                        id = person.idPersonal.toString(),
                        label = ("${person.nombre} ${person.apellido}").trim().ifBlank { person.apodo }.ifBlank { "Personal ${person.idPersonal}" },
                        role = person.rol
                    )
                }
            } else {
                emptyList()
            }

            val refs = panelRenderer.inflateChatPanel(
                panelContent = panelContent,
                messages = chatController.visibleMessages,
                currentUser = currentUser,
                personalList = personalList,
                vehiculosList = vehiculosList,
                initialSelection = selection,
                onFilterChanged = { changedSelection ->
                    chatController.setActiveSelection(changedSelection)
                    chatController.markActiveSelectionRead()
                    markVisibleChatMessagesRead()
                },
                headerTitle = chatTitle(selection),
                headerSubtitle = null,
                isGroup = isGroupChat && membersList.isNotEmpty(),
                groupMembers = membersList,
                onGroupMemberSelected = { member ->
                    val sel = ChatChannelSelection(
                        type = "${member.role.uppercase()}_SPECIFIC",
                        destinatarioRol = member.role.uppercase(),
                        destinoTipo = member.role.uppercase(),
                        destinoId = member.id,
                        destinoLabel = member.label,
                        destinoSendId = member.id
                    )
                    chatController.setActiveSelection(sel)
                    chatController.refreshVisibleMessages(notify = false)
                    showChat(sel)
                },
                onBack = { showContacts() }
            )

            chatController.bindPanel(refs)
            chatController.refreshVisibleMessages()
            markVisibleChatMessagesRead()
        }

        if (initialSelection != null) {
            showChat(initialSelection)
        } else {
            showContacts()
        }
        loadChatHistoryIfNeeded()
    }

    override fun inflatePersonalPanel() {
        applyPanelContentSize(expanded = false)
        panelRenderer.inflatePersonalPanel(
            panelContent = panelContent,
            personalList = personalList,
            currentUser = currentUser
        )

        if (currentOperation.id > 0 && personalList.isEmpty()) {
            fetchPersonalPanelData()
        }
    }

    override fun inflateVehiculoPanel() {
        applyPanelContentSize(expanded = false)
        panelRenderer.inflateVehiculoPanel(
            panelContent = panelContent,
            vehiculosList = vehiculosList
        )

        if (currentOperation.id > 0 && vehiculosList.isEmpty()) {
            fetchVehiculosPanelData()
        }
    }

    override fun inflateEquipoPanel() {
        applyPanelContentSize(expanded = false)
        panelRenderer.inflateEquipoPanel(
            panelContent = panelContent,
            equiposList = equiposList
        )
        refreshEquipmentLocationsFromAssignments()

        if (currentOperation.id > 0 && equiposList.isEmpty()) {
            fetchEquiposPanelData()
        }
    }

    override fun inflateDispositivoPanel() {
        applyPanelContentSize(expanded = false)
        panelRenderer.inflateDispositivoPanel(
            panelContent = panelContent,
            dispositivosList = dispositivosList
        )

        if (currentOperation.id > 0 && dispositivosList.isEmpty()) {
            fetchDispositivosPanelData()
        }
    }

    override fun onResume() {
        super.onResume()
        if (chatSocketManager?.isConnected() != true) {
            chatSocketManager?.connect()
        }
        if (::locationHelper.isInitialized) {
            locationHelper.requestLocationPermissionOrStart()
        }
        if (::mediaStreamController.isInitialized) {
            mediaStreamController.updateButton()
        }
        if (isCesiumReady) {
            syncMapStateFromBackend()
        }
    }

    override fun onStop() {
        super.onStop()
        stopSimulation()
        if (::locationHelper.isInitialized) {
            locationHelper.stopLocationUpdates()
        }
    }

    fun showMilitarySymbolFormFromBridge(lat: Double, lon: Double) {
        mapObjectsController.showMilitarySymbolFormFromBridge(lat, lon)
    }

    fun showMapActionDialogFromBridge(lat: Double, lon: Double): Boolean {
        return mapObjectsController.showMapActionDialogFromBridge(lat, lon)
    }

    fun deleteMapObjectFromBridge(payloadJson: String) {
        mapObjectsController.deleteMapObjectFromBridge(payloadJson)
    }

    fun applyOperationViewFromBridge() {
        isCesiumReady = true
        cesiumWebController.applyOperationView()
        mapDataController.applyOperationView()
        geoMessagesById.forEach { (id, geoMsg) ->
            cesiumWebController.addGeoMsgToMap(id, geoMsg.lat, geoMsg.lon, geoMsg.text, geoMsg.author, geoMsg.isPublic, geoMsg.ownerId)
        }
    }

    fun getCurrentUserRoleForBridge(): String = currentUser.rol.name

    fun getCurrentOperationNameForBridge(): String = currentOperation.nombre

    fun getCurrentOperationIdForBridge(): Int = currentOperation.id

    fun getCurrentUserIdForBridge(): Int = currentUser.id

    fun getCurrentUserTableForBridge(): String = currentUser.tabla

    fun publishPoiFromBridge(idPoi: Int) {
        mapObjectsController.publishPoiById(idPoi)
    }

    fun onPoiVisibilityToggled(poiId: Int, isPublic: Boolean) {
        mapObjectsController.setPoiVisibility(poiId, isPublic)
    }

    fun editPoiFromBridge(payloadJson: String) {
        mapObjectsController.editPoiFromBridge(payloadJson)
    }

    fun onRouteCreatedFromBridge(payloadJson: String) {
        mapObjectsController.onRouteCreatedFromBridge(payloadJson)
    }

    fun sendClearRouteToBackend() {
        mapObjectsController.sendClearRouteToBackend()
    }

    fun setupObjectToolsMenu() {
        mapObjectsController.setupObjectToolsMenu()
    }

    private fun setupMapToolsDrawer() {
        val btnMapToolsDrawer = findViewById<View>(R.id.btnMapToolsDrawer)
        val mapToolsDrawer = findViewById<View>(R.id.mapToolsDrawer)
        val btnCloseMapToolsDrawer = findViewById<View>(R.id.btnCloseMapToolsDrawer)
        val baseLayerButtons = listOf(R.id.btnLayerMap, R.id.btnLayerSatellite)
        val activeToolButtons = listOf(
            R.id.btnMeasureDistance, R.id.btnMeasureArea, R.id.btnLayerGeoMsg,
            R.id.btnDrawLine, R.id.btnDrawZone, R.id.btnDrawRectangle, R.id.btnDrawRadius
        )
        fun selectDrawerButton(buttonIds: List<Int>, selectedId: Int?) {
            buttonIds.forEach { buttonId ->
                findViewById<View>(buttonId)?.isSelected = buttonId == selectedId
            }
        }
        findViewById<TextView>(R.id.tvMapDrawerUser)?.text =
            currentUser.nombreCompleto.trim()
                .ifBlank { currentUser.username.trim() }
                .ifBlank { "Usuario" }

        btnMapToolsDrawer?.setOnClickListener {
            val isVisible = mapToolsDrawer?.visibility == View.VISIBLE
            mapToolsDrawer?.visibility = if (isVisible) View.GONE else View.VISIBLE
            if (!isVisible) refreshOfflineStorageUsage()
        }

        btnCloseMapToolsDrawer?.setOnClickListener {
            mapToolsDrawer?.visibility = View.GONE
        }

        findViewById<View>(R.id.btnLayerMap)?.setOnClickListener {
            selectDrawerButton(baseLayerButtons, R.id.btnLayerMap)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.setMobileBaseLayer("map")
        }

        findViewById<View>(R.id.btnLayerSatellite)?.setOnClickListener {
            selectDrawerButton(baseLayerButtons, R.id.btnLayerSatellite)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.setMobileBaseLayer("satellite")
        }

        findViewById<View>(R.id.btnDownloadArea)?.setOnClickListener {
            mapToolsDrawer?.visibility = View.GONE
            startOfflineAreaDownload()
        }

        findViewById<View>(R.id.btnClearOfflineMaps)?.setOnClickListener {
            if (offlineAreaDownloader.isRunning) {
                Toast.makeText(this, "Espera a que termine o cancela la descarga", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            showStyledConfirm(
                title = "Vaciar mapas",
                highlight = "Mapas offline",
                message = "Se borrarán todas las zonas guardadas en el teléfono. Sin conexión al servidor el mapa ya no se verá en esas zonas.",
                confirmText = "Vaciar"
            ) {
                Thread {
                    OfflineTileStore.clear(this)
                    runOnUiThread {
                        cesiumWebController.clearOfflineMapCache()
                        refreshOfflineStorageUsage()
                        Toast.makeText(this, "Mapas offline eliminados", Toast.LENGTH_SHORT).show()
                    }
                }.start()
            }
        }

        findViewById<View>(R.id.btnMeasureDistance)?.setOnClickListener {
            selectDrawerButton(activeToolButtons, R.id.btnMeasureDistance)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.startMobileMapTool("distance")
        }

        findViewById<View>(R.id.btnMeasureArea)?.setOnClickListener {
            selectDrawerButton(activeToolButtons, R.id.btnMeasureArea)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.startMobileMapTool("area")
        }

        findViewById<View>(R.id.btnCreateRoute)?.setOnClickListener {
            mapToolsDrawer?.visibility = View.GONE
            showCreateRouteDialog()
        }

        findViewById<View>(R.id.btnLayerMgrs)?.setOnClickListener {
            mapToolsDrawer?.visibility = View.GONE
            isMgrsActive = !isMgrsActive
            findViewById<View>(R.id.btnLayerMgrs)?.isSelected = isMgrsActive
            cesiumWebController.evaluate("(function(){ if(typeof toggleMgrsGrid==='function') toggleMgrsGrid($isMgrsActive); })();")
            chatSocketManager?.emitMgrsToggled(isMgrsActive)
        }

        findViewById<View>(R.id.btnLayerGeoMsg)?.setOnClickListener {
            selectDrawerButton(activeToolButtons, R.id.btnLayerGeoMsg)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.startGeoMsgMode()
            Toast.makeText(this, "Toca el mapa en la ubicación del Mensaje Geo-anclado", Toast.LENGTH_LONG).show()
        }

        findViewById<View>(R.id.btnPlaceMilSymbol)?.setOnClickListener {
            selectDrawerButton(activeToolButtons, null)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.startMilSymbolMode()
            Toast.makeText(this, "Toca el mapa donde quieres colocar el símbolo militar", Toast.LENGTH_LONG).show()
        }

        findViewById<View>(R.id.btnLayerSectors)?.setOnClickListener {
            mapToolsDrawer?.visibility = View.GONE
            showSectorsDialog()
        }

        findViewById<View>(R.id.btnDrawLine)?.setOnClickListener {
            selectDrawerButton(activeToolButtons, R.id.btnDrawLine)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.startMobileMapTool("line")
        }

        findViewById<View>(R.id.btnDrawZone)?.setOnClickListener {
            selectDrawerButton(activeToolButtons, R.id.btnDrawZone)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.startMobileMapTool("zone")
        }

        findViewById<View>(R.id.btnDrawRectangle)?.setOnClickListener {
            selectDrawerButton(activeToolButtons, R.id.btnDrawRectangle)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.startMobileMapTool("rectangle")
        }

        findViewById<View>(R.id.btnDrawRadius)?.setOnClickListener {
            selectDrawerButton(activeToolButtons, R.id.btnDrawRadius)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.startMobileMapTool("radius")
        }

        findViewById<View>(R.id.btnClearMapTools)?.setOnClickListener {
            selectDrawerButton(activeToolButtons, null)
            mapToolsDrawer?.visibility = View.GONE
            cesiumWebController.clearMobileMapTools()
        }

        findViewById<View>(R.id.btnMapDrawerLogout)?.setOnClickListener {
            mapToolsDrawer?.visibility = View.GONE
            showLogoutDialog()
        }
    }

    private fun showDirectedAlertBanner(message: ChatMessage) {
        if (!::directedAlertStack.isInitialized) return
        val sender = message.user.trim().ifBlank { "Personal" }
        val senderRecord = message.idPersonal?.let { senderId ->
            personalList.firstOrNull { it.idPersonal == senderId }
        }
        val senderName = senderRecord?.let { person ->
            listOf(person.nombre, person.apellido)
                .joinToString(" ") { it.trim() }
                .ifBlank { person.apodo.trim() }
        }?.takeIf { it.isNotBlank() } ?: alertSenderName(sender)
        val rank = abbreviateRank(senderRecord?.puesto.orEmpty())
            .ifBlank { alertSenderRank(sender) }
        val senderWithRank = listOf(rank, senderName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "Personal" }

        val content = message.text
        val isLifeLine = Regex("LINEA\\s+DE\\s+VIDA", RegexOption.IGNORE_CASE).containsMatchIn(content)
        val location = emergencyLocationFromText(content)
        fun field(label: String): String = Regex(
            "^${Regex.escape(label)}\\s*:\\s*(.+)$",
            setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
        ).find(content)?.groupValues?.getOrNull(1)?.trim().orEmpty().ifBlank { "no disponible" }
        val heartRate = field("FRECUENCIA CARDIACA")
        val oxygen = field("OXIGENO EN SANGRE")
        val respiration = field("FRECUENCIA RESPIRATORIA")
        val temperature = field("TEMPERATURA CORPORAL")
        val bloodPressure = field("PRESION ARTERIAL")
        val deviceLabel = field("DISPOSITIVO").takeUnless { it == "no disponible" }
            ?: Regex("^ALERTA\\s+DESDE\\s+(.+)$", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
                .find(content)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val formattedDeviceLabel = formatEmergencyDeviceLabel(deviceLabel)
        val criticalAlerts = directedAlertCriticalVitals(
            heartRate, oxygen, respiration, temperature, bloodPressure
        )

        runOnUiThread {
            val key = message.id?.toString()
                ?: "${message.idPersonal ?: message.user}-${message.text.hashCode()}"
            val card = activeDirectedAlerts[key]?.second ?: layoutInflater
                .inflate(R.layout.view_directed_alert, directedAlertStack, false)
                .also { newCard ->
                    activeDirectedAlerts[key] = message to newCard
                    // La alerta mas reciente siempre queda arriba de las anteriores.
                    directedAlertStack.addView(newCard, 0)
                    newCard.findViewById<View>(R.id.btnDismissDirectedAlert).setOnClickListener {
                        activeDirectedAlerts.remove(key)?.let { (alert, view) ->
                            clearDirectedEmergencyPulse(alert)
                            directedAlertStack.removeView(view)
                        }
                    }
                    newCard.findViewById<View>(R.id.btnViewDirectedAlert).setOnClickListener {
                        val alert = activeDirectedAlerts[key]?.first ?: return@setOnClickListener
                        val alertLocation = emergencyLocationFromText(alert.text)
                        if (alertLocation != null && ::cesiumWebController.isInitialized) {
                            cesiumWebController.centerOnLocation(alertLocation.first, alertLocation.second, zoom = 1_200)
                            cesiumWebController.pulseEmergencyAtLocation(alert.idPersonal ?: -1, alertLocation.first, alertLocation.second)
                        } else {
                            Toast.makeText(this, "Ubicación de alerta no disponible.", Toast.LENGTH_SHORT).show()
                        }
                    }
                    newCard.setOnClickListener { expandDirectedAlertCard(newCard) }
                }
            card.findViewById<ImageView>(R.id.directedAlertIcon).setImageResource(
                if (isLifeLine) R.drawable.ic_lifeline_alert else R.drawable.ic_alert_dot
            )
            card.findViewById<TextView>(R.id.tvDirectedAlertMessage).text =
                if (isLifeLine) "EMERGENCIA" else "ALERTA"
            card.findViewById<TextView>(R.id.tvDirectedAlertTime).text =
                message.sentAtLabel ?: formatEmergencyAlertTime("")
            card.findViewById<TextView>(R.id.tvDirectedAlertDevice).apply {
                text = formattedDeviceLabel.uppercase()
                visibility = if (!isLifeLine && formattedDeviceLabel.isNotBlank()) View.VISIBLE else View.GONE
            }
            card.findViewById<TextView>(R.id.tvDirectedAlertSender).text = senderWithRank.uppercase()
            val status = card.findViewById<TextView>(R.id.tvDirectedAlertStatus)
            status.tag = isLifeLine && criticalAlerts.isNotEmpty()
            status.visibility = if (isLifeLine && criticalAlerts.isNotEmpty()) View.VISIBLE else View.GONE
            status.text = criticalAlerts.joinToString(" · ") +
                if (criticalAlerts.isNotEmpty()) " — VERIFICAR DE INMEDIATO" else ""
            card.findViewById<View>(R.id.directedAlertVitals).tag = isLifeLine
            card.findViewById<View>(R.id.directedAlertVitals).visibility = if (isLifeLine) View.VISIBLE else View.GONE
            if (isLifeLine) {
                card.findViewById<TextView>(R.id.tvAlertVitalHeart).text = "FC: $heartRate"
                card.findViewById<TextView>(R.id.tvAlertVitalOxygen).text = "SpO2: $oxygen"
                card.findViewById<TextView>(R.id.tvAlertVitalRespiration).text = "Resp.: $respiration"
                card.findViewById<TextView>(R.id.tvAlertVitalTemperature).text = "Temp.: $temperature"
                card.findViewById<TextView>(R.id.tvAlertVitalPressure).text = "PA: $bloodPressure"
            }
            expandDirectedAlertCard(card)
            directedAlertStack.elevation = dp(100).toFloat()
            directedAlertStack.translationZ = dp(100).toFloat()
            directedAlertStack.bringToFront()
            directedAlertStack.parent?.let { parent ->
                (parent as? View)?.invalidate()
            }
        }
    }

    /** Deja todas las emergencias visibles, pero muestra el detalle de una sola. */
    private fun expandDirectedAlertCard(expandedCard: View) {
        activeDirectedAlerts.values.forEach { (_, card) ->
            val expanded = card === expandedCard
            val vitals = card.findViewById<View>(R.id.directedAlertVitals)
            val hasVitals = vitals.tag as? Boolean ?: false
            vitals.visibility = if (expanded && hasVitals) View.VISIBLE else View.GONE
            val status = card.findViewById<TextView>(R.id.tvDirectedAlertStatus)
            val hasCriticalStatus = status.tag as? Boolean ?: false
            status.visibility = if (expanded && hasCriticalStatus) View.VISIBLE else View.GONE
        }
    }

    /** Indicadores de triaje visual; requieren confirmación clínica inmediata. */
    private fun directedAlertCriticalVitals(
        heartRate: String,
        oxygen: String,
        respiration: String,
        temperature: String,
        bloodPressure: String
    ): List<String> {
        fun number(value: String): Double? = Regex("-?\\d+(?:[.,]\\d+)?")
            .find(value)?.value?.replace(',', '.')?.toDoubleOrNull()
        val alerts = mutableListOf<String>()
        number(heartRate)?.let { value ->
            when {
                value <= 0 -> alerts += "⚠ SIN PULSO DETECTADO (FC $heartRate)"
                value < 40 || value > 180 -> alerts += "⚠ FC CRÍTICA: $heartRate"
            }
        }
        number(oxygen)?.takeIf { it <= 85 }?.let { alerts += "⚠ OXÍGENO CRÍTICO: $oxygen" }
        number(respiration)?.let { value ->
            when {
                value <= 0 -> alerts += "⚠ SIN RESPIRACIÓN DETECTADA ($respiration)"
                value < 8 || value > 35 -> alerts += "⚠ RESPIRACIÓN CRÍTICA: $respiration"
            }
        }
        number(temperature)?.takeIf { it < 32 || it >= 41 }?.let {
            alerts += "⚠ TEMPERATURA CRÍTICA: $temperature"
        }
        number(bloodPressure)?.takeIf { it < 70 }?.let { alerts += "⚠ PRESIÓN CRÍTICA: $bloodPressure" }
        return alerts
    }

    private fun clearDirectedEmergencyPulse(message: ChatMessage) {
        if (::cesiumWebController.isInitialized) {
            cesiumWebController.clearEmergencyPulse(message.idPersonal ?: -1)
        }
    }

    private fun showCreateRouteDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_create_route, null, false)
        val latitudeInput = view.findViewById<EditText>(R.id.etRouteLatitude)
        val longitudeInput = view.findViewById<EditText>(R.id.etRouteLongitude)
        val pickDestination = view.findViewById<View>(R.id.btnPickRouteDestination)
        val cancel = view.findViewById<TextView>(R.id.btnCancelCreateRoute)
        val confirm = view.findViewById<TextView>(R.id.btnConfirmCreateRoute)

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        cancel.setOnClickListener { dialog.dismiss() }

        pickDestination.setOnClickListener {
            val origin = validPair(lastKnownLat, lastKnownLon)
            if (origin == null) {
                Toast.makeText(this, "Obteniendo tu ubicación. Inténtalo nuevamente en unos segundos.", Toast.LENGTH_LONG).show()
                locationHelper.requestLocationPermissionOrStart()
                return@setOnClickListener
            }

            dialog.dismiss()
            cesiumWebController.setRouteStart(origin.first, origin.second)
            cesiumWebController.enablePickEnd()
            Toast.makeText(this, "Toca una vez el lugar de destino.", Toast.LENGTH_LONG).show()
        }

        confirm.setOnClickListener {
            val latitude = latitudeInput.text.toString().trim().replace(',', '.').toDoubleOrNull()
            val longitude = longitudeInput.text.toString().trim().replace(',', '.').toDoubleOrNull()
            if (latitude == null || longitude == null || latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
                Toast.makeText(this, "Ingresa una latitud y longitud válidas.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            dialog.dismiss()
            createRouteFromMyLocation(latitude, longitude, "destino")
        }

        dialog.show()
    }

    fun showGeoMsgDialog(lat: Double, lon: Double) {
        val view = layoutInflater.inflate(R.layout.dialog_geo_msg, null, false)
        val tvCoords = view.findViewById<TextView>(R.id.tvGeoMsgCoords)
        val etInput = view.findViewById<EditText>(R.id.etGeoMsgInput)
        val btnCancel = view.findViewById<TextView>(R.id.btnCancelGeoMsg)
        val btnSend = view.findViewById<TextView>(R.id.btnSendGeoMsg)

        val formattedLat = String.format(Locale.US, "%.5f", lat)
        val formattedLon = String.format(Locale.US, "%.5f", lon)
        tvCoords.text = "Ubicación: $formattedLat, $formattedLon"

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnCancel.setOnClickListener {
            dialog.dismiss()
        }

        btnSend.setOnClickListener {
            val text = etInput.text.toString().trim()
            if (text.isBlank()) {
                Toast.makeText(this, "Escribe un mensaje", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            dialog.dismiss()

            val userName = getMapDataCurrentUserLabel().ifBlank { "Yo" }
            val idPoi = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()

            geoMessagesById[idPoi] = GeoMsgState(lat, lon, text, userName, false, currentUser.id)
            cesiumWebController.addGeoMsgToMap(idPoi, lat, lon, text, userName, false, currentUser.id)
            chatSocketManager?.emitGeoMsgCreated(idPoi, lat, lon, text, userName, false)

            Toast.makeText(this, "Mensaje Geo-anclado enviado", Toast.LENGTH_SHORT).show()
        }

        dialog.show()
    }

    fun deleteGeoMsgFromBridge(idGeoMsg: Int) {
        if (idGeoMsg <= 0) return
        geoMessagesById.remove(idGeoMsg)
        cesiumWebController.removeGeoMsgFromMap(idGeoMsg)
        chatSocketManager?.emitGeoMsgDeleted(idGeoMsg)
    }

    fun editGeoMsgFromBridge(idGeoMsg: Int) {
        val current = geoMessagesById[idGeoMsg] ?: return
        val view = layoutInflater.inflate(R.layout.dialog_geo_msg, null, false)
        val title = view.findViewById<TextView>(R.id.tvGeoMsgTitle)
        val coords = view.findViewById<TextView>(R.id.tvGeoMsgCoords)
        val input = view.findViewById<EditText>(R.id.etGeoMsgInput)
        val cancel = view.findViewById<TextView>(R.id.btnCancelGeoMsg)
        val save = view.findViewById<TextView>(R.id.btnSendGeoMsg)
        title.text = "EDITAR GEO-MSG"
        coords.text = "Ubicación: ${String.format(Locale.US, "%.5f", current.lat)}, ${String.format(Locale.US, "%.5f", current.lon)}"
        input.setText(current.text)
        input.setSelection(input.length())
        save.text = "GUARDAR"
        val dialog = AlertDialog.Builder(this).setView(view).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        cancel.setOnClickListener { dialog.dismiss() }
        save.setOnClickListener {
            val text = input.text.toString().trim()
            if (text.isBlank()) { Toast.makeText(this, "Escribe un mensaje", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            current.text = text
            cesiumWebController.addGeoMsgToMap(idGeoMsg, current.lat, current.lon, text, current.author, current.isPublic, current.ownerId)
            cesiumWebController.updateGeoMsgPopup(idGeoMsg, text)
            chatSocketManager?.emitGeoMsgUpdated(idGeoMsg, current.lat, current.lon, text, current.author, current.isPublic)
            dialog.dismiss()
        }
        dialog.show()
    }

    fun setGeoMsgVisibilityFromBridge(idGeoMsg: Int, isPublic: Boolean) {
        val current = geoMessagesById[idGeoMsg] ?: return
        current.isPublic = isPublic
        cesiumWebController.addGeoMsgToMap(idGeoMsg, current.lat, current.lon, current.text, current.author, isPublic, current.ownerId)
        chatSocketManager?.emitGeoMsgVisibilityChanged(idGeoMsg, isPublic)
        Toast.makeText(this, if (isPublic) "GEO-MSG público" else "GEO-MSG privado", Toast.LENGTH_SHORT).show()
    }

    fun showSectorsDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_sectors, null, false)
        val tvSummary = view.findViewById<TextView>(R.id.tvSectorsSummary)
        val containerInputs = view.findViewById<LinearLayout>(R.id.containerSectorInputs)
        val btnClose = view.findViewById<TextView>(R.id.btnCloseSectorsDialog)
        val btn2x2 = view.findViewById<TextView>(R.id.btnSize2x2)
        val btn2x3 = view.findViewById<TextView>(R.id.btnSize2x3)
        val btn3x3 = view.findViewById<TextView>(R.id.btnSize3x3)
        val btn4x4 = view.findViewById<TextView>(R.id.btnSize4x4)
        val btnApply = view.findViewById<TextView>(R.id.btnApplySectors)
        val btnClear = view.findViewById<TextView>(R.id.btnClearSectors)

        var selectedRows = 2
        var selectedCols = 2
        val inputFields = mutableListOf<EditText>()

        val phonetic = listOf(
            "ALFA", "BRAVO", "CHARLIE", "DELTA", "ECHO", "FOXTROT",
            "GOLF", "HOTEL", "INDIA", "JULIETT", "KILO", "LIMA",
            "MIKE", "NOVEMBER", "OSCAR", "PAPA"
        )

        fun updateGridInputs(rows: Int, cols: Int) {
            selectedRows = rows
            selectedCols = cols
            val totalSectors = rows * cols
            tvSummary.text = "${rows}×${cols} - $totalSectors sectores"

            listOf(
                btn2x2 to (rows == 2 && cols == 2),
                btn2x3 to (rows == 2 && cols == 3),
                btn3x3 to (rows == 3 && cols == 3),
                btn4x4 to (rows == 4 && cols == 4)
            ).forEach { (btn, isSel) ->
                btn.setBackgroundResource(if (isSel) R.drawable.bg_sector_size_btn_selected else R.drawable.bg_sector_size_btn_normal)
                btn.setTextColor(Color.parseColor(if (isSel) "#FFFFFF" else "#D9E8EC"))
            }

            containerInputs.removeAllViews()
            inputFields.clear()

            val density = resources.displayMetrics.density
            fun toPx(dp: Int) = (dp * density).toInt()

            var sectorIdx = 0
            for (r in 0 until rows) {
                val rowLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (r > 0) topMargin = toPx(8)
                    }
                }

                for (c in 0 until cols) {
                    val defaultName = phonetic.getOrElse(sectorIdx) { "SEC-${sectorIdx + 1}" }
                    val et = EditText(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, toPx(44), 1f).apply {
                            if (c > 0) marginStart = toPx(8)
                        }
                        background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_sector_input)
                        setPadding(toPx(12), toPx(8), toPx(12), toPx(8))
                        setText(defaultName)
                        setTextColor(Color.parseColor("#F8FAFC"))
                        setHintTextColor(Color.parseColor("#64748B"))
                        textSize = 13f
                        typeface = android.graphics.Typeface.DEFAULT_BOLD
                        maxLines = 1
                        inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                    }
                    inputFields.add(et)
                    rowLayout.addView(et)
                    sectorIdx++
                }
                containerInputs.addView(rowLayout)
            }
        }

        updateGridInputs(2, 2)

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        btnClose.setOnClickListener { dialog.dismiss() }

        btn2x2.setOnClickListener { updateGridInputs(2, 2) }
        btn2x3.setOnClickListener { updateGridInputs(2, 3) }
        btn3x3.setOnClickListener { updateGridInputs(3, 3) }
        btn4x4.setOnClickListener { updateGridInputs(4, 4) }

        btnApply.setOnClickListener {
            dialog.dismiss()
            val names = inputFields.map { it.text.toString().trim() }
            val namesJson = org.json.JSONArray(names).toString()
            val js = "(function(){ if(typeof renderOperationGrid==='function') renderOperationGrid({ rows: $selectedRows, cols: $selectedCols, size: '${selectedRows}x${selectedCols}', names: $namesJson }); })();"
            cesiumWebController.evaluate(js)

            val sizeStr = "${selectedRows}x${selectedCols}"
            chatSocketManager?.emitGridUpdated(selectedRows, selectedCols, sizeStr, names)

            val opId = currentOperation.id
            val token = com.operaciones.operaciones_android.auth.AuthManager.getToken(this)
            if (opId > 0 && !token.isNullOrEmpty()) {
                com.operaciones.operaciones_android.network.OperationMapRepository().saveGrid(
                    operationId = opId,
                    token = token,
                    rows = selectedRows,
                    cols = selectedCols,
                    size = sizeStr,
                    names = names
                )
            }

            Toast.makeText(this, "Sectores aplicados y compartidos (${selectedRows}×${selectedCols})", Toast.LENGTH_SHORT).show()
        }

        btnClear.setOnClickListener {
            dialog.dismiss()
            isMgrsActive = false
            cesiumWebController.evaluate("(function(){ if(typeof clearOperationGrid==='function') clearOperationGrid(); if(typeof toggleMgrsGrid==='function') toggleMgrsGrid(false); })();")

            chatSocketManager?.emitGridDeleted()
            chatSocketManager?.emitMgrsToggled(false)

            val opId = currentOperation.id
            val token = com.operaciones.operaciones_android.auth.AuthManager.getToken(this)
            if (opId > 0 && !token.isNullOrEmpty()) {
                com.operaciones.operaciones_android.network.OperationMapRepository().deleteGrid(
                    operationId = opId,
                    token = token
                )
            }

            Toast.makeText(this, "Sectores eliminados del mapa", Toast.LENGTH_SHORT).show()
        }

        dialog.show()
    }

    fun loadDrawingsFromBackend(replace: Boolean = true) {
        mapObjectsController.loadDrawingsFromBackend(replace)
    }

    fun onDrawingSavedFromBridge(strokeJson: String) {
        mapObjectsController.onDrawingSavedFromBridge(strokeJson)
    }

    fun onDrawingDeletedFromBridge(localId: String) {
        mapObjectsController.onDrawingDeletedFromBridge(localId)
    }
    private fun setupBackPress() {
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                showLogoutDialog()
            }
        })
    }

    private fun showLogoutDialog() {
        val content = layoutInflater.inflate(R.layout.dialog_logout, null, false)
        val userName = currentUser.nombreCompleto.trim()
            .ifBlank { currentUser.username }
            .ifBlank { "Usuario" }
        val initials = listOf(currentUser.nombre, currentUser.apellido)
            .mapNotNull { value -> value.trim().firstOrNull()?.uppercaseChar()?.toString() }
            .joinToString("")
            .take(2)
            .ifBlank { userName.take(1).uppercase() }

        content.findViewById<TextView>(R.id.tvLogoutAvatar).text = initials
        content.findViewById<TextView>(R.id.tvLogoutUser).text = userName

        val dialog = AlertDialog.Builder(this)
            .setView(content)
            .create()

        content.findViewById<TextView>(R.id.btnCancelLogout).setOnClickListener {
            dialog.dismiss()
        }
        content.findViewById<TextView>(R.id.btnConfirmLogout).setOnClickListener {
            dialog.dismiss()
            AuthManager.logout(this)
            goToLogin()
        }

        dialog.setOnShowListener {
            dialog.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                attributes = attributes.apply { dimAmount = 0.72f }
                val widthRatio = if (
                    resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                ) 0.56f else 0.90f
                setLayout(
                    (resources.displayMetrics.widthPixels * widthRatio).toInt(),
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
        }
        dialog.show()
    }

    /** Jalar hacia abajo en Recursos: vuelve a pedir al servidor puntos y listas. */
    override fun refreshResourcesData() {
        if (currentOperation.id <= 0) return
        mapDataController.syncFromBackend(force = true)
        fetchPersonalPanelData()
        fetchVehiculosPanelData()
        fetchEquiposPanelData()
        fetchDispositivosPanelData()
    }

    override fun getSedamItems(): List<SedamListItem> = sedamUnitsController?.items().orEmpty()

    override fun focusSedamOnMap(item: SedamListItem) {
        followedPersonalId = null
        // Sale de Recursos y muestra el mapa antes de centrar en la unidad.
        panelNavigationController.showPanel(Panel.NONE)
        cesiumWebController.focusSedam(item.id, item.lat, item.lon)
        Toast.makeText(this, "Centrando en " + item.label, Toast.LENGTH_SHORT).show()
    }

    override fun renderSedamSymbol(sidc: String, callback: (String?) -> Unit) {
        if (::cesiumWebController.isInitialized) cesiumWebController.renderSedamSymbol(sidc, callback)
        else callback(null)
    }

    private val sedamListHandler = Handler(Looper.getMainLooper())
    private var sedamListRefreshQueued = false

    /** Lo de SEDAM llega varias veces por segundo: la lista de Recursos se refresca a lo más cada 1.5 s. */
    private fun scheduleSedamListRefresh() {
        if (sedamListRefreshQueued) return
        sedamListRefreshQueued = true
        sedamListHandler.postDelayed({
            sedamListRefreshQueued = false
            if (::panelNavigationController.isInitialized &&
                panelNavigationController.activePanel == Panel.PERSONAL &&
                ::panelRenderer.isInitialized
            ) panelRenderer.refreshSedamList()
        }, 1_500L)
    }

    override fun inflateResourcesPanel() {
        renderResourcesPanel()

        // Solo al abrir el panel: pide lo que falte. Las respuestas usan renderResourcesPanel()
        // para no volver a pedir datos si el servidor devuelve una lista vacía.
        if (currentOperation.id > 0) {
            if (personalList.isEmpty()) fetchPersonalPanelData()
            if (vehiculosList.isEmpty()) fetchVehiculosPanelData()
            if (equiposList.isEmpty()) fetchEquiposPanelData()
            if (dispositivosList.isEmpty()) fetchDispositivosPanelData()
        }
    }

    /** Redibuja Recursos reemplazando la vista anterior (nunca apila paneles). */
    private fun renderResourcesPanel() {
        val previousScrollY = panelContent.findViewById<ScrollView>(R.id.resourcesScroll)?.scrollY ?: 0
        panelContent.removeAllViews()
        applyPanelContentSize(expanded = true, keepNavigation = true)
        panelRenderer.inflateResourcesPanel(
            panelContent = panelContent,
            personalList = personalList,
            vehiculosList = vehiculosList,
            equiposList = equiposList,
            dispositivosList = dispositivosList,
            currentUser = currentUser,
            poisList = mapDataController.getPois()
        )
        panelContent.post {
            panelContent.findViewById<ScrollView>(R.id.resourcesScroll)
                ?.scrollTo(0, previousScrollY)
        }
    }

    override fun requestLogout() {
        showLogoutDialog()
    }

    override fun onPanelChanged(panel: PanelNavigationController.Panel) {
        val expandedPanel = panel == Panel.CHAT || panel == Panel.PERSONAL
        // El menú de herramientas es solo del mapa: se cierra al salir a otro panel.
        if (panel != Panel.NONE) {
            findViewById<View>(R.id.mapToolsDrawer)?.visibility = View.GONE
        }
        if (::emergencyInboxContainer.isInitialized) {
            emergencyInboxContainer.visibility = if (panel == Panel.NONE) View.VISIBLE else View.GONE
        }
        applyPanelContentSize(
            expanded = expandedPanel,
            keepNavigation = panel == Panel.PERSONAL
        )
        if (panel != Panel.CHAT && ::chatController.isInitialized) {
            chatContactsVisible = false
            chatController.setConversationOpen(false)
        }
        if (::mediaStreamController.isInitialized) {
            mediaStreamController.updateButton()
        }
    }

    override fun hideSimulationPersonalOnMap(idPersonal: Int) {
        cesiumWebController.evaluate(
            "if(typeof removeTrackingPersonal === 'function') removeTrackingPersonal($idPersonal)"
        )
    }

    override fun onSocketPersonalDisconnected(idPersonal: Int) {
        cesiumWebController.evaluate(
            "if(typeof removeTrackingPersonal === 'function') removeTrackingPersonal($idPersonal)"
        )
    }

    override fun updateSimulationVehicleOccupants(idVehiculo: Int, occupants: List<PersonalItem>) {
        val occupantsJson = org.json.JSONArray().apply {
            occupants.forEach { occupant ->
                put(org.json.JSONObject().apply {
                    put("id_personal", occupant.idPersonal)
                    put("apodo", occupant.apodo)
                    put("nombre", occupant.nombre)
                    put("apellido", occupant.apellido)
                    put("rol", occupant.rol)
                })
            }
        }
        cesiumWebController.evaluate(
            "if(typeof updateVehicleOccupants === 'function') updateVehicleOccupants($idVehiculo, $occupantsJson)"
        )
    }

    override fun getSelectedMapVehiculoId(): Int? = selectedVehiculoId

    override fun getMapDataCurrentUserLabel(): String {
        val rank = abbreviateRank(currentUser.jerarquia)
        val rawName = currentUser.nombreCompleto.ifBlank { currentUser.username }.trim()
        val cleanName = rawName.replace(Regex("""\s*\([^)]*\)"""), "").trim()
        return listOf(rank, cleanName).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Usuario" }
    }

    private fun abbreviateRank(rank: String): String {
        val r = rank.trim().lowercase()
        return when {
            r.contains("capitán de navío") || r.contains("capitan de navio") -> "Cap. Nav."
            r.contains("capitán de fragata") || r.contains("capitan de fragata") -> "Cap. Frag."
            r.contains("capitán de corbeta") || r.contains("capitan de corbeta") -> "Cap. Corb."
            r.contains("capitán 1/o") || r.contains("capitan 1/o") || r.contains("capitán primero") -> "Cap. 1/o"
            r.contains("capitán 2/o") || r.contains("capitan 2/o") || r.contains("capitán segundo") -> "Cap. 2/o"
            r.contains("capitán") || r.contains("capitan") || r == "cap" || r == "cap." -> "Cap."
            r.contains("teniente de navío") || r.contains("teniente de navio") -> "Tte. Nav."
            r.contains("teniente de fragata") || r.contains("teniente de fragata") -> "Tte. Frag."
            r.contains("teniente de corbeta") || r.contains("teniente de corbeta") -> "Tte. Corb."
            r.contains("primer teniente") || r.contains("1er teniente") -> "1er. Tte."
            r.contains("segundo teniente") || r.contains("2do teniente") -> "2do. Tte."
            r.contains("subteniente") || r == "subtte" || r == "subtte." -> "Subtte."
            r.contains("teniente") || r == "tte" || r == "tte." -> "Tte."
            r.contains("sargento 1/o") || r.contains("sargento primero") -> "Sgto. 1/o"
            r.contains("sargento 2/o") || r.contains("sargento segundo") -> "Sgto. 2/o"
            r.contains("sargento") || r == "sgto" || r == "sgto." -> "Sgto."
            r.contains("cabo") || r == "cbo" || r == "cbo." -> "Cbo."
            r.contains("marinero") || r == "mro" || r == "mro." -> "Mro."
            r.contains("soldado") || r == "sld" || r == "sld." -> "Sld."
            r.contains("general de división") || r.contains("general de division") -> "Gral. Div."
            r.contains("general de brigada") -> "Gral. Brig."
            r.contains("general brigadier") -> "Gral. Bgda."
            r.contains("general") || r == "gral" || r == "gral." -> "Gral."
            r.contains("vicealmirante") || r == "valm" || r == "valm." -> "Valm."
            r.contains("contralmirante") || r == "calm" || r == "calm." -> "Calm."
            r.contains("almirante") || r == "alm" || r == "alm." -> "Alm."
            r.contains("coronel") || r == "cnel" || r == "cnel." -> "Cnel."
            r.contains("mayor") || r == "my" || r == "my." -> "My."
            else -> ""
        }
    }

    /** "Teniente Raúl Campos" -> "Tte. Raúl Campos": abrevia el grado al inicio de un nombre. */
    private fun abbreviateLeadingRank(text: String): String {
        val clean = text.trim()
        val normalized = java.text.Normalizer.normalize(clean.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        val phrase = LEADING_RANK_PHRASES.firstOrNull { p ->
            normalized.startsWith(p) && (normalized.length == p.length || normalized[p.length] == ' ')
        } ?: return clean
        val rest = clean.substring(phrase.length).trim()
        val abbr = abbreviateRank(phrase)
        return if (abbr.isBlank()) clean else listOf(abbr, rest).filter { it.isNotBlank() }.joinToString(" ")
    }

    /** Separa un cargo que algunos mensajes antiguos agregan al final del nombre. */
    private fun alertSenderName(sender: String): String {
        val parts = sender.split(Regex("\\s*[-·|]\\s*")).filter { it.isNotBlank() }
        return if (parts.size > 1 && abbreviateRank(parts.last()).isNotBlank()) {
            parts.dropLast(1).joinToString(" ").trim()
        } else {
            sender
        }
    }

    private fun alertSenderRank(sender: String): String {
        val trailingPart = sender.split(Regex("\\s*[-·|]\\s*")).lastOrNull().orEmpty()
        return abbreviateRank(trailingPart)
    }

    private val simulationVehicleOccupants = mutableMapOf<Int, List<PersonalItem>>()

    private fun resolveVehicleOccupants(idVehiculo: Int): List<PersonalItem> {
        val vehicleRows = vehiculosList.filter { it.idVehiculo == idVehiculo }
        val directIds = vehicleRows.mapNotNull { it.idPersonalAsignado }.distinct()
        val direct = personalList.filter { it.idPersonal in directIds }

        // Solo los asignados al vehículo, igual que la web (sin completar con el grupo).
        return direct
    }

    /**
     * Personas que realmente van a bordo: en movimiento y a ≤30 m del vehículo, siendo
     * éste el más cercano a ellas (misma regla de agrupación que usa la web).
     */
    private fun detectVehicleRiders(idVehiculo: Int): List<PersonalItem> {
        val vehiclePos = liveVehiculoLocations[idVehiculo] ?: return emptyList()
        fun meters(a: Pair<Double, Double>, b: Pair<Double, Double>): Float {
            val out = FloatArray(1)
            android.location.Location.distanceBetween(a.first, a.second, b.first, b.second, out)
            return out[0]
        }
        return personalList.filter { person ->
            val pos = livePersonalLocations[person.idPersonal] ?: return@filter false
            if ((person.velocidadKmh ?: 0.0) <= 1.0) return@filter false
            val distance = meters(pos, vehiclePos)
            distance <= 30f && liveVehiculoLocations.all { (id, other) ->
                id == idVehiculo || meters(pos, other) >= distance
            }
        }
    }

    fun openChatForVehicle(idVehiculo: Int) {
        val simulated = simulationVehicleOccupants[idVehiculo].orEmpty()
        val occupants = if (simulated.isNotEmpty()) {
            simulated
        } else {
            resolveVehicleOccupants(idVehiculo)
        }
        val vehicleName = vehiculosList
            .firstOrNull { it.idVehiculo == idVehiculo }
            ?.let { it.alias.ifBlank { it.codigoInterno }.ifBlank { it.nombre } }
            ?.ifBlank { "Vehículo $idVehiculo" }
            ?: "Vehículo $idVehiculo"
        val occupantIds = occupants.map { it.idPersonal.toString() }.distinct()
        val destinoSendId = if (occupantIds.isNotEmpty()) occupantIds.joinToString(",") else ""

        val selection = ChatChannelSelection(
            type = "VEHICULO",
            destinatarioRol = "CELL,CET",
            destinoTipo = "CELL_LIST",
            chatId = SedamMovilChatIds.VEHICULO,
            destinoId = idVehiculo.toString(),
            destinoLabel = vehicleName,
            destinoSendId = destinoSendId
        )
        runOnUiThread {
            panelNavigationController.showPanel(Panel.CHAT)
            chatController.setActiveSelection(selection)
            inflateChatPanelForSelection(selection)
        }
    }

    fun openChatForPersonal(idPersonal: Int) {
        if (isCurrentPersonal(idPersonal)) {
            Toast.makeText(this, "No puedes abrir un chat contigo mismo.", Toast.LENGTH_SHORT).show()
            return
        }

        val person = personalList.firstOrNull { it.idPersonal == idPersonal }
        val personName = person?.let { personDisplayName(it) } ?: "Personal $idPersonal"
        val role = person?.rol?.uppercase(java.util.Locale.US) ?: "CELL"

        val (type, destinatarioRol, destinoTipo) = when {
            role.contains("CET") -> Triple("CET_SPECIFIC", "CET", "CET")
            role.contains("CUT") -> Triple("CUT_SPECIFIC", "CUT", "CUT")
            else -> Triple("CELL_SPECIFIC", "CELL", "CELL")
        }

        val selection = ChatChannelSelection(
            type = type,
            destinatarioRol = destinatarioRol,
            destinoTipo = destinoTipo,
            chatId = SedamMovilChatIds.idDeChat(type, idPersonal.toString()),
            destinoId = idPersonal.toString(),
            destinoLabel = personName,
            destinoSendId = idPersonal.toString()
        )

        runOnUiThread {
            panelNavigationController.showPanel(Panel.CHAT)
            chatController.setActiveSelection(selection)
            inflateChatPanelForSelection(selection)
        }
    }

    private fun isCurrentPersonal(idPersonal: Int): Boolean =
        currentUser.tabla.equals("personal", ignoreCase = true) && currentUser.id == idPersonal

    override fun showMapVehiculoInfo(
        idVehiculo: Int,
        screenX: Double?,
        screenY: Double?,
        viewportWidth: Double?,
        viewportHeight: Double?
    ) {
        val vehicle = vehiculosList.firstOrNull { it.idVehiculo == idVehiculo }
        val vehicleName = vehicle?.let { vehicleDisplayName(it) } ?: "Vehiculo $idVehiculo"
        val simulated = simulationVehicleOccupants[idVehiculo].orEmpty()
        val onboard = if (simulated.isNotEmpty()) simulated else detectVehicleRiders(idVehiculo)
        val showingAssigned = onboard.isEmpty()
        val occupants = (if (showingAssigned) resolveVehicleOccupants(idVehiculo) else onboard)
            .distinctBy { it.idPersonal }

        vehicleInfoPopup?.dismiss()

        // Mismo aspecto que el menú rápido del vehículo en la web.
        fun roundedBg(fill: String, stroke: String, radiusDp: Int) = android.graphics.drawable.GradientDrawable().apply {
            setColor(Color.parseColor(fill))
            setStroke(dp(1), Color.parseColor(stroke))
            cornerRadius = dp(radiusDp).toFloat()
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = roundedBg("#FA0D2838", "#7A4AAEC5", 10)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(10))
        }
        header.addView(TextView(this).apply {
            text = vehicleName
            setTextColor(Color.parseColor("#9FE3ED"))
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(this).apply {
            text = "x"
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.parseColor("#D9E8F2"))
            textSize = 17f
            layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
            setOnClickListener { vehicleInfoPopup?.dismiss() }
        })
        content.addView(header)
        content.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#80598CA4"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                bottomMargin = dp(12)
            }
        })

        content.addView(TextView(this).apply {
            text = if (showingAssigned) "Personal asignado" else "Personas en el vehículo"
            setTextColor(Color.parseColor("#A9DCEC"))
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(2), dp(2), dp(2), dp(7))
        })

        val occupantList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        if (occupants.isEmpty()) {
            occupantList.addView(TextView(this).apply {
                text = "Sin tripulación detectada."
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 11f
            })
        } else {
            occupants.forEachIndexed { index, person ->
                val name = personDisplayName(person)
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = android.view.Gravity.CENTER_VERTICAL
                    minimumHeight = dp(38)
                    setPadding(dp(3), dp(6), dp(3), dp(6))
                    setOnClickListener {
                        vehicleInfoPopup?.dismiss()
                        showMapPersonalInfoReference(person.idPersonal, name, screenX, screenY, viewportWidth, viewportHeight)
                    }
                }
                row.addView(TextView(this).apply {
                    text = name.trim().take(1).uppercase().ifBlank { "P" }
                    gravity = android.view.Gravity.CENTER
                    setTextColor(Color.parseColor("#082C36"))
                    textSize = 11f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(Color.parseColor("#4AAEC5"))
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(8) }
                })
                row.addView(TextView(this).apply {
                    text = name
                    setTextColor(Color.parseColor("#EDF8FB"))
                    textSize = 13f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                occupantList.addView(row)
                if (index < occupants.lastIndex) {
                    occupantList.addView(View(this).apply {
                        setBackgroundColor(Color.parseColor("#2E4AAEC5"))
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                    })
                }
            }
        }

        content.addView(ScrollView(this).apply {
            addView(occupantList)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (occupants.size > 4) dp(4 * 39) else ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        })

        fun actionButton(label: String, iconRes: Int, onClick: () -> Unit) = TextView(this).apply {
            text = label
            setCompoundDrawablesRelative(
                androidx.core.content.ContextCompat.getDrawable(this@MainActivity, iconRes)?.apply { setBounds(0, 0, dp(14), dp(14)) },
                null, null, null
            )
            compoundDrawablePadding = dp(6)
            setPadding(dp(8), 0, dp(8), 0)
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.parseColor("#EDF6FB"))
            textSize = 11f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            background = roundedBg("#D1194357", "#6B4AAEC5", 8)
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f)
            setOnClickListener { onClick() }
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, 0)
        }
        actions.addView(actionButton("Mensaje", R.drawable.ic_vehicle_action_chat) {
            vehicleInfoPopup?.dismiss()
            openChatForVehicle(idVehiculo)
        })
        actions.addView(actionButton("Ver ruta", R.drawable.ic_vehicle_action_route) {
            vehicleInfoPopup?.dismiss()
            showVehicleRouteOnMap(idVehiculo, vehicleName)
        }.also { (it.layoutParams as LinearLayout.LayoutParams).marginStart = dp(8) })
        content.addView(actions)

        // Se conserva la acción propia de Android.
        content.addView(actionButton("Mandar alerta", R.drawable.ic_vehicle_action_alert) {
            vehicleInfoPopup?.dismiss()
            sendVehicleAlert(idVehiculo, vehicleName, occupants)
        }.also {
            it.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(34)).apply { topMargin = dp(8) }
        })

        val popupWidth = minOf(dp(294), resources.displayMetrics.widthPixels - dp(24))
        val popupHeight = ViewGroup.LayoutParams.WRAP_CONTENT
        var popupPosX = popupX(screenX, viewportWidth, popupWidth)
        var popupPosY = popupY(screenY, viewportHeight)

        // Se mueve arrastrando el encabezado (la "x" conserva su propio toque).
        var touchStartX = 0f
        var touchStartY = 0f
        var startPosX = 0
        var startPosY = 0
        header.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    startPosX = popupPosX
                    startPosY = popupPosY
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val metrics = resources.displayMetrics
                    popupPosX = (startPosX + (event.rawX - touchStartX).toInt())
                        .coerceIn(0, (metrics.widthPixels - content.width).coerceAtLeast(0))
                    popupPosY = (startPosY + (event.rawY - touchStartY).toInt())
                        .coerceIn(0, (metrics.heightPixels - content.height).coerceAtLeast(0))
                    vehicleInfoPopup?.update(popupPosX, popupPosY, -1, -1)
                    true
                }
                else -> true
            }
        }

        vehicleInfoPopup = PopupWindow(content, popupWidth, popupHeight, true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = dp(10).toFloat()
            showAtLocation(webView, android.view.Gravity.NO_GRAVITY, popupPosX, popupPosY)
        }
    }

    override fun showMapPersonalInfo(
        idPersonal: Int,
        label: String?,
        screenX: Double?,
        screenY: Double?,
        viewportWidth: Double?,
        viewportHeight: Double?
    ) {
        showMapPersonalInfoReference(idPersonal, label, screenX, screenY, viewportWidth, viewportHeight)
        return
        /* Legacy popup retained below for easy rollback. */
        @Suppress("UNREACHABLE_CODE")
        android.util.Log.d("POPUP_DEBUG", "showMapPersonalInfo: id=$idPersonal, label=$label, screenX=$screenX, screenY=$screenY")
        val currentLat = livePersonalLocations[idPersonal]?.first
        val currentLon = livePersonalLocations[idPersonal]?.second

        var person = personalList.firstOrNull { it.idPersonal == idPersonal }
        if (person == null) {
            person = PersonalItem(
                idPersonal = idPersonal,
                apodo = label ?: "P-$idPersonal",
                nombre = "",
                apellido = "",
                rol = "Personal",
                puesto = "",
                lat = currentLat,
                lon = currentLon,
                velocidadKmh = 0.0,
                frecuenciaCardiacaBpm = null,
                presionBarometricaHpa = null,
                bateriaPct = null,
                ultimaActualizacion = ""
            )
        }
        val personName = personDisplayName(person).ifBlank { label ?: "Personal $idPersonal" }
        val isSelfPersonal = isCurrentPersonal(idPersonal)
        val displayedPersonName = if (isSelfPersonal) "$personName (YO)" else personName

        selectedPersonalInfoId = idPersonal
        lastPersonalCoordinates = screenX to screenY
        lastPersonalViewport = viewportWidth to viewportHeight

        personalInfoPopup?.dismiss()

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(12))
            setBackgroundResource(R.drawable.bg_logout_dialog)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = displayedPersonName
            setTextColor(Color.parseColor("#F1F7FA"))
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(this).apply {
            text = "X"
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.parseColor("#9EC7E8"))
            textSize = 13f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setBackgroundResource(R.drawable.bg_object_tools_button)
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
            setOnClickListener {
                personalInfoPopup?.dismiss()
                selectedPersonalInfoId = null
            }
        })
        content.addView(header)

        val subtitleText = listOf(person.rol, abbreviateRank(person.puesto), person.grupoNombre)
            .filter { it.isNotBlank() }
            .joinToString(" - ")
        if (subtitleText.isNotBlank()) {
            content.addView(TextView(this).apply {
                text = subtitleText
                setTextColor(Color.parseColor("#7DB8C8"))
                textSize = 11f
                setPadding(0, dp(2), 0, dp(6))
            })
        }

        fun addGridRow(label: String, value: String) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, dp(2), 0, dp(2))
                }
                addView(TextView(this@MainActivity).apply {
                    text = label
                    setTextColor(Color.parseColor("#7DB8C8"))
                    textSize = 12f
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(TextView(this@MainActivity).apply {
                    text = value
                    setTextColor(Color.parseColor("#E2E8F0"))
                    textSize = 12f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    gravity = android.view.Gravity.END
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                })
            }
            content.addView(row)
        }

        val displayLat = livePersonalLocations[idPersonal]?.first ?: person.lat
        val displayLon = livePersonalLocations[idPersonal]?.second ?: person.lon

        addGridRow("Lat:", displayLat?.let { String.format(java.util.Locale.US, "%.6f", it) } ?: "-")
        addGridRow("Lng:", displayLon?.let { String.format(java.util.Locale.US, "%.6f", it) } ?: "-")
        addGridRow("Vel:", String.format(java.util.Locale.US, "%.2f km/h", person.velocidadKmh ?: 0.0))

        content.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#334155"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                setMargins(0, dp(6), 0, dp(6))
            }
        })

        content.addView(TextView(this).apply {
            text = "Biométricos (Galaxy Watch)"
            setTextColor(Color.parseColor("#7DB8C8"))
            textSize = 12f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(4))
        })

        addGridRow("FC:", person.frecuenciaCardiacaBpm?.let { "$it bpm" } ?: "--")
        addGridRow("Baro:", person.presionBarometricaHpa?.let { "${it.toInt()} hPa" } ?: "--")
        addGridRow("Batería:", person.bateriaPct?.let { "${it.toInt()}%" } ?: "--")

        content.addView(TextView(this).apply {
            text = if (person.ultimaActualizacion.isNotBlank()) {
                "Actualizado ${formatTimestampTime(person.ultimaActualizacion)}"
            } else {
                "Actualizado -"
            }
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 10f
            setPadding(0, dp(4), 0, dp(6))
        })

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }

        if (!isSelfPersonal) {
            actions.addView(TextView(this).apply {
                text = "Enviar mensaje"
                gravity = android.view.Gravity.CENTER
                setTextColor(Color.parseColor("#D9E8EC"))
                textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_logout_cancel)
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f)
                setOnClickListener {
                    personalInfoPopup?.dismiss()
                    selectedPersonalInfoId = null
                    openChatForPersonal(idPersonal)
                }
            })
        }

        if (!isSelfPersonal) {
            actions.addView(TextView(this).apply {
                text = "Mandar alerta"
                gravity = android.view.Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_logout_confirm)
                layoutParams = LinearLayout.LayoutParams(0, dp(38), 1f).apply {
                    marginStart = dp(8)
                }
                setOnClickListener {
                    personalInfoPopup?.dismiss()
                    selectedPersonalInfoId = null
                    sendPersonalAlert(idPersonal, personName)
                }
            })
            content.addView(actions)

            content.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            contentDescription = "IR DESDE MI UBICACIÓN"
            setBackgroundResource(R.drawable.bg_logout_cancel)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)).apply {
                topMargin = dp(8)
            }

            addView(android.widget.ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_navigate_from_location)
                scaleType = android.widget.ImageView.ScaleType.CENTER_INSIDE
                layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply {
                    marginEnd = dp(6)
                }
            })
            addView(TextView(this@MainActivity).apply {
                text = "IR DESDE MI UBICACIÓN"
                gravity = android.view.Gravity.CENTER
                setTextColor(Color.parseColor("#EAF6F8"))
                textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            })

            setOnClickListener {
                personalInfoPopup?.dismiss()
                selectedPersonalInfoId = null
                createRouteFromMyLocation(displayLat, displayLon, personName)
            }
            })
        }

        val popupWidth = dp(260)
        val popupHeight = ViewGroup.LayoutParams.WRAP_CONTENT
        personalInfoPopup = PopupWindow(content, popupWidth, popupHeight, true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = dp(10).toFloat()
            setOnDismissListener {
                selectedPersonalInfoId = null
            }
            showAtLocation(webView, android.view.Gravity.NO_GRAVITY, popupX(screenX, viewportWidth, popupWidth), popupY(screenY, viewportHeight))
        }
    }

    private fun showMapPersonalInfoReference(
        idPersonal: Int,
        label: String?,
        screenX: Double?,
        screenY: Double?,
        viewportWidth: Double?,
        viewportHeight: Double?
    ) {
        val currentLat = livePersonalLocations[idPersonal]?.first
        val currentLon = livePersonalLocations[idPersonal]?.second
        val person = personalList.firstOrNull { it.idPersonal == idPersonal } ?: PersonalItem(
            idPersonal, label ?: "P-$idPersonal", "", "", "Personal", "",
            lat = currentLat, lon = currentLon
        )
        val name = personDisplayName(person).ifBlank { label ?: "Personal $idPersonal" }
        val isSelf = isCurrentPersonal(idPersonal)
        selectedPersonalInfoId = idPersonal
        lastPersonalCoordinates = screenX to screenY
        lastPersonalViewport = viewportWidth to viewportHeight
        personalInfoPopup?.dismiss()

        fun panelBackground(fill: Int, stroke: Int, radius: Float = 8f) = GradientDrawable().apply {
            setColor(fill)
            setStroke(dp(1), stroke)
            cornerRadius = radius * resources.displayMetrics.density
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(9))
            background = panelBackground(Color.rgb(29, 55, 67), Color.rgb(82, 123, 168), 10f)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = if (isSelf) "$name (YO)" else name
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(this).apply {
            text = "×"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(28))
            setOnClickListener { personalInfoPopup?.dismiss() }
        })
        var dragStartRawX = 0f
        var dragStartRawY = 0f
        var dragStartPopupX = 0
        var dragStartPopupY = 0
        var currentPopupX = 0
        var currentPopupY = 0
        header.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartRawX = event.rawX
                    dragStartRawY = event.rawY
                    dragStartPopupX = currentPopupX
                    dragStartPopupY = currentPopupY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val popup = personalInfoPopup
                    if (popup?.isShowing == true) {
                        val nextX = dragStartPopupX + (event.rawX - dragStartRawX).toInt()
                        val nextY = dragStartPopupY + (event.rawY - dragStartRawY).toInt()
                        popup.update(nextX, nextY, -1, -1)
                        currentPopupX = nextX
                        currentPopupY = nextY
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
        content.addView(header)
        content.addView(TextView(this).apply {
            text = if (livePersonalLocations.containsKey(idPersonal)) "EN LÍNEA" else "SIN CONEXIÓN"
            setTextColor(if (livePersonalLocations.containsKey(idPersonal)) Color.rgb(126, 220, 239) else Color.rgb(255, 190, 110))
            textSize = 9f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(1)
            }
        })
        content.addView(View(this).apply {
            setBackgroundColor(Color.rgb(75, 111, 123))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(5); bottomMargin = dp(6)
            }
        })

        fun addRow(title: String, value: String) {
            content.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(TextView(this@MainActivity).apply {
                    text = title; setTextColor(Color.WHITE); textSize = 11f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                addView(TextView(this@MainActivity).apply {
                    text = value; setTextColor(Color.WHITE); textSize = 11f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        marginStart = dp(8)
                    }
                })
            })
        }
        val lat = currentLat ?: person.lat
        val lon = currentLon ?: person.lon
        val latText = lat?.let { String.format(java.util.Locale.US, "%.6f", it) } ?: "-"
        val lonText = lon?.let { String.format(java.util.Locale.US, "%.6f", it) } ?: "-"
        content.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(TextView(this@MainActivity).apply {
                text = "Lat: $latText"; setTextColor(Color.WHITE); textSize = 11f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Lng: $lonText"; setTextColor(Color.WHITE); textSize = 11f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = dp(14)
                }
            })
            addView(ImageButton(this@MainActivity).apply {
                setImageResource(R.drawable.ic_copy_coordinates)
                scaleType = ImageView.ScaleType.CENTER
                background = null
                contentDescription = "Copiar coordenadas"
                setPadding(dp(4), dp(4), dp(4), dp(4))
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                    marginStart = dp(5)
                }
                setOnClickListener {
                    val clipboard = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Coordenadas", "$latText, $lonText"))
                    Toast.makeText(this@MainActivity, "Coordenadas copiadas", Toast.LENGTH_SHORT).show()
                }
            })
        })
        addRow("Vel:", String.format(java.util.Locale.US, "%.2f km/h", person.velocidadKmh ?: 0.0))
        content.addView(View(this).apply {
            setBackgroundColor(Color.rgb(75, 111, 123))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(7); bottomMargin = dp(7)
            }
        })
        content.addView(TextView(this).apply {
            text = "Dispositivos:"; setTextColor(Color.WHITE); textSize = 11f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        val devices = dispositivosList.filter { it.idPersonal == idPersonal }
        if (devices.isEmpty()) {
            content.addView(TextView(this).apply { text = "Sin dispositivos asignados"; setTextColor(Color.WHITE); textSize = 10f })
        } else devices.forEach { device ->
            val deviceName = listOf(device.tipo, device.marca, device.modelo).filter { it.isNotBlank() }.joinToString(" ")
            content.addView(TextView(this).apply {
                text = deviceName.ifBlank { "Dispositivo" }; setTextColor(Color.WHITE); textSize = 10f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
            if (device.numeroTelefono.isNotBlank()) content.addView(TextView(this).apply {
                text = "TELÉFONO ${device.numeroTelefono}"; setTextColor(Color.WHITE); textSize = 10f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            })
        }
        val signalDevice = devices.firstOrNull { liveDispositivoLocations.containsKey(it.idDispositivo) || isFreshTrackingTimestamp(it.ultimaActualizacion) }
        val online = signalDevice != null
        val status = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(9), dp(6), dp(9), dp(6))
            background = panelBackground(Color.rgb(31, 66, 82), Color.rgb(77, 127, 153))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }
        }
        status.addView(TextView(this).apply {
            text = "Estado  ${if (online) "EN LÍNEA" else "SIN CONEXIÓN"}"
            setTextColor(if (online) Color.rgb(126, 220, 239) else Color.rgb(255, 190, 110)); textSize = 10f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        status.addView(TextView(this).apply {
            text = "Actualizado ${if (online) formatTimestampTime(signalDevice?.ultimaActualizacion ?: "") else "-"}"
            setTextColor(Color.WHITE); textSize = 9f; setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        status.visibility = View.GONE
        content.addView(status)
        val signal = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(3, 17, 27))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)).apply {
                topMargin = dp(7)
            }
        }
        // Muestra la pista WebRTC que este teléfono ya publica; no abre una
        // segunda cámara ni interrumpe la transmisión activa.
        val localVideoTrack = if (isSelf && MediaStreamingService.isRunning) {
            MediaStreamingService.activeVideoTrack
        } else {
            null
        }
        val localEglBase = MediaStreamingService.activeEglBase
        var popupVideoRenderer: SurfaceViewRenderer? = null
        if (localVideoTrack != null && localEglBase != null) {
            popupVideoRenderer = SurfaceViewRenderer(this).apply {
                init(localEglBase.eglBaseContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setMirror(false)
                setEnableHardwareScaler(true)
            }
            localVideoTrack.addSink(popupVideoRenderer)
            signal.addView(
                popupVideoRenderer,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        } else {
            signal.addView(TextView(this).apply {
                text = if (online) "SEÑAL RECIBIDA" else "ESPERANDO SEÑAL"; gravity = Gravity.CENTER
                setTextColor(Color.WHITE); textSize = 9f; setTypeface(typeface, android.graphics.Typeface.BOLD)
                background = panelBackground(Color.rgb(8, 29, 42), Color.rgb(77, 127, 153), 7f)
                layoutParams = FrameLayout.LayoutParams(dp(104), dp(48), Gravity.CENTER)
            })
        }
        content.addView(signal)
        if (!isSelf) {
            val actionRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(38)).apply { topMargin = dp(9) }
            }
            actionRow.addView(TextView(this).apply {
                text = "Enviar mensaje"; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                background = panelBackground(Color.rgb(25, 78, 101), Color.rgb(51, 153, 190), 7f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener { personalInfoPopup?.dismiss(); selectedPersonalInfoId = null; openChatForPersonal(idPersonal) }
            })
            actionRow.addView(TextView(this).apply {
                text = "Hacer ruta"; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                background = panelBackground(Color.rgb(14, 116, 144), Color.rgb(56, 189, 248), 7f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(7) }
                setOnClickListener {
                    personalInfoPopup?.dismiss()
                    selectedPersonalInfoId = null
                    createRouteFromMyLocation(lat, lon, name)
                }
            })
            content.addView(actionRow)
        }
        val popupWidth = dp(290)
        val initialPopupX = popupX(screenX, viewportWidth, popupWidth)
        val initialPopupY = popupY(screenY, viewportHeight)
        dragStartPopupX = initialPopupX
        dragStartPopupY = initialPopupY
        currentPopupX = initialPopupX
        currentPopupY = initialPopupY
        personalInfoPopup = PopupWindow(content, popupWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = dp(10).toFloat()
            setOnDismissListener {
                // La superficie se libera al cerrar el cuadro, pero el servicio
                // continúa transmitiendo en segundo plano.
                popupVideoRenderer?.let { renderer ->
                    try { localVideoTrack?.removeSink(renderer) } catch (_: Exception) { }
                    try { renderer.release() } catch (_: Exception) { }
                }
                selectedPersonalInfoId = null
            }
            showAtLocation(webView, Gravity.NO_GRAVITY, initialPopupX, initialPopupY)
        }
    }

    override fun showMapEquipoInfo(
        idEquipo: Int,
        screenX: Double?,
        screenY: Double?,
        viewportWidth: Double?,
        viewportHeight: Double?
    ) {
        val equipo = equiposList.firstOrNull { it.idEquipo == idEquipo }
        val equipmentName = equipo?.nombre?.ifBlank { "Equipo $idEquipo" } ?: "Equipo $idEquipo"
        val equipmentType = equipo?.tipoEquipo?.ifBlank { equipo.categoria }?.ifBlank { "Equipo" } ?: "Equipo"
        val assignedTo = equipo?.personalAsignado
            ?.ifBlank { equipo.vehiculoAsignado }
            ?.ifBlank { equipo.grupoAsignado }
            ?.ifBlank { equipo.flotillaAsignada }
            ?.ifBlank { equipo.asignadoA }
            ?.ifBlank { "Sin responsable asignado" }
            ?: "Sin responsable asignado"
        val position = liveEquipoLocations[idEquipo]
            ?: equipo?.lat?.let { lat -> equipo.lon?.let { lon -> lat to lon } }
        val isDrone = listOf(equipmentName, equipmentType, equipo?.categoria.orEmpty(), equipo?.detalle.orEmpty())
            .joinToString(" ")
            .uppercase(Locale.US)
            .let { text -> text.contains("DRON") || text.contains("DRONE") || text.contains("UAV") || text.contains("VANT") }

        equipmentInfoPopup?.dismiss()

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(11), dp(14), dp(14))
            setBackgroundResource(R.drawable.bg_logout_dialog)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            // Solo el nombre del equipo; serie y modelo ya aparecen en las filas.
            text = equipmentName
            setTextColor(Color.parseColor("#A9E7F2"))
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 2
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(this).apply {
            text = "X"
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.parseColor("#9EC7E8"))
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            contentDescription = "Cerrar"
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
            setOnClickListener { equipmentInfoPopup?.dismiss() }
        })
        content.addView(header)

        content.addView(View(this).apply {
            setBackgroundColor(Color.parseColor("#31516A"))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                setMargins(0, dp(7), 0, dp(8))
            }
        })

        fun addInfoRow(label: String, value: String) {
            content.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(3), 0, dp(3))
                addView(TextView(this@MainActivity).apply {
                    text = label
                    setTextColor(Color.parseColor("#8EA7BC"))
                    textSize = 12f
                    layoutParams = LinearLayout.LayoutParams(dp(76), ViewGroup.LayoutParams.WRAP_CONTENT)
                })
                addView(TextView(this@MainActivity).apply {
                    text = value
                    setTextColor(Color.parseColor("#E7F0F7"))
                    textSize = 12f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    maxLines = 2
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                })
            })
        }

        addInfoRow("Modelo", equipmentType)
        addInfoRow("Serie", equipo?.numeroSerie?.ifBlank { "-" } ?: "-")
        addInfoRow("Asignado a", abbreviateLeadingRank(assignedTo))
        addInfoRow(
            "Posicion",
            position?.let {
                String.format(Locale.US, "%.6f, %.6f", it.first, it.second)
            } ?: "Sin ubicacion activa"
        )

        if (isDrone) {
            val cameraPanel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setPadding(dp(10), dp(10), dp(10), dp(12))
                setBackgroundResource(R.drawable.bg_object_tools_menu_item)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(145)
                ).apply { topMargin = dp(10) }
            }
            cameraPanel.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_stream_camera_on)
                setColorFilter(Color.parseColor("#69B4FF"))
                contentDescription = "Camara del dron"
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                    topMargin = dp(8)
                }
            })
            cameraPanel.addView(TextView(this).apply {
                text = "ESPERANDO SEÑAL"
                setTextColor(Color.parseColor("#BFD8E8"))
                textSize = 11f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                gravity = android.view.Gravity.CENTER
                setPadding(dp(12), dp(7), dp(12), dp(7))
                setBackgroundResource(R.drawable.bg_logout_cancel)
            })
            content.addView(cameraPanel)
        }

        val popupWidth = dp(294)
        equipmentInfoPopup = PopupWindow(content, popupWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = dp(10).toFloat()
            showAtLocation(
                webView,
                android.view.Gravity.NO_GRAVITY,
                popupX(screenX, viewportWidth, popupWidth),
                popupY(screenY, viewportHeight)
            )
        }
    }

    private fun showVehicleRouteOnMap(idVehiculo: Int, vehicleName: String) {
        val vehicle = vehiculosList.firstOrNull { it.idVehiculo == idVehiculo }
        val location = liveVehiculoLocations[idVehiculo]
            ?: vehicle?.lat?.let { lat -> vehicle.lon?.let { lon -> lat to lon } }
        val (lat, lon) = location ?: run {
            Toast.makeText(this, "$vehicleName sin ubicacion activa.", Toast.LENGTH_SHORT).show()
            return
        }
        selectVehiculoOnMap(idVehiculo, lat, lon, vehicleName)
    }

    private fun sendVehicleAlert(idVehiculo: Int, vehicleName: String, occupants: List<PersonalItem>) {
        val occupantIds = occupants.map { it.idPersonal.toString() }.distinct()
        if (occupantIds.isEmpty()) {
            Toast.makeText(this, "No hay personal asignado a $vehicleName.", Toast.LENGTH_SHORT).show()
            return
        }
        val alertText = alertMessageWithLocation("ALERTA para $vehicleName") ?: return
        chatController.sendMessage(
            text = alertText,
            alert = true,
            destinatarioRol = "CELL,CET",
            destinoTipo = "CELL_LIST",
            destinoId = occupantIds.joinToString(","),
            destinoLabel = vehicleName
        )
        Toast.makeText(this, "Alerta enviada a $vehicleName.", Toast.LENGTH_SHORT).show()
    }

    private fun vehicleDisplayName(vehicle: VehiculoItem): String =
        vehicle.alias.ifBlank { vehicle.codigoInterno }.ifBlank { vehicle.nombre }.ifBlank { "Vehiculo ${vehicle.idVehiculo}" }

    private fun personDisplayName(person: PersonalItem): String {
        val fullName = "${person.nombre} ${person.apellido}".trim()
        return fullName.ifBlank { person.apodo }.ifBlank { "Personal" }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun getCurrentBatteryPct(): Int? {
        val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level >= 0 && scale > 0) (level * 100 / scale) else null
    }

    private fun popupX(screenX: Double?, viewportWidth: Double?, popupWidth: Int): Int {
        val location = IntArray(2)
        webView.getLocationInWindow(location)
        val webViewX = location[0]

        val viewport = viewportWidth?.takeIf { it > 0.0 } ?: webView.width.toDouble().takeIf { it > 0.0 } ?: 1.0
        val rawX = screenX ?: (viewport * 0.5)
        val anchorX = webViewX + (rawX / viewport * webView.width)
        val gap = dp(10)
        val edge = dp(8)
        val parentWidth = (webView.parent as? View)?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        val rightX = (anchorX + gap).toInt()
        val leftX = (anchorX - popupWidth - gap).toInt()
        val target = if (rightX + popupWidth <= parentWidth - edge) rightX else leftX
        val finalX = target.coerceIn(edge, (parentWidth - popupWidth - edge).coerceAtLeast(edge))
        android.util.Log.d("POPUP_DEBUG", "popupX: screenX=$screenX, viewportWidth=$viewportWidth, webViewX=$webViewX, rawX=$rawX, anchorX=$anchorX, parentWidth=$parentWidth, finalX=$finalX")
        return finalX
    }

    private fun popupY(screenY: Double?, viewportHeight: Double?): Int {
        val location = IntArray(2)
        webView.getLocationInWindow(location)
        val webViewY = location[1]

        val viewport = viewportHeight?.takeIf { it > 0.0 } ?: webView.height.toDouble().takeIf { it > 0.0 } ?: 1.0
        val rawY = screenY ?: (viewport * 0.5)
        val anchorY = webViewY + (rawY / viewport * webView.height)
        val edge = dp(8)
        val estimatedHeight = dp(235)
        val parentHeight = (webView.parent as? View)?.height?.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val target = (anchorY - dp(24)).toInt()
        val finalY = target.coerceIn(edge, (parentHeight - estimatedHeight - edge).coerceAtLeast(edge))
        android.util.Log.d("POPUP_DEBUG", "popupY: screenY=$screenY, viewportHeight=$viewportHeight, webViewY=$webViewY, rawY=$rawY, anchorY=$anchorY, parentHeight=$parentHeight, finalY=$finalY")
        return finalY
    }

    private fun resolvePersonalSidc(person: PersonalItem): String {
        val text = (person.apodo + " " + person.nombre + " " + person.rol + " " + person.puesto).uppercase()
        if (text.contains("CUT") || text.contains("CET")) return "SFGPE-------MXN"
        if (text.contains("CELL") || text.contains("CELULA")) return "SFGPUCI----K"
        if (text.contains("PATRULL") || text.contains("POLIC") || text.contains("SEGUR")) return "SFGPUCF----K"
        return "SFGPUCI----K"
    }

    private fun formatTimestampTime(isoString: String): String {
        if (isoString.isBlank()) return "-"
        for (sdf in trackingTimestampFormats) {
            try {
                val date = sdf.parse(isoString) ?: continue
                val localFormat = SimpleDateFormat("hh:mm:ss a", Locale.getDefault())
                return localFormat.format(date)
            } catch (e: Exception) {
                // Try next
            }
        }
        return isoString.substringAfter("T").substringBefore(".")
    }

    private fun showPersonalRouteOnMap(idPersonal: Int, personName: String) {
        val person = personalList.firstOrNull { it.idPersonal == idPersonal }
        val location = livePersonalLocations[idPersonal]
            ?: person?.lat?.let { lat -> person.lon?.let { lon -> lat to lon } }
        val (lat, lon) = location ?: run {
            Toast.makeText(this, "$personName sin ubicacion activa.", Toast.LENGTH_SHORT).show()
            return
        }
        selectPersonalOnMap(idPersonal, lat, lon, personName)
    }

    fun createRouteFromMyLocation(destinationLat: Double?, destinationLon: Double?, label: String) {
        val destination = validPair(destinationLat, destinationLon)
        if (destination == null) {
            Toast.makeText(this, "$label no tiene una ubicación válida.", Toast.LENGTH_SHORT).show()
            return
        }

        val origin = validPair(lastKnownLat, lastKnownLon)
        if (origin == null) {
            Toast.makeText(this, "Obteniendo tu ubicación. Inténtalo nuevamente en unos segundos.", Toast.LENGTH_LONG).show()
            locationHelper.requestLocationPermissionOrStart()
            return
        }

        panelNavigationController.showPanel(Panel.NONE)
        cesiumWebController.evaluate(
            "if(typeof setRouteStart==='function'&&typeof setRouteEnd==='function'){setRouteStart(${origin.first},${origin.second});setRouteEnd(${destination.first},${destination.second});}"
        )
        Toast.makeText(this, "Ruta hacia $label.", Toast.LENGTH_SHORT).show()
    }

    private fun sendPersonalAlert(idPersonal: Int, personName: String) {
        val alertText = alertMessageWithLocation("ALERTA para $personName") ?: return
        chatController.sendMessage(
            text = alertText,
            alert = true,
            destinatarioRol = "CELL,CET",
            destinoTipo = "CELL_LIST",
            destinoId = idPersonal.toString(),
            destinoLabel = personName
        )
        Toast.makeText(this, "Alerta enviada a $personName.", Toast.LENGTH_SHORT).show()
    }

    /** Cada alerta dirigida lleva la posición del emisor para que el receptor pueda verla y abrirla. */
    private fun alertMessageWithLocation(prefix: String): String? {
        val location = validPair(lastKnownLat, lastKnownLon)
        if (location == null) {
            locationHelper.requestLocationPermissionOrStart()
            Toast.makeText(
                this,
                "Obteniendo tu ubicación. Envía la alerta nuevamente en unos segundos.",
                Toast.LENGTH_LONG
            ).show()
            return null
        }
        return "$prefix\nUBICACION: ${formatAlertCoordinates(location)}"
    }

    private fun formatAlertCoordinates(location: Pair<Double, Double>): String =
        String.format(Locale.US, "%.6f, %.6f", location.first, location.second)

    private fun goToLogin() {
        if (::currentOperation.isInitialized && ::currentUser.isInitialized) {
            stopMediaStream(showToast = false)
        }
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    private companion object {
        /** Grados completos (sin acentos), de más largo a más corto para no cortar "teniente de navio" en "teniente". */
        private val LEADING_RANK_PHRASES = listOf(
            "capitan de navio", "capitan de fragata", "capitan de corbeta",
            "capitan 1/o", "capitan 2/o", "capitan",
            "teniente de navio", "teniente de fragata", "teniente de corbeta",
            "primer teniente", "segundo teniente", "subteniente", "teniente",
            "sargento 1/o", "sargento primero", "sargento 2/o", "sargento segundo", "sargento",
            "general de division", "general de brigada", "general brigadier", "general",
            "vicealmirante", "contralmirante", "almirante",
            "coronel", "mayor", "cabo", "marinero", "soldado"
        ).sortedByDescending { it.length }
        private const val KEY_ACTIVE_PANEL = "main_active_panel"
        private const val REQUEST_CHAT_CAMERA_PERMISSION = 303
        private const val REQUEST_CHAT_AUDIO_PERMISSION = 304
        private const val REQUEST_CHAT_NOTIFICATION_PERMISSION = 305
        private const val REQUEST_VOICE_CALL_AUDIO_PERMISSION = 306
        private const val REQUEST_INCOMING_CALL_AUDIO_PERMISSION = 307
        private const val REQUEST_CHAT_VIDEO_AUDIO_PERMISSION = 308
        private const val TRACKING_ACTIVE_STALE_MS = 30_000L
    }
}
