package com.tecnopc.wifi

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

data class Device(val ip: String, val mac: String?, val label: String?) {
    val key: String get() = mac ?: ip
}

data class UpdateInfo(val tag: String, val url: String, val apkUrl: String?)

object Net {
    // CAMBIA ESTO por tu usuario de GitHub, por ejemplo "juanperez/TECNOPC-WIFI"
    const val GITHUB_REPO = "TU_USUARIO/TECNOPC-WIFI"

    private const val BASE = "https://speed.cloudflare.com"

    fun ping(): Long {
        val t0 = System.nanoTime()
        val c = URL("$BASE/__down?bytes=0").openConnection() as HttpURLConnection
        c.connectTimeout = 5000
        c.readTimeout = 5000
        c.inputStream.use { it.readBytes() }
        c.disconnect()
        return (System.nanoTime() - t0) / 1_000_000
    }

    fun download(onProgress: (Double) -> Unit): Double {
        val c = URL("$BASE/__down?bytes=20000000").openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 15000
        val buf = ByteArray(65536)
        var total = 0L
        val t0 = System.nanoTime()
        c.inputStream.use { s ->
            while (true) {
                val n = s.read(buf)
                if (n < 0) break
                total += n
                val sec = (System.nanoTime() - t0) / 1e9
                if (sec > 0.3) onProgress(total * 8 / sec / 1e6)
            }
        }
        c.disconnect()
        val sec = (System.nanoTime() - t0) / 1e9
        return total * 8 / sec / 1e6
    }

    fun upload(): Double {
        val size = 5_000_000
        val c = URL("$BASE/__up").openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 8000
        c.readTimeout = 15000
        c.setFixedLengthStreamingMode(size)
        val chunk = ByteArray(65536)
        var sent = 0
        val t0 = System.nanoTime()
        c.outputStream.use { o ->
            while (sent < size) {
                val n = minOf(chunk.size, size - sent)
                o.write(chunk, 0, n)
                sent += n
            }
        }
        c.responseCode
        c.disconnect()
        val sec = (System.nanoTime() - t0) / 1e9
        return size * 8 / sec / 1e6
    }

    @Suppress("DEPRECATION")
    fun localIp(ctx: Context): String? {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ip = wm.dhcpInfo?.ipAddress ?: 0
        if (ip == 0) return null
        return "${ip and 0xff}.${(ip shr 8) and 0xff}.${(ip shr 16) and 0xff}.${(ip shr 24) and 0xff}"
    }

    private fun readArp(): Map<String, String> = try {
        File("/proc/net/arp").readLines().drop(1).mapNotNull {
            val p = it.trim().split(Regex("\\s+"))
            if (p.size >= 4 && p[3] != "00:00:00:00:00:00") p[0] to p[3] else null
        }.toMap()
    } catch (e: Exception) {
        emptyMap()
    }

    suspend fun scan(ctx: Context): List<Device> = coroutineScope {
        val me = localIp(ctx) ?: return@coroutineScope emptyList()
        val prefix = me.substringBeforeLast(".")
        val sem = Semaphore(48)
        val found = (1..254).map { i ->
            async(Dispatchers.IO) {
                sem.withPermit {
                    val ip = "$prefix.$i"
                    try {
                        if (InetAddress.getByName(ip).isReachable(700)) ip else null
                    } catch (e: Exception) {
                        null
                    }
                }
            }
        }.awaitAll().filterNotNull()
        val arp = readArp()
        found.map { ip -> Device(ip, arp[ip], if (ip == me) "Este teléfono" else null) }
    }

    fun checkUpdate(): UpdateInfo? = try {
        val c = URL("https://api.github.com/repos/$GITHUB_REPO/releases/latest")
            .openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        val body = c.inputStream.bufferedReader().use { it.readText() }
        c.disconnect()
        val j = JSONObject(body)
        var apk: String? = null
        val assets = j.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name").endsWith(".apk")) {
                    apk = a.getString("browser_download_url")
                    break
                }
            }
        }
        UpdateInfo(j.getString("tag_name"), j.getString("html_url"), apk)
    } catch (e: Exception) {
        null
    }

    fun isNewer(tag: String, current: String): Boolean {
        fun parts(v: String) = v.trimStart('v').split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(tag)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun downloadApk(ctx: Context, url: String, onProgress: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, "TecnoPC-WiFi.apk")
        if (out.exists()) out.delete()
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 20000
        c.instanceFollowRedirects = true
        val total = c.contentLengthLong
        var done = 0L
        val buf = ByteArray(65536)
        c.inputStream.use { i ->
            out.outputStream().use { o ->
                while (true) {
                    val n = i.read(buf)
                    if (n < 0) break
                    o.write(buf, 0, n)
                    done += n
                    if (total > 0) onProgress((done * 100 / total).toInt())
                }
            }
        }
        c.disconnect()
        return out
    }
}
