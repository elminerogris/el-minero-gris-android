package com.elminerogris.agente

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.sin

object DemoFleetData {

    private val defaultRed = RedBtcInfo(
        precioBtc = 88450.0,
        dificultadT = 113.76,
        recompensa = 3.125,
        redEhs = 815.0
    )

    fun resolveRed(liveRed: RedBtcInfo?): RedBtcInfo {
        if (liveRed == null || liveRed.precioBtc <= 100.0) return defaultRed
        return RedBtcInfo(
            precioBtc = liveRed.precioBtc,
            dificultadT = if (liveRed.dificultadT > 1.0) liveRed.dificultadT else defaultRed.dificultadT,
            recompensa = if (liveRed.recompensa > 0.1) liveRed.recompensa else defaultRed.recompensa,
            redEhs = if (liveRed.redEhs > 1.0) liveRed.redEhs else defaultRed.redEhs
        )
    }

    fun dashboard(liveRed: RedBtcInfo? = null): AppDashboardData {
        val red = resolveRed(liveRed)
        val tarifaDemo = 0.0
        val dayBtcPerTh = (red.recompensa * 86400.0) / ((if (red.dificultadT > 0.0) red.dificultadT else 113.76) * 4294967296.0)
        fun grossFor(hr: Double): Double = hr * dayBtcPerTh * red.precioBtc * 0.99
        fun netFor(hr: Double, kw: Double): Double = grossFor(hr) - (kw * 24.0 * tarifaDemo)
        fun demoSpark(baseHr: Double, phaseShift: Double, driftDown: Boolean = false): List<Double> {
            return List(14) { i ->
                val t = i / 13.0
                val wave = sin((i + phaseShift) * 0.65) * (baseHr * 0.012) + sin((i + phaseShift) * 1.4) * (baseHr * 0.006)
                val bias = if (driftDown) ((0.5 - t) * (baseHr * 0.018)) else ((t - 0.5) * (baseHr * 0.008))
                val valPt = if (i == 13) baseHr else (baseHr + wave + bias)
                kotlin.math.round(valPt * 100.0) / 100.0
            }
        }

        val hydroMiners = listOf(
            MineroItem(
                ip = "10.99.1.11", nombre = "Hydro-101", modelo = "Antminer S19 Pro Hyd.",
                farmId = "demo-hydro", agentId = "demo-ag-1", granjaNombre = "Granja Demo Hydro",
                algoritmo = "SHA-256", moneda = "BTC", unidad = "TH/s", unidadEfi = "J/TH",
                online = true, esSleep = false, minando = true, segsDesconectado = 6,
                uptime = "6d 14h 22m", hashrate = 188.4, hashrate30m = 187.2, consumoKw = 5.56,
                eficiencia = 29.5, tempMax = 62, tempAmb = 41, errores = 18,
                fans = "Entrada 41°C / Salida 51°C", placasActivas = 4, chipsTotales = 128,
                pool1 = "stratum+tcp://btc.viabtc.io:3333", worker1 = "DemoGranja.101",
                pool2 = "stratum+tcp://btc.viabtc.io:443", pool3 = "stratum+tcp://btc.viabtc.io:25",
                status1 = "Alive", acc1 = 9421, rej1 = 12, pctRej = 0.13,
                gananciaDiaUsd = netFor(188.4, 5.56), ingresoDiaUsd = grossFor(188.4), mac = "B4:82:C5:10:01:11", firmware = "Antminer S19 Pro Hyd.",
                corteActivo = true, corteTemp = 70, watchdogActivo = true, wdCuarentena = false,
                hostname = "Hydro-101", netProto = "Static", netmask = "255.255.255.0", gateway = "10.99.1.1", dns = "8.8.8.8",
                sparkline = demoSpark(188.4, 0.2)
            ),
            MineroItem(
                ip = "10.99.1.12", nombre = "Hydro-102", modelo = "Antminer S19 Pro Hyd.",
                farmId = "demo-hydro", agentId = "demo-ag-1", granjaNombre = "Granja Demo Hydro",
                algoritmo = "SHA-256", moneda = "BTC", unidad = "TH/s", unidadEfi = "J/TH",
                online = true, esSleep = false, minando = true, segsDesconectado = 8,
                uptime = "6d 14h 19m", hashrate = 187.1, hashrate30m = 186.5, consumoKw = 5.52,
                eficiencia = 29.5, tempMax = 64, tempAmb = 42, errores = 24,
                fans = "Entrada 42°C / Salida 53°C", placasActivas = 4, chipsTotales = 128,
                pool1 = "stratum+tcp://btc.viabtc.io:3333", worker1 = "DemoGranja.102",
                pool2 = "stratum+tcp://btc.viabtc.io:443", pool3 = "stratum+tcp://btc.viabtc.io:25",
                status1 = "Alive", acc1 = 9280, rej1 = 9, pctRej = 0.10,
                gananciaDiaUsd = netFor(187.1, 5.52), ingresoDiaUsd = grossFor(187.1), mac = "B4:82:C5:10:01:12", firmware = "Antminer S19 Pro Hyd.",
                corteActivo = true, corteTemp = 70, watchdogActivo = true, wdCuarentena = false,
                hostname = "Hydro-102", netProto = "Static", netmask = "255.255.255.0", gateway = "10.99.1.1", dns = "8.8.8.8",
                sparkline = demoSpark(187.1, 1.5)
            ),
            MineroItem(
                ip = "10.99.1.13", nombre = "Hydro-103", modelo = "Antminer S19 Pro Hyd.",
                farmId = "demo-hydro", agentId = "demo-ag-1", granjaNombre = "Granja Demo Hydro",
                algoritmo = "SHA-256", moneda = "BTC", unidad = "TH/s", unidadEfi = "J/TH",
                online = true, esSleep = false, minando = true, segsDesconectado = 5,
                uptime = "4d 09h 51m", hashrate = 189.6, hashrate30m = 188.9, consumoKw = 5.59,
                eficiencia = 29.5, tempMax = 61, tempAmb = 40, errores = 14,
                fans = "Entrada 40°C / Salida 50°C", placasActivas = 4, chipsTotales = 128,
                pool1 = "stratum+tcp://btc.viabtc.io:3333", worker1 = "DemoGranja.103",
                pool2 = "stratum+tcp://btc.viabtc.io:443", pool3 = "stratum+tcp://btc.viabtc.io:25",
                status1 = "Alive", acc1 = 6814, rej1 = 7, pctRej = 0.10,
                gananciaDiaUsd = netFor(189.6, 5.59), ingresoDiaUsd = grossFor(189.6), mac = "B4:82:C5:10:01:13", firmware = "Antminer S19 Pro Hyd.",
                corteActivo = true, corteTemp = 70, watchdogActivo = true, wdCuarentena = false,
                hostname = "Hydro-103", netProto = "Static", netmask = "255.255.255.0", gateway = "10.99.1.1", dns = "8.8.8.8",
                sparkline = demoSpark(189.6, 2.8)
            ),
            MineroItem(
                ip = "10.99.1.14", nombre = "Hydro-104", modelo = "Antminer S19 Pro Hyd.",
                farmId = "demo-hydro", agentId = "demo-ag-1", granjaNombre = "Granja Demo Hydro",
                algoritmo = "SHA-256", moneda = "BTC", unidad = "TH/s", unidadEfi = "J/TH",
                online = true, esSleep = false, minando = true, segsDesconectado = 9,
                uptime = "11d 02h 11m", hashrate = 186.2, hashrate30m = 186.0, consumoKw = 5.49,
                eficiencia = 29.5, tempMax = 65, tempAmb = 42, errores = 31,
                fans = "Entrada 42°C / Salida 54°C", placasActivas = 4, chipsTotales = 128,
                pool1 = "stratum+tcp://btc.viabtc.io:3333", worker1 = "DemoGranja.104",
                pool2 = "stratum+tcp://btc.viabtc.io:443", pool3 = "stratum+tcp://btc.viabtc.io:25",
                status1 = "Alive", acc1 = 15210, rej1 = 18, pctRej = 0.12,
                gananciaDiaUsd = netFor(186.2, 5.49), ingresoDiaUsd = grossFor(186.2), mac = "B4:82:C5:10:01:14", firmware = "Antminer S19 Pro Hyd.",
                corteActivo = true, corteTemp = 70, watchdogActivo = true, wdCuarentena = false,
                hostname = "Hydro-104", netProto = "Static", netmask = "255.255.255.0", gateway = "10.99.1.1", dns = "8.8.8.8",
                sparkline = demoSpark(186.2, 4.1)
            )
        )

        val airMiners = listOf(
            MineroItem(
                ip = "10.99.2.21", nombre = "S21-201", modelo = "Antminer S21+",
                farmId = "demo-aire", agentId = "demo-ag-2", granjaNombre = "Granja Demo Aire",
                algoritmo = "SHA-256", moneda = "BTC", unidad = "TH/s", unidadEfi = "J/TH",
                online = true, esSleep = false, minando = true, segsDesconectado = 7,
                uptime = "9d 18h 40m", hashrate = 216.8, hashrate30m = 215.9, consumoKw = 3.58,
                eficiencia = 16.5, tempMax = 68, tempAmb = 27, errores = 22,
                fans = "6420 / 6480 / 6510 / 6450 RPM", placasActivas = 3, chipsTotales = 324,
                pool1 = "stratum+tcp://ss.antpool.com:3333", worker1 = "DemoAire.201",
                pool2 = "stratum+tcp://ss.antpool.com:443", pool3 = "stratum+tcp://ss.antpool.com:25",
                status1 = "Alive", acc1 = 12440, rej1 = 14, pctRej = 0.11,
                gananciaDiaUsd = netFor(216.8, 3.58), ingresoDiaUsd = grossFor(216.8), mac = "02:A5:BF:D4:02:21", firmware = "FR-1.15(S21+)",
                corteActivo = true, corteTemp = 85, watchdogActivo = true, wdCuarentena = false,
                hostname = "S21-201", netProto = "Static", netmask = "255.255.255.0", gateway = "10.99.2.1", dns = "8.8.8.8",
                sparkline = demoSpark(216.8, 0.7)
            ),
            MineroItem(
                ip = "10.99.2.22", nombre = "S21-202", modelo = "Antminer S21+",
                farmId = "demo-aire", agentId = "demo-ag-2", granjaNombre = "Granja Demo Aire",
                algoritmo = "SHA-256", moneda = "BTC", unidad = "TH/s", unidadEfi = "J/TH",
                online = true, esSleep = false, minando = true, segsDesconectado = 11,
                uptime = "9d 18h 37m", hashrate = 214.9, hashrate30m = 214.5, consumoKw = 3.55,
                eficiencia = 16.5, tempMax = 73, tempAmb = 28, errores = 29,
                fans = "6780 / 6810 / 6750 / 6840 RPM", placasActivas = 3, chipsTotales = 324,
                pool1 = "stratum+tcp://ss.antpool.com:3333", worker1 = "DemoAire.202",
                pool2 = "stratum+tcp://ss.antpool.com:443", pool3 = "stratum+tcp://ss.antpool.com:25",
                status1 = "Alive", acc1 = 12390, rej1 = 17, pctRej = 0.14,
                gananciaDiaUsd = netFor(214.9, 3.55), ingresoDiaUsd = grossFor(214.9), mac = "02:A5:BF:D4:02:22", firmware = "FR-1.15(S21+)",
                corteActivo = true, corteTemp = 85, watchdogActivo = true, wdCuarentena = false,
                hostname = "S21-202", netProto = "Static", netmask = "255.255.255.0", gateway = "10.99.2.1", dns = "8.8.8.8",
                sparkline = demoSpark(214.9, 2.3, driftDown = true)
            ),
            MineroItem(
                ip = "10.99.2.23", nombre = "S21-203", modelo = "Antminer S21+",
                farmId = "demo-aire", agentId = "demo-ag-2", granjaNombre = "Granja Demo Aire",
                algoritmo = "SHA-256", moneda = "BTC", unidad = "TH/s", unidadEfi = "J/TH",
                online = false, esSleep = false, minando = false, segsDesconectado = 3840,
                uptime = "", hashrate = 0.0, hashrate30m = 0.0, consumoKw = 0.0,
                eficiencia = 0.0, tempMax = 0, tempAmb = 26, errores = 0,
                fans = "0 / 0 RPM", placasActivas = 0, chipsTotales = 324,
                pool1 = "stratum+tcp://ss.antpool.com:3333", worker1 = "DemoAire.203",
                pool2 = "stratum+tcp://ss.antpool.com:443", pool3 = "stratum+tcp://ss.antpool.com:25",
                status1 = "Offline", acc1 = 0, rej1 = 0, pctRej = 0.0,
                gananciaDiaUsd = 0.0, mac = "02:A5:BF:D4:02:23", firmware = "FR-1.15(S21+)",
                corteActivo = true, corteTemp = 85, watchdogActivo = true, wdCuarentena = false,
                hostname = "S21-203", netProto = "Static", netmask = "255.255.255.0", gateway = "10.99.2.1", dns = "8.8.8.8"
            )
        )

        val allMiners = hydroMiners + airMiners
        val totalHr = allMiners.sumOf { it.hashrate }
        val totalKw = allMiners.sumOf { it.consumoKw }
        val totalNetDay = allMiners.sumOf { it.gananciaDiaUsd }
        val efiAvg = if (totalHr > 0.0) ((totalKw * 1000.0) / totalHr) else 0.0

        val farmHydro = GranjaItem(
            farmId = "demo-hydro",
            nombre = "Granja Demo Hydro",
            ciudad = "Santa Cruz de la Sierra",
            pais = "BO",
            lat = -17.7833,
            lon = -63.1821,
            subred = "10.99.1",
            gateway = "10.99.1.1",
            routerMac = "24:C0:13:19:C1:68",
            agentId = "demo-ag-1",
            notas = "Contenedor refrigeración líquida demo",
            capKw = 40.0,
            tarifaKwh = tarifaDemo,
            consumoKw = hydroMiners.sumOf { it.consumoKw },
            costoDiaUsd = hydroMiners.sumOf { it.consumoKw } * 24.0 * tarifaDemo,
            gananciaDiaUsd = hydroMiners.sumOf { it.gananciaDiaUsd },
            ingresoDiaUsd = hydroMiners.sumOf { it.gananciaDiaUsd + it.consumoKw * 24.0 * tarifaDemo },
            tempMax = 65,
            todosSleep = false,
            total = hydroMiners.size,
            online = hydroMiners.count { it.online },
            hashrateTh = hydroMiners.sumOf { it.hashrate },
            agentes = listOf(
                AgenteItem(
                    agentId = "demo-ag-1",
                    device = "Puente Android Hydro (Demo)",
                    runMode = "Servicio 24/7",
                    online = true,
                    tunelActivo = true,
                    batteryPct = 100,
                    charging = true,
                    localIp = "10.99.1.8",
                    appVersion = BuildConfig.VERSION_NAME,
                    deviceType = "android",
                    batteryTempC = 33.0,
                    ultimaAct = "Hace 4s"
                )
            )
        )

        val farmAire = GranjaItem(
            farmId = "demo-aire",
            nombre = "Granja Demo Aire",
            ciudad = "Buenos Aires",
            pais = "AR",
            lat = -34.6037,
            lon = -58.3816,
            subred = "10.99.2",
            gateway = "10.99.2.1",
            routerMac = "14:EB:B6:2A:03:94",
            agentId = "demo-ag-2",
            notas = "Galpón ventilación forzada demo",
            capKw = 25.0,
            tarifaKwh = tarifaDemo,
            consumoKw = airMiners.sumOf { it.consumoKw },
            costoDiaUsd = airMiners.sumOf { it.consumoKw } * 24.0 * tarifaDemo,
            gananciaDiaUsd = airMiners.sumOf { it.gananciaDiaUsd },
            ingresoDiaUsd = airMiners.sumOf { it.gananciaDiaUsd + it.consumoKw * 24.0 * tarifaDemo },
            tempMax = 73,
            todosSleep = false,
            total = airMiners.size,
            online = airMiners.count { it.online },
            hashrateTh = airMiners.sumOf { it.hashrate },
            agentes = listOf(
                AgenteItem(
                    agentId = "demo-ag-2",
                    device = "Puente Android Galpón (Demo)",
                    runMode = "Servicio 24/7",
                    online = true,
                    tunelActivo = true,
                    batteryPct = 88,
                    charging = true,
                    localIp = "10.99.2.5",
                    appVersion = BuildConfig.VERSION_NAME,
                    deviceType = "android",
                    batteryTempC = 31.0,
                    ultimaAct = "Hace 6s"
                )
            )
        )

        val alertasDemo = listOf(
            AlertaEventoItem(1, "10.99.2.23", "CAIDA_RED", "El equipo S21-203 dejó de responder en la red local.", "Hoy 01:42"),
            AlertaEventoItem(2, "10.99.2.22", "ALERTA_TEMP", "Temperatura de chip en 73°C (Granja Demo Aire).", "Hoy 00:55"),
            AlertaEventoItem(3, "10.99.1.11", "ONLINE", "Hydro-101 estable en 188.4 TH/s · Agua 41°/51°C.", "Hoy 00:10")
        )

        return AppDashboardData(
            ts = System.currentTimeMillis() / 1000L,
            usuario = UsuarioInfo(
                username = "Invitado",
                email = "demo@elminerogris.com",
                rol = "owner",
                esAdmin = false,
                totpActivo = false,
                plan = "Demo",
                planDetalle = "Modo Exploración",
                saldoUsdt = 0.0,
                granjasMax = 2,
                granjasUsadas = 2,
                esPro = false,
                limiteEfectivo = 20,
                tarifaKwh = tarifaDemo,
                comisionPool = 1.0,
                minerUser = "root",
                alertasActivas = true,
                wdActivo = true,
                protActivo = true,
                curtActivo = false,
                umbralTemp = 82,
                umbralHr = 60.0
            ),
            red = red,
            resumen = ResumenFlota(
                total = allMiners.size,
                online = allMiners.count { it.online },
                minando = allMiners.count { it.online && !it.esSleep },
                sleep = 0,
                offline = allMiners.count { !it.online },
                alertaTemp = 1,
                alertaHw = 0,
                hashrateTh = totalHr,
                consumoKw = ((totalKw * 100.0).toInt() / 100.0),
                efiMedia = ((efiAvg * 10.0).toInt() / 10.0),
                tempMax = 73,
                ingresoDiaUsd = totalNetDay + (totalKw * 24.0 * tarifaDemo),
                gananciaDiaUsd = totalNetDay,
                ingresoMesUsd = (totalNetDay + (totalKw * 24.0 * tarifaDemo)) * 30.0,
                gananciaMesUsd = totalNetDay * 30.0
            ),
            granjas = listOf(farmHydro, farmAire),
            mineros = allMiners,
            alertasRecientes = alertasDemo,
            desdeCache = false
        )
    }

