package com.elminerogris.agente

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

object AppApiClient {
    private const val BASE_URL = "https://elminerogris.com"
    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()
    private val appUserAgent: String by lazy {
        val playTag = if (BuildConfig.ES_GOOGLE_PLAY) " MinerGris-GooglePlay/1.0" else ""
        "MinerGris-AndroidApp/${BuildConfig.VERSION_NAME} ElMineroGris-AndroidApp/1.0$playTag"
    }

    // Prioriza IPv4 antes de IPv6 para evitar bloqueos de handshake en emuladores/redes sin ruta IPv6
    private val ipv4FirstDns = object : Dns {
        override fun lookup(hostname: String) =
            Dns.SYSTEM.lookup(hostname).sortedBy { if (it is Inet4Address) 0 else 1 }
    }

    private val client = OkHttpClient.Builder()
        .dns(ipv4FirstDns)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", appUserAgent)
                .header("Accept", "application/json")
                .build()
            chain.proceed(req)
        }
        .build()

    data class ApiResult<T>(
        val ok: Boolean,
        val data: T? = null,
        val rawJson: String? = null,
        val errorMsg: String? = null,
        val unauthorized: Boolean = false,
        val requires2fa: Boolean = false,
        val requiresPro: Boolean = false
    )

    private fun describeNetworkError(e: Exception): String {
        return when (e) {
            is UnknownHostException -> mTr("Sin conexión con el servidor")
            is SocketTimeoutException -> mTr("Tiempo de espera agotado")
            is SSLException -> mTr("Sin conexión con el servidor")
            else -> mTr("Sin conexión con el servidor")
        }
    }

    private suspend fun postJson(
        path: String,
        apiKey: String?,
        payload: JSONObject
    ): ApiResult<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val builder = Request.Builder()
                .url("$BASE_URL$path")
                .post(payload.toString().toRequestBody(JSON_TYPE))
            if (!apiKey.isNullOrEmpty()) {
                builder.addHeader("X-API-KEY", apiKey)
            }
            client.newCall(builder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = try { JSONObject(body) } catch (_: Exception) { null }
                val isAsicAuthErr = obj?.optBoolean("auth_error", false) == true || obj?.optBoolean("auth_required", false) == true
                if (resp.code == 401 && !apiKey.isNullOrEmpty() && !isAsicAuthErr) {
                    return@withContext ApiResult(ok = false, unauthorized = true, errorMsg = mTr("Sesión expirada"))
                }
                val need2fa = obj?.optBoolean("requires_2fa", false) == true
                val needPro = obj?.optBoolean("requiere_pro", false) == true
                if (resp.isSuccessful && obj != null && obj.optBoolean("ok", false)) {
                    ApiResult(ok = true, data = obj, rawJson = body)
                } else {
                    ApiResult(
                        ok = false,
                        data = obj,
                        requires2fa = need2fa,
                        requiresPro = needPro,
                        errorMsg = obj?.optString("msg").orEmpty().ifEmpty { mTrf("Error (%1\$d)", resp.code) }
                    )
                }
            }
        } catch (e: Exception) {
            ApiResult(ok = false, errorMsg = describeNetworkError(e))
        }
    }

    private suspend fun getJson(
        path: String,
        apiKey: String
    ): ApiResult<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$BASE_URL$path")
                .addHeader("X-API-KEY", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = try { JSONObject(body) } catch (_: Exception) { null }
                val isAsicAuthErr = obj?.optBoolean("auth_error", false) == true || obj?.optBoolean("auth_required", false) == true
                if (resp.code == 401 && !isAsicAuthErr) {
                    return@withContext ApiResult(ok = false, unauthorized = true, errorMsg = mTr("Sesión expirada"))
                }
                if (resp.isSuccessful && obj != null && obj.optBoolean("ok", false)) {
                    ApiResult(ok = true, data = obj, rawJson = body)
                } else {
                    ApiResult(
                        ok = false,
                        errorMsg = obj?.optString("msg").orEmpty().ifEmpty { mTrf("Error (%1\$d)", resp.code) }
                    )
                }
            }
        } catch (e: Exception) {
            ApiResult(ok = false, errorMsg = describeNetworkError(e))
        }
    }

    suspend fun login(username: String, password: String, codigo2fa: String = ""): ApiResult<JSONObject> {
        val payload = JSONObject()
            .put("username", username.trim())
            .put("password", password)
            .put("support_2fa", true)
        if (codigo2fa.isNotBlank()) {
            payload.put("codigo_2fa", codigo2fa.trim())
        }
        return postJson("/api/agente/login", null, payload)
    }

    suspend fun fetchPublicBtcNetwork(): ApiResult<RedBtcInfo> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$BASE_URL/api/app/red_publica")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = try { JSONObject(body) } catch (_: Exception) { null }
                val redObj = obj?.optJSONObject("red")
                if (resp.isSuccessful && redObj != null) {
                    val info = RedBtcInfo(
                        precioBtc = redObj.optDouble("precio", 0.0),
                        dificultadT = redObj.optDouble("dificultad_t", 0.0),
                        recompensa = redObj.optDouble("recompensa", 3.125),
                        redEhs = redObj.optDouble("red_ehs", 0.0)
                    )
                    ApiResult(ok = true, data = info)
                } else {
                    ApiResult(ok = false)
                }
            }
        } catch (_: Exception) {
            ApiResult(ok = false)
        }
    }

    suspend fun fetchDashboard(apiKey: String): ApiResult<AppDashboardData> {
        val res = getJson("/api/app/dashboard", apiKey)
        if (!res.ok || res.rawJson == null) {
            return ApiResult(ok = false, unauthorized = res.unauthorized, errorMsg = res.errorMsg)
        }
        val parsed = AppJsonParser.parseDashboard(res.rawJson, desdeCache = false)
        return if (parsed != null) {
            ApiResult(ok = true, data = parsed, rawJson = res.rawJson)
        } else {
            ApiResult(ok = false, errorMsg = "Respuesta inválida")
        }
    }

    suspend fun fetchMinerDetail(
        apiKey: String,
        ip: String,
        rango: String,
        farmId: String,
        agentId: String
    ): ApiResult<MineroDetalleData> {
        val fEnc = URLEncoder.encode(farmId, "UTF-8")
        val aEnc = URLEncoder.encode(agentId, "UTF-8")
        val rEnc = URLEncoder.encode(rango, "UTF-8")
        val res = getJson("/api/app/minero/$ip?rango=$rEnc&farm=$fEnc&agent=$aEnc", apiKey)
        if (!res.ok || res.rawJson == null) {
            return ApiResult(ok = false, unauthorized = res.unauthorized, errorMsg = res.errorMsg)
        }
        val parsed = AppJsonParser.parseMinerDetail(res.rawJson, desdeCache = false)
        return if (parsed != null) {
            ApiResult(ok = true, data = parsed, rawJson = res.rawJson)
        } else {
            ApiResult(ok = false, errorMsg = "Respuesta inválida")
        }
    }

    suspend fun sendMinerCommand(
        apiKey: String,
        ip: String,
        comando: String,
        agentId: String,
        extra: Map<String, String> = emptyMap()
    ): ApiResult<String> {
        val payload = JSONObject()
            .put("comando", comando)
            .put("agent_id", agentId)
        extra.forEach { (k, v) -> payload.put(k, v) }
        val res = postJson("/api/app/minero/$ip/comando", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = res.data?.optString("msg", "Orden enviada"),
            errorMsg = res.errorMsg,
            unauthorized = res.unauthorized
        )
    }

    suspend fun sendBulkCommand(
        apiKey: String,
        ips: List<String>,
        accion: String,
        extra: Map<String, String> = emptyMap(),
        items: List<Triple<String, String, String>> = emptyList()
    ): ApiResult<String> {
        val arr = JSONArray()
        ips.forEach { arr.put(it) }
        val payload = JSONObject()
            .put("accion", accion)
            .put("ips", arr)
        if (items.isNotEmpty()) {
            val itemsArr = JSONArray()
            items.forEach { (ipX, agX, fidX) ->
                itemsArr.put(
                    JSONObject()
                        .put("ip", ipX)
                        .put("agent_id", agX)
                        .put("farm_id", fidX)
                )
            }
            payload.put("items", itemsArr)
        }
        extra.forEach { (k, v) -> payload.put(k, v) }
        val res = postJson("/api/app/comando_masivo", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = res.data?.optString("msg", "Acción aplicada"),
            errorMsg = res.errorMsg,
            unauthorized = res.unauthorized,
            requiresPro = res.requiresPro
        )
    }

    suspend fun sendCustomPoolOrders(
        apiKey: String,
        ordenesCustom: List<JSONObject>
    ): ApiResult<String> {
        val arr = JSONArray()
        ordenesCustom.forEach { arr.put(it) }
        val payload = JSONObject().put("ordenes_custom", arr)
        val res = postJson("/api/app/comando_masivo", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = res.data?.optString("msg", "Pools aplicadas a la granja"),
            errorMsg = res.errorMsg,
            unauthorized = res.unauthorized,
            requiresPro = res.requiresPro
        )
    }

    suspend fun renameMiner(apiKey: String, ip: String, nombre: String, agentId: String = "", farmId: String = ""): ApiResult<String> {
        val payload = JSONObject().put("nombre", nombre)
        if (agentId.isNotEmpty()) payload.put("agent_id", agentId)
        if (farmId.isNotEmpty()) payload.put("farm_id", farmId)
        val res = postJson("/api/app/minero/$ip/nombre", apiKey, payload)
        return ApiResult(ok = res.ok, data = res.data?.optString("msg"), errorMsg = res.errorMsg, unauthorized = res.unauthorized)
    }

    suspend fun saveMinerProtection(
        apiKey: String,
        ip: String,
        corteActivo: Boolean,
        corteTemp: Int,
        watchdogActivo: Boolean,
        liberarCuarentena: Boolean = false,
        agentId: String = "",
        farmId: String = ""
    ): ApiResult<String> {
        val payload = JSONObject()
            .put("corte_activo", corteActivo)
            .put("corte_temp", corteTemp)
            .put("watchdog_activo", watchdogActivo)
            .put("liberar_cuarentena", liberarCuarentena)
        if (agentId.isNotEmpty()) payload.put("agent_id", agentId)
        if (farmId.isNotEmpty()) payload.put("farm_id", farmId)
        val res = postJson("/api/app/minero/$ip/proteccion", apiKey, payload)
        return ApiResult(ok = res.ok, data = res.data?.optString("msg"), errorMsg = res.errorMsg, unauthorized = res.unauthorized, requiresPro = res.requiresPro)
    }

    suspend fun saveMinerCredentials(
        apiKey: String,
        ip: String,
        usuario: String,
        password: String,
        agentId: String = "",
        farmId: String = ""
    ): ApiResult<Pair<String, String>> {
        val payload = JSONObject()
            .put("usuario", usuario.ifEmpty { "root" })
            .put("password", password)
            .put("agent_id", agentId)
            .put("farm_id", farmId)
        val res = postJson("/api/app/minero/$ip/credenciales", apiKey, payload)
        if (!res.ok) {
            return ApiResult(ok = false, unauthorized = res.unauthorized, errorMsg = res.errorMsg)
        }
        val uOut = res.data?.optString("cred_user", usuario) ?: usuario
        val pOut = res.data?.optString("cred_pass", password) ?: password
        return ApiResult(ok = true, data = uOut to pOut, rawJson = res.data?.optString("msg", "Verificado"))
    }

    suspend fun verifyIpOccupied(
        apiKey: String,
        ip: String,
        ipActual: String,
        agentId: String,
        farmId: String,
        gateway: String
    ): ApiResult<Pair<Boolean, String>> {
        val payload = JSONObject()
            .put("ip", ip)
            .put("ip_actual", ipActual)
            .put("agent_id", agentId)
            .put("farm_id", farmId)
            .put("gateway", gateway)
        val res = postJson("/api/app/red/verificar_ip_ocupada", apiKey, payload)
        if (!res.ok) {
            return ApiResult(ok = false, unauthorized = res.unauthorized, errorMsg = res.errorMsg)
        }
        val occ = res.data?.optBoolean("ocupada", false) ?: false
        val msg = res.data?.optString("msg", "") ?: ""
        return ApiResult(ok = true, data = occ to msg)
    }

    suspend fun fetchMinerLog(apiKey: String, ip: String, agentId: String = "", farmId: String = ""): ApiResult<Pair<String, String>> {
        val qs = buildList {
            if (agentId.isNotEmpty()) add("agent=${URLEncoder.encode(agentId, "UTF-8")}")
            if (farmId.isNotEmpty()) add("farm=${URLEncoder.encode(farmId, "UTF-8")}")
        }.joinToString("&").let { if (it.isNotEmpty()) "?$it" else "" }
        val res = getJson("/api/app/minero/$ip/log$qs", apiKey)
        if (!res.ok || res.data == null) {
            return ApiResult(ok = false, unauthorized = res.unauthorized, errorMsg = res.errorMsg)
        }
        return ApiResult(ok = true, data = res.data.optString("contenido", "") to res.data.optString("fecha", ""))
    }

    suspend fun saveTarifaAndSettings(
        apiKey: String,
        tarifaKwh: Double? = null,
        comisionPool: Double? = null,
        minerUser: String? = null,
        minerPass: String? = null
    ): ApiResult<String> {
        val payload = JSONObject()
        if (tarifaKwh != null) payload.put("tarifa_kwh", tarifaKwh)
        if (comisionPool != null) payload.put("comision_pool", comisionPool)
        if (minerUser != null) payload.put("miner_user", minerUser)
        if (!minerPass.isNullOrEmpty()) payload.put("miner_pass", minerPass)
        val res = postJson("/api/app/tarifa", apiKey, payload)
        return ApiResult(ok = res.ok, data = res.data?.optString("msg"), errorMsg = res.errorMsg, unauthorized = res.unauthorized)
    }

    suspend fun fetchAlertas(apiKey: String): ApiResult<AlertasScreenData> {
        val res = getJson("/api/app/alertas", apiKey)
        if (!res.ok || res.rawJson == null) {
            return ApiResult(ok = false, unauthorized = res.unauthorized, errorMsg = res.errorMsg)
        }
        val parsed = AppJsonParser.parseAlertasScreen(res.rawJson)
        return if (parsed != null) ApiResult(ok = true, data = parsed) else ApiResult(ok = false, errorMsg = "Respuesta inválida")
    }

    suspend fun saveAlertasConfig(apiKey: String, cfg: AlertasConfigData): ApiResult<String> {
        val payload = JSONObject()
            .put("accion", "guardar_todo")
            .put("tg_token", cfg.tgToken)
            .put("tg_chat_id", cfg.tgChatId)
            .put("alertas_activas", cfg.alertasActivas)
            .put("umbral_temp", cfg.umbralTemp)
            .put("umbral_hr", cfg.umbralHr)
            .put("wd_activo", cfg.wdActivo)
            .put("wd_zero_hr", cfg.wdZeroHr)
            .put("wd_dead_board", cfg.wdDeadBoard)
            .put("wd_cold_on", cfg.wdColdOn)
            .put("wd_cold_temp", cfg.wdColdTemp)
            .put("prot_activo", cfg.protActivo)
            .put("prot_temp_on", cfg.protTempOn)
            .put("prot_temp_val", cfg.protTempVal)
            .put("prot_temp_accion", cfg.protTempAccion)
            .put("prot_clima_on", cfg.protClimaOn)
            .put("prot_clima_val", cfg.protClimaVal)
            .put("prot_fan_on", cfg.protFanOn)
            .put("prot_wakeup_on", cfg.protWakeupOn)
            .put("curt_activo", cfg.curtActivo)
            .put("curt_inicio", cfg.curtInicio)
            .put("curt_fin", cfg.curtFin)
            .put("curt_accion", cfg.curtAccion)
        val res = postJson("/api/app/alertas", apiKey, payload)
        return ApiResult(ok = res.ok, data = res.data?.optString("msg"), errorMsg = res.errorMsg, unauthorized = res.unauthorized)
    }

    suspend fun testTelegram(apiKey: String, token: String, chatId: String): ApiResult<String> {
        val payload = JSONObject()
            .put("accion", "probar_telegram")
            .put("tg_token", token)
            .put("tg_chat_id", chatId)
        val res = postJson("/api/app/alertas", apiKey, payload)
        return ApiResult(ok = res.ok, data = res.data?.optString("msg"), errorMsg = res.errorMsg, unauthorized = res.unauthorized)
    }

    suspend fun startLanScan(apiKey: String, farmId: String = ""): ApiResult<String> {
        val payload = JSONObject()
        if (farmId.isNotEmpty()) payload.put("farm_id", farmId)
        val res = postJson("/api/app/escaner/iniciar", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = if (res.ok) mTr("Escaneo LAN enviado a tus agentes") else null,
            errorMsg = res.errorMsg,
            unauthorized = res.unauthorized
        )
    }

    suspend fun fetchScanResultsFull(apiKey: String, farmId: String = ""): ApiResult<ScannerScreenData> {
        val q = if (farmId.isNotEmpty()) "?farm_id=${URLEncoder.encode(farmId, "UTF-8")}" else ""
        val res = getJson("/api/app/escaner/resultados$q", apiKey)
        if (!res.ok || res.rawJson == null) {
            return ApiResult(ok = false, unauthorized = res.unauthorized, errorMsg = res.errorMsg)
        }
        val parsed = AppJsonParser.parseScannerResultsFull(res.rawJson)
        return if (parsed != null) ApiResult(ok = true, data = parsed, rawJson = res.rawJson)
        else ApiResult(ok = false, errorMsg = "Respuesta de escáner inválida")
    }

    suspend fun fetchScanResults(apiKey: String, farmId: String = ""): ApiResult<List<ScannerMinerItem>> {
        val full = fetchScanResultsFull(apiKey, farmId)
        return if (full.ok) ApiResult(ok = true, data = full.data?.descubiertos ?: emptyList())
        else ApiResult(ok = false, unauthorized = full.unauthorized, errorMsg = full.errorMsg)
    }

    suspend fun blinkScannedMiner(apiKey: String, ip: String, agentId: String, encender: Boolean): ApiResult<String> {
        val payload = JSONObject()
            .put("ip", ip)
            .put("agent_id", agentId.ifEmpty { "default" })
            .put("encender", encender)
            .put("accion", if (encender) "blink_on" else "blink_off")
        val res = postJson("/api/app/escaner/blink", apiKey, payload)
        return ApiResult(ok = res.ok, data = res.data?.optString("comando", "blink_on"), errorMsg = res.errorMsg, unauthorized = res.unauthorized)
    }

    suspend fun testScannerCredentials(
        apiKey: String,
        ip: String,
        farmId: String,
        agentId: String,
        usuario: String,
        password: String
    ): ApiResult<String> {
        val payload = JSONObject()
            .put("ip", ip)
            .put("farm_id", farmId)
            .put("agent_id", agentId.ifEmpty { "default" })
            .put("usuario", usuario.ifEmpty { "root" })
            .put("password", password)
        val res = postJson("/api/app/escaner/probar_credenciales", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = res.data?.optString("msg", "Acceso verificado"),
            errorMsg = res.errorMsg ?: res.data?.optString("msg"),
            unauthorized = res.unauthorized
        )
    }

    suspend fun addScannedItems(
        apiKey: String,
        items: List<JSONObject>,
        eliminarItems: List<JSONObject> = emptyList(),
        guardarCredenciales: Boolean = true
    ): ApiResult<JSONObject> {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        val delArr = JSONArray()
        eliminarItems.forEach { delArr.put(it) }
        val payload = JSONObject()
            .put("items", arr)
            .put("eliminar_ips", delArr)
            .put("guardar_credenciales", guardarCredenciales)
        val res = postJson("/api/app/escaner/agregar", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = res.data,
            errorMsg = res.errorMsg ?: res.data?.optString("msg"),
            unauthorized = res.unauthorized
        )
    }

    suspend fun addScannedMiners(apiKey: String, ips: List<String>, farmId: String = ""): ApiResult<String> {
        val arr = JSONArray()
        ips.forEach { arr.put(it) }
        val payload = JSONObject().put("ips", arr).put("farm_id", farmId)
        val res = postJson("/api/app/escaner/agregar", apiKey, payload)
        return ApiResult(ok = res.ok, data = res.data?.optString("msg", "Equipos agregados"), errorMsg = res.errorMsg, unauthorized = res.unauthorized)
    }

    suspend fun saveFarm(
        apiKey: String,
        farmId: String,
        nombre: String,
        ciudad: String,
        capKw: Double,
        tarifaKwh: Double,
        gateway: String,
        notas: String
    ): ApiResult<String> {
        val prefijoGranja = mTr("Granja").trim().ifEmpty { "Granja" }
        val payload = JSONObject()
            .put("farm_id", farmId)
            .put("nombre", nombre)
            .put("prefijo_granja", prefijoGranja)
            .put("ciudad", ciudad)
            .put("cap_kw", capKw)
            .put("tarifa_kwh", tarifaKwh)
            .put("gateway", gateway)
            .put("notas", notas)
        val res = postJson("/api/app/granja/guardar", apiKey, payload)
        return ApiResult(ok = res.ok, data = res.data?.optString("msg", "Granja guardada"), errorMsg = res.errorMsg, unauthorized = res.unauthorized)
    }

    suspend fun deleteFarm(apiKey: String, farmId: String, eliminarMineros: Boolean = true): ApiResult<String> {
        val payload = JSONObject()
            .put("farm_id", farmId)
            .put("eliminar_mineros", eliminarMineros)
        val res = postJson("/api/app/granja/eliminar", apiKey, payload)
        return ApiResult(ok = res.ok, data = res.data?.optString("msg", "Granja eliminada"), errorMsg = res.errorMsg, unauthorized = res.unauthorized)
    }

    suspend fun saveFarmGps(
        apiKey: String,
        ip: String,
        farmId: String,
        agentId: String,
        lat: Double,
        lon: Double,
        ciudad: String,
        pais: String
    ): ApiResult<JSONObject> {
        val payload = JSONObject()
            .put("ip", ip)
            .put("farm_id", farmId)
            .put("agent_id", agentId)
            .put("lat", lat)
            .put("lon", lon)
            .put("ciudad", ciudad)
            .put("pais", pais)
        val res = postJson("/api/app/guardar_gps", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = res.data,
            errorMsg = res.errorMsg ?: res.data?.optString("msg"),
            unauthorized = res.unauthorized
        )
    }

    suspend fun activarPlan(
        apiKey: String,
        plan: String,
        asics: Int,
        meses: Int = 1
    ): ApiResult<JSONObject> {
        val payload = JSONObject()
            .put("plan", plan)
            .put("asics", asics)
            .put("meses", meses)
        val res = postJson("/api/plan/activar_plan", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = res.data,
            errorMsg = res.errorMsg ?: res.data?.optString("msg"),
            unauthorized = res.unauthorized
        )
    }

    suspend fun canjearCupon(apiKey: String, codigo: String): ApiResult<String> {
        val payload = JSONObject().put("codigo", codigo.trim())
        val res = postJson("/api/plan/canjear_cupon", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = res.data?.optString("msg", "Cupón aplicado"),
            errorMsg = res.errorMsg ?: res.data?.optString("msg"),
            unauthorized = res.unauthorized
        )
    }

    suspend fun crearPagoUsdt(apiKey: String, monto: Double, red: String): ApiResult<JSONObject> {
        val payload = JSONObject()
            .put("monto", monto)
            .put("red", red)
        val res = postJson("/api/pagos/crear_usdt", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = res.data,
            errorMsg = res.errorMsg ?: res.data?.optString("msg"),
            unauthorized = res.unauthorized
        )
    }

    suspend fun consultarEstadoPagoUsdt(apiKey: String, orderId: String): ApiResult<JSONObject> {
        val res = getJson("/api/pagos/estado/$orderId", apiKey)
        return ApiResult(
            ok = res.ok,
            data = res.data,
            errorMsg = res.errorMsg ?: res.data?.optString("msg"),
            unauthorized = res.unauthorized
        )
    }

    suspend fun deleteAccount(apiKey: String, password: String): ApiResult<String> {
        val payload = JSONObject().put("password", password)
        val res = postJson("/api/app/cuenta/eliminar", apiKey, payload)
        return ApiResult(
            ok = res.ok,
            data = res.data?.optString("msg", "Cuenta eliminada permanentemente"),
            errorMsg = res.errorMsg ?: res.data?.optString("msg"),
            unauthorized = res.unauthorized
        )
    }

    suspend fun registerUser(username: String, email: String, password: String): ApiResult<JSONObject> {
        val payload = JSONObject()
            .put("username", username.trim())
            .put("email", email.trim())
            .put("password", password)
        return postJson("/api/app/register", null, payload)
    }

    suspend fun recoverPasswordRequest(usernameOrEmail: String, canal: String = "auto"): ApiResult<JSONObject> {
        val payload = JSONObject()
            .put("paso", "solicitar")
            .put("username", usernameOrEmail.trim())
            .put("canal", canal)
        return postJson("/api/app/recuperar", null, payload)
    }

    suspend fun sendEmailVerificationCode(apiKey: String): ApiResult<JSONObject> =
        postJson("/api/app/email/enviar_codigo", apiKey, JSONObject())

    suspend fun verifyEmailCode(apiKey: String, codigo: String): ApiResult<JSONObject> =
        postJson("/api/app/email/verificar_codigo", apiKey, JSONObject().put("codigo", codigo.trim()))

    suspend fun recoverPasswordVerify(
        usernameOrEmail: String,
        codigo: String,
        nuevaPass: String,
        confirmPass: String
    ): ApiResult<JSONObject> {
        val payload = JSONObject()
            .put("paso", "verificar")
            .put("username", usernameOrEmail.trim())
            .put("codigo", codigo.trim())
            .put("nueva_pass", nuevaPass)
            .put("confirm_pass", confirmPass)
        return postJson("/api/app/recuperar", null, payload)
    }

    suspend fun fetchSeguridad(apiKey: String): ApiResult<JSONObject> = getJson("/api/app/seguridad", apiKey)

    suspend fun postSeguridadAction(apiKey: String, payload: JSONObject): ApiResult<JSONObject> =
        postJson("/api/app/seguridad", apiKey, payload)

    suspend fun fetchHosting(apiKey: String): ApiResult<JSONObject> = getJson("/api/app/hosting", apiKey)

    suspend fun postHostingAction(apiKey: String, payload: JSONObject): ApiResult<JSONObject> =
        postJson("/api/app/hosting", apiKey, payload)

    suspend fun fetchTecnicos(apiKey: String): ApiResult<JSONObject> = getJson("/api/app/tecnicos", apiKey)

    suspend fun postTecnicosAction(apiKey: String, payload: JSONObject): ApiResult<JSONObject> =
        postJson("/api/app/tecnicos", apiKey, payload)

    suspend fun fetchRacks(apiKey: String): ApiResult<JSONObject> = getJson("/api/app/racks", apiKey)

    suspend fun postRacksAction(apiKey: String, payload: JSONObject): ApiResult<JSONObject> =
        postJson("/api/app/racks", apiKey, payload)

    suspend fun fetchFirmware(apiKey: String): ApiResult<JSONObject> = getJson("/api/app/firmware", apiKey)

    suspend fun postFirmwareAction(apiKey: String, payload: JSONObject): ApiResult<JSONObject> =
        postJson("/api/app/firmware", apiKey, payload)

    suspend fun uploadFirmwareFile(
        apiKey: String,
        resolver: ContentResolver,
        fileUri: Uri,
        fileName: String,
        nombre: String,
        modelo: String,
        version: String
    ): ApiResult<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val mimeType = "application/octet-stream".toMediaType()
            val fileLen = try {
                resolver.openAssetFileDescriptor(fileUri, "r")?.use { it.length } ?: -1L
            } catch (_: Exception) {
                -1L
            }
            val streamBody = object : okhttp3.RequestBody() {
                override fun contentType() = mimeType
                override fun contentLength(): Long = fileLen
                override fun writeTo(sink: okio.BufferedSink) {
                    val inp = resolver.openInputStream(fileUri)
                        ?: throw java.io.IOException("No se pudo abrir archivo")
                    inp.use { stream ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val r = stream.read(buf)
                            if (r <= 0) break
                            sink.write(buf, 0, r)
                        }
                    }
                }
            }
            val bodyBuilder = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("nombre", nombre.ifBlank { fileName })
                .addFormDataPart("modelo_compatible", modelo)
                .addFormDataPart("version", version)
                .addFormDataPart("archivo", fileName, streamBody)
            val req = Request.Builder()
                .url("$BASE_URL/api/app/firmware/subir")
                .addHeader("X-API-KEY", apiKey)
                .post(bodyBuilder.build())
                .build()
            val uploadClient = client.newBuilder()
                .readTimeout(90, TimeUnit.SECONDS)
                .writeTimeout(90, TimeUnit.SECONDS)
                .build()
            uploadClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.code == 401) {
                    return@withContext ApiResult(ok = false, unauthorized = true, errorMsg = "Sesión expirada")
                }
                val obj = try { JSONObject(raw) } catch (_: Exception) { null }
                if (resp.isSuccessful && obj != null && obj.optBoolean("ok", false)) {
                    ApiResult(ok = true, data = obj, rawJson = raw)
                } else {
                    ApiResult(ok = false, errorMsg = obj?.optString("msg").orEmpty().ifEmpty { "Error subiendo firmware (${resp.code})" })
                }
            }
        } catch (_: Exception) {
            ApiResult(ok = false, errorMsg = mTr("Error de red subiendo firmware"))
        }
    }

    suspend fun fetchAdmin(apiKey: String): ApiResult<JSONObject> = getJson("/api/app/admin", apiKey)

    suspend fun postAdminAction(apiKey: String, payload: JSONObject): ApiResult<JSONObject> =
        postJson("/api/app/admin", apiKey, payload)
}
