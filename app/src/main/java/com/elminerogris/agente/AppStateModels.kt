package com.elminerogris.agente

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class UsuarioInfo(
    val username: String = "",
    val plan: String = "Gratis",
    val esPro: Boolean = false,
    val proDias: Int? = null,
    val limiteEfectivo: Int = 3,
    val tarifaKwh: Double = 0.0,
    val comisionPool: Double = 0.0
)

data class RedBtcInfo(
    val precioBtc: Double = 0.0,
    val dificultadT: Double = 0.0,
    val recompensa: Double = 3.125,
    val redEhs: Double = 0.0
)

data class ResumenFlota(
    val total: Int = 0,
    val online: Int = 0,
    val minando: Int = 0,
    val sleep: Int = 0,
    val offline: Int = 0,
    val alertaTemp: Int = 0,
    val alertaHw: Int = 0,
    val hashrateTh: Double = 0.0,
    val ksolTotal: Double = 0.0,
    val ghsTotal: Double = 0.0,
    val consumoKw: Double = 0.0,
    val tempMax: Int = 0,
    val ingresoDiaUsd: Double = 0.0,
    val gananciaDiaUsd: Double = 0.0
)

data class AgenteItem(
    val agentId: String,
    val device: String,
    val runMode: String,
    val online: Boolean,
    val tunelActivo: Boolean,
    val batteryPct: Int,
    val charging: Boolean,
    val localIp: String,
    val appVersion: String
)

data class GranjaItem(
    val farmId: String,
    val nombre: String,
    val ciudad: String,
    val pais: String,
    val total: Int,
    val online: Int,
    val hashrateTh: Double,
    val agentes: List<AgenteItem>
)

data class MineroItem(
    val ip: String,
    val nombre: String,
    val modelo: String,
    val farmId: String,
    val agentId: String,
    val granjaNombre: String,
    val algoritmo: String,
    val moneda: String,
    val unidad: String,
    val unidadEfi: String,
    val online: Boolean,
    val esSleep: Boolean,
    val minando: Boolean,
    val segsDesconectado: Int,
    val uptime: String,
    val hashrate: Double,
    val hashrate30m: Double,
    val consumoKw: Double,
    val eficiencia: Double,
    val tempMax: Int,
    val tempAmb: Int,
    val errores: Int,
    val fans: String,
    val placasActivas: Int,
    val chipsTotales: Int,
    val pool1: String,
    val worker1: String,
    val status1: String,
    val acc1: Int,
    val rej1: Int,
    val pctRej: Double,
    val gananciaDiaUsd: Double,
    val mac: String,
    val firmware: String
)

data class AppDashboardData(
    val ts: Long = 0L,
    val usuario: UsuarioInfo = UsuarioInfo(),
    val red: RedBtcInfo = RedBtcInfo(),
    val resumen: ResumenFlota = ResumenFlota(),
    val granjas: List<GranjaItem> = emptyList(),
    val mineros: List<MineroItem> = emptyList(),
    val desdeCache: Boolean = false
)

data class GrafPunto(
    val ts: Long,
    val hr: Double,
    val temp: Int,
    val amb: Int?,
    val err: Int
)

data class CadenaInfo(
    val id: Int,
    val hr: Double,
    val tempChip: Int,
    val tempPcb: Int,
    val chips: Int,
    val hw: Int,
    val freq: Int
)

data class PoolInfo(
    val idx: Int,
    val url: String,
    val worker: String,
    val status: String,
    val acc: Int,
    val rej: Int
)

data class MineroDetalleData(
    val ts: Long = 0L,
    val rango: String = "24h",
    val pasoSeg: Int = 60,
    val ip: String = "",
    val nombre: String = "",
    val modelo: String = "",
    val farmId: String = "",
    val agentId: String = "",
    val algoritmo: String = "SHA-256",
    val moneda: String = "BTC",
    val unidad: String = "TH/s",
    val unidadEfi: String = "J/TH",
    val online: Boolean = false,
    val esSleep: Boolean = false,
    val tunelActivo: Boolean = false,
    val hashrate: Double = 0.0,
    val hashrate30m: Double = 0.0,
    val tempMax: Int = 0,
    val tempAmb: Int = 0,
    val consumoKw: Double = 0.0,
    val eficiencia: Double = 0.0,
    val errores: Int = 0,
    val fans: String = "0 / 0 RPM",
    val uptime: String = "",
    val mac: String = "-",
    val serial: String = "-",
    val firmware: String = "-",
    val hostname: String = "-",
    val netProto: String = "Static",
    val gateway: String = "",
    val cadenas: List<CadenaInfo> = emptyList(),
    val pools: List<PoolInfo> = emptyList(),
    val puntos: List<GrafPunto> = emptyList(),
    val desdeCache: Boolean = false
)

