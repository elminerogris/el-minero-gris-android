package com.elminerogris.agente

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.UUID

class MainActivity : AppCompatActivity() {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var liveRefreshJob: Job? = null

    private val urlPanel = "https://elminerogris.com/login"
    private val urlLogin = "https://elminerogris.com/api/agente/login"
    private val urlHealthCheck = "https://elminerogris.com/api/agente/apk_version"
    private var mostrandoFormularioLogin = false
    private var actualizandoSwitchInterno = false
    private var esTemaClaro = false
    private var ultimoTemaAplicado: Boolean? = null
    private var blindajeExpandidoManual: Boolean? = null
    @Volatile private var cachedLanInfo: NetworkHelper.LanInfo? = null
    @Volatile private var refrescoLanEnCurso = false

    // Componentes del Panel Web y Navegación Unificada
    private lateinit var webView: WebView
    private lateinit var webProgressBar: ProgressBar
    private lateinit var panelLayout: FrameLayout
    private lateinit var panelOfflineView: LinearLayout
    private var splashOverlay: FrameLayout? = null
    private var splashOcultado = false
    private var webErrorMainFrame = false
    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null
    private lateinit var scrollAgente: ScrollView
    private var mostrandoAgente: Boolean = false
    private var mostrandoWebOverlay: Boolean = false
    private lateinit var composeView: ComposeView
    private lateinit var webHeaderBar: LinearLayout
    private lateinit var btnCerrarWebOverlay: Button
    private lateinit var btnReloadWebOverlay: Button
    private lateinit var txtWebOverlayTitle: TextView

    // Estado reactivo 100% nativo para Compose UI
    private val nativeUserState = mutableStateOf("")
    private val nativeApiKeyState = mutableStateOf("")
    private val nativeThemeModeState = mutableStateOf("auto")
    private val nativeLightThemeState = mutableStateOf(false)
    private val nativeLangModeState = mutableStateOf("auto")
    private val nativeLangState = mutableStateOf(MgLang.ES)
    private val nativeAgentSnapshotState = mutableStateOf(AgentLocalSnapshot())
    private val nativeTabState = mutableStateOf(AppTab.RESUMEN)
    private val nativeSelectedMinerState = mutableStateOf<MineroItem?>(null)
    private val nativeWebOverlayState = mutableStateOf(false)
    private val nativeOpenAgenteTickState = mutableStateOf(0)

    // Contenedores temáticos
    private lateinit var mainLayout: FrameLayout
    private lateinit var topNavAgente: LinearLayout
    private lateinit var btnVolverPanel: Button
    private lateinit var txtTopTitulo: TextView
    private lateinit var txtTopSub: TextView
    private lateinit var txtTopPill: TextView
    private lateinit var txtHerramientasLabel: TextView
    private lateinit var txtFooterMarca: TextView
    private lateinit var txtOfflineTitulo: TextView
    private lateinit var txtOfflineDesc: TextView
    private lateinit var btnOfflineReintentar: Button
    private lateinit var btnOfflineAgente: Button

