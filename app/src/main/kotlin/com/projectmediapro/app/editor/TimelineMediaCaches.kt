package com.projectmediapro.app.editor

import android.graphics.Bitmap
import android.net.Uri
import android.content.Context
import android.graphics.BitmapFactory
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/**
 * Pure, unit-testable math for tiling filmstrip thumbnails across a trimmed clip.
 */
object TimelineFilmstripMath {
    /**
     * Returns source timestamps (in ms) for [slotCount] evenly-spaced filmstrip frames
     * across `[trimStartMs, trimEndMs]`. Quantizes to [quantizeMs] so minor zoom tweaks
     * reuse cached bitmaps instead of triggering redundant decodes.
     */
    fun computeSampleTimesMs(
        trimStartMs: Long,
        trimEndMs: Long,
        slotCount: Int,
        isStillImage: Boolean,
        quantizeMs: Long = 500L,
    ): List<Long> {
        val safeCount = slotCount.coerceIn(1, 24)
        if (isStillImage) {
            return List(safeCount) { 0L }
        }
        val start = trimStartMs.coerceAtLeast(0L)
        val end = trimEndMs.coerceAtLeast(start + 1L)
        val span = end - start
        val q = quantizeMs.coerceAtLeast(1L)
        return List(safeCount) { idx ->
            val fraction = (idx + 0.5f) / safeCount.toFloat()
            val raw = start + (span * fraction).toLong()
            val bucketed = ((raw + q / 2L) / q) * q
            bucketed.coerceIn(start, end)
        }
    }

    /**
     * Computes how many thumbnail tiles fit cleanly inside a clip of [clipWidthPx]
     * with target tile width [tileWidthPx].
     */
    fun computeSlotCount(clipWidthPx: Float, tileWidthPx: Float, maxSlots: Int = 24): Int {
        if (!clipWidthPx.isFinite() || clipWidthPx <= 0f || !tileWidthPx.isFinite() || tileWidthPx <= 0f) {
            return 1
        }
        return ceil(clipWidthPx / tileWidthPx).toInt().coerceIn(1, maxSlots.coerceAtLeast(1))
    }
}

/**
 * Pure, unit-testable math for mapping a full-file waveform peak array onto a trimmed clip.
 */
object TimelineWaveformMath {
    /**
     * Resamples the trimmed `[trimStartMs, trimEndMs]` range of [fullPeaks] (covering `[0, sourceDurationMs]`)
     * into [targetBars] normalized amplitudes in `0f..1f`.
     */
    fun sliceAndResample(
        fullPeaks: FloatArray,
        sourceDurationMs: Long,
        trimStartMs: Long,
        trimEndMs: Long,
        targetBars: Int,
    ): FloatArray {
        val count = targetBars.coerceIn(0, 240)
        if (count == 0 || fullPeaks.isEmpty()) return FloatArray(0)
        val srcDur = sourceDurationMs.coerceAtLeast(1L).toFloat()
        val startFrac = (trimStartMs.coerceAtLeast(0L).toFloat() / srcDur).coerceIn(0f, 0.999f)
        val endFrac = (if (trimEndMs > trimStartMs) trimEndMs.toFloat() / srcDur else 1f)
            .coerceIn(startFrac + 0.001f, 1f)

        val n = fullPeaks.size
        val out = FloatArray(count)
        for (i in 0 until count) {
            val f0 = startFrac + (endFrac - startFrac) * (i.toFloat() / count.toFloat())
            val f1 = startFrac + (endFrac - startFrac) * ((i + 1).toFloat() / count.toFloat())
            val i0 = (f0 * n).toInt().coerceIn(0, n - 1)
            val i1 = (f1 * n).toInt().coerceIn(i0 + 1, n)
            var peak = 0f
            for (j in i0 until i1) {
                val v = fullPeaks[j]
                if (v > peak) peak = v
            }
            out[i] = peak.coerceIn(0f, 1f)
        }
        return out
    }
}

