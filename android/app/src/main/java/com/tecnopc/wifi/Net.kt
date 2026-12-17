package com.tecnopc.wifi

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val tagName: String,
    val htmlUrl: String,
    val apkUrl: String?
)

object Net {
    private const val GITHUB_REPO = "luispccoloma-creator/TECNOPC-WIFI"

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
                tagName = tag,
                htmlUrl = json.optString("html_url"),
                apkUrl = apkUrl
            )
        } catch (_: Exception) {
            null
        }
    }
}
