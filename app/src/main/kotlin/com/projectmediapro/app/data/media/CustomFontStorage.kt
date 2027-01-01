package com.projectmediapro.app.data.media

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.projectmediapro.app.data.AtomicFileStore
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object FontHeaderValidator {
    fun isValidFontHeader(header: ByteArray): Boolean {
        if (header.size < 4) return false
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF
        if (b0 == 0x00 && b1 == 0x01 && b2 == 0x00 && b3 == 0x00) return true
        if (b0 == 'O'.code && b1 == 'T'.code && b2 == 'T'.code && b3 == 'O'.code) return true
        if (b0 == 't'.code && b1 == 'r'.code && b2 == 'u'.code && b3 == 'e'.code) return true
        if (b0 == 't'.code && b1 == 't'.code && b2 == 'c'.code && b3 == 'f'.code) return true
        return false
    }

    fun isOpenType(header: ByteArray): Boolean {
        if (header.size < 4) return false
        return (header[0].toInt() and 0xFF) == 'O'.code &&
            (header[1].toInt() and 0xFF) == 'T'.code &&
            (header[2].toInt() and 0xFF) == 'T'.code &&
            (header[3].toInt() and 0xFF) == 'O'.code
    }
}

class CustomFontStorage(
    private val fontsDirectory: File,
    private val appContext: Context? = null,
) {
    @Volatile
    private var bundledSynced: Boolean = false

    /**
     * Dynamically scans APK `assets/fonts/` (recursively) and syncs every `.ttf` / `.otf` file into
     * [fontsDirectory] with a `bundled_` prefix. Runs once per app install/update (re-syncs whenever
     * the app versionCode changes or any bundled file is missing/removed), requiring zero hardcoded
     * font lists.
     */
    fun syncBundledAssetFonts(context: Context? = appContext) {
        val ctx = context?.applicationContext ?: return
        if (bundledSynced) return
        synchronized(this) {
            if (bundledSynced) return
            runCatching {
                val versionStamp = runCatching {
                    val pkg = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        "${pkg.longVersionCode}_${pkg.lastUpdateTime}"
                    } else {
                        @Suppress("DEPRECATION")
                        "${pkg.versionCode}_${pkg.lastUpdateTime}"
                    }
                }.getOrDefault("dev")
                val stampFile = File(fontsDirectory, ".bundled_fonts_stamp")
                val alreadyCurrent = stampFile.isFile && runCatching { stampFile.readText().trim() == versionStamp }.getOrDefault(false)

                val assetPaths = ArrayList<String>()
                fun scanAssets(dir: String) {
                    val entries = ctx.assets.list(dir) ?: return
                    for (entry in entries) {
                        val child = if (dir.isEmpty()) entry else "$dir/$entry"
                        val lower = entry.lowercase(java.util.Locale.US)
                        if (lower.endsWith(".ttf") || lower.endsWith(".otf")) {
                            assetPaths.add(child)
                        } else if (!entry.contains('.')) {
                            scanAssets(child)
                        }
                    }
                }
                scanAssets("fonts")

                if (assetPaths.isEmpty() && alreadyCurrent) {
                    bundledSynced = true
                    return@runCatching
                }
                if (!fontsDirectory.isDirectory) {
                    fontsDirectory.mkdirs()
                }
                val expectedBundledNames = HashSet<String>(assetPaths.size)
                for (assetPath in assetPaths) {
                    val rel = assetPath.removePrefix("fonts/")
                    val safeName = BUNDLED_PREFIX + rel.replace('/', '_').replace(Regex("[^A-Za-z0-9._-]"), "_")
                    expectedBundledNames.add(safeName)
                    val dest = File(fontsDirectory, safeName)
                    if (alreadyCurrent && dest.isFile && dest.length() > 0L) continue
                    val tmp = File(fontsDirectory, "$safeName.tmp")
                    runCatching {
                        ctx.assets.open(assetPath).use { input ->
                            FileOutputStream(tmp).use { out ->
                                input.copyTo(out, bufferSize = 16 * 1024)
                                out.flush()
                            }
                        }
                        if (tmp.length() > 0L) {
                            AtomicFileStore.atomicMove(tmp, dest)
                        } else {
                            tmp.delete()
                        }
                    }.onFailure { tmp.delete() }
                }
                // Remove obsolete bundled fonts that were deleted from assets/fonts/ in a newer APK
                fontsDirectory.listFiles()?.forEach { existing ->
                    if (existing.isFile &&
                        existing.name.startsWith(BUNDLED_PREFIX) &&
                        existing.name !in expectedBundledNames
                    ) {
                        existing.delete()
                    }
                }
                runCatching { stampFile.writeText(versionStamp) }
                bundledSynced = true
            }
        }
    }

    fun listInstalledFonts(): List<File> {
        syncBundledAssetFonts()
        if (!fontsDirectory.isDirectory) return emptyList()
        return fontsDirectory.listFiles { file ->
            file.isFile && (file.extension.equals("ttf", ignoreCase = true) || file.extension.equals("otf", ignoreCase = true))
        }?.sortedBy { displayNameForFontFile(it).lowercase(java.util.Locale.US) }.orEmpty()
    }

    fun deleteFont(file: File): Boolean = runCatching {
        val rootPrefix = fontsDirectory.canonicalPath.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
        if (file.canonicalPath.startsWith(rootPrefix) && file.isFile) file.delete() else false
    }.getOrDefault(false)

    @Throws(IOException::class)
    suspend fun importFontFromUri(
        context: Context,
        sourceUriString: String,
    ): File = withContext(Dispatchers.IO) {
        AtomicFileStore.ensureDirectory(fontsDirectory, "custom fonts")
        val uri = Uri.parse(sourceUriString)
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) {
            throw IOException("Only content:// font URIs are supported")
        }
        val tempFile = File(fontsDirectory, "font_${UUID.randomUUID()}.tmp")
        try {
            val header = ByteArray(4)
            var headerFilled = 0
            var totalBytes = 0L
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open selected font file")
            input.use { stream ->
                FileOutputStream(tempFile).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = stream.read(buf)
                        if (read < 0) break
                        if (headerFilled < 4) {
                            val toCopy = minOf(4 - headerFilled, read)
                            System.arraycopy(buf, 0, header, headerFilled, toCopy)
                            headerFilled += toCopy
                        }
                        totalBytes += read
                        if (totalBytes > MAX_FONT_BYTES) {
                            throw IOException("Font file is larger than 20 MB")
                        }
                        out.write(buf, 0, read)
                    }
                    out.flush()
                    out.fd.sync()
                }
            }
            if (headerFilled < 4 || !FontHeaderValidator.isValidFontHeader(header)) {
                throw IOException("Selected file is not a valid .ttf or .otf font")
            }
            val ext = if (FontHeaderValidator.isOpenType(header)) "otf" else "ttf"
            val finalFile = File(fontsDirectory, "custom_${UUID.randomUUID()}.$ext")
            AtomicFileStore.atomicMove(tempFile, finalFile)
            finalFile
        } catch (cancelled: CancellationException) {
            tempFile.delete()
            throw cancelled
        } catch (error: IOException) {
            tempFile.delete()
            throw error
        } catch (error: RuntimeException) {
            tempFile.delete()
            throw IOException("Failed to import font file", error)
        }
    }

    companion object {
        private const val MAX_FONT_BYTES = 20L * 1024L * 1024L
        const val BUNDLED_PREFIX = "bundled_"

        fun isBundledFont(file: File): Boolean = file.name.startsWith(BUNDLED_PREFIX)

        fun displayNameForFontFile(file: File): String {
            val raw = file.nameWithoutExtension
                .removePrefix(BUNDLED_PREFIX)
                .removePrefix("custom_")
                .replace('_', ' ')
                .replace('-', ' ')
                .replace(Regex("([a-z])([A-Z])"), "$1 $2")
                .trim()
            return raw.ifBlank { "Custom" }
        }
    }
}
