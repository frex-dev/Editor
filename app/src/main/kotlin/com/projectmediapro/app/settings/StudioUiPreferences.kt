package com.projectmediapro.app.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class StudioAccentPreset(
    val label: String,
    val primaryHex: Long,
    val selectionHex: Long,
    val confirmHex: Long,
) {
    CLASSIC_STUDIO("Classic Crimson", 0xFFE53935, 0xFFF5C518, 0xFF22C55E),
    FLORA_EMERALD("Flora Emerald", 0xFF10B981, 0xFF34D399, 0xFF22C55E),
    ELECTRIC_CYAN("Electric Cyan", 0xFF06B6D4, 0xFF38BDF8, 0xFF10B981),
    STUDIO_AMBER("Studio Amber", 0xFFF59E0B, 0xFFFBBF24, 0xFF22C55E),
    ROYAL_VIOLET("Royal Violet", 0xFF8B5CF6, 0xFFA78BFA, 0xFF22C55E),
    SUNSET_CORAL("Sunset Coral", 0xFFFF6B6B, 0xFFFFA07A, 0xFF22C55E),
    COBALT_PRO("Cobalt Pro", 0xFF3B82F6, 0xFF60A5FA, 0xFF22C55E),
    MONOCHROME("Monochrome", 0xFFE5E7EB, 0xFFFFFFFF, 0xFFD1D5DB),
}

enum class StudioSurfacePreset(
    val label: String,
    val chromeBarHex: Long,
    val chromePanelHex: Long,
    val chromeElevatedHex: Long,
    val timelineBgHex: Long,
    val borderHex: Long,
) {
    CLASSIC_OBSIDIAN("Classic Obsidian", 0xFF050506, 0xFF070709, 0xFF101014, 0xFF040405, 0xFF36363E),
    PURE_OLED("Pure OLED Black", 0xFF000000, 0xFF020203, 0xFF0B0B0E, 0xFF000000, 0xFF26262E),
    SLATE_STUDIO("Slate Studio", 0xFF0D1117, 0xFF111620, 0xFF1A2230, 0xFF0A0E14, 0xFF2D3748),
    MIDNIGHT_NAVY("Midnight Navy", 0xFF070C18, 0xFF0B1222, 0xFF141E33, 0xFF060A14, 0xFF253452),
    WARM_CHARCOAL("Warm Charcoal", 0xFF110F0E, 0xFF161311, 0xFF211C19, 0xFF0D0B0A, 0xFF3A322E),
}

enum class StudioCornerStyle(
    val label: String,
    val cardRadiusDp: Dp,
    val chipRadiusDp: Dp,
) {
    SHARP("Sharp Pro", 4.dp, 4.dp),
    CLASSIC("Classic", 8.dp, 6.dp),
    ROUNDED("Soft Rounded", 14.dp, 10.dp),
}

enum class StudioPlayheadStyle(
    val label: String,
    val colorHex: Long,
) {
    CLASSIC_RED("Classic Red", 0xFFFF3B30),
    GOLD_NEEDLE("Gold Needle", 0xFFF5C518),
    CYAN_LASER("Cyan Laser", 0xFF38BDF8),
    CRISP_WHITE("Crisp White", 0xFFF8FAFC),
    EMERALD_LINE("Emerald", 0xFF10B981),
}

enum class StudioControlDensity(
    val label: String,
    val trimHandleDp: Dp,
    val topBarDp: Dp,
) {
    COMPACT("Compact Pro", 10.dp, 34.dp),
    STANDARD("Standard", 12.dp, 38.dp),
    COMFORTABLE("Comfortable", 14.dp, 42.dp),
}

enum class StudioRadialStyle(val label: String) {
    CLASSIC("Classic Studio"),
    MINIMAL_FLAT("Minimal Flat"),
    HIGH_CONTRAST("High-Contrast Ring"),
}

enum class StudioTimelineStyle(val label: String) {
    CLASSIC_SOLID("Classic Solid"),
    CRISP_OUTLINE("Crisp Outlined"),
    HIGH_CONTRAST("High Contrast"),
}

