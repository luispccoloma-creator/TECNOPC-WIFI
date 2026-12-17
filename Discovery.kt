package com.tecnopc.wifi

import android.content.Context
import android.os.Build
import java.io.File
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

enum class Kind { SELF, ROUTER, IOS, ANDROID, PHONE, PC, TV, OTHER }

/** Un equipo encontrado en la red, con una estimación de qué tipo de aparato es. */
data class FoundDevice(
    val ip: String,
    val mac: String?,
    val host: String?,
    val kind: Kind,
    val title: String,
    val detail: String?,
) {
    /** Identificador para guardar el nombre y el bloqueo. */
    val key: String get() = mac ?: host?.let { "h:$it" } ?: ip
}

/**
 * Busca los equipos conectados y trata de adivinar si son iPhone, Android, PC, TV...
 * Android no deja ver el modelo exacto de otros equipos, así que se usan pistas:
 * el nombre que el equipo anuncia en la red, el puerto que usan los iPhone/iPad
 * y las direcciones MAC privadas (típicas de celulares modernos).
 */
object Discovery {

    private val pcWords = listOf("desktop-", "laptop-", "vivobook", "thinkpad", "windows", "-pc", "pc-", "notebook")
    private val macWords = listOf("macbook", "imac", "mac-mini", "macmini", "mac-pro")
    private val androidWords = listOf(
        "android", "galaxy", "sm-", "redmi", "poco", "xiaomi", "oppo", "realme", "vivo", "huawei",
        "honor", "moto", "pixel", "oneplus", "infinix", "tecno", "itel", "zte", "nokia", "cph",
    )
    private val tvWords = listOf("smarttv", "smart-tv", "-tv", "tv-", "roku", "chromecast", "bravia", "firetv", "fire-tv", "androidtv")

    fun scan(ctx: Context, onProgress: (Int) -> Unit): List<FoundDevice> {
        val info = NetworkScanner.netInfo(ctx) ?: return emptyList()
        val pool = Executors.newFixedThreadPool(64)
        return try {
            // 1) ¿Quién responde? (guarda también si tiene el puerto de iPhone/iPad abierto)
            val alive = ConcurrentHashMap<String, Boolean>()
            val done = AtomicInteger(0)
            val probes = (1..254).map { i ->
                Callable {
                    val ip = info.prefix + i
                    val ios = probe(ip)
                    if (ios != null) alive[ip] = ios
                    onProgress(done.incrementAndGet())
                }
            }
            pool.invokeAll(probes)

            val arp = readArp().filterKeys { it.startsWith(info.prefix) }
            val ips = (alive.keys + arp.keys + info.localIp).toSet()

            // 2) Nombre que cada equipo anuncia en la red (si el router lo comparte)
            val hostTasks = ips.map { ip -> Callable { ip to reverse(ip) } }
            val hosts = HashMap<String, String?>()
            for (f in pool.invokeAll(hostTasks, 5, TimeUnit.SECONDS)) {
                if (f.isCancelled) continue
                try {
                    val (ip, h) = f.get()
                    hosts[ip] = h
                } catch (e: Exception) {
                }
            }

            ips
                .sortedBy { it.substringAfterLast('.').toIntOrNull() ?: 0 }
                .map { ip -> classify(ip, info, arp[ip], hosts[ip], alive[ip] == true) }
        } finally {
            pool.shutdownNow()
        }
    }

    /** null = no responde; true = responde y es probable iPhone/iPad; false = responde. */
    private fun probe(ip: String): Boolean? {
        val ping = try {
            InetAddress.getByName(ip).isReachable(300)
        } catch (e: Exception) {
            false
        }
        val lock = tcp(ip, 62078, 150) // puerto "lockdown" de iPhone/iPad
        var alive = ping || lock >= 0
        if (!alive) {
            for (port in intArrayOf(80, 443, 53, 445, 8080)) {
                if (tcp(ip, port, 120) >= 0) {
                    alive = true
                    break
                }
            }
        }
        return if (alive) lock == 1 else null
    }

    /** 1 = puerto abierto, 0 = rechazado (el equipo está vivo), -1 = sin respuesta. */
    private fun tcp(ip: String, port: Int, ms: Int): Int = try {
        Socket().use { it.connect(InetSocketAddress(ip, port), ms) }
        1
    } catch (e: ConnectException) {
        if (e.message?.contains("refused", ignoreCase = true) == true) 0 else -1
    } catch (e: Exception) {
        -1
    }

    private fun reverse(ip: String): String? = try {
        val h = InetAddress.getByName(ip).canonicalHostName
        if (h == null || h == ip) null else h.substringBefore('.')
    } catch (e: Exception) {
        null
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
        } catch (e: Exception) {
        }
        return map
    }

    /** Las MAC "privadas" (aleatorias) las usan los celulares Android 10+ y iPhone iOS 14+. */
    private fun isPrivateMac(mac: String?): Boolean =
        mac != null && mac.length >= 2 && mac[1].uppercaseChar() in "26AE"

    private fun pretty(host: String?): String? =
        host?.replace('-', ' ')?.replace('_', ' ')?.trim()?.takeIf { it.isNotEmpty() }

    private fun classify(ip: String, info: NetInfo, mac: String?, host: String?, ios: Boolean): FoundDevice {
        if (ip == info.localIp) {
            val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
            return FoundDevice(ip, mac, host, Kind.SELF, "Este teléfono (Android)", "$maker ${Build.MODEL}")
        }
        if (ip == info.gateway) {
            return FoundDevice(ip, mac, host, Kind.ROUTER, "Router / módem", pretty(host))
        }
        val h = (host ?: "").lowercase()
        val name = pretty(host)
        fun dev(kind: Kind, title: String) = FoundDevice(ip, mac, host, kind, title, name)
        return when {
            "ipad" in h -> dev(Kind.IOS, "iPad (iOS)")
            "iphone" in h -> dev(Kind.IOS, "iPhone (iOS)")
            ios -> dev(Kind.IOS, "iPhone o iPad (iOS)")
            macWords.any { it in h } -> dev(Kind.PC, "Mac")
            pcWords.any { it in h } -> dev(Kind.PC, "Computadora (Windows)")
            androidWords.any { it in h } -> dev(Kind.ANDROID, "Celular Android")
            tvWords.any { it in h } -> dev(Kind.TV, "TV / multimedia")
            isPrivateMac(mac) -> dev(Kind.PHONE, "Celular (Android o iOS)")
            else -> dev(Kind.OTHER, "Dispositivo en tu red")
        }
    }
}
