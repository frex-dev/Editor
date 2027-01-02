package com.projectmediapro.app.data.export

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import com.projectmediapro.app.diagnostics.FloraAppLogger

/**
 * Standard resolution tier capability reported by a detected hardware video encoder.
 *
 * Read-only diagnostic capability record: never alters export pipeline selection or fallback.
 */
data class ResolutionCapability(
    val label: String,
    val width: Int,
    val height: Int,
    val maxFrameRate: Int,
) {
    val isSupported: Boolean
        get() = maxFrameRate > 0
}

/**
 * Read-only capability summary for a single detected hardware video encoder.
 */
data class HardwareCodecInfo(
    val codecName: String,
    val mimeType: String,
    val isHardwareAccelerated: Boolean,
    val minWidth: Int,
    val maxWidth: Int,
    val minHeight: Int,
    val maxHeight: Int,
    val minFrameRate: Int,
    val maxFrameRate: Int,
    val supportedResolutions: List<ResolutionCapability> = emptyList(),
) {
    /**
     * Returns true when this encoder reports support for [width]x[height] at [frameRate] fps
     * (in either landscape or portrait orientation).
     */
    fun supports(width: Int, height: Int, frameRate: Int): Boolean {
        if (width <= 0 || height <= 0 || frameRate <= 0) return false
        if (frameRate > maxFrameRate || frameRate < minFrameRate) return false
        val fitsDirect = width in minWidth..maxWidth && height in minHeight..maxHeight
        val fitsRotated = height in minWidth..maxWidth && width in minHeight..maxHeight
        if (!fitsDirect && !fitsRotated) return false
        val longEdge = maxOf(width, height)
        val shortEdge = minOf(width, height)
        val tierMatch = supportedResolutions.firstOrNull { tier ->
            maxOf(tier.width, tier.height) >= longEdge && minOf(tier.width, tier.height) >= shortEdge
        }
        return tierMatch == null || tierMatch.maxFrameRate >= frameRate
    }

    /** Highest standard resolution tier supported by this encoder, if any. */
    val highestSupportedResolution: ResolutionCapability?
        get() = supportedResolutions
            .filter { it.isSupported }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }
}

/**
 * Aggregated read-only hardware video encoder capability report for H.264 and HEVC.
 */
data class HardwareEncoderReport(
    val h264Encoders: List<HardwareCodecInfo> = emptyList(),
    val hevcEncoders: List<HardwareCodecInfo> = emptyList(),
    val detectionFailed: Boolean = false,
    val failureReason: String? = null,
) {
    val supportsHardwareH264: Boolean
        get() = h264Encoders.isNotEmpty()

    val supportsHardwareHevc: Boolean
        get() = hevcEncoders.isNotEmpty()

    val allEncoders: List<HardwareCodecInfo>
        get() = h264Encoders + hevcEncoders

    val preferredH264: HardwareCodecInfo?
        get() = HardwareEncoderCapabilities.selectPreferredEncoder(h264Encoders)

    val preferredHevc: HardwareCodecInfo?
        get() = HardwareEncoderCapabilities.selectPreferredEncoder(hevcEncoders)

    fun supports(mimeType: String, width: Int, height: Int, frameRate: Int): Boolean {
        val candidates = when (mimeType.lowercase()) {
            ExportSpec.MIME_H264 -> h264Encoders
            ExportSpec.MIME_HEVC -> hevcEncoders
            else -> emptyList()
        }
        return candidates.any { it.supports(width, height, frameRate) }
    }

    fun formatSummary(): String {
        if (detectionFailed) {
            return "Hardware encoder detection unavailable (${failureReason ?: "unknown error"})"
        }
        val h264Summary = preferredH264?.let {
            val top = it.highestSupportedResolution?.let { r -> "${r.label}@${r.maxFrameRate}fps" }
                ?: "${it.maxWidth}x${it.maxHeight}@${it.maxFrameRate}fps"
            "H.264=${it.codecName}($top)"
        } ?: "H.264=none"
        val hevcSummary = preferredHevc?.let {
            val top = it.highestSupportedResolution?.let { r -> "${r.label}@${r.maxFrameRate}fps" }
                ?: "${it.maxWidth}x${it.maxHeight}@${it.maxFrameRate}fps"
            "HEVC=${it.codecName}($top)"
        } ?: "HEVC=none"
        return "$h264Summary | $hevcSummary"
    }
}

