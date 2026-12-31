package com.projectmediapro.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class CanvasAspect(val displayLabel: String) {
    ORIGINAL("Auto"),
    RATIO_16_9("16:9"),
    RATIO_9_16("9:16"),
    RATIO_1_1("1:1"),
    RATIO_4_5("4:5"),
    RATIO_5_4("5:4"),
    RATIO_3_4("3:4"),
    RATIO_4_3("4:3"),
    RATIO_21_9("21:9"),
    CUSTOM("Custom"),
}

@Serializable
enum class CanvasBackground {
    BLACK,
    WHITE,
    GREY,
    BLURRED_FILL,
    CUSTOM,
}

@Serializable
enum class ExportQuality {
    SD_360P,
    SD_480P,
    HD_720P,
    FULL_HD_1080P,
    QHD_1440P,
    UHD_4K,
    CUSTOM,
}

@Serializable
enum class ExportFrameRate {
    AUTO,
    FPS_30,
    FPS_60,
    FPS_90,
    FPS_120,
    FPS_144,
}

@Serializable
enum class ExportBitrate {
    FAST_SMALL,
    STANDARD,
    HIGH,
}

@Serializable
enum class PreviewQuality(val scaleFactor: Float, val displayLabel: String) {
    FULL(1.0f, "Full"),
    HALF(0.5f, "Half"),
    QUARTER(0.25f, "Quarter"),
}

@Serializable
enum class ExportCodec {
    H264,
    HEVC,
    VP9,
    AV1,
}

@Serializable
enum class ExportContainer(val extension: String, val displayLabel: String) {
    MP4("mp4", "MP4"),
    MOV("mov", "MOV"),
    MKV("mkv", "MKV"),
    GIF("gif", "GIF"),
    MP3("mp3", "MP3"),
    TRANSPARENT_VIDEO("webm", "Transparent"),
}

@Serializable
data class Project(
    val id: String,
    val title: String,
    val durationMs: Long = 0L,
    val tracks: List<Track> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val canvasAspect: CanvasAspect = CanvasAspect.ORIGINAL,
    val customAspectWidth: Int = 16,
    val customAspectHeight: Int = 9,
    val canvasBackground: CanvasBackground = CanvasBackground.BLACK,
    val canvasBackgroundColorArgb: Long = DEFAULT_CANVAS_COLOR_ARGB,
    val exportQuality: ExportQuality = ExportQuality.HD_720P,
    val customExportWidth: Int = 1280,
    val customExportHeight: Int = 720,
    val exportFrameRate: ExportFrameRate = ExportFrameRate.FPS_60,
    val exportBitrate: ExportBitrate = ExportBitrate.STANDARD,
    val customVideoBitrateMbps: Float = 0f,
    val audioBitrateKbps: Int = 192,
    val exportCodec: ExportCodec = ExportCodec.H264,
    val exportContainer: ExportContainer = ExportContainer.MP4,
    val previewQuality: PreviewQuality = PreviewQuality.FULL,
    val beatMarkers: List<BeatMarker> = emptyList(),
    val soundReactiveEnabled: Boolean = false,
    val newsOverlays: List<NewsOverlayItem> = emptyList(),
    val lyricDanceSettings: LyricDanceSettings = LyricDanceSettings(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
        const val DEFAULT_CANVAS_COLOR_ARGB: Long = 0xFF000000L
    }
}
