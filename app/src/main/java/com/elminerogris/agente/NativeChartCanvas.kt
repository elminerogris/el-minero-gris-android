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
    onRangeSelected: (String) -> Unit
) {
    val cardBg = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF161926)
    val wellBg = if (isLightTheme) Color(0xFFF8FAFC) else Color(0xFF0A0C12)
    val wellSoftBg = if (isLightTheme) Color(0xFFF1F5F9) else Color(0xFF10131E)
    val borderCol = if (isLightTheme) Color(0xFFCBD5E1) else Color(0xFF25283A)
    val textMain = if (isLightTheme) Color(0xFF0F172A) else Color(0xFFFFFFFF)
    val textMuted = if (isLightTheme) Color(0xFF64748B) else Color(0xFF94A3B8)
    val gridCol = if (isLightTheme) Color(0x180F172A) else Color(0x1AFFFFFF)

    val hrColor = Color(0xFF3366FF)
    val tempColor = Color(0xFFFFB300)
    val ambColor = Color(0xFF38BDF8)
    val errColor = Color(0xFFFF5252)
    val greenColor = Color(0xFF00E676)

    var showHr by remember { mutableStateOf(true) }
    var showTemp by remember { mutableStateOf(true) }
    var showAmb by remember { mutableStateOf(true) }
    var showErr by remember { mutableStateOf(true) }

    var zoomFactor by remember(rangoSeleccionado) { mutableStateOf(1f) }
    var panFraction by remember(rangoSeleccionado) { mutableStateOf(1f) } // 1f = pegado al borde en vivo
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

    val (viewStartTs, viewEndTs, visiblePoints) = remember(rangePoints, zoomFactor, panFraction) {
        if (rangePoints.size < 2) {
            Triple(0L, 0L, rangePoints)
        } else {
            val fullMin = rangePoints.first().ts
            val fullMax = max(fullMin + 60L, rangePoints.last().ts)
            val fullSpan = (fullMax - fullMin).toDouble()
            val windowSpan = (fullSpan / zoomFactor.coerceIn(1f, 8f)).coerceAtLeast(180.0)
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
    val ambPos = visiblePoints.mapNotNull { it.amb?.takeIf { a -> a > -30 } }
    val maxAmb = ambPos.maxOrNull()
    val minAmb = ambPos.minOrNull()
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
            "1h" -> "⚡ 1m"
            "6h" -> "⚡ 2m"
            "24h" -> "⚡ 5m"
            "7d" -> "⚡ 30m"
            else -> "⚡ 2h"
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
        // Header estilo _grafico.html
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(wellSoftBg)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                MgVectorIcon(icon = MgIconType.DASHBOARD, tint = hrColor, size = 15.dp)
                Text(
                    text = "Telemetría e Historial",
                    color = textMain,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (cargandoRango) {
                    Text(
                        text = "Cargando $rangoSeleccionado...",
                        color = ambColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Text(
                        text = "${visiblePoints.size} pts",
                        color = textMuted,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Barra de métricas (.chart-stats-bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(wellBg)
                    .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ChartStatInline("Prom:", "${String.format(Locale.US, "%.2f", avgHr)} $unidad", hrColor, textMuted)
                    ChartStatInline(
                        "Temp Máx/Mín:",
                        "${peakTemp}°/${minTemp}°C",
                        if (peakTemp >= 85) errColor else tempColor,
                        textMuted
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ChartStatInline(
                        "Ambiente:",
                        if (minAmb != null && maxAmb != null) "${minAmb}°/${maxAmb}°C" else "--° / --°C",
                        ambColor,
                        textMuted
                    )
                    ChartStatInline("Estabilidad:", "$stabilityPct%", greenColor, textMuted)
                }
            }

            // Leyendas interactivas 2x2 (.chart-CustomLegends)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChartLegendPill("Hashrate ($unidad)", showHr, hrColor, wellSoftBg, borderCol, textMuted, Modifier.weight(1f)) {
                        showHr = !showHr
                    }
                    ChartLegendPill("Temp Chip (°C)", showTemp, tempColor, wellSoftBg, borderCol, textMuted, Modifier.weight(1f)) {
                        showTemp = !showTemp
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChartLegendPill("Temp Ambiente (°C)", showAmb, ambColor, wellSoftBg, borderCol, textMuted, Modifier.weight(1f)) {
                        showAmb = !showAmb
                    }
                    ChartLegendPill("Errores HW", showErr, errColor, wellSoftBg, borderCol, textMuted, Modifier.weight(1f)) {
                        showErr = !showErr
                    }
                }
            }

            // Toolbar flotante: Zoom + Rango temporal (.chart-filters)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(wellBg)
                    .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (zoomFactor > 1.05f) hrColor.copy(alpha = 0.2f) else wellSoftBg)
                        .border(1.dp, if (zoomFactor > 1.05f) hrColor else borderCol, RoundedCornerShape(5.dp))
                        .clickable {
                            zoomFactor = 1f
                            panFraction = 1f
                            selectedIndex = null
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (zoomFactor > 1.05f) "${String.format(Locale.US, "%.1f", zoomFactor)}x ↺" else "100%",
                        color = if (zoomFactor > 1.05f) Color.White else textMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                ZoomStepBtn("−", enabled = zoomFactor > 1f, wellSoftBg, borderCol, textMain) {
                    zoomFactor = (zoomFactor / 1.5f).coerceAtLeast(1f)
                    if (zoomFactor <= 1.02f) {
                        zoomFactor = 1f
                        panFraction = 1f
                    }
                }
                ZoomStepBtn("+", enabled = zoomFactor < 6f, wellSoftBg, borderCol, textMain) {
                    zoomFactor = (zoomFactor * 1.5f).coerceAtMost(6f)
                }

                if (zoomFactor > 1.05f) {
                    ZoomStepBtn("◀", enabled = panFraction > 0.01f, wellSoftBg, borderCol, ambColor) {
                        panFraction = (panFraction - 0.22f).coerceIn(0f, 1f)
                        selectedIndex = null
                    }
                    ZoomStepBtn("▶", enabled = panFraction < 0.99f, wellSoftBg, borderCol, ambColor) {
                        panFraction = (panFraction + 0.22f).coerceIn(0f, 1f)
                        selectedIndex = null
                    }
                }

                Text(
                    text = lodBadgeTxt,
                    color = ambColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(ambColor.copy(alpha = 0.12f))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )

                Box(modifier = Modifier.width(1.dp).height(16.dp).background(borderCol))

                listOf("1h", "6h", "24h", "7d", "30d").forEach { r ->
                    val active = r == rangoSeleccionado
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (active) hrColor else Color.Transparent)
                            .clickable { onRangeSelected(r) }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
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
        }

        // Lienzo Full-Bleed estilo _grafico.html
        if (visiblePoints.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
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
            val minHrRaw = hrAllVals.minOrNull()?.coerceAtLeast(0.0) ?: 0.0
            val hasZeroDrop = hrAllVals.any { it <= maxHrRaw * 0.05 }
            val hrScaleMin = if (!hasZeroDrop && minHrRaw > maxHrRaw * 0.55 && (maxHrRaw - minHrRaw) > 0.1) {
                (minHrRaw * 0.90).coerceAtLeast(0.0)
            } else {
                0.0
            }
            val hrScaleMax = (maxHrRaw * 1.08).coerceAtLeast(hrScaleMin + 2.0)
            val hrRange = (hrScaleMax - hrScaleMin).coerceAtLeast(1.0)

            val maxTempObs = (visiblePoints.maxOfOrNull { it.temp } ?: 85).coerceAtLeast(85)
            val tempScaleMax = if (maxTempObs > 95) 110f else 100f
            val tempScaleMin = 0f

            val errMax = (visiblePoints.maxOfOrNull { it.err } ?: 0).coerceAtLeast(4).toFloat()

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(238.dp)
                    .background(wellBg)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(visiblePoints, minTs, spanTs) {
                            detectTapGestures { offset ->
                                val padL = with(density) { 40.dp.toPx() }
                                val padR = with(density) { 30.dp.toPx() }
                                val drawW = (size.width.toFloat() - padL - padR).coerceAtLeast(10f)
                                val frac = ((offset.x - padL) / drawW).coerceIn(0f, 1f)
                                val targetTs = minTs + (frac * spanTs).toLong()
                                val hit = nearestIndexByTs(visiblePoints, targetTs)
                                selectedIndex = if (selectedIndex == hit) null else hit
                            }
                        }
                        .pointerInput(visiblePoints, minTs, spanTs) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    val padL = with(density) { 40.dp.toPx() }
                                    val padR = with(density) { 30.dp.toPx() }
                                    val drawW = (size.width.toFloat() - padL - padR).coerceAtLeast(10f)
                                    val frac = ((offset.x - padL) / drawW).coerceIn(0f, 1f)
                                    val targetTs = minTs + (frac * spanTs).toLong()
                                    selectedIndex = nearestIndexByTs(visiblePoints, targetTs)
                                },
                                onHorizontalDrag = { change, _ ->
                                    val padL = with(density) { 40.dp.toPx() }
                                    val padR = with(density) { 30.dp.toPx() }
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
                    val padLeft = with(density) { 40.dp.toPx() }
                    val padRight = with(density) { 30.dp.toPx() }
                    val padTop = with(density) { 14.dp.toPx() }
                    val padBottom = with(density) { 22.dp.toPx() }
                    val drawW = (w - padLeft - padRight).coerceAtLeast(10f)
                    val drawH = (h - padTop - padBottom).coerceAtLeast(10f)

                    val axisTextSizePx = with(density) { 9.5.sp.toPx() }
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
                    val gridSteps = 4
                    for (step in 0..gridSteps) {
                        val frac = step / gridSteps.toFloat()
                        val y = padTop + drawH - (frac * drawH)
                        drawLine(
                            color = gridCol,
                            start = Offset(padLeft, y),
                            end = Offset(padLeft + drawW, y),
                            strokeWidth = if (step == 0) 1.5f else 1.2f,
                            pathEffect = if (step == 0) null else dashEffect
                        )

                        // Eje Y izquierdo (Hashrate)
                        if (showHr) {
                            val valHr = hrScaleMin + (frac * hrRange)
                            val lblHr = if (valHr >= 100.0) String.format(Locale.US, "%.0f", valHr)
                            else String.format(Locale.US, "%.1f", valHr)
                            drawContext.canvas.nativeCanvas.drawText(
                                lblHr,
                                padLeft - with(density) { 4.dp.toPx() },
                                y + (axisTextSizePx * 0.35f),
                                hrLabelPaint
                            )
                        }
                        // Eje Y derecho (Temperatura)
                        if (showTemp || showAmb) {
                            val valTemp = (tempScaleMin + (frac * (tempScaleMax - tempScaleMin))).roundToInt()
                            drawContext.canvas.nativeCanvas.drawText(
                                "${valTemp}°",
                                padLeft + drawW + with(density) { 4.dp.toPx() },
                                y + (axisTextSizePx * 0.35f),
                                tempLabelPaint
                            )
                        }
                    }

                    // Líneas guía de alerta térmica (75°C alerta, 85°C crítica)
                    if (showTemp) {
                        listOf(75 to tempColor, 85 to errColor).forEach { (deg, col) ->
                            if (deg <= tempScaleMax) {
                                val yRef = yTempOf(deg)
                                drawLine(
                                    color = col.copy(alpha = 0.25f),
                                    start = Offset(padLeft, yRef),
                                    end = Offset(padLeft + drawW, yRef),
                                    strokeWidth = 1.2f,
                                    pathEffect = dashEffect
                                )
                            }
                        }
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
                        val barW = max(3f, (drawW / visiblePoints.size.toFloat()) * 0.50f).coerceAtMost(12f)
                        for (pt in visiblePoints) {
                            if (pt.err <= 0) continue
                            val x = xOf(pt.ts)
                            val barH = ((pt.err.toFloat() / errMax) * (drawH * 0.32f)).coerceAtLeast(4f)
                            drawRect(
                                color = errColor.copy(alpha = 0.72f),
                                topLeft = Offset(x - barW / 2f, padTop + drawH - barH),
                                size = Size(barW, barH)
                            )
                        }
                    }

                    val breakThreshold = max(360L, (spanTs / max(1, visiblePoints.size)).toLong() * 3L)

                    // Curva suave Hashrate con gradiente relleno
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
                                colors = listOf(hrColor.copy(alpha = 0.30f), hrColor.copy(alpha = 0.02f)),
                                startY = padTop,
                                endY = padTop + drawH
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = hrColor.copy(alpha = 0.20f),
                            style = Stroke(width = 8.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        drawPath(
                            path = linePath,
                            color = hrColor,
                            style = Stroke(width = 4.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Curva suave Temperatura Chip
                    if (showTemp) {
                        val tempPath = Path()
                        var prevX = 0f
                        var prevY = 0f
                        var segOpen = false
                        visiblePoints.forEachIndexed { idx, pt ->
                            if (pt.temp <= 5) {
                                segOpen = false
                                return@forEachIndexed
                            }
                            val x = xOf(pt.ts)
                            val y = yTempOf(pt.temp)
                            val isBreak = idx > 0 && (pt.ts - visiblePoints[idx - 1].ts) > breakThreshold
                            if (!segOpen || isBreak) {
                                tempPath.moveTo(x, y)
                                segOpen = true
                            } else {
                                val midX = (prevX + x) * 0.5f
                                tempPath.cubicTo(midX, prevY, midX, y, x, y)
                            }
                            prevX = x
                            prevY = y
                        }
                        drawPath(
                            path = tempPath,
                            color = tempColor,
                            style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Curva suave Temperatura Ambiente
                    if (showAmb) {
                        val ambPath = Path()
                        var prevX = 0f
                        var prevY = 0f
                        var segOpen = false
                        visiblePoints.forEachIndexed { idx, pt ->
                            val a = pt.amb
                            if (a == null || a <= -30) {
                                segOpen = false
                                return@forEachIndexed
                            }
                            val x = xOf(pt.ts)
                            val y = yTempOf(a)
                            val isBreak = idx > 0 && (pt.ts - visiblePoints[idx - 1].ts) > breakThreshold
                            if (!segOpen || isBreak) {
                                ambPath.moveTo(x, y)
                                segOpen = true
                            } else {
                                val midX = (prevX + x) * 0.5f
                                ambPath.cubicTo(midX, prevY, midX, y, x, y)
                            }
                            prevX = x
                            prevY = y
                        }
                        drawPath(
                            path = ambPath,
                            color = ambColor,
                            style = Stroke(width = 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Crosshair interactivo Binance
                    inspected?.let { pt ->
                        val cx = xOf(pt.ts).coerceIn(padLeft, padLeft + drawW)
                        drawLine(
                            color = textMain.copy(alpha = 0.55f),
                            start = Offset(cx, padTop),
                            end = Offset(cx, padTop + drawH),
                            strokeWidth = 1.8f,
                            pathEffect = dashEffect
                        )
                        if (showHr) {
                            val cy = yHrOf(pt.hr)
                            drawLine(
                                color = hrColor.copy(alpha = 0.35f),
                                start = Offset(padLeft, cy),
                                end = Offset(padLeft + drawW, cy),
                                strokeWidth = 1.4f,
                                pathEffect = dashEffect
                            )
                            drawCircle(hrColor.copy(alpha = 0.30f), radius = 12f, center = Offset(cx, cy))
                            drawCircle(hrColor, radius = 6.5f, center = Offset(cx, cy))
                            drawCircle(Color.White, radius = 3.0f, center = Offset(cx, cy))
                        }
                        if (showTemp && pt.temp > 5) {
                            val cyT = yTempOf(pt.temp)
                            drawCircle(tempColor, radius = 6.0f, center = Offset(cx, cyT))
                            drawCircle(Color.White, radius = 2.5f, center = Offset(cx, cyT))
                        }
                    }
                }

                // Tooltip flotante sobre el gráfico al tocar o deslizar
                if (inspected != null) {
                    val timeLabel = fmtTime.format(Date(inspected.ts * 1000L))
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 34.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(Color(0xE60B0E17))
                            .border(1.dp, borderCol, RoundedCornerShape(7.dp))
                            .clickable { selectedIndex = null }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "🕒 $timeLabel",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "⚡ ${String.format(Locale.US, "%.2f", inspected.hr)} $unidad · 🔥 ${inspected.temp}°C",
                            color = ambColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        val ambText = inspected.amb?.takeIf { it > -30 }?.let { "Amb ${it}°C" } ?: ""
                        val errText = if (inspected.err > 0) "HW Err: ${inspected.err}" else ""
                        val subExtra = listOf(ambText, errText).filter { it.isNotEmpty() }.joinToString(" · ")
                        if (subExtra.isNotEmpty()) {
                            Text(
                                text = subExtra,
                                color = if (inspected.err > 0) errColor else textMuted,
                                fontSize = 9.5.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Toca o desliza sobre las curvas para inspeccionar",
                        color = textMuted.copy(alpha = 0.72f),
                        fontSize = 9.5.sp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 44.dp, top = 4.dp)
                    )
                }
            }
        }
    }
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
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accent.copy(alpha = 0.13f) else wellSoftBg)
            .border(1.dp, if (active) accent.copy(alpha = 0.45f) else borderCol, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (active) accent else muted.copy(alpha = 0.35f))
        )
        Text(
            text = title,
            color = if (active) accent else muted,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ZoomStepBtn(
    symbol: String,
    enabled: Boolean,
    wellSoftBg: Color,
    borderCol: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(wellSoftBg)
            .border(1.dp, borderCol, RoundedCornerShape(5.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = symbol,
            color = if (enabled) textColor else textColor.copy(alpha = 0.3f),
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace
        )
    }
}
