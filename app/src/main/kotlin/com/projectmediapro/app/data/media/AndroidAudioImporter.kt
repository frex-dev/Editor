package com.projectmediapro.app.data.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.projectmediapro.app.data.media.VideoImportException.Reason
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Android [AudioImporter] with guaranteed non-zero duration recovery via [MediaProbe.probeAudio].
 */
class AndroidAudioImporter(
    context: Context,
    private val storage: ProjectMediaStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val idProvider: () -> String = { UUID.randomUUID().toString() },
) : AudioImporter {

    private val appContext = context.applicationContext

    override suspend fun importAudio(projectId: String, sourceUri: String): ImportedAudio =
        importAudio(projectId, sourceUri) {}

    override suspend fun importAudio(
        projectId: String,
        sourceUri: String,
        onProgress: (percent: Int) -> Unit,
    ): ImportedAudio =
        withContext(ioDispatcher) {
            val resolvedRelative = storage.resolve(sourceUri)
            val localFile = when {
                sourceUri.startsWith("file://") -> runCatching { java.io.File(Uri.parse(sourceUri).path.orEmpty()) }.getOrNull()
                sourceUri.startsWith("/") -> java.io.File(sourceUri)
                else -> resolvedRelative
            }
            if (localFile != null && localFile.isFile) {
                val probed = MediaProbe.probeAudio(localFile)
                if (probed != null && probed.durationMs > 0L) {
                    onProgress(100)
                    return@withContext ImportedAudio(
                        relativePath = if (resolvedRelative != null) sourceUri else localFile.absolutePath,
                        durationMs = probed.durationMs,
                        sampleRateHz = probed.sampleRateHz,
                        channelCount = probed.channelCount,
                        displayName = localFile.name,
                    )
                }
            }
            val uri = runCatching { Uri.parse(sourceUri) }.getOrNull()
            if (uri != null && uri.scheme.equals("content", ignoreCase = true)) {
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                val directInfo = MediaProbe.probeAudioUri(appContext, uri)
                if (directInfo != null && directInfo.durationMs > 0L) {
                    onProgress(100)
                    return@withContext ImportedAudio(
                        relativePath = sourceUri,
                        durationMs = directInfo.durationMs,
                        sampleRateHz = directInfo.sampleRateHz,
                        channelCount = directInfo.channelCount,
                        displayName = resolveContentDisplayName(appContext, sourceUri),
                    )
                }
            }
            var sawKnownProgress = false
            val (relativePath, info) = copyValidatedMediaFromContentUri(
                appContext = appContext,
                storage = storage,
                projectId = projectId,
                sourceUri = sourceUri,
                allowedMimePrefixes = listOf("audio/", "video/"),
                fallbackExtension = "m4a",
                clipIdProvider = idProvider,
                extensionForMime = ::audioExtensionFor,
                sniffMime = ::audioMimeFromExtension,
                checkActive = { ensureActive() },
                onProgress = { pct ->
                    if (pct in 0..100) sawKnownProgress = true
                    onProgress(pct)
                },
                validateFile = { file ->
                    val probed = MediaProbe.probeAudio(file) ?: throw VideoImportException(Reason.NOT_A_VIDEO)
                    if (probed.durationMs <= 0L) throw VideoImportException(Reason.NOT_A_VIDEO)
                    probed
                },
            )
            if (sawKnownProgress) onProgress(100)
            ImportedAudio(
                relativePath = relativePath,
                durationMs = info.durationMs,
                sampleRateHz = info.sampleRateHz,
                channelCount = info.channelCount,
                displayName = resolveContentDisplayName(appContext, sourceUri),
            )
        }
}