    private val metricBoxes = mutableListOf<Triple<LinearLayout, TextView, TextView>>()
    private lateinit var boxSubredCard: LinearLayout

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val cb = fileUploadCallback
        fileUploadCallback = null
        if (cb == null) return@registerForActivityResult
        var uris: Array<Uri>? = null
        if (res.resultCode == RESULT_OK && res.data != null) {
            val data = res.data
            val clip = data?.clipData
            if (clip != null && clip.itemCount > 0) {
                uris = Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
            } else if (data?.data != null) {
                uris = arrayOf(data.data!!)
            }
        }
        cb.onReceiveValue(uris)
    }

    private lateinit var cardBanner: LinearLayout
    private lateinit var txtBadgeEstado: TextView
    private lateinit var txtDescEstado: TextView
    private lateinit var txtEstadoTunel: TextView

    private lateinit var valAsics: TextView
    private lateinit var valSync: TextView
    private lateinit var valSede: TextView
    private lateinit var valSubred: TextView

    private lateinit var txtCheckWifi: TextView

    // Modo 24/7 (Batería sin restricciones + Notificaciones + Fabricante OEM)
    private lateinit var cardModo247: LinearLayout
    private lateinit var boxBlindajeDetalle: LinearLayout
    private lateinit var txtTitulo247: TextView
    private lateinit var txtToggle247Hint: TextView
    private lateinit var txtDesc247: TextView
    private lateinit var switchModo247: Switch
    private lateinit var txtEstadoModo247: TextView
    private lateinit var txtEstadoNotif247: TextView
    private lateinit var btnActivarNotif247: Button
    private lateinit var boxOem247: LinearLayout
    private lateinit var txtOemTitulo: TextView
    private lateinit var txtOemPasos: TextView
    private lateinit var btnAbrirOem: Button
    private lateinit var btnConfirmarOem: Button

    // Clima / GPS opcional
    private lateinit var cardClima: LinearLayout
    private lateinit var txtTituloClima: TextView
    private lateinit var txtDescClima: TextView
    private lateinit var switchClima: Switch
    private lateinit var txtEstadoClima: TextView

    private lateinit var cardLoginForm: LinearLayout
    private lateinit var txtLoginTitulo: TextView
    private lateinit var txtLoginSub: TextView
    private lateinit var cardAccionRapida: LinearLayout
    private lateinit var txtCuentaGuardada: TextView
    private lateinit var inpUser: EditText
    private lateinit var inpPass: EditText
    private lateinit var txtErrorLogin: TextView
    private lateinit var btnConectarLogin: Button
    private lateinit var btnIniciarRapido: Button
    private lateinit var btnDetener: Button
    private lateinit var btnCambiarCuenta: TextView
    private lateinit var btnDiagnostico: Button
    private lateinit var btnActualizar: Button
    private lateinit var btnVerLog: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        obtenerOCrearAgentId(prefs)
        MgI18n.syncFromPrefs(this)
        nativeLangModeState.value = MgI18n.activeMode
        nativeLangState.value = MgI18n.activeLang
        esTemaClaro = resolverTemaClaro(prefs.getString("emg_theme", "auto") ?: "auto")

        val dp = resources.displayMetrics.density
        fun Int.dp(): Int = (this * dp).toInt()

        fun fondo(colorHex: String, radioDp: Int = 12, bordeHex: String? = null, grosorDp: Int = 1): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(colorHex))
                cornerRadius = radioDp.dp().toFloat()
                if (bordeHex != null) setStroke(grosorDp.dp(), Color.parseColor(bordeHex))
            }
        }

        fun crearCajaMetrica(etiqueta: String): Pair<LinearLayout, TextView> {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = fondo("#161926", 12, "#25283A")
                setPadding(12.dp(), 11.dp(), 12.dp(), 11.dp())
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val lbl = TextView(this).apply {
                text = etiqueta
                textSize = 10.5f
                setTextColor(Color.parseColor("#9499B0"))
                setTypeface(null, Typeface.BOLD)
            }
            val valor = TextView(this).apply {
                text = "-"
                textSize = 15.5f
                setTextColor(Color.WHITE)
                typeface = Typeface.MONOSPACE
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, 4.dp(), 0, 0)
            }
            box.addView(lbl)
            box.addView(valor)
            metricBoxes.add(Triple(box, lbl, valor))
            return Pair(box, valor)
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0D0F17"))
            isFillViewport = true
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp(), 14.dp(), 16.dp(), 28.dp())
        }

        // ==================== 1. CABECERA SUPERIOR UNIFICADA CON EL PANEL ====================
        topNavAgente = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = fondo("#12141F", 12, "#25283A")
            setPadding(10.dp(), 10.dp(), 12.dp(), 10.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12.dp() }
        }

        btnVolverPanel = Button(this).apply {
            text = mTr("← Panel")
            isAllCaps = false
            textSize = 12.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#60A5FA"))
            background = fondo("#161926", 8, "#25283A")
            setPadding(12.dp(), 5.dp(), 12.dp(), 5.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                36.dp()
            ).apply { rightMargin = 10.dp() }
        }
        btnVolverPanel.setOnClickListener { cambiarVistaAgente(false) }

        val pInfo = packageManager.getPackageInfo(packageName, 0)
        val versionLocalName = pInfo.versionName ?: "1.0"

        val headerTxt = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        txtTopTitulo = TextView(this).apply {
            text = mTr("MinerGris · Agente")
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        txtTopSub = TextView(this).apply {
            text = "Gris Systems · v$versionLocalName"
            textSize = 11.2f
            setTextColor(Color.parseColor("#9499B0"))
        }
        headerTxt.addView(txtTopTitulo)
        headerTxt.addView(txtTopSub)

        txtTopPill = TextView(this).apply {
            text = "● ACTIVO"
            textSize = 10.8f
            setTypeface(null, Typeface.BOLD)
            setPadding(10.dp(), 5.dp(), 10.dp(), 5.dp())
        }

        topNavAgente.addView(btnVolverPanel)
        topNavAgente.addView(headerTxt)
        topNavAgente.addView(txtTopPill)
        root.addView(topNavAgente)

        // ==================== 2. TARJETA PRINCIPAL DE ESTADO ====================
        cardBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16.dp(), 15.dp(), 16.dp(), 15.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12.dp() }
        }

        txtBadgeEstado = TextView(this).apply {
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
        }
        txtDescEstado = TextView(this).apply {
            textSize = 12.6f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 5.dp(), 0, 0)
        }
        txtEstadoTunel = TextView(this).apply {
            textSize = 11.8f
            typeface = Typeface.MONOSPACE
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 8.dp(), 0, 0)
        }
        cardBanner.addView(txtBadgeEstado)
        cardBanner.addView(txtDescEstado)
        cardBanner.addView(txtEstadoTunel)
        root.addView(cardBanner)

        // ==================== 3. CONTROL PRINCIPAL (ACTIVAR / PAUSAR) ====================
        cardAccionRapida = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#161926", 12, "#25283A")
            setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12.dp() }
        }

        txtCuentaGuardada = TextView(this).apply {
            textSize = 12.8f
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 0, 0, 10.dp())
        }

        btnIniciarRapido = Button(this).apply {
            text = mTr("▶   Activar Monitoreo 24/7")
            isAllCaps = false
            textSize = 14.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = fondo("#3366FF", 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                48.dp()
            )
        }

        btnDetener = Button(this).apply {
            text = mTr("⏸   Pausar Agente Temporalmente")
            isAllCaps = false
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FECACA"))
            background = fondo("#2C1219", 10, "#FF5252")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                46.dp()
            )
        }

        btnCambiarCuenta = TextView(this).apply {
            text = mTr("Cambiar cuenta vinculada")
            textSize = 12.2f
            setTextColor(Color.parseColor("#60A5FA"))
            gravity = Gravity.CENTER
            setPadding(0, 10.dp(), 0, 2.dp())
        }

        cardAccionRapida.addView(txtCuentaGuardada)
        cardAccionRapida.addView(btnIniciarRapido)
        cardAccionRapida.addView(btnDetener)
        cardAccionRapida.addView(btnCambiarCuenta)
        root.addView(cardAccionRapida)

        // ==================== 4. MÉTRICAS EN VIVO Y RED LAN UNIFICADAS (2x2) ====================
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 8.dp() }
        }
        val (boxAsics, vAsics) = crearCajaMetrica("MINEROS EN RED")
        val (boxSync, vSync) = crearCajaMetrica("ÚLTIMO ENVÍO")
        valAsics = vAsics
        valSync = vSync
        (boxAsics.layoutParams as LinearLayout.LayoutParams).rightMargin = 8.dp()
        row1.addView(boxAsics)
        row1.addView(boxSync)
        root.addView(row1)

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12.dp() }
        }
        val (boxSede, vSede) = crearCajaMetrica(mTr("ID DEL TELÉFONO"))
        val (boxSubred, vSubred) = crearCajaMetrica(mTr("RED LAN (WI-FI / CABLE)"))
        boxSubredCard = boxSubred
        valSede = vSede
        valSubred = vSubred

        txtCheckWifi = TextView(this).apply {
            textSize = 10.8f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 4.dp(), 0, 0)
        }
        boxSubred.addView(txtCheckWifi)

        (boxSede.layoutParams as LinearLayout.LayoutParams).rightMargin = 8.dp()
        row2.addView(boxSede)
        row2.addView(boxSubred)
        root.addView(row2)

        // ==================== 5. FORMULARIO DE INICIO DE SESIÓN ====================
        cardLoginForm = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#161926", 12, "#25283A")
            setPadding(16.dp(), 16.dp(), 16.dp(), 16.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12.dp() }
        }

        txtLoginTitulo = TextView(this).apply {
            text = mTr("Vincular tu cuenta")
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        txtLoginSub = TextView(this).apply {
            text = mTr("Usa el mismo usuario y contraseña con los que entras al Panel Web.")
            textSize = 12f
            setTextColor(Color.parseColor("#9499B0"))
            setPadding(0, 3.dp(), 0, 12.dp())
        }
        cardLoginForm.addView(txtLoginTitulo)
        cardLoginForm.addView(txtLoginSub)

        inpUser = EditText(this).apply {
            hint = mTr("Usuario o correo")
            setText(prefs.getString("username", ""))
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#747991"))
            background = fondo("#0A0C12", 8, "#25283A")
            setPadding(12.dp(), 12.dp(), 12.dp(), 12.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10.dp() }
        }

        inpPass = EditText(this).apply {
            hint = mTr("Contraseña")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#747991"))
            background = fondo("#0A0C12", 8, "#25283A")
            setPadding(12.dp(), 12.dp(), 12.dp(), 12.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 10.dp() }
        }

        txtErrorLogin = TextView(this).apply {
            textSize = 12.5f
            setTextColor(Color.parseColor("#FF5252"))
            setPadding(0, 0, 0, 10.dp())
            visibility = View.GONE
        }

        btnConectarLogin = Button(this).apply {
            text = mTr("Conectar e Iniciar Agente")
            isAllCaps = false
            textSize = 14.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = fondo("#3366FF", 10)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                48.dp()
            )
        }

        cardLoginForm.addView(inpUser)
        cardLoginForm.addView(inpPass)
        cardLoginForm.addView(txtErrorLogin)
        cardLoginForm.addView(btnConectarLogin)
        root.addView(cardLoginForm)

        // ==================== 6. TARJETA DE BLINDAJE 24/7 (COLAPSABLE SI YA ESTÁ COMPLETO) ====================
        cardModo247 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#161926", 12, "#25283A")
            setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12.dp() }
        }

        val fila247Header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val tituloCol247 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        txtTitulo247 = TextView(this).apply {
            text = mTr("Blindaje 24/7 (Anti-cortes)")
            textSize = 13.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        txtToggle247Hint = TextView(this).apply {
            text = "Toca para ver detalles ▾"
            textSize = 11.2f
            setTextColor(Color.parseColor("#9499B0"))
            setPadding(0, 2.dp(), 0, 0)
        }
        tituloCol247.addView(txtTitulo247)
        tituloCol247.addView(txtToggle247Hint)

        switchModo247 = Switch(this)

        fila247Header.addView(tituloCol247)
        fila247Header.addView(switchModo247)
        tituloCol247.setOnClickListener {
            val abiertoActual = (boxBlindajeDetalle.visibility == View.VISIBLE)
            blindajeExpandidoManual = !abiertoActual
            actualizarTodoUI()
        }

        boxBlindajeDetalle = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        txtDesc247 = TextView(this).apply {
            text = mTr("1) Batería sin restricciones (Android Doze): evita que el sistema suspenda el agente al apagar la pantalla.")
            textSize = 11.6f
            setTextColor(Color.parseColor("#9499B0"))
            setPadding(0, 8.dp(), 0, 5.dp())
        }

        txtEstadoModo247 = TextView(this).apply {
            textSize = 11.8f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 2.dp(), 0, 6.dp())
        }

        txtEstadoNotif247 = TextView(this).apply {
            textSize = 11.8f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 4.dp(), 0, 4.dp())
        }

        btnActivarNotif247 = Button(this).apply {
            text = mTr("Activar notificación permanente")
            isAllCaps = false
            textSize = 12.2f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            background = fondo("#92400E", 8, "#F59E0B")
            setPadding(12.dp(), 6.dp(), 12.dp(), 6.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 8.dp() }
            visibility = View.GONE
        }

        boxOem247 = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#0A0C12", 10, "#25283A")
            setPadding(12.dp(), 10.dp(), 12.dp(), 10.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 4.dp() }
        }

        txtOemTitulo = TextView(this).apply {
            textSize = 12.3f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#E2E8F0"))
        }

        txtOemPasos = TextView(this).apply {
            textSize = 11.4f
            setTextColor(Color.parseColor("#9499B0"))
            setPadding(0, 5.dp(), 0, 8.dp())
        }

        val filaOemBtns = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        btnAbrirOem = Button(this).apply {
            text = "Ajustes de marca"
            isAllCaps = false
            textSize = 11.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#60A5FA"))
            background = fondo("#121A2E", 8, "#3366FF")
            setPadding(8.dp(), 6.dp(), 8.dp(), 6.dp())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = 6.dp()
            }
        }

        btnConfirmarOem = Button(this).apply {
            text = "✓ Listo"
            isAllCaps = false
            textSize = 11.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#CBD5E1"))
            background = fondo("#161926", 8, "#25283A")
            setPadding(8.dp(), 6.dp(), 8.dp(), 6.dp())
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        filaOemBtns.addView(btnAbrirOem)
        filaOemBtns.addView(btnConfirmarOem)
        boxOem247.addView(txtOemTitulo)
        boxOem247.addView(txtOemPasos)
        boxOem247.addView(filaOemBtns)

        boxBlindajeDetalle.addView(txtDesc247)
        boxBlindajeDetalle.addView(txtEstadoModo247)
        boxBlindajeDetalle.addView(txtEstadoNotif247)
        boxBlindajeDetalle.addView(btnActivarNotif247)
        boxBlindajeDetalle.addView(boxOem247)

        cardModo247.addView(fila247Header)
        cardModo247.addView(boxBlindajeDetalle)
        root.addView(cardModo247)

        // ==================== 7. TARJETA OPCIONAL: CLIMA EXACTO ====================
        cardClima = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = fondo("#161926", 12, "#25283A")
            setPadding(16.dp(), 14.dp(), 16.dp(), 14.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14.dp() }
        }

        val filaClimaHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        txtTituloClima = TextView(this).apply {
            text = mTr("Clima exacto de tus ASICs")
            textSize = 13.8f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        switchClima = Switch(this).apply {
            isChecked = prefs.getBoolean("gps_enabled", false)
        }

        filaClimaHeader.addView(txtTituloClima)
        filaClimaHeader.addView(switchClima)

        txtDescClima = TextView(this).apply {
            text = mTr("Opcional: activa el GPS para medir la temperatura exterior exacta de tu granja y mejorar la protección térmica automática.")
            textSize = 11.6f
            setTextColor(Color.parseColor("#9499B0"))
            setPadding(0, 6.dp(), 0, 4.dp())
        }

        txtEstadoClima = TextView(this).apply {
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 2.dp(), 0, 0)
        }

        cardClima.addView(filaClimaHeader)
        cardClima.addView(txtDescClima)
        cardClima.addView(txtEstadoClima)
        root.addView(cardClima)

        // ==================== 8. HERRAMIENTAS DE SOPORTE ====================
        txtHerramientasLabel = TextView(this).apply {
            text = mTr("HERRAMIENTAS Y DIAGNÓSTICO")
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#747991"))
            setPadding(2.dp(), 4.dp(), 0, 8.dp())
        }
        root.addView(txtHerramientasLabel)

        btnDiagnostico = Button(this).apply {
            text = mTr("Probar conexión con mis mineros")
            isAllCaps = false
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            background = fondo("#102235", 10, "#0284C7")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                44.dp()
            ).apply { bottomMargin = 10.dp() }
        }

        btnActualizar = Button(this).apply {
            text = UpdateManager.etiquetaBotonInicial()
            isAllCaps = false
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
            background = fondo("#0D231C", 10, "#059669")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                44.dp()
            ).apply { bottomMargin = 10.dp() }
        }

        btnVerLog = Button(this).apply {
            text = mTr("Historial técnico y eventos del agente")
            isAllCaps = false
            textSize = 13.2f
            setTextColor(Color.parseColor("#CBD5E1"))
            background = fondo("#161926", 10, "#25283A")
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                42.dp()
            )
        }
        btnVerLog.setOnClickListener { mostrarHistorialLogDialog() }

        txtFooterMarca = TextView(this).apply {
            text = "MinerGris v$versionLocalName · Gris Systems"
            textSize = 11.2f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#64748B"))
            setPadding(0, 18.dp(), 0, 4.dp())
        }

        root.addView(btnDiagnostico)
        root.addView(btnActualizar)
        root.addView(btnVerLog)
        root.addView(txtFooterMarca)

        scroll.addView(root)
        scrollAgente = scroll
        scrollAgente.layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )

        // ==================== PANEL WEB (WEBVIEW A PANTALLA COMPLETA) ====================
        panelLayout = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#0A0C12"))
        }

        webProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            max = 100
            progress = 0
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                3.dp()
            ).apply { gravity = Gravity.TOP }
            progressDrawable = GradientDrawable().apply {
                setColor(Color.parseColor("#3B82F6"))
            }
        }

        webView = WebView(this).apply {
            val wv = this
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.parseColor("#0A0C12"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
                displayZoomControls = false
                setSupportZoom(true)
                textZoom = 100
                cacheMode = WebSettings.LOAD_DEFAULT
                val playTag = if (BuildConfig.ES_GOOGLE_PLAY) " MinerGris-GooglePlay/1.0" else ""
                userAgentString = "$userAgentString MinerGris-AndroidApp/1.0 ElMineroGris-AndroidApp/1.0$playTag"
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
            addJavascriptInterface(EmgAndroidBridge(), "EmgAndroid")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val uri = request?.url ?: return false
                    val host = uri.host?.lowercase() ?: ""
                    val path = uri.path?.lowercase() ?: ""
                    val isProxyHost = host.startsWith("r-") && host.endsWith(".elminerogris.com")
                    if (BuildConfig.ES_GOOGLE_PLAY && !isProxyHost && !path.startsWith("/proxy/") && (
                            path == "" || path == "/" ||
                            path.startsWith("/plan") || path.startsWith("/pago") ||
                            path.startsWith("/api/pagos") || path.startsWith("/descargar_apk") ||
                            path.startsWith("/descargar-apk") || path.startsWith("/app/android")
                        )) {
                        val hasApiKey = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                            .getString("api_key", "").orEmpty().isNotEmpty()
                        if (hasApiKey) {
                            cerrarWebOverlay()
                        } else {
                            view?.loadUrl("https://elminerogris.com/login")
                        }
                        return true
                    }
                    if (host == "elminerogris.com" || host.endsWith(".elminerogris.com")) {
                        return false
                    }
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, uri))
                    } catch (_: Exception) {}
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    webErrorMainFrame = false
                    panelOfflineView.visibility = View.GONE
                    webProgressBar.progress = 15
                    webProgressBar.visibility = View.VISIBLE
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        webErrorMainFrame = true
                        panelOfflineView.visibility = View.VISIBLE
                        ocultarSplashInicial()
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    webProgressBar.visibility = View.GONE
                    if (!webErrorMainFrame) {
                        panelOfflineView.visibility = View.GONE
                    }
                    ocultarSplashInicial()
                    sincronizarSesionDesdeWeb()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    webProgressBar.progress = newProgress
                    if (newProgress >= 90) {
                        ocultarSplashInicial()
                    }
                    if (newProgress >= 100) {
                        webProgressBar.visibility = View.GONE
                    } else {
                        webProgressBar.visibility = View.VISIBLE
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    fileUploadCallback?.onReceiveValue(null)
                    fileUploadCallback = filePathCallback
                    return try {
                        val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                        fileChooserLauncher.launch(intent)
                        true
                    } catch (_: Exception) {
                        fileUploadCallback = null
                        false
                    }
                }
            }
            setDownloadListener { url, _, contentDisposition, mimeType, _ ->
                descargarArchivoDesdeWebView(url, contentDisposition, mimeType)
            }
        }

        panelOfflineView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0D0F17"))
            setPadding(28.dp(), 28.dp(), 28.dp(), 28.dp())
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )

            addView(TextView(this@MainActivity).apply {
                text = mTr("SIN CONEXIÓN")
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#38BDF8"))
                gravity = Gravity.CENTER
            })
            txtOfflineTitulo = TextView(this@MainActivity).apply {
                text = mTr("Sin conexión con el servidor")
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(0, 12.dp(), 0, 6.dp())
            }
            txtOfflineDesc = TextView(this@MainActivity).apply {
                text = mTr("Revisa tu Wi-Fi o cable de red. Tu agente en segundo plano seguirá reconectando automáticamente.")
                textSize = 13f
                setTextColor(Color.parseColor("#9499B0"))
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, 18.dp())
            }
            btnOfflineReintentar = Button(this@MainActivity).apply {
                text = mTr("Reintentar")
                isAllCaps = false
                textSize = 14.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                background = fondo("#3366FF", 10)
                setPadding(26.dp(), 10.dp(), 26.dp(), 10.dp())
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 10.dp() }
                setOnClickListener {
                    webErrorMainFrame = false
                    panelOfflineView.visibility = View.GONE
                    webView.reload()
                }
            }
            btnOfflineAgente = Button(this@MainActivity).apply {
                text = mTr("Abrir Agente Local y Diagnóstico")
                isAllCaps = false
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#60A5FA"))
                background = fondo("#161926", 10, "#25283A")
                setPadding(20.dp(), 10.dp(), 20.dp(), 10.dp())
                setOnClickListener { cambiarVistaAgente(true) }
            }
            addView(txtOfflineTitulo)
            addView(txtOfflineDesc)
            addView(btnOfflineReintentar)
            addView(btnOfflineAgente)
        }

        webHeaderBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#12141F"))
            setPadding(12.dp(), 8.dp(), 12.dp(), 8.dp())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )

            btnCerrarWebOverlay = Button(this@MainActivity).apply {
                text = mTr("← Volver a la app")
                isAllCaps = false
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#60A5FA"))
                background = fondo("#0A0C12", 8, "#25283A")
                setPadding(12.dp(), 6.dp(), 12.dp(), 6.dp())
                minimumHeight = 34.dp()
                minHeight = 34.dp()
                setOnClickListener { cerrarWebOverlay() }
            }
            txtWebOverlayTitle = TextView(this@MainActivity).apply {
                text = mTr("Herramientas Web")
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
                setPadding(10.dp(), 0, 8.dp(), 0)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            }
            btnReloadWebOverlay = Button(this@MainActivity).apply {
                text = "↻"
                isAllCaps = false
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#60A5FA"))
                background = fondo("#0A0C12", 8, "#25283A")
                setPadding(10.dp(), 4.dp(), 10.dp(), 4.dp())
                minimumHeight = 34.dp()
                minHeight = 34.dp()
                minimumWidth = 38.dp()
                minWidth = 38.dp()
                setOnClickListener { webView.reload() }
            }
            addView(btnCerrarWebOverlay)
            addView(txtWebOverlayTitle)
            addView(btnReloadWebOverlay)
        }

        val webInnerFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(webView)
            addView(panelOfflineView)
            addView(webProgressBar)
        }

        val webWrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            addView(webHeaderBar)
            addView(webInnerFrame)
        }
        panelLayout.addView(webWrap)
        panelLayout.visibility = View.GONE
        scrollAgente.visibility = View.GONE

        composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setContent {
                CompositionLocalProvider(LocalAppLang provides nativeLangState.value) {
                    MinerGrisAppRoot(
                        context = this@MainActivity,
                        username = nativeUserState.value,
                        apiKey = nativeApiKeyState.value,
                        isLightTheme = nativeLightThemeState.value,
                        themeMode = nativeThemeModeState.value,
                        langMode = nativeLangModeState.value,
                        agentSnapshot = nativeAgentSnapshotState.value,
                        selectedTab = nativeTabState.value,
                        selectedMiner = nativeSelectedMinerState.value,
                        webOverlayActive = nativeWebOverlayState.value,
                        openAgenteTick = nativeOpenAgenteTickState.value,
                        onSelectTab = { nativeTabState.value = it },
                        onSelectMiner = { nativeSelectedMinerState.value = it },
                        onToggleTheme = { alternarTemaDesdeNativo() },
                        onSetThemeMode = { modo -> setTemaDesdeNativo(modo) },
                        onSetLangMode = { langCode -> setIdiomaDesdeNativo(langCode) },
                        onLoginSuccess = { resObj -> manejarLoginNativoExitoso(resObj) },
                        onOpenAgenteLocal = { nativeOpenAgenteTickState.value++ },
                        onToggleAgenteService = { activar -> alternarServicioAgenteNativo(activar) },
                        onToggleGps = { activar -> alternarGpsDesdeNativo(activar) },
                        onRequestBatteryShield = { pedirIgnorarBateria() },
                        onOpenNotificationSettings = { OemPowerHelper.abrirAjustesNotificacionesApp(this@MainActivity) },
                        onOpenOemSettings = { OemPowerHelper.abrirAjustesFabricante(this@MainActivity) },
                        onToggleOemAck = {
                            val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                            val ya = prefs.getBoolean(OemPowerHelper.KEY_OEM_ACK, false)
                            prefs.edit().putBoolean(OemPowerHelper.KEY_OEM_ACK, !ya).apply()
                            refrescarEstadoCompose()
                        },
                        onRunDiagnostics = { ejecutarDiagnosticoRapido() },
                        onOpenAgentLog = { mostrarHistorialLogDialog() },
                        onOpenWifiSettings = {
                            try {
                                startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                            } catch (_: Exception) {}
                        },
                        onOpenWebPage = { ruta -> abrirWebOverlay(ruta) },
                        onCredentialsUpdated = { newU, newKey ->
                            val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                            val ed = prefs.edit()
                            if (!newU.isNullOrBlank()) ed.putString("username", newU)
                            if (!newKey.isNullOrBlank()) ed.putString("api_key", newKey)
                            ed.apply()
                            if (!newKey.isNullOrBlank() && AgentKeepAlive.debeEstarActivo(this@MainActivity)) {
                                try {
                                    val refreshIntent = Intent(this@MainActivity, AgentService::class.java).apply {
                                        action = AgentService.ACTION_REFRESH_CONFIG
                                    }
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        ContextCompat.startForegroundService(this@MainActivity, refreshIntent)
                                    } else {
                                        startService(refreshIntent)
                                    }
                                } catch (_: Exception) {}
                            }
                            refrescarEstadoCompose()
                        },
                        onCheckUpdate = {
                            UpdateManager.verificarDesdeCompose(this@MainActivity, scope) { msg ->
                                runOnUiThread { Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show() }
                            }
                        },
                        onLogout = { limpiarSesionYDetenerAgente() },
                        onShowToast = { msg ->
                            runOnUiThread { Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show() }
                        }
                    )
                }
            }
        }

        val splash = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor(if (esTemaClaro) "#F1F5F9" else "#0A0C12"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            isClickable = true
            isFocusable = true

            val centerCol = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(24.dp(), 0, 24.dp(), 0)
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER
                )
            }
            centerCol.addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.logo_minergris)
                layoutParams = LinearLayout.LayoutParams(92.dp(), 92.dp()).apply {
                    bottomMargin = 14.dp()
                }
            })
            centerCol.addView(TextView(this@MainActivity).apply {
                text = "MinerGris"
                textSize = 23f
                letterSpacing = 0.04f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (esTemaClaro) "#0F172A" else "#FFFFFF"))
                gravity = Gravity.CENTER
                maxLines = 1
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
            centerCol.addView(TextView(this@MainActivity).apply {
                text = mTr("Monitor de ASICs y Granjas")
                textSize = 12.5f
                setTextColor(Color.parseColor(if (esTemaClaro) "#64748B" else "#94A3B8"))
                gravity = Gravity.CENTER
                setPadding(0, 4.dp(), 0, 20.dp())
                maxLines = 2
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            })
            centerCol.addView(ProgressBar(this@MainActivity).apply {
                isIndeterminate = true
                layoutParams = LinearLayout.LayoutParams(26.dp(), 26.dp())
            })
            addView(centerCol)

            addView(TextView(this@MainActivity).apply {
                text = "GRIS SYSTEMS"
                textSize = 11f
                letterSpacing = 0.14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor(if (esTemaClaro) "#64748B" else "#475569"))
                gravity = Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                ).apply { bottomMargin = 28.dp() }
            })
        }
        splashOverlay = splash

        WindowCompat.setDecorFitsSystemWindows(window, false)

        val contentFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#06080F"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            addView(composeView)
            addView(panelLayout)
            addView(scrollAgente)
            addView(splash)
        }
        mainLayout = contentFrame

        setContentView(mainLayout)
        ViewCompat.setOnApplyWindowInsetsListener(mainLayout) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomPad = maxOf(bars.bottom, ime.bottom)
            panelLayout.setPadding(bars.left, bars.top, bars.right, bottomPad)
            scrollAgente.setPadding(bars.left, bars.top, bars.right, bottomPad)
            splashOverlay?.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        refrescarEstadoCompose()
        if (nativeApiKeyState.value.isEmpty()) {
            sincronizarSesionDesdeWeb()
        }
        ocultarSplashInicial()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (mostrandoAgente) {
                    cambiarVistaAgente(false)
                } else if (mostrandoWebOverlay) {
                    if (webView.canGoBack()) webView.goBack() else cerrarWebOverlay()
                } else if (nativeSelectedMinerState.value != null) {
                    nativeSelectedMinerState.value = null
                } else if (nativeTabState.value != AppTab.RESUMEN) {
                    nativeTabState.value = AppTab.RESUMEN
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })

        // ==================== EVENTOS ====================
        switchModo247.setOnCheckedChangeListener { _, isChecked ->
            if (actualizandoSwitchInterno) return@setOnCheckedChangeListener
            val yaPermitido = estaBateriaSinRestricciones()
            if (isChecked && !yaPermitido) {
                actualizandoSwitchInterno = true
                switchModo247.isChecked = false
                actualizandoSwitchInterno = false
                pedirIgnorarBateria()
            } else if (!isChecked && yaPermitido) {
                actualizandoSwitchInterno = true
                switchModo247.isChecked = true
                actualizandoSwitchInterno = false
                abrirAjustesBateriaSistema()
            }
        }

        cardModo247.setOnClickListener {
            if (!estaBateriaSinRestricciones()) {
                pedirIgnorarBateria()
            }
        }

        btnActivarNotif247.setOnClickListener {
            OemPowerHelper.abrirAjustesNotificacionesApp(this)
        }

        btnAbrirOem.setOnClickListener {
            OemPowerHelper.abrirAjustesFabricante(this)
        }

        btnConfirmarOem.setOnClickListener {
            val ya = prefs.getBoolean(OemPowerHelper.KEY_OEM_ACK, false)
            prefs.edit().putBoolean(OemPowerHelper.KEY_OEM_ACK, !ya).apply()
            actualizarTodoUI()
        }

        switchClima.setOnCheckedChangeListener { _, isChecked ->
            if (actualizandoSwitchInterno) return@setOnCheckedChangeListener
            if (isChecked) {
                val tienePerm = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (tienePerm) {
                    prefs.edit().putBoolean("gps_enabled", true).apply()
                    actualizarTodoUI()
                } else {
                    solicitarGpsConDivulgacionProminente {
                        actualizandoSwitchInterno = true
                        switchClima.isChecked = false
                        actualizandoSwitchInterno = false
                        actualizarTodoUI()
                    }
                }
            } else {
                prefs.edit().putBoolean("gps_enabled", false).apply()
                actualizarTodoUI()
            }
        }

        btnConectarLogin.setOnClickListener {
            val u = inpUser.text.toString().trim()
            val p = inpPass.text.toString()
            if (u.isEmpty() || p.isEmpty()) {
                txtErrorLogin.text = mTr("Escribe tu usuario y contraseña")
                txtErrorLogin.visibility = View.VISIBLE
                return@setOnClickListener
            }
            txtErrorLogin.visibility = View.GONE
            btnConectarLogin.isEnabled = false
            btnConectarLogin.text = mTr("Conectando...")
            scope.launch {
                val res = withContext(Dispatchers.IO) { hacerLogin(u, p) }
                btnConectarLogin.isEnabled = true
                btnConectarLogin.text = mTr("Conectar e Iniciar Agente")
                if (res != null && res.optBoolean("ok", false)) {
                    val subWifi = detectarSubredWifi() ?: res.optString("subnet", "192.168.0")
                    val ed = prefs.edit()
                        .putString("username", res.optString("username"))
                        .putString("api_key", res.optString("api_key"))
                        .putString("subnet", subWifi)
                        .putBoolean("service_running", true)
                    val mUser = res.optString("miner_user", "").trim()
                    val mPass = res.optString("miner_pass", "").trim()
                    if (mUser.isNotEmpty() && mPass.isNotEmpty()) {
                        ed.putString("miner_user", mUser).putString("miner_pass", mPass)
                    }
                    ed.apply()
                    mostrandoFormularioLogin = false
                    AgentKeepAlive.marcarUsuarioQuiereActivo(this@MainActivity, true)
                    iniciarServicio()
                    actualizarTodoUI()
                } else {
                    txtErrorLogin.text = res?.optString("msg") ?: "No se pudo conectar con elminerogris.com"
                    txtErrorLogin.visibility = View.VISIBLE
                }
            }
        }

        btnIniciarRapido.setOnClickListener {
            val subWifi = detectarSubredWifi()
            val ed = prefs.edit().putBoolean("service_running", true)
            if (subWifi != null) ed.putString("subnet", subWifi)
            ed.apply()
            AgentKeepAlive.marcarUsuarioQuiereActivo(this, true)
            iniciarServicio()
            actualizarTodoUI()
        }

        btnDetener.setOnClickListener {
            AgentKeepAlive.marcarUsuarioQuiereActivo(this, false)
            AgentKeepAlive.desactivarGuardia247(this)
            stopService(Intent(this, AgentService::class.java))
            prefs.edit()
                .putBoolean("service_running", false)
                .putBoolean("tunnel_connected", false)
                .apply()
            actualizarTodoUI()
        }

        btnCambiarCuenta.setOnClickListener {
            mostrandoFormularioLogin = true
            actualizarTodoUI()
        }

        boxSubredCard.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            } catch (_: Exception) {}
        }

        btnDiagnostico.setOnClickListener {
            ejecutarDiagnosticoRapido()
        }

        btnActualizar.setOnClickListener {
            UpdateManager.manejarClickActualizar(this, btnActualizar, scope)
        }

        solicitarPermisoNotificaciones()
        asegurarActivoAlAbrir()
        actualizarTodoUI()
        UpdateManager.verificarSilenciosoAlIniciar(this, btnActualizar, scope)
    }

    /** Activa automáticamente el agente cada vez que el usuario abre la app con una cuenta vinculada. */
    private fun asegurarActivoAlAbrir() {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        val tieneKey = !prefs.getString("api_key", "").isNullOrEmpty()
        if (!tieneKey) return
        prefs.edit().putBoolean("service_running", true).apply()
        AgentKeepAlive.marcarUsuarioQuiereActivo(this, true)
        AgentKeepAlive.activarGuardia247(this)
        if (!AgentKeepAlive.esServicioSaludable(this)) {
            iniciarServicio()
        }
    }

    private fun asegurarGuardiaSiCorresponde() {
        if (AgentKeepAlive.debeEstarActivo(this)) {
            AgentKeepAlive.activarGuardia247(this)
            if (!AgentKeepAlive.esServicioSaludable(this)) {
                iniciarServicio()
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 102) {
            val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
            val concedido = grantResults.any { it == PackageManager.PERMISSION_GRANTED }
            prefs.edit().putBoolean("gps_enabled", concedido).apply()
            actualizandoSwitchInterno = true
            switchClima.isChecked = concedido
            actualizandoSwitchInterno = false
            actualizarTodoUI()
            refrescarEstadoCompose()
        } else if (requestCode == 101) {
            refrescarEstadoCompose()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) webView.onResume()
        asegurarGuardiaSiCorresponde()
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        esTemaClaro = resolverTemaClaro(prefs.getString("emg_theme", "auto") ?: "auto")
        aplicarTemaNativo()
        refrescarEstadoCompose()
        if (mostrandoAgente) {
            actualizarTodoUI()
        }
        iniciarRefrescoEnVivo()
    }

    override fun onPause() {
        super.onPause()
        liveRefreshJob?.cancel()
        if (::webView.isInitialized) webView.onPause()
    }

    private fun iniciarRefrescoEnVivo() {
        liveRefreshJob?.cancel()
        liveRefreshJob = scope.launch {
            while (isActive) {
                if (mostrandoAgente) {
                    val lan = withContext(Dispatchers.IO) { NetworkHelper.obtenerInfoLan(applicationContext) }
                    cachedLanInfo = lan
                    actualizarTodoUI()
                } else {
                    refrescarEstadoCompose()
                }
                delay(3000L)
            }
        }
    }

    private fun ejecutarDiagnosticoRapido() {
        btnDiagnostico.isEnabled = false
        btnDiagnostico.text = mTr("Probando red y ASICs...")
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        val sub = detectarSubredWifi() ?: (prefs.getString("subnet", "192.168.0") ?: "192.168.0")
        val tunelOk = prefs.getBoolean("tunnel_connected", false)
        val running = prefs.getBoolean("service_running", false)

        scope.launch {
            val lanInfo = withContext(Dispatchers.IO) { NetworkHelper.obtenerInfoLan(this@MainActivity) }
            val reporte = withContext(Dispatchers.IO) {
                val sb = StringBuilder()
                val netTransTxt = MgI18n.trNetStatusText(lanInfo.transporte)
                sb.append(
                    if (lanInfo.conectada) mTrf("• Red Local: Conectado · %1\$s (%2\$s / %3\$s.x)\n", netTransTxt, lanInfo.ipLocal, sub)
                    else mTrf("• Red Local: Alerta · Sin Wi-Fi/Ethernet (%1\$s.x)\n", sub)
                )

                var conn: HttpURLConnection? = null
                val nubeOk = try {
                    conn = (URL(urlHealthCheck).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        connectTimeout = 5000
                        readTimeout = 5000
                    }
                    conn.responseCode == 200
                } catch (_: Exception) {
                    false
                } finally {
                    try { conn?.disconnect() } catch (_: Exception) {}
                }

                sb.append(if (nubeOk) mTr("• Servidor Web: Conectado · elminerogris.com responde\n") else mTr("• Servidor Web: Error · Sin conexión a la nube\n"))
                sb.append(if (running) mTr("• Agente 24/7: Activo\n") else mTr("• Agente 24/7: Detenido\n"))
                sb.append(if (tunelOk) mTr("• Túnel Remoto: Activo · Conectado\n") else mTr("• Túnel Remoto: Reconectando...\n"))

                val esAntiguo = NetworkHelper.esHardwareAntiguo(this@MainActivity)
                val diagSem = Semaphore(if (esAntiguo) 10 else 16)
                val subsDiag = lanInfo.subredesEscaneo.ifEmpty { listOf(sub) }
                val ipsDiag = subsDiag.flatMap { sBlk -> (2..254).map { "$sBlk.$it" } }
                val activosDiag = mutableListOf<String>()
                for (lote in ipsDiag.chunked(48)) {
                    val encLote = coroutineScope {
                        lote.map { ip ->
                            async(Dispatchers.IO) {
                                diagSem.withPermit {
                                    var detectado = false
                                    try {
                                        Socket().use { s -> s.connect(InetSocketAddress(ip, 4028), 650) }
                                        detectado = true
                                    } catch (_: Exception) {}
                                    if (!detectado) {
                                        var abierto80 = false
                                        try {
                                            Socket().use { s -> s.connect(InetSocketAddress(ip, 80), 450) }
                                            abierto80 = true
                                        } catch (_: Exception) {}
                                        if (abierto80) {
                                            var cSt: HttpURLConnection? = null
                                            try {
                                                cSt = (URL("http://$ip/cgi-bin/stats.cgi").openConnection() as HttpURLConnection).apply {
                                                    requestMethod = "GET"; connectTimeout = 900; readTimeout = 1200
                                                }
                                                val wwwL = (cSt.getHeaderField("WWW-Authenticate") ?: "").lowercase()
                                                if (listOf("antminer", "bitmain", "whatsminer", "vnish", "braiins", "cgminer", "bmminer").any { wwwL.contains(it) }) {
                                                    detectado = true
                                                } else if (cSt.responseCode == 200) {
                                                    val bodyL = cSt.inputStream.bufferedReader().readText().take(512).lowercase()
                                                    if (listOf("stats", "minertype", "antminer", "cgminer", "bmminer").any { bodyL.contains(it) }) detectado = true
                                                }
                                            } catch (_: Exception) {
                                            } finally {
                                                try { cSt?.disconnect() } catch (_: Exception) {}
                                            }
                                        }
                                    }
                                    if (detectado) ip else null
                                }
                            }
                        }.awaitAll().filterNotNull()
                    }
                    activosDiag.addAll(encLote)
                    delay(20L)
                }

                sb.append(mTrf("• ASICs detectados (4028/Web): %1\$d", activosDiag.size))
                if (activosDiag.isNotEmpty()) {
                    sb.append("\n  IPs: ${activosDiag.take(10).joinToString(", ")}${if (activosDiag.size > 10) "..." else ""}")
                }
                sb.toString()
            }

            btnDiagnostico.isEnabled = true
            btnDiagnostico.text = mTr("Probar conexión con mis mineros")

            AlertDialog.Builder(this@MainActivity)
                .setTitle(mTr("Diagnóstico del Puente Local"))
                .setMessage(reporte)
                .setNeutralButton(mTr("Ver Registro")) { _, _ -> mostrarHistorialLogDialog() }
                .setPositiveButton(mTr("Aceptar"), null)
                .show()
        }
    }

    private fun estaBateriaSinRestricciones(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isIgnoringBatteryOptimizations(packageName) == true
    }

    private fun aplicarTemaNativo(forzar: Boolean = false) {
        if (!forzar && ultimoTemaAplicado == esTemaClaro) return
        ultimoTemaAplicado = esTemaClaro
        val dp = resources.displayMetrics.density
        fun fondo(bg: String, radioDp: Int = 12, borde: String? = null, grosor: Float = 1f): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(bg))
                cornerRadius = radioDp * dp
                if (borde != null) setStroke((grosor * dp).toInt().coerceAtLeast(1), Color.parseColor(borde))
            }
        }

        val bgBody = if (esTemaClaro) "#F1F5F9" else "#06080F"
        val bgTop = if (esTemaClaro) "#FFFFFF" else "#0E131E"
        val bgCard = if (esTemaClaro) "#FFFFFF" else "#161926"
        val bgWell = if (esTemaClaro) "#F8FAFC" else "#0A0C12"
        val border = if (esTemaClaro) "#CBD5E1" else "#25283A"
        val txtMain = if (esTemaClaro) "#0F172A" else "#FFFFFF"
        val txtSec = if (esTemaClaro) "#334155" else "#CBD5E1"
        val txtMuted = if (esTemaClaro) "#64748B" else "#9499B0"
        val blueAccent = if (esTemaClaro) "#2563EB" else "#60A5FA"
        val cyanAccent = if (esTemaClaro) "#0284C7" else "#38BDF8"
        val greenAccent = if (esTemaClaro) "#059669" else "#34D399"

        try {
            @Suppress("DEPRECATION")
            window.statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                window.isNavigationBarContrastEnforced = false
                window.isStatusBarContrastEnforced = false
            }
            WindowInsetsControllerCompat(window, window.decorView).apply {
                isAppearanceLightStatusBars = esTemaClaro
                isAppearanceLightNavigationBars = esTemaClaro
            }
        } catch (_: Exception) {}

        mainLayout.setBackgroundColor(Color.parseColor(bgBody))
        scrollAgente.setBackgroundColor(Color.parseColor(bgBody))
        panelLayout.setBackgroundColor(Color.parseColor(bgBody))
        webView.setBackgroundColor(Color.parseColor(bgBody))
        panelOfflineView.setBackgroundColor(Color.parseColor(bgBody))

        txtOfflineTitulo.setTextColor(Color.parseColor(txtMain))
        txtOfflineDesc.setTextColor(Color.parseColor(txtMuted))
        btnOfflineReintentar.background = fondo(if (esTemaClaro) "#2563EB" else "#3366FF", 10)
        btnOfflineAgente.background = fondo(bgCard, 10, border)
        btnOfflineAgente.setTextColor(Color.parseColor(blueAccent))

        topNavAgente.background = fondo(bgTop, 12, border)
        btnVolverPanel.background = fondo(bgWell, 8, border)
        btnVolverPanel.setTextColor(Color.parseColor(blueAccent))
        txtTopTitulo.setTextColor(Color.parseColor(txtMain))
        txtTopSub.setTextColor(Color.parseColor(txtMuted))

        cardAccionRapida.background = fondo(bgCard, 12, border)
        txtCuentaGuardada.setTextColor(Color.parseColor(txtSec))
        btnIniciarRapido.background = fondo(if (esTemaClaro) "#2563EB" else "#3366FF", 10)
        btnDetener.background = fondo(if (esTemaClaro) "#FEE2E2" else "#2C1219", 10, if (esTemaClaro) "#DC2626" else "#FF5252")
        btnDetener.setTextColor(Color.parseColor(if (esTemaClaro) "#B91C1C" else "#FECACA"))
        btnCambiarCuenta.setTextColor(Color.parseColor(blueAccent))

        metricBoxes.forEach { (box, lbl, valTv) ->
            box.background = fondo(bgCard, 12, border)
            lbl.setTextColor(Color.parseColor(txtMuted))
            if (valTv !== valAsics) valTv.setTextColor(Color.parseColor(txtMain))
        }

        cardLoginForm.background = fondo(bgCard, 12, border)
        txtLoginTitulo.setTextColor(Color.parseColor(txtMain))
        txtLoginSub.setTextColor(Color.parseColor(txtMuted))
        inpUser.background = fondo(bgWell, 8, border)
        inpUser.setTextColor(Color.parseColor(txtMain))
        inpUser.setHintTextColor(Color.parseColor(txtMuted))
        inpPass.background = fondo(bgWell, 8, border)
        inpPass.setTextColor(Color.parseColor(txtMain))
        inpPass.setHintTextColor(Color.parseColor(txtMuted))
        btnConectarLogin.background = fondo(if (esTemaClaro) "#2563EB" else "#3366FF", 10)

        txtTitulo247.setTextColor(Color.parseColor(txtMain))
        txtToggle247Hint.setTextColor(Color.parseColor(txtMuted))
        txtDesc247.setTextColor(Color.parseColor(txtMuted))
        boxOem247.background = fondo(bgWell, 10, border)
        txtOemTitulo.setTextColor(Color.parseColor(txtMain))
        txtOemPasos.setTextColor(Color.parseColor(txtMuted))
        btnAbrirOem.background = fondo(if (esTemaClaro) "#EFF6FF" else "#121A2E", 8, if (esTemaClaro) "#2563EB" else "#3366FF")
        btnAbrirOem.setTextColor(Color.parseColor(blueAccent))
        btnConfirmarOem.background = fondo(bgCard, 8, border)
        btnConfirmarOem.setTextColor(Color.parseColor(txtSec))

        cardClima.background = fondo(bgCard, 12, border)
        txtTituloClima.setTextColor(Color.parseColor(txtMain))
        txtDescClima.setTextColor(Color.parseColor(txtMuted))

        txtHerramientasLabel.setTextColor(Color.parseColor(txtMuted))
        btnDiagnostico.background = fondo(if (esTemaClaro) "#E0F2FE" else "#102235", 10, "#0284C7")
        btnDiagnostico.setTextColor(Color.parseColor(cyanAccent))
        btnActualizar.background = fondo(if (esTemaClaro) "#ECFDF5" else "#0D231C", 10, "#059669")
        btnActualizar.setTextColor(Color.parseColor(greenAccent))
        btnVerLog.background = fondo(bgCard, 10, border)
        btnVerLog.setTextColor(Color.parseColor(txtSec))
        txtFooterMarca.setTextColor(Color.parseColor(txtMuted))
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        MgI18n.syncFromPrefs(this)
        nativeLangModeState.value = MgI18n.activeMode
        nativeLangState.value = MgI18n.activeLang
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        val modo = prefs.getString("emg_theme", "auto") ?: "auto"
        if (modo == "auto") {
            esTemaClaro = (newConfig.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES
            aplicarTemaNativo(forzar = true)
        }
        refrescarEstadoCompose()
    }

    private fun actualizarTodoUI() {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        esTemaClaro = resolverTemaClaro(prefs.getString("emg_theme", "auto") ?: "auto")
        aplicarTemaNativo()

        val user = prefs.getString("username", "") ?: ""
        val apiKey = prefs.getString("api_key", "") ?: ""
        val agentId = obtenerOCrearAgentId(prefs)
        val subnetGuardada = prefs.getString("subnet", "192.168.0") ?: "192.168.0"
        val lanInfo = cachedLanInfo ?: NetworkHelper.LanInfo(false, "Verificando...", "", null, "", emptyList()).also {
            if (!refrescoLanEnCurso) {
                refrescoLanEnCurso = true
                scope.launch {
                    val fresh = withContext(Dispatchers.IO) { NetworkHelper.obtenerInfoLan(applicationContext) }
                    cachedLanInfo = fresh
                    refrescoLanEnCurso = false
                    if (mostrandoAgente) actualizarTodoUI()
                }
            }
        }
        val subnetWifi = lanInfo.subred24
        val running = prefs.getBoolean("service_running", false)
        val tunelOk = prefs.getBoolean("tunnel_connected", false)
        val count = prefs.getInt("miners_count", 0)
        val lastSync = prefs.getString("last_sync", "Esperando...") ?: "Esperando..."
        val gpsActivo = prefs.getBoolean("gps_enabled", false)
        val batOk = estaBateriaSinRestricciones()

        val dp = resources.displayMetrics.density
        fun fondoBanner(bg: String, border: String): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(bg))
                cornerRadius = 12 * dp
                setStroke((1.5f * dp).toInt(), Color.parseColor(border))
            }
        }
        fun fondoPill(bg: String, border: String): GradientDrawable {
            return GradientDrawable().apply {
                setColor(Color.parseColor(bg))
                cornerRadius = 99 * dp
                setStroke((1f * dp).toInt().coerceAtLeast(1), Color.parseColor(border))
            }
        }

        val greenColor = if (esTemaClaro) "#059669" else "#34D399"
        val amberColor = if (esTemaClaro) "#B45309" else "#FBBF24"
        val blueColor = if (esTemaClaro) "#2563EB" else "#60A5FA"
        val redColor = if (esTemaClaro) "#DC2626" else "#F87171"
        val mutedColor = if (esTemaClaro) "#64748B" else "#9499B0"
        val secColor = if (esTemaClaro) "#334155" else "#CBD5E1"
        val mainColor = if (esTemaClaro) "#0F172A" else "#FFFFFF"

        when {
            running && apiKey.isNotEmpty() -> {
                cardBanner.background = fondoBanner(if (esTemaClaro) "#ECFDF5" else "#092418", "#10B981")
                txtBadgeEstado.text = mTr("●  AGENTE ACTIVO 24/7")
                txtBadgeEstado.setTextColor(Color.parseColor(greenColor))
                txtDescEstado.text = mTrf("Este teléfono (%1\$s) está enviando los datos de tus mineros a la nube. Puedes minimizar la app o apagar la pantalla.", user)
                txtTopPill.text = mTr("● ACTIVO")
                txtTopPill.setTextColor(Color.parseColor(greenColor))
                txtTopPill.background = fondoPill(if (esTemaClaro) "#D1FAE5" else "#092418", "#10B981")
            }
            apiKey.isNotEmpty() -> {
                cardBanner.background = fondoBanner(if (esTemaClaro) "#FFFBEB" else "#241B0A", "#F59E0B")
                txtBadgeEstado.text = mTr("●  AGENTE EN PAUSA")
                txtBadgeEstado.setTextColor(Color.parseColor(amberColor))
                txtDescEstado.text = mTrf("Cuenta lista (%1\$s). Activa el monitoreo si este teléfono está conectado a la red de tus mineros.", user)
                txtTopPill.text = mTr("⏸ PAUSADO")
                txtTopPill.setTextColor(Color.parseColor(amberColor))
                txtTopPill.background = fondoPill(if (esTemaClaro) "#FEF3C7" else "#241B0A", "#F59E0B")
            }
            else -> {
                cardBanner.background = fondoBanner(if (esTemaClaro) "#EFF6FF" else "#151B2E", "#3B82F6")
                txtBadgeEstado.text = mTr("●  PASO 1: VINCULA TU CUENTA")
                txtBadgeEstado.setTextColor(Color.parseColor(blueColor))
                txtDescEstado.text = mTr("Inicia sesión abajo (o primero en el Panel Web) para convertir este teléfono en puente local de tus mineros.")
                txtTopPill.text = mTr("SIN VINCULAR")
                txtTopPill.setTextColor(Color.parseColor(blueColor))
                txtTopPill.background = fondoPill(if (esTemaClaro) "#DBEAFE" else "#151B2E", "#3B82F6")
            }
        }
        txtDescEstado.setTextColor(Color.parseColor(secColor))

        when {
            !running || apiKey.isEmpty() -> {
                txtEstadoTunel.text = mTr("○ Acceso remoto: En pausa")
                txtEstadoTunel.setTextColor(Color.parseColor(mutedColor))
            }
            tunelOk -> {
                txtEstadoTunel.text = mTr("● Acceso remoto: Conectado (tiempo real)")
                txtEstadoTunel.setTextColor(Color.parseColor(if (esTemaClaro) "#0284C7" else "#38BDF8"))
            }
            else -> {
                txtEstadoTunel.text = mTr("○ Acceso remoto: Conectando...")
                txtEstadoTunel.setTextColor(Color.parseColor(amberColor))
            }
        }

        valAsics.text = "$count"
        valAsics.setTextColor(Color.parseColor(if (count > 0 && running) greenColor else mainColor))
        valSync.text = if (running) lastSync else mTr("Pausado")
        valSede.text = agentId
        valSubred.text = "${subnetWifi ?: subnetGuardada}.x"

        val tieneSesion = apiKey.isNotEmpty() && !mostrandoFormularioLogin
        if (tieneSesion) {
            cardLoginForm.visibility = View.GONE
            cardAccionRapida.visibility = View.VISIBLE
            txtCuentaGuardada.text = mTrf("Cuenta vinculada: @%1\$s", user)
            if (running) {
                btnIniciarRapido.visibility = View.GONE
                btnDetener.visibility = View.VISIBLE
                btnCambiarCuenta.visibility = View.GONE
            } else {
                btnIniciarRapido.visibility = View.VISIBLE
                btnDetener.visibility = View.GONE
                btnCambiarCuenta.visibility = View.VISIBLE
            }
        } else {
            cardLoginForm.visibility = View.VISIBLE
            cardAccionRapida.visibility = View.GONE
        }

        if (lanInfo.conectada && subnetWifi != null) {
            txtCheckWifi.text = mTrf("● %1\$s Conectado (tocar para red)", MgI18n.trNetStatusText(lanInfo.transporte))
            txtCheckWifi.setTextColor(Color.parseColor(greenColor))
        } else {
            txtCheckWifi.text = mTr("Sin LAN — Toca para Wi-Fi")
            txtCheckWifi.setTextColor(Color.parseColor(amberColor))
        }

        actualizandoSwitchInterno = true
        switchModo247.isChecked = batOk
        switchClima.isChecked = gpsActivo
        actualizandoSwitchInterno = false

        val notifOk = NotificationManagerCompat.from(this).areNotificationsEnabled()
        val perfilOem = OemPowerHelper.obtenerPerfil(this)
        val oemAck = prefs.getBoolean(OemPowerHelper.KEY_OEM_ACK, false) || !perfilOem.requierePasoExtra
        val todoBlindado = batOk && notifOk && oemAck

        if (batOk) {
            txtEstadoModo247.text = mTr("1) Batería sin restricciones (Android): Activo ✓")
            txtEstadoModo247.setTextColor(Color.parseColor(greenColor))
        } else {
            txtEstadoModo247.text = mTr("1) Batería sin restricciones: Desactivado — Toca el interruptor")
            txtEstadoModo247.setTextColor(Color.parseColor(amberColor))
        }

        if (notifOk) {
            txtEstadoNotif247.text = mTr("2) Notificación permanente: Activa ✓")
            txtEstadoNotif247.setTextColor(Color.parseColor(greenColor))
            btnActivarNotif247.visibility = View.GONE
        } else {
            txtEstadoNotif247.text = mTr("2) Notificación permanente bloqueada — Android cerrará la app")
            txtEstadoNotif247.setTextColor(Color.parseColor(redColor))
            btnActivarNotif247.visibility = View.VISIBLE
        }

        txtOemTitulo.text = if (oemAck) {
            mTrf("3) Reglas %1\$s: Configuradas ✓", perfilOem.marcaDisplay)
        } else {
            mTrf("3) Reglas %1\$s (Importante)", perfilOem.marcaDisplay)
        }
        txtOemTitulo.setTextColor(Color.parseColor(if (oemAck) greenColor else amberColor))
        txtOemPasos.text = perfilOem.resumenPasos
        btnAbrirOem.text = mTrf("Ajustes %1\$s", perfilOem.marcaDisplay.substringBefore(" "))
        btnConfirmarOem.text = if (oemAck) mTr("✓ Configurado") else mTr("✓ Ya lo configuré")

        val mostrarDetalle247 = blindajeExpandidoManual ?: !todoBlindado
        boxBlindajeDetalle.visibility = if (mostrarDetalle247) View.VISIBLE else View.GONE

        if (todoBlindado) {
            cardModo247.background = fondoBanner(if (esTemaClaro) "#FFFFFF" else "#161926", "#10B981")
            txtTitulo247.text = mTr("Blindaje 24/7: Completo ✓")
            txtToggle247Hint.text = if (mostrarDetalle247) mTr("Todo protegido · Ocultar reglas ▴") else mTr("Todo protegido · Ver reglas ▾")
        } else {
            cardModo247.background = fondoBanner(if (esTemaClaro) "#FFFBEB" else "#1C160C", "#F59E0B")
            txtTitulo247.text = mTr("Blindaje 24/7 (Requiere ajustes)")
            txtToggle247Hint.text = if (mostrarDetalle247) mTr("Ocultar pasos ▴") else mTr("Toca para completar ▾")
        }

        if (gpsActivo) {
            txtEstadoClima.text = mTr("● Activo — Usando ubicación precisa para el clima exterior")
            txtEstadoClima.setTextColor(Color.parseColor(greenColor))
        } else {
            txtEstadoClima.text = mTr("○ Desactivado — Usando clima aproximado por ciudad")
            txtEstadoClima.setTextColor(Color.parseColor(mutedColor))
        }
    }

    private fun ocultarSplashInicial() {
        val ov = splashOverlay ?: return
        if (splashOcultado) return
        splashOcultado = true
        ov.animate()
            .alpha(0f)
            .setDuration(240L)
            .withEndAction {
                ov.visibility = View.GONE
            }
            .start()
    }

    private fun resolverTemaClaro(modo: String): Boolean {
        return when (modo) {
            "light" -> true
            "dark" -> false
            else -> {
                val mask = resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK
                mask != android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    private fun refrescarEstadoCompose() {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        MgI18n.syncFromPrefs(this)
        nativeLangModeState.value = MgI18n.activeMode
        nativeLangState.value = MgI18n.activeLang
        val u = prefs.getString("username", "") ?: ""
        val k = prefs.getString("api_key", "") ?: ""
        val modoTema = prefs.getString("emg_theme", "auto") ?: "auto"
        val light = resolverTemaClaro(modoTema)
        val running = prefs.getBoolean("service_running", false)
        val tunel = prefs.getBoolean("tunnel_connected", false)
        val count = prefs.getInt("miners_count", 0)
        val lastSync = prefs.getString("last_sync", null)?.takeIf { it.isNotBlank() } ?: mTr("Esperando...")
        val sub = prefs.getString("subnet", "192.168.0") ?: "192.168.0"
        val agId = obtenerOCrearAgentId(prefs)
        val batOk = estaBateriaSinRestricciones()
        val notifOk = NotificationManagerCompat.from(this).areNotificationsEnabled()
        val perfilOem = OemPowerHelper.obtenerPerfil(this)
        val oemAck = prefs.getBoolean(OemPowerHelper.KEY_OEM_ACK, false) || !perfilOem.requierePasoExtra
        val gpsOk = prefs.getBoolean("gps_enabled", false)

        nativeUserState.value = u
        nativeApiKeyState.value = k
        nativeThemeModeState.value = modoTema
        nativeLightThemeState.value = light
        nativeAgentSnapshotState.value = AgentLocalSnapshot(
            running = running,
            tunnel = tunel,
            minersCount = count,
            blindado = batOk && notifOk && oemAck,
            agentId = agId,
            lastSync = lastSync,
            subnet = sub,
            gpsEnabled = gpsOk,
            batteryOk = batOk,
            notifOk = notifOk,
            oemAck = oemAck,
            oemTitle = if (perfilOem.requierePasoExtra) perfilOem.marcaDisplay else "",
            oemSteps = if (perfilOem.requierePasoExtra) perfilOem.resumenPasos else ""
        )
    }

    private fun alternarGpsDesdeNativo(activar: Boolean) {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        if (activar) {
            val tienePerm = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (tienePerm) {
                prefs.edit().putBoolean("gps_enabled", true).apply()
                refrescarEstadoCompose()
            } else {
                solicitarGpsConDivulgacionProminente()
            }
        } else {
            prefs.edit().putBoolean("gps_enabled", false).apply()
            refrescarEstadoCompose()
        }
    }

    private fun setTemaDesdeNativo(modo: String) {
        val clean = when (modo.lowercase()) {
            "light", "claro" -> "light"
            "dark", "oscuro" -> "dark"
            else -> "auto"
        }
        getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
            .edit().putString("emg_theme", clean).apply()
        esTemaClaro = resolverTemaClaro(clean)
        aplicarTemaNativo(forzar = true)
        refrescarEstadoCompose()
    }

    private fun alternarTemaDesdeNativo() {
        val nuevoModo = if (esTemaClaro) "dark" else "light"
        setTemaDesdeNativo(nuevoModo)
    }

    private fun setIdiomaDesdeNativo(langMode: String) {
        val resolved = MgI18n.setLanguageMode(this, langMode)
        nativeLangModeState.value = MgI18n.activeMode
        nativeLangState.value = resolved
        refrescarEstadoCompose()
        if (mostrandoAgente) actualizarTodoUI()
    }

    private fun manejarLoginNativoExitoso(res: JSONObject) {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        val subWifi = detectarSubredWifi() ?: res.optString("subnet", "192.168.0")
        val ed = prefs.edit()
            .putString("username", res.optString("username"))
            .putString("api_key", res.optString("api_key"))
            .putString("subnet", subWifi)
            .putBoolean("service_running", true)
        val mUser = res.optString("miner_user", "").trim()
        val mPass = res.optString("miner_pass", "").trim()
        if (mUser.isNotEmpty() && mPass.isNotEmpty()) {
            ed.putString("miner_user", mUser).putString("miner_pass", mPass)
        }
        ed.commit()
        mostrandoFormularioLogin = false
        AgentKeepAlive.marcarUsuarioQuiereActivo(this, true)
        iniciarServicio()
        refrescarEstadoCompose()
    }

    private fun alternarServicioAgenteNativo(activar: Boolean) {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        if (activar) {
            val subWifi = detectarSubredWifi()
            val ed = prefs.edit().putBoolean("service_running", true)
            if (subWifi != null) ed.putString("subnet", subWifi)
            ed.apply()
            AgentKeepAlive.marcarUsuarioQuiereActivo(this, true)
            iniciarServicio()
        } else {
            AgentKeepAlive.marcarUsuarioQuiereActivo(this, false)
            AgentKeepAlive.desactivarGuardia247(this)
            stopService(Intent(this, AgentService::class.java))
            prefs.edit()
                .putBoolean("service_running", false)
                .putBoolean("tunnel_connected", false)
                .apply()
        }
        refrescarEstadoCompose()
    }

    private fun solicitarGpsConDivulgacionProminente(onCancelar: (() -> Unit)? = null) {
        AlertDialog.Builder(this)
            .setTitle(mTr("Uso de ubicación de tu granja (Opcional)"))
            .setMessage(
                mTr(
                    "MinerGris accede a la ubicación del dispositivo (GPS preciso y aproximado) únicamente cuando activas esta opción " +
                    "para registrar el clima exterior de tu granja y ubicar tus sedes en el mapa.\n\n" +
                    "Si el Agente Local 24/7 permanece activo en segundo plano, sincronizará la coordenada de la sede de forma periódica. " +
                    "Puedes desactivarlo o fijar la ciudad manualmente en cualquier momento."
                )
            )
            .setPositiveButton(mTr("Continuar")) { _, _ ->
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                    102
                )
            }
            .setNegativeButton(mTr("Ahora no")) { _, _ ->
                onCancelar?.invoke()
                refrescarEstadoCompose()
            }
            .show()
    }

    private fun abrirWebOverlay(ruta: String) {
        if (BuildConfig.ES_GOOGLE_PLAY && (ruta == "/" || ruta.startsWith("/plan") || ruta.startsWith("/pago") || ruta.startsWith("/descargar_apk"))) {
            return
        }
        ocultarSplashInicial()
        mostrandoAgente = false
        mostrandoWebOverlay = true
        nativeWebOverlayState.value = true
        scrollAgente.visibility = View.GONE
        composeView.visibility = View.GONE
        panelLayout.visibility = View.VISIBLE
        if (::webHeaderBar.isInitialized) {
            val bgTop = if (esTemaClaro) "#FFFFFF" else "#12141F"
            val bgWell = if (esTemaClaro) "#F8FAFC" else "#0A0C12"
            val border = if (esTemaClaro) "#CBD5E1" else "#25283A"
            val txtCol = if (esTemaClaro) "#0F172A" else "#FFFFFF"
            val accentCol = if (esTemaClaro) "#2563EB" else "#60A5FA"
            webHeaderBar.setBackgroundColor(Color.parseColor(bgTop))
            txtWebOverlayTitle.setTextColor(Color.parseColor(txtCol))
            btnCerrarWebOverlay.text = mTr("← Volver a la app")
            btnCerrarWebOverlay.setTextColor(Color.parseColor(accentCol))
            txtWebOverlayTitle.text = when {
                ruta.startsWith("/proxy/") && ruta.contains("is_router=1") -> mTr("Router Local")
                ruta.startsWith("/proxy/") -> mTr("Web Local ASIC")
                ruta.startsWith("/alertas") -> mTr("Alertas y Watchdog")
                ruta.startsWith("/plan") -> mTr("Plan Pro")
                ruta.startsWith("/ajustes") -> mTr("Ajustes de Cuenta")
                ruta.startsWith("/granjas") -> mTr("Granjas y Red (Web)")
                ruta.startsWith("/admin") -> mTr("Panel Administrador")
                ruta.startsWith("/register") -> mTr("Crear Cuenta")
                ruta.startsWith("/privacidad") -> mTr("Política de Privacidad")
                ruta.startsWith("/terminos") -> mTr("Términos de Uso")
                else -> mTr("Panel Web")
            }
            val btnBg = GradientDrawable().apply {
                setColor(Color.parseColor(bgWell))
                cornerRadius = 8 * resources.displayMetrics.density
                setStroke((1f * resources.displayMetrics.density).toInt().coerceAtLeast(1), Color.parseColor(border))
            }
            btnCerrarWebOverlay.background = btnBg
            if (::btnReloadWebOverlay.isInitialized) {
                btnReloadWebOverlay.setTextColor(Color.parseColor(accentCol))
                btnReloadWebOverlay.background = GradientDrawable().apply {
                    setColor(Color.parseColor(bgWell))
                    cornerRadius = 8 * resources.displayMetrics.density
                    setStroke((1f * resources.displayMetrics.density).toInt().coerceAtLeast(1), Color.parseColor(border))
                }
            }
        }
        val cleanPath = if (ruta.startsWith("/")) ruta else "/$ruta"
        if (cleanPath.startsWith("/proxy/")) {
            webView.setInitialScale(0)
        }
        val apiKey = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE).getString("api_key", "").orEmpty()
        if (apiKey.isNotEmpty()) {
            webView.loadUrl("https://elminerogris.com$cleanPath", mapOf("X-API-Key" to apiKey))
        } else {
            webView.loadUrl("https://elminerogris.com$cleanPath")
        }
    }

    private fun cerrarWebOverlay() {
        mostrandoWebOverlay = false
        nativeWebOverlayState.value = false
        panelLayout.visibility = View.GONE
        if (!mostrandoAgente) {
            composeView.visibility = View.VISIBLE
        }
        sincronizarSesionDesdeWeb()
        refrescarEstadoCompose()
    }

    private fun cambiarVistaAgente(abrir: Boolean) {
        ocultarSplashInicial()
        mostrandoAgente = abrir
        if (abrir) {
            composeView.visibility = View.GONE
            panelLayout.visibility = View.GONE
            scrollAgente.visibility = View.VISIBLE
            scrollAgente.scrollTo(0, 0)
            actualizarTodoUI()
        } else {
            scrollAgente.visibility = View.GONE
            if (mostrandoWebOverlay) {
                composeView.visibility = View.GONE
                panelLayout.visibility = View.VISIBLE
                webView.evaluateJavascript("window.actualizarEstadoAgenteAndroid && window.actualizarEstadoAgenteAndroid();", null)
            } else {
                panelLayout.visibility = View.GONE
                composeView.visibility = View.VISIBLE
                refrescarEstadoCompose()
            }
        }
    }

    inner class EmgAndroidBridge {
        @JavascriptInterface
        fun abrirAgente() {
            runOnUiThread {
                sincronizarSesionDesdeWeb()
                nativeOpenAgenteTickState.value++
                cerrarWebOverlay()
            }
        }

        @JavascriptInterface
        fun volverAlPanel() {
            runOnUiThread {
                cambiarVistaAgente(false)
            }
        }

        @JavascriptInterface
        fun getEstadoJson(): String {
            val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
            val running = prefs.getBoolean("service_running", false)
            val tunel = prefs.getBoolean("tunnel_connected", false)
            val count = prefs.getInt("miners_count", 0)
            val batOk = estaBateriaSinRestricciones()
            val notifOk = NotificationManagerCompat.from(this@MainActivity).areNotificationsEnabled()
            val perfilOem = OemPowerHelper.obtenerPerfil(this@MainActivity)
            val oemAck = prefs.getBoolean(OemPowerHelper.KEY_OEM_ACK, false) || !perfilOem.requierePasoExtra
            return JSONObject()
                .put("running", running)
                .put("tunnel", tunel)
                .put("miners", count)
                .put("blindado", batOk && notifOk && oemAck)
                .put("agent_id", obtenerOCrearAgentId(prefs))
                .toString()
        }

        @JavascriptInterface
        fun setTema(tema: String) {
            val clean = when (tema.lowercase()) {
                "light" -> "light"
                "auto" -> "auto"
                else -> "dark"
            }
            getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                .edit().putString("emg_theme", clean).apply()
            runOnUiThread {
                esTemaClaro = resolverTemaClaro(clean)
                aplicarTemaNativo()
                refrescarEstadoCompose()
            }
        }

        @JavascriptInterface
        fun notificarCambioWeb(tipo: String) {
            runOnUiThread {
                sincronizarSesionDesdeWeb(forzarCreds = true)
            }
        }

        @JavascriptInterface
        fun cerrarSesionDesdeWeb() {
            runOnUiThread {
                limpiarSesionYDetenerAgente()
            }
        }
    }

    private fun limpiarSesionYDetenerAgente() {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .remove("username")
            .remove("api_key")
            .remove("miner_user")
            .remove("miner_pass")
            .putBoolean("service_running", false)
            .putBoolean("tunnel_connected", false)
            .putInt("miners_count", 0)
            .apply()
        AgentKeepAlive.marcarUsuarioQuiereActivo(this, false)
        AgentKeepAlive.desactivarGuardia247(this)
        try {
            val intentStop = Intent(this, AgentService::class.java).apply {
                action = AgentService.ACTION_LOGOUT_STOP
            }
            startService(intentStop)
        } catch (_: Exception) {
            try { stopService(Intent(this, AgentService::class.java)) } catch (_: Exception) {}
        }
        mostrandoFormularioLogin = false
        nativeSelectedMinerState.value = null
        nativeTabState.value = AppTab.RESUMEN
        AppCacheStore.clearAll(this)
        try {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        } catch (_: Exception) {}
        actualizarTodoUI()
        refrescarEstadoCompose()
        if (::webView.isInitialized) {
            webView.evaluateJavascript("window.actualizarEstadoAgenteAndroid && window.actualizarEstadoAgenteAndroid();", null)
        }
    }

    private fun sincronizarSesionDesdeWeb(forzarCreds: Boolean = false) {
        val cookies = CookieManager.getInstance().getCookie("https://elminerogris.com") ?: ""
        if (!cookies.contains("session=")) return

        scope.launch(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL("https://elminerogris.com/api/agente/mi_sesion").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("Cookie", cookies)
                    setRequestProperty("User-Agent", "MinerGris-AndroidApp/1.0 ElMineroGris-AndroidApp/1.0")
                }
                val code = conn.responseCode
                if (code == 401) {
                    val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                    if (!prefs.getString("api_key", "").isNullOrEmpty()) {
                        withContext(Dispatchers.Main) {
                            limpiarSesionYDetenerAgente()
                        }
                    }
                    return@launch
                }
                if (code == 200) {
                    val jsonStr = conn.inputStream.bufferedReader().readText()
                    val resp = JSONObject(jsonStr)
                    if (resp.optBoolean("ok", false)) {
                        val u = resp.optString("username", "").trim()
                        val k = resp.optString("api_key", "").trim()
                        val sub = resp.optString("subnet", "192.168.0").trim()
                        val mUser = resp.optString("miner_user", "").trim()
                        val mPass = resp.optString("miner_pass", "").trim()

                        if (u.isNotEmpty() && k.isNotEmpty()) {
                            val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                            val uGuardado = prefs.getString("username", "") ?: ""
                            val kGuardada = prefs.getString("api_key", "") ?: ""
                            val subGuardada = prefs.getString("subnet", "") ?: ""
                            val mUserGuardado = prefs.getString("miner_user", "") ?: ""
                            val mPassGuardado = prefs.getString("miner_pass", "") ?: ""

                            val cambioCuenta = (u != uGuardado || k != kGuardada)
                            val cambioConfig = (sub != subGuardada || mUser != mUserGuardado || mPass != mPassGuardado)

                            if (cambioCuenta || cambioConfig) {
                                val ed = prefs.edit()
                                    .putString("username", u)
                                    .putString("api_key", k)
                                    .putString("subnet", sub)
                                    .putString("miner_user", mUser)
                                    .putString("miner_pass", mPass)
                                if (cambioCuenta) {
                                    ed.putBoolean("service_running", true)
                                }
                                ed.apply()

                                withContext(Dispatchers.Main) {
                                    mostrandoFormularioLogin = false
                                    if (cambioCuenta) {
                                        AgentKeepAlive.marcarUsuarioQuiereActivo(this@MainActivity, true)
                                        iniciarServicio()
                                    } else if (AgentKeepAlive.debeEstarActivo(this@MainActivity)) {
                                        try {
                                            val refreshIntent = Intent(this@MainActivity, AgentService::class.java).apply {
                                                action = AgentService.ACTION_REFRESH_CONFIG
                                            }
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                ContextCompat.startForegroundService(this@MainActivity, refreshIntent)
                                            } else {
                                                startService(refreshIntent)
                                            }
                                        } catch (_: Exception) {}
                                    }
                                    actualizarTodoUI()
                                    refrescarEstadoCompose()
                                    webView.evaluateJavascript("window.actualizarEstadoAgenteAndroid && window.actualizarEstadoAgenteAndroid();", null)
                                }
                            } else if (forzarCreds && AgentKeepAlive.debeEstarActivo(this@MainActivity)) {
                                withContext(Dispatchers.Main) {
                                    try {
                                        val refreshIntent = Intent(this@MainActivity, AgentService::class.java).apply {
                                            action = AgentService.ACTION_REFRESH_CONFIG
                                        }
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                            ContextCompat.startForegroundService(this@MainActivity, refreshIntent)
                                        } else {
                                            startService(refreshIntent)
                                        }
                                    } catch (_: Exception) {}
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                try { conn?.disconnect() } catch (_: Exception) {}
            }
        }
    }

    private fun pedirIgnorarBateria() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (BuildConfig.ES_GOOGLE_PLAY) {
                AlertDialog.Builder(this)
                    .setTitle(mTr("Mantener monitoreo 24/7 en tu red local"))
                    .setMessage(
                        mTr(
                            "Para evitar que Android pause la comunicación con tus equipos ASIC al apagar la pantalla, " +
                            "se abrirá la configuración de batería. Busca MinerGris en la lista de aplicaciones y selecciona \"Sin restricciones\"."
                        )
                    )
                    .setPositiveButton(mTr("Abrir ajustes")) { _, _ -> abrirAjustesBateriaSistema() }
                    .setNegativeButton(mTr("Cancelar"), null)
                    .show()
                return
            }
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (_: Exception) {
                abrirAjustesBateriaSistema()
            }
        }
    }

    private fun abrirAjustesBateriaSistema() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: Exception) {}
        }
    }

    private fun obtenerOCrearAgentId(prefs: SharedPreferences): String {
        val existente = prefs.getString("agent_id", "")?.trim() ?: ""
        if (existente.length >= 4) return existente
        val nuevoId = "AND-" + UUID.randomUUID().toString().replace("-", "").take(8).uppercase()
        prefs.edit().putString("agent_id", nuevoId).apply()
        return nuevoId
    }

    private fun solicitarPermisoNotificaciones() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
    }

    private fun detectarSubredWifi(): String? = NetworkHelper.obtenerInfoLan(this).subred24

    private fun mostrarHistorialLogDialog() {
        val logTxt = AgentLog.obtenerReciente(this, 120)
        val tv = TextView(this).apply {
            text = logTxt
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(36, 24, 36, 16)
            setTextIsSelectable(true)
        }
        val sv = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0A0C12"))
            addView(tv)
        }
        AlertDialog.Builder(this)
            .setTitle(mTr("📋 Historial técnico (últimos eventos)"))
            .setView(sv)
            .setNeutralButton(mTr("Limpiar")) { _, _ ->
                AgentLog.limpiar(this)
                Toast.makeText(this, mTr("Historial limpiado"), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(mTr("Copiar")) { _, _ ->
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("MinerGris Log", logTxt))
                Toast.makeText(this, mTr("Registro copiado al portapapeles"), Toast.LENGTH_SHORT).show()
            }
            .setPositiveButton(mTr("Cerrar"), null)
            .show()
    }

    private fun descargarArchivoDesdeWebView(url: String, contentDisposition: String?, mimeType: String?) {
        val nombre = URLUtil.guessFileName(url, contentDisposition, mimeType)
            .ifBlank { "archivo_elminerogris.bin" }
        val cookie = CookieManager.getInstance().getCookie(url) ?: ""
        val ua = webView.settings.userAgentString
        Toast.makeText(this, "Descargando $nombre...", Toast.LENGTH_SHORT).show()

        scope.launch {
            val resultado = withContext(Dispatchers.IO) {
                var conn: HttpURLConnection? = null
                try {
                    conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = true
                        connectTimeout = 15000
                        readTimeout = 30000
                        if (cookie.isNotEmpty()) setRequestProperty("Cookie", cookie)
                        setRequestProperty("User-Agent", ua)
                    }
                    if (conn.responseCode !in 200..299) {
                        return@withContext "Error HTTP ${conn.responseCode}"
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val cv = ContentValues().apply {
                            put(MediaStore.Downloads.DISPLAY_NAME, nombre)
                            put(MediaStore.Downloads.MIME_TYPE, mimeType ?: "application/octet-stream")
                            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                        }
                        val destUri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                            ?: return@withContext "No se pudo crear archivo en Descargas"
                        contentResolver.openOutputStream(destUri)?.use { out ->
                            conn.inputStream.use { inp -> inp.copyTo(out) }
                        }
                        "OK:$nombre"
                    } else {
                        val f = File(cacheDir, nombre)
                        conn.inputStream.use { inp ->
                            FileOutputStream(f).use { out -> inp.copyTo(out) }
                        }
                        val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", f)
                        withContext(Dispatchers.Main) {
                            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, mimeType ?: "*/*")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            try { startActivity(Intent.createChooser(viewIntent, "Abrir $nombre")) } catch (_: Exception) {}
                        }
                        "OK:$nombre"
                    }
                } catch (e: Exception) {
                    "Error: ${e.message ?: "fallo de descarga"}"
                } finally {
                    try { conn?.disconnect() } catch (_: Exception) {}
                }
            }
            if (resultado.startsWith("OK:")) {
                Toast.makeText(this@MainActivity, mTrf("✅ Guardado en Descargas: %1\$s", resultado.removePrefix("OK:")), Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this@MainActivity, "❌ $resultado", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun iniciarServicio() {
        AgentKeepAlive.activarGuardia247(this)
        AgentKeepAlive.iniciarServicioSeguro(this)
    }

    private fun hacerLogin(u: String, p: String): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlLogin).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject()
                .put("username", u)
                .put("password", p)
                .put("support_2fa", true)
                .toString()
            OutputStreamWriter(conn.outputStream).use { it.write(body) }
            val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
            JSONObject(stream.bufferedReader().readText())
        } catch (_: Exception) {
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }

    override fun onDestroy() {
        liveRefreshJob?.cancel()
        scope.cancel()
        try {
            if (::webView.isInitialized) {
                webView.stopLoading()
                webView.destroy()
            }
        } catch (_: Exception) {}
        super.onDestroy()
    }
}
