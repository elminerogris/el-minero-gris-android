package com.elminerogris.agente

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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
    val borderCol = if (isLightTheme) Color(0xFFCBD5E1) else Color(0xFF25283A)
    val textMain = if (isLightTheme) Color(0xFF0F172A) else Color(0xFFFFFFFF)
    val textMuted = if (isLightTheme) Color(0xFF64748B) else Color(0xFF9499B0)
    val gridCol = if (isLightTheme) Color(0x140F172A) else Color(0x14FFFFFF)

    val hrColor = Color(0xFF3366FF)
    val tempColor = Color(0xFFFFB300)
    val ambColor = Color(0xFF38BDF8)
    val errColor = Color(0xFFFF5252)

    var showHr by remember { mutableStateOf(true) }
    var showTemp by remember { mutableStateOf(true) }
    var showAmb by remember { mutableStateOf(true) }
    var showErr by remember { mutableStateOf(true) }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }

    val filteredPoints = remember(puntos, rangoSeleccionado) {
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

    LaunchedEffect(rangoSeleccionado, filteredPoints.size) {
        selectedIndex = null
    }

    val hrPos = filteredPoints.mapNotNull { if (it.hr > 0.0) it.hr else null }
    val avgHr = if (hrPos.isNotEmpty()) hrPos.average() else 0.0
    val peakTemp = filteredPoints.maxOfOrNull { it.temp } ?: 0
    val stabilityPct = if (filteredPoints.isNotEmpty()) {
        ((hrPos.size.toDouble() / filteredPoints.size.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    } else 100

    val inspected = selectedIndex?.let { idx -> filteredPoints.getOrNull(idx) }
    val fmtTime = remember(rangoSeleccionado) {
        val pattern = if (rangoSeleccionado == "7d" || rangoSeleccionado == "30d") "dd/MM HH:mm" else "HH:mm"
        SimpleDateFormat(pattern, Locale.getDefault())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.dp, borderCol, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Telemetría en Vivo",
                color = textMain,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            if (cargandoRango) {
                Text(
                    text = "Cargando $rangoSeleccionado...",
                    color = ambColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Text(
                    text = "${filteredPoints.size} pts",
                    color = textMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(wellBg)
                .border(1.dp, borderCol, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            MetricMini("Prom", "${String.format(Locale.US, "%.2f", avgHr)} $unidad", hrColor, textMuted)
            MetricMini("Pico Temp", "${peakTemp}°C", if (peakTemp >= 85) errColor else tempColor, textMuted)
            MetricMini("Estabilidad", "$stabilityPct%", Color(0xFF00E676), textMuted)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("1h", "6h", "24h", "7d", "30d").forEach { r ->
                val active = r == rangoSeleccionado
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) hrColor else wellBg)
                        .border(1.dp, if (active) hrColor else borderCol, RoundedCornerShape(8.dp))
                        .clickable { onRangeSelected(r) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = r,
                        color = if (active) Color.White else textMuted,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SeriesToggleChip("HR", showHr, hrColor, wellBg, borderCol, textMuted) { showHr = !showHr }
            SeriesToggleChip("Temp", showTemp, tempColor, wellBg, borderCol, textMuted) { showTemp = !showTemp }
            SeriesToggleChip("Amb", showAmb, ambColor, wellBg, borderCol, textMuted) { showAmb = !showAmb }
            SeriesToggleChip("Err", showErr, errColor, wellBg, borderCol, textMuted) { showErr = !showErr }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (inspected != null) {
            val timeLabel = fmtTime.format(Date(inspected.ts * 1000L))
            val ambStr = inspected.amb?.let { " · Amb ${it}°C" } ?: ""
            val errStr = if (inspected.err > 0) " · Err ${inspected.err}" else ""
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(wellBg)
                    .border(1.dp, hrColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "$timeLabel  ·  ${String.format(Locale.US, "%.2f", inspected.hr)} $unidad  ·  ${inspected.temp}°C$ambStr$errStr",
                    color = textMain,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        } else if (filteredPoints.isNotEmpty()) {
            Text(
                text = "Desliza el dedo sobre el gráfico para inspeccionar minuto a minuto",
                color = textMuted,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        if (filteredPoints.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(wellBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (cargandoRango) "Descargando historial..." else "Sin suficientes lecturas en este rango",
                    color = textMuted,
                    fontSize = 12.5.sp
                )
            }
        } else {
            val minTs = filteredPoints.first().ts
            val maxTs = max(minTs + 60L, filteredPoints.last().ts)
            val spanTs = (maxTs - minTs).toFloat().coerceAtLeast(1f)

            val maxHrRaw = filteredPoints.maxOf { it.hr }.toFloat().coerceAtLeast(1f)
            val hrScaleMax = maxHrRaw * 1.18f
            val tempScaleMax = 100f
            val errMax = (filteredPoints.maxOf { it.err }).coerceAtLeast(4).toFloat()

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(wellBg)
                    .pointerInput(filteredPoints) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val targetTs = minTs + (frac * spanTs).toLong()
                            selectedIndex = nearestIndexByTs(filteredPoints, targetTs)
                        }
                    }
                    .pointerInput(filteredPoints) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val targetTs = minTs + (frac * spanTs).toLong()
                                selectedIndex = nearestIndexByTs(filteredPoints, targetTs)
                            },
                            onHorizontalDrag = { change, _ ->
                                val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val targetTs = minTs + (frac * spanTs).toLong()
                                selectedIndex = nearestIndexByTs(filteredPoints, targetTs)
                            }
                        )
                    }
            ) {
                val w = size.width
                val h = size.height
                val padTop = 12f
                val padBottom = 10f
                val drawH = (h - padTop - padBottom).coerceAtLeast(10f)

                for (step in 1..3) {
                    val y = padTop + (drawH * step / 4f)
                    drawLine(gridCol, Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
                }

                fun xOf(ts: Long): Float = ((ts - minTs).toFloat() / spanTs) * w
                fun yHrOf(v: Double): Float = padTop + drawH - ((v.toFloat() / hrScaleMax).coerceIn(0f, 1f) * drawH)
                fun yTempOf(v: Int): Float = padTop + drawH - ((v.toFloat() / tempScaleMax).coerceIn(0f, 1f) * drawH)

                if (showErr) {
                    val barW = max(3f, (w / filteredPoints.size.toFloat()) * 0.55f)
                    for (pt in filteredPoints) {
                        if (pt.err <= 0) continue
                        val x = xOf(pt.ts)
                        val barH = ((pt.err.toFloat() / errMax) * (drawH * 0.35f)).coerceAtLeast(4f)
                        drawRect(
                            color = errColor.copy(alpha = 0.65f),
                            topLeft = Offset(x - barW / 2f, padTop + drawH - barH),
                            size = Size(barW, barH)
                        )
                    }
                }

                val breakThreshold = max(300L, (filteredPoints.size.let { (spanTs / max(1, it)).toLong() }) * 3L)

                if (showHr) {
                    val linePath = Path()
                    val areaPath = Path()
                    var segOpen = false
                    var segStartX = 0f
                    var lastX = 0f

                    filteredPoints.forEachIndexed { idx, pt ->
                        val x = xOf(pt.ts)
                        val y = yHrOf(pt.hr)
                        val isBreak = idx > 0 && (pt.ts - filteredPoints[idx - 1].ts) > breakThreshold
                        if (!segOpen || isBreak) {
                            if (segOpen) {
                                areaPath.lineTo(lastX, padTop + drawH)
                                areaPath.lineTo(segStartX, padTop + drawH)
                                areaPath.close()
                            }
                            linePath.moveTo(x, y)
                            areaPath.moveTo(x, y)
                            segStartX = x
                            segOpen = true
                        } else {
                            linePath.lineTo(x, y)
                            areaPath.lineTo(x, y)
                        }
                        lastX = x
                    }
                    if (segOpen) {
                        areaPath.lineTo(lastX, padTop + drawH)
                        areaPath.lineTo(segStartX, padTop + drawH)
                        areaPath.close()
                    }
                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(hrColor.copy(alpha = 0.28f), Color.Transparent),
                            startY = padTop,
                            endY = padTop + drawH
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = hrColor,
                        style = Stroke(width = 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                if (showTemp) {
                    val tempPath = Path()
                    var open = false
                    filteredPoints.forEachIndexed { idx, pt ->
                        if (pt.temp <= 5) {
                            open = false
                            return@forEachIndexed
                        }
                        val x = xOf(pt.ts)
                        val y = yTempOf(pt.temp)
                        val isBreak = idx > 0 && (pt.ts - filteredPoints[idx - 1].ts) > breakThreshold
                        if (!open || isBreak) {
                            tempPath.moveTo(x, y)
                            open = true
                        } else {
                            tempPath.lineTo(x, y)
                        }
                    }
                    drawPath(
                        path = tempPath,
                        color = tempColor,
                        style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                if (showAmb) {
                    val ambPath = Path()
                    var open = false
                    filteredPoints.forEachIndexed { idx, pt ->
                        val a = pt.amb
                        if (a == null || a <= -30) {
                            open = false
                            return@forEachIndexed
                        }
                        val x = xOf(pt.ts)
                        val y = yTempOf(a)
                        val isBreak = idx > 0 && (pt.ts - filteredPoints[idx - 1].ts) > breakThreshold
                        if (!open || isBreak) {
                            ambPath.moveTo(x, y)
                            open = true
                        } else {
                            ambPath.lineTo(x, y)
                        }
                    }
                    drawPath(
                        path = ambPath,
                        color = ambColor,
                        style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                inspected?.let { pt ->
                    val cx = xOf(pt.ts).coerceIn(2f, w - 2f)
                    drawLine(
                        color = textMuted.copy(alpha = 0.85f),
                        start = Offset(cx, padTop),
                        end = Offset(cx, padTop + drawH),
                        strokeWidth = 2.2f
                    )
                    if (showHr) {
                        drawCircle(hrColor, radius = 8f, center = Offset(cx, yHrOf(pt.hr)))
                        drawCircle(Color.White, radius = 3.5f, center = Offset(cx, yHrOf(pt.hr)))
                    }
                    if (showTemp && pt.temp > 5) {
                        drawCircle(tempColor, radius = 7f, center = Offset(cx, yTempOf(pt.temp)))
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val firstLbl = fmtTime.format(Date(filteredPoints.first().ts * 1000L))
                val midPt = filteredPoints[filteredPoints.size / 2]
                val midLbl = fmtTime.format(Date(midPt.ts * 1000L))
                val lastLbl = fmtTime.format(Date(filteredPoints.last().ts * 1000L))
                Text(firstLbl, color = textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text(midLbl, color = textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                Text(lastLbl, color = textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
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
        if (kotlin.math.abs(prev.ts - targetTs) <= kotlin.math.abs(cur.ts - targetTs)) {
            return lo - 1
        }
    }
    return min(lo, points.lastIndex)
}

@Composable
private fun MetricMini(label: String, value: String, valueColor: Color, mutedColor: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(label, color = mutedColor, fontSize = 10.5.sp)
        Text(value, color = valueColor, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun SeriesToggleChip(
    title: String,
    active: Boolean,
    accent: Color,
    wellBg: Color,
    borderCol: Color,
    muted: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) accent.copy(alpha = 0.16f) else wellBg)
            .border(1.dp, if (active) accent.copy(alpha = 0.55f) else borderCol, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (active) accent else muted.copy(alpha = 0.4f))
        )
        Text(
            text = title,
            color = if (active) accent else muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
