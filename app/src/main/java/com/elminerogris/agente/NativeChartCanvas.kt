package com.elminerogris.agente

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun NativeChartCanvas(
    puntos: List<GrafPunto>,
    unidad: String,
    rangoSeleccionado: String,
    cargandoRango: Boolean,
    isLightTheme: Boolean,
    isHydro: Boolean = false,
    corteTemp: Int = if (isHydro) 70 else 85,
    farmCity: String = "",
    onRangeSelected: (String) -> Unit
) {
    val cardBg = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF161926)
    val wellBg = if (isLightTheme) Color(0xFFF8FAFC) else Color(0xFF0A0C12)
    val wellSoftBg = if (isLightTheme) Color(0xFFF1F5F9) else Color(0xFF10131E)
    val borderCol = if (isLightTheme) Color(0xFFCBD5E1) else Color(0xFF25283A)
    val textMain = if (isLightTheme) Color(0xFF0F172A) else Color(0xFFFFFFFF)
    val textMuted = if (isLightTheme) Color(0xFF64748B) else Color(0xFF94A3B8)
    val gridCol = if (isLightTheme) Color(0x160F172A) else Color(0x16FFFFFF)

    val hrColor = Color(0xFF3366FF)
    val tempColor = Color(0xFFFFB300)
    val tMinColor = Color(0xFFFB923C)
    val ambColor = if (isHydro) Color(0xFF00E676) else Color(0xFF38BDF8)
    val errColor = Color(0xFFFF5252)
    val greenColor = Color(0xFF00E676)

    var showHr by remember { mutableStateOf(true) }
    var showTemp by remember { mutableStateOf(true) }
    var showTMin by remember { mutableStateOf(true) }
    var showAmb by remember { mutableStateOf(true) }
    var showErr by remember { mutableStateOf(true) }

    var zoomFactor by remember(rangoSeleccionado) { mutableStateOf(1f) }
    var panFraction by remember(rangoSeleccionado) { mutableStateOf(1f) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }

    val rangePoints = remember(puntos, rangoSeleccionado) {
        if (puntos.isEmpty()) {
            emptyList()
        } else {
            val maxTs = puntos.maxOf { it.ts }
            val spanSec = when (rangoSeleccionado) {
                "1h" -> 3600L
                "6h" -> 6L * 3600L
                "24h" -> 24L * 3600L
                "7d" -> 7L * 86400L
                else -> 30L * 86400L
            }
            val minTs = maxTs - spanSec
            puntos.filter { it.ts >= minTs }.sortedBy { it.ts }
        }
    }

    val hasTMinData = remember(rangePoints) { rangePoints.any { (it.tempMin ?: 0) > 10 } }
    val hasAmbData = remember(rangePoints) { rangePoints.any { (it.amb ?: -99) > 0 } }

    val (viewStartTs, viewEndTs, visiblePoints) = remember(rangePoints, zoomFactor, panFraction) {
        if (rangePoints.size < 2) {
            Triple(0L, 0L, rangePoints)
        } else {
            val fullMin = rangePoints.first().ts
            val fullMax = max(fullMin + 60L, rangePoints.last().ts)
            val fullSpan = (fullMax - fullMin).toDouble()
            val windowSpan = (fullSpan / zoomFactor.coerceIn(1f, 6f)).coerceAtLeast(180.0)
            val maxStart = (fullMax - windowSpan).coerceAtLeast(fullMin.toDouble())
            val startD = fullMin + ((maxStart - fullMin) * panFraction.coerceIn(0f, 1f))
            val startTs = startD.toLong()
            val endTs = (startD + windowSpan).toLong().coerceAtLeast(startTs + 60L)
            val sliced = rangePoints.filter { it.ts in startTs..endTs }
            val safeSlice = if (sliced.size >= 2) sliced else rangePoints
            Triple(startTs, endTs, safeSlice)
        }
    }

    LaunchedEffect(rangoSeleccionado, rangePoints.size) {
        selectedIndex = null
    }

    val hrPos = visiblePoints.mapNotNull { if (it.hr > 0.0) it.hr else null }
    val avgHr = if (hrPos.isNotEmpty()) hrPos.average() else 0.0
    val tempsPos = visiblePoints.mapNotNull { if (it.temp > 5) it.temp else null }
    val peakTemp = tempsPos.maxOrNull() ?: 0
    val minTemp = tempsPos.minOrNull() ?: 0
    val tMinPos = visiblePoints.mapNotNull { it.tempMin?.takeIf { v -> v > 10 } }
    val peakTMin = tMinPos.maxOrNull()
    val ambPos = visiblePoints.mapNotNull { it.amb?.takeIf { a -> a > 0 } }
    val lastTMin = visiblePoints.lastOrNull { (it.tempMin ?: 0) > 10 }?.tempMin
    val lastAmb = visiblePoints.lastOrNull { (it.amb ?: 0) > 0 }?.amb
    val deltaTAgua = if (isHydro && lastTMin != null && lastAmb != null && lastTMin >= lastAmb) {
        lastTMin - lastAmb
    } else null

    val stabilityPct = if (visiblePoints.isNotEmpty()) {
        ((hrPos.size.toDouble() / visiblePoints.size.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    } else 100

    val inspected = selectedIndex?.let { idx -> visiblePoints.getOrNull(idx) }
    val fmtTime = remember(rangoSeleccionado, zoomFactor) {
        val pattern = if (rangoSeleccionado == "7d" || rangoSeleccionado == "30d") "dd/MM HH:mm" else "HH:mm"
        SimpleDateFormat(pattern, Locale.getDefault())
    }
    val fmtAxisTime = remember(rangoSeleccionado, zoomFactor) {
        val pattern = if ((rangoSeleccionado == "7d" || rangoSeleccionado == "30d") && zoomFactor < 2.5f) "dd/MM" else "HH:mm"
        SimpleDateFormat(pattern, Locale.getDefault())
    }
    val lodBadgeTxt = remember(rangoSeleccionado) {
        when (rangoSeleccionado) {
            "1h" -> "1m"
            "6h" -> "1m"
            "24h" -> "3m"
            "7d" -> "5m"
            else -> "15m"
        }
    }

    val density = LocalDensity.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(cardBg)
            .border(1.dp, borderCol, RoundedCornerShape(10.dp))
    ) {
        // 1. Cabecera limpia estilo _grafico.html móvil
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(wellSoftBg)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                MgVectorIcon(icon = MgIconType.LINE_CHART, tint = hrColor, size = 15.dp)
                Text(
                    text = "Telemetría e Historial",
                    color = textMain,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isHydro) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF0EA5E9).copy(alpha = 0.14f))
                            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.40f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MgVectorIcon(icon = MgIconType.WATER_DROP, tint = Color(0xFF38BDF8), size = 10.dp)
                        Text("Hydro", color = Color(0xFF38BDF8), fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (cargandoRango) {
                Text(
                    text = "Cargando $rangoSeleccionado...",
                    color = Color(0xFF38BDF8),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(greenColor.copy(alpha = 0.12f))
                        .border(1.dp, greenColor.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(greenColor))
                    Text("En vivo", color = greenColor, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2. Barra de métricas + Selector de tiempo en layout compacto
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(wellBg)
                    .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ChartStatInline("Prom:", "${String.format(Locale.US, "%.2f", avgHr)} $unidad", hrColor, textMuted)
                    val tPairVal = if (isHydro && peakTMin != null) "${peakTemp}°/${peakTMin}°C" else "${peakTemp}°/${minTemp}°C"
                    val tPairLbl = if (isHydro && peakTMin != null) "Chip/Salida:" else "Temp Máx/Mín:"
                    ChartStatInline(
                        tPairLbl,
                        tPairVal,
                        if (peakTemp >= corteTemp) errColor else tempColor,
                        textMuted
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (isHydro) {
                        val dCol = when {
                            deltaTAgua == null -> textMuted
                            deltaTAgua <= 10 -> greenColor
                            deltaTAgua <= 13 -> tempColor
                            else -> errColor
                        }
                        ChartStatInline(
                            "ΔT Agua:",
                            deltaTAgua?.let { "${it}°C" } ?: "--°C",
                            dCol,
                            textMuted
                        )
                    } else {
                        val maxA = ambPos.maxOrNull()
                        val minA = ambPos.minOrNull()
                        ChartStatInline(
                            "Ambiente:",
                            if (minA != null && maxA != null) "${minA}°/${maxA}°C" else "--°C",
                            ambColor,
                            textMuted
                        )
                    }
                    ChartStatInline("Estabilidad:", "$stabilityPct%", greenColor, textMuted)
                }
            }

            // Toolbar limpia de rangos temporales + LOD + reset si hay zoom
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(wellBg)
                        .border(1.dp, borderCol, RoundedCornerShape(7.dp))
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf("1h", "6h", "24h", "7d", "30d").forEach { r ->
                        val active = r == rangoSeleccionado
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (active) hrColor else Color.Transparent)
                                .clickable { onRangeSelected(r) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = r,
                                color = if (active) Color.White else textMuted,
                                fontSize = 10.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (zoomFactor > 1.05f) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(hrColor.copy(alpha = 0.16f))
                                .border(1.dp, hrColor.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                                .clickable {
                                    zoomFactor = 1f
                                    panFraction = 1f
                                    selectedIndex = null
                                }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "100% ↺",
                                color = Color(0xFF60A5FA),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF38BDF8).copy(alpha = 0.11f))
                            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        MgVectorIcon(icon = MgIconType.ZAP, tint = Color(0xFF38BDF8), size = 10.dp)
                        Text(
                            text = lodBadgeTxt,
                            color = Color(0xFF38BDF8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // 3. Lienzo Full-Bleed estilo _grafico.html (curvas finas + línea promedio + límite térmico + HUD dual)
        if (visiblePoints.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(235.dp)
                    .background(wellBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (cargandoRango) "Descargando telemetría..." else "Sin suficientes lecturas en este rango",
                    color = textMuted,
                    fontSize = 12.sp
                )
            }
        } else {
            val minTs = viewStartTs
            val maxTs = max(minTs + 60L, viewEndTs)
            val spanTs = (maxTs - minTs).toFloat().coerceAtLeast(1f)

            val hrAllVals = visiblePoints.map { it.hr }
            val maxHrRaw = hrAllVals.maxOrNull()?.coerceAtLeast(1.0) ?: 10.0
            val hrScaleMin = 0.0
            val hrScaleMax = (maxHrRaw * 1.12).coerceAtLeast(2.0)
            val hrRange = (hrScaleMax - hrScaleMin).coerceAtLeast(1.0)

            val maxTempObs = (visiblePoints.maxOfOrNull { it.temp } ?: 80).coerceAtLeast(corteTemp + 10)
            val tempScaleMax = if (maxTempObs > 95) 110f else 100f
            val tempScaleMin = 0f

            val errMax = (visiblePoints.maxOfOrNull { it.err } ?: 0).coerceAtLeast(6).toFloat()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(258.dp)
                    .background(wellBg)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(visiblePoints, minTs, spanTs) {
                            detectTapGestures(
                                onTap = { offset ->
                                    val padL = with(density) { 36.dp.toPx() }
                                    val padR = with(density) { 28.dp.toPx() }
                                    val drawW = (size.width.toFloat() - padL - padR).coerceAtLeast(10f)
                                    val frac = ((offset.x - padL) / drawW).coerceIn(0f, 1f)
                                    val targetTs = minTs + (frac * spanTs).toLong()
                                    val hit = nearestIndexByTs(visiblePoints, targetTs)
                                    selectedIndex = if (selectedIndex == hit) null else hit
                                },
                                onDoubleTap = { offset ->
                                    if (zoomFactor > 1.05f) {
                                        zoomFactor = 1f
                                        panFraction = 1f
                                    } else {
                                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        zoomFactor = 2.5f
                                        panFraction = frac
                                    }
                                    selectedIndex = null
                                }
                            )
                        }
                        .pointerInput(visiblePoints, minTs, spanTs) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    val padL = with(density) { 36.dp.toPx() }
                                    val padR = with(density) { 28.dp.toPx() }
                                    val drawW = (size.width.toFloat() - padL - padR).coerceAtLeast(10f)
                                    val frac = ((offset.x - padL) / drawW).coerceIn(0f, 1f)
                                    val targetTs = minTs + (frac * spanTs).toLong()
                                    selectedIndex = nearestIndexByTs(visiblePoints, targetTs)
                                },
                                onHorizontalDrag = { change, _ ->
                                    val padL = with(density) { 36.dp.toPx() }
                                    val padR = with(density) { 28.dp.toPx() }
                                    val drawW = (size.width.toFloat() - padL - padR).coerceAtLeast(10f)
                                    val frac = ((change.position.x - padL) / drawW).coerceIn(0f, 1f)
                                    val targetTs = minTs + (frac * spanTs).toLong()
                                    selectedIndex = nearestIndexByTs(visiblePoints, targetTs)
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val padLeft = with(density) { 36.dp.toPx() }
                    val padRight = with(density) { 28.dp.toPx() }
                    val padTop = with(density) { 12.dp.toPx() }
                    val padBottom = with(density) { 22.dp.toPx() }
                    val drawW = (w - padLeft - padRight).coerceAtLeast(10f)
                    val drawH = (h - padTop - padBottom).coerceAtLeast(10f)

                    val axisTextSizePx = with(density) { 9.2.sp.toPx() }
                    val hrLabelPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = hrColor.copy(alpha = 0.85f).toArgb()
                        textAlign = Paint.Align.RIGHT
                        typeface = Typeface.MONOSPACE
                    }
                    val tempLabelPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = tempColor.copy(alpha = 0.85f).toArgb()
                        textAlign = Paint.Align.LEFT
                        typeface = Typeface.MONOSPACE
                    }
                    val xLabelPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = textMuted.toArgb()
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.MONOSPACE
                    }
                    val refPillTextPx = with(density) { 8.5.sp.toPx() }
                    val refAvgPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = refPillTextPx
                        color = Color(0xFF93C5FD).toArgb()
                        textAlign = Paint.Align.LEFT
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    }
                    val refCritPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = refPillTextPx
                        color = Color(0xFFFCA5A5).toArgb()
                        textAlign = Paint.Align.RIGHT
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    }

                    fun xOf(ts: Long): Float = padLeft + (((ts - minTs).toFloat() / spanTs).coerceIn(0f, 1f) * drawW)
                    fun yHrOf(v: Double): Float {
                        val norm = ((v - hrScaleMin) / hrRange).toFloat().coerceIn(0f, 1f)
                        return padTop + drawH - (norm * drawH)
                    }
                    fun yTempOf(v: Int): Float {
                        val norm = ((v.toFloat() - tempScaleMin) / (tempScaleMax - tempScaleMin)).coerceIn(0f, 1f)
                        return padTop + drawH - (norm * drawH)
                    }

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    val gridSteps = 5
                    for (step in 0..gridSteps) {
                        val frac = step / gridSteps.toFloat()
                        val y = padTop + drawH - (frac * drawH)
                        drawLine(
                            color = gridCol,
                            start = Offset(padLeft, y),
                            end = Offset(padLeft + drawW, y),
                            strokeWidth = if (step == 0) 1.4f else 1.0f,
                            pathEffect = if (step == 0) null else dashEffect
                        )

                        if (showHr) {
                            val valHr = hrScaleMin + (frac * hrRange)
                            val lblHr = if (valHr >= 100.0 || valHr == 0.0) String.format(Locale.US, "%.0f", valHr)
                            else String.format(Locale.US, "%.1f", valHr)
                            drawContext.canvas.nativeCanvas.drawText(
                                lblHr,
                                padLeft - with(density) { 4.dp.toPx() },
                                y + (axisTextSizePx * 0.35f),
                                hrLabelPaint
                            )
                        }
                        if (showTemp || showTMin || showAmb) {
                            val valTemp = (tempScaleMin + (frac * (tempScaleMax - tempScaleMin))).roundToInt()
                            drawContext.canvas.nativeCanvas.drawText(
                                "${valTemp}°",
                                padLeft + drawW + with(density) { 4.dp.toPx() },
                                y + (axisTextSizePx * 0.35f),
                                tempLabelPaint
                            )
                        }
                    }

                    // Línea límite térmico (ej. Límite Hydro 70°C o Límite 85°C)
                    if ((showTemp || showTMin) && corteTemp in 45..105) {
                        val yCrit = yTempOf(corteTemp)
                        drawLine(
                            color = errColor.copy(alpha = 0.42f),
                            start = Offset(padLeft, yCrit),
                            end = Offset(padLeft + drawW, yCrit),
                            strokeWidth = 1.4f,
                            pathEffect = dashEffect
                        )
                        val limLbl = if (isHydro) "Límite Hydro ${corteTemp}°C" else "Límite ${corteTemp}°C"
                        val txtW = refCritPaint.measureText(limLbl)
                        val padBoxX = with(density) { 5.dp.toPx() }
                        val boxH = with(density) { 13.dp.toPx() }
                        val boxRight = padLeft + drawW - with(density) { 4.dp.toPx() }
                        val boxTop = (yCrit - boxH - with(density) { 2.dp.toPx() }).coerceAtLeast(padTop)
                        drawRoundRect(
                            color = Color(0xCC1E1016),
                            topLeft = Offset(boxRight - txtW - padBoxX * 2, boxTop),
                            size = Size(txtW + padBoxX * 2, boxH),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                        drawContext.canvas.nativeCanvas.drawText(
                            limLbl,
                            boxRight - padBoxX,
                            boxTop + boxH - with(density) { 3.5.dp.toPx() },
                            refCritPaint
                        )
                    }

                    // Eje X inferior (5 marcas temporales)
                    val tickCount = 4
                    for (t in 0..tickCount) {
                        val frac = t / tickCount.toFloat()
                        val tsTick = minTs + (frac * spanTs).toLong()
                        val xTick = padLeft + (frac * drawW)
                        val lbl = fmtAxisTime.format(Date(tsTick * 1000L))
                        xLabelPaint.textAlign = when (t) {
                            0 -> Paint.Align.LEFT
                            tickCount -> Paint.Align.RIGHT
                            else -> Paint.Align.CENTER
                        }
                        drawContext.canvas.nativeCanvas.drawText(
                            lbl,
                            xTick,
                            h - with(density) { 5.dp.toPx() },
                            xLabelPaint
                        )
                    }

                    // Barras de errores HW al fondo
                    if (showErr) {
                        val barW = max(2.5f, (drawW / visiblePoints.size.toFloat()) * 0.45f).coerceAtMost(8f)
                        for (pt in visiblePoints) {
                            if (pt.err <= 0) continue
                            val x = xOf(pt.ts)
                            val barH = ((pt.err.toFloat() / errMax) * (drawH * 0.28f)).coerceAtLeast(3f)
                            drawRoundRect(
                                color = errColor.copy(alpha = 0.65f),
                                topLeft = Offset(x - barW / 2f, padTop + drawH - barH),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(2f, 2f)
                            )
                        }
                    }

                    val stepMedian = if (visiblePoints.size >= 3) {
                        val diffs = (1 until visiblePoints.size).map { visiblePoints[it].ts - visiblePoints[it - 1].ts }.sorted()
                        diffs[diffs.size / 2].coerceAtLeast(60L)
                    } else 60L
                    val breakThreshold = max(360L, stepMedian * 3L)

                    val strokeHr = with(density) { 1.9.dp.toPx() }
                    val strokeTemp = with(density) { 1.6.dp.toPx() }
                    val strokeSub = with(density) { 1.4.dp.toPx() }

                    // Curva Hashrate + gradiente vertical suave (estilo _grafico.html)
                    if (showHr) {
                        val linePath = Path()
                        val areaPath = Path()
                        var prevX = 0f
                        var prevY = 0f
                        var segOpen = false
                        var segStartX = 0f

                        visiblePoints.forEachIndexed { idx, pt ->
                            val x = xOf(pt.ts)
                            val y = yHrOf(pt.hr)
                            val isBreak = idx > 0 && (pt.ts - visiblePoints[idx - 1].ts) > breakThreshold
                            if (!segOpen || isBreak) {
                                if (segOpen) {
                                    areaPath.lineTo(prevX, padTop + drawH)
                                    areaPath.lineTo(segStartX, padTop + drawH)
                                    areaPath.close()
                                }
                                linePath.moveTo(x, y)
                                areaPath.moveTo(x, y)
                                segStartX = x
                                segOpen = true
                            } else {
                                val midX = (prevX + x) * 0.5f
                                linePath.cubicTo(midX, prevY, midX, y, x, y)
                                areaPath.cubicTo(midX, prevY, midX, y, x, y)
                            }
                            prevX = x
                            prevY = y
                        }
                        if (segOpen) {
                            areaPath.lineTo(prevX, padTop + drawH)
                            areaPath.lineTo(segStartX, padTop + drawH)
                            areaPath.close()
                        }

                        drawPath(
                            path = areaPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(hrColor.copy(alpha = 0.28f), hrColor.copy(alpha = 0.01f)),
                                startY = padTop,
                                endY = padTop + drawH
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = hrColor,
                            style = Stroke(width = strokeHr, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        // Línea horizontal punteada de Promedio TH/s ("Prom 186.2 TH/s")
                        if (avgHr > 0.0) {
                            val yAvg = yHrOf(avgHr)
                            drawLine(
                                color = Color(0xFF60A5FA).copy(alpha = 0.55f),
                                start = Offset(padLeft, yAvg),
                                end = Offset(padLeft + drawW, yAvg),
                                strokeWidth = 1.3f,
                                pathEffect = dashEffect
                            )
                            val avgLbl = "Prom ${String.format(Locale.US, "%.1f", avgHr)} $unidad"
                            val txtW = refAvgPaint.measureText(avgLbl)
                            val padBoxX = with(density) { 5.dp.toPx() }
                            val boxH = with(density) { 13.dp.toPx() }
                            val boxLeft = padLeft + with(density) { 4.dp.toPx() }
                            val boxTop = (yAvg - boxH - with(density) { 2.dp.toPx() }).coerceAtLeast(padTop)
                            drawRoundRect(
                                color = Color(0xCC0F172A),
                                topLeft = Offset(boxLeft, boxTop),
                                size = Size(txtW + padBoxX * 2, boxH),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                            drawContext.canvas.nativeCanvas.drawText(
                                avgLbl,
                                boxLeft + padBoxX,
                                boxTop + boxH - with(density) { 3.5.dp.toPx() },
                                refAvgPaint
                            )
                        }
                    }

                    // Banda sombreada entre Temp Máx y Agua Salida / PCB
                    if (showTemp && showTMin && hasTMinData) {
                        var iStart = 0
                        while (iStart < visiblePoints.size) {
                            if (visiblePoints[iStart].temp <= 5 || (visiblePoints[iStart].tempMin ?: 0) <= 10) {
                                iStart++
                                continue
                            }
                            val runPts = mutableListOf<GrafPunto>()
                            runPts.add(visiblePoints[iStart])
                            var j = iStart + 1
                            while (j < visiblePoints.size) {
                                val pCur = visiblePoints[j]
                                val pPrev = visiblePoints[j - 1]
                                if (pCur.temp <= 5 || (pCur.tempMin ?: 0) <= 10 || (pCur.ts - pPrev.ts) > breakThreshold) break
                                runPts.add(pCur)
                                j++
                            }
                            if (runPts.size >= 2) {
                                val band = Path()
                                band.moveTo(xOf(runPts[0].ts), yTempOf(runPts[0].temp))
                                for (k in 1 until runPts.size) {
                                    val x0 = xOf(runPts[k - 1].ts)
                                    val y0 = yTempOf(runPts[k - 1].temp)
                                    val x1 = xOf(runPts[k].ts)
                                    val y1 = yTempOf(runPts[k].temp)
                                    val mx = (x0 + x1) * 0.5f
                                    band.cubicTo(mx, y0, mx, y1, x1, y1)
                                }
                                for (k in runPts.lastIndex downTo 0) {
                                    val x1 = xOf(runPts[k].ts)
                                    val y1 = yTempOf(runPts[k].tempMin!!)
                                    if (k == runPts.lastIndex) {
                                        band.lineTo(x1, y1)
                                    } else {
                                        val x0 = xOf(runPts[k + 1].ts)
                                        val y0 = yTempOf(runPts[k + 1].tempMin!!)
                                        val mx = (x0 + x1) * 0.5f
                                        band.cubicTo(mx, y0, mx, y1, x1, y1)
                                    }
                                }
                                band.close()
                                drawPath(path = band, color = tempColor.copy(alpha = 0.08f))
                            }
                            iStart = j
                        }
                    }

                    // Curva Temp Máx
                    if (showTemp) {
                        val tempPath = buildSmoothTempPath(visiblePoints, breakThreshold, ::xOf, ::yTempOf) {
                            it.temp.takeIf { v -> v > 5 }
                        }
                        drawPath(
                            path = tempPath,
                            color = tempColor,
                            style = Stroke(width = strokeTemp, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Curva Agua Salida / Temp PCB Mín
                    if (showTMin && hasTMinData) {
                        val tMinPath = buildSmoothTempPath(visiblePoints, breakThreshold, ::xOf, ::yTempOf) {
                            it.tempMin?.takeIf { v -> v > 10 }
                        }
                        drawPath(
                            path = tMinPath,
                            color = tMinColor,
                            style = Stroke(width = strokeSub, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Curva Agua Entrada / Ambiente
                    if (showAmb && hasAmbData) {
                        val ambPath = buildSmoothTempPath(visiblePoints, breakThreshold, ::xOf, ::yTempOf) {
                            it.amb?.takeIf { v -> v > 0 }
                        }
                        drawPath(
                            path = ambPath,
                            color = ambColor,
                            style = Stroke(width = strokeSub, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Crosshair interactivo
                    inspected?.let { pt ->
                        val cx = xOf(pt.ts).coerceIn(padLeft, padLeft + drawW)
                        drawLine(
                            color = textMain.copy(alpha = 0.50f),
                            start = Offset(cx, padTop),
                            end = Offset(cx, padTop + drawH),
                            strokeWidth = 1.6f,
                            pathEffect = dashEffect
                        )
                        if (showHr) {
                            val cy = yHrOf(pt.hr)
                            drawCircle(hrColor.copy(alpha = 0.28f), radius = 10f, center = Offset(cx, cy))
                            drawCircle(hrColor, radius = 5.5f, center = Offset(cx, cy))
                            drawCircle(Color.White, radius = 2.4f, center = Offset(cx, cy))
                        }
                        if (showTemp && pt.temp > 5) {
                            val cyT = yTempOf(pt.temp)
                            drawCircle(tempColor, radius = 5.0f, center = Offset(cx, cyT))
                            drawCircle(Color.White, radius = 2.2f, center = Offset(cx, cyT))
                        }
                        if (showTMin && (pt.tempMin ?: 0) > 10) {
                            val cyTm = yTempOf(pt.tempMin!!)
                            drawCircle(tMinColor, radius = 4.5f, center = Offset(cx, cyTm))
                            drawCircle(Color.White, radius = 2.0f, center = Offset(cx, cyTm))
                        }
                        if (showAmb && (pt.amb ?: 0) > 0) {
                            val cyA = yTempOf(pt.amb!!)
                            drawCircle(ambColor, radius = 4.5f, center = Offset(cx, cyA))
                            drawCircle(Color.White, radius = 2.0f, center = Offset(cx, cyA))
                        }
                    }
                }

                // HUD Flotante Inteligente: se posiciona del lado opuesto al punto inspeccionado
                if (inspected != null) {
                    val normX = ((inspected.ts - minTs).toFloat() / spanTs).coerceIn(0f, 1f)
                    val placeLeft = normX > 0.52f
                    val timeLabel = fmtTime.format(Date(inspected.ts * 1000L))
                    Column(
                        modifier = Modifier
                            .align(if (placeLeft) Alignment.TopStart else Alignment.TopEnd)
                            .padding(
                                top = 8.dp,
                                start = if (placeLeft) 42.dp else 8.dp,
                                end = if (placeLeft) 8.dp else 34.dp
                            )
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isLightTheme) Color(0xF5FFFFFF) else Color(0xED0B0E17))
                            .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                            .clickable { selectedIndex = null }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = timeLabel,
                            color = textMain,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(hrColor))
                            Text(
                                text = "${String.format(Locale.US, "%.2f", inspected.hr)} $unidad",
                                color = Color(0xFF60A5FA),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (inspected.temp > 5) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(tempColor))
                                Text(
                                    text = "Temp Máx: ${inspected.temp}°C",
                                    color = tempColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        inspected.tempMin?.takeIf { it > 10 }?.let { tm ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(tMinColor))
                                Text(
                                    text = "${if (isHydro) "Salida" else "PCB"}: ${tm}°C",
                                    color = tMinColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        inspected.amb?.takeIf { it > 0 }?.let { am ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ambColor))
                                Text(
                                    text = "${if (isHydro) "Entrada" else "Amb"}: ${am}°C",
                                    color = ambColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        if (inspected.err > 0) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(errColor))
                                Text(
                                    text = "HW Err: ${inspected.err}",
                                    color = errColor,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Leyendas compactas en fila inferior única (estilo _grafico.html)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(wellSoftBg)
                .border(1.dp, borderCol)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChartLegendPill("Hashrate", showHr, hrColor, wellBg, borderCol, textMuted) { showHr = !showHr }
            ChartLegendPill("Temp Máx", showTemp, tempColor, wellBg, borderCol, textMuted) { showTemp = !showTemp }
            if (hasTMinData) {
                ChartLegendPill(
                    if (isHydro) "Agua Salida" else "Temp PCB",
                    showTMin, tMinColor, wellBg, borderCol, textMuted
                ) { showTMin = !showTMin }
            }
            if (hasAmbData) {
                ChartLegendPill(
                    if (isHydro) "Agua Entrada" else "Ambiente",
                    showAmb, ambColor, wellBg, borderCol, textMuted
                ) { showAmb = !showAmb }
            }
            ChartLegendPill("Errores", showErr, errColor, wellBg, borderCol, textMuted) { showErr = !showErr }
        }
    }
}

private fun buildSmoothTempPath(
    points: List<GrafPunto>,
    breakThreshold: Long,
    xOf: (Long) -> Float,
    yTempOf: (Int) -> Float,
    selector: (GrafPunto) -> Int?
): Path {
    val path = Path()
    var prevX = 0f
    var prevY = 0f
    var prevTs = 0L
    var segOpen = false
    points.forEach { pt ->
        val valT = selector(pt)
        if (valT == null) {
            segOpen = false
            return@forEach
        }
        val x = xOf(pt.ts)
        val y = yTempOf(valT)
        val isBreak = segOpen && (pt.ts - prevTs) > breakThreshold
        if (!segOpen || isBreak) {
            path.moveTo(x, y)
            segOpen = true
        } else {
            val midX = (prevX + x) * 0.5f
            path.cubicTo(midX, prevY, midX, y, x, y)
        }
        prevX = x
        prevY = y
        prevTs = pt.ts
    }
    return path
}

private fun nearestIndexByTs(points: List<GrafPunto>, targetTs: Long): Int {
    if (points.isEmpty()) return 0
    var lo = 0
    var hi = points.lastIndex
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (points[mid].ts < targetTs) lo = mid + 1 else hi = mid
    }
    if (lo > 0) {
        val prev = points[lo - 1]
        val cur = points[lo]
        if (abs(prev.ts - targetTs) <= abs(cur.ts - targetTs)) {
            return lo - 1
        }
    }
    return min(lo, points.lastIndex)
}

@Composable
private fun ChartStatInline(label: String, value: String, valueColor: Color, mutedColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = mutedColor, fontSize = 10.5.sp)
        Text(
            text = value,
            color = valueColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
private fun ChartLegendPill(
    title: String,
    active: Boolean,
    accent: Color,
    wellSoftBg: Color,
    borderCol: Color,
    muted: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) accent.copy(alpha = 0.14f) else wellSoftBg)
            .border(1.dp, if (active) accent.copy(alpha = 0.45f) else borderCol, RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (active) accent else muted.copy(alpha = 0.35f))
        )
        Text(
            text = title,
            color = if (active) accent else muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}