object AppJsonParser {
    fun parseDashboard(raw: String, desdeCache: Boolean = false): AppDashboardData? {
        return try {
            val root = JSONObject(raw)
            if (!root.optBoolean("ok", false)) return null
            val uObj = root.optJSONObject("usuario") ?: JSONObject()
            val rObj = root.optJSONObject("red") ?: JSONObject()
            val resObj = root.optJSONObject("resumen") ?: JSONObject()

            val usuario = UsuarioInfo(
                username = uObj.optString("username", ""),
                plan = uObj.optString("plan", "Gratis"),
                esPro = uObj.optBoolean("es_pro", false),
                proDias = if (uObj.isNull("pro_dias")) null else uObj.optInt("pro_dias"),
                limiteEfectivo = uObj.optInt("limite_efectivo", 3),
                tarifaKwh = uObj.optDouble("tarifa_kwh", 0.0),
                comisionPool = uObj.optDouble("comision_pool", 0.0)
            )
            val red = RedBtcInfo(
                precioBtc = rObj.optDouble("precio_btc", 0.0),
                dificultadT = rObj.optDouble("dificultad_t", 0.0),
                recompensa = rObj.optDouble("recompensa", 3.125),
                redEhs = rObj.optDouble("red_ehs", 0.0)
            )
            val resumen = ResumenFlota(
                total = resObj.optInt("total", 0),
                online = resObj.optInt("online", 0),
                minando = resObj.optInt("minando", 0),
                sleep = resObj.optInt("sleep", 0),
                offline = resObj.optInt("offline", 0),
                alertaTemp = resObj.optInt("alerta_temp", 0),
                alertaHw = resObj.optInt("alerta_hw", 0),
                hashrateTh = resObj.optDouble("hashrate_th", 0.0),
                ksolTotal = resObj.optDouble("ksol_total", 0.0),
                ghsTotal = resObj.optDouble("ghs_total", 0.0),
                consumoKw = resObj.optDouble("consumo_kw", 0.0),
                tempMax = resObj.optInt("temp_max", 0),
                ingresoDiaUsd = resObj.optDouble("ingreso_dia_usd", 0.0),
                gananciaDiaUsd = resObj.optDouble("ganancia_dia_usd", 0.0)
            )

            val granjasArr = root.optJSONArray("granjas") ?: JSONArray()
            val granjas = buildList {
                for (i in 0 until granjasArr.length()) {
                    val gObj = granjasArr.optJSONObject(i) ?: continue
                    val agArr = gObj.optJSONArray("agentes") ?: JSONArray()
                    val agentes = buildList {
                        for (j in 0 until agArr.length()) {
                            val a = agArr.optJSONObject(j) ?: continue
                            add(
                                AgenteItem(
                                    agentId = a.optString("agent_id", ""),
                                    device = a.optString("device", "Agente"),
                                    runMode = a.optString("run_mode", "Agente"),
                                    online = a.optBoolean("online", false),
                                    tunelActivo = a.optBoolean("tunel_activo", false),
                                    batteryPct = a.optInt("battery_pct", -1),
                                    charging = a.optBoolean("charging", false),
                                    localIp = a.optString("local_ip", ""),
                                    appVersion = a.optString("app_version", "")
                                )
                            )
                        }
                    }
                    add(
                        GranjaItem(
                            farmId = gObj.optString("farm_id", ""),
                            nombre = gObj.optString("nombre", "Granja"),
                            ciudad = gObj.optString("ciudad", ""),
                            pais = gObj.optString("pais", ""),
                            total = gObj.optInt("total", 0),
                            online = gObj.optInt("online", 0),
                            hashrateTh = gObj.optDouble("hashrate_th", 0.0),
                            agentes = agentes
                        )
                    )
                }
            }

            val minArr = root.optJSONArray("mineros") ?: JSONArray()
            val mineros = buildList {
                for (i in 0 until minArr.length()) {
                    val m = minArr.optJSONObject(i) ?: continue
                    add(
                        MineroItem(
                            ip = m.optString("ip", ""),
                            nombre = m.optString("nombre", ""),
                            modelo = m.optString("modelo", "Antminer"),
                            farmId = m.optString("farm_id", ""),
                            agentId = m.optString("agent_id", "default"),
                            granjaNombre = m.optString("granja_nombre", "Granja Principal"),
                            algoritmo = m.optString("algoritmo", "SHA-256"),
                            moneda = m.optString("moneda", "BTC"),
                            unidad = m.optString("unidad", "TH/s"),
                            unidadEfi = m.optString("unidad_efi", "J/TH"),
                            online = m.optBoolean("online", false),
                            esSleep = m.optBoolean("es_sleep", false),
                            minando = m.optBoolean("minando", false),
                            segsDesconectado = m.optInt("segs_desconectado", 0),
                            uptime = m.optString("uptime", ""),
                            hashrate = m.optDouble("hashrate", 0.0),
                            hashrate30m = m.optDouble("hashrate_30m", 0.0),
                            consumoKw = m.optDouble("consumo_kw", 0.0),
                            eficiencia = m.optDouble("eficiencia", 0.0),
                            tempMax = m.optInt("temp_max", 0),
                            tempAmb = m.optInt("temp_amb", 0),
                            errores = m.optInt("errores", 0),
                            fans = m.optString("fans", "0 / 0 RPM"),
                            placasActivas = m.optInt("placas_activas", 0),
                            chipsTotales = m.optInt("chips_totales", 0),
                            pool1 = m.optString("pool1", "-"),
                            worker1 = m.optString("worker1", "-"),
                            status1 = m.optString("status1", "Dead"),
                            acc1 = m.optInt("acc1", 0),
                            rej1 = m.optInt("rej1", 0),
                            pctRej = m.optDouble("pct_rej", 0.0),
                            gananciaDiaUsd = m.optDouble("ganancia_dia_usd", 0.0),
                            mac = m.optString("mac", "-"),
                            firmware = m.optString("firmware", "-")
                        )
                    )
                }
            }

            AppDashboardData(
                ts = root.optLong("ts", System.currentTimeMillis() / 1000L),
                usuario = usuario,
                red = red,
                resumen = resumen,
                granjas = granjas,
                mineros = mineros,
                desdeCache = desdeCache
            )
        } catch (_: Exception) {
            null
        }
    }