/**
 * Read-only hardware video encoder capability detector for Flora.
 *
 * Inspects Android's [MediaCodecList] for hardware-accelerated H.264 (`video/avc`) and HEVC
 * (`video/hevc`) video encoders, reports supported resolutions and frame rates, caches results
 * in memory, and handles unsupported devices or codec-query failures safely without throwing.
 *
 * Strictly read-only: does not modify export pipeline selection or the three-pass fallback system.
 */
object HardwareEncoderCapabilities {

    private data class StandardTier(val label: String, val width: Int, val height: Int)

    private val STANDARD_TIERS = listOf(
        StandardTier("360p", 640, 360),
        StandardTier("480p", 854, 480),
        StandardTier("720p", 1280, 720),
        StandardTier("1080p", 1920, 1080),
        StandardTier("1440p", 2560, 1440),
        StandardTier("2160p", 3840, 2160),
    )

    private val SOFTWARE_PREFIXES = listOf(
        "omx.google.",
        "c2.android.",
        "omx.ffmpeg.",
        "omx.sec.avc.sw",
        "omx.sec.hevc.sw",
        "omx.mtk.video.encoder.sw",
        "c2.ffmpeg.",
    )

    private val cacheLock = Any()

    @Volatile
    private var cachedReport: HardwareEncoderReport? = null

    /**
     * Returns the cached [HardwareEncoderReport], running read-only detection once on first access
     * (or re-probing when [forceRefresh] is true). Never throws.
     */
    fun detect(forceRefresh: Boolean = false): HardwareEncoderReport {
        if (!forceRefresh) {
            cachedReport?.let { return it }
        }
        return synchronized(cacheLock) {
            if (!forceRefresh) {
                cachedReport?.let { return@synchronized it }
            }
            val report = probeSystemEncoders()
            cachedReport = report
            report
        }
    }

    /** Clears the in-memory detection cache (useful for diagnostics or unit tests). */
    fun clearCache() {
        synchronized(cacheLock) {
            cachedReport = null
        }
    }

    /**
     * Pure JVM helper that allows unit tests to inject a custom probe while exercising the exact
     * caching and safe-failure contract used by [detect].
     */
    internal fun detectWithProvider(
        forceRefresh: Boolean = false,
        provider: () -> HardwareEncoderReport,
    ): HardwareEncoderReport {
        if (!forceRefresh) {
            cachedReport?.let { return it }
        }
        return synchronized(cacheLock) {
            if (!forceRefresh) {
                cachedReport?.let { return@synchronized it }
            }
            val report = try {
                provider()
            } catch (err: Throwable) {
                HardwareEncoderReport(
                    detectionFailed = true,
                    failureReason = err.message?.takeIf { it.isNotBlank() } ?: err.javaClass.simpleName,
                )
            }
            cachedReport = report
            report
        }
    }

    /**
     * Name-based hardware acceleration heuristic used on Android 8–9 (API 26–28) where
     * `MediaCodecInfo.isHardwareAccelerated()` is unavailable.
     */
    internal fun isHardwareEncoderName(codecName: String): Boolean {
        val lower = codecName.trim().lowercase()
        if (lower.isEmpty()) return false
        if (SOFTWARE_PREFIXES.any { lower.startsWith(it) }) return false
        if (lower.contains(".sw.") || lower.endsWith(".sw") || lower.contains("software")) return false
        return true
    }

    /** Selects the most capable encoder from [encoders] by max resolution pixels then max frame rate. */
    internal fun selectPreferredEncoder(encoders: List<HardwareCodecInfo>): HardwareCodecInfo? =
        encoders.maxWithOrNull(
            compareBy<HardwareCodecInfo>(
                { it.highestSupportedResolution?.let { r -> r.width.toLong() * r.height.toLong() } ?: 0L },
                { it.maxWidth.toLong() * it.maxHeight.toLong() },
                { it.maxFrameRate },
            ),
        )

    /** Builds a [HardwareEncoderReport] from a raw list of discovered [HardwareCodecInfo] entries. */
    internal fun buildReport(codecs: List<HardwareCodecInfo>): HardwareEncoderReport {
        val hardwareOnly = codecs
            .filter { it.isHardwareAccelerated }
            .distinctBy { "${it.mimeType.lowercase()}::${it.codecName.lowercase()}" }
        val h264 = hardwareOnly.filter { it.mimeType.equals(ExportSpec.MIME_H264, ignoreCase = true) }
        val hevc = hardwareOnly.filter { it.mimeType.equals(ExportSpec.MIME_HEVC, ignoreCase = true) }
        return HardwareEncoderReport(
            h264Encoders = h264,
            hevcEncoders = hevc,
            detectionFailed = false,
            failureReason = null,
        )
    }

