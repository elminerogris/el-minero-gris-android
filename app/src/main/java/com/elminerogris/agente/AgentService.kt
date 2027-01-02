package com.elminerogris.agente

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

class AgentService : Service() {
    companion object {
        const val ACTION_REFRESH_CONFIG = "com.elminerogris.agente.ACTION_REFRESH_CONFIG"
        const val ACTION_LOGOUT_STOP = "com.elminerogris.agente.ACTION_LOGOUT_STOP"
        const val ACTION_FORCE_SCAN = "com.elminerogris.agente.ACTION_FORCE_SCAN"
    }

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var mainLoopJob: Job? = null
    @Volatile private var ultimoScanManualMs = 0L
    private val urlNube = "https://elminerogris.com/api/recibir_datos"
    private val urlLogs = "https://elminerogris.com/api/recibir_logs"

    private val scanMutex = Mutex()
    private val collectMutex = Mutex()
    private var indiceBloqueAuto = 0
    private val cacheNoAsic = ConcurrentHashMap<String, Long>()
    private val asicsConAuthPendiente = ConcurrentHashMap<String, String>()
    @Volatile
    private var currentLanNetwork: Network? = null

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val credencialesHttp = CopyOnWriteArrayList(
        listOf(
            Pair("root", "root"),
            Pair("admin", "admin"),
            Pair("root", "admin"),
            Pair("admin", "12345678")
        )
    )
    private val credencialesPorIp = ConcurrentHashMap<String, Pair<String, String>>()

    private val ipsConocidas = CopyOnWriteArrayList<String>()
    private val asicsConfirmados = ConcurrentHashMap.newKeySet<String>()
    private val servidorAsics = ConcurrentHashMap.newKeySet<String>()
    private val fallosPorIp = ConcurrentHashMap<String, Int>()
    private val cacheInfoEstatica = ConcurrentHashMap<String, MutableMap<String, Any>>()
    private var ultimoEscaneoAuto = 0L
    private var ultimoIntentoReconexionRed = 0L
    private var ultimaRedClave = ""
    private var ultimaRouterMacPref = ""
    private var cacheRouterMacKey = ""
    private var cacheRouterMacVal = ""
    private var cacheRouterMacTs = 0L
    private var nubeConFallo = false
    private var tunnelManager: TunnelManager? = null

    private var ultimaLecturaGps = 0L
    private var gpsLat: Double? = null
    private var gpsLon: Double? = null

    private fun actualizarCredencialesHttp(usr: String, pwd: String) {
        val u = usr.trim()
        val p = pwd.trim()
        if (u.isEmpty() || p.isEmpty()) return
        tunnelManager?.actualizarCredenciales(u, p)
        val par = Pair(u, p)
        if (credencialesHttp.firstOrNull() == par) return
        credencialesHttp.remove(par)
        credencialesHttp.add(0, par)
    }

    private fun actualizarCredencialesPorIp(minerCreds: JSONObject?) {
        if (minerCreds == null) return
        val ks = minerCreds.keys()
        while (ks.hasNext()) {
            val ipK = ks.next().trim()
            val obj = minerCreds.optJSONObject(ipK) ?: continue
            val cu = obj.optString("user", "root").trim().ifEmpty { "root" }
            val cp = obj.optString("pass", "").trim()
            if (ipK.isNotEmpty() && cp.isNotEmpty()) {
                credencialesPorIp[ipK] = Pair(cu, cp)
                tunnelManager?.actualizarCredencialesPorIp(ipK, cu, cp)
            }
        }
    }

    private fun credencialesParaIp(ip: String): List<Pair<String, String>> {
        val lista = mutableListOf<Pair<String, String>>()
        credencialesPorIp[ip.trim()]?.let { lista.add(it) }
        for (c in credencialesHttp) {
            if (c !in lista) lista.add(c)
        }
        return lista
    }

    private fun macEsValida(mac: String?): Boolean {
        val hex = (mac ?: "").replace(Regex("[^0-9A-Fa-f]"), "").uppercase()
        return hex.length == 12 && hex !in setOf("000000000000", "FFFFFFFFFFFF", "020000000000")
    }

    private fun formatearMacLimpia(raw: String?): String {
        val hex = (raw ?: "").replace(Regex("[^0-9A-Fa-f]"), "").uppercase()
        if (hex.length != 12 || hex in setOf("000000000000", "FFFFFFFFFFFF", "020000000000")) return ""
        return hex.chunked(2).joinToString(":")
    }

    private fun obtenerMacArpIp(ip: String): String {
        val ipT = ip.trim()
        if (ipT.isEmpty()) return ""
        try {
            val f = File("/proc/net/arp")
            if (f.exists() && f.canRead()) {
                f.readLines().drop(1).forEach { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    if (parts.size >= 4 && parts[0] == ipT) {
                        val m = formatearMacLimpia(parts[3])
                        if (m.isNotEmpty()) return m
                    }
                }
            }
        } catch (_: Exception) {}
        try {
            val proc = ProcessBuilder("ip", "neigh", "show", ipT).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            proc.waitFor()
            val rx = Regex("\\b([0-9A-Fa-f]{1,2}[:-]){5}[0-9A-Fa-f]{1,2}\\b")
            val match = rx.find(out)
            if (match != null) {
                val m = formatearMacLimpia(match.value.split(':', '-').joinToString("") { it.padStart(2, '0') })
                if (m.isNotEmpty()) return m
            }
        } catch (_: Exception) {}
        return ""
    }

    private fun necesitaRefrescoEstatica(est: MutableMap<String, Any>?, ahora: Long): Boolean {
        if (est == null) return true
        val edad = ahora - ((est["ts"] as? Long) ?: 0L)
        if (edad > 600L) return true
        if (!macEsValida(est["mac"]?.toString()) && edad > 120L) return true
        return false
    }