/**
 * Bounded, memory-safe LRU caches for timeline video/image filmstrip thumbnails and audio
 * waveform peaks.
 *
 * - Runs all decoding strictly on [Dispatchers.IO].
 * - Limits concurrent decoders via a small [Semaphore] so mid-range devices stay smooth.
 * - Uses small `RGB_565` bitmaps for video thumbnails to keep memory footprint tiny.
 * - Always releases [MediaMetadataRetriever], [MediaExtractor], and [MediaCodec] in `finally`.
 * - Exposes [clearAll] for host memory-trim registration.
 */
object TimelineMediaCaches {
    private const val THUMB_WIDTH_PX = 256
    private const val THUMB_HEIGHT_PX = 144
    private const val MAX_THUMB_CACHE_ENTRIES = 160
    private const val MAX_WAVEFORM_CACHE_ENTRIES = 64
    private const val WAVEFORM_BUCKETS = 96
    private const val MAX_DECODE_BUFFERS = 900

    private val decodeSemaphore = Semaphore(permits = 2)

    private val thumbnailCache = object : LruCache<String, ImageBitmap>(MAX_THUMB_CACHE_ENTRIES) {}
    private val waveformCache = object : LruCache<String, FloatArray>(MAX_WAVEFORM_CACHE_ENTRIES) {}
    private val missingWaveformPaths = mutableSetOf<String>()

    fun clearAll() {
        synchronized(thumbnailCache) {
            thumbnailCache.evictAll()
        }
        synchronized(waveformCache) {
            waveformCache.evictAll()
            missingWaveformPaths.clear()
        }
    }

    fun getCachedThumbnail(filePath: String, timeMs: Long): ImageBitmap? {
        val key = thumbKey(filePath, timeMs)
        return synchronized(thumbnailCache) { thumbnailCache.get(key) }
    }

    fun getCachedWaveform(filePath: String): FloatArray? {
        return synchronized(waveformCache) { waveformCache.get(filePath) }
    }

    /**
     * Loads a batch of filmstrip thumbnails for one clip using a single [MediaMetadataRetriever]
     * instance on [Dispatchers.IO]. Returns a map from requested timestamp ms to [ImageBitmap].
     */
    suspend fun loadThumbnails(
        filePath: String,
        sampleTimesMs: List<Long>,
        isStillImage: Boolean,
        context: Context? = null,
    ): Map<Long, ImageBitmap> {
        if (filePath.isBlank() || sampleTimesMs.isEmpty()) return emptyMap()
        val uniqueTimes = sampleTimesMs.distinct()
        val result = LinkedHashMap<Long, ImageBitmap>(uniqueTimes.size)
        val missing = ArrayList<Long>()

        for (t in uniqueTimes) {
            val cached = getCachedThumbnail(filePath, t)
            if (cached != null) {
                result[t] = cached
            } else {
                missing.add(t)
            }
        }
        if (missing.isEmpty()) return result

        val decoded = withContext(Dispatchers.IO) {
            decodeSemaphore.withPermit {
                val isContentUri = filePath.startsWith("content://", ignoreCase = true)
                if (!isContentUri) {
                    val file = File(filePath)
                    if (!file.isFile || file.length() <= 0L) return@withPermit emptyMap()
                }
                if (isStillImage) {
                    val bmp = decodeScaledStillImage(filePath, context) ?: return@withPermit emptyMap()
                    val img = bmp.asImageBitmap()
                    mapOf(0L to img)
                } else {
                    decodeVideoThumbnails(filePath, missing, context)
                }
            }
        }

        synchronized(thumbnailCache) {
            for ((timeMs, img) in decoded) {
                thumbnailCache.put(thumbKey(filePath, timeMs), img)
                result[timeMs] = img
            }
        }
        // Still images share the single 0L cache entry for every slot.
        if (isStillImage) {
            val img = decoded[0L] ?: getCachedThumbnail(filePath, 0L)
            if (img != null) {
                for (t in uniqueTimes) {
                    result[t] = img
                }
            }
        }
        return result
    }

