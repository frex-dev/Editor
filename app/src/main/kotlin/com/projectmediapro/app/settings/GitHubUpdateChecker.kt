package com.projectmediapro.app.settings

import com.projectmediapro.app.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Formats Flora's base-10 build step into semantic version strings:
 * 0 -> "1.0.0", 1 -> "1.0.1", ..., 10 -> "1.1.0", ..., 100 -> "2.0.0".
 */
fun formatFloraVersion(step: Int): String {
    val n = step.coerceAtLeast(0)
    val major = 1 + (n / 100)
    val minor = (n / 10) % 10
    val patch = n % 10
    return "$major.$minor.$patch"
}

/** Structured metadata for the latest successful GitHub build/release of Flora. */
data class AppUpdateInfo(
    val currentVersionName: String,
    val latestVersionName: String,
    val currentRunNumber: Int,
    val latestRunNumber: Int,
    val isUpdateAvailable: Boolean,
    val artifactName: String,
    val sizeBytes: Long?,
    val commitSha: String,
    val commitSummary: String,
    val updatedAt: String,
    val downloadPageUrl: String,
    val directApkUrl: String? = null,
)

/** Lifecycle state for the Settings "Check for Updates" card. */
sealed interface AppUpdateCheckState {
    data object Idle : AppUpdateCheckState
    data object Checking : AppUpdateCheckState
    data class Result(val info: AppUpdateInfo) : AppUpdateCheckState
    data class Error(val message: String) : AppUpdateCheckState
}

/** Lifecycle state for in-app APK download & install. */
sealed interface AppUpdateDownloadState {
    data object Idle : AppUpdateDownloadState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : AppUpdateDownloadState
    data object Installing : AppUpdateDownloadState
    data class Error(val message: String) : AppUpdateDownloadState
}

/**
 * Lightweight, dependency-free GitHub update checker & APK downloader for Flora (`frex-dev/Editor`).
 * Checks public GitHub Releases first for a direct, unauthenticated `flora.apk` download URL
 * (enabling 1-tap in-app updates), and also inspects GitHub Actions runs for build metadata.
 * Runs strictly on explicit user tap in Settings (zero background networking).
 */
