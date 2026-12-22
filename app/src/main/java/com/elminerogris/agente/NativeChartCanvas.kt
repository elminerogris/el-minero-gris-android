package com.elminerogris.agente

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Paint
import android.graphics.Typeface
import android.location.Location
import android.location.LocationManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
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

private data class GeoSearchResult(
    val name: String,
    val admin1: String,
    val country: String,
    val lat: Double,
    val lon: Double
)

private data class ChartLegendItem(
    val title: String,
    val active: Boolean,
    val accent: Color,
    val icon: MgIconType,
    val tip: InfoTipData,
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

private suspend fun searchCitiesOpenMeteo(query: String): List<GeoSearchResult> = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
        val qEnc = URLEncoder.encode(query.trim(), "UTF-8")
        val urlStr = "https://geocoding-api.open-meteo.com/v1/search?name=$qEnc&count=6&language=es&format=json"
        conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 6000
        }
        if (conn.responseCode !in 200..299) return@withContext emptyList()
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    GeoSearchResult(
                        name = o.optString("name", ""),
                        admin1 = o.optString("admin1", ""),
                        country = o.optString("country", ""),
                        lat = o.optDouble("latitude", 0.0),
                        lon = o.optDouble("longitude", 0.0)
                    )
                )
            }
        }
    } catch (_: Exception) {
        emptyList()
    } finally {
        try { conn?.disconnect() } catch (_: Exception) {}
    }
}

private suspend fun reverseGeocodeCity(lat: Double, lon: Double): Pair<String, String>? = withContext(Dispatchers.IO) {
    var conn: HttpURLConnection? = null
    try {
        val latF = String.format(Locale.US, "%.5f", lat)
        val lonF = String.format(Locale.US, "%.5f", lon)
        val urlStr = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$latF&lon=$lonF&accept-language=es"
        conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 6000
            setRequestProperty("User-Agent", "MinerGris-Android/1.0")
        }
        if (conn.responseCode !in 200..299) return@withContext null
        val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val addr = root.optJSONObject("address") ?: return@withContext null
        val city = addr.optString("city", "").ifEmpty {
            addr.optString("town", "").ifEmpty {
                addr.optString("village", "").ifEmpty {
                    addr.optString("state", "")
                }
            }
        }
        val country = addr.optString("country", "")
        if (city.isNotEmpty()) city to country else null
    } catch (_: Exception) {
        null
    } finally {
        try { conn?.disconnect() } catch (_: Exception) {}
    }
}

private fun readPhoneBestLocation(ctx: Context): Pair<Double, Double>? {
    val fineOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarseOk = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fineOk && !coarseOk) return null
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    var best: Location? = null
    for (prov in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)) {
        try {
            val loc = lm.getLastKnownLocation(prov) ?: continue
            if (abs(loc.latitude) < 0.001 && abs(loc.longitude) < 0.001) continue
            if (best == null || loc.accuracy < best.accuracy) best = loc
        } catch (_: Exception) {}
    }
    return best?.let { it.latitude to it.longitude }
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

