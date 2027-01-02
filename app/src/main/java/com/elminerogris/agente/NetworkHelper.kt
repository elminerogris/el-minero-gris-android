package com.elminerogris.agente

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.net.SocketFactory

/**
 * Helper unificado de red para Wi-Fi, Ethernet (TV Box / OTG) e interfaces LAN.
 */
object NetworkHelper {

    data class LanInfo(
        val conectada: Boolean,
        val transporte: String, // "Ethernet", "Wi-Fi", "LAN", "Sin red LAN"
        val ipLocal: String,
        val subred24: String?,
        val gateway: String,
        val subredesEscaneo: List<String> = emptyList(),
        val lanNetwork: Network? = null
    )

    @Suppress("DEPRECATION")
    fun obtenerInfoLan(context: Context): LanInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val redes = cm.allNetworks.toList()
                // Priorizar Ethernet sobre Wi-Fi para instalaciones cableadas de almacén
                val ordenadas = redes.sortedBy { net ->
                    val caps = cm.getNetworkCapabilities(net)
                    when {
                        caps == null -> 99
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 0
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 1
                        else -> 50
                    }
                }

                for (net in ordenadas) {
                    val caps = cm.getNetworkCapabilities(net) ?: continue
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                        !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    ) continue
                    val esLan = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    if (!esLan) continue

                    val lp = cm.getLinkProperties(net) ?: continue
                    var ipLocal = ""
                    var prefixLen = 24
                    for (la in lp.linkAddresses) {
                        val addr = la.address
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            val host = addr.hostAddress ?: ""
                            if (esIpPrivada(host)) {
                                ipLocal = host
                                prefixLen = la.prefixLength
                                break
                            }
                        }
                    }
                    if (ipLocal.isEmpty()) continue

                    var gw = ""
                    for (route in lp.routes) {
                        val g = route.gateway
                        if (g is Inet4Address && !g.isLoopbackAddress && !g.isAnyLocalAddress) {
                            gw = g.hostAddress ?: ""
                            if (gw.isNotEmpty()) break
                        }
                    }

                    val partes = ipLocal.split(".")
                    val sub24 = if (partes.size == 4) "${partes[0]}.${partes[1]}.${partes[2]}" else null
                    val subredes = calcularSubredes24(ipLocal, prefixLen)
                    val transp = if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) "Ethernet" else "Wi-Fi"

                    return LanInfo(
                        conectada = true,
                        transporte = transp,
                        ipLocal = ipLocal,
                        subred24 = sub24,
                        gateway = gw,
                        subredesEscaneo = subredes,
                        lanNetwork = net
                    )
                }
            } catch (_: Exception) {}
        }

        // Fallback por NetworkInterface (Android antiguo o casos especiales)
        val ipFallback = obtenerIpPrivadaPorInterfaz()
        if (ipFallback.isNotEmpty()) {
            val partes = ipFallback.split(".")
            val sub24 = if (partes.size == 4) "${partes[0]}.${partes[1]}.${partes[2]}" else null
            return LanInfo(
                conectada = true,
                transporte = "LAN",
                ipLocal = ipFallback,
                subred24 = sub24,
                gateway = if (sub24 != null) "$sub24.1" else "",
                subredesEscaneo = if (sub24 != null) listOf(sub24) else emptyList()
            )
        }

        return LanInfo(
            conectada = false,
            transporte = "Sin red LAN",
            ipLocal = "",
            subred24 = null,
            gateway = ""
        )
    }

    fun redInternetDisponible(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val net = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(net) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } else {
                @Suppress("DEPRECATION")
                cm.activeNetworkInfo?.isConnected == true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun esIpPrivada(ip: String): Boolean {
        val partes = ip.trim().split(".")
        if (partes.size != 4) return false
        val nums = partes.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        return when {
            nums[0] == 10 -> true
            nums[0] == 192 && nums[1] == 168 -> true
            nums[0] == 172 && nums[1] in 16..31 -> true
            else -> false
        }
    }

    private fun calcularSubredes24(ipLocal: String, prefixLen: Int): List<String> {
        val partes = ipLocal.split(".").mapNotNull { it.toIntOrNull() }
        if (partes.size != 4) return emptyList()
        val propia = "${partes[0]}.${partes[1]}.${partes[2]}"
        if (prefixLen >= 24 || prefixLen < 20) return listOf(propia)
        val ipInt = (partes[0] shl 24) or (partes[1] shl 16) or (partes[2] shl 8) or partes[3]
        val mask = (-1) shl (32 - prefixLen)
        val netBase = ipInt and mask
        val totalBloques = 1 shl (24 - prefixLen)
        val res = mutableListOf(propia)
        for (i in 0 until minOf(totalBloques, 8)) {
            val b = netBase + (i shl 8)
            val sub = "${(b ushr 24) and 0xFF}.${(b ushr 16) and 0xFF}.${(b ushr 8) and 0xFF}"
            if (sub != propia) res.add(sub)
        }
        return res
    }

    private fun obtenerIpPrivadaPorInterfaz(): String {
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return ""
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val n = (iface.name ?: "").lowercase()
                if (n.startsWith("lo") || n.startsWith("tun") || n.startsWith("tap") ||
                    n.startsWith("ppp") || n.startsWith("rmnet") || n.startsWith("ccmni") ||
                    n.startsWith("pdp") || n.startsWith("clat") || n.startsWith("v4-")) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (esIpPrivada(ip)) return ip
                    }
                }
            }
        } catch (_: Exception) {}
        return ""
    }

    fun esHardwareAntiguo(context: Context): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val lowRam = am?.isLowRamDevice == true
            val ramBajo = mi.totalMem > 0L && mi.totalMem <= 2_400_000_000L
            val cores = Runtime.getRuntime().availableProcessors()
            lowRam || ramBajo || cores <= 4 || Build.VERSION.SDK_INT <= Build.VERSION_CODES.O_MR1
        } catch (_: Exception) {
            false
        }
    }

    fun crearSocketLan(lanNet: Network?): Socket {
        if (lanNet != null) {
            try {
                return lanNet.socketFactory.createSocket()
            } catch (_: Exception) {}
        }
        return Socket()
    }

    fun abrirConexionHttpLan(lanNet: Network?, url: URL): HttpURLConnection {
        if (lanNet != null) {
            try {
                return lanNet.openConnection(url) as HttpURLConnection
            } catch (_: Exception) {}
        }
        return url.openConnection() as HttpURLConnection
    }

    class LanSocketFactory(private val context: Context) : SocketFactory() {
        private fun delegada(): SocketFactory {
            return try {
                obtenerInfoLan(context).lanNetwork?.socketFactory ?: getDefault()
            } catch (_: Exception) {
                getDefault()
            }
        }
        override fun createSocket(): Socket = delegada().createSocket()
        override fun createSocket(host: String?, port: Int): Socket = delegada().createSocket(host, port)
        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket =
            delegada().createSocket(host, port, localHost, localPort)
        override fun createSocket(host: InetAddress?, port: Int): Socket = delegada().createSocket(host, port)
        override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket =
            delegada().createSocket(address, port, localAddress, localPort)
    }

    fun ahoraCorto(): String = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
}
