package com.projectmediapro.app.diagnostics

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import com.projectmediapro.app.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Offline-first rolling diagnostic logger for Flora Studio.
 * Automatically records:
 * - Uncaught crashes via a chained [Thread.UncaughtExceptionHandler]
 * - Main-thread freezes / UI stalls (>= 450ms) via a lightweight Looper watchdog
 * - Playback, GL, and editor errors via [logError] / [logWarn] / [logInfo]
 *
 * Persists strictly to private app storage (`filesDir/logs/flora_diagnostics.txt`, capped at 512 KB)
 * and supports one-tap copy and `.txt` export to Downloads from Settings.
 */
object FloraAppLogger {

    private const val LOG_DIR_NAME = "logs"
    private const val LOG_FILE_NAME = "flora_diagnostics.txt"
    private const val MAX_LOG_BYTES = 512L * 1024L
    private const val FREEZE_THRESHOLD_MS = 450L
    private const val WATCHDOG_INTERVAL_MS = 350L
    private const val FREEZE_LOG_COOLDOWN_MS = 3_000L

    private val lock = Any()
    private val installed = AtomicBoolean(false)
    @Volatile
    private var logFile: File? = null

    fun install(application: Application) {
        if (!installed.compareAndSet(false, true)) return
        val dir = File(application.filesDir, LOG_DIR_NAME).apply { mkdirs() }
        val file = File(dir, LOG_FILE_NAME)
        logFile = file
        runCatching {
            val prefs = application.getSharedPreferences("flora_logger_prefs", Context.MODE_PRIVATE)
            val updateTime = runCatching {
                @Suppress("DEPRECATION")
                application.packageManager.getPackageInfo(application.packageName, 0).lastUpdateTime
            }.getOrDefault(0L)
            val currentStamp = "${BuildConfig.VERSION_CODE}_${BuildConfig.CI_RUN_NUMBER}_${BuildConfig.VERSION_NAME}_$updateTime"
            val savedStamp = prefs.getString("last_version_stamp", null)
            if (savedStamp != currentStamp && file.exists()) {
                file.writeText("", Charsets.UTF_8)
            }
            if (savedStamp != currentStamp) {
                prefs.edit().putString("last_version_stamp", currentStamp).apply()
            }
        }

        logInfo(
            "App",
            "Session started | v${BuildConfig.VERSION_NAME} (code=${BuildConfig.VERSION_CODE}, build=#${BuildConfig.CI_RUN_NUMBER}) | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) | ${Build.MANUFACTURER} ${Build.MODEL}",
        )

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                logCrash("UncaughtException", "Thread=${thread.name}", throwable)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }

