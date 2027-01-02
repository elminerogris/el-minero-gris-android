package com.elminerogris.agente

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

private val POOL_PRESETS_BTC = listOf(
    "ViaBTC" to listOf("stratum+tcp://btc.viabtc.io:3333", "stratum+tcp://btc.viabtc.io:443", "stratum+tcp://btc.viabtc.io:25"),
    "NiceHash" to listOf("stratum+tcp://sha256asicboost.auto.nicehash.com:9200", "stratum+tcp://sha256asicboost.auto.nicehash.com:9200#xnsub", "stratum+ssl://sha256asicboost.auto.nicehash.com:443"),
    "F2Pool" to listOf("stratum+tcp://btc.f2pool.com:1314", "stratum+tcp://btc.f2pool.com:3333", "stratum+tcp://btc.f2pool.com:25"),
    "AntPool" to listOf("stratum+tcp://ss.antpool.com:3333", "stratum+tcp://ss.antpool.com:443", "stratum+tcp://ss.antpool.com:25"),
    "Braiins" to listOf("stratum+tcp://stratum.braiins.com:3333", "stratum+tcp://stratum.braiins.com:443", "stratum+ssl://stratum.braiins.com:3443")
)

private fun passOficialParaPreset(presetNombre: String): String =
    if (presetNombre.equals("ViaBTC", ignoreCase = true) || presetNombre.equals("AntPool", ignoreCase = true)) "123" else "x"

private fun normalizarPoolCampo(esUrl: Boolean, raw: String): String {
    val clean = raw.replace(Regex("\\s+"), "").trim()
    return if (esUrl) {
        clean.replace(Regex("^stratum\\+tcp://", RegexOption.IGNORE_CASE), "").lowercase()
    } else {
        clean
    }
}

private fun detectarPresetDesdeUrls(u1: String, u2: String, u3: String): String {
    val all = "$u1 $u2 $u3".lowercase()
    return when {
        "viabtc" in all -> "ViaBTC"
        "nicehash" in all -> "NiceHash"
        "f2pool" in all -> "F2Pool"
        "antpool" in all -> "AntPool"
        "braiins" in all || "slushpool" in all -> "Braiins"
        else -> ""
    }
}

private fun parseHydroTemps(rawFans: String): Pair<String, String>? {
    val clean = rawFans.replace("°C", "").replace("°c", "").replace("(", " ").replace(")", " ")
    val mEnt = Regex("(?i)entr(?:ada)?\\s*:?\\s*(-?\\d+(?:\\.\\d+)?)").find(clean)
    val mSal = Regex("(?i)sal(?:ida)?\\s*:?\\s*(-?\\d+(?:\\.\\d+)?)").find(clean)
    if (mEnt != null && mSal != null) {
        return "${mEnt.groupValues[1]}°C" to "${mSal.groupValues[1]}°C"
    }
    val nums = Regex("(\\d{2,3})").findAll(clean).map { it.groupValues[1] }.toList()
    return if (nums.size >= 2) "${nums[0]}°C" to "${nums[1]}°C" else null
}

