package com.elminerogris.agente

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class UsuarioInfo(
    val username: String = "",
    val email: String = "",
    val emailVerificado: Boolean = true,
    val emailEnvioActivo: Boolean = false,
    val rol: String = "owner",
    val esAdmin: Boolean = false,
    val totpActivo: Boolean = false,
    val plan: String = "Gratis",
    val planDetalle: String = "Gratis",
    val saldoUsdt: Double = 0.0,
    val proHasta: String = "",
    val granjasMax: Int = 1,
    val granjasUsadas: Int = 0,
    val esPro: Boolean = false,
    val esProAvanzado: Boolean = false,
    val tieneWatchdog: Boolean = false,
    val esPruebaPro: Boolean = false,
    val proDias: Int? = null,
    val limiteEfectivo: Int = 3,
    val tarifaKwh: Double = 0.0,
    val comisionPool: Double = 0.0,
    val minerUser: String = "root",
    val alertasActivas: Boolean = false,
    val tgConfigurado: Boolean = false,
    val tgChatId: String = "",
    val wdActivo: Boolean = false,
    val protActivo: Boolean = false,
    val curtActivo: Boolean = false,
    val umbralTemp: Int = 80,
    val umbralHr: Double = 50.0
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
    val efiMedia: Double = 0.0,
    val tempMax: Int = 0,
    val ingresoDiaUsd: Double = 0.0,
    val gananciaDiaUsd: Double = 0.0,
    val ingresoMesUsd: Double = 0.0,
    val gananciaMesUsd: Double = 0.0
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
    val appVersion: String,
    val deviceType: String = "",
    val batteryTempC: Double = 0.0,
    val ultimaAct: String = ""
)

data class GranjaItem(
    val farmId: String,
    val nombre: String,
    val ciudad: String,
    val pais: String,
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val subred: String = "",
    val gateway: String = "",
    val routerMac: String = "",
    val agentId: String = "",
    val notas: String = "",
    val capKw: Double = 50.0,
    val tarifaKwh: Double = 0.0,
    val consumoKw: Double = 0.0,
    val costoDiaUsd: Double = 0.0,
    val gananciaDiaUsd: Double = 0.0,
    val ingresoDiaUsd: Double = 0.0,
    val tempMax: Int = 0,
    val todosSleep: Boolean = false,
    val total: Int = 0,
    val online: Int = 0,
    val hashrateTh: Double = 0.0,
    val agentes: List<AgenteItem> = emptyList()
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
    val pool2: String = "",
    val pool3: String = "",
    val status1: String,
    val acc1: Int,
    val rej1: Int,
    val pctRej: Double,
    val gananciaDiaUsd: Double,
    val ingresoDiaUsd: Double = 0.0,
    val mac: String,
    val firmware: String,
    val corteActivo: Boolean = false,
    val corteTemp: Int = 85,
    val watchdogActivo: Boolean = true,
    val wdCuarentena: Boolean = false,
    val hostname: String = "-",
    val netProto: String = "Static",
    val netmask: String = "255.255.255.0",
    val gateway: String = "",
    val dns: String = "8.8.8.8",
    val sparkline: List<Double> = emptyList()
)

data class AlertaEventoItem(
    val id: Int = 0,
    val ip: String = "",
    val tipo: String = "INFO",
    val mensaje: String = "",
    val fecha: String = ""
)

data class AppDashboardData(
    val ts: Long = 0L,
    val usuario: UsuarioInfo = UsuarioInfo(),
    val red: RedBtcInfo = RedBtcInfo(),
    val resumen: ResumenFlota = ResumenFlota(),
    val granjas: List<GranjaItem> = emptyList(),
    val mineros: List<MineroItem> = emptyList(),
    val alertasRecientes: List<AlertaEventoItem> = emptyList(),
    val desdeCache: Boolean = false
)

data class PlacaTempPoint(
    val id: Int,
    val tempChip: Int,
    val tempSec: Int
)