        startFreezeWatchdog()
    }

    fun logInfo(tag: String, message: String) {
        appendEntry("INFO", tag, message, null)
    }

    fun logWarn(tag: String, message: String, throwable: Throwable? = null) {
        appendEntry("WARN", tag, message, throwable)
    }

    fun logError(tag: String, message: String, throwable: Throwable? = null) {
        appendEntry("ERROR", tag, message, throwable)
    }

    fun logCrash(tag: String, message: String, throwable: Throwable) {
        appendEntry("CRASH", tag, message, throwable)
    }

    fun readLogs(context: Context): String {
        val file = resolveLogFile(context)
        return synchronized(lock) {
            if (!file.exists()) {
                "No diagnostic logs recorded yet."
            } else {
                runCatching { file.readText(Charsets.UTF_8) }
                    .getOrDefault("Unable to read diagnostic log file.")
                    .ifBlank { "No diagnostic logs recorded yet." }
            }
        }
    }

    fun clearLogs(context: Context) {
        val file = resolveLogFile(context)
        synchronized(lock) {
            runCatching {
                if (file.exists()) file.writeText("", Charsets.UTF_8)
            }
        }
        logInfo("App", "Logs cleared by user.")
    }

    fun exportLogsToDownloads(context: Context): Result<String> = runCatching {
        val content = readLogs(context)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "flora_logs_${stamp}.txt"
        val bytes = content.toByteArray(Charsets.UTF_8)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create file in Downloads")
            try {
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                    ?: throw IllegalStateException("Could not open Downloads output stream")
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
            "Downloads/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            downloadsDir.mkdirs()
            val outFile = File(downloadsDir, fileName)
            outFile.writeBytes(bytes)
            outFile.absolutePath
        }
    }

    private fun resolveLogFile(context: Context): File {
        logFile?.let { return it }
        val dir = File(context.applicationContext.filesDir, LOG_DIR_NAME).apply { mkdirs() }
        return File(dir, LOG_FILE_NAME).also { logFile = it }
    }

    private fun appendEntry(level: String, tag: String, message: String, throwable: Throwable?) {
        val file = logFile ?: return
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
        val sb = StringBuilder(256)
        sb.append('[').append(timestamp).append("] [").append(level).append("] [").append(tag).append("] ")
        sb.append(message.trim()).append('\n')
        if (throwable != null) {
            appendFullStackTrace(sb, throwable)
        }
        val entry = sb.toString()
        synchronized(lock) {
            runCatching {
                file.parentFile?.mkdirs()
                file.appendText(entry, Charsets.UTF_8)
                if (file.length() > MAX_LOG_BYTES) {
                    val all = file.readText(Charsets.UTF_8)
                    val keepFrom = (all.length / 2).coerceAtLeast(0)
                    val newlineIdx = all.indexOf('\n', keepFrom)
                    val trimmed = if (newlineIdx >= 0) all.substring(newlineIdx + 1) else all.substring(keepFrom)
                    file.writeText(trimmed, Charsets.UTF_8)
                }
            }
        }
    }

    private fun appendFullStackTrace(sb: StringBuilder, root: Throwable) {
        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
        var current: Throwable? = root
        var isCause = false
        while (current != null && seen.add(current)) {
            if (isCause) sb.append("Caused by: ")
            sb.append(current.javaClass.name)
            val msg = current.message
            if (!msg.isNullOrBlank()) {
                sb.append(": ").append(msg)
            }
            sb.append('\n')
            for (frame in current.stackTrace) {
                sb.append("\tat ").append(frame.toString()).append('\n')
            }
            for (sup in current.suppressed) {
                if (seen.add(sup)) {
                    sb.append("\tSuppressed: ").append(sup.javaClass.name)
                    if (!sup.message.isNullOrBlank()) sb.append(": ").append(sup.message)
                    sb.append('\n')
                    for (frame in sup.stackTrace) {
                        sb.append("\t\tat ").append(frame.toString()).append('\n')
                    }
                }
            }
            current = current.cause
            isCause = true
        }
    }

    private fun startFreezeWatchdog() {
        val mainLooper = Looper.getMainLooper()
        val mainHandler = Handler(mainLooper)
        val watchdog = Thread(
            {
                var lastFreezeLoggedAt = 0L
                while (true) {
                    try {
                        Thread.sleep(WATCHDOG_INTERVAL_MS)
                        val latch = CountDownLatch(1)
                        val postedAt = SystemClock.uptimeMillis()
                        mainHandler.post { latch.countDown() }
                        val responded = latch.await(FREEZE_THRESHOLD_MS, TimeUnit.MILLISECONDS)
                        if (!responded) {
                            val now = SystemClock.uptimeMillis()
                            if (now - lastFreezeLoggedAt >= FREEZE_LOG_COOLDOWN_MS) {
                                lastFreezeLoggedAt = now
                                val stack = mainLooper.thread.stackTrace
                                    .take(12)
                                    .joinToString(separator = "\n  at ") { it.toString() }
                                val waitedMs = now - postedAt
                                appendEntry(
                                    "FREEZE",
                                    "MainThreadWatchdog",
                                    "UI thread stalled for >= ${waitedMs}ms\n  at $stack",
                                    null,
                                )
                            }
                            // Wait for main thread to recover before posting next probe
                            latch.await(10_000L, TimeUnit.MILLISECONDS)
                        }
                    } catch (_: InterruptedException) {
                        return@Thread
                    } catch (_: Throwable) {
                        // Never crash the app from the watchdog thread
                    }
                }
            },
            "FloraFreezeWatchdog",
        )
        watchdog.isDaemon = true
        watchdog.start()
    }
}