    private fun probeSystemEncoders(): HardwareEncoderReport {
        val codecInfos = try {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        } catch (err: Throwable) {
            val reason = err.message?.takeIf { it.isNotBlank() } ?: err.javaClass.simpleName
            runCatching {
                FloraAppLogger.logWarn("HwEncoder", "MediaCodecList query failed: $reason")
            }
            return HardwareEncoderReport(
                detectionFailed = true,
                failureReason = reason,
            )
        }

        val discovered = ArrayList<HardwareCodecInfo>(4)
        for (info in codecInfos) {
            if (!info.isEncoder) continue
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && info.isAlias) continue
            val isHardware = isHardwareAccelerated(info)
            if (!isHardware) continue

            val supportedTypes = runCatching { info.supportedTypes }.getOrNull() ?: continue
            for (mime in supportedTypes) {
                val targetMime = when {
                    mime.equals(ExportSpec.MIME_H264, ignoreCase = true) -> ExportSpec.MIME_H264
                    mime.equals(ExportSpec.MIME_HEVC, ignoreCase = true) -> ExportSpec.MIME_HEVC
                    else -> continue
                }
                val codecRecord = inspectCodecCapabilities(info, targetMime, isHardware) ?: continue
                discovered.add(codecRecord)
            }
        }
        return buildReport(discovered)
    }

    private fun isHardwareAccelerated(info: MediaCodecInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { info.isHardwareAccelerated && !info.isSoftwareOnly }
                .getOrElse { isHardwareEncoderName(info.name) }
        } else {
            isHardwareEncoderName(info.name)
        }
    }

    private fun inspectCodecCapabilities(
        info: MediaCodecInfo,
        mimeType: String,
        isHardware: Boolean,
    ): HardwareCodecInfo? {
        val capabilities = runCatching { info.getCapabilitiesForType(mimeType) }.getOrNull() ?: return null
        val videoCaps = capabilities.videoCapabilities ?: return null

        val widths = runCatching { videoCaps.supportedWidths }.getOrNull() ?: return null
        val heights = runCatching { videoCaps.supportedHeights }.getOrNull() ?: return null
        val frameRates = runCatching { videoCaps.supportedFrameRates }.getOrNull()

        val minW = widths.lower.coerceAtLeast(1)
        val maxW = widths.upper.coerceAtLeast(minW)
        val minH = heights.lower.coerceAtLeast(1)
        val maxH = heights.upper.coerceAtLeast(minH)
        val minFps = frameRates?.lower?.coerceAtLeast(1) ?: 1
        val maxFps = frameRates?.upper?.coerceAtLeast(minFps) ?: 60

        val tiers = STANDARD_TIERS.mapNotNull { tier ->
            val tierFps = maxFrameRateForSize(videoCaps, tier.width, tier.height)
            if (tierFps > 0) {
                ResolutionCapability(
                    label = tier.label,
                    width = tier.width,
                    height = tier.height,
                    maxFrameRate = tierFps,
                )
            } else {
                null
            }
        }

        return HardwareCodecInfo(
            codecName = info.name,
            mimeType = mimeType,
            isHardwareAccelerated = isHardware,
            minWidth = minW,
            maxWidth = maxW,
            minHeight = minH,
            maxHeight = maxH,
            minFrameRate = minFps,
            maxFrameRate = maxFps,
            supportedResolutions = tiers,
        )
    }

    private fun maxFrameRateForSize(
        videoCaps: MediaCodecInfo.VideoCapabilities,
        width: Int,
        height: Int,
    ): Int {
        val landscapeFps = queryFpsForExactSize(videoCaps, width, height)
        val portraitFps = queryFpsForExactSize(videoCaps, height, width)
        return maxOf(landscapeFps, portraitFps)
    }

    private fun queryFpsForExactSize(
        videoCaps: MediaCodecInfo.VideoCapabilities,
        width: Int,
        height: Int,
    ): Int {
        val supported = runCatching { videoCaps.isSizeSupported(width, height) }.getOrDefault(false)
        if (!supported) return 0
        return runCatching {
            val range = videoCaps.getSupportedFrameRatesFor(width, height)
            range.upper.toInt().coerceAtLeast(1)
        }.getOrElse {
            when {
                runCatching { videoCaps.areSizeAndRateSupported(width, height, 60.0) }.getOrDefault(false) -> 60
                runCatching { videoCaps.areSizeAndRateSupported(width, height, 30.0) }.getOrDefault(false) -> 30
                else -> 0
            }
        }
    }
}
