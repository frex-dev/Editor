package com.projectmediapro.app.settings

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.projectmediapro.app.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.io.IOException

sealed interface FloraInstallStatus {
    data object Idle : FloraInstallStatus
    data object Installing : FloraInstallStatus
    data class Error(val message: String) : FloraInstallStatus
    data object Succeeded : FloraInstallStatus
}

/**
 * In-app APK installer powered by Android's [PackageInstaller] session API.
 * Streams a downloaded `flora.apk` directly into a PackageInstaller session (no FileProvider
 * needed) and hands off to [FloraUpdateInstallReceiver] to present the system install prompt.
 * Once Android completes the upgrade, [FloraPackageReplacedReceiver] automatically restarts Flora.
 */
object FloraUpdateInstaller {
    private const val ACTION_INSTALL_RESULT = "com.projectmediapro.app.action.FLORA_UPDATE_INSTALL_RESULT"
    private const val SESSION_ENTRY_NAME = "Flora"

    private val _status = MutableStateFlow<FloraInstallStatus>(FloraInstallStatus.Idle)
    val status: StateFlow<FloraInstallStatus> = _status.asStateFlow()

    fun resetStatus() {
        _status.value = FloraInstallStatus.Idle
    }

    internal fun publishStatus(next: FloraInstallStatus) {
        _status.value = next
    }

    fun canRequestPackageInstalls(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    @Throws(IOException::class)
    fun installApk(context: Context, apkFile: File) {
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            throw IOException("Downloaded APK file is missing or empty.")
        }
        _status.value = FloraInstallStatus.Installing
        val appContext = context.applicationContext
        val installer = appContext.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(appContext.packageName)
            setAppLabel("Flora")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        var session: PackageInstaller.Session? = null
        try {
            session = installer.openSession(sessionId)
            FileInputStream(apkFile).use { input ->
                session.openWrite(SESSION_ENTRY_NAME, 0L, apkFile.length()).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                    }
                    session.fsync(output)
                }
            }
            val callbackIntent = Intent(appContext, FloraUpdateInstallReceiver::class.java).apply {
                action = ACTION_INSTALL_RESULT
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                sessionId,
                callbackIntent,
                flags,
            )
            session.commit(pendingIntent.intentSender)
            // PackageInstaller has already streamed the APK into its own session; remove cached APK now.
            runCatching { File(appContext.cacheDir, "flora_updates").deleteRecursively() }
        } catch (err: Exception) {
            com.projectmediapro.app.diagnostics.FloraAppLogger.logError("UpdateInstall", "Failed to start APK installer session", err)
            runCatching { session?.abandon() }
            runCatching { installer.abandonSession(sessionId) }
            _status.value = FloraInstallStatus.Error(err.message ?: "Could not start APK installer.")
            throw err
        } finally {
            runCatching { session?.close() }
        }
    }
}

/** Receives [PackageInstaller] session callbacks and launches the Android install prompt. */
class FloraUpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }.onFailure { err ->
                        FloraUpdateInstaller.publishStatus(
                            FloraInstallStatus.Error(err.message ?: "Could not open system installer."),
                        )
                    }
                } else {
                    FloraUpdateInstaller.publishStatus(
                        FloraInstallStatus.Error("System installer did not provide a confirmation dialog."),
                    )
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                FloraUpdateInstaller.publishStatus(FloraInstallStatus.Succeeded)
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                runCatching { File(context.cacheDir, "flora_updates").deleteRecursively() }
                FloraUpdateInstaller.publishStatus(FloraInstallStatus.Error("Update installation was cancelled."))
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                com.projectmediapro.app.diagnostics.FloraAppLogger.logError(
                    "UpdateInstall",
                    "PackageInstaller STATUS_FAILURE_CONFLICT (signature mismatch)",
                )
                FloraUpdateInstaller.publishStatus(
                    FloraInstallStatus.Error(
                        "Package signature mismatch. Ensure CI caches the same signing keystore between builds.",
                    ),
                )
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                FloraUpdateInstaller.publishStatus(
                    FloraInstallStatus.Error("Not enough storage space to install the update."),
                )
            }
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Update installation failed (code $status)."
                FloraUpdateInstaller.publishStatus(FloraInstallStatus.Error(msg))
            }
        }
    }
}

/**
 * Automatically relaunches Flora right after Android finishes replacing the package with a
 * newer version (`ACTION_MY_PACKAGE_REPLACED`), preserving all user data and projects.
 */
class FloraPackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        // Clean up any cached update APK and clear previous-version diagnostic logs
        runCatching { File(context.cacheDir, "flora_updates").deleteRecursively() }
        runCatching { File(context.filesDir, "flora_logs/flora_diagnostics.txt").delete() }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, MainActivity::class.java)
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        runCatching { context.startActivity(launchIntent) }
    }
}