    fun detailFor(miner: MineroItem, rango: String = "24h"): MineroDetalleData {
        val nowSec = System.currentTimeMillis() / 1000L
        val isHydro = miner.modelo.contains("Hyd", ignoreCase = true)
        val count = when (rango) {
            "5m" -> 60
            "6h" -> 72
            "7d" -> 84
            "30d" -> 90
            else -> 96
        }
        val stepSec = when (rango) {
            "5m" -> 5
            "6h" -> 300
            "7d" -> 7200
            "30d" -> 28800
            else -> 900
        }
        val baseHr = if (miner.online) miner.hashrate.coerceAtLeast(120.0) else (if (isHydro) 187.0 else 215.0)
        val baseTemp = if (miner.online) miner.tempMax.coerceIn(52, 78) else 66
        val numBoards = if (isHydro) 4 else 3
        val pts = (0 until count).map { idx ->
            val t = nowSec - (count - 1 - idx).toLong() * stepSec
            val phase = idx * 0.24
            val wave = sin(phase) * 1.4 + sin(phase * 2.1) * 0.7
            val isOffWindow = !miner.online && idx >= (count * 2) / 3
            val hrPt = if (isOffWindow) 0.0 else (baseHr + wave).coerceAtLeast(0.0)
            val tmpPt = if (isOffWindow) 0 else (baseTemp + (sin(phase * 0.6) * 2.2)).toInt()
            val ambPt = if (isHydro) (41 + (sin(phase * 0.4) * 1.3).toInt()) else (26 + (sin(phase * 0.4) * 2.5).toInt())
            val outWater = if (isHydro) (tmpPt - 1).coerceAtLeast(45) else (tmpPt - 5)
            val boardsPts = List(numBoards) { bid ->
                val d = ((bid % 3) - 1)
                PlacaTempPoint(
                    id = bid,
                    tempChip = if (isOffWindow) 0 else (tmpPt - abs(d)).coerceAtLeast(38),
                    tempSec = if (isOffWindow) 0 else (outWater - (bid % 2)).coerceAtLeast(35)
                )
            }
            GrafPunto(
                ts = t,
                hr = ((hrPt * 10.0).toInt() / 10.0),
                temp = tmpPt,
                amb = ambPt,
                err = if (isOffWindow) 0 else ((idx * 3) % 5),
                tempMin = if (isOffWindow) 0 else outWater,
                placas = boardsPts
            )
        }

        val chains = if (miner.online) {
            List(numBoards) { idx ->
                val perBoardHr = miner.hashrate / numBoards.toDouble()
                CadenaInfo(
                    id = idx,
                    hr = ((perBoardHr + (idx - 1) * 0.6) * 10.0).toInt() / 10.0,
                    tempChip = (miner.tempMax - (idx % 2)).coerceAtLeast(42),
                    tempPcb = if (isHydro) (miner.tempMax - 3 - (idx % 2)) else (miner.tempMax - 7 - (idx % 2)),
                    chips = if (isHydro) 32 else 108,
                    hw = 3 + idx * 2,
                    freq = if (isHydro) 545 else 590
                )
            }
        } else emptyList()

        val poolsList = listOf(
            PoolInfo(0, miner.pool1.ifEmpty { "stratum+tcp://btc.viabtc.io:3333" }, miner.worker1.ifEmpty { "DemoGranja.001" }, if (miner.online) "Alive" else "Dead", miner.acc1, miner.rej1, "123"),
            PoolInfo(1, miner.pool2.ifEmpty { "stratum+tcp://btc.viabtc.io:443" }, miner.worker1.ifEmpty { "DemoGranja.001" }, "Alive", 0, 0, "123"),
            PoolInfo(2, miner.pool3.ifEmpty { "stratum+tcp://btc.viabtc.io:25" }, miner.worker1.ifEmpty { "DemoGranja.001" }, "Alive", 0, 0, "123")
        )

        return MineroDetalleData(
            ts = nowSec,
            rango = rango,
            pasoSeg = stepSec,
            ip = miner.ip,
            nombre = miner.nombre,
            modelo = miner.modelo,
            marca = "Bitmain",
            credUser = "root",
            credPass = "root",
            farmId = miner.farmId,
            agentId = miner.agentId,
            farmCity = if (isHydro) "Santa Cruz de la Sierra" else "Buenos Aires",
            farmLat = if (isHydro) -17.7833 else -34.6037,
            farmLon = if (isHydro) -63.1821 else -58.3816,
            algoritmo = "SHA-256",
            moneda = "BTC",
            unidad = "TH/s",
            unidadEfi = "J/TH",
            online = miner.online,
            esSleep = miner.esSleep,
            tunelActivo = true,
            hashrate = miner.hashrate,
            hashrate30m = miner.hashrate30m,
            tempMax = miner.tempMax,
            tempAmb = miner.tempAmb,
            consumoKw = miner.consumoKw,
            eficiencia = miner.eficiencia,
            errores = miner.errores,
            err24h = if (miner.online) 7120 else 34360,
            lastPointTs = nowSec - (miner.segsDesconectado.toLong()),
            fans = miner.fans,
            uptime = miner.uptime,
            mac = miner.mac,
            serial = "DEMO-${miner.ip.replace(".", "")}",
            firmware = miner.firmware,
            hostname = miner.hostname,
            netProto = miner.netProto,
            netmask = miner.netmask,
            gateway = miner.gateway,
            dns = miner.dns,
            corteActivo = miner.corteActivo,
            corteTemp = miner.corteTemp,
            watchdogActivo = miner.watchdogActivo,
            wdCuarentena = false,
            cadenas = chains,
            pools = poolsList,
            puntos = pts,
            workersSugeridos = listOf("DemoGranja.${miner.ip.substringAfterLast('.')}", "TuCuenta.${miner.nombre}"),
            desdeCache = false
        )
    }

