package com.tecnopc.wifi

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val tag: String,
    val tagName: String,
    val htmlUrl: String,
    val apkUrl: String?,
    val body: String = ""
)

object Net {
    const val GITHUB_REPO = "luispccoloma-creator/TECNOPC-WIFI"

    fun checkUpdate(): UpdateInfo? {
        return try {
            val connection = URL("https://api.github.com/repos/$GITHUB_REPO/releases/latest")
                .openConnection() as HttpURLConnection
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "TecnoPC-WiFi-Updater")

            val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
            connection.disconnect()

            val json = JSONObject(responseBody)
            val tag = json.optString("tag_name").trim()
            if (tag.isEmpty()) return null

            val apkUrl = json.optJSONArray("assets")?.let { assets ->
                (0 until assets.length())
                    .map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                    ?.optString("browser_download_url")
                    ?.takeIf { it.isNotBlank() }
            }

            UpdateInfo(
                tag = tag,
                tagName = tag,
                htmlUrl = json.optString("html_url"),
                apkUrl = apkUrl,
                body = json.optString("body")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun isNewer(remoteTag: String, currentVersion: String): Boolean {
        fun parseParts(v: String): List<Int> {
            return v.trim()
                .removePrefix("v")
                .removePrefix("V")
                .split(Regex("[^0-9]+"))
                .filter { it.isNotEmpty() }
                .mapNotNull { it.toIntOrNull() }
        }

        val remote = parseParts(remoteTag)
        val current = parseParts(currentVersion)
        if (remote.isEmpty()) return false

        val maxLen = maxOf(remote.size, current.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    fun downloadApk(
        apkUrl: String,
        targetFile: File,
        onProgress: (Int) -> Unit = {}
    ): File {
        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.part")
        if (tempFile.exists()) tempFile.delete()

        val connection = URL(apkUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 30000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Accept", "application/octet-stream")
        connection.setRequestProperty("User-Agent", "TecnoPC-WiFi-Updater")

        try {
            connection.connect()
            if (connection.responseCode !in 200..299) {
                throw IllegalStateException("Error HTTP ${connection.responseCode} al descargar el APK")
            }

            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L
            var lastReportedProgress = -1

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read

                        if (totalBytes > 0) {
                            val progress = ((downloadedBytes * 100) / totalBytes)
                                .toInt()
                                .coerceIn(0, 100)
                            if (progress != lastReportedProgress) {
                                lastReportedProgress = progress
                                onProgress(progress)
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (!tempFile.exists() || tempFile.length() <= 0L) {
                throw IllegalStateException("El archivo APK descargado está vacío")
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            onProgress(100)
            return targetFile
        } catch (e: Exception) {
            if (tempFile.exists()) tempFile.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }
}
