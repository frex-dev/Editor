package com.projectmediapro.app.data.export

import com.projectmediapro.core.model.CanvasAspect
import com.projectmediapro.core.model.ExportBitrate
import com.projectmediapro.core.model.ExportCodec
import com.projectmediapro.core.model.ExportFrameRate
import com.projectmediapro.core.model.ExportQuality
import com.projectmediapro.core.model.Project
import com.projectmediapro.core.model.timelineDurationMs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure-JVM export output specification computed from [Project] settings and optional source
 * video dimensions. Guarantees hardware-encoder-safe even dimensions (multiple of 2) across
 * every aspect ratio, preserving portrait/landscape orientation for [CanvasAspect.ORIGINAL].
 */
data class ExportSpec(
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val enforceFrameRate: Boolean,
    val videoBitrateBps: Int,
    val primaryVideoMimeType: String,
    val fallbackVideoMimeType: String,
    val audioMimeType: String = MIME_AAC,
) {
    companion object {
        const val MIME_H264 = "video/avc"
        const val MIME_HEVC = "video/hevc"
        const val MIME_VP9 = "video/x-vnd.on2.vp9"
        const val MIME_AV1 = "video/av01"
        const val MIME_AAC = "audio/mp4a-latm"
    }
}

object ExportResolutionPlanner {

    const val ESTIMATED_AUDIO_BITRATE_BPS: Int = 192_000
    const val MIN_EXPORT_HEADROOM_BYTES: Long = 128L * 1024L * 1024L
    private const val CONTAINER_OVERHEAD_MULTIPLIER: Double = 1.08
    private const val MAX_ESTIMATED_BYTES: Long = Long.MAX_VALUE / 4L

    fun plan(
        project: Project,
        sourceWidth: Int? = null,
        sourceHeight: Int? = null,
    ): ExportSpec {
        val shortEdge = when (project.exportQuality) {
            ExportQuality.SD_360P -> 360
            ExportQuality.SD_480P -> 480
            ExportQuality.HD_720P -> 720
            ExportQuality.FULL_HD_1080P -> 1080
            ExportQuality.QHD_1440P -> 1440
            ExportQuality.UHD_4K -> 2160
            ExportQuality.CUSTOM -> minOf(
                project.customExportWidth.coerceIn(320, 3840),
                project.customExportHeight.coerceIn(320, 3840),
            )
        }
        val (rawW, rawH) = if (project.exportQuality == ExportQuality.CUSTOM) {
            project.customExportWidth.coerceIn(320, 3840) to project.customExportHeight.coerceIn(320, 3840)
        } else {
            when (project.canvasAspect) {
                CanvasAspect.ORIGINAL -> resolveOriginalDimensions(shortEdge, sourceWidth, sourceHeight)
                CanvasAspect.RATIO_16_9 -> (shortEdge * 16 / 9) to shortEdge
                CanvasAspect.RATIO_9_16 -> shortEdge to (shortEdge * 16 / 9)
                CanvasAspect.RATIO_1_1 -> shortEdge to shortEdge
                CanvasAspect.RATIO_4_5 -> shortEdge to (shortEdge * 5 / 4)
                CanvasAspect.RATIO_5_4 -> (shortEdge * 5 / 4) to shortEdge
                CanvasAspect.RATIO_3_4 -> shortEdge to (shortEdge * 4 / 3)
                CanvasAspect.RATIO_4_3 -> (shortEdge * 4 / 3) to shortEdge
                CanvasAspect.RATIO_21_9 -> (shortEdge * 21 / 9) to shortEdge
                CanvasAspect.CUSTOM -> {
                    val cw = project.customAspectWidth.coerceAtLeast(1)
                    val ch = project.customAspectHeight.coerceAtLeast(1)
                    val ratio = cw.toDouble() / ch.toDouble()
                    if (cw >= ch) {
                        (shortEdge * ratio).roundToInt() to shortEdge
                    } else {
                        shortEdge to (shortEdge / ratio).roundToInt()
                    }
                }
            }
        }
        val maxDim = maxOf(rawW, rawH)
        val minDim = minOf(rawW, rawH)
        val (scaledW, scaledH) = when {
            maxDim > 3840 -> {
                val scale = 3840.0 / maxDim.toDouble()
                (rawW * scale).roundToInt() to (rawH * scale).roundToInt()
            }
            minDim in 1..319 -> {
                val scale = 320.0 / minDim.toDouble()
                (rawW * scale).roundToInt() to (rawH * scale).roundToInt()
            }
            else -> rawW to rawH
        }
        val width = alignEven(scaledW.coerceIn(320, 3840))
        val height = alignEven(scaledH.coerceIn(320, 3840))

        val enforceFps = project.exportFrameRate != ExportFrameRate.AUTO
        val fps = when (project.exportFrameRate) {
            ExportFrameRate.AUTO, ExportFrameRate.FPS_30 -> 30
            ExportFrameRate.FPS_60 -> 60
            ExportFrameRate.FPS_90 -> 90
            ExportFrameRate.FPS_120 -> 120
            ExportFrameRate.FPS_144 -> 144
        }

        val baseBps = when (project.exportQuality) {
            ExportQuality.SD_360P -> 1_500_000
            ExportQuality.SD_480P -> 2_200_000
            // 2_758_621 * 1.45 (60fps) = 4_000_000 bps (4.0 Mbps default at 720p 60fps Medium)
            ExportQuality.HD_720P -> 2_758_621
            ExportQuality.FULL_HD_1080P -> 10_000_000
            ExportQuality.QHD_1440P -> 18_000_000
            ExportQuality.UHD_4K -> 32_000_000
            ExportQuality.CUSTOM -> {
                val pixels = width.toLong() * height.toLong()
                when {
                    pixels <= 640L * 480L -> 3_000_000
                    pixels <= 1280L * 720L -> 5_000_000
                    pixels <= 1920L * 1080L -> 10_000_000
                    pixels <= 2560L * 1440L -> 18_000_000
                    else -> 32_000_000
                }
            }
        }
        val fpsMultiplier = when {
            fps >= 120 -> 2.1f
            fps >= 90 -> 1.75f
            fps >= 60 -> 1.45f
            else -> 1.0f
        }
        val bitrateMultiplier = when (project.exportBitrate) {
            ExportBitrate.FAST_SMALL -> 0.65f
            ExportBitrate.STANDARD -> 1.0f
            ExportBitrate.HIGH -> 1.5f
        }
        val codecEfficiency = when (project.exportCodec) {
            ExportCodec.H264 -> 1.0f
            ExportCodec.HEVC -> 0.78f
            ExportCodec.VP9 -> 0.75f
            ExportCodec.AV1 -> 0.68f
        }
        val bitrateBps = if (project.customVideoBitrateMbps > 0.1f) {
            (project.customVideoBitrateMbps * 1_000_000f)
                .roundToInt()
                .coerceIn(1_000_000, 80_000_000)
        } else {
            (baseBps * fpsMultiplier * bitrateMultiplier * codecEfficiency)
                .roundToInt()
                .coerceIn(1_000_000, 80_000_000)
        }

        val primaryMime = when (project.exportCodec) {
            ExportCodec.H264 -> ExportSpec.MIME_H264
            ExportCodec.HEVC -> ExportSpec.MIME_HEVC
            ExportCodec.VP9 -> ExportSpec.MIME_VP9
            ExportCodec.AV1 -> ExportSpec.MIME_AV1
        }

        return ExportSpec(
            width = width,
            height = height,
            frameRate = fps,
            enforceFrameRate = enforceFps,
            videoBitrateBps = bitrateBps,
            primaryVideoMimeType = primaryMime,
            fallbackVideoMimeType = ExportSpec.MIME_H264,
        )
    }