@Composable
fun MinerDetailNativeScreen(
    context: Context,
    palette: MgPalette,
    isLightTheme: Boolean,
    apiKey: String,
    ownerKey: String,
    initialMiner: MineroItem,
    siblingMiners: List<MineroItem> = emptyList(),
    initialSectionKey: String? = null,
    chartFocusOnly: Boolean = false,
    onSelectSiblingMiner: ((MineroItem) -> Unit)? = null,
    onBack: () -> Unit,
    onOpenWebPage: (String) -> Unit,
    onUnauthorized: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onOpenPlanes: (() -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val isGuest = apiKey.isEmpty()

    val cacheScope = "${initialMiner.agentId}_${initialMiner.farmId}"
    var rango by remember { mutableStateOf("24h") }
    var detail by remember(initialMiner.agentId, initialMiner.ip) {
        mutableStateOf(AppCacheStore.loadMinerDetail(context, ownerKey, initialMiner.ip, "24h", cacheScope))
    }
    var loading by remember { mutableStateOf(false) }
    var sendingCmd by remember { mutableStateOf(false) }
    var pendingConfirmCmd by remember { mutableStateOf<Pair<String, String>?>(null) }
    var proGateDialogMsg by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }

    // Placas & Bitmain Matrix Popup
    var selectedChainMatrix by remember { mutableStateOf<CadenaInfo?>(null) }
    var showBoardsGuia by remember { mutableStateOf(false) }
    var activeTooltip by remember { mutableStateOf<InfoTipData?>(null) }
    var manualReloadKey by remember(initialMiner.agentId, initialMiner.ip) { mutableIntStateOf(0) }

    // Red LAN Check / Auto IP
    var ipCheckState by remember { mutableStateOf<Pair<Boolean?, String>?>(null) } // null=checking/idle, true=occupied, false=free
    var checkingIp by remember { mutableStateOf(false) }

    // Terminal Solo Errores toggle
    var logSoloErrores by remember { mutableStateOf(false) }

    // Renombrar inline / diálogo (máximo 13 caracteres)
    var editingName by remember { mutableStateOf(false) }
    var editNameTxt by remember(initialMiner.ip) { mutableStateOf(initialMiner.nombre.take(13)) }
    var showNameLimitNotice by remember(initialMiner.ip) { mutableStateOf(false) }
    LaunchedEffect(showNameLimitNotice) {
        if (showNameLimitNotice) {
            delay(6500)
            showNameLimitNotice = false
        }
    }

    // LED & Reposo cabecera
    var ledActive by remember(initialMiner.ip) { mutableStateOf(false) }

    // Corte térmico y Watchdog
    var corteOn by remember(initialMiner.ip) { mutableStateOf(initialMiner.corteActivo) }
    var corteTempTxt by remember(initialMiner.ip) {
        mutableStateOf(
            effectiveCorteTemp(
                initialMiner.corteTemp,
                isHydroMinerModel(initialMiner.modelo, initialMiner.algoritmo),
                initialMiner.corteActivo
            ).toString()
        )
    }
    var wdOn by remember(initialMiner.ip) { mutableStateOf(initialMiner.watchdogActivo) }
    var protSynced by remember(initialMiner.ip) { mutableStateOf(false) }

    // Pools inline
    var autoSyncWorker by remember { mutableStateOf(true) }
    var showPoolsGuia by remember { mutableStateOf(false) }
    var poolsSynced by remember(initialMiner.ip) { mutableStateOf(false) }
    var userEditedPools by remember(initialMiner.ip) { mutableStateOf(false) }
    var url1 by remember(initialMiner.ip) { mutableStateOf(initialMiner.pool1.takeIf { it != "-" } ?: "") }
    var wk1 by remember(initialMiner.ip) { mutableStateOf(initialMiner.worker1.takeIf { it != "-" } ?: "") }
    var pw1 by remember(initialMiner.ip) { mutableStateOf("123") }
    var url2 by remember(initialMiner.ip) { mutableStateOf(initialMiner.pool2.takeIf { it != "-" } ?: "") }
    var wk2 by remember(initialMiner.ip) { mutableStateOf("") }
    var pw2 by remember(initialMiner.ip) { mutableStateOf("123") }
    var url3 by remember(initialMiner.ip) { mutableStateOf(initialMiner.pool3.takeIf { it != "-" } ?: "") }
    var wk3 by remember(initialMiner.ip) { mutableStateOf("") }
    var pw3 by remember(initialMiner.ip) { mutableStateOf("") }
    var focusedWorkerRow by remember(initialMiner.ip) { mutableStateOf<Int?>(null) }
    val focusManager = LocalFocusManager.current
    var initPoolSnap by remember(initialMiner.ip) {
        mutableStateOf(listOf(url1, wk1, pw1, url2, wk2, pw2, url3, wk3, pw3))
    }
    val poolsChanged = remember(url1, wk1, pw1, url2, wk2, pw2, url3, wk3, pw3, initPoolSnap) {
        val curNorm = listOf(
            normalizarPoolCampo(true, url1), normalizarPoolCampo(false, wk1), normalizarPoolCampo(false, pw1),
            normalizarPoolCampo(true, url2), normalizarPoolCampo(false, wk2), normalizarPoolCampo(false, pw2),
            normalizarPoolCampo(true, url3), normalizarPoolCampo(false, wk3), normalizarPoolCampo(false, pw3)
        )
        val baseNorm = listOf(
            normalizarPoolCampo(true, initPoolSnap.getOrElse(0) { "" }),
            normalizarPoolCampo(false, initPoolSnap.getOrElse(1) { "" }),
            normalizarPoolCampo(false, initPoolSnap.getOrElse(2) { "" }),
            normalizarPoolCampo(true, initPoolSnap.getOrElse(3) { "" }),
            normalizarPoolCampo(false, initPoolSnap.getOrElse(4) { "" }),
            normalizarPoolCampo(false, initPoolSnap.getOrElse(5) { "" }),
            normalizarPoolCampo(true, initPoolSnap.getOrElse(6) { "" }),
            normalizarPoolCampo(false, initPoolSnap.getOrElse(7) { "" }),
            normalizarPoolCampo(false, initPoolSnap.getOrElse(8) { "" })
        )
        curNorm != baseNorm
    }

    // Red LAN inline
    var netSynced by remember(initialMiner.ip) { mutableStateOf(false) }
    val initIsDhcp = remember(initialMiner.ip) { initialMiner.netProto.equals("DHCP", ignoreCase = true) }
    var isDhcp by remember(initialMiner.ip) { mutableStateOf(initIsDhcp) }
    var netHost by remember(initialMiner.ip) { mutableStateOf(initialMiner.hostname.takeIf { it != "-" } ?: "Antminer") }
    var netIp by remember(initialMiner.ip) { mutableStateOf(if (initIsDhcp) "" else initialMiner.ip) }
    var netMask by remember(initialMiner.ip) { mutableStateOf(if (initIsDhcp) "" else initialMiner.netmask.ifEmpty { "255.255.255.0" }) }
    var netGw by remember(initialMiner.ip) { mutableStateOf(if (initIsDhcp) "" else initialMiner.gateway.ifEmpty { "192.168.0.1" }) }
    var netDns by remember(initialMiner.ip) { mutableStateOf(if (initIsDhcp) "" else initialMiner.dns.ifEmpty { "8.8.8.8" }) }
    var lastStaticNetBackup by remember(initialMiner.ip) {
        mutableStateOf(
            if (initIsDhcp) null
            else listOf(initialMiner.ip, initialMiner.netmask.ifEmpty { "255.255.255.0" }, initialMiner.gateway.ifEmpty { "192.168.0.1" }, initialMiner.dns.ifEmpty { "8.8.8.8" })
        )
    }
    var initNetSnap by remember(initialMiner.ip) {
        mutableStateOf(listOf(if (initIsDhcp) "1" else "2", netHost, netIp, netMask, netGw, netDns))
    }
    val netDirty = remember(isDhcp, netHost, netIp, netMask, netGw, netDns, initNetSnap) {
        val initProto = initNetSnap.getOrElse(0) { "2" }
        val curProto = if (isDhcp) "1" else "2"
        if (curProto != initProto) true
        else if (isDhcp) netHost.trim() != initNetSnap.getOrElse(1) { "" }.trim()
        else listOf(curProto, netHost.trim(), netIp.trim(), netMask.trim(), netGw.trim(), netDns.trim()) !=
            initNetSnap.map { it.trim() }
    }
    var netFooterNote by remember(initialMiner.ip) { mutableStateOf<Pair<String, Color>?>(null) } // msg to color

    // Consola de Diagnóstico
    var activeLogTab by remember { mutableStateOf<String?>(null) }
    var manualPullRefresh by remember { mutableStateOf(false) }
    var logContent by remember { mutableStateOf("") }
    var logFilter by remember { mutableStateOf("") }
    var loadingLog by remember { mutableStateOf(false) }

    val fetchRango = if (rango == "7d" || rango == "30d") rango else "24h"

    LaunchedEffect(initialMiner.agentId, initialMiner.ip, fetchRango, refreshTick, isGuest) {
        if (isGuest) {
            detail = DemoFleetData.detailFor(initialMiner, fetchRango)
            loading = false
            manualPullRefresh = false
            return@LaunchedEffect
        }
        if (detail == null || detail?.rango != fetchRango) {
            AppCacheStore.loadMinerDetail(context, ownerKey, initialMiner.ip, fetchRango, cacheScope)?.let { cached ->
                detail = cached
            }
        }
        loading = true
        val res = AppApiClient.fetchMinerDetail(
            apiKey = apiKey,
            ip = initialMiner.ip,
            rango = fetchRango,
            farmId = initialMiner.farmId,
            agentId = initialMiner.agentId
        )
        loading = false
        manualPullRefresh = false
        if (res.unauthorized) {
            onUnauthorized()
            return@LaunchedEffect
        }
        if (res.ok && res.data != null) {
            detail = res.data
            res.rawJson?.let { AppCacheStore.saveMinerDetail(context, ownerKey, initialMiner.ip, fetchRango, it, cacheScope) }
        }
    }

    LaunchedEffect(initialMiner.agentId, initialMiner.ip, fetchRango, isGuest) {
        if (isGuest) return@LaunchedEffect
        while (isActive) {
            delay(25_000L)
            val res = AppApiClient.fetchMinerDetail(
                apiKey = apiKey,
                ip = initialMiner.ip,
                rango = fetchRango,
                farmId = initialMiner.farmId,
                agentId = initialMiner.agentId
            )
            if (res.ok && res.data != null) {
                detail = res.data
                res.rawJson?.let { AppCacheStore.saveMinerDetail(context, ownerKey, initialMiner.ip, fetchRango, it, cacheScope) }
            }
        }
    }

    LaunchedEffect(detail?.ts) {
        val d = detail ?: return@LaunchedEffect
        if (!d.desdeCache || !protSynced) {
            if (!protSynced) {
                val hydroInit = isHydroMinerModel(d.modelo.ifEmpty { initialMiner.modelo }, d.algoritmo.ifEmpty { initialMiner.algoritmo }, d.fans.ifEmpty { initialMiner.fans })
                corteOn = d.corteActivo
                corteTempTxt = effectiveCorteTemp(d.corteTemp, hydroInit, d.corteActivo).toString()
                wdOn = d.watchdogActivo
                editNameTxt = d.nombre.ifEmpty { initialMiner.nombre }
                protSynced = true
            }
            if (!poolsSynced && !poolsChanged) {
                val p1 = d.pools.getOrNull(0)
                val p2 = d.pools.getOrNull(1)
                val p3 = d.pools.getOrNull(2)
                url1 = p1?.url?.takeIf { it != "-" } ?: ""
                wk1 = p1?.worker?.takeIf { it != "-" } ?: ""
                url2 = p2?.url?.takeIf { it != "-" } ?: ""
                wk2 = p2?.worker?.takeIf { it != "-" } ?: ""
                url3 = p3?.url?.takeIf { it != "-" } ?: ""
                wk3 = p3?.worker?.takeIf { it != "-" } ?: ""
                val initPreset = detectarPresetDesdeUrls(url1, url2, url3)
                val initDefPass = if (initPreset.isNotEmpty()) passOficialParaPreset(initPreset) else "123"
                pw1 = p1?.pass?.ifEmpty { initDefPass } ?: initDefPass
                pw2 = p2?.pass?.ifEmpty { initDefPass } ?: initDefPass
                pw3 = p3?.pass ?: ""
                initPoolSnap = listOf(url1, wk1, pw1, url2, wk2, pw2, url3, wk3, pw3)
                userEditedPools = false
                poolsSynced = true
            }
            if (!netSynced) {
                val dhcpSrv = d.netProto.equals("DHCP", ignoreCase = true)
                isDhcp = dhcpSrv
                netHost = d.hostname.takeIf { it != "-" } ?: "Antminer"
                if (dhcpSrv) {
                    netIp = ""
                    netMask = ""
                    netGw = ""
                    netDns = ""
                    lastStaticNetBackup = null
                } else {
                    netIp = d.ip.ifEmpty { initialMiner.ip }
                    netMask = d.netmask.ifEmpty { "255.255.255.0" }
                    netGw = d.gateway.ifEmpty { "192.168.0.1" }
                    netDns = d.dns.ifEmpty { "8.8.8.8" }
                    lastStaticNetBackup = listOf(netIp, netMask, netGw, netDns)
                }
                initNetSnap = listOf(if (dhcpSrv) "1" else "2", netHost, netIp, netMask, netGw, netDns)
                netSynced = true
            }
        }
    }

    // Verificación automática con debounce en IPv4 (paridad 100% con verificarConflictoIpConDebounce de _red_info.html)
    LaunchedEffect(isDhcp, netIp, netGw, netSynced) {
        if (isDhcp) {
            ipCheckState = null
            checkingIp = false
            return@LaunchedEffect
        }
        val ipClean = netIp.trim()
        if (!isValidIpv4Addr(ipClean)) {
            ipCheckState = null
            checkingIp = false
            return@LaunchedEffect
        }
        if (ipClean == initialMiner.ip) {
            ipCheckState = false to mTr("IP Libre")
            checkingIp = false
            return@LaunchedEffect
        }
        delay(450L)
        checkingIp = true
        val curAgId = detail?.agentId?.ifEmpty { initialMiner.agentId } ?: initialMiner.agentId
        val curFid = detail?.farmId?.ifEmpty { initialMiner.farmId } ?: initialMiner.farmId
        val r = AppApiClient.verifyIpOccupied(apiKey, ipClean, initialMiner.ip, curAgId, curFid, netGw.trim())
        checkingIp = false
        if (r.ok && r.data != null) ipCheckState = r.data
    }

    fun copyText(txt: String, msg: String) {
        clipboard.setText(AnnotatedString(txt))
        onShowToast(msg)
    }

    fun executeCommand(cmd: String, extra: Map<String, String> = emptyMap()) {
        if (isGuest && onRequireAuth != null) {
            onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para controlar tus ASICs."))
            return
        }
        if (sendingCmd) return
        if (!(detail?.online ?: initialMiner.online)) {
            onShowToast(mTr("Este ASIC está desconectado. Enciéndelo o revisa su cable Ethernet para aplicar cambios."))
            return
        }
        sendingCmd = true
        scope.launch {
            val agId = detail?.agentId?.ifEmpty { initialMiner.agentId } ?: initialMiner.agentId
            val res = AppApiClient.sendMinerCommand(apiKey, initialMiner.ip, cmd, agId, extra)
            sendingCmd = false
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            onShowToast(if (res.ok) (res.data ?: mTr("Orden enviada")) else (res.errorMsg ?: mTr("Error")))
            if (res.ok) refreshTick++
        }
    }

    fun saveProtection(nextCorteOn: Boolean, nextWdOn: Boolean, liberar: Boolean = false) {
        if (isGuest && onRequireAuth != null) {
            onRequireAuth(mTr("Inicia sesión para guardar reglas de Watchdog y protección térmica."))
            return
        }
        val hydroCur = isHydroMinerModel(detail?.modelo ?: initialMiner.modelo, detail?.algoritmo ?: initialMiner.algoritmo, detail?.fans ?: initialMiner.fans)
        val defaultCut = if (hydroCur) 70 else 85
        val tLim = corteTempTxt.toIntOrNull()?.coerceIn(60, 105) ?: defaultCut
        corteTempTxt = tLim.toString()
        scope.launch {
            val res = AppApiClient.saveMinerProtection(
                apiKey = apiKey,
                ip = initialMiner.ip,
                corteActivo = nextCorteOn,
                corteTemp = tLim,
                watchdogActivo = nextWdOn,
                liberarCuarentena = liberar,
                agentId = initialMiner.agentId,
                farmId = initialMiner.farmId
            )
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            if (!res.ok) {
                if (nextCorteOn != (detail?.corteActivo ?: initialMiner.corteActivo)) {
                    corteOn = detail?.corteActivo ?: initialMiner.corteActivo
                }
                if (nextWdOn != (detail?.watchdogActivo ?: initialMiner.watchdogActivo)) {
                    wdOn = detail?.watchdogActivo ?: initialMiner.watchdogActivo
                }
            }
            if (res.requiresPro) {
                proGateDialogMsg = res.errorMsg ?: mTr("Esta función automática requiere Nivel Inicio o Pro.")
            } else {
                onShowToast(if (res.ok) (res.data ?: mTr("Protección guardada")) else (res.errorMsg ?: mTr("Error")))
            }
            if (res.ok && liberar) refreshTick++
        }
    }

    fun requestDiagLog(tabCmd: String) {
        if (isGuest && onRequireAuth != null) {
            onRequireAuth(mTr("Inicia sesión y conecta tu Agente para leer registros del kernel en tiempo real."))
            return
        }
        if (!(detail?.online ?: initialMiner.online)) {
            onShowToast(mTr("Este ASIC está desconectado. No es posible consultar registros en vivo sin conexión."))
            return
        }
        activeLogTab = tabCmd
        loadingLog = true
        logContent = mTrf("Solicitando %1\$s al agente...", tabCmd)
        scope.launch {
            val agId = detail?.agentId?.ifEmpty { initialMiner.agentId } ?: initialMiner.agentId
            val fmId = detail?.farmId?.ifEmpty { initialMiner.farmId } ?: initialMiner.farmId
            AppApiClient.sendMinerCommand(apiKey, initialMiner.ip, tabCmd, agId)
            delay(2200L)
            val res = AppApiClient.fetchMinerLog(apiKey, initialMiner.ip, agId, fmId)
            loadingLog = false
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            logContent = if (res.ok && res.data != null) res.data.first else (res.errorMsg ?: mTr("Sin respuesta del equipo"))
        }
    }

    selectedChainMatrix?.let { ch ->
        BitmainChipMatrixDialog(
            cadena = ch,
            palette = palette,
            onDismiss = { selectedChainMatrix = null }
        )
    }

    proGateDialogMsg?.let { gateMsg ->
        AlertDialog(
            onDismissRequest = { proGateDialogMsg = null },
            containerColor = palette.card,
            title = { Text(tr("Protección Avanzada"), color = palette.gold, fontWeight = FontWeight.ExtraBold) },
            text = { Text(gateMsg, color = palette.textSec, fontSize = 13.sp, lineHeight = 18.sp) },
            confirmButton = {
                if (onOpenPlanes != null) {
                    TextButton(onClick = { proGateDialogMsg = null; onOpenPlanes() }) {
                        Text(tr("Ver Niveles"), color = palette.gold, fontWeight = FontWeight.ExtraBold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { proGateDialogMsg = null }) {
                    Text(tr("Cerrar"), color = palette.textMuted)
                }
            }
        )
    }

    pendingConfirmCmd?.let { (cmd, titulo) ->
        AlertDialog(
            onDismissRequest = { pendingConfirmCmd = null },
            containerColor = palette.card,
            title = { Text(titulo, color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    trf("Se enviará '%1\$s' al ASIC %2\$s (%3\$s).", cmd, initialMiner.ip, detail?.nombre ?: initialMiner.nombre),
                    color = palette.textSec,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingConfirmCmd = null
                    executeCommand(cmd)
                }) {
                    Text(tr("Confirmar"), color = if (cmd == "reset") palette.red else palette.blue, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmCmd = null }) {
                    Text(tr("Cancelar"), color = palette.textMuted)
                }
            }
        )
    }

    val nom = detail?.nombre?.ifEmpty { initialMiner.nombre } ?: initialMiner.nombre
    val mod = detail?.modelo?.ifEmpty { initialMiner.modelo } ?: initialMiner.modelo
    val marca = remember(detail?.marca, mod) { normalizarFabricanteAsic(detail?.marca.orEmpty(), mod) }
    val online = detail?.online ?: initialMiner.online
    val esSleep = detail?.esSleep ?: initialMiner.esSleep
    val tunelActivo = detail?.tunelActivo ?: false
    val hr = detail?.hashrate ?: initialMiner.hashrate
    val hr30 = detail?.hashrate30m ?: initialMiner.hashrate30m
    val diffHrPct = if (hr30 > 0.0) ((hr - hr30) / hr30) * 100.0 else 0.0
    val tMax = detail?.tempMax ?: initialMiner.tempMax
    val tAmb = detail?.tempAmb ?: initialMiner.tempAmb
    val consKw = detail?.consumoKw ?: initialMiner.consumoKw
    val efi = detail?.eficiencia ?: initialMiner.eficiencia
    val erroresHw = detail?.errores ?: initialMiner.errores
    val fans = detail?.fans ?: initialMiner.fans
    val isHydroCooling = remember(mod, fans) {
        val coolTxt = "$mod $fans".lowercase()
        listOf("hyd", "hydro", "water", "inmers", "immers", "m33", "m53", "m63").any { it in coolTxt }
    }
    val unHr = detail?.unidad ?: initialMiner.unidad
    val unEfi = detail?.unidadEfi ?: initialMiner.unidadEfi
    val uptime = detail?.uptime?.ifEmpty { initialMiner.uptime } ?: initialMiner.uptime
    val wdCuar = detail?.wdCuarentena ?: initialMiner.wdCuarentena
    val agIdActual = detail?.agentId?.ifEmpty { initialMiner.agentId } ?: initialMiner.agentId
    val fidActual = detail?.farmId?.ifEmpty { initialMiner.farmId } ?: initialMiner.farmId

    val badgeStatusCol = when {
        !online -> palette.red
        esSleep -> palette.amber
        else -> palette.green
    }
    val badgeStatusTxt = when {
        !online -> tr("SIN CONEXIÓN")
        esSleep -> tr("EN REPOSO")
        else -> tr("EN LÍNEA")
    }

    var sleepChecked by remember(initialMiner.ip, esSleep) { mutableStateOf(esSleep) }
    var farmCityOverride by remember(initialMiner.ip, detail?.farmCity) { mutableStateOf(detail?.farmCity.orEmpty()) }
    var farmLatOverride by remember(initialMiner.ip, detail?.farmLat) { mutableStateOf(detail?.farmLat ?: -17.7833) }
    var farmLonOverride by remember(initialMiner.ip, detail?.farmLon) { mutableStateOf(detail?.farmLon ?: -63.1821) }
    var showAllAsicsStrip by remember(initialMiner.ip) { mutableStateOf(false) }
    val hwFormatter = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val orderedSiblings = remember(siblingMiners, initialMiner.farmId, initialMiner.ip) {
        if (siblingMiners.size <= 1) return@remember siblingMiners
        siblingMiners.sortedWith(
            compareBy<MineroItem> {
                if (initialMiner.farmId.isNotEmpty() && it.farmId == initialMiner.farmId) 0 else 1
            }.thenBy {
                if (it.online) 0 else 1
            }.thenBy {
                Regex("\\d+").replace(it.nombre.lowercase()) { m -> m.value.padStart(6, '0') }
            }.thenBy { it.ip }
        )
    }
    val curSibIdx = remember(orderedSiblings, initialMiner.ip, initialMiner.agentId) {
        orderedSiblings.indexOfFirst { it.ip == initialMiner.ip && (initialMiner.agentId.isEmpty() || it.agentId == initialMiner.agentId) }
            .let { if (it >= 0) it else orderedSiblings.indexOfFirst { m -> m.ip == initialMiner.ip } }
    }
    val prevSibling = if (curSibIdx > 0) orderedSiblings[curSibIdx - 1] else null
    val nextSibling = if (curSibIdx >= 0 && curSibIdx + 1 < orderedSiblings.size) orderedSiblings[curSibIdx + 1] else null
    val hasMultipleFarmsInSwitcher = remember(orderedSiblings) {
        orderedSiblings.map { it.farmId.ifEmpty { it.granjaNombre } }.distinct().size > 1
    }

    activeTooltip?.let { tip ->
        SmartInfoTooltipDialog(tip = tip, palette = palette) { activeTooltip = null }
    }

    val detailListState = rememberLazyListState()
    LaunchedEffect(initialSectionKey, initialMiner.agentId, initialMiner.ip) {
        if (!initialSectionKey.isNullOrBlank()) {
            val hasOfflineBanner = !(detail?.online ?: initialMiner.online)
            val offDelta = if (hasOfflineBanner) 1 else 0
            val targetIdx = when (initialSectionKey) {
                "md_chart" -> 2 + offDelta
                "md_placas" -> 3 + offDelta
                "md_pools" -> 4 + offDelta
                "md_identidad" -> 5 + offDelta
                "md_red_lan" -> 6 + offDelta
                else -> null
            }
            if (targetIdx != null) {
                delay(65)
                detailListState.scrollToItem(targetIdx)
            }
        }
    }
    val hasSwitcherRow = (orderedSiblings.size > 1 && curSibIdx >= 0 && onSelectSiblingMiner != null)
    Scaffold(
        containerColor = palette.bg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (chartFocusOnly && hasSwitcherRow) palette.wellDeep else palette.card)
            ) {
                if (chartFocusOnly) {
                    ModuleTopBar(
                        title = tr("Gráfico"),
                        subtitle = "${nom.ifEmpty { initialMiner.ip }} · $badgeStatusTxt",
                        icon = MgIconType.LINE_CHART,
                        accent = palette.cyan,
                        palette = palette,
                        onBack = onBack,
                        onRefresh = {
                            manualPullRefresh = true
                            refreshTick++
                        }
                    )
                }
                if (hasSwitcherRow) {
                    val switcherDensity = LocalDensity.current
                    val rootView = LocalView.current
                    var row1WidthPx by remember { mutableIntStateOf(0) }
                    var row1HeightPx by remember { mutableIntStateOf(0) }
                    var row1BottomInRootPx by remember { mutableIntStateOf(0) }
                    var switcherFilter by remember(initialMiner.ip) { mutableStateOf("") }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = 12.dp,
                                vertical = if (chartFocusOnly) 8.dp else 11.dp
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onGloballyPositioned { coords ->
                                    row1WidthPx = coords.size.width
                                    row1HeightPx = coords.size.height
                                    row1BottomInRootPx = (coords.positionInRoot().y + coords.size.height).roundToInt()
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!chartFocusOnly) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.well)
                                        .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                        .clickable { onBack() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    MgVectorIcon(icon = MgIconType.BACK, tint = palette.cyan, size = 16.dp)
                                }
                            }

                            val onlineSibCnt = remember(orderedSiblings) { orderedSiblings.count { it.online } }
                            val offlineSibCnt = orderedSiblings.size - onlineSibCnt
                            val switcherLabel = if (!hasMultipleFarmsInSwitcher && initialMiner.granjaNombre.isNotEmpty()) {
                                initialMiner.granjaNombre
                            } else if (offlineSibCnt > 0) {
                                trf("Todos (%1\$d Act. · %2\$d Apag.)", onlineSibCnt, offlineSibCnt)
                            } else {
                                tr("Todos los ASICs")
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (showAllAsicsStrip) palette.blue.copy(alpha = 0.18f) else palette.well)
                                        .clickable { showAllAsicsStrip = !showAllAsicsStrip }
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(badgeStatusCol)
                                        )
                                        AutoSizeSingleLineText(
                                            text = "$switcherLabel · ${curSibIdx + 1}/${orderedSiblings.size}",
                                            color = if (showAllAsicsStrip) palette.cyan else palette.textMain,
                                            maxFontSize = 10.5.sp,
                                            minFontSize = 7.8.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(
                                                    if (showAllAsicsStrip) palette.cyan.copy(alpha = 0.22f)
                                                    else palette.cyan.copy(alpha = 0.10f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            MgVectorIcon(
                                                icon = if (showAllAsicsStrip) MgIconType.CHEVRON_UP else MgIconType.CHEVRON_DOWN,
                                                tint = palette.cyan,
                                                size = 12.dp
                                            )
                                        }
                                    }
                                    ProportionalAutoRow(spacing = 4.dp, fillWidth = false) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (prevSibling != null) palette.well else palette.well.copy(alpha = 0.45f))
                                                .clickable(enabled = prevSibling != null) {
                                                    prevSibling?.let { onSelectSiblingMiner?.invoke(it) }
                                                }
                                                .padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            MgVectorIcon(icon = MgIconType.CHEVRON_LEFT, tint = if (prevSibling != null) palette.cyan else palette.textMuted.copy(alpha = 0.4f), size = 12.dp)
                                            AutoSizeSingleLineText(
                                                text = tr("Ant"),
                                                color = if (prevSibling != null) palette.textMain else palette.textMuted.copy(alpha = 0.4f),
                                                maxFontSize = 10.sp,
                                                minFontSize = 7.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (nextSibling != null) palette.well else palette.well.copy(alpha = 0.45f))
                                                .clickable(enabled = nextSibling != null) {
                                                    nextSibling?.let { onSelectSiblingMiner?.invoke(it) }
                                                }
                                                .padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            AutoSizeSingleLineText(
                                                text = tr("Sig"),
                                                color = if (nextSibling != null) palette.textMain else palette.textMuted.copy(alpha = 0.4f),
                                                maxFontSize = 10.sp,
                                                minFontSize = 7.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            MgVectorIcon(icon = MgIconType.CHEVRON_RIGHT, tint = if (nextSibling != null) palette.cyan else palette.textMuted.copy(alpha = 0.4f), size = 12.dp)
                                        }
                                    }
                                }
                            }

                            if (showAllAsicsStrip) {
                                val currentFarmKey = remember(initialMiner.farmId, initialMiner.granjaNombre) {
                                    initialMiner.farmId.ifEmpty { initialMiner.granjaNombre.ifEmpty { "default" } }
                                }
                                val expandedFarms = remember(initialMiner.ip, currentFarmKey) {
                                    mutableStateMapOf<String, Boolean>().apply { put(currentFarmKey, true) }
                                }
                                val farmGroups = remember(orderedSiblings, currentFarmKey) {
                                    orderedSiblings
                                        .groupBy { it.farmId.ifEmpty { it.granjaNombre.ifEmpty { "default" } } }
                                        .map { (fKey, rawList) ->
                                            val fName = rawList.firstOrNull { it.granjaNombre.isNotEmpty() }?.granjaNombre
                                                ?: if (fKey == "default") mTr("Granja Principal") else mTrf("Granja %1\$s", fKey)
                                            val sortedList = rawList.sortedWith(
                                                compareBy<MineroItem> { if (it.online) 0 else 1 }
                                                    .thenBy { Regex("\\d+").replace(it.nombre.lowercase()) { m -> m.value.padStart(6, '0') } }
                                                    .thenBy { it.ip }
                                            )
                                            val onCnt = sortedList.count { it.online }
                                            Triple(fKey, fName, sortedList to onCnt)
                                        }
                                        .sortedWith(
                                            compareBy<Triple<String, String, Pair<List<MineroItem>, Int>>> {
                                                if (it.first == currentFarmKey) 0 else 1
                                            }.thenBy {
                                                if (it.third.second > 0) 0 else 1
                                            }.thenBy {
                                                Regex("\\d+").replace(it.second.lowercase()) { m -> m.value.padStart(6, '0') }
                                            }
                                        )
                                }
                                val qFilter = switcherFilter.trim().lowercase()
                                val visibleGroups = remember(farmGroups, qFilter) {
                                    if (qFilter.isEmpty()) {
                                        farmGroups
                                    } else {
                                        farmGroups.mapNotNull { (fKey, fName, pair) ->
                                            val (list, onCnt) = pair
                                            val farmMatches = fName.lowercase().contains(qFilter)
                                            val matchedMiners = if (farmMatches) list else list.filter {
                                                it.nombre.lowercase().contains(qFilter) ||
                                                    it.ip.lowercase().contains(qFilter) ||
                                                    it.modelo.lowercase().contains(qFilter)
                                            }
                                            if (matchedMiners.isEmpty()) null
                                            else Triple(fKey, fName, matchedMiners to (if (farmMatches) onCnt else matchedMiners.count { it.online }))
                                        }
                                    }
                                }
                                val allExpandedNow = visibleGroups.isNotEmpty() && visibleGroups.all { expandedFarms[it.first] == true }
                                val listState = rememberLazyListState()
                                val gapPx = with(switcherDensity) { 6.dp.roundToPx() }
                                val bottomMarginPx = with(switcherDensity) { 10.dp.roundToPx() }
                                val viewH = rootView.height.takeIf { it > 0 } ?: with(switcherDensity) { 780.dp.roundToPx() }
                                val availBelowPx = if (row1BottomInRootPx in 1 until viewH) {
                                    (viewH - row1BottomInRootPx - gapPx - bottomMarginPx).coerceAtLeast(with(switcherDensity) { 180.dp.roundToPx() })
                                } else {
                                    with(switcherDensity) { 460.dp.roundToPx() }
                                }
                                val maxPopupHeightDp = with(switcherDensity) { availBelowPx.toDp() }
                                val popupWidthModifier = if (row1WidthPx > 0) {
                                    Modifier.width(with(switcherDensity) { row1WidthPx.toDp() })
                                } else {
                                    Modifier.fillMaxWidth()
                                }

                                Popup(
                                    alignment = Alignment.TopStart,
                                    offset = IntOffset(0, row1HeightPx + gapPx),
                                    onDismissRequest = {
                                        showAllAsicsStrip = false
                                        switcherFilter = ""
                                    },
                                    properties = PopupProperties(
                                        focusable = true,
                                        dismissOnBackPress = true,
                                        dismissOnClickOutside = true
                                    )
                                ) {
                                    Surface(
                                        modifier = popupWidthModifier.heightIn(max = maxPopupHeightDp),
                                        shape = RoundedCornerShape(10.dp),
                                        color = palette.card,
                                        shadowElevation = 14.dp,
                                        border = BorderStroke(1.dp, palette.cyan.copy(alpha = 0.50f))
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(7.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            if (orderedSiblings.size > 6 || farmGroups.size > 1) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(palette.wellDeep)
                                                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(6.dp))
                                                            .padding(horizontal = 8.dp, vertical = 5.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        MgVectorIcon(icon = MgIconType.SEARCH, tint = palette.textMuted, size = 12.dp)
                                                        BasicTextField(
                                                            value = switcherFilter,
                                                            onValueChange = { switcherFilter = it },
                                                            singleLine = true,
                                                            textStyle = TextStyle(color = palette.textMain, fontSize = 11.sp),
                                                            cursorBrush = SolidColor(palette.cyan),
                                                            modifier = Modifier.weight(1f),
                                                            decorationBox = { inner ->
                                                                if (switcherFilter.isEmpty()) {
                                                                    Text(
                                                                        trf("Buscar granja, ASIC o IP (%1\$d)...", orderedSiblings.size),
                                                                        color = palette.textMuted.copy(alpha = 0.7f),
                                                                        fontSize = 10.8.sp,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                inner()
                                                            }
                                                        )
                                                        if (switcherFilter.isNotEmpty()) {
                                                            Text(
                                                                text = "✕",
                                                                color = palette.textMuted,
                                                                fontSize = 11.sp,
                                                                modifier = Modifier
                                                                    .clickable { switcherFilter = "" }
                                                                    .padding(horizontal = 3.dp)
                                                            )
                                                        }
                                                    }
                                                    if (farmGroups.size > 1 && qFilter.isEmpty()) {
                                                        Text(
                                                            text = if (allExpandedNow) tr("Contraer") else tr("Ver todas"),
                                                            color = palette.cyan,
                                                            fontSize = 9.8.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(palette.blue.copy(alpha = 0.14f))
                                                                .border(1.dp, palette.cyan.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                                                .clickable {
                                                                    val target = !allExpandedNow
                                                                    farmGroups.forEach { (k, _, _) -> expandedFarms[k] = target }
                                                                }
                                                                .padding(horizontal = 7.dp, vertical = 5.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            LazyColumn(
                                                state = listState,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(1f, fill = false),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                visibleGroups.forEach { (fKey, fName, pair) ->
                                                    val (minersInFarm, onCnt) = pair
                                                    val isCurrentFarm = fKey == currentFarmKey
                                                    val isExpanded = qFilter.isNotEmpty() || (expandedFarms[fKey] == true)
                                                    val farmDotCol = when {
                                                        onCnt == minersInFarm.size && onCnt > 0 -> palette.green
                                                        onCnt > 0 -> palette.amber
                                                        else -> palette.red
                                                    }
                                                    item(key = "farm_hdr_$fKey") {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(6.dp))
                                                                .background(
                                                                    if (isExpanded) palette.blue.copy(alpha = 0.12f)
                                                                    else palette.well
                                                                )
                                                                .border(
                                                                    width = if (isCurrentFarm) 1.dp else 0.7.dp,
                                                                    color = if (isCurrentFarm) palette.cyan.copy(alpha = 0.48f) else palette.borderSubtle,
                                                                    shape = RoundedCornerShape(6.dp)
                                                                )
                                                                .clickable {
                                                                    if (qFilter.isEmpty()) {
                                                                        expandedFarms[fKey] = !isExpanded
                                                                    }
                                                                }
                                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(6.5.dp)
                                                                    .clip(CircleShape)
                                                                    .background(farmDotCol)
                                                            )
                                                            Text(
                                                                text = fName,
                                                                color = if (isCurrentFarm) palette.cyan else palette.textMain,
                                                                fontSize = 11.2.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                            Text(
                                                                text = MgI18n.trOnCountBadge(onCnt, minersInFarm.size, LocalAppLang.current),
                                                                color = farmDotCol,
                                                                fontSize = 9.8.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                fontFamily = FontFamily.Monospace
                                                            )
                                                            MgVectorIcon(
                                                                icon = if (isExpanded) MgIconType.CHEVRON_UP else MgIconType.CHEVRON_DOWN,
                                                                tint = palette.cyan,
                                                                size = 12.dp
                                                            )
                                                        }
                                                    }
                                                    if (isExpanded) {
                                                        itemsIndexed(
                                                            items = minersInFarm,
                                                            key = { idx, item -> "m_${fKey}_${item.agentId}_${item.ip}_$idx" }
                                                        ) { _, sib ->
                                                            val isCurrent = sib.ip == initialMiner.ip &&
                                                                (initialMiner.agentId.isEmpty() || sib.agentId == initialMiner.agentId)
                                                            val dotCol = when {
                                                                !sib.online -> palette.red
                                                                sib.esSleep -> palette.amber
                                                                else -> palette.green
                                                            }
                                                            val shortUnit = sib.unidad.substringBefore("/").ifEmpty { "TH" }
                                                            val metricTxt = when {
                                                                !sib.online -> MgI18n.trShortOff(LocalAppLang.current)
                                                                sib.esSleep -> "${tr("REPOSO")} · ${sib.tempMax}°C"
                                                                else -> "${String.format(Locale.US, "%.1f", sib.hashrate)} $shortUnit · ${sib.tempMax}°C"
                                                            }
                                                            val metricCol = when {
                                                                !sib.online -> palette.red
                                                                sib.esSleep -> palette.amber
                                                                isCurrent -> palette.cyan
                                                                else -> palette.textMain
                                                            }
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .padding(start = 10.dp)
                                                                    .clip(RoundedCornerShape(6.dp))
                                                                    .background(
                                                                        if (isCurrent) palette.blue.copy(alpha = 0.20f) else palette.wellDeep.copy(alpha = 0.8f)
                                                                    )
                                                                    .border(
                                                                        width = if (isCurrent) 1.dp else 0.6.dp,
                                                                        color = if (isCurrent) palette.cyan.copy(alpha = 0.80f) else palette.borderSubtle,
                                                                        shape = RoundedCornerShape(6.dp)
                                                                    )
                                                                    .clickable {
                                                                        showAllAsicsStrip = false
                                                                        switcherFilter = ""
                                                                        if (!isCurrent) onSelectSiblingMiner?.invoke(sib)
                                                                    }
                                                                    .padding(horizontal = 8.dp, vertical = 4.5.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .size(5.5.dp)
                                                                        .clip(CircleShape)
                                                                        .background(dotCol)
                                                                )
                                                                Text(
                                                                    text = sib.nombre.ifEmpty { sib.ip },
                                                                    color = if (isCurrent) palette.cyan else palette.textMain,
                                                                    fontSize = 10.8.sp,
                                                                    fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Bold,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.widthIn(max = 128.dp)
                                                                )
                                                                Text(
                                                                    text = ".${sib.ip.substringAfterLast('.')}",
                                                                    color = palette.textMuted,
                                                                    fontSize = 9.2.sp,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    maxLines = 1
                                                                )
                                                                Spacer(modifier = Modifier.weight(1f))
                                                                Text(
                                                                    text = metricTxt,
                                                                    color = metricCol,
                                                                    fontSize = 9.8.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    fontFamily = FontFamily.Monospace,
                                                                    maxLines = 1
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (!chartFocusOnly) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                    .clickable { onBack() },
                                contentAlignment = Alignment.Center
                            ) {
                                MgVectorIcon(icon = MgIconType.BACK, tint = palette.cyan, size = 16.dp)
                            }
                            AutoSizeSingleLineText(
                                text = nom.ifEmpty { initialMiner.ip },
                                color = palette.textMain,
                                maxFontSize = 14.5.sp,
                                minFontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPillBadge(
                                text = badgeStatusTxt,
                                color = badgeStatusCol
                            )
                        }
                    }
                    if (!chartFocusOnly || hasSwitcherRow) {
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))
                    }
                }
            }
        ) { innerPadding ->
            MgPullToRefreshBox(
                refreshing = manualPullRefresh,
                onRefresh = {
                    manualPullRefresh = true
                    refreshTick++
                },
                palette = palette,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(palette.bg)
            ) {
                LazyColumn(
                    state = detailListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 10.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                // 1. CABECERA DEL DISPOSITIVO (.top-miner-header)
                item(key = "md_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.card)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // FILA 1: Nombre [✏️] a la izquierda + [● EN LÍNEA] a la derecha (sin comprimir el nombre)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {

                        if (editingName) {
                            val nameMeasurer = rememberTextMeasurer()
                            val localDensity = LocalDensity.current
                            val nameHintTxt = tr("Nombre...")
                            val displaySample = editNameTxt.ifEmpty { nameHintTxt }
                            val textPx = remember(displaySample) {
                                nameMeasurer.measure(
                                    text = "$displaySample ",
                                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold),
                                    maxLines = 1,
                                    softWrap = false
                                ).size.width
                            }
                            val counterPx = remember(editNameTxt.length) {
                                nameMeasurer.measure(
                                    text = "${editNameTxt.length}/13",
                                    style = TextStyle(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    softWrap = false
                                ).size.width
                            }
                            var availFieldW by remember { mutableIntStateOf(0) }
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .onSizeChanged { availFieldW = it.width },
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    val desiredDp = with(localDensity) { (textPx + counterPx).toDp() } + 30.dp
                                    val maxAllowedDp = if (availFieldW > 0) with(localDensity) { availFieldW.toDp() } else desiredDp
                                    val targetDp = desiredDp.coerceIn(112.dp, maxAllowedDp.coerceAtLeast(112.dp))
                                    val boxBorderCol = if (showNameLimitNotice || editNameTxt.length >= 13) palette.amber else palette.cyan
                                    Row(
                                        modifier = Modifier
                                            .width(targetDp)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(palette.wellDeep)
                                            .border(1.dp, boxBorderCol, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                            if (editNameTxt.isEmpty()) {
                                                Text(
                                                    text = nameHintTxt,
                                                    color = palette.textMuted,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                            BasicTextField(
                                                value = editNameTxt,
                                                onValueChange = { incoming ->
                                                    val san = incoming.replace("\n", "").replace("\r", "")
                                                    if (san.length > 13) {
                                                        editNameTxt = san.take(13)
                                                        showNameLimitNotice = true
                                                    } else {
                                                        editNameTxt = san
                                                        if (san.length < 13) showNameLimitNotice = false
                                                    }
                                                },
                                                singleLine = true,
                                                textStyle = TextStyle(
                                                    color = palette.textMain,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                cursorBrush = SolidColor(palette.cyan),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        Text(
                                            text = "${editNameTxt.length}/13",
                                            color = if (editNameTxt.length >= 13) palette.amber else palette.textMuted,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            style = TextStyle(fontFeatureSettings = "tnum"),
                                            maxLines = 1
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(palette.blue)
                                        .clickable {
                                            val clean = editNameTxt.trim().take(13)
                                            showNameLimitNotice = false
                                            editingName = false
                                            if (clean.isNotEmpty()) {
                                                if (isGuest && onRequireAuth != null) {
                                                    onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para renombrar tus equipos."))
                                                } else {
                                                    scope.launch {
                                                        val res = AppApiClient.renameMiner(apiKey, initialMiner.ip, clean, initialMiner.agentId, initialMiner.farmId)
                                                        onShowToast(if (res.ok) (res.data ?: mTr("Renombrado")) else (res.errorMsg ?: mTr("Error")))
                                                        if (res.ok) refreshTick++
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    MgVectorIcon(icon = MgIconType.CHECK, tint = Color.White, size = 16.dp)
                                }
                                MgCloseIconButton(
                                    palette = palette,
                                    onClick = {
                                        showNameLimitNotice = false
                                        editingName = false
                                    },
                                    size = 34.dp
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        editNameTxt = nom.take(13)
                                        showNameLimitNotice = nom.length > 13
                                        editingName = true
                                    }
                                    .padding(vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                AutoSizeSingleLineText(
                                    text = nom,
                                    color = palette.textMain,
                                    maxFontSize = 18.sp,
                                    minFontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(palette.well)
                                        .border(1.dp, palette.cyan.copy(alpha = 0.38f), RoundedCornerShape(7.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    MgVectorIcon(icon = MgIconType.EDIT, tint = palette.cyan, size = 14.dp)
                                }
                            }
                            Box(
                                modifier = Modifier.clickable {
                                    activeTooltip = InfoTipData(
                                        titulo = mTr("🟢 Estado de Conexión en Vivo"),
                                        desc = mTr("Muestra si el minero está encendido, en modo Reposo o sin respuesta. 'EN LÍNEA' indica que envía datos reales cada pocos segundos."),
                                        rango = mTr("Si sale SIN CONEXIÓN, revisa corriente o cable de red")
                                    )
                                }
                            ) {
                                StatusPillBadge(badgeStatusTxt, badgeStatusCol, showDot = true)
                            }
                        }
                    }

                    ThemedInlineAnnouncementBanner(
                        visible = editingName && showNameLimitNotice,
                        icon = MgIconType.ALERT_TRIANGLE,
                        title = tr("Límite máximo de 13 caracteres"),
                        message = tr("No se pueden agregar más letras: 13 caracteres es el máximo permitido para que el nombre siempre entre completo sin cortarse en tarjetas ni gráficos."),
                        badgeText = tr("13 / 13 MÁX"),
                        accent = palette.amber,
                        palette = palette,
                        onDismiss = { showNameLimitNotice = false }
                    )

                    // FILA 2: Modelo + IP + Túnel + Abrir Web Local ↗ (todo proporcional, jerarquía clara)
                    ProportionalAutoRow(
                        modifier = Modifier.fillMaxWidth(),
                        spacing = 5.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.well)
                                .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                                .clickable {
                                    activeTooltip = InfoTipData(
                                        titulo = mTr("🔲 Modelo del Equipo ASIC"),
                                        desc = mTrf("Modelo de fábrica detectado (%1\$s). Define su potencia máxima, consumo y sistema de enfriamiento.", mod),
                                        rango = mTr("Detectado en tiempo real desde el firmware del ASIC")
                                    )
                                }
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                        ) {
                            MgVectorIcon(icon = MgIconType.CHIP, tint = palette.cyan, size = 10.dp)
                            AutoSizeSingleLineText(
                                text = mod,
                                color = palette.textSec,
                                maxFontSize = 9.8.sp,
                                minFontSize = 7.2.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.well)
                                .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                                .clickable { copyText(initialMiner.ip, mTrf("IP %1\$s copiada", initialMiner.ip)) }
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
                        ) {
                            MgVectorIcon(icon = MgIconType.GLOBE, tint = palette.cyan, size = 10.dp)
                            AutoSizeSingleLineText(
                                text = initialMiner.ip,
                                color = palette.textMain,
                                maxFontSize = 9.8.sp,
                                minFontSize = 7.2.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background((if (tunelActivo) palette.green else palette.gold).copy(alpha = 0.14f))
                                .border(1.dp, (if (tunelActivo) palette.green else palette.gold).copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                .clickable {
                                    activeTooltip = InfoTipData(
                                        titulo = mTr("⚡ Estado del Túnel Remoto"),
                                        desc = mTr("Puente seguro entre el agente de tu granja y la app. Cuando dice 'Túnel Activo', puedes controlar el equipo desde cualquier lugar sin abrir puertos."),
                                        rango = mTr("Requiere el Agente encendido en tu red local")
                                    )
                                }
                                .padding(horizontal = 7.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
                        ) {
                            MgVectorIcon(icon = MgIconType.ZAP, tint = if (tunelActivo) palette.green else palette.gold, size = 10.dp)
                            AutoSizeSingleLineText(
                                text = if (tunelActivo) tr("Túnel Activo") else tr("Sin Túnel"),
                                color = if (tunelActivo) palette.green else palette.gold,
                                maxFontSize = 9.8.sp,
                                minFontSize = 7.2.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier
                                .alpha(if (online) 1f else 0.52f)
                                .clip(RoundedCornerShape(999.dp))
                                .background(palette.blue.copy(alpha = 0.18f))
                                .border(1.dp, palette.blue.copy(alpha = 0.60f), RoundedCornerShape(999.dp))
                                .clickable {
                                    if (isGuest && onRequireAuth != null) {
                                        onRequireAuth(mTr("Inicia sesión y vincula tu Agente Local para abrir la interfaz web del ASIC."))
                                    } else if (!online) {
                                        onShowToast(mTr("Este ASIC está desconectado. Enciéndelo o conecta su cable Ethernet para abrir su Web Local."))
                                    } else {
                                        onOpenWebPage("/proxy/${initialMiner.ip}/?scheme=http&agent_id=$agIdActual&farm_id=$fidActual")
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            MgVectorIcon(icon = MgIconType.GLOBE, tint = palette.cyan, size = 10.dp)
                            Spacer(modifier = Modifier.width(3.dp))
                            AutoSizeSingleLineText(
                                text = tr("Abrir Web Local ↗"),
                                color = palette.cyan,
                                maxFontSize = 9.8.sp,
                                minFontSize = 7.2.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

                    // FILA 3: Acciones Rápidas (Reiniciar · Formatear · LED [sw] · Reposo [sw]) auto-ajustadas al contenido
                    ProportionalAutoRow(
                        modifier = Modifier.fillMaxWidth(),
                        spacing = 5.dp
                    ) {
                        HeaderCmdPill(tr("Reiniciar"), MgIconType.RESTART, Color(0xFF38BDF8), palette, Modifier.alpha(if (online) 1f else 0.52f), enabled = !sendingCmd) {
                            if (!online) {
                                onShowToast(mTr("Este ASIC está desconectado. Enciéndelo o revisa su cable Ethernet."))
                            } else {
                                pendingConfirmCmd = "restart" to mTr("¿Reiniciar minero?")
                            }
                        }
                        HeaderCmdPill(tr("Formatear"), MgIconType.SHIELD, Color(0xFFFB923C), palette, Modifier.alpha(if (online) 1f else 0.52f), enabled = !sendingCmd) {
                            if (!online) {
                                onShowToast(mTr("Este ASIC está desconectado. Enciéndelo o revisa su cable Ethernet."))
                            } else {
                                pendingConfirmCmd = "reset" to mTr("⚠️ ¿Restablecer de fábrica?")
                            }
                        }
                        HeaderMiniSwitch(
                            label = tr("LED"),
                            icon = MgIconType.LED,
                            checked = ledActive,
                            activeColor = palette.gold,
                            palette = palette,
                            modifier = Modifier.alpha(if (online) 1f else 0.52f)
                        ) { next ->
                            if (!online) {
                                onShowToast(mTr("Este ASIC está desconectado. No es posible cambiar el LED sin conexión."))
                            } else {
                                ledActive = next
                                executeCommand(if (next) "blink_on" else "blink_off")
                            }
                        }
                        HeaderMiniSwitch(
                            label = tr("Reposo"),
                            icon = MgIconType.MOON,
                            checked = sleepChecked,
                            activeColor = palette.amber,
                            palette = palette,
                            modifier = Modifier.alpha(if (online) 1f else 0.52f)
                        ) { next ->
                            if (!online) {
                                onShowToast(mTr("Este ASIC está desconectado. No es posible cambiar el modo reposo sin conexión."))
                            } else {
                                sleepChecked = next
                                executeCommand(if (next) "sleep" else "normal")
                            }
                        }
                    }
                }
            }

            // Banner Offline (.offline-alert-pro)
            if (!online) {
                item(key = "md_offline") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.red.copy(alpha = 0.12f))
                            .border(1.dp, palette.red.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MgVectorIcon(icon = MgIconType.ALERT_TRIANGLE, tint = palette.red, size = 20.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("Este minero no responde en la red local"), color = palette.red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(tr("Mostrando los últimos registros guardados. Revisa energía o cable Ethernet."), color = palette.amber, fontSize = 11.sp)
                        }
                    }
                }
            }

            // 2. GRILLA DE 6 TARJETAS KPI SUPERIORES (3 filas x 2 columnas)
            item(key = "md_kpis") {
                val cadenasTmp = detail?.cadenas.orEmpty()
                val hrPorPlaca = if (cadenasTmp.isNotEmpty()) {
                    String.format(Locale.US, "%.2f", hr / cadenasTmp.size.toDouble())
                } else "0.00"
                val tCritLimit = if (isHydroCooling) 70 else 85
                val tWarnLimit = if (isHydroCooling) 62 else 75
                val tCol = if (tMax >= tCritLimit) palette.red else if (tMax >= tWarnLimit) palette.amber else palette.green
                val tTxt = if (tMax >= tCritLimit) tr("Crítica") else if (tMax >= tWarnLimit) tr("Alerta") else tr("Óptima")
                val efiCol = when {
                    efi <= 0 -> palette.purple
                    efi < 22 -> palette.green
                    efi <= 31 -> palette.cyan
                    efi <= 42 -> palette.amber
                    else -> palette.red
                }
                val uptimeSec = remember(uptime) { parseUptimeToSeconds(uptime) }
                val err24hDisplay = remember(detail?.err24h, detail?.puntos, rango, erroresHw, uptimeSec) {
                    val srv24h = detail?.err24h ?: -1
                    when {
                        srv24h >= 0 -> srv24h
                        rango == "24h" && (detail?.puntos?.isNotEmpty() == true) ->
                            detail!!.puntos.sumOf { maxOf(0, it.err) }
                        uptimeSec != null && uptimeSec > 86400L ->
                            ((erroresHw.toDouble() / uptimeSec.toDouble()) * 86400.0).toInt().coerceAtLeast(0)
                        else -> erroresHw
                    }
                }
                val ref24hSec = remember(uptimeSec) {
                    (uptimeSec?.coerceAtMost(86400L) ?: 86400L).coerceAtLeast(60L)
                }
                val hwKpiInfo = remember(err24hDisplay, ref24hSec, hr, hr30, unHr) {
                    val refHr = if (hr30 > 0) hr30 else hr
                    computeHwRateInfo(err24hDisplay, ref24hSec, refHr, unHr)
                }
                val errCol = remember(hwKpiInfo, palette, isLightTheme) {
                    hwSeverityColor(hwKpiInfo.severity, palette, hwKpiInfo.count, isLightTheme)
                }

                // 2 filas x 3 columnas exactas como la web móvil
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProKpiCompact3Col(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            icon = MgIconType.ZAP,
                            iconTint = Color(0xFF3B82F6),
                            title = tr("HASH 5S"),
                            titleCandidates = listOf(tr("HASHRATE 5S"), tr("HASH 5S")),
                            badge = "${if (diffHrPct >= 0) "+" else ""}${String.format(Locale.US, "%.1f", diffHrPct)}%",
                            badgeColor = if (diffHrPct >= 0) palette.green else palette.red,
                            value = String.format(Locale.US, "%.2f", hr),
                            unit = unHr,
                            valueColor = Color(0xFF3B82F6),
                            sub = if (online && !esSleep) tr("Tiempo real") else tr("En pausa"),
                            palette = palette,
                            progressFraction = if (hr > 0) 1f else 0f,
                            progressColor = Color(0xFF3B82F6),
                            onClick = {
                                activeTooltip = InfoTipData(
                                    titulo = mTr("Hashrate Instantáneo (5 Segundos)"),
                                    desc = mTr("Velocidad de minado en tiempo real. La etiqueta superior muestra la variación porcentual respecto al promedio de 30 minutos."),
                                    rango = mTr("Variación normal: ±3% respecto al promedio")
                                )
                            }
                        )
                        ProKpiCompact3Col(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            icon = MgIconType.DASHBOARD,
                            iconTint = palette.cyan,
                            title = tr("PROM 30M"),
                            titleCandidates = listOf(tr("PROMEDIO 30M"), tr("PROM 30M")),
                            badge = tr("Estable"),
                            badgeColor = palette.cyan,
                            value = String.format(Locale.US, "%.2f", hr30),
                            unit = unHr,
                            valueColor = palette.cyan,
                            sub = trf("Placa: %1\$s", hrPorPlaca),
                            palette = palette,
                            onClick = {
                                activeTooltip = InfoTipData(
                                    titulo = mTr("Hashrate Promedio (30 Minutos)"),
                                    desc = mTr("Media móvil oficial reportada por el firmware del equipo. Es el dato más fiable para comparar contra lo que acredita el Pool."),
                                    rango = mTrf("Por placa promedio: %1\$s %2\$s", hrPorPlaca, unHr)
                                )
                            }
                        )
                        ProKpiCompact3Col(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            icon = MgIconType.THERMO,
                            iconTint = tCol,
                            title = tr("TEMP MÁX"),
                            titleCandidates = listOf(tr("TEMP. MÁXIMA"), tr("TEMP MÁX")),
                            badge = tTxt,
                            badgeColor = tCol,
                            value = "${tMax}°C",
                            unit = "",
                            valueColor = tCol,
                            sub = if (tAmb > 0) trf("Amb %1\$d°C", tAmb) else tTxt,
                            palette = palette,
                            progressFraction = (tMax / 100f).coerceIn(0f, 1f),
                            progressColor = tCol,
                            onClick = {
                                activeTooltip = InfoTipData(
                                    titulo = mTr("Temperatura Pico del Silicio"),
                                    desc = if (isHydroCooling) mTr("Lectura del chip más caliente en las placas hash refrigeradas por circuito líquido.")
                                    else mTr("Lectura del chip más caliente entre todas las placas hash del equipo."),
                                    rango = if (isHydroCooling) mTr("< 62°C Óptima | 62-69°C Alerta | ≥ 70°C Crítica (Hydro)")
                                    else mTr("< 75°C Óptima | 75-84°C Alerta | ≥ 85°C Crítica")
                                )
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ProKpiCompact3Col(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            icon = MgIconType.PLUG,
                            iconTint = palette.purple,
                            title = tr("CONSUMO"),
                            titleCandidates = listOf(tr("CONSUMO")),
                            badge = if (efi > 0) "${String.format(Locale.US, "%.1f", efi)} $unEfi" else unEfi,
                            badgeColor = efiCol,
                            value = "$consKw",
                            unit = "kW",
                            valueColor = palette.purple,
                            sub = "${tr("Fuente:")} ${if (online && !esSleep) tr("Activa") else tr("Espera")}",
                            palette = palette,
                            progressFraction = if (efi > 0) (35.0 / efi.coerceAtLeast(15.0)).toFloat().coerceIn(0.25f, 1f) else 0f,
                            progressColor = efiCol,
                            onClick = {
                                activeTooltip = InfoTipData(
                                    titulo = mTr("Potencia Eléctrica y Eficiencia"),
                                    desc = mTrf("Consumo estimado en Kilovatios (kW) de la fuente eléctrica y eficiencia energética (%1\$s %2\$s).", String.format(Locale.US, "%.2f", efi), unEfi),
                                    rango = mTr("< 22 J/TH Vanguardia | 22–31 Óptima | > 42 Alta")
                                )
                            }
                        )
                        ProKpiCompact3Col(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            icon = MgIconType.ALERT_TRIANGLE,
                            iconTint = errCol,
                            title = tr("ERR. HW 24H"),
                            titleCandidates = listOf(tr("ERR. HW 24H"), tr("ERR. 24H")),
                            badge = hwKpiInfo.severityLabel,
                            badgeColor = errCol,
                            value = hwFormatter.format(err24hDisplay),
                            unit = if (uptimeSec != null || err24hDisplay > 0) hwKpiInfo.rateOnlyText else "",
                            valueColor = errCol,
                            sub = buildString {
                                if (hwKpiInfo.pctText != null) {
                                    append(hwKpiInfo.pctText)
                                    append(" · ")
                                }
                                append("24h")
                            },
                            palette = palette,
                            onClick = {
                                val tasaDesc = "${hwKpiInfo.rateOnlyText} (${hwKpiInfo.pctText ?: "HW"})"
                                activeTooltip = InfoTipData(
                                    titulo = mTr("Errores HW (Últimas 24h)"),
                                    desc = mTrf("Errores en las últimas 24h: %1\$s | Tasa: %2\$s. Un minero estable acumula números altos tras muchos días encendido (%3\$s desde arranque); lo importante es la tasa en 24h.", hwFormatter.format(err24hDisplay), tasaDesc, hwFormatter.format(erroresHw)),
                                    rango = mTr("< 30/min (<0.05%) Normal · 30–120/min Revisar · > 2/s Crítico")
                                )
                            }
                        )
                        val hydroPair = remember(fans, isHydroCooling) { if (isHydroCooling) parseHydroTemps(fans) else null }
                        val fanFormatted = remember(fans, isHydroCooling) {
                            if (isHydroCooling) fans else {
                                val cleanRpm = fans.replace(" RPM", "", ignoreCase = true).replace(" / ", "/").trim()
                                val parts = cleanRpm.split('/').map { it.trim() }.filter { it.isNotEmpty() }
                                if (parts.size == 4) "${parts[0]}/${parts[1]}/\n${parts[2]}/${parts[3]} RPM"
                                else if (cleanRpm.isNotEmpty()) "$cleanRpm RPM" else "0 RPM"
                            }
                        }
                        ProKpiCompact3Col(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            icon = if (isHydroCooling) MgIconType.WATER_DROP else MgIconType.FAN,
                            iconTint = palette.cyan,
                            title = if (isHydroCooling) tr("REFRIG.") else tr("VENT."),
                            titleCandidates = if (isHydroCooling) listOf(tr("REFRIGERACIÓN"), tr("REFRIG.")) else listOf(tr("VENTILACIÓN"), tr("VENT.")),
                            badge = if (online && !esSleep) tr("Activa") else tr("Apagada"),
                            badgeColor = if (online && !esSleep) palette.green else palette.textMuted,
                            value = "",
                            unit = "",
                            valueColor = palette.textMain,
                            sub = "",
                            palette = palette,
                            onClick = {
                                activeTooltip = if (isHydroCooling) InfoTipData(
                                    titulo = mTr("Refrigeración Líquida (Hydro)"),
                                    desc = mTr("Muestra la temperatura del refrigerante que entra al bloque frío (Entrada) y el agua caliente que sale hacia el radiador (Salida)."),
                                    rango = mTr("Entrada segura: 20°C–42°C | Salida saludable: < 58°C | ΔT sano: ≤ 12°C")
                                ) else InfoTipData(
                                    titulo = mTr("Velocidad de Ventiladores (RPM)"),
                                    desc = mTr("Velocidad en revoluciones por minuto (RPM) de cada turbina de enfriamiento del ASIC."),
                                    rango = mTr("Rango normal ventiladores: 3.500 a 6.200 RPM")
                                )
                            },
                            customBody = {
                                if (isHydroCooling && hydroPair != null) {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AdaptiveCandidateText(
                                                candidates = listOf(tr("Entrada"), tr("Ent."), tr("Ent")),
                                                color = palette.textMuted,
                                                maxFontSize = 9.8.sp,
                                                minFontSize = 7.2.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            AutoSizeSingleLineText(
                                                text = hydroPair.first,
                                                color = palette.green,
                                                maxFontSize = 11.5.sp,
                                                minFontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AdaptiveCandidateText(
                                                candidates = listOf(tr("Salida"), tr("Sal."), tr("Sal")),
                                                color = palette.textMuted,
                                                maxFontSize = 9.8.sp,
                                                minFontSize = 7.2.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            AutoSizeSingleLineText(
                                                text = hydroPair.second,
                                                color = palette.cyan,
                                                maxFontSize = 11.5.sp,
                                                minFontSize = 8.5.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = fanFormatted,
                                        color = palette.textMain,
                                        fontSize = if (fanFormatted.contains('\n')) 10.sp else 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace,
                                        lineHeight = 13.sp,
                                        maxLines = 2
                                    )
                                }
                            }
                        )
                    }
                }
            }

            // 3. GRÁFICO HISTÓRICO FULL-BLEED (_grafico.html -> NativeChartCanvas)
            item(key = "md_chart") {
                NativeChartCanvas(
                    puntos = detail?.puntos ?: emptyList(),
                    unidad = unHr,
                    rangoSeleccionado = rango,
                    cargandoRango = loading && (rango == "7d" || rango == "30d" || detail == null),
                    isLightTheme = isLightTheme,
                    isHydro = isHydroCooling,
                    corteTemp = effectiveCorteTemp(
                        corteTempTxt.toIntOrNull() ?: (if (isHydroCooling) 70 else 85),
                        isHydroCooling,
                        corteOn
                    ),
                    farmCity = farmCityOverride.ifEmpty { detail?.farmCity.orEmpty() },
                    farmLat = if (farmCityOverride.isNotEmpty()) farmLatOverride else (detail?.farmLat ?: -17.7833),
                    farmLon = if (farmCityOverride.isNotEmpty()) farmLonOverride else (detail?.farmLon ?: -63.1821),
                    apiKey = apiKey,
                    minerIp = initialMiner.ip,
                    minerNombre = nom,
                    farmId = fidActual,
                    agentId = agIdActual,
                    liveCadenas = detail?.cadenas.orEmpty(),
                    stepSec = detail?.pasoSeg ?: 180,
                    reloadKey = manualReloadKey,
                    isMinerOnline = online,
                    lastActivityTs = detail?.lastPointTs ?: 0L,
                    onGpsSaved = { lat, lon, city ->
                        farmCityOverride = city
                        farmLatOverride = lat
                        farmLonOverride = lon
                        refreshTick++
                    },
                    onShowToast = onShowToast,
                    onRequireAuth = onRequireAuth,
                    onRangeSelected = { nuevo -> rango = nuevo }
                )
            }

            if (!chartFocusOnly) {
            // 4. PLACAS DE HASH Y TELEMETRÍA DE CHIPS (_placas_hash.html)
            item(key = "md_placas") {
                val cadenas = detail?.cadenas.orEmpty()
                val chipsTot = cadenas.sumOf { it.chips }
                val freqProm = cadenas.filter { it.freq > 0 }.let { if (it.isNotEmpty()) it.sumOf { c -> c.freq } / it.size else 0 }
                val dtProm = cadenas.filter { it.tempChip > 0 && it.tempPcb > 0 }.let {
                    if (it.isNotEmpty()) it.sumOf { c -> c.tempChip - c.tempPcb } / it.size else 0
                }
                val hwTot = cadenas.sumOf { it.hw }
                val uptimePlSec = parseUptimeToSeconds(uptime)
                val err24hBoardsTot = remember(detail?.err24h, detail?.puntos, rango, erroresHw, hwTot, uptimePlSec) {
                    val srv24h = detail?.err24h ?: -1
                    val baseHw = if (erroresHw > 0) erroresHw else hwTot
                    when {
                        srv24h >= 0 -> srv24h
                        rango == "24h" && (detail?.puntos?.isNotEmpty() == true) ->
                            detail!!.puntos.sumOf { maxOf(0, it.err) }
                        uptimePlSec != null && uptimePlSec > 86400L ->
                            ((baseHw.toDouble() / uptimePlSec.toDouble()) * 86400.0).toInt().coerceAtLeast(0)
                        else -> baseHw
                    }
                }
                val refPl24hSec = (uptimePlSec?.coerceAtMost(86400L) ?: 86400L).coerceAtLeast(60L)
                val plRateMinTot = err24hBoardsTot / (refPl24hSec / 60.0).coerceAtLeast(1.0)
                val plHdrErrCol = when {
                    plRateMinTot >= 120.0 -> palette.red
                    plRateMinTot >= 30.0 -> palette.amber
                    else -> palette.green
                }
                val maxHrPl = cadenas.maxOfOrNull { it.hr } ?: 0.0
                val maxChipsPl = cadenas.maxOfOrNull { it.chips } ?: 0

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.card)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                    // Header con Corte Térmico inline (toca el título para ver guía rápida, sin icono ?)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.well.copy(alpha = 0.7f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showBoardsGuia = !showBoardsGuia }
                        ) {
                            MgVectorIcon(icon = MgIconType.CHIP, tint = palette.cyan, size = 16.dp)
                            AutoSizeSingleLineText(
                                text = tr("Placas de Hash"),
                                color = palette.textMain,
                                maxFontSize = 14.sp,
                                minFontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Caja Corte Térmico inline
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.well)
                                .border(1.dp, if (corteOn) palette.green.copy(alpha = 0.5f) else palette.border, RoundedCornerShape(14.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            AutoSizeSingleLineText(tr("Corte:"), color = palette.textMuted, maxFontSize = 10.5.sp, minFontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(palette.wellDeep)
                                    .border(1.dp, palette.border, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 3.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                BasicTextField(
                                    value = corteTempTxt,
                                    onValueChange = { v -> corteTempTxt = v.filter { it.isDigit() }.take(3) },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = if (corteOn) palette.red else palette.textMuted,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    cursorBrush = SolidColor(palette.cyan)
                                )
                            }
                            Text("°C", color = palette.textMuted, fontSize = 10.5.sp)
                            Box(
                                modifier = Modifier
                                    .size(width = 28.dp, height = 16.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (corteOn) palette.green.copy(alpha = 0.3f) else palette.border)
                                    .border(1.dp, if (corteOn) palette.green else palette.border, RoundedCornerShape(999.dp))
                                    .clickable {
                                        val next = !corteOn
                                        corteOn = next
                                        saveProtection(next, wdOn)
                                    },
                                contentAlignment = if (corteOn) Alignment.CenterEnd else Alignment.CenterStart
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(2.dp)
                                        .size(11.dp)
                                        .clip(CircleShape)
                                        .background(if (corteOn) palette.green else palette.textMuted)
                                )
                            }
                        }
                    }

                    // Sub-barra métricas placas edge-to-edge en 1 sola fila horizontal (_placas_hash.html móvil)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.well)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MiniInlineStat(tr("Chips:"), "$chipsTot", palette.green, palette) {
                            activeTooltip = InfoTipData(
                                titulo = mTr("Total de Chips Detectados"),
                                desc = mTr("Suma de procesadores ASIC activos detectados en todas las placas hash del equipo."),
                                rango = mTr("Si falta algún chip en una cadena, aparecerá marcado en rojo")
                            )
                        }
                        MiniInlineStat(tr("Freq Prom:"), "$freqProm MHz", palette.blue, palette) {
                            activeTooltip = InfoTipData(
                                titulo = mTr("Frecuencia Promedio (Clock)"),
                                desc = mTr("Frecuencia de reloj en MHz a la que están operando los chips en promedio."),
                                rango = mTr("Valores típicos Bitmain: 450 a 650 MHz según perfil")
                            )
                        }
                        MiniInlineStat(tr("Disipación:"), "+${dtProm}°C", palette.cyan, palette) {
                            activeTooltip = InfoTipData(
                                titulo = mTr("Diferencial Térmico (ΔT Chip − PCB)"),
                                desc = mTr("Diferencia entre el silicio del chip y la placa PCB. Mide qué tan bien transfiere el calor."),
                                rango = mTr("Normal: ≤ 20°C | > 22°C sugiere revisar pasta térmica o flujo")
                            )
                        }
                        MiniInlineStat(tr("Errores 24h:"), hwFormatter.format(err24hBoardsTot), plHdrErrCol, palette) {
                            activeTooltip = InfoTipData(
                                titulo = mTr("Errores HW de Placas (24h)"),
                                desc = mTrf("Errores estimados en las últimas 24h: %1\$s (%2\$s/min). El acumulado histórico desde arranque (%3\$s) crece con los días sin implicar falla.", hwFormatter.format(err24hBoardsTot), String.format(Locale.US, "%.1f", plRateMinTot), hwFormatter.format(hwTot)),
                                rango = mTr("< 30/min Normal · Si una placa concentra >70% a tasa alta, revísala")
                            )
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

                    if (showBoardsGuia) {
                        val anyChipMatrix = cadenas.any { soportaMatrizChips(marca, mod, it.chips) }
                        Text(
                            text = if (anyChipMatrix) {
                                tr("Toca cualquier 'Cadena #N' para inspeccionar su matriz de chips (o = Sano, x = Err. HW). Chip > 82°C alerta disipación; ΔT > 22°C sugiere pasta térmica.")
                            } else {
                                tr("Telemetría por placa hash. Chip > 82°C alerta disipación térmica; ΔT > 22°C sugiere revisar pasta térmica o flujo de aire.")
                            },
                            color = palette.textSec,
                            fontSize = 11.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.cyan.copy(alpha = 0.08f))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    if (cadenas.isEmpty()) {
                        Text(
                            text = tr("Esperando telemetría detallada de placas hash..."),
                            color = palette.textMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    } else {
                        // Tarjetas completas por Cadena (#0, #1, #2...) sin recortes ni scroll horizontal
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            cadenas.forEach { c ->
                                val dt = c.tempChip - c.tempPcb
                                val tcCol = if (c.tempChip >= 82) palette.red else if (c.tempChip >= 75) palette.amber else Color(0xFF60A5FA)
                                val chipsIncomplete = maxChipsPl > 0 && c.chips > 0 && c.chips < maxChipsPl
                                val canOpenChipMatrix = soportaMatrizChips(marca, mod, c.chips)
                                val hrFrac = if (maxHrPl > 0) (c.hr / maxHrPl).toFloat().coerceIn(0f, 1f) else 0f
                                val chainHw24h = if (hwTot > 0) {
                                    ((c.hw.toDouble() / hwTot.toDouble()) * err24hBoardsTot.toDouble()).toInt().coerceAtLeast(0)
                                } else c.hw
                                val chainPerMin = chainHw24h / (refPl24hSec / 60.0).coerceAtLeast(1.0)
                                val chainCol = when {
                                    chainPerMin >= 45.0 -> palette.red
                                    chainPerMin >= 15.0 -> palette.amber
                                    else -> palette.textMuted
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.wellDeep)
                                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // Fila 1: Cadena # + Hashrate + Bar | Chips | Freq
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (canOpenChipMatrix) palette.blue.copy(alpha = 0.14f) else palette.well)
                                                .border(1.dp, if (canOpenChipMatrix) palette.blue.copy(alpha = 0.35f) else palette.borderSubtle, RoundedCornerShape(6.dp))
                                                .then(if (canOpenChipMatrix) Modifier.clickable { selectedChainMatrix = c } else Modifier)
                                                .padding(horizontal = 7.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (c.hr > 0) palette.green else palette.red))
                                            Text(
                                                text = if (canOpenChipMatrix) trf("Cadena #%1\$d ⊞", c.id) else trf("Cadena #%1\$d", c.id),
                                                color = if (canOpenChipMatrix) palette.blue else palette.textMain,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 1
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            AutoSizeSingleLineText(
                                                text = "${String.format(Locale.US, "%.2f", c.hr)} $unHr",
                                                color = palette.textMain,
                                                maxFontSize = 11.5.sp,
                                                minFontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFamily = FontFamily.Monospace
                                            )
                                            Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)).background(palette.well)) {
                                                Box(modifier = Modifier.fillMaxWidth(hrFrac).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(Color(0xFF3B82F6)))
                                            }
                                        }

                                        if (c.chips > 0) {
                                            StatusPillBadge(
                                                text = if (chipsIncomplete) "${c.chips}/$maxChipsPl" else "${c.chips}",
                                                color = if (chipsIncomplete) palette.red else palette.green,
                                                showDot = false
                                            )
                                        }

                                        Text(
                                            text = "${c.freq} MHz",
                                            color = palette.textSec,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1
                                        )
                                    }

                                    Box(modifier = Modifier.fillMaxWidth().height(0.8.dp).background(palette.borderSubtle.copy(alpha = 0.7f)))

                                    // Fila 2: Temp Chip + Temp PCB + ΔT / Errores HW (siempre visibles!)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AutoSizeSingleLineText(tr("TEMP CHIP"), color = palette.textMuted, maxFontSize = 9.sp, minFontSize = 7.2.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                                                Text("${c.tempChip}°C", color = tcCol, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                                            }
                                            Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)).background(palette.well)) {
                                                Box(modifier = Modifier.fillMaxWidth((c.tempChip / 90f).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(tcCol))
                                            }
                                        }

                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AutoSizeSingleLineText(tr("TEMP PCB"), color = palette.textMuted, maxFontSize = 9.sp, minFontSize = 7.2.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                                                Text("${c.tempPcb}°C", color = palette.green, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                                            }
                                            Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(999.dp)).background(palette.well)) {
                                                Box(modifier = Modifier.fillMaxWidth((c.tempPcb / 90f).coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(999.dp)).background(palette.green))
                                            }
                                        }

                                        Column(
                                            modifier = Modifier.weight(1.05f),
                                            horizontalAlignment = Alignment.End,
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = if (dt >= 22) "ΔT +${dt}°C (!)" else "ΔT ${if (dt >= 0) "+" else ""}${dt}°C",
                                                color = if (dt >= 22) palette.amber else palette.cyan,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "${hwFormatter.format(chainHw24h)} HW (24h)",
                                                color = chainCol,
                                                fontSize = 9.8.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = FontFamily.Monospace,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))
                }
            }

            // 5. POOLS DE MINERÍA (STRATUM) INLINE (_pools.html móvil)
            item(key = "md_pools") {
                val pools = detail?.pools.orEmpty()
                val presetActivo = remember(url1, url2, url3) { detectarPresetDesdeUrls(url1, url2, url3) }
                val sugeridos = detail?.workersSugeridos.orEmpty()

                fun guardarPoolsDesdeTarjeta() {
                    if (!online) {
                        onShowToast(mTr("Este ASIC está desconectado. Conéctalo a la red antes de guardar Pools."))
                        return
                    }
                    val defPassSave = if (presetActivo.isNotEmpty()) passOficialParaPreset(presetActivo) else "x"
                    initPoolSnap = listOf(url1, wk1, pw1, url2, wk2, pw2, url3, wk3, pw3)
                    userEditedPools = false
                    executeCommand(
                        "guardar_pools",
                        mapOf(
                            "url1" to url1.trim(), "worker1" to wk1.trim(), "pass1" to pw1.trim().ifEmpty { defPassSave },
                            "url2" to url2.trim(), "worker2" to wk2.trim(), "pass2" to pw2.trim().ifEmpty { defPassSave },
                            "url3" to url3.trim(), "worker3" to wk3.trim(), "pass3" to pw3.trim().ifEmpty { defPassSave }
                        )
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.well.copy(alpha = 0.7f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showPoolsGuia = !showPoolsGuia }
                        ) {
                            MgVectorIcon(icon = MgIconType.POOLS_DB, tint = palette.cyan, size = 16.dp)
                            AutoSizeSingleLineText(
                                text = tr("Pools de Minería"),
                                color = palette.textMain,
                                maxFontSize = 14.sp,
                                minFontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .alpha(if (poolsChanged && online) 1f else 0.45f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (poolsChanged && online) palette.blue else palette.wellDeep)
                                .border(1.dp, if (poolsChanged && online) palette.cyan else palette.border, RoundedCornerShape(7.dp))
                                .clickable(enabled = !sendingCmd && (poolsChanged || !online)) { guardarPoolsDesdeTarjeta() }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            MgVectorIcon(icon = MgIconType.SAVE, tint = if (poolsChanged && online) Color.White else palette.textMuted, size = 12.dp)
                            AutoSizeSingleLineText(
                                text = tr("Guardar"),
                                color = if (poolsChanged && online) Color.White else palette.textMuted,
                                maxFontSize = 11.sp,
                                minFontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (!online) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.amber.copy(alpha = 0.11f))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MgVectorIcon(icon = MgIconType.ALERT_TRIANGLE, tint = palette.amber, size = 14.dp)
                            Text(
                                text = tr("ASIC sin conexión: no podrás guardar cambios de Pools hasta que vuelva a estar en línea."),
                                color = palette.amber,
                                fontSize = 11.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }

                    if (showPoolsGuia) {
                        Text(
                            text = tr("1. Toca un Pool arriba para rellenar los 3 servidores automáticamente.\n2. Escribe tu Worker en el Pool #1 (se copia solo al #2 y #3).\n3. Pulsa Guardar."),
                            color = palette.textSec,
                            fontSize = 11.5.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.blue.copy(alpha = 0.08f))
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }

                    // 5 Plantillas BTC en 1 sola fila proporcional sin puntos grises (texto blanco en inactivas, borde verde en activa)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.well)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        POOL_PRESETS_BTC.forEach { (nombrePreset, urlsPreset) ->
                            val isAct = presetActivo.equals(nombrePreset, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isAct) palette.green.copy(alpha = 0.14f) else palette.card)
                                    .border(
                                        width = if (isAct) 1.5.dp else 1.dp,
                                        color = if (isAct) palette.green else palette.border,
                                        shape = RoundedCornerShape(7.dp)
                                    )
                                    .clickable {
                                        val passOficial = passOficialParaPreset(nombrePreset)
                                        val presetBaseline = detectarPresetDesdeUrls(
                                            initPoolSnap.getOrElse(0) { "" },
                                            initPoolSnap.getOrElse(3) { "" },
                                            initPoolSnap.getOrElse(6) { "" }
                                        )
                                        val isBackToBaselinePreset = presetBaseline.isNotEmpty() && presetBaseline.equals(nombrePreset, ignoreCase = true)
                                        if (isBackToBaselinePreset && !userEditedPools) {
                                            url1 = initPoolSnap.getOrElse(0) { "" }
                                            wk1 = initPoolSnap.getOrElse(1) { "" }
                                            pw1 = initPoolSnap.getOrElse(2) { "123" }
                                            url2 = initPoolSnap.getOrElse(3) { "" }
                                            wk2 = initPoolSnap.getOrElse(4) { "" }
                                            pw2 = initPoolSnap.getOrElse(5) { "123" }
                                            url3 = initPoolSnap.getOrElse(6) { "" }
                                            wk3 = initPoolSnap.getOrElse(7) { "" }
                                            pw3 = initPoolSnap.getOrElse(8) { "" }
                                        } else {
                                            fun nextPassFor(idxSnap: Int, curPw: String, aplicarDefault: Boolean): String {
                                                val trimCur = curPw.trim()
                                                val isStd = trimCur.isEmpty() || trimCur == "x" || trimCur == "123"
                                                if (isBackToBaselinePreset && isStd) {
                                                    return initPoolSnap.getOrElse(idxSnap) { "" }
                                                }
                                                return if (aplicarDefault && isStd) passOficial else curPw
                                            }
                                            url1 = urlsPreset[0]
                                            url2 = urlsPreset[1]
                                            url3 = urlsPreset[2]
                                            pw1 = nextPassFor(2, pw1, true)
                                            pw2 = nextPassFor(5, pw2, true)
                                            pw3 = nextPassFor(8, pw3, true)
                                            if (autoSyncWorker) {
                                                if (isBackToBaselinePreset) {
                                                    wk2 = initPoolSnap.getOrElse(4) { "" }
                                                    wk3 = initPoolSnap.getOrElse(7) { "" }
                                                } else if (wk1.isNotEmpty()) {
                                                    wk2 = wk1
                                                    wk3 = wk1
                                                }
                                            }
                                        }
                                        val claveAplicadaToast = pw1.trim().ifEmpty { passOficial }
                                        onShowToast(mTrf("Plantilla %1\$s aplicada (Clave: %2\$s)", nombrePreset, claveAplicadaToast))
                                    }
                                    .padding(horizontal = 2.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AutoSizeSingleLineText(
                                    text = nombrePreset,
                                    color = if (isAct) palette.green else palette.textMain,
                                    maxFontSize = 10.5.sp,
                                    minFontSize = 7.2.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    // Popover sugerencia de worker libre cuando el campo Worker está vacío y enfocado (visible sobre teclado)
                    val activeEmptyWorkerText = when (focusedWorkerRow) {
                        1 -> wk1.trim().isEmpty()
                        2 -> wk2.trim().isEmpty()
                        3 -> wk3.trim().isEmpty()
                        else -> false
                    }
                    if (sugeridos.isNotEmpty() && focusedWorkerRow != null && activeEmptyWorkerText) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(palette.wellDeep)
                                .border(1.dp, palette.cyan.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tr("💡 Cuentas disponibles de tu granja"),
                                    color = palette.textMain,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .clickable {
                                            focusedWorkerRow = null
                                            focusManager.clearFocus()
                                        }
                                        .padding(4.dp)
                                ) {
                                    MgVectorIcon(icon = MgIconType.CLOSE, tint = palette.textMuted, size = 12.dp)
                                }
                            }
                            sugeridos.forEach { sug ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(palette.card)
                                        .border(1.dp, palette.green.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                                        .clickable {
                                            when (focusedWorkerRow) {
                                                1 -> {
                                                    wk1 = sug
                                                    if (autoSyncWorker) { wk2 = sug; wk3 = sug }
                                                }
                                                2 -> wk2 = sug
                                                3 -> wk3 = sug
                                            }
                                            focusedWorkerRow = null
                                            focusManager.clearFocus()
                                        }
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        MgVectorIcon(icon = MgIconType.USER, tint = palette.cyan, size = 12.dp)
                                        Text(
                                            text = sug,
                                            color = palette.textMain,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    Text(
                                        text = tr("✓ libre para usarlo"),
                                        color = palette.green,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    val totAccPools = remember(pools) { pools.sumOf { it.acc } }
                    val totRejPools = remember(pools) { pools.sumOf { it.rej } }
                    val totSharesPools = totAccPools + totRejPools
                    val pctRejPools = if (totSharesPools > 0) (totRejPools.toDouble() / totSharesPools.toDouble()) * 100.0 else 0.0

                    // Sub-fila compacta: Shares totales + toggle Auto-Sync Worker
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.well.copy(alpha = 0.55f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AutoSizeSingleLineText(
                            text = "${tr("ACEPTADOS")}: ${hwFormatter.format(totAccPools)} · ${tr("RECHAZADOS")}: ${hwFormatter.format(totRejPools)} (${String.format(Locale.US, "%.2f", pctRejPools)}%)",
                            color = palette.textSec,
                            maxFontSize = 10.sp,
                            minFontSize = 7.5.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background((if (autoSyncWorker) palette.cyan else palette.border).copy(alpha = 0.16f))
                                .border(1.dp, if (autoSyncWorker) palette.cyan.copy(alpha = 0.55f) else palette.border, RoundedCornerShape(999.dp))
                                .clickable { autoSyncWorker = !autoSyncWorker }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MgVectorIcon(icon = MgIconType.REFRESH_SYNC, tint = if (autoSyncWorker) palette.cyan else palette.textMuted, size = 11.dp)
                            Text(
                                text = "${tr("Auto")}: ${if (autoSyncWorker) tr("Activa") else tr("Apagada")}",
                                color = if (autoSyncWorker) palette.cyan else palette.textMuted,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    val passPhPreset = if (presetActivo.isNotEmpty()) passOficialParaPreset(presetActivo) else "123"
                    // Tarjetas apiladas completas para Pool #1, #2 y #3 (URL, Worker, Clave, Estado y Shares siempre visibles!)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        MobilePoolCardItem(
                            prio = 1,
                            url = url1,
                            onUrl = { url1 = it; userEditedPools = true },
                            worker = wk1,
                            onWorker = {
                                wk1 = it
                                userEditedPools = true
                                if (autoSyncWorker) { wk2 = it; wk3 = it }
                            },
                            pass = pw1,
                            onPass = {
                                pw1 = it
                                userEditedPools = true
                                if (autoSyncWorker) { pw2 = it; pw3 = it }
                            },
                            passPlaceholder = passPhPreset,
                            poolInfo = pools.getOrNull(0),
                            palette = palette,
                            hwFormatter = hwFormatter,
                            onWorkerFocusChanged = { hasF ->
                                if (hasF) focusedWorkerRow = 1 else if (focusedWorkerRow == 1) focusedWorkerRow = null
                            }
                        )
                        MobilePoolCardItem(
                            prio = 2,
                            url = url2,
                            onUrl = { url2 = it; userEditedPools = true },
                            worker = wk2,
                            onWorker = { wk2 = it; userEditedPools = true },
                            pass = pw2,
                            onPass = { pw2 = it; userEditedPools = true },
                            passPlaceholder = passPhPreset,
                            poolInfo = pools.getOrNull(1),
                            palette = palette,
                            hwFormatter = hwFormatter,
                            onWorkerFocusChanged = { hasF ->
                                if (hasF) focusedWorkerRow = 2 else if (focusedWorkerRow == 2) focusedWorkerRow = null
                            }
                        )
                        MobilePoolCardItem(
                            prio = 3,
                            url = url3,
                            onUrl = { url3 = it; userEditedPools = true },
                            worker = wk3,
                            onWorker = { wk3 = it; userEditedPools = true },
                            pass = pw3,
                            onPass = { pw3 = it; userEditedPools = true },
                            passPlaceholder = passPhPreset,
                            poolInfo = pools.getOrNull(2),
                            palette = palette,
                            hwFormatter = hwFormatter,
                            onWorkerFocusChanged = { hasF ->
                                if (hasF) focusedWorkerRow = 3 else if (focusedWorkerRow == 3) focusedWorkerRow = null
                            }
                        )
                    }
                }
            }

            // 6A. IDENTIDAD Y ESPECIFICACIONES DEL ASIC (_red_info.html tarjeta 1)
            item(key = "md_identidad") {
                val credU = detail?.credUser?.ifEmpty { "root" } ?: "root"
                val credP = detail?.credPass?.ifEmpty { "root" } ?: "root"
                val macVal = detail?.mac ?: initialMiner.mac
                val serVal = detail?.serial ?: "-"
                val fwVal = detail?.firmware ?: initialMiner.firmware
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.card)
                        .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.well.copy(alpha = 0.7f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.weight(1f)) {
                            MgVectorIcon(icon = MgIconType.CHIP_SPEC, tint = palette.cyan, size = 17.dp)
                            AutoSizeSingleLineText(
                                text = tr("Identidad y Especificaciones del ASIC"),
                                color = palette.textMain,
                                maxFontSize = 13.5.sp,
                                minFontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Box(modifier = Modifier.clickable {
                            activeTooltip = InfoTipData(
                                titulo = mTr("Especificaciones de Fábrica"),
                                desc = mTr("Datos físicos extraídos directamente de la tarjeta de control y las placas hash del minero."),
                                rango = mTr("Toca cualquier fila para ver qué significa o copia datos al portapapeles")
                            )
                        }) {
                            StatusPillBadge(tr("OEM"), palette.cyan, showDot = false)
                        }
                    }

                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.clickable {
                            activeTooltip = InfoTipData(mTr("Fabricante / Marca del Equipo"), mTr("Compañía que diseñó y ensambló este minero ASIC."), mTr("Detectado automáticamente según hardware y API"))
                        }) { InfoPairRow(tr("Fabricante / Marca"), marca, palette, valueColor = palette.textMain) }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle.copy(alpha = 0.45f)))
                        Box(modifier = Modifier.clickable {
                            activeTooltip = InfoTipData(mTr("Modelo y Algoritmo del Minero"), mTr("Serie comercial detectada por el firmware."), mTr("Determina el perfil de eficiencia nominal"))
                        }) { InfoPairRow(tr("Modelo Exacto"), mod, palette, valueColor = palette.textMain) }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle.copy(alpha = 0.45f)))
                        Box(modifier = Modifier.clickable {
                            activeTooltip = InfoTipData(mTr("Algoritmo Criptográfico y Moneda"), mTr("Algoritmo matemático que procesa el hardware."), mTr("Solo puedes conectar pools compatibles con este algoritmo"))
                        }) { InfoPairRow(tr("Algoritmo y Moneda"), "${detail?.moneda ?: initialMiner.moneda} (${detail?.algoritmo ?: initialMiner.algoritmo})", palette, valueColor = palette.textMain) }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle.copy(alpha = 0.45f)))
                        Box(modifier = Modifier.clickable {
                            activeTooltip = InfoTipData(mTr("Credenciales del Portal Web Local"), mTr("Usuario y contraseña para iniciar sesión en el panel original vía Web Local."), mTr("Estándar de fábrica: root / root o admin / admin"))
                        }) { InfoPairRow(tr("Acceso Web"), "$credU / $credP", palette, valueColor = palette.textMain) }

                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle.copy(alpha = 0.45f)))
                        InfoPairRow(tr("Versión Firmware"), fwVal, palette)
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle.copy(alpha = 0.45f)))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                tr("Dirección MAC"),
                                color = palette.textMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.clickable {
                                    activeTooltip = InfoTipData(mTr("Dirección Física MAC"), mTr("Identificador único de la tarjeta Ethernet del minero."), mTr("Úsala para reservar IP en el router"))
                                }
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(macVal, color = palette.textMain, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                if (macVal.isNotEmpty() && macVal != "-") {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(palette.blue.copy(alpha = 0.14f))
                                            .border(1.dp, palette.blue.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                                            .clickable { copyText(macVal, mTr("MAC copiada")) }
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        MgVectorIcon(icon = MgIconType.COPY, tint = palette.blue, size = 11.dp)
                                        Text(tr("Copiar"), color = palette.blue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle.copy(alpha = 0.45f)))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                tr("N° de Serie"),
                                color = palette.textMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.clickable {
                                    activeTooltip = InfoTipData(mTr("Número de Serie"), mTr("Código de serie grabado en las placas/equipo para garantía e inventario."), mTr("Registro único de fábrica"))
                                }
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(serVal, color = palette.textMain, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                                if (serVal.isNotEmpty() && serVal != "-") {
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(palette.blue.copy(alpha = 0.14f))
                                            .border(1.dp, palette.blue.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                                            .clickable { copyText(serVal, mTr("Serial copiado")) }
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        MgVectorIcon(icon = MgIconType.COPY, tint = palette.blue, size = 11.dp)
                                        Text(tr("Copiar"), color = palette.blue, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle.copy(alpha = 0.45f)))
                        Box(modifier = Modifier.clickable {
                            activeTooltip = InfoTipData(mTr("Eficiencia Energética Real"), mTr("Relación entre vatios consumidos y potencia de minado en este instante."), mTr("S21: ~16.5 J/TH | S19 Hydro: ~29.5 J/TH"))
                        }) { InfoPairRow(tr("Eficiencia Energética"), "$efi $unEfi", palette, valueColor = palette.purple) }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle.copy(alpha = 0.45f)))
                        if (isHydroCooling) {
                            val hydroSp = parseHydroTemps(fans)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        activeTooltip = InfoTipData(mTr("Circuito de Refrigeración Hydro"), mTr("Muestra la temperatura del refrigerante en Entrada y Salida de las placas."), mTr("Entrada segura: 20°C–42°C | Salida saludable: < 58°C"))
                                    },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AutoSizeSingleLineText(
                                    text = tr("Refrigeración Hydro"),
                                    color = palette.textMuted,
                                    maxFontSize = 12.sp,
                                    minFontSize = 9.5.sp,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                AutoSizeSingleLineText(
                                    text = if (hydroSp != null) "${tr("Entrada")} ${hydroSp.first} / ${tr("Salida")} ${hydroSp.second}" else MgI18n.trCoolingText(fans, LocalAppLang.current),
                                    color = palette.textMain,
                                    maxFontSize = 11.5.sp,
                                    minFontSize = 8.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.padding(start = 8.dp)
                                )
                            }
                        } else {
                            InfoPairRow(tr("Ventiladores"), MgI18n.trCoolingText(fans, LocalAppLang.current), palette, valueColor = palette.textMain)
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AutoSizeSingleLineText(
                                text = "${tr("Tiempo activo:")} ${MgI18n.trApiUptime(uptime, LocalAppLang.current)}",
                                color = palette.textMuted,
                                maxFontSize = 11.sp,
                                minFontSize = 8.2.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.blue.copy(alpha = 0.14f))
                                    .border(1.dp, palette.blue.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                    .clickable {
                                        val ficha = mTrf("Modelo: %1\$s\nIP: %2\$s\nMAC: %3\$s\nSerie: %4\$s\nFirmware: %5\$s", mod, initialMiner.ip, macVal, serVal, fwVal)
                                        copyText(ficha, mTr("Ficha técnica copiada"))
                                    }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                MgVectorIcon(icon = MgIconType.COPY, tint = palette.blue, size = 12.dp)
                                AutoSizeSingleLineText(tr("Copiar Datos"), color = palette.blue, maxFontSize = 11.sp, minFontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // 6B. CONFIGURACIÓN DE RED LAN (_red_info.html móvil 100% + iconos desde 0)
            item(key = "md_red_lan") {
                RedLanConfigCardContent(
                    palette = palette,
                    ipOriginal = initialMiner.ip,
                    netHost = netHost,
                    onNetHost = { netHost = it },
                    isDhcp = isDhcp,
                    onToggleProto = { dhcpOpt ->
                        if (dhcpOpt != isDhcp) {
                            if (dhcpOpt) {
                                if (netIp.isNotBlank() || netMask.isNotBlank() || netGw.isNotBlank() || netDns.isNotBlank()) {
                                    lastStaticNetBackup = listOf(netIp, netMask, netGw, netDns)
                                }
                            } else {
                                val bkp = lastStaticNetBackup
                                if (bkp != null && bkp.any { it.isNotBlank() }) {
                                    netIp = bkp[0]; netMask = bkp[1]; netGw = bkp[2]; netDns = bkp[3]
                                } else {
                                    netIp = ""; netMask = ""; netGw = ""; netDns = ""
                                    ipCheckState = null
                                }
                            }
                            isDhcp = dhcpOpt
                            netFooterNote = if (dhcpOpt) {
                                mTr("DHCP seleccionado. Presiona \"Aplicar Modo DHCP\" para guardar.") to palette.blue
                            } else {
                                mTr("IP Fija seleccionada. Presiona \"Aplicar IP Fija\" para guardar.") to palette.cyan
                            }
                        }
                    },
                    netIp = netIp,
                    onNetIp = {
                        netIp = it
                        ipCheckState = null
                    },
                    netMask = netMask,
                    onNetMask = { netMask = it },
                    netGw = netGw,
                    onNetGw = { netGw = it },
                    netDns = netDns,
                    onNetDns = { netDns = it },
                    initProto = initNetSnap.getOrElse(0) { "2" },
                    netDirty = netDirty,
                    sendingCmd = sendingCmd,
                    checkingIp = checkingIp,
                    ipCheckState = ipCheckState,
                    netFooterNote = netFooterNote,
                    isMinerOnline = online,
                    onAutoConfigIp = {
                        if (isGuest && onRequireAuth != null) {
                            onRequireAuth(mTr("Inicia sesión para configurar IPs LAN en tu granja."))
                            return@RedLanConfigCardContent
                        }
                        if (!online) {
                            onShowToast(mTr("Este ASIC está desconectado. Conéctalo a la red antes de auto-configurar la IP."))
                            return@RedLanConfigCardContent
                        }
                        isDhcp = false
                        val prefix = initialMiner.ip.substringBeforeLast('.', "192.168.0")
                        val gwDetected = detail?.gateway?.takeIf { it.startsWith("$prefix.") } ?: "$prefix.1"
                        if (netIp.isBlank()) netIp = initialMiner.ip
                        netMask = "255.255.255.0"
                        netGw = gwDetected
                        netDns = "8.8.8.8"
                        scope.launch {
                            checkingIp = true
                            val r = AppApiClient.verifyIpOccupied(apiKey, netIp.trim(), initialMiner.ip, agIdActual, fidActual, netGw.trim())
                            checkingIp = false
                            if (r.ok && r.data != null) {
                                ipCheckState = r.data
                                netFooterNote = if (r.data.first == true) {
                                    r.data.second to palette.red
                                } else {
                                    mTrf("Router %1\$s detectado. ¡Presiona Guardar Red!", netGw) to palette.green
                                }
                            }
                        }
                    },
                    onSaveNet = {
                        if (isGuest && onRequireAuth != null) {
                            onRequireAuth(mTr("Inicia sesión para guardar cambios de red en tus equipos."))
                            return@RedLanConfigCardContent
                        }
                        if (!online) {
                            onShowToast(mTr("Este ASIC está desconectado. Conéctalo a la red antes de modificar IP o DHCP."))
                            return@RedLanConfigCardContent
                        }
                        if (!isDhcp) {
                            if (!isValidIpv4Addr(netIp) || !isValidIpv4Addr(netMask) || !isValidIpv4Addr(netGw)) {
                                onShowToast(mTr("Completa IPv4, Máscara y Puerta de enlace válidos (o usa Auto-Configurar IP Fija)"))
                                return@RedLanConfigCardContent
                            }
                        }
                        initNetSnap = listOf(if (isDhcp) "1" else "2", netHost, netIp, netMask, netGw, netDns)
                        netFooterNote = if (isDhcp) {
                            mTr("Enviando orden DHCP al minero...") to palette.cyan
                        } else {
                            mTr("Configuración IP Fija enviada al minero.") to palette.green
                        }
                        executeCommand(
                            "set_network",
                            mapOf(
                                "hostname" to netHost.trim().ifEmpty { "Antminer" },
                                "proto" to (if (isDhcp) "1" else "2"),
                                "nip" to (if (isDhcp) "" else netIp.trim()),
                                "mask" to (if (isDhcp) "" else netMask.trim().ifEmpty { "255.255.255.0" }),
                                "gw" to (if (isDhcp) "" else netGw.trim()),
                                "dns" to (if (isDhcp) "" else netDns.trim().ifEmpty { "8.8.8.8" })
                            )
                        )
                    },
                    onShowTooltip = { activeTooltip = it }
                )
            }

            // 7. WATCHDOG INDIVIDUAL (.wd-card-pro)
            item(key = "md_watchdog") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.card)
                        .border(1.dp, if (wdCuar) palette.red.copy(alpha = 0.6f) else palette.border, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                    MgVectorIcon(icon = MgIconType.RESTART, tint = palette.blue, size = 15.dp)
                                    AutoSizeSingleLineText(tr("Watchdog Individual"), color = palette.textMain, maxFontSize = 13.5.sp, minFontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                                }
                                Text(
                                    text = "IP: ${initialMiner.ip}",
                                    color = palette.textMuted,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            if (wdCuar) {
                                StatusPillBadge(tr("EN CUARENTENA"), palette.red, showDot = false)
                            }
                            Text(
                                text = tr("Permite o excluye a este equipo del auto-reinicio configurado en Alertas."),
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }

                        if (wdCuar) {
                            GradientActionButton(icon = MgIconType.PLAY, label = tr("Liberar"), palette = palette, accent = palette.green) {
                                saveProtection(corteOn, wdOn, liberar = true)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.well)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (wdOn) tr("● Permitido (Activo)") else tr("○ Excluido (Apagado)"),
                            color = if (wdOn) palette.green else palette.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Switch(
                            checked = wdOn,
                            onCheckedChange = { next ->
                                wdOn = next
                                saveProtection(corteOn, next)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = palette.green,
                                checkedTrackColor = palette.green.copy(alpha = 0.25f)
                            )
                        )
                    }
                }
            }

            // 8. CONSOLA DE DIAGNÓSTICO (_panel_control.html al final, sin sección legacy de overclock)
            item(key = "md_log_console") {
                SectionCard(palette = palette, modifier = Modifier.padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        MgVectorIcon(icon = MgIconType.TERMINAL, tint = palette.cyan, size = 16.dp)
                        Text(tr("Consola de Diagnóstico:"), color = palette.textMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    if (!online) {
                        Text(
                            text = tr("⚠️ Equipo sin conexión: los registros en vivo requieren que el ASIC esté en línea."),
                            color = palette.amber,
                            fontSize = 11.sp,
                            lineHeight = 14.sp
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.wellDeep)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        val tabsRow1 = listOf("get_log" to tr("Registro Kernel"), "hlog" to tr("hlog (Placas)"))
                        val tabsRow2 = listOf("clog" to tr("clog (Control)"), "dlog" to tr("dlog (Depuración)"))
                        listOf(tabsRow1, tabsRow2).forEach { pairRow ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                pairRow.forEach { (cmd, lbl) ->
                                    val isAct = activeLogTab == cmd
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (isAct) palette.cyan.copy(alpha = 0.16f) else palette.card)
                                            .border(1.dp, if (isAct) palette.cyan else palette.border, RoundedCornerShape(7.dp))
                                            .clickable { requestDiagLog(cmd) }
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AutoSizeSingleLineText(
                                            text = lbl,
                                            color = if (isAct) palette.cyan else palette.textMain,
                                            maxFontSize = 11.5.sp,
                                            minFontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (activeLogTab != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            ProInputField(
                                value = logFilter,
                                onValueChange = { logFilter = it },
                                placeholder = tr("Buscar en el registro (ej. temp, error)..."),
                                palette = palette,
                                modifier = Modifier.weight(1f)
                            )
                            FilterPill(tr("⚠️ Errores"), logSoloErrores, palette, palette.red) {
                                logSoloErrores = !logSoloErrores
                            }
                            Text(
                                text = tr("Copiar"),
                                color = palette.cyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.border, RoundedCornerShape(7.dp))
                                    .clickable { if (logContent.isNotEmpty()) copyText(logContent, mTr("Registro copiado")) }
                                    .padding(horizontal = 10.dp, vertical = 9.dp)
                            )
                        }
                        val shownLog = remember(logContent, logFilter, logSoloErrores) {
                            val lines = logContent.lines()
                            val afterErr = if (!logSoloErrores) lines else lines.filter { ln ->
                                val l = ln.lowercase()
                                l.contains("error") || l.contains("fail") || l.contains("warn") ||
                                    l.contains("fatal") || l.contains("crc") || l.contains("dead") ||
                                    l.contains("timeout") || l.contains("throttl") || l.contains("reject")
                            }
                            val afterQ = if (logFilter.isBlank()) afterErr else afterErr.filter { it.contains(logFilter, ignoreCase = true) }
                            if (logContent.isEmpty()) "" else afterQ.joinToString("\n").ifEmpty { mTr("Sin líneas coincidentes con el filtro") }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 130.dp, max = 260.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.wellDeep)
                                .border(1.dp, palette.cyan.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp)
                        ) {
                            Text(
                                text = if (loadingLog && shownLog.isEmpty()) tr("Cargando registro...") else shownLog,
                                color = if (logSoloErrores) palette.amber else palette.green,
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
            }
            }
        }
        }
    }
}

@Composable
private fun HeaderCmdPill(
    label: String,
    icon: MgIconType,
    color: Color,
    palette: MgPalette,
    modifier: Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.35f), RoundedCornerShape(7.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MgVectorIcon(icon = icon, tint = color, size = 12.dp)
        Spacer(modifier = Modifier.width(3.dp))
        AutoSizeSingleLineText(
            text = label,
            color = color,
            maxFontSize = 10.5.sp,
            minFontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun HeaderMiniSwitch(
    label: String,
    icon: MgIconType,
    checked: Boolean,
    activeColor: Color,
    palette: MgPalette,
    modifier: Modifier,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.well)
            .border(1.dp, if (checked) activeColor.copy(alpha = 0.55f) else palette.border, RoundedCornerShape(14.dp))
            .clickable { onToggle(!checked) }
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MgVectorIcon(icon = icon, tint = if (checked) activeColor else palette.textMuted, size = 11.dp)
        Spacer(modifier = Modifier.width(3.dp))
        AutoSizeSingleLineText(
            text = label,
            color = palette.textMain,
            maxFontSize = 10.sp,
            minFontSize = 7.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(width = 24.dp, height = 13.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(if (checked) activeColor else palette.border),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .padding(2.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

@Composable
private fun MiniInlineStat(
    label: String,
    value: String,
    color: Color,
    palette: MgPalette,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 2.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, color = palette.textMuted, fontSize = 11.sp)
        Text(value, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun BoardMetricBar(
    label: String,
    valueText: String,
    fraction: Float,
    barColor: Color,
    palette: MgPalette,
    modifier: Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = palette.textMuted, fontSize = 9.5.sp)
            Text(valueText, color = barColor, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, maxLines = 1)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.wellDeep)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun InlinePoolEditorCard(
    prio: Int,
    titulo: String,
    url: String,
    onUrl: (String) -> Unit,
    worker: String,
    onWorker: (String) -> Unit,
    pass: String,
    onPass: (String) -> Unit,
    passPlaceholder: String = "123",
    poolInfo: PoolInfo?,
    palette: MgPalette,
    workerSuggestions: List<String> = emptyList(),
    onCopy: (String) -> Unit
) {
    val alive = poolInfo?.status?.equals("Alive", ignoreCase = true) == true || poolInfo?.status?.equals("Active", ignoreCase = true) == true
    val acc = poolInfo?.acc ?: 0
    val rej = poolInfo?.rej ?: 0
    val tot = acc + rej
    val pctRej = if (tot > 0) (rej.toDouble() / tot.toDouble()) * 100.0 else 0.0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.well)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(palette.blue.copy(alpha = 0.2f))
                        .border(1.dp, palette.blue.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("$prio", color = palette.blue, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                }
                Text(titulo, color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (tot > 0) {
                    Text(
                        text = trf("%1\$d acept. · %2\$s%% rech.", acc, String.format(Locale.US, "%.2f", pctRej)),
                        color = if (pctRej > 1.5) palette.red else palette.textMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                StatusPillBadge(MgI18n.trPoolStatus(poolInfo?.status, LocalAppLang.current), if (alive) palette.green else palette.red, showDot = true)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ProInputField(
                value = url,
                onValueChange = onUrl,
                placeholder = "stratum+tcp://...",
                palette = palette,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = tr("Copiar"),
                color = palette.cyan,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                    .clickable { if (url.isNotEmpty()) onCopy(url) }
                    .padding(horizontal = 8.dp, vertical = 9.dp)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProInputField(worker, onWorker, tr("Cuenta.001"), palette, tr("Worker"), modifier = Modifier.weight(1.45f))
            ProInputField(pass, onPass, passPlaceholder, palette, tr("Clave"), modifier = Modifier.weight(0.55f))
        }

        if (workerSuggestions.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                workerSuggestions.forEach { sug ->
                    val isSame = worker.trim().equals(sug, ignoreCase = true)
                    Text(
                        text = if (isSame) "✓ $sug" else trf("Usar %1\$s (libre)", sug),
                        color = if (isSame) palette.green else palette.cyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isSame) palette.green.copy(alpha = 0.14f) else palette.card)
                            .border(1.dp, if (isSame) palette.green else palette.cyan.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                            .clickable { onWorker(sug) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

private fun normalizarFabricanteAsic(marca: String, modelo: String): String {
    val raw = marca.trim()
    val rawLow = raw.lowercase()
    val txt = "$raw $modelo".lowercase()
    val genericos = setOf("", "antminer", "bitmain antminer", "whatsminer", "microbt whatsminer", "avalon", "avalonminer", "canaan avalon", "asic oem", "asic estándar", "asic estandar", "desconocido", "-", "miner", "asic")
    if (rawLow !in genericos) {
        return when {
            "bitmain" in rawLow || "antminer" in rawLow -> "Bitmain"
            "microbt" in rawLow || "whatsminer" in rawLow -> "MicroBT"
            "canaan" in rawLow || "avalon" in rawLow -> "Canaan"
            else -> raw
        }
    }
    return when {
        listOf("avalon", "canaan", "q90", "a10", "a11", "a12", "a13", "a14", "a15", "nano3").any { it in txt } -> "Canaan"
        listOf("whatsminer", "microbt", "btminer", "m20", "m21", "m30", "m31", "m32", "m33", "m50", "m53", "m60", "m63", "m66").any { it in txt } -> "MicroBT"
        listOf("antminer", "bitmain", "bmminer", "s19", "s21", "t19", "t21", "s17", "s9", "l7", "l9", "z15", "ka3", "d7", "d9", "al1").any { it in txt } -> "Bitmain"
        listOf("elphapex", "dg1", "dg home").any { it in txt } -> "ElphaPex"
        listOf("iceriver", "ks0", "ks1", "ks2", "ks3", "ks5").any { it in txt } -> "IceRiver"
        listOf("goldshell", "box").any { it in txt } -> "Goldshell"
        listOf("fluminer", "flux").any { it in txt } -> "Fluminer"
        listOf("jasminer", "x4", "x16", "x44").any { it in txt } -> "Jasminer"
        listOf("innosilicon", "t2t", "t3").any { it in txt } -> "Innosilicon"
        listOf("ipollo", "v1", "g1").any { it in txt } -> "iPollo"
        listOf("bombax", "ez100").any { it in txt } -> "Bombax"
        listOf("ebang", "ebit").any { it in txt } -> "Ebang"
        listOf("dragonmint", "halong").any { it in txt } -> "Halong Mining"
        listOf("bitaxe", "nerdaxe", "nerdqaxe", "esp-miner").any { it in txt } -> "OSMU (Bitaxe)"
        else -> mTr("ASIC Estándar")
    }
}

private fun soportaMatrizChips(marca: String, modelo: String, chips: Int): Boolean {
    if (chips <= 0) return false
    val norm = "$marca $modelo".lowercase()
    val excluidos = listOf("whatsminer", "microbt", "avalon", "canaan", "ebang", "fluminer", "iceriver", "goldshell")
    if (excluidos.any { it in norm }) return false
    val compatibles = listOf("antminer", "bitmain", "s19", "s21", "t19", "t21", "s17", "s9", "l7", "l9", "z15")
    return compatibles.any { it in norm }
}

internal fun isValidIpv4Addr(ip: String): Boolean {
    val parts = ip.trim().split('.')
    if (parts.size != 4) return false
    return parts.all { part ->
        val n = part.toIntOrNull() ?: return@all false
        n in 0..255 && part == n.toString()
    }
}

private fun autoChipsPerRow(numChips: Int): Int {
    val ordenPreferido = listOf(16, 14, 15, 12, 18, 19, 11, 10, 9, 8, 13)
    for (c in ordenPreferido) {
        if (numChips % c == 0 && (numChips / c) >= 2) return c
    }
    var mejorC = 12
    var menorHuecos = 999
    for (c in 10..16) {
        val rem = numChips % c
        val huecos = if (rem == 0) 0 else (c - rem)
        if (huecos < menorHuecos) {
            menorHuecos = huecos
            mejorC = c
        }
    }
    return mejorC
}

@Composable
private fun BitmainChipMatrixDialog(
    cadena: CadenaInfo,
    palette: MgPalette,
    onDismiss: () -> Unit
) {
    val numChips = cadena.chips.coerceAtLeast(1)
    val esOnline = cadena.hr > 0.0
    val hwVal = cadena.hw
    val errModulo = if (hwVal > 15) kotlin.math.max(8, numChips / kotlin.math.min(hwVal, 6)) else Int.MAX_VALUE
    val perRow = remember(numChips) { autoChipsPerRow(numChips) }
    val (chipsOk, chipsErr, rows) = remember(numChips, esOnline, hwVal, perRow) {
        var okCnt = 0
        var errCnt = 0
        val totalRows = (numChips + perRow - 1) / perRow
        val computedRows = (0 until totalRows).map { r ->
            val startIdx = r * perRow + 1
            val endIdx = kotlin.math.min(numChips, (r + 1) * perRow)
            val syms = (startIdx..endIdx).map { i ->
                when {
                    !esOnline -> '-'
                    hwVal > 15 && (i % errModulo) == 0 -> {
                        errCnt++
                        'x'
                    }
                    else -> {
                        okCnt++
                        'o'
                    }
                }
            }
            startIdx to syms
        }
        Triple(okCnt, errCnt, computedRows)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(trf("Estado ASIC — Cadena #%1\$d", cadena.id), color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                StatusPillBadge(if (esOnline) tr("OPERANDO") else tr("DETENIDA"), if (esOnline) palette.green else palette.red, showDot = false)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.well)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(7.dp))
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("ASIC#: $numChips", color = palette.textMain, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text(trf("● %1\$d Sanos", chipsOk), color = palette.green, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text("● $chipsErr x", color = if (chipsErr > 0) palette.red else palette.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text("HW: $hwVal", color = if (hwVal > 20) palette.red else palette.textMain, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 270.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.wellDeep)
                        .border(1.dp, palette.cyan.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rows.forEach { (startIdx, syms) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${startIdx}:".padStart(4),
                                color = palette.textMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(26.dp)
                            )
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(1.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                for (colIdx in 0 until perRow) {
                                    val ch = syms.getOrNull(colIdx)
                                    Box(
                                        modifier = Modifier.weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (ch != null) {
                                            Text(
                                                text = ch.toString(),
                                                color = when (ch) {
                                                    'o' -> palette.green
                                                    'x' -> palette.red
                                                    else -> palette.textMuted
                                                },
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontFamily = FontFamily.Monospace,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(tr("o = Normal (Sano)"), color = palette.green, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text(tr("x = Error HW"), color = palette.red, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                    Text(tr("- = Apagado"), color = palette.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(tr("Cerrar"), color = palette.cyan, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun ProKpiCompact3Col(
    modifier: Modifier,
    icon: MgIconType,
    iconTint: Color,
    title: String,
    titleCandidates: List<String> = listOf(title),
    badge: String,
    badgeColor: Color,
    value: String,
    unit: String,
    valueColor: Color,
    sub: String,
    palette: MgPalette,
    progressFraction: Float? = null,
    progressColor: Color = iconTint,
    onClick: (() -> Unit)? = null,
    customBody: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 7.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Fila 1: Icono + Título autoajustable (prioriza palabra completa, recorta solo si falta espacio) + Badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.weight(1f)
            ) {
                MgVectorIcon(icon = icon, tint = iconTint, size = 10.5.dp)
                AdaptiveCandidateText(
                    candidates = titleCandidates,
                    color = palette.textMuted,
                    maxFontSize = 8.6.sp,
                    minFontSize = 6.3.sp,
                    fontWeight = FontWeight.Bold,
                    safetyPaddingDp = 1.dp,
                    modifier = Modifier.weight(1f)
                )
            }
            if (badge.isNotEmpty()) {
                Text(
                    text = badge,
                    color = badgeColor,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeColor.copy(alpha = 0.14f))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        if (customBody != null) {
            customBody()
        } else {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = value,
                    color = valueColor,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
                if (unit.isNotEmpty()) {
                    AutoSizeSingleLineText(
                        text = unit,
                        color = palette.textMuted,
                        maxFontSize = 9.sp,
                        minFontSize = 6.8.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 1.dp).weight(1f, fill = false)
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            if (progressFraction != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.wellDeep)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(progressColor)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
            }
            if (sub.isNotEmpty()) {
                AutoSizeSingleLineText(
                    text = sub,
                    color = palette.textMuted,
                    maxFontSize = 8.8.sp,
                    minFontSize = 6.8.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MobilePoolCardItem(
    prio: Int,
    url: String,
    onUrl: (String) -> Unit,
    worker: String,
    onWorker: (String) -> Unit,
    pass: String,
    onPass: (String) -> Unit,
    passPlaceholder: String = "123",
    poolInfo: PoolInfo?,
    palette: MgPalette,
    hwFormatter: NumberFormat,
    onWorkerFocusChanged: (Boolean) -> Unit
) {
    val alive = poolInfo?.status?.equals("Alive", ignoreCase = true) == true || poolInfo?.status?.equals("Active", ignoreCase = true) == true
    val acc = poolInfo?.acc ?: 0
    val rej = poolInfo?.rej ?: 0
    val tot = acc + rej
    val pctRej = if (tot > 0) (rej.toDouble() / tot.toDouble()) * 100.0 else 0.0
    val okFrac = if (tot > 0) (acc.toDouble() / tot.toDouble()).toFloat().coerceIn(0f, 1f) else if (alive) 1f else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.wellDeep)
            .border(1.dp, if (alive) palette.green.copy(alpha = 0.28f) else palette.borderSubtle, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        // Fila 1: Prioridad + Estado + Shares
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.blue.copy(alpha = 0.14f))
                    .border(1.dp, palette.blue.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("#$prio", color = palette.blue, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
            }
            StatusPillBadge(MgI18n.trPoolStatus(poolInfo?.status, LocalAppLang.current), if (alive) palette.green else palette.red, showDot = true)
            Spacer(modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = hwFormatter.format(acc),
                        color = palette.green,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        text = "${hwFormatter.format(rej)} (${String.format(Locale.US, "%.2f", pctRej)}%)",
                        color = if (pctRej > 1.5) palette.red else palette.textMuted,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Box(
                    modifier = Modifier
                        .width(106.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.red.copy(alpha = 0.30f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(okFrac)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.green)
                    )
                }
            }
        }

        // Fila 2: Dirección Stratum (URL) completa
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = tr("DIRECCIÓN STRATUM (URL)"),
                color = palette.textMuted,
                fontSize = 8.8.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            MobilePoolCompactField(
                value = url,
                onValueChange = onUrl,
                placeholder = if (prio == 1) "stratum+tcp://..." else trf("Pool respaldo %1\$d...", prio),
                palette = palette,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Fila 3: Worker (ancho amplio) + Clave al lado (sin ocultar nada!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1.75f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = tr("WORKER (USUARIO)"),
                    color = palette.textMuted,
                    fontSize = 8.8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MobilePoolCompactField(
                    value = worker,
                    onValueChange = onWorker,
                    placeholder = tr("Cuenta.001"),
                    palette = palette,
                    onFocusChanged = onWorkerFocusChanged,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Column(modifier = Modifier.weight(0.75f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = tr("CLAVE"),
                    color = palette.textMuted,
                    fontSize = 8.8.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                MobilePoolCompactField(
                    value = pass,
                    onValueChange = onPass,
                    placeholder = passPlaceholder,
                    palette = palette,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MobilePoolCompactField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: MgPalette,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.wellDeep)
            .border(1.dp, palette.border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, color = palette.textMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.textMain,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                ),
                cursorBrush = SolidColor(palette.cyan),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (onFocusChanged != null) {
                            Modifier.onFocusChanged { st -> onFocusChanged(st.isFocused) }
                        } else Modifier
                    )
            )
        }
    }
}

@Composable
fun RedLanSingleController(
    context: Context,
    palette: MgPalette,
    apiKey: String,
    ownerKey: String,
    initialMiner: MineroItem,
    onUnauthorized: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val cacheScope = "${initialMiner.agentId}_${initialMiner.farmId}"
    val isGuest = apiKey.isEmpty()
    var detail by remember(initialMiner.agentId, initialMiner.ip, isGuest) {
        mutableStateOf(
            if (isGuest) DemoFleetData.detailFor(initialMiner, "24h")
            else AppCacheStore.loadMinerDetail(context, ownerKey, initialMiner.ip, "24h", cacheScope)
        )
    }
    var refreshTick by remember { mutableIntStateOf(0) }
    var sendingCmd by remember { mutableStateOf(false) }
    var ipCheckState by remember { mutableStateOf<Pair<Boolean?, String>?>(null) }
    var checkingIp by remember { mutableStateOf(false) }
    var netSynced by remember(initialMiner.ip) { mutableStateOf(false) }
    val initIsDhcp = remember(initialMiner.ip) { initialMiner.netProto.equals("DHCP", ignoreCase = true) }
    var isDhcp by remember(initialMiner.ip) { mutableStateOf(initIsDhcp) }
    var netHost by remember(initialMiner.ip) { mutableStateOf(initialMiner.hostname.takeIf { it != "-" } ?: "Antminer") }
    var netIp by remember(initialMiner.ip) { mutableStateOf(if (initIsDhcp) "" else initialMiner.ip) }
    var netMask by remember(initialMiner.ip) { mutableStateOf(if (initIsDhcp) "" else initialMiner.netmask.ifEmpty { "255.255.255.0" }) }
    var netGw by remember(initialMiner.ip) { mutableStateOf(if (initIsDhcp) "" else initialMiner.gateway.ifEmpty { "192.168.0.1" }) }
    var netDns by remember(initialMiner.ip) { mutableStateOf(if (initIsDhcp) "" else initialMiner.dns.ifEmpty { "8.8.8.8" }) }
    var lastStaticNetBackup by remember(initialMiner.ip) {
        mutableStateOf(
            if (initIsDhcp) null
            else listOf(initialMiner.ip, initialMiner.netmask.ifEmpty { "255.255.255.0" }, initialMiner.gateway.ifEmpty { "192.168.0.1" }, initialMiner.dns.ifEmpty { "8.8.8.8" })
        )
    }
    var initNetSnap by remember(initialMiner.ip) {
        mutableStateOf(listOf(if (initIsDhcp) "1" else "2", netHost, netIp, netMask, netGw, netDns))
    }
    val netDirty = remember(isDhcp, netHost, netIp, netMask, netGw, netDns, initNetSnap) {
        val initProto = initNetSnap.getOrElse(0) { "2" }
        val curProto = if (isDhcp) "1" else "2"
        if (curProto != initProto) true
        else if (isDhcp) netHost.trim() != initNetSnap.getOrElse(1) { "" }.trim()
        else listOf(curProto, netHost.trim(), netIp.trim(), netMask.trim(), netGw.trim(), netDns.trim()) != initNetSnap.map { it.trim() }
    }
    var netFooterNote by remember(initialMiner.ip) { mutableStateOf<Pair<String, Color>?>(null) }
    var activeTooltip by remember { mutableStateOf<InfoTipData?>(null) }

    activeTooltip?.let { tip ->
        SmartInfoTooltipDialog(tip = tip, palette = palette) { activeTooltip = null }
    }

    LaunchedEffect(initialMiner.agentId, initialMiner.ip, refreshTick, isGuest) {
        if (isGuest) {
            detail = DemoFleetData.detailFor(initialMiner, "24h")
            return@LaunchedEffect
        }
        val res = AppApiClient.fetchMinerDetail(apiKey, initialMiner.ip, "24h", initialMiner.farmId, initialMiner.agentId)
        if (res.unauthorized) { onUnauthorized(); return@LaunchedEffect }
        if (res.ok && res.data != null) {
            detail = res.data
            res.rawJson?.let { AppCacheStore.saveMinerDetail(context, ownerKey, initialMiner.ip, "24h", it, cacheScope) }
        }
    }
    LaunchedEffect(detail?.ts) {
        val d = detail ?: return@LaunchedEffect
        if (!netSynced) {
            val dhcpSrv = d.netProto.equals("DHCP", ignoreCase = true)
            isDhcp = dhcpSrv
            netHost = d.hostname.takeIf { it != "-" } ?: "Antminer"
            if (dhcpSrv) {
                netIp = ""; netMask = ""; netGw = ""; netDns = ""; lastStaticNetBackup = null
            } else {
                netIp = d.ip.ifEmpty { initialMiner.ip }
                netMask = d.netmask.ifEmpty { "255.255.255.0" }
                netGw = d.gateway.ifEmpty { "192.168.0.1" }
                netDns = d.dns.ifEmpty { "8.8.8.8" }
                lastStaticNetBackup = listOf(netIp, netMask, netGw, netDns)
            }
            initNetSnap = listOf(if (dhcpSrv) "1" else "2", netHost, netIp, netMask, netGw, netDns)
            netSynced = true
        }
    }
    LaunchedEffect(isDhcp, netIp, netGw, netSynced, isGuest) {
        if (isGuest || isDhcp) { ipCheckState = null; checkingIp = false; return@LaunchedEffect }
        val ipClean = netIp.trim()
        if (!isValidIpv4Addr(ipClean)) { ipCheckState = null; checkingIp = false; return@LaunchedEffect }
        if (ipClean == initialMiner.ip) { ipCheckState = false to mTr("IP Libre"); checkingIp = false; return@LaunchedEffect }
        delay(450L)
        checkingIp = true
        val agId = detail?.agentId?.ifEmpty { initialMiner.agentId } ?: initialMiner.agentId
        val fId = detail?.farmId?.ifEmpty { initialMiner.farmId } ?: initialMiner.farmId
        val r = AppApiClient.verifyIpOccupied(apiKey, ipClean, initialMiner.ip, agId, fId, netGw.trim())
        checkingIp = false
        if (r.ok && r.data != null) ipCheckState = r.data
    }

    val agIdActual = detail?.agentId?.ifEmpty { initialMiner.agentId } ?: initialMiner.agentId
    val fidActual = detail?.farmId?.ifEmpty { initialMiner.farmId } ?: initialMiner.farmId
    val isCurOnline = detail?.online ?: initialMiner.online
    RedLanConfigCardContent(
        palette = palette,
        ipOriginal = initialMiner.ip,
        netHost = netHost,
        onNetHost = { netHost = it },
        isDhcp = isDhcp,
        onToggleProto = { dhcpOpt ->
            if (dhcpOpt != isDhcp) {
                if (dhcpOpt) {
                    if (netIp.isNotBlank() || netMask.isNotBlank() || netGw.isNotBlank() || netDns.isNotBlank()) {
                        lastStaticNetBackup = listOf(netIp, netMask, netGw, netDns)
                    }
                } else {
                    val bkp = lastStaticNetBackup
                    if (bkp != null && bkp.any { it.isNotBlank() }) {
                        netIp = bkp[0]; netMask = bkp[1]; netGw = bkp[2]; netDns = bkp[3]
                    } else {
                        netIp = ""; netMask = ""; netGw = ""; netDns = ""
                        ipCheckState = null
                    }
                }
                isDhcp = dhcpOpt
                netFooterNote = if (dhcpOpt) mTr("DHCP seleccionado. Presiona \"Aplicar Modo DHCP\" para guardar.") to palette.blue
                else mTr("IP Fija seleccionada. Presiona \"Aplicar IP Fija\" para guardar.") to palette.cyan
            }
        },
        netIp = netIp,
        onNetIp = { netIp = it; ipCheckState = null },
        netMask = netMask,
        onNetMask = { netMask = it },
        netGw = netGw,
        onNetGw = { netGw = it },
        netDns = netDns,
        onNetDns = { netDns = it },
        initProto = initNetSnap.getOrElse(0) { "2" },
        netDirty = netDirty,
        sendingCmd = sendingCmd,
        checkingIp = checkingIp,
        ipCheckState = ipCheckState,
        netFooterNote = netFooterNote,
        isMinerOnline = isCurOnline,
        onAutoConfigIp = {
            if (isGuest && onRequireAuth != null) {
                onRequireAuth(mTr("Inicia sesión para configurar IPs LAN en tu granja."))
                return@RedLanConfigCardContent
            }
            if (!isCurOnline) {
                onShowToast(mTr("Este ASIC está desconectado. Conéctalo a la red antes de auto-configurar la IP."))
                return@RedLanConfigCardContent
            }
            isDhcp = false
            val prefix = initialMiner.ip.substringBeforeLast('.', "192.168.0")
            val gwDetected = detail?.gateway?.takeIf { it.startsWith("$prefix.") } ?: "$prefix.1"
            if (netIp.isBlank()) netIp = initialMiner.ip
            netMask = "255.255.255.0"; netGw = gwDetected; netDns = "8.8.8.8"
            scope.launch {
                checkingIp = true
                val r = AppApiClient.verifyIpOccupied(apiKey, netIp.trim(), initialMiner.ip, agIdActual, fidActual, netGw.trim())
                checkingIp = false
                if (r.ok && r.data != null) {
                    ipCheckState = r.data
                    netFooterNote = if (r.data.first == true) r.data.second to palette.red
                    else mTrf("Router %1\$s detectado. ¡Presiona Guardar Red!", netGw) to palette.green
                }
            }
        },
        onSaveNet = {
            if (isGuest && onRequireAuth != null) {
                onRequireAuth(mTr("Inicia sesión para guardar cambios de red en tus equipos."))
                return@RedLanConfigCardContent
            }
            if (!isCurOnline) {
                onShowToast(mTr("Este ASIC está desconectado. Conéctalo a la red antes de modificar IP o DHCP."))
                return@RedLanConfigCardContent
            }
            if (!isDhcp && (!isValidIpv4Addr(netIp) || !isValidIpv4Addr(netMask) || !isValidIpv4Addr(netGw))) {
                onShowToast(mTr("Completa IPv4, Máscara y Puerta de enlace válidos (o usa Auto-Configurar IP Fija)"))
                return@RedLanConfigCardContent
            }
            initNetSnap = listOf(if (isDhcp) "1" else "2", netHost, netIp, netMask, netGw, netDns)
            netFooterNote = if (isDhcp) mTr("Enviando orden DHCP al minero...") to palette.cyan
            else mTr("Configuración IP Fija enviada al minero.") to palette.green
            sendingCmd = true
            scope.launch {
                val res = AppApiClient.sendMinerCommand(
                    apiKey, initialMiner.ip, "set_network", agIdActual,
                    mapOf(
                        "hostname" to netHost.trim().ifEmpty { "Antminer" },
                        "proto" to (if (isDhcp) "1" else "2"),
                        "nip" to (if (isDhcp) "" else netIp.trim()),
                        "mask" to (if (isDhcp) "" else netMask.trim().ifEmpty { "255.255.255.0" }),
                        "gw" to (if (isDhcp) "" else netGw.trim()),
                        "dns" to (if (isDhcp) "" else netDns.trim().ifEmpty { "8.8.8.8" })
                    )
                )
                sendingCmd = false
                if (res.unauthorized) { onUnauthorized(); return@launch }
                onShowToast(if (res.ok) (res.data ?: mTr("Orden enviada")) else (res.errorMsg ?: mTr("Error")))
                if (res.ok) refreshTick++
            }
        },
        onShowTooltip = { activeTooltip = it }
    )
}

@Composable
internal fun RedLanConfigCardContent(
    palette: MgPalette,
    ipOriginal: String,
    netHost: String,
    onNetHost: (String) -> Unit,
    isDhcp: Boolean,
    onToggleProto: (Boolean) -> Unit,
    netIp: String,
    onNetIp: (String) -> Unit,
    netMask: String,
    onNetMask: (String) -> Unit,
    netGw: String,
    onNetGw: (String) -> Unit,
    netDns: String,
    onNetDns: (String) -> Unit,
    initProto: String,
    netDirty: Boolean,
    sendingCmd: Boolean,
    checkingIp: Boolean,
    ipCheckState: Pair<Boolean?, String>?,
    netFooterNote: Pair<String, Color>?,
    isMinerOnline: Boolean = true,
    onAutoConfigIp: () -> Unit,
    onSaveNet: () -> Unit,
    onShowTooltip: (InfoTipData) -> Unit
) {
    val redPrimaryBtnLabel = when {
        !netDirty -> tr("Guardar Red")
        isDhcp -> tr("Aplicar Modo DHCP")
        initProto == "1" -> tr("Aplicar IP Fija")
        else -> tr("Aplicar Cambios de Red")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.well.copy(alpha = 0.7f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                MgVectorIcon(icon = MgIconType.LAN_GLOBE, tint = palette.cyan, size = 17.dp)
                AutoSizeSingleLineText(
                    text = tr("Configuración de Red LAN"),
                    color = palette.textMain,
                    maxFontSize = 13.8.sp,
                    minFontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }
            Box(
                modifier = Modifier.clickable {
                    onShowTooltip(
                        InfoTipData(
                            titulo = mTr("🌐 Protocolo de Asignación IP"),
                            desc = mTr("En granjas profesionales se recomienda IP Fija (Estática) para que el minero nunca cambie de dirección tras un corte de luz."),
                            rango = mTr("Estática = IP fija permanente | DHCP = Asignada por router")
                        )
                    )
                }
            ) {
                StatusPillBadge(
                    text = if (isDhcp) tr("Modo DHCP") else tr("Modo IP Fija"),
                    color = if (isDhcp) palette.blue else palette.cyan,
                    showDot = true
                )
            }
        }

        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            if (!isMinerOnline) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.amber.copy(alpha = 0.11f))
                        .border(1.dp, palette.amber.copy(alpha = 0.42f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.ALERT_TRIANGLE, tint = palette.amber, size = 14.dp)
                    Text(
                        text = tr("ASIC sin conexión: conecta el equipo a la red para modificar IP Fija o DHCP."),
                        color = palette.amber,
                        fontSize = 11.sp,
                        lineHeight = 14.sp
                    )
                }
            }
            Text(
                text = tr("PROTOCOLO IP (TOCA PARA CAMBIAR)"),
                color = palette.textMuted,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable {
                    onShowTooltip(
                        InfoTipData(
                            titulo = mTr("🔀 IP Fija (Estática) vs Automática (DHCP)"),
                            desc = mTr("Toca IP Fija para conservar siempre la misma dirección o Automática (DHCP) para que tu router la asigne."),
                            rango = mTr("Recomendado para minería: IP Fija (Estática)")
                        )
                    )
                }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.wellDeep)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                listOf(
                    Triple(false, tr("IP Fija (Estática)"), MgIconType.LOCK),
                    Triple(true, tr("Automática (DHCP)"), MgIconType.REFRESH_SYNC)
                ).forEach { (dhcpOpt, lblOpt, icoOpt) ->
                    val activeOpt = (isDhcp == dhcpOpt)
                    val optCol = if (dhcpOpt) palette.blue else palette.cyan
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (activeOpt) optCol.copy(alpha = 0.20f) else Color.Transparent)
                            .border(1.dp, if (activeOpt) optCol.copy(alpha = 0.65f) else Color.Transparent, RoundedCornerShape(6.dp))
                            .clickable { onToggleProto(dhcpOpt) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        MgVectorIcon(icon = icoOpt, tint = if (activeOpt) optCol else palette.textMuted, size = 13.dp)
                        Spacer(modifier = Modifier.width(5.dp))
                        AutoSizeSingleLineText(
                            text = lblOpt,
                            color = if (activeOpt) optCol else palette.textMuted,
                            maxFontSize = 11.sp,
                            minFontSize = 7.8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MgVectorIcon(
                    icon = if (isDhcp) MgIconType.REFRESH_SYNC else MgIconType.LOCK,
                    tint = if (isDhcp) palette.blue else palette.cyan,
                    size = 13.dp
                )
                Text(
                    text = if (isDhcp) {
                        tr("Modo Automático (DHCP): El router asignará IP, máscara y DNS automáticamente. Presiona \"Guardar Red\" abajo para aplicar.")
                    } else {
                        tr("Recomendado: El minero conservará siempre esta misma IP fija permanente aunque se corte la luz o se reinicie el router.")
                    },
                    color = palette.textMuted,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp
                )
            }

            if (!isDhcp && ipCheckState != null && ipCheckState.first == true) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.red.copy(alpha = 0.12f))
                        .border(1.dp, palette.red.copy(alpha = 0.5f), RoundedCornerShape(7.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.ALERT_TRIANGLE, tint = palette.red, size = 14.dp)
                    Text(ipCheckState.second, color = palette.red, fontSize = 10.5.sp, modifier = Modifier.weight(1f))
                }
            }

            ProInputField(netHost, onNetHost, "Antminer", palette, tr("NOMBRE DEL EQUIPO"))

            Box(modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 136.dp)) {
                if (!isDhcp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(tr("DIRECCIÓN IPV4"), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    if (checkingIp) {
                                        Text(
                                            text = "•••",
                                            color = palette.cyan,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(palette.cyan.copy(alpha = 0.14f))
                                                .border(1.dp, palette.cyan.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    } else if (ipCheckState != null) {
                                        val isOcc = ipCheckState.first == true
                                        val bCol = if (isOcc) palette.red else palette.green
                                        Text(
                                            text = if (isOcc) tr("✗ EN USO") else tr("✓ IP LIBRE"),
                                            color = bCol,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(bCol.copy(alpha = 0.14f))
                                                .border(1.dp, bCol.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                ProInputField(
                                    value = netIp,
                                    onValueChange = onNetIp,
                                    placeholder = trf("Ej: %1\$s", ipOriginal),
                                    palette = palette,
                                    label = null
                                )
                            }
                            ProInputField(netMask, onNetMask, "255.255.255.0", palette, tr("MÁSCARA DE SUBRED"), modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProInputField(netGw, onNetGw, "192.168.0.1", palette, tr("PUERTA DE ENLACE (ROUTER)"), modifier = Modifier.weight(1f))
                            ProInputField(netDns, onNetDns, "8.8.8.8", palette, tr("SERVIDOR DNS"), modifier = Modifier.weight(1f))
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 136.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.wellDeep)
                            .border(1.dp, palette.blue.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MgVectorIcon(icon = MgIconType.REFRESH_SYNC, tint = palette.blue, size = 14.dp)
                            Text(
                                text = tr("Asignación automática por Router (DHCP)"),
                                color = palette.blue,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                AutoSizeSingleLineText(tr("IP / Máscara: Automática"), color = palette.textSec, maxFontSize = 10.sp, minFontSize = 7.5.sp, modifier = Modifier.fillMaxWidth())
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(palette.well)
                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            ) {
                                AutoSizeSingleLineText(tr("Puerta de enlace / DNS: Por router"), color = palette.textSec, maxFontSize = 10.sp, minFontSize = 7.5.sp, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        Text(
                            text = tr("El router asignará la dirección al iniciar el ASIC. Si quieres evitar cambios de IP tras cortes de luz, usa IP Fija."),
                            color = palette.textMuted,
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .alpha(if (isMinerOnline) 1f else 0.52f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.green.copy(alpha = 0.14f))
                        .border(1.dp, palette.green.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                        .clickable(enabled = !sendingCmd) { onAutoConfigIp() }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    MgVectorIcon(icon = MgIconType.ZAP, tint = palette.green, size = 13.dp)
                    Spacer(modifier = Modifier.width(4.dp))
                    AutoSizeSingleLineText(
                        text = tr("Auto-Configurar IP Fija"),
                        color = palette.green,
                        maxFontSize = 10.5.sp,
                        minFontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .alpha(if (netDirty && isMinerOnline) 1f else 0.45f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (netDirty && isMinerOnline) palette.blue else palette.blue.copy(alpha = 0.18f))
                        .border(1.dp, if (netDirty && isMinerOnline) palette.cyan else palette.blue.copy(alpha = 0.6f), RoundedCornerShape(7.dp))
                        .clickable(enabled = !sendingCmd && (netDirty || !isMinerOnline)) { onSaveNet() }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    MgVectorIcon(
                        icon = if (netDirty && isDhcp) MgIconType.ZAP else MgIconType.SAVE,
                        tint = if (netDirty && isMinerOnline) Color.White else palette.textMuted,
                        size = 13.dp
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    AutoSizeSingleLineText(
                        text = redPrimaryBtnLabel,
                        color = if (netDirty && isMinerOnline) Color.White else palette.textMuted,
                        maxFontSize = 11.sp,
                        minFontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val footerDisplayMsg = when {
                    !netDirty -> netFooterNote?.first ?: tr("Evita duplicar IPs en la misma subred")
                    isDhcp -> tr("DHCP seleccionado. Presiona \"Aplicar Modo DHCP\" para guardar.")
                    else -> netFooterNote?.first ?: trf("IP Fija seleccionada. Presiona \"%1\$s\" para guardar.", redPrimaryBtnLabel)
                }
                val footerDisplayCol = when {
                    !netDirty -> netFooterNote?.second ?: palette.textMuted
                    isDhcp -> palette.blue
                    else -> netFooterNote?.second ?: palette.cyan
                }
                val footerDisplayIcon = when {
                    !netDirty -> if (netFooterNote?.second == palette.green) MgIconType.ZAP else MgIconType.SHIELD_CHECK
                    isDhcp -> MgIconType.REFRESH_SYNC
                    else -> MgIconType.LOCK
                }
                MgVectorIcon(icon = footerDisplayIcon, tint = footerDisplayCol, size = 12.dp)
                Text(
                    text = footerDisplayMsg,
                    color = footerDisplayCol,
                    fontSize = 10.5.sp,
                    maxLines = 2,
                    lineHeight = 14.sp
                )
            }
        }
    }
}