    /**
     * Computes or returns cached normalized peak amplitudes (`0f..1f`) for [filePath].
     * Never throws; returns an empty array if the file has no audio track or fails decoding.
     */
    suspend fun loadWaveformPeaks(filePath: String, context: Context? = null): FloatArray {
        if (filePath.isBlank()) return FloatArray(0)
        synchronized(waveformCache) {
            waveformCache.get(filePath)?.let { return it }
            if (filePath in missingWaveformPaths) return FloatArray(0)
        }
        val peaks = withContext(Dispatchers.IO) {
            decodeSemaphore.withPermit {
                val isContentUri = filePath.startsWith("content://", ignoreCase = true)
                if (!isContentUri) {
                    val file = File(filePath)
                    if (!file.isFile || file.length() <= 0L) return@withPermit FloatArray(0)
                }
                extractWaveformPeaks(filePath, WAVEFORM_BUCKETS, context)
            }
        }
        synchronized(waveformCache) {
            if (peaks.isEmpty()) {
                if (missingWaveformPaths.size > MAX_WAVEFORM_CACHE_ENTRIES * 2) {
                    missingWaveformPaths.clear()
                }
                missingWaveformPaths.add(filePath)
            } else {
                waveformCache.put(filePath, peaks)
            }
        }
        return peaks
    }

    private fun thumbKey(filePath: String, timeMs: Long): String = "$filePath@$timeMs"

