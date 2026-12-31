package com.projectmediapro.app.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Dedicated dark studio design tokens for the landscape video editing workspace.
 *
 * Uses matte black and dark charcoal surfaces with high-contrast functional accents
 * (coral-red export/playhead, amber-gold selection/trim handles, distinct muted track hues)
 * while keeping global Material 3 tokens in `:core:designsystem` untouched for non-editor screens.
 */
object EditorStudioTokens {
    // Surfaces & backdrops
    // Preview screen background = normal black (#000000); editing UI = dark black; behind main video = dark black.
    val PreviewVoid = Color(0xFF000000)
    val VideoCanvasDarkBg = Color(0xFF030304)
    val ChromeBar = Color(0xFF050506)
    val ChromePanel = Color(0xFF070709)
    val ChromeElevated = Color(0xFF101014)
    val ChromePressed = Color(0xFF1A1A20)
    val WheelSurface = Color(0xFF0B0B0E)
    val WheelSegment = Color(0xFF121217)
    val WheelCenter = Color(0xFFD93832)
    val WheelCenterDisabled = Color(0xFF26262C)

    // Timeline surfaces
    val TimelineBackground = Color(0xFF040405)
    val TimelineRulerBg = Color(0xFF060608)
    val TimelineHeaderBg = Color(0xFF08080B)
    val TimelineLaneBg = Color(0xFF050507)
    val TimelineLaneAltBg = Color(0xFF08080A)

    // Dividers & strokes
    val Hairline = Color(0xFF2A2A31)
    val BorderSubtle = Color(0xFF36363E)
    val BorderStrong = Color(0xFF52525E)

    // Content / typography
    val TextPrimary = Color(0xFFF4F4F5)
    val TextSecondary = Color(0xFFB4B4BC)
    val TextMuted = Color(0xFF7D7D87)

    // Functional accents
    val AccentExport = Color(0xFFE53935)
    val AccentExportPressed = Color(0xFFC62828)
    val PlayheadRed = Color(0xFFFF3B30)
    val SelectionGold = Color(0xFFF5C518)
    val SelectionGoldDark = Color(0xFF1A1500)
    val AccentDestructive = Color(0xFFFF5F56)
    val AccentConfirmGreen = Color(0xFF22C55E)
    val KeyframeDiamondAdd = Color(0xFF38BDF8)
    val KeyframeDiamondRemove = Color(0xFFFF5F56)
    val MagnetActiveGlow = Color(0x3338BDF8)

    // Track identity colors (tuned for dark charcoal legibility)
    val TrackVideo = Color(0xFF38BDF8)
    val TrackAudio = Color(0xFFF9A8D4)
    val TrackOverlay = Color(0xFFEF4444)
    val TrackText = Color(0xFFFFFFFF)
    val TrackFx = Color(0xFF22C55E)
    val MarkerPink = Color(0xFFF9A8D4)
    val TrackCaptions = Color(0xFFF472B6)
    val TrackNews = Color(0xFFEF5350)
    val TrackVoice = Color(0xFFA78BFA)

    // Compact landscape chrome dimensions
    val TopBarHeight = 38.dp
    val TransportBarHeight = 40.dp
    val TimelineToolbarHeight = 30.dp
    val TimelineRulerHeight = 18.dp
    val TimelineHeaderWidth = 40.dp
    val ResizeHandleTouchHeight = 20.dp
    val ResizeHandleVisualHeight = 14.dp
    val TrimHandleWidth = 24.dp
    val CurvedDisplaySafeEnd = 18.dp
}
