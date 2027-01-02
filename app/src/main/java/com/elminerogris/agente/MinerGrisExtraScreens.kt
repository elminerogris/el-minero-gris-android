package com.elminerogris.agente

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale

@Composable
fun AlertasWatchdogNativeScreen(
    palette: MgPalette,
    apiKey: String,
    initialAlertas: List<AlertaEventoItem>,
    topContentPadding: Dp = 14.dp,
    bottomContentPadding: Dp = 14.dp,
    showInlineHeader: Boolean = true,
    externalRefreshNonce: Int = 0,
    onProtectedStateChange: ((Boolean) -> Unit)? = null,
    onUnauthorized: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0=Eventos, 1=Watchdog & Prot, 2=Telegram & Pico
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var testingTg by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf(AlertasConfigData()) }
    var initConfig by remember { mutableStateOf(AlertasConfigData()) }
    var alertas by remember(initialAlertas) { mutableStateOf(initialAlertas) }
    var tempLimTxt by remember { mutableStateOf("85") }
    var initTempLimTxt by remember { mutableStateOf("85") }
    val alertasDirty = remember(config, initConfig, tempLimTxt, initTempLimTxt) {
        (config != initConfig) || (tempLimTxt.trim() != initTempLimTxt.trim())
    }
    val scope = rememberCoroutineScope()
    val isGuest = apiKey.isEmpty()

    fun load() {
        if (isGuest) {
            val demoRes = DemoFleetData.demoAlertasResponse(DemoFleetData.dashboard())
            config = demoRes.config
            initConfig = demoRes.config
            val tStr = demoRes.config.protTempVal.toString()
            tempLimTxt = tStr
            initTempLimTxt = tStr
            alertas = initialAlertas.ifEmpty { demoRes.alertas }
            loading = false
            return
        }
        scope.launch {
            loading = true
            val res = AppApiClient.fetchAlertas(apiKey)
            loading = false
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            if (res.ok && res.data != null) {
                config = res.data.config
                initConfig = res.data.config
                val tStr = res.data.config.protTempVal.toString()
                tempLimTxt = tStr
                initTempLimTxt = tStr
                alertas = res.data.alertas
            }
        }
    }

    LaunchedEffect(apiKey, isGuest) { load() }
    LaunchedEffect(externalRefreshNonce) {
        if (externalRefreshNonce > 0) load()
    }
    LaunchedEffect(config.wdActivo, config.protActivo) {
        onProtectedStateChange?.invoke(config.wdActivo || config.protActivo)
    }

    fun saveAll() {
        if (isGuest && onRequireAuth != null) {
            onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para guardar reglas de Watchdog y alertas Telegram."))
            return
        }
        if (saving || !alertasDirty) return
        val tempParsed = tempLimTxt.trim().toIntOrNull()
        val cfgToSave = if (tempParsed != null) {
            val clamped = tempParsed.coerceIn(60, 105)
            tempLimTxt = clamped.toString()
            config.copy(protTempVal = clamped).also { config = it }
        } else {
            tempLimTxt = config.protTempVal.toString()
            config
        }
        scope.launch {
            saving = true
            val res = AppApiClient.saveAlertasConfig(apiKey, cfgToSave)
            saving = false
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            if (res.ok) {
                initConfig = cfgToSave
                initTempLimTxt = tempLimTxt
            }
            onShowToast(if (res.ok) (res.data ?: mTr("Guardado")) else (res.errorMsg ?: mTr("Error")))
        }
    }

    val alertasListState = rememberLazyListState()
    MgPullToRefreshBox(
        refreshing = loading,
        onRefresh = { load() },
        palette = palette,
        topOffsetDp = topContentPadding,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = alertasListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = topContentPadding, bottom = bottomContentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        if (showInlineHeader) {
        item(key = "al_header") {
            PageHeaderBanner(
                icon = MgIconType.SHIELD,
                title = tr("Alertas"),
                subtitle = tr("Watchdog 24/7, térmica y Telegram"),
                badgeText = if (config.wdActivo || config.protActivo) tr("Protegido") else tr("En espera"),
                badgeColor = if (config.wdActivo || config.protActivo) palette.green else palette.amber,
                palette = palette,
                trailing = {
                    VectorActionPill(icon = MgIconType.REFRESH, palette = palette) { load() }
                }
            )
        }
        }

        item(key = "al_subtabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    0 to trf("Eventos (%1\$d)", alertas.size),
                    1 to tr("Watchdog"),
                    2 to tr("Telegram")
                ).forEach { (idxTab, lblTab) ->
                    val act = subTab == idxTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (act) palette.blue else Color.Transparent)
                            .clickable { subTab = idxTab }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lblTab,
                            color = if (act) Color.White else palette.textMuted,
                            fontSize = 11.5.sp,
                            fontWeight = if (act) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (subTab == 0) {
            if (alertas.isEmpty()) {
                item(key = "al_empty") {
                    SectionCard(palette) {
                        Text(
                            text = tr("No hay eventos recientes registrados todavía."),
                            color = palette.textMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                items(alertas, key = { "${it.id}_${it.fecha}_${it.ip}" }) { al ->
                    val badgeCol = when {
                        al.tipo.contains("TEMP", true) || al.tipo.contains("CAIDA", true) || al.tipo.contains("CUARENTENA", true) -> palette.red
                        al.tipo.contains("RESTART", true) || al.tipo.contains("WD", true) || al.tipo.contains("SLEEP", true) -> palette.amber
                        al.tipo.contains("ONLINE", true) || al.tipo.contains("NORMAL", true) -> palette.green
                        else -> palette.cyan
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.card)
                            .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(badgeCol)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = al.tipo,
                                    color = badgeCol,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                val fechaCort = al.fecha.trim().let { if (it.length > 12) it.takeLast(8) else it }
                                Text(
                                    text = fechaCort,
                                    color = palette.textMuted,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(al.mensaje, color = palette.textMain, fontSize = 12.5.sp, lineHeight = 16.sp)
                            if (al.ip.isNotEmpty()) {
                                Text(
                                    text = trf("Equipo: %1\$s · %2\$s", al.ip, al.fecha),
                                    color = palette.textMuted,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        } else if (subTab == 1) {
            item(key = "al_wd_card") {
                SectionCard(palette) {
                    Text(tr("WATCHDOG INTELIGENTE 24/7"), color = palette.cyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    ProSwitchRow(
                        title = tr("Watchdog Activo"),
                        subtitle = tr("Reinicio automático de equipos caídos o sin hashrate"),
                        checked = config.wdActivo,
                        palette = palette
                    ) { config = config.copy(wdActivo = it) }
                    ProSwitchRow(
                        title = tr("Reinicio por Hashrate en 0"),
                        subtitle = tr("Reinicia si el equipo está en línea pero sin minar"),
                        checked = config.wdZeroHr,
                        palette = palette
                    ) { config = config.copy(wdZeroHr = it) }
                    ProSwitchRow(
                        title = tr("Detectar Placa Muerta / Chips 0"),
                        subtitle = tr("Reinicia si cae una placa hash"),
                        checked = config.wdDeadBoard,
                        palette = palette
                    ) { config = config.copy(wdDeadBoard = it) }
                    ProSwitchRow(
                        title = tr("Protección Arranque en Frío"),
                        subtitle = trf("Pausa/protege por debajo de %1\$d°C", config.wdColdTemp),
                        checked = config.wdColdOn,
                        palette = palette
                    ) { config = config.copy(wdColdOn = it) }
                }
            }

            item(key = "al_prot_card") {
                SectionCard(palette) {
                    Text(tr("PROTECCIÓN TÉRMICA & VENTILADORES"), color = palette.amber, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    ProSwitchRow(
                        title = tr("Protección Automática Activa"),
                        subtitle = tr("Activa cortes de emergencia y resguardo"),
                        checked = config.protActivo,
                        palette = palette
                    ) { config = config.copy(protActivo = it) }
                    ProSwitchRow(
                        title = tr("Corte por Temperatura Alta"),
                        subtitle = trf("Acción al superar el límite de chip (%1\$d°C)", config.protTempVal),
                        checked = config.protTempOn,
                        palette = palette
                    ) { config = config.copy(protTempOn = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                        ProInputField(
                            modifier = Modifier.weight(1f),
                            value = tempLimTxt,
                            onValueChange = {
                                tempLimTxt = it
                                it.toIntOrNull()?.let { v ->
                                    if (v in 60..105) config = config.copy(protTempVal = v)
                                }
                            },
                            placeholder = "85",
                            label = tr("Máx. Chip (°C)"),
                            keyboardType = KeyboardType.Number,
                            palette = palette
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterPill(tr("Reposo"), config.protTempAccion == "sleep", palette, palette.amber) {
                                config = config.copy(protTempAccion = "sleep")
                            }
                            FilterPill(tr("Modo Bajo"), config.protTempAccion == "profile_low", palette, palette.cyan) {
                                config = config.copy(protTempAccion = "profile_low")
                            }
                        }
                    }
                    ProSwitchRow(
                        title = tr("Corte por Falla de Ventilador (0 RPM)"),
                        subtitle = tr("Suspende el equipo si un ventilador falla"),
                        checked = config.protFanOn,
                        palette = palette
                    ) { config = config.copy(protFanOn = it) }
                    ProSwitchRow(
                        title = tr("Reanudación Automática"),
                        subtitle = tr("Despierta el ASIC al normalizarse la temperatura"),
                        checked = config.protWakeupOn,
                        palette = palette
                    ) { config = config.copy(protWakeupOn = it) }
                }
            }

            item(key = "al_save_wd_btn") {
                Button(
                    onClick = { saveAll() },
                    enabled = !saving && alertasDirty,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (alertasDirty) palette.blue else palette.well,
                        disabledContainerColor = palette.well
                    )
                ) {
                    if (saving) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(tr("Guardar Reglas de Protección"), color = if (alertasDirty) Color.White else palette.textMuted, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            item(key = "al_tg_card") {
                SectionCard(palette) {
                    Text(tr("NOTIFICACIONES TELEGRAM"), color = palette.cyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    ProSwitchRow(
                        title = tr("Alertas Telegram Activas"),
                        subtitle = tr("Avisos instantáneos por caída, temperatura o reinicios"),
                        checked = config.alertasActivas,
                        palette = palette
                    ) { config = config.copy(alertasActivas = it) }
                    ProInputField(
                        value = config.tgToken,
                        onValueChange = { config = config.copy(tgToken = it) },
                        placeholder = "123456:ABC-DEF...",
                        label = tr("Bot Token (BotFather)"),
                        palette = palette
                    )
                    ProInputField(
                        value = config.tgChatId,
                        onValueChange = { config = config.copy(tgChatId = it) },
                        placeholder = tr("Ej: 987654321"),
                        label = tr("Tu ID de Chat"),
                        keyboardType = KeyboardType.Number,
                        palette = palette
                    )
                    OutlinedButton(
                        onClick = {
                            if (isGuest && onRequireAuth != null) {
                                onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para enviar mensajes de prueba a tu bot de Telegram."))
                                return@OutlinedButton
                            }
                            if (testingTg) return@OutlinedButton
                            scope.launch {
                                testingTg = true
                                val res = AppApiClient.testTelegram(apiKey, config.tgToken, config.tgChatId)
                                testingTg = false
                                onShowToast(if (res.ok) (res.data ?: mTr("Mensaje enviado")) else (res.errorMsg ?: mTr("Error")))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            if (testingTg) tr("Enviando prueba...") else tr("Enviar Mensaje de Prueba a Telegram"),
                            color = palette.cyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            item(key = "al_curt_card") {
                SectionCard(palette) {
                    Text(tr("HORARIO TARIFA PICO (REDUCCIÓN)"), color = palette.gold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    ProSwitchRow(
                        title = tr("Programación Horaria Activa"),
                        subtitle = tr("Reduce potencia o suspende en hora punta eléctrica"),
                        checked = config.curtActivo,
                        palette = palette
                    ) { config = config.copy(curtActivo = it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProInputField(
                            modifier = Modifier.weight(1f),
                            value = config.curtInicio,
                            onValueChange = { config = config.copy(curtInicio = it) },
                            placeholder = "18:00",
                            label = tr("Hora Inicio"),
                            palette = palette
                        )
                        ProInputField(
                            modifier = Modifier.weight(1f),
                            value = config.curtFin,
                            onValueChange = { config = config.copy(curtFin = it) },
                            placeholder = "22:00",
                            label = tr("Hora Fin"),
                            palette = palette
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(modifier = Modifier.weight(1f)) {
                            FilterPill(tr("Modo Bajo"), config.curtAccion == "profile|low", palette, palette.cyan) {
                                config = config.copy(curtAccion = "profile|low")
                            }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            FilterPill(tr("Modo Reposo"), config.curtAccion == "sleep", palette, palette.amber) {
                                config = config.copy(curtAccion = "sleep")
                            }
                        }
                    }
                }
            }

            item(key = "al_save_tg_btn") {
                Button(
                    onClick = { saveAll() },
                    enabled = !saving && alertasDirty,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (alertasDirty) palette.blue else palette.well,
                        disabledContainerColor = palette.well
                    )
                ) {
                    if (saving) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(tr("Guardar Telegram y Horarios"), color = if (alertasDirty) Color.White else palette.textMuted, fontWeight = FontWeight.Bold)
                }
            }
        }
        }
    }
}

// CuentaAjustesModal integrada directamente en CuentaTabScreen (MinerGrisAppUI.kt)

@Composable
fun SmartScannerModal(
    palette: MgPalette,
    apiKey: String,
    granjas: List<GranjaItem>,
    existingMiners: List<MineroItem> = emptyList(),
    initialFarmId: String = "",
    onDismiss: () -> Unit,
    onAdded: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var scanning by remember { mutableStateOf(false) }
    var scanProgress by remember { mutableFloatStateOf(0f) }
    var scanStatusTxt by remember { mutableStateOf("") }
    var loadingInitial by remember { mutableStateOf(true) }
    var busyKey by remember { mutableStateOf("") }
    var scanData by remember { mutableStateOf<ScannerScreenData?>(null) }
    var selectedFarmId by remember { mutableStateOf(initialFarmId) }
    var filterMode by remember { mutableStateOf("all") } // all | pending | added | auth_err

    val customNombres = remember { mutableStateMapOf<String, String>() }
    val credUsers = remember { mutableStateMapOf<String, String>() }
    val credPasses = remember { mutableStateMapOf<String, String>() }
    val authErrMap = remember { mutableStateMapOf<String, String>() }
    val credOkMap = remember { mutableStateMapOf<String, Boolean>() }
    val ledBlinkSet = remember { mutableStateMapOf<String, Boolean>() }
    val expandedCredsSet = remember { mutableStateMapOf<String, Boolean>() }
    val collapsedGroups = remember { mutableStateMapOf<String, Boolean>() }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    fun itemKey(m: ScannerMinerItem): String = "${m.agentId.ifEmpty { "default" }}|${m.farmId}|${m.ip}"

    suspend fun refreshResults(silent: Boolean = false) {
        if (!silent) loadingInitial = true
        val res = AppApiClient.fetchScanResultsFull(apiKey, selectedFarmId)
        loadingInitial = false
        if (res.ok && res.data != null) {
            scanData = res.data
            val regexNum = Regex("^0*(\\d+)$")
            val usedNums = mutableSetOf<Int>()
            existingMiners.forEach { em ->
                regexNum.matchEntire(em.nombre.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { n ->
                    if (n >= 1) usedNums.add(n)
                }
            }
            res.data.descubiertos.filter { it.yaAgregado }.forEach { dAdd ->
                regexNum.matchEntire(dAdd.nombre.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { n ->
                    if (n >= 1) usedNums.add(n)
                }
            }
            customNombres.forEach { (ck, cv) ->
                val isAdded = res.data.descubiertos.any { itemKey(it) == ck && it.yaAgregado }
                if (isAdded) {
                    regexNum.matchEntire(cv.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { n ->
                        if (n >= 1) usedNums.add(n)
                    }
                }
            }
            fun nextGapAsicName(): String {
                var n = 1
                while (usedNums.contains(n)) n++
                usedNums.add(n)
                return String.format(Locale.US, "%03d", n)
            }
            res.data.descubiertos.forEach { d ->
                val k = itemKey(d)
                if (!customNombres.containsKey(k)) {
                    val rawNom = d.nombre.trim().replace(Regex("\\s*\\(\\.\\d+\\)$"), "").trim()
                    val resolvedNom = if (d.esAsic && !d.yaAgregado) {
                        val n = regexNum.matchEntire(rawNom)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        if (n != null && n >= 1 && !usedNums.contains(n)) {
                            usedNums.add(n)
                            String.format(Locale.US, "%03d", n)
                        } else {
                            nextGapAsicName()
                        }
                    } else {
                        rawNom
                    }
                    customNombres[k] = resolvedNom
                }
                if (!credUsers.containsKey(k)) credUsers[k] = d.credUser.ifEmpty { "root" }
                if (!credPasses.containsKey(k)) credPasses[k] = d.credPass.ifEmpty { "root" }
            }
        } else if (!silent && res.errorMsg != null) {
            onShowToast(res.errorMsg)
        }
    }

    LaunchedEffect(selectedFarmId) {
        refreshResults(silent = false)
    }

    val allDesc = scanData?.descubiertos ?: emptyList()
    val asicsTotal = allDesc.count { it.esAsic }
    val addedTotal = allDesc.count { it.esAsic && it.yaAgregado }
    val pendingTotal = allDesc.count { it.esAsic && !it.yaAgregado }
    val authErrTotal = allDesc.count { authErrMap.containsKey(itemKey(it)) }

    fun buildAddPayload(m: ScannerMinerItem): JSONObject {
        val k = itemKey(m)
        return JSONObject()
            .put("ip", m.ip)
            .put("farm_id", m.farmId.ifEmpty { selectedFarmId })
            .put("agent_id", m.agentId.ifEmpty { "default" })
            .put("nombre", (customNombres[k] ?: m.nombre).trim())
            .put("usuario", (credUsers[k] ?: m.credUser).ifEmpty { "root" }.trim())
            .put("password", (credPasses[k] ?: m.credPass).trim())
    }

    fun handleAddOne(m: ScannerMinerItem) {
        val k = itemKey(m)
        if (busyKey.isNotEmpty()) return
        scope.launch {
            busyKey = k
            val res = AppApiClient.addScannedItems(apiKey, listOf(buildAddPayload(m)))
            busyKey = ""
            if (res.ok && res.data != null) {
                val j = res.data
                val failedAuth = j.optJSONArray("auth_failed")
                if (failedAuth != null && failedAuth.length() > 0) {
                    authErrMap[k] = mTr("Clave incorrecta")
                    credOkMap.remove(k)
                    onShowToast(mTrf("Clave incorrecta en %1\$s. Edita usuario/clave abajo y reintenta.", m.ip))
                } else {
                    authErrMap.remove(k)
                    credOkMap[k] = true
                    onShowToast(j.optString("msg", mTrf("Minero %1\$s agregado", m.ip)))
                    refreshResults(silent = true)
                    onAdded()
                }
            } else {
                val err = res.errorMsg ?: mTrf("No se pudo agregar %1\$s", m.ip)
                if (err.contains("401") || err.contains("incorrecta", ignoreCase = true) || err.contains("contraseña", ignoreCase = true)) {
                    authErrMap[k] = mTr("Clave incorrecta")
                    credOkMap.remove(k)
                }
                onShowToast(err)
            }
        }
    }

    fun handleRemoveOne(m: ScannerMinerItem) {
        val k = itemKey(m)
        if (busyKey.isNotEmpty()) return
        scope.launch {
            busyKey = k
            val delObj = JSONObject()
                .put("ip", m.ip)
                .put("farm_id", m.farmId)
                .put("agent_id", m.agentId)
            val res = AppApiClient.addScannedItems(apiKey, items = emptyList(), eliminarItems = listOf(delObj))
            busyKey = ""
            if (res.ok) {
                onShowToast(mTrf("Minero %1\$s quitado del panel", m.ip))
                refreshResults(silent = true)
                onAdded()
            } else {
                onShowToast(res.errorMsg ?: mTrf("Error quitando %1\$s", m.ip))
            }
        }
    }

    fun handleAddBatch(targetList: List<ScannerMinerItem>, tag: String) {
        if (targetList.isEmpty() || busyKey.isNotEmpty()) return
        scope.launch {
            busyKey = tag
            val payloads = targetList.map { buildAddPayload(it) }
            val res = AppApiClient.addScannedItems(apiKey, payloads)
            busyKey = ""
            if (res.ok && res.data != null) {
                val j = res.data
                val failedAuth = j.optJSONArray("auth_failed")
                if (failedAuth != null) {
                    for (idx in 0 until failedAuth.length()) {
                        val f = failedAuth.optJSONObject(idx) ?: continue
                        val match = targetList.firstOrNull {
                            it.ip == f.optString("ip") &&
                                (f.optString("agent_id").isEmpty() || it.agentId == f.optString("agent_id"))
                        }
                        if (match != null) {
                            authErrMap[itemKey(match)] = mTr("Clave incorrecta")
                            credOkMap.remove(itemKey(match))
                        }
                    }
                }
                onShowToast(j.optString("msg", mTr("Operación completada")))
                refreshResults(silent = true)
                onAdded()
            } else {
                onShowToast(res.errorMsg ?: mTr("Error agregando lote"))
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(16.dp),
            color = palette.bg,
            border = androidx.compose.foundation.BorderStroke(1.dp, palette.border)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header compacto estilo Web Pro
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(palette.card, palette.blue.copy(alpha = 0.10f), palette.card)
                            )
                        )
                        .border(1.dp, palette.border)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.cyan.copy(alpha = 0.14f))
                                    .border(1.dp, palette.cyan.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                MgVectorIcon(MgIconType.RADAR, tint = palette.cyan, size = 16.dp)
                            }
                            Column {
                                Text(
                                    tr("Escáner de ASICs en Red"),
                                    color = palette.textMain,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                val activosCnt = scanData?.activosCount ?: 0
                                val limiteCnt = scanData?.limite ?: 5000
                                Text(
                                    trf("Capacidad: %1\$d / %2\$d mineros", activosCnt, limiteCnt),
                                    color = palette.green,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.well)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                                .clickable(onClick = onDismiss),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("✕", color = palette.textMuted, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    val farmChoices = granjas.ifEmpty { scanData?.granjas ?: emptyList() }
                    if (farmChoices.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            FilterPill(tr("Todas las Granjas"), selectedFarmId.isEmpty(), palette, palette.cyan) {
                                selectedFarmId = ""
                            }
                            farmChoices.forEach { g ->
                                FilterPill(g.nombre, selectedFarmId == g.farmId, palette, palette.blue) {
                                    selectedFarmId = g.farmId
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                if (scanning) return@Button
                                scope.launch {
                                    scanning = true
                                    scanProgress = 0.12f
                                    scanStatusTxt = mTr("Enviando señal radar al agente LAN...")
                                    try {
                                        val scanIntent = Intent(ctx, AgentService::class.java).apply {
                                            action = AgentService.ACTION_FORCE_SCAN
                                        }
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                            ctx.startForegroundService(scanIntent)
                                        } else {
                                            ctx.startService(scanIntent)
                                        }
                                    } catch (_: Exception) {}
                                    val res = AppApiClient.startLanScan(apiKey, selectedFarmId)
                                    if (!res.ok) {
                                        scanning = false
                                        scanProgress = 0f
                                        onShowToast(res.errorMsg ?: mTr("Error iniciando escaneo"))
                                        return@launch
                                    }
                                    onShowToast(res.data ?: mTr("Escaneo iniciado"))
                                    for (step in 1..12) {
                                        delay(2200L)
                                        scanProgress = (0.15f + (step * 0.068f)).coerceAtMost(0.97f)
                                        scanStatusTxt = mTrf("Analizando IPs, CGMiner/BMMiner y HTTP... (%1\$d%%)", (scanProgress * 100).toInt())
                                        refreshResults(silent = true)
                                    }
                                    scanProgress = 1f
                                    scanStatusTxt = mTr("Escaneo completado")
                                    delay(500L)
                                    scanning = false
                                    scanProgress = 0f
                                }
                            },
                            enabled = !scanning,
                            modifier = Modifier.weight(1f).height(36.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.blue),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            if (scanning) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("Escaneando..."), color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            } else {
                                MgVectorIcon(MgIconType.RADAR, tint = Color.White, size = 14.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(tr("Escanear Red Ahora"), color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        val pendAllList = allDesc.filter { it.esAsic && !it.yaAgregado }
                        if (pendAllList.isNotEmpty()) {
                            Button(
                                onClick = { handleAddBatch(pendAllList, "ADD_ALL") },
                                enabled = busyKey.isEmpty(),
                                modifier = Modifier.height(36.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.green),
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Text(
                                    if (busyKey == "ADD_ALL") "..." else trf("+ Todos (%1\$d)", pendAllList.size),
                                    color = Color(0xFF062814),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    // Única barra de filtros compacta (ASICs detectados | Por configurar | Ya añadidos)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        ScannerCompactFilterChip(
                            label = trf("ASICs detectados (%1\$d)", asicsTotal),
                            active = filterMode == "all",
                            accent = Color(0xFF38BDF8),
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = { filterMode = "all" }
                        )
                        ScannerCompactFilterChip(
                            label = trf("Por configurar (%1\$d)", pendingTotal),
                            active = filterMode == "pending",
                            accent = palette.amber,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = { filterMode = "pending" }
                        )
                        ScannerCompactFilterChip(
                            label = trf("Ya añadidos (%1\$d)", addedTotal),
                            active = filterMode == "added",
                            accent = palette.green,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = { filterMode = "added" }
                        )
                        if (authErrTotal > 0 || filterMode == "auth_err") {
                            ScannerCompactFilterChip(
                                label = trf("Sin acceso (%1\$d)", authErrTotal),
                                active = filterMode == "auth_err",
                                accent = palette.red,
                                palette = palette,
                                modifier = Modifier.weight(0.9f),
                                onClick = { filterMode = "auth_err" }
                            )
                        }
                    }

                    if (scanning || scanProgress > 0f) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            LinearProgressIndicator(
                                progress = { scanProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)),
                                color = palette.cyan,
                                trackColor = palette.well
                            )
                            Text(scanStatusTxt, color = palette.cyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Cuerpo Scrollable
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (loadingInitial && scanData == null) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = palette.cyan)
                            }
                        }
                    } else {
                        val gruposList = scanData?.grupos ?: emptyList()
                        val groupsToRender = if (gruposList.isNotEmpty()) {
                            gruposList
                        } else if (allDesc.isNotEmpty()) {
                            listOf(
                                ScannerGroupInfo(
                                    farmId = selectedFarmId.ifEmpty { "default" },
                                    farmNombre = mTr("Red Local Detectada"),
                                    onlineCount = 1,
                                    mineros = allDesc
                                )
                            )
                        } else {
                            emptyList()
                        }

                        if (groupsToRender.isEmpty() || groupsToRender.all { it.mineros.isEmpty() }) {
                            item {
                                SectionCard(palette) {
                                    Text(
                                        tr("No se detectaron equipos nuevos en la última ventana de escaneo"),
                                        color = palette.textMain,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        tr("Verifica que tu Agente local esté encendido en la misma red WiFi/LAN de tus ASICs y presiona 'Escanear Red Ahora'."),
                                        color = palette.textMuted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        } else {
                            groupsToRender.forEach { g ->
                                val filteredMiners = g.mineros.filter { m ->
                                    if (!m.esAsic) return@filter false
                                    val k = itemKey(m)
                                    when (filterMode) {
                                        "pending" -> !m.yaAgregado
                                        "added" -> m.yaAgregado
                                        "auth_err" -> authErrMap.containsKey(k)
                                        else -> true
                                    }
                                }
                                val isCollapsed = collapsedGroups[g.farmId] == true
                                val pendInGroup = filteredMiners.filter { !it.yaAgregado }
                                val authErrInGroup = filteredMiners.count { authErrMap.containsKey(itemKey(it)) }

                                item(key = "grp_card_${g.farmId}") {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(palette.card)
                                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                    ) {
                                        // Header azul degradado compacto
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(Color(0x8C1E3A8A), Color(0xF50F172A))
                                                    )
                                                )
                                                .clickable { collapsedGroups[g.farmId] = !isCollapsed }
                                                .padding(horizontal = 10.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Text(
                                                    if (isCollapsed) "▸" else "▾",
                                                    color = Color(0xFF93C5FD),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(Color(0xFF38BDF8).copy(alpha = 0.16f))
                                                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.35f), RoundedCornerShape(5.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    MgVectorIcon(MgIconType.FARMS, tint = Color(0xFF38BDF8), size = 11.dp)
                                                }
                                                Text(
                                                    g.farmNombre.ifEmpty { g.farmId },
                                                    color = Color(0xFFF8FAFC),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Text(
                                                    "(${filteredMiners.size} ASIC)",
                                                    color = Color(0xFF94A3B8),
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace
                                                )
                                                if (authErrInGroup > 0) {
                                                    StatusPillBadge(trf("%1\$d err", authErrInGroup), palette.red, showDot = false)
                                                }
                                            }
                                            if (pendInGroup.isNotEmpty()) {
                                                Text(
                                                    text = trf("+ Nuevos (%1\$d)", pendInGroup.size),
                                                    color = Color(0xFF34D399),
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(Color(0xFF10B981).copy(alpha = 0.18f))
                                                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.48f), RoundedCornerShape(6.dp))
                                                        .clickable { handleAddBatch(pendInGroup, "GRP_${g.farmId}") }
                                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        if (!isCollapsed) {
                                            if (filteredMiners.isEmpty()) {
                                                Text(
                                                    tr("Sin ASICs detectados en esta red."),
                                                    color = palette.textMuted,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(10.dp)
                                                )
                                            } else {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(7.dp),
                                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    filteredMiners.forEach { m ->
                                                        val k = itemKey(m)
                                                        val currNom = customNombres[k] ?: m.nombre
                                                        val currUser = credUsers[k] ?: m.credUser.ifEmpty { "root" }
                                                        val currPass = credPasses[k] ?: m.credPass.ifEmpty { "root" }
                                                        val authErr = authErrMap[k]
                                                        val isLedOn = ledBlinkSet[k] == true
                                                        val isBusy = busyKey == k
                                                        val isTestingCred = busyKey == "TEST_$k"
                                                        val showCreds = (authErr != null) || (expandedCredsSet[k] == true)
                                                        val credIconTint = if (authErr != null) palette.red else if (showCreds) palette.cyan else palette.textMuted

                                                        Column(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(8.dp))
                                                                .background(if (authErr != null) Color(0x1FEF4444) else palette.well)
                                                                .border(
                                                                    1.dp,
                                                                    if (authErr != null) Color(0x85F87171) else palette.borderSubtle,
                                                                    RoundedCornerShape(8.dp)
                                                                )
                                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                                        ) {
                                                            // Fila 1 compacta: Chip + Modelo a la izq | IP + LED a la der (sin TH ni grados)
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                                ) {
                                                                    MgVectorIcon(
                                                                        MgIconType.CHIP,
                                                                        tint = if (authErr != null) Color(0xFFF87171) else palette.green,
                                                                        size = 13.dp
                                                                    )
                                                                    Text(
                                                                        m.modelo.ifEmpty { tr("Minero ASIC") },
                                                                        color = if (authErr != null) Color(0xFFFECACA) else palette.textMain,
                                                                        fontSize = 11.5.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis
                                                                    )
                                                                }
                                                                Row(
                                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                                    verticalAlignment = Alignment.CenterVertically
                                                                ) {
                                                                    Text(
                                                                        m.ip,
                                                                        color = if (authErr != null) Color(0xFFFCA5A5) else palette.cyan,
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        fontFamily = FontFamily.Monospace,
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(5.dp))
                                                                            .background(palette.wellDeep)
                                                                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(5.dp))
                                                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                                                    )
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .clip(RoundedCornerShape(5.dp))
                                                                            .background(if (isLedOn) palette.cyan.copy(alpha = 0.20f) else palette.wellDeep)
                                                                            .border(1.dp, if (isLedOn) palette.cyan else palette.border, RoundedCornerShape(5.dp))
                                                                            .clickable {
                                                                                val nextLed = !isLedOn
                                                                                ledBlinkSet[k] = nextLed
                                                                                scope.launch {
                                                                                    val br = AppApiClient.blinkScannedMiner(apiKey, m.ip, m.agentId, nextLed)
                                                                                    onShowToast(
                                                                                        if (br.ok) (if (nextLed) mTrf("LED encendido en %1\$s", m.ip) else mTrf("LED apagado en %1\$s", m.ip))
                                                                                        else (br.errorMsg ?: mTr("Error LED"))
                                                                                    )
                                                                                }
                                                                            }
                                                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        MgVectorIcon(MgIconType.LED, tint = if (isLedOn) palette.gold else palette.textMuted, size = 12.dp)
                                                                    }
                                                                }
                                                            }

                                                            // Fila 2 compacta: NOMBRE + Input | [👤 / 🔒] credenciales ASIC | Añadir/Añadido
                                                            Row(
                                                                modifier = Modifier.fillMaxWidth(),
                                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                ScanCompactField(
                                                                    value = currNom,
                                                                    onValueChange = { customNombres[k] = it.take(15) },
                                                                    placeholder = tr("Nombre en app/web"),
                                                                    palette = palette,
                                                                    prefixTag = tr("NOMBRE"),
                                                                    modifier = Modifier.weight(1f)
                                                                )
                                                                Box(
                                                                    modifier = Modifier
                                                                        .height(26.dp)
                                                                        .clip(RoundedCornerShape(6.dp))
                                                                        .background(if (showCreds) palette.blue.copy(alpha = 0.16f) else palette.wellDeep)
                                                                        .border(1.dp, if (authErr != null) palette.red else if (showCreds) palette.cyan.copy(alpha = 0.6f) else palette.border, RoundedCornerShape(6.dp))
                                                                        .clickable { expandedCredsSet[k] = !showCreds }
                                                                        .padding(horizontal = 6.dp),
                                                                    contentAlignment = Alignment.Center
                                                                ) {
                                                                    Row(
                                                                        verticalAlignment = Alignment.CenterVertically,
                                                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                                    ) {
                                                                        MgVectorIcon(MgIconType.USER, tint = credIconTint, size = 11.dp)
                                                                        Text("/", color = credIconTint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                                        MgVectorIcon(MgIconType.LOCK, tint = credIconTint, size = 11.dp)
                                                                    }
                                                                }
                                                                if (m.yaAgregado) {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .height(26.dp)
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .background(Color(0x2110B981))
                                                                            .border(1.dp, Color(0x8010B981), RoundedCornerShape(6.dp))
                                                                            .clickable(enabled = !isBusy) { handleRemoveOne(m) }
                                                                            .padding(horizontal = 9.dp),
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        Text(
                                                                            text = if (isBusy) "..." else tr("✓ Añadido"),
                                                                            color = Color(0xFF34D399),
                                                                            fontSize = 10.5.sp,
                                                                            fontWeight = FontWeight.Bold
                                                                        )
                                                                    }
                                                                } else {
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .height(26.dp)
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .background(Color(0xFF10B981))
                                                                            .clickable(enabled = !isBusy) { handleAddOne(m) }
                                                                            .padding(horizontal = 10.dp),
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        Text(
                                                                            text = if (isBusy) "..." else tr("+ Agregar"),
                                                                            color = Color(0xFF062814),
                                                                            fontSize = 10.5.sp,
                                                                            fontWeight = FontWeight.ExtraBold
                                                                        )
                                                                    }
                                                                }
                                                            }

                                                            // Fila 3 (expandible): Usuario / Clave / Probar
                                                            if (showCreds) {
                                                                Row(
                                                                    modifier = Modifier.fillMaxWidth(),
                                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                                    verticalAlignment = Alignment.CenterVertically
                                                                ) {
                                                                    ScanCompactField(
                                                                        value = currUser,
                                                                        onValueChange = {
                                                                            credUsers[k] = it.take(40)
                                                                            authErrMap.remove(k)
                                                                            credOkMap.remove(k)
                                                                        },
                                                                        placeholder = "root",
                                                                        palette = palette,
                                                                        modifier = Modifier.weight(0.9f)
                                                                    )
                                                                    ScanCompactField(
                                                                        value = currPass,
                                                                        onValueChange = {
                                                                            credPasses[k] = it.take(80)
                                                                            authErrMap.remove(k)
                                                                            credOkMap.remove(k)
                                                                        },
                                                                        placeholder = tr("clave"),
                                                                        palette = palette,
                                                                        isError = authErr != null,
                                                                        modifier = Modifier.weight(1f)
                                                                    )
                                                                    Box(
                                                                        modifier = Modifier
                                                                            .height(26.dp)
                                                                            .clip(RoundedCornerShape(6.dp))
                                                                            .background(palette.wellDeep)
                                                                            .border(
                                                                                1.dp,
                                                                                if (credOkMap[k] == true) palette.green else if (authErr != null) palette.red else palette.border,
                                                                                RoundedCornerShape(6.dp)
                                                                            )
                                                                            .clickable(enabled = !isTestingCred) {
                                                                                if (busyKey.isNotEmpty()) return@clickable
                                                                                scope.launch {
                                                                                    busyKey = "TEST_$k"
                                                                                    val trRes = AppApiClient.testScannerCredentials(
                                                                                        apiKey, m.ip, m.farmId, m.agentId, currUser, currPass
                                                                                    )
                                                                                    busyKey = ""
                                                                                    if (trRes.ok) {
                                                                                        authErrMap.remove(k)
                                                                                        credOkMap[k] = true
                                                                                        onShowToast(trRes.data ?: mTrf("Acceso correcto en %1\$s", m.ip))
                                                                                    } else {
                                                                                        authErrMap[k] = trRes.errorMsg ?: mTr("Clave incorrecta")
                                                                                        credOkMap.remove(k)
                                                                                        onShowToast(trRes.errorMsg ?: mTrf("Clave incorrecta para %1\$s", m.ip))
                                                                                    }
                                                                                }
                                                                            }
                                                                            .padding(horizontal = 8.dp),
                                                                        contentAlignment = Alignment.Center
                                                                    ) {
                                                                        Text(
                                                                            text = if (isTestingCred) "..." else if (credOkMap[k] == true) tr("✓ Válida") else tr("Probar"),
                                                                            color = if (credOkMap[k] == true) palette.green else if (authErr != null) Color(0xFFFCA5A5) else palette.cyan,
                                                                            fontSize = 10.sp,
                                                                            fontWeight = FontWeight.Bold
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
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanCompactField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    palette: MgPalette,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    prefixTag: String? = null,
    fontSize: TextUnit = 11.sp,
    letterSpacing: TextUnit = TextUnit.Unspecified
) {
    Row(
        modifier = modifier
            .height(26.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(palette.wellDeep)
            .border(1.dp, if (isError) palette.red else palette.borderSubtle, RoundedCornerShape(6.dp)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!prefixTag.isNullOrEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(palette.cyan.copy(alpha = 0.08f))
                    .padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = prefixTag,
                    color = palette.cyan,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.3.sp,
                    maxLines = 1
                )
            }
            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(palette.borderSubtle))
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(placeholder, color = palette.textMuted.copy(alpha = 0.7f), fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.textMain,
                    fontSize = fontSize,
                    letterSpacing = letterSpacing,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                ),
                cursorBrush = SolidColor(palette.cyan),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ScannerCompactFilterChip(
    label: String,
    active: Boolean,
    accent: Color,
    palette: MgPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accent.copy(alpha = 0.18f) else palette.well)
            .border(1.dp, if (active) accent else palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        AutoSizeSingleLineText(
            text = label,
            color = if (active) accent else palette.textMuted,
            maxFontSize = 10.5.sp,
            minFontSize = 7.5.sp,
            fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun FarmPoolsWebModal(
    palette: MgPalette,
    apiKey: String,
    farm: GranjaItem,
    farmMiners: List<MineroItem>,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onUnauthorized: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.90f),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF090E17),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5938BDF8))
        ) {
            FarmPoolsEditorScreen(
                palette = palette,
                apiKey = apiKey,
                farms = listOf(farm),
                initialFarm = farm,
                allMiners = farmMiners,
                fullScreen = false,
                onBack = onDismiss,
                onSaved = onSaved,
                onUnauthorized = onUnauthorized,
                onRequireAuth = onRequireAuth,
                onShowToast = onShowToast
            )
        }
    }
}

private const val POOLS_ALL_FARMS_ID = "__ALL__"

@Composable
fun FarmPoolsEditorScreen(
    palette: MgPalette,
    apiKey: String,
    farms: List<GranjaItem>,
    initialFarm: GranjaItem,
    allMiners: List<MineroItem>,
    fullScreen: Boolean = true,
    defaultAllFarms: Boolean = false,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onUnauthorized: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    var selectedFarmId by remember(initialFarm.farmId, defaultAllFarms) {
        mutableStateOf(if (defaultAllFarms && farms.isNotEmpty()) POOLS_ALL_FARMS_ID else initialFarm.farmId)
    }
    val isAllFarms = (selectedFarmId == POOLS_ALL_FARMS_ID)
    val farm = remember(farms, selectedFarmId, initialFarm) {
        farms.firstOrNull { it.farmId == selectedFarmId } ?: initialFarm
    }
    val farmMiners = remember(allMiners, selectedFarmId, farm.farmId, farm.agentId, farms.size) {
        if (selectedFarmId == POOLS_ALL_FARMS_ID || (farms.size <= 1 && allMiners.none { it.farmId.isNotEmpty() && it.farmId != farm.farmId })) {
            allMiners
        } else {
            allMiners.filter { m ->
                m.farmId == farm.farmId || (m.farmId.isEmpty() && farm.agentId.isNotEmpty() && m.agentId == farm.agentId)
            }.ifEmpty { if (farms.size <= 1) allMiners else emptyList() }
        }
    }
    val presets = remember {
        listOf(
            Triple("viabtc", "ViaBTC", listOf("stratum+tcp://btc.viabtc.io:3333", "stratum+tcp://btc.viabtc.io:443", "stratum+tcp://btc.viabtc.io:25")),
            Triple("braiins", "Braiins", listOf("stratum+tcp://stratum.braiins.com:3333", "stratum+tcp://stratum.braiins.com:443", "stratum+ssl://stratum.braiins.com:3443")),
            Triple("f2pool", "F2Pool", listOf("stratum+tcp://btc.f2pool.com:1314", "stratum+tcp://btc.f2pool.com:3333", "stratum+tcp://btc.f2pool.com:25")),
            Triple("nicehash", "NiceHash", listOf("stratum+tcp://sha256asicboost.auto.nicehash.com:9200", "stratum+tcp://sha256asicboost.auto.nicehash.com:9200#xnsub", "stratum+ssl://sha256asicboost.auto.nicehash.com:443")),
            Triple("antpool", "AntPool", listOf("stratum+tcp://ss.antpool.com:3333", "stratum+tcp://ss.antpool.com:443", "stratum+tcp://ss.antpool.com:25"))
        )
    }
    fun passOficialFarmPreset(key: String): String =
        if (key.equals("viabtc", ignoreCase = true) || key.equals("antpool", ignoreCase = true)) "123" else "x"

    val sortedMiners = remember(farmMiners) {
        farmMiners.sortedWith { a, b ->
            val pa = a.ip.split('.').map { it.toIntOrNull() ?: 0 }
            val pb = b.ip.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0..3) {
                val da = pa.getOrElse(i) { 0 }
                val db = pb.getOrElse(i) { 0 }
                if (da != db) return@sortedWith da - db
            }
            0
        }
    }

    fun minerKey(m: MineroItem): String = "${m.agentId}|${m.ip}"
    fun calcularWorkerFila(baseWorker: String, idxFila: Int, ip: String): String {
        val bw = baseWorker.trim()
        if (bw.isEmpty()) {
            val oct = ip.substringAfterLast('.', (idxFila + 1).toString())
            return "worker.$oct"
        }
        val m = Regex("^(.*?[._\\-\\s]?)([0-9]+)$").find(bw)
        if (m != null) {
            val pref = m.groupValues[1]
            val numStr = m.groupValues[2]
            val baseNum = numStr.toIntOrNull() ?: 1
            return "$pref${(baseNum + idxFila).toString().padStart(numStr.length, '0')}"
        }
        return "$bw.${(idxFila + 1).toString().padStart(3, '0')}"
    }

    val sample = sortedMiners.firstOrNull()
    fun normUrlPool(u: String) = u.trim().replace(Regex("^stratum\\+tcp://", RegexOption.IGNORE_CASE), "").lowercase()
    fun detectPoolPresetFromSample(u1: String, u2: String, u3: String): String {
        val all = "$u1 $u2 $u3".lowercase()
        return presets.firstOrNull { (k, _, urls) ->
            all.contains(k) || urls.any { normUrlPool(it) == normUrlPool(u1) }
        }?.first ?: "viabtc"
    }
    val initS1 = remember(selectedFarmId) { sample?.pool1?.takeIf { it.isNotEmpty() && it != "-" } ?: presets[0].third[0] }
    val initS2 = remember(selectedFarmId) { sample?.pool2?.takeIf { it.isNotEmpty() && it != "-" } ?: presets[0].third[1] }
    val initS3 = remember(selectedFarmId) { sample?.pool3?.takeIf { it.isNotEmpty() && it != "-" } ?: presets[0].third[2] }
    val baselinePresetKey = remember(initS1, initS2, initS3) { detectPoolPresetFromSample(initS1, initS2, initS3) }

    val baselinePassDefault = remember(baselinePresetKey) { passOficialFarmPreset(baselinePresetKey) }
    var activePreset by remember(selectedFarmId) { mutableStateOf(baselinePresetKey) }
    var userEditedPoolTable by remember(selectedFarmId) { mutableStateOf(false) }
    var s1 by remember(selectedFarmId) { mutableStateOf(initS1) }
    var s2 by remember(selectedFarmId) { mutableStateOf(initS2) }
    var s3 by remember(selectedFarmId) { mutableStateOf(initS3) }
    var initUrlsSnap by remember(selectedFarmId) { mutableStateOf(listOf(initS1, initS2, initS3)) }
    var baseWorker by remember(selectedFarmId) { mutableStateOf(sample?.worker1?.takeIf { it.isNotEmpty() && it != "-" } ?: "") }
    var basePass by remember(selectedFarmId) { mutableStateOf(baselinePassDefault) }
    var autoNum by remember(selectedFarmId) { mutableStateOf(true) }
    var openDrawerKey by remember(selectedFarmId) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var showConfirmSave by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val onlineMiners = remember(sortedMiners) { sortedMiners.filter { it.online } }
    val offlineCount = (sortedMiners.size - onlineMiners.size).coerceAtLeast(0)

    val initWorkersMap = remember(selectedFarmId) {
        sortedMiners.mapIndexed { idx, m ->
            val curW = m.worker1.takeIf { it.isNotEmpty() && it != "-" } ?: calcularWorkerFila(baseWorker, idx, m.ip)
            minerKey(m) to curW
        }.toMap()
    }
    var baselineWorkers by remember(selectedFarmId) { mutableStateOf(initWorkersMap) }
    var baselinePasses by remember(selectedFarmId) {
        mutableStateOf(sortedMiners.associate { minerKey(it) to baselinePassDefault })
    }

    val rowWorkers = remember(selectedFarmId) {
        mutableStateMapOf<String, String>().apply {
            initWorkersMap.forEach { (k, v) -> put(k, v) }
        }
    }
    val rowPasses = remember(selectedFarmId) {
        mutableStateMapOf<String, String>().apply {
            sortedMiners.forEach { m -> put(minerKey(m), baselinePassDefault) }
        }
    }
    LaunchedEffect(sortedMiners, selectedFarmId) {
        val updatedBaseW = baselineWorkers.toMutableMap()
        val updatedBaseP = baselinePasses.toMutableMap()
        var baseChanged = false
        sortedMiners.forEachIndexed { idx, m ->
            val mk = minerKey(m)
            val defW = m.worker1.takeIf { it.isNotEmpty() && it != "-" } ?: calcularWorkerFila(baseWorker, idx, m.ip)
            if (!rowWorkers.containsKey(mk)) {
                rowWorkers[mk] = defW
            }
            if (!updatedBaseW.containsKey(mk)) {
                updatedBaseW[mk] = defW
                baseChanged = true
            }
            if (!rowPasses.containsKey(mk)) {
                rowPasses[mk] = basePass.ifEmpty { baselinePassDefault }
            }
            if (!updatedBaseP.containsKey(mk)) {
                updatedBaseP[mk] = baselinePassDefault
                baseChanged = true
            }
        }
        if (baseChanged) {
            baselineWorkers = updatedBaseW
            baselinePasses = updatedBaseP
        }
    }

    val farmPoolsDirty = remember(s1, s2, s3, initUrlsSnap, rowWorkers.toMap(), rowPasses.toMap(), baselineWorkers, baselinePasses, sortedMiners) {
        val urlsChanged = listOf(normUrlPool(s1), normUrlPool(s2), normUrlPool(s3)) != initUrlsSnap.map { normUrlPool(it) }
        val rowsChanged = sortedMiners.any { m ->
            val mk = minerKey(m)
            (rowWorkers[mk].orEmpty().trim() != baselineWorkers[mk].orEmpty().trim()) ||
                (rowPasses[mk].orEmpty().trim() != baselinePasses[mk].orEmpty().trim())
        }
        urlsChanged || rowsChanged
    }

    fun applyAutoSeq(bw: String) {
        sortedMiners.forEachIndexed { idx, m ->
            rowWorkers[minerKey(m)] = calcularWorkerFila(bw, idx, m.ip)
        }
    }

    fun execSavePools() {
        if (apiKey.isEmpty() && onRequireAuth != null) {
            onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para aplicar Pools en bloque a tus ASICs."))
            return
        }
        if (saving) return
        if (onlineMiners.isEmpty()) {
            onShowToast(mTr("Todos los ASICs de esta granja están desconectados. No se pueden guardar Pools sin conexión."))
            return
        }
        val u1 = s1.trim()
        if (u1.isEmpty()) {
            onShowToast(mTr("Ingresa la dirección de la Pool 1."))
            return
        }
        val u2 = s2.trim()
        val u3 = s3.trim()
        val defPassFallback = passOficialFarmPreset(detectPoolPresetFromSample(u1, u2, u3))
        val orders = onlineMiners.mapNotNull { m ->
            val mk = minerKey(m)
            val w = (rowWorkers[mk] ?: "").trim()
            val p = (rowPasses[mk] ?: defPassFallback).trim().ifEmpty { defPassFallback }
            if (w.isEmpty()) return@mapNotNull null
            val w2 = if (u2.isNotEmpty()) w else ""
            val p2 = if (u2.isNotEmpty()) p else defPassFallback
            val w3 = if (u3.isNotEmpty()) w else ""
            val p3 = if (u3.isNotEmpty()) p else defPassFallback
            JSONObject()
                .put("ip", m.ip)
                .put("agent_id", m.agentId)
                .put("farm_id", m.farmId)
                .put("comando", "guardar_pools|$u1|$w|$p|$u2|$w2|$p2|$u3|$w3|$p3")
        }
        if (orders.isEmpty()) {
            onShowToast(mTr("Escribe un Worker válido para los ASICs."))
            return
        }
        scope.launch {
            saving = true
            val res = AppApiClient.sendCustomPoolOrders(apiKey, orders)
            saving = false
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            onShowToast(if (res.ok) (res.data ?: mTrf("Pools enviadas a %1\$d ASICs", orders.size)) else (res.errorMsg ?: mTr("Error enviando pools")))
            if (res.ok) {
                initUrlsSnap = listOf(s1, s2, s3)
                baselineWorkers = sortedMiners.associate { minerKey(it) to (rowWorkers[minerKey(it)] ?: "") }
                baselinePasses = sortedMiners.associate { minerKey(it) to (rowPasses[minerKey(it)] ?: defPassFallback) }
                userEditedPoolTable = false
                onSaved()
            }
        }
    }

    if (showConfirmSave) {
        val targetFarmLabel = if (isAllFarms) tr("Todas las granjas") else farm.nombre
        val baseConfirmTxt = trf("¿Aplicar esta configuración a %1\$d ASIC(s) en línea de '%2\$s'?", onlineMiners.size, targetFarmLabel)
        val confirmTxt = if (offlineCount > 0) {
            "$baseConfirmTxt\n\n⚠️ " + trf("%1\$d ASIC(s) sin conexión se omitirán automáticamente.", offlineCount)
        } else {
            baseConfirmTxt
        }
        AlertDialog(
            onDismissRequest = { showConfirmSave = false },
            containerColor = palette.card,
            title = { Text(tr("Aplicar Pools a Granja"), color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = { Text(confirmTxt, color = palette.textSec, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    showConfirmSave = false
                    execSavePools()
                }) { Text(tr("Aplicar"), color = palette.green, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSave = false }) { Text(tr("Cancelar"), color = palette.textMuted) }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        val canApplyPools = !saving && onlineMiners.isNotEmpty() && farmPoolsDirty
        val applyPoolsBtn: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .height(34.dp)
                    .alpha(if (canApplyPools) 1f else 0.48f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (canApplyPools) palette.green else palette.well)
                    .border(1.dp, if (canApplyPools) palette.green else palette.border, RoundedCornerShape(8.dp))
                    .clickable(enabled = !saving && (farmPoolsDirty || onlineMiners.isEmpty())) {
                        if (onlineMiners.isEmpty()) {
                            onShowToast(mTr("Todos los ASICs de esta granja están desconectados. Conecta al menos uno primero."))
                        } else if (farmPoolsDirty) {
                            showConfirmSave = true
                        }
                    }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (saving) "..." else tr("Aplicar"),
                    color = if (canApplyPools) Color(0xFF042F2E) else palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
        if (fullScreen) {
            ModuleTopBar(
                title = tr("Pool de Minería"),
                subtitle = if (isAllFarms) tr("Todas las granjas") else farm.nombre,
                icon = MgIconType.POOLS_DB,
                accent = palette.green,
                palette = palette,
                onBack = onBack,
                trailingContent = {
                    applyPoolsBtn()
                }
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.card)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.green.copy(alpha = 0.14f))
                            .border(1.dp, palette.green.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        MgVectorIcon(MgIconType.POOLS_DB, tint = palette.green, size = 15.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        AutoSizeSingleLineText(
                            text = tr("Pool de Minería"),
                            color = palette.textMain,
                            maxFontSize = 14.5.sp,
                            minFontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        AutoSizeSingleLineText(
                            text = if (isAllFarms) tr("Todas las granjas") else farm.nombre,
                            color = palette.textMuted,
                            maxFontSize = 10.sp,
                            minFontSize = 8.2.sp
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    applyPoolsBtn()
                    MgCloseIconButton(palette = palette, onClick = onBack, size = 34.dp)
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))
        }

        if (farms.size > 1 || defaultAllFarms) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.wellDeep)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val allAct = selectedFarmId == POOLS_ALL_FARMS_ID
                val allOnCnt = allMiners.count { it.online }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (allAct) palette.blue.copy(alpha = 0.18f) else palette.well)
                        .border(1.dp, if (allAct) palette.cyan else palette.borderSubtle, RoundedCornerShape(999.dp))
                        .clickable { selectedFarmId = POOLS_ALL_FARMS_ID }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (allOnCnt > 0) palette.green else palette.red))
                    Text(
                        "${tr("Todos")} (${allMiners.size})",
                        color = if (allAct) palette.textMain else palette.textMuted,
                        fontSize = 11.sp,
                        fontWeight = if (allAct) FontWeight.ExtraBold else FontWeight.SemiBold
                    )
                }
                farms.forEach { g ->
                    val act = !isAllFarms && g.farmId == farm.farmId
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (act) palette.blue.copy(alpha = 0.18f) else palette.well)
                            .border(1.dp, if (act) palette.cyan else palette.borderSubtle, RoundedCornerShape(999.dp))
                            .clickable { selectedFarmId = g.farmId }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(if (g.online > 0) palette.green else palette.red))
                        Text(
                            "${g.nombre} (${g.total})",
                            color = if (act) palette.textMain else palette.textMuted,
                            fontSize = 11.sp,
                            fontWeight = if (act) FontWeight.ExtraBold else FontWeight.SemiBold
                        )
                    }
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))
        }

                // Cuerpo scrollable (.cp-body)
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (offlineCount > 0) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.amber.copy(alpha = 0.12f))
                                    .border(1.dp, palette.amber.copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MgVectorIcon(icon = MgIconType.ALERT_TRIANGLE, tint = palette.amber, size = 15.dp)
                                Text(
                                    text = if (onlineMiners.isEmpty()) {
                                        tr("Todos los ASICs de esta granja están desconectados. No se pueden aplicar Pools hasta que vuelvan a estar en línea.")
                                    } else {
                                        trf("%1\$d ASIC(s) sin conexión se omitirán al guardar (%2\$d en línea).", offlineCount, onlineMiners.size)
                                    },
                                    color = palette.amber,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }

                    // Card 1: Plantillas de Pools Rápidas + 3 Stratums
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.card)
                                .border(1.dp, palette.cyan.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Text(tr("PLANTILLAS DE POOLS RÁPIDAS"), color = palette.cyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                presets.forEach { (key, label, urls) ->
                                    val isAct = activePreset == key
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (isAct) palette.blue.copy(alpha = 0.20f) else palette.well)
                                            .border(1.dp, if (isAct) palette.cyan else palette.borderSubtle, RoundedCornerShape(7.dp))
                                            .clickable {
                                                activePreset = key
                                                val passOf = passOficialFarmPreset(key)
                                                if (key.equals(baselinePresetKey, ignoreCase = true) && !userEditedPoolTable) {
                                                    s1 = initUrlsSnap.getOrElse(0) { urls[0] }
                                                    s2 = initUrlsSnap.getOrElse(1) { urls[1] }
                                                    s3 = initUrlsSnap.getOrElse(2) { urls[2] }
                                                } else {
                                                    s1 = urls[0]
                                                    s2 = urls[1]
                                                    s3 = urls[2]
                                                }
                                                val curBaseP = basePass.trim()
                                                if (curBaseP.isEmpty() || curBaseP == "123" || curBaseP == "x") {
                                                    basePass = passOf
                                                    sortedMiners.forEach { m ->
                                                        val mk = minerKey(m)
                                                        val curRowP = (rowPasses[mk] ?: "").trim()
                                                        if (curRowP.isEmpty() || curRowP == "123" || curRowP == "x" || autoNum) {
                                                            rowPasses[mk] = passOf
                                                        }
                                                    }
                                                }
                                            }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            label,
                                            color = if (isAct) palette.cyan else palette.textSec,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            val poolUrlMeasurer = rememberTextMeasurer()
                            val poolDensity = LocalDensity.current
                            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                                val fieldAvailPx = with(poolDensity) {
                                    // Ancho exacto interior: fila total - etiqueta(44.dp) - gap(5.dp) - padding interno(6.dp*2) - bordes/cursor(3.dp)
                                    (constraints.maxWidth.toFloat() - (44.dp + 5.dp + 12.dp + 3.dp).toPx())
                                        .coerceAtLeast(110.dp.toPx())
                                }
                                fun fitPoolRowTypography(rawUrl: String): Pair<TextUnit, TextUnit> {
                                    if (rawUrl.isEmpty()) return 11f.sp to TextUnit.Unspecified
                                    val maxSp = 11f
                                    fun measureW(spVal: Float, lsVal: Float = 0f): Int {
                                        return poolUrlMeasurer.measure(
                                            text = AnnotatedString(rawUrl),
                                            style = TextStyle(
                                                fontSize = spVal.sp,
                                                letterSpacing = if (lsVal == 0f) TextUnit.Unspecified else lsVal.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        ).size.width
                                    }
                                    if (measureW(maxSp) <= fieldAvailPx) return maxSp.sp to TextUnit.Unspecified
                                    var lo = 6.5f
                                    var hi = maxSp
                                    repeat(18) {
                                        val mid = (lo + hi) * 0.5f
                                        if (measureW(mid) <= fieldAvailPx) lo = mid else hi = mid
                                    }
                                    var bestSp = lo
                                    var bestLs = 0f
                                    var bestW = measureW(bestSp, 0f)
                                    // Si el ajuste por píxel entero de la fuente dejó margen vacío (>10px), microajustar letterSpacing con la talla siguiente
                                    if (fieldAvailPx - bestW > 10f) {
                                        val stepSp = (bestSp + 0.55f).coerceAtMost(maxSp)
                                        var lsTry = -0.05f
                                        while (lsTry >= -0.40f) {
                                            val wTry = measureW(stepSp, lsTry)
                                            if (wTry <= fieldAvailPx) {
                                                if (wTry > bestW) {
                                                    bestSp = stepSp
                                                    bestLs = lsTry
                                                    bestW = wTry
                                                }
                                                break
                                            }
                                            lsTry -= 0.05f
                                        }
                                    }
                                    return bestSp.sp to (if (bestLs == 0f) TextUnit.Unspecified else bestLs.sp)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                    listOf(
                                        Triple("Pool 1", s1) { v: String -> s1 = v; userEditedPoolTable = true },
                                        Triple("Pool 2", s2) { v: String -> s2 = v; userEditedPoolTable = true },
                                        Triple("Pool 3", s3) { v: String -> s3 = v; userEditedPoolTable = true }
                                    ).forEach { (tag, valStr, onChg) ->
                                        val (rowFontSp, rowLsSp) = remember(valStr, fieldAvailPx) {
                                            fitPoolRowTypography(valStr)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(
                                                tr(tag),
                                                color = palette.textSec,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier
                                                    .width(44.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(palette.well)
                                                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(6.dp))
                                                    .padding(vertical = 5.dp)
                                            )
                                            ScanCompactField(
                                                value = valStr,
                                                onValueChange = onChg,
                                                placeholder = if (tag == "Pool 3") tr("Opcional") else "stratum+tcp://...",
                                                palette = palette,
                                                fontSize = rowFontSp,
                                                letterSpacing = rowLsSp,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Card 2: Barra Rápida (Usuario Base + Contraseña + Auto-Numerar)
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.card)
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AutoSizeSingleLineText(
                                    text = "${tr("Usuario Base")} (Worker):",
                                    color = palette.textSec,
                                    maxFontSize = 10.5.sp,
                                    minFontSize = 7.2.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.width(108.dp)
                                )
                                ScanCompactField(
                                    value = baseWorker,
                                    onValueChange = {
                                        baseWorker = it
                                        userEditedPoolTable = true
                                        if (autoNum) applyAutoSeq(it)
                                    },
                                    placeholder = tr("Ej: MiCuenta.001"),
                                    palette = palette,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                AutoSizeSingleLineText(
                                    text = tr("Contraseña:"),
                                    color = palette.textSec,
                                    maxFontSize = 10.5.sp,
                                    minFontSize = 7.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.width(108.dp)
                                )
                                ScanCompactField(
                                    value = basePass,
                                    onValueChange = { np ->
                                        basePass = np
                                        userEditedPoolTable = true
                                        if (autoNum) {
                                            sortedMiners.forEach { m -> rowPasses[minerKey(m)] = np }
                                        }
                                    },
                                    placeholder = passOficialFarmPreset(activePreset),
                                    palette = palette,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (autoNum) palette.green.copy(alpha = 0.16f) else palette.well)
                                        .border(1.dp, if (autoNum) palette.green.copy(alpha = 0.50f) else palette.borderSubtle, RoundedCornerShape(7.dp))
                                        .clickable {
                                            autoNum = !autoNum
                                            if (autoNum) applyAutoSeq(baseWorker)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (autoNum) palette.green else palette.textMuted)
                                    )
                                    Text(
                                        if (autoNum) tr("Auto-Num: Act.") else tr("Auto-Num: Apag."),
                                        color = if (autoNum) palette.green else palette.textMuted,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Card 3: Tabla de ASICs (Ver | ASIC / IP | Worker | Contraseña) + Drawer 3 pools
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.card)
                                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.well)
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(tr("Ver"), color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(24.dp))
                                Text(tr("ASIC / IP"), color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.95f))
                                Text(tr("Worker"), color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.75f).padding(start = 4.dp))
                                Text(tr("Clave"), color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.width(50.dp).padding(start = 4.dp))
                            }
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

                            sortedMiners.forEach { m ->
                                val mk = minerKey(m)
                                val isOpen = openDrawerKey == mk
                                val wCur = rowWorkers[mk] ?: ""
                                val activeFarmPassFallback = passOficialFarmPreset(activePreset)
                                val pCur = rowPasses[mk] ?: activeFarmPassFallback

                                Column(modifier = Modifier.fillMaxWidth().alpha(if (m.online) 1f else 0.56f)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (isOpen) palette.cyan.copy(alpha = 0.08f) else Color.Transparent)
                                            .padding(horizontal = 8.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(24.dp)
                                                .height(26.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(palette.cyan.copy(alpha = 0.10f))
                                                .clickable { openDrawerKey = if (isOpen) null else mk },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(if (isOpen) "▾" else "▸", color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Column(modifier = Modifier.weight(0.95f).padding(start = 4.dp)) {
                                            Text(m.nombre, color = palette.textMain, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(m.ip, color = if (m.online) palette.cyan else palette.red, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
                                                if (!m.online) {
                                                    Text(
                                                        text = tr("Sin red"),
                                                        color = palette.amber,
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(palette.amber.copy(alpha = 0.14f))
                                                            .border(0.6.dp, palette.amber.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                        ScanCompactField(
                                            value = wCur,
                                            onValueChange = { rowWorkers[mk] = it; userEditedPoolTable = true },
                                            placeholder = tr("worker"),
                                            palette = palette,
                                            modifier = Modifier.weight(1.75f).padding(start = 4.dp)
                                        )
                                        ScanCompactField(
                                            value = pCur,
                                            onValueChange = { rowPasses[mk] = it; userEditedPoolTable = true },
                                            placeholder = activeFarmPassFallback,
                                            palette = palette,
                                            modifier = Modifier.width(50.dp).padding(start = 4.dp)
                                        )
                                    }

                                    if (isOpen) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(palette.wellDeep)
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(palette.well)
                                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    tr("Pool / URL"),
                                                    color = palette.textMuted,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.weight(1.9f)
                                                )
                                                Text(
                                                    tr("Worker"),
                                                    color = palette.textMuted,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.weight(1.05f)
                                                )
                                                Text(
                                                    tr("Clave"),
                                                    color = palette.textMuted,
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.width(44.dp)
                                                )
                                            }
                                            listOf(1 to s1, 2 to s2, 3 to s3).forEach { (idxP, urlP) ->
                                                val hasUrl = urlP.trim().isNotEmpty()
                                                val workerDisplay = if (hasUrl) wCur.ifEmpty { "-" } else "-"
                                                val passDisplay = if (hasUrl) pCur.ifEmpty { "123" } else "-"
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    PoolUrlMarqueeText(
                                                        text = "P$idxP: ${if (hasUrl) urlP.trim() else "-"}",
                                                        color = if (hasUrl) palette.textSec else palette.textMuted,
                                                        fontSize = 9.5.sp,
                                                        modifier = Modifier.weight(1.9f)
                                                    )
                                                    Text(
                                                        text = workerDisplay,
                                                        color = if (hasUrl) palette.green else palette.textMuted,
                                                        fontSize = 9.5.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1.05f)
                                                    )
                                                    Text(
                                                        text = passDisplay,
                                                        color = if (hasUrl) palette.cyan else palette.textMuted,
                                                        fontSize = 9.5.sp,
                                                        fontFamily = FontFamily.Monospace,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center,
                                                        modifier = Modifier.width(44.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))
                                }
                            }
                        }
                    }
                }
        }
    }

@Composable
private fun PoolUrlMarqueeText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 9.5.sp
) {
    val scrollState = rememberScrollState()
    val measurer = rememberTextMeasurer()
    val charWidthPx = remember(fontSize) {
        measurer.measure(
            text = AnnotatedString("M"),
            style = TextStyle(fontSize = fontSize, fontFamily = FontFamily.Monospace),
            maxLines = 1,
            softWrap = false
        ).size.width.toFloat().coerceAtLeast(8f)
    }
    LaunchedEffect(text, scrollState.maxValue) {
        scrollState.scrollTo(0)
        val maxScroll = scrollState.maxValue
        if (maxScroll <= 2) return@LaunchedEffect
        while (true) {
            delay(1000)
            val durationMs = ((maxScroll / charWidthPx) * 1000f).toInt().coerceIn(2000, 45000)
            scrollState.animateScrollTo(
                value = maxScroll,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = durationMs,
                    easing = androidx.compose.animation.core.LinearEasing
                )
            )
            delay(900)
            scrollState.scrollTo(0)
        }
    }
    Box(modifier = modifier.clipToBounds()) {
        Row(modifier = Modifier.horizontalScroll(scrollState, enabled = false)) {
            Text(
                text = text,
                color = color,
                fontSize = fontSize,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun PoolsEditorModal(
    palette: MgPalette,
    title: String,
    initialPools: List<PoolInfo>,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit
) {
    val p1Init = initialPools.getOrNull(0)
    val p2Init = initialPools.getOrNull(1)
    val p3Init = initialPools.getOrNull(2)

    var u1 by remember { mutableStateOf(p1Init?.url?.takeIf { it != "-" } ?: "") }
    var w1 by remember { mutableStateOf(p1Init?.worker?.takeIf { it != "-" } ?: "") }
    val initDefBulkPass = if (u1.lowercase().let { it.contains("nicehash") || it.contains("f2pool") || it.contains("braiins") || it.contains("slushpool") }) "x" else "123"
    var pw1 by remember { mutableStateOf(initDefBulkPass) }
    var u2 by remember { mutableStateOf(p2Init?.url?.takeIf { it != "-" } ?: "") }
    var w2 by remember { mutableStateOf(p2Init?.worker?.takeIf { it != "-" } ?: "") }
    var pw2 by remember { mutableStateOf(initDefBulkPass) }
    var u3 by remember { mutableStateOf(p3Init?.url?.takeIf { it != "-" } ?: "") }
    var w3 by remember { mutableStateOf(p3Init?.worker?.takeIf { it != "-" } ?: "") }
    var pw3 by remember { mutableStateOf(if (u3.isNotEmpty()) initDefBulkPass else "") }

    val bulkPresets = listOf(
        "ViaBTC" to listOf("stratum+tcp://btc.viabtc.io:3333", "stratum+tcp://btc.viabtc.io:443", "stratum+tcp://btc.viabtc.io:25"),
        "NiceHash" to listOf("stratum+tcp://sha256asicboost.auto.nicehash.com:9200", "stratum+tcp://sha256asicboost.auto.nicehash.com:9200#xnsub", "stratum+ssl://sha256asicboost.auto.nicehash.com:443"),
        "F2Pool" to listOf("stratum+tcp://btc.f2pool.com:1314", "stratum+tcp://btc.f2pool.com:3333", "stratum+tcp://btc.f2pool.com:25"),
        "AntPool" to listOf("stratum+tcp://ss.antpool.com:3333", "stratum+tcp://ss.antpool.com:443", "stratum+tcp://ss.antpool.com:25"),
        "Braiins" to listOf("stratum+tcp://stratum.braiins.com:3333", "stratum+tcp://stratum.braiins.com:443", "stratum+ssl://stratum.braiins.com:3443")
    )
    fun bulkPassOficial(name: String): String =
        if (name.equals("ViaBTC", ignoreCase = true) || name.equals("AntPool", ignoreCase = true)) "123" else "x"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(title, color = palette.textMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    bulkPresets.forEach { (pName, pUrls) ->
                        val isCur = u1.trim().equals(pUrls[0], ignoreCase = true)
                        FilterPill(pName, isCur, palette, palette.green) {
                            val pOf = bulkPassOficial(pName)
                            u1 = pUrls[0]
                            u2 = pUrls[1]
                            u3 = pUrls[2]
                            if (pw1.trim().let { it.isEmpty() || it == "123" || it == "x" }) pw1 = pOf
                            if (pw2.trim().let { it.isEmpty() || it == "123" || it == "x" }) pw2 = pOf
                            if (pw3.trim().let { it.isEmpty() || it == "123" || it == "x" }) pw3 = pOf
                        }
                    }
                }
                val defBulkFallback = if (u1.lowercase().let { it.contains("nicehash") || it.contains("f2pool") || it.contains("braiins") || it.contains("slushpool") }) "x" else "123"
                Text(tr("POOL 1 (PRINCIPAL)"), color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                ProInputField(u1, { u1 = it }, "stratum+tcp://btc.viabtc.io:3333", palette, tr("URL Pool 1"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProInputField(w1, { w1 = it }, tr("cuenta.worker"), palette, tr("Worker 1"), modifier = Modifier.weight(1.4f))
                    ProInputField(pw1, { pw1 = it }, defBulkFallback, palette, tr("Clave 1"), modifier = Modifier.weight(0.6f))
                }

                Text(tr("POOL 2 (RESPALDO)"), color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                ProInputField(u2, { u2 = it }, "stratum+tcp://...", palette, tr("URL Pool 2"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProInputField(w2, { w2 = it }, tr("cuenta.worker"), palette, tr("Worker 2"), modifier = Modifier.weight(1.4f))
                    ProInputField(pw2, { pw2 = it }, defBulkFallback, palette, tr("Clave 2"), modifier = Modifier.weight(0.6f))
                }

                Text(tr("POOL 3 (RESPALDO)"), color = palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                ProInputField(u3, { u3 = it }, "stratum+tcp://...", palette, tr("URL Pool 3"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProInputField(w3, { w3 = it }, tr("cuenta.worker"), palette, tr("Worker 3"), modifier = Modifier.weight(1.4f))
                    ProInputField(pw3, { pw3 = it }, defBulkFallback, palette, tr("Clave 3"), modifier = Modifier.weight(0.6f))
                }
            }
        },
        confirmButton = {
            val saveFallback = if (u1.lowercase().let { it.contains("nicehash") || it.contains("f2pool") || it.contains("braiins") || it.contains("slushpool") }) "x" else "123"
            TextButton(
                enabled = u1.trim().isNotEmpty(),
                onClick = {
                    onSave(
                        mapOf(
                            "u1" to u1.trim(), "w1" to w1.trim(), "p1" to pw1.trim().ifEmpty { saveFallback },
                            "u2" to u2.trim(), "w2" to w2.trim(), "p2" to pw2.trim().ifEmpty { saveFallback },
                            "u3" to u3.trim(), "w3" to w3.trim(), "p3" to pw3.trim()
                        )
                    )
                }
            ) {
                Text(tr("Aplicar Pools"), color = palette.blue, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancelar"), color = palette.textMuted) }
        }
    )
}

@Composable
fun NetworkConfigModal(
    palette: MgPalette,
    ipActual: String,
    hostnameInit: String,
    netProtoInit: String,
    gatewayInit: String,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit
) {
    val initProto = remember(netProtoInit) { if (netProtoInit.equals("DHCP", true)) "1" else "2" }
    val initHost = remember(hostnameInit) { hostnameInit.ifEmpty { "Antminer" } }
    var proto by remember(initProto) { mutableStateOf(initProto) }
    var host by remember(initHost) { mutableStateOf(initHost) }
    var nip by remember(ipActual) { mutableStateOf(ipActual) }
    var mask by remember { mutableStateOf("255.255.255.0") }
    var gw by remember(gatewayInit) { mutableStateOf(gatewayInit.ifEmpty { "192.168.0.1" }) }
    var dns by remember { mutableStateOf("8.8.8.8") }
    val modalNetDirty = proto != initProto ||
        host.trim() != initHost.trim() ||
        (proto == "2" && (
            nip.trim() != ipActual.trim() ||
                mask.trim() != "255.255.255.0" ||
                gw.trim() != gatewayInit.ifEmpty { "192.168.0.1" }.trim() ||
                dns.trim() != "8.8.8.8"
            ))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(tr("Configuración de Red LAN"), color = palette.textMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterPill(tr("IP Fija (Estática)"), proto == "2", palette, palette.cyan) { proto = "2" }
                    FilterPill(tr("Automática (DHCP)"), proto == "1", palette, palette.blue) { proto = "1" }
                }
                ProInputField(host, { host = it }, "Antminer", palette, tr("Nombre del Equipo"))
                if (proto == "2") {
                    ProInputField(nip, { nip = it }, "192.168.0.10", palette, tr("Dirección IPv4"))
                    ProInputField(mask, { mask = it }, "255.255.255.0", palette, tr("Máscara de Subred"))
                    ProInputField(gw, { gw = it }, "192.168.0.1", palette, tr("Puerta de Enlace (Router)"))
                    ProInputField(dns, { dns = it }, "8.8.8.8", palette, tr("Servidor DNS"))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = modalNetDirty,
                onClick = {
                onSave(
                    mapOf(
                        "host" to host.trim().ifEmpty { "Antminer" },
                        "proto" to proto,
                        "nip" to nip.trim().ifEmpty { ipActual },
                        "mask" to mask.trim().ifEmpty { "255.255.255.0" },
                        "gw" to gw.trim().ifEmpty { "192.168.0.1" },
                        "dns" to dns.trim().ifEmpty { "8.8.8.8" }
                    )
                )
            }) {
                Text(tr("Guardar Red"), color = if (modalNetDirty) palette.blue else palette.textMuted, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancelar"), color = palette.textMuted) }
        }
    )
}

@Composable
fun PlanesSuscripcionDialog(
    palette: MgPalette,
    apiKey: String,
    usuario: UsuarioInfo,
    minerosUsados: Int,
    granjasUsadas: Int,
    onDismiss: () -> Unit,
    onPlanUpdated: () -> Unit,
    onShowToast: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        PlanesSuscripcionScreenContent(
            palette = palette,
            apiKey = apiKey,
            usuario = usuario,
            minerosUsados = minerosUsados,
            granjasUsadas = granjasUsadas,
            fullScreen = false,
            onBack = onDismiss,
            onPlanUpdated = onPlanUpdated,
            onShowToast = onShowToast
        )
    }
}

@Composable
fun PlanesSuscripcionScreenContent(
    palette: MgPalette,
    apiKey: String,
    usuario: UsuarioInfo,
    minerosUsados: Int,
    granjasUsadas: Int,
    fullScreen: Boolean = true,
    onBack: () -> Unit,
    onPlanUpdated: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val isPlayStore = BuildConfig.ES_GOOGLE_PLAY
    val planActual = usuario.planDetalle.ifEmpty { usuario.plan }
    val granjasMax = usuario.granjasMax.coerceAtLeast(1)
    val minerosMax = usuario.limiteEfectivo.coerceAtLeast(3)
    val pctAsics = ((minerosUsados.toFloat() / minerosMax.toFloat()) * 100f).toInt().coerceIn(0, 100)

    // Enfoque Tinder Gold: Pro (indice 2) o A Medida (indice 3) si su flota supera 20 ASICs
    val initCustomAsics = remember(minerosUsados) {
        if (minerosUsados > 20) (((minerosUsados - 1) / 10 + 1) * 10).coerceIn(30, 500) else 30
    }
    var selectedTier by remember { mutableIntStateOf(if (minerosUsados > 20) 3 else 2) }
    var cicloMeses by remember { mutableIntStateOf(6) }
    var customAsics by remember { mutableIntStateOf(initCustomAsics) }
    var busyPlan by remember { mutableStateOf(false) }
    var cuponTxt by remember { mutableStateOf("") }
    var busyCupon by remember { mutableStateOf(false) }

    var showRechargeBox by remember { mutableStateOf(false) }
    var montoUsdtTxt by remember { mutableStateOf("39.31") }
    var redUsdt by remember { mutableStateOf("usdtbsc") }
    var creatingUsdt by remember { mutableStateOf(false) }
    var activeOrder by remember { mutableStateOf<JSONObject?>(null) }
    var checkingPago by remember { mutableStateOf(false) }
    val montoUsdtVal = montoUsdtTxt.replace(',', '.').toDoubleOrNull()?.coerceIn(3.0, 5000.0) ?: 39.31

    val goldAccent = Color(0xFFF59E0B)
    val goldBright = Color(0xFFFDE047)
    val factorCiclo = when (cicloMeses) {
        3 -> 0.90
        6 -> 0.82
        12 -> 0.75
        else -> 1.00
    }

    Column(
        modifier = if (fullScreen) {
            Modifier.fillMaxSize().background(palette.bg)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 18.dp)
                .widthIn(max = 520.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(palette.card)
                .border(1.5.dp, goldAccent.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
        }
    ) {
        if (fullScreen) {
            ModuleTopBar(
                title = if (isPlayStore) tr("Niveles y Capacidad") else tr("Planes"),
                subtitle = buildString {
                    append(trf("Nivel actual: %1\$s", MgI18n.trPlanName(planActual, LocalAppLang.current)))
                    if (!usuario.proHasta.isNullOrEmpty() && (usuario.proDias ?: 0) > 0) {
                        append(" · ${usuario.proDias}d")
                    }
                },
                icon = MgIconType.SHIELD_CHECK,
                accent = goldAccent,
                palette = palette,
                onBack = onBack,
                trailingContent = if (!isPlayStore) {
                    {
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.well)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                                .clickable { showRechargeBox = !showRechargeBox }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(tr("USDT"), color = palette.textMuted, fontSize = 7.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "$${String.format(Locale.US, "%.2f", usuario.saldoUsdt)}",
                                color = palette.green,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                } else null
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                palette.card,
                                goldAccent.copy(alpha = 0.14f),
                                palette.card
                            )
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(goldAccent.copy(alpha = 0.14f))
                            .border(1.dp, goldAccent.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = goldAccent, size = 15.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPlayStore) tr("NIVELES Y CAPACIDAD DE FLOTA") else tr("PLANES Y CAPACIDAD DE FLOTA"),
                            color = goldAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = trf("Nivel actual: %1\$s", MgI18n.trPlanName(planActual, LocalAppLang.current)),
                            color = palette.textMain,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (!usuario.proHasta.isNullOrEmpty() && (usuario.proDias ?: 0) > 0) {
                            Text(
                                text = trf("%1\$d días activos · vence %2\$s", usuario.proDias, usuario.proHasta),
                                color = palette.green,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (usuario.esPruebaPro) {
                            Text(
                                text = tr("★ Prueba Pro 7d activa: todas las herramientas desbloqueadas"),
                                color = goldAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        } else if (isPlayStore) {
                            Text(
                                text = tr("★ Cuentas nuevas incluyen 7 días nivel Pro gratis"),
                                color = palette.cyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                if (!isPlayStore) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.well)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                            .clickable { showRechargeBox = !showRechargeBox }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(tr("SALDO USDT"), color = palette.textMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = "$${String.format(Locale.US, "%.2f", usuario.saldoUsdt)}",
                            color = palette.green,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                MgCloseIconButton(palette = palette, onClick = onBack, size = 34.dp)
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))
        }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Barras de Uso Actual + Alerta de Capacidad (Aversión a la pérdida)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.well)
                        .border(1.dp, if (pctAsics >= 66) goldAccent.copy(alpha = 0.5f) else palette.borderSubtle, RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("TU USO ACTUAL"), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        if (minerosUsados >= minerosMax) {
                            Text(
                                text = trf("⚠ Límite %1\$d/%2\$d · sin Watchdog extra", minerosUsados, minerosMax),
                                color = palette.red,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(palette.red.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        } else if (pctAsics >= 66) {
                            Text(
                                text = trf("⚠ Flota al %1\$d%%", pctAsics),
                                color = goldAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(goldAccent.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    PlanUsageBar(tr("Granjas activas"), granjasUsadas, granjasMax, palette.cyan, palette)
                    PlanUsageBar(tr("Equipos ASIC"), minerosUsados, minerosMax, if (pctAsics >= 75) goldAccent else palette.blue, palette)
                }

                if (!isPlayStore) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.blue.copy(alpha = 0.10f))
                            .border(1.dp, palette.cyan.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = palette.green, size = 15.dp)
                        Text(
                            text = tr("Evitar 1 caída o hashboard (\$450+) paga años de Pro. Otros cobran \$0.60–\$2/ASIC; aquí pagas \$0.40/ASIC y tus días se acumulan."),
                            color = palette.textSec,
                            fontSize = 10.8.sp,
                            lineHeight = 14.5.sp
                        )
                    }
                }

                // Selector horizontal estilo Tinder de los 4 niveles (Pro pre-seleccionado)
                val tierLabels = listOf(tr("Base 3"), tr("Inicio 10"), tr("★ Pro 20"), "30+")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.wellDeep)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tierLabels.forEachIndexed { idx, lbl ->
                        val active = selectedTier == idx
                        val isProTab = idx == 2
                        val pillBg = when {
                            active && isProTab -> Brush.horizontalGradient(listOf(goldAccent, goldBright))
                            active -> Brush.horizontalGradient(listOf(palette.blue, palette.cyan))
                            else -> SolidColor(Color.Transparent)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(pillBg)
                                .clickable { selectedTier = idx }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = lbl,
                                color = if (active) Color(0xFF05070C) else (if (isProTab) goldAccent else palette.textSec),
                                fontSize = 11.sp,
                                fontWeight = if (active || isProTab) FontWeight.ExtraBold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Selector de Ciclo solo en versión directa (!isPlayStore)
                if (!isPlayStore) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.well)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(10.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(1 to tr("1m"), 3 to tr("3m -10%"), 6 to tr("★ 6m -18%"), 12 to tr("12m -25%")).forEach { (m, txt) ->
                            val active = cicloMeses == m
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) goldAccent else Color.Transparent)
                                    .clickable { cicloMeses = m }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = txt,
                                    color = if (active) Color(0xFF05070C) else palette.textSec,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Tarjeta Focal Elevada (Estilo Tinder Gold Center-Stage)
                val tierTitle: String
                val tierTag: String
                val tierCapText: String
                val tierAccent: Color
                val tierBaseCost: Double
                val tierAsics: Int
                val tierPlanKey: String
                val tierFeatures: List<Pair<String, Boolean>>
                when (selectedTier) {
                    0 -> {
                        tierTitle = tr("Gratis")
                        tierTag = if (usuario.limiteEfectivo <= 4 && !usuario.esPro) tr("NIVEL ACTUAL") else tr("NIVEL BASE")
                        tierCapText = tr("3 ASICs · 1 sede")
                        tierAccent = palette.textSec
                        tierBaseCost = 0.0
                        tierAsics = 3
                        tierPlanKey = "free"
                        tierFeatures = listOf(
                            tr("1 granja / hasta 3 equipos ASIC") to true,
                            tr("Telemetría en vivo y alertas Telegram") to true,
                            tr("Watchdog de reinicio automático 24/7") to false,
                            tr("Mapa de Racks y Enlaces Hosting") to false
                        )
                    }
                    1 -> {
                        tierTitle = tr("Inicio")
                        tierTag = if (planActual.equals("Inicio", ignoreCase = true)) tr("NIVEL ACTUAL") else tr("ESCALÓN INICIAL")
                        tierCapText = tr("10 ASICs · 2 sedes")
                        tierAccent = palette.cyan
                        tierBaseCost = 4.99
                        tierAsics = 10
                        tierPlanKey = "inicio"
                        tierFeatures = listOf(
                            (if (isPlayStore) tr("2 granjas / hasta 10 mineros ASIC") else tr("3 base + 7 extra · \$0.50/ASIC base")) to true,
                            tr("Watchdog automático de reinicio 24/7") to true,
                            tr("Historial de telemetría 7 días") to true,
                            tr("Sin Corte Térmico, Racks ni Hosting") to false
                        )
                    }
                    3 -> {
                        tierTitle = tr("Personalizado")
                        tierTag = if (planActual.contains("Personalizado", ignoreCase = true)) tr("NIVEL ACTUAL") else tr("ESCALA INDUSTRIAL")
                        tierCapText = if (isPlayStore) tr("30+ ASICs · Sedes ∞") else trf("%1\$d ASICs · Sedes ∞", customAsics)
                        tierAccent = palette.purple
                        tierBaseCost = 7.99 + ((customAsics - 20).coerceAtLeast(10) / 10.0) * 4.00
                        tierAsics = customAsics
                        tierPlanKey = "custom"
                        tierFeatures = listOf(
                            tr("Granjas ilimitadas / 30 a 1,000+ ASICs") to true,
                            tr("Watchdog + Corte Térmico Hydro automático") to true,
                            tr("Mapa de Racks, Hosting y Roles de Técnicos") to true,
                            (if (isPlayStore) tr("Historial completo 30 días+ y soporte VIP") else tr("Pro (\$7.99) + \$4.00 por cada 10 ASICs extra")) to true
                        )
                    }
                    else -> {
                        tierTitle = tr("Pro")
                        tierTag = if (planActual.equals("Pro", ignoreCase = true)) tr("★ ACTUAL · FAVORITO") else tr("★ MÁS POPULAR · FAVORITO")
                        tierCapText = tr("20 ASICs · 5 sedes")
                        tierAccent = goldAccent
                        tierBaseCost = 7.99
                        tierAsics = 20
                        tierPlanKey = "pro"
                        tierFeatures = listOf(
                            (if (isPlayStore) tr("5 granjas / hasta 20 mineros ASIC") else tr("3 base + 17 extra · \$0.40/ASIC base")) to true,
                            tr("Watchdog 24/7 y Corte Térmico Hydro") to true,
                            tr("Mapa de Racks y Enlaces públicos Hosting") to true,
                            tr("Historial térmico completo de 30 días") to true
                        )
                    }
                }

                val isHeroPro = selectedTier == 2
                val heroBorderBrush = if (isHeroPro) {
                    Brush.linearGradient(listOf(goldAccent, goldBright, Color(0xFFD97706)))
                } else {
                    SolidColor(tierAccent.copy(alpha = 0.65f))
                }
                val effMensual = tierBaseCost * factorCiclo
                val totalNeto = kotlin.math.round(tierBaseCost * cicloMeses * factorCiclo * 100.0) / 100.0
                val ahorro = kotlin.math.max(0.0, (tierBaseCost * cicloMeses) - totalNeto)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(15.dp))
                        .background(
                            if (isHeroPro) {
                                Brush.verticalGradient(listOf(goldAccent.copy(alpha = 0.16f), palette.well))
                            } else {
                                SolidColor(palette.well)
                            }
                        )
                        .border(if (isHeroPro) 2.dp else 1.dp, heroBorderBrush, RoundedCornerShape(15.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = tierTag,
                                color = Color(0xFF05070C),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isHeroPro) goldBright else tierAccent)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            Text(
                                text = tierTitle,
                                color = if (isHeroPro) palette.gold else palette.textMain,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (isPlayStore) {
                                Text(
                                    text = tierCapText,
                                    color = tierAccent,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(tr("Capacidad técnica"), color = palette.textMuted, fontSize = 10.sp)
                            } else if (tierBaseCost <= 0.0) {
                                Text(tr("$0 /mes"), color = palette.textMain, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                                Text(tierCapText, color = palette.textMuted, fontSize = 10.5.sp)
                            } else {
                                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (factorCiclo < 1.0) {
                                        Text(
                                            text = "$${String.format(Locale.US, "%.2f", tierBaseCost)}",
                                            color = palette.textMuted,
                                            fontSize = 11.5.sp,
                                            textDecoration = TextDecoration.LineThrough,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    Text(
                                        text = trf("\$%1\$s/m", String.format(Locale.US, "%.2f", effMensual)),
                                        color = tierAccent,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                Text(
                                    text = if (ahorro > 0.0) trf("Ahorras \$%1\$s · Total \$%2\$s", String.format(Locale.US, "%.2f", ahorro), String.format(Locale.US, "%.2f", totalNeto)) else tierCapText,
                                    color = palette.green,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = trf("Equivalente a ~\$%1\$s / día", String.format(Locale.US, "%.2f", effMensual / 30.0)),
                                    color = if (isHeroPro) goldBright else palette.cyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    tierFeatures.forEach { (feat, unlocked) ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            Text(
                                text = if (unlocked) "✓" else "—",
                                color = if (unlocked) (if (isHeroPro) palette.gold else palette.green) else palette.textMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = feat,
                                color = if (unlocked) palette.textMain else palette.textMuted,
                                fontSize = 12.sp,
                                fontWeight = if (unlocked) FontWeight.Medium else FontWeight.Normal
                            )
                        }
                    }

                    if (!isPlayStore && selectedTier == 3) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(palette.wellDeep)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("Capacidad deseada:"), color = palette.textSec, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)).background(palette.card).border(1.dp, palette.border, RoundedCornerShape(7.dp)).clickable { if (customAsics > 30) customAsics -= 10 },
                                    contentAlignment = Alignment.Center
                                ) { Text("−", color = palette.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                                Text("$customAsics", color = palette.cyan, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                                Box(
                                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)).background(palette.card).border(1.dp, palette.border, RoundedCornerShape(7.dp)).clickable { if (customAsics < 500) customAsics += 10 },
                                    contentAlignment = Alignment.Center
                                ) { Text("+", color = palette.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                            }
                        }
                    }

                    if (!isPlayStore && selectedTier > 0) {
                        Button(
                            onClick = {
                                if (apiKey.isEmpty() && onRequireAuth != null) {
                                    onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para activar planes de flota."))
                                    return@Button
                                }
                                scope.launch {
                                    busyPlan = true
                                    val res = AppApiClient.activarPlan(apiKey, tierPlanKey, tierAsics, cicloMeses)
                                    busyPlan = false
                                    if (res.data?.optBoolean("saldo_insuficiente", false) == true) {
                                        val falt = res.data.optDouble("faltante", totalNeto - usuario.saldoUsdt)
                                            .coerceAtLeast(3.0)
                                        montoUsdtTxt = String.format(Locale.US, "%.2f", kotlin.math.round(falt * 100.0) / 100.0)
                                        showRechargeBox = true
                                    }
                                    onShowToast(res.data?.optString("msg") ?: res.errorMsg ?: mTr("Error"))
                                    if (res.ok) onPlanUpdated()
                                }
                            },
                            enabled = !busyPlan,
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = if (isHeroPro) goldAccent else tierAccent)
                        ) {
                            Text(
                                text = trf("Activar %1\$s (\$%2\$s)", tierTitle, String.format(Locale.US, "%.2f", totalNeto)),
                                color = Color(0xFF05070C),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }

                // Matriz Comparativa Estilo Tinder (Pérdida-Aversión visual sin textos de pago en Play)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(palette.well)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(13.dp))
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = tr("COMPARATIVA DE FUNCIONES POR NIVEL"),
                        color = palette.textMuted,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Función"), modifier = Modifier.weight(1.65f), color = palette.textSec, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        listOf(tr("Base"), tr("Ini"), tr("★ Pro"), "30+").forEachIndexed { idx, col ->
                            Text(
                                text = col,
                                modifier = Modifier
                                    .weight(0.75f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (idx == 2) goldAccent.copy(alpha = 0.16f) else Color.Transparent)
                                    .clickable { selectedTier = idx }
                                    .padding(vertical = 3.dp),
                                textAlign = TextAlign.Center,
                                color = if (idx == 2) goldAccent else palette.textMuted,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.border))

                    val matrixRows = listOf(
                        listOf(tr("Equipos ASIC"), "3", "10", "20", "30+"),
                        listOf(tr("Granjas / Sedes"), "1", "2", "5", "∞"),
                        listOf(tr("Watchdog 24/7"), "—", "✓", "✓", "✓"),
                        listOf(tr("Corte Térmico"), "—", "—", "✓", "✓"),
                        listOf(tr("Mapa de Racks"), "—", "—", "✓", "✓"),
                        listOf(tr("Hosting Público"), "—", "—", "✓", "✓"),
                        listOf(tr("Historial"), "24h", "7d", "30d", "30d+")
                    )
                    matrixRows.forEachIndexed { rIdx, cols ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (rIdx % 2 == 1) palette.wellDeep.copy(alpha = 0.4f) else Color.Transparent)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(cols[0], modifier = Modifier.weight(1.65f), color = palette.textMain, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
                            for (c in 1..4) {
                                val cell = cols[c]
                                val isOk = cell == "✓"
                                val isMiss = cell == "—"
                                val isProCol = c == 3
                                Text(
                                    text = cell,
                                    modifier = Modifier
                                        .weight(0.75f)
                                        .background(if (isProCol) goldAccent.copy(alpha = 0.08f) else Color.Transparent),
                                    textAlign = TextAlign.Center,
                                    color = when {
                                        isOk && isProCol -> palette.gold
                                        isOk -> palette.green
                                        isMiss -> palette.textMuted.copy(alpha = 0.6f)
                                        isProCol -> palette.amber
                                        else -> palette.textSec
                                    },
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isOk || isProCol) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                if (isPlayStore) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.well)
                            .border(1.dp, palette.cyan.copy(alpha = 0.30f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = palette.cyan, size = 14.dp)
                            Text(
                                text = tr("CAPACIDAD TÉCNICA DE CUENTA"),
                                color = palette.cyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Text(
                            text = tr("Visualiza aquí los límites técnicos y herramientas asignadas a cada nivel de tu cuenta de monitoreo ASIC."),
                            color = palette.textSec,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                if (!BuildConfig.ES_GOOGLE_PLAY) {
                    // Recarga rápida USDT dentro de la app (prioridad principal para conversión)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.well)
                            .border(1.dp, if (showRechargeBox) palette.cyan.copy(alpha = 0.55f) else palette.border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().clickable { showRechargeBox = !showRechargeBox },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tr("RECARGAR SALDO CON USDT"), color = palette.cyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            Text(if (showRechargeBox) tr("Ocultar") else tr("Abrir ▾"), color = palette.cyan, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                        if (showRechargeBox) {
                            Text(tr("Recomendado: BEP20 o Solana (~\$0.15 fee)"), color = palette.green, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("4.99", "7.99", "24.55", "39.31", "71.91", "50.00").forEach { mStr ->
                                    FilterPill("$$mStr", montoUsdtTxt == mStr, palette, palette.green) { montoUsdtTxt = mStr }
                                }
                            }
                            ProInputField(
                                value = montoUsdtTxt,
                                onValueChange = { raw ->
                                    val clean = raw.filter { it.isDigit() || it == '.' || it == ',' }
                                    montoUsdtTxt = clean
                                },
                                placeholder = "39.31",
                                palette = palette,
                                keyboardType = KeyboardType.Decimal
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterPill("BEP20 ⭐", redUsdt == "usdtbsc", palette, palette.cyan) { redUsdt = "usdtbsc" }
                                FilterPill("Solana", redUsdt == "usdtsol", palette, palette.cyan) { redUsdt = "usdtsol" }
                                FilterPill("TRC20", redUsdt == "usdttrc20", palette, palette.cyan) { redUsdt = "usdttrc20" }
                            }
                            Button(
                                onClick = {
                                    if (apiKey.isEmpty() && onRequireAuth != null) {
                                        onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para recargar saldo USDT en tu cuenta."))
                                        return@Button
                                    }
                                    if (creatingUsdt) return@Button
                                    scope.launch {
                                        creatingUsdt = true
                                        val res = AppApiClient.crearPagoUsdt(apiKey, montoUsdtVal, redUsdt)
                                        creatingUsdt = false
                                        if (res.ok && res.data != null) {
                                            activeOrder = res.data
                                        } else {
                                            onShowToast(res.errorMsg ?: mTr("No se pudo generar dirección USDT"))
                                        }
                                    }
                                },
                                enabled = !creatingUsdt,
                                modifier = Modifier.fillMaxWidth().height(40.dp),
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                            ) {
                                Text(
                                    if (creatingUsdt) tr("Generando orden USDT...") else trf("Generar Dirección de Pago (\$%1\$s USDT)", String.format(Locale.US, "%.2f", montoUsdtVal)),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            activeOrder?.let { ord ->
                                val orderId = ord.optString("order_id")
                                val addr = ord.optString("pay_address")
                                val amt = ord.optDouble("pay_amount", montoUsdtVal)
                                val qrB64 = ord.optString("qr_b64")
                                val bmpQr = remember(qrB64) {
                                    try {
                                        val cleanB64 = qrB64.substringAfter("base64,", qrB64)
                                        val bytes = Base64.decode(cleanB64, Base64.DEFAULT)
                                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                                    } catch (_: Exception) { null }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(palette.wellDeep)
                                        .border(1.dp, palette.blue.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    Text(trf("Envía exacto: %1\$s USDT (%2\$s)", amt, ord.optString("red_label")), color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    if (bmpQr != null) {
                                        Image(
                                            bitmap = bmpQr,
                                            contentDescription = "QR USDT",
                                            modifier = Modifier.size(135.dp).clip(RoundedCornerShape(8.dp)).background(Color.White).padding(6.dp)
                                        )
                                    }
                                    Text(
                                        text = addr,
                                        color = palette.green,
                                        fontSize = 10.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                clipboard.setText(AnnotatedString(addr))
                                                onShowToast(mTr("Dirección USDT copiada"))
                                            }
                                            .padding(4.dp)
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(addr))
                                                onShowToast(mTr("Dirección USDT copiada"))
                                            },
                                            modifier = Modifier.weight(1f).height(36.dp),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(tr("Copiar Dirección"), color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = {
                                                if (checkingPago || orderId.isEmpty()) return@Button
                                                scope.launch {
                                                    checkingPago = true
                                                    val stRes = AppApiClient.consultarEstadoPagoUsdt(apiKey, orderId)
                                                    checkingPago = false
                                                    val est = stRes.data?.optString("estado", "") ?: ""
                                                    if (est == "pagado") {
                                                        onShowToast(mTr("¡Pago USDT confirmado y acreditado!"))
                                                        activeOrder = null
                                                        onPlanUpdated()
                                                    } else {
                                                        onShowToast(mTrf("Estado actual: %1\$s", est.ifEmpty { mTr("esperando confirmación") }))
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(36.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = palette.green)
                                        ) {
                                            Text(if (checkingPago) tr("Revisando...") else tr("Verificar Pago"), color = Color(0xFF042F2E), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Barra discreta de cupón promocional (debajo de USDT para no frenar conversión)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.well)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(tr("CUPÓN PROMOCIONAL"), color = palette.green, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Text(tr("Si recibiste un código especial de campaña, ingrésalo aquí."), color = palette.textSec, fontSize = 11.5.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            ProInputField(
                                value = cuponTxt,
                                onValueChange = { cuponTxt = it.uppercase() },
                                placeholder = tr("Código promocional"),
                                palette = palette,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (apiKey.isEmpty() && onRequireAuth != null) {
                                        onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para canjear cupones promocionales."))
                                        return@Button
                                    }
                                    if (busyCupon || cuponTxt.isBlank()) return@Button
                                    scope.launch {
                                        busyCupon = true
                                        val res = AppApiClient.canjearCupon(apiKey, cuponTxt)
                                        busyCupon = false
                                        onShowToast(if (res.ok) (res.data ?: mTr("Cupón aplicado")) else (res.errorMsg ?: mTr("Cupón inválido")))
                                        if (res.ok) onPlanUpdated()
                                    }
                                },
                                enabled = !busyCupon,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = palette.green)
                            ) {
                                Text(if (busyCupon) "..." else tr("Aplicar"), color = Color(0xFF042F2E), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
}

@Composable
private fun PlanUsageBar(label: String, used: Int, max: Int, accent: Color, palette: MgPalette) {
    val safeMax = max.coerceAtLeast(1)
    val frac = if (max >= 999) 0.12f else (used.toFloat() / safeMax.toFloat()).coerceIn(0.03f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = palette.textSec, fontSize = 11.5.sp)
            Text(
                text = "$used / ${if (max >= 999) tr("Ilimitado") else max}",
                color = palette.textMain,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.wellDeep)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(frac)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent)
            )
        }
    }
}