    private fun limpiarIpObsoleta(ip: String) {
        val ipC = ip.trim()
        if (ipC.isEmpty()) return
        asicsConfirmados.remove(ipC)
        servidorAsics.remove(ipC)
        ipsConocidas.remove(ipC)
        fallosPorIp.remove(ipC)
        cacheInfoEstatica.remove(ipC)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AgentLog.init(this)
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        if (intent?.action == ACTION_LOGOUT_STOP) {
            AgentKeepAlive.marcarUsuarioQuiereActivo(this, false)
            AgentKeepAlive.desactivarGuardia247(this)
            ipsConocidas.clear()
            asicsConfirmados.clear()
            servidorAsics.clear()
            cacheInfoEstatica.clear()
            tunnelManager?.detener()
            stopForeground(true)
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_FORCE_SCAN) {
            MgI18n.syncFromPrefs(this)
            val estabaActivo = prefs.getBoolean(AgentKeepAlive.KEY_SERVICE_RUNNING, false) ||
                AgentKeepAlive.debeEstarActivo(this)
            if (!estabaActivo) {
                startForeground(1, crearNotificacion(mTr("Monitoreando flota ASIC 24/7...")))
            }
            val apiKey = prefs.getString("api_key", "") ?: ""
            if (apiKey.isNotEmpty()) {
                val savedUser = prefs.getString("miner_user", "") ?: ""
                val savedPass = prefs.getString("miner_pass", "") ?: ""
                if (savedUser.isNotEmpty() || savedPass.isNotEmpty()) {
                    actualizarCredencialesHttp(savedUser, savedPass)
                }
                scope.launch {
                    try {
                        ultimoScanManualMs = System.currentTimeMillis()
                        val lanScan = NetworkHelper.obtenerInfoLan(this@AgentService)
                        currentLanNetwork = lanScan.lanNetwork
                        val subNow = lanScan.subred24 ?: (prefs.getString("subnet", "192.168.0") ?: "192.168.0")
                        if (lanScan.subred24 != null) {
                            prefs.edit().putString("subnet", lanScan.subred24).apply()
                        }
                        val agId = obtenerOCrearAgentId(prefs)
                        val fmtHora = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                        val enc = escanearRed(subNow, lanScan.subredesEscaneo, forzarTodos = true, lanNet = lanScan.lanNetwork)
                        for (ip in enc) {
                            asicsConfirmados.add(ip)
                            if (!ipsConocidas.contains(ip)) ipsConocidas.add(ip)
                        }
                        recolectarYEnviar(apiKey, agId, subNow, emptyList(), prefs, fmtHora, ejecutarOrdenes = false)
                    } catch (_: Exception) {
                    } finally {
                        if (!AgentKeepAlive.debeEstarActivo(this@AgentService) && !prefs.getBoolean(AgentKeepAlive.KEY_SERVICE_RUNNING, false)) {
                            try { stopForeground(true) } catch (_: Exception) {}
                            stopSelf()
                        }
                    }
                }
                return if (estabaActivo) START_STICKY else START_NOT_STICKY
            } else if (!estabaActivo) {
                try { stopForeground(true) } catch (_: Exception) {}
                stopSelf()
                return START_NOT_STICKY
            }
        }
        if (intent?.action == ACTION_REFRESH_CONFIG) {
            val savedUser = prefs.getString("miner_user", "") ?: ""
            val savedPass = prefs.getString("miner_pass", "") ?: ""
            if (savedUser.isNotEmpty() || savedPass.isNotEmpty()) {
                actualizarCredencialesHttp(savedUser, savedPass)
            }
            val apiKey = prefs.getString("api_key", "") ?: ""
            if (apiKey.isNotEmpty() && prefs.getBoolean(AgentKeepAlive.KEY_SERVICE_RUNNING, false)) {
                AgentLog.log(this, "Sync", "Configuración actualizada desde el panel web")
                scope.launch {
                    try {
                        val sub = NetworkHelper.obtenerInfoLan(this@AgentService).subred24
                            ?: (prefs.getString("subnet", "192.168.0") ?: "192.168.0")
                        val agId = obtenerOCrearAgentId(prefs)
                        val fmtHora = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                        recolectarYEnviar(apiKey, agId, sub, emptyList(), prefs, fmtHora, ejecutarOrdenes = true)
                    } catch (_: Exception) {}
                }
                return START_STICKY
            }
        }
        prefs.edit()
            .putBoolean(AgentKeepAlive.KEY_SERVICE_RUNNING, true)
            .putBoolean(AgentKeepAlive.KEY_USER_WANTS_RUNNING, true)
            .putBoolean("tunnel_connected", false)
            .apply()
        AgentLog.log(this, "Service", "onStartCommand activo (startId=$startId)")
        AgentKeepAlive.registrarLatido(this)
        AgentKeepAlive.activarGuardia247(this)
        MgI18n.syncFromPrefs(this)
        adquirirLocks()
        registrarObservadorRed()
        startForeground(1, crearNotificacion(mTr("Monitoreando flota ASIC 24/7...")))
        mainLoopJob?.cancel()
        mainLoopJob = scope.launch { buclePrincipal() }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (AgentKeepAlive.debeEstarActivo(this)) {
            AgentLog.log(this, "Service", "App cerrada en Recientes -> programando resurrección 2s")
            AgentKeepAlive.programarResurreccionInmediata(this, 2_000L)
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onTimeout(startId: Int) {
        if (AgentKeepAlive.debeEstarActivo(this)) {
            AgentLog.log(this, "Service", "onTimeout OS -> programando resurrección 2s")
            AgentKeepAlive.programarResurreccionInmediata(this, 2_000L)
        }
        stopSelf(startId)
        super.onTimeout(startId)
    }

    override fun onDestroy() {
        getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean(AgentKeepAlive.KEY_SERVICE_RUNNING, false)
            .putBoolean("tunnel_connected", false)
            .apply()
        desregistrarObservadorRed()
        tunnelManager?.detener()
        scope.cancel()
        liberarLocks()
        if (AgentKeepAlive.debeEstarActivo(this)) {
            AgentLog.log(this, "Service", "onDestroy inesperado -> resurrección en 3s")
            AgentKeepAlive.programarResurreccionInmediata(this, 3_000L)
        } else {
            AgentLog.log(this, "Service", "Servicio detenido por el usuario")
        }
        super.onDestroy()
    }

    private fun redInternetDisponible(): Boolean = NetworkHelper.redInternetDisponible(this)

    private fun registrarObservadorRed() {
        if (networkCallback != null) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val req = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
                .addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val lan = NetworkHelper.obtenerInfoLan(this@AgentService)
                    currentLanNetwork = lan.lanNetwork
                    tunnelManager?.limpiarCacheConexiones()
                    AgentLog.log(this@AgentService, "Red", "Red disponible -> reconectando túnel (${lan.transporte})")
                    scope.launch {
                        delay(1200L)
                        ultimoIntentoReconexionRed = System.currentTimeMillis()
                        tunnelManager?.forzarReconexion()
                    }
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) {
                        currentLanNetwork = NetworkHelper.obtenerInfoLan(this@AgentService).lanNetwork
                    }
                    val validada = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    if (validada && tunnelManager?.estaConectado() == false) {
                        val ahoraMs = System.currentTimeMillis()
                        if (ahoraMs - ultimoIntentoReconexionRed > 15_000L) {
                            ultimoIntentoReconexionRed = ahoraMs
                            scope.launch {
                                delay(800L)
                                if (tunnelManager?.estaConectado() == false) {
                                    tunnelManager?.forzarReconexion()
                                }
                            }
                        }
                    }
                }

                override fun onLost(network: Network) {
                    currentLanNetwork = NetworkHelper.obtenerInfoLan(this@AgentService).lanNetwork
                    tunnelManager?.limpiarCacheConexiones()
                    if (!redInternetDisponible()) {
                        AgentLog.log(this@AgentService, "Red", "Red perdida")
                        getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                            .edit().putBoolean("tunnel_connected", false).apply()
                    }
                }
            }
            cm.registerNetworkCallback(req, cb)
            networkCallback = cb
        } catch (_: Exception) {}
    }

    private fun desregistrarObservadorRed() {
        val cb = networkCallback ?: return
        networkCallback = null
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(cb)
        } catch (_: Exception) {}
    }

    private fun obtenerOCrearAgentId(prefs: SharedPreferences): String {
        val existente = prefs.getString("agent_id", "")?.trim() ?: ""
        if (existente.length >= 4) return existente
        val nuevoId = "AND-" + UUID.randomUUID().toString().replace("-", "").take(8).uppercase()
        prefs.edit().putString("agent_id", nuevoId).apply()
        return nuevoId
    }

    private fun obtenerVersionApp(): String {
        return try {
            val pInfo = packageManager.getPackageInfo(packageName, 0)
            pInfo.versionName?.trim() ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun adquirirLocks() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MinerGris::AgentWakeLock")
                wakeLock?.setReferenceCounted(false)
            }
            if (wakeLock?.isHeld == false) wakeLock?.acquire()
        } catch (_: Exception) {}

        try {
            if (wifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "MinerGris::AgentWifiLock")
                wifiLock?.setReferenceCounted(false)
            }
            if (wifiLock?.isHeld == false) wifiLock?.acquire()
        } catch (_: Exception) {}
    }

    private fun liberarLocks() {
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        try { if (wifiLock?.isHeld == true) wifiLock?.release() } catch (_: Exception) {}
    }

    private fun obtenerIpLocalDispositivo(): String = NetworkHelper.obtenerInfoLan(this).ipLocal

    private fun obtenerBssidWifi(gwHint: String = "", subHint: String = ""): String {
        var bssid = ""
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val cm = applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                @Suppress("DEPRECATION")
                val redes = cm?.allNetworks?.toList().orEmpty()
                for (net in redes) {
                    val caps = cm?.getNetworkCapabilities(net) ?: continue
                    if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue
                    val ti = caps.transportInfo
                    if (ti is android.net.wifi.WifiInfo) {
                        val f = formatearMacLimpia(ti.bssid)
                        if (f.isNotEmpty()) {
                            bssid = f
                            break
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        if (bssid.isEmpty()) {
            try {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                @Suppress("DEPRECATION")
                val f = formatearMacLimpia(wm?.connectionInfo?.bssid)
                if (f.isNotEmpty()) bssid = f
            } catch (_: Exception) {}
        }
        if (bssid.isNotEmpty()) {
            cacheRouterMacVal = bssid
            cacheRouterMacTs = System.currentTimeMillis()
            return bssid
        }

        // Fallback por ARP del gateway (útil en Ethernet, TV Box o Android con Ubicación desactivada)
        val lan = NetworkHelper.obtenerInfoLan(this)
        val gw = gwHint.ifEmpty { lan.gateway }.ifEmpty {
            val sub = subHint.ifEmpty { lan.subred24 ?: "" }
            if (sub.isNotEmpty()) "$sub.1" else ""
        }
        if (gw.isEmpty()) return ""

        val keyActual = "${lan.subred24 ?: subHint}|$gw"
        val ahoraMs = System.currentTimeMillis()
        if (cacheRouterMacKey == keyActual && cacheRouterMacVal.isNotEmpty() && (ahoraMs - cacheRouterMacTs) < 300_000L) {
            return cacheRouterMacVal
        }

        var arpMac = obtenerMacArpIp(gw)
        if (arpMac.isEmpty()) {
            for (pGw in listOf(80, 443)) {
                try {
                    NetworkHelper.crearSocketLan(lan.lanNetwork).use { s -> s.connect(InetSocketAddress(gw, pGw), 180) }
                } catch (_: Exception) {}
                arpMac = obtenerMacArpIp(gw)
                if (arpMac.isNotEmpty()) break
            }
            if (arpMac.isEmpty()) {
                try { java.net.InetAddress.getByName(gw).isReachable(180) } catch (_: Exception) {}
                arpMac = obtenerMacArpIp(gw)
            }
        }
        if (arpMac.isNotEmpty()) {
            cacheRouterMacKey = keyActual
            cacheRouterMacVal = arpMac
            cacheRouterMacTs = ahoraMs
        }
        return arpMac
    }

    private fun obtenerGatewayWifi(): String {
        val lan = NetworkHelper.obtenerInfoLan(this)
        if (lan.gateway.isNotEmpty()) return lan.gateway
        val sub = lan.subred24 ?: ""
        return if (sub.isNotEmpty()) "$sub.1" else ""
    }

    private fun obtenerTelemetriaCelular(): JSONObject {
        val info = JSONObject()
        try {
            val battIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            var pct = -1
            var cargando = false
            var tempC = 0.0
            var battPresent = false

            if (battIntent != null) {
                battPresent = battIntent.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)
                val level = battIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = battIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).roundToInt() else -1

                val status = battIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                cargando = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL

                val tempDecimas = battIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
                tempC = if (tempDecimas > 0) (tempDecimas / 10.0) else 0.0
            }

            val uiMode = getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
            val esTvMode = uiMode?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION
            val tieneLeanback = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
            val esTvBox = esTvMode || tieneLeanback || !battPresent || pct < 0

            val marca = (Build.MANUFACTURER ?: "").trim().replaceFirstChar { it.uppercase() }
            val modelo = (Build.MODEL ?: "").trim()
            val verAndroid = Build.VERSION.RELEASE ?: ""
            val verApp = obtenerVersionApp()

            info.put("device_type", if (esTvBox) "TV Box" else "Celular")
            info.put("run_mode", "App Android")
            info.put("brand", marca)
            info.put("model", modelo)
            info.put("local_ip", obtenerIpLocalDispositivo())
            val gwCel = obtenerGatewayWifi()
            info.put("router_mac", obtenerBssidWifi(gwCel))
            info.put("gateway", gwCel)
            info.put("has_battery", battPresent && pct >= 0 && !esTvBox)
            info.put("battery_pct", pct)
            info.put("charging", cargando)
            info.put("battery_temp_c", tempC)
            info.put("os_info", "Android $verAndroid".trim())
            info.put("android", verAndroid)
            if (verApp.isNotEmpty()) info.put("app_version", verApp)
        } catch (_: Exception) {}
        return info
    }

    private fun diagnosticoRedPools(): String {
        val destinos = listOf(
            Triple("ViaBTC (BTC)", "btc.viabtc.io", 3333),
            Triple("Binance Pool", "sha256.poolbinance.com", 8888),
            Triple("NiceHash (SHA256)", "sha256asicboost.auto.nicehash.com", 9200),
            Triple("Braiins Pool", "stratum.braiins.com", 3333),
            Triple("F2Pool", "btc.f2pool.com", 3333),
            Triple("Google DNS", "8.8.8.8", 53)
        )
        val sb = StringBuilder()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        sb.append(mTrf("=== DIAGNÓSTICO DE RED APP MÓVIL (%1\$s) ===\n", fmt.format(Date())))
        for ((nombre, host, puerto) in destinos) {
            val t0 = System.currentTimeMillis()
            val res = try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, puerto), 3000)
                }
                mTrf("%1\$d ms (Correcto)", System.currentTimeMillis() - t0)
            } catch (e: Exception) {
                mTrf("SIN RESPUESTA (%1\$s)", e.javaClass.simpleName)
            }
            sb.append(String.format("%-22s -> %s:%d | %s\n", nombre, host, puerto, res))
        }
        return sb.toString()
    }

    private fun crearNotificacion(texto: String): Notification {
        val channelId = "emg_agent_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, mTr("MinerGris · Agente 24/7"), NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val contentIntent = PendingIntent.getActivity(this, 101, openIntent, pFlags)

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            builder.setColor(0xFF3366FF.toInt())
        }
        return builder
            .setContentTitle(mTr("MinerGris · Agente Local"))
            .setContentText(texto)
            .setSmallIcon(R.drawable.ic_stat_minergris)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .build()
    }

    private fun actualizarNotificacion(texto: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(1, crearNotificacion(texto))
    }

    private fun actualizarGpsSiCorresponde(prefs: SharedPreferences) {
        if (!prefs.getBoolean("gps_enabled", false)) {
            gpsLat = null
            gpsLon = null
            return
        }
        val ahora = System.currentTimeMillis() / 1000L
        if (gpsLat != null && gpsLon != null && (ahora - ultimaLecturaGps) < 21600L) return

        val fineOk = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseOk = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fineOk && !coarseOk) return

        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
            var mejor: Location? = null
            for (prov in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
                try {
                    val loc = lm.getLastKnownLocation(prov) ?: continue
                    if (abs(loc.latitude) < 0.001 && abs(loc.longitude) < 0.001) continue
                    if (mejor == null || loc.accuracy < mejor.accuracy) mejor = loc
                } catch (_: Exception) {}
            }
            if (mejor != null) {
                gpsLat = (mejor.latitude * 1_000_000.0).roundToInt() / 1_000_000.0
                gpsLon = (mejor.longitude * 1_000_000.0).roundToInt() / 1_000_000.0
                ultimaLecturaGps = ahora
            }
        } catch (_: Exception) {}
    }

    private suspend fun buclePrincipal() {
        val prefs = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
        val apiKey = prefs.getString("api_key", "") ?: ""
        val subnet = prefs.getString("subnet", "192.168.0") ?: "192.168.0"
        val agentId = obtenerOCrearAgentId(prefs)
        if (apiKey.isEmpty()) return

        val savedUser = prefs.getString("miner_user", "") ?: ""
        val savedPass = prefs.getString("miner_pass", "") ?: ""
        actualizarCredencialesHttp(savedUser, savedPass)

        val ipsBase = emptyList<String>()

        tunnelManager?.detener()
        tunnelManager = TunnelManager(
            scope = scope,
            onOrdenRecibida = { ordenesInstantaneas ->
                procesarComandos(ordenesInstantaneas, apiKey, subnet, ipsBase)
            },
            onEstadoCambio = { conectado ->
                prefs.edit().putBoolean("tunnel_connected", conectado).apply()
            },
            getGatewayIp = { obtenerGatewayWifi() },
            logContext = applicationContext
        )
        tunnelManager?.actualizarCredenciales(savedUser, savedPass)
        tunnelManager?.iniciar(apiKey, agentId)

        val fmtHora = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

        while (currentCoroutineContext().isActive) {
            try {
                val lanActual = NetworkHelper.obtenerInfoLan(this@AgentService)
                currentLanNetwork = lanActual.lanNetwork
                val subActual = lanActual.subred24
                    ?: (prefs.getString("subnet", subnet) ?: subnet)
                if (lanActual.subred24 != null && lanActual.subred24 != prefs.getString("subnet", "")) {
                    prefs.edit().putString("subnet", lanActual.subred24).apply()
                }
                val gwActual = lanActual.gateway.ifEmpty { if (subActual.isNotEmpty()) "$subActual.1" else "" }
                val rtrMacActual = if (lanActual.conectada) obtenerBssidWifi(gwActual, subActual) else ""
                val rtrPref = if (rtrMacActual.length >= 14) rtrMacActual.substring(0, 14) else rtrMacActual
                val redClave = if (lanActual.conectada) "${lanActual.transporte}|$subActual|$gwActual" else ""
                if (redClave.isNotEmpty()) {
                    val cambioLan = ultimaRedClave.isNotEmpty() && ultimaRedClave != redClave
                    if (cambioLan) {
                        AgentLog.log(this@AgentService, "Red", "Cambio de subred/gateway detectado -> reiniciando lista local de ASICs")
                        ipsConocidas.clear()
                        asicsConfirmados.clear()
                        servidorAsics.clear()
                        fallosPorIp.clear()
                        cacheInfoEstatica.clear()
                        cacheNoAsic.clear()
                        asicsConAuthPendiente.clear()
                        cacheRouterMacKey = ""
                        cacheRouterMacVal = ""
                        cacheRouterMacTs = 0L
                        ultimoEscaneoAuto = 0L
                    }
                    ultimaRedClave = redClave
                    if (rtrPref.isNotEmpty()) ultimaRouterMacPref = rtrPref
                }
                val extraSubs = lanActual.subredesEscaneo
                val uActual = prefs.getString("miner_user", "") ?: ""
                val pActual = prefs.getString("miner_pass", "") ?: ""
                if (uActual.isNotEmpty() || pActual.isNotEmpty()) {
                    actualizarCredencialesHttp(uActual, pActual)
                }

                AgentKeepAlive.registrarLatido(this@AgentService)
                if (wakeLock?.isHeld != true || wifiLock?.isHeld != true) {
                    adquirirLocks()
                }
                if (tunnelManager?.estaConectado() == false && redInternetDisponible()) {
                    val ahoraMs = System.currentTimeMillis()
                    if (ahoraMs - ultimoIntentoReconexionRed > 45_000L) {
                        ultimoIntentoReconexionRed = ahoraMs
                        tunnelManager?.forzarReconexion()
                    }
                }

                UpdateManager.verificarEnSegundoPlano(this@AgentService, forzar = false)
                actualizarGpsSiCorresponde(prefs)

                val ahora = System.currentTimeMillis() / 1000L
                val hayFallos = fallosPorIp.values.any { it >= 2 }
                val intervaloAuto = if (ipsConocidas.isEmpty() || hayFallos) 180L else 600L
                if (ahora - ultimoEscaneoAuto > intervaloAuto) {
                    ultimoEscaneoAuto = ahora
                    val extras = extraSubs.filter { it != subActual }
                    val rotada = if (extras.isNotEmpty()) {
                        listOf(extras[indiceBloqueAuto++ % extras.size])
                    } else {
                        emptyList()
                    }
                    val encontradas = escanearRed(subActual, rotada, forzarTodos = false, lanNet = lanActual.lanNetwork)
                    for (enc in encontradas) {
                        asicsConfirmados.add(enc)
                        if (!ipsConocidas.contains(enc)) ipsConocidas.add(enc)
                    }
                    AgentKeepAlive.registrarLatido(this@AgentService)
                }

                recolectarYEnviar(apiKey, agentId, subActual, ipsBase, prefs, fmtHora, ejecutarOrdenes = true)
            } catch (_: Exception) {}
            delay(25_000L)
        }
    }

    private suspend fun recolectarYEnviar(
        apiKey: String,
        agentId: String,
        subnet: String,
        ipsBase: List<String>,
        prefs: SharedPreferences,
        fmtHora: SimpleDateFormat,
        ejecutarOrdenes: Boolean = true
    ) {
        var ordenesPendientes: JSONArray? = null
        var subParaOrdenes = subnet
        collectMutex.withLock {
        val lanNow = NetworkHelper.obtenerInfoLan(this@AgentService)
        currentLanNetwork = lanNow.lanNetwork
        val subEff = lanNow.subred24 ?: subnet
        subParaOrdenes = subEff
        // Consultar únicamente las IPs objetivo (confirmadas y con auth pendiente) con concurrencia adaptativa
        val objetivosSet = LinkedHashSet<String>()
        objetivosSet.addAll(ipsConocidas)
        objetivosSet.addAll(asicsConAuthPendiente.keys)
        val objetivosConsulta = objetivosSet.toList()
        AgentKeepAlive.registrarLatido(this@AgentService)

        val esAntiguo = NetworkHelper.esHardwareAntiguo(this@AgentService)
        val nObj = objetivosConsulta.size
        val maxConcurrent = if (esAntiguo) {
            if (nObj <= 25) 12 else 18
        } else {
            when {
                nObj <= 20 -> 14
                nObj <= 80 -> 24
                else -> 32
            }
        }
        val pollSem = Semaphore(maxConcurrent)
        val resultados = mutableListOf<JSONObject>()
        val completados = AtomicInteger(0)
        for (lote in objetivosConsulta.chunked(60)) {
            val parciales = coroutineScope {
                lote.map { ip ->
                    async(Dispatchers.IO) {
                        pollSem.withPermit {
                            val res = try {
                                extraerTodo(ip, subEff)
                            } catch (e: Exception) {
                                AgentLog.log(this@AgentService, "Poll", "Error leyendo $ip: ${e.javaClass.simpleName}")
                                null
                            }
                            if (res != null) {
                                fallosPorIp[ip] = 0
                                asicsConfirmados.add(ip)
                                asicsConAuthPendiente.remove(ip)
                                res
                            } else {
                                val authMarca = asicsConAuthPendiente[ip]
                                if (authMarca != null && (puertoTcpAbierto(ip, 80, 500) || puertoTcpAbierto(ip, 4028, 500) || puertoTcpAbierto(ip, 443, 500))) {
                                    asicsConfirmados.add(ip)
                                    val macArp = obtenerMacArpIp(ip).ifEmpty { "-" }
                                    JSONObject()
                                        .put("ip", ip)
                                        .put("marca", authMarca)
                                        .put("modelo", "$authMarca ASIC")
                                        .put("algoritmo", "SHA-256")
                                        .put("moneda", "BTC")
                                        .put("unidad", "TH/s")
                                        .put("hashrate", 0.0)
                                        .put("hashrate_30m", 0.0)
                                        .put("temp", 0)
                                        .put("temp_amb", 0)
                                        .put("consumo", 0)
                                        .put("errores", 0)
                                        .put("mac", macArp)
                                        .put("uptime", "Sin acceso HTTP (401)")
                                        .put("gateway", lanNow.gateway.ifEmpty { "$subEff.1" })
                                        .put("es_asic", true)
                                        .put("auth_requerida", true)
                                        .put("cred_defecto", "root / root")
                                } else {
                                    val f = (fallosPorIp[ip] ?: 0) + 1
                                    fallosPorIp[ip] = f
                                    if (f >= 12 && !servidorAsics.contains(ip)) {
                                        asicsConfirmados.remove(ip)
                                        ipsConocidas.remove(ip)
                                        cacheInfoEstatica.remove(ip)
                                        asicsConAuthPendiente.remove(ip)
                                    }
                                    null
                                }
                            }.also {
                                if (completados.incrementAndGet() % 10 == 0) {
                                    AgentKeepAlive.registrarLatido(this@AgentService)
                                }
                            }
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            resultados.addAll(parciales)
            if (nObj > 60) delay(15L)
        }
        AgentKeepAlive.registrarLatido(this@AgentService)

        val arrMineros = JSONArray()
        for (r in resultados) {
            arrMineros.put(r)
        }

        val telemetriaDev = obtenerTelemetriaCelular()
        val gwWifi = obtenerGatewayWifi()
        val routerMac = telemetriaDev.optString("router_mac", "").ifEmpty { obtenerBssidWifi(gwWifi, subnet) }
        val appVer = obtenerVersionApp()

        val prefijoGranja = mTr("Granja").trim().ifEmpty { "Granja" }
        val payload = JSONObject()
            .put("api_key", apiKey)
            .put("agent_id", agentId)
            .put("prefijo_granja", prefijoGranja)
            .put("mineros", arrMineros)
            .put("device", telemetriaDev)
            .put("phone", telemetriaDev)

        if (appVer.isNotEmpty()) payload.put("app_version", appVer)
        if (routerMac.isNotEmpty()) payload.put("router_mac", routerMac)
        if (gwWifi.isNotEmpty()) payload.put("gateway", gwWifi)

        if (gpsLat != null && gpsLon != null) {
            payload.put("lat", gpsLat)
            payload.put("lon", gpsLon)
            payload.put("geo_source", "GPS App")
        }

        AgentKeepAlive.registrarLatido(this)
        val resp = postJsonNube(urlNube, payload)
        AgentKeepAlive.registrarLatido(this)
        if (resp != null) {
            AgentKeepAlive.registrarSyncExitoso(this)
            actualizarCredencialesPorIp(resp.optJSONObject("miner_creds"))
            val mUser = resp.optString("miner_user", "").trim()
            val mPass = resp.optString("miner_pass", "").trim()
            if (mUser.isNotEmpty() && mPass.isNotEmpty()) {
                actualizarCredencialesHttp(mUser, mPass)
                prefs.edit()
                    .putString("miner_user", mUser)
                    .putString("miner_pass", mPass)
                    .apply()
            }

            val srvIps = resp.optJSONArray("mineros_ips")
            if (srvIps != null) {
                val srvSet = mutableSetOf<String>()
                for (idx in 0 until srvIps.length()) {
                    val sIp = srvIps.optString(idx).trim()
                    if (sIp.isNotEmpty()) {
                        srvSet.add(sIp)
                        if (!ipsConocidas.contains(sIp)) ipsConocidas.add(sIp)
                        asicsConfirmados.add(sIp)
                        servidorAsics.add(sIp)
                        fallosPorIp[sIp] = 0
                    }
                }
                val obsoletas = servidorAsics.filter { it !in srvSet }
                for (ipObs in obsoletas) {
                    limpiarIpObsoleta(ipObs)
                }
            }

            val horaStr = fmtHora.format(Date())
            val tunelOk = tunnelManager?.estaConectado() == true
            prefs.edit()
                .putInt("miners_count", arrMineros.length())
                .putString("last_sync", horaStr)
                .putBoolean("tunnel_connected", tunelOk)
                .apply()
            MgI18n.syncFromPrefs(this)
            actualizarNotificacion(mTrf("En línea: %1\$d ASIC(s) | Sede %2\$s", arrMineros.length(), agentId))
            if (ejecutarOrdenes) {
                ordenesPendientes = resp.optJSONArray("ordenes")
            }
        }
        }
        if (ordenesPendientes != null && ordenesPendientes!!.length() > 0) {
            procesarComandos(ordenesPendientes!!, apiKey, subParaOrdenes, ipsBase)
        }
    }

    // ==================== COMUNICACIÓN PUERTO 4028 ====================
    private fun limpiarJson4028(raw: String): String {
        return raw
            .replace(Regex(",\\s*([}\\]])"), "$1")
            .replace(Regex(":\\s*(?:nan|NaN|inf|Inf|-inf|-Inf)\\b"), ":0")
    }

    private fun peticion4028(ip: String, comando: String, parametro: String = ""): JSONObject? {
        for (intento in 0..1) {
            try {
                NetworkHelper.crearSocketLan(currentLanNetwork).use { s ->
                    s.connect(InetSocketAddress(ip, 4028), 1500)
                    s.soTimeout = 2500
                    val cmdObj = JSONObject().put("command", comando)
                    if (parametro.isNotEmpty()) cmdObj.put("parameter", parametro)
                    s.getOutputStream().write(cmdObj.toString().toByteArray(Charsets.UTF_8))
                    s.getOutputStream().flush()

                    val baos = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    val inp = s.getInputStream()
                    while (true) {
                        val n = try { inp.read(buf) } catch (_: Exception) { -1 }
                        if (n <= 0) break
                        var nulIdx = -1
                        for (i in 0 until n) {
                            if (buf[i].toInt() == 0) {
                                nulIdx = i
                                break
                            }
                        }
                        if (nulIdx >= 0) {
                            if (nulIdx > 0) baos.write(buf, 0, nulIdx)
                            break
                        }
                        baos.write(buf, 0, n)
                        if (baos.size() > 1_048_576) break
                    }
                    val txt = limpiarJson4028(String(baos.toByteArray(), Charsets.UTF_8).replace("\u0000", "").trim())
                    if (txt.isEmpty()) {
                        if (intento == 0) Thread.sleep(70)
                        return@use
                    }
                    if (Regex("\\}\\s*\\{").containsMatchIn(txt)) {
                        try { return JSONObject(txt.replace(Regex("\\}\\s*\\{"), ",")) } catch (_: Exception) {}
                        try { return JSONObject(txt.split(Regex("\\}\\s*\\{"), limit = 2)[0] + "}") } catch (_: Exception) {}
                    }
                    return JSONObject(txt)
                }
            } catch (_: java.net.ConnectException) {
                return null
            } catch (_: Exception) {
                if (intento == 0) Thread.sleep(70)
            }
        }
        return null
    }

    // ==================== HTTP CON DIGEST / BASIC / HTTPS ====================
    private fun md5Hex(s: String): String {
        val md = MessageDigest.getInstance("MD5")
        return md.digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun parseDigestHeader(header: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val regex = Regex("""(\w+)=(?:"([^"]*)"|([^,\s]*))""")
        for (m in regex.findAll(header)) {
            val k = m.groupValues[1].lowercase()
            val v = if (m.groupValues[2].isNotEmpty()) m.groupValues[2] else m.groupValues[3]
            map[k] = v
        }
        return map
    }

    private fun peticionHttp(
        ip: String,
        endpoint: String,
        metodo: String = "GET",
        payloadJson: JSONObject? = null,
        payloadForm: Map<String, String>? = null,
        timeoutMs: Int = 4500
    ): String? {
        val ep = endpoint.trimStart('/')
        val uriPath = if (ep.startsWith("api/") || ep.startsWith("cgi-bin/")) "/$ep" else "/cgi-bin/$ep"
        val urlStr = "http://$ip$uriPath"
        val httpMethod = if (metodo == "GET") "GET" else "POST"

        val bodyBytes: ByteArray = when (metodo) {
            "POST_FORM" -> {
                val form = payloadForm?.entries?.joinToString("&") {
                    "${URLEncoder.encode(it.key, "UTF-8")}=${URLEncoder.encode(it.value, "UTF-8")}"
                } ?: ""
                form.toByteArray(Charsets.UTF_8)
            }
            "POST" -> (payloadJson?.toString() ?: "{}").toByteArray(Charsets.UTF_8)
            else -> ByteArray(0)
        }

        val contentType = when (metodo) {
            "POST_FORM" -> "application/x-www-form-urlencoded"
            "POST" -> "application/json"
            else -> null
        }

        val creds = credencialesParaIp(ip)
        for ((usr, pwd) in creds) {
            var conn1: HttpURLConnection? = null
            var conn2: HttpURLConnection? = null
            try {
                conn1 = NetworkHelper.abrirConexionHttpLan(currentLanNetwork, URL(urlStr)).apply {
                    requestMethod = httpMethod
                    connectTimeout = minOf(timeoutMs, 1500)
                    readTimeout = timeoutMs
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                    setRequestProperty("Referer", "http://$ip/")
                    if (httpMethod == "POST") {
                        doOutput = true
                        if (contentType != null) setRequestProperty("Content-Type", contentType)
                        outputStream.use { it.write(bodyBytes) }
                    }
                }
                val code1 = conn1.responseCode
                if (code1 == 200) {
                    return conn1.inputStream.bufferedReader().readText()
                }
                if (code1 != 401) break

                val wwwAuth = (conn1.getHeaderField("WWW-Authenticate") ?: "").trim()
                val wwwLower = wwwAuth.lowercase()
                val authStr = when {
                    wwwLower.startsWith("digest") -> {
                        val d = parseDigestHeader(wwwAuth)
                        val realm = d["realm"] ?: ""
                        val nonce = d["nonce"] ?: ""
                        val qop = d["qop"] ?: ""
                        val opaque = d["opaque"]
                        val nc = "00000001"
                        val cnonce = md5Hex(System.nanoTime().toString()).substring(0, 16)
                        val ha1 = md5Hex("$usr:$realm:$pwd")
                        val ha2 = md5Hex("$httpMethod:$uriPath")
                        val responseHash = if (qop.isNotEmpty()) {
                            md5Hex("$ha1:$nonce:$nc:$cnonce:auth:$ha2")
                        } else {
                            md5Hex("$ha1:$nonce:$ha2")
                        }
                        val sb = StringBuilder()
                            .append("""Digest username="$usr", realm="$realm", nonce="$nonce", uri="$uriPath", response="$responseHash"""")
                        if (qop.isNotEmpty()) sb.append(""", qop=auth, nc=$nc, cnonce="$cnonce"""")
                        if (!opaque.isNullOrEmpty()) sb.append(""", opaque="$opaque"""")
                        sb.toString()
                    }
                    wwwLower.startsWith("basic") || wwwLower.isEmpty() -> {
                        val rawCred = "$usr:$pwd".toByteArray(Charsets.UTF_8)
                        "Basic " + android.util.Base64.encodeToString(rawCred, android.util.Base64.NO_WRAP)
                    }
                    else -> ""
                }
                if (authStr.isEmpty()) continue

                conn2 = NetworkHelper.abrirConexionHttpLan(currentLanNetwork, URL(urlStr)).apply {
                    requestMethod = httpMethod
                    connectTimeout = minOf(timeoutMs, 2000)
                    readTimeout = timeoutMs
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                    setRequestProperty("Referer", "http://$ip/")
                    setRequestProperty("Authorization", authStr)
                    if (httpMethod == "POST") {
                        doOutput = true
                        if (contentType != null) setRequestProperty("Content-Type", contentType)
                        outputStream.use { it.write(bodyBytes) }
                    }
                }
                val code2 = conn2.responseCode
                if (code2 == 200) {
                    return conn2.inputStream.bufferedReader().readText()
                }
                if (code2 != 401) break
            } catch (_: java.net.ConnectException) {
                break
            } catch (_: java.net.SocketTimeoutException) {
                break
            } catch (_: Exception) {
                continue
            } finally {
                try { conn1?.disconnect() } catch (_: Exception) {}
                try { conn2?.disconnect() } catch (_: Exception) {}
            }
        }
        return null
    }

    // ==================== UTILIDADES DE PARSEO ====================
    private fun extraerNumeros(v: Any?): List<Int> {
        if (v == null || v == JSONObject.NULL) return emptyList()
        if (v is Number) return listOf(v.toInt()).filter { it > 0 }
        if (v is JSONArray) {
            val res = mutableListOf<Int>()
            for (i in 0 until v.length()) res.addAll(extraerNumeros(v.opt(i)))
            return res
        }
        val regex = Regex("""\d+(?:\.\d+)?""")
        return regex.findAll(v.toString()).mapNotNull { it.value.toDoubleOrNull()?.toInt() }.filter { it > 0 }.toList()
    }

    private fun aEntero(v: Any?): Int {
        if (v == null || v == JSONObject.NULL) return 0
        if (v is Number) return v.toInt()
        val s = v.toString().trim()
        if (s.isEmpty()) return 0
        if (s.lowercase().contains("o") && s.none { it.isDigit() }) {
            return s.lowercase().count { it == 'o' }
        }
        return extraerNumeros(v).maxOrNull() ?: 0
    }

    private fun aEnteroMin(v: Any?): Int {
        return extraerNumeros(v).filter { it in 10..65 }.minOrNull() ?: 0
    }

    private fun aFloat(v: Any?): Double {
        if (v == null || v == JSONObject.NULL) return 0.0
        if (v is Number) return v.toDouble()
        val clean = v.toString().trim().replace(Regex("""[^\d.-]"""), "")
        return clean.toDoubleOrNull() ?: 0.0
    }

    private fun formatearUptime(segundos: Any?): String {
        val s = aEntero(segundos)
        if (s <= 0) return "En línea"
        val d = s / 86400
        val h = (s % 86400) / 3600
        val m = (s % 3600) / 60
        return when {
            d > 0 -> "${d}d ${h}h ${m}m"
            h > 0 -> "${h}h ${m}m"
            else -> "${m}m ${s % 60}s"
        }
    }

    private fun buscarLlave(obj: JSONObject?, posibles: List<String>, defecto: Any? = null): Any? {
        if (obj == null) return defecto
        val mapa = mutableMapOf<String, Any>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            if (v != null && v != JSONObject.NULL) mapa[k.lowercase().trim()] = v
        }
        for (p in posibles) {
            val v = mapa[p.lowercase().trim()]
            if (v != null && v.toString().isNotEmpty()) return v
        }
        return defecto
    }

    private fun determinarCredencialesDefecto(marca: String, modelo: String): Triple<String, String, String> {
        val txt = "$marca $modelo".lowercase()
        return when {
            listOf("avalon", "canaan", "q90", "a10", "a11", "a12", "a13", "a14", "a15", "nano").any { txt.contains(it) } ->
                Triple("Canaan Avalon", "root", "root")
            listOf("whatsminer", "microbt", "btminer", "m20", "m21", "m30", "m31", "m32", "m33", "m50", "m53", "m60", "m63").any { txt.contains(it) } ->
                Triple("MicroBT WhatsMiner", "admin", "admin")
            listOf("iceriver", "ks0", "ks1", "ks2", "ks3", "ks5").any { txt.contains(it) } ->
                Triple("IceRiver", "admin", "12345678")
            listOf("goldshell", "box").any { txt.contains(it) } ->
                Triple("Goldshell", "admin", "12345678")
            listOf("fluminer", "flux").any { txt.contains(it) } ->
                Triple("Fluminer", "root", "root")
            listOf("jasminer", "x4", "x16").any { txt.contains(it) } ->
                Triple("Jasminer", "root", "root")
            listOf("innosilicon", "t2t", "t3", "a10", "a11").any { txt.contains(it) } ->
                Triple("Innosilicon", "admin", "admin")
            listOf("antminer", "bitmain", "bmminer").any { txt.contains(it) } ->
                Triple("Bitmain Antminer", "root", "root")
            else -> Triple("ASIC Estándar", "root", "root")
        }
    }

    private fun detectarAlgoritmoYMoneda(modeloStr: String, poolUrl: String = ""): Pair<String, String> {
        val mod = modeloStr.lowercase()
        val url = poolUrl.lowercase()
        if (listOf("flux", "zel").any { mod.contains(it) } || listOf("flux.", "zel.", "zelhash").any { url.contains(it) })
            return Pair("ZelHash", "FLUX")
        if (listOf("alph", "alephium").any { mod.contains(it) } || listOf("alph.", "alephium.", "blake3").any { url.contains(it) })
            return Pair("Blake3", "ALPH")
        if (listOf("ks3", "ks5", "ks0", "ks1", "ks2", "kheavy", "iceriver").any { mod.contains(it) } || listOf("kas.", "kaspa", "kheavy").any { url.contains(it) })
            return Pair("kHeavyHash", "KAS")
        if (listOf("z15", "z11", "z9", "equihash").any { mod.contains(it) } || listOf("zec.", "equihash", "zen.").any { url.contains(it) })
            return Pair("Equihash", "ZEC")
        if (listOf("l7", "l9", "l3", "scrypt", "elphapex").any { mod.contains(it) } || listOf("ltc.", "doge.", "scrypt").any { url.contains(it) })
            return Pair("Scrypt", "LTC/DOGE")
        if (listOf("ka3", "kd", "blake2s").any { mod.contains(it) } || listOf("kda.", "kadena").any { url.contains(it) })
            return Pair("Blake2S", "KDA")
        if (listOf("d9", "d7", "x11").any { mod.contains(it) } || listOf("dash.", "x11").any { url.contains(it) })
            return Pair("X11", "DASH")
        if (listOf("e9", "etc", "ethash", "jasminer").any { mod.contains(it) } || listOf("etc.", "ethash", "etchash").any { url.contains(it) })
            return Pair("EtHash", "ETC")
        if (listOf("rvn", "kawpow").any { mod.contains(it) } || listOf("rvn.", "ravencoin", "kawpow").any { url.contains(it) })
            return Pair("KawPow", "RVN")
        if (url.contains("bch.")) return Pair("SHA-256", "BCH")
        return Pair("SHA-256", "BTC")
    }

    private fun round2(v: Double): Double = if (!v.isFinite()) 0.0 else (v * 100.0).roundToInt() / 100.0

    private fun safeRoundInt(v: Double): Int = if (!v.isFinite()) 0 else v.roundToInt()

    private fun normalizarHashrateUniversal(valorBruto: Any?, unidadOrigen: String, algoritmo: String = "SHA-256"): Pair<Double, String> {
        var v = aFloat(valorBruto)
        val u = unidadOrigen.uppercase().trim()
        if (algoritmo == "ZelHash") {
            if (v > 1_000_000.0) return Pair(round2(v / 1_000_000.0), "MSol/s")
            if (v > 1000.0 || u == "KSOL/S") return Pair(round2(if (v > 1000.0) v / 1000.0 else v), "kSol/s")
            return Pair(round2(v), "Sol/s")
        }
        if (algoritmo == "Equihash") {
            if (v > 50000.0) v /= 1000.0
            return Pair(round2(v), "kSol/s")
        }
        if (algoritmo == "kHeavyHash") {
            if (u == "MHS" || v > 500000.0) return Pair(round2(v / 1_000_000.0), "TH/s")
            if (u == "GHS" || v > 1000.0) return Pair(round2(v / 1000.0), "TH/s")
            if (v in 0.01..50.0) return Pair(round2(v), "TH/s")
            return Pair(round2(v), "GH/s")
        }
        if (algoritmo == "Blake3") {
            if (v > 500000.0) return Pair(round2(v / 1_000_000.0), "TH/s")
            if (v > 1000.0) return Pair(round2(v / 1000.0), "GH/s")
            return Pair(round2(v), "GH/s")
        }
        if (algoritmo == "Scrypt" || algoritmo == "EtHash" || algoritmo == "KawPow") {
            if (u == "MHS" || v > 500.0) v /= 1000.0
            return Pair(round2(v), "GH/s")
        }
        if (algoritmo == "X11") {
            if (u == "MHS" || v > 500000.0) return Pair(round2(v / 1_000_000.0), "TH/s")
            if (v > 50.0) return Pair(round2(v / 1000.0), "TH/s")
            return Pair(round2(v), "TH/s")
        }
        if (u == "MHS" || v > 500000.0) return Pair(round2(v / 1_000_000.0), "TH/s")
        if (u == "THS" || (v > 0.0 && v < 1200.0)) return Pair(round2(v), "TH/s")
        return Pair(round2(v / 1000.0), "TH/s")
    }

    private fun esWhatsminer(st: JSONObject, stSum: JSONObject, verResp: String): Boolean {
        val txt = "${st.optString("Type")} ${stSum.optString("Type")} $verResp".lowercase()
        if (listOf("whatsminer", "btminer", "microbt").any { txt.contains(it) }) return true
        if (stSum.has("Env Temp") || stSum.has("Chip Temp Max") || stSum.has("Fan Speed In")) return true
        return false
    }

    // ==================== EXTRACTOR WHATSMINER ====================
    private fun extraerWhatsminer(ip: String, stSum: JSONObject, subnet: String): JSONObject {
        val ahora = System.currentTimeMillis() / 1000L
        var est = cacheInfoEstatica[ip]
        if (est == null || necesitaRefrescoEstatica(est, ahora)) {
            val infoWm = peticion4028(ip, "get_miner_info")?.optJSONObject("Msg")
            val verWm = peticion4028(ip, "get_version")?.optJSONObject("Msg")
            val devdet = peticion4028(ip, "devdetails")?.optJSONArray("DEVDETAILS")
            val modeloDet = if (devdet != null && devdet.length() > 0) devdet.optJSONObject(0)?.optString("Model", "") ?: "" else ""

            var modeloStr = modeloDet.ifEmpty { buscarLlave(stSum, listOf("Type", "Model"), "WhatsMiner").toString() }.trim()
            if (!modeloStr.lowercase().contains("whatsminer")) modeloStr = "WhatsMiner $modeloStr".trim()

            val fw = buscarLlave(verWm, listOf("fw_ver", "api_ver"), buscarLlave(stSum, listOf("Firmware Version"), "BTMiner")).toString().trim()
            var mac = buscarLlave(infoWm, listOf("mac"), est?.get("mac") ?: "-").toString().trim()
            if (!macEsValida(mac)) mac = obtenerMacArpIp(ip).ifEmpty { "-" }
            val serial = buscarLlave(infoWm, listOf("minersn", "sn"), "WM-${ip.replace(".", "")}").toString().trim()
            val hostname = buscarLlave(infoWm, listOf("hostname"), "WhatsMiner${ip.substringAfterLast(".")}").toString().trim()
            val protoRaw = buscarLlave(infoWm, listOf("proto"), "Static").toString().lowercase()
            val netProto = if (protoRaw.contains("dhcp")) "DHCP" else "Static"
            val netmask = buscarLlave(infoWm, listOf("netmask"), "255.255.255.0").toString().trim()
            val gateway = buscarLlave(infoWm, listOf("gateway"), "$subnet.1").toString().trim()
            val dns = buscarLlave(infoWm, listOf("dns"), "8.8.8.8").toString().trim()

            est = mutableMapOf(
                "ts" to ahora, "marca" to "WhatsMiner", "modelo" to modeloStr, "mac" to mac,
                "serial" to serial, "fw" to fw, "hostname" to hostname, "net_proto" to netProto,
                "netmask" to netmask, "gateway" to gateway, "dns" to dns
            )
            cacheInfoEstatica[ip] = est
        }

        val modeloStr = est["modelo"].toString()
        val pl = peticion4028(ip, "pools")?.optJSONArray("POOLS") ?: JSONArray()
        fun datosPool(idx: Int): List<Any> {
            val p = if (idx < pl.length()) pl.optJSONObject(idx) else null
            if (p != null) {
                val url = buscarLlave(p, listOf("URL", "url"), "").toString()
                val usr = buscarLlave(p, listOf("User", "user"), "").toString()
                val pas = buscarLlave(p, listOf("Pass", "pass"), "123").toString()
                val stP = buscarLlave(p, listOf("Status", "status"), if (url.isNotEmpty()) "Alive" else "Dead").toString()
                val acc = aEntero(buscarLlave(p, listOf("Accepted", "accepted"), 0))
                val rej = aEntero(buscarLlave(p, listOf("Rejected", "rejected"), 0))
                return listOf(url, usr, pas, stP, acc, rej)
            }
            return listOf("", "", "123", "Dead", 0, 0)
        }
        val p1 = datosPool(0); val p2 = datosPool(1); val p3 = datosPool(2)
        val (algoritmo, moneda) = detectarAlgoritmoYMoneda(modeloStr, p1[0].toString())

        val raw5s = buscarLlave(stSum, listOf("HS RT", "MHS 5s", "MHS 1m", "MHS av"), 0)
        val rawAvg = buscarLlave(stSum, listOf("MHS av", "MHS 15m", "HS RT"), raw5s)
        val (hr5s, unidadHr) = normalizarHashrateUniversal(raw5s, "MHS", algoritmo)
        var (hr30m, _) = normalizarHashrateUniversal(rawAvg, "MHS", algoritmo)
        if (hr30m == 0.0) hr30m = hr5s

        var cw = aFloat(buscarLlave(stSum, listOf("Power", "Power_RT", "Power Limit"), 0))
        if (cw < 100.0 && hr5s > 0.0) cw = hr5s * 28.0 else if (hr5s == 0.0) cw = 120.0

        val uptimeStr = formatearUptime(buscarLlave(stSum, listOf("Elapsed", "Uptime"), 0))
        val erroresHw = aEntero(buscarLlave(stSum, listOf("Hardware Errors"), 0))
        val tempAmb = aEntero(buscarLlave(stSum, listOf("Env Temp"), 0))

        val cadenas = JSONArray()
        val tempsMax = mutableListOf<Int>()
        val devs = peticion4028(ip, "edevs")?.optJSONArray("DEVS") ?: JSONArray()
        for (i in 0 until devs.length()) {
            val dv = devs.optJSONObject(i) ?: continue
            val tChip = aEntero(buscarLlave(dv, listOf("Chip Temp Max", "Chip Temp Avg", "Temperature"), 0))
            val tPcb = aEntero(buscarLlave(dv, listOf("Temperature", "Chip Temp Min"), max(0, tChip - 6)))
            val chips = aEntero(buscarLlave(dv, listOf("Effective Chips", "Chips"), 0))
            val hw = aEntero(buscarLlave(dv, listOf("Hardware Errors"), 0))
            val freq = aEntero(buscarLlave(dv, listOf("Chip Frequency", "Frequency"), 0))
            val (hrC, _) = normalizarHashrateUniversal(buscarLlave(dv, listOf("MHS 5s", "MHS av"), 0), "MHS", algoritmo)
            cadenas.put(JSONObject()
                .put("id", aEntero(dv.opt("Slot") ?: i))
                .put("temp_c", tChip).put("temp_p", tPcb).put("chips", chips)
                .put("hw", hw).put("freq", freq).put("hr", hrC))
            if (tChip > 0) tempsMax.add(tChip)
        }

        val tm = tempsMax.maxOrNull() ?: aEntero(buscarLlave(stSum, listOf("Chip Temp Max", "Temperature"), 65))
        val fanIn = aEntero(buscarLlave(stSum, listOf("Fan Speed In"), 0))
        val fanOut = aEntero(buscarLlave(stSum, listOf("Fan Speed Out"), 0))
        val ml = modeloStr.lowercase()
        val fansStr = when {
            fanIn > 0 || fanOut > 0 -> "$fanIn / $fanOut RPM"
            ml.contains("m33") || ml.contains("m53") || ml.contains("m63") || ml.contains("hyd") -> "💧 Hydro (Refrigeración Líquida Activa)"
            else -> "0 / 0 RPM"
        }

        return JSONObject()
            .put("ip", ip).put("marca", "WhatsMiner").put("modelo", modeloStr)
            .put("algoritmo", algoritmo).put("moneda", moneda).put("unidad", unidadHr)
            .put("hashrate", hr5s).put("hashrate_30m", hr30m)
            .put("temp", tm).put("temp_amb", tempAmb).put("consumo", safeRoundInt(cw)).put("errores", erroresHw)
            .put("fans", fansStr).put("mac", est["mac"]).put("serial", est["serial"]).put("firmware", est["fw"])
            .put("cadenas", cadenas).put("uptime", uptimeStr)
            .put("hostname", est["hostname"]).put("net_proto", est["net_proto"])
            .put("netmask", est["netmask"]).put("gateway", est["gateway"]).put("dns", est["dns"])
            .put("pool1", p1[0]).put("worker1", p1[1]).put("pass1", p1[2]).put("status1", p1[3]).put("acc1", p1[4]).put("rej1", p1[5])
            .put("pool2", p2[0]).put("worker2", p2[1]).put("pass2", p2[2]).put("status2", p2[3]).put("acc2", p2[4]).put("rej2", p2[5])
            .put("pool3", p3[0]).put("worker3", p3[1]).put("pass3", p3[2]).put("status3", p3[3]).put("acc3", p3[4]).put("rej3", p3[5])
            .put("cred_defecto", "admin / admin")
    }

    // ==================== EXTRACTOR CANAAN AVALON (Q90 HYDRO, A12xx-A15xx) ====================
    private fun esAvalon(st: JSONObject, stSum: JSONObject, verResp: String): Boolean {
        val txt = "${st.optString("Type")} ${st.optString("Miner")} ${stSum.optString("Type")} ${stSum.optString("Miner")} $verResp".lowercase()
        if (listOf("avalon", "canaan", "ava0", "ava1", "q90", "a10", "a11", "a12", "a13", "a14", "a15", "nano").any { txt.contains(it) }) return true
        if (st.has("AVA0") || st.has("MM Version") || st.has("DNA")) return true
        return false
    }

    private fun extraerAvalon(ip: String, stSum: JSONObject, subnet: String): JSONObject {
        val ahora = System.currentTimeMillis() / 1000L
        var est = cacheInfoEstatica[ip]

        val statsRaw = peticion4028(ip, "stats")
        val stAva = JSONObject()
        val statsArr = statsRaw?.optJSONArray("STATS")
        if (statsArr != null) {
            for (i in 0 until statsArr.length()) {
                val item = statsArr.optJSONObject(i) ?: continue
                val ks = item.keys()
                while (ks.hasNext()) { val k = ks.next(); stAva.put(k, item.opt(k)) }
                val ava0 = item.optJSONObject("AVA0")
                if (ava0 != null) {
                    val k0 = ava0.keys()
                    while (k0.hasNext()) { val k = k0.next(); stAva.put(k, ava0.opt(k)) }
                }
            }
        }

        val verRaw = peticion4028(ip, "version")
        var verStr = ""
        var minerStr = ""
        val vArr = verRaw?.optJSONArray("VERSION")
        if (vArr != null && vArr.length() > 0) {
            val vObj = vArr.optJSONObject(0)
            verStr = vObj?.optString("CGMiner", "") ?: vObj?.optString("API", "") ?: ""
            minerStr = vObj?.optString("Miner", "") ?: ""
        }

        if (est == null || necesitaRefrescoEstatica(est, ahora)) {
            var modCand = minerStr.ifEmpty { buscarLlave(stSum, listOf("Type", "Model", "Miner"), buscarLlave(stAva, listOf("Ver", "Type", "Model"), "Avalon Q90")).toString() }.trim()
            if (modCand.isEmpty() || modCand.lowercase() in listOf("canaan", "miner")) modCand = "Avalon Q90"
            if (!modCand.lowercase().contains("avalon")) modCand = "Avalon $modCand".trim()

            val dna = buscarLlave(stAva, listOf("DNA", "dna", "SN", "sn"), "AVA-${ip.replace(".", "")}").toString().trim()
            val fw = verStr.ifEmpty { buscarLlave(stAva, listOf("Ver", "Firmware Version", "CGMiner"), "Canaan Avalon Firmware").toString() }.trim()
            var mac = buscarLlave(stAva, listOf("MAC", "mac"), est?.get("mac") ?: "-").toString().trim()
            if (!macEsValida(mac)) mac = obtenerMacArpIp(ip).ifEmpty { "-" }
            val hostname = buscarLlave(stAva, listOf("hostname"), "Avalon${ip.substringAfterLast(".")}").toString().trim()

            est = mutableMapOf(
                "ts" to ahora, "marca" to "Avalon", "modelo" to modCand, "mac" to mac,
                "serial" to dna, "fw" to fw, "hostname" to hostname, "net_proto" to "Static",
                "netmask" to "255.255.255.0", "gateway" to "$subnet.1", "dns" to "8.8.8.8"
            )
            cacheInfoEstatica[ip] = est
        }

        val modeloStr = est["modelo"].toString()
        val pl = peticion4028(ip, "pools")?.optJSONArray("POOLS") ?: JSONArray()
        fun datosPool(idx: Int): List<Any> {
            val p = if (idx < pl.length()) pl.optJSONObject(idx) else null
            if (p != null) {
                val url = buscarLlave(p, listOf("URL", "url"), "").toString()
                val usr = buscarLlave(p, listOf("User", "user"), "").toString()
                val pas = buscarLlave(p, listOf("Pass", "pass"), "123").toString()
                val stP = buscarLlave(p, listOf("Status", "status"), if (url.isNotEmpty()) "Alive" else "Dead").toString()
                val acc = aEntero(buscarLlave(p, listOf("Accepted", "accepted"), 0))
                val rej = aEntero(buscarLlave(p, listOf("Rejected", "rejected"), 0))
                return listOf(url, usr, pas, stP, acc, rej)
            }
            return listOf("", "", "123", "Dead", 0, 0)
        }
        val p1 = datosPool(0); val p2 = datosPool(1); val p3 = datosPool(2)
        val (algoritmo, moneda) = detectarAlgoritmoYMoneda(modeloStr, p1[0].toString())

        val raw5s = buscarLlave(stSum, listOf("GHS 5s", "MHS 5s", "HS 5s", "rate_5s"), 0)
        val rawAvg = buscarLlave(stSum, listOf("GHS av", "MHS av", "HS av"), raw5s)
        val uOrig = if (stSum.has("GHS 5s") || stSum.has("GHS av")) "GHS" else "MHS"
        val (hr5s, unidadHr) = normalizarHashrateUniversal(raw5s, uOrig, algoritmo)
        var (hr30m, _) = normalizarHashrateUniversal(rawAvg, uOrig, algoritmo)
        if (hr30m == 0.0) hr30m = hr5s

        var cw = aFloat(buscarLlave(stSum, listOf("Power", "Power Limit"), buscarLlave(stAva, listOf("Power", "power"), 0)))
        if (cw < 100.0 && hr5s > 0.0) cw = hr5s * 32.0 else if (hr5s == 0.0) cw = 100.0

        val uptimeStr = formatearUptime(buscarLlave(stSum, listOf("Elapsed", "Uptime"), 0))
        val erroresHw = aEntero(buscarLlave(stSum, listOf("Hardware Errors"), 0))

        var tInlet = aEntero(buscarLlave(stAva, listOf("ITemp", "Temp_Inlet", "Inlet Temp"), 0))
        var tOutlet = aEntero(buscarLlave(stAva, listOf("OTemp", "Temp_Outlet", "Outlet Temp"), 0))
        var tChipMax = aEntero(buscarLlave(stAva, listOf("TMax", "Temp_Max", "Chip Temp Max"), 0))
        if (tChipMax >= 150) tChipMax = 0
        if (tInlet >= 120) tInlet = 0
        if (tOutlet >= 120) tOutlet = 0

        val tm = if (tChipMax > 0) tChipMax else (if (tOutlet > 0) tOutlet else aEntero(buscarLlave(stSum, listOf("Temperature"), 65)))
        val fan1 = aEntero(buscarLlave(stAva, listOf("Fan1", "fan1", "Fan Speed In", "Fan Speed"), buscarLlave(stSum, listOf("Fan Speed In", "Fan1"), 0)))
        val fan2 = aEntero(buscarLlave(stAva, listOf("Fan2", "fan2", "Fan Speed Out"), buscarLlave(stSum, listOf("Fan Speed Out", "Fan2"), 0)))

        val esAvalonHydro = listOf("hyd", "hydro", "water", "1566ha").any { modeloStr.lowercase().contains(it) }
        val fansStr = when {
            esAvalonHydro && tInlet > 0 && tOutlet > 0 -> "💧 Hydro (Entrada ${tInlet}°C / Salida ${tOutlet}°C · ΔT ${max(0, tOutlet - tInlet)}°C)"
            esAvalonHydro -> "💧 Hydro (Refrigeración Líquida Activa)"
            fan1 > 0 || fan2 > 0 -> "$fan1 / $fan2 RPM"
            else -> "Auto / Silencioso"
        }

        val cadenas = JSONArray()
        for (i in 0 until 3) {
            cadenas.put(JSONObject()
                .put("id", i + 1).put("temp_c", tm).put("temp_p", if (tOutlet > 0) tOutlet else max(0, tm - 8))
                .put("chips", 120).put("hw", if (erroresHw > 0) erroresHw / 3 else 0).put("freq", 450)
                .put("hr", if (hr5s > 0.0) round2(hr5s / 3.0) else 0.0))
        }

        return JSONObject()
            .put("ip", ip).put("marca", "Avalon").put("modelo", modeloStr)
            .put("algoritmo", algoritmo).put("moneda", moneda).put("unidad", unidadHr)
            .put("hashrate", hr5s).put("hashrate_30m", hr30m)
            .put("temp", tm).put("temp_amb", tInlet).put("consumo", safeRoundInt(cw)).put("errores", erroresHw)
            .put("fans", fansStr).put("mac", est["mac"]).put("serial", est["serial"]).put("firmware", est["fw"])
            .put("cadenas", cadenas).put("uptime", uptimeStr)
            .put("hostname", est["hostname"]).put("net_proto", est["net_proto"])
            .put("netmask", est["netmask"]).put("gateway", est["gateway"]).put("dns", est["dns"])
            .put("pool1", p1[0]).put("worker1", p1[1]).put("pass1", p1[2]).put("status1", p1[3]).put("acc1", p1[4]).put("rej1", p1[5])
            .put("pool2", p2[0]).put("worker2", p2[1]).put("pass2", p2[2]).put("status2", p2[3]).put("acc2", p2[4]).put("rej2", p2[5])
            .put("pool3", p3[0]).put("worker3", p3[1]).put("pass3", p3[2]).put("status3", p3[3]).put("acc3", p3[4]).put("rej3", p3[5])
            .put("cred_defecto", "root / root")
    }

    // ==================== EXTRACTOR FLUMINER / ALTCOINS / ASICS UNIVERSALES ====================
    private fun esFluminerOAltcoin(st: JSONObject, stSum: JSONObject, verResp: String): Boolean {
        val txt = "${st.optString("Type")} ${st.optString("Miner")} ${stSum.optString("Type")} ${stSum.optString("Miner")} $verResp".lowercase()
        return listOf("fluminer", "flux", "iceriver", "goldshell", "jasminer", "innosilicon", "desiwe", "elphapex").any { txt.contains(it) }
    }

    private fun extraerFluminerOGenerico(ip: String, st: JSONObject, stSum: JSONObject, subnet: String): JSONObject {
        val ahora = System.currentTimeMillis() / 1000L
        var est = cacheInfoEstatica[ip]

        val verRaw = peticion4028(ip, "version")
        var verStr = ""
        var minerStr = ""
        val vArr = verRaw?.optJSONArray("VERSION")
        if (vArr != null && vArr.length() > 0) {
            val vObj = vArr.optJSONObject(0)
            verStr = vObj?.optString("CGMiner", "") ?: vObj?.optString("API", "") ?: ""
            minerStr = vObj?.optString("Miner", "") ?: ""
        }

        val pl = peticion4028(ip, "pools")?.optJSONArray("POOLS") ?: JSONArray()
        fun datosPool(idx: Int): List<Any> {
            val p = if (idx < pl.length()) pl.optJSONObject(idx) else null
            if (p != null) {
                val url = buscarLlave(p, listOf("URL", "url"), "").toString()
                val usr = buscarLlave(p, listOf("User", "user"), "").toString()
                val pas = buscarLlave(p, listOf("Pass", "pass"), "123").toString()
                val stP = buscarLlave(p, listOf("Status", "status"), if (url.isNotEmpty()) "Alive" else "Dead").toString()
                val acc = aEntero(buscarLlave(p, listOf("Accepted", "accepted"), 0))
                val rej = aEntero(buscarLlave(p, listOf("Rejected", "rejected"), 0))
                return listOf(url, usr, pas, stP, acc, rej)
            }
            return listOf("", "", "123", "Dead", 0, 0)
        }
        val p1 = datosPool(0); val p2 = datosPool(1); val p3 = datosPool(2)

        val candTxt = "$minerStr ${buscarLlave(st, listOf("Type", "Model", "Miner"), "")} ${buscarLlave(stSum, listOf("Type", "Model"), "")} ${p1[0]}".lowercase()
        val marca = when {
            candTxt.contains("fluminer") || candTxt.contains("flux") -> "Fluminer"
            candTxt.contains("iceriver") || candTxt.contains("ks") -> "IceRiver"
            candTxt.contains("goldshell") -> "Goldshell"
            candTxt.contains("jasminer") -> "Jasminer"
            candTxt.contains("innosilicon") -> "Innosilicon"
            else -> "ASIC Universal"
        }

        if (est == null || necesitaRefrescoEstatica(est, ahora)) {
            val modDet = minerStr.ifEmpty { buscarLlave(st, listOf("Type", "Model", "Miner"), buscarLlave(stSum, listOf("Type", "Model"), "$marca ASIC")).toString() }.trim()
            val serial = buscarLlave(st, listOf("Serial", "sn", "DNA"), "${marca.take(3).uppercase()}-${ip.replace(".", "")}").toString().trim()
            val fw = verStr.ifEmpty { buscarLlave(st, listOf("Firmware Version", "CGMiner"), "$marca Firmware").toString() }.trim()
            var mac = buscarLlave(st, listOf("mac", "MAC"), est?.get("mac") ?: "-").toString().trim()
            if (!macEsValida(mac)) mac = obtenerMacArpIp(ip).ifEmpty { "-" }
            val hostname = buscarLlave(st, listOf("hostname"), "$marca${ip.substringAfterLast(".")}").toString().trim()

            est = mutableMapOf(
                "ts" to ahora, "marca" to marca, "modelo" to modDet, "mac" to mac,
                "serial" to serial, "fw" to fw, "hostname" to hostname, "net_proto" to "Static",
                "netmask" to "255.255.255.0", "gateway" to "$subnet.1", "dns" to "8.8.8.8"
            )
            cacheInfoEstatica[ip] = est
        }

        val modeloStr = est["modelo"].toString()
        val (algoritmo, moneda) = detectarAlgoritmoYMoneda(modeloStr, p1[0].toString())

        val raw5s = buscarLlave(stSum, listOf("HS 5s", "GHS 5s", "MHS 5s", "rate_5s", "KHS 5s"), buscarLlave(st, listOf("GHS 5s", "MHS 5s", "HS 5s"), 0))
        val rawAvg = buscarLlave(stSum, listOf("HS av", "GHS av", "MHS av", "rate_avg"), raw5s)
        var uOrig = "MHS"
        if (stSum.has("GHS 5s") || stSum.has("GHS av")) uOrig = "GHS"
        else if (stSum.has("THS 5s") || stSum.has("THS rt")) uOrig = "THS"
        else if (stSum.has("KHS 5s")) uOrig = "KHS"

        val (hr5s, unidadHr) = normalizarHashrateUniversal(raw5s, uOrig, algoritmo)
        var (hr30m, _) = normalizarHashrateUniversal(rawAvg, uOrig, algoritmo)
        if (hr30m == 0.0) hr30m = hr5s

        var cw = aFloat(buscarLlave(stSum, listOf("Power", "Power Limit"), buscarLlave(st, listOf("Power", "power"), 0)))
        if (cw < 50.0 && hr5s > 0.0) cw = hr5s * (if (unidadHr.contains("TH")) 30.0 else 1.2)

        val uptimeStr = formatearUptime(buscarLlave(stSum, listOf("Elapsed", "Uptime"), 0))
        val erroresHw = aEntero(buscarLlave(stSum, listOf("Hardware Errors"), 0))

        var tm = aEntero(buscarLlave(st, listOf("Temperature", "Chip Temp Max", "temp_max"), buscarLlave(stSum, listOf("Temperature", "Chip Temp Max"), 60)))
        if (tm >= 150) tm = 0
        var tAmb = aEntero(buscarLlave(st, listOf("Env Temp", "temp_pcb", "Inlet Temp"), 0))
        if (tAmb >= 120) tAmb = 0

        val fan1 = aEntero(buscarLlave(st, listOf("Fan Speed In", "Fan1", "fan1"), 0))
        val fan2 = aEntero(buscarLlave(st, listOf("Fan Speed Out", "Fan2", "fan2"), 0))
        val fansStr = if (fan1 > 0 || fan2 > 0) "$fan1 / $fan2 RPM" else "Auto / Normal"

        val cadenas = JSONArray()
        cadenas.put(JSONObject()
            .put("id", 1).put("temp_c", tm).put("temp_p", max(0, tm - 8))
            .put("chips", 60).put("hw", erroresHw).put("freq", 0).put("hr", hr5s))

        val (_, credUser, credPass) = determinarCredencialesDefecto(marca, modeloStr)

        return JSONObject()
            .put("ip", ip).put("marca", marca).put("modelo", modeloStr)
            .put("algoritmo", algoritmo).put("moneda", moneda).put("unidad", unidadHr)
            .put("hashrate", hr5s).put("hashrate_30m", hr30m)
            .put("temp", tm).put("temp_amb", tAmb).put("consumo", safeRoundInt(cw)).put("errores", erroresHw)
            .put("fans", fansStr).put("mac", est["mac"]).put("serial", est["serial"]).put("firmware", est["fw"])
            .put("cadenas", cadenas).put("uptime", uptimeStr)
            .put("hostname", est["hostname"]).put("net_proto", est["net_proto"])
            .put("netmask", est["netmask"]).put("gateway", est["gateway"]).put("dns", est["dns"])
            .put("pool1", p1[0]).put("worker1", p1[1]).put("pass1", p1[2]).put("status1", p1[3]).put("acc1", p1[4]).put("rej1", p1[5])
            .put("pool2", p2[0]).put("worker2", p2[1]).put("pass2", p2[2]).put("status2", p2[3]).put("acc2", p2[4]).put("rej2", p2[5])
            .put("pool3", p3[0]).put("worker3", p3[1]).put("pass3", p3[2]).put("status3", p3[3]).put("acc3", p3[4]).put("rej3", p3[5])
            .put("cred_defecto", "$credUser / $credPass")
    }

    // ==================== EXTRACTOR UNIVERSAL ====================
    private fun extraerTodo(ip: String, subnet: String): JSONObject? {
        val summary = peticion4028(ip, "summary")
        var stSum = JSONObject()
        val sumArr = summary?.optJSONArray("SUMMARY")
        if (sumArr != null && sumArr.length() > 0) {
            stSum = sumArr.optJSONObject(0) ?: JSONObject()
        }

        if (stSum.length() > 0 && esWhatsminer(JSONObject(), stSum, summary?.optString("STATUS", "") ?: "")) {
            return extraerWhatsminer(ip, stSum, subnet)
        }
        if (stSum.length() > 0 && esAvalon(JSONObject(), stSum, summary?.optString("STATUS", "") ?: "")) {
            return extraerAvalon(ip, stSum, subnet)
        }

        val stats = if (summary != null) peticion4028(ip, "stats") else null
        val st = JSONObject()
        val statsArr = stats?.optJSONArray("STATS")
        if (statsArr != null) {
            for (i in 0 until statsArr.length()) {
                val item = statsArr.optJSONObject(i) ?: continue
                val keys = item.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    st.put(k, item.opt(k))
                }
            }
        }

        if ((st.length() > 0 || stSum.length() > 0) && esWhatsminer(st, stSum, "")) {
            return extraerWhatsminer(ip, stSum, subnet)
        }
        if ((st.length() > 0 || stSum.length() > 0) && esAvalon(st, stSum, "")) {
            return extraerAvalon(ip, stSum, subnet)
        }
        if ((st.length() > 0 || stSum.length() > 0) && esFluminerOAltcoin(st, stSum, "")) {
            return extraerFluminerOGenerico(ip, st, stSum, subnet)
        }

        if (st.length() == 0) {
            val rawSt = peticionHttp(ip, "stats.cgi", timeoutMs = 4500)
            if (!rawSt.isNullOrEmpty()) {
                try {
                    val jSt = JSONObject(limpiarJson4028(rawSt))
                    val arr = jSt.optJSONArray("STATS")
                    if (arr != null && arr.length() > 0) {
                        for (i in 0 until arr.length()) {
                            val item = arr.optJSONObject(i) ?: continue
                            val ks = item.keys()
                            while (ks.hasNext()) { val k = ks.next(); st.put(k, item.opt(k)) }
                        }
                    } else {
                        val ks = jSt.keys()
                        while (ks.hasNext()) { val k = ks.next(); st.put(k, jSt.opt(k)) }
                    }
                } catch (_: Exception) {}
            }
        }
        if (stSum.length() == 0) {
            val rawSum = peticionHttp(ip, "summary.cgi", timeoutMs = 4500)
            if (!rawSum.isNullOrEmpty()) {
                try {
                    val jSum = JSONObject(limpiarJson4028(rawSum))
                    val arr = jSum.optJSONArray("SUMMARY")
                    stSum = if (arr != null && arr.length() > 0) arr.optJSONObject(0) ?: jSum else jSum
                } catch (_: Exception) {}
            }
        }
        if (st.length() == 0 && stSum.length() == 0) {
            val rawVn = peticionHttp(ip, "api/v1/summary", timeoutMs = 3500)
            if (!rawVn.isNullOrEmpty()) {
                try {
                    val jVn = JSONObject(limpiarJson4028(rawVn))
                    val minerVn = jVn.optJSONObject("miner") ?: jVn
                    val ks = minerVn.keys()
                    while (ks.hasNext()) {
                        val k = ks.next()
                        st.put(k, minerVn.opt(k))
                        stSum.put(k, minerVn.opt(k))
                    }
                } catch (_: Exception) {}
            }
        }

        if (st.length() == 0 && stSum.length() == 0) {
            return extraerRespaldoAntminerWeb(ip, subnet)
        }

        var modeloStr = buscarLlave(
            st, listOf("Type", "Miner", "Model", "minertype", "Description"),
            buscarLlave(stSum, listOf("Type", "Miner", "Description"), "")
        ).toString().trim()

        val ahora = System.currentTimeMillis() / 1000L
        var est = cacheInfoEstatica[ip]
        if (est == null || necesitaRefrescoEstatica(est, ahora)) {
            var mac = est?.get("mac")?.toString() ?: "-"
            var fw = est?.get("fw")?.toString() ?: "Desconocido"
            var hostname = est?.get("hostname")?.toString() ?: "Antminer${ip.substringAfterLast(".")}"
            var netProto = est?.get("net_proto")?.toString() ?: "Static"
            var netmask = est?.get("netmask")?.toString() ?: "255.255.255.0"
            var gateway = est?.get("gateway")?.toString() ?: "$subnet.1"
            var dns = est?.get("dns")?.toString() ?: "8.8.8.8"

            for (k in listOf("Firmware Version", "CompileTime", "version", "CGMiner", "SubVersion")) {
                val v = buscarLlave(st, listOf(k), "").toString().trim()
                if (v.isNotEmpty() && v.lowercase() != "release" && v.length > 1) {
                    fw = v; break
                }
            }

            val infoHttp = peticionHttp(ip, "get_system_info.cgi", timeoutMs = 4500)
            if (!infoHttp.isNullOrEmpty()) {
                try {
                    val jNet = JSONObject(infoHttp)
                    if (modeloStr.isEmpty() || modeloStr.lowercase() == "antminer") {
                        val mHttp = buscarLlave(jNet, listOf("minertype", "model", "type"), "").toString().trim()
                        if (mHttp.isNotEmpty()) modeloStr = mHttp
                    }
                    mac = buscarLlave(jNet, listOf("macaddr", "mac"), mac).toString().trim()
                    val fwCand = buscarLlave(jNet, listOf("system_filesystem_version", "file_system_version", "firmware_type", "CompileTime"), "").toString().trim()
                    if (fwCand.isNotEmpty() && fwCand.lowercase() != "release") fw = fwCand
                    hostname = buscarLlave(jNet, listOf("hostname", "ipHost"), hostname).toString().trim()
                    val pCand = buscarLlave(jNet, listOf("nettype", "conf_nettype", "ipPro"), "").toString().trim()
                    if (pCand.isNotEmpty()) netProto = if (pCand.lowercase().contains("dhcp") || pCand == "1") "DHCP" else "Static"
                    netmask = buscarLlave(jNet, listOf("netmask", "conf_netmask", "ipSub"), netmask).toString().trim()
                    gateway = buscarLlave(jNet, listOf("gateway", "conf_gateway", "ipGateway"), gateway).toString().trim()
                    dns = buscarLlave(jNet, listOf("dnsservers", "conf_dnsservers", "ipDns"), dns).toString().trim()
                } catch (_: Exception) {}
            }

            if (!macEsValida(mac)) {
                val macArp = obtenerMacArpIp(ip)
                if (macArp.isNotEmpty()) mac = macArp
            }

            est = mutableMapOf(
                "ts" to ahora, "marca" to "Antminer", "modelo" to modeloStr, "mac" to mac, "fw" to fw,
                "hostname" to hostname, "net_proto" to netProto, "netmask" to netmask, "gateway" to gateway, "dns" to dns
            )
            cacheInfoEstatica[ip] = est
        }

        if (modeloStr.isEmpty() && est["modelo"].toString().isNotEmpty()) modeloStr = est["modelo"].toString()

        val pl = peticion4028(ip, "pools")?.optJSONArray("POOLS") ?: JSONArray()
        fun datosPool(idx: Int): MutableList<Any> {
            val p = if (idx < pl.length()) pl.optJSONObject(idx) else null
            if (p != null) {
                val url = buscarLlave(p, listOf("URL", "url"), "").toString()
                val usr = buscarLlave(p, listOf("User", "user", "worker"), "").toString()
                val pas = buscarLlave(p, listOf("Pass", "pass", "password"), "123").toString()
                val stP = buscarLlave(p, listOf("Status", "status"), if (url.isNotEmpty()) "Alive" else "Dead").toString()
                val acc = aEntero(buscarLlave(p, listOf("Accepted", "accepted", "accept"), 0))
                val rej = aEntero(buscarLlave(p, listOf("Rejected", "rejected", "reject"), 0))
                return mutableListOf(url, usr, pas, stP, acc, rej)
            }
            return mutableListOf("", "", "123", "Dead", 0, 0)
        }
        val p1 = datosPool(0); val p2 = datosPool(1); val p3 = datosPool(2)
        if (((p1[4] as Int) + (p2[4] as Int) + (p3[4] as Int)) == 0) {
            p1[4] = aEntero(buscarLlave(stSum, listOf("Accepted", "accepted"), 0))
            p1[5] = aEntero(buscarLlave(stSum, listOf("Rejected", "rejected"), 0))
        }

        var raw5s = buscarLlave(st, listOf("GHS 5s", "rate_5s"), buscarLlave(stSum, listOf("GHS 5s", "HS 5s"), null))
        var uDetectada = "GHS"
        if (raw5s == null) {
            raw5s = buscarLlave(stSum, listOf("THS 5s", "THS rt"), null)
            if (raw5s != null) uDetectada = "THS"
        }
        if (raw5s == null) {
            raw5s = buscarLlave(stSum, listOf("MHS 5s", "MHS av"), 0)
            if (aFloat(raw5s) > 0.0) uDetectada = "MHS"
        }
        val rawAvg = buscarLlave(st, listOf("GHS av", "rate_avg", "rate_30m"), buscarLlave(stSum, listOf("GHS av", "THS av", "MHS av"), raw5s))

        val valTest = aFloat(raw5s)
        if (modeloStr.isEmpty() || listOf("antminer", "bmminer", "cgminer").contains(modeloStr.lowercase())) {
            modeloStr = when {
                valTest > 380000.0 || (uDetectada == "THS" && valTest > 380.0) -> "Antminer S23 Hyd"
                valTest > 280000.0 || (uDetectada == "THS" && valTest > 280.0) -> "Antminer S23"
                valTest > 180000.0 || (uDetectada == "THS" && valTest > 180.0) -> "Antminer S21+"
                valTest > 130000.0 || (uDetectada == "THS" && valTest > 130.0) -> "Antminer S19 XP"
                valTest > 100000.0 || (uDetectada == "THS" && valTest > 100.0) -> "Antminer S19k Pro"
                uDetectada != "THS" && valTest in 400.0..1100.0 -> "Antminer Z15 Pro"
                else -> "Antminer S19"
            }
        }

        val (algoritmo, moneda) = detectarAlgoritmoYMoneda(modeloStr, p1[0].toString())
        val (hr5s, unidadHr) = normalizarHashrateUniversal(raw5s, uDetectada, algoritmo)
        var (hr30m, _) = normalizarHashrateUniversal(rawAvg, uDetectada, algoritmo)
        if (hr30m == 0.0) hr30m = hr5s

        val ml = modeloStr.lowercase()
        val (chipsDef, efi) = estimarSpecsAntminer(ml)

        var cw = aFloat(buscarLlave(st, listOf("watt", "power", "chain_power", "power_consumption", "psu_power"), buscarLlave(stSum, listOf("Power", "watt", "Power Consumption"), 0)))
        if (cw < 100.0 && hr5s > 0.0) cw = hr5s * efi else if (hr5s == 0.0) cw = 120.0

        val uptimeStr = formatearUptime(buscarLlave(st, listOf("Elapsed", "uptime"), buscarLlave(stSum, listOf("Elapsed", "uptime"), 0)))
        val erroresHw = aEntero(buscarLlave(st, listOf("Hardware Errors", "Device Hardware Errors", "hw_errors"), buscarLlave(stSum, listOf("Hardware Errors"), 0)))
        val freqGlobal = aEntero(buscarLlave(st, listOf("frequency", "freq_avg", "freq", "total_freqavg"), 0))

        val ambCandidates = mutableListOf<Int>()
        val pcbCandidates = mutableListOf<Int>()
        val stKeys = st.keys()
        while (stKeys.hasNext()) {
            val k = stKeys.next()
            val kl = k.lowercase()
            if (listOf("ambient", "env_temp", "temp_in", "inlet", "water_in", "liquid_in").any { kl.contains(it) }) {
                val va = aEnteroMin(st.opt(k))
                if (va in 10..60) ambCandidates.add(va)
            } else if (listOf("temp_pic", "temp_pcb").any { kl.contains(it) }) {
                val nums = extraerNumeros(st.opt(k)).filter { it in 10..60 }
                if (nums.isNotEmpty()) pcbCandidates.add(nums.min())
            }
        }

        val cadenas = mutableListOf<JSONObject>()
        val tempsMax = mutableListOf<Int>()

        val sChains = st.optJSONArray("chain")
        if (sChains != null && sChains.length() > 0) {
            for (idx in 0 until sChains.length()) {
                val ch = sChains.optJSONObject(idx) ?: continue
                val tChip = aEntero(buscarLlave(ch, listOf("temp2", "temp_chip", "temp_max"), 0))
                val rawPcb = buscarLlave(ch, listOf("temp", "temp_pcb", "temp_pic", "temp_water"), 0)
                var tPcb = aEntero(rawPcb)
                if (tPcb == 0 && tChip > 0) tPcb = max(0, tChip - 5)

                val rawAmbCh = buscarLlave(ch, listOf("ambientemp", "ambient_temp", "env_temp", "temp_in", "water_in"), null)
                if (rawAmbCh != null) {
                    val vac = aEnteroMin(rawAmbCh)
                    if (vac in 10..58) ambCandidates.add(vac)
                } else {
                    val numsPcb = extraerNumeros(rawPcb).filter { it in 10..58 }
                    if (numsPcb.size >= 2) {
                        ambCandidates.add(numsPcb.min())
                    } else if (numsPcb.size == 1 && tChip > 0 && numsPcb.first() <= tChip - 6) {
                        pcbCandidates.add(numsPcb.first())
                    }
                }

                var chipsNum = aEntero(buscarLlave(ch, listOf("asic_num", "chipNum", "acn", "chips", "asic"), 0))
                val hwNum = aEntero(buscarLlave(ch, listOf("hw", "hwNum", "hw_errors"), 0))
                val freqNum = aEntero(buscarLlave(ch, listOf("freq_avg", "freq", "frequency"), freqGlobal))
                val rateRaw = aFloat(buscarLlave(ch, listOf("rate_real", "rate", "rate_ideal"), 0))
                val (hrChain, _) = normalizarHashrateUniversal(rateRaw, uDetectada, algoritmo)

                if (tChip > 0 || tPcb > 0 || chipsNum > 0 || hrChain > 0.0) {
                    if (chipsNum == 0 && (tChip > 0 || hrChain > 0.0)) chipsNum = chipsDef
                    cadenas.add(JSONObject()
                        .put("id", cadenas.size).put("temp_c", tChip).put("temp_p", tPcb)
                        .put("chips", chipsNum).put("hw", hwNum).put("freq", freqNum).put("hr", hrChain))
                    if (tChip > 0) tempsMax.add(tChip)
                }
            }
        }

        if (cadenas.isEmpty()) {
            for (i in 1..9) {
                val tc = buscarLlave(st, listOf("temp2_$i", "temp3_$i", "temp_chip_$i", "temp_chip$i", "temp_max_$i"))
                val tp = buscarLlave(st, listOf("temp_$i", "temp1_$i", "temp_pcb_$i", "temp_pcb$i", "temp_pic_$i", "temp_pic$i"))
                val acn = buscarLlave(st, listOf("chain_acn$i", "chain acn$i", "acn$i", "acn_$i", "chain_acs$i", "chain acs$i"))
                val hwC = buscarLlave(st, listOf("chain_hw$i", "chain hw$i", "hw$i", "hw_$i"))
                val rtC = buscarLlave(st, listOf("chain_rate$i", "chain rate$i", "rate$i", "rate_$i"))
                val fqC = buscarLlave(st, listOf("freq_avg$i", "freq$i", "freq_$i", "chain_freq$i"), freqGlobal)

                val tChip = aEntero(tc)
                var tPcb = aEntero(tp)

                for (rawT in listOf(tp, st.opt("temp1_$i"), st.opt("temp_in_$i"), st.opt("temp_in$i"), st.opt("ambientemp_$i"), st.opt("temp_pic$i"), st.opt("temp_pcb$i"))) {
                    if (rawT != null) {
                        val numsT = extraerNumeros(rawT).filter { it in 10..58 }
                        if (numsT.size >= 2) {
                            ambCandidates.add(numsT.min())
                        } else if (numsT.size == 1 && tChip > 0 && numsT.first() <= tChip - 6) {
                            pcbCandidates.add(numsT.first())
                        }
                    }
                }

                var chipsNum = aEntero(acn)
                val hwNum = aEntero(hwC)
                val freqNum = aEntero(fqC)
                val (hrChain, _) = normalizarHashrateUniversal(rtC, uDetectada, algoritmo)

                if (tChip > 0 || tPcb > 0 || chipsNum > 0 || hrChain > 0.0) {
                    if (tPcb == 0 && tChip > 0) tPcb = max(0, tChip - 5)
                    if (chipsNum == 0 && (tChip > 0 || hrChain > 0.0)) chipsNum = chipsDef
                    cadenas.add(JSONObject()
                        .put("id", cadenas.size).put("temp_c", tChip).put("temp_p", tPcb)
                        .put("chips", chipsNum).put("hw", hwNum).put("freq", freqNum).put("hr", hrChain))
                    if (tChip > 0) tempsMax.add(tChip)
                }
            }
        }

        if (cadenas.isEmpty()) {
            val tFb = aEntero(st.opt("temp_max") ?: 65)
            val numPlacas = if (ml.contains("z15") || ml.contains("l7") || ml.contains("l9")) 4 else 3
            val hrDiv = round2(hr5s / numPlacas.toDouble())
            for (pIdx in 0 until numPlacas) {
                cadenas.add(JSONObject()
                    .put("id", pIdx).put("temp_c", tFb).put("temp_p", max(0, tFb - 5))
                    .put("chips", chipsDef).put("hw", 0).put("freq", freqGlobal).put("hr", hrDiv))
            }
            tempsMax.add(tFb)
        }

        val sumaHw = cadenas.sumOf { it.optInt("hw", 0) }
        if (sumaHw == 0 && erroresHw > 0 && cadenas.isNotEmpty()) cadenas[0].put("hw", erroresHw)
        for (c in cadenas) {
            if (c.optDouble("hr", 0.0) == 0.0 && hr5s > 0.0) {
                c.put("hr", round2(hr5s / cadenas.size.toDouble()))
            }
        }

        val cadenasArr = JSONArray()
        for (c in cadenas) cadenasArr.put(c)

        val tm = tempsMax.maxOrNull() ?: 65
        val tempAmb = ambCandidates.minOrNull() ?: pcbCandidates.minOrNull() ?: 0

        val fans = listOf("fan1", "fan2", "fan3", "fan4")
            .mapNotNull { st.opt(it)?.toString() }
            .filter { aEntero(it) > 0 }
        val esHydro = ml.contains("hyd") || ml.contains("hydro") || ml.contains("water") || ml.contains("m33") || ml.contains("m53") || ml.contains("m63") || ml.contains("1566ha")
        val fansStr = when {
            fans.isNotEmpty() && !esHydro -> fans.joinToString(" / ") + " RPM"
            esHydro || (fans.isEmpty() && hr5s > 0.0) -> {
                if (tempAmb > 0) "💧 Hydro (Entrada ${tempAmb}°C / Salida ${max(tempAmb + 5, tm - 12)}°C)"
                else "💧 Hydro (Refrigeración Líquida Activa)"
            }
            else -> "0 / 0 RPM"
        }

        val (fwTipo, perfilOc) = detectarFwCustom(est["fw"].toString(), st, stSum)

        return JSONObject()
            .put("ip", ip).put("marca", "Antminer").put("modelo", modeloStr)
            .put("algoritmo", algoritmo).put("moneda", moneda).put("unidad", unidadHr)
            .put("hashrate", hr5s).put("hashrate_30m", hr30m)
            .put("temp", tm).put("temp_amb", tempAmb).put("consumo", safeRoundInt(cw)).put("errores", erroresHw)
            .put("fans", fansStr).put("mac", est["mac"]).put("serial", st.optString("Hash Board SN", "SN-${ip.replace(".", "")}"))
            .put("firmware", est["fw"]).put("fw_tipo", fwTipo).put("perfil_oc", perfilOc)
            .put("cadenas", cadenasArr).put("uptime", uptimeStr)
            .put("hostname", est["hostname"]).put("net_proto", est["net_proto"])
            .put("netmask", est["netmask"]).put("gateway", est["gateway"]).put("dns", est["dns"])
            .put("pool1", p1[0]).put("worker1", p1[1]).put("pass1", p1[2]).put("status1", p1[3]).put("acc1", p1[4]).put("rej1", p1[5])
            .put("pool2", p2[0]).put("worker2", p2[1]).put("pass2", p2[2]).put("status2", p2[3]).put("acc2", p2[4]).put("rej2", p2[5])
            .put("pool3", p3[0]).put("worker3", p3[1]).put("pass3", p3[2]).put("status3", p3[3]).put("acc3", p3[4]).put("rej3", p3[5])
            .put("cred_defecto", "root / root")
    }

    private fun estimarSpecsAntminer(ml: String): Pair<Int, Double> = when {
        ml.contains("z15") -> 3 to 3.31
        ml.contains("l9") -> 120 to 210.0
        ml.contains("l7") -> 120 to 360.0
        ml.contains("ks5") -> 92 to 150.0
        ml.contains("ks3") -> 92 to 340.0
        ml.contains("s23") -> 108 to (if (ml.contains("hyd")) 11.5 else 13.5)
        ml.contains("s21") -> 108 to (if (ml.contains("hyd")) 16.0 else 16.5)
        ml.contains("s19k") -> 77 to 23.0
        ml.contains("xp") -> 110 to (if (ml.contains("hyd")) 20.8 else 21.5)
        ml.contains("s19") -> 114 to 29.5
        else -> 114 to 17.5
    }

    /**
     * Respaldo cuando el socket API :4028 y stats.cgi/pools.cgi de bmminer quedan colgados
     * pero el servidor web HTTP del Antminer (get_system_info.cgi, get_miner_conf.cgi, log.cgi) sigue activo.
     */
    private fun extraerRespaldoAntminerWeb(ip: String, subnet: String): JSONObject? {
        if (!puertoTcpAbierto(ip, 80, 650)) return null
        val infoHttp = peticionHttp(ip, "get_system_info.cgi", timeoutMs = 2500) ?: return null
        val jSys = try { JSONObject(infoHttp) } catch (_: Exception) { return null }

        val modeloStr = buscarLlave(jSys, listOf("minertype", "model", "type"), "").toString().trim()
        var mac = buscarLlave(jSys, listOf("macaddr", "mac"), "-").toString().trim()
        if (modeloStr.isEmpty() && !macEsValida(mac)) return null
        val modLow = modeloStr.lowercase()
        val fw = buscarLlave(
            jSys,
            listOf("system_filesystem_version", "file_system_version", "firmware_type", "CompileTime"),
            "Desconocido"
        ).toString().trim().ifEmpty { "Desconocido" }
        val hostname = buscarLlave(jSys, listOf("hostname", "ipHost"), "Antminer${ip.substringAfterLast(".")}").toString().trim()
        val pCand = buscarLlave(jSys, listOf("nettype", "conf_nettype", "ipPro"), "").toString().trim()
        val netProto = if (pCand.lowercase().contains("dhcp") || pCand == "1") "DHCP" else "Static"
        val netmask = buscarLlave(jSys, listOf("netmask", "conf_netmask", "ipSub"), "255.255.255.0").toString().trim()
        val gateway = buscarLlave(jSys, listOf("gateway", "conf_gateway", "ipGateway"), "$subnet.1").toString().trim().ifEmpty { "$subnet.1" }
        val dns = buscarLlave(jSys, listOf("dnsservers", "conf_dnsservers", "ipDns"), "8.8.8.8").toString().trim().ifEmpty { "8.8.8.8" }
        if (!macEsValida(mac)) {
            val macArp = obtenerMacArpIp(ip)
            if (macArp.isNotEmpty()) mac = macArp
        }

        val poolsList = MutableList(3) { mutableListOf("", "", "123", "Dead", 0, 0) }
        var modoSleep = false
        val rawConf = peticionHttp(ip, "get_miner_conf.cgi", timeoutMs = 2500)
        if (!rawConf.isNullOrEmpty()) {
            try {
                val jConf = JSONObject(rawConf)
                val wm = buscarLlave(jConf, listOf("bitmain-work-mode", "miner-mode"), "0").toString().trim()
                modoSleep = (wm == "1")
                val arrP = jConf.optJSONArray("pools")
                if (arrP != null) {
                    for (idx in 0 until minOf(3, arrP.length())) {
                        val pObj = arrP.optJSONObject(idx) ?: continue
                        val u = pObj.optString("url", "").trim()
                        val w = pObj.optString("user", "").trim()
                        val pw = pObj.optString("pass", "123").trim().ifEmpty { "123" }
                        poolsList[idx] = mutableListOf(u, w, pw, if (u.isNotEmpty()) "Alive" else "Dead", 0, 0)
                    }
                }
            } catch (_: Exception) {}
        }

        val modFinal = modeloStr.ifEmpty { "Antminer" }
        val (algoritmo, moneda) = detectarAlgoritmoYMoneda(modFinal, poolsList[0][0].toString())

        var hrLog = 0.0
        var unidadHr = when (algoritmo) {
            "Equihash" -> "kSol/s"
            "Scrypt", "kHeavyHash", "Blake3", "X11" -> "GH/s"
            else -> "TH/s"
        }
        if (!modoSleep) {
            val rawLog = peticionHttp(ip, "log.cgi", timeoutMs = 3000)
            if (!rawLog.isNullOrEmpty()) {
                val tailLog = if (rawLog.length > 16000) rawLog.takeLast(16000) else rawLog
                val matchRate = Regex("""(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2})\s+30m avg rate is ([\d.]+)""")
                    .findAll(tailLog)
                    .lastOrNull()
                if (matchRate != null) {
                    val tsStr = matchRate.groupValues[1]
                    val rateGh = matchRate.groupValues[2].toDoubleOrNull() ?: 0.0
                    val trailing = tailLog.substring(matchRate.range.last).lowercase()
                    val detenidoDespues = listOf("stop_mining", "power_off", "bmminer exit", "fatal").any { trailing.contains(it) }
                    val reciente = try {
                        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                            timeZone = java.util.TimeZone.getTimeZone("UTC")
                        }
                        val parsedMs = df.parse(tsStr)?.time ?: 0L
                        parsedMs > 0L && abs(System.currentTimeMillis() - parsedMs) <= 54_000_000L
                    } catch (_: Exception) { true }
                    if (rateGh > 0.0 && !detenidoDespues && reciente) {
                        val norm = normalizarHashrateUniversal(rateGh, "GHS", algoritmo)
                        hrLog = norm.first
                        unidadHr = norm.second
                    }
                }
            }
        }

        val (_, efi) = estimarSpecsAntminer(modLow)
        val cw = if (hrLog > 0.0) hrLog * efi else 120.0
        val esHydro = modLow.contains("hyd") || modLow.contains("hydro") || modLow.contains("water") ||
            modLow.contains("m33") || modLow.contains("m53") || modLow.contains("m63") || modLow.contains("1566ha")
        val fansStr = when {
            modoSleep -> "Modo Reposo"
            esHydro -> "💧 Hydro (API 4028 colgada)"
            else -> "API 4028 colgada"
        }
        val uptimeStr = if (modoSleep) "Modo Reposo" else "API 4028 colgada (Web activa)"

        return JSONObject()
            .put("ip", ip).put("marca", "Antminer").put("modelo", modFinal)
            .put("algoritmo", algoritmo).put("moneda", moneda).put("unidad", unidadHr)
            .put("hashrate", hrLog).put("hashrate_30m", hrLog)
            .put("temp", 0).put("temp_amb", 0).put("consumo", safeRoundInt(cw)).put("errores", 0)
            .put("fans", fansStr).put("mac", mac).put("serial", "SN-${ip.replace(".", "")}")
            .put("firmware", fw).put("cadenas", JSONArray()).put("uptime", uptimeStr)
            .put("hostname", hostname).put("net_proto", netProto)
            .put("netmask", netmask).put("gateway", gateway).put("dns", dns)
            .put("pool1", poolsList[0][0]).put("worker1", poolsList[0][1]).put("pass1", poolsList[0][2]).put("status1", poolsList[0][3]).put("acc1", 0).put("rej1", 0)
            .put("pool2", poolsList[1][0]).put("worker2", poolsList[1][1]).put("pass2", poolsList[1][2]).put("status2", poolsList[1][3]).put("acc2", 0).put("rej2", 0)
            .put("pool3", poolsList[2][0]).put("worker3", poolsList[2][1]).put("pass3", poolsList[2][2]).put("status3", poolsList[2][3]).put("acc3", 0).put("rej3", 0)
            .put("cred_defecto", "root / root")
    }

    // ==================== ESCANEO EXCLUSIVO DE ASICs ====================
    private fun puertoTcpAbierto(ip: String, puerto: Int, timeoutMs: Int, lanNet: Network? = currentLanNetwork): Boolean {
        return try {
            NetworkHelper.crearSocketLan(lanNet).use { s ->
                s.connect(InetSocketAddress(ip, puerto), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun adivinarMarcaDesdeTexto(txt: String): String {
        val low = txt.lowercase()
        return when {
            low.contains("whatsminer") || low.contains("btminer") || low.contains("microbt") -> "WhatsMiner"
            low.contains("avalon") || low.contains("canaan") -> "Avalon"
            low.contains("iceriver") -> "IceRiver"
            low.contains("goldshell") -> "Goldshell"
            low.contains("fluminer") -> "Fluminer"
            low.contains("jasminer") -> "Jasminer"
            low.contains("braiins") || low.contains("vnish") || low.contains("luxos") || low.contains("antminer") || low.contains("bitmain") || low.contains("bmminer") || low.contains("cgminer") -> "Antminer"
            else -> "ASIC"
        }
    }

    private suspend fun escanearRed(
        subnet: String,
        extraSubnets: List<String> = emptyList(),
        forzarTodos: Boolean = false,
        lanNet: Network? = null
    ): List<String> = scanMutex.withLock {
        val lanInfoNow = NetworkHelper.obtenerInfoLan(this@AgentService)
        val lanUse = lanNet ?: lanInfoNow.lanNetwork
        currentLanNetwork = lanUse
        val encontradas = mutableSetOf<String>()
        encontradas.addAll(asicsConfirmados)

        val ahoraMs = System.currentTimeMillis()
        if (forzarTodos) cacheNoAsic.clear()

        val subPrincipal = (lanInfoNow.subred24 ?: subnet).trim().ifEmpty { subnet }
        val bloques = (listOf(subPrincipal) + extraSubnets + listOf(subnet)).map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(8)
        val arpActivas = mutableSetOf<String>()
        try {
            val fArp = File("/proc/net/arp")
            if (fArp.exists() && fArp.canRead()) {
                fArp.readLines().drop(1).forEach { line ->
                    val parts = line.trim().split(Regex("\\s+"))
                    if (parts.size >= 4 && macEsValida(parts[3])) {
                        arpActivas.add(parts[0].trim())
                    }
                }
            }
        } catch (_: Exception) {}

        val cacheTtlMs = if (fallosPorIp.values.any { it >= 2 }) 300_000L else 900_000L
        val ipsRestantes = bloques.flatMap { sub -> (1..254).map { "$sub.$it" } }.filter { ip ->
            if (asicsConfirmados.contains(ip)) return@filter false
            if (!forzarTodos && ip !in arpActivas) {
                val tsNo = cacheNoAsic[ip]
                if (tsNo != null && (ahoraMs - tsNo) < cacheTtlMs) return@filter false
            }
            true
        }.sortedBy { if (it in arpActivas) 0 else 1 }
        val esAntiguo = NetworkHelper.esHardwareAntiguo(this@AgentService)
        val scanSem = Semaphore(if (esAntiguo) 20 else 28)
        val probadasCount = AtomicInteger(0)
        AgentKeepAlive.registrarLatido(this@AgentService)

        val marcasKw = listOf("antminer", "bitmain", "whatsminer", "avalon", "vnish", "braiins", "luxos", "cgminer", "bmminer", "iceriver", "goldshell", "jasminer", "fluminer")
        val teleKw = listOf("stats", "summary", "minertype", "miner_count", "antminer", "cgminer", "bmminer", "whatsminer", "btminer", "avalon", "vnish", "braiins", "hr_realtime", "hashrate")

        for (lote in ipsRestantes.chunked(64)) {
            val probadas = coroutineScope {
                lote.map { ip ->
                    async(Dispatchers.IO) {
                        scanSem.withPermit {
                            try {
                                val (p4028Ok, p80Ok) = coroutineScope {
                                    val d4028 = async { puertoTcpAbierto(ip, 4028, 650, lanUse) }
                                    val d80 = async { puertoTcpAbierto(ip, 80, 650, lanUse) }
                                    Pair(d4028.await(), d80.await())
                                }

                                var esAsic = p4028Ok
                                if (!esAsic && p80Ok) {
                                    var cProbe: HttpURLConnection? = null
                                    var codeP = -1
                                    var wwwL = ""
                                    var bodyProbe = ""
                                    try {
                                        cProbe = NetworkHelper.abrirConexionHttpLan(lanUse, URL("http://$ip/cgi-bin/stats.cgi")).apply {
                                            requestMethod = "GET"
                                            connectTimeout = 900
                                            readTimeout = 1300
                                            setRequestProperty("User-Agent", "Mozilla/5.0")
                                        }
                                        codeP = cProbe.responseCode
                                        wwwL = (cProbe.getHeaderField("WWW-Authenticate") ?: "").lowercase()
                                        if (marcasKw.any { wwwL.contains(it) }) {
                                            esAsic = true
                                        } else if (codeP == 200) {
                                            bodyProbe = cProbe.inputStream.bufferedReader().readText().take(1500).lowercase()
                                            if (teleKw.any { bodyProbe.contains(it) } || marcasKw.any { bodyProbe.contains(it) }) {
                                                esAsic = true
                                            }
                                        }
                                    } catch (_: Exception) {
                                    } finally {
                                        try { cProbe?.disconnect() } catch (_: Exception) {}
                                    }
                                    if (!esAsic) {
                                        val epsExtra = if (codeP == 401) {
                                            listOf("get_system_info.cgi", "stats.cgi", "summary.cgi", "api/v1/info", "api/v1/summary")
                                        } else {
                                            listOf("get_system_info.cgi", "summary.cgi", "api/v1/info", "api/v1/summary")
                                        }
                                        for (epW in epsExtra) {
                                            val cgi = peticionHttp(ip, epW, timeoutMs = 1500)
                                            if (!cgi.isNullOrEmpty()) {
                                                val cl = cgi.lowercase()
                                                if (teleKw.any { cl.contains(it) } || marcasKw.any { cl.contains(it) }) {
                                                    esAsic = true
                                                    asicsConAuthPendiente.remove(ip)
                                                    break
                                                }
                                            }
                                        }
                                        if (!esAsic && codeP == 401) {
                                            var cSys: HttpURLConnection? = null
                                            var cFake: HttpURLConnection? = null
                                            try {
                                                cSys = NetworkHelper.abrirConexionHttpLan(lanUse, URL("http://$ip/cgi-bin/get_system_info.cgi")).apply {
                                                    requestMethod = "GET"
                                                    connectTimeout = 800
                                                    readTimeout = 1100
                                                    setRequestProperty("User-Agent", "Mozilla/5.0")
                                                }
                                                val codeSys = cSys.responseCode
                                                val wwwSys = (cSys.getHeaderField("WWW-Authenticate") ?: "").lowercase()
                                                if (marcasKw.any { wwwL.contains(it) || wwwSys.contains(it) }) {
                                                    esAsic = true
                                                } else if (codeSys == 401 && wwwSys.contains("digest")) {
                                                    esAsic = true
                                                } else if (codeSys == 401) {
                                                    // Evitar falsos positivos de routers/cámaras que devuelven 401 a cualquier URL
                                                    cFake = NetworkHelper.abrirConexionHttpLan(lanUse, URL("http://$ip/cgi-bin/emg_probe_404_check.cgi")).apply {
                                                        requestMethod = "GET"
                                                        connectTimeout = 700
                                                        readTimeout = 900
                                                    }
                                                    val codeFake = cFake.responseCode
                                                    if (codeFake == 404) {
                                                        esAsic = true
                                                    }
                                                }
                                                if (esAsic) {
                                                    asicsConAuthPendiente[ip] = adivinarMarcaDesdeTexto("$wwwL $wwwSys").let { if (it == "ASIC") "Antminer" else it }
                                                }
                                            } catch (_: Exception) {
                                            } finally {
                                                try { cSys?.disconnect() } catch (_: Exception) {}
                                                try { cFake?.disconnect() } catch (_: Exception) {}
                                            }
                                        }
                                    }
                                    if (!esAsic) {
                                        cacheNoAsic[ip] = System.currentTimeMillis()
                                    }
                                } else if (!esAsic && (ip in arpActivas || forzarTodos) && puertoTcpAbierto(ip, 443, 450, lanUse)) {
                                    // Algunos firmwares (WhatsMiner M50/M60, Vnish, Braiins) exponen HTTPS 443 si 4028/80 están cerrados
                                    val probe443 = probeHttpsAsic(ip, lanUse)
                                    if (probe443 != null) {
                                        esAsic = true
                                        asicsConAuthPendiente[ip] = probe443
                                    } else if (ip in arpActivas) {
                                        cacheNoAsic[ip] = System.currentTimeMillis() - (cacheTtlMs / 2)
                                    }
                                }

                                if (esAsic && !p4028Ok && p80Ok && !asicsConAuthPendiente.containsKey(ip)) {
                                    // Registrar respaldo mínimo en caso de 401 si luego falla autenticación en extraerTodo
                                    asicsConAuthPendiente.putIfAbsent(ip, "Antminer")
                                } else if (!esAsic) {
                                    asicsConAuthPendiente.remove(ip)
                                }

                                if (probadasCount.incrementAndGet() % 64 == 0) {
                                    AgentKeepAlive.registrarLatido(this@AgentService)
                                }
                                if (esAsic) ip else null
                            } catch (_: Exception) { null }
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            encontradas.addAll(probadas)
            delay(15L)
        }
        AgentKeepAlive.registrarLatido(this@AgentService)

        encontradas.toList()
    }

    // ==================== COMANDOS REMOTOS COMPLETOS ====================
    private fun actualizarConfigSegura(ipDest: String, nuevosCampos: JSONObject) {
        val confActual = try {
            val raw = peticionHttp(ipDest, "get_miner_conf.cgi", "GET", timeoutMs = 8000)
            if (!raw.isNullOrEmpty()) JSONObject(raw) else JSONObject()
        } catch (_: Exception) { JSONObject() }

        val ks = nuevosCampos.keys()
        while (ks.hasNext()) {
            val k = ks.next()
            confActual.put(k, nuevosCampos.opt(k))
        }
        peticionHttp(ipDest, "set_miner_conf.cgi", "POST", payloadJson = confActual, timeoutMs = 12000)
    }

    private fun detectarFwCustom(fwStr: String, st: JSONObject, stSum: JSONObject): Pair<String, String> {
        val texto = "${fwStr} ${st.optString("Type")} ${st.optString("Description")} ${stSum.optString("Description")}".lowercase()
        val fwTipo = when {
            texto.contains("vnish") || texto.contains("anthill") -> "Vnish"
            texto.contains("braiins") || texto.contains("bosminer") || texto.contains("bos+") -> "Braiins OS"
            texto.contains("luxos") || texto.contains("luxminer") -> "LuxOS"
            texto.contains("hiveon") || texto.contains("hiveos") -> "Hiveon"
            else -> "Stock"
        }
        var perfil = ""
        for (k in listOf("preset", "profile", "power_target", "power_limit", "bos_mode", "work_mode")) {
            val v = buscarLlave(st, listOf(k), buscarLlave(stSum, listOf(k), null))
            if (v != null && v.toString().trim().isNotEmpty()) {
                perfil = v.toString().trim().take(45)
                break
            }
        }
        if (perfil.isEmpty() && fwTipo != "Stock") perfil = "Auto-Tuning"
        return Pair(fwTipo, perfil)
    }

    private fun probeHttpsAsic(ip: String, lanUse: Network?): String? {
        if (!NetworkHelper.esIpPrivada(ip)) return null
        val marcasKw = listOf("antminer", "bitmain", "whatsminer", "avalon", "vnish", "braiins", "luxos", "cgminer", "bmminer", "iceriver", "goldshell")
        val trustAll = arrayOf<javax.net.ssl.TrustManager>(object : javax.net.ssl.X509TrustManager {
            override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = arrayOf()
        })
        return try {
            val sc = javax.net.ssl.SSLContext.getInstance("TLS")
            sc.init(null, trustAll, java.security.SecureRandom())
            for (ep in listOf("/api/v1/info", "/cgi-bin/stats.cgi")) {
                var conn: javax.net.ssl.HttpsURLConnection? = null
                try {
                    val rawConn = NetworkHelper.abrirConexionHttpLan(lanUse, URL("https://$ip$ep"))
                    conn = (rawConn as? javax.net.ssl.HttpsURLConnection) ?: continue
                    conn.sslSocketFactory = sc.socketFactory
                    conn.hostnameVerifier = javax.net.ssl.HostnameVerifier { host, _ -> NetworkHelper.esIpPrivada(host) }
                    conn.connectTimeout = 900
                    conn.readTimeout = 1100
                    val code = conn.responseCode
                    val www = (conn.getHeaderField("WWW-Authenticate") ?: "").lowercase()
                    if (marcasKw.any { www.contains(it) }) {
                        return adivinarMarcaDesdeTexto(www).let { if (it == "ASIC") "Antminer" else it }
                    }
                    if (code == 200) {
                        val txt = conn.inputStream.bufferedReader().readText().take(1200).lowercase()
                        if (marcasKw.any { txt.contains(it) } || txt.contains("hashrate") || txt.contains("miner")) {
                            return adivinarMarcaDesdeTexto(txt).let { if (it == "ASIC") "Antminer" else it }
                        }
                    } else if (code == 401 && ep.contains("stats") && www.contains("digest")) {
                        return "Antminer"
                    }
                } catch (_: Exception) {
                } finally {
                    try { conn?.disconnect() } catch (_: Exception) {}
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun comandoVnishApi(ip: String, accion: String): Boolean {
        val creds = credencialesParaIp(ip)
        var token: String? = null
        for ((_, pwd) in creds) {
            var conn: HttpURLConnection? = null
            try {
                conn = NetworkHelper.abrirConexionHttpLan(currentLanNetwork, URL("http://$ip/api/v1/unlock")).apply {
                    requestMethod = "POST"
                    connectTimeout = 2000
                    readTimeout = 3000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    outputStream.use { it.write(JSONObject().put("pw", pwd).toString().toByteArray(Charsets.UTF_8)) }
                }
                if (conn.responseCode == 200) {
                    val obj = JSONObject(conn.inputStream.bufferedReader().readText())
                    val t = obj.optString("token", "").trim()
                    if (t.isNotEmpty()) {
                        token = t
                        break
                    }
                }
            } catch (_: Exception) {
                break
            } finally {
                try { conn?.disconnect() } catch (_: Exception) {}
            }
        }
        val tok = token ?: return false
        val ruta = when (accion) {
            "restart" -> "/api/v1/system/reboot"
            "sleep" -> "/api/v1/mining/pause"
            "normal" -> "/api/v1/mining/resume"
            "blink", "blink_on" -> "/api/v1/find-miner"
            else -> return false
        }
        var cCmd: HttpURLConnection? = null
        return try {
            cCmd = NetworkHelper.abrirConexionHttpLan(currentLanNetwork, URL("http://$ip$ruta")).apply {
                requestMethod = "POST"
                connectTimeout = 2500
                readTimeout = 3500
                doOutput = true
                setRequestProperty("Authorization", "Bearer $tok")
                setRequestProperty("Content-Type", "application/json")
                outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
            }
            cCmd.responseCode in listOf(200, 204)
        } catch (_: Exception) {
            false
        } finally {
            try { cCmd?.disconnect() } catch (_: Exception) {}
        }
    }

    private suspend fun procesarComandos(ordenes: JSONArray, apiKey: String, subnet: String, ipsBase: List<String>) {
        var scanEjecutadoEnBatch = false
        for (i in 0 until ordenes.length()) {
            val cmd = ordenes.optJSONObject(i) ?: continue
            val accion = cmd.optString("comando", "")
            val ipDest = cmd.optString("ip", "")
            val esWm = cacheInfoEstatica[ipDest]?.get("marca") == "WhatsMiner"

            when {
                accion == "update_apk" -> {
                    UpdateManager.verificarEnSegundoPlano(this@AgentService, forzar = true)
                }
                accion == "ping_pools" -> {
                    val reporte = diagnosticoRedPools()
                    val destinoLog = ipDest.ifEmpty { "AGENTE-RED" }
                    postJsonNube(urlLogs, JSONObject().put("api_key", apiKey).put("ip", destinoLog).put("log", reporte))
                }
                accion == "scan" || accion == "scan_now" -> {
                    if (scanEjecutadoEnBatch) continue
                    if (System.currentTimeMillis() - ultimoScanManualMs < 15_000L && asicsConfirmados.isNotEmpty()) {
                        scanEjecutadoEnBatch = true
                        continue
                    }
                    scanEjecutadoEnBatch = true
                    ultimoScanManualMs = System.currentTimeMillis()
                    val lanScan = NetworkHelper.obtenerInfoLan(this@AgentService)
                    currentLanNetwork = lanScan.lanNetwork
                    val subScan = lanScan.subred24 ?: subnet
                    val p = getSharedPreferences("emg_prefs", Context.MODE_PRIVATE)
                    if (lanScan.subred24 != null) {
                        p.edit().putString("subnet", lanScan.subred24).apply()
                    }
                    val enc = escanearRed(subScan, lanScan.subredesEscaneo, forzarTodos = true, lanNet = lanScan.lanNetwork)
                    for (ip in enc) {
                        asicsConfirmados.add(ip)
                        if (!ipsConocidas.contains(ip)) ipsConocidas.add(ip)
                    }
                    val agId = obtenerOCrearAgentId(p)
                    val fHora = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                    recolectarYEnviar(apiKey, agId, subScan, ipsBase, p, fHora, ejecutarOrdenes = false)
                }
                accion == "restart" -> {
                    if (esWm) {
                        peticion4028(ipDest, "reboot")
                        peticion4028(ipDest, "restart_btminer")
                    } else if (!comandoVnishApi(ipDest, "restart")) {
                        peticionHttp(ipDest, "reboot.cgi", timeoutMs = 8000)
                        peticion4028(ipDest, "restart")
                    }
                }
                accion == "reset" && !esWm -> {
                    for (ep in listOf("reset_conf.cgi", "factory_reset.cgi", "reset.cgi")) {
                        peticionHttp(ipDest, ep, "POST_EMPTY", timeoutMs = 8000)
                        peticionHttp(ipDest, ep, "GET", timeoutMs = 8000)
                    }
                    val poolsVacias = JSONArray()
                        .put(JSONObject().put("url", "").put("user", "").put("pass", ""))
                        .put(JSONObject().put("url", "").put("user", "").put("pass", ""))
                        .put(JSONObject().put("url", "").put("user", "").put("pass", ""))
                    val defPayload = JSONObject()
                        .put("pools", poolsVacias)
                        .put("bitmain-work-mode", "0")
                        .put("bitmain-fan-ctrl", false)
                        .put("bitmain-fan-pwm", "100")
                    peticionHttp(ipDest, "set_miner_conf.cgi", "POST", payloadJson = defPayload, timeoutMs = 12000)
                    peticion4028(ipDest, "removepool", "0")
                    peticion4028(ipDest, "removepool", "1")
                    peticion4028(ipDest, "removepool", "2")
                    delay(3000)
                    peticionHttp(ipDest, "reboot.cgi", "GET", timeoutMs = 8000)
                    limpiarIpObsoleta(ipDest)
                    scope.launch {
                        delay(35000L)
                        escanearRed(subnet)
                        delay(25000L)
                        escanearRed(subnet)
                    }
                }
                accion == "sleep" -> {
                    if (esWm) peticion4028(ipDest, "power_off")
                    else if (!comandoVnishApi(ipDest, "sleep")) {
                        actualizarConfigSegura(ipDest, JSONObject().put("bitmain-work-mode", "1").put("miner-mode", 1))
                        peticion4028(ipDest, "pause")
                    }
                }
                accion == "normal" -> {
                    if (esWm) peticion4028(ipDest, "power_on")
                    else if (!comandoVnishApi(ipDest, "normal")) {
                        actualizarConfigSegura(ipDest, JSONObject().put("bitmain-work-mode", "0").put("miner-mode", 0))
                        peticion4028(ipDest, "resume")
                    }
                }
                accion in listOf("blink", "blink_on") -> {
                    if (esWm) peticion4028(ipDest, "set_led")
                    else if (!comandoVnishApi(ipDest, "blink")) {
                        peticionHttp(ipDest, "blink.cgi", "POST", payloadJson = JSONObject().put("blink", "true"), timeoutMs = 6000)
                    }
                }
                accion == "blink_off" -> {
                    if (esWm) peticion4028(ipDest, "set_led")
                    else peticionHttp(ipDest, "blink.cgi", "POST", payloadJson = JSONObject().put("blink", "false"), timeoutMs = 6000)
                }
                accion.startsWith("change_pass|") && !esWm -> {
                    val p = accion.split("|")
                    if (p.size >= 3) {
                        val payloadPwd = JSONObject()
                            .put("cur_pwd", p[1])
                            .put("new_pwd", p[2])
                            .put("confirm_pwd", p[2])
                        val formPwd = mapOf("cur_pwd" to p[1], "new_pwd" to p[2], "confirm_pwd" to p[2])
                        peticionHttp(ipDest, "set_passwd.cgi", "POST", payloadJson = payloadPwd, timeoutMs = 8000)
                        peticionHttp(ipDest, "passwd.cgi", "POST_FORM", payloadForm = formPwd, timeoutMs = 8000)
                        val curUser = credencialesPorIp[ipDest]?.first ?: "root"
                        credencialesPorIp[ipDest] = Pair(curUser, p[2])
                        tunnelManager?.actualizarCredencialesPorIp(ipDest, curUser, p[2])
                    }
                }
                accion.startsWith("profile|") -> {
                    val modo = accion.substringAfter("|").lowercase()
                    if (esWm) peticion4028(ipDest, if (modo.contains("low")) "set_low_power" else "set_normal_power")
                    else {
                        val valModo = if (modo.contains("low")) "2" else "0"
                        actualizarConfigSegura(ipDest, JSONObject().put("bitmain-work-mode", valModo).put("miner-mode", valModo.toInt()))
                    }
                }
                accion.startsWith("set_network|") && !esWm -> {
                    val p = accion.split("|")
                    if (p.size >= 7) {
                        val esDhcp = (p[2] == "1" || p[2].equals("dhcp", ignoreCase = true))
                        val netTypeStr = if (esDhcp) "DHCP" else "Static"
                        val jNet = JSONObject()
                            .put("ipHost", p[1]).put("conf_hostname", p[1])
                            .put("ipPro", p[2].toIntOrNull() ?: 2).put("conf_nettype", netTypeStr).put("nettype", netTypeStr)
                            .put("ipAddress", if (esDhcp) "" else p[3]).put("conf_ipaddress", if (esDhcp) "" else p[3])
                            .put("ipSub", if (esDhcp) "" else p[4]).put("conf_netmask", if (esDhcp) "" else p[4])
                            .put("ipGateway", if (esDhcp) "" else p[5]).put("conf_gateway", if (esDhcp) "" else p[5])
                            .put("ipDns", if (esDhcp) "" else p[6]).put("conf_dnsservers", if (esDhcp) "" else p[6])
                        val fNet = mapOf(
                            "_ant_conf_hostname" to p[1], "conf_hostname" to p[1],
                            "_ant_conf_nettype" to netTypeStr, "conf_nettype" to netTypeStr,
                            "_ant_conf_ipaddress" to (if (esDhcp) "" else p[3]), "conf_ipaddress" to (if (esDhcp) "" else p[3]),
                            "_ant_conf_netmask" to (if (esDhcp) "" else p[4]), "conf_netmask" to (if (esDhcp) "" else p[4]),
                            "_ant_conf_gateway" to (if (esDhcp) "" else p[5]), "conf_gateway" to (if (esDhcp) "" else p[5]),
                            "_ant_conf_dnsservers" to (if (esDhcp) "" else p[6]), "conf_dnsservers" to (if (esDhcp) "" else p[6])
                        )
                        peticionHttp(ipDest, "set_network_conf.cgi", "POST", payloadJson = jNet, timeoutMs = 12000)
                        peticionHttp(ipDest, "set_network_conf.cgi", "POST_FORM", payloadForm = fNet, timeoutMs = 12000)
                        if (!esDhcp && p[3].isNotEmpty() && p[3] != ipDest) {
                            limpiarIpObsoleta(ipDest)
                            if (!ipsConocidas.contains(p[3])) ipsConocidas.add(p[3])
                            asicsConfirmados.add(p[3])
                        } else if (esDhcp) {
                            limpiarIpObsoleta(ipDest)
                            scope.launch {
                                delay(18000L)
                                escanearRed(subnet)
                                delay(25000L)
                                escanearRed(subnet)
                            }
                        }
                    }
                }
                accion.startsWith("guardar_pools|") -> {
                    val p = accion.split("|")
                    if (p.size >= 10) {
                        if (esWm) {
                            peticion4028(ipDest, "addpool", "${p[1]},${p[2]},${p[3]}")
                            if (p[4].isNotEmpty()) peticion4028(ipDest, "addpool", "${p[4]},${p[5]},${p[6]}")
                            if (p[7].isNotEmpty()) peticion4028(ipDest, "addpool", "${p[7]},${p[8]},${p[9]}")
                        } else {
                            val poolsArr = JSONArray()
                                .put(JSONObject().put("url", p[1]).put("user", p[2]).put("pass", p[3]))
                                .put(JSONObject().put("url", p[4]).put("user", p[5]).put("pass", p[6]))
                                .put(JSONObject().put("url", p[7]).put("user", p[8]).put("pass", p[9]))
                            actualizarConfigSegura(ipDest, JSONObject().put("pools", poolsArr))
                            val fPools = mapOf(
                                "_ant_pool1url" to p[1], "_ant_pool1user" to p[2], "_ant_pool1pw" to p[3],
                                "_ant_pool2url" to p[4], "_ant_pool2user" to p[5], "_ant_pool2pw" to p[6],
                                "_ant_pool3url" to p[7], "_ant_pool3user" to p[8], "_ant_pool3pw" to p[9]
                            )
                            peticionHttp(ipDest, "set_miner_conf.cgi", "POST_FORM", payloadForm = fPools, timeoutMs = 12000)
                        }
                    }
                }
                accion in listOf("get_log", "clog", "hlog", "dlog") && !esWm -> {
                    val ep = if (accion == "get_log") "log.cgi" else "$accion.cgi"
                    var logTxt = peticionHttp(ipDest, ep, timeoutMs = 8000)
                    if (logTxt.isNullOrEmpty() && accion == "get_log") {
                        logTxt = peticionHttp(ipDest, "get_kernel_log.cgi", timeoutMs = 8000)
                    }
                    if (!logTxt.isNullOrEmpty()) {
                        postJsonNube(urlLogs, JSONObject().put("api_key", apiKey).put("ip", ipDest).put("log", logTxt))
                    }
                }
            }
        }
    }

    private fun postJsonNube(urlStr: String, body: JSONObject): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 60000 // 60 segundos para flotas grandes de 100-500+ ASICs sin cortes
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
            val code = conn.responseCode
            if (code in 200..299) {
                if (nubeConFallo) {
                    nubeConFallo = false
                    AgentLog.log(this, "Sync", "Conexión HTTP con la nube restablecida")
                }
                val txt = conn.inputStream.bufferedReader().readText()
                try { JSONObject(txt) } catch (_: Exception) { JSONObject() }
            } else {
                if (!nubeConFallo) {
                    nubeConFallo = true
                    AgentLog.log(this, "Sync", "Error HTTP $code enviando datos")
                }
                null
            }
        } catch (e: Exception) {
            if (!nubeConFallo) {
                nubeConFallo = true
                AgentLog.log(this, "Sync", "Fallo red nube: ${e.javaClass.simpleName}: ${e.message ?: ""}")
            }
            null
        } finally {
            try { conn?.disconnect() } catch (_: Exception) {}
        }
    }
}
