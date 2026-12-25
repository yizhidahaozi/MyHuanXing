package com.myhuanxing.app.manager.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.myhuanxing.app.BuildConfig
import com.google.gson.JsonParser
import com.myhuanxing.app.manager.log.RunLog
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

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

    /** Appends a cache-buster query so a freshly published release is detected immediately. */
    private fun latestReleaseUrl(): String =
        "$LATEST_RELEASE_URL?nocache=${System.currentTimeMillis()}"

    /** User-selectable download channel for the update APK. */
    enum class DownloadSource { DIRECT, ACCELERATED }

    private const val APK_ASSET_SUFFIX = "-release.apk"
    private const val APK_FALLBACK_SUFFIX = ".apk"

    sealed interface UpdateStatus {
        data object UpToDate : UpdateStatus
        data object CheckFailed : UpdateStatus
        data class UpdateAvailable(
            val version: String,
            val notes: String,
            val downloadUrl: String,
            /** Lower-case hex SHA-256 from the release asset digest, when GitHub provides one. */
            val sha256: String? = null,
        ) : UpdateStatus
    }

    data class ReleaseInfo(
        val tagName: String,
        val htmlUrl: String,
        val body: String,
        val downloadUrl: String,
        val sha256: String? = null,
    )

    /** Parses the GitHub "latest" release JSON with Gson, consistent with the rest of the app. */
    internal fun parseRelease(body: String): ReleaseInfo? {
        return runCatching {
            val json = JsonParser.parseString(body).asJsonObject
            val tag = json.get("tag_name")?.asString?.removePrefix("v")?.trim().orEmpty()
            if (tag.isBlank()) return@runCatching null
            val assets = json.get("assets")?.takeIf { it.isJsonArray }?.asJsonArray
                ?: return@runCatching null

            var downloadUrl = ""
            var digest = ""
            var fallbackUrl = ""
            var fallbackDigest = ""
            for (element in assets) {
                val asset = element.asJsonObject
                val name = asset.get("name")?.asString.orEmpty()
                val url = asset.get("browser_download_url")?.asString
                if (url.isNullOrBlank()) continue
                val assetDigest = asset.get("digest")?.asString.orEmpty()
                // Prefer the canonical *-release.apk name; remember any other .apk as a
                // fallback so a release whose asset was misnamed still offers an update.
                if (name.endsWith(APK_ASSET_SUFFIX)) {
                    downloadUrl = url
                    digest = assetDigest
                    break
                }
                if (fallbackUrl.isBlank() && name.endsWith(APK_FALLBACK_SUFFIX)) {
                    fallbackUrl = url
                    fallbackDigest = assetDigest
                }
            }
            if (downloadUrl.isBlank()) {
                downloadUrl = fallbackUrl
                digest = fallbackDigest
            }
            if (downloadUrl.isBlank()) return@runCatching null

            ReleaseInfo(
                tagName = tag,
                htmlUrl = json.get("html_url")?.asString.orEmpty(),
                body = json.get("body")?.asString.orEmpty(),
                downloadUrl = downloadUrl,
                sha256 = parseSha256Digest(digest),
            )
        }.getOrNull()
    }

    /** Extracts the hex digest from GitHub's `sha256:<hex>` asset digest field, if present. */
    internal fun parseSha256Digest(digest: String?): String? {
        val trimmed = digest?.trim() ?: return null
        if (!trimmed.startsWith("sha256:", ignoreCase = true)) return null
        val hex = trimmed.substringAfter(':').trim().lowercase()
        return hex.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }
    }

    /**
     * Maps a (possibly 4-part) version name to a monotonically increasing number.
     * Must stay in sync with `resolveVersionCode()` in app/build.gradle.kts:
     * major*1_000_000 + minor*10_000 + patch*100 + build.
     *
     * Legacy 3-part names simply get build = 0. Using four parts is essential now that the
     * release train is v2.5.0.1..v2.5.0.100 — dropping the 4th segment made every 2.5.0.x
     * compare equal, so the checker always reported "up to date".
     */
    internal fun versionCodeOf(version: String): Long {
        val parts = version.substringBefore("-").split(".").map { it.toLongOrNull() ?: 0L }
        val major = parts.getOrNull(0) ?: 0L
        val minor = parts.getOrNull(1) ?: 0L
        val patch = parts.getOrNull(2) ?: 0L
        val build = parts.getOrNull(3) ?: 0L
        return major * 1_000_000 + minor * 10_000 + patch * 100 + build
    }

    /**
     * The running build's authoritative version code, emitted by AGP from the same four-part
     * formula used above. Prefer it over re-parsing VERSION_NAME so the two can never drift.
     * Falls back to parsing the name for unusual setups where VERSION_CODE is 0.
     */
    private fun currentVersionCode(): Long =
        if (BuildConfig.VERSION_CODE > 0) BuildConfig.VERSION_CODE.toLong()
        else versionCodeOf(BuildConfig.VERSION_NAME)

    /** Fetches the latest release and compares it with the running build. */
    suspend fun checkForUpdate(): UpdateStatus = withContext(Dispatchers.IO) {
        val result = runCatching {
            val connection = (URL(latestReleaseUrl()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MyHuanXing/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    RunLog.w("Update", "check HTTP $code")
                    return@withContext UpdateStatus.CheckFailed
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val release = parseRelease(body)
                if (release == null) {
                    RunLog.w("Update", "check parse failed (no tag/apk in response)")
                    return@withContext UpdateStatus.CheckFailed
                }
                val current = currentVersionCode()
                val latest = versionCodeOf(release.tagName)
                RunLog.i("Update", "check ok current=$current latest=$latest tag=${release.tagName}")
                if (latest > current) {
                    UpdateStatus.UpdateAvailable(release.tagName, release.body, release.downloadUrl, release.sha256)
                } else {
                    UpdateStatus.UpToDate
                }
            } finally {
                connection.disconnect()
            }
        }.getOrElse {
            RunLog.e("Update", "check exception: ${it.message ?: it.javaClass.simpleName}")
            UpdateStatus.CheckFailed
        }
        result
    }

    /** Sentinel error returned when the user cancels an in-flight download. */
    const val DOWNLOAD_CANCELLED = "cancelled"

    data class DownloadProgress(
        val downloaded: Long,
        val total: Long,
        /** 0-based index into the candidate list; -1 means a plain indeterminate state. */
        val attempt: Int,
        val candidateCount: Int,
    )

    // Public GitHub mirrors are tried in order; the original GitHub URL is always the final
    // fallback. Mirrors go down or get blocked regularly, so keep several independent providers.
    // Verified 2026-12 (reachable from CN): gh-proxy.com fastest, gh-proxy.org is its newer
    // primary domain, ghproxy.net and fastgit.cc as backups. ghproxy.homeboyc.cn now returns 403.
    private val MIRROR_PREFIXES = listOf(
        "https://gh-proxy.com/",
        "https://gh-proxy.org/",
        "https://ghproxy.net/",
        "https://fastgit.cc/",
    )

    /**
     * Original GitHub APK URL for the currently installed version. Used when the update check
     * reports "up to date" so the user can still copy or open a working download link.
     */
    fun currentVersionApkUrl(): String {
        val version = BuildConfig.VERSION_NAME
        return "https://github.com/yizhidahaozi/MyHuanXing/releases/download/v$version/MyHuanXing-$version-release.apk"
    }

    /** Domestic accelerated URL for the given original release URL. */
    fun acceleratedUrl(downloadUrl: String): String = MIRROR_PREFIXES.first() + downloadUrl

    /**
     * Returns the ordered candidate URLs for the chosen channel:
     * - [DownloadSource.DIRECT]: the original GitHub release URL only.
     * - [DownloadSource.ACCELERATED]: domestic mirrors in order, with the original GitHub URL
     *   as the final fallback so a mirror outage never leaves the user stuck.
     */
    internal fun downloadCandidates(
        downloadUrl: String,
        source: DownloadSource,
    ): List<String> = when (source) {
        DownloadSource.DIRECT -> listOf(downloadUrl)
        DownloadSource.ACCELERATED -> MIRROR_PREFIXES.map { it + downloadUrl } + downloadUrl
    }

    /**
     * Downloads the release APK through the selected source and hands it to the system installer.
     * Requires "install unknown apps" permission for MyHuanXing.
     *
     * Each candidate's result is validated as a real APK (ZIP magic + minimum size) and, when
     * GitHub published a digest, against SHA-256; an HTML error page returned with HTTP 200 is
     * rejected so the next candidate is tried.
     *
     * @param onProgress called on the Main dispatcher; return `false` to cancel the download.
     */
    suspend fun downloadAndInstall(
        context: Context,
        downloadUrl: String,
        sha256: String? = null,
        source: DownloadSource = DownloadSource.ACCELERATED,
        onProgress: suspend (DownloadProgress) -> Boolean = { true },
    ): String? = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "MyHuanXing-update.apk")
        if (file.exists()) file.delete()

        var cancelled = false
        val report: suspend (Long, Long, Int, Int) -> Boolean = { downloaded, total, attempt, count ->
            val proceed = withContext(Dispatchers.Main) {
                onProgress(DownloadProgress(downloaded, total, attempt, count))
            }
            if (!proceed) cancelled = true
            proceed
        }

        val candidates = downloadCandidates(downloadUrl, source)
        var lastError: String = "download failed"
        RunLog.i("Update", "download start via ${source.name}, ${candidates.size} candidate(s)")

        for ((index, url) in candidates.withIndex()) {
            if (cancelled) return@withContext DOWNLOAD_CANCELLED
            // Reset the bar to indeterminate when moving to a different node.
            report(0L, -1L, index, candidates.size)

            val error = downloadOne(file, url, index, candidates.size, report)
            if (cancelled) return@withContext DOWNLOAD_CANCELLED

            if (error == null) {
                val validationError = when {
                    !isPlausibleApk(file) -> "invalid APK from mirror"
                    sha256 != null && !verifySha256(file, sha256) -> "APK checksum mismatch"
                    else -> null
                }
                if (validationError == null) {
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
                    RunLog.i("Update", "download ok via ${source.name} candidate #$index")
                    return@withContext null
                }
                lastError = validationError
            } else {
                lastError = error
            }
            RunLog.w("Update", "candidate $index failed: $lastError")
            if (file.exists()) file.delete()
        }
        RunLog.e("Update", "download FAILED: $lastError")
        lastError
    }

    /** Downloads from a single URL. Returns null on success, an error string otherwise. */
    private suspend fun downloadOne(
        file: File,
        url: String,
        attempt: Int,
        candidateCount: Int,
        report: suspend (Long, Long, Int, Int) -> Boolean,
    ): String? = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "MyHuanXing/${BuildConfig.VERSION_NAME}")
                setRequestProperty("Accept", "*/*")
            }
            val code = connection.responseCode
            if (code !in 200..299) return@withContext "HTTP $code"
            val total = connection.contentLengthLong
            var downloaded = 0L
            var lastEmit = 0L
            val threshold = if (total > 0) maxOf(total / 100, 128 * 1024L) else 256 * 1024L
            connection.inputStream.use { input ->
                FileOutputStream(file).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastEmit >= threshold || (total > 0 && downloaded >= total)) {
                            lastEmit = downloaded
                            if (!report(downloaded, total, attempt, candidateCount)) {
                                return@withContext DOWNLOAD_CANCELLED
                            }
                        }
                    }
                }
            }
            if (lastEmit != downloaded) report(downloaded, total, attempt, candidateCount)
            null
        } catch (e: java.io.IOException) {
            e.message?.take(120) ?: "network error"
        } catch (e: Exception) {
            e.message?.take(120) ?: "download failed"
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Compares the downloaded file's SHA-256 with the digest published in the GitHub release
     * asset. Protects against a mirror (or anything on the path to it) serving a modified APK.
     */
    internal fun verifySha256(file: File, expectedHex: String): Boolean {
        if (!file.isFile) return false
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            actual.equals(expectedHex, ignoreCase = true)
        }.getOrDefault(false)
    }

    /** A real APK is a ZIP archive (PK magic) and at least ~1 MB. */
    private fun isPlausibleApk(file: File): Boolean {
        if (!file.exists() || file.length() < 1024L * 1024L) return false
        return try {
            java.io.FileInputStream(file).use { input ->
                val magic = ByteArray(2)
                input.read(magic) == 2 && magic[0] == 'P'.code.toByte() && magic[1] == 'K'.code.toByte()
            }
        } catch (e: Exception) {
            false
        }
    }
}
