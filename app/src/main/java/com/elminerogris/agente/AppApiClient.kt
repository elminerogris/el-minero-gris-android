package com.elminerogris.agente

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object AppApiClient {
    private const val BASE_URL = "https://elminerogris.com"
    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    data class ApiResult<T>(
        val ok: Boolean,
        val data: T? = null,
        val rawJson: String? = null,
        val errorMsg: String? = null,
        val unauthorized: Boolean = false
    )

    suspend fun login(username: String, password: String): ApiResult<JSONObject> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject()
                .put("username", username.trim())
                .put("password", password)
                .toString()
            val req = Request.Builder()
                .url("$BASE_URL/api/agente/login")
                .post(payload.toRequestBody(JSON_TYPE))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = try { JSONObject(body) } catch (_: Exception) { null }
                if (resp.isSuccessful && obj != null && obj.optBoolean("ok", false)) {
                    ApiResult(ok = true, data = obj, rawJson = body)
                } else {
                    ApiResult(
                        ok = false,
                        errorMsg = obj?.optString("msg").orEmpty().ifEmpty { "Error de autenticación (${resp.code})" }
                    )
                }
            }
        } catch (e: Exception) {
            ApiResult(ok = false, errorMsg = "Sin conexión con el servidor")
        }
    }

    suspend fun fetchDashboard(apiKey: String): ApiResult<AppDashboardData> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("$BASE_URL/api/app/dashboard")
                .addHeader("X-API-KEY", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 401) {
                    return@withContext ApiResult(ok = false, unauthorized = true, errorMsg = "Sesión expirada")
                }
                if (!resp.isSuccessful) {
                    return@withContext ApiResult(ok = false, errorMsg = "HTTP ${resp.code}")
                }
                val parsed = AppJsonParser.parseDashboard(body, desdeCache = false)
                if (parsed != null) {
                    ApiResult(ok = true, data = parsed, rawJson = body)
                } else {
                    ApiResult(ok = false, errorMsg = "Respuesta inválida")
                }
            }
        } catch (_: Exception) {
            ApiResult(ok = false, errorMsg = "Sin conexión")
        }
    }

    suspend fun fetchMinerDetail(
        apiKey: String,
        ip: String,
        rango: String,
        farmId: String,
        agentId: String
    ): ApiResult<MineroDetalleData> = withContext(Dispatchers.IO) {
        try {
            val fEnc = URLEncoder.encode(farmId, "UTF-8")
            val aEnc = URLEncoder.encode(agentId, "UTF-8")
            val rEnc = URLEncoder.encode(rango, "UTF-8")
            val req = Request.Builder()
                .url("$BASE_URL/api/app/minero/$ip?rango=$rEnc&farm=$fEnc&agent=$aEnc")
                .addHeader("X-API-KEY", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 401) {
                    return@withContext ApiResult(ok = false, unauthorized = true, errorMsg = "Sesión expirada")
                }
                if (!resp.isSuccessful) {
                    return@withContext ApiResult(ok = false, errorMsg = "HTTP ${resp.code}")
                }
                val parsed = AppJsonParser.parseMinerDetail(body, desdeCache = false)
                if (parsed != null) {
                    ApiResult(ok = true, data = parsed, rawJson = body)
                } else {
                    ApiResult(ok = false, errorMsg = "Respuesta inválida")
                }
            }
        } catch (_: Exception) {
            ApiResult(ok = false, errorMsg = "Sin conexión")
        }
    }

    suspend fun sendMinerCommand(
        apiKey: String,
        ip: String,
        comando: String,
        agentId: String
    ): ApiResult<String> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject()
                .put("comando", comando)
                .put("agent_id", agentId)
                .toString()
            val req = Request.Builder()
                .url("$BASE_URL/api/app/minero/$ip/comando")
                .addHeader("X-API-KEY", apiKey)
                .post(payload.toRequestBody(JSON_TYPE))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = try { JSONObject(body) } catch (_: Exception) { null }
                if (resp.isSuccessful && obj != null && obj.optBoolean("ok", false)) {
                    ApiResult(ok = true, data = obj.optString("msg", "Comando enviado"))
                } else {
                    ApiResult(
                        ok = false,
                        errorMsg = obj?.optString("msg").orEmpty().ifEmpty { "No se pudo enviar comando (${resp.code})" }
                    )
                }
            }
        } catch (_: Exception) {
            ApiResult(ok = false, errorMsg = "Error de red al enviar comando")
        }
    }
}