data class StudioUiConfig(
    val accent: StudioAccentPreset = StudioAccentPreset.CLASSIC_STUDIO,
    val surface: StudioSurfacePreset = StudioSurfacePreset.CLASSIC_OBSIDIAN,
    val corners: StudioCornerStyle = StudioCornerStyle.CLASSIC,
    val playhead: StudioPlayheadStyle = StudioPlayheadStyle.CLASSIC_RED,
    val density: StudioControlDensity = StudioControlDensity.STANDARD,
    val radialStyle: StudioRadialStyle = StudioRadialStyle.CLASSIC,
    val timelineStyle: StudioTimelineStyle = StudioTimelineStyle.CLASSIC_SOLID,
    val hapticsEnabled: Boolean = true,
    val showTrackBadges: Boolean = true,
    val highContrastBorders: Boolean = false,
)

/**
 * Reactive, SharedPreferences-backed UI customization store for Flora Studio.
 * Updating any property immediately updates Compose-observed [EditorStudioTokens].
 */
object StudioUiPreferences {
    private const val PREFS_NAME = "flora_studio_ui_prefs"
    private const val KEY_ACCENT = "accent"
    private const val KEY_SURFACE = "surface"
    private const val KEY_CORNERS = "corners"
    private const val KEY_PLAYHEAD = "playhead"
    private const val KEY_DENSITY = "density"
    private const val KEY_RADIAL = "radial"
    private const val KEY_TIMELINE = "timeline"
    private const val KEY_HAPTICS = "haptics"
    private const val KEY_BADGES = "badges"
    private const val KEY_CONTRAST = "contrast"

    var config by mutableStateOf(StudioUiConfig())
        private set

    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        config = StudioUiConfig(
            accent = prefs.getString(KEY_ACCENT, null)
                ?.let { runCatching { StudioAccentPreset.valueOf(it) }.getOrNull() }
                ?: StudioAccentPreset.CLASSIC_STUDIO,
            surface = prefs.getString(KEY_SURFACE, null)
                ?.let { runCatching { StudioSurfacePreset.valueOf(it) }.getOrNull() }
                ?: StudioSurfacePreset.CLASSIC_OBSIDIAN,
            corners = prefs.getString(KEY_CORNERS, null)
                ?.let { runCatching { StudioCornerStyle.valueOf(it) }.getOrNull() }
                ?: StudioCornerStyle.CLASSIC,
            playhead = prefs.getString(KEY_PLAYHEAD, null)
                ?.let { runCatching { StudioPlayheadStyle.valueOf(it) }.getOrNull() }
                ?: StudioPlayheadStyle.CLASSIC_RED,
            density = prefs.getString(KEY_DENSITY, null)
                ?.let { runCatching { StudioControlDensity.valueOf(it) }.getOrNull() }
                ?: StudioControlDensity.STANDARD,
            radialStyle = prefs.getString(KEY_RADIAL, null)
                ?.let { runCatching { StudioRadialStyle.valueOf(it) }.getOrNull() }
                ?: StudioRadialStyle.CLASSIC,
            timelineStyle = prefs.getString(KEY_TIMELINE, null)
                ?.let { runCatching { StudioTimelineStyle.valueOf(it) }.getOrNull() }
                ?: StudioTimelineStyle.CLASSIC_SOLID,
            hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
            showTrackBadges = prefs.getBoolean(KEY_BADGES, true),
            highContrastBorders = prefs.getBoolean(KEY_CONTRAST, false),
        )
    }

    fun update(context: Context, transform: (StudioUiConfig) -> StudioUiConfig) {
        val next = transform(config)
        config = next
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_ACCENT, next.accent.name)
            .putString(KEY_SURFACE, next.surface.name)
            .putString(KEY_CORNERS, next.corners.name)
            .putString(KEY_PLAYHEAD, next.playhead.name)
            .putString(KEY_DENSITY, next.density.name)
            .putString(KEY_RADIAL, next.radialStyle.name)
            .putString(KEY_TIMELINE, next.timelineStyle.name)
            .putBoolean(KEY_HAPTICS, next.hapticsEnabled)
            .putBoolean(KEY_BADGES, next.showTrackBadges)
            .putBoolean(KEY_CONTRAST, next.highContrastBorders)
            .apply()
    }

    fun reset(context: Context) {
        update(context) { StudioUiConfig() }
    }
}

fun Color.Companion.fromArgbLong(argb: Long): Color = Color(argb.toInt())
