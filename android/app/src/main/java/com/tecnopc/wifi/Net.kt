package com.tecnopc.wifi

import android.content.Context
import android.net.wifi.WifiManager
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Device(val ip: String, val mac: String?, val label: String? = null) {
    val key: String get() = mac ?: ip
}

data class UpdateInfo(val tag: String, val url: String, val apkUrl: String?)

object Net {
    const val GITHUB_REPO = "luispccoloma-creator/TECNOPC-WIFI"

    @Suppress("DEPRECATION")
    fun localIp(ctx: Context): String? {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val ip = wm.dhcpInfo?.ipAddress ?: 0
        if (ip == 0) return null
        return "${ip and 0xff}.${(ip shr 8) and 0xff}.${(ip shr 16) and 0xff}.${(ip shr 24) and 0xff}"
    }

    fun checkUpdate(): UpdateInfo? = try {
        val c = URL("https://api.github.com/repos/$GITHUB_REPO/releases/latest")
            .openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 8000
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "TecnoPC-WiFi-Updater")
        val body = c.inputStream.bufferedReader().use { it.readText() }
        c.disconnect()
        val j = JSONObject(body)
        val tag = j.optString("tag_name").trim()
        if (tag.isEmpty()) return null

        val apk = j.optJSONArray("assets")?.let { assets ->
            (0 until assets.length())
                .map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                ?.optString("browser_download_url")
                ?.takeIf { it.isNotBlank() }
        }
        UpdateInfo(tag, j.optString("html_url"), apk)
    } catch (_: Exception) {
        null
    }

    fun isNewer(tag: String, current: String): Boolean {
        fun parts(v: String) = v
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .split(".")
            .map { part -> part.filter(Char::isDigit).toIntOrNull() ?: 0 }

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
        c.setRequestProperty("User-Agent", "TecnoPC-WiFi-Updater")

        val total = c.contentLengthLong
        var done = 0L
        var lastPct = -1
        val buffer = ByteArray(65536)

        c.inputStream.use { input ->
            out.outputStream().use { output ->
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    done += count
                    if (total > 0) {
                        val pct = (done * 100 / total).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }
        }
        c.disconnect()
        return out
    }
}
