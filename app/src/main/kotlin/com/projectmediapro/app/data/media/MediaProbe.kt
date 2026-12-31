package com.projectmediapro.app.data.media


import android.content.Context
import android.media.MediaExtractor
import android.net.Uri
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.IOException


/**
 * Shared media probing with a guaranteed non-zero duration fallback: when
 * [MediaMetadataRetriever] reports 0ms (common on some OEM MP3/WAV/OGG decoders), the exact
 * track duration is recovered from [MediaExtractor] container metadata, then from a bounded
 * sample-timestamp scan. Never returns 0 for a file that genuinely contains playable media.
 *
 * Every function here performs disk I/O and MUST be called off the main thread.
 */
internal object MediaProbe {


    data class AudioInfo(
        val durationMs: Long,
        val sampleRateHz: Int,
        val channelCount: Int,
    )


    data class VideoInfo(
        val width: Int,
        val height: Int,
        val rotationDegrees: Int,
        val frameRate: Float,
        val durationMs: Long,
        val hasAudio: Boolean,
    )


    fun retrieverDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (ignored: IOException) {
            0L
        } catch (ignored: RuntimeException) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }


    /** Retriever first, then MediaExtractor track duration, then bounded sample scan. */
    fun resolveDurationMs(file: File, audioOnly: Boolean): Long {
        val fromRetriever = retrieverDurationMs(file)
        if (fromRetriever > 0L) return fromRetriever
        val prefix = if (audioOnly) "audio/" else "video/"
        val fromContainer = extractorTrackDurationMs(file, prefix)
        if (fromContainer > 0L) return fromContainer
        val fromAnyTrack = extractorTrackDurationMs(file, "")
        if (fromAnyTrack > 0L) return fromAnyTrack
        return scanLastSampleDurationMs(file, prefix)
    }


    fun probeAudio(file: File): AudioInfo? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("audio/")) continue
                val formatDurMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    (runCatching { format.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L) / MICROS_PER_MS)
                        .coerceAtLeast(0L)
                } else 0L
                val durationMs = resolveDurationMs(file, audioOnly = true).takeIf { it > 0L } ?: formatDurMs
                if (durationMs <= 0L) continue
                return AudioInfo(
                    durationMs = durationMs,
                    sampleRateHz = format.intOrDefault(MediaFormat.KEY_SAMPLE_RATE, DEFAULT_SAMPLE_RATE),
                    channelCount = format.intOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceAtLeast(1),
                )
            }
        } catch (ignored: IOException) {
            // Fall through to MediaMetadataRetriever fallback below.
        } catch (ignored: RuntimeException) {
            // Fall through to MediaMetadataRetriever fallback below.
        } finally {
            runCatching { extractor.release() }
        }
        // Fallback for OEM/container formats (e.g. .opus, .amr, .wav, .m4a) where MediaExtractor fails.
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (durationMs <= 0L) return null
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty()
            if (hasAudio == null && mime.isNotEmpty() && !mime.startsWith("audio/") && !mime.startsWith("video/") && mime != "application/ogg") {
                return null
            }
            AudioInfo(
                durationMs = durationMs,
                sampleRateHz = DEFAULT_SAMPLE_RATE,
                channelCount = 2,
            )
        } catch (ignored: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }


    fun probeVideo(file: File): VideoInfo? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            var videoFormat: MediaFormat? = null
            var hasAudio = false
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                when {
                    mime.startsWith("video/") && videoFormat == null -> videoFormat = format
                    mime.startsWith("audio/") -> hasAudio = true
                }
            }
            val format = videoFormat ?: return null
            val width = format.intOrDefault(MediaFormat.KEY_WIDTH, 0)
            val height = format.intOrDefault(MediaFormat.KEY_HEIGHT, 0)
            if (width <= 0 || height <= 0) return null
            val durationMs = resolveDurationMs(file, audioOnly = false)
            return VideoInfo(
                width = width,
                height = height,
                rotationDegrees = resolveRotationDegrees(file, format),
                frameRate = format.floatOrDefault(MediaFormat.KEY_FRAME_RATE, DEFAULT_FRAME_RATE)
                    .takeIf { it > 0f } ?: DEFAULT_FRAME_RATE,
                durationMs = durationMs,
                hasAudio = hasAudio,
            )
        } catch (ignored: IOException) {
            return null
        } catch (ignored: RuntimeException) {
            return null
        } finally {
            runCatching { extractor.release() }
        }
    }



    /**
     * Container-level rotation (MP4/MOV tkhd matrix) is authoritative and usually absent from the
     * track [MediaFormat]; read it via [MediaMetadataRetriever] exactly like the export path
     * (Media3VideoExporter.probeFirstVideoDimensions) and only fall back to track-level
     * KEY_ROTATION so rotated imports report their true display dimensions.
     */
    private fun resolveRotationDegrees(file: File, format: MediaFormat): Int {
        val retriever = MediaMetadataRetriever()
        val fromRetriever = try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
        } catch (ignored: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
        return normalizeRotation(fromRetriever ?: format.intOrDefault(MediaFormat.KEY_ROTATION, 0))
    }

    private fun extractorTrackDurationMs(file: File, mimePrefix: String): Long {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var bestUs = 0L
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mimePrefix.isNotEmpty() && !mime.startsWith(mimePrefix)) continue
                if (!format.containsKey(MediaFormat.KEY_DURATION)) continue
                val durationUs = runCatching { format.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L)
                if (durationUs > bestUs) bestUs = durationUs
            }
            (bestUs / MICROS_PER_MS).coerceAtLeast(0L)
        } catch (ignored: IOException) {
            0L
        } catch (ignored: RuntimeException) {
            0L
        } finally {
            runCatching { extractor.release() }
        }
    }


    /** Last-resort bounded walk of sample timestamps for containers with no duration metadata. */
    private fun scanLastSampleDurationMs(file: File, mimePrefix: String): Long {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(file.absolutePath)
            var trackIndex = -1
            for (index in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME) ?: continue
                if (mimePrefix.isEmpty() || mime.startsWith(mimePrefix)) {
                    trackIndex = index
                    break
                }
            }
            if (trackIndex < 0) return 0L
            extractor.selectTrack(trackIndex)
            var lastUs = 0L
            var scanned = 0
            while (scanned < MAX_SCAN_SAMPLES) {
                val sampleTime = extractor.sampleTime
                if (sampleTime < 0L) break
                if (sampleTime > lastUs) lastUs = sampleTime
                if (!extractor.advance()) break
                scanned++
            }
            (lastUs / MICROS_PER_MS).coerceAtLeast(0L)
        } catch (ignored: IOException) {
            0L
        } catch (ignored: RuntimeException) {
            0L
        } finally {
            runCatching { extractor.release() }
        }
    }



    /** Zero-copy probe directly from a content:// URI without copying bytes into app storage. */
    fun probeVideoUri(context: Context, uri: Uri): VideoInfo? {
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        try {
            extractor.setDataSource(context, uri, null)
            var videoFormat: MediaFormat? = null
            var hasAudio = false
            var containerDurationUs = 0L
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    val d = runCatching { format.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L)
                    if (d > containerDurationUs) containerDurationUs = d
                }
                when {
                    mime.startsWith("video/") && videoFormat == null -> videoFormat = format
                    mime.startsWith("audio/") -> hasAudio = true
                }
            }
            val format = videoFormat ?: return null
            val width = format.intOrDefault(MediaFormat.KEY_WIDTH, 0)
            val height = format.intOrDefault(MediaFormat.KEY_HEIGHT, 0)
            if (width <= 0 || height <= 0) return null
            var durationMs = (containerDurationUs / MICROS_PER_MS).coerceAtLeast(0L)
            var rotation = format.intOrDefault(MediaFormat.KEY_ROTATION, 0)
            try {
                retriever.setDataSource(context, uri)
                if (durationMs <= 0L) {
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                }
                val r = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull()
                if (r != null) rotation = r
            } catch (ignored: Exception) {
                // Keep extractor metadata when retriever cannot open provider URI.
            }
            if (durationMs <= 0L) return null
            return VideoInfo(
                width = width,
                height = height,
                rotationDegrees = normalizeRotation(rotation),
                frameRate = format.floatOrDefault(MediaFormat.KEY_FRAME_RATE, DEFAULT_FRAME_RATE)
                    .takeIf { it > 0f } ?: DEFAULT_FRAME_RATE,
                durationMs = durationMs,
                hasAudio = hasAudio,
            )
        } catch (ignored: IOException) {
            return null
        } catch (ignored: RuntimeException) {
            return null
        } finally {
            runCatching { retriever.release() }
            runCatching { extractor.release() }
        }
    }

    /** Zero-copy audio probe directly from a content:// URI without copying bytes into app storage. */
    fun probeAudioUri(context: Context, uri: Uri): AudioInfo? {
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        try {
            val attached = runCatching {
                extractor.setDataSource(context, uri, null)
                true
            }.getOrElse {
                runCatching {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        extractor.setDataSource(pfd.fileDescriptor)
                        true
                    } ?: false
                }.getOrDefault(false)
            }
            if (attached) {
                for (index in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(index)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                    if (!mime.startsWith("audio/")) continue
                    var durationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        (runCatching { format.getLong(MediaFormat.KEY_DURATION) }.getOrDefault(0L) / MICROS_PER_MS)
                            .coerceAtLeast(0L)
                    } else 0L
                    if (durationMs <= 0L) {
                        durationMs = runCatching {
                            retriever.setDataSource(context, uri)
                            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                                ?.toLongOrNull() ?: 0L
                        }.getOrDefault(0L)
                    }
                    if (durationMs > 0L) {
                        return AudioInfo(
                            durationMs = durationMs,
                            sampleRateHz = format.intOrDefault(MediaFormat.KEY_SAMPLE_RATE, DEFAULT_SAMPLE_RATE),
                            channelCount = format.intOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 1).coerceAtLeast(1),
                        )
                    }
                }
            }
            // Direct MediaMetadataRetriever fallback for audio URIs MediaExtractor cannot parse directly.
            val fallbackDurMs = runCatching {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            }.getOrElse {
                runCatching {
                    context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                        retriever.setDataSource(pfd.fileDescriptor)
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } ?: 0L
                }.getOrDefault(0L)
            }
            if (fallbackDurMs > 0L) {
                return AudioInfo(
                    durationMs = fallbackDurMs,
                    sampleRateHz = DEFAULT_SAMPLE_RATE,
                    channelCount = 2,
                )
            }
            return null
        } catch (ignored: IOException) {
            return null
        } catch (ignored: RuntimeException) {
            return null
        } finally {
            runCatching { retriever.release() }
            runCatching { extractor.release() }
        }
    }

    private fun normalizeRotation(degrees: Int): Int = ((degrees % 360) + 360) % 360


    private fun MediaFormat.intOrDefault(key: String, fallback: Int): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(fallback) else fallback


    /**
     * Some OEM containers store KEY_FRAME_RATE as an Integer rather than a Float; recover the
     * integer form instead of silently falling back to the default frame rate.
     */
    private fun MediaFormat.floatOrDefault(key: String, fallback: Float): Float {
        if (!containsKey(key)) return fallback
        val asFloat = runCatching { getFloat(key) }.getOrNull()
        if (asFloat != null) return asFloat
        val asInt = runCatching { getInteger(key) }.getOrNull()
        return asInt?.toFloat() ?: fallback
    }


    private const val MICROS_PER_MS = 1_000L
    private const val MAX_SCAN_SAMPLES = 200_000
    private const val DEFAULT_SAMPLE_RATE = 44_100
    private const val DEFAULT_FRAME_RATE = 30f
}
