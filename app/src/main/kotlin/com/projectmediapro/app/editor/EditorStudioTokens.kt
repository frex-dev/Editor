package com.projectmediapro.app.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.projectmediapro.app.settings.StudioUiPreferences

/**
 * Dedicated dark studio design tokens for the landscape video editing workspace.
 *
 * Dynamically reflects [StudioUiPreferences.config] so users can customize accents,
 * surface palettes, playhead color, corner geometry, border contrast, and control density
 * live from Settings -> Customize UI.
 */
object EditorStudioTokens {
    private val cfg get() = StudioUiPreferences.config

    // Surfaces & backdrops
    val PreviewVoid = Color(0xFF000000)
    val VideoCanvasDarkBg = Color(0xFF030304)
    val ChromeBar: Color get() = Color(cfg.surface.chromeBarHex)
    val ChromePanel: Color get() = Color(cfg.surface.chromePanelHex)
    val ChromeElevated: Color get() = Color(cfg.surface.chromeElevatedHex)
    val ChromePressed = Color(0xFF1A1A20)
    val WheelSurface: Color get() = Color(cfg.surface.chromePanelHex)
    val WheelSegment: Color get() = Color(cfg.surface.chromeElevatedHex)
    val WheelCenter: Color get() = Color(cfg.accent.primaryHex)
    val WheelCenterDisabled = Color(0xFF26262C)

    // Timeline surfaces
    val TimelineBackground: Color get() = Color(cfg.surface.timelineBgHex)
    val TimelineRulerBg: Color get() = Color(cfg.surface.chromeBarHex)
    val TimelineHeaderBg: Color get() = Color(cfg.surface.chromePanelHex)
    val TimelineLaneBg: Color get() = Color(cfg.surface.timelineBgHex)
    val TimelineLaneAltBg: Color get() = Color(cfg.surface.chromePanelHex)

    // Dividers & strokes
    val Hairline: Color get() = if (cfg.highContrastBorders) Color(0xFF4B5563) else Color(0xFF2A2A31)
    val BorderSubtle: Color get() = if (cfg.highContrastBorders) Color(0xFF64748B) else Color(cfg.surface.borderHex)
    val BorderStrong: Color get() = if (cfg.highContrastBorders) Color(0xFF94A3B8) else Color(0xFF52525E)

    // Content / typography
    val TextPrimary = Color(0xFFF4F4F5)
    val TextSecondary = Color(0xFFB4B4BC)
    val TextMuted = Color(0xFF7D7D87)

    // Functional accents
    val AccentExport: Color get() = Color(cfg.accent.primaryHex)
    val AccentExportPressed = Color(0xFFC62828)
    val PlayheadRed: Color get() = Color(cfg.playhead.colorHex)
    val SelectionGold: Color get() = Color(cfg.accent.selectionHex)
    val SelectionGoldDark = Color(0xFF1A1500)
    val AccentDestructive = Color(0xFFFF5F56)
    val AccentConfirmGreen: Color get() = Color(cfg.accent.confirmHex)
    val KeyframeDiamondAdd = Color(0xFF38BDF8)
    val KeyframeDiamondRemove = Color(0xFFFF5F56)
    val MagnetActiveGlow = Color(0x3338BDF8)

    // Track identity colors (tuned for dark charcoal legibility)
    val TrackVideo = Color(0xFF38BDF8)
    val TrackAudio = Color(0xFFF9A8D4)
    val TrackOverlay = Color(0xFFEF4444)
    val TrackText = Color(0xFFFFFFFF)
    val TrackFx = Color(0xFFF472B6)
    val MarkerPink = Color(0xFFF9A8D4)
    val TrackCaptions = Color(0xFFF472B6)
    val TrackNews = Color(0xFFEF5350)
    val TrackVoice = Color(0xFFA78BFA)

    // Adaptive geometry & compact landscape chrome dimensions
    val CardCornerRadius: Dp get() = cfg.corners.cardRadiusDp
    val ChipCornerRadius: Dp get() = cfg.corners.chipRadiusDp
    val TopBarHeight: Dp get() = cfg.density.topBarDp
    val TransportBarHeight = 40.dp
    val TimelineToolbarHeight = 30.dp
    val TimelineRulerHeight = 18.dp
    val TimelineHeaderWidth = 40.dp
    val ResizeHandleTouchHeight = 20.dp
    val ResizeHandleVisualHeight = 14.dp
    val TrimHandleWidth: Dp get() = cfg.density.trimHandleDp
    val CurvedDisplaySafeEnd = 18.dp
}
