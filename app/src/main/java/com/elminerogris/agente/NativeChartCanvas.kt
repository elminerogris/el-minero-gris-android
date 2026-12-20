package com.elminerogris.agente

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private data class WeatherSample(
    val ts: Long,
    val temp: Int,
    val sensacion: Int
)

private data class FarmWeatherState(
    val timezoneId: String = "",
    val currentTemp: Int? = null,
    val currentSens: Int? = null,
    val samples: List<WeatherSample> = emptyList()
)

private data class ChartLegendItem(
    val title: String,
    val active: Boolean,
    val accent: Color,
    val onToggle: () -> Unit
)

private fun calcularSensacionTermicaNOAA(tempC: Double, humedadPct: Double, apparentFallback: Double?): Int {
    if (tempC >= 26.5 && humedadPct >= 40.0) {
        val t = (tempC * 9.0 / 5.0) + 32.0
        val r = humedadPct
        val hi = -42.379 +
            2.04901523 * t +
            10.14333127 * r -
            0.22475541 * t * r -
            0.00683783 * t * t -
            0.05481717 * r * r +
            0.00122874 * t * t * r +
            0.00085282 * t * r * r -
            0.00000199 * t * t * r * r
        val hiC = (hi - 32.0) * 5.0 / 9.0
        return max(tempC, hiC).roundToInt()
    }
    if (apparentFallback != null && !apparentFallback.isNaN()) {
        return apparentFallback.roundToInt()
    }
    return tempC.roundToInt()
}

private suspend fun fetchOpenMeteoWeather(lat: Double, lon: Double): FarmWeatherState? = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
        val latFmt = String.format(Locale.US, "%.4f", lat)
        val lonFmt = String.format(Locale.US, "%.4f", lon)
        val urlStr = "https://api.open-meteo.com/v1/forecast?latitude=$latFmt&longitude=$lonFmt" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m" +
            "&hourly=temperature_2m,apparent_temperature,relative_humidity_2m" +
            "&past_days=30&forecast_days=2&timeformat=unixtime&timezone=auto"
        conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 8000
            setRequestProperty("Accept", "application/json")
        }
        if (conn.responseCode !in 200..299) return@withContext null
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val root = JSONObject(body)
        val tz = root.optString("timezone", "")
        val nowTs = System.currentTimeMillis() / 1000L

        val hourly = root.optJSONObject("hourly")
        val tArr = hourly?.optJSONArray("time")
        val tmpArr = hourly?.optJSONArray("temperature_2m")
        val appArr = hourly?.optJSONArray("apparent_temperature")
        val humArr = hourly?.optJSONArray("relative_humidity_2m")

        val list = ArrayList<WeatherSample>(tArr?.length() ?: 0)
        if (tArr != null && tmpArr != null) {
            val n = min(tArr.length(), tmpArr.length())
            for (i in 0 until n) {
                val tsH = tArr.optLong(i, 0L)
                if (tsH <= 0L || tsH > nowTs + 1800L) continue
                if (tmpArr.isNull(i)) continue
                val tVal = tmpArr.optDouble(i, Double.NaN)
                if (tVal.isNaN()) continue
                val humVal = if (humArr != null && i < humArr.length() && !humArr.isNull(i)) humArr.optDouble(i, 60.0) else 60.0
                val appVal = if (appArr != null && i < appArr.length() && !appArr.isNull(i)) appArr.optDouble(i, Double.NaN) else null
                val tInt = tVal.roundToInt()
                val sInt = calcularSensacionTermicaNOAA(tVal, humVal, appVal)
                list.add(WeatherSample(ts = tsH, temp = tInt, sensacion = sInt))
            }
        }

        val cur = root.optJSONObject("current")
        var curT: Int? = null
        var curS: Int? = null
        if (cur != null && !cur.isNull("temperature_2m")) {
            val tc = cur.optDouble("temperature_2m", Double.NaN)
            if (!tc.isNaN()) {
                val hc = cur.optDouble("relative_humidity_2m", 60.0)
                val ac = if (cur.isNull("apparent_temperature")) null else cur.optDouble("apparent_temperature", tc)
                curT = tc.roundToInt()
                curS = calcularSensacionTermicaNOAA(tc, hc, ac)
                list.add(WeatherSample(ts = (nowTs / 60L) * 60L, temp = curT, sensacion = curS))
            }
        }

        list.sortBy { it.ts }
        val finalCurT = curT ?: list.lastOrNull()?.temp
        val finalCurS = curS ?: list.lastOrNull()?.sensacion
        FarmWeatherState(
            timezoneId = tz,
            currentTemp = finalCurT,
            currentSens = finalCurS,
            samples = list
        )
    } catch (_: Exception) {
        null
    } finally {
        try { conn?.disconnect() } catch (_: Exception) {}
    }
}