    /** Returns the computed preset video bitrate in Mbps (ignoring any custom override). */
    fun presetBitrateMbps(project: Project): Float {
        val spec = plan(project.copy(customVideoBitrateMbps = 0f))
        return (spec.videoBitrateBps / 1_000_000f).coerceIn(1f, 50f)
    }

    /**
     * Estimates final MP4 size from planned video bitrate + stereo AAC audio + 8% MP4 muxer/VBR
     * overhead so pre-flight checks catch storage exhaustion before spending minutes encoding.
     */
    fun estimateOutputBytes(
        spec: ExportSpec,
        durationMs: Long,
        audioBitrateBps: Int = ESTIMATED_AUDIO_BITRATE_BPS,
    ): Long {
        if (durationMs <= 0L) return 0L
        val totalBitsPerSecond = spec.videoBitrateBps.toLong().coerceAtLeast(0L) +
            audioBitrateBps.toLong().coerceAtLeast(0L)
        val seconds = durationMs.toDouble() / 1_000.0
        val estimated = (seconds * totalBitsPerSecond.toDouble() / 8.0) * CONTAINER_OVERHEAD_MULTIPLIER
        if (!estimated.isFinite() || estimated <= 0.0) return 0L
        return if (estimated >= MAX_ESTIMATED_BYTES.toDouble()) {
            MAX_ESTIMATED_BYTES
        } else {
            estimated.roundToLong().coerceAtLeast(0L)
        }
    }

    /**
     * Required free bytes before starting an export. When [samePartitionSave] is true (internal
     * cache + Gallery/MediaStore share `/data`), accounts for 2x the estimated output size while
     * the finished cache MP4 is copied to the final destination, plus [MIN_EXPORT_HEADROOM_BYTES].
     */
    fun requiredExportBytes(
        project: Project,
        durationMs: Long = project.timelineDurationMs(),
        samePartitionSave: Boolean = true,
    ): Long {
        val estimated = estimateOutputBytes(plan(project), durationMs)
        val workingBytes = if (samePartitionSave) estimated * 2L else estimated
        return if (workingBytes > Long.MAX_VALUE - MIN_EXPORT_HEADROOM_BYTES) {
            Long.MAX_VALUE
        } else {
            workingBytes + MIN_EXPORT_HEADROOM_BYTES
        }
    }

    private fun resolveOriginalDimensions(
        shortEdge: Int,
        sourceWidth: Int?,
        sourceHeight: Int?,
    ): Pair<Int, Int> {
        if (sourceWidth == null || sourceHeight == null || sourceWidth <= 0 || sourceHeight <= 0) {
            return (shortEdge * 16 / 9) to shortEdge
        }
        val ratio = sourceWidth.toDouble() / sourceHeight.toDouble()
        return if (sourceWidth >= sourceHeight) {
            (shortEdge * ratio).roundToInt() to shortEdge
        } else {
            shortEdge to (shortEdge / ratio).roundToInt()
        }
    }

    fun formatEstimatedSize(bytes: Long): String {
        if (bytes <= 0L) return "0.0 MB"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(java.util.Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(java.util.Locale.US, "%.1f MB", mb)
            else -> String.format(java.util.Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        }
    }

    fun fpsCapabilityNote(fps: Int): String = when {
        fps >= 120 -> "High-refresh (${fps}fps) — device encoder dependent"
        fps >= 90 -> "Smooth (${fps}fps) — device encoder dependent"
        fps >= 60 -> "Standard high motion (${fps}fps)"
        else -> "Standard (${fps}fps)"
    }

    private fun alignEven(value: Int): Int {
        val aligned = value and 1.inv()
        return aligned.coerceAtLeast(2)
    }
}