    fun demoAlertasResponse(dash: AppDashboardData): AlertasScreenData {
        return AlertasScreenData(
            config = AlertasConfigData(
                tgToken = "",
                tgChatId = "",
                alertasActivas = true,
                wdActivo = true,
                wdZeroHr = true,
                wdDeadBoard = true,
                protActivo = true,
                protTempOn = true,
                protTempVal = 82,
                protFanOn = true,
                protWakeupOn = true,
                curtActivo = false,
                curtInicio = "18:00",
                curtFin = "22:00",
                curtAccion = "sleep"
            ),
            alertas = dash.alertasRecientes
        )
    }

    fun demoHostingJson(miners: List<MineroItem>): JSONObject {
        val mArr = JSONArray()
        miners.forEach { m ->
            mArr.put(JSONObject().put("ip", m.ip).put("nombre", m.nombre).put("modelo", m.modelo))
        }
        val enlaces = JSONArray().put(
            JSONObject()
                .put("token", "demo-link")
                .put("titulo", "Inversionista Vista Previa")
                .put("ips", JSONArray().put("10.99.1.11").put("10.99.1.12"))
                .put("fecha", "Demo")
                .put("url", "https://elminerogris.com")
        )
        val cuentas = JSONArray()
        return JSONObject()
            .put("ok", true)
            .put("mineros", mArr)
            .put("enlaces", enlaces)
            .put("cuentas", cuentas)
    }

    fun demoRacksJson(miners: List<MineroItem>): JSONObject {
        val racks = JSONArray().put(
            JSONObject()
                .put("nombre", "Rack Demo A1")
                .put("filas", 3)
                .put("columnas", 4)
        )
        val mArr = JSONArray()
        miners.forEachIndexed { idx, m ->
            val obj = JSONObject()
                .put("ip", m.ip)
                .put("nombre", m.nombre)
                .put("modelo", m.modelo)
                .put("online", m.online)
                .put("temp", m.tempMax)
                .put("hr", m.hashrate)
                .put("hashrate", m.hashrate)
                .put("agent_id", m.agentId)
            if (idx < 6) {
                obj.put("rack_nombre", "Rack Demo A1")
                    .put("rack_fila", (idx / 4) + 1)
                    .put("rack_col", (idx % 4) + 1)
            } else {
                obj.put("rack_nombre", "").put("rack_fila", 0).put("rack_col", 0)
            }
            mArr.put(obj)
        }
        return JSONObject()
            .put("ok", true)
            .put("racks", racks)
            .put("mineros", mArr)
    }
}
