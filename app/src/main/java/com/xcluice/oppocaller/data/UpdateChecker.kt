package com.xcluice.oppocaller.data

import com.xcluice.oppocaller.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object UpdateChecker {
    private const val GITHUB_REPO = "Xcluice/OppoCaller"

    suspend fun checkForUpdate(): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://api.github.com/repos/$GITHUB_REPO/releases/latest")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            if (conn.responseCode != 200) return@withContext null

            val bodyText = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(bodyText)
            val tagName = json.optString("tag_name", "").removePrefix("v").trim()
            if (tagName.isBlank()) return@withContext null

            if (!isNewerVersion(tagName, BuildConfig.VERSION_NAME)) return@withContext null

            val releaseNotes = json.optString("body", "Bug fixes and performance improvements.")
            val htmlUrl = json.optString("html_url", "https://github.com/$GITHUB_REPO/releases/latest")
            var apkUrl = htmlUrl
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val dl = asset.optString("browser_download_url", "")
                    if (dl.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = dl
                        break
                    }
                }
            }
            UpdateInfo(
                latestVersion = tagName,
                releaseNotes = releaseNotes,
                apkDownloadUrl = apkUrl,
                releasePageUrl = htmlUrl
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.substringBefore("-").split(".").mapNotNull { it.toIntOrNull() }
        val cParts = current.substringBefore("-").split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}