private fun lookupWeatherAtTs(samples: List<WeatherSample>, ts: Long): WeatherSample? {
    if (samples.isEmpty()) return null
    var lo = 0
    var hi = samples.lastIndex
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (samples[mid].ts < ts) lo = mid + 1 else hi = mid
    }
    val cand = if (lo > 0 && abs(samples[lo - 1].ts - ts) <= abs(samples[lo].ts - ts)) {
        samples[lo - 1]
    } else {
        samples[lo]
    }
    return if (abs(cand.ts - ts) <= 10800L) cand else null
}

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
    farmLat: Double = -17.7833,
    farmLon: Double = -63.1821,
    onRangeSelected: (String) -> Unit
) {
    val cardBg = if (isLightTheme) Color(0xFFFFFFFF) else Color(0xFF161926)
    val wellBg = if (isLightTheme) Color(0xFFF8FAFC) else Color(0xFF0A0C12)
    val wellSoftBg = if (isLightTheme) Color(0xFFF1F5F9) else Color(0xFF10131E)
    val borderCol = if (isLightTheme) Color(0xFFCBD5E1) else Color(0xFF25283A)
    val textMain = if (isLightTheme) Color(0xFF0F172A) else Color(0xFFFFFFFF)
    val textMuted = if (isLightTheme) Color(0xFF64748B) else Color(0xFF94A3B8)
    val gridCol = if (isLightTheme) Color(0x160F172A) else Color(0x16FFFFFF)

    // Colores idénticos a _grafico.html
    val hrColor = Color(0xFF3366FF)
    val tempColor = Color(0xFFFFB300)
    val tMinColor = Color(0xFFFB923C)
    val ambColor = Color(0xFF00E676)
    val climaColor = Color(0xFF38BDF8)
    val sensColor = Color(0xFFC084FC)
    val errColor = Color(0xFFFF5252)
    val greenColor = Color(0xFF00E676)

    var showHr by remember { mutableStateOf(true) }
    var showTemp by remember { mutableStateOf(true) }
    var showTMin by remember { mutableStateOf(true) }
    var showAmb by remember { mutableStateOf(true) }
    var showClima by remember { mutableStateOf(true) }
    var showSens by remember { mutableStateOf(true) }
    var showErr by remember { mutableStateOf(true) }

    var useFarmTime by remember { mutableStateOf(true) }
    var showGuideDialog by remember { mutableStateOf(false) }

    var weatherState by remember(farmLat, farmLon) { mutableStateOf<FarmWeatherState?>(null) }
    LaunchedEffect(farmLat, farmLon) {
        val w = fetchOpenMeteoWeather(farmLat, farmLon)
        if (w != null) weatherState = w
    }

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

    val alignedWeather = remember(visiblePoints, weatherState) {
        val samples = weatherState?.samples.orEmpty()
        if (samples.isEmpty()) emptyList()
        else visiblePoints.map { lookupWeatherAtTs(samples, it.ts) }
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
    val lastTMin = visiblePoints.lastOrNull { (it.tempMin ?: 0) > 10 }?.tempMin
    val lastAmb = visiblePoints.lastOrNull { (it.amb ?: 0) > 0 }?.amb
    val deltaTAgua = if (isHydro && lastTMin != null && lastAmb != null && lastTMin >= lastAmb) {
        lastTMin - lastAmb
    } else null

    val stabilityPct = if (visiblePoints.isNotEmpty()) {
        ((hrPos.size.toDouble() / visiblePoints.size.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    } else 100

    val activeTz = remember(useFarmTime, weatherState?.timezoneId) {
        val tzId = weatherState?.timezoneId.orEmpty()
        if (useFarmTime && tzId.isNotEmpty()) TimeZone.getTimeZone(tzId) else TimeZone.getDefault()
    }
    val fmtTime = remember(rangoSeleccionado, zoomFactor, activeTz) {
        val pattern = if (rangoSeleccionado == "7d" || rangoSeleccionado == "30d") "dd/MM HH:mm" else "HH:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = activeTz }
    }
    val fmtAxisTime = remember(rangoSeleccionado, zoomFactor, activeTz) {
        val pattern = if ((rangoSeleccionado == "7d" || rangoSeleccionado == "30d") && zoomFactor < 2.5f) "dd/MM" else "HH:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = activeTz }
    }
    val fmtLiveClock = remember(activeTz) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).apply { timeZone = activeTz }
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

    val inspected = selectedIndex?.let { idx -> visiblePoints.getOrNull(idx) }
    val inspectedWeather = selectedIndex?.let { idx -> alignedWeather.getOrNull(idx) }
    val curT = weatherState?.currentTemp
    val curS = weatherState?.currentSens
    val cityDisp = farmCity.ifEmpty { "Santa Cruz de la Sierra" }
    val density = LocalDensity.current

    if (showGuideDialog) {
        AlertDialog(
            onDismissRequest = { showGuideDialog = false },
            containerColor = cardBg,
            title = {
                Text("Telemetría e Historial", color = textMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• Toca o desliza sobre el gráfico para inspeccionar cada minuto con precisión.", color = textMuted, fontSize = 12.sp)
                    Text("• Haz doble toque para ampliar (zoom) y toca 'Ir a Ahora' para volver al tiempo real.", color = textMuted, fontSize = 12.sp)
                    Text("• Las píldoras inferiores activan o esconden cada curva (incluyendo Clima Granja y Sensación Térmica).", color = textMuted, fontSize = 12.sp)
                    Text("• Toca 'Hora Granja / Local' para alternar entre la zona horaria de tu sede y tu teléfono.", color = textMuted, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showGuideDialog = false }) {
                    Text("Entendido", color = climaColor, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Card Full-Bleed de borde a borde (paridad 100% con .chart-main-card móvil)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(cardBg)
            .border(1.dp, borderCol, RoundedCornerShape(0.dp))
    ) {
        // 1. Cabecera compacta estilo _grafico.html móvil (Título + Hydro + Hora Granja + En vivo)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(wellSoftBg)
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
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.clickable { showGuideDialog = true },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        MgVectorIcon(icon = MgIconType.LINE_CHART, tint = hrColor, size = 14.dp)
                        Text(
                            text = "Telemetría",
                            color = textMain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isHydro) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFF0EA5E9).copy(alpha = 0.14f))
                                .border(1.dp, climaColor.copy(alpha = 0.40f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            MgVectorIcon(icon = MgIconType.WATER_DROP, tint = climaColor, size = 9.5.dp)
                            Text("Hydro", color = climaColor, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (useFarmTime) Color(0xFF8B5CF6).copy(alpha = 0.16f) else wellBg)
                            .border(
                                1.dp,
                                if (useFarmTime) Color(0xFF8B5CF6).copy(alpha = 0.50f) else borderCol,
                                RoundedCornerShape(999.dp)
                            )
                            .clickable { useFarmTime = !useFarmTime }
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        MgVectorIcon(
                            icon = MgIconType.REFRESH,
                            tint = if (useFarmTime) Color(0xFFC4B5FD) else textMuted,
                            size = 9.5.dp
                        )
                        Text(
                            text = if (useFarmTime) "Hora Granja" else "Hora Local",
                            color = if (useFarmTime) Color(0xFFC4B5FD) else textMuted,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (cargandoRango) {
                    Text(
                        text = "$rangoSeleccionado...",
                        color = climaColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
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
                        Text("En vivo", color = greenColor, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            // Fila 2 de cabecera: Badge GPS Clima Ciudad (_grafico.html climaUbicacionBadge)
            val gpsTxt = if (curT != null && curS != null) "$cityDisp: ${curT}°C (${curS}°C)" else "$cityDisp · GPS Clima"
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(wellBg)
                    .border(1.dp, borderCol, RoundedCornerShape(999.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                MgVectorIcon(icon = MgIconType.LOCATION, tint = climaColor, size = 11.dp)
                Text(
                    text = gpsTxt,
                    color = textMain,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 2. Barra de métricas + Selector de tiempo (100% paridad _grafico.html)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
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
                    if (curT != null && curS != null) {
                        ChartStatInline("Clima / Sens:", "${curT}° / ${curS}°C", climaColor, textMuted)
                    } else if (isHydro) {
                        val dCol = when {
                            deltaTAgua == null -> textMuted
                            deltaTAgua <= 10 -> greenColor
                            deltaTAgua <= 13 -> tempColor
                            else -> errColor
                        }
                        ChartStatInline("ΔT Agua:", deltaTAgua?.let { "${it}°C" } ?: "--°C", dCol, textMuted)
                    } else {
                        ChartStatInline("Clima / Sens:", "--° / --°C", climaColor, textMuted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (isHydro && curT != null) {
                            val dCol = when {
                                deltaTAgua == null -> textMuted
                                deltaTAgua <= 10 -> greenColor
                                deltaTAgua <= 13 -> tempColor
                                else -> errColor
                            }
                            ChartStatInline("ΔT:", deltaTAgua?.let { "${it}°C" } ?: "--", dCol, textMuted)
                        }
                        ChartStatInline("Estab:", "$stabilityPct%", greenColor, textMuted)
                    }
                }
            }

            // Toolbar de rangos temporales + LOD + reset si hay zoom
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
                            .background(climaColor.copy(alpha = 0.11f))
                            .border(1.dp, climaColor.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        MgVectorIcon(icon = MgIconType.ZAP, tint = climaColor, size = 10.dp)
                        Text(
                            text = lodBadgeTxt,
                            color = climaColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // 3. Lienzo 100% Full-Bleed de borde izquierdo a borde derecho (padLeft=0f, padRight=0f)
        if (visiblePoints.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(245.dp)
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
                    .height(268.dp)
                    .background(wellBg)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(visiblePoints, minTs, spanTs) {
                            detectTapGestures(
                                onTap = { offset ->
                                    val drawW = size.width.toFloat().coerceAtLeast(10f)
                                    val frac = (offset.x / drawW).coerceIn(0f, 1f)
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
                                    val drawW = size.width.toFloat().coerceAtLeast(10f)
                                    val frac = (offset.x / drawW).coerceIn(0f, 1f)
                                    val targetTs = minTs + (frac * spanTs).toLong()
                                    selectedIndex = nearestIndexByTs(visiblePoints, targetTs)
                                },
                                onHorizontalDrag = { change, _ ->
                                    val drawW = size.width.toFloat().coerceAtLeast(10f)
                                    val frac = (change.position.x / drawW).coerceIn(0f, 1f)
                                    val targetTs = minTs + (frac * spanTs).toLong()
                                    selectedIndex = nearestIndexByTs(visiblePoints, targetTs)
                                }
                            )
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    // Edge-to-edge absoluto: 0f a izquierda y 0f a derecha (etiquetas flotan dentro del lienzo)
                    val padLeft = 0f
                    val padRight = 0f
                    val padTop = with(density) { 14.dp.toPx() }
                    val padBottom = with(density) { 22.dp.toPx() }
                    val drawW = (w - padLeft - padRight).coerceAtLeast(10f)
                    val drawH = (h - padTop - padBottom).coerceAtLeast(10f)

                    val axisTextSizePx = with(density) { 9.0.sp.toPx() }
                    val shadowCol = (if (isLightTheme) Color.White else Color(0xFF0A0C12)).toArgb()
                    val hrLabelPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = hrColor.copy(alpha = 0.92f).toArgb()
                        textAlign = Paint.Align.LEFT
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        setShadowLayer(4f, 0f, 0f, shadowCol)
                    }
                    val tempLabelPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = tempColor.copy(alpha = 0.92f).toArgb()
                        textAlign = Paint.Align.RIGHT
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        setShadowLayer(4f, 0f, 0f, shadowCol)
                    }
                    val xLabelPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = textMuted.toArgb()
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.MONOSPACE
                    }
                    val refPillTextPx = with(density) { 8.3.sp.toPx() }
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
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = if (step == 0) 1.4f else 1.0f,
                            pathEffect = if (step == 0) null else dashEffect
                        )
                    }

                    // Brillo verde vertical en el borde derecho cuando estamos en vivo (edge-live-glow)
                    if (panFraction >= 0.97f) {
                        val glowW = with(density) { 18.dp.toPx() }
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, greenColor.copy(alpha = 0.16f)),
                                startX = w - glowW,
                                endX = w
                            ),
                            topLeft = Offset(w - glowW, padTop),
                            size = Size(glowW, drawH)
                        )
                        drawLine(
                            color = greenColor.copy(alpha = 0.55f),
                            start = Offset(w - 1f, padTop),
                            end = Offset(w - 1f, padTop + drawH),
                            strokeWidth = 2f
                        )
                    }

                    // Barras de errores HW al fondo (full-bleed)
                    if (showErr) {
                        val barW = max(2.5f, (drawW / visiblePoints.size.toFloat()) * 0.45f).coerceAtMost(8f)
                        for (pt in visiblePoints) {
                            if (pt.err <= 0) continue
                            val x = xOf(pt.ts)
                            val barH = ((pt.err.toFloat() / errMax) * (drawH * 0.28f)).coerceAtLeast(3f)
                            drawRoundRect(
                                color = errColor.copy(alpha = 0.62f),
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
                    val strokeTemp = with(density) { 1.65.dp.toPx() }
                    val strokeSub = with(density) { 1.4.dp.toPx() }

                    // Curva Hashrate + gradiente vertical suave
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

                    // Curva Agua Entrada / Ambiente Interno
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

                    // Curva Clima Granja Exterior (°C) - Open-Meteo
                    if (showClima && alignedWeather.size == visiblePoints.size) {
                        val climaPath = buildSmoothTempIndexedPath(visiblePoints, ::xOf, ::yTempOf) { idx ->
                            alignedWeather[idx]?.temp
                        }
                        drawPath(
                            path = climaPath,
                            color = climaColor,
                            style = Stroke(width = strokeSub, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Curva Sensación Térmica Exterior (°C) - NOAA
                    if (showSens && alignedWeather.size == visiblePoints.size) {
                        val sensPath = buildSmoothTempIndexedPath(visiblePoints, ::xOf, ::yTempOf) { idx ->
                            alignedWeather[idx]?.sensacion
                        }
                        drawPath(
                            path = sensPath,
                            color = sensColor,
                            style = Stroke(width = strokeSub, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Etiquetas Y flotantes dentro del borde izquierdo y derecho (estilo Binance/Web Móvil)
                    val insetX = with(density) { 6.dp.toPx() }
                    for (step in 0..gridSteps) {
                        val frac = step / gridSteps.toFloat()
                        val y = padTop + drawH - (frac * drawH)
                        val yBaseline = if (step == 0) y - with(density) { 3.dp.toPx() } else y + (axisTextSizePx * 0.35f)
                        if (showHr) {
                            val valHr = hrScaleMin + (frac * hrRange)
                            val lblHr = if (valHr >= 100.0 || valHr == 0.0) String.format(Locale.US, "%.0f", valHr)
                            else String.format(Locale.US, "%.1f", valHr)
                            drawContext.canvas.nativeCanvas.drawText(lblHr, insetX, yBaseline, hrLabelPaint)
                        }
                        if (showTemp || showTMin || showAmb || showClima || showSens) {
                            val valTemp = (tempScaleMin + (frac * (tempScaleMax - tempScaleMin))).roundToInt()
                            drawContext.canvas.nativeCanvas.drawText("${valTemp}°", w - insetX, yBaseline, tempLabelPaint)
                        }
                    }

                    // Línea horizontal punteada de Promedio TH/s ("Prom 186.2 TH/s")
                    if (showHr && avgHr > 0.0) {
                        val yAvg = yHrOf(avgHr)
                        drawLine(
                            color = Color(0xFF60A5FA).copy(alpha = 0.55f),
                            start = Offset(0f, yAvg),
                            end = Offset(w, yAvg),
                            strokeWidth = 1.3f,
                            pathEffect = dashEffect
                        )
                        val avgLbl = "Prom ${String.format(Locale.US, "%.1f", avgHr)} $unidad"
                        val txtW = refAvgPaint.measureText(avgLbl)
                        val padBoxX = with(density) { 5.dp.toPx() }
                        val boxH = with(density) { 13.dp.toPx() }
                        val boxLeft = with(density) { 36.dp.toPx() }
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

                    // Línea límite térmico (ej. Límite Hydro 70°C o Límite 85°C), sin tapar las etiquetas Y derechas
                    if ((showTemp || showTMin) && corteTemp in 45..105) {
                        val yCrit = yTempOf(corteTemp)
                        drawLine(
                            color = errColor.copy(alpha = 0.45f),
                            start = Offset(0f, yCrit),
                            end = Offset(w, yCrit),
                            strokeWidth = 1.4f,
                            pathEffect = dashEffect
                        )
                        val limLbl = if (isHydro) "Límite Hydro ${corteTemp}°C" else "Límite ${corteTemp}°C"
                        val txtW = refCritPaint.measureText(limLbl)
                        val padBoxX = with(density) { 5.dp.toPx() }
                        val boxH = with(density) { 13.dp.toPx() }
                        val boxRight = w - with(density) { 34.dp.toPx() }
                        val boxTop = (yCrit + with(density) { 3.dp.toPx() }).coerceAtMost(padTop + drawH - boxH - 2f)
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

                    // Eje X inferior (5 marcas temporales de borde a borde)
                    val tickCount = 4
                    val edgeTickMargin = with(density) { 6.dp.toPx() }
                    for (t in 0..tickCount) {
                        val frac = t / tickCount.toFloat()
                        val tsTick = minTs + (frac * spanTs).toLong()
                        val xTick = when (t) {
                            0 -> edgeTickMargin
                            tickCount -> w - edgeTickMargin
                            else -> frac * drawW
                        }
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

                    // Crosshair interactivo para las 7 curvas
                    inspected?.let { pt ->
                        val cx = xOf(pt.ts).coerceIn(0f, w)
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
                        inspectedWeather?.let { ws ->
                            if (showClima) {
                                val cyC = yTempOf(ws.temp)
                                drawCircle(climaColor, radius = 4.2f, center = Offset(cx, cyC))
                                drawCircle(Color.White, radius = 1.8f, center = Offset(cx, cyC))
                            }
                            if (showSens) {
                                val cyS = yTempOf(ws.sensacion)
                                drawCircle(sensColor, radius = 4.2f, center = Offset(cx, cyS))
                                drawCircle(Color.White, radius = 1.8f, center = Offset(cx, cyS))
                            }
                        }
                    }
                }

                // Badge flotante "Ir a Ahora" o "En vivo (HH:mm)" en el borde derecho
                if (zoomFactor > 1.05f && panFraction < 0.97f) {
                    Text(
                        text = "Ir a Ahora ▸",
                        color = greenColor,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 34.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xD90A1220))
                            .border(1.dp, greenColor.copy(alpha = 0.50f), RoundedCornerShape(999.dp))
                            .clickable {
                                panFraction = 1f
                                selectedIndex = null
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                } else {
                    val liveTs = visiblePoints.lastOrNull()?.ts ?: (System.currentTimeMillis() / 1000L)
                    val liveClock = fmtLiveClock.format(Date(liveTs * 1000L))
                    Text(
                        text = "● En vivo ($liveClock)",
                        color = greenColor,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 34.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xBF0A1512))
                            .border(1.dp, greenColor.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                // HUD Flotante Inteligente con todas las series (incl. Clima Granja y Sensación Térmica)
                if (inspected != null) {
                    val normX = ((inspected.ts - minTs).toFloat() / spanTs).coerceIn(0f, 1f)
                    val placeLeft = normX > 0.52f
                    val timeLabel = fmtTime.format(Date(inspected.ts * 1000L))
                    Column(
                        modifier = Modifier
                            .align(if (placeLeft) Alignment.TopStart else Alignment.TopEnd)
                            .padding(
                                top = 8.dp,
                                start = if (placeLeft) 36.dp else 8.dp,
                                end = if (placeLeft) 8.dp else 36.dp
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
                        ChartHudMetricRow(hrColor, "${String.format(Locale.US, "%.2f", inspected.hr)} $unidad", Color(0xFF60A5FA))
                        if (inspected.temp > 5) {
                            ChartHudMetricRow(tempColor, "Temp Máx: ${inspected.temp}°C", tempColor)
                        }
                        inspected.tempMin?.takeIf { it > 10 }?.let { tm ->
                            ChartHudMetricRow(tMinColor, "${if (isHydro) "Salida" else "PCB"}: ${tm}°C", tMinColor)
                        }
                        inspected.amb?.takeIf { it > 0 }?.let { am ->
                            ChartHudMetricRow(ambColor, "${if (isHydro) "Entrada" else "Amb"}: ${am}°C", ambColor)
                        }
                        inspectedWeather?.let { ws ->
                            ChartHudMetricRow(climaColor, "Clima: ${ws.temp}°C", climaColor)
                            ChartHudMetricRow(sensColor, "Sensación: ${ws.sensacion}°C", sensColor)
                        }
                        if (inspected.err > 0) {
                            ChartHudMetricRow(errColor, "HW Err: ${inspected.err}", errColor)
                        }
                    }
                }
            }
        }

        // 4. Leyendas completas en grilla responsiva de 2 columnas (7 píldoras sin recortes)
        val legendItems = buildList {
            add(ChartLegendItem("Hashrate ($unidad)", showHr, hrColor) { showHr = !showHr })
            add(ChartLegendItem("Temp Máx °C", showTemp, tempColor) { showTemp = !showTemp })
            if (hasTMinData || isHydro) {
                add(ChartLegendItem(if (isHydro) "Agua Salida °C" else "Temp Mín (PCB) °C", showTMin, tMinColor) { showTMin = !showTMin })
            }
            if (hasAmbData || isHydro) {
                add(ChartLegendItem(if (isHydro) "Agua Entrada °C" else "Entrada/Amb °C", showAmb, ambColor) { showAmb = !showAmb })
            }
            add(ChartLegendItem("Clima Granja °C", showClima, climaColor) { showClima = !showClima })
            add(ChartLegendItem("Sensación Térmica °C", showSens, sensColor) { showSens = !showSens })
            add(ChartLegendItem("Errores HW", showErr, errColor) { showErr = !showErr })
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(wellSoftBg)
                .border(1.dp, borderCol)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            legendItems.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pair.forEach { item ->
                        ChartLegendPill(
                            title = item.title,
                            active = item.active,
                            accent = item.accent,
                            wellSoftBg = wellBg,
                            borderCol = borderCol,
                            muted = textMuted,
                            modifier = Modifier.weight(1f),
                            onClick = item.onToggle
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartHudMetricRow(dotColor: Color, label: String, textColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor))
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace
        )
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

private fun buildSmoothTempIndexedPath(
    points: List<GrafPunto>,
    xOf: (Long) -> Float,
    yTempOf: (Int) -> Float,
    selector: (Int) -> Int?
): Path {
    val path = Path()
    var prevX = 0f
    var prevY = 0f
    var segOpen = false
    for (idx in points.indices) {
        val valT = selector(idx)
        if (valT == null) {
            segOpen = false
            continue
        }
        val x = xOf(points[idx].ts)
        val y = yTempOf(valT)
        if (!segOpen) {
            path.moveTo(x, y)
            segOpen = true
        } else {
            val midX = (prevX + x) * 0.5f
            path.cubicTo(midX, prevY, midX, y, x, y)
        }
        prevX = x
        prevY = y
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
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
            overflow = TextOverflow.Ellipsis
        )
    }
}