    fun parseMinerDetail(raw: String, desdeCache: Boolean = false): MineroDetalleData? {
        return try {
            val root = JSONObject(raw)
            if (!root.optBoolean("ok", false)) return null
            val m = root.optJSONObject("minero") ?: return null

            val cadArr = m.optJSONArray("cadenas") ?: JSONArray()
            val cadenas = buildList {
                for (i in 0 until cadArr.length()) {
                    val c = cadArr.optJSONObject(i) ?: continue
                    add(
                        CadenaInfo(
                            id = c.optInt("id", i),
                            hr = c.optDouble("hr", 0.0),
                            tempChip = c.optInt("temp_c", 0),
                            tempPcb = c.optInt("temp_p", 0),
                            chips = c.optInt("chips", 0),
                            hw = c.optInt("hw", 0),
                            freq = c.optInt("freq", 0)
                        )
                    )
                }
            }

            val pArr = m.optJSONArray("pools") ?: JSONArray()
            val pools = buildList {
                for (i in 0 until pArr.length()) {
                    val p = pArr.optJSONObject(i) ?: continue
                    add(
                        PoolInfo(
                            idx = p.optInt("idx", i + 1),
                            url = p.optString("url", "-"),
                            worker = p.optString("worker", "-"),
                            status = p.optString("status", "Dead"),
                            acc = p.optInt("acc", 0),
                            rej = p.optInt("rej", 0)
                        )
                    )
                }
            }

            val ptsArr = root.optJSONArray("puntos") ?: JSONArray()
            val puntos = buildList {
                for (i in 0 until ptsArr.length()) {
                    val pt = ptsArr.optJSONArray(i) ?: continue
                    if (pt.length() < 5) continue
                    val ambVal = if (pt.isNull(3)) null else pt.optInt(3)
                    add(
                        GrafPunto(
                            ts = pt.optLong(0, 0L),
                            hr = pt.optDouble(1, 0.0),
                            temp = pt.optInt(2, 0),
                            amb = ambVal,
                            err = pt.optInt(4, 0)
                        )
                    )
                }
            }

            MineroDetalleData(
                ts = root.optLong("ts", System.currentTimeMillis() / 1000L),
                rango = root.optString("rango", "24h"),
                pasoSeg = root.optInt("paso_seg", 60),
                ip = m.optString("ip", ""),
                nombre = m.optString("nombre", ""),
                modelo = m.optString("modelo", "Antminer"),
                farmId = m.optString("farm_id", ""),
                agentId = m.optString("agent_id", "default"),
                algoritmo = m.optString("algoritmo", "SHA-256"),
                moneda = m.optString("moneda", "BTC"),
                unidad = m.optString("unidad", "TH/s"),
                unidadEfi = m.optString("unidad_efi", "J/TH"),
                online = m.optBoolean("online", false),
                esSleep = m.optBoolean("es_sleep", false),
                tunelActivo = m.optBoolean("tunel_activo", false),
                hashrate = m.optDouble("hashrate", 0.0),
                hashrate30m = m.optDouble("hashrate_30m", 0.0),
                tempMax = m.optInt("temp_max", 0),
                tempAmb = m.optInt("temp_amb", 0),
                consumoKw = m.optDouble("consumo_kw", 0.0),
                eficiencia = m.optDouble("eficiencia", 0.0),
                errores = m.optInt("errores", 0),
                fans = m.optString("fans", "0 / 0 RPM"),
                uptime = m.optString("uptime", ""),
                mac = m.optString("mac", "-"),
                serial = m.optString("serial", "-"),
                firmware = m.optString("firmware", "Desconocido"),
                hostname = m.optString("hostname", "-"),
                netProto = m.optString("net_proto", "Static"),
                gateway = m.optString("gateway", ""),
                cadenas = cadenas,
                pools = pools,
                puntos = puntos,
                desdeCache = desdeCache
            )
        } catch (_: Exception) {
            null
        }
    }
}

