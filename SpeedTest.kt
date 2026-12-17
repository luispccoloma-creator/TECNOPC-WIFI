package com.tecnopc.wifi

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.math.abs

/** Datos de tu conexión: proveedor (ISP), IP pública y ubicación. */
data class NetMeta(val ip: String, val isp: String, val city: String, val country: String, val colo: String)

/** Prueba de velocidad usando los servidores públicos de Cloudflare. */
object SpeedTest {
    private const val BASE = "https://speed.cloudflare.com"

    private fun mbps(bytes: Long, startNs: Long): Double {
        val sec = (System.nanoTime() - startNs) / 1e9
        return if (sec <= 0.0) 0.0 else bytes * 8 / 1e6 / sec
    }

    /** Devuelve el mejor ping en ms, o -1 si falla. */
    fun ping(): Long {
        var best = Long.MAX_VALUE
        repeat(4) {
            val t0 = System.nanoTime()
            try {
                val c = URL("$BASE/__down?bytes=0").openConnection() as HttpURLConnection
                c.connectTimeout = 4000
                c.readTimeout = 4000
                c.inputStream.use { it.readBytes() }
                c.disconnect()
                best = minOf(best, (System.nanoTime() - t0) / 1_000_000)
            } catch (e: Exception) {
            }
        }
        return if (best == Long.MAX_VALUE) -1 else best
    }

    /** Ping (mediana, en ms) y fluctuación (jitter, en ms). Devuelve (-1, 0) si no hay Internet. */
    fun pingJitter(samples: Int = 8): Pair<Long, Long> {
        val t = ArrayList<Long>()
        // La primera petición abre la conexión segura; no se cuenta.
        for (i in 0..samples) {
            val t0 = System.nanoTime()
            try {
                val c = URL("$BASE/__down?bytes=0").openConnection() as HttpURLConnection
                c.connectTimeout = 4000
                c.readTimeout = 4000
                c.inputStream.use { it.readBytes() }
                if (i > 0) t += (System.nanoTime() - t0) / 1_000_000
            } catch (e: Exception) {
            }
        }
        if (t.isEmpty()) return -1L to 0L
        val median = t.sorted()[t.size / 2]
        val jitter = if (t.size > 1) (1 until t.size).map { abs(t[it] - t[it - 1]) }.average().toLong() else 0L
        return median to jitter
    }

    /** Proveedor, IP pública y ciudad según Cloudflare. Devuelve null si falla. */
    fun meta(): NetMeta? = try {
        val c = URL("$BASE/meta").openConnection() as HttpURLConnection
        c.connectTimeout = 5000
        c.readTimeout = 5000
        val body = c.inputStream.bufferedReader().use { it.readText() }
        c.disconnect()
        val j = JSONObject(body)
        NetMeta(
            ip = j.optString("clientIp"),
            isp = j.optString("asOrganization"),
            city = j.optString("city"),
            country = j.optString("country"),
            colo = j.optString("colo"),
        )
    } catch (e: Exception) {
        null
    }

    fun download(seconds: Int = 8, onProgress: (Double) -> Unit): Double {
        val total = AtomicLong(0)
        val start = System.nanoTime()
        val deadline = start + seconds * 1_000_000_000L
        val workers = (1..4).map {
            thread {
                val buf = ByteArray(64 * 1024)
                while (System.nanoTime() < deadline) {
                    try {
                        val c = URL("$BASE/__down?bytes=25000000").openConnection() as HttpURLConnection
                        c.connectTimeout = 5000
                        c.readTimeout = 5000
                        c.inputStream.use { s ->
                            while (System.nanoTime() < deadline) {
                                val n = s.read(buf)
                                if (n < 0) break
                                total.addAndGet(n.toLong())
                            }
                        }
                        c.disconnect()
                    } catch (e: Exception) {
                        break
                    }
                }
            }
        }
        while (workers.any { it.isAlive }) {
            Thread.sleep(250)
            onProgress(mbps(total.get(), start))
        }
        return mbps(total.get(), start)
    }

    fun upload(seconds: Int = 6, onProgress: (Double) -> Unit): Double {
        val total = AtomicLong(0)
        val start = System.nanoTime()
        val deadline = start + seconds * 1_000_000_000L
        val chunk = ByteArray(1_000_000) { (it % 251).toByte() }
        val workers = (1..3).map {
            thread {
                while (System.nanoTime() < deadline) {
                    try {
                        val c = URL("$BASE/__up").openConnection() as HttpURLConnection
                        c.requestMethod = "POST"
                        c.doOutput = true
                        c.connectTimeout = 5000
                        c.readTimeout = 8000
                        c.setFixedLengthStreamingMode(chunk.size)
                        c.outputStream.use { it.write(chunk) }
                        c.inputStream.use { it.readBytes() }
                        c.disconnect()
                        total.addAndGet(chunk.size.toLong())
                    } catch (e: Exception) {
                        break
                    }
                }
            }
        }
        while (workers.any { it.isAlive }) {
            Thread.sleep(250)
            onProgress(mbps(total.get(), start))
        }
        return mbps(total.get(), start)
    }
}
