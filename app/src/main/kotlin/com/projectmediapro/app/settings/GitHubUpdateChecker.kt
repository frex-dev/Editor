package com.projectmediapro.app.settings

import com.projectmediapro.app.BuildConfig
import org.json.JSONObject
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

/** Structured metadata for the latest successful GitHub Actions build of Flora. */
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
)

/** Lifecycle state for the Settings "Check for Updates" card. */
sealed interface AppUpdateCheckState {
    data object Idle : AppUpdateCheckState
    data object Checking : AppUpdateCheckState
    data class Result(val info: AppUpdateInfo) : AppUpdateCheckState
    data class Error(val message: String) : AppUpdateCheckState
}

/**
 * Lightweight, dependency-free GitHub Actions update checker for Flora (`frex-dev/Editor`).
 * Uses public GitHub REST endpoints only (no credentials, no background telemetry — runs strictly
 * on explicit user tap in Settings).
 */
class GitHubUpdateChecker(
    private val owner: String = DEFAULT_OWNER,
    private val repo: String = DEFAULT_REPO,
    private val branch: String = DEFAULT_BRANCH,
    private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
    private val currentRunNumberProvider: () -> Int = { BuildConfig.CI_RUN_NUMBER },
) {
    fun checkLatestUpdate(): AppUpdateInfo {
        val runsUrl = "https://api.github.com/repos/$owner/$repo/actions/runs?branch=$branch&status=success&per_page=5"
        val runsJson = JSONObject(fetchJson(runsUrl))
        val runs = runsJson.optJSONArray("workflow_runs")
            ?: throw IOException("No successful GitHub Actions builds found yet.")
        if (runs.length() == 0) {
            throw IOException("No successful GitHub Actions builds found on $branch.")
        }

        val latestRun = runs.getJSONObject(0)
        val runId = latestRun.optLong("id", 0L)
        val runNumber = latestRun.optInt("run_number", 0).coerceAtLeast(0)
        val htmlUrl = latestRun.optString("html_url").ifBlank {
            "https://github.com/$owner/$repo/actions"
        }
        val headSha = latestRun.optString("head_sha").take(7)
        val headCommit = latestRun.optJSONObject("head_commit")
        val commitSummary = headCommit?.optString("message")
            ?.lineSequence()
            ?.firstOrNull { it.isNotBlank() }
            ?.trim()
            ?.take(120)
            .orEmpty()
        val updatedAt = latestRun.optString("updated_at")
            .replace("T", " ")
            .removeSuffix("Z")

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

        val currentVersion = currentVersionProvider().ifBlank { "1.0.0" }
        val currentRun = currentRunNumberProvider().coerceAtLeast(0)
        val latestVersion = formatFloraVersion(runNumber)
        val isNewer = if (currentRun > 0 && runNumber > 0) {
            runNumber > currentRun
        } else {
            compareSemVer(latestVersion, currentVersion) > 0
        }

        return AppUpdateInfo(
            currentVersionName = currentVersion,
            latestVersionName = latestVersion,
            currentRunNumber = currentRun,
            latestRunNumber = runNumber,
            isUpdateAvailable = isNewer,
            artifactName = artifactName,
            sizeBytes = artifactSizeBytes,
            commitSha = headSha,
            commitSummary = commitSummary,
            updatedAt = updatedAt,
            downloadPageUrl = htmlUrl,
        )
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
    }
}
