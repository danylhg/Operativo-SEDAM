package com.operaciones.operaciones_android.ui
import com.operaciones.operaciones_android.config.ApiConfig
import com.operaciones.operaciones_android.config.SedamNetworkConfig
import com.operaciones.operaciones_android.network.ServerDiscovery
import com.operaciones.operaciones_android.network.WifiNetworkBinder
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import com.operaciones.operaciones_android.auth.AuthManager
import com.operaciones.operaciones_android.model.Operation
import com.operaciones.operaciones_android.model.OperationStatus
import com.operaciones.operaciones_android.model.User
import com.operaciones.operaciones_android.model.UserRole
import com.operaciones.operaciones_android.R

class LoginActivity : AppCompatActivity() {
    companion object {
        private const val PHONE_STATE_PERMISSION_REQUEST = 202
        private const val NO_SERVER_MESSAGE =
            "No se encontró el servidor. Conecta el teléfono a la misma red Wi-Fi que la compu " +
                "(o a su hotspot) y, si tienes VPN, apágala o permite la red local."
        private const val VPN_BLOCKS_MESSAGE =
            "La VPN no deja usar el Wi-Fi local. Apaga la VPN (o exclúyela para esta app) " +
                "para conectarte a la compu sin internet."
    }

    private var loginAttempt = 0

    private lateinit var inputUsername: EditText
    private lateinit var inputPassword: EditText
    private lateinit var btnTogglePassword: ImageButton
    private lateinit var btnApiAddress: Button
    private lateinit var btnLogin: Button
    private lateinit var tvError: TextView
    private lateinit var progress: ProgressBar

    // La direccion del servidor se guarda desde el boton del login.
    private val http = OkHttpClient()

    private var currentCall: Call? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var loadingTextRunnable: Runnable? = null
    private var dotCount = 0
    private var requestedPhoneStatePermission = false
    private var passwordVisible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ApiConfig.load(this)
        if (openFromWearIfPossible()) return
        setContentView(R.layout.activity_login)
        mantenerAlturaAlAbrirTeclado()

        inputUsername = findViewById(R.id.inputNumControl)
        inputPassword = findViewById(R.id.inputPassword)
        btnTogglePassword = findViewById(R.id.btnTogglePassword)
        btnApiAddress = findViewById(R.id.btnApiAddress)
        btnLogin      = findViewById(R.id.btnLogin)
        tvError       = findViewById(R.id.tvError)
        progress      = findViewById(R.id.loginProgress)

        inputPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { attemptLogin(); true } else false
        }

        btnLogin.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN) hideKeyboard()
            false
        }
        btnLogin.setOnClickListener { attemptLogin() }
        btnTogglePassword.setOnClickListener { togglePasswordVisibility() }
        findViewById<TextView>(R.id.btnChangePassword).setOnClickListener {
            currentCall?.cancel()
            setLoading(false)
            showPasswordDialog(inputUsername.text.toString().trim(), "", required = false)
        }
        btnApiAddress.setOnClickListener {
            // La dirección debe poder corregirse incluso si una petición quedó
            // esperando respuesta; de otro modo el botón parece no responder.
            currentCall?.cancel()
            setLoading(false)
            showApiAddressDialog()
        }

        // Al volver a abrir la aplicación reutilizamos la sesión guardada si
        // su JWT todavía está dentro de las cuatro horas de vigencia. Los botones
        // se conectan antes: si el servidor no responde, el operador debe poder
        // corregir la dirección o volver a iniciar sesión.
        AuthManager.getCurrentUser(this)?.let { user -> fetchOperacionYNavegar(user) }
    }

    /**
     * Si una petición no llega a la API, busca la compu en la red local y, si la encuentra en
     * otra dirección, la guarda y llama a [retry]. Si no, llama a [onNotFound] con el mensaje.
     */
    private fun searchServerAndRetry(retry: () -> Unit, onNotFound: (String) -> Unit) {
        val attempt = ++loginAttempt
        setLoading(true)
        btnLogin.text = "BUSCANDO SERVIDOR…"
        loadingTextRunnable?.let { mainHandler.removeCallbacks(it) }
        searchServer { found ->
            if (attempt != loginAttempt) return@searchServer
            if (found != null && found != ApiConfig.BASE_URL) {
                saveFoundServer(found)
                Toast.makeText(this, "Servidor encontrado: $found", Toast.LENGTH_SHORT).show()
                retry()
            } else {
                setLoading(false)
                onNotFound(if (WifiNetworkBinder.vpnBlocksWifi) VPN_BLOCKS_MESSAGE else NO_SERVER_MESSAGE)
            }
        }
    }

    private fun openFromWearIfPossible(): Boolean {
        val data = intent?.data ?: return false
        if (data.scheme != "sedam" || data.host != "open-operation") return false
        val user = AuthManager.getCurrentUser(this) ?: return false
        val target = Intent(this, MainActivity::class.java).apply {
            putExtra("USER_ID", user.id)
            putExtra("OPERATION_ID", data.getQueryParameter("operation_id")?.toIntOrNull() ?: -1)
            putExtra("OP_ESTADO", data.getQueryParameter("op_estado") ?: "ACTIVA")
            putExtra("OP_CODIGO", data.getQueryParameter("op_codigo").orEmpty())
            putExtra("OP_NOMBRE", data.getQueryParameter("op_nombre") ?: "Operación")
            putExtra("OP_DESCRIPCION", "")
            putExtra("OP_PRIORIDAD", data.getQueryParameter("op_prioridad") ?: "MEDIA")
            putExtra("OP_FECHA_INICIO", data.getQueryParameter("op_fecha_inicio").orEmpty())
            putExtra("OP_FECHA_FIN", data.getQueryParameter("op_fecha_fin").orEmpty())
            putExtra("OP_LAT", data.getQueryParameter("op_lat")?.toDoubleOrNull() ?: 0.0)
            putExtra("OP_LON", data.getQueryParameter("op_lon")?.toDoubleOrNull() ?: 0.0)
            putExtra("OP_ZOOM", data.getQueryParameter("op_zoom")?.toIntOrNull() ?: 8000)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(target)
        finish()
        return true
    }

    private fun togglePasswordVisibility() {
        passwordVisible = !passwordVisible
        inputPassword.inputType = if (passwordVisible) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        inputPassword.setSelection(inputPassword.text?.length ?: 0)
        btnTogglePassword.setImageResource(if (passwordVisible) R.drawable.ic_eye_off else R.drawable.ic_eye)
        btnTogglePassword.contentDescription = if (passwordVisible) "Ocultar contraseña" else "Mostrar contraseña"
    }

    /**
     * Fija la altura mínima del formulario a la mayor altura visible. Así el teclado
     * no colapsa los espaciadores que lo centran: la página completa, incluido el
     * botón DIRECCIONES, conserva su distribución y se desplaza como una sola pieza.
     */
    private fun mantenerAlturaAlAbrirTeclado() {
        val contenido = findViewById<View>(R.id.loginContent)
        findViewById<View>(R.id.loginScroll).addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val altura = bottom - top
            if (altura > contenido.minimumHeight) {
                contenido.post { contenido.minimumHeight = altura }
            }
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            hideKeyboardIfTouchOutsideFocusedInput(event)
        }
        return super.dispatchTouchEvent(event)
    }

    // ── Paso 1: autenticar ────────────────────────────────────────────────────

    /**
     * @param searchIfUnreachable si no se llega a la API, busca la compu en la red local
     * (sin internet, p. ej. en Ku) y reintenta una vez con la dirección encontrada.
     */
    private fun attemptLogin(searchIfUnreachable: Boolean = true) {
        hideKeyboard()
        val attempt = ++loginAttempt

        val username = inputUsername.text.toString().trim()
        val password = inputPassword.text.toString()
        tvError.visibility = View.GONE

        if (username.isEmpty() || password.isEmpty()) {
            showError("Ingresa tu usuario y contraseña.")
            return
        }

        if (shouldRequestPhoneStatePermission()) {
            requestedPhoneStatePermission = true
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.READ_PHONE_STATE),
                PHONE_STATE_PERMISSION_REQUEST
            )
            return
        }

        currentCall?.cancel()
        setLoading(true)

        val devicePayload = buildDevicePayload()
        val body = JSONObject().apply {
            put("username", username)
            put("password", password)
            put("device", devicePayload)
        }.toString().toRequestBody("application/json".toMediaType())

        val baseUrl = ApiConfig.load(this)
        val req = try {
            Request.Builder().url("$baseUrl/auth/login").post(body).build()
        } catch (_: IllegalArgumentException) {
            setLoading(false)
            showError("La dirección del servidor no es válida. Corrígela desde el botón de configuración.")
            return
        }

        val call = http.newCall(req)
        currentCall = call

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (call.isCanceled()) return
                android.util.Log.e("LoginActivity", "Fallo de red al iniciar sesión: ${call.request().url}", e)
                runOnUiThread {
                    if (attempt != loginAttempt) return@runOnUiThread
                    if (!searchIfUnreachable) {
                        setLoading(false)
                        showError(NO_SERVER_MESSAGE)
                        return@runOnUiThread
                    }
                    searchServerAndRetry(
                        retry = { attemptLogin(searchIfUnreachable = false) },
                        onNotFound = ::showError
                    )
                }
            }
            override fun onResponse(call: Call, response: Response) {
                if (call.isCanceled()) return
                val bodyStr = response.body?.string() ?: ""
                runOnUiThread {
                    setLoading(false)
                    if (bodyStr.trim().startsWith("<")) {
                        showError("La dirección del servidor devolvió HTML en vez de la API. Verifica el puerto (3001) en la configuración.")
                        return@runOnUiThread
                    }
                    try {
                        val json = JSONObject(bodyStr)
                        when {
                            response.isSuccessful && json.optBoolean("ok") ->
                                handleLoginSuccess(json)
                            // Cuenta nueva o restablecida: entró con su código de
                            // acceso de 30 días y debe elegir su contraseña.
                            json.optString("codigo") == "CAMBIO_PASSWORD_REQUERIDO" ->
                                showPasswordDialog(
                                    username,
                                    password,
                                    required = true,
                                    expira = json.optString("expira", "")
                                )
                            else -> {
                                val msg = json.optString("mensaje", "").ifBlank {
                                    if (response.code == 403) "Acceso no autorizado para este dispositivo o usuario."
                                    else "Usuario o contraseña incorrectos."
                                }
                                showError(msg)
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("LoginActivity", "Error al procesar la respuesta: $bodyStr", e)
                        showError("Error al procesar la respuesta.")
                    }
                }
            }
        })
    }

    private fun shouldRequestPhoneStatePermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !requestedPhoneStatePermission &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_PHONE_STATE
            ) != PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PHONE_STATE_PERMISSION_REQUEST) {
            attemptLogin()
        }
    }

    private fun buildDevicePayload(): JSONObject {
        val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        val serialNumber = readDeviceSerial()
        return JSONObject().apply {
            put("plataforma", "ANDROID")
            put("identificador_app", androidId)
            put("android_id", androidId)
            put("numero_serie", serialNumber)
            put("serial", serialNumber)
            put("fabricante", Build.MANUFACTURER.orEmpty())
            put("marca", Build.BRAND.orEmpty())
            put("modelo", Build.MODEL.orEmpty())
            put("dispositivo", Build.DEVICE.orEmpty())
            put("producto", Build.PRODUCT.orEmpty())
            put("sdk_int", Build.VERSION.SDK_INT)
        }
    }

    @Suppress("DEPRECATION")
    private fun readDeviceSerial(): String {
        return try {
            val serial = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val phoneStateGranted = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.READ_PHONE_STATE
                ) == PackageManager.PERMISSION_GRANTED

                if (phoneStateGranted) Build.getSerial() else ""
            } else {
                Build.SERIAL
            }

            serial.takeUnless { it.isNullOrBlank() || it.equals("unknown", ignoreCase = true) }.orEmpty()
        } catch (_: SecurityException) {
            ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun handleLoginSuccess(json: JSONObject) {
        val token = json.optString("token", "")
        val u     = json.optJSONObject("usuario")
        if (token.isEmpty() || u == null) {
            showError("Respuesta de inicio de sesión incompleta.")
            return
        }

        val rolStr = u.optString("rol", "CELL").uppercase()
        val rol = try { UserRole.valueOf(rolStr) } catch (_: Exception) { UserRole.CELL }

        // CET y CELL operan; ADMIN entra como supervisor. CUT solo usa la web.
        if (rol == UserRole.CUT) {
            showError("Este rol solo tiene acceso a la plataforma web.")
            return
        }

        val tabla = u.optString("tabla", "personal")
        val id = if (tabla == "personal")
            u.optInt("id_personal", 0).takeIf { it > 0 } ?: u.optInt("id_usuario", 0)
        else
            u.optInt("id_usuario", 0)
        val idDispositivo = u.optInt("id_dispositivo", 0).takeIf { it > 0 }

        val user = User(
            id        = id,
            nombre    = u.optString("nombre",   ""),
            apellido  = u.optString("apellido", ""),
            username  = u.optString("username", ""),
            rol       = rol,
            jerarquia = u.optString("puesto",   ""),
            tabla     = tabla,
            idDispositivo = idDispositivo
        )

        AuthManager.saveSession(this, user, token)
        fetchOperacionYNavegar(user)
    }

    // ── Paso 2: consultar operación asignada ──────────────────────────────────

    private fun fetchOperacionYNavegar(user: User, searchIfUnreachable: Boolean = true) {
        if (user.esSupervisor) {
            fetchOperacionesSupervision(user, searchIfUnreachable)
            return
        }
        currentCall?.cancel()
        setLoading(true)
        val baseUrl = ApiConfig.BASE_URL

        val req = Request.Builder()
            .url("$baseUrl/ops/personal/${user.id}")
            .get()
            .addHeader("Authorization", "Bearer ${AuthManager.getToken(this)}")
            .build()

        val call = http.newCall(req)
        currentCall = call

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (call.isCanceled()) return
                android.util.Log.e("LoginActivity", "Fallo de red al consultar la operación asignada: ${call.request().url}", e)
                runOnUiThread {
                    if (searchIfUnreachable) {
                        searchServerAndRetry(
                            retry = { fetchOperacionYNavegar(user, searchIfUnreachable = false) },
                            onNotFound = ::showError
                        )
                    } else {
                        setLoading(false)
                        showError("No se pudo obtener la operación asignada.\n$NO_SERVER_MESSAGE")
                    }
                }
            }
            override fun onResponse(call: Call, response: Response) {
                if (call.isCanceled()) return
                val bodyStr = response.body?.string() ?: ""
                runOnUiThread {
                    setLoading(false)
                    try {
                        when {
                            response.isSuccessful -> {
                                val json   = JSONObject(bodyStr)
                                val opJson = json.optJSONObject("operacion")
                                if (opJson != null) navegarConOperacion(user, parseOperacion(opJson))
                                else                navegarSinOperacion(user)
                            }
                            response.code == 404 -> navegarSinOperacion(user)
                            else -> showError("Error del servidor (${response.code}).\nIntenta de nuevo.")
                        }
                    } catch (_: Exception) {
                        showError("Error al procesar la respuesta del servidor.")
                    }
                }
            }
        })
    }

    // ── Supervisor: elegir operación activa ───────────────────────────────────

    private fun fetchOperacionesSupervision(user: User, searchIfUnreachable: Boolean = true) {
        currentCall?.cancel()
        setLoading(true)

        val req = Request.Builder()
            .url("${ApiConfig.BASE_URL}/ops/supervision")
            .get()
            .addHeader("Authorization", "Bearer ${AuthManager.getToken(this)}")
            .build()

        val call = http.newCall(req)
        currentCall = call

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (call.isCanceled()) return
                android.util.Log.e("LoginActivity", "Fallo de red al listar operaciones de supervisión", e)
                runOnUiThread {
                    if (searchIfUnreachable) {
                        searchServerAndRetry(
                            retry = { fetchOperacionesSupervision(user, searchIfUnreachable = false) },
                            onNotFound = { salirDeSupervision(it) }
                        )
                    } else {
                        setLoading(false)
                        salirDeSupervision("No se pudieron obtener las operaciones activas.\nVerifica tu conexión.")
                    }
                }
            }
            override fun onResponse(call: Call, response: Response) {
                if (call.isCanceled()) return
                val bodyStr = response.body?.string() ?: ""
                runOnUiThread {
                    setLoading(false)
                    try {
                        if (!response.isSuccessful) {
                            salirDeSupervision("Error del servidor (${response.code}).\nIntenta de nuevo.")
                            return@runOnUiThread
                        }
                        val items = JSONObject(bodyStr).optJSONArray("items")
                        val operaciones = (0 until (items?.length() ?: 0))
                            .mapNotNull { items?.optJSONObject(it) }
                            .map { parseOperacion(it) }
                        if (operaciones.isEmpty()) {
                            salirDeSupervision("No hay operaciones activas para supervisar.")
                        } else {
                            showOperacionPicker(user, operaciones)
                        }
                    } catch (_: Exception) {
                        salirDeSupervision("Error al procesar la respuesta del servidor.")
                    }
                }
            }
        })
    }

    private fun showOperacionPicker(user: User, operaciones: List<Operation>) {
        val labels = operaciones.map { op ->
            if (op.codigo.isNotBlank()) "${op.nombre}  ·  ${op.codigo}" else op.nombre
        }
        // El fondo del diálogo es oscuro: el texto de cada fila se fija en claro.
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, labels) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                super.getView(position, convertView, parent).also { view ->
                    (view as? TextView)?.apply {
                        setTextColor(Color.parseColor("#F3F7FF"))
                        textSize = 15f
                        setPadding(dp(24), dp(14), dp(24), dp(14))
                    }
                }
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Supervisar operación")
            .setAdapter(adapter) { _, which -> navegarConOperacion(user, operaciones[which]) }
            .setNegativeButton("Cerrar sesión") { _, _ -> salirDeSupervision(null) }
            .setCancelable(false)
            .create()

        dialog.setOnShowListener { styleDarkDialog(dialog) }
        dialog.show()
    }

    // Cierra la sesión del supervisor y vuelve a mostrar el login. Se recrea la
    // actividad porque al reutilizar sesión onCreate no conecta los botones.
    private fun salirDeSupervision(mensaje: String?) {
        AuthManager.logout(this)
        if (mensaje != null) Toast.makeText(this, mensaje, Toast.LENGTH_LONG).show()
        recreate()
    }

    private fun parseOperacion(o: JSONObject): Operation {
        val estadoStr = o.optString("estado", "PLANIFICADA").uppercase()
        val status = try { OperationStatus.valueOf(estadoStr) }
        catch (_: Exception) { OperationStatus.PLANIFICADA }
        val zona = o.optJSONObject("zona")

        return Operation(
            id          = o.getInt("id_operacion"),
            codigo      = o.optString("codigo",      ""),
            nombre      = o.optString("nombre",      "Sin nombre"),
            descripcion = o.optString("descripcion", ""),
            prioridad   = o.optString("prioridad",   "MEDIA"),
            status      = status,
            fechaInicio = o.optString("fecha_inicio", ""),
            fechaFin    = o.optString("fecha_fin",    ""),
            zonaLat     = zona?.optDouble("centroide_lat", 0.0) ?: 0.0,
            zonaLon     = zona?.optDouble("centroide_lon", 0.0) ?: 0.0,
            zonaZoom    = zona?.optInt("zoom_inicial",  8000)   ?: 8000
        )
    }

    // ── Navegación ────────────────────────────────────────────────────────────

    private fun navegarConOperacion(user: User, op: Operation) {
        val intent = when (op.status) {
            OperationStatus.ACTIVA -> Intent(this, MainActivity::class.java)
            else                   -> Intent(this, OperationStatusActivity::class.java)
        }

        intent.putExtra("USER_ID",        user.id)
        intent.putExtra("OPERATION_ID",   op.id)
        intent.putExtra("OP_ESTADO",      op.status.name)   // necesario para OperationStatusActivity
        intent.putExtra("OP_CODIGO",      op.codigo)
        intent.putExtra("OP_NOMBRE",      op.nombre)
        intent.putExtra("OP_DESCRIPCION", op.descripcion)
        intent.putExtra("OP_PRIORIDAD",   op.prioridad)
        intent.putExtra("OP_FECHA_INICIO", op.fechaInicio)
        intent.putExtra("OP_FECHA_FIN",    op.fechaFin)
        intent.putExtra("OP_LAT",          op.zonaLat)
        intent.putExtra("OP_LON",          op.zonaLon)
        intent.putExtra("OP_ZOOM",         op.zonaZoom)

        startActivity(intent)
        finish()
    }

    private fun navegarSinOperacion(user: User) {
        startActivity(
            Intent(this, OperationStatusActivity::class.java).apply {
                putExtra("USER_ID",      user.id)
                putExtra("OPERATION_ID", -1)
            }
        )
        finish()
    }

    // ── UI helpers ────────────────────────────────────────────────────────────

    private fun showError(msg: String) {
        tvError.text       = msg
        tvError.visibility = View.VISIBLE
        inputPassword.animate().translationX(10f).setDuration(50).withEndAction {
            inputPassword.animate().translationX(-10f).setDuration(50).withEndAction {
                inputPassword.animate().translationX(0f).setDuration(50).start()
            }.start()
        }.start()
    }

    /** Busca la API en la red local en segundo plano y entrega la URL (o null) en el hilo principal. */
    private fun searchServer(onResult: (String?) -> Unit) {
        Thread {
            val found = runCatching { ServerDiscovery.find(ApiConfig.BASE_URL) }.getOrNull()
            runOnUiThread { if (!isFinishing && !isDestroyed) onResult(found) }
        }.start()
    }

    /** Guarda la API encontrada; RTMP/HLS personalizados se conservan, los automáticos siguen a la nueva IP. */
    private fun saveFoundServer(apiUrl: String) {
        val oldBase = ApiConfig.BASE_URL
        val rtmp = ApiConfig.RTMP_PUBLISH_BASE_URL
            .takeUnless { it == ApiConfig.defaultRtmpPublishBaseUrl(oldBase) }.orEmpty()
        val hls = ApiConfig.HLS_PLAYBACK_BASE_URL
            .takeUnless { it == ApiConfig.defaultHlsPlaybackBaseUrl(oldBase) }.orEmpty()
        ApiConfig.saveServerUrls(this, apiUrl, rtmp, hls)
        WifiNetworkBinder.refresh()
    }

    private fun showApiAddressDialog() {
        hideKeyboard()

        val defaultRtmpBase = ApiConfig.defaultRtmpPublishBaseUrl(ApiConfig.BASE_URL)
        val defaultHlsBase = ApiConfig.defaultHlsPlaybackBaseUrl(ApiConfig.BASE_URL)

        val inputAddress = EditText(this).apply {
            setText(ApiConfig.BASE_URL)
            hint = "192.168.1.20:3001"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
            setSelectAllOnFocus(true)
            styleServerInput()
        }

        val inputRtmpAddress = EditText(this).apply {
            setText(ApiConfig.RTMP_PUBLISH_BASE_URL.takeUnless { it == defaultRtmpBase }.orEmpty())
            hint = defaultRtmpBase
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
            setSelectAllOnFocus(true)
            styleServerInput()
        }

        val inputHlsAddress = EditText(this).apply {
            setText(ApiConfig.HLS_PLAYBACK_BASE_URL.takeUnless { it == defaultHlsBase }.orEmpty())
            hint = defaultHlsBase
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
            setSelectAllOnFocus(true)
            styleServerInput()
        }

        val sedam = SedamNetworkConfig.load(this)
        val inputSedamUrl = EditText(this).apply {
            setText(sedam.url)
            hint = SedamNetworkConfig.DEFAULT_URL
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
            setSelectAllOnFocus(true)
            styleServerInput()
        }

        val inputSedamSerial = EditText(this).apply {
            setText(sedam.serial)
            hint = "Número de serie (NS)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            isSingleLine = true
            setSelectAllOnFocus(true)
            styleServerInput()
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), dp(8))

            addLabeledInput("API", inputAddress)
            addLabeledInput("RTMP opcional", inputRtmpAddress)
            addLabeledInput("HLS opcional", inputHlsAddress)
            addLabeledInput("Red SEDAM (socket)", inputSedamUrl)
            addLabeledInput("NS de la red SEDAM", inputSedamSerial)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Direcciones del servidor")
            .setMessage("Configura la conexión con la API. RTMP y HLS son opcionales.")
            .setView(content)
            .setNegativeButton("Cancelar", null)
            .setNeutralButton("Buscar", null)
            .setPositiveButton("Guardar", null)
            .create()

        dialog.setOnShowListener {
            styleDarkDialog(dialog)
            // Busca la compu en la red local (sin internet) y llena la dirección de la API.
            val searchButton = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
            searchButton.setOnClickListener {
                searchButton.isEnabled = false
                searchButton.text = "Buscando…"
                inputAddress.error = null
                searchServer { found ->
                    searchButton.isEnabled = true
                    searchButton.text = "Buscar"
                    if (found != null) {
                        inputAddress.setText(found)
                        Toast.makeText(this, "Servidor encontrado: $found. Toca Guardar.", Toast.LENGTH_SHORT).show()
                    } else {
                        inputAddress.error = "No se encontró la API en esta red."
                    }
                }
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val urls = try {
                    ApiConfig.saveServerUrls(
                        this,
                        inputAddress.text.toString(),
                        inputRtmpAddress.text.toString(),
                        inputHlsAddress.text.toString()
                    )
                } catch (e: IllegalArgumentException) {
                    val message = e.message
                    when {
                        message?.contains("RTMP", ignoreCase = true) == true -> inputRtmpAddress.error = message
                        message?.contains("HLS", ignoreCase = true) == true -> inputHlsAddress.error = message
                        else -> inputAddress.error = message
                    }
                    return@setOnClickListener
                }

                SedamNetworkConfig.save(this, inputSedamUrl.text.toString(), inputSedamSerial.text.toString())
                WifiNetworkBinder.refresh()
                loginAttempt++
                currentCall?.cancel()
                setLoading(false)
                tvError.visibility = View.GONE
                Toast.makeText(this, "Servidor guardado: ${urls.apiBaseUrl}", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }

        dialog.show()
        dialog.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
        )
        inputAddress.requestFocus()
    }

    private fun styleDarkDialog(dialog: AlertDialog) {
        dialog.window?.setBackgroundDrawableResource(R.drawable.bg_server_dialog)
        val alertTitleId = resources.getIdentifier("alertTitle", "id", "android")
        dialog.findViewById<TextView>(alertTitleId)?.apply {
            setTextColor(Color.parseColor("#F3F7FF"))
            textSize = 20f
        }
        dialog.findViewById<TextView>(android.R.id.message)?.apply {
            setTextColor(Color.parseColor("#B8C8DF"))
            textSize = 14f
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).apply {
            setTextColor(Color.parseColor("#A8B6CF"))
            background = null
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
            setTextColor(Color.parseColor("#69B4FF"))
            background = null
        }
    }

    // ── Elegir / cambiar contraseña ───────────────────────────────────────────

    // required = la cuenta entró con su código de acceso (vigencia de 30 días)
    // y debe definir su contraseña antes de continuar. Sin required, es un
    // cambio voluntario con la contraseña actual.
    private fun showPasswordDialog(
        username: String,
        actual: String,
        required: Boolean,
        expira: String = ""
    ) {
        hideKeyboard()

        fun passwordInput(hintText: String) = EditText(this).apply {
            hint = hintText
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
            styleServerInput()
        }

        val inputUser = EditText(this).apply {
            setText(username)
            inputType = InputType.TYPE_CLASS_TEXT
            isSingleLine = true
            styleServerInput()
        }
        val inputActual = passwordInput("").apply { setText(actual) }
        val inputNueva = passwordInput("Mínimo 8, con letras y números")
        val inputConfirmar = passwordInput("")

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), dp(8))
            if (!required) {
                addLabeledInput("USUARIO", inputUser)
                addLabeledInput("CONTRASEÑA ACTUAL", inputActual)
            }
            addLabeledInput("NUEVA CONTRASEÑA", inputNueva)
            addLabeledInput("CONFIRMAR CONTRASEÑA", inputConfirmar)
        }

        val vence = formatFechaIso(expira)
        val message = if (required) {
            "Es tu primer acceso con código temporal. Define una contraseña propia" +
                (if (vence.isNotEmpty()) " antes del $vence" else "") +
                "; la seguirás usando hasta que decidas cambiarla."
        } else {
            "Ingresa tu contraseña actual y la nueva."
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle(if (required) "Elige tu contraseña" else "Cambiar contraseña")
            .setMessage(message)
            .setView(content)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Guardar", null)
            .setCancelable(false)
            .create()

        dialog.setOnShowListener {
            styleDarkDialog(dialog)
            val btnSave = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnSave.setOnClickListener {
                val user = inputUser.text.toString().trim()
                val passActual = inputActual.text.toString()
                val nueva = inputNueva.text.toString()
                val confirmar = inputConfirmar.text.toString()

                when {
                    user.isEmpty() -> { inputUser.error = "Ingresa tu usuario"; return@setOnClickListener }
                    passActual.isEmpty() -> { inputActual.error = "Ingresa tu contraseña actual"; return@setOnClickListener }
                    nueva.length < 8 || !nueva.any { it.isLetter() } || !nueva.any { it.isDigit() } -> {
                        inputNueva.error = "Mínimo 8 caracteres, con letras y números"
                        return@setOnClickListener
                    }
                    nueva != confirmar -> { inputConfirmar.error = "Las contraseñas no coinciden"; return@setOnClickListener }
                }

                btnSave.isEnabled = false
                submitPasswordChange(user, passActual, nueva) { error ->
                    btnSave.isEnabled = true
                    if (error != null) {
                        inputNueva.error = error
                        return@submitPasswordChange
                    }
                    dialog.dismiss()
                    inputUsername.setText(user)
                    if (required) {
                        // Entra directamente con la contraseña recién elegida.
                        inputPassword.setText(nueva)
                        attemptLogin()
                    } else {
                        inputPassword.setText("")
                        tvError.visibility = View.GONE
                        Toast.makeText(this, "Contraseña actualizada. Inicia sesión con tu nueva contraseña.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }

        dialog.show()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        (if (!required && username.isEmpty()) inputUser else if (required) inputNueva else inputActual).requestFocus()
    }

    // onDone recibe null si se guardó, o el mensaje de error del servidor.
    private fun submitPasswordChange(
        username: String,
        actual: String,
        nueva: String,
        onDone: (String?) -> Unit
    ) {
        val body = JSONObject().apply {
            put("username", username)
            put("password_actual", actual)
            put("nueva_password", nueva)
        }.toString().toRequestBody("application/json".toMediaType())

        val req = try {
            Request.Builder().url("${ApiConfig.load(this)}/auth/password").post(body).build()
        } catch (_: IllegalArgumentException) {
            onDone("La dirección del servidor no es válida.")
            return
        }

        http.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                android.util.Log.e("LoginActivity", "Fallo de red al cambiar contraseña", e)
                runOnUiThread { onDone("No se pudo conectar.") }
            }
            override fun onResponse(call: Call, response: Response) {
                val bodyStr = response.body?.string() ?: ""
                val json = try { JSONObject(bodyStr) } catch (_: Exception) { null }
                runOnUiThread {
                    if (response.isSuccessful && json?.optBoolean("ok") == true) onDone(null)
                    else onDone(json?.optString("mensaje", "")?.ifBlank { null } ?: "No se pudo cambiar la contraseña.")
                }
            }
        })
    }

    // "2026-11-25T18:00:00.000Z" -> "25/11/2026"
    private fun formatFechaIso(value: String): String {
        val parts = value.take(10).split("-")
        return if (parts.size == 3 && parts[0].length == 4) "${parts[2]}/${parts[1]}/${parts[0]}" else ""
    }

    private fun EditText.styleServerInput() {
        background = ContextCompat.getDrawable(this@LoginActivity, R.drawable.bg_server_input)
        setTextColor(Color.parseColor("#F3F7FF"))
        setHintTextColor(Color.parseColor("#7F9CB8"))
        textSize = 14f
        setPadding(dp(14), 0, dp(14), 0)
        minHeight = dp(48)
    }

    private fun LinearLayout.addLabeledInput(label: String, input: EditText) {
        addView(
            TextView(context).apply {
                text = label
                setTextColor(Color.parseColor("#A8B6CF"))
                textSize = 11f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
                bottomMargin = dp(6)
            }
        )
        addView(
            input,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
    }

    private fun setLoading(loading: Boolean) {
        progress.visibility = if (loading) View.VISIBLE else View.GONE
        btnLogin.isEnabled  = true
        btnLogin.alpha      = if (loading) 0.8f else 1f
        if (::btnApiAddress.isInitialized) {
            // Mantener disponible la configuración permite cambiar de servidor
            // cuando la conexión actual se queda esperando o falla.
            btnApiAddress.isEnabled = true
            btnApiAddress.alpha = 1f
        }

        loadingTextRunnable?.let { mainHandler.removeCallbacks(it) }
        if (loading) {
            dotCount = 0
            loadingTextRunnable = object : Runnable {
                override fun run() {
                    dotCount = (dotCount + 1) % 4
                    val dots = ".".repeat(dotCount)
                    btnLogin.text = "CONECTANDO$dots"
                    mainHandler.postDelayed(this, 500)
                }
            }
            mainHandler.post(loadingTextRunnable!!)
        } else {
            btnLogin.text = "INICIAR SESIÓN"
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun hideKeyboard() {
        inputUsername.clearFocus()
        inputPassword.clearFocus()
        btnLogin.requestFocus()

        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val token = currentFocus?.windowToken ?: btnLogin.windowToken
        imm.hideSoftInputFromWindow(token, 0)
    }

    private fun hideKeyboardIfTouchOutsideFocusedInput(event: MotionEvent) {
        val focusedInput = currentFocus as? EditText ?: return
        val inputBounds = Rect()
        focusedInput.getGlobalVisibleRect(inputBounds)

        if (inputBounds.contains(event.rawX.toInt(), event.rawY.toInt())) return

        focusedInput.clearFocus()
        btnLogin.requestFocus()

        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(focusedInput.windowToken, 0)
    }
}
