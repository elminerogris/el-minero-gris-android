package com.elminerogris.agente

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import kotlin.math.hypot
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
        val langCode = MgI18n.activeLang.code
        val urlStr = "https://geocoding-api.open-meteo.com/v1/search?name=$qEnc&count=6&language=$langCode&format=json"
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
        val langCode = MgI18n.activeLang.code
        val urlStr = "https://nominatim.openstreetmap.org/reverse?format=jsonv2&lat=$latF&lon=$lonF&accept-language=$langCode"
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
    minerNombre: String = "",
    farmId: String = "",
    agentId: String = "",
    liveCadenas: List<CadenaInfo> = emptyList(),
    stepSec: Int = 180,
    reloadKey: Int = 0,
    isMinerOnline: Boolean = true,
    lastActivityTs: Long = 0L,
    onGpsSaved: (lat: Double, lon: Double, city: String) -> Unit = { _, _, _ -> },
    onShowToast: (String) -> Unit = {},
    onRequireAuth: ((String) -> Unit)? = null,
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
    val hwGraphCol = if (isLightTheme) Color(0xFF059669) else Color(0xFF34D399)

    var showHr by remember { mutableStateOf(true) }
    var showTemp by remember { mutableStateOf(true) }
    var showTMin by remember { mutableStateOf(true) }
    var showAmb by remember { mutableStateOf(true) }
    var showClima by remember { mutableStateOf(true) }
    var showSens by remember { mutableStateOf(true) }
    var showErr by remember { mutableStateOf(true) }

    var useFarmTime by remember { mutableStateOf(true) }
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

    var zoomFactor by remember { mutableFloatStateOf(1f) }
    var panFraction by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(rangoSeleccionado, minerIp) {
        zoomFactor = 1f
        panFraction = 1f
    }
    var selectedIndex by remember { mutableStateOf<Int?>(null) }
    var selectedTouchY by remember { mutableStateOf<Float?>(null) }
    var savingPhoto by remember { mutableStateOf(false) }

    val rangePoints = remember(puntos, rangoSeleccionado) {
        if (puntos.isEmpty()) {
            emptyList()
        } else {
            val maxTs = puntos.maxOf { it.ts }
            val spanSec = when (rangoSeleccionado) {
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

    val rangoDurSec = remember(rangoSeleccionado) {
        when (rangoSeleccionado) {
            "1h" -> 3600L
            "6h" -> 6L * 3600L
            "24h" -> 24L * 3600L
            "7d" -> 7L * 86400L
            else -> 30L * 86400L
        }
    }
    val lastKnownActivityTs = remember(rangePoints, lastActivityTs) {
        max(lastActivityTs, rangePoints.lastOrNull()?.ts ?: 0L)
    }
    val nowWallAnchor = remember(rangoSeleccionado, reloadKey, rangePoints.size, isMinerOnline) {
        System.currentTimeMillis() / 1000L
    }
    val isDisconnectedLong = remember(isMinerOnline, lastKnownActivityTs, nowWallAnchor) {
        !isMinerOnline || (lastKnownActivityTs > 0L && (nowWallAnchor - lastKnownActivityTs) > 300L)
    }

    val (viewStartTs, viewEndTs, rawVisiblePoints) = remember(
        rangePoints, zoomFactor, panFraction, rangoDurSec, isDisconnectedLong, lastKnownActivityTs, nowWallAnchor
    ) {
        fun sliceWindowWithNeighbors(pts: List<GrafPunto>, sTs: Long, eTs: Long, bridgeLimitSec: Long): List<GrafPunto> {
            if (pts.isEmpty()) return emptyList()
            val firstIn = pts.indexOfFirst { it.ts >= sTs }
            val lastIn = pts.indexOfLast { it.ts <= eTs }
            if (firstIn < 0 || lastIn < 0 || firstIn > lastIn) {
                val anchorBefore = pts.lastOrNull { it.ts < sTs && (sTs - it.ts) <= bridgeLimitSec }
                val anchorAfter = pts.firstOrNull { it.ts > eTs && (it.ts - eTs) <= bridgeLimitSec }
                return listOfNotNull(anchorBefore, anchorAfter)
            }
            val startIdx = if (firstIn > 0 && (pts[firstIn].ts - pts[firstIn - 1].ts) <= bridgeLimitSec) firstIn - 1 else firstIn
            val endIdx = if (lastIn + 1 < pts.size && (pts[lastIn + 1].ts - pts[lastIn].ts) <= bridgeLimitSec) lastIn + 1 else lastIn
            return pts.subList(startIdx, endIdx + 1)
        }
        val bridgeMax = max(1800L, (rangoDurSec / 12L))
        if (isDisconnectedLong) {
            val fullMax = max(nowWallAnchor, lastKnownActivityTs)
            val fullMin = fullMax - rangoDurSec
            val fullSpan = (fullMax - fullMin).toDouble().coerceAtLeast(60.0)
            val windowSpan = (fullSpan / zoomFactor.coerceIn(1f, 8f)).coerceAtLeast(180.0)
            val maxStart = (fullMax - windowSpan).coerceAtLeast(fullMin.toDouble())
            val startD = fullMin + ((maxStart - fullMin) * panFraction.coerceIn(0f, 1f))
            val startTs = startD.toLong()
            val endTs = (startD + windowSpan).toLong().coerceAtLeast(startTs + 60L)
            val sliced = sliceWindowWithNeighbors(rangePoints, startTs, endTs, bridgeMax)
            Triple(startTs, endTs, sliced)
        } else if (rangePoints.size < 2) {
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
            val sliced = if (zoomFactor <= 1.02f) rangePoints else sliceWindowWithNeighbors(rangePoints, startTs, endTs, bridgeMax)
            Triple(startTs, endTs, sliced)
        }
    }
    val downsampled = remember(rawVisiblePoints, stepSec, viewStartTs, viewEndTs) {
        downsampleChartPoints(rawVisiblePoints, stepSec, (viewEndTs - viewStartTs).coerceAtLeast(0L))
    }
    val visiblePoints = downsampled.points
    val visibleBucketSecs = downsampled.bucketSecs
    val effectiveLodSec = downsampled.lodSec
    val isFullOfflineWindow = isDisconnectedLong && visiblePoints.isEmpty() && viewEndTs > viewStartTs + 60L

    val alignedWeather = remember(visiblePoints, weatherState) {
        val samples = weatherState?.samples.orEmpty()
        if (samples.isEmpty()) emptyList()
        else visiblePoints.map { lookupWeatherAtTs(samples, it.ts) }
    }

    LaunchedEffect(rangoSeleccionado, rangePoints.size) {
        selectedIndex = null
        selectedTouchY = null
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

    val stabilityPct = if (isFullOfflineWindow) {
        0
    } else if (visiblePoints.isNotEmpty()) {
        val denom = if (isDisconnectedLong && viewEndTs > viewStartTs) {
            val coveredPts = visiblePoints.size.toDouble()
            val coveredSpan = (visiblePoints.last().ts - visiblePoints.first().ts).coerceAtLeast(1L).toDouble()
            val fullWinSpan = (viewEndTs - viewStartTs).coerceAtLeast(1L).toDouble()
            val ratio = (fullWinSpan / coveredSpan).coerceAtLeast(1.0)
            coveredPts * ratio
        } else visiblePoints.size.toDouble()
        ((hrPos.size.toDouble() / denom.coerceAtLeast(1.0)) * 100.0).roundToInt().coerceIn(0, 100)
    } else if (isDisconnectedLong) 0 else 100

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

    val lodBadgeTxt = remember(effectiveLodSec) {
        val mins = (effectiveLodSec / 60L).coerceAtLeast(1L)
        if (mins >= 60L) "${mins / 60L}h" else "${mins}m"
    }
    val lastPtTs = max(lastKnownActivityTs, visiblePoints.lastOrNull()?.ts ?: 0L)
    val offlineAgeSec = remember(lastPtTs, isMinerOnline, nowWallAnchor) {
        if (lastPtTs <= 0L) 0L else (nowWallAnchor - lastPtTs).coerceAtLeast(0L)
    }
    val chartIsLiveNow = isMinerOnline && offlineAgeSec <= 600L

    val stepMedianVisible = remember(visiblePoints, stepSec) {
        if (visiblePoints.size >= 3) {
            val diffs = (1 until visiblePoints.size).map { visiblePoints[it].ts - visiblePoints[it - 1].ts }.sorted()
            diffs[diffs.size / 2].coerceAtLeast(stepSec.toLong().coerceAtLeast(60L))
        } else stepSec.toLong().coerceAtLeast(60L)
    }
    val breakThresholdVisible = remember(stepMedianVisible) { max(360L, stepMedianVisible * 3L) }

    fun effectivePointDeltaSec(idx: Int): Long {
        visibleBucketSecs.getOrNull(idx)?.let { if (it > 0L) return it }
        val baseStep = max(stepSec.toLong(), stepMedianVisible).coerceAtLeast(1L)
        if (idx <= 0 || idx >= visiblePoints.size) return baseStep
        val gap = visiblePoints[idx].ts - visiblePoints[idx - 1].ts
        return if (gap in baseStep..breakThresholdVisible) gap else baseStep
    }

    val inspected = selectedIndex?.let { idx -> visiblePoints.getOrNull(idx) }
    val inspectedDeltaSec = selectedIndex?.let { idx -> effectivePointDeltaSec(idx) } ?: stepSec.toLong().coerceAtLeast(60L)
    val inspectedHwInfo = remember(inspected, inspectedDeltaSec, unidad) {
        inspected?.let { pt ->
            if (pt.hr > 0.0) computeHwRateInfo(pt.err, inspectedDeltaSec, pt.hr, unidad) else null
        }
    }
    val inspectedWeather = selectedIndex?.let { idx -> alignedWeather.getOrNull(idx) }
    val curT = weatherState?.currentTemp
    val curS = weatherState?.currentSens
    val cityDisp = localCity.ifEmpty { "Santa Cruz de la Sierra" }
    val appLang = LocalAppLang.current
    val density = LocalDensity.current
    val screenWdp = LocalConfiguration.current.screenWidthDp
    val hudMinW = when {
        screenWdp < 340 -> 82.dp
        screenWdp < 420 -> 92.dp
        else -> 98.dp
    }
    val hudMaxW = when {
        screenWdp < 340 -> 148.dp
        screenWdp < 400 -> 166.dp
        screenWdp < 480 -> 178.dp
        else -> 196.dp
    }

    val minTs = if (!isDisconnectedLong && zoomFactor <= 1.05f) (visiblePoints.firstOrNull()?.ts ?: viewStartTs) else viewStartTs
    val maxTs = max(
        minTs + 60L,
        if (!isDisconnectedLong && zoomFactor <= 1.05f) (visiblePoints.lastOrNull()?.ts ?: viewEndTs) else viewEndTs
    )
    val spanTs = (maxTs - minTs).toFloat().coerceAtLeast(1f)
    val hrAllVals = visiblePoints.map { it.hr }
    val maxHrRaw = hrAllVals.maxOrNull()?.coerceAtLeast(1.0) ?: 10.0
    val hrScaleMin = 0.0
    val hrScaleMax = (maxHrRaw * 1.12).coerceAtLeast(2.0)
    val hrRange = (hrScaleMax - hrScaleMin).coerceAtLeast(1.0)
    val maxTempObs = (visiblePoints.maxOfOrNull { it.temp } ?: 80).coerceAtLeast(corteTemp + 10)
    val tempScaleMax = if (maxTempObs > 95) 110f else 100f
    val tempScaleMin = 0f
    val errScaleFloor = max(25f, (stepMedianVisible.toFloat().coerceAtLeast(stepSec.toFloat()).coerceAtLeast(60f) * 0.5f))
    val errMax = (visiblePoints.maxOfOrNull { it.err } ?: 0).toFloat().coerceAtLeast(errScaleFloor)

    val padTopPrePx = with(density) { 14.dp.toPx() }
    val padBotPrePx = with(density) { 22.dp.toPx() }
    val totalCanvasHPx = with(density) { 280.dp.toPx() }
    val drawHPrePx = (totalCanvasHPx - padTopPrePx - padBotPrePx).coerceAtLeast(10f)
    val focusThresholdPx = with(density) { 12.dp.toPx() }
    val focusRes = remember(
        inspected, inspectedWeather, selectedTouchY,
        showHr, showTemp, showTMin, showAmb, showClima, showSens, showErr,
        hrScaleMin, hrRange, tempScaleMin, tempScaleMax, errMax, drawHPrePx
    ) {
        detectFocusedChartSeries(
            touchY = selectedTouchY,
            padTop = padTopPrePx,
            drawH = drawHPrePx,
            pt = inspected,
            ws = inspectedWeather,
            showHr = showHr,
            showTemp = showTemp,
            showTMin = showTMin,
            showAmb = showAmb,
            showClima = showClima,
            showSens = showSens,
            showErr = showErr,
            hrScaleMin = hrScaleMin,
            hrRange = hrRange,
            tempScaleMin = tempScaleMin,
            tempScaleMax = tempScaleMax,
            errMax = errMax,
            thresholdPx = focusThresholdPx
        )
    }
    val focusedSeriesId = focusRes?.first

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
                        .clickable {
                            activeChartTip = InfoTipData(
                                titulo = mTr("Telemetría e Historial"),
                                desc = if (isHydro) {
                                    mTrf("Azul: Hashrate (%1\$s) | Amarillo: Chips | Naranja/Verde: Agua Salida y Entrada. Pellizca para hacer zoom o desliza el dedo sobre las curvas.", unidad)
                                } else {
                                    mTrf("Azul: Hashrate (%1\$s) | Amarillo: Chips | Barras: Errores HW. Pellizca para hacer zoom o toca cualquier punto para inspeccionarlo.", unidad)
                                },
                                rango = mTr("Toca cualquier métrica o mantén una píldora para ver su guía rápida")
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.LINE_CHART, tint = climaColor, size = 16.dp)
                    Text(
                        text = if (cargandoRango) trf("Telemetría (%1\$s...)", rangoSeleccionado) else tr("Telemetría e Historial"),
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
                                        titulo = mTr("💧 Refrigeración Líquida (Modo Hydro)"),
                                        desc = mTr("Visualización adaptada para mineros enfriados por agua: monitorea chips, Agua de Salida, Agua de Entrada y ΔT térmico."),
                                        rango = mTr("Saludable: Chips < 62°C | Salida < 60°C | ΔT ≤ 10°C")
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = tr("Modo Hydro"),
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
                            text = if (useFarmTime) tr("Hora Granja") else tr("Hora Local"),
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
                    .clickable {
                        if (apiKey.isEmpty() && onRequireAuth != null) {
                            onRequireAuth(mTr("Inicia sesión o crea tu cuenta gratis para guardar la ubicación GPS de tu granja."))
                        } else {
                            showGpsDialog = true
                        }
                    }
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
                        text = tr("Editar GPS"),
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
            // Stats Bar en 1 SOLA FILA bidireccional infinita (~1 letra/seg)
            val statsItems = buildList<@Composable () -> Unit> {
                add {
                    ChartStatInline(
                        label = tr("Prom:"),
                        value = "${String.format(Locale.US, "%.2f", avgHr)} $unidad",
                        valueColor = hrColor,
                        mutedColor = textMuted,
                        onClick = {
                            activeChartTip = InfoTipData(
                                titulo = mTr("⚡ Promedio de Potencia"),
                                desc = mTr("Velocidad media real a la que trabajó el minero en el periodo visible (sin contar momentos apagados). Se marca con la línea azul punteada."),
                                rango = mTr("Ideal: mantenerse cerca de la potencia de fábrica del equipo")
                            )
                        }
                    )
                }
                add {
                    val tPairVal = if (isHydro && peakTMin != null) "${peakTemp}°/${peakTMin}°C" else "${peakTemp}°/${minTemp}°C"
                    val tPairLbl = if (isHydro && peakTMin != null) tr("Chips/Salida:") else tr("Temp Máx/Mín:")
                    ChartStatInline(
                        label = tPairLbl,
                        value = tPairVal,
                        valueColor = if (peakTemp >= corteTemp) errColor else tempColor,
                        mutedColor = textMuted,
                        onClick = {
                            activeChartTip = InfoTipData(
                                titulo = if (isHydro) mTr("💧 Calor Máximo y Agua Salida") else mTr("🌡️ Calor Máximo y Mínimo"),
                                desc = if (isHydro) mTr("Muestra el pico de temperatura en chips y el máximo de agua de salida registrado en el periodo.")
                                else mTr("Muestra la temperatura más caliente que alcanzaron los chips y la más fresca registrada en las placas durante este periodo."),
                                rango = if (isHydro) mTrf("Saludable Hydro: < 62°C | Protección térmica: ~%1\$d°C", corteTemp)
                                else mTrf("Saludable: 60°C a 75°C | Corte automático: %1\$d°C", corteTemp)
                            )
                        }
                    )
                }
                if (isHydro) {
                    val dCol = when {
                        deltaTAgua == null -> textMuted
                        deltaTAgua <= 10 -> greenColor
                        deltaTAgua <= 13 -> tempColor
                        else -> errColor
                    }
                    add {
                        ChartStatInline(
                            label = tr("ΔT Agua:"),
                            value = deltaTAgua?.let { "${it}°C" } ?: "--°C",
                            valueColor = dCol,
                            mutedColor = textMuted,
                            onClick = {
                                activeChartTip = InfoTipData(
                                    titulo = mTr("💧 ΔT del Agua (Salida − Entrada)"),
                                    desc = mTr("Diferencia entre el agua caliente que sale del minero y el agua fría que entra. Mide qué tan bien retira el calor el circuito líquido."),
                                    rango = (if (deltaTAgua != null) mTrf("Estado actual: %1\$d°C • ", deltaTAgua) else "") + mTr("Óptimo: 6°C a 10°C | Alerta: > 12°C (revisar bomba o purgar aire)")
                                )
                            }
                        )
                    }
                }
                add {
                    ChartStatInline(
                        label = tr("Clima Granja:"),
                        value = if (curT != null) "${curT}°C" else "--°C",
                        valueColor = climaColor,
                        mutedColor = textMuted,
                        onClick = {
                            activeChartTip = InfoTipData(
                                titulo = mTr("🌤️ Clima Exterior de la Granja"),
                                desc = mTrf("Temperatura ambiente exterior actual en %1\$s.", cityDisp),
                                rango = mTr("Se actualiza según la ubicación elegida en 'Editar GPS' arriba")
                            )
                        }
                    )
                }
                add {
                    ChartStatInline(
                        label = tr("Sensación Térmica:"),
                        value = if (curS != null) "${curS}°C" else "--°C",
                        valueColor = sensColor,
                        mutedColor = textMuted,
                        onClick = {
                            activeChartTip = InfoTipData(
                                titulo = mTr("🌡️ Sensación Térmica Exterior"),
                                desc = mTrf("Combina temperatura exterior, viento y humedad actuales en %1\$s. Cuando la humedad es alta cuesta más disipar calor.", cityDisp),
                                rango = mTr("Atención en días muy húmedos: ≥ 36°C")
                            )
                        }
                    )
                }
                add {
                    ChartStatInline(
                        label = tr("Estabilidad:"),
                        value = "$stabilityPct%",
                        valueColor = greenColor,
                        mutedColor = textMuted,
                        onClick = {
                            activeChartTip = InfoTipData(
                                titulo = mTr("🟢 Estabilidad (Tiempo Activo)"),
                                desc = mTr("Porcentaje del tiempo que el minero estuvo trabajando sin cortes ni caídas en este rango."),
                                rango = mTr("Excelente: > 99% | Si baja, revisa luz o internet")
                            )
                        }
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(wellBg)
                    .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                AutoScrollInfiniteMarqueeRow(
                    itemCount = statsItems.size,
                    modifier = Modifier.fillMaxWidth(),
                    speedDpPerSec = 8.0f,
                    itemSpacing = 12.dp,
                    resetKey = reloadKey
                ) { idx ->
                    statsItems[idx]()
                }
            }

            // Leyendas idénticas a la web en 1 SOLA FILA deslizable + 3 flechas mirando a la izquierda (3ra->2da->1ra)
            val legendItems = buildList {
                add(
                    ChartLegendItem(
                        title = trf("Hashrate (%1\$s)", unidad),
                        active = showHr,
                        accent = hrColor,
                        icon = MgIconType.ACTIVITY,
                        tip = InfoTipData(
                            titulo = tr("Hashrate (Potencia de Minado)"),
                            desc = tr("Fuerza con la que trabaja tu minero. Mientras más alta y pareja sea la línea azul, más estable está produciendo."),
                            rango = tr("Bueno: línea recta cerca del promedio | Malo: caídas a 0"),
                            accion = tr("Toca la píldora para ocultar/mostrar; mantén presionado para info")
                        )
                    ) { showHr = !showHr }
                )
                add(
                    ChartLegendItem(
                        title = tr("Temp Máx °C"),
                        active = showTemp,
                        accent = tempColor,
                        icon = MgIconType.THERMO,
                        tip = InfoTipData(
                            titulo = tr("Temperatura Máxima (Chips)"),
                            desc = tr("Muestra qué tan calientes están los chips internos del equipo. Es el dato más importante para cuidar su vida útil."),
                            rango = if (isHydro) trf("< 62°C Normal | 62–69°C Calor | Corte Hydro: ~%1\$d°C", corteTemp)
                            else trf("< 75°C Normal | 75–%1\$d°C Calor | Corte: %2\$d°C", corteTemp - 1, corteTemp)
                        )
                    ) { showTemp = !showTemp }
                )
                if (hasTMinData || isHydro) {
                    add(
                        ChartLegendItem(
                            title = if (isHydro) tr("Agua Salida °C") else tr("Temp Mín (PCB) °C"),
                            active = showTMin,
                            accent = tMinColor,
                            icon = MgIconType.WATER_DROP,
                            tip = if (isHydro) InfoTipData(
                                titulo = tr("Agua Salida"),
                                desc = tr("Temperatura del refrigerante al salir de las placas hash. Si supera los 70°C el firmware Hydro detiene el minado por seguridad."),
                                rango = tr("Ideal: < 60°C | ΔT sano vs Entrada: 5°C a 10°C")
                            ) else InfoTipData(
                                titulo = tr("Temperatura Mínima (Entrada de Placa)"),
                                desc = tr("Temperatura en la parte más fresca de la placa. Compararla con la máxima indica si el aire circula bien."),
                                rango = tr("Ideal: 10°C a 18°C por debajo de la Temp Máx")
                            )
                        ) { showTMin = !showTMin }
                    )
                }
                if (hasAmbData || isHydro) {
                    add(
                        ChartLegendItem(
                            title = if (isHydro) tr("Agua Entrada °C") else tr("Entrada/Amb °C"),
                            active = showAmb,
                            accent = ambColor,
                            icon = MgIconType.WATER_DROP,
                            tip = if (isHydro) InfoTipData(
                                titulo = tr("Agua Entrada"),
                                desc = tr("Temperatura del agua que entra al minero desde el radiador o intercambiador. Si baja de 20°C evita condensación deteniendo arranque."),
                                rango = tr("Rango seguro Hydro: 20°C a 40°C (Ideal: 25°C–35°C)")
                            ) else InfoTipData(
                                titulo = tr("Aire de Entrada (Ambiente)"),
                                desc = tr("Temperatura del aire que absorbe el minero por los ventiladores frontales."),
                                rango = tr("Recomendado en sala: 15°C a 35°C")
                            )
                        ) { showAmb = !showAmb }
                    )
                }
                add(
                    ChartLegendItem(
                        title = tr("Clima Granja °C"),
                        active = showClima,
                        accent = climaColor,
                        icon = MgIconType.CLOUD_SUN,
                        tip = InfoTipData(
                            titulo = tr("Clima Exterior de la Granja"),
                            desc = trf("Temperatura real afuera en %1\$s. Te ayuda a ver si el equipo se calentó por el clima del día o por un fallo propio.", cityDisp),
                            rango = tr("Usa 'Editar GPS' arriba si deseas cambiar la ubicación")
                        )
                    ) { showClima = !showClima }
                )
                add(
                    ChartLegendItem(
                        title = tr("Sensación Térmica °C"),
                        active = showSens,
                        accent = sensColor,
                        icon = MgIconType.THERMO,
                        tip = InfoTipData(
                            titulo = tr("Sensación Térmica Exterior"),
                            desc = trf("Combina calor, viento y humedad en %1\$s. Cuando hay mucha humedad cuesta más disipar calor.", cityDisp),
                            rango = tr("Atención en días muy húmedos: ≥ 36°C")
                        )
                    ) { showSens = !showSens }
                )
                add(
                    ChartLegendItem(
                        title = tr("Errores HW"),
                        active = showErr,
                        accent = hwGraphCol,
                        icon = MgIconType.ALERT_TRIANGLE,
                        tip = InfoTipData(
                            titulo = tr("Errores de Hardware (HW)"),
                            desc = tr("Mide fallos matemáticos de cálculo en el intervalo y su porcentaje respecto al trabajo total (HW%). Tener pocos errores es completamente normal."),
                            rango = tr("🟢 Normal: < 30/min (< 0.05%) | 🟠 Alerta: 30–120/min | 🔴 Crítico: > 2/s (> 120/min)")
                        )
                    ) { showErr = !showErr }
                )
            }

            AutoScrollInfiniteMarqueeRow(
                itemCount = legendItems.size,
                modifier = Modifier.fillMaxWidth(),
                speedDpPerSec = 8.0f,
                itemSpacing = 6.dp,
                resetKey = reloadKey
            ) { idx ->
                val item = legendItems[idx]
                WebStyleLegendPill(
                    item = item,
                    wellSoftBg = wellSoftBg,
                    borderCol = borderCol,
                    textMain = textMain,
                    muted = textMuted,
                    onLongPress = { activeChartTip = item.tip }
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
                                    titulo = mTrf("⚡ Nivel de Detalle (%1\$s)", lodBadgeTxt),
                                    desc = mTrf("Cada punto representa un intervalo de %1\$s (%2\$d puntos en pantalla). Al hacer zoom acerca automáticamente a intervalos más finos.", lodBadgeTxt, visiblePoints.size),
                                    rango = mTr("Pellizca o toca + para ver más detalle")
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

                    listOf("6h", "24h", "7d", "30d").forEach { r ->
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

                    Box(modifier = Modifier.width(1.dp).height(15.dp).background(borderCol))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (savingPhoto) climaColor.copy(alpha = 0.22f) else wellSoftBg)
                            .border(1.dp, borderCol, RoundedCornerShape(5.dp))
                            .combinedClickable(
                                onClick = {
                                    if (savingPhoto || (!isFullOfflineWindow && visiblePoints.size < 2)) {
                                        if (!isFullOfflineWindow && visiblePoints.size < 2) onShowToast(mTr("Sin suficientes datos para capturar"))
                                        return@combinedClickable
                                    }
                                    scope.launch {
                                        savingPhoto = true
                                        val savedOk = saveTelemetryChartPhotoToGallery(
                                            context = ctx,
                                            points = visiblePoints,
                                            weather = alignedWeather,
                                            unidad = unidad,
                                            rango = rangoSeleccionado,
                                            minerIp = minerIp,
                                            minerNombre = minerNombre,
                                            cityDisp = cityDisp,
                                            isLightTheme = isLightTheme,
                                            isHydro = isHydro,
                                            corteTemp = corteTemp,
                                            avgHr = avgHr,
                                            peakTemp = peakTemp,
                                            showHr = showHr,
                                            showTemp = showTemp,
                                            showTMin = showTMin,
                                            showAmb = showAmb,
                                            showClima = showClima,
                                            showSens = showSens,
                                            showErr = showErr,
                                            fmtAxisTime = fmtAxisTime,
                                            activeTz = activeTz,
                                            viewStartTs = minTs,
                                            viewEndTs = maxTs,
                                            inspected = inspected,
                                            inspectedWeather = inspectedWeather,
                                            inspectedIsLast = (selectedIndex == visiblePoints.lastIndex && panFraction >= 0.97f),
                                            liveCadenas = liveCadenas,
                                            stepSec = inspectedDeltaSec.toInt(),
                                            fmtTime = fmtTime,
                                            focusedSeriesId = focusedSeriesId,
                                            isDisconnectedLong = isDisconnectedLong,
                                            offlineAgeSec = offlineAgeSec
                                        )
                                        savingPhoto = false
                                        onShowToast(
                                            if (savedOk) mTr("Foto guardada en Galería (Pictures/MinerGris)")
                                            else mTr("No se pudo guardar la foto en el dispositivo")
                                        )
                                    }
                                },
                                onLongClick = {
                                    activeChartTip = InfoTipData(
                                        titulo = mTr("Guardar Foto del Gráfico"),
                                        desc = mTr("Exporta una imagen limpia (PNG) de la telemetría visible directamente a la galería del teléfono."),
                                        rango = mTr("Se guarda en Pictures/MinerGris")
                                    )
                                }
                            )
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        MgVectorIcon(
                            icon = MgIconType.CAMERA,
                            tint = if (savingPhoto) climaColor else textMain,
                            size = 13.dp
                        )
                    }
                }
            }
        }

        // 3. Lienzo 100% Full-Bleed de borde izquierdo a borde derecho con Zoom Pinch + Pan + Doble toque + Crosshair
        val hasRenderableRange = isFullOfflineWindow || rangePoints.size >= 2
        if (!hasRenderableRange) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(255.dp)
                    .background(wellBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (cargandoRango) tr("Descargando telemetría...") else tr("Sin suficientes lecturas en este rango"),
                    color = textMuted,
                    fontSize = 12.sp
                )
            }
        } else {
            // Estados actualizados para lectura limpia dentro de awaitEachGesture
            val currentVisiblePoints by rememberUpdatedState(visiblePoints)
            val currentMinTs by rememberUpdatedState(minTs)
            val currentSpanTs by rememberUpdatedState(spanTs)
            val currentSelectedIndex by rememberUpdatedState(selectedIndex)

            var lastTapTimeMs by remember { mutableStateOf(0L) }
            var lastTapX by remember { mutableStateOf(0f) }
            var lastTapY by remember { mutableStateOf(0f) }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .background(wellBg)
            ) {
            val currentZoomState by rememberUpdatedState(zoomFactor)
            val currentPanState by rememberUpdatedState(panFraction)

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(rangoSeleccionado, minerIp) {
                        val touchSlopPx = viewConfiguration.touchSlop
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val downX = firstDown.position.x
                            val downY = firstDown.position.y
                            var maxPointers = 1
                            var totalDragX = 0f
                            var totalDragY = 0f
                            // 0=undecided, 1=pinch, 2=pan_horiz, 3=crosshair, 4=yield_vertical
                            var gestureMode = 0
                            var liveZoom = currentZoomState.coerceIn(1f, 8f)
                            var livePan = currentPanState.coerceIn(0f, 1f)
                            var pinchPrimed = false
                            var prevP0Id = -1L
                            var prevP1Id = -1L
                            var prevPinchSpan = 0f
                            var prevCentroidX = 0f

                            while (true) {
                                val event = awaitPointerEvent()
                                val activeChanges = event.changes.filter { it.pressed }
                                if (activeChanges.isEmpty()) break
                                if (activeChanges.size > maxPointers) maxPointers = activeChanges.size

                                if (activeChanges.size >= 2) {
                                    gestureMode = 1
                                    val c0 = activeChanges[0]
                                    val c1 = activeChanges[1]
                                    val p0 = c0.position
                                    val p1 = c1.position
                                    val widthF = size.width.toFloat().coerceAtLeast(10f)
                                    val currSpan = hypot(p0.x - p1.x, p0.y - p1.y).coerceAtLeast(14f)
                                    val currCx = (p0.x + p1.x) * 0.5f

                                    if (!pinchPrimed || prevP0Id != c0.id.value || prevP1Id != c1.id.value) {
                                        pinchPrimed = true
                                        prevP0Id = c0.id.value
                                        prevP1Id = c1.id.value
                                        prevPinchSpan = currSpan
                                        prevCentroidX = currCx
                                    } else {
                                        val anchorX = prevCentroidX
                                        val rawRatio = (currSpan / prevPinchSpan).coerceIn(0.60f, 1.65f)
                                        prevPinchSpan = currSpan
                                        prevCentroidX = currCx

                                        val calcZoom = event.calculateZoom()
                                        val zoomDelta = if (abs(rawRatio - 1f) >= abs(calcZoom - 1f)) rawRatio else calcZoom
                                        val oldZ = liveZoom
                                        val newZ = (oldZ * zoomDelta).coerceIn(1f, 8f)
                                        if (abs(newZ - oldZ) > 0.0005f || abs(currCx - anchorX) > 0.2f) {
                                            val oldW = 1f / oldZ
                                            val oldLeft = (1f - oldW) * livePan
                                            val cFracOld = (anchorX / widthF).coerceIn(0f, 1f)
                                            val cFracNew = (currCx / widthF).coerceIn(0f, 1f)
                                            val anchorNorm = (oldLeft + cFracOld * oldW).coerceIn(0f, 1f)
                                            val newW = 1f / newZ
                                            val maxLeft = (1f - newW).coerceAtLeast(0f)
                                            val newLeft = (anchorNorm - cFracNew * newW).coerceIn(0f, maxLeft)
                                            val nextPan = if (maxLeft > 1e-5f) (newLeft / maxLeft).coerceIn(0f, 1f) else 1f
                                            liveZoom = newZ
                                            livePan = nextPan
                                            zoomFactor = liveZoom
                                            panFraction = livePan
                                            selectedIndex = null
                                            selectedTouchY = null
                                        }
                                    }
                                    event.changes.forEach { it.consume() }
                                } else {
                                    pinchPrimed = false
                                    if (gestureMode != 1) {
                                        val ch = activeChanges[0]
                                        val dx = ch.position.x - ch.previousPosition.x
                                        val dy = ch.position.y - ch.previousPosition.y
                                        totalDragX += dx
                                        totalDragY += dy

                                        val widthF = size.width.toFloat().coerceAtLeast(10f)
                                        val heightF = size.height.toFloat().coerceAtLeast(10f)

                                        if (gestureMode == 0) {
                                            val panSlop = if (liveZoom > 1.04f) touchSlopPx * 0.28f else touchSlopPx * 0.60f
                                            val vertSlop = touchSlopPx * 1.15f
                                            if (abs(totalDragX) > panSlop || abs(totalDragY) > vertSlop) {
                                                val isHoriz = if (liveZoom > 1.04f) {
                                                    abs(totalDragX) >= abs(totalDragY) * 0.45f
                                                } else {
                                                    abs(totalDragX) >= abs(totalDragY) * 0.65f
                                                }
                                                gestureMode = when {
                                                    liveZoom > 1.04f && isHoriz -> 2
                                                    isHoriz || (currentSelectedIndex != null && abs(totalDragY) <= touchSlopPx * 1.4f) -> 3
                                                    else -> 4
                                                }
                                            }
                                        }

                                        when (gestureMode) {
                                            2 -> {
                                                // Paneo horizontal 1:1 en tiempo visible cuando el gráfico está ampliado
                                                val w = 1f / liveZoom
                                                val maxLeft = (1f - w).coerceAtLeast(0f)
                                                if (maxLeft > 1e-5f) {
                                                    val curLeft = maxLeft * livePan
                                                    val newLeft = (curLeft - (dx / widthF) * w).coerceIn(0f, maxLeft)
                                                    livePan = (newLeft / maxLeft).coerceIn(0f, 1f)
                                                    panFraction = livePan
                                                }
                                                selectedIndex = null
                                                selectedTouchY = null
                                                ch.consume()
                                            }
                                            3 -> {
                                                // Crosshair interactivo en X e Y (sube/baja para apuntar a cada curva)
                                                val frac = (ch.position.x / widthF).coerceIn(0f, 1f)
                                                val pts = currentVisiblePoints
                                                if (pts.size >= 2) {
                                                    val targetTs = currentMinTs + (frac * currentSpanTs).toLong()
                                                    selectedIndex = nearestIndexByTs(pts, targetTs)
                                                    selectedTouchY = ch.position.y.coerceIn(0f, heightF)
                                                }
                                                ch.consume()
                                            }
                                            4 -> {
                                                // Vertical puro sin captura: ceder suavemente al scroll padre (LazyColumn)
                                            }
                                        }
                                    }
                                }
                            }

                            if (gestureMode == 1 && liveZoom < 1.04f) {
                                zoomFactor = 1f
                                panFraction = 1f
                            }

                            // Si fue un toque rápido (sin pinch ni arrastre)
                            if (gestureMode == 0 && maxPointers == 1) {
                                val nowMs = System.currentTimeMillis()
                                val widthF = size.width.toFloat().coerceAtLeast(10f)
                                val heightF = size.height.toFloat().coerceAtLeast(10f)
                                val isDoubleTap = (nowMs - lastTapTimeMs) < 300L && abs(downX - lastTapX) < with(density) { 42.dp.toPx() }
                                if (isDoubleTap) {
                                    if (liveZoom > 1.04f) {
                                        zoomFactor = 1f
                                        panFraction = 1f
                                    } else {
                                        val newZ = 2.8f
                                        val newW = 1f / newZ
                                        val maxLeft = 1f - newW
                                        val tapFrac = (downX / widthF).coerceIn(0f, 1f)
                                        val newLeft = (tapFrac - 0.5f * newW).coerceIn(0f, maxLeft)
                                        zoomFactor = newZ
                                        panFraction = (newLeft / maxLeft).coerceIn(0f, 1f)
                                    }
                                    selectedIndex = null
                                    selectedTouchY = null
                                    lastTapTimeMs = 0L
                                } else {
                                    val pts = currentVisiblePoints
                                    if (pts.size >= 2) {
                                        val frac = (downX / widthF).coerceIn(0f, 1f)
                                        val targetTs = currentMinTs + (frac * currentSpanTs).toLong()
                                        val hit = nearestIndexByTs(pts, targetTs)
                                        val sameVertical = abs(downY - lastTapY) < with(density) { 26.dp.toPx() }
                                        if (currentSelectedIndex == hit && sameVertical) {
                                            selectedIndex = null
                                            selectedTouchY = null
                                        } else {
                                            selectedIndex = hit
                                            selectedTouchY = downY.coerceIn(0f, heightF)
                                        }
                                    }
                                    lastTapTimeMs = nowMs
                                    lastTapX = downX
                                    lastTapY = downY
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
                    val axisStrokeCol = (if (isLightTheme) Color(0xFFF8FAFC) else Color(0xFF000000)).toArgb()
                    val axisOutlineW = max(2.2f, with(density) { 1.05.dp.toPx() * 1.4f })
                    val hrTickCol = if (isLightTheme) Color(0xFF1D4ED8) else Color(0xFF60A5FA)
                    val tempTickCol = if (isLightTheme) Color(0xFFB45309) else Color(0xFFFACC15)
                    val hrLabelStrokePaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = axisStrokeCol
                        textAlign = Paint.Align.LEFT
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        style = Paint.Style.STROKE
                        strokeWidth = axisOutlineW
                        strokeJoin = Paint.Join.ROUND
                    }
                    val hrLabelPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = hrTickCol.toArgb()
                        textAlign = Paint.Align.LEFT
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    }
                    val tempLabelStrokePaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = axisStrokeCol
                        textAlign = Paint.Align.RIGHT
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        style = Paint.Style.STROKE
                        strokeWidth = axisOutlineW
                        strokeJoin = Paint.Join.ROUND
                    }
                    val tempLabelPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = tempTickCol.toArgb()
                        textAlign = Paint.Align.RIGHT
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    }
                    val xLabelPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = axisTextSizePx
                        color = textMuted.toArgb()
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.MONOSPACE
                    }
                    val refPillTextPx = with(density) { 8.8.sp.toPx() }
                    val refCritOutlineW = max(4.2f, with(density) { 2.0.dp.toPx() })
                    val refCritStrokePaint = Paint().apply {
                        isAntiAlias = true
                        textSize = refPillTextPx
                        color = Color.Black.toArgb()
                        textAlign = Paint.Align.RIGHT
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        style = Paint.Style.STROKE
                        strokeWidth = refCritOutlineW
                        strokeJoin = Paint.Join.ROUND
                    }
                    val refCritPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = refPillTextPx
                        color = (if (isLightTheme) Color(0xFFDC2626) else Color(0xFFFCA5A5)).toArgb()
                        textAlign = Paint.Align.RIGHT
                        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                    }
                    val gapLblPaint = Paint().apply {
                        isAntiAlias = true
                        textSize = with(density) { 8.5.sp.toPx() }
                        color = errColor.toArgb()
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    }

                    fun xOf(ts: Long): Float = ((ts - minTs).toFloat() / spanTs) * drawW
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

                    // Brillo verde vertical en el borde derecho solo cuando el minero está en vivo
                    if (panFraction >= 0.97f && chartIsLiveNow) {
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

                    val stepMedian = if (visiblePoints.size >= 3) {
                        val diffs = (1 until visiblePoints.size).map { visiblePoints[it].ts - visiblePoints[it - 1].ts }.sorted()
                        diffs[diffs.size / 2].coerceAtLeast(60L)
                    } else 60L
                    val breakThreshold = max(360L, max(effectiveLodSec, stepMedian) * 3L)

                    clipRect(left = 0f, top = padTop, right = w, bottom = padTop + drawH) {
                        // Barras de errores HW al fondo en un solo color uniforme y limpio
                        if (showErr) {
                            val barW = max(2.5f, (drawW / visiblePoints.size.coerceAtLeast(1).toFloat()) * 0.45f).coerceAtMost(8f)
                            val barColorSingle = hwGraphCol.copy(alpha = 0.50f)
                            for (idxB in visiblePoints.indices) {
                                val pt = visiblePoints[idxB]
                                if (pt.err <= 0) continue
                                val x = xOf(pt.ts)
                                val barH = ((pt.err.toFloat() / errMax) * (drawH * 0.28f)).coerceAtLeast(3f)
                                drawRoundRect(
                                    color = barColorSingle,
                                    topLeft = Offset(x - barW / 2f, padTop + drawH - barH),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(2f, 2f)
                                )
                            }
                        }

                        fun drawOfflineBand(x1Raw: Float, x2Raw: Float, durSecBand: Long) {
                            val x1 = x1Raw.coerceIn(0f, w)
                            val x2 = x2Raw.coerceIn(0f, w)
                            if ((x2 - x1) < 4f) return
                            drawRect(
                                color = errColor.copy(alpha = 0.09f),
                                topLeft = Offset(x1, padTop),
                                size = Size(x2 - x1, drawH)
                            )
                            if (x1 > 2f) {
                                drawLine(errColor.copy(alpha = 0.35f), Offset(x1, padTop), Offset(x1, padTop + drawH), strokeWidth = 1.2f, pathEffect = dashEffect)
                            }
                            if (x2 < w - 2f) {
                                drawLine(errColor.copy(alpha = 0.35f), Offset(x2, padTop), Offset(x2, padTop + drawH), strokeWidth = 1.2f, pathEffect = dashEffect)
                            }
                            val gapW = x2 - x1
                            val durTxt = formatGapDuration(durSecBand)
                            val pillLbl = when {
                                gapW >= with(density) { 108.dp.toPx() } -> mTrf("⏸ Desconectado (%1\$s)", durTxt)
                                gapW >= with(density) { 48.dp.toPx() } -> "⏸ $durTxt"
                                else -> ""
                            }
                            if (pillLbl.isNotEmpty()) {
                                val tw = gapLblPaint.measureText(pillLbl)
                                val pw = tw + with(density) { 12.dp.toPx() }
                                val ph = with(density) { 16.dp.toPx() }
                                val cxG = (x1 + x2) * 0.5f
                                val cyG = padTop + drawH * 0.48f
                                drawRoundRect(
                                    color = if (isLightTheme) Color(0xEEFFF1F2) else Color(0xDE1B1018),
                                    topLeft = Offset(cxG - pw * 0.5f, cyG - ph * 0.5f),
                                    size = Size(pw, ph),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawRoundRect(
                                    color = errColor.copy(alpha = 0.48f),
                                    topLeft = Offset(cxG - pw * 0.5f, cyG - ph * 0.5f),
                                    size = Size(pw, ph),
                                    cornerRadius = CornerRadius(6f, 6f),
                                    style = Stroke(width = 1.1f)
                                )
                                val gfm = gapLblPaint.fontMetrics
                                drawContext.canvas.nativeCanvas.drawText(
                                    pillLbl,
                                    cxG,
                                    cyG - (gfm.ascent + gfm.descent) * 0.5f,
                                    gapLblPaint
                                )
                            }
                        }

                        // Zonas sombreadas de desconexión idénticas a _grafico.html (sin huecos vacíos confusos)
                        if (isFullOfflineWindow || visiblePoints.isEmpty()) {
                            val totalOffDur = if (offlineAgeSec > 0L) offlineAgeSec else (maxTs - minTs)
                            drawOfflineBand(0f, w, totalOffDur)
                        } else {
                            for (idxG in 1 until visiblePoints.size) {
                                val pPrevG = visiblePoints[idxG - 1]
                                val pCurG = visiblePoints[idxG]
                                val gapSec = pCurG.ts - pPrevG.ts
                                if (gapSec > breakThreshold) {
                                    drawOfflineBand(xOf(pPrevG.ts), xOf(pCurG.ts), gapSec)
                                }
                            }
                            if (isDisconnectedLong && maxTs > visiblePoints.last().ts + breakThreshold) {
                                val tailStartTs = visiblePoints.last().ts
                                drawOfflineBand(xOf(tailStartTs), xOf(maxTs), maxTs - tailStartTs)
                            }
                        }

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
                            val climaPath = buildSmoothTempIndexedPath(visiblePoints, breakThreshold, ::xOf, ::yTempOf) { idx ->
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
                            val sensPath = buildSmoothTempIndexedPath(visiblePoints, breakThreshold, ::xOf, ::yTempOf) { idx ->
                                alignedWeather[idx]?.sensacion
                            }
                            drawPath(
                                path = sensPath,
                                color = sensColor,
                                style = Stroke(width = strokeSub, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    // Etiquetas Y flotantes con contorno ceñido 1px al borde de cada número (sin fondo cuadrado)
                    val insetX = with(density) { 5.dp.toPx() }
                    for (step in 0..gridSteps) {
                        val frac = step / gridSteps.toFloat()
                        val y = padTop + drawH - (frac * drawH)
                        val yBaseline = if (step == 0) y - with(density) { 3.dp.toPx() } else y + (axisTextSizePx * 0.35f)
                        if (showHr) {
                            val valHr = hrScaleMin + (frac * hrRange)
                            val lblHr = if (valHr >= 100.0 || valHr == 0.0) String.format(Locale.US, "%.0f", valHr)
                            else String.format(Locale.US, "%.1f", valHr)
                            drawContext.canvas.nativeCanvas.drawText(lblHr, insetX, yBaseline, hrLabelStrokePaint)
                            drawContext.canvas.nativeCanvas.drawText(lblHr, insetX, yBaseline, hrLabelPaint)
                        }
                        if (showTemp || showTMin || showAmb || showClima || showSens) {
                            val valTemp = (tempScaleMin + (frac * (tempScaleMax - tempScaleMin))).roundToInt()
                            val lblT = "${valTemp}°"
                            drawContext.canvas.nativeCanvas.drawText(lblT, w - insetX, yBaseline, tempLabelStrokePaint)
                            drawContext.canvas.nativeCanvas.drawText(lblT, w - insetX, yBaseline, tempLabelPaint)
                        }
                    }

                    // Línea Promedio TH/s (sin etiqueta "Prom ... TH/s" dentro del gráfico)
                    if (showHr && avgHr > 0.0) {
                        val yAvg = yHrOf(avgHr)
                        drawLine(
                            color = Color(0xFF60A5FA).copy(alpha = 0.55f),
                            start = Offset(0f, yAvg),
                            end = Offset(w, yAvg),
                            strokeWidth = 1.3f,
                            pathEffect = dashEffect
                        )
                    }

                    // Línea límite térmico con contorno negro de 2 px (sin marco cuadrado)
                    if ((showTemp || showTMin) && corteTemp in 45..105) {
                        val yCrit = yTempOf(corteTemp)
                        drawLine(
                            color = errColor.copy(alpha = 0.45f),
                            start = Offset(0f, yCrit),
                            end = Offset(w, yCrit),
                            strokeWidth = 1.4f,
                            pathEffect = dashEffect
                        )
                        val limLbl = if (isHydro) mTrf("Límite Hydro %1\$d°C", corteTemp) else mTrf("Límite %1\$d°C", corteTemp)
                        val txtH = with(density) { 11.dp.toPx() }
                        val hudRightOccupied = inspected != null && ((inspected.ts - minTs).toFloat() / spanTs) <= 0.52f
                        val lblBottom = (yCrit + txtH + with(density) { 2.dp.toPx() }).coerceAtMost(padTop + drawH - 2f)
                        if (hudRightOccupied) {
                            val xLeft = with(density) { 38.dp.toPx() }
                            val savedStrokeAlign = refCritStrokePaint.textAlign
                            val savedFillAlign = refCritPaint.textAlign
                            refCritStrokePaint.textAlign = Paint.Align.LEFT
                            refCritPaint.textAlign = Paint.Align.LEFT
                            drawContext.canvas.nativeCanvas.drawText(limLbl, xLeft, lblBottom, refCritStrokePaint)
                            drawContext.canvas.nativeCanvas.drawText(limLbl, xLeft, lblBottom, refCritPaint)
                            refCritStrokePaint.textAlign = savedStrokeAlign
                            refCritPaint.textAlign = savedFillAlign
                        } else {
                            val xRight = w - with(density) { 36.dp.toPx() }
                            drawContext.canvas.nativeCanvas.drawText(limLbl, xRight, lblBottom, refCritStrokePaint)
                            drawContext.canvas.nativeCanvas.drawText(limLbl, xRight, lblBottom, refCritPaint)
                        }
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
                        // Indicador visual de alto contraste (retícula + pill direccional Binance/TradingView)
                        if (focusRes != null) {
                            val focusIdVal = focusRes.first
                            val fy = focusRes.second.coerceIn(padTop + 4f, padTop + drawH - 4f)
                            val fCol = resolveFocusedSeriesColor(
                                focusIdVal, hrColor, tempColor, tMinColor, ambColor, climaColor, sensColor, hwGraphCol
                            )
                            drawLine(
                                color = fCol.copy(alpha = 0.54f),
                                start = Offset(0f, fy),
                                end = Offset(w, fy),
                                strokeWidth = 1.4f,
                                pathEffect = dashEffect
                            )
                            val cutoutCol = if (isLightTheme) Color(0xF6FFFFFF) else Color(0xF5050811)
                            drawCircle(cutoutCol, radius = with(density) { 9.5.dp.toPx() }, center = Offset(cx, fy))
                            drawCircle(fCol, radius = with(density) { 6.5.dp.toPx() }, center = Offset(cx, fy))
                            drawCircle(
                                Color.White,
                                radius = with(density) { 6.5.dp.toPx() },
                                center = Offset(cx, fy),
                                style = Stroke(width = with(density) { 1.8.dp.toPx() })
                            )
                            drawCircle(cutoutCol, radius = with(density) { 2.4.dp.toPx() }, center = Offset(cx, fy))

                            // Callout flotante compacto de 2 líneas (valor + nombre de métrica en letras más pequeñas)
                            val badgeTxt = resolveFocusedSeriesBadgeText(focusIdVal, pt, inspectedWeather, unidad, inspectedHwInfo)
                            val badgeSubTxt = resolveFocusedSeriesSubLabel(focusIdVal, unidad, isHydro, inspectedHwInfo)
                            val callPaint = Paint().apply {
                                isAntiAlias = true
                                textSize = with(density) { 8.4.sp.toPx() }
                                color = (if (isLightTheme) Color(0xFF0F172A) else Color(0xFFF8FAFC)).toArgb()
                                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                                textAlign = Paint.Align.LEFT
                            }
                            val callSubPaint = Paint().apply {
                                isAntiAlias = true
                                textSize = with(density) { 6.8.sp.toPx() }
                                color = (if (isLightTheme) Color(0xFF475569) else Color(0xFF94A3B8)).toArgb()
                                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                                textAlign = Paint.Align.LEFT
                            }
                            val valW = callPaint.measureText(badgeTxt)
                            val subW = callSubPaint.measureText(badgeSubTxt)
                            val pillH = with(density) { 23.5.dp.toPx() }
                            val padPx = with(density) { 6.dp.toPx() }
                            val dotSpPx = with(density) { 7.5.dp.toPx() }
                            val pillW = (max(valW + dotSpPx, subW) + padPx * 2).coerceAtLeast(with(density) { 46.dp.toPx() })
                            val neckDist = with(density) { 14.dp.toPx() }
                            val tipDist = with(density) { 8.dp.toPx() }
                            val hudOnLeft = ((pt.ts - minTs).toFloat() / spanTs).coerceIn(0f, 1f) > 0.52f
                            val hudGuardDist = with(density) { (hudMaxW + 16.dp).toPx() }
                            val hudGuardRightX = w - hudGuardDist
                            val hudGuardLeftX = hudGuardDist
                            val rightClear = (cx + neckDist + pillW) < (if (!hudOnLeft) hudGuardRightX else w - 4f)
                            val leftClear = (cx - neckDist - pillW) > (if (hudOnLeft) hudGuardLeftX else 4f)
                            val placeCallLeft = when {
                                !hudOnLeft && !rightClear && leftClear -> true
                                hudOnLeft && !leftClear && rightClear -> false
                                else -> (cx > w * 0.56f && (cx - neckDist - pillW) > 4f) || (cx + neckDist + pillW > w - 4f)
                            }
                            val tipDir = if (placeCallLeft) -1f else 1f
                            val neckX = (cx + tipDir * neckDist).coerceIn(
                                if (tipDir > 0f) tipDist + 4f else pillW + 4f,
                                if (tipDir > 0f) w - pillW - 4f else w - tipDist - 4f
                            )
                            val boxLeft = if (tipDir > 0f) neckX else neckX - pillW
                            val boxRight = boxLeft + pillW
                            val boxTop = (fy - pillH * 0.5f).coerceIn(padTop + 2f, padTop + drawH - pillH - 2f)
                            val boxBot = boxTop + pillH
                            val tipY = fy.coerceIn(boxTop + 3f, boxBot - 3f)
                            val tipX = if (tipDir > 0f) max(cx + tipDist, boxLeft - with(density) { 7.dp.toPx() }) else min(cx - tipDist, boxRight + with(density) { 7.dp.toPx() })
                            val cr = with(density) { 5.dp.toPx() }
                            val nibHalf = with(density) { 4.dp.toPx() }
                            val nibTop = (tipY - nibHalf).coerceAtLeast(boxTop + cr * 0.6f)
                            val nibBot = (tipY + nibHalf).coerceAtMost(boxBot - cr * 0.6f)

                            val badgePath = Path().apply {
                                if (tipDir > 0f) {
                                    moveTo(boxLeft + cr, boxTop)
                                    lineTo(boxRight - cr, boxTop)
                                    quadraticBezierTo(boxRight, boxTop, boxRight, boxTop + cr)
                                    lineTo(boxRight, boxBot - cr)
                                    quadraticBezierTo(boxRight, boxBot, boxRight - cr, boxBot)
                                    lineTo(boxLeft + cr, boxBot)
                                    quadraticBezierTo(boxLeft, boxBot, boxLeft, boxBot - cr)
                                    lineTo(boxLeft, nibBot)
                                    lineTo(tipX, tipY)
                                    lineTo(boxLeft, nibTop)
                                    lineTo(boxLeft, boxTop + cr)
                                    quadraticBezierTo(boxLeft, boxTop, boxLeft + cr, boxTop)
                                    close()
                                } else {
                                    moveTo(boxLeft + cr, boxTop)
                                    lineTo(boxRight - cr, boxTop)
                                    quadraticBezierTo(boxRight, boxTop, boxRight, boxTop + cr)
                                    lineTo(boxRight, nibTop)
                                    lineTo(tipX, tipY)
                                    lineTo(boxRight, nibBot)
                                    lineTo(boxRight, boxBot - cr)
                                    quadraticBezierTo(boxRight, boxBot, boxRight - cr, boxBot)
                                    lineTo(boxLeft + cr, boxBot)
                                    quadraticBezierTo(boxLeft, boxBot, boxLeft, boxBot - cr)
                                    lineTo(boxLeft, boxTop + cr)
                                    quadraticBezierTo(boxLeft, boxTop, boxLeft + cr, boxTop)
                                    close()
                                }
                            }
                            drawPath(badgePath, Color.Black.copy(alpha = 0.45f))
                            drawPath(badgePath, if (isLightTheme) Color(0xFAFFFFFF) else Color(0xF6070B14))
                            drawPath(
                                badgePath,
                                color = if (isLightTheme) Color(0xFF0F172A) else Color.White.copy(alpha = 0.94f),
                                style = Stroke(width = with(density) { 1.5.dp.toPx() }, join = StrokeJoin.Round)
                            )
                            drawPath(
                                badgePath,
                                color = fCol.copy(alpha = 0.78f),
                                style = Stroke(width = with(density) { 0.8.dp.toPx() }, join = StrokeJoin.Round)
                            )
                            val line1Cy = boxTop + pillH * 0.34f
                            val line2Cy = boxTop + pillH * 0.73f
                            val dotCx = boxLeft + padPx + with(density) { 2.2.dp.toPx() }
                            drawCircle(fCol, radius = with(density) { 2.4.dp.toPx() }, center = Offset(dotCx, line1Cy))
                            val fm1 = callPaint.fontMetrics
                            val fm2 = callSubPaint.fontMetrics
                            drawContext.canvas.nativeCanvas.drawText(
                                badgeTxt,
                                boxLeft + padPx + dotSpPx,
                                line1Cy - (fm1.ascent + fm1.descent) * 0.5f,
                                callPaint
                            )
                            drawContext.canvas.nativeCanvas.drawText(
                                badgeSubTxt,
                                boxLeft + padPx,
                                line2Cy - (fm2.ascent + fm2.descent) * 0.5f,
                                callSubPaint
                            )
                        }
                    }
                }

                // Pill indicador de paneo horizontal y "Ir a Ahora" cuando hay zoom activo
                if (zoomFactor > 1.05f && inspected == null) {
                    Text(
                        text = trf("◀ Desliza · %1\$sx", String.format(Locale.US, "%.1f", zoomFactor)),
                        color = climaColor,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(bottom = 26.dp, start = 10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xD90A1220))
                            .border(1.dp, climaColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 8.dp, vertical = 3.5.dp)
                    )
                }
                if (zoomFactor > 1.05f && panFraction < 0.97f) {
                    Text(
                        text = tr("Ir a Ahora ▸"),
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

                // Badge discreto "En vivo (hora)" solo dentro del lienzo cuando NO hay HUD activo
                if (inspected == null) {
                    if (zoomFactor > 1.05f && panFraction <= 0.02f) {
                        Text(
                            text = tr("◂ Inicio del periodo"),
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
                        val badgeTxt = if (chartIsLiveNow) {
                            trf("● En vivo (%1\$s)", liveClock)
                        } else {
                            trf("⏸ Desconectado (%1\$s)", formatGapDuration(offlineAgeSec))
                        }
                        val badgeCol = if (chartIsLiveNow) greenColor else errColor
                        val badgeBgCol = if (chartIsLiveNow) Color(0xBF0A1512) else Color(0xD81E1016)
                        Text(
                            text = badgeTxt,
                            color = badgeCol,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 34.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(badgeBgCol)
                                .border(1.dp, badgeCol.copy(alpha = 0.42f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }

                // HUD Flotante Compacto estilo Binance adaptable a ancho de pantalla e idioma (sin Δ redundante)
                if (inspected != null) {
                    val normX = ((inspected.ts - minTs).toFloat() / spanTs).coerceIn(0f, 1f)
                    val placeLeft = normX > 0.52f
                    val timeLabel = fmtTime.format(Date(inspected.ts * 1000L))
                    val cadsTooltip = remember(inspected, liveCadenas, selectedIndex, visiblePoints.size, panFraction, isHydro) {
                        resolveHudPlacasList(
                            inspected,
                            liveCadenas,
                            selectedIndex == visiblePoints.lastIndex && panFraction >= 0.97f,
                            isHydro
                        )
                    }
                    val hasValidCadsTooltip = remember(cadsTooltip) {
                        cadsTooltip.any { it.tempChip in 1..149 || it.tempSec in 1..149 }
                    }
                    val hudInnerMaxPx = with(density) { (hudMaxW - 14.dp).toPx() }
                    val mLblPaint = remember(density) {
                        Paint().apply {
                            isAntiAlias = true
                            textSize = with(density) { 9.sp.toPx() }
                            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                        }
                    }
                    val mValPaint = remember(density) {
                        Paint().apply {
                            isAntiAlias = true
                            textSize = with(density) { 9.2.sp.toPx() }
                            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        }
                    }
                    val fixedRowChromePx = with(density) { 21.dp.toPx() }
                    val focusArrowReservePx = with(density) { 18.dp.toPx() }
                    val hasFocus = focusedSeriesId != null
                    fun fRow(id: String) = focusedSeriesId == id
                    fun dRow(id: String) = hasFocus && focusedSeriesId != id
                    fun fitLbl(id: String, valTxt: String): String = pickAdaptiveHudLabel(
                        candidates = resolveHudLabelCandidates(id, isHydro),
                        valueText = valTxt,
                        maxContentWidthPx = hudInnerMaxPx - fixedRowChromePx - (if (fRow(id)) focusArrowReservePx else 0f),
                        labelPaint = mLblPaint,
                        valuePaint = mValPaint
                    )
                    Column(
                        modifier = Modifier
                            .align(if (placeLeft) Alignment.TopStart else Alignment.TopEnd)
                            .padding(
                                top = 6.dp,
                                start = if (placeLeft) 26.dp else 6.dp,
                                end = if (placeLeft) 6.dp else 26.dp
                            )
                            .width(IntrinsicSize.Max)
                            .widthIn(min = hudMinW, max = hudMaxW)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (isLightTheme) Color(0xF0FFFFFF) else Color(0xE2080C15))
                            .border(1.dp, borderCol, RoundedCornerShape(7.dp))
                            .padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalArrangement = Arrangement.spacedBy(1.5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = timeLabel,
                                color = textMain,
                                fontSize = 9.2.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "✕",
                                color = textMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        selectedIndex = null
                                        selectedTouchY = null
                                    }
                                    .padding(horizontal = 3.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.7.dp)
                                .background(borderCol.copy(alpha = 0.5f))
                        )
                        val shortUnit = unidad.substringBefore("/").ifEmpty { unidad }
                        if (inspected.hr <= 0.0) {
                            val hrZeroVal = trf("0 %1\$s (Apag.)", shortUnit)
                            ChartHudMetricRow(errColor, fitLbl("hr", hrZeroVal), hrZeroVal, errColor, fRow("hr"), dRow("hr"), isLightTheme)
                            if (inspected.temp > 5) {
                                val tMxVal = "${inspected.temp}°C"
                                ChartHudMetricRow(tempColor, fitLbl("tmax", tMxVal), tMxVal, tempColor, fRow("tmax"), dRow("tmax"), isLightTheme)
                            }
                            if (hasValidCadsTooltip && (inspected.temp > 5 || selectedIndex == visiblePoints.lastIndex)) {
                                ChartHudPlacasColumn(placas = cadsTooltip, isHydro = isHydro, textMuted = textMuted)
                            }
                            inspectedWeather?.let { ws ->
                                if (showSens) {
                                    val sVal = "${ws.sensacion}°C"
                                    ChartHudMetricRow(sensColor, fitLbl("sens", sVal), sVal, sensColor, fRow("sens"), dRow("sens"), isLightTheme)
                                }
                                if (showClima) {
                                    val cVal = "${ws.temp}°C"
                                    ChartHudMetricRow(climaColor, fitLbl("clima", cVal), cVal, climaColor, fRow("clima"), dRow("clima"), isLightTheme)
                                }
                            }
                            Text(
                                text = tr("⚠ Sin minar"),
                                color = errColor,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(errColor.copy(alpha = 0.16f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        } else {
                            val hrVal = "${String.format(Locale.US, "%.1f", inspected.hr)} $shortUnit"
                            ChartHudMetricRow(hrColor, fitLbl("hr", hrVal), hrVal, Color(0xFF60A5FA), fRow("hr"), dRow("hr"), isLightTheme)
                            if (inspected.temp > 5 || hasValidCadsTooltip) {
                                if (inspected.temp > 5) {
                                    val tMxVal = "${inspected.temp}°C"
                                    ChartHudMetricRow(tempColor, fitLbl("tmax", tMxVal), tMxVal, tempColor, fRow("tmax"), dRow("tmax"), isLightTheme)
                                }
                                if (hasValidCadsTooltip) {
                                    ChartHudPlacasColumn(placas = cadsTooltip, isHydro = isHydro, textMuted = textMuted)
                                }
                            }
                            inspected.tempMin?.takeIf { it > 10 }?.let { tm ->
                                val tMnVal = "${tm}°C"
                                ChartHudMetricRow(tMinColor, fitLbl("tmin", tMnVal), tMnVal, tMinColor, fRow("tmin"), dRow("tmin"), isLightTheme)
                            }
                            inspected.amb?.takeIf { it > 0 }?.let { am ->
                                val ambVal = "${am}°C"
                                ChartHudMetricRow(ambColor, fitLbl("amb", ambVal), ambVal, ambColor, fRow("amb"), dRow("amb"), isLightTheme)
                            }
                            inspectedWeather?.let { ws ->
                                if (showSens) {
                                    val sVal = "${ws.sensacion}°C"
                                    ChartHudMetricRow(sensColor, fitLbl("sens", sVal), sVal, sensColor, fRow("sens"), dRow("sens"), isLightTheme)
                                }
                                if (showClima) {
                                    val cVal = "${ws.temp}°C"
                                    ChartHudMetricRow(climaColor, fitLbl("clima", cVal), cVal, climaColor, fRow("clima"), dRow("clima"), isLightTheme)
                                }
                            }
                            val hwInfo = inspectedHwInfo ?: computeHwRateInfo(inspected.err, inspectedDeltaSec, inspected.hr, unidad)
                            val hwDotAndValCol = hwGraphCol
                            val hwMainTxt = if (inspected.err <= 0) "0/min" else hwInfo.compactText
                            val errDimmed = dRow("err")
                            ChartHudMetricRow(hwDotAndValCol, fitLbl("err", hwMainTxt), hwMainTxt, hwDotAndValCol, fRow("err"), errDimmed, isLightTheme)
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun FarmLocationModalDialog(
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
    val safeLat = if (abs(initialLat) > 0.001) initialLat else -17.7833
    val safeLon = if (abs(initialLon) > 0.001) initialLon else -63.1821
    var searchTxt by remember { mutableStateOf(initialCity) }
    var searching by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var mapLayer by remember { mutableStateOf("satelite") }
    var results by remember { mutableStateOf<List<GeoSearchResult>>(emptyList()) }
    var selectedLat by remember { mutableStateOf(safeLat) }
    var selectedLon by remember { mutableStateOf(safeLon) }
    var selectedCity by remember { mutableStateOf(initialCity.ifEmpty { "Santa Cruz de la Sierra" }) }
    var selectedCountry by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf(mTr("Toca el mapa de Google o arrastra el pin")) }
    var webMapView by remember { mutableStateOf<WebView?>(null) }
    var showGpsDisclosure by remember { mutableStateOf(false) }

    val aplicarGpsTelefono: () -> Unit = {
        scope.launch {
            val coords = readPhoneBestLocation(context)
            if (coords == null) {
                statusMsg = mTr("Activa permiso GPS o toca directo en el mapa")
            } else {
                selectedLat = coords.first
                selectedLon = coords.second
                webMapView?.evaluateJavascript("window.moverPin(${coords.first}, ${coords.second}, 15);", null)
                val rev = reverseGeocodeCity(coords.first, coords.second)
                if (rev != null) {
                    selectedCity = rev.first
                    selectedCountry = rev.second
                    searchTxt = rev.first
                }
                statusMsg = mTr("GPS del teléfono detectado")
                results = emptyList()
            }
        }
    }

    val gpsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants.values.any { it }
        if (ok) {
            aplicarGpsTelefono()
        } else {
            statusMsg = mTr("Puedes buscar tu ciudad arriba o tocar directo el mapa")
        }
    }

    if (showGpsDisclosure) {
        AlertDialog(
            onDismissRequest = { showGpsDisclosure = false },
            containerColor = palette.card,
            title = {
                Text(tr("Ubicación GPS de la Granja (Opcional)"), color = palette.textMain, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = tr("MinerGris solicita acceso opcional a la ubicación de tu teléfono únicamente para fijar las coordenadas de tu granja y obtener el clima exterior. Puedes cancelarlo y elegir la ubicación manualmente en el mapa."),
                    color = palette.textSec,
                    fontSize = 12.5.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGpsDisclosure = false
                        gpsPermLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.blue)
                ) {
                    Text(tr("Continuar"), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGpsDisclosure = false }) {
                    Text(tr("Ahora no"), color = palette.textSec)
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .widthIn(max = 500.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    MgVectorIcon(icon = MgIconType.LOCATION, tint = palette.cyan, size = 16.dp)
                    Text(tr("Mapa GPS de la Granja"), color = palette.textMain, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "✕",
                    color = palette.textMuted,
                    fontSize = 16.sp,
                    modifier = Modifier.clickable { onDismiss() }.padding(4.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProInputField(
                    value = searchTxt,
                    onValueChange = { searchTxt = it },
                    placeholder = tr("Buscar ciudad o dirección..."),
                    palette = palette,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(palette.blue)
                        .clickable {
                            if (searchTxt.trim().length < 2 || searching) return@clickable
                            scope.launch {
                                searching = true
                                statusMsg = mTr("Buscando en el mapa...")
                                results = searchCitiesOpenMeteo(searchTxt)
                                searching = false
                                if (results.isEmpty()) statusMsg = mTrf("Sin resultados para '%1\$s'", searchTxt.trim())
                                else statusMsg = mTr("Selecciona una ciudad o toca el mapa")
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    MgVectorIcon(icon = MgIconType.SEARCH, tint = Color.White, size = 16.dp)
                }
                Row(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(palette.well)
                        .border(1.dp, palette.cyan.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                        .clickable {
                            val fineOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            val coarseOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                            if (fineOk || coarseOk) {
                                aplicarGpsTelefono()
                            } else {
                                showGpsDisclosure = true
                            }
                        }
                        .padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MgVectorIcon(icon = MgIconType.LOCATION, tint = palette.cyan, size = 13.dp)
                    Text(tr("Mi GPS"), color = palette.cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (results.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 120.dp)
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
                                    statusMsg = "${item.name}, ${item.country}"
                                    webMapView?.evaluateJavascript("window.moverPin(${item.lat}, ${item.lon}, 13);", null)
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = listOf(item.name, item.admin1, item.country).filter { it.isNotEmpty() }.joinToString(", "),
                                color = palette.textMain,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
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

            // Mapa interactivo Google Maps (Satélite Híbrido / Mapa Calles)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(255.dp)
                    .background(palette.wellDeep)
                    .border(1.dp, palette.border)
            ) {
                AndroidView(
                    factory = { ctxWv ->
                        WebView(ctxWv).apply {
                            layoutParams = android.view.ViewGroup.LayoutParams(
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                                android.view.ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setLayerType(android.view.View.LAYER_TYPE_SOFTWARE, null)
                            setBackgroundColor(android.graphics.Color.parseColor("#0B0E17"))
                            webChromeClient = WebChromeClient()
                            webViewClient = WebViewClient()
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadsImagesAutomatically = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.userAgentString = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36"
                            addJavascriptInterface(object {
                                @JavascriptInterface
                                fun onMapPick(latVal: Double, lonVal: Double) {
                                    scope.launch {
                                        selectedLat = latVal
                                        selectedLon = lonVal
                                        statusMsg = mTr("Detectando ciudad...")
                                        val rev = reverseGeocodeCity(latVal, lonVal)
                                        if (rev != null) {
                                            selectedCity = rev.first
                                            selectedCountry = rev.second
                                            searchTxt = rev.first
                                            statusMsg = "${rev.first}, ${rev.second}"
                                        } else {
                                            statusMsg = "${String.format(Locale.US, "%.4f", latVal)}, ${String.format(Locale.US, "%.4f", lonVal)}"
                                        }
                                    }
                                }
                            }, "AndroidMapBridge")

                            val htmlMapa = buildGoogleMapsLeafletHtml(safeLat, safeLon)
                            loadDataWithBaseURL("https://elminerogris.com/", htmlMapa, "text/html", "UTF-8", null)
                            webMapView = this
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Conmutador Satélite / Mapa Google arriba a la derecha
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xD90A0E17))
                        .border(1.dp, Color(0x4D38BDF8), RoundedCornerShape(8.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf("satelite" to tr("Satélite"), "mapa" to tr("Mapa")).forEach { (id, lbl) ->
                        val active = mapLayer == id
                        Text(
                            text = lbl,
                            color = if (active) Color(0xFF05070C) else Color(0xFFE2E8F0),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) palette.cyan else Color.Transparent)
                                .clickable {
                                    mapLayer = id
                                    webMapView?.evaluateJavascript("window.cambiarCapa('$id');", null)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Solo resumen limpio de la ubicación seleccionada
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(palette.well)
                    .border(1.dp, palette.borderSubtle, RoundedCornerShape(9.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (selectedCountry.isNotEmpty()) "$selectedCity, $selectedCountry" else selectedCity,
                        color = palette.cyan,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(statusMsg, color = palette.textMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    Text(tr("Cancelar"), color = palette.textSec, fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        if (saving) return@Button
                        if (apiKey.isEmpty()) {
                            onSaved(selectedLat, selectedLon, selectedCity, mTr("Ubicación actualizada"))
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
                                val nomSede = res.data?.optString("nombre_sede", mTr("Granja")) ?: mTr("Granja")
                                onSaved(selectedLat, selectedLon, selectedCity, mTrf("%1\$s: %2\$s guardado", nomSede, selectedCity))
                            } else {
                                onError(res.errorMsg ?: mTr("Error guardando ubicación GPS"))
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
                        text = if (saving) tr("Guardando...") else tr("Guardar Ubicación"),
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
private fun ChartHudMetricRow(
    dotColor: Color,
    metricLabel: String,
    valueText: String,
    textColor: Color,
    focused: Boolean = false,
    dimmed: Boolean = false,
    isLightTheme: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (focused) {
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(dotColor.copy(alpha = 0.18f))
                        .padding(horizontal = 3.dp, vertical = 1.dp)
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(if (focused) 6.5.dp else 5.5.dp)
                    .clip(CircleShape)
                    .background(if (dimmed) dotColor.copy(alpha = 0.42f) else dotColor)
            )
            Text(
                text = metricLabel,
                color = if (dimmed) textColor.copy(alpha = 0.48f) else textColor.copy(alpha = 0.85f),
                fontSize = 9.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
        }
        Spacer(modifier = Modifier.width(5.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = valueText,
                color = if (dimmed) textColor.copy(alpha = 0.52f) else textColor,
                fontSize = 9.2.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (focused) {
                ChartHudFocusArrow(color = dotColor, isLightTheme = isLightTheme)
            }
        }
    }
}

@Composable
private fun ChartHudFocusArrow(
    color: Color,
    isLightTheme: Boolean
) {
    Canvas(modifier = Modifier.size(width = 13.dp, height = 10.dp)) {
        val w = size.width
        val h = size.height
        val cy = h * 0.5f
        val arrowPath = Path().apply {
            moveTo(0.8f, cy)
            lineTo(w * 0.88f, 0.8f)
            lineTo(w * 0.65f, cy)
            lineTo(w * 0.88f, h - 0.8f)
            close()
        }
        drawPath(
            path = arrowPath,
            color = if (isLightTheme) Color(0xFF0F172A) else Color(0xFF04070E),
            style = Stroke(width = 2.4f, join = StrokeJoin.Round)
        )
        drawPath(path = arrowPath, color = color)
        val corePath = Path().apply {
            moveTo(w * 0.25f, cy)
            lineTo(w * 0.72f, h * 0.30f)
            lineTo(w * 0.57f, cy)
            lineTo(w * 0.72f, h * 0.70f)
            close()
        }
        drawPath(path = corePath, color = Color.White.copy(alpha = 0.92f))
    }
}

private fun resolveFocusedSeriesColor(
    focusId: String,
    hrColor: Color,
    tempColor: Color,
    tMinColor: Color,
    ambColor: Color,
    climaColor: Color,
    sensColor: Color,
    errColor: Color
): Color = when (focusId) {
    "hr" -> hrColor
    "tmax" -> tempColor
    "tmin" -> tMinColor
    "amb" -> ambColor
    "clima" -> climaColor
    "sens" -> sensColor
    else -> errColor
}

@Composable
private fun ChartHudPlacasColumn(
    placas: List<PlacaTempPoint>,
    isHydro: Boolean,
    textMuted: Color
) {
    val secTag = if (isHydro) tr("Salida") else "PCB"
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp),
        verticalArrangement = Arrangement.spacedBy(0.5.dp)
    ) {
        placas.forEach { pl ->
            val tcTxt = if (pl.tempChip in 1..149) "${pl.tempChip}°" else "--"
            val tpTxt = if (pl.tempSec in 1..149) "${pl.tempSec}°" else "--"
            if (tcTxt != "--" || tpTxt != "--") {
                AutoSizeSingleLineText(
                    text = "P${pl.id}: $tcTxt | $secTag $tpTxt",
                    color = textMuted,
                    maxFontSize = 8.sp,
                    minFontSize = 6.5.sp,
                    fontFamily = FontFamily.Monospace,
                    safetyPaddingDp = 0.dp
                )
            }
        }
    }
}

private fun resolveFocusedSeriesBadgeText(
    focusId: String,
    pt: GrafPunto,
    ws: WeatherSample?,
    unidad: String,
    hwInfo: HwRateInfo? = null
): String {
    val shortUnit = unidad.substringBefore("/").ifEmpty { unidad }
    return when (focusId) {
        "hr" -> "${String.format(Locale.US, "%.1f", pt.hr)} $shortUnit"
        "tmax" -> "${pt.temp}°C"
        "tmin" -> "${pt.tempMin ?: "--"}°C"
        "amb" -> "${pt.amb ?: "--"}°C"
        "clima" -> "${ws?.temp ?: "--"}°C"
        "sens" -> "${ws?.sensacion ?: "--"}°C"
        else -> if (hwInfo != null) "${hwInfo.count} · ${hwInfo.rateOnlyText}" else "${pt.err} HW"
    }
}

private fun resolveHudLabelCandidates(id: String, isHydro: Boolean): List<String> = when (id) {
    "hr" -> listOf(mTr("Hashrate"), mTr("Hash"))
    "tmax" -> listOf(mTr("Temp Máx"), mTr("T. Máx"), mTr("Máx"))
    "tmin" -> if (isHydro) listOf(mTr("Agua Salida"), mTr("A. Salida"), mTr("Salida"), mTr("Sal")) else listOf(mTr("Temp Mín"), mTr("Mín PCB"), "PCB")
    "amb" -> if (isHydro) listOf(mTr("Agua Entrada"), mTr("A. Entrada"), mTr("Entrada"), mTr("Ent")) else listOf(mTr("Entrada/Amb"), mTr("Ambiente"), mTr("Amb"))
    "sens" -> listOf(mTr("Sensación"), mTr("Sens."))
    "clima" -> listOf(mTr("Clima Granja"), mTr("Clima"))
    else -> listOf(mTr("Err. HW"), "HW")
}

private fun pickAdaptiveHudLabel(
    candidates: List<String>,
    valueText: String,
    maxContentWidthPx: Float,
    labelPaint: Paint,
    valuePaint: Paint
): String {
    val valW = valuePaint.measureText(valueText)
    for (cand in candidates) {
        if (labelPaint.measureText(cand) + valW <= maxContentWidthPx) {
            return cand
        }
    }
    return candidates.lastOrNull().orEmpty()
}

private fun resolveFocusedSeriesSubLabel(
    focusId: String,
    unidad: String,
    isHydro: Boolean,
    hwInfo: HwRateInfo? = null
): String = when (focusId) {
    "hr" -> mTrf("Hashrate %1\$s", unidad)
    "tmax" -> mTr("Temp Máx °C")
    "tmin" -> if (isHydro) mTr("Agua Salida °C") else mTr("Temp Mín PCB")
    "amb" -> if (isHydro) mTr("Agua Entrada °C") else mTr("Entrada/Amb °C")
    "clima" -> mTr("Clima Granja °C")
    "sens" -> mTr("Sensación °C")
    else -> if (hwInfo != null) {
        hwInfo.pctText?.let { mTrf("HW %1\$s · %2\$s", it, hwInfo.severityLabel) } ?: mTrf("Errores HW · %1\$s", hwInfo.severityLabel)
    } else mTr("Errores HW")
}

private data class DownsampledChartResult(
    val points: List<GrafPunto>,
    val bucketSecs: List<Long>,
    val lodSec: Long
)

private fun formatGapDuration(sec: Long): String {
    val s = sec.coerceAtLeast(60L)
    val d = s / 86400L
    val h = (s % 86400L) / 3600L
    val m = (s % 3600L) / 60L
    return when {
        d > 0 -> if (h > 0) "${d}d ${h}h" else "${d}d"
        h > 0 -> if (m > 0) "${h}h ${m}m" else "${h}h"
        else -> "${m.coerceAtLeast(1L)}m"
    }
}

private fun downsampleChartPoints(
    points: List<GrafPunto>,
    stepSec: Int,
    windowSpanHintSec: Long = 0L
): DownsampledChartResult {
    // Limpiar lecturas muertas (0 TH y <= 5°C) para evitar caídas verticales falsas al desconectarse, igual que Web
    val validPts = points.filterNot { it.hr <= 0.0 && it.temp <= 5 }
    val cleanPts = if (validPts.size >= 2) validPts else points

    val minRawStep = stepSec.toLong().coerceAtLeast(60L)
    val allowedSteps = listOf(60L, 120L, 180L, 300L, 600L, 900L, 1800L, 3600L, 7200L, 14400L, 21600L)
    if (cleanPts.size < 2) {
        val hintStep = if (windowSpanHintSec > 0L) {
            val tgt = max(minRawStep, windowSpanHintSec / 120L)
            allowedSteps.firstOrNull { it >= tgt } ?: allowedSteps.last()
        } else minRawStep
        return DownsampledChartResult(cleanPts, List(cleanPts.size) { hintStep }, hintStep)
    }

    val rawMedian = if (cleanPts.size >= 3) {
        val diffs = (1 until cleanPts.size).map { (cleanPts[it].ts - cleanPts[it - 1].ts).coerceAtLeast(1L) }.sorted()
        diffs[diffs.size / 2].coerceAtLeast(minRawStep)
    } else minRawStep

    val ptsSpan = (cleanPts.last().ts - cleanPts.first().ts).coerceAtLeast(rawMedian)
    val totalSpan = max(ptsSpan, windowSpanHintSec)
    val targetMaxPts = 120L
    val desiredMinStep = if (cleanPts.size > 16 || windowSpanHintSec > 0L) max(rawMedian, totalSpan / targetMaxPts) else rawMedian
    val chosenStep = allowedSteps.firstOrNull { it >= desiredMinStep } ?: allowedSteps.last()

    if (cleanPts.size < 14 || chosenStep <= rawMedian) {
        val secs = cleanPts.indices.map { i ->
            if (i > 0) (cleanPts[i].ts - cleanPts[i - 1].ts).coerceIn(rawMedian, max(360L, rawMedian * 3L))
            else rawMedian
        }
        return DownsampledChartResult(cleanPts, secs, rawMedian)
    }

    val rawBreakGap = max(360L, rawMedian * 3L)

    // Dividir en segmentos continuos sin cruzar huecos reales de desconexión
    val runs = mutableListOf<List<GrafPunto>>()
    var runStart = 0
    for (i in 1 until cleanPts.size) {
        if ((cleanPts[i].ts - cleanPts[i - 1].ts) > rawBreakGap) {
            runs.add(cleanPts.subList(runStart, i))
            runStart = i
        }
    }
    runs.add(cleanPts.subList(runStart, cleanPts.size))

    val outPts = ArrayList<GrafPunto>((cleanPts.size / 2).coerceAtLeast(16))
    val outSecs = ArrayList<Long>((cleanPts.size / 2).coerceAtLeast(16))
    for (run in runs) {
        val buckets = LinkedHashMap<Long, MutableList<GrafPunto>>()
        for (pt in run) {
            val bKey = (pt.ts / chosenStep) * chosenStep
            buckets.getOrPut(bKey) { ArrayList(4) }.add(pt)
        }
        for (chunk in buckets.values) {
            if (chunk.size == 1) {
                outPts.add(chunk[0])
                outSecs.add(rawMedian)
            } else {
                val peakItem = chunk.maxByOrNull { it.temp } ?: chunk.last()
                val posHr = chunk.filter { it.hr > 0.0 }
                val hrVal = when {
                    posHr.isEmpty() -> 0.0
                    posHr.size == chunk.size -> posHr.sumOf { it.hr } / posHr.size.toDouble()
                    else -> chunk.last().hr
                }
                val tMinVal = peakItem.tempMin?.takeIf { it > 10 }
                    ?: chunk.mapNotNull { it.tempMin?.takeIf { v -> v > 10 } }
                        .takeIf { it.isNotEmpty() }
                        ?.let { (it.sum().toDouble() / it.size).roundToInt() }
                val ambVal = chunk.mapNotNull { it.amb?.takeIf { v -> v > 0 } }
                    .takeIf { it.isNotEmpty() }
                    ?.let { (it.sum().toDouble() / it.size).roundToInt() }
                val placasVal = peakItem.placas.ifEmpty {
                    chunk.lastOrNull { it.placas.isNotEmpty() }?.placas ?: emptyList()
                }
                val errSum = chunk.sumOf { max(0, it.err) }
                val bucketSpan = max(rawMedian, chunk.size.toLong() * rawMedian)
                outPts.add(
                    GrafPunto(
                        ts = chunk.last().ts,
                        hr = hrVal,
                        temp = peakItem.temp,
                        amb = ambVal,
                        err = errSum,
                        tempMin = tMinVal,
                        placas = placasVal
                    )
                )
                outSecs.add(bucketSpan)
            }
        }
    }
    return DownsampledChartResult(outPts, outSecs, chosenStep)
}

private fun resolveHudPlacasList(
    inspected: GrafPunto,
    liveCadenas: List<CadenaInfo>,
    isLiveTail: Boolean,
    isHydro: Boolean
): List<PlacaTempPoint> {
    if (inspected.placas.isNotEmpty()) return inspected.placas
    if (liveCadenas.isEmpty() || (inspected.hr <= 0.0 && inspected.temp <= 5)) return emptyList()
    if (isLiveTail) {
        return liveCadenas.map { PlacaTempPoint(it.id, it.tempChip, it.tempPcb) }
    }
    // Reconstruir perfil térmico de cada placa acorde a Temp Máx / Mín histórica real cuando BD no retuvo detalle
    val livePeakChip = liveCadenas.maxOfOrNull { it.tempChip }?.takeIf { it > 0 } ?: inspected.temp
    val ptPeak = inspected.temp.takeIf { it > 5 } ?: livePeakChip
    return liveCadenas.map { c ->
        val offset = (livePeakChip - c.tempChip).coerceIn(0, 15)
        val estChip = (ptPeak - offset).coerceIn(10, 130)
        val estSec = if (isHydro && (inspected.tempMin ?: 0) > 10) {
            inspected.tempMin!!
        } else {
            val liveSpread = if (c.tempChip > 0 && c.tempPcb > 0) (c.tempChip - c.tempPcb).coerceIn(2, 22) else 5
            val minCap = inspected.tempMin?.takeIf { it in 10..estChip }
            val calcPcb = (estChip - liveSpread).coerceAtLeast(10)
            if (minCap != null) max(minCap, calcPcb) else calcPcb
        }
        PlacaTempPoint(c.id, estChip, estSec)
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
    breakThreshold: Long,
    xOf: (Long) -> Float,
    yTempOf: (Int) -> Float,
    selector: (Int) -> Int?
): Path {
    val path = Path()
    var prevX = 0f
    var prevY = 0f
    var prevTs = 0L
    var segOpen = false
    for (idx in points.indices) {
        val valT = selector(idx)
        if (valT == null) {
            segOpen = false
            continue
        }
        val pt = points[idx]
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

private fun detectFocusedChartSeries(
    touchY: Float?,
    padTop: Float,
    drawH: Float,
    pt: GrafPunto?,
    ws: WeatherSample?,
    showHr: Boolean,
    showTemp: Boolean,
    showTMin: Boolean,
    showAmb: Boolean,
    showClima: Boolean,
    showSens: Boolean,
    showErr: Boolean,
    hrScaleMin: Double,
    hrRange: Double,
    tempScaleMin: Float,
    tempScaleMax: Float,
    errMax: Float,
    thresholdPx: Float
): Pair<String, Float>? {
    if (touchY == null || pt == null) return null
    fun yHr(v: Double): Float {
        val norm = ((v - hrScaleMin) / hrRange).toFloat().coerceIn(0f, 1f)
        return padTop + drawH - (norm * drawH)
    }
    fun yTmp(v: Int): Float {
        val norm = ((v.toFloat() - tempScaleMin) / (tempScaleMax - tempScaleMin)).coerceIn(0f, 1f)
        return padTop + drawH - (norm * drawH)
    }
    val candidates = mutableListOf<Pair<String, Float>>()
    val bottomY = padTop + drawH
    if (showErr && pt.err > 0) {
        val barH = ((pt.err.toFloat() / errMax) * (drawH * 0.28f)).coerceAtLeast(4f)
        if (touchY >= (bottomY - barH - thresholdPx * 0.35f) && touchY <= bottomY + 4f) {
            candidates.add("err" to (bottomY - barH * 0.5f))
        }
    }
    if (showHr && pt.hr > 0.0) candidates.add("hr" to yHr(pt.hr))
    if (showTemp && pt.temp > 5) candidates.add("tmax" to yTmp(pt.temp))
    if (showTMin && (pt.tempMin ?: 0) > 10) candidates.add("tmin" to yTmp(pt.tempMin!!))
    if (showAmb && (pt.amb ?: 0) > 0) candidates.add("amb" to yTmp(pt.amb!!))
    if (showClima && ws != null) candidates.add("clima" to yTmp(ws.temp))
    if (showSens && ws != null) candidates.add("sens" to yTmp(ws.sensacion))

    var best: Pair<String, Float>? = null
    var bestDist = Float.MAX_VALUE
    for ((id, sy) in candidates) {
        val d = abs(sy - touchY)
        if (d <= thresholdPx && d < bestDist) {
            bestDist = d
            best = id to sy
        }
    }
    return best
}

private fun buildGoogleMapsLeafletHtml(lat: Double, lon: Double): String {
    val latStr = String.format(Locale.US, "%.6f", lat)
    val lonStr = String.format(Locale.US, "%.6f", lon)
    return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<link rel="stylesheet" href="/static/vendor/leaflet.css" />
<script src="/static/vendor/leaflet.js"></script>
<style>
  html,body,#map { margin:0; padding:0; width:100%; height:100%; background:#0b0e17; overflow:hidden; }
  .leaflet-control-attribution { font-size:9px !important; opacity:0.65; }
  .mg-pin { width:26px; height:26px; margin:-24px 0 0 -13px; pointer-events:none; }
</style>
</head>
<body>
<div id="map"></div>
<script>
  (function() {
    var latIni = $latStr;
    var lonIni = $lonStr;
    if (typeof L === 'undefined') {
      document.getElementById('map').innerHTML = '<div style="color:#94a3b8;padding:18px;font-family:sans-serif;font-size:13px;">Cargando mapa interactivo...</div>';
      return;
    }
    var map = L.map('map', { zoomControl: true, preferCanvas: true }).setView([latIni, lonIni], 13);
    var layerSat = L.tileLayer('https://mt0.google.com/vt/lyrs=y&hl=es&x={x}&y={y}&z={z}', { maxZoom: 20, attribution: 'Google' });
    var layerCalle = L.tileLayer('https://mt0.google.com/vt/lyrs=m&hl=es&x={x}&y={y}&z={z}', { maxZoom: 20, attribution: 'Google' });
    layerSat.addTo(map);
    var pinIcon = L.divIcon({
      className: 'mg-pin-wrap',
      html: '<svg width="30" height="36" viewBox="0 0 24 30" style="transform:translate(-15px,-34px);filter:drop-shadow(0 2px 4px rgba(0,0,0,0.7));"><path d="M12 0C6.5 0 2 4.5 2 10c0 7.2 10 19 10 19s10-11.8 10-19C22 4.5 17.5 0 12 0z" fill="#38bdf8" stroke="#05070c" stroke-width="1.5"/><circle cx="12" cy="10" r="4" fill="#05070c"/></svg>',
      iconSize: [0, 0]
    });
    var pin = L.marker([latIni, lonIni], { draggable: true, icon: pinIcon }).addTo(map);
    function emitPick(la, lo) {
      if (window.AndroidMapBridge && window.AndroidMapBridge.onMapPick) {
        window.AndroidMapBridge.onMapPick(la, lo);
      }
    }
    pin.on('dragend', function() {
      var p = pin.getLatLng();
      emitPick(p.lat, p.lng);
    });
    map.on('click', function(ev) {
      pin.setLatLng(ev.latlng);
      map.panTo(ev.latlng);
      emitPick(ev.latlng.lat, ev.latlng.lng);
    });
    window.moverPin = function(la, lo, z) {
      pin.setLatLng([la, lo]);
      map.setView([la, lo], z || 14);
      setTimeout(function(){ map.invalidateSize(true); }, 120);
    };
    window.cambiarCapa = function(m) {
      if (m === 'satelite') {
        if (map.hasLayer(layerCalle)) map.removeLayer(layerCalle);
        if (!map.hasLayer(layerSat)) layerSat.addTo(map);
      } else {
        if (map.hasLayer(layerSat)) map.removeLayer(layerSat);
        if (!map.hasLayer(layerCalle)) layerCalle.addTo(map);
      }
    };
    setTimeout(function() { map.invalidateSize(true); }, 250);
    setTimeout(function() { map.invalidateSize(true); }, 700);
  })();
</script>
</body>
</html>
""".trimIndent()
}

private suspend fun saveTelemetryChartPhotoToGallery(
    context: Context,
    points: List<GrafPunto>,
    weather: List<WeatherSample?>,
    unidad: String,
    rango: String,
    minerIp: String,
    minerNombre: String = "",
    cityDisp: String,
    isLightTheme: Boolean,
    isHydro: Boolean,
    corteTemp: Int,
    avgHr: Double,
    peakTemp: Int,
    showHr: Boolean,
    showTemp: Boolean,
    showTMin: Boolean,
    showAmb: Boolean,
    showClima: Boolean,
    showSens: Boolean,
    showErr: Boolean,
    fmtAxisTime: SimpleDateFormat,
    activeTz: TimeZone = TimeZone.getDefault(),
    viewStartTs: Long? = null,
    viewEndTs: Long? = null,
    inspected: GrafPunto? = null,
    inspectedWeather: WeatherSample? = null,
    inspectedIsLast: Boolean = false,
    liveCadenas: List<CadenaInfo> = emptyList(),
    stepSec: Int = 180,
    fmtTime: SimpleDateFormat? = null,
    focusedSeriesId: String? = null,
    isDisconnectedLong: Boolean = false,
    offlineAgeSec: Long = 0L
): Boolean = withContext(Dispatchers.IO) {
    try {
        if (points.size < 2 && !(isDisconnectedLong && viewStartTs != null && viewEndTs != null)) {
            return@withContext false
        }
        val w = 1440
        val h = 840
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawColor(if (isLightTheme) 0xFFF8FAFC.toInt() else 0xFF06080F.toInt())

        val padL = 86f
        val padR = 86f
        val padT = 110f
        val padB = 96f
        val chartW = (w - padL - padR)
        val chartH = (h - padT - padB)

        val textMainCol = if (isLightTheme) 0xFF0F172A.toInt() else 0xFFF8FAFC.toInt()
        val textMutedCol = if (isLightTheme) 0xFF64748B.toInt() else 0xFF94A3B8.toInt()
        val gridPaint = Paint().apply {
            color = if (isLightTheme) 0x220F172A else 0x22FFFFFF
            strokeWidth = 1.5f
        }
        val titlePaint = Paint().apply {
            isAntiAlias = true
            textSize = 33f
            color = textMainCol
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val datePaint = Paint().apply {
            isAntiAlias = true
            textSize = 22f
            color = textMutedCol
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val subPaint = Paint().apply {
            isAntiAlias = true
            textSize = 21f
            color = textMutedCol
            typeface = Typeface.MONOSPACE
        }
        val displayName = minerNombre.trim().ifEmpty { minerIp.ifEmpty { "ASIC" } }
        val ipSuffix = if (minerIp.isNotEmpty() && displayName != minerIp) " · $minerIp" else ""
        val hdrTitle = mTrf("El Minero Gris · Telemetría %1\$s (%2\$s%3\$s)", displayName, rango, ipSuffix)
        val dateHeaderTxt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply {
            timeZone = activeTz
        }.format(Date())
        val dateRightX = w - 44f
        val dateW = datePaint.measureText(dateHeaderTxt)
        val maxTitleW = (w - 88f - dateW - 24f).coerceAtLeast(360f)
        while (titlePaint.textSize > 22f && titlePaint.measureText(hdrTitle) > maxTitleW) {
            titlePaint.textSize -= 1.5f
        }
        c.drawText(hdrTitle, 44f, 52f, titlePaint)
        c.drawText(dateHeaderTxt, dateRightX, 52f, datePaint)
        c.drawText(
            mTrf("Prom: %1\$s %2\$s  |  Temp Máx: %3\$d°C  |  %4\$s", String.format(Locale.US, "%.2f", avgHr), unidad, peakTemp, cityDisp),
            44f,
            84f,
            subPaint
        )

        val minTs = viewStartTs ?: (points.firstOrNull()?.ts ?: 0L)
        val maxTs = max(minTs + 60L, viewEndTs ?: (points.lastOrNull()?.ts ?: (minTs + 3600L)))
        val spanTs = (maxTs - minTs).toFloat().coerceAtLeast(1f)
        val maxHr = ((points.maxOfOrNull { it.hr } ?: 10.0) * 1.12).coerceAtLeast(2.0)
        val maxTemp = if ((points.maxOfOrNull { it.temp } ?: 80).coerceAtLeast(corteTemp + 10) > 95) 110f else 100f
        val errMax = (points.maxOfOrNull { it.err } ?: 0).toFloat().coerceAtLeast(max(25f, stepSec.toFloat().coerceAtLeast(60f) * 0.5f))

        fun xP(ts: Long) = padL + (((ts - minTs).toFloat() / spanTs) * chartW)
        fun yHrP(hr: Double) = padT + chartH - ((hr / maxHr).toFloat().coerceIn(0f, 1f) * chartH)
        fun yTmpP(t: Int) = padT + chartH - ((t.toFloat() / maxTemp).toFloat().coerceIn(0f, 1f) * chartH)

        val lblStrokeColPng = if (isLightTheme) 0xFFF8FAFC.toInt() else 0xFF000000.toInt()
        val lblPaintL = Paint(subPaint).apply { color = if (isLightTheme) 0xFF1D4ED8.toInt() else 0xFF60A5FA.toInt(); textAlign = Paint.Align.RIGHT; textSize = 18f }
        val lblStrokeL = Paint(lblPaintL).apply { color = lblStrokeColPng; style = Paint.Style.STROKE; strokeWidth = 2.6f; strokeJoin = Paint.Join.ROUND }
        val lblPaintR = Paint(subPaint).apply { color = if (isLightTheme) 0xFFB45309.toInt() else 0xFFFACC15.toInt(); textAlign = Paint.Align.LEFT; textSize = 18f }
        val lblStrokeR = Paint(lblPaintR).apply { color = lblStrokeColPng; style = Paint.Style.STROKE; strokeWidth = 2.6f; strokeJoin = Paint.Join.ROUND }
        for (i in 0..5) {
            val f = i / 5f
            val y = padT + chartH - f * chartH
            c.drawLine(padL, y, w - padR, y, gridPaint)
            if (showHr) {
                val txL = String.format(Locale.US, "%.0f", f * maxHr)
                c.drawText(txL, padL - 10f, y + 6f, lblStrokeL)
                c.drawText(txL, padL - 10f, y + 6f, lblPaintL)
            }
            if (showTemp) {
                val txR = "${(f * maxTemp).roundToInt()}°"
                c.drawText(txR, w - padR + 10f, y + 6f, lblStrokeR)
                c.drawText(txR, w - padR + 10f, y + 6f, lblPaintR)
            }
        }

        // Marca de agua centrada idéntica a captura Web (ELMINEROGRIS.COM)
        val wmPaint = Paint().apply {
            isAntiAlias = true
            textSize = 48f
            color = if (isLightTheme) 0x1A0F172A else 0x26E2E8F0
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.28f
        }
        val wmFm = wmPaint.fontMetrics
        c.drawText(
            "ELMINEROGRIS.COM",
            padL + chartW * 0.5f,
            padT + chartH * 0.52f - (wmFm.ascent + wmFm.descent) * 0.5f,
            wmPaint
        )

        if (isDisconnectedLong && points.isEmpty()) {
            val offRect = RectF(padL, padT, padL + chartW, padT + chartH)
            c.drawRect(offRect, Paint().apply { color = 0x1CFF5252 })
            val durStr = formatGapDuration(if (offlineAgeSec > 0L) offlineAgeSec else (maxTs - minTs))
            val offLbl = mTrf("⏸ Desconectado (%1\$s)", durStr)
            val offBoxP = Paint().apply { isAntiAlias = true; color = if (isLightTheme) 0xEEFFF1F2.toInt() else 0xDD1B1018.toInt() }
            val offStrP = Paint().apply { isAntiAlias = true; textSize = 24f; color = 0xFFFF5252.toInt(); textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
            val bwOff = offStrP.measureText(offLbl) + 42f
            val cyOff = padT + chartH * 0.34f
            c.drawRoundRect(RectF(padL + chartW * 0.5f - bwOff * 0.5f, cyOff - 22f, padL + chartW * 0.5f + bwOff * 0.5f, cyOff + 22f), 12f, 12f, offBoxP)
            c.drawText(offLbl, padL + chartW * 0.5f, cyOff + 8f, offStrP)
        }

        val stepMedianPng = if (points.size >= 3) {
            val diffsP = (1 until points.size).map { points[it].ts - points[it - 1].ts }.sorted()
            diffsP[diffsP.size / 2].coerceAtLeast(stepSec.toLong().coerceAtLeast(60L))
        } else stepSec.toLong().coerceAtLeast(60L)
        val breakPng = max(360L, stepMedianPng * 3L)

        val pngHwBarHex = if (isLightTheme) 0x80059669.toInt() else 0x8034D399.toInt()
        val pngHwSolidHex = if (isLightTheme) 0xFF059669.toInt() else 0xFF34D399.toInt()

        c.save()
        c.clipRect(padL, padT, padL + chartW, padT + chartH)

        if (showErr) {
            val bw = max(4f, chartW / points.size.toFloat() * 0.4f).coerceAtMost(10f)
            val errP = Paint().apply { color = pngHwBarHex; style = Paint.Style.FILL }
            for (idxP in points.indices) {
                val pt = points[idxP]
                if (pt.err <= 0) continue
                val x = xP(pt.ts)
                val bh = ((pt.err.toFloat() / errMax) * (chartH * 0.25f)).coerceAtLeast(4f)
                c.drawRect(x - bw / 2f, padT + chartH - bh, x + bw / 2f, padT + chartH, errP)
            }
        }

        fun drawNativeCurve(colHex: Int, widthPx: Float, fillArea: Boolean = false, getter: (Int) -> Float?) {
            val p = android.graphics.Path()
            val fillP = if (fillArea) android.graphics.Path() else null
            val lp = Paint().apply {
                isAntiAlias = true
                color = colHex
                strokeWidth = widthPx
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            var open = false
            var firstX = 0f
            var lastX = 0f
            var prevX = 0f
            var prevY = 0f
            for (idx in points.indices) {
                val yv = getter(idx)
                if (yv == null) {
                    open = false
                    continue
                }
                val xv = xP(points[idx].ts)
                if (!open) {
                    p.moveTo(xv, yv)
                    fillP?.moveTo(xv, padT + chartH)
                    fillP?.lineTo(xv, yv)
                    firstX = xv
                    open = true
                } else {
                    val midX = (prevX + xv) * 0.5f
                    p.cubicTo(midX, prevY, midX, yv, xv, yv)
                    fillP?.cubicTo(midX, prevY, midX, yv, xv, yv)
                }
                lastX = xv
                prevX = xv
                prevY = yv
            }
            if (fillP != null && lastX > firstX) {
                fillP.lineTo(lastX, padT + chartH)
                fillP.close()
                val fp = Paint().apply {
                    isAntiAlias = true
                    shader = android.graphics.LinearGradient(
                        0f, padT, 0f, padT + chartH,
                        intArrayOf(0x3D3366FF, 0x053366FF),
                        null,
                        android.graphics.Shader.TileMode.CLAMP
                    )
                    style = Paint.Style.FILL
                }
                c.drawPath(fillP, fp)
            }
            c.drawPath(p, lp)
        }

        if (showHr) drawNativeCurve(0xFF3366FF.toInt(), 4.2f, fillArea = true) { i -> yHrP(points[i].hr) }
        if (showTemp) drawNativeCurve(0xFFFFB300.toInt(), 3.6f) { i -> points[i].temp.takeIf { it > 5 }?.let(::yTmpP) }
        if (showTMin) drawNativeCurve(0xFFFB923C.toInt(), 3.0f) { i -> points[i].tempMin?.takeIf { it > 10 }?.let(::yTmpP) }
        if (showAmb) drawNativeCurve(0xFF00E676.toInt(), 3.0f) { i -> points[i].amb?.takeIf { it > 0 }?.let(::yTmpP) }
        if (showClima && weather.size == points.size) drawNativeCurve(0xFF38BDF8.toInt(), 2.8f) { i -> weather[i]?.temp?.let(::yTmpP) }
        if (showSens && weather.size == points.size) drawNativeCurve(0xFFC084FC.toInt(), 2.8f) { i -> weather[i]?.sensacion?.let(::yTmpP) }

        c.restore()

        if ((showTemp || showTMin) && corteTemp in 45..105) {
            val yCut = yTmpP(corteTemp)
            val cutP = Paint().apply {
                color = 0xAAFF5252.toInt()
                strokeWidth = 2f
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(12f, 8f), 0f)
            }
            c.drawLine(padL, yCut, w - padR, yCut, cutP)
            val limStrPng = if (isHydro) mTrf("Límite Hydro %1\$d°C", corteTemp) else mTrf("Límite %1\$d°C", corteTemp)
            val hudRightOccupiedPng = inspected != null && ((inspected.ts - minTs).toFloat() / spanTs) <= 0.52f
            val limAlignPng = if (hudRightOccupiedPng) Paint.Align.LEFT else Paint.Align.RIGHT
            val limXPng = if (hudRightOccupiedPng) (padL + 10f) else (w - padR - 8f)
            val cutStrokeP = Paint(subPaint).apply {
                color = 0xFF000000.toInt()
                textAlign = limAlignPng
                textSize = 18f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                style = Paint.Style.STROKE
                strokeWidth = 5f
                strokeJoin = Paint.Join.ROUND
            }
            val cutTxtP = Paint(subPaint).apply {
                color = if (isLightTheme) 0xFFDC2626.toInt() else 0xFFFCA5A5.toInt()
                textAlign = limAlignPng
                textSize = 18f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            c.drawText(limStrPng, limXPng, yCut - 8f, cutStrokeP)
            c.drawText(limStrPng, limXPng, yCut - 8f, cutTxtP)
        }

        val timeP = Paint(subPaint).apply { textAlign = Paint.Align.CENTER; textSize = 19f }
        for (i in 0..4) {
            val f = i / 4f
            val tsTick = minTs + (f * spanTs).toLong()
            c.drawText(fmtAxisTime.format(Date(tsTick * 1000L)), padL + f * chartW, h - 42f, timeP)
        }

        // Crosshair, punto focal de alto contraste y HUD compacto Binance en la foto exportada
        inspected?.let { pt ->
            val cx = xP(pt.ts).coerceIn(padL, w - padR)
            val dashPaint = Paint().apply {
                isAntiAlias = true
                color = if (isLightTheme) 0x800F172A.toInt() else 0x85F8FAFC.toInt()
                strokeWidth = 2.2f
                pathEffect = android.graphics.DashPathEffect(floatArrayOf(10f, 8f), 0f)
            }
            c.drawLine(cx, padT, cx, padT + chartH, dashPaint)

            fun drawDot(cy: Float, hex: Int, r: Float) {
                val dp = Paint().apply { isAntiAlias = true; color = hex; style = Paint.Style.FILL }
                val wp = Paint().apply { isAntiAlias = true; color = 0xFFFFFFFF.toInt(); style = Paint.Style.FILL }
                c.drawCircle(cx, cy, r, dp)
                c.drawCircle(cx, cy, r * 0.44f, wp)
            }
            if (showHr) drawDot(yHrP(pt.hr), 0xFF3366FF.toInt(), 8.5f)
            if (showTemp && pt.temp > 5) drawDot(yTmpP(pt.temp), 0xFFFFB300.toInt(), 7.5f)
            if (showTMin && (pt.tempMin ?: 0) > 10) drawDot(yTmpP(pt.tempMin!!), 0xFFFB923C.toInt(), 7.0f)
            if (showAmb && (pt.amb ?: 0) > 0) drawDot(yTmpP(pt.amb!!), 0xFF00E676.toInt(), 7.0f)
            inspectedWeather?.let { ws ->
                if (showClima) drawDot(yTmpP(ws.temp), 0xFF38BDF8.toInt(), 6.8f)
                if (showSens) drawDot(yTmpP(ws.sensacion), 0xFFC084FC.toInt(), 6.8f)
            }

            val inspIdxPng = points.indexOf(pt)
            val inspDeltaPng = if (inspIdxPng > 0 && (pt.ts - points[inspIdxPng - 1].ts) in stepSec.toLong()..breakPng) {
                pt.ts - points[inspIdxPng - 1].ts
            } else stepSec.toLong().coerceAtLeast(1L)
            val inspHwInfoPng = if (pt.hr > 0.0) computeHwRateInfo(pt.err, inspDeltaPng, pt.hr, unidad) else null
            val inspHwHexPng = pngHwSolidHex

            fun colorHexFor(id: String): Int = when (id) {
                "hr" -> 0xFF3366FF.toInt()
                "tmax" -> 0xFFFFB300.toInt()
                "tmin" -> 0xFFFB923C.toInt()
                "amb" -> 0xFF00E676.toInt()
                "clima" -> 0xFF38BDF8.toInt()
                "sens" -> 0xFFC084FC.toInt()
                else -> inspHwHexPng
            }

            val normCx = ((pt.ts - minTs).toFloat() / spanTs).coerceIn(0f, 1f)
            val hudOnLeftPng = normCx > 0.52f
            val estHudW = 440f
            val hudLeftGuardPng = padL + 18f + estHudW
            val hudRightGuardPng = w - padR - estHudW - 18f

            if (focusedSeriesId != null) {
                val fy = when (focusedSeriesId) {
                    "hr" -> yHrP(pt.hr)
                    "tmax" -> yTmpP(pt.temp)
                    "tmin" -> yTmpP(pt.tempMin ?: pt.temp)
                    "amb" -> yTmpP(pt.amb ?: 25)
                    "clima" -> yTmpP(inspectedWeather?.temp ?: 25)
                    "sens" -> yTmpP(inspectedWeather?.sensacion ?: 25)
                    else -> {
                        val bh = ((pt.err.toFloat() / errMax) * (chartH * 0.25f)).coerceAtLeast(8f)
                        padT + chartH - bh * 0.5f
                    }
                }.coerceIn(padT + 8f, padT + chartH - 8f)
                val fHex = colorHexFor(focusedSeriesId)

                val hDash = Paint(dashPaint).apply { color = (fHex and 0x00FFFFFF) or 0x99000000.toInt(); strokeWidth = 2f }
                c.drawLine(padL, fy, w - padR, fy, hDash)

                val cutoutP = Paint().apply { isAntiAlias = true; color = if (isLightTheme) 0xF5FFFFFF.toInt() else 0xF5050811.toInt() }
                val accP = Paint().apply { isAntiAlias = true; color = fHex }
                val whiteRingP = Paint().apply { isAntiAlias = true; color = 0xFFFFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = 3f }
                c.drawCircle(cx, fy, 15f, cutoutP)
                c.drawCircle(cx, fy, 10.5f, accP)
                c.drawCircle(cx, fy, 10.5f, whiteRingP)
                c.drawCircle(cx, fy, 3.8f, cutoutP)

                val badgeTxt = resolveFocusedSeriesBadgeText(focusedSeriesId, pt, inspectedWeather, unidad, inspHwInfoPng)
                val badgeSubTxt = resolveFocusedSeriesSubLabel(focusedSeriesId, unidad, isHydro, inspHwInfoPng)
                val bPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 17.5f
                    color = if (isLightTheme) 0xFF0F172A.toInt() else 0xFFF8FAFC.toInt()
                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                }
                val bSubPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 14f
                    color = if (isLightTheme) 0xFF475569.toInt() else 0xFF94A3B8.toInt()
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
                }
                val bTxtW = bPaint.measureText(badgeTxt)
                val bSubW = bSubPaint.measureText(badgeSubTxt)
                val pillH = 48f
                val pillW = max(96f, max(bTxtW + 28f, bSubW) + 28f)
                val neckDist = 26f
                val tipDist = 14f
                val rightClear = (cx + neckDist + pillW) < (if (!hudOnLeftPng) hudRightGuardPng - 8f else w - padR - 8f)
                val leftClear = (cx - neckDist - pillW) > (if (hudOnLeftPng) hudLeftGuardPng + 8f else padL + 8f)
                val placeLeftCall = when {
                    !hudOnLeftPng && !rightClear && leftClear -> true
                    hudOnLeftPng && !leftClear && rightClear -> false
                    else -> (cx > padL + chartW * 0.56f && (cx - neckDist - pillW) > padL + 8f) || (cx + neckDist + pillW > w - padR - 8f)
                }
                val tipDir = if (placeLeftCall) -1f else 1f
                val neckX = (cx + tipDir * neckDist).coerceIn(
                    if (tipDir > 0f) padL + tipDist + 8f else padL + pillW + 8f,
                    if (tipDir > 0f) w - padR - pillW - 8f else w - padR - tipDist - 8f
                )
                val bLeft = if (tipDir > 0f) neckX else neckX - pillW
                val bRight = bLeft + pillW
                val bTop = (fy - pillH * 0.5f).coerceIn(padT + 6f, padT + chartH - pillH - 6f)
                val bBot = bTop + pillH
                val tY = fy.coerceIn(bTop + 6f, bBot - 6f)
                val tX = if (tipDir > 0f) max(cx + tipDist, bLeft - 12f) else min(cx - tipDist, bRight + 12f)
                val bPath = android.graphics.Path().apply {
                    val cr = 9f
                    val nibHalf = 7.5f
                    val nTop = (tY - nibHalf).coerceAtLeast(bTop + cr * 0.5f)
                    val nBot = (tY + nibHalf).coerceAtMost(bBot - cr * 0.5f)
                    if (tipDir > 0f) {
                        moveTo(bLeft + cr, bTop)
                        lineTo(bRight - cr, bTop)
                        quadTo(bRight, bTop, bRight, bTop + cr)
                        lineTo(bRight, bBot - cr)
                        quadTo(bRight, bBot, bRight - cr, bBot)
                        lineTo(bLeft + cr, bBot)
                        quadTo(bLeft, bBot, bLeft, bBot - cr)
                        lineTo(bLeft, nBot)
                        lineTo(tX, tY)
                        lineTo(bLeft, nTop)
                        lineTo(bLeft, bTop + cr)
                        quadTo(bLeft, bTop, bLeft + cr, bTop)
                    } else {
                        moveTo(bLeft + cr, bTop)
                        lineTo(bRight - cr, bTop)
                        quadTo(bRight, bTop, bRight, bTop + cr)
                        lineTo(bRight, nTop)
                        lineTo(tX, tY)
                        lineTo(bRight, nBot)
                        lineTo(bRight, bBot - cr)
                        quadTo(bRight, bBot, bRight - cr, bBot)
                        lineTo(bLeft + cr, bBot)
                        quadTo(bLeft, bBot, bLeft, bBot - cr)
                        lineTo(bLeft, bTop + cr)
                        quadTo(bLeft, bTop, bLeft + cr, bTop)
                    }
                    close()
                }
                c.drawPath(bPath, Paint().apply { isAntiAlias = true; color = if (isLightTheme) 0xFAFFFFFF.toInt() else 0xF5070B14.toInt() })
                c.drawPath(bPath, Paint().apply { isAntiAlias = true; color = if (isLightTheme) 0xFF0F172A.toInt() else 0xF0FFFFFF.toInt(); style = Paint.Style.STROKE; strokeWidth = 3f; strokeJoin = Paint.Join.ROUND })
                c.drawPath(bPath, Paint().apply { isAntiAlias = true; color = fHex; style = Paint.Style.STROKE; strokeWidth = 1.4f; strokeJoin = Paint.Join.ROUND })
                val l1Cy = bTop + pillH * 0.34f
                val l2Cy = bTop + pillH * 0.73f
                c.drawCircle(bLeft + 15f, l1Cy, 4.8f, accP)
                val bfm1 = bPaint.fontMetrics
                val bfm2 = bSubPaint.fontMetrics
                c.drawText(badgeTxt, bLeft + 25f, l1Cy - (bfm1.ascent + bfm1.descent) * 0.5f, bPaint)
                c.drawText(badgeSubTxt, bLeft + 12f, l2Cy - (bfm2.ascent + bfm2.descent) * 0.5f, bSubPaint)
            }

            // Tarjeta HUD compacta Binance en la captura PNG
            data class HudPngRow(val id: String, val lbl: String, val value: String, val colorHex: Int)
            val rowsRaw = mutableListOf<Triple<String, String, Int>>()
            val shortUnit = unidad.substringBefore("/").ifEmpty { unidad }
            if (pt.hr <= 0.0) {
                rowsRaw.add(Triple("hr", mTrf("0 %1\$s (Apag.)", shortUnit), 0xFFFF5252.toInt()))
            } else {
                rowsRaw.add(Triple("hr", "${String.format(Locale.US, "%.1f", pt.hr)} $shortUnit", 0xFF60A5FA.toInt()))
            }
            if (pt.temp > 5) rowsRaw.add(Triple("tmax", "${pt.temp}°C", 0xFFFFB300.toInt()))
            pt.tempMin?.takeIf { it > 10 }?.let { tm ->
                rowsRaw.add(Triple("tmin", "${tm}°C", 0xFFFB923C.toInt()))
            }
            pt.amb?.takeIf { it > 0 }?.let { am ->
                rowsRaw.add(Triple("amb", "${am}°C", 0xFF00E676.toInt()))
            }
            inspectedWeather?.let { ws ->
                if (showSens) rowsRaw.add(Triple("sens", "${ws.sensacion}°C", 0xFFC084FC.toInt()))
                if (showClima) rowsRaw.add(Triple("clima", "${ws.temp}°C", 0xFF38BDF8.toInt()))
            }
            if (pt.hr > 0.0 && inspHwInfoPng != null) {
                val hwMainPng = if (pt.err <= 0) "0/min" else inspHwInfoPng.compactText
                rowsRaw.add(Triple("err", hwMainPng, inspHwHexPng))
            }

            val cadsHud = resolveHudPlacasList(pt, liveCadenas, inspectedIsLast, isHydro)
                .filter { it.tempChip in 1..149 || it.tempSec in 1..149 }
            val secTagPng = if (isHydro) mTr("Salida") else "PCB"
            val placaLines = cadsHud.map { pl ->
                val tc = if (pl.tempChip in 1..149) "${pl.tempChip}°" else "--"
                val tp = if (pl.tempSec in 1..149) "${pl.tempSec}°" else "--"
                "P${pl.id}: $tc | $secTagPng $tp"
            }

            val hdrTxt = (fmtTime ?: fmtAxisTime).format(Date(pt.ts * 1000L))

            val hudHdrPaint = Paint().apply {
                isAntiAlias = true
                textSize = 20f
                color = textMainCol
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val hudRowPaint = Paint().apply {
                isAntiAlias = true
                textSize = 19f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val hudSubPaint = Paint().apply {
                isAntiAlias = true
                textSize = 16.5f
                color = textMutedCol
                typeface = Typeface.MONOSPACE
            }

            val pngMaxContentW = 355f
            val rows = rowsRaw.map { (id, vTxt, hex) ->
                val arrowExtra = if (focusedSeriesId == id) 32f else 0f
                val bestLbl = pickAdaptiveHudLabel(
                    candidates = resolveHudLabelCandidates(id, isHydro),
                    valueText = vTxt,
                    maxContentWidthPx = pngMaxContentW - arrowExtra - 40f,
                    labelPaint = hudRowPaint,
                    valuePaint = hudRowPaint
                )
                HudPngRow(id, bestLbl, vTxt, hex)
            }

            var neededHudW = 32f + hudHdrPaint.measureText(hdrTxt)
            rows.forEach { r ->
                val lblW = hudRowPaint.measureText(r.lbl)
                val valW = hudRowPaint.measureText(r.value)
                val arrowW = if (focusedSeriesId == r.id) 30f else 0f
                val rw = 60f + lblW + valW + arrowW
                if (rw > neededHudW) neededHudW = rw
            }
            placaLines.forEach { plLine ->
                val pw = 48f + hudSubPaint.measureText(plLine)
                if (pw > neededHudW) neededHudW = pw
            }

            val hudW = neededHudW.coerceIn(190f, 405f)
            val hudPadX = 16f
            val rowH = 30f
            val placaRowH = 22f
            val hudH = 44f + (rows.size * rowH) + (placaLines.size * placaRowH) + 14f
            val hudLeft = if (hudOnLeftPng) padL + 18f else w - padR - hudW - 18f
            val hudTop = padT + 14f

            val hudRect = RectF(hudLeft, hudTop, hudLeft + hudW, hudTop + hudH)
            c.drawRoundRect(
                hudRect, 14f, 14f,
                Paint().apply {
                    isAntiAlias = true
                    color = if (isLightTheme) 0xF2FFFFFF.toInt() else 0xEA080C15.toInt()
                    setShadowLayer(18f, 0f, 6f, 0x99000000.toInt())
                }
            )
            c.drawRoundRect(
                hudRect, 14f, 14f,
                Paint().apply {
                    isAntiAlias = true
                    color = if (isLightTheme) 0x330F172A else 0x5538BDF8
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                }
            )

            c.drawText(hdrTxt, hudLeft + hudPadX, hudTop + 28f, hudHdrPaint)
            c.drawLine(
                hudLeft + hudPadX,
                hudTop + 37f,
                hudLeft + hudW - hudPadX,
                hudTop + 37f,
                Paint().apply { color = if (isLightTheme) 0x220F172A else 0x26FFFFFF; strokeWidth = 1.4f }
            )

            var curY = hudTop + 60f
            val hasAnyFocus = focusedSeriesId != null
            val placaAnchorId = if (rows.any { it.id == "tmax" }) "tmax" else "hr"
            rows.forEach { r ->
                val isFoc = focusedSeriesId == r.id
                val isDim = hasAnyFocus && !isFoc
                if (isFoc) {
                    val hiRect = RectF(hudLeft + 8f, curY - 19f, hudLeft + hudW - 8f, curY + 8f)
                    c.drawRoundRect(
                        hiRect, 8f, 8f,
                        Paint().apply { isAntiAlias = true; color = (r.colorHex and 0x00FFFFFF) or 0x2E000000 }
                    )
                }
                val dotP = Paint().apply {
                    isAntiAlias = true
                    color = if (isDim) ((r.colorHex and 0x00FFFFFF) or 0x77000000) else r.colorHex
                }
                c.drawCircle(hudLeft + hudPadX + 5f, curY - 5.5f, if (isFoc) 6f else 5f, dotP)

                val valCol = if (isDim) ((r.colorHex and 0x00FFFFFF) or 0x85000000.toInt()) else r.colorHex
                hudRowPaint.color = valCol
                hudRowPaint.textAlign = Paint.Align.LEFT
                c.drawText(r.lbl, hudLeft + hudPadX + 16f, curY, hudRowPaint)

                val arrowSpace = if (isFoc) 28f else 0f
                hudRowPaint.textAlign = Paint.Align.RIGHT
                c.drawText(r.value, hudLeft + hudW - hudPadX - arrowSpace, curY, hudRowPaint)

                if (isFoc) {
                    val axRight = hudLeft + hudW - hudPadX
                    val axLeft = axRight - 20f
                    val ayMid = curY - 5.5f
                    val aPath = android.graphics.Path().apply {
                        moveTo(axLeft, ayMid)
                        lineTo(axRight, ayMid - 7.5f)
                        lineTo(axRight - 5f, ayMid)
                        lineTo(axRight, ayMid + 7.5f)
                        close()
                    }
                    c.drawPath(aPath, Paint().apply { isAntiAlias = true; color = if (isLightTheme) 0xFF0F172A.toInt() else 0xFF050811.toInt(); style = Paint.Style.STROKE; strokeWidth = 3.5f; strokeJoin = Paint.Join.ROUND })
                    c.drawPath(aPath, Paint().apply { isAntiAlias = true; color = r.colorHex })
                }

                curY += rowH
                if (r.id == placaAnchorId && placaLines.isNotEmpty()) {
                    placaLines.forEach { plLine ->
                        c.drawText(plLine, hudLeft + hudPadX + 16f, curY - 4f, hudSubPaint)
                        curY += placaRowH
                    }
                }
            }
        }

        val cleanIp = minerIp.replace("[^0-9A-Za-z._-]".toRegex(), "_").ifEmpty { "miner" }
        val fileName = "MinerGris_${cleanIp}_${rango}_${System.currentTimeMillis() / 1000}.png"
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val cv = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/MinerGris")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return@withContext false
            resolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            cv.clear()
            cv.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, cv, null, null)
            true
        } else {
            val dir = java.io.File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "MinerGris")
            dir.mkdirs()
            val outFile = java.io.File(dir, fileName)
            outFile.outputStream().use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
            true
        }
    } catch (_: Exception) {
        false
    }
}
