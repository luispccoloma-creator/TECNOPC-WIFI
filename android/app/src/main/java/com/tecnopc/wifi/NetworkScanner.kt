package com.tecnopc.wifi

import android.content.Context
import android.net.ConnectivityManager
import java.io.File
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

data class Device(val ip: String, val mac: String?) {
    /** Clave estable para guardar el nombre: la MAC si existe, si no la IP. */
    val key: String get() = mac ?: "ip:$ip"
}

data class NetInfo(val localIp: String, val gateway: String?, val prefix: String)

object NetworkScanner {

    fun netInfo(ctx: Context): NetInfo? {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return null
        val lp = cm.getLinkProperties(network) ?: return null
        val addr = lp.linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
        val ip = addr.address.hostAddress ?: return null
        val gw = lp.routes
            .firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
        // Se asume una red /24 (la más común en routers domésticos).
        return NetInfo(ip, gw, ip.substringBeforeLast('.') + ".")
    }

    fun scan(info: NetInfo, onProgress: (Int) -> Unit): List<Device> {
        val pool = Executors.newFixedThreadPool(48)
        val alive = ConcurrentHashMap<String, Boolean>()
        val done = AtomicInteger(0)
        val tasks = (1..254).map { i ->
            Callable {
                val ip = info.prefix + i
                if (isAlive(ip)) alive[ip] = true
                onProgress(done.incrementAndGet())
            }
        }
        pool.invokeAll(tasks)
        pool.shutdown()

        // En Android 10+ el sistema suele ocultar esta tabla; en versiones
        // anteriores nos da la MAC de cada dispositivo.
        val arp = readArp().filterKeys { it.startsWith(info.prefix) }
        val ips = (alive.keys + arp.keys + info.localIp).toSortedSet(
            compareBy { it.substringAfterLast('.').toInt() }
        )
        return ips.map { Device(it, arp[it]) }
    }

    private fun isAlive(ip: String): Boolean {
        try {
            if (InetAddress.getByName(ip).isReachable(300)) return true
        } catch (_: Exception) {
        }
        for (port in intArrayOf(80, 443, 53, 62078, 445, 8080)) {
            try {
                Socket().use { it.connect(InetSocketAddress(ip, port), 120) }
                return true
            } catch (e: ConnectException) {
                // "Connection refused" significa que el equipo existe y respondió.
                if (e.message?.contains("refused", ignoreCase = true) == true) return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    private fun readArp(): Map<String, String> {
        val map = HashMap<String, String>()
        try {
            File("/proc/net/arp").readLines().drop(1).forEach { line ->
                val p = line.trim().split(Regex("\\s+"))
                if (p.size >= 4 && p[3] != "00:00:00:00:00:00" && p[2] != "0x0") {
                    map[p[0]] = p[3].uppercase()
                }
            }
        } catch (_: Exception) {
        }
        return map
    }
}