class GitHubUpdateChecker(
    private val owner: String = DEFAULT_OWNER,
    private val repo: String = DEFAULT_REPO,
    private val branch: String = DEFAULT_BRANCH,
    private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
    private val currentRunNumberProvider: () -> Int = { BuildConfig.CI_RUN_NUMBER },
) {
    private data class ReleaseAssetMatch(
        val versionName: String,
        val runNumber: Int,
        val assetName: String,
        val sizeBytes: Long?,
        val directApkUrl: String,
        val htmlUrl: String,
        val publishedAt: String,
        val summary: String,
    )

    fun checkLatestUpdate(): AppUpdateInfo {
        val currentVersion = currentVersionProvider().ifBlank { "1.0.0" }
        val currentRun = currentRunNumberProvider().coerceAtLeast(0)

        // 1. Try public GitHub Releases first (supports direct unauthenticated flora.apk download)
        val releaseMatch = runCatching { fetchLatestReleaseAsset() }.getOrNull()

        // 2. Also query latest successful GitHub Actions run for commit & build info
        val runsJson = runCatching {
            val runsUrl = "https://api.github.com/repos/$owner/$repo/actions/runs?branch=$branch&status=success&per_page=5"
            JSONObject(fetchJson(runsUrl))
        }.getOrNull()

        val latestRun = runsJson?.optJSONArray("workflow_runs")
            ?.takeIf { it.length() > 0 }
            ?.getJSONObject(0)

        if (releaseMatch == null && latestRun == null) {
            throw IOException("No successful GitHub builds or releases found yet.")
        }

        val actionsRunNumber = latestRun?.optInt("run_number", 0)?.coerceAtLeast(0) ?: 0
        val actionsVersion = if (actionsRunNumber > 0) formatFloraVersion(actionsRunNumber) else ""
        val headSha = latestRun?.optString("head_sha").orEmpty().take(7)
        val headCommit = latestRun?.optJSONObject("head_commit")
        val actionsSummary = headCommit?.optString("message")
            ?.lineSequence()
            ?.firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(120)
            .orEmpty()
        val actionsUpdatedAt = latestRun?.optString("updated_at").orEmpty()
            .replace("T", " ")
            .removeSuffix("Z")
        val actionsHtmlUrl = latestRun?.optString("html_url").orEmpty().ifBlank {
            "https://github.com/$owner/$repo/actions"
        }

        // Prefer public Release APK whenever it matches or is within 1 build of Actions (avoids tag off-by-one fallback)
        val useRelease = releaseMatch != null && (
            latestRun == null ||
                (releaseMatch.runNumber > 0 && releaseMatch.runNumber >= (actionsRunNumber - 1).coerceAtLeast(0)) ||
                (actionsVersion.isNotBlank() && compareSemVer(releaseMatch.versionName, actionsVersion) >= 0)
            )

        if (useRelease && releaseMatch != null) {
            val effectiveRun = if (releaseMatch.runNumber > 0) releaseMatch.runNumber else actionsRunNumber
            val isNewer = if (currentRun > 0 && effectiveRun > 0) {
                effectiveRun > currentRun
            } else {
                compareSemVer(releaseMatch.versionName, currentVersion) > 0
            }
            return AppUpdateInfo(
                currentVersionName = currentVersion,
                latestVersionName = releaseMatch.versionName,
                currentRunNumber = currentRun,
                latestRunNumber = effectiveRun,
                isUpdateAvailable = isNewer,
                artifactName = releaseMatch.assetName,
                sizeBytes = releaseMatch.sizeBytes,
                commitSha = headSha,
                commitSummary = releaseMatch.summary.ifBlank { actionsSummary },
                updatedAt = releaseMatch.publishedAt.ifBlank { actionsUpdatedAt },
                downloadPageUrl = releaseMatch.htmlUrl,
                directApkUrl = releaseMatch.directApkUrl,
            )
        }

        // Fallback to Actions metadata (attaching release APK URL if one exists)
        val runId = latestRun?.optLong("id", 0L) ?: 0L
        var artifactName = "flora.zip"
        var artifactSizeBytes: Long? = null
        if (runId > 0L) {
            runCatching {
                val artifactsUrl = "https://api.github.com/repos/$owner/$repo/actions/runs/$runId/artifacts"
                val artifactsJson = JSONObject(fetchJson(artifactsUrl))
                val artifacts = artifactsJson.optJSONArray("artifacts")
                if (artifacts != null && artifacts.length() > 0) {
                    var bestScore = -1
                    for (i in 0 until artifacts.length()) {
                        val art = artifacts.getJSONObject(i)
                        if (art.optBoolean("expired", false)) continue
                        val name = art.optString("name")
                        val size = art.optLong("size_in_bytes", -1L).takeIf { it > 0L }
                        val score = when {
                            name.equals("flora-release", ignoreCase = true) -> 4
                            name.equals("flora", ignoreCase = true) -> 3
                            name.contains("release", ignoreCase = true) -> 2
                            name.contains("apk", ignoreCase = true) -> 1
                            else -> 0
                        }
                        if (score > bestScore) {
                            bestScore = score
                            artifactName = if (name.endsWith(".zip", ignoreCase = true) || name.endsWith(".apk", ignoreCase = true)) {
                                name
                            } else {
                                "$name.zip"
                            }
                            artifactSizeBytes = size
                        }
                    }
                }
            }
        }

        val latestVersion = actionsVersion.ifBlank { currentVersion }
        val isNewer = if (currentRun > 0 && actionsRunNumber > 0) {
            actionsRunNumber > currentRun
        } else {
            compareSemVer(latestVersion, currentVersion) > 0
        }

        val fallbackReleaseApk = releaseMatch?.takeIf {
            it.directApkUrl.isNotBlank() && (
                (currentRun > 0 && it.runNumber > currentRun) ||
                    compareSemVer(it.versionName, currentVersion) > 0
                )
        }
        return AppUpdateInfo(
            currentVersionName = currentVersion,
            latestVersionName = fallbackReleaseApk?.versionName ?: latestVersion,
            currentRunNumber = currentRun,
            latestRunNumber = fallbackReleaseApk?.runNumber?.takeIf { it > 0 } ?: actionsRunNumber,
            isUpdateAvailable = isNewer || fallbackReleaseApk != null,
            artifactName = fallbackReleaseApk?.assetName ?: artifactName,
            sizeBytes = fallbackReleaseApk?.sizeBytes ?: artifactSizeBytes,
            commitSha = headSha,
            commitSummary = actionsSummary,
            updatedAt = actionsUpdatedAt,
            downloadPageUrl = fallbackReleaseApk?.htmlUrl ?: actionsHtmlUrl,
            directApkUrl = fallbackReleaseApk?.directApkUrl,
        )
    }

    /**
     * Streams a direct APK URL (following GitHub Release redirects) into [targetFile] via an
     * atomic `.part` file, invoking [onProgress] as bytes arrive.
     */
    @Throws(IOException::class)
    fun downloadApk(
        urlString: String,
        targetFile: File,
        isCancelled: () -> Boolean = { false },
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): File {
        targetFile.parentFile?.mkdirs()
        val partFile = File(targetFile.parentFile, "${targetFile.name}.part")
        if (partFile.exists()) partFile.delete()

        var currentUrl = urlString
        var redirects = 0
        var conn: HttpURLConnection? = null
        try {
            while (redirects < 6) {
                if (isCancelled()) throw IOException("Download cancelled.")
                val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = DOWNLOAD_READ_TIMEOUT_MS
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", "Flora-Studio-Updater")
                }
                val code = c.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = c.getHeaderField("Location")
                    c.disconnect()
                    if (loc.isNullOrBlank()) throw IOException("Redirect missing Location header.")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    c.disconnect()
                    throw IOException("Download server returned HTTP $code")
                }
                conn = c
                break
            }
            val activeConn = conn ?: throw IOException("Too many redirects while downloading update.")
            val totalBytes = activeConn.contentLengthLong.coerceAtLeast(-1L)
            var downloaded = 0L
            var lastNotifyMs = 0L
            activeConn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        if (isCancelled()) throw IOException("Download cancelled.")
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastNotifyMs >= 80L) {
                            lastNotifyMs = now
                            onProgress(downloaded, totalBytes)
                        }
                    }
                    output.fd.sync()
                }
            }
            onProgress(downloaded, totalBytes)
            if (downloaded <= 0L) {
                throw IOException("Downloaded APK is empty.")
            }
            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            return targetFile
        } catch (err: Exception) {
            runCatching { partFile.delete() }
            throw err
        } finally {
            conn?.disconnect()
        }
    }

    private fun fetchLatestReleaseAsset(): ReleaseAssetMatch? {
        val url = "https://api.github.com/repos/$owner/$repo/releases/latest"
        val json = JSONObject(fetchJson(url))
        val assets = json.optJSONArray("assets") ?: return null
        var bestScore = -1
        var bestName = ""
        var bestUrl = ""
        var bestSize: Long? = null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.optString("name")
            val dlUrl = asset.optString("browser_download_url")
            if (dlUrl.isBlank() || !name.endsWith(".apk", ignoreCase = true)) continue
            val score = when {
                name.equals("flora-release.apk", ignoreCase = true) -> 4
                name.equals("flora.apk", ignoreCase = true) -> 3
                name.contains("flora", ignoreCase = true) -> 2
                else -> 1
            }
            if (score > bestScore) {
                bestScore = score
                bestName = name
                bestUrl = dlUrl
                bestSize = asset.optLong("size", -1L).takeIf { it > 0L }
            }
        }
        if (bestUrl.isBlank()) return null

        val tagName = json.optString("tag_name").removePrefix("v").trim()
        val versionName = tagName.ifBlank { "1.0.0" }
        val titleBuildNum = Regex("""Build\s*#(\d+)""", RegexOption.IGNORE_CASE)
            .find(json.optString("name"))
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
            ?: 0
        val parsedRun = maxOf(parseRunNumberFromVersion(versionName), titleBuildNum)
        val htmlUrl = json.optString("html_url").ifBlank {
            "https://github.com/$owner/$repo/releases/latest"
        }
        val publishedAt = json.optString("published_at")
            .replace("T", " ")
            .removeSuffix("Z")
        val bodySummary = json.optString("body")
            .lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(120)
            .orEmpty()
        return ReleaseAssetMatch(
            versionName = versionName,
            runNumber = parsedRun,
            assetName = bestName,
            sizeBytes = bestSize,
            directApkUrl = bestUrl,
            htmlUrl = htmlUrl,
            publishedAt = publishedAt,
            summary = bodySummary,
        )
    }

    private fun parseRunNumberFromVersion(version: String): Int {
        val parts = version.removePrefix("v").split(".").map { it.toIntOrNull() ?: return 0 }
        if (parts.size < 3) return 0
        val major = (parts[0] - 1).coerceAtLeast(0)
        val minor = parts[1].coerceIn(0, 9)
        val patch = parts[2].coerceIn(0, 9)
        return major * 100 + minor * 10 + patch
    }

    private fun fetchJson(urlString: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Flora-Studio-Updater")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IOException("GitHub API returned HTTP $code")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun compareSemVer(a: String, b: String): Int {
        val pa = a.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val len = maxOf(pa.size, pb.size)
        for (i in 0 until len) {
            val va = pa.getOrElse(i) { 0 }
            val vb = pb.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    companion object {
        const val DEFAULT_OWNER = "frex-dev"
        const val DEFAULT_REPO = "Editor"
        const val DEFAULT_BRANCH = "Project-Media-Pro---Application-Code"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 12_000
        private const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
    }
}