object AppCacheStore {
    private fun safeKey(raw: String): String = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    fun saveDashboard(ctx: Context, ownerKey: String, json: String) {
        try {
            File(ctx.filesDir, "cache_dash_${safeKey(ownerKey)}.json").writeText(json)
        } catch (_: Exception) {}
    }

    fun loadDashboard(ctx: Context, ownerKey: String): AppDashboardData? {
        return try {
            val f = File(ctx.filesDir, "cache_dash_${safeKey(ownerKey)}.json")
            if (!f.exists()) return null
            AppJsonParser.parseDashboard(f.readText(), desdeCache = true)
        } catch (_: Exception) {
            null
        }
    }

    fun saveMinerDetail(ctx: Context, ownerKey: String, ip: String, rango: String, json: String) {
        try {
            File(ctx.filesDir, "cache_miner_${safeKey(ownerKey)}_${safeKey(ip)}_${safeKey(rango)}.json").writeText(json)
        } catch (_: Exception) {}
    }

    fun loadMinerDetail(ctx: Context, ownerKey: String, ip: String, rango: String): MineroDetalleData? {
        return try {
            val f = File(ctx.filesDir, "cache_miner_${safeKey(ownerKey)}_${safeKey(ip)}_${safeKey(rango)}.json")
            if (!f.exists()) return null
            AppJsonParser.parseMinerDetail(f.readText(), desdeCache = true)
        } catch (_: Exception) {
            null
        }
    }

    fun clearAll(ctx: Context) {
        try {
            ctx.filesDir.listFiles()?.forEach { f ->
                if (f.name.startsWith("cache_dash_") || f.name.startsWith("cache_miner_")) {
                    f.delete()
                }
            }
        } catch (_: Exception) {}
    }
}
