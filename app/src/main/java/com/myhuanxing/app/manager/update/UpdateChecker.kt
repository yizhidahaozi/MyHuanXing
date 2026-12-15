package com.myhuanxing.app.manager.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.myhuanxing.app.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Release update check against the GitHub Releases "latest" endpoint.
 *
 * The check only reads the JSON body — it never downloads the APK or touches the package
 * installer. Downloading is a separate, explicit user-triggered action via [downloadAndInstall].
 * This keeps a silent background check cheap and side-effect-free.
 */
object UpdateChecker {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/yizhidahaozi/MyHuanXing/releases/latest"

    private const val APK_ASSET_SUFFIX = "-release.apk"

    sealed interface UpdateStatus {
        data object UpToDate : UpdateStatus
        data object CheckFailed : UpdateStatus
        data class UpdateAvailable(val version: String, val notes: String, val downloadUrl: String) : UpdateStatus
    }

    data class ReleaseInfo(val tagName: String, val htmlUrl: String, val body: String, val downloadUrl: String)

    /** Parses the GitHub "latest" release JSON without any extra dependencies. */
    private fun parseRelease(body: String): ReleaseInfo? {
        fun field(name: String): String {
            val key = "\"$name\""
            val start = body.indexOf(key)
            if (start < 0) return ""
            var i = start + key.length
            while (i < body.length && (body[i] == ':' || body[i].isWhitespace())) i++
            if (i >= body.length || body[i] != '"') return ""
            val valueStart = i + 1
            val valueEnd = body.indexOf('"', valueStart)
            if (valueEnd < 0) return ""
            return body.substring(valueStart, valueEnd)
                .replace("\\n", "\n")
                .replace("\\r", "")
                .replace("\\\"", "\"")
        }

        val tag = field("tag_name").removePrefix("v")
        if (tag.isBlank()) return null

        val htmlUrl = field("html_url")
        val notes = field("body")

        // Find the first asset whose name ends with "-release.apk".
        val assetSuffix = APK_ASSET_SUFFIX
        val dlStart = body.indexOf("\"assets\"")
        if (dlStart < 0) return null
        var assetIdx = body.indexOf("\"browser_download_url\"", dlStart)
        var downloadUrl = ""
        while (assetIdx >= 0) {
            val valueStart = body.indexOf('"', assetIdx + "\"browser_download_url\"".length + 1)
            if (valueStart < 0) break
            val valueEnd = body.indexOf('"', valueStart + 1)
            if (valueEnd < 0) break
            val url = body.substring(valueStart + 1, valueEnd)
            if (url.endsWith(assetSuffix)) {
                downloadUrl = url
                break
            }
            assetIdx = body.indexOf("\"browser_download_url\"", valueEnd)
        }
        if (downloadUrl.isBlank()) return null

        return ReleaseInfo(tag, htmlUrl, notes, downloadUrl)
    }

    private fun versionCodeOf(version: String): Long {
        val parts = version.split(".")
        val major = parts.getOrNull(0)?.toLongOrNull() ?: 0L
        val minor = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        val patch = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        return major * 10000 + minor * 100 + patch
    }

    /** Fetches the latest release and compares it with the running build. */
    suspend fun checkForUpdate(): UpdateStatus = withContext(Dispatchers.IO) {
        runCatching {
            val connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MyHuanXing/${BuildConfig.VERSION_NAME}")
            }
            try {
                if (connection.responseCode !in 200..299) return@withContext UpdateStatus.CheckFailed
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val release = parseRelease(body) ?: return@withContext UpdateStatus.CheckFailed
                val current = versionCodeOf(BuildConfig.VERSION_NAME)
                val latest = versionCodeOf(release.tagName)
                if (latest > current) {
                    UpdateStatus.UpdateAvailable(release.tagName, release.body, release.downloadUrl)
                } else {
                    UpdateStatus.UpToDate
                }
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(UpdateStatus.CheckFailed)
    }

    /**
     * Downloads the release APK to the app-private cache dir and hands it to the system installer.
     * Requires the user to have granted "install unknown apps" for MyHuanXing.
     */
    suspend fun downloadAndInstall(context: Context, downloadUrl: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.cacheDir, "MyHuanXing-update.apk")
                val connection = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15_000
                    readTimeout = 120_000
                    setRequestProperty("User-Agent", "MyHuanXing/${BuildConfig.VERSION_NAME}")
                }
                try {
                    if (connection.responseCode !in 200..299) return@withContext "HTTP ${connection.responseCode}"
                    connection.inputStream.use { input ->
                        FileOutputStream(file).use { output -> input.copyTo(output) }
                    }
                } finally {
                    connection.disconnect()
                }

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file,
                )
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                withContext(Dispatchers.Main) { context.startActivity(intent) }
                null
            }.getOrElse { it.message ?: "download failed" }
        }
}