data class GrafPunto(
    val ts: Long,
    val hr: Double,
    val temp: Int,
    val amb: Int?,
    val err: Int,
    val tempMin: Int? = null,
    val placas: List<PlacaTempPoint> = emptyList()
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
    val rej: Int,
    val pass: String = "123"
)

data class MineroDetalleData(
    val ts: Long = 0L,
    val rango: String = "24h",
    val pasoSeg: Int = 60,
    val ip: String = "",
    val nombre: String = "",
    val modelo: String = "",
    val marca: String = "Antminer",
    val credUser: String = "root",
    val credPass: String = "root",
    val farmId: String = "",
    val agentId: String = "",
    val farmCity: String = "",
    val farmLat: Double = -17.7833,
    val farmLon: Double = -63.1821,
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
    val err24h: Int = -1,
    val lastPointTs: Long = 0L,
    val fans: String = "0 / 0 RPM",
    val uptime: String = "",
    val mac: String = "-",
    val serial: String = "-",
    val firmware: String = "-",
    val hostname: String = "-",
    val netProto: String = "Static",
    val netmask: String = "255.255.255.0",
    val gateway: String = "",
    val dns: String = "8.8.8.8",
    val corteActivo: Boolean = false,
    val corteTemp: Int = 85,
    val watchdogActivo: Boolean = true,
    val wdCuarentena: Boolean = false,
    val cadenas: List<CadenaInfo> = emptyList(),
    val pools: List<PoolInfo> = emptyList(),
    val puntos: List<GrafPunto> = emptyList(),
    val workersSugeridos: List<String> = emptyList(),
    val desdeCache: Boolean = false
)

data class AlertasConfigData(
    val tgToken: String = "",
    val tgChatId: String = "",
    val alertasActivas: Boolean = false,
    val umbralTemp: Int = 80,
    val umbralHr: Double = 50.0,
    val wdActivo: Boolean = false,
    val wdZeroHr: Boolean = false,
    val wdDeadBoard: Boolean = false,
    val wdColdOn: Boolean = false,
    val wdColdTemp: Int = 31,
    val protActivo: Boolean = false,
    val protTempOn: Boolean = false,
    val protTempVal: Int = 85,
    val protTempAccion: String = "sleep",
    val protClimaOn: Boolean = false,
    val protClimaVal: Int = 38,
    val protFanOn: Boolean = false,
    val protWakeupOn: Boolean = false,
    val curtActivo: Boolean = false,
    val curtInicio: String = "18:00",
    val curtFin: String = "22:00",
    val curtAccion: String = "profile|low"
)

data class AlertasScreenData(
    val config: AlertasConfigData = AlertasConfigData(),
    val alertas: List<AlertaEventoItem> = emptyList()
)

data class ScannerAgentInfo(
    val agentId: String = "",
    val nombre: String = "",
    val online: Boolean = false,
    val localIp: String = "",
    val subred: String = ""
)

data class ScannerGroupInfo(
    val farmId: String = "",
    val farmNombre: String = "",
    val ciudad: String = "",
    val subred: String = "",
    val onlineCount: Int = 0,
    val agentes: List<ScannerAgentInfo> = emptyList(),
    val mineros: List<ScannerMinerItem> = emptyList()
)

data class ScannerScreenData(
    val esPro: Boolean = true,
    val limite: Int = 5000,
    val activosCount: Int = 0,
    val routersCount: Int = 0,
    val granjas: List<GranjaItem> = emptyList(),
    val grupos: List<ScannerGroupInfo> = emptyList(),
    val descubiertos: List<ScannerMinerItem> = emptyList()
)