@OptIn(ExperimentalFoundationApi::class)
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
    apiKey: String = "",
    minerIp: String = "",
    farmId: String = "",
    agentId: String = "",
    liveCadenas: List<CadenaInfo> = emptyList(),
    stepSec: Int = 180,
    reloadKey: Int = 0,
    onGpsSaved: (lat: Double, lon: Double, city: String) -> Unit = { _, _, _ -> },
    onShowToast: (String) -> Unit = {},
    onRangeSelected: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = paletteFor(isLightTheme)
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
    var showGpsDialog by remember { mutableStateOf(false) }
    var activeChartTip by remember { mutableStateOf<InfoTipData?>(null) }

    var localLat by remember(farmLat) { mutableStateOf(farmLat) }
    var localLon by remember(farmLon) { mutableStateOf(farmLon) }
    var localCity by remember(farmCity) { mutableStateOf(farmCity) }

    var weatherState by remember(localLat, localLon) { mutableStateOf<FarmWeatherState?>(null) }
    LaunchedEffect(localLat, localLon) {
        val w = fetchOpenMeteoWeather(localLat, localLon)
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
    val cityDisp = localCity.ifEmpty { "Santa Cruz de la Sierra" }
    val density = LocalDensity.current

    if (showGuideDialog) {
        AlertDialog(
            onDismissRequest = { showGuideDialog = false },
            containerColor = cardBg,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MgVectorIcon(icon = MgIconType.LINE_CHART, tint = climaColor, size = 17.dp)
                    Text("Cómo leer el gráfico", color = textMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• Línea Azul: Potencia del minero ($unidad). Línea Amarilla: Calor de los chips.", color = textMuted, fontSize = 12.sp)
                    if (isHydro) {
                        Text("• Naranja / Verde: Agua Salida vs. Agua Entrada. Si ΔT supera 12°C, revisa bomba o aire.", color = textMuted, fontSize = 12.sp)
                    } else {
                        Text("• Barras Rojas: Errores HW por intervalo.", color = textMuted, fontSize = 12.sp)
                    }
                    Text("• Zoom: Pellizca con 2 dedos o usa +/- y desliza horizontalmente.", color = textMuted, fontSize = 12.sp)
                    Text("• Toca cualquier métrica (Prom, Chips/Salida, ΔT, Clima, Estabilidad) para ver su explicación; mantén presionada una píldora para ver detalle de esa curva.", color = textMuted, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showGuideDialog = false }) {
                    Text("Entendido", color = climaColor, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    activeChartTip?.let { tip ->
        SmartInfoTooltipDialog(tip = tip, palette = palette) { activeChartTip = null }
    }

    if (showGpsDialog) {
        FarmLocationModalDialog(
            initialCity = cityDisp,
            initialLat = localLat,
            initialLon = localLon,
            palette = palette,
            context = ctx,
            apiKey = apiKey,
            minerIp = minerIp,
            farmId = farmId,
            agentId = agentId,
            onDismiss = { showGpsDialog = false },
            onSaved = { newLat, newLon, newCity, msg ->
                localLat = newLat
                localLon = newLon
                localCity = newCity
                showGpsDialog = false
                onGpsSaved(newLat, newLon, newCity)
                onShowToast(msg)
            },
            onError = { onShowToast(it) }
        )
    }

    // Card Full-Bleed de borde a borde (paridad 100% con .chart-main-card móvil)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(cardBg)
            .border(1.dp, borderCol, RoundedCornerShape(0.dp))
    ) {
        // 1. Cabecera idéntica a _grafico.html móvil:
        // Fila 1: Telemetría e Historial | [Modo Hydro] [Hora Granja] (SIN 'En vivo')
        // Fila 2: Botón GPS clickable -> [📍 Ciudad: 30°C (36°C)  [Editar GPS ✎]]
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(wellSoftBg)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showGuideDialog = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = if (cargandoRango) "Telemetría ($rangoSeleccionado...)" else "Telemetría e Historial",
                        color = textMain,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isHydro) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xFF0EA5E9).copy(alpha = 0.14f))
                                .border(1.dp, climaColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                .clickable {
                                    activeChartTip = InfoTipData(
                                        titulo = "💧 Refrigeración Líquida (Modo Hydro)",
                                        desc = "Visualización adaptada para mineros enfriados por agua: monitorea chips, Agua de Salida (Outlet), Agua de Entrada (Inlet) y ΔT térmico.",
                                        rango = "Saludable: Chips < 62°C | Salida < 60°C | ΔT ≤ 10°C"
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Modo Hydro",
                                color = climaColor,
                                fontSize = 9.8.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (useFarmTime) Color(0xFF8B5CF6).copy(alpha = 0.18f) else wellBg)
                            .border(
                                1.dp,
                                if (useFarmTime) Color(0xFF8B5CF6).copy(alpha = 0.55f) else borderCol,
                                RoundedCornerShape(999.dp)
                            )
                            .clickable { useFarmTime = !useFarmTime }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MgVectorIcon(
                            icon = MgIconType.CLOCK,
                            tint = if (useFarmTime) Color(0xFFC4B5FD) else textMuted,
                            size = 10.dp
                        )
                        Text(
                            text = if (useFarmTime) "Hora Granja" else "Hora Local",
                            color = if (useFarmTime) Color(0xFFC4B5FD) else textMuted,
                            fontSize = 9.8.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Botón GPS idéntico a .farm-gps-btn en _grafico.html móvil
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(wellBg)
                    .border(1.dp, borderCol, RoundedCornerShape(999.dp))
                    .clickable { showGpsDialog = true }
                    .padding(start = 9.dp, end = 4.dp, top = 3.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                MgVectorIcon(icon = MgIconType.LOCATION, tint = climaColor, size = 12.dp)
                Text(
                    text = "$cityDisp:",
                    color = textMain,
                    fontSize = 10.8.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (curT != null) "${curT}°C" else "--°C",
                    color = climaColor,
                    fontSize = 10.8.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                if (curS != null) {
                    Text(
                        text = "(${curS}°C)",
                        color = sensColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(hrColor.copy(alpha = 0.16f))
                        .border(1.dp, climaColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 2.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Editar GPS",
                        color = climaColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    MgVectorIcon(icon = MgIconType.EDIT, tint = climaColor, size = 10.dp)
                }
            }
        }

        // 2. Barra de métricas + Píldoras 1 sola fila con 3 flechas parpadeantes + Filtros a la derecha
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Stats Bar en 1 SOLA FILA deslizable + 3 flechas mirando a la izquierda (3ra->2da->1ra) que desaparecen al recorrer
            val statsScrollState = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(wellBg)
                    .border(1.dp, borderCol, RoundedCornerShape(8.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(statsScrollState)
                        .padding(start = 10.dp, end = 34.dp, top = 7.dp, bottom = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartStatInline(
                        label = "Prom:",
                        value = "${String.format(Locale.US, "%.2f", avgHr)} $unidad",
                        valueColor = hrColor,
                        mutedColor = textMuted,
                        onClick = {
                            activeChartTip = InfoTipData(
                                titulo = "⚡ Promedio de Potencia",
                                desc = "Velocidad media real a la que trabajó el minero en el periodo visible (sin contar momentos apagados). Se marca con la línea azul punteada.",
                                rango = "Ideal: mantenerse cerca de la potencia de fábrica del equipo"
                            )
                        }
                    )
                    val tPairVal = if (isHydro && peakTMin != null) "${peakTemp}°/${peakTMin}°C" else "${peakTemp}°/${minTemp}°C"
                    val tPairLbl = if (isHydro && peakTMin != null) "Chips/Salida:" else "Temp Máx/Mín:"
                    ChartStatInline(
                        label = tPairLbl,
                        value = tPairVal,
                        valueColor = if (peakTemp >= corteTemp) errColor else tempColor,
                        mutedColor = textMuted,
                        onClick = {
                            activeChartTip = InfoTipData(
                                titulo = if (isHydro) "💧 Calor Máximo y Agua Salida" else "🌡️ Calor Máximo y Mínimo",
                                desc = if (isHydro) "Muestra el pico de temperatura en chips y el máximo de agua de salida registrado en el periodo."
                                else "Muestra la temperatura más caliente que alcanzaron los chips y la más fresca registrada en las placas durante este periodo.",
                                rango = if (isHydro) "Saludable Hydro: < 62°C | Protección térmica: ~${corteTemp}°C"
                                else "Saludable: 60°C a 75°C | Corte automático: ${corteTemp}°C"
                            )
                        }
                    )
                    if (isHydro) {
                        val dCol = when {
                            deltaTAgua == null -> textMuted
                            deltaTAgua <= 10 -> greenColor
                            deltaTAgua <= 13 -> tempColor
                            else -> errColor
                        }
                        ChartStatInline(
                            label = "ΔT Agua:",
                            value = deltaTAgua?.let { "${it}°C" } ?: "--°C",
                            valueColor = dCol,
                            mutedColor = textMuted,
                            onClick = {
                                activeChartTip = InfoTipData(
                                    titulo = "💧 ΔT del Agua (Salida − Entrada)",
                                    desc = "Diferencia entre el agua caliente que sale del minero y el agua fría que entra. Mide qué tan bien retira el calor el circuito líquido.",
                                    rango = (if (deltaTAgua != null) "Estado actual: ${deltaTAgua}°C • " else "") + "Óptimo: 6°C a 10°C | Alerta: > 12°C (revisar bomba o purgar aire)"
                                )
                            }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                activeChartTip = InfoTipData(
                                    titulo = "🌤️ Clima Exterior y Sensación Térmica",
                                    desc = "Temperatura ambiente exterior y sensación térmica por humedad actuales en $cityDisp.",
                                    rango = "Se actualiza según la ubicación elegida en 'Editar GPS' arriba"
                                )
                            }
                            .padding(horizontal = 2.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("Clima Granja / Sensación:", color = textMuted, fontSize = 9.8.sp, maxLines = 1, softWrap = false)
                        Text(
                            text = if (curT != null) "${curT}°C" else "--°",
                            color = climaColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            softWrap = false
                        )
                        Text("/", color = textMuted, fontSize = 9.8.sp)
                        Text(
                            text = if (curS != null) "${curS}°C" else "--°C",
                            color = sensColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            softWrap = false
                        )
                    }
                    ChartStatInline(
                        label = "Estabilidad:",
                        value = "$stabilityPct%",
                        valueColor = greenColor,
                        mutedColor = textMuted,
                        onClick = {
                            activeChartTip = InfoTipData(
                                titulo = "🟢 Estabilidad (Tiempo Activo)",
                                desc = "Porcentaje del tiempo que el minero estuvo trabajando sin cortes ni caídas en este rango.",
                                rango = "Excelente: > 99% | Si baja, revisa luz o internet"
                            )
                        }
                    )
                }

                BlinkingLeftChevrons(
                    scrollState = statsScrollState,
                    reloadKey = reloadKey,
                    fadeBg = wellBg,
                    tint = climaColor,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

            // Leyendas idénticas a la web en 1 SOLA FILA deslizable + 3 flechas mirando a la izquierda (3ra->2da->1ra)
            val legendItems = buildList {
                add(
                    ChartLegendItem(
                        title = "Hashrate ($unidad)",
                        active = showHr,
                        accent = hrColor,
                        icon = MgIconType.ACTIVITY,
                        tip = InfoTipData(
                            titulo = "Hashrate (Potencia de Minado)",
                            desc = "Fuerza con la que trabaja tu minero. Mientras más alta y pareja sea la línea azul, más estable está produciendo.",
                            rango = "Bueno: línea recta cerca del promedio | Malo: caídas a 0",
                            accion = "Toca la píldora para ocultar/mostrar; mantén presionado para info"
                        )
                    ) { showHr = !showHr }
                )
                add(
                    ChartLegendItem(
                        title = "Temp Máx °C",
                        active = showTemp,
                        accent = tempColor,
                        icon = MgIconType.THERMO,
                        tip = InfoTipData(
                            titulo = "Temperatura Máxima (Chips)",
                            desc = "Muestra qué tan calientes están los chips internos del equipo. Es el dato más importante para cuidar su vida útil.",
                            rango = if (isHydro) "< 62°C Normal | 62–69°C Calor | Corte Hydro: ~${corteTemp}°C"
                            else "< 75°C Normal | 75–${corteTemp - 1}°C Calor | Corte: ${corteTemp}°C"
                        )
                    ) { showTemp = !showTemp }
                )
                if (hasTMinData || isHydro) {
                    add(
                        ChartLegendItem(
                            title = if (isHydro) "Agua Salida °C" else "Temp Mín (PCB) °C",
                            active = showTMin,
                            accent = tMinColor,
                            icon = MgIconType.WATER_DROP,
                            tip = if (isHydro) InfoTipData(
                                titulo = "Agua Salida (Outlet)",
                                desc = "Temperatura del refrigerante al salir de las placas hash. Si supera los 70°C el firmware Hydro detiene el minado por seguridad.",
                                rango = "Ideal: < 60°C | ΔT sano vs Entrada: 5°C a 10°C"
                            ) else InfoTipData(
                                titulo = "Temperatura Mínima (Entrada de Placa)",
                                desc = "Temperatura en la parte más fresca de la placa. Compararla con la máxima indica si el aire circula bien.",
                                rango = "Ideal: 10°C a 18°C por debajo de la Temp Máx"
                            )
                        ) { showTMin = !showTMin }
                    )
                }
                if (hasAmbData || isHydro) {
                    add(
                        ChartLegendItem(
                            title = if (isHydro) "Agua Entrada °C" else "Entrada/Amb °C",
                            active = showAmb,
                            accent = ambColor,
                            icon = MgIconType.WATER_DROP,
                            tip = if (isHydro) InfoTipData(
                                titulo = "Agua Entrada (Inlet)",
                                desc = "Temperatura del agua que entra al minero desde el radiador o intercambiador. Si baja de 20°C evita condensación deteniendo arranque.",
                                rango = "Rango seguro Hydro: 20°C a 40°C (Ideal: 25°C–35°C)"
                            ) else InfoTipData(
                                titulo = "Aire de Entrada (Ambiente)",
                                desc = "Temperatura del aire que absorbe el minero por los ventiladores frontales.",
                                rango = "Recomendado en sala: 15°C a 35°C"
                            )
                        ) { showAmb = !showAmb }
                    )
                }
                add(
                    ChartLegendItem(
                        title = "Clima Granja °C",
                        active = showClima,
                        accent = climaColor,
                        icon = MgIconType.CLOUD_SUN,
                        tip = InfoTipData(
                            titulo = "Clima Exterior de la Granja",
                            desc = "Temperatura real afuera en $cityDisp. Te ayuda a ver si el equipo se calentó por el clima del día o por un fallo propio.",
                            rango = "Usa 'Editar GPS' arriba si deseas cambiar la ubicación"
                        )
                    ) { showClima = !showClima }
                )
                add(
                    ChartLegendItem(
                        title = "Sensación Térmica °C",
                        active = showSens,
                        accent = sensColor,
                        icon = MgIconType.THERMO,
                        tip = InfoTipData(
                            titulo = "Sensación Térmica Exterior",
                            desc = "Combina calor, viento y humedad en $cityDisp. Cuando hay mucha humedad cuesta más disipar calor.",
                            rango = "Atención en días muy húmedos: ≥ 36°C"
                        )
                    ) { showSens = !showSens }
                )
                add(
                    ChartLegendItem(
                        title = "Errores HW",
                        active = showErr,
                        accent = errColor,
                        icon = MgIconType.ALERT_TRIANGLE,
                        tip = InfoTipData(
                            titulo = "Errores de Hardware (Barras Rojas)",
                            desc = "Pequeños fallos de cálculo que descarta el equipo. Pocos es normal; barras altas seguidas indican calor o placa a revisar.",
                            rango = "Normal: 0 a 5 /min | Revisar: > 30 /min"
                        )
                    ) { showErr = !showErr }
                )
            }

            val legendScrollState = rememberScrollState()
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(legendScrollState)
                        .padding(end = 34.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    legendItems.forEach { item ->
                        WebStyleLegendPill(
                            item = item,
                            wellSoftBg = wellSoftBg,
                            borderCol = borderCol,
                            textMain = textMain,
                            muted = textMuted,
                            onLongPress = { activeChartTip = item.tip }
                        )
                    }
                }

                BlinkingLeftChevrons(
                    scrollState = legendScrollState,
                    reloadKey = reloadKey,
                    fadeBg = cardBg,
                    tint = climaColor,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }

            // Toolbar alineada a la DERECHA: [100% ↺] [- +] [⚡ 3m] | [1h] [6h] [24h] [7d] [30d]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(wellBg)
                        .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (zoomFactor > 1.05f) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(hrColor.copy(alpha = 0.18f))
                                .border(1.dp, hrColor.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                                .clickable {
                                    zoomFactor = 1f
                                    panFraction = 1f
                                    selectedIndex = null
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "100%",
                                color = Color(0xFF60A5FA),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    // Botones rápidos de Zoom (- / +) además del pinch-to-zoom en el lienzo
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(wellSoftBg)
                            .border(1.dp, borderCol, RoundedCornerShape(5.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "−",
                            color = if (zoomFactor > 1.05f) textMain else textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable {
                                    zoomFactor = (zoomFactor / 1.5f).coerceIn(1f, 8f)
                                    if (zoomFactor <= 1.02f) {
                                        zoomFactor = 1f
                                        panFraction = 1f
                                    }
                                    selectedIndex = null
                                }
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                        Box(modifier = Modifier.width(1.dp).height(13.dp).background(borderCol))
                        Text(
                            text = "+",
                            color = if (zoomFactor < 7.8f) climaColor else textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable {
                                    zoomFactor = (zoomFactor * 1.5f).coerceIn(1f, 8f)
                                    selectedIndex = null
                                }
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(climaColor.copy(alpha = 0.11f))
                            .border(1.dp, climaColor.copy(alpha = 0.28f), RoundedCornerShape(5.dp))
                            .clickable {
                                activeChartTip = InfoTipData(
                                    titulo = "⚡ Nivel de Detalle del Gráfico",
                                    desc = "Indica cada cuántos minutos se agrupa cada punto para que el gráfico sea rápido y limpio. Al hacer zoom muestra detalle más fino.",
                                    rango = "Pellizca o toca + para acercar cualquier momento"
                                )
                            }
                            .padding(horizontal = 5.dp, vertical = 3.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        MgVectorIcon(icon = MgIconType.ZAP, tint = climaColor, size = 9.5.dp)
                        Text(
                            text = lodBadgeTxt,
                            color = climaColor,
                            fontSize = 9.8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Box(modifier = Modifier.width(1.dp).height(15.dp).background(borderCol))

                    listOf("1h", "6h", "24h", "7d", "30d").forEach { r ->
                        val active = r == rangoSeleccionado
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (active) hrColor.copy(alpha = 0.22f) else Color.Transparent)
                                .then(
                                    if (active) Modifier.border(1.dp, hrColor, RoundedCornerShape(5.dp))
                                    else Modifier
                                )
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
        }

        // 3. Lienzo 100% Full-Bleed de borde izquierdo a borde derecho con Zoom Pinch + Pan + Doble toque + Crosshair
        if (visiblePoints.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(255.dp)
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

            // Estados actualizados para lectura limpia dentro de awaitEachGesture
            val currentVisiblePoints by rememberUpdatedState(visiblePoints)
            val currentMinTs by rememberUpdatedState(minTs)
            val currentSpanTs by rememberUpdatedState(spanTs)
            val currentZoom by rememberUpdatedState(zoomFactor)
            val currentPan by rememberUpdatedState(panFraction)

            var lastTapTimeMs by remember { mutableStateOf(0L) }
            var lastTapX by remember { mutableStateOf(0f) }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .background(wellBg)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            val touchSlopPx = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val firstDown = awaitFirstDown(requireUnconsumed = false)
                                val downX = firstDown.position.x
                                val downY = firstDown.position.y
                                var maxPointers = 1
                                var totalDragX = 0f
                                var totalDragY = 0f
                                var movedPastSlop = false

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val activeChanges = event.changes.filter { it.pressed }
                                    if (activeChanges.isEmpty()) break
                                    if (activeChanges.size > maxPointers) maxPointers = activeChanges.size

                                    if (activeChanges.size >= 2) {
                                        movedPastSlop = true
                                        val zoomDelta = event.calculateZoom()
                                        val panDelta = event.calculatePan()
                                        val centroid = event.calculateCentroid(useCurrent = false)
                                        val widthF = size.width.toFloat().coerceAtLeast(10f)

                                        if (abs(zoomDelta - 1f) > 0.004f || abs(panDelta.x) > 0.5f) {
                                            val oldZ = currentZoom
                                            val newZ = (oldZ * zoomDelta).coerceIn(1f, 8f)
                                            val cFrac = if (centroid.x.isFinite()) (centroid.x / widthF).coerceIn(0f, 1f) else 0.5f
                                            var nextPan = currentPan
                                            if (newZ > 1.02f) {
                                                // Mantener anclado el centro del pellizco + desplazamiento horizontal
                                                val panShiftFromDrag = -(panDelta.x / (widthF * newZ))
                                                val anchorShift = if (oldZ > 1f) (cFrac - 0.5f) * ((1f / oldZ) - (1f / newZ)) else (cFrac - 0.5f) * 0.25f
                                                nextPan = (nextPan + panShiftFromDrag + anchorShift).coerceIn(0f, 1f)
                                            } else {
                                                nextPan = 1f
                                            }
                                            zoomFactor = if (newZ <= 1.03f) 1f else newZ
                                            panFraction = nextPan
                                            selectedIndex = null
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    } else {
                                        val ch = activeChanges[0]
                                        val dx = ch.position.x - ch.previousPosition.x
                                        val dy = ch.position.y - ch.previousPosition.y
                                        totalDragX += dx
                                        totalDragY += dy
                                        if (abs(totalDragX) > touchSlopPx || abs(totalDragY) > touchSlopPx) {
                                            movedPastSlop = true
                                        }
                                        if (movedPastSlop && abs(totalDragX) > abs(totalDragY) * 0.8f) {
                                            val widthF = size.width.toFloat().coerceAtLeast(10f)
                                            if (currentZoom > 1.05f) {
                                                // Con zoom activo: arrastrar 1 dedo hace paneo suave izquierda/derecha
                                                val shift = -(dx / (widthF * currentZoom)) * 1.35f
                                                panFraction = (currentPan + shift).coerceIn(0f, 1f)
                                                selectedIndex = null
                                            } else {
                                                // Sin zoom: arrastrar mueve el crosshair interactivo
                                                val frac = (ch.position.x / widthF).coerceIn(0f, 1f)
                                                val pts = currentVisiblePoints
                                                if (pts.size >= 2) {
                                                    val targetTs = currentMinTs + (frac * currentSpanTs).toLong()
                                                    selectedIndex = nearestIndexByTs(pts, targetTs)
                                                }
                                            }
                                            ch.consume()
                                        }
                                    }
                                }

                                // Si fue un toque rápido (sin pinch ni arrastre)
                                if (!movedPastSlop && maxPointers == 1) {
                                    val nowMs = System.currentTimeMillis()
                                    val widthF = size.width.toFloat().coerceAtLeast(10f)
                                    val isDoubleTap = (nowMs - lastTapTimeMs) < 300L && abs(downX - lastTapX) < with(density) { 42.dp.toPx() }
                                    if (isDoubleTap) {
                                        if (currentZoom > 1.05f) {
                                            zoomFactor = 1f
                                            panFraction = 1f
                                        } else {
                                            zoomFactor = 2.8f
                                            panFraction = (downX / widthF).coerceIn(0f, 1f)
                                        }
                                        selectedIndex = null
                                        lastTapTimeMs = 0L
                                    } else {
                                        lastTapTimeMs = nowMs
                                        lastTapX = downX
                                        val pts = currentVisiblePoints
                                        if (pts.size >= 2) {
                                            val frac = (downX / widthF).coerceIn(0f, 1f)
                                            val targetTs = currentMinTs + (frac * currentSpanTs).toLong()
                                            val hit = nearestIndexByTs(pts, targetTs)
                                            selectedIndex = if (selectedIndex == hit) null else hit
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val padTop = with(density) { 14.dp.toPx() }
                    val padBottom = with(density) { 22.dp.toPx() }
                    val drawW = w.coerceAtLeast(10f)
                    val drawH = (h - padTop - padBottom).coerceAtLeast(10f)

                    val axisTextSizePx = with(density) { 9.2.sp.toPx() }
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

                    fun xOf(ts: Long): Float = ((ts - minTs).toFloat() / spanTs).coerceIn(0f, 1f) * drawW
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

                    // Brillo verde vertical en el borde derecho en tiempo real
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

                    // Barras de errores HW al fondo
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

                    // Etiquetas Y flotantes dentro del borde izquierdo y derecho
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

                    // Línea Promedio TH/s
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

                    // Línea límite térmico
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

                // Pill "Ir a Ahora" cuando hay zoom y no estamos al final (igual que _grafico.html)
                if (zoomFactor > 1.05f && panFraction < 0.97f) {
                    Text(
                        text = "Ir a Ahora ▸",
                        color = greenColor,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 26.dp, end = 10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xE60A1220))
                            .border(1.dp, greenColor.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                            .clickable {
                                panFraction = 1f
                                selectedIndex = null
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                // Badge discreto "En vivo (hora)" solo dentro del lienzo cuando está al borde derecho
                if (zoomFactor > 1.05f && panFraction <= 0.02f) {
                    Text(
                        text = "◂ Inicio del periodo",
                        color = climaColor,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(top = 6.dp, start = 34.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xCC0A1220))
                            .border(1.dp, climaColor.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                } else if (panFraction >= 0.97f) {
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

                // HUD Flotante Inteligente con Placas 0..3, ΔT y Errores HW/s (paridad total _grafico.html)
                if (inspected != null) {
                    val normX = ((inspected.ts - minTs).toFloat() / spanTs).coerceIn(0f, 1f)
                    val placeLeft = normX > 0.52f
                    val timeLabel = fmtTime.format(Date(inspected.ts * 1000L))
                    val cadsTooltip = remember(inspected, liveCadenas, selectedIndex, visiblePoints.size) {
                        if (inspected.placas.isNotEmpty()) {
                            inspected.placas
                        } else if (liveCadenas.isNotEmpty() && (selectedIndex == visiblePoints.lastIndex || inspected.hr > 0.0 || inspected.temp > 5)) {
                            liveCadenas.map { PlacaTempPoint(it.id, it.tempChip, it.tempPcb) }
                        } else emptyList()
                    }
                    val hasValidCadsTooltip = remember(cadsTooltip) {
                        cadsTooltip.any { it.tempChip in 1..149 || it.tempSec in 1..149 }
                    }
                    val dtAir = if (!isHydro && inspected.temp > 0) {
                        val refA = inspected.amb ?: inspectedWeather?.temp
                        if (refA != null && refA > -20) inspected.temp - refA else null
                    } else null
                    Column(
                        modifier = Modifier
                            .align(if (placeLeft) Alignment.TopStart else Alignment.TopEnd)
                            .padding(
                                top = 8.dp,
                                start = if (placeLeft) 36.dp else 8.dp,
                                end = if (placeLeft) 8.dp else 36.dp
                            )
                            .widthIn(max = 228.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isLightTheme) Color(0xF5FFFFFF) else Color(0xED0B0E17))
                            .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                            .clickable { selectedIndex = null }
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = timeLabel,
                                color = textMain,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            if (dtAir != null) {
                                Text(
                                    text = "ΔT ${if (dtAir >= 0) "+" else ""}${dtAir}°C",
                                    color = textMuted,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                        if (inspected.hr <= 0.0) {
                            ChartHudMetricRow(errColor, "Hashrate: 0 $unidad (Detenido)", errColor)
                            if (inspected.temp > 5) {
                                ChartHudMetricRow(tempColor, "Temp Máx: ${inspected.temp}°C", tempColor)
                            }
                            if (hasValidCadsTooltip && (inspected.temp > 5 || selectedIndex == visiblePoints.lastIndex)) {
                                cadsTooltip.forEach { pl ->
                                    val tcTxt = if (pl.tempChip in 1..149) "${pl.tempChip}°C" else "--"
                                    val tpTxt = if (pl.tempSec in 1..149) "${pl.tempSec}°C" else "--"
                                    if (tcTxt != "--" || tpTxt != "--") {
                                        val secLbl = if (isHydro) "Salida" else "PCB"
                                        Text(
                                            text = "Placa ${pl.id}: $tcTxt | $secLbl: $tpTxt",
                                            color = textMuted,
                                            fontSize = 8.8.sp,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(start = 11.dp)
                                        )
                                    }
                                }
                            }
                            inspectedWeather?.let { ws ->
                                if (showSens) ChartHudMetricRow(sensColor, "Sensación: ${ws.sensacion}°C", sensColor)
                                if (showClima) ChartHudMetricRow(climaColor, "Clima: ${ws.temp}°C", climaColor)
                            }
                            Text(
                                text = "⚠️ Encendido sin minar",
                                color = errColor,
                                fontSize = 9.2.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(errColor.copy(alpha = 0.16f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        } else {
                            ChartHudMetricRow(hrColor, "${String.format(Locale.US, "%.2f", inspected.hr)} $unidad", Color(0xFF60A5FA))
                            if (inspected.temp > 5 || hasValidCadsTooltip) {
                                if (inspected.temp > 5) {
                                    ChartHudMetricRow(tempColor, "Temp Máx: ${inspected.temp}°C", tempColor)
                                }
                                cadsTooltip.forEach { pl ->
                                    val tcTxt = if (pl.tempChip in 1..149) "${pl.tempChip}°C" else "--"
                                    val tpTxt = if (pl.tempSec in 1..149) "${pl.tempSec}°C" else "--"
                                    if (tcTxt != "--" || tpTxt != "--") {
                                        val secLbl = if (isHydro) "Salida" else "PCB"
                                        Text(
                                            text = "Placa ${pl.id}: $tcTxt | $secLbl: $tpTxt",
                                            color = textMuted,
                                            fontSize = 8.8.sp,
                                            fontFamily = FontFamily.Monospace,
                                            modifier = Modifier.padding(start = 11.dp)
                                        )
                                    }
                                }
                            }
                            inspected.tempMin?.takeIf { it > 10 }?.let { tm ->
                                ChartHudMetricRow(tMinColor, "${if (isHydro) "Agua Salida" else "Temp Mín (PCB)"}: ${tm}°C", tMinColor)
                            }
                            inspected.amb?.takeIf { it > 0 }?.let { am ->
                                ChartHudMetricRow(ambColor, "${if (isHydro) "Agua Entrada" else "Entrada/Amb"}: ${am}°C", ambColor)
                            }
                            inspectedWeather?.let { ws ->
                                if (showSens) ChartHudMetricRow(sensColor, "Sensación: ${ws.sensacion}°C", sensColor)
                                if (showClima) ChartHudMetricRow(climaColor, "Clima: ${ws.temp}°C", climaColor)
                            }
                            val perSec = if (stepSec > 0) String.format(Locale.US, "%.2f", inspected.err.toDouble() / stepSec.toDouble()) else "0.00"
                            ChartHudMetricRow(errColor, "Errores HW: ${inspected.err} ($perSec/s)", errColor)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WebStyleLegendPill(
    item: ChartLegendItem,
    wellSoftBg: Color,
    borderCol: Color,
    textMain: Color,
    muted: Color,
    onLongPress: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (item.active) wellSoftBg else wellSoftBg.copy(alpha = 0.55f))
            .border(
                1.dp,
                if (item.active) borderCol else borderCol.copy(alpha = 0.45f),
                RoundedCornerShape(9.dp)
            )
            .combinedClickable(
                onClick = { item.onToggle() },
                onLongClick = onLongPress
            )
            .padding(start = 5.dp, end = 9.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (item.active) item.accent.copy(alpha = 0.14f) else muted.copy(alpha = 0.10f))
                .border(
                    1.dp,
                    if (item.active) item.accent.copy(alpha = 0.34f) else muted.copy(alpha = 0.25f),
                    RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            MgVectorIcon(
                icon = item.icon,
                tint = if (item.active) item.accent else muted.copy(alpha = 0.45f),
                size = 12.dp
            )
        }
        Text(
            text = item.title,
            color = if (item.active) textMain else muted.copy(alpha = 0.55f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            textDecoration = if (item.active) TextDecoration.None else TextDecoration.LineThrough,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun FarmLocationModalDialog(
    initialCity: String,
    initialLat: Double,
    initialLon: Double,
    palette: MgPalette,
    context: Context,
    apiKey: String,
    minerIp: String,
    farmId: String,
    agentId: String,
    onDismiss: () -> Unit,
    onSaved: (lat: Double, lon: Double, city: String, msg: String) -> Unit,
    onError: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var searchTxt by remember { mutableStateOf(initialCity) }
    var searching by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<GeoSearchResult>>(emptyList()) }
    var selectedLat by remember { mutableStateOf(initialLat) }
    var selectedLon by remember { mutableStateOf(initialLon) }
    var selectedCity by remember { mutableStateOf(initialCity) }
    var selectedCountry by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    MgVectorIcon(icon = MgIconType.LOCATION, tint = palette.cyan, size = 16.dp)
                    Text("Ubicación de la Granja", color = palette.textMain, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "✕",
                    color = palette.textMuted,
                    fontSize = 15.sp,
                    modifier = Modifier.clickable { onDismiss() }.padding(4.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.blue.copy(alpha = 0.10f))
                    .border(1.dp, palette.blue.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                    .padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text("Actualización de toda la granja:", color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Sincroniza el clima exterior, hora local y protecciones térmicas para todos los mineros de esta sede.",
                    color = palette.textSec,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp
                )
            }

            ProInputField(
                value = searchTxt,
                onValueChange = { searchTxt = it },
                placeholder = "Ej: Santa Cruz, Miami, Asunción...",
                palette = palette
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (searchTxt.trim().length < 2 || searching) return@Button
                        scope.launch {
                            searching = true
                            statusMsg = "Buscando ciudades..."
                            results = searchCitiesOpenMeteo(searchTxt)
                            searching = false
                            statusMsg = if (results.isEmpty()) "Sin resultados para '${searchTxt.trim()}'" else ""
                        }
                    },
                    modifier = Modifier.weight(1f).height(38.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    MgVectorIcon(icon = MgIconType.SEARCH, tint = Color.White, size = 13.dp)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(if (searching) "Buscando..." else "Buscar", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val coords = readPhoneBestLocation(context)
                            if (coords == null) {
                                statusMsg = "Activa el permiso de ubicación en tu teléfono"
                            } else {
                                selectedLat = coords.first
                                selectedLon = coords.second
                                val rev = reverseGeocodeCity(coords.first, coords.second)
                                if (rev != null) {
                                    selectedCity = rev.first
                                    selectedCountry = rev.second
                                    searchTxt = rev.first
                                }
                                statusMsg = "GPS del teléfono detectado"
                                results = emptyList()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(38.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.LOCATION, tint = palette.cyan, size = 13.dp)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Mi GPS", color = palette.cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (statusMsg.isNotEmpty()) {
                Text(statusMsg, color = palette.textSec, fontSize = 11.sp)
            }

            if (results.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 155.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.well)
                        .border(1.dp, palette.borderSubtle, RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                ) {
                    results.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedLat = item.lat
                                    selectedLon = item.lon
                                    selectedCity = item.name
                                    selectedCountry = item.country
                                    searchTxt = item.name
                                    results = emptyList()
                                    statusMsg = ""
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, color = palette.textMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                val regionTxt = listOf(item.admin1, item.country).filter { it.isNotEmpty() }.joinToString(", ")
                                if (regionTxt.isNotEmpty()) {
                                    Text(regionTxt, color = palette.textMuted, fontSize = 10.5.sp)
                                }
                            }
                            Text(
                                text = "${String.format(Locale.US, "%.2f", item.lat)}, ${String.format(Locale.US, "%.2f", item.lon)}",
                                color = palette.cyan,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            // Caja resumen de ubicación seleccionada
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.well)
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Ubicación seleccionada:", color = palette.textMuted, fontSize = 10.sp)
                    Text(
                        text = if (selectedCountry.isNotEmpty()) "$selectedCity, $selectedCountry" else selectedCity,
                        color = palette.cyan,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "${String.format(Locale.US, "%.4f", selectedLat)}, ${String.format(Locale.US, "%.4f", selectedLon)}",
                    color = palette.textMuted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(0.75f).height(40.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text("Cancelar", color = palette.textSec, fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        if (saving) return@Button
                        if (apiKey.isEmpty()) {
                            onSaved(selectedLat, selectedLon, selectedCity, "Ubicación actualizada localmente")
                            return@Button
                        }
                        scope.launch {
                            saving = true
                            val res = AppApiClient.saveFarmGps(
                                apiKey = apiKey,
                                ip = minerIp,
                                farmId = farmId,
                                agentId = agentId,
                                lat = selectedLat,
                                lon = selectedLon,
                                ciudad = selectedCity,
                                pais = selectedCountry.ifEmpty { "Bolivia" }
                            )
                            saving = false
                            if (res.ok) {
                                val nomSede = res.data?.optString("nombre_sede", "Granja") ?: "Granja"
                                val cant = res.data?.optInt("mineros_afectados", 1) ?: 1
                                onSaved(selectedLat, selectedLon, selectedCity, "$nomSede: $selectedCity guardado ($cant mineros)")
                            } else {
                                onError(res.errorMsg ?: "Error guardando ubicación GPS")
                            }
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.weight(1.35f).height(40.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.LOCATION, tint = Color.White, size = 13.dp)
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (saving) "Guardando..." else "Guardar para Granja",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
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
private fun ChartStatInline(
    label: String,
    value: String,
    valueColor: Color,
    mutedColor: Color,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 2.dp, vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(label, color = mutedColor, fontSize = 9.8.sp, maxLines = 1, softWrap = false)
        Text(
            text = value,
            color = valueColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            softWrap = false
        )
    }
}