    private fun decodeScaledStillImage(filePath: String, context: Context?): Bitmap? {
        return runCatching {
            val isContentUri = filePath.startsWith("content://", ignoreCase = true)
            val uri = if (isContentUri) Uri.parse(filePath) else null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (isContentUri && context != null && uri != null) {
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
            } else {
                BitmapFactory.decodeFile(filePath, bounds)
            }
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            var inSample = 1
            while (w / (inSample * 2) >= THUMB_WIDTH_PX && h / (inSample * 2) >= THUMB_HEIGHT_PX) {
                inSample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = inSample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = if (isContentUri && context != null && uri != null) {
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            } else {
                BitmapFactory.decodeFile(filePath, opts)
            } ?: return null
            if (decoded.width > THUMB_WIDTH_PX * 2 || decoded.height > THUMB_HEIGHT_PX * 2) {
                val scaled = Bitmap.createScaledBitmap(decoded, THUMB_WIDTH_PX, THUMB_HEIGHT_PX, true)
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        }.getOrNull()
    }

    private fun decodeVideoThumbnails(filePath: String, timesMs: List<Long>, context: Context?): Map<Long, ImageBitmap> {
        val out = LinkedHashMap<Long, ImageBitmap>(timesMs.size)
        val retriever = MediaMetadataRetriever()
        try {
            if (filePath.startsWith("content://", ignoreCase = true) && context != null) {
                retriever.setDataSource(context, Uri.parse(filePath))
            } else {
                retriever.setDataSource(filePath)
            }
            for (timeMs in timesMs) {
                val timeUs = timeMs.coerceAtLeast(0L) * 1_000L
                val raw: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    runCatching {
                        retriever.getScaledFrameAtTime(
                            timeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            THUMB_WIDTH_PX,
                            THUMB_HEIGHT_PX,
                        )
                    }.getOrNull()
                } else {
                    runCatching {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }.getOrNull()
                }
                if (raw != null) {
                    val compact = if (raw.width > THUMB_WIDTH_PX * 2 || raw.height > THUMB_HEIGHT_PX * 2) {
                        val s = Bitmap.createScaledBitmap(raw, THUMB_WIDTH_PX, THUMB_HEIGHT_PX, true)
                        if (s !== raw) raw.recycle()
                        s
                    } else {
                        raw
                    }
                    val rgb565 = if (compact.config != Bitmap.Config.RGB_565) {
                        val converted = compact.copy(Bitmap.Config.RGB_565, false)
                        if (converted != null) {
                            compact.recycle()
                            converted
                        } else {
                            compact
                        }
                    } else {
                        compact
                    }
                    out[timeMs] = rgb565.asImageBitmap()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            // Return whatever thumbnails were decoded before failure.
        } finally {
            runCatching { retriever.release() }
        }
        return out
    }

    private fun extractWaveformPeaks(filePath: String, bucketCount: Int, context: Context?): FloatArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (filePath.startsWith("content://", ignoreCase = true) && context != null) {
                extractor.setDataSource(context, Uri.parse(filePath), null)
            } else {
                extractor.setDataSource(filePath)
            }
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return FloatArray(0)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1_000L)
            } else {
                0L
            }
            if (durationUs <= 0L) return FloatArray(0)

            extractor.selectTrack(audioTrackIndex)
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val buckets = FloatArray(bucketCount)
            val bufferInfo = MediaCodec.BufferInfo()
            val stepUs = max(1L, durationUs / bucketCount.toLong())
            var nextSeekUs = 0L
            var decodeIterations = 0
            var inputDone = false
            var outputDone = false
            var channels = 1
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            // For long files, seek-sample across buckets instead of decoding every frame.
            val useSeekSampling = durationUs > 15_000_000L

            while (!outputDone && decodeIterations < MAX_DECODE_BUFFERS) {
                decodeIterations++
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(5_000L)
                    if (inIndex >= 0) {
                        val inBuf = codec.getInputBuffer(inIndex)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIndex, 0, sampleSize, ptsUs, 0)
                                if (useSeekSampling && ptsUs >= nextSeekUs) {
                                    nextSeekUs = ptsUs + stepUs
                                    if (nextSeekUs < durationUs) {
                                        extractor.seekTo(nextSeekUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                                    } else {
                                        inputDone = true
                                    }
                                } else {
                                    extractor.advance()
                                }
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(bufferInfo, 5_000L)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        channels = if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        } else {
                            1
                        }
                        pcmEncoding = if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else {
                            AudioFormat.ENCODING_PCM_16BIT
                        }
                    }
                    outIndex >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIndex)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val bucketIdx = ((bufferInfo.presentationTimeUs.toDouble() / durationUs.toDouble()) * bucketCount)
                                .toInt()
                                .coerceIn(0, bucketCount - 1)
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val peak = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                val fb = outBuf.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                                var p = 0f
                                val stride = max(1, channels * 2)
                                var idx = 0
                                val rem = fb.remaining()
                                while (idx < rem) {
                                    val v = abs(fb.get(idx))
                                    if (v > p) p = v
                                    idx += stride
                                }
                                p.coerceIn(0f, 1f)
                            } else {
                                val sb = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                                var p = 0
                                val stride = max(1, channels * 2)
                                var idx = 0
                                val rem = sb.remaining()
                                while (idx < rem) {
                                    val v = abs(sb.get(idx).toInt())
                                    if (v > p) p = v
                                    idx += stride
                                }
                                (p / 32768f).coerceIn(0f, 1f)
                            }
                            if (peak > buckets[bucketIdx]) {
                                buckets[bucketIdx] = peak
                            }
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            // Fill sparse seek-sampled gaps linearly so waveform bars look continuous.
            val maxPeak = buckets.maxOrNull() ?: 0f
            if (maxPeak <= 0.001f) return FloatArray(0)
            var lastNonZero = -1
            for (i in buckets.indices) {
                if (buckets[i] > 0.001f) {
                    if (lastNonZero >= 0 && i - lastNonZero > 1) {
                        val a = buckets[lastNonZero]
                        val b = buckets[i]
                        for (k in (lastNonZero + 1) until i) {
                            val t = (k - lastNonZero).toFloat() / (i - lastNonZero).toFloat()
                            buckets[k] = a + (b - a) * t
                        }
                    }
                    lastNonZero = i
                }
            }
            // Normalize gently to make quiet speech/voiceovers visually readable.
            val norm = maxPeak.coerceAtLeast(0.15f)
            for (i in buckets.indices) {
                buckets[i] = (buckets[i] / norm).coerceIn(0.06f, 1f)
            }
            return buckets
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            return FloatArray(0)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }
}