data class ScannerMinerItem(
    val ip: String = "",
    val mac: String = "-",
    val agentId: String = "",
    val farmId: String = "",
    val routerFarmId: String = "",
    val marca: String = "",
    val modelo: String = "Antminer",
    val algoritmo: String = "SHA-256",
    val moneda: String = "BTC",
    val nombre: String = "",
    val credDefecto: String = "root / root",
    val credUser: String = "root",
    val credPass: String = "root",
    val credPersonalizada: Boolean = false,
    val credAlt: String = "",
    val credNota: String = "",
    val hashrate: Double = 0.0,
    val tempMax: Int = 0,
    val ultimaAct: String = "",
    val esAsic: Boolean = true,
    val yaAgregado: Boolean = false
)

object AppJsonParser {
    fun parseDashboard(raw: String, desdeCache: Boolean = false): AppDashboardData? {
        return try {
            val root = JSONObject(raw)
            if (!root.optBoolean("ok", false)) return null
            val uObj = root.optJSONObject("usuario") ?: JSONObject()
            val rObj = root.optJSONObject("red") ?: JSONObject()
            val resObj = root.optJSONObject("resumen") ?: JSONObject()

            val planRaw = uObj.optString("plan", "Gratis")
            val usuario = UsuarioInfo(
                username = uObj.optString("username", ""),
                email = uObj.optString("email", ""),
                emailVerificado = uObj.optBoolean("email_verificado", true),
                emailEnvioActivo = uObj.optBoolean("email_envio_activo", false),
                rol = uObj.optString("rol", "owner"),
                esAdmin = uObj.optBoolean("es_admin", false),
                totpActivo = uObj.optBoolean("totp_activo", false),
                plan = planRaw,
                planDetalle = uObj.optString("plan_detalle", planRaw).ifEmpty { planRaw },
                saldoUsdt = uObj.optDouble("saldo_usdt", 0.0),
                proHasta = uObj.optString("pro_hasta", ""),
                granjasMax = uObj.optInt("granjas_max", if (uObj.optBoolean("es_pro", false)) 5 else 1),
                granjasUsadas = uObj.optInt("granjas_usadas", 0),
                esPro = uObj.optBoolean("es_pro", false),
                esProAvanzado = uObj.optBoolean("es_pro_avanzado", uObj.optBoolean("es_pro", false)),
                tieneWatchdog = uObj.optBoolean("tiene_watchdog", uObj.optBoolean("es_pro", false)),
                esPruebaPro = uObj.optBoolean("es_prueba_pro", false),
                proDias = if (uObj.isNull("pro_dias")) null else uObj.optInt("pro_dias"),
                limiteEfectivo = uObj.optInt("limite_efectivo", 3),
                tarifaKwh = uObj.optDouble("tarifa_kwh", 0.0),
                comisionPool = uObj.optDouble("comision_pool", 0.0),
                minerUser = uObj.optString("miner_user", "root"),
                alertasActivas = uObj.optBoolean("alertas_activas", false),
                tgConfigurado = uObj.optBoolean("tg_configurado", false),
                tgChatId = uObj.optString("tg_chat_id", ""),
                wdActivo = uObj.optBoolean("wd_activo", false),
                protActivo = uObj.optBoolean("prot_activo", false),
                curtActivo = uObj.optBoolean("curt_activo", false),
                umbralTemp = uObj.optInt("umbral_temp", 80),
                umbralHr = uObj.optDouble("umbral_hr", 50.0)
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
                efiMedia = resObj.optDouble("efi_media", 0.0),
                tempMax = resObj.optInt("temp_max", 0),
                ingresoDiaUsd = resObj.optDouble("ingreso_dia_usd", 0.0),
                gananciaDiaUsd = resObj.optDouble("ganancia_dia_usd", 0.0),
                ingresoMesUsd = resObj.optDouble("ingreso_mes_usd", 0.0),
                gananciaMesUsd = resObj.optDouble("ganancia_mes_usd", 0.0)
            )

            val granjasArr = root.optJSONArray("granjas") ?: JSONArray()
            val granjas = buildList {
                for (i in 0 until granjasArr.length()) {
                    val gObj = granjasArr.optJSONObject(i) ?: continue
                    val agArr = gObj.optJSONArray("agentes") ?: JSONArray()
                    val agentes = buildList {
                        for (j in 0 until agArr.length()) {
                            val a = agArr.optJSONObject(j) ?: continue
                            val rawMode = a.optString("run_mode", "Agente")
                            val cleanMode = if (rawMode.contains("apk", ignoreCase = true)) "App Android" else rawMode
                            add(
                                AgenteItem(
                                    agentId = a.optString("agent_id", ""),
                                    device = a.optString("device", "Agente"),
                                    runMode = cleanMode,
                                    online = a.optBoolean("online", false),
                                    tunelActivo = a.optBoolean("tunel_activo", false),
                                    batteryPct = a.optInt("battery_pct", -1),
                                    charging = a.optBoolean("charging", false),
                                    localIp = a.optString("local_ip", ""),
                                    appVersion = a.optString("app_version", ""),
                                    deviceType = a.optString("device_type", ""),
                                    batteryTempC = a.optDouble("battery_temp_c", 0.0),
                                    ultimaAct = a.optString("ultima_act", "")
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
                            lat = gObj.optDouble("lat", 0.0),
                            lon = gObj.optDouble("lon", 0.0),
                            subred = gObj.optString("subred", ""),
                            gateway = gObj.optString("gateway", ""),
                            routerMac = gObj.optString("router_mac", ""),
                            agentId = gObj.optString("agent_id", ""),
                            notas = gObj.optString("notas", ""),
                            capKw = gObj.optDouble("cap_kw", 50.0),
                            tarifaKwh = gObj.optDouble("tarifa_kwh", 0.0),
                            consumoKw = gObj.optDouble("consumo_kw", 0.0),
                            costoDiaUsd = gObj.optDouble("costo_dia_usd", 0.0),
                            gananciaDiaUsd = gObj.optDouble("ganancia_dia_usd", 0.0),
                            ingresoDiaUsd = gObj.optDouble("ingreso_dia_usd", 0.0),
                            tempMax = gObj.optInt("temp_max", 0),
                            todosSleep = gObj.optBoolean("todos_sleep", false),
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
                            pool2 = m.optString("pool2", ""),
                            pool3 = m.optString("pool3", ""),
                            status1 = m.optString("status1", "Dead"),
                            acc1 = m.optInt("acc1", 0),
                            rej1 = m.optInt("rej1", 0),
                            pctRej = m.optDouble("pct_rej", 0.0),
                            gananciaDiaUsd = m.optDouble("ganancia_dia_usd", 0.0),
                            ingresoDiaUsd = m.optDouble("ingreso_dia_usd", 0.0),
                            mac = m.optString("mac", "-"),
                            firmware = m.optString("firmware", "-"),
                            corteActivo = m.optBoolean("corte_activo", false),
                            corteTemp = m.optInt("corte_temp", 85),
                            watchdogActivo = m.optBoolean("watchdog_activo", true),
                            wdCuarentena = m.optBoolean("wd_cuarentena", false),
                            hostname = m.optString("hostname", "-"),
                            netProto = m.optString("net_proto", "Static"),
                            netmask = m.optString("netmask", "255.255.255.0"),
                            gateway = m.optString("gateway", ""),
                            dns = m.optString("dns", "8.8.8.8"),
                            sparkline = buildList {
                                val spArr = m.optJSONArray("sparkline")
                                if (spArr != null) {
                                    for (spIdx in 0 until spArr.length()) {
                                        val v = spArr.optDouble(spIdx, -1.0)
                                        if (!v.isNaN() && v >= 0.0) add(v)
                                    }
                                }
                            }
                        )
                    )
                }
            }

            val alArr = root.optJSONArray("alertas_recientes") ?: JSONArray()
            val alertasRecientes = buildList {
                for (i in 0 until alArr.length()) {
                    val a = alArr.optJSONObject(i) ?: continue
                    add(
                        AlertaEventoItem(
                            id = a.optInt("id", 0),
                            ip = a.optString("ip", ""),
                            tipo = a.optString("tipo", "INFO"),
                            mensaje = a.optString("mensaje", ""),
                            fecha = a.optString("fecha", "")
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
                alertasRecientes = alertasRecientes,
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
                            rej = p.optInt("rej", 0),
                            pass = p.optString("pass", "123")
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
                    val tMinVal = if (pt.length() > 5 && !pt.isNull(5)) pt.optInt(5) else null
                    val cadsArrPt = if (pt.length() > 6) pt.optJSONArray(6) else null
                    val placasPt = if (cadsArrPt != null) {
                        buildList {
                            for (j in 0 until cadsArrPt.length()) {
                                val rowP = cadsArrPt.optJSONArray(j)
                                if (rowP != null && rowP.length() >= 3) {
                                    add(PlacaTempPoint(rowP.optInt(0, j), rowP.optInt(1, 0), rowP.optInt(2, 0)))
                                } else {
                                    val objP = cadsArrPt.optJSONObject(j)
                                    if (objP != null) {
                                        add(PlacaTempPoint(objP.optInt("id", j), objP.optInt("temp_c", 0), objP.optInt("temp_p", 0)))
                                    }
                                }
                            }
                        }
                    } else emptyList()
                    add(
                        GrafPunto(
                            ts = pt.optLong(0, 0L),
                            hr = pt.optDouble(1, 0.0),
                            temp = pt.optInt(2, 0),
                            amb = ambVal,
                            err = pt.optInt(4, 0),
                            tempMin = tMinVal,
                            placas = placasPt
                        )
                    )
                }
            }

            val wkArr = m.optJSONArray("workers_sugeridos") ?: JSONArray()
            val workersSugeridos = buildList {
                for (i in 0 until wkArr.length()) {
                    val w = wkArr.optString(i, "").trim()
                    if (w.isNotEmpty()) add(w)
                }
            }

            MineroDetalleData(
                ts = root.optLong("ts", System.currentTimeMillis() / 1000L),
                rango = root.optString("rango", "24h"),
                pasoSeg = root.optInt("paso_seg", 60),
                ip = m.optString("ip", ""),
                nombre = m.optString("nombre", ""),
                modelo = m.optString("modelo", "Antminer"),
                marca = m.optString("marca", "Antminer"),
                credUser = m.optString("cred_user", "root"),
                credPass = m.optString("cred_pass", "root"),
                farmId = m.optString("farm_id", ""),
                agentId = m.optString("agent_id", "default"),
                farmCity = m.optString("farm_city", ""),
                farmLat = m.optDouble("farm_lat", -17.7833).let { if (it.isNaN() || it == 0.0) -17.7833 else it },
                farmLon = m.optDouble("farm_lon", -63.1821).let { if (it.isNaN() || it == 0.0) -63.1821 else it },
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
                err24h = m.optInt("err_24h", -1),
                lastPointTs = m.optLong("last_point_ts", 0L),
                fans = m.optString("fans", "0 / 0 RPM"),
                uptime = m.optString("uptime", ""),
                mac = m.optString("mac", "-"),
                serial = m.optString("serial", "-"),
                firmware = m.optString("firmware", "Desconocido"),
                hostname = m.optString("hostname", "-"),
                netProto = m.optString("net_proto", "Static"),
                netmask = m.optString("netmask", "255.255.255.0"),
                gateway = m.optString("gateway", ""),
                dns = m.optString("dns", "8.8.8.8"),
                corteActivo = m.optBoolean("corte_activo", false),
                corteTemp = m.optInt("corte_temp", 85),
                watchdogActivo = m.optBoolean("watchdog_activo", true),
                wdCuarentena = m.optBoolean("wd_cuarentena", false),
                cadenas = cadenas,
                pools = pools,
                puntos = puntos,
                workersSugeridos = workersSugeridos,
                desdeCache = desdeCache
            )
        } catch (_: Exception) {
            null
        }
    }

    fun parseAlertasScreen(raw: String): AlertasScreenData? {
        return try {
            val root = JSONObject(raw)
            if (!root.optBoolean("ok", false)) return null
            val c = root.optJSONObject("config") ?: JSONObject()
            val cfg = AlertasConfigData(
                tgToken = c.optString("tg_token", ""),
                tgChatId = c.optString("tg_chat_id", ""),
                alertasActivas = c.optBoolean("alertas_activas", false),
                umbralTemp = c.optInt("umbral_temp", 80),
                umbralHr = c.optDouble("umbral_hr", 50.0),
                wdActivo = c.optBoolean("wd_activo", false),
                wdZeroHr = c.optBoolean("wd_zero_hr", false),
                wdDeadBoard = c.optBoolean("wd_dead_board", false),
                wdColdOn = c.optBoolean("wd_cold_on", false),
                wdColdTemp = c.optInt("wd_cold_temp", 31),
                protActivo = c.optBoolean("prot_activo", false),
                protTempOn = c.optBoolean("prot_temp_on", false),
                protTempVal = c.optInt("prot_temp_val", 85),
                protTempAccion = c.optString("prot_temp_accion", "sleep"),
                protClimaOn = c.optBoolean("prot_clima_on", false),
                protClimaVal = c.optInt("prot_clima_val", 38),
                protFanOn = c.optBoolean("prot_fan_on", false),
                protWakeupOn = c.optBoolean("prot_wakeup_on", false),
                curtActivo = c.optBoolean("curt_activo", false),
                curtInicio = c.optString("curt_inicio", "18:00"),
                curtFin = c.optString("curt_fin", "22:00"),
                curtAccion = c.optString("curt_accion", "profile|low")
            )
            val arr = root.optJSONArray("alertas") ?: JSONArray()
            val alertas = buildList {
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONObject(i) ?: continue
                    add(
                        AlertaEventoItem(
                            id = a.optInt("id", 0),
                            ip = a.optString("ip", ""),
                            tipo = a.optString("tipo", "INFO"),
                            mensaje = a.optString("mensaje", ""),
                            fecha = a.optString("fecha", "")
                        )
                    )
                }
            }
            AlertasScreenData(config = cfg, alertas = alertas)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseScannerMinerObj(d: JSONObject): ScannerMinerItem {
        return ScannerMinerItem(
            ip = d.optString("ip", ""),
            mac = d.optString("mac", "-"),
            agentId = d.optString("agent_id", ""),
            farmId = d.optString("farm_id", ""),
            routerFarmId = d.optString("router_farm_id", d.optString("farm_id", "")),
            marca = d.optString("marca", ""),
            modelo = d.optString("modelo", "Antminer"),
            algoritmo = d.optString("algoritmo", "SHA-256"),
            moneda = d.optString("moneda", "BTC"),
            nombre = d.optString("nombre", ""),
            credDefecto = d.optString("cred_defecto", "root / root"),
            credUser = d.optString("cred_user", d.optString("usuario", "root")).ifEmpty { "root" },
            credPass = d.optString("cred_pass", d.optString("password", "root")),
            credPersonalizada = d.optBoolean("cred_personalizada", false),
            credAlt = d.optString("cred_alt", ""),
            credNota = d.optString("cred_nota", ""),
            hashrate = d.optDouble("hashrate", 0.0),
            tempMax = d.optInt("temp_max", 0),
            ultimaAct = d.optString("ultima_act", ""),
            esAsic = d.optBoolean("es_asic", true),
            yaAgregado = d.optBoolean("ya_agregado", false)
        )
    }

    fun parseScannerResultsFull(raw: String): ScannerScreenData? {
        return try {
            val root = JSONObject(raw)
            if (!root.optBoolean("ok", false)) return null
            val gArr = root.optJSONArray("granjas") ?: JSONArray()
            val granjas = buildList {
                for (i in 0 until gArr.length()) {
                    val g = gArr.optJSONObject(i) ?: continue
                    add(
                        GranjaItem(
                            farmId = g.optString("farm_id", ""),
                            nombre = g.optString("nombre", g.optString("farm_id", "Granja")),
                            ciudad = g.optString("ciudad", ""),
                            pais = g.optString("pais", ""),
                            agentId = g.optString("agent_id", "")
                        )
                    )
                }
            }
            val grArr = root.optJSONArray("grupos") ?: JSONArray()
            val grupos = buildList {
                for (i in 0 until grArr.length()) {
                    val gr = grArr.optJSONObject(i) ?: continue
                    val agArr = gr.optJSONArray("agentes") ?: JSONArray()
                    val agentes = buildList {
                        for (j in 0 until agArr.length()) {
                            val a = agArr.optJSONObject(j) ?: continue
                            add(
                                ScannerAgentInfo(
                                    agentId = a.optString("agent_id", ""),
                                    nombre = a.optString("nombre", a.optString("agent_id", "Agente")),
                                    online = a.optBoolean("online", false),
                                    localIp = a.optString("local_ip", ""),
                                    subred = a.optString("subred", "")
                                )
                            )
                        }
                    }
                    val mArr = gr.optJSONArray("mineros") ?: JSONArray()
                    val mins = buildList {
                        for (j in 0 until mArr.length()) {
                            val d = mArr.optJSONObject(j) ?: continue
                            add(parseScannerMinerObj(d))
                        }
                    }
                    add(
                        ScannerGroupInfo(
                            farmId = gr.optString("farm_id", ""),
                            farmNombre = gr.optString("farm_nombre", gr.optString("farm_id", "Granja")),
                            ciudad = gr.optString("ciudad", ""),
                            subred = gr.optString("subred", ""),
                            onlineCount = gr.optInt("online_count", agentes.count { it.online }),
                            agentes = agentes,
                            mineros = mins
                        )
                    )
                }
            }
            val dArr = root.optJSONArray("descubiertos") ?: JSONArray()
            val descubiertos = buildList {
                for (i in 0 until dArr.length()) {
                    val d = dArr.optJSONObject(i) ?: continue
                    add(parseScannerMinerObj(d))
                }
            }
            ScannerScreenData(
                esPro = root.optBoolean("es_pro", true),
                limite = root.optInt("limite", 5000),
                activosCount = root.optInt("activos_count", 0),
                routersCount = root.optInt("routers_count", grupos.size),
                granjas = granjas,
                grupos = grupos,
                descubiertos = descubiertos
            )
        } catch (_: Exception) {
            null
        }
    }

    fun parseScannerResults(raw: String): List<ScannerMinerItem> {
        return parseScannerResultsFull(raw)?.descubiertos ?: emptyList()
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

    fun saveMinerDetail(ctx: Context, ownerKey: String, ip: String, rango: String, json: String, scopeKey: String = "") {
        try {
            val sc = if (scopeKey.isNotEmpty()) "${safeKey(scopeKey)}_" else ""
            File(ctx.filesDir, "cache_miner_${safeKey(ownerKey)}_${sc}${safeKey(ip)}_${safeKey(rango)}.json").writeText(json)
        } catch (_: Exception) {}
    }

    fun loadMinerDetail(ctx: Context, ownerKey: String, ip: String, rango: String, scopeKey: String = ""): MineroDetalleData? {
        return try {
            val sc = if (scopeKey.isNotEmpty()) "${safeKey(scopeKey)}_" else ""
            val f = File(ctx.filesDir, "cache_miner_${safeKey(ownerKey)}_${sc}${safeKey(ip)}_${safeKey(rango)}.json")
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
