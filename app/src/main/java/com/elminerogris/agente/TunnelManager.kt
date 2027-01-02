package com.elminerogris.agente

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.math.min

class TunnelManager(
    private val scope: CoroutineScope,
    private val onOrdenRecibida: suspend (JSONArray) -> Unit,
    private val onEstadoCambio: ((Boolean) -> Unit)? = null,
    private val getGatewayIp: (() -> String)? = null,
    private val logContext: Context? = null
) {
    private val client: OkHttpClient by lazy {
        val ipv4First = object : Dns {
            override fun lookup(hostname: String) =
                Dns.SYSTEM.lookup(hostname).sortedBy { if (it is java.net.Inet4Address) 0 else 1 }
        }
        OkHttpClient.Builder()
            .dns(ipv4First)
            .pingInterval(20, TimeUnit.SECONDS)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .build()
    }

    private val proxyClient: OkHttpClient by lazy { crearProxyClient() }
    private val proxySemaphore by lazy {
        val antiguo = logContext?.let { NetworkHelper.esHardwareAntiguo(it) } == true
        Semaphore(if (antiguo) 4 else 10)
    }

    private val credencialesPorIp = java.util.concurrent.ConcurrentHashMap<String, Pair<String, String>>()
    private val credencialesDigest = CopyOnWriteArrayList(
        listOf(
            "root" to "root",
            "admin" to "admin",
            "root" to "admin",
            "admin" to "12345678"
        )
    )

    fun actualizarCredencialesPorIp(ip: String, usr: String, pwd: String) {
        val ipC = ip.trim()
        val u = usr.trim().ifEmpty { "root" }
        val p = pwd.trim()
        if (ipC.isNotEmpty() && p.isNotEmpty()) {
            credencialesPorIp[ipC] = u to p
        }
    }

    fun limpiarCacheConexiones() {
        try { proxyClient.connectionPool.evictAll() } catch (_: Exception) {}
    }

    fun actualizarCredenciales(usr: String, pwd: String) {
        val u = usr.trim()
        val p = pwd.trim()
        if (u.isEmpty() || p.isEmpty()) return
        val par = u to p
        if (credencialesDigest.firstOrNull() == par) return
        credencialesDigest.remove(par)
        credencialesDigest.add(0, par)
    }

    private val headersBloqueados = setOf(
        "host",
        "connection",
        "content-length",
        "accept-encoding",
        "upgrade",
        "sec-websocket-key",
        "origin",
        "referer"
    )

    @Volatile private var webSocket: WebSocket? = null
    @Volatile private var activo = false
    @Volatile private var conectadoWs = false
    @Volatile private var reconectarJob: Job? = null
    @Volatile private var heartbeatJob: Job? = null
    private var ultimaApiKey = ""
    private var ultimoAgentId = ""

    private val reconnectMinMs = 3_000L
    private val reconnectMaxMs = 60_000L
    @Volatile private var delayActualMs = reconnectMinMs
    @Volatile private var conectadoDesdeMs = 0L
    @Volatile private var forzadoEnCursoMs = 0L

    fun estaConectado(): Boolean = conectadoWs

    private fun actualizarEstado(nuevoEstado: Boolean) {
        if (conectadoWs != nuevoEstado) {
            conectadoWs = nuevoEstado
            try { onEstadoCambio?.invoke(nuevoEstado) } catch (_: Exception) {}
        }
    }

    fun iniciar(apiKey: String, agentId: String) {
        if (apiKey.isEmpty()) return
        ultimaApiKey = apiKey
        ultimoAgentId = agentId
        if (activo) return
        activo = true
        delayActualMs = reconnectMinMs
        conectar(apiKey, agentId)
    }

    fun forzarReconexion() {
        if (!activo || ultimaApiKey.isEmpty()) return
        forzadoEnCursoMs = System.currentTimeMillis()
        limpiarCacheConexiones()
        heartbeatJob?.cancel()
        reconectarJob?.cancel()
        try { webSocket?.cancel() } catch (_: Exception) {}
        webSocket = null
        actualizarEstado(false)
        delayActualMs = reconnectMinMs
        reconectarJob = scope.launch {
            delay(800L)
            if (activo) conectar(ultimaApiKey, ultimoAgentId)
        }
    }

    fun detener() {
        activo = false
        actualizarEstado(false)
        heartbeatJob?.cancel()
        reconectarJob?.cancel()
        try { webSocket?.close(1000, "Agente detenido") } catch (_: Exception) {}
        webSocket = null
    }

    private fun iniciarHeartbeat(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (activo && conectadoWs && webSocket === ws) {
                delay(35_000L)
                if (!activo || !conectadoWs || webSocket !== ws) break
                val enviado = try {
                    ws.send(JSONObject().put("tipo", "ping").put("ts", System.currentTimeMillis()).toString())
                } catch (_: Exception) {
                    false
                }
                if (!enviado) {
                    forzarReconexion()
                    break
                }
            }
        }
    }

    private fun conectar(apiKey: String, agentId: String) {
        if (!activo) return
        heartbeatJob?.cancel()
        try { webSocket?.cancel() } catch (_: Exception) {}
        val kEnc = URLEncoder.encode(apiKey, "UTF-8")
        val aEnc = URLEncoder.encode(agentId, "UTF-8")
        val urlWs = "wss://elminerogris.com/ws/agente?api_key=$kEnc&agent_id=$aEnc"

        val request = Request.Builder().url(urlWs).build()
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                if (webSocket !== ws) {
                    try { ws.close(1000, "Superseded") } catch (_: Exception) {}
                    return
                }
                conectadoDesdeMs = System.currentTimeMillis()
                actualizarEstado(true)
                AgentLog.log(logContext, "WS", "Túnel conectado ($agentId)")
                ws.send(JSONObject().put("tipo", "hello").put("agent_id", agentId).toString())
                iniciarHeartbeat(ws)
            }

            override fun onMessage(ws: WebSocket, text: String) {
                if (webSocket !== ws || text.isBlank()) return
                scope.launch {
                    try {
                        val msg = JSONObject(text)
                        when (msg.optString("tipo")) {
                            "http_req" -> {
                                launch(Dispatchers.IO) { manejarPeticionProxy(ws, msg) }
                                return@launch
                            }
                            "check_lan_ip" -> {
                                launch(Dispatchers.IO) { manejarCheckLanIp(ws, msg) }
                                return@launch
                            }
                        }

                        val ordenes = when {
                            msg.has("ordenes") -> msg.optJSONArray("ordenes")
                            msg.has("comando") -> JSONArray().put(msg)
                            else -> null
                        }
                        if (ordenes != null && ordenes.length() > 0) {
                            onOrdenRecibida(ordenes)
                            ws.send(JSONObject().put("tipo", "ack").put("ok", true).toString())
                        }
                    } catch (_: Exception) {}
                }
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== ws && (System.currentTimeMillis() - forzadoEnCursoMs) < 3_000L) return
                if (webSocket === ws) {
                    heartbeatJob?.cancel()
                    actualizarEstado(false)
                }
                AgentLog.log(logContext, "WS", "Fallo túnel: ${t.javaClass.simpleName}: ${t.message ?: "sin detalle"}")
                if (webSocket === ws || (System.currentTimeMillis() - forzadoEnCursoMs) >= 3_000L) {
                    programarReconexion(apiKey, agentId)
                }
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                if (webSocket !== ws && (System.currentTimeMillis() - forzadoEnCursoMs) < 3_000L) return
                if (webSocket === ws) {
                    heartbeatJob?.cancel()
                    actualizarEstado(false)
                }
                AgentLog.log(logContext, "WS", "Túnel cerrado ($code ${reason.take(40)})")
                if (webSocket === ws || (System.currentTimeMillis() - forzadoEnCursoMs) >= 3_000L) {
                    programarReconexion(apiKey, agentId)
                }
            }
        })
    }

    private fun programarReconexion(apiKey: String, agentId: String) {
        if (!activo) return
        if (conectadoDesdeMs > 0L && (System.currentTimeMillis() - conectadoDesdeMs) > 60_000L) {
            delayActualMs = reconnectMinMs
        }
        conectadoDesdeMs = 0L

        val espera = delayActualMs
        delayActualMs = min(delayActualMs * 2L, reconnectMaxMs)

        reconectarJob?.cancel()
        reconectarJob = scope.launch {
            delay(espera)
            if (activo) conectar(apiKey, agentId)
        }
    }

    private fun crearProxyClient(): OkHttpClient {
        val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        })
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, trustAll, SecureRandom())

        val proxyDispatcher = Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 12
        }

        val builder = OkHttpClient.Builder()
            .dispatcher(proxyDispatcher)
            .connectionPool(ConnectionPool(8, 30, TimeUnit.SECONDS))
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS, ConnectionSpec.CLEARTEXT))
            .sslSocketFactory(sslContext.socketFactory, trustAll[0] as X509TrustManager)
            .hostnameVerifier { hostname, _ -> NetworkHelper.esIpPrivada(hostname) }
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
        if (logContext != null) {
            builder.socketFactory(NetworkHelper.LanSocketFactory(logContext))
        }
        return builder.build()
    }

    private fun manejarPeticionProxy(ws: WebSocket, reqJson: JSONObject) {
        val reqId = reqJson.optString("req_id")
        val ip = reqJson.optString("ip").trim()
        val scheme = if (reqJson.optString("scheme") == "https") "https" else "http"
        val method = reqJson.optString("method", "GET").uppercase()
        val path = reqJson.optString("path", "/")
        val headersIn = reqJson.optJSONObject("headers")
        val bodyB64 = reqJson.optString("body_b64", "")

        if (!NetworkHelper.esIpPrivada(ip)) {
            enviarErrorProxy(ws, reqId, "IP local no permitida: $ip")
            return
        }

        proxySemaphore.acquire()
        try {
            val url = "$scheme://$ip$path"
            val bodyBytes = if (bodyB64.isNotEmpty()) Base64.decode(bodyB64, Base64.DEFAULT) else ByteArray(0)
            val contentType = headersIn?.optString("Content-Type", "")?.takeIf { it.isNotBlank() }

            var hasAuth = false
            if (headersIn != null) {
                val keysCheck = headersIn.keys()
                while (keysCheck.hasNext()) {
                    val k = keysCheck.next()
                    if (k.equals("authorization", ignoreCase = true) && headersIn.optString(k, "").isNotBlank()) {
                        hasAuth = true
                        break
                    }
                }
            }

            val gwIp = try { getGatewayIp?.invoke()?.trim() ?: "" } catch (_: Exception) { "" }
            val esRouter = reqJson.optBoolean("is_router", false) || (gwIp.isNotEmpty() && ip == gwIp) || ip.endsWith(".1") || ip.endsWith(".254")

            fun construirRequest(authHeader: String? = null): Request {
                val refTarget = headersIn?.optString("Referer", "")?.takeIf { it.isNotBlank() } ?: "$scheme://$ip/"
                val rb = Request.Builder()
                    .url(url)
                    .header("Origin", "$scheme://$ip")
                    .header("Referer", refTarget)
                if (esRouter) {
                    rb.header("Connection", "close")
                }

                if (headersIn != null) {
                    val keys = headersIn.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val kl = k.lowercase()
                        if (kl in headersBloqueados) continue
                        if (authHeader != null && kl == "authorization") continue
                        val v = headersIn.optString(k, "")
                        if (v.isNotEmpty()) rb.header(k, v)
                    }
                }
                if (authHeader != null) rb.header("Authorization", authHeader)

                val reqBody = if (method in listOf("POST", "PUT", "PATCH", "DELETE")) {
                    bodyBytes.toRequestBody(contentType?.toMediaTypeOrNull())
                } else null
                return rb.method(method, reqBody).build()
            }

            var response = proxyClient.newCall(construirRequest()).execute()

            if (response.code == 401 && !hasAuth && !esRouter) {
                val wwwAuth = response.header("WWW-Authenticate") ?: ""
                val credsLista = buildList {
                    credencialesPorIp[ip]?.let { add(it) }
                    credencialesDigest.forEach { if (it !in this) add(it) }
                }
                if (wwwAuth.startsWith("Digest", ignoreCase = true)) {
                    for ((usr, pwd) in credsLista) {
                        val digestHeader = construirDigestHeader(wwwAuth, method, path, usr, pwd) ?: break
                        response.close()
                        response = proxyClient.newCall(construirRequest(digestHeader)).execute()
                        if (response.code != 401) break
                    }
                } else if (wwwAuth.startsWith("Basic", ignoreCase = true) || wwwAuth.isBlank()) {
                    for ((usr, pwd) in credsLista) {
                        val basicHeader = "Basic " + Base64.encodeToString("$usr:$pwd".toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                        response.close()
                        response = proxyClient.newCall(construirRequest(basicHeader)).execute()
                        if (response.code != 401) break
                    }
                }
            }

            response.use { r ->
                val rawResp = r.body?.bytes() ?: ByteArray(0)
                if (rawResp.size > 4 * 1024 * 1024) {
                    enviarErrorProxy(ws, reqId, "Respuesta demasiado grande (> 4 MB) para el túnel.")
                    return
                }

                val respHeaders = JSONObject()
                val setCookies = r.headers("Set-Cookie")
                for (i in 0 until r.headers.size) {
                    val name = r.headers.name(i)
                    if (name.equals("Set-Cookie", ignoreCase = true)) continue
                    respHeaders.put(name, r.headers.value(i))
                }
                if (setCookies.isNotEmpty()) {
                    val arr = JSONArray()
                    setCookies.forEach { arr.put(it) }
                    respHeaders.put("Set-Cookie", arr)
                }

                val out = JSONObject()
                    .put("tipo", "http_resp")
                    .put("req_id", reqId)
                    .put("status", r.code)
                    .put("headers", respHeaders)
                    .put("body_b64", Base64.encodeToString(rawResp, Base64.NO_WRAP))

                ws.send(out.toString())
            }
        } catch (e: Exception) {
            enviarErrorProxy(ws, reqId, "No se pudo conectar a $scheme://$ip ($path): ${e.message}")
        } finally {
            proxySemaphore.release()
        }
    }

    private fun enviarErrorProxy(ws: WebSocket, reqId: String, msg: String) {
        try {
            ws.send(
                JSONObject()
                    .put("tipo", "http_resp")
                    .put("req_id", reqId)
                    .put("error", msg)
                    .toString()
            )
        } catch (_: Exception) {}
    }

    private fun construirDigestHeader(wwwAuth: String, method: String, uri: String, user: String, pass: String): String? {
        fun extraer(campo: String): String? {
            val regex = Regex("""$campo=(?:"([^"]*)"|([^,\s]*))""", RegexOption.IGNORE_CASE)
            val m = regex.find(wwwAuth) ?: return null
            val v = m.groupValues[1].ifEmpty { m.groupValues[2] }
            return if (v.isEmpty()) null else v
        }
        val realm = extraer("realm") ?: return null
        val nonce = extraer("nonce") ?: return null
        val qop = extraer("qop")
        val opaque = extraer("opaque")

        fun md5(s: String): String =
            MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

        val ha1 = md5("$user:$realm:$pass")
        val ha2 = md5("$method:$uri")
        val cnonce = "emg${System.currentTimeMillis() % 100000}"
        val nc = "00000001"

        val respHash = if (qop != null && qop.contains("auth")) {
            md5("$ha1:$nonce:$nc:$cnonce:auth:$ha2")
        } else {
            md5("$ha1:$nonce:$ha2")
        }

        val sb = StringBuilder("""Digest username="$user", realm="$realm", nonce="$nonce", uri="$uri", response="$respHash"""")
        if (qop != null && qop.contains("auth")) {
            sb.append(""", qop=auth, nc=$nc, cnonce="$cnonce"""")
        }
        if (opaque != null) {
            sb.append(""", opaque="$opaque"""")
        }
        return sb.toString()
    }

    private fun manejarCheckLanIp(ws: WebSocket, msg: JSONObject) {
        val reqId = msg.optString("req_id")
        val ip = msg.optString("ip").trim()
        if (!NetworkHelper.esIpPrivada(ip)) {
            try {
                ws.send(JSONObject().put("tipo", "check_lan_ip_resp").put("req_id", reqId).put("ocupada", false).toString())
            } catch (_: Exception) {}
            return
        }

        val lanNet = logContext?.let { NetworkHelper.obtenerInfoLan(it).lanNetwork }
        var ocupada = false
        try {
            NetworkHelper.crearSocketLan(lanNet).use { s ->
                s.connect(InetSocketAddress(ip, 4028), 700)
                ocupada = true
            }
        } catch (_: Exception) {}

        if (!ocupada) {
            var conn: HttpURLConnection? = null
            try {
                conn = NetworkHelper.abrirConexionHttpLan(lanNet, URL("http://$ip/cgi-bin/stats.cgi")).apply {
                    requestMethod = "GET"
                    connectTimeout = 1400
                    readTimeout = 1400
                }
                val code = conn.responseCode
                val wwwL = (conn.getHeaderField("WWW-Authenticate") ?: "").lowercase()
                if (listOf("antminer", "bitmain", "whatsminer", "avalon", "vnish", "braiins", "luxos", "cgminer", "bmminer").any { wwwL.contains(it) }) {
                    ocupada = true
                } else if (code == 200) {
                    val txt = conn.inputStream.bufferedReader().readText().lowercase()
                    if (listOf("stats", "minertype", "antminer", "cgminer", "bmminer").any { txt.contains(it) }) {
                        ocupada = true
                    }
                }
            } catch (_: Exception) {
            } finally {
                try { conn?.disconnect() } catch (_: Exception) {}
            }
        }

        val resp = JSONObject()
            .put("tipo", "check_lan_ip_resp")
            .put("req_id", reqId)
            .put("ocupada", ocupada)
            .put("tipo_disp", if (ocupada) "minero" else "libre")
            .put("nom_disp", if (ocupada) "Minero ASIC" else "IP Libre")

        try { ws.send(resp.toString()) } catch (_: Exception) {}
    }
}
