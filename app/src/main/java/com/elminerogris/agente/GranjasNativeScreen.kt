package com.elminerogris.agente

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun GranjasNativeScreen(
    palette: MgPalette,
    apiKey: String,
    dash: AppDashboardData,
    onOpenScanner: () -> Unit,
    onOpenMiner: (MineroItem) -> Unit,
    onOpenAgenteLocal: () -> Unit,
    onOpenWebPage: (String) -> Unit,
    onRefresh: () -> Unit,
    onUnauthorized: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var editingFarm by remember { mutableStateOf<GranjaItem?>(null) }
    var deletingFarm by remember { mutableStateOf<GranjaItem?>(null) }
    var poolsFarm by remember { mutableStateOf<Pair<GranjaItem, List<String>>?>(null) }
    var confirmFarmCmd by remember { mutableStateOf<Triple<GranjaItem, String, List<String>>?>(null) }
    var busyAction by remember { mutableStateOf(false) }

    editingFarm?.let { farmEd ->
        EditarGranjaModal(
            palette = palette,
            apiKey = apiKey,
            granja = farmEd,
            onDismiss = { editingFarm = null },
            onSaved = {
                editingFarm = null
                onRefresh()
            },
            onUnauthorized = onUnauthorized,
            onShowToast = onShowToast
        )
    }

    deletingFarm?.let { farmDel ->
        AlertDialog(
            onDismissRequest = { if (!busyAction) deletingFarm = null },
            containerColor = palette.card,
            title = { Text("Eliminar granja", color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Se eliminará la sede '${farmDel.nombre}'" +
                        (if (farmDel.total > 0) " junto con sus ${farmDel.total} mineros registrados." else ".") +
                        "\n¿Deseas continuar?",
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
                            onShowToast(if (res.ok) (res.data ?: "Granja eliminada") else (res.errorMsg ?: "Error al eliminar"))
                            if (res.ok) {
                                deletingFarm = null
                                onRefresh()
                            }
                        }
                    }
                ) {
                    Text(if (busyAction) "Eliminando..." else "Eliminar", color = palette.red, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(enabled = !busyAction, onClick = { deletingFarm = null }) {
                    Text("Cancelar", color = palette.textMuted)
                }
            }
        )
    }

    poolsFarm?.let { (farmP, ipsP) ->
        val sampleMiner = dash.mineros.firstOrNull { it.ip in ipsP }
        val initPools = listOf(
            PoolInfo(1, sampleMiner?.pool1 ?: "", sampleMiner?.worker1 ?: "", "Alive", 0, 0),
            PoolInfo(2, sampleMiner?.pool2 ?: "", sampleMiner?.worker1 ?: "", "Alive", 0, 0),
            PoolInfo(3, sampleMiner?.pool3 ?: "", sampleMiner?.worker1 ?: "", "Alive", 0, 0)
        )
        PoolsEditorModal(
            palette = palette,
            title = "Pools de ${farmP.nombre} (${ipsP.size} ASICs)",
            initialPools = initPools,
            onDismiss = { poolsFarm = null },
            onSave = { extra ->
                scope.launch {
                    val res = AppApiClient.sendBulkCommand(apiKey, ipsP, "guardar_pools", extra)
                    if (res.unauthorized) {
                        onUnauthorized()
                        return@launch
                    }
                    onShowToast(if (res.ok) (res.data ?: "Pools aplicados") else (res.errorMsg ?: "Error aplicando pools"))
                    if (res.ok) {
                        poolsFarm = null
                        onRefresh()
                    }
                }
            }
        )
    }

    confirmFarmCmd?.let { (farmC, cmdC, ipsC) ->
        val tituloCmd = if (cmdC == "reset") "Restablecer de fábrica" else "Reiniciar granja"
        val descCmd = if (cmdC == "reset") {
            "ATENCIÓN: Se restablecerán de fábrica los ${ipsC.size} ASICs de '${farmC.nombre}'. Esta acción borra pools y claves locales."
        } else {
            "Se enviará orden de reinicio a los ${ipsC.size} ASICs de '${farmC.nombre}'."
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
                            onShowToast(if (res.ok) (res.data ?: "Orden enviada") else (res.errorMsg ?: "Error"))
                            confirmFarmCmd = null
                            if (res.ok) onRefresh()
                        }
                    }
                ) {
                    Text(
                        text = if (busyAction) "Enviando..." else "Confirmar",
                        color = if (cmdC == "reset") palette.red else palette.cyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(enabled = !busyAction, onClick = { confirmFarmCmd = null }) {
                    Text("Cancelar", color = palette.textMuted)
                }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header idéntico a _header.html ("Mis Granjas" + "Escanear Red")
        item {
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
                        MgVectorIcon(icon = MgIconType.FARMS, tint = palette.cyan, size = 17.dp)
                    }
                    Text(
                        text = "Mis Granjas",
                        color = palette.textMain,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                GradientActionButton(
                    icon = MgIconType.RADAR,
                    label = "Escanear Red",
                    palette = palette,
                    accent = palette.cyan,
                    onClick = onOpenScanner
                )
            }
        }

        if (dash.granjas.isEmpty()) {
            item {
                SectionCard(palette) {
                    Text(
                        text = "Aún no hay granjas activas detectadas",
                        color = palette.textMain,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "En cuanto tu Agente Android o PC transmitan datos, su sede aparecerá aquí con todos sus ASICs.",
                        color = palette.textMuted,
                        fontSize = 12.5.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GradientActionButton(MgIconType.RADAR, "Buscar ASICs", palette, palette.cyan) {
                            onOpenScanner()
                        }
                        OutlinedButton(
                            onClick = onOpenAgenteLocal,
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            Text("Abrir Agente", color = palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                val farmIps = remember(farmMiners) { farmMiners.map { it.ip }.distinct() }
                FarmWebCard(
                    palette = palette,
                    g = g,
                    farmMiners = farmMiners,
                    onEditFarm = { editingFarm = g },
                    onDeleteFarm = { deletingFarm = g },
                    onOpenMiner = onOpenMiner,
                    onOpenAgenteLocal = onOpenAgenteLocal,
                    onOpenRouter = {
                        val agTarget = g.agentId.ifEmpty { g.agentes.firstOrNull()?.agentId.orEmpty() }
                        if (g.gateway.isNotEmpty() && agTarget.isNotEmpty()) {
                            onOpenWebPage("/proxy/${g.gateway}/?scheme=http&agent_id=$agTarget&farm_id=${g.farmId}&is_router=1")
                        } else {
                            onShowToast("Router o agente puente sin conexión")
                        }
                    },
                    onOpenPools = {
                        if (farmIps.isEmpty()) onShowToast("No hay equipos en esta granja")
                        else poolsFarm = g to farmIps
                    },
                    onBulkCmd = { cmd ->
                        if (farmIps.isEmpty()) onShowToast("No hay equipos en esta granja")
                        else confirmFarmCmd = Triple(g, cmd, farmIps)
                    },
                    onToggleSleep = { activateSleep ->
                        if (farmIps.isEmpty()) {
                            onShowToast("No hay equipos en esta granja")
                        } else {
                            val cmd = if (activateSleep) "sleep" else "normal"
                            scope.launch {
                                val res = AppApiClient.sendBulkCommand(apiKey, farmIps, cmd)
                                if (res.unauthorized) {
                                    onUnauthorized()
                                    return@launch
                                }
                                onShowToast(if (res.ok) (res.data ?: "Modo actualizado") else (res.errorMsg ?: "Error"))
                                if (res.ok) onRefresh()
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun FarmWebCard(
    palette: MgPalette,
    g: GranjaItem,
    farmMiners: List<MineroItem>,
    onEditFarm: () -> Unit,
    onDeleteFarm: () -> Unit,
    onOpenMiner: (MineroItem) -> Unit,
    onOpenAgenteLocal: () -> Unit,
    onOpenRouter: () -> Unit,
    onOpenPools: () -> Unit,
    onBulkCmd: (String) -> Unit,
    onToggleSleep: (Boolean) -> Unit
) {
    val totalMin = farmMiners.size.coerceAtLeast(g.total)
    val onlineMin = if (farmMiners.isNotEmpty()) farmMiners.count { it.online } else g.online
    val offlineMin = (totalMin - onlineMin).coerceAtLeast(0)
    val maxTemp = if (g.tempMax > 0) g.tempMax else (farmMiners.filter { it.online }.maxOfOrNull { it.tempMax } ?: 0)
    val todosSleep = g.todosSleep || (onlineMin > 0 && farmMiners.isNotEmpty() && farmMiners.filter { it.online }.all { it.esSleep })
    val activosAg = remember(g.agentes) { g.agentes.filter { it.online || it.tunelActivo } }
    val tieneAgente = activosAg.isNotEmpty()
    val ultimoAg = remember(g.agentes) { g.agentes.firstOrNull() }

    val statusText = if (totalMin == 0) "SIN EQUIPOS" else "$onlineMin/$totalMin ONLINE"
    val statusColor = when {
        totalMin == 0 -> palette.textMuted
        onlineMin == 0 -> palette.red
        offlineMin > 0 -> palette.amber
        else -> palette.green
    }
    val tempColor = when {
        maxTemp >= 85 -> palette.red
        maxTemp >= 75 -> palette.amber
        else -> palette.green
    }
    var sleepChecked by remember(g.farmId, todosSleep) { mutableStateOf(todosSleep) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
    ) {
        // 1. Cabecera idéntica a .farm-card-top
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.well.copy(alpha = 0.7f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MgVectorIcon(icon = MgIconType.FARMS, tint = palette.cyan, size = 15.dp)
                Text(
                    text = g.nombre,
                    color = palette.textMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.well)
                        .border(1.dp, palette.border, RoundedCornerShape(5.dp))
                        .clickable { onEditFarm() }
                        .padding(4.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.EDIT, tint = palette.textMuted, size = 11.dp)
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.well)
                        .border(1.dp, palette.border, RoundedCornerShape(999.dp))
                        .clickable { onEditFarm() }
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.GLOBE, tint = palette.textSec, size = 11.dp)
                    Text(
                        text = g.ciudad.ifEmpty { "Ubicación" },
                        color = palette.textSec,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 86.dp)
                    )
                }
            }

            if (tieneAgente) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(statusColor.copy(alpha = 0.13f))
                        .border(1.dp, statusColor.copy(alpha = 0.40f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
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
                    Text("Eliminar", color = palette.red, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

        // 2. KPIs Principales en 1 fila de 4 columnas (.farm-kpis)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FarmKpiCell("HASHRATE", "${String.format(Locale.US, "%.1f", g.hashrateTh)} TH", Color(0xFF3B82F6), palette, Modifier.weight(1f))
            FarmKpiCell("CONSUMO", "${String.format(Locale.US, "%.2f", g.consumoKw)} kW", palette.purple, palette, Modifier.weight(1f))
            FarmKpiCell("TEMP MÁX", "${maxTemp}°C", tempColor, palette, Modifier.weight(1f))
            FarmKpiCell("LUZ / DÍA", "$${String.format(Locale.US, "%.2f", g.costoDiaUsd)}", palette.cyan, palette, Modifier.weight(1f))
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
                    Text(
                        text = "${activosAg.size} AGENTES CONECTADOS",
                        color = palette.cyan,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    StatusPillBadge("Respaldo activo", palette.green, showDot = false)
                }
            }

            if (activosAg.isNotEmpty()) {
                activosAg.forEach { ag ->
                    AgentWebItemCard(palette = palette, ag = ag, isOnline = true)
                }
            } else if (ultimoAg != null) {
                AgentWebItemCard(palette = palette, ag = ultimoAg, isOnline = false)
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
                            Text("Agente desconectado", color = palette.red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        StatusPillBadge("Sin conexión", palette.red, showDot = false)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sin puente activo en esta granja.",
                            color = palette.textMuted,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Vincular",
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
                modifier = Modifier.weight(1f),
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
                    MgVectorIcon(icon = MgIconType.WIFI, tint = palette.cyan, size = 16.dp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Router", color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = g.gateway.ifEmpty { "Sin configurar" },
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
                            Brush.linearGradient(listOf(Color(0xFF2563EB), Color(0xFF0284C7)))
                        )
                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .clickable { onOpenRouter() }
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.EXTERNAL, tint = Color.White, size = 12.dp)
                    Text("Entrar al Router", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                Text("Sin acceso remoto", color = palette.textMuted, fontSize = 10.5.sp)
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MgVectorIcon(icon = MgIconType.CHIP, tint = palette.cyan, size = 14.dp)
                    Text(
                        text = "EQUIPOS ASIC ($totalMin)",
                        color = palette.textMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text("Toca para ver detalle", color = palette.textMuted, fontSize = 10.sp)
            }

            if (farmMiners.isEmpty()) {
                Text(
                    text = "Sin ASICs asignados todavía. Usa Escanear Red arriba.",
                    color = palette.textMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            } else {
                farmMiners.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rowItems.forEach { m ->
                            RackMinerTile(
                                palette = palette,
                                miner = m,
                                onClick = { onOpenMiner(m) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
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
                label = "Pools",
                icon = MgIconType.SLIDERS,
                color = palette.green,
                modifier = Modifier.weight(1f),
                onClick = onOpenPools
            )
            FarmBarBtn(
                label = "Reiniciar",
                icon = MgIconType.RESTART,
                color = Color(0xFF38BDF8),
                modifier = Modifier.weight(1.1f),
                onClick = { onBulkCmd("restart") }
            )
            FarmBarBtn(
                label = "Restablecer",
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
                        val next = !sleepChecked
                        sleepChecked = next
                        onToggleSleep(next)
                    }
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MgVectorIcon(icon = MgIconType.MOON, tint = if (sleepChecked) palette.amber else palette.textMuted, size = 12.dp)
                Text("Reposo", color = palette.textMain, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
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
    modifier: Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(palette.well)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(label, color = palette.textMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AgentWebItemCard(palette: MgPalette, ag: AgenteItem, isOnline: Boolean) {
    val isPhone = ag.deviceType.lowercase().contains("celular") || ag.runMode.lowercase().contains("apk")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(palette.card)
            .border(1.dp, if (isOnline) palette.borderSubtle else palette.red.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                MgVectorIcon(
                    icon = if (isPhone) MgIconType.AGENT else MgIconType.MINERS,
                    tint = if (isOnline) palette.cyan else palette.red,
                    size = 13.dp
                )
                Text(
                    text = ag.device,
                    color = palette.textMain,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isOnline) palette.green else palette.red)
                )
                Text(
                    text = if (isOnline) "En línea" else "Offline",
                    color = if (isOnline) palette.green else palette.red,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isOnline) {
                    StatusPillBadge(
                        text = if (ag.tunelActivo) "Túnel Activo" else "Túnel...",
                        color = if (ag.tunelActivo) palette.green else palette.amber,
                        showDot = false
                    )
                }
                StatusPillBadge(ag.runMode, palette.cyan, showDot = false)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isOnline && ag.localIp.isNotEmpty()) {
                AgentSpecChip("IP: ${ag.localIp}", palette.cyan, palette)
            } else if (!isOnline && ag.ultimaAct.isNotEmpty()) {
                AgentSpecChip("Últ: ${ag.ultimaAct.take(16)}", palette.red, palette)
            }
            if (ag.batteryPct >= 0) {
                val bCol = when {
                    ag.batteryPct < 20 && (!isOnline || !ag.charging) -> palette.red
                    ag.batteryPct < 40 && (!isOnline || !ag.charging) -> palette.amber
                    else -> palette.green
                }
                val bTxt = buildString {
                    if (isOnline && ag.charging) append("⚡ ")
                    append("${ag.batteryPct}%")
                    if (ag.batteryTempC > 0) append(" · ${String.format(Locale.US, "%.1f", ag.batteryTempC)}°C")
                }
                AgentSpecChip(bTxt, bCol, palette)
            }
            if (ag.appVersion.isNotEmpty()) {
                AgentSpecChip("v${ag.appVersion}", palette.textSec, palette)
            }
        }
    }
}

@Composable
private fun AgentSpecChip(text: String, tint: Color, palette: MgPalette) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(palette.wellDeep)
            .border(1.dp, palette.borderSubtle, RoundedCornerShape(5.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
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
    val tileCol = when {
        !miner.online -> palette.textMuted
        miner.tempMax >= 85 -> palette.red
        miner.tempMax >= 75 -> palette.amber
        else -> palette.green
    }
    Row(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.well)
            .border(
                1.dp,
                if (miner.online) tileCol.copy(alpha = 0.42f) else palette.border,
                RoundedCornerShape(8.dp)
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
                .padding(horizontal = 7.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = miner.nombre.ifEmpty { miner.ip },
                color = if (miner.online) palette.textMain else palette.textMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (miner.online) "${miner.tempMax}°C" else "OFF",
                color = tileCol,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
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
        Text(
            text = label,
            color = color,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EditarGranjaModal(
    palette: MgPalette,
    apiKey: String,
    granja: GranjaItem,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onUnauthorized: () -> Unit,
    onShowToast: (String) -> Unit
) {
    var nombre by remember(granja.farmId) { mutableStateOf(granja.nombre) }
    var ciudad by remember(granja.farmId) { mutableStateOf(granja.ciudad) }
    var capKw by remember(granja.farmId) { mutableStateOf(granja.capKw.toString()) }
    var tarifa by remember(granja.farmId) { mutableStateOf(granja.tarifaKwh.toString()) }
    var gateway by remember(granja.farmId) { mutableStateOf(granja.gateway) }
    var notas by remember(granja.farmId) { mutableStateOf(granja.notas) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.card,
        title = { Text("Editar Granja / Sede", color = palette.textMain, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProInputField(nombre, { nombre = it }, "Granja Principal", palette, "Nombre (máx 15)")
                ProInputField(ciudad, { ciudad = it }, "Santa Cruz de la Sierra", palette, "Ciudad / Ubicación")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProInputField(capKw, { capKw = it }, "50", palette, "Capacidad (kW)", keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                    ProInputField(tarifa, { tarifa = it }, "0.06", palette, "Tarifa $/kWh", keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                }
                ProInputField(gateway, { gateway = it }, "192.168.0.1", palette, "IP del Router (Gateway)")
                ProInputField(notas, { notas = it }, "Notas operativas", palette, "Notas")
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    if (nombre.trim().isEmpty()) {
                        onShowToast("Ingresa un nombre")
                        return@TextButton
                    }
                    scope.launch {
                        saving = true
                        val res = AppApiClient.saveFarm(
                            apiKey = apiKey,
                            farmId = granja.farmId,
                            nombre = nombre.trim(),
                            ciudad = ciudad.trim(),
                            capKw = capKw.replace(',', '.').toDoubleOrNull() ?: granja.capKw,
                            tarifaKwh = tarifa.replace(',', '.').toDoubleOrNull() ?: granja.tarifaKwh,
                            gateway = gateway.trim(),
                            notas = notas.trim()
                        )
                        saving = false
                        if (res.unauthorized) {
                            onUnauthorized()
                            return@launch
                        }
                        onShowToast(if (res.ok) (res.data ?: "Guardado") else (res.errorMsg ?: "Error"))
                        if (res.ok) onSaved()
                    }
                }
            ) {
                Text(if (saving) "Guardando..." else "Guardar", color = palette.green, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) {
                Text("Cancelar", color = palette.textMuted)
            }
        }
    )
}
