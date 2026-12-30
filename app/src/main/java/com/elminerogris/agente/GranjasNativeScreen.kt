package com.elminerogris.agente

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GranjasNativeScreen(
    palette: MgPalette,
    apiKey: String,
    dash: AppDashboardData,
    refreshing: Boolean = false,
    topContentPadding: Dp = 12.dp,
    bottomContentPadding: Dp = 12.dp,
    showInlineHeader: Boolean = true,
    onOpenScanner: () -> Unit,
    onOpenMiner: (MineroItem) -> Unit,
    onOpenAgenteLocal: () -> Unit,
    onOpenWebPage: (String) -> Unit,
    onRefresh: () -> Unit,
    onUnauthorized: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val isGuest = apiKey.isEmpty()
    var renamingFarm by remember { mutableStateOf<GranjaItem?>(null) }
    var gpsFarm by remember { mutableStateOf<Pair<GranjaItem, List<MineroItem>>?>(null) }
    var deletingFarm by remember { mutableStateOf<GranjaItem?>(null) }
    var poolsFarm by remember { mutableStateOf<Pair<GranjaItem, List<MineroItem>>?>(null) }
    var confirmFarmCmd by remember { mutableStateOf<Triple<GranjaItem, String, List<String>>?>(null) }
    var busyAction by remember { mutableStateOf(false) }
    var activeTooltip by remember { mutableStateOf<InfoTipData?>(null) }

    renamingFarm?.let { farmRen ->
        RenombrarGranjaModal(
            palette = palette,
            apiKey = apiKey,
            granja = farmRen,
            onDismiss = { renamingFarm = null },
            onSaved = {
                renamingFarm = null
                onRefresh()
            },
            onUnauthorized = onUnauthorized,
            onShowToast = onShowToast
        )
    }

    gpsFarm?.let { (farmGps, minersGps) ->
        FarmLocationModalDialog(
            initialCity = farmGps.ciudad,
            initialLat = farmGps.lat,
            initialLon = farmGps.lon,
            palette = palette,
            context = ctx,
            apiKey = apiKey,
            minerIp = minersGps.firstOrNull()?.ip.orEmpty(),
            farmId = farmGps.farmId,
            agentId = farmGps.agentId.ifEmpty { farmGps.agentes.firstOrNull()?.agentId ?: minersGps.firstOrNull()?.agentId.orEmpty() },
            onDismiss = { gpsFarm = null },
            onSaved = { _, _, _, msg ->
                gpsFarm = null
                onShowToast(msg)
                onRefresh()
            },
            onError = { msg -> onShowToast(msg) }
        )
    }

    deletingFarm?.let { farmDel ->
        AlertDialog(
            onDismissRequest = { if (!busyAction) deletingFarm = null },
            containerColor = palette.card,
            title = { Text(tr("Eliminar granja"), color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (farmDel.total > 0) {
                        trf("Se eliminará la sede '%1\$s' junto con sus %2\$d mineros registrados.\n¿Deseas continuar?", farmDel.nombre, farmDel.total)
                    } else {
                        trf("Se eliminará la sede '%1\$s'.\n¿Deseas continuar?", farmDel.nombre)
                    },
                    color = palette.textSec,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busyAction,
                    onClick = {
                        scope.launch {
                            busyAction = true
                            val res = AppApiClient.deleteFarm(apiKey, farmDel.farmId, eliminarMineros = true)
                            busyAction = false
                            if (res.unauthorized) {
                                onUnauthorized()
                                return@launch
                            }
                            onShowToast(if (res.ok) mTr(res.data ?: "Granja eliminada") else mTr(res.errorMsg ?: "Error al eliminar"))
                            if (res.ok) {
                                deletingFarm = null
                                onRefresh()
                            }
                        }
                    }
                ) {
                    Text(if (busyAction) tr("Eliminando...") else tr("Eliminar"), color = palette.red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !busyAction, onClick = { deletingFarm = null }) {
                    Text(tr("Cancelar"), color = palette.textMuted)
                }
            }
        )
    }

    poolsFarm?.let { (farmP, minersP) ->
        FarmPoolsWebModal(
            palette = palette,
            apiKey = apiKey,
            farm = farmP,
            farmMiners = minersP,
            onDismiss = { poolsFarm = null },
            onSaved = {
                poolsFarm = null
                onRefresh()
            },
            onUnauthorized = onUnauthorized,
            onRequireAuth = onRequireAuth,
            onShowToast = onShowToast
        )
    }

    confirmFarmCmd?.let { (farmC, cmdC, ipsC) ->
        val totalInFarm = remember(dash.mineros, farmC.farmId, farmC.agentId) {
            dash.mineros.count {
                it.farmId == farmC.farmId || (it.farmId.isEmpty() && farmC.agentId.isNotEmpty() && it.agentId == farmC.agentId)
            }
        }
        val skippedOffline = (totalInFarm - ipsC.size).coerceAtLeast(0)
        val tituloCmd = if (cmdC == "reset") tr("Restablecer de fábrica") else tr("Reiniciar granja")
        val baseDescCmd = if (cmdC == "reset") {
            trf("ATENCIÓN: Se restablecerán de fábrica los %1\$d ASICs en línea de '%2\$s'. Esta acción borra pools y claves locales.", ipsC.size, farmC.nombre)
        } else {
            trf("Se enviará orden de reinicio a los %1\$d ASICs en línea de '%2\$s'.", ipsC.size, farmC.nombre)
        }
        val descCmd = if (skippedOffline > 0) {
            "$baseDescCmd\n\n⚠️ " + trf("%1\$d ASIC(s) sin conexión se omitirán automáticamente.", skippedOffline)
        } else {
            baseDescCmd
        }
        AlertDialog(
            onDismissRequest = { if (!busyAction) confirmFarmCmd = null },
            containerColor = palette.card,
            title = { Text(tituloCmd, color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = { Text(descCmd, color = palette.textSec, fontSize = 13.sp) },
            confirmButton = {
                TextButton(
                    enabled = !busyAction,
                    onClick = {
                        scope.launch {
                            busyAction = true
                            val res = AppApiClient.sendBulkCommand(apiKey, ipsC, cmdC)
                            busyAction = false
                            if (res.unauthorized) {
                                onUnauthorized()
                                return@launch
                            }
                            onShowToast(if (res.ok) mTr(res.data ?: "Orden enviada") else mTr(res.errorMsg ?: "Error"))
                            confirmFarmCmd = null
                            if (res.ok) onRefresh()
                        }
                    }
                ) {
                    Text(
                        text = if (busyAction) tr("Enviando...") else tr("Confirmar"),
                        color = if (cmdC == "reset") palette.red else palette.cyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(enabled = !busyAction, onClick = { confirmFarmCmd = null }) {
                    Text(tr("Cancelar"), color = palette.textMuted)
                }
            }
        )
    }

    val parentAnchor = LocalInfoAnchorState.current
    val localAnchor = remember { InfoAnchorState() }
    val effectiveAnchor = parentAnchor ?: localAnchor
    val granjasListState = rememberLazyListState()

    CompositionLocalProvider(LocalInfoAnchorState provides effectiveAnchor) {
        activeTooltip?.let { tip ->
            SmartInfoTooltipDialog(
                tip = tip,
                palette = palette,
                onDismiss = { activeTooltip = null }
            )
        }

        TrackInfoTapHost(
            anchorState = effectiveAnchor,
            modifier = Modifier.fillMaxSize()
        ) {
            MgPullToRefreshBox(
                refreshing = refreshing,
                onRefresh = onRefresh,
                palette = palette,
                topOffsetDp = topContentPadding,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    state = granjasListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = topContentPadding, bottom = bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
        if (showInlineHeader) {
        // Header idéntico a _header.html ("Mis Granjas" + "Escanear Red")
        item(key = "granjas_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.card)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(palette.blue.copy(alpha = 0.22f), palette.cyan.copy(alpha = 0.14f))
                                )
                            )
                            .border(1.dp, palette.cyan.copy(alpha = 0.42f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        MgVectorIcon(icon = MgIconType.SERVER_RACKS, tint = palette.cyan, size = 18.dp)
                    }
                    AutoSizeSingleLineText(
                        text = tr("Mis Granjas"),
                        color = palette.textMain,
                        maxFontSize = 16.sp,
                        minFontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                }

                GradientActionButton(
                    icon = MgIconType.RADAR,
                    label = tr("Escanear Red"),
                    palette = palette,
                    accent = palette.cyan,
                    onClick = onOpenScanner
                )
            }
        }
        }

        if (dash.granjas.isEmpty()) {
            item(key = "granjas_empty") {
                SectionCard(palette) {
                    Text(
                        text = tr("Aún no hay granjas activas detectadas"),
                        color = palette.textMain,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = tr("En cuanto tu Agente Android o PC transmitan datos, su sede aparecerá aquí con todos sus ASICs."),
                        color = palette.textMuted,
                        fontSize = 12.5.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GradientActionButton(MgIconType.RADAR, tr("Buscar ASICs"), palette, palette.cyan) {
                            onOpenScanner()
                        }
                        OutlinedButton(
                            onClick = onOpenAgenteLocal,
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            Text(tr("Abrir Agente"), color = palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            items(dash.granjas, key = { it.farmId }) { g ->
                val farmMiners = remember(dash.mineros, g.farmId, g.agentId) {
                    dash.mineros.filter {
                        it.farmId == g.farmId || (it.farmId.isEmpty() && g.agentId.isNotEmpty() && it.agentId == g.agentId)
                    }
                }
                val onlineIps = remember(farmMiners) { farmMiners.filter { it.online }.map { it.ip }.distinct() }
                FarmWebCard(
                    palette = palette,
                    g = g,
                    farmMiners = farmMiners,
                    onRenameFarm = {
                        if (isGuest && onRequireAuth != null) onRequireAuth(mTr("Inicia sesión para renombrar o administrar tus granjas."))
                        else renamingFarm = g
                    },
                    onEditGps = {
                        if (isGuest && onRequireAuth != null) onRequireAuth(mTr("Inicia sesión para configurar la ubicación GPS de tu granja."))
                        else gpsFarm = g to farmMiners
                    },
                    onDeleteFarm = {
                        if (isGuest && onRequireAuth != null) onRequireAuth(mTr("Inicia sesión para administrar o eliminar granjas."))
                        else deletingFarm = g
                    },
                    onOpenMiner = onOpenMiner,
                    onOpenAgenteLocal = onOpenAgenteLocal,
                    onOpenRouter = {
                        if (isGuest && onRequireAuth != null) {
                            onRequireAuth(mTr("Inicia sesión y vincula tu Agente Local para abrir el router de tu granja."))
                            return@FarmWebCard
                        }
                        val agTarget = g.agentId.ifEmpty { g.agentes.firstOrNull()?.agentId.orEmpty() }
                        if (g.gateway.isNotEmpty() && agTarget.isNotEmpty()) {
                            onOpenWebPage("/proxy/${g.gateway}/?scheme=http&agent_id=$agTarget&farm_id=${g.farmId}&is_router=1")
                        } else {
                            onShowToast(mTr("Router o agente puente sin conexión"))
                        }
                    },
                    onOpenPools = {
                        if (farmMiners.isEmpty()) onShowToast(mTr("No hay equipos en esta granja"))
                        else poolsFarm = g to farmMiners
                    },
                    onBulkCmd = { cmd ->
                        if (isGuest && onRequireAuth != null) {
                            onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para enviar comandos a los ASICs."))
                            return@FarmWebCard
                        }
                        when {
                            farmMiners.isEmpty() -> onShowToast(mTr("No hay equipos en esta granja"))
                            onlineIps.isEmpty() -> onShowToast(mTr("Todos los ASICs de esta granja están desconectados. Enciéndelos o revisa su red Ethernet."))
                            else -> confirmFarmCmd = Triple(g, cmd, onlineIps)
                        }
                    },
                    onToggleSleep = { activateSleep ->
                        if (isGuest && onRequireAuth != null) {
                            onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para cambiar el modo reposo."))
                            return@FarmWebCard
                        }
                        when {
                            farmMiners.isEmpty() -> onShowToast(mTr("No hay equipos en esta granja"))
                            onlineIps.isEmpty() -> onShowToast(mTr("Todos los ASICs de esta granja están desconectados. No se puede cambiar el modo reposo."))
                            else -> {
                                val cmd = if (activateSleep) "sleep" else "normal"
                                scope.launch {
                                    val res = AppApiClient.sendBulkCommand(apiKey, onlineIps, cmd)
                                    if (res.unauthorized) {
                                        onUnauthorized()
                                        return@launch
                                    }
                                    onShowToast(if (res.ok) mTr(res.data ?: "Modo actualizado") else mTr(res.errorMsg ?: "Error"))
                                    if (res.ok) onRefresh()
                                }
                            }
                        }
                    },
                    onShowTooltip = { activeTooltip = it }
                )
            }
        }
            }
        }
    }
}
}

@Composable
private fun FarmWebCard(
    palette: MgPalette,
    g: GranjaItem,
    farmMiners: List<MineroItem>,
    onRenameFarm: () -> Unit,
    onEditGps: () -> Unit,
    onDeleteFarm: () -> Unit,
    onOpenMiner: (MineroItem) -> Unit,
    onOpenAgenteLocal: () -> Unit,
    onOpenRouter: () -> Unit,
    onOpenPools: () -> Unit,
    onBulkCmd: (String) -> Unit,
    onToggleSleep: (Boolean) -> Unit,
    onShowTooltip: (InfoTipData) -> Unit
) {
    val totalMin = farmMiners.size.coerceAtLeast(g.total)
    val onlineMin = if (farmMiners.isNotEmpty()) farmMiners.count { it.online } else g.online
    val offlineMin = (totalMin - onlineMin).coerceAtLeast(0)
    val maxTemp = if (g.tempMax > 0) g.tempMax else (farmMiners.filter { it.online }.maxOfOrNull { it.tempMax } ?: 0)
    val todosSleep = g.todosSleep || (onlineMin > 0 && farmMiners.isNotEmpty() && farmMiners.filter { it.online }.all { it.esSleep })
    val activosAg = remember(g.agentes) { g.agentes.filter { it.online || it.tunelActivo } }
    val tieneAgente = activosAg.isNotEmpty()
    val ultimoAg = remember(g.agentes) { g.agentes.firstOrNull() }

    val statusText = if (totalMin == 0) tr("SIN EQUIPOS") else "$onlineMin/$totalMin ${tr("EN LÍNEA")}"
    val statusColor = when {
        totalMin == 0 -> palette.textMuted
        onlineMin == 0 -> palette.red
        offlineMin > 0 -> palette.amber
        else -> palette.green
    }
    val hottestOnline = remember(farmMiners) { farmMiners.filter { it.online }.maxByOrNull { it.tempMax } }
    val maxTempIsHydro = hottestOnline?.let { isHydroMinerModel(it.modelo, it.algoritmo) } == true
    val tempColor = thermalTempColor(maxTemp, maxTempIsHydro, palette, online = onlineMin > 0)
    var sleepChecked by remember(g.farmId, todosSleep) { mutableStateOf(todosSleep) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.card)
            .border(1.2.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), RoundedCornerShape(10.dp))
    ) {
        // 1. Cabecera idéntica a _tarjeta_granja.html móvil en 1 fila:
        // [SERVER_RACKS] [Nombre] [✎] [📍 Ciudad]      [0/7 ONLINE | Eliminar]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.well.copy(alpha = 0.7f))
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                MgVectorIcon(icon = MgIconType.SERVER_RACKS, tint = palette.cyan, size = 15.dp)
                AutoSizeSingleLineText(
                    text = g.nombre,
                    color = palette.textMain,
                    maxFontSize = 14.sp,
                    minFontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.widthIn(max = 118.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.well)
                        .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                        .clickable { onRenameFarm() }
                        .padding(4.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.EDIT, tint = palette.textMuted, size = 10.5.dp)
                }
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.well)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(999.dp))
                        .clickable { onEditGps() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.LOCATION, tint = palette.cyan, size = 13.dp)
                    AutoSizeSingleLineText(
                        text = g.ciudad.ifEmpty { tr("Ubicación") },
                        color = palette.textSec,
                        maxFontSize = 12.sp,
                        minFontSize = 7.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }

            if (tieneAgente) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(statusColor.copy(alpha = 0.13f))
                        .border(1.dp, statusColor.copy(alpha = 0.40f), RoundedCornerShape(20.dp))
                        .clickable {
                            onShowTooltip(
                                InfoTipData(
                                    titulo = mTr("Estado de la Granja"),
                                    desc = mTrf("Muestra cuántos ASICs están respondiendo en línea (%1\$d de %2\$d registrados) dentro de esta granja.", onlineMin, totalMin),
                                    rango = mTr("Verde: todos activos · Ámbar: parcial · Rojo: sin red")
                                )
                            )
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(palette.red.copy(alpha = 0.14f))
                        .border(1.dp, palette.red.copy(alpha = 0.48f), RoundedCornerShape(20.dp))
                        .clickable { onDeleteFarm() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.TRASH, tint = palette.red, size = 11.dp)
                    Text(tr("Eliminar"), color = palette.red, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

        // 2. KPIs Principales en 1 fila de 4 columnas (.farm-kpis)
        val granjaGanDia = if (g.gananciaDiaUsd != 0.0 || farmMiners.isEmpty()) {
            g.gananciaDiaUsd
        } else {
            farmMiners.sumOf { it.gananciaDiaUsd }
        }
        val granjaIngDia = if (g.ingresoDiaUsd > 0.0) {
            g.ingresoDiaUsd
        } else {
            farmMiners.sumOf { if (it.ingresoDiaUsd > 0.0) it.ingresoDiaUsd else it.gananciaDiaUsd }
        }
        val useGrossFarm = g.tarifaKwh <= 0.0 || (granjaGanDia < 0.0 && granjaIngDia > 0.0)
        val shownFarmUsd = if (useGrossFarm && granjaIngDia > 0.0) granjaIngDia else granjaGanDia
        val ganStr = if (shownFarmUsd < 0.0) {
            "-$${String.format(Locale.US, "%.2f", kotlin.math.abs(shownFarmUsd))}"
        } else {
            "$${String.format(Locale.US, "%.2f", shownFarmUsd)}"
        }
        val ganCol = when {
            shownFarmUsd > 0.0 -> palette.green
            shownFarmUsd < 0.0 -> palette.red
            else -> palette.textMuted
        }
        val screenWidthDp = LocalConfiguration.current.screenWidthDp
        val ganLbl = when {
            useGrossFarm -> if (screenWidthDp < 355) tr("PROD./DÍA") else tr("PRODUCCIÓN/DÍA")
            screenWidthDp < 355 -> tr("GANAN./DÍA")
            else -> tr("GANANCIA/DÍA")
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FarmKpiCell(
                label = tr("HASHRATE"),
                value = "${String.format(Locale.US, "%.1f", g.hashrateTh)} TH",
                color = Color(0xFF3B82F6),
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = {
                    onShowTooltip(
                        InfoTipData(
                            titulo = mTr("Hashrate de Granja"),
                            desc = mTr("Poder de cómputo total sumado de todos los ASICs activos en esta granja."),
                            rango = "${String.format(Locale.US, "%.1f", g.hashrateTh)} TH/s"
                        )
                    )
                }
            )
            FarmKpiCell(
                label = tr("CONSUMO"),
                value = "${String.format(Locale.US, "%.2f", g.consumoKw)} kW",
                color = palette.purple,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = {
                    onShowTooltip(
                        InfoTipData(
                            titulo = mTr("Consumo de Granja"),
                            desc = mTr("Potencia eléctrica total estimada consumida por los ASICs activos de esta sede."),
                            rango = "${String.format(Locale.US, "%.2f", g.consumoKw)} kW"
                        )
                    )
                }
            )
            FarmKpiCell(
                label = tr("TEMP MÁX"),
                value = "${maxTemp}°C",
                color = tempColor,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = {
                    onShowTooltip(
                        InfoTipData(
                            titulo = mTr("Temperatura Máxima de Granja"),
                            desc = mTr("Temperatura de chip más alta detectada entre todos los equipos en línea de esta granja."),
                            rango = mTr("Óptimo < 75°C (Aire) · < 70°C (Hydro)")
                        )
                    )
                }
            )
            FarmKpiCell(
                label = ganLbl,
                value = ganStr,
                color = ganCol,
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = {
                    val tipRange = if (granjaGanDia < 0.0 && g.tarifaKwh > 0.0 && granjaIngDia > 0.0) {
                        "${ganStr} · " + mTrf("Neto: -\$%1\$s/d", String.format(Locale.US, "%.2f", kotlin.math.abs(granjaGanDia)))
                    } else ganStr
                    onShowTooltip(
                        InfoTipData(
                            titulo = mTr("Ganancia Diaria Estimada"),
                            desc = mTr("Rentabilidad neta estimada por día para esta sede según el hashrate activo, consumo y tarifa eléctrica configurada."),
                            rango = tipRange
                        )
                    )
                }
            )
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

        // 3. Bloque Agentes Conectados (_agente_info.html)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.well)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (activosAg.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        MgVectorIcon(icon = MgIconType.AGENT_NODES, tint = palette.cyan, size = 13.dp)
                        Text(
                            text = trf("%1\$d AGENTES CONECTADOS", activosAg.size),
                            color = palette.cyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.green.copy(alpha = 0.11f))
                            .border(1.dp, palette.green.copy(alpha = 0.32f), RoundedCornerShape(999.dp))
                            .clickable {
                                onShowTooltip(
                                    InfoTipData(
                                        titulo = mTr("Respaldo Multi-Agente"),
                                        desc = mTrf("Tienes %1\$d agentes puente activos en esta granja. Si uno se apaga o pierde internet, otro mantiene la comunicación y el túnel sin interrupciones.", activosAg.size),
                                        rango = mTr("Alta disponibilidad activa")
                                    )
                                )
                            }
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = palette.green, size = 11.dp)
                        Text(tr("Respaldo activo"), color = palette.green, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (activosAg.isNotEmpty()) {
                activosAg.forEach { ag ->
                    AgentWebItemCard(palette = palette, ag = ag, isOnline = true, onShowTooltip = onShowTooltip)
                }
            } else if (ultimoAg != null) {
                AgentWebItemCard(palette = palette, ag = ultimoAg, isOnline = false, onShowTooltip = onShowTooltip)
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.card)
                        .border(1.dp, palette.red.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(palette.red))
                            Text(tr("Agente desconectado"), color = palette.red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        StatusPillBadge(tr("Sin conexión"), palette.red, showDot = false)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = tr("Sin puente activo en esta granja."),
                            color = palette.textMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = tr("Vincular"),
                            color = palette.cyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                                .clickable { onOpenAgenteLocal() }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

        // 4. Bloque Router (.router-card-box)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.well)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        onShowTooltip(
                            InfoTipData(
                                titulo = mTr("Router de la Granja"),
                                desc = if (g.gateway.isNotEmpty()) {
                                    mTrf("Puerta de enlace LAN %1\$s. Sirve para administrar la red local de los ASICs de esta sede de forma remota con 'Entrar al Router'.", g.gateway)
                                } else {
                                    mTr("Puerta de enlace de la red local. Se detectará automáticamente en cuanto el agente reporte un escaneo de red.")
                                },
                                rango = if (g.routerMac.isNotEmpty()) "MAC: ${g.routerMac}" else mTr("Red LAN local")
                            )
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 34.dp, height = 28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(palette.blue.copy(alpha = 0.13f))
                        .border(1.dp, palette.cyan.copy(alpha = 0.35f), RoundedCornerShape(7.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    MgVectorIcon(icon = MgIconType.ROUTER, tint = palette.cyan, size = 18.dp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(tr("Router"), color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = g.gateway.ifEmpty { tr("Sin configurar") },
                            color = palette.blue,
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (g.routerMac.isNotEmpty()) {
                        Text(
                            text = "MAC: ${g.routerMac}",
                            color = palette.cyan,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (g.gateway.isNotEmpty() && (g.agentId.isNotEmpty() || g.agentes.isNotEmpty())) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF2563EB).copy(alpha = 0.28f), Color(0xFF0EA5E9).copy(alpha = 0.32f))
                            )
                        )
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .clickable { onOpenRouter() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.EXTERNAL, tint = Color(0xFFF8FAFC), size = 12.dp)
                    AutoSizeSingleLineText(tr("Entrar al Router"), color = Color(0xFFF8FAFC), maxFontSize = 11.sp, minFontSize = 8.2.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Text(tr("Sin acceso remoto"), color = palette.textMuted, fontSize = 10.5.sp)
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

        // 5. Mapa Térmico de Equipos ASIC (.rack-map-box)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    MgVectorIcon(icon = MgIconType.CHIP_SPEC, tint = palette.cyan, size = 14.dp)
                    AutoSizeSingleLineText(
                        text = trf("EQUIPOS ASIC (%1\$d)", totalMin),
                        color = palette.textMuted,
                        maxFontSize = 11.sp,
                        minFontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                AutoSizeSingleLineText(tr("Toca para ver detalle"), color = palette.textMuted, maxFontSize = 10.sp, minFontSize = 8.sp)
            }

            if (farmMiners.isEmpty()) {
                Text(
                    text = tr("Sin ASICs asignados todavía. Usa Escanear Red arriba."),
                    color = palette.textMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                var showAllTilesInFarm by remember(g.farmId) { mutableStateOf(false) }
                val tileLimit = if (farmMiners.size > 24 && !showAllTilesInFarm) 24 else farmMiners.size
                val visibleTiles = remember(farmMiners, tileLimit) { farmMiners.take(tileLimit) }
                visibleTiles.chunked(4).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        rowItems.forEach { m ->
                            RackMinerTile(
                                palette = palette,
                                miner = m,
                                onClick = { onOpenMiner(m) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(4 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (farmMiners.size > 24) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.well)
                            .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                            .clickable { showAllTilesInFarm = !showAllTilesInFarm }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showAllTilesInFarm) trf("Mostrar resumen (24 de %1\$d) ▴", farmMiners.size) else trf("Ver todos los %1\$d ASICs de esta granja ▾", farmMiners.size),
                            color = palette.cyan,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

        // 6. Botonera de Acciones Masivas (.farm-actions-bar - siempre 1 fila)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.well)
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FarmBarBtn(
                label = tr("Pools"),
                icon = MgIconType.POOLS_DB,
                color = palette.green,
                modifier = Modifier.weight(1f),
                onClick = onOpenPools
            )
            FarmBarBtn(
                label = tr("Reiniciar"),
                icon = MgIconType.RESTART,
                color = Color(0xFF38BDF8),
                modifier = Modifier.weight(1.1f),
                onClick = { onBulkCmd("restart") }
            )
            FarmBarBtn(
                label = tr("Restablecer"),
                icon = MgIconType.SHIELD,
                color = Color(0xFFFB923C),
                modifier = Modifier.weight(1.25f),
                onClick = { onBulkCmd("reset") }
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.wellDeep)
                    .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                    .clickable {
                        if (onlineMin <= 0) {
                            onToggleSleep(sleepChecked)
                        } else {
                            val next = !sleepChecked
                            sleepChecked = next
                            onToggleSleep(next)
                        }
                    }
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MgVectorIcon(icon = MgIconType.MOON, tint = if (sleepChecked) palette.amber else palette.textMuted, size = 12.dp)
                Text(tr("Reposo"), color = palette.textMain, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 14.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (sleepChecked) palette.amber else palette.border),
                    contentAlignment = if (sleepChecked) Alignment.CenterEnd else Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .padding(2.dp)
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }
        }
    }
}

@Composable
private fun FarmKpiCell(
    label: String,
    value: String,
    color: Color,
    palette: MgPalette,
    modifier: Modifier,
    onClick: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.well)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(6.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 3.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AutoSizeSingleLineText(
            text = label,
            color = palette.textMuted,
            maxFontSize = 8.sp,
            minFontSize = 6.2.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            letterSpacing = (-0.2).sp,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(2.dp))
        AutoSizeSingleLineText(
            text = value,
            color = color,
            maxFontSize = 12.sp,
            minFontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AgentWebItemCard(
    palette: MgPalette,
    ag: AgenteItem,
    isOnline: Boolean,
    onShowTooltip: (InfoTipData) -> Unit
) {
    // Paridad 100% con _agente_info.html (@media <= 640px):
    // Borde degradado sutil, pulso en vivo en "En línea", batería gráfica + animación de carga (1.8s),
    // icono cubo 3D en versión, e icono escudo en "Túnel Activo".
    val cardBorderBrush = if (isOnline) {
        Brush.linearGradient(
            listOf(Color(0xFF38BDF8).copy(alpha = 0.45f), Color(0xFF10B981).copy(alpha = 0.22f), Color(0xFF38BDF8).copy(alpha = 0.08f))
        )
    } else {
        Brush.linearGradient(
            listOf(Color(0xFFEF4444).copy(alpha = 0.45f), Color(0xFFF87171).copy(alpha = 0.16f), Color(0xFFEF4444).copy(alpha = 0.08f))
        )
    }
    val inf = rememberInfiniteTransition(label = "agent_live")
    val pulseFrac by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing), RepeatMode.Restart),
        label = "pulse"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(palette.card)
            .border(1.dp, cardBorderBrush, RoundedCornerShape(11.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = ag.device,
                    color = palette.textMain,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                // Pill En línea con punto verde pulsante (.ag-live-pill / .ag-live-dot)
                val dotCol = if (isOnline) Color(0xFF10B981) else palette.red
                val txtCol = if (isOnline) Color(0xFF34D399) else palette.red
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(dotCol.copy(alpha = 0.12f))
                        .border(1.dp, dotCol.copy(alpha = 0.34f), RoundedCornerShape(999.dp))
                        .clickable {
                            onShowTooltip(
                                InfoTipData(
                                    titulo = if (isOnline) mTr("Agente Puente en Línea") else mTr("Agente Puente Desconectado"),
                                    desc = if (isOnline) {
                                        mTrf("El dispositivo '%1\$s' está conectado al servidor, leyendo temperaturas de los ASICs y listo para enviar comandos.", ag.device)
                                    } else {
                                        mTrf("El dispositivo '%1\$s' dejó de reportar. Sin un agente activo en la granja no llegan datos ni órdenes nuevas.", ag.device)
                                    },
                                    rango = if (isOnline) mTr("Comunicación en tiempo real") else mTr("Verifica app e internet en la granja")
                                )
                            )
                        }
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(modifier = Modifier.size(11.dp), contentAlignment = Alignment.Center) {
                        if (isOnline) {
                            Box(
                                modifier = Modifier
                                    .size((7f + (pulseFrac * 5f)).dp)
                                    .alpha((1f - pulseFrac) * 0.6f)
                                    .clip(CircleShape)
                                    .background(dotCol)
                            )
                        }
                        Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(dotCol))
                    }
                    Text(
                        text = if (isOnline) tr("En línea") else tr("Desconectado"),
                        color = txtCol,
                        fontSize = 9.8.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            if (isOnline) {
                if (ag.tunelActivo) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.green.copy(alpha = 0.12f))
                            .border(1.dp, palette.green.copy(alpha = 0.40f), RoundedCornerShape(12.dp))
                            .clickable {
                                onShowTooltip(
                                    InfoTipData(
                                        titulo = mTr("Túnel Remoto Activo"),
                                        desc = mTr("Enlace cifrado abierto entre este agente y tu cuenta. Permite usar 'Abrir Web Local' en los ASICs y 'Entrar al Router' a distancia."),
                                        rango = mTr("Acceso Web Local habilitado")
                                    )
                                )
                            }
                            .padding(horizontal = 7.dp, vertical = 2.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MgVectorIcon(icon = MgIconType.SHIELD_CHECK, tint = palette.green, size = 11.dp)
                        Text(tr("Túnel Activo"), color = palette.green, fontSize = 9.8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onShowTooltip(
                                    InfoTipData(
                                        titulo = mTr("Túnel en Preparación"),
                                        desc = mTr("El agente está conectado, pero aún termina de negociar el puente inverso para abrir interfaces web locales. Suele activarse en pocos segundos."),
                                        rango = mTr("Sincronizando enlace seguro")
                                    )
                                )
                            }
                    ) {
                        StatusPillBadge(
                            text = tr("⏳ túnel"),
                            color = palette.amber,
                            showDot = false
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onShowTooltip(
                                InfoTipData(
                                    titulo = mTr("Túnel Sin Conexión"),
                                    desc = mTr("El enlace remoto está caído porque el dispositivo agente está desconectado o sin acceso a internet en la granja."),
                                    rango = mTr("Web Local y Router no disponibles")
                                )
                            )
                        }
                ) {
                    StatusPillBadge(
                        text = tr("Sin conexión"),
                        color = palette.red,
                        showDot = false
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isOnline && ag.localIp.isNotEmpty()) {
                AgentSpecChip(
                    text = "IP: ${ag.localIp}",
                    tint = palette.cyan,
                    palette = palette,
                    icon = MgIconType.GLOBE,
                    iconTint = Color(0xFF38BDF8),
                    onClick = {
                        onShowTooltip(
                            InfoTipData(
                                titulo = mTr("IP Local del Agente"),
                                desc = mTrf("Dirección privada (%1\$s) del celular o PC puente dentro del Wi-Fi/LAN de tu granja para hablar directamente con tus ASICs y Router.", ag.localIp),
                                rango = mTr("Red interna LAN")
                            )
                        )
                    }
                )
            } else if (!isOnline && ag.ultimaAct.isNotEmpty()) {
                AgentSpecChip(
                    text = trf("Últ: %1\$s", ag.ultimaAct.take(16)),
                    tint = palette.textSec,
                    palette = palette,
                    icon = MgIconType.CLOCK,
                    iconTint = palette.red,
                    onClick = {
                        onShowTooltip(
                            InfoTipData(
                                titulo = mTr("Último Reporte"),
                                desc = mTrf("Fecha y hora en que este agente puente se comunicó por última vez (%1\$s).", ag.ultimaAct.take(16)),
                                rango = mTr("Agente desconectado")
                            )
                        )
                    }
                )
            }
            if (ag.batteryPct >= 0) {
                AnimatedBatteryChip(
                    pct = ag.batteryPct,
                    charging = ag.charging,
                    tempC = ag.batteryTempC,
                    isOnline = isOnline,
                    palette = palette,
                    onClick = {
                        val estadoCarga = if (isOnline && ag.charging) mTr("Conectado al cargador") else mTr("Usando batería interna")
                        val extraTemp = if (ag.batteryTempC > 0.0) " · ${ag.batteryTempC.roundToInt()}°C" else ""
                        onShowTooltip(
                            InfoTipData(
                                titulo = mTr("Batería y Temperatura del Celular"),
                                desc = mTrf("Nivel actual: %1\$d%%%2\$s (%3\$s). Mantén el teléfono agente conectado a la corriente y bien ventilado para no interrumpir la granja.", ag.batteryPct, extraTemp, estadoCarga),
                                rango = mTr("Ideal: 80–100% cargando · Temp < 42°C")
                            )
                        )
                    }
                )
            }
            if (ag.appVersion.isNotEmpty()) {
                val cleanVer = ag.appVersion.trim().removePrefix("v").removePrefix("V")
                AgentSpecChip(
                    text = "v$cleanVer",
                    tint = Color(0xFFA78BFA),
                    palette = palette,
                    icon = MgIconType.BOX_CUBE,
                    iconTint = Color(0xFFA78BFA),
                    onClick = {
                        onShowTooltip(
                            InfoTipData(
                                titulo = mTr("Versión Android del Agente"),
                                desc = mTrf("Este puente ejecuta la app versión v%1\$s. Mantenerla al día asegura compatibilidad con escaneo, túnel estable y soporte técnico.", cleanVer),
                                rango = mTrf("Versión instalada: v%1\$s", cleanVer)
                            )
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun AnimatedBatteryChip(
    pct: Int,
    charging: Boolean,
    tempC: Double,
    isOnline: Boolean,
    palette: MgPalette,
    onClick: (() -> Unit)? = null
) {
    val isChargingLive = isOnline && charging
    val battCol = when {
        pct < 20 && !isChargingLive -> palette.red
        pct < 40 && !isChargingLive -> palette.amber
        else -> palette.green
    }
    val inf = rememberInfiniteTransition(label = "batt_anim")
    val animPhase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (isChargingLive) 1800 else 1300, easing = LinearEasing), RepeatMode.Restart),
        label = "batt_phase"
    )
    val lowAlpha = if (!isChargingLive && pct < 20 && isOnline) {
        0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(animPhase * kotlin.math.PI)).toFloat()
    } else 1f

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(palette.wellDeep)
            .border(1.dp, battCol.copy(alpha = 0.42f), RoundedCornerShape(5.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Silueta exacta de batería horizontal (_agente_info.html viewBox 0 0 26 16) con 3 barras animadas al cargar
        Canvas(
            modifier = Modifier
                .size(width = 18.dp, height = 11.dp)
                .alpha(lowAlpha)
        ) {
            val sx = size.width / 26f
            val sy = size.height / 16f
            val strokePx = 1.7f * sx
            // Cuerpo batería
            drawRoundRect(
                color = battCol,
                topLeft = Offset(1.5f * sx, 2.5f * sy),
                size = Size(20f * sx, 11f * sy),
                cornerRadius = CornerRadius(2.5f * sx, 2.5f * sy),
                style = Stroke(width = strokePx)
            )
            // Borne derecho
            drawLine(
                color = battCol,
                start = Offset(23.6f * sx, 5.8f * sy),
                end = Offset(23.6f * sx, 10.2f * sy),
                strokeWidth = 2.0f * sx,
                cap = StrokeCap.Round
            )

            // Opacidad por cada barra interna según carga o porcentaje real
            val (b1Alpha, b2Alpha, b3Alpha, w2Scale, w3Scale) = when {
                isChargingLive -> {
                    val a1 = if (animPhase >= 0.16f) 1f else 0.18f
                    val a2 = if (animPhase >= 0.44f) 1f else 0.18f
                    val a3 = if (animPhase >= 0.70f) 1f else 0.18f
                    listOf(a1, a2, a3, 1f, 1f)
                }
                pct < 20 -> listOf(1f, 0f, 0f, 1f, 1f)
                pct < 50 -> listOf(1f, 0.85f, 0f, 0.55f, 1f)
                pct < 67 -> listOf(1f, 1f, 0f, 1f, 1f)
                pct < 85 -> listOf(1f, 1f, 0.85f, 1f, 0.55f)
                else -> listOf(1f, 1f, 1f, 1f, 1f)
            }

            if (b1Alpha > 0f) {
                drawRoundRect(
                    color = battCol.copy(alpha = b1Alpha),
                    topLeft = Offset(4.5f * sx, 5f * sy),
                    size = Size(3.5f * sx, 6f * sy),
                    cornerRadius = CornerRadius(0.8f * sx, 0.8f * sy)
                )
            }
            if (b2Alpha > 0f) {
                drawRoundRect(
                    color = battCol.copy(alpha = b2Alpha),
                    topLeft = Offset(9.7f * sx, 5f * sy),
                    size = Size(3.5f * sx * w2Scale, 6f * sy),
                    cornerRadius = CornerRadius(0.8f * sx, 0.8f * sy)
                )
            }
            if (b3Alpha > 0f) {
                drawRoundRect(
                    color = battCol.copy(alpha = b3Alpha),
                    topLeft = Offset(14.9f * sx, 5f * sy),
                    size = Size(3.5f * sx * w3Scale, 6f * sy),
                    cornerRadius = CornerRadius(0.8f * sx, 0.8f * sy)
                )
            }
        }

        val battTxt = if (tempC > 0.0) "${pct}% · ${tempC.roundToInt()}°C" else "${pct}%"
        Text(
            text = battTxt,
            color = battCol,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun AgentSpecChip(
    text: String,
    tint: Color,
    palette: MgPalette,
    icon: MgIconType? = null,
    iconTint: Color = tint,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(palette.wellDeep)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(5.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (icon != null) {
            MgVectorIcon(icon = icon, tint = iconTint, size = 10.5.dp)
        }
        Text(
            text = text,
            color = tint,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun RackMinerTile(
    palette: MgPalette,
    miner: MineroItem,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val tileCol = thermalTempColor(
        miner.tempMax,
        isHydroMinerModel(miner.modelo, miner.algoritmo),
        palette,
        online = miner.online
    )
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(palette.well)
            .border(
                1.dp,
                if (miner.online) tileCol.copy(alpha = 0.42f) else palette.border,
                RoundedCornerShape(7.dp)
            )
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(tileCol)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically)
        ) {
            AutoSizeSingleLineText(
                text = miner.nombre.ifEmpty { miner.ip },
                color = if (miner.online) palette.textMain else palette.textMuted,
                maxFontSize = 10.5.sp,
                minFontSize = 7.2.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            if (miner.online) {
                AutoSizeSingleLineText(
                    text = "${miner.tempMax}°C",
                    color = tileCol,
                    maxFontSize = 9.8.sp,
                    minFontSize = 7.2.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            } else {
                val appLang = LocalAppLang.current
                AdaptiveCandidateText(
                    candidates = listOf(tr("Apagado"), MgI18n.trShortOff(appLang)),
                    color = tileCol,
                    maxFontSize = 9.8.sp,
                    minFontSize = 6.8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    safetyPaddingDp = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun FarmBarBtn(
    label: String,
    icon: MgIconType,
    color: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.34f), RoundedCornerShape(7.dp))
            .clickable { onClick() }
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
            minFontSize = 7.8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun RenombrarGranjaModal(
    palette: MgPalette,
    apiKey: String,
    granja: GranjaItem,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onUnauthorized: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var nombre by remember(granja.farmId) { mutableStateOf(granja.nombre) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text(tr("Cambiar Nombre de Granja"), color = palette.textMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProInputField(nombre, { if (it.length <= 20) nombre = it }, tr("Granja Principal"), palette, tr("Nombre de la granja"))
            }
        },
        confirmButton = {
            val renameDirty = nombre.trim().isNotEmpty() && nombre.trim() != granja.nombre.trim()
            TextButton(
                enabled = !saving && renameDirty,
                onClick = {
                    val nomClean = nombre.trim()
                    if (nomClean.isEmpty()) {
                        onShowToast(mTr("Ingresa un nombre"))
                        return@TextButton
                    }
                    scope.launch {
                        saving = true
                        val res = AppApiClient.saveFarm(
                            apiKey = apiKey,
                            farmId = granja.farmId,
                            nombre = nomClean,
                            ciudad = granja.ciudad,
                            capKw = granja.capKw,
                            tarifaKwh = granja.tarifaKwh,
                            gateway = granja.gateway,
                            notas = granja.notas
                        )
                        saving = false
                        if (res.unauthorized) {
                            onUnauthorized()
                            return@launch
                        }
                        onShowToast(if (res.ok) mTr("Nombre actualizado") else mTr(res.errorMsg ?: "Error"))
                        if (res.ok) onSaved()
                    }
                }
            ) {
                Text(
                    text = if (saving) tr("Guardando...") else tr("Guardar"),
                    color = if (nombre.trim().isNotEmpty() && nombre.trim() != granja.nombre.trim()) palette.green else palette.textMuted,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) {
                Text(tr("Cancelar"), color = palette.textMuted)
            }
        }
    )
}
