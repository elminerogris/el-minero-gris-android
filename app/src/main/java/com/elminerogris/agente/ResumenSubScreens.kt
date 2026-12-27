package com.elminerogris.agente

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

enum class ResumenSubRoute {
    GRAFICO,
    POOLS,
    CALCULADORA,
    AGENTE,
    RED_LAN,
    HOSTING,
    RACKS,
    PLANES
}

// ==================== 1. POOLS FULL SCREEN (PARIDAD POOLS GRANJAS) ====================
@Composable
fun PoolsFullScreen(
    palette: MgPalette,
    apiKey: String,
    dash: AppDashboardData,
    initialFarm: GranjaItem?,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onGoToGranjas: () -> Unit,
    onUnauthorized: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    val farmsList = dash.granjas
    val effInitial = initialFarm ?: farmsList.firstOrNull()
    if (effInitial == null) {
        Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
            ModuleTopBar(
                title = tr("Configurar Pools"),
                subtitle = tr("Configuración por granja o flota"),
                icon = MgIconType.POOLS_DB,
                accent = palette.cyan,
                palette = palette,
                onBack = onBack
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MgVectorIcon(icon = MgIconType.POOLS_DB, tint = palette.cyan, size = 44.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(tr("Aún no tienes granjas registradas"), color = palette.textMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    tr("Conecta un Agente Local o agrega tu primera granja para configurar pools en bloque."),
                    color = palette.textMuted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onGoToGranjas,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    Text(tr("Ir a Granjas"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    } else {
        FarmPoolsEditorScreen(
            palette = palette,
            apiKey = apiKey,
            farms = farmsList.ifEmpty { listOf(effInitial) },
            initialFarm = effInitial,
            allMiners = dash.mineros,
            fullScreen = true,
            defaultAllFarms = true,
            onBack = onBack,
            onSaved = onSaved,
            onUnauthorized = onUnauthorized,
            onRequireAuth = onRequireAuth,
            onShowToast = onShowToast
        )
    }
}

// ==================== 2. CALCULADORA NICEHASH PRO FULL SCREEN ====================
private data class AsicCalcPreset(
    val id: String,
    val label: String,
    val shortName: String,
    val hashrateTh: Double,
    val watts: Double
)

@Composable
fun CalculadoraNiceHashScreen(
    palette: MgPalette,
    apiKey: String,
    dash: AppDashboardData,
    onBack: () -> Unit,
    onSavedSettings: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val r = dash.resumen
    val btc = dash.red
    val fleetHr = if (r.hashrateTh > 0.0) r.hashrateTh else 188.0
    val fleetWatts = if (r.consumoKw > 0.0) r.consumoKw * 1000.0 else 5400.0

    val presets = remember(fleetHr, fleetWatts, r.total) {
        listOf(
            AsicCalcPreset("fleet", "Mi Flota", "Mi Flota", fleetHr, fleetWatts),
            AsicCalcPreset("s21pro", "S21 Pro (234T)", "Antminer S21 Pro", 234.0, 3510.0),
            AsicCalcPreset("s21hyd", "S21 Hyd (335T)", "Antminer S21 Hyd", 335.0, 5360.0),
            AsicCalcPreset("s19xphyd", "S19 XP Hyd (255T)", "Antminer S19 XP Hyd", 255.0, 5304.0),
            AsicCalcPreset("s19prohyd", "S19 Pro Hyd (184T)", "S19 Pro Hyd", 184.0, 5428.0),
            AsicCalcPreset("s19kpro", "S19k Pro (120T)", "Antminer S19k Pro", 120.0, 2760.0),
            AsicCalcPreset("m60s", "M60S (186T)", "WhatsMiner M60S", 186.0, 3441.0),
            AsicCalcPreset("custom", "Manual", "Personalizado", 200.0, 3500.0)
        )
    }

    var calcTab by remember { mutableIntStateOf(0) } // 0=Calculadora Pro, 1=Comparar A vs B
    var selectedPresetId by remember { mutableStateOf("fleet") }
    var unitQty by remember { mutableIntStateOf(1) }
    var hrPerUnitTxt by remember { mutableStateOf(String.format(Locale.US, "%.1f", fleetHr)) }
    var wattsPerUnitTxt by remember { mutableStateOf(String.format(Locale.US, "%.0f", fleetWatts)) }
    var kwhTxt by remember { mutableStateOf("0") }
    var poolFeeTxt by remember { mutableStateOf("0") }
    var initKwhSnap by remember { mutableStateOf("0") }
    var initPoolFeeSnap by remember { mutableStateOf("0") }
    var hardwareCostTxt by remember { mutableStateOf("") }
    var btcScenarioFactor by remember { mutableDoubleStateOf(1.0) }
    var savingCfg by remember { mutableStateOf(false) }

    // Comparador A vs B
    var compPresetA by remember { mutableStateOf("s21pro") }
    var compPresetB by remember { mutableStateOf("s19kpro") }
    var compKwhTxt by remember { mutableStateOf("0") }

    val liveBtcPrice = if (btc.precioBtc > 1000.0) btc.precioBtc else 85000.0
    val simBtcPrice = liveBtcPrice * btcScenarioFactor
    val dif = if (btc.dificultadT > 0.0) btc.dificultadT else 134.82
    val reward = if (btc.recompensa > 0.0) btc.recompensa else 3.125

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        ModuleTopBar(
            title = tr("Calculadora de Ganancias"),
            subtitle = trf("BTC \$%1\$s · Dif %2\$sT", String.format(Locale.US, "%,.0f", liveBtcPrice), String.format(Locale.US, "%.1f", dif)),
            icon = MgIconType.CALC,
            accent = palette.gold,
            palette = palette,
            onBack = onBack
        )

        // Sub-tabs estilo NiceHash (Calculadora | Comparar A vs B)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(0 to tr("Calculadora Pro"), 1 to tr("Comparar A vs B")).forEach { (idxT, lblT) ->
                val act = calcTab == idxT
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (act) palette.gold else Color.Transparent)
                        .clickable { calcTab = idxT }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lblT, color = if (act) Color(0xFF05070C) else palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 14.dp, end = 14.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (calcTab == 0) {
                val hrUnit = hrPerUnitTxt.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                val wattsUnit = wattsPerUnitTxt.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                val hrTotal = hrUnit * unitQty
                val wattsTotal = wattsUnit * unitQty
                val kwhCost = kwhTxt.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                val poolFeePct = poolFeeTxt.replace(',', '.').toDoubleOrNull()?.coerceIn(0.0, 99.0) ?: 0.0
                val hwCostUsd = hardwareCostTxt.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

                val btcDia = ((hrTotal * reward * 86400.0) / (dif * 4294967296.0)) * (1.0 - poolFeePct / 100.0)
                val ingDia = btcDia * simBtcPrice
                val elecDia = (wattsTotal / 1000.0) * 24.0 * kwhCost
                val netDia = ingDia - elecDia
                val netSem = netDia * 7.0
                val netMes = netDia * 30.0
                val netAnio = netDia * 365.0
                val efiJTh = if (hrTotal > 0.0) wattsTotal / hrTotal else 0.0
                val eqKwh = if (wattsTotal > 0.0) ingDia / ((wattsTotal / 1000.0) * 24.0) else 0.0
                val coste1Btc = if (btcDia > 0.0) elecDia / btcDia else 0.0
                val marginPct = if (ingDia > 0.0) ((netDia / ingDia) * 100.0).coerceIn(-999.0, 100.0) else 0.0
                val profitable = netDia >= 0.0

                // Hero Verdict Card estilo NiceHash (Verde Ganancia / Rojo Pérdida)
                val heroAccent = if (profitable) palette.green else palette.red
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(heroAccent.copy(alpha = 0.16f), palette.card)
                            )
                        )
                        .border(1.5.dp, heroAccent.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(tr("GANANCIA NETA ESTIMADA / MES"), color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = (if (netMes < 0) "-$" else "$") + String.format(Locale.US, "%,.2f", abs(netMes)),
                                color = heroAccent,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusPillBadge(
                                text = if (profitable) tr("RENTABLE") else tr("EN PÉRDIDA"),
                                color = heroAccent,
                                showDot = true
                            )
                            Text(
                                text = trf("Margen: %1\$s%%", String.format(Locale.US, "%.0f", marginPct)),
                                color = palette.textSec,
                                fontSize = 11.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.well)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(tr("EQUILIBRIO LUZ"), color = palette.textMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            Text("$${String.format(Locale.US, "%.4f", eqKwh)}/kWh", color = palette.cyan, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, style = TextStyle(fontFeatureSettings = "tnum"))
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(tr("EFICIENCIA"), color = palette.textMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            Text("${String.format(Locale.US, "%.1f", efiJTh)} J/TH", color = palette.purple, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, style = TextStyle(fontFeatureSettings = "tnum"))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(tr("COSTE 1 BTC"), color = palette.textMuted, fontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            Text("$${String.format(Locale.US, "%,.0f", coste1Btc)}", color = palette.gold, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, style = TextStyle(fontFeatureSettings = "tnum"))
                        }
                    }
                }

                // Selector Hardware + Multiplicador de Unidades
                SectionCard(palette) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("1. HARDWARE Y POTENCIA"), color = palette.cyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(tr("Cant.:"), color = palette.textMuted, fontSize = 11.sp)
                            Box(
                                modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(palette.well).border(1.dp, palette.border, RoundedCornerShape(6.dp))
                                    .clickable { if (unitQty > 1) unitQty-- },
                                contentAlignment = Alignment.Center
                            ) { Text("−", color = palette.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                            Text("${unitQty}×", color = palette.cyan, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                            Box(
                                modifier = Modifier.size(26.dp).clip(RoundedCornerShape(6.dp)).background(palette.well).border(1.dp, palette.border, RoundedCornerShape(6.dp))
                                    .clickable { if (unitQty < 500) unitQty++ },
                                contentAlignment = Alignment.Center
                            ) { Text("+", color = palette.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.forEach { pr ->
                            val lblPr = if (pr.id == "fleet") tr("Mi Flota") else if (pr.id == "custom") tr("Manual") else pr.label
                            FilterPill(lblPr, selectedPresetId == pr.id, palette, if (pr.id == "fleet") palette.green else palette.cyan) {
                                selectedPresetId = pr.id
                                if (pr.id != "custom") {
                                    unitQty = 1
                                    hrPerUnitTxt = String.format(Locale.US, "%.1f", pr.hashrateTh)
                                    wattsPerUnitTxt = String.format(Locale.US, "%.0f", pr.watts)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProInputField(
                            value = hrPerUnitTxt,
                            onValueChange = { hrPerUnitTxt = it; selectedPresetId = "custom" },
                            placeholder = "200",
                            label = tr("Hashrate / equipo (TH/s)"),
                            keyboardType = KeyboardType.Decimal,
                            palette = palette,
                            modifier = Modifier.weight(1f)
                        )
                        ProInputField(
                            value = wattsPerUnitTxt,
                            onValueChange = { wattsPerUnitTxt = it; selectedPresetId = "custom" },
                            placeholder = "3500",
                            label = tr("Consumo / equipo (W)"),
                            keyboardType = KeyboardType.Number,
                            palette = palette,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Costo Eléctrico, Comisión y Escenarios BTC
                SectionCard(palette) {
                    Text(tr("2. ELECTRICIDAD Y ESCENARIO BTC"), color = palette.gold, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProInputField(kwhTxt, { kwhTxt = it }, "0", palette, tr("Tarifa USD / kWh"), keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                        ProInputField(poolFeeTxt, { poolFeeTxt = it }, "0", palette, tr("Comisión Pool (%)"), keyboardType = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("0.03", "0.05", "0.07", "0.10", "0.12").forEach { rateOpt ->
                            FilterPill("$$rateOpt/kWh", kwhTxt == rateOpt, palette, palette.blue) { kwhTxt = rateOpt }
                        }
                    }
                    Text(tr("Simular Precio BTC:"), color = palette.textSec, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            1.0 to trf("Actual (\$%1\$s)", String.format(Locale.US, "%,.0f", liveBtcPrice)),
                            0.75 to "-25%",
                            1.25 to "+25%",
                            (100000.0 / liveBtcPrice) to "$100k",
                            (150000.0 / liveBtcPrice) to "$150k"
                        ).forEach { (fac, lbl) ->
                            val isSel = abs(btcScenarioFactor - fac) < 0.005
                            FilterPill(lbl, isSel, palette, palette.gold) { btcScenarioFactor = fac }
                        }
                    }
                }

                // Tabla de Proyección NiceHash (Día / Semana / Mes / Año)
                SectionCard(palette) {
                    Text(tr("PROYECCIÓN DE INGRESOS Y COSTOS"), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(tr("Período"), modifier = Modifier.weight(0.95f), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(tr("Bruto"), modifier = Modifier.weight(1.05f), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                        Text(tr("Luz"), modifier = Modifier.weight(0.95f), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                        Text(tr("Neto"), modifier = Modifier.weight(1.1f), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))
                    listOf(
                        Triple(tr("Día"), 1, btcDia),
                        Triple(tr("Semana"), 7, btcDia * 7),
                        Triple(tr("Mes"), 30, btcDia * 30),
                        Triple(tr("Año"), 365, btcDia * 365)
                    ).forEach { (perLbl, mult, btcPeriod) ->
                        val gP = ingDia * mult
                        val eP = elecDia * mult
                        val nP = gP - eP
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(0.95f)) {
                                Text(perLbl, color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("${String.format(Locale.US, "%.5f", btcPeriod)} BTC", color = palette.gold, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }
                            Text("$${String.format(Locale.US, "%,.2f", gP)}", modifier = Modifier.weight(1.05f), color = palette.textSec, fontSize = 11.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
                            Text("-$${String.format(Locale.US, "%,.2f", eP)}", modifier = Modifier.weight(0.95f), color = palette.red, fontSize = 11.sp, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
                            Text(
                                text = (if (nP < 0) "-$" else "$") + String.format(Locale.US, "%,.2f", abs(nP)),
                                modifier = Modifier.weight(1.1f),
                                color = if (nP >= 0) palette.green else palette.red,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace,
                                textAlign = TextAlign.End
                            )
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle.copy(alpha = 0.5f)))
                    }
                }

                // Estimador ROI Hardware opcional + Guardar Tarifa en Cuenta
                SectionCard(palette) {
                    Text(tr("RETORNO DE INVERSIÓN (ROI OPCIONAL)"), color = palette.purple, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    ProInputField(
                        value = hardwareCostTxt,
                        onValueChange = { hardwareCostTxt = it },
                        placeholder = tr("Ej: 3500 (Costo total equipos USD)"),
                        label = tr("Inversión inicial en equipos ($ USD)"),
                        keyboardType = KeyboardType.Decimal,
                        palette = palette
                    )
                    if (hwCostUsd > 0.0) {
                        if (netDia > 0.0) {
                            val roiDays = (hwCostUsd / netDia).toInt()
                            val roiMonths = roiDays / 30.0
                            val annualPct = (netAnio / hwCostUsd) * 100.0
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(palette.well).padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(tr("RECUPERACIÓN"), color = palette.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text(trf("%1\$d días (~%2\$s meses)", roiDays, String.format(Locale.US, "%.1f", roiMonths)), color = palette.green, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(tr("ROI ANUAL"), color = palette.textMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text("${String.format(Locale.US, "%.0f", annualPct)}%", color = palette.cyan, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                                }
                            }
                        } else {
                            Text(tr("Con esta tarifa de electricidad y precio BTC actual el equipo no recupera inversión."), color = palette.red, fontSize = 11.5.sp)
                        }
                    }

                    val calcCfgDirty = (kwhTxt.trim() != initKwhSnap.trim()) || (poolFeeTxt.trim() != initPoolFeeSnap.trim())
                    Button(
                        onClick = {
                            if (apiKey.isEmpty() && onRequireAuth != null) {
                                onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para guardar tu tarifa eléctrica por defecto."))
                                return@Button
                            }
                            if (savingCfg || !calcCfgDirty) return@Button
                            scope.launch {
                                savingCfg = true
                                val res = AppApiClient.saveTarifaAndSettings(apiKey, tarifaKwh = kwhCost, comisionPool = poolFeePct)
                                savingCfg = false
                                if (res.ok) {
                                    initKwhSnap = kwhTxt.trim()
                                    initPoolFeeSnap = poolFeeTxt.trim()
                                    onSavedSettings()
                                }
                                onShowToast(if (res.ok) (res.data ?: mTr("Tarifa guardada en Cuenta")) else (res.errorMsg ?: mTr("Error")))
                            }
                        },
                        enabled = !savingCfg && calcCfgDirty,
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (calcCfgDirty) palette.blue else palette.well,
                            disabledContainerColor = palette.well
                        )
                    ) {
                        Text(
                            if (savingCfg) tr("Guardando...") else tr("Guardar Tarifa y Comisión en Mi Cuenta"),
                            color = if (calcCfgDirty) Color.White else palette.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // TAB B: COMPARADOR NICEHASH A VS B
                val devA = presets.firstOrNull { it.id == compPresetA } ?: presets[1]
                val devB = presets.firstOrNull { it.id == compPresetB } ?: presets[5]
                val cKwh = compKwhTxt.replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                val feeRatio = 0.98

                fun evalDev(pDev: AsicCalcPreset): List<Double> {
                    val bDay = ((pDev.hashrateTh * reward * 86400.0) / (dif * 4294967296.0)) * feeRatio
                    val gDay = bDay * simBtcPrice
                    val eDay = (pDev.watts / 1000.0) * 24.0 * cKwh
                    val nDay = gDay - eDay
                    val efi = if (pDev.hashrateTh > 0) pDev.watts / pDev.hashrateTh else 0.0
                    return listOf(gDay, eDay, nDay, nDay * 30.0, efi)
                }

                val resA = evalDev(devA)
                val resB = evalDev(devB)
                val diffMes = abs(resA[3] - resB[3])
                val winnerIsA = resA[3] >= resB[3]
                val winnerName = if (winnerIsA) devA.shortName else devB.shortName

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(palette.gold.copy(alpha = 0.14f))
                        .border(1.5.dp, palette.gold.copy(alpha = 0.5f), RoundedCornerShape(13.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(tr("RESULTADO COMPARATIVO"), color = palette.gold, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                    Text(
                        trf("🏆 %1\$s gana +\$%2\$s / mes más neto", winnerName, String.format(Locale.US, "%.2f", diffMes)),
                        color = palette.textMain,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(trf("Calculado con tarifa eléctrica de \$%1\$s/kWh y BTC \$%2\$s", String.format(Locale.US, "%.3f", cKwh), String.format(Locale.US, "%,.0f", simBtcPrice)), color = palette.textSec, fontSize = 11.sp)
                }

                SectionCard(palette) {
                    ProInputField(compKwhTxt, { compKwhTxt = it }, "0", palette, tr("Tarifa compartida (USD / kWh)"), keyboardType = KeyboardType.Decimal)
                    Text(tr("EQUIPO A (IZQUIERDA)"), color = palette.cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.filter { it.id != "custom" }.forEach { pr ->
                            val lbl = if (pr.id == "fleet") tr("Mi Flota") else pr.label
                            FilterPill(lbl, compPresetA == pr.id, palette, palette.cyan) { compPresetA = pr.id }
                        }
                    }
                    Text(tr("EQUIPO B (DERECHA)"), color = palette.purple, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        presets.filter { it.id != "custom" }.forEach { pr ->
                            val lbl = if (pr.id == "fleet") tr("Mi Flota") else pr.label
                            FilterPill(lbl, compPresetB == pr.id, palette, palette.purple) { compPresetB = pr.id }
                        }
                    }
                }

                SectionCard(palette) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tr("Métrica"), modifier = Modifier.weight(1.1f), color = palette.textMuted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Text(devA.shortName, modifier = Modifier.weight(1f), color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(devB.shortName, modifier = Modifier.weight(1f), color = palette.purple, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))
                    val rowsCmp = listOf(
                        Triple(tr("Hashrate"), "${String.format(Locale.US, "%.0f", devA.hashrateTh)} TH/s", "${String.format(Locale.US, "%.0f", devB.hashrateTh)} TH/s"),
                        Triple(tr("Consumo"), "${devA.watts.toInt()} W", "${devB.watts.toInt()} W"),
                        Triple(tr("Eficiencia"), "${String.format(Locale.US, "%.1f", resA[4])} J/TH", "${String.format(Locale.US, "%.1f", resB[4])} J/TH"),
                        Triple(tr("Bruto / día"), "$${String.format(Locale.US, "%.2f", resA[0])}", "$${String.format(Locale.US, "%.2f", resB[0])}"),
                        Triple(tr("Luz / día"), "-$${String.format(Locale.US, "%.2f", resA[1])}", "-$${String.format(Locale.US, "%.2f", resB[1])}"),
                        Triple(tr("Neto / día"), "$${String.format(Locale.US, "%.2f", resA[2])}", "$${String.format(Locale.US, "%.2f", resB[2])}"),
                        Triple(tr("Neto / mes"), "$${String.format(Locale.US, "%,.2f", resA[3])}", "$${String.format(Locale.US, "%,.2f", resB[3])}")
                    )
                    rowsCmp.forEachIndexed { iR, (mLbl, vA, vB) ->
                        val isBoldRow = iR >= rowsCmp.size - 2
                        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(mLbl, modifier = Modifier.weight(1.1f), color = palette.textSec, fontSize = 11.5.sp, fontWeight = if (isBoldRow) FontWeight.Bold else FontWeight.Medium)
                            Text(vA, modifier = Modifier.weight(1f), color = if (isBoldRow && winnerIsA) palette.green else palette.textMain, fontSize = 11.5.sp, fontWeight = if (isBoldRow) FontWeight.ExtraBold else FontWeight.SemiBold, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
                            Text(vB, modifier = Modifier.weight(1f), color = if (isBoldRow && !winnerIsA) palette.green else palette.textMain, fontSize = 11.5.sp, fontWeight = if (isBoldRow) FontWeight.ExtraBold else FontWeight.SemiBold, fontFamily = FontFamily.Monospace, textAlign = TextAlign.End)
                        }
                    }
                }
            }
        }
    }
}

// ==================== 3. AGENTE LOCAL FULL SCREEN (INDEPENDIENTE DE CUENTA) ====================
@Composable
fun AgenteFullScreen(
    palette: MgPalette,
    agentSnapshot: AgentLocalSnapshot,
    isGuest: Boolean = false,
    onBack: () -> Unit,
    onToggleAgenteService: (Boolean) -> Unit,
    onToggleGps: (Boolean) -> Unit,
    onRequestBatteryShield: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenOemSettings: () -> Unit,
    onToggleOemAck: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onOpenAgentLog: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onOpenScanner: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        ModuleTopBar(
            title = tr("Agente Local 24/7"),
            subtitle = tr("Puente LAN en tiempo real con tus ASICs"),
            icon = MgIconType.AGENT,
            accent = if (agentSnapshot.running) palette.green else palette.amber,
            palette = palette,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Diagrama visual de arquitectura para principiantes (ASIC -> Agente -> Nube)
            SectionCard(palette = palette) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("ARQUITECTURA DEL PUENTE"), color = palette.textMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    StatusPillBadge(
                        text = if (agentSnapshot.running && agentSnapshot.tunnel) tr("Puente en Línea") else if (agentSnapshot.running) tr("Sincronizando") else tr("En Pausa"),
                        color = if (agentSnapshot.running && agentSnapshot.tunnel) palette.green else palette.amber,
                        showDot = true
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.well)
                        .padding(horizontal = 10.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        MgVectorIcon(icon = MgIconType.MINERS, tint = palette.cyan, size = 22.dp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(tr("ASICs LAN"), color = palette.textMain, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Text("${agentSnapshot.subnet}.x", color = palette.cyan, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace)
                    }
                    Text("──▶", color = if (agentSnapshot.running) palette.green else palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        MgVectorIcon(icon = MgIconType.AGENT, tint = if (agentSnapshot.running) palette.green else palette.amber, size = 22.dp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(tr("Agente 24/7"), color = palette.textMain, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Text(if (agentSnapshot.running) tr("Activo") else tr("Pausa"), color = if (agentSnapshot.running) palette.green else palette.amber, fontSize = 9.5.sp)
                    }
                    Text("──▶", color = if (agentSnapshot.tunnel) palette.green else palette.textMuted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        MgVectorIcon(icon = MgIconType.GLOBE, tint = if (agentSnapshot.tunnel) palette.green else palette.textMuted, size = 22.dp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(tr("Nube Web/App"), color = palette.textMain, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                        Text(if (agentSnapshot.tunnel) tr("Conectado") else tr("En espera"), color = if (agentSnapshot.tunnel) palette.green else palette.amber, fontSize = 9.5.sp)
                    }
                }
                Text(
                    text = tr("Deja este teléfono o un TV Box encendido en el Wi-Fi de tu granja para monitorear y controlar todos tus ASICs desde cualquier país."),
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }

            // Controles del Agente Local (movidos íntegros desde Cuenta)
            SectionCard(
                palette = palette,
                borderColor = if (agentSnapshot.running) palette.green.copy(alpha = 0.45f) else palette.amber.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MgVectorIcon(
                            icon = MgIconType.AGENT,
                            tint = if (agentSnapshot.running) palette.green else palette.amber,
                            size = 16.dp
                        )
                        Text(tr("AGENTE LOCAL 24/7 (LAN)"), color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    StatusPillBadge(
                        text = if (agentSnapshot.running) tr("Activo") else tr("Pausa"),
                        color = if (agentSnapshot.running) palette.green else palette.amber,
                        showDot = true
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(9.dp))
                        .background(palette.well)
                        .clickable { onOpenWifiSettings() }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("Subred LAN (Toca para Wi-Fi)"), color = palette.textMuted, fontSize = 11.5.sp)
                    Text("${agentSnapshot.subnet}.x", color = palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                }
                InfoPairRow(tr("Última sincronización"), agentSnapshot.lastSync, palette)
                InfoPairRow(
                    tr("Túnel en vivo"),
                    if (agentSnapshot.tunnel) tr("Conectado") else tr("En espera"),
                    palette,
                    valueColor = if (agentSnapshot.tunnel) palette.green else palette.amber
                )

                ProSwitchRow(
                    title = tr("Clima GPS de Granja"),
                    subtitle = tr("Registra temperatura exterior exacta en los gráficos"),
                    checked = agentSnapshot.gpsEnabled,
                    palette = palette
                ) {
                    if (isGuest) onRequireAuth?.invoke(mTr("Inicia sesión para vincular el Agente 24/7 y su clima GPS."))
                    else onToggleGps(it)
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.well)
                        .border(
                            1.dp,
                            if (agentSnapshot.blindado) palette.green.copy(alpha = 0.35f) else palette.amber.copy(alpha = 0.45f),
                            RoundedCornerShape(10.dp)
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(tr("Blindaje Batería 24/7"), color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        StatusPillBadge(
                            text = if (agentSnapshot.blindado) tr("Completo") else tr("Pendiente"),
                            color = if (agentSnapshot.blindado) palette.green else palette.amber,
                            showDot = false
                        )
                    }
                    if (!agentSnapshot.batteryOk) {
                        OutlinedButton(
                            onClick = onRequestBatteryShield,
                            modifier = Modifier.fillMaxWidth().height(36.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text(tr("Permitir ejecución sin restricciones de batería"), color = palette.amber, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!agentSnapshot.notifOk) {
                        OutlinedButton(
                            onClick = onOpenNotificationSettings,
                            modifier = Modifier.fillMaxWidth().height(36.dp),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text(tr("Activar notificaciones de servicio 24/7"), color = palette.amber, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (agentSnapshot.oemTitle.isNotEmpty() && !agentSnapshot.oemAck) {
                        Text(agentSnapshot.oemTitle, color = palette.textMain, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        Text(agentSnapshot.oemSteps, color = palette.textMuted, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onOpenOemSettings,
                                modifier = Modifier.weight(1f).height(36.dp),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                AutoSizeSingleLineText(tr("Ajustes marca"), color = palette.cyan, maxFontSize = 11.sp, minFontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onToggleOemAck,
                                modifier = Modifier.weight(1f).height(36.dp),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                AutoSizeSingleLineText(tr("✓ Listo"), color = palette.green, maxFontSize = 11.sp, minFontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        if (isGuest) {
                            onRequireAuth?.invoke(mTr("Inicia sesión o crea tu cuenta gratis para activar tu Agente Local 24/7."))
                        } else {
                            onToggleAgenteService(!agentSnapshot.running)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (agentSnapshot.running) palette.red else palette.blue
                    )
                ) {
                    MgVectorIcon(
                        icon = if (agentSnapshot.running) MgIconType.PAUSE else MgIconType.PLAY,
                        tint = Color.White,
                        size = 15.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    AutoSizeSingleLineText(
                        text = if (agentSnapshot.running) tr("Detener Agente Local") else tr("Iniciar Agente 24/7"),
                        color = Color.White,
                        maxFontSize = 12.5.sp,
                        minFontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (isGuest) onRequireAuth?.invoke(mTr("Inicia sesión para probar la conexión del Agente con tu cuenta."))
                            else onRunDiagnostics()
                        },
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        AutoSizeSingleLineText(tr("Probar Conexión"), color = palette.cyan, maxFontSize = 11.5.sp, minFontSize = 8.5.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            if (isGuest) onRequireAuth?.invoke(mTr("Inicia sesión para inspeccionar el registro del Agente Local."))
                            else onOpenAgentLog()
                        },
                        modifier = Modifier.weight(1f).height(38.dp),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        AutoSizeSingleLineText(tr("Ver Registro Técnico"), color = palette.textSec, maxFontSize = 11.5.sp, minFontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                OutlinedButton(
                    onClick = onOpenScanner,
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                    shape = RoundedCornerShape(9.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.RADAR, tint = palette.green, size = 15.dp)
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(tr("Escanear ASICs en Red Local Ahora"), color = palette.green, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ==================== 4. CONFIGURACIÓN RED LAN (INDIVIDUAL + MASIVA) ====================
@Composable
fun RedLanFullScreen(
    context: Context,
    palette: MgPalette,
    apiKey: String,
    ownerKey: String,
    dash: AppDashboardData,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    onOpenScanner: () -> Unit,
    onUnauthorized: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var lanTab by remember { mutableIntStateOf(0) } // 0=Configuración Rápida Masiva, 1=Individual (1 ASIC)
    val farms = dash.granjas
    var selectedFarmId by remember(farms) { mutableStateOf(farms.firstOrNull()?.farmId ?: "") }
    val allMiners = dash.mineros

    val farmMiners = remember(allMiners, selectedFarmId, farms) {
        val raw = if (farms.size <= 1 || selectedFarmId.isEmpty()) allMiners
        else allMiners.filter { m -> m.farmId == selectedFarmId }
        raw.sortedWith { a, b ->
            val pa = a.ip.split('.').map { it.toIntOrNull() ?: 0 }
            val pb = b.ip.split('.').map { it.toIntOrNull() ?: 0 }
            for (i in 0..3) {
                val da = pa.getOrElse(i) { 0 }; val db = pb.getOrElse(i) { 0 }
                if (da != db) return@sortedWith da - db
            }
            0
        }
    }

    fun minerKey(m: MineroItem) = "${m.agentId}|${m.ip}"
    val selectedFarmObj = remember(farms, selectedFarmId) { farms.firstOrNull { it.farmId == selectedFarmId } }

    // Estado Masivo (estilo Pools rápidas de Granjas)
    var bulkIsDhcp by remember { mutableStateOf(false) }
    val defaultSubnetPrefix = remember(selectedFarmObj, farmMiners) {
        val sampleIp = farmMiners.firstOrNull()?.ip ?: selectedFarmObj?.gateway.orEmpty()
        sampleIp.substringBeforeLast('.', "192.168.1")
    }
    var baseStartIp by remember(selectedFarmId) { mutableStateOf("$defaultSubnetPrefix.10") }
    var baseGateway by remember(selectedFarmId) {
        mutableStateOf(
            selectedFarmObj?.gateway?.takeIf { isValidIpv4Addr(it) }
                ?: farmMiners.firstOrNull()?.gateway?.takeIf { isValidIpv4Addr(it) }
                ?: "$defaultSubnetPrefix.1"
        )
    }
    var baseMask by remember { mutableStateOf("255.255.255.0") }
    var baseDns by remember { mutableStateOf("8.8.8.8") }
    var baseHostPrefix by remember { mutableStateOf("Antminer-") }
    var autoSeqIp by remember { mutableStateOf(true) }
    var savingBulk by remember { mutableStateOf(false) }
    var showConfirmBulk by remember { mutableStateOf(false) }
    var checkingBulkIps by remember { mutableStateOf(false) }

    val rowChecked = remember(farmMiners) {
        mutableStateMapOf<String, Boolean>().apply {
            farmMiners.forEach { put(minerKey(it), it.online) }
        }
    }
    val rowTargetIps = remember(farmMiners) { mutableStateMapOf<String, String>() }
    val rowTargetHosts = remember(farmMiners) { mutableStateMapOf<String, String>() }
    val rowIpStatus = remember(farmMiners) { mutableStateMapOf<String, Pair<Boolean?, String>>() }
    val offlineFarmCount = remember(farmMiners) { farmMiners.count { !it.online } }

    fun applySequentialIpsAndHosts(startIpStr: String, hostPref: String) {
        rowIpStatus.clear()
        val parts = startIpStr.trim().split('.')
        val prefix3 = if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}" else defaultSubnetPrefix
        var hostOct = (parts.getOrNull(3)?.toIntOrNull() ?: 10).coerceIn(2, 254)
        val gwOct = baseGateway.trim().substringAfterLast('.').toIntOrNull()
        farmMiners.forEachIndexed { idx, m ->
            val mk = minerKey(m)
            while (hostOct == gwOct && hostOct < 254) hostOct++
            rowTargetIps[mk] = "$prefix3.${hostOct.coerceIn(2, 254)}"
            if (hostOct < 254) hostOct++
            val cleanPref = hostPref.trim().ifEmpty { "ASIC-" }
            rowTargetHosts[mk] = "$cleanPref${(idx + 1).toString().padStart(3, '0')}"
        }
    }

    LaunchedEffect(farmMiners, selectedFarmId) {
        if (autoSeqIp) {
            applySequentialIpsAndHosts(baseStartIp, baseHostPrefix)
        } else {
            farmMiners.forEachIndexed { idx, m ->
                val mk = minerKey(m)
                rowTargetIps[mk] = m.ip
                rowTargetHosts[mk] = m.hostname.takeIf { it.isNotBlank() && it != "-" } ?: "Antminer-${(idx + 1).toString().padStart(3, '0')}"
            }
        }
    }

    // Detectar duplicados o IPs inválidas en las filas marcadas
    val checkedMiners = farmMiners.filter { rowChecked[minerKey(it)] == true && it.online }
    val duplicateTargetIps = remember(checkedMiners, rowTargetIps.toMap(), bulkIsDhcp) {
        if (bulkIsDhcp) emptySet()
        else checkedMiners.mapNotNull { m -> rowTargetIps[minerKey(m)]?.trim()?.takeIf { it.isNotEmpty() } }
            .groupingBy { it }.eachCount().filter { it.value > 1 }.keys
    }
    val hasInvalidIps = !bulkIsDhcp && checkedMiners.any { m -> !isValidIpv4Addr(rowTargetIps[minerKey(m)].orEmpty()) }
    val occupiedBulkCount = if (bulkIsDhcp) 0 else checkedMiners.count { rowIpStatus[minerKey(it)]?.first == true }

    fun verifyBulkIps() {
        if (apiKey.isEmpty() && onRequireAuth != null) {
            onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para verificar IPs libres en tu red LAN."))
            return
        }
        if (checkingBulkIps || bulkIsDhcp) return
        val candidates = checkedMiners.ifEmpty { farmMiners.filter { it.online } }
        if (candidates.isEmpty()) {
            onShowToast(mTr("No hay ASICs en línea seleccionados para verificar IPs."))
            return
        }
        scope.launch {
            checkingBulkIps = true
            val results = coroutineScope {
                candidates.map { m ->
                    async {
                        val mk = minerKey(m)
                        val target = (rowTargetIps[mk] ?: m.ip).trim()
                        when {
                            !isValidIpv4Addr(target) -> mk to (true to mTr("IP inválida"))
                            target in duplicateTargetIps -> mk to (true to mTr("IP duplicada"))
                            target == m.ip.trim() -> mk to (false to mTr("IP Libre"))
                            else -> {
                                val res = AppApiClient.verifyIpOccupied(
                                    apiKey = apiKey,
                                    ip = target,
                                    ipActual = m.ip,
                                    agentId = m.agentId,
                                    farmId = m.farmId,
                                    gateway = baseGateway
                                )
                                if (res.ok && res.data != null) mk to res.data
                                else mk to (null to (res.errorMsg ?: mTr("Sin respuesta")))
                            }
                        }
                    }
                }.awaitAll()
            }
            checkingBulkIps = false
            var freeCnt = 0
            var occCnt = 0
            results.forEach { (mk, pair) ->
                rowIpStatus[mk] = pair
                when (pair.first) {
                    false -> freeCnt++
                    true -> occCnt++
                    null -> {}
                }
            }
            when {
                occCnt > 0 -> onShowToast(mTrf("⚠️ %1\$d IP(s) en uso o en conflicto · %2\$d libre(s)", occCnt, freeCnt))
                freeCnt > 0 -> onShowToast(mTrf("✓ %1\$d IP(s) verificadas: todas libres", freeCnt))
                else -> onShowToast(mTr("No se pudo verificar con el Agente Local"))
            }
        }
    }

    fun execBulkRedLan() {
        if (apiKey.isEmpty() && onRequireAuth != null) {
            onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para configurar la red LAN de tus ASICs."))
            return
        }
        if (savingBulk) return
        if (checkedMiners.isEmpty()) {
            onShowToast(mTr("Selecciona al menos un ASIC en línea para aplicar la configuración de red."))
            return
        }
        if (!bulkIsDhcp) {
            if (!isValidIpv4Addr(baseMask) || !isValidIpv4Addr(baseGateway)) {
                onShowToast(mTr("Verifica Puerta de enlace (Router) y Máscara IPv4 válidas"))
                return
            }
            if (hasInvalidIps || duplicateTargetIps.isNotEmpty()) {
                onShowToast(mTr("Corrige las IPs duplicadas o inválidas antes de aplicar"))
                return
            }
        }
        val orders = checkedMiners.map { m ->
            val mk = minerKey(m)
            val proto = if (bulkIsDhcp) "1" else "2"
            val nip = if (bulkIsDhcp) "" else (rowTargetIps[mk] ?: m.ip).trim()
            val hName = (rowTargetHosts[mk] ?: "Antminer").trim().ifEmpty { "Antminer" }.replace("|", "")
            val maskC = if (bulkIsDhcp) "" else baseMask.trim().ifEmpty { "255.255.255.0" }
            val gwC = if (bulkIsDhcp) "" else baseGateway.trim()
            val dnsC = if (bulkIsDhcp) "" else baseDns.trim().ifEmpty { "8.8.8.8" }
            JSONObject()
                .put("ip", m.ip)
                .put("agent_id", m.agentId)
                .put("farm_id", m.farmId)
                .put("comando", "set_network|$hName|$proto|$nip|$maskC|$gwC|$dnsC")
        }
        scope.launch {
            savingBulk = true
            val res = AppApiClient.sendCustomPoolOrders(apiKey, orders)
            savingBulk = false
            if (res.unauthorized) {
                onUnauthorized()
                return@launch
            }
            onShowToast(
                if (res.ok) mTrf("Configuración de red enviada a %1\$d ASICs", orders.size)
                else (res.errorMsg ?: mTr("Error enviando configuración de red"))
            )
            if (res.ok) onSaved()
        }
    }

    if (showConfirmBulk) {
        AlertDialog(
            onDismissRequest = { showConfirmBulk = false },
            containerColor = palette.card,
            title = { Text(tr("Aplicar Red LAN Masiva"), color = palette.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (bulkIsDhcp) trf("Se cambiarán %1\$d ASICs a modo DHCP automático.", checkedMiners.size)
                    else trf("Se aplicará IP Fija secuencial (Router %1\$s) a %2\$d ASICs.", baseGateway, checkedMiners.size),
                    color = palette.textSec,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConfirmBulk = false
                    execBulkRedLan()
                }) { Text(tr("Aplicar"), color = palette.green, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmBulk = false }) { Text(tr("Cancelar"), color = palette.textMuted) }
            }
        )
    }

    // Estado Individual (1 ASIC)
    val orderedAllMiners = remember(allMiners) {
        allMiners.sortedWith(
            compareBy<MineroItem> { if (it.online) 0 else 1 }
                .thenBy { Regex("\\d+").replace(it.nombre.lowercase()) { m -> m.value.padStart(6, '0') } }
                .thenBy { it.ip }
        )
    }
    var selectedIndivIdx by remember(orderedAllMiners) { mutableIntStateOf(0) }
    var indivDropdownOpen by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(palette.bg)) {
        ModuleTopBar(
            title = tr("Configuración Red LAN"),
            subtitle = tr("IP Fija secuencial o DHCP para toda tu granja"),
            icon = MgIconType.LAN_GLOBE,
            accent = palette.cyan,
            palette = palette,
            onBack = onBack
        )

        if (allMiners.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                MgVectorIcon(icon = MgIconType.LAN_GLOBE, tint = palette.cyan, size = 44.dp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(tr("Sin ASICs en tu flota"), color = palette.textMain, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(tr("Escanea tu red para detectar equipos antes de asignarles IPs fijas."), color = palette.textMuted, fontSize = 12.sp, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(14.dp))
                Button(onClick = onOpenScanner, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = palette.blue)) {
                    Text(tr("Escanear Red"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
            return@Column
        }

        // Tabs: Rápida Masiva | Individual (1 ASIC)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                Triple(0, MgIconType.LAN_BULK, tr("Masiva (Granja)")),
                Triple(1, MgIconType.LAN_SINGLE, tr("Individual (1 ASIC)"))
            ).forEach { (idxT, iconT, lblT) ->
                val act = lanTab == idxT
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (act) palette.blue else Color.Transparent)
                        .clickable { lanTab = idxT }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    MgVectorIcon(
                        icon = iconT,
                        tint = if (act) Color.White else palette.cyan.copy(alpha = 0.80f),
                        size = 15.dp
                    )
                    AutoSizeSingleLineText(
                        text = lblT,
                        color = if (act) Color.White else palette.textMuted,
                        maxFontSize = 11.8.sp,
                        minFontSize = 8.2.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (lanTab == 0) {
            // MODO RÁPIDO MASIVO (ESTILO POOLS DE GRANJA)
            if (farms.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    farms.forEach { g ->
                        FilterPill("${g.nombre} (${g.total})", g.farmId == selectedFarmId, palette, palette.cyan) {
                            selectedFarmId = g.farmId
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "lan_bulk_cfg") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(palette.card)
                            .border(1.dp, palette.cyan.copy(alpha = 0.35f), RoundedCornerShape(11.dp))
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("CONFIGURACIÓN RÁPIDA EN BLOQUE"), color = palette.cyan, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            StatusPillBadge(if (bulkIsDhcp) tr("Modo DHCP") else tr("IP Fija"), if (bulkIsDhcp) palette.blue else palette.cyan)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.wellDeep)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            listOf(false to tr("IP Fija Secuencial"), true to tr("Automática (DHCP)")).forEach { (isD, lblD) ->
                                val act = bulkIsDhcp == isD
                                val col = if (isD) palette.blue else palette.cyan
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (act) col.copy(alpha = 0.2f) else Color.Transparent)
                                        .border(1.dp, if (act) col.copy(alpha = 0.65f) else Color.Transparent, RoundedCornerShape(6.dp))
                                        .clickable { bulkIsDhcp = isD }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(lblD, color = if (act) col else palette.textMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (!bulkIsDhcp) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ProInputField(
                                    value = baseStartIp,
                                    onValueChange = {
                                        baseStartIp = it
                                        if (autoSeqIp) applySequentialIpsAndHosts(it, baseHostPrefix)
                                    },
                                    placeholder = "$defaultSubnetPrefix.10",
                                    label = tr("IP Inicial (Auto-Secuencia)"),
                                    palette = palette,
                                    modifier = Modifier.weight(1.25f)
                                )
                                ProInputField(
                                    value = baseHostPrefix,
                                    onValueChange = {
                                        baseHostPrefix = it
                                        if (autoSeqIp) applySequentialIpsAndHosts(baseStartIp, it)
                                    },
                                    placeholder = "ASIC-",
                                    label = tr("Prefijo Host"),
                                    palette = palette,
                                    modifier = Modifier.weight(0.95f)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ProInputField(baseGateway, { baseGateway = it }, "$defaultSubnetPrefix.1", palette, tr("Router (Gateway)"), modifier = Modifier.weight(1f))
                                ProInputField(baseMask, { baseMask = it }, "255.255.255.0", palette, tr("Máscara"), modifier = Modifier.weight(1f))
                                ProInputField(baseDns, { baseDns = it }, "8.8.8.8", palette, tr("DNS"), modifier = Modifier.weight(0.8f))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilterPill(
                                    label = tr("⚡ Detectar Subred"),
                                    active = false,
                                    palette = palette,
                                    accent = palette.green
                                ) {
                                    val detPrefix = farmMiners.firstOrNull()?.ip?.substringBeforeLast('.') ?: defaultSubnetPrefix
                                    baseStartIp = "$detPrefix.10"
                                    baseGateway = "$detPrefix.1"
                                    baseMask = "255.255.255.0"
                                    baseDns = "8.8.8.8"
                                    autoSeqIp = true
                                    applySequentialIpsAndHosts(baseStartIp, baseHostPrefix)
                                }
                                FilterPill(
                                    label = if (autoSeqIp) tr("● Auto-IP: Act.") else tr("Auto-IP: Apag."),
                                    active = autoSeqIp,
                                    palette = palette,
                                    accent = palette.cyan
                                ) {
                                    autoSeqIp = !autoSeqIp
                                    if (autoSeqIp) applySequentialIpsAndHosts(baseStartIp, baseHostPrefix)
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.green.copy(alpha = if (checkingBulkIps) 0.22f else 0.14f))
                                    .border(1.dp, palette.green.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .clickable(enabled = !checkingBulkIps) { verifyBulkIps() }
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                            ) {
                                MgVectorIcon(
                                    icon = if (checkingBulkIps) MgIconType.REFRESH_SYNC else MgIconType.SHIELD_CHECK,
                                    tint = palette.green,
                                    size = 14.dp
                                )
                                AutoSizeSingleLineText(
                                    text = if (checkingBulkIps) tr("Verificando IPs libres en LAN...") else tr("Verificar IPs Libres"),
                                    color = palette.green,
                                    maxFontSize = 11.2.sp,
                                    minFontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Text(
                                text = tr("Todos los ASICs marcados pasarán a recibir IP automáticamente desde tu router (DHCP)."),
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                if (offlineFarmCount > 0) {
                    item(key = "lan_offline_banner") {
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
                                text = if (offlineFarmCount >= farmMiners.size) {
                                    tr("Todos los ASICs de esta granja están desconectados. Enciéndelos o revisa su red Ethernet para cambiar IP/DHCP.")
                                } else {
                                    trf("%1\$d ASIC(s) sin conexión fueron desmarcados y se omitirán (no admiten cambios de red sin conexión).", offlineFarmCount)
                                },
                                color = palette.amber,
                                fontSize = 11.2.sp,
                                lineHeight = 14.5.sp
                            )
                        }
                    }
                }

                // Tabla de ASICs de la Granja (igual estilo visual que Pools de Granjas)
                item(key = "lan_bulk_table") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.card)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().background(palette.well).padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val onlineList = farmMiners.filter { it.online }
                            val allSel = onlineList.isNotEmpty() && onlineList.all { rowChecked[minerKey(it)] == true }
                            Checkbox(
                                checked = allSel,
                                onCheckedChange = { chk ->
                                    if (chk && onlineList.isEmpty()) {
                                        onShowToast(mTr("No hay ASICs en línea disponibles para seleccionar."))
                                    } else {
                                        farmMiners.forEach { rowChecked[minerKey(it)] = chk && it.online }
                                    }
                                },
                                modifier = Modifier.size(22.dp),
                                colors = CheckboxDefaults.colors(
                                    checkedColor = palette.green,
                                    checkmarkColor = Color(0xFF042F2E),
                                    uncheckedColor = palette.textMuted.copy(alpha = 0.75f),
                                    disabledCheckedColor = palette.green.copy(alpha = 0.38f),
                                    disabledUncheckedColor = palette.textMuted.copy(alpha = 0.35f)
                                )
                            )
                            Text(tr("ASIC / Actual"), color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.95f).padding(start = 4.dp))
                            Text(if (bulkIsDhcp) tr("Modo") else tr("Nueva IP"), color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f).padding(start = 4.dp))
                            Text(tr("Host"), color = palette.textMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f).padding(start = 4.dp))
                        }
                        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))

                        farmMiners.forEach { m ->
                            val mk = minerKey(m)
                            val checked = m.online && (rowChecked[mk] == true)
                            val tIp = rowTargetIps[mk] ?: m.ip
                            val tHost = rowTargetHosts[mk] ?: "Antminer"
                            val badIp = checked && !bulkIsDhcp && (!isValidIpv4Addr(tIp) || tIp.trim() in duplicateTargetIps || rowIpStatus[mk]?.first == true)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .alpha(if (m.online) 1f else 0.56f)
                                    .background(if (badIp) palette.red.copy(alpha = 0.08f) else Color.Transparent)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { nxt ->
                                        if (!m.online) {
                                            onShowToast(mTr("Este ASIC está desconectado. Conéctalo a la red antes de cambiar su IP o DHCP."))
                                        } else {
                                            rowChecked[mk] = nxt
                                        }
                                    },
                                    modifier = Modifier.size(22.dp),
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = palette.green,
                                        checkmarkColor = Color(0xFF042F2E),
                                        uncheckedColor = palette.textMuted.copy(alpha = 0.75f),
                                        disabledCheckedColor = palette.green.copy(alpha = 0.38f),
                                        disabledUncheckedColor = palette.textMuted.copy(alpha = 0.35f)
                                    )
                                )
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
                                if (bulkIsDhcp) {
                                    Text(
                                        tr("DHCP Auto"),
                                        color = palette.blue,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1.1f).padding(start = 6.dp)
                                    )
                                } else {
                                    Column(modifier = Modifier.weight(1.1f).padding(start = 4.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(palette.wellDeep)
                                                .border(1.dp, if (badIp) palette.red else palette.border, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 7.dp, vertical = 6.dp)
                                        ) {
                                            BasicTextField(
                                                value = tIp,
                                                onValueChange = { rowTargetIps[mk] = it; rowIpStatus.remove(mk) },
                                                singleLine = true,
                                                textStyle = TextStyle(color = if (badIp) palette.red else palette.textMain, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace),
                                                cursorBrush = SolidColor(palette.cyan),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        val ipSt = rowIpStatus[mk]
                                        if (ipSt != null) {
                                            val isOcc = ipSt.first == true
                                            val isUnknown = ipSt.first == null
                                            val badgeCol = when {
                                                isOcc -> palette.red
                                                isUnknown -> palette.amber
                                                else -> palette.green
                                            }
                                            Text(
                                                text = when {
                                                    isOcc -> ipSt.second.ifEmpty { tr("✗ EN USO") }
                                                    isUnknown -> ipSt.second.ifEmpty { tr("Sin respuesta") }
                                                    else -> tr("✓ IP LIBRE")
                                                },
                                                color = badgeCol,
                                                fontSize = 8.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .padding(start = 4.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(palette.wellDeep)
                                        .border(1.dp, palette.border, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 7.dp, vertical = 6.dp)
                                ) {
                                    BasicTextField(
                                        value = tHost,
                                        onValueChange = { rowTargetHosts[mk] = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = palette.textMain, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace),
                                        cursorBrush = SolidColor(palette.cyan),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle.copy(alpha = 0.5f)))
                        }
                    }
                }
            }

            if (duplicateTargetIps.isNotEmpty() || hasInvalidIps || occupiedBulkCount > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(palette.red.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MgVectorIcon(MgIconType.ALERT_TRIANGLE, tint = palette.red, size = 14.dp)
                    Text(
                        text = when {
                            duplicateTargetIps.isNotEmpty() -> trf("IP duplicada detectada: %1\$s", duplicateTargetIps.joinToString(", "))
                            occupiedBulkCount > 0 -> trf("%1\$d IP(s) ya están en uso en tu red LAN. Elige IPs libres antes de aplicar.", occupiedBulkCount)
                            else -> tr("Hay IPs inválidas en la lista.")
                        },
                        color = palette.red,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Footer fijo de acción masiva
            Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(palette.borderSubtle))
            Row(
                modifier = Modifier.fillMaxWidth().background(palette.topBar).padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(trf("%1\$d ASICs seleccionados", checkedMiners.size), color = palette.textSec, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                Button(
                    onClick = { showConfirmBulk = true },
                    enabled = !savingBulk && checkedMiners.isNotEmpty() && !hasInvalidIps && duplicateTargetIps.isEmpty() && occupiedBulkCount == 0,
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.green)
                ) {
                    Text(
                        text = if (savingBulk) tr("Enviando...") else trf("Aplicar a %1\$d ASICs", checkedMiners.size),
                        color = Color(0xFF042F2E),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        } else {
            // MODO INDIVIDUAL (1 ASIC: Exactamente lo mismo que Configuración de Red LAN dentro de detalle)
            val safeIdx = selectedIndivIdx.coerceIn(0, (orderedAllMiners.size - 1).coerceAtLeast(0))
            val curMiner = orderedAllMiners[safeIdx]
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Switcher rápido < Ant | Selector ASIC | Sig >
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(palette.card)
                            .border(1.dp, palette.border, RoundedCornerShape(9.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(palette.well)
                                .clickable { indivDropdownOpen = !indivDropdownOpen }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(if (curMiner.online) palette.green else palette.red))
                                Text("${curMiner.nombre} (${curMiner.ip})", color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            MgVectorIcon(if (indivDropdownOpen) MgIconType.CHEVRON_UP else MgIconType.CHEVRON_DOWN, tint = palette.cyan, size = 13.dp)
                        }
                        FilterPill(tr("Ant"), safeIdx > 0, palette, palette.cyan) { if (safeIdx > 0) selectedIndivIdx-- }
                        FilterPill(tr("Sig"), safeIdx + 1 < orderedAllMiners.size, palette, palette.cyan) { if (safeIdx + 1 < orderedAllMiners.size) selectedIndivIdx++ }
                    }
                    AnimatedVisibility(visible = indivDropdownOpen, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(palette.card)
                                .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            orderedAllMiners.forEachIndexed { idx, mItem ->
                                val isSel = idx == safeIdx
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSel) palette.blue.copy(alpha = 0.18f) else Color.Transparent)
                                        .clickable { selectedIndivIdx = idx; indivDropdownOpen = false }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${mItem.nombre} · ${mItem.modelo}", color = palette.textMain, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(mItem.ip, color = palette.cyan, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }

                key(apiKey, curMiner.agentId, curMiner.farmId, curMiner.ip) {
                    RedLanSingleController(
                        context = context,
                        palette = palette,
                        apiKey = apiKey,
                        ownerKey = ownerKey,
                        initialMiner = curMiner,
                        onUnauthorized = onUnauthorized,
                        onRequireAuth = onRequireAuth,
                        onShowToast = onShowToast
                    )
                }
            }
        }
    }
}

// ==================== 5. PLANES FULL SCREEN ====================
@Composable
fun PlanesFullScreen(
    palette: MgPalette,
    apiKey: String,
    usuario: UsuarioInfo,
    minerosUsados: Int,
    granjasUsadas: Int,
    onBack: () -> Unit,
    onPlanUpdated: () -> Unit,
    onRequireAuth: ((String) -> Unit)? = null,
    onShowToast: (String) -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = palette.bg) {
        PlanesSuscripcionScreenContent(
            palette = palette,
            apiKey = apiKey,
            usuario = usuario,
            minerosUsados = minerosUsados,
            granjasUsadas = granjasUsadas,
            fullScreen = true,
            onBack = onBack,
            onPlanUpdated = onPlanUpdated,
            onRequireAuth = onRequireAuth,
            onShowToast = onShowToast
        )
    }
}
