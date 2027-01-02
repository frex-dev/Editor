package com.projectmediapro.app.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.projectmediapro.core.designsystem.theme.MediaProMotionEasing
import com.projectmediapro.core.model.TrackType

/**
 * Pure, unit-testable policy mapping each selection kind to the contextual actions shown in
 * the KineMaster-inspired right-side inspector panel.
 */
object EditorContextualPanelPolicy {
    fun actionIdsFor(
        kind: ToolbarSelectionKind,
        isVideoOverlay: Boolean = false,
        isMorphShape: Boolean = false,
    ): List<String> = when (kind) {
        ToolbarSelectionKind.NONE -> emptyList()
        ToolbarSelectionKind.VIDEO -> listOf(
            "trim", "copy", "volume", "speed", "reverse",
            "adjustments", "filters", "animate",
            "pan_zoom", "crop", "transform", "mask", "loop",
            "extract_audio", "freeze", "silence", "replace",
            "snapshot", "beats", "delete",
        )
        ToolbarSelectionKind.VIDEO_STILL -> listOf(
            "trim", "copy", "animate", "speed",
            "adjustments", "filters", "pan_zoom", "crop",
            "transform", "mask", "loop", "replace",
            "snapshot", "delete",
        )
        ToolbarSelectionKind.AUDIO -> listOf(
            "trim", "copy", "volume", "speed", "reverse",
            "audition", "loop", "beats", "delete",
        )
        ToolbarSelectionKind.OVERLAY -> if (isMorphShape) {
            listOf(
                "shapes", "color", "opacity", "blending",
                "border", "glow", "shadow", "animate",
                "filters", "adjustments", "crop", "transform",
                "trim", "copy", "speed", "loop", "keyframes", "delete",
            )
        } else {
            buildList {
                add("trim")
                add("copy")
                add("animate")
                add("speed")
                add("opacity")
                add("blending")
                add("crop")
                add("transform")
                add("filters")
                add("adjustments")
                add("mask")
                add("chroma")
                if (isVideoOverlay) {
                    add("volume")
                    add("reverse")
                }
                add("keyframes")
                add("loop")
                add("delete")
            }
        }
        ToolbarSelectionKind.TEXT -> listOf(
            "edit_text", "text_color", "text_shadow",
            "text_background", "transform", "text_border",
            "text_glow", "text_alignment", "text_3d",
            "animate", "opacity", "blending",
            "trim", "copy", "keyframes",
            "loop", "delete",
        )
        ToolbarSelectionKind.CAPTIONS -> listOf(
            "edit_captions", "reset_xform", "delete_captions",
        )
        ToolbarSelectionKind.NEWS -> listOf(
            "edit_news", "reset_xform", "delete_news",
        )
    }
}

private data class ContextualToolItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color = EditorStudioTokens.TextPrimary,
    val highlighted: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * KineMaster-style right-side contextual inspector panel replacing the circular editing wheel
 * whenever a clip, captions lane, or news overlay is selected. All sub-tools open compactly
 * inside this same panel with zero floating popups.
 */
@Composable
fun EditorContextualPanel(
    loaded: EditorUiState.Loaded,
    playheadProvider: () -> Long,
    onEvent: (EditorEvent) -> Unit,
    onReplaceClip: () -> Unit,
    modifier: Modifier = Modifier,
    requestedSubpage: ContextualSubpage? = null,
    onRequestedSubpageConsumed: () -> Unit = {},
    onPanZoomModeChange: (clipId: String?, editingEnd: Boolean) -> Unit = { _, _ -> },
    onCropModeChange: (clipId: String?) -> Unit = {},
    onTransformDraftPreview: (CanvasLiveOverride?) -> Unit = {},
) {
    val selected = loaded.selectedLocation()
    val clip = selected?.clip
    val isBusy = loaded.isBusy
    var activeSubpage by remember(clip?.id, loaded.isCaptionsSelected, loaded.selectedNewsOverlayId) {
        mutableStateOf(ContextualSubpage.ROOT)
    }
    var panZoomEditingEnd by remember(clip?.id) { mutableStateOf(false) }
    var pendingTransformCommit by remember(clip?.id, activeSubpage) { mutableStateOf<(() -> Unit)?>(null) }

    LaunchedEffect(requestedSubpage, clip?.id) {
        if (requestedSubpage != null && clip != null) {
            activeSubpage = requestedSubpage
            onRequestedSubpageConsumed()
        }
    }

    LaunchedEffect(activeSubpage, clip?.id, panZoomEditingEnd) {
        if (activeSubpage == ContextualSubpage.PAN_ZOOM && clip != null) {
            onPanZoomModeChange(clip.id, panZoomEditingEnd)
        } else {
            onPanZoomModeChange(null, false)
        }
        if (activeSubpage == ContextualSubpage.CROP && clip != null) {
            onCropModeChange(clip.id)
        } else {
            onCropModeChange(null)
        }
        if (activeSubpage != ContextualSubpage.TRANSFORM) {
            onTransformDraftPreview(null)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onPanZoomModeChange(null, false)
            onCropModeChange(null)
            onTransformDraftPreview(null)
        }
    }

    BackHandler(enabled = activeSubpage != ContextualSubpage.ROOT) {
        onTransformDraftPreview(null)
        pendingTransformCommit = null
        activeSubpage = ContextualSubpage.ROOT
    }

    val (badgeLabel, badgeColor) = remember(
        selected?.trackType,
        clip?.id,
        clip?.isStillImage,
        clip?.isMorphShape,
        clip?.isBrushStroke,
        loaded.isCaptionsSelected,
        loaded.selectedNewsOverlayId,
    ) {
        when {
            selected == null && loaded.isCaptionsSelected ->
                "CAPTIONS" to EditorStudioTokens.TrackCaptions
            selected == null && loaded.selectedNewsOverlayId != null ->
                "NEWS" to EditorStudioTokens.TrackNews
            selected?.trackType == TrackType.VIDEO && clip?.isStillImage == true ->
                "IMAGE" to EditorStudioTokens.TrackVideo
            selected?.trackType == TrackType.VIDEO ->
                "VIDEO" to EditorStudioTokens.TrackVideo
            selected?.trackType == TrackType.AUDIO ->
                "AUDIO" to EditorStudioTokens.TrackAudio
            selected?.trackType == TrackType.OVERLAY -> when {
                clip?.isFxLayer == true -> "FX" to EditorStudioTokens.SelectionGold
                clip?.isMorphShape == true -> "SHAPE" to EditorStudioTokens.SelectionGold
                clip?.isBrushStroke == true -> "DRAW" to EditorStudioTokens.TrackVideo
                else -> "LAYER" to EditorStudioTokens.TrackOverlay
            }
            selected?.trackType == TrackType.TEXT ->
                "TEXT" to EditorStudioTokens.TrackText
            else -> "CLIP" to EditorStudioTokens.TextSecondary
        }
    }

    val deleteAction: (() -> Unit)? = when {
        selected != null && clip != null -> { { onEvent(EditorEvent.RequestRemoveClip(clip.id)) } }
        loaded.isCaptionsSelected -> { { onEvent(EditorEvent.ClearCaptions) } }
        loaded.selectedNewsOverlayId != null -> {
            val id = loaded.selectedNewsOverlayId
            { onEvent(EditorEvent.RemoveNewsOverlay(id)) }
        }
        else -> null
    }

    val tools = remember(
        selected?.trackType,
        clip?.id,
        clip?.isVideo,
        clip?.isStillImage,
        clip?.isFxLayer,
        clip?.isMorphShape,
        clip?.isBrushStroke,
        clip?.muted,
        clip?.loopEnabled,
        clip?.isReversed,
        clip?.hasActiveMask,
        clip?.hasActiveAnimation,
        clip?.hasActiveCrop,
        clip?.hasKeyframes,
        clip?.hasActiveChromaKey,
        loaded.isCaptionsSelected,
        loaded.selectedNewsOverlayId,
    ) {
        buildList {
            when {
                selected == null && loaded.isCaptionsSelected -> {
                    add(ContextualToolItem("edit_captions", "Edit Style", Icons.Rounded.Subtitles, EditorStudioTokens.TrackCaptions) { onEvent(EditorEvent.OpenCaptions) })
                    add(ContextualToolItem("reset_xform", "Reset", Icons.Rounded.Refresh) { onEvent(EditorEvent.ResetSelectedTransform) })
                    add(ContextualToolItem("delete_captions", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.ClearCaptions) })
                }
                selected == null && loaded.selectedNewsOverlayId != null -> {
                    val newsId = loaded.selectedNewsOverlayId
                    add(ContextualToolItem("edit_news", "Edit News", Icons.Rounded.Newspaper, EditorStudioTokens.TrackNews) { onEvent(EditorEvent.OpenNewsStudio) })
                    add(ContextualToolItem("reset_xform", "Reset", Icons.Rounded.Refresh) { onEvent(EditorEvent.ResetSelectedTransform) })
                    add(ContextualToolItem("delete_news", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.RemoveNewsOverlay(newsId)) })
                }
                clip != null && selected != null -> {
                    // Dedicated FX Effect Layer inspector (no Loop option; includes Transform for scoped region & templates)
                    if (selected.trackType == TrackType.OVERLAY && clip.isFxLayer) {
                        add(ContextualToolItem("transform", "Transform", Icons.Rounded.Transform, EditorStudioTokens.SelectionGold) { activeSubpage = ContextualSubpage.TRANSFORM })
                        add(ContextualToolItem("adjustments", "Adjust", Icons.Rounded.Tune, EditorStudioTokens.TrackVideo) { activeSubpage = ContextualSubpage.ADJUSTMENTS })
                        add(ContextualToolItem("trim", "Trim", Icons.Rounded.ContentCut, EditorStudioTokens.SelectionGold) { activeSubpage = ContextualSubpage.TRIM })
                        add(ContextualToolItem("copy", "Copy", Icons.Rounded.ContentCopy, EditorStudioTokens.TrackVideo) { activeSubpage = ContextualSubpage.COPY })
                        add(ContextualToolItem("delete", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.RequestRemoveClip(clip.id)) })
                    } else if (selected.trackType == TrackType.OVERLAY && clip.isMorphShape) {
                        add(ContextualToolItem("shapes", "Shapes", Icons.Rounded.Category, EditorStudioTokens.SelectionGold) { activeSubpage = ContextualSubpage.SHAPE_PICKER })
                        add(ContextualToolItem("color", "Color", Icons.Rounded.ColorLens, EditorStudioTokens.TrackOverlay) { activeSubpage = ContextualSubpage.SHAPE_COLOR })
                        add(ContextualToolItem("opacity", "Opacity", Icons.Rounded.Opacity, EditorStudioTokens.TrackVideo) { activeSubpage = ContextualSubpage.SHAPE_OPACITY })
                        add(ContextualToolItem("blending", "Blending", Icons.Rounded.Layers, EditorStudioTokens.TrackOverlay) { activeSubpage = ContextualSubpage.SHAPE_BLEND })
                        add(ContextualToolItem("border", "Border", Icons.Rounded.BorderColor, EditorStudioTokens.TextPrimary) { activeSubpage = ContextualSubpage.SHAPE_BORDER })
                        add(ContextualToolItem("glow", "Glow", Icons.Rounded.WbSunny, EditorStudioTokens.SelectionGold) { activeSubpage = ContextualSubpage.SHAPE_GLOW })
                        add(ContextualToolItem("shadow", "Shadow", Icons.Rounded.FilterBAndW, EditorStudioTokens.TextSecondary) { activeSubpage = ContextualSubpage.SHAPE_SHADOW })
                        add(ContextualToolItem("animate", "Animation", Icons.Rounded.AutoAwesome, EditorStudioTokens.TrackVoice, clip.hasActiveAnimation) { activeSubpage = ContextualSubpage.ANIMATION })
                        add(ContextualToolItem("filters", "Filters", Icons.Rounded.AutoAwesome, EditorStudioTokens.TrackOverlay) { activeSubpage = ContextualSubpage.FILTERS })
                        add(ContextualToolItem("adjustments", "Adjust", Icons.Rounded.Tune, EditorStudioTokens.TrackVideo) { activeSubpage = ContextualSubpage.ADJUSTMENTS })
                        add(ContextualToolItem("crop", "Crop", Icons.Rounded.Crop, EditorStudioTokens.TextPrimary, clip.hasActiveCrop) { activeSubpage = ContextualSubpage.CROP })
                        add(ContextualToolItem("transform", "Transform", Icons.Rounded.Transform) { activeSubpage = ContextualSubpage.TRANSFORM })
                        add(ContextualToolItem("trim", "Trim", Icons.Rounded.ContentCut, EditorStudioTokens.SelectionGold) { activeSubpage = ContextualSubpage.TRIM })
                        add(ContextualToolItem("copy", "Copy", Icons.Rounded.ContentCopy, EditorStudioTokens.TrackVideo) { activeSubpage = ContextualSubpage.COPY })
                        add(ContextualToolItem("speed", "Speed", Icons.Rounded.Speed) { activeSubpage = ContextualSubpage.SPEED })
                        if (!clip.isStillImage && (selected.trackType == TrackType.VIDEO || selected.trackType == TrackType.AUDIO || (selected.trackType == TrackType.OVERLAY && clip.isVideo))) {
                            add(
                                ContextualToolItem(
                                    id = "reverse",
                                    label = if (clip.isReversed) "Rev ON" else "Reverse",
                                    icon = Icons.Rounded.FastRewind,
                                    tint = if (clip.isReversed) EditorStudioTokens.AccentConfirmGreen else EditorStudioTokens.TrackVideo,
                                    highlighted = clip.isReversed,
                                ) { onEvent(EditorEvent.ToggleClipReverse(clip.id)) },
                            )
                        }
                        add(ContextualToolItem("loop", if (clip.loopEnabled) "Loop ON" else "Loop", Icons.Rounded.Loop, EditorStudioTokens.TrackAudio, clip.loopEnabled) { onEvent(EditorEvent.SetClipLoopEnabled(clip.id, !clip.loopEnabled)) })
                        add(ContextualToolItem("keyframes", "Keyframes", Icons.Rounded.AutoFixHigh, EditorStudioTokens.SelectionGold, clip.hasKeyframes) { onEvent(EditorEvent.OpenKeyframes) })
                        add(ContextualToolItem("delete", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.RequestRemoveClip(clip.id)) })
                    } else if (selected.trackType == TrackType.TEXT) {
                        val tStyle = clip.textStyle?.sanitized()
                        add(ContextualToolItem("text_color", "Color", Icons.Rounded.ColorLens, EditorStudioTokens.TrackOverlay) { activeSubpage = ContextualSubpage.TEXT_COLOR })
                        add(ContextualToolItem("text_border", "Border", Icons.Rounded.BorderColor, EditorStudioTokens.TextPrimary, (tStyle?.strokeWidthFraction ?: 0f) > 0.001f) { activeSubpage = ContextualSubpage.TEXT_BORDER })
                        add(ContextualToolItem("text_background", "Background", Icons.Rounded.CropFree, EditorStudioTokens.TrackVideo, tStyle?.hasBackground == true) { activeSubpage = ContextualSubpage.TEXT_BACKGROUND })
                        add(ContextualToolItem("transform", "Transform", Icons.Rounded.Transform, EditorStudioTokens.TextPrimary) { activeSubpage = ContextualSubpage.TEXT_TRANSFORM })
                        add(ContextualToolItem("text_3d", "3D Text", Icons.Rounded.Category, EditorStudioTokens.SelectionGold, tStyle?.is3dEnabled == true) { activeSubpage = ContextualSubpage.TEXT_3D })
                        add(ContextualToolItem("mask", "Mask", Icons.Rounded.Crop, EditorStudioTokens.TrackOverlay, clip.hasActiveMask) { activeSubpage = ContextualSubpage.MASK })
                        add(ContextualToolItem("text_curve", "Curve", Icons.Rounded.AutoFixHigh, EditorStudioTokens.TrackText, kotlin.math.abs(tStyle?.curveAmount ?: 0f) > 0.01f) { activeSubpage = ContextualSubpage.TEXT_CURVE })
                        add(ContextualToolItem("text_alignment", "Alignment", Icons.Rounded.Tune, EditorStudioTokens.TrackText) { activeSubpage = ContextualSubpage.TEXT_ALIGNMENT })
                        add(ContextualToolItem("copy", "Copy", Icons.Rounded.ContentCopy, EditorStudioTokens.TrackVideo) { activeSubpage = ContextualSubpage.COPY })
                        add(ContextualToolItem("text_glow", "Glow", Icons.Rounded.WbSunny, EditorStudioTokens.SelectionGold, tStyle?.outerGlowEnabled == true || tStyle?.innerGlowEnabled == true) { activeSubpage = ContextualSubpage.TEXT_GLOW })
                        add(ContextualToolItem("text_shadow", "Shadows", Icons.Rounded.FilterBAndW, EditorStudioTokens.TextSecondary, tStyle?.hasShadow == true) { activeSubpage = ContextualSubpage.TEXT_SHADOW })
                        add(ContextualToolItem("text_fonts", "Fonts", Icons.Rounded.Title, EditorStudioTokens.TrackText, tStyle?.isBold == true || tStyle?.isItalic == true || (tStyle?.fontFamily != null && tStyle.fontFamily != com.projectmediapro.core.model.TextFontFamily.SANS)) { activeSubpage = ContextualSubpage.TEXT_FONTS })
                        add(ContextualToolItem("animate", "Animation", Icons.Rounded.AutoAwesome, EditorStudioTokens.TrackVoice, clip.hasActiveAnimation) { activeSubpage = ContextualSubpage.ANIMATION })
                        add(ContextualToolItem("opacity", "Opacity", Icons.Rounded.Opacity, EditorStudioTokens.TrackVideo) { activeSubpage = ContextualSubpage.SHAPE_OPACITY })
                        add(ContextualToolItem("blending", "Blending", Icons.Rounded.Layers, EditorStudioTokens.TrackOverlay) { activeSubpage = ContextualSubpage.SHAPE_BLEND })
                        add(ContextualToolItem("trim", "Trim", Icons.Rounded.ContentCut, EditorStudioTokens.SelectionGold) { activeSubpage = ContextualSubpage.TRIM })
                        add(ContextualToolItem("keyframes", "Keyframes", Icons.Rounded.AutoFixHigh, EditorStudioTokens.SelectionGold, clip.hasKeyframes) { onEvent(EditorEvent.OpenKeyframes) })
                        add(
                            ContextualToolItem(
                                id = "loop",
                                label = if (clip.loopEnabled) "Loop ON" else "Loop",
                                icon = Icons.Rounded.Loop,
                                tint = if (clip.loopEnabled) EditorStudioTokens.AccentConfirmGreen else EditorStudioTokens.TrackAudio,
                                highlighted = clip.loopEnabled,
                            ) { onEvent(EditorEvent.SetClipLoopEnabled(clip.id, !clip.loopEnabled)) },
                        )
                        add(ContextualToolItem("delete", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.RequestRemoveClip(clip.id)) })
                    } else {
                        if (selected.trackType == TrackType.OVERLAY && clip.isBrushStroke) {
                            add(ContextualToolItem("edit_draw", "Edit Draw", Icons.Rounded.Edit, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.OpenEditBrushStroke) })
                        }
                        // Unified merged Trim (Trim Left / Trim Right / Split) for EVERY layer/media
                        add(ContextualToolItem("trim", "Trim", Icons.Rounded.ContentCut, EditorStudioTokens.SelectionGold) { activeSubpage = ContextualSubpage.TRIM })
                        // Unified merged Copy (Duplicate / Copy From / Copy Till)
                        add(ContextualToolItem("copy", "Copy", Icons.Rounded.ContentCopy, EditorStudioTokens.TrackVideo) { activeSubpage = ContextualSubpage.COPY })
                        // Unified merged Volume (Mute + Volume + Vertical EQ bars)
                        if (selected.trackType == TrackType.AUDIO || (clip.isVideo && !clip.isStillImage)) {
                            add(
                                ContextualToolItem(
                                    id = "volume",
                                    label = "Volume",
                                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                    tint = if (clip.muted) EditorStudioTokens.AccentDestructive else EditorStudioTokens.TrackAudio,
                                    highlighted = clip.muted,
                                ) { activeSubpage = ContextualSubpage.VOLUME },
                            )
                        }
                        add(ContextualToolItem("speed", "Speed", Icons.Rounded.Speed) { activeSubpage = ContextualSubpage.SPEED })
                        add(ContextualToolItem("animate", "Animation", Icons.Rounded.AutoAwesome, EditorStudioTokens.TrackVoice, clip.hasActiveAnimation) { activeSubpage = ContextualSubpage.ANIMATION })
                        if (selected.trackType != TrackType.AUDIO) {
                            add(ContextualToolItem("adjustments", "Adjust", Icons.Rounded.Tune, EditorStudioTokens.TrackVideo) { activeSubpage = ContextualSubpage.ADJUSTMENTS })
                            add(ContextualToolItem("filters", "Filters", Icons.Rounded.AutoAwesome, EditorStudioTokens.TrackOverlay) { activeSubpage = ContextualSubpage.FILTERS })

                            if (selected.trackType == TrackType.VIDEO) {
                                add(ContextualToolItem("pan_zoom", "Pan & Zoom", Icons.Rounded.CropFree, EditorStudioTokens.SelectionGold, clip.hasActivePanZoom) { activeSubpage = ContextualSubpage.PAN_ZOOM })
                            }
                            add(ContextualToolItem("crop", "Crop", Icons.Rounded.Crop, EditorStudioTokens.TextPrimary, clip.hasActiveCrop) { activeSubpage = ContextualSubpage.CROP })
                            add(ContextualToolItem("transform", "Transform", Icons.Rounded.Transform) { activeSubpage = ContextualSubpage.TRANSFORM })
                            add(ContextualToolItem("mask", "Mask", Icons.Rounded.CropFree, EditorStudioTokens.TrackVideo, clip.hasActiveMask) { activeSubpage = ContextualSubpage.MASK })
                        }
                        if (selected.trackType == TrackType.OVERLAY || selected.trackType == TrackType.TEXT) {
                            add(ContextualToolItem("opacity", "Opacity", Icons.Rounded.Opacity, EditorStudioTokens.TrackVideo) { activeSubpage = ContextualSubpage.SHAPE_OPACITY })
                            add(ContextualToolItem("blending", "Blending", Icons.Rounded.Layers, EditorStudioTokens.TrackOverlay) { activeSubpage = ContextualSubpage.SHAPE_BLEND })
                            add(ContextualToolItem("keyframes", "Keyframes", Icons.Rounded.AutoFixHigh, EditorStudioTokens.SelectionGold, clip.hasKeyframes) { onEvent(EditorEvent.OpenKeyframes) })
                        }
                        if (selected.trackType == TrackType.OVERLAY) {
                            add(ContextualToolItem("chroma", "Chroma Key", Icons.Rounded.Key, EditorStudioTokens.TrackAudio, clip.hasActiveChromaKey) { activeSubpage = ContextualSubpage.CHROMA_KEY })
                        }
                        // Loop toggle for EVERY kind of layer (allows infinite right-edge drag!)
                        add(
                            ContextualToolItem(
                                id = "loop",
                                label = if (clip.loopEnabled) "Loop ON" else "Loop",
                                icon = Icons.Rounded.Loop,
                                tint = if (clip.loopEnabled) EditorStudioTokens.AccentConfirmGreen else EditorStudioTokens.TrackAudio,
                                highlighted = clip.loopEnabled,
                            ) { onEvent(EditorEvent.SetClipLoopEnabled(clip.id, !clip.loopEnabled)) },
                        )
                        if (selected.trackType == TrackType.AUDIO) {
                            add(ContextualToolItem("audition", "Audition", Icons.Rounded.Headphones, EditorStudioTokens.TrackAudio) { onEvent(EditorEvent.AuditionSelectedAudioClip) })
                            add(ContextualToolItem("beats", "Beats", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackText) { onEvent(EditorEvent.OpenBeats) })
                        }
                        if (selected.trackType == TrackType.VIDEO && !clip.isStillImage) {
                            add(ContextualToolItem("extract_audio", "Extract Audio", Icons.Rounded.AudioFile, EditorStudioTokens.TrackAudio) { onEvent(EditorEvent.ExtractAudioFromSelected) })
                            add(ContextualToolItem("freeze", "Freeze", Icons.Rounded.AcUnit) { onEvent(EditorEvent.OpenFreezeFrame) })
                            add(ContextualToolItem("silence", "Silence Cut", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackAudio) { onEvent(EditorEvent.OpenSilenceCut) })
                        }
                        if (selected.trackType == TrackType.VIDEO) {
                            add(ContextualToolItem("replace", "Replace", Icons.Rounded.SwapHoriz, onClick = onReplaceClip))
                            add(ContextualToolItem("snapshot", "Snapshot", Icons.Rounded.CameraAlt) { onEvent(EditorEvent.SaveFrameSnapshot(playheadProvider())) })
                        }
                        add(ContextualToolItem("delete", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.RequestRemoveClip(clip.id)) })
                    }
                }
            }
        }
    }

    Surface(
        color = EditorStudioTokens.ChromePanel,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Contextual header:
            // On ROOT -> compact 3-button row (Tick, 3-Dots, Delete) with no type badge text.
            // On subpages -> Back, subpage title, and Green Tick.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(EditorStudioTokens.ChromeBar)
                    .padding(start = 6.dp, end = 6.dp + EditorStudioTokens.CurvedDisplaySafeEnd),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (activeSubpage != ContextualSubpage.ROOT) {
                    // Consistent Tickbox size & placement across root Features and all subpages
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(EditorStudioTokens.AccentConfirmGreen.copy(alpha = 0.20f))
                            .border(1.dp, EditorStudioTokens.AccentConfirmGreen.copy(alpha = 0.60f), RoundedCornerShape(6.dp))
                            .clickable(enabled = !isBusy, role = Role.Button) {
                                pendingTransformCommit?.invoke()
                                pendingTransformCommit = null
                                onTransformDraftPreview(null)
                                activeSubpage = ContextualSubpage.ROOT
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Apply changes",
                            tint = EditorStudioTokens.AccentConfirmGreen,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = activeSubpage.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EditorStudioTokens.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(EditorStudioTokens.ChromeElevated)
                            .border(1.dp, EditorStudioTokens.BorderSubtle, RoundedCornerShape(6.dp))
                            .clickable(enabled = !isBusy, role = Role.Button) {
                                onTransformDraftPreview(null)
                                pendingTransformCommit = null
                                activeSubpage = ContextualSubpage.ROOT
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to tools",
                            tint = EditorStudioTokens.TextPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                } else {
                    // 1. Tick button (exact same 56.dp x 28.dp size as subpages)
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(EditorStudioTokens.AccentConfirmGreen.copy(alpha = 0.20f))
                            .border(1.dp, EditorStudioTokens.AccentConfirmGreen.copy(alpha = 0.60f), RoundedCornerShape(6.dp))
                            .clickable(enabled = !isBusy, role = Role.Button) {
                                activeSubpage = ContextualSubpage.ROOT
                                onEvent(EditorEvent.ClearSelection)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Apply and close inspector",
                            tint = EditorStudioTokens.AccentConfirmGreen,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    // 2. 3-Dots layer order button
                    var layerMenuExpanded by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(EditorStudioTokens.ChromeElevated)
                                .border(1.dp, EditorStudioTokens.BorderSubtle, RoundedCornerShape(6.dp))
                                .clickable(enabled = !isBusy && selected != null, role = Role.Button) {
                                    layerMenuExpanded = true
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Layer order options",
                                tint = EditorStudioTokens.TextPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (selected != null) {
                            DropdownMenu(
                                expanded = layerMenuExpanded,
                                onDismissRequest = { layerMenuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Bring Forward", fontSize = 12.sp) },
                                    onClick = {
                                        layerMenuExpanded = false
                                        onEvent(EditorEvent.ReorderLayerZ(selected.clip.id, 1))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Send Backward", fontSize = 12.sp) },
                                    onClick = {
                                        layerMenuExpanded = false
                                        onEvent(EditorEvent.ReorderLayerZ(selected.clip.id, -1))
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Bring to Front", fontSize = 12.sp) },
                                    onClick = {
                                        layerMenuExpanded = false
                                        onEvent(EditorEvent.ReorderLayerZ(selected.clip.id, 999))
                                    },
                                )
                            }
                        }
                    }
                    // 3. Delete button
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(EditorStudioTokens.AccentDestructive)
                            .clickable(enabled = !isBusy && deleteAction != null, role = Role.Button) {
                                deleteAction?.invoke()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete selected",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = EditorStudioTokens.Hairline)

            AnimatedContent(
                targetState = activeSubpage,
                transitionSpec = {
                    val forward = targetState != ContextualSubpage.ROOT
                    if (forward) {
                        (slideInHorizontally(tween(180, easing = MediaProMotionEasing.SmoothOut)) { it / 5 } + fadeIn(tween(160))) togetherWith
                            (slideOutHorizontally(tween(130)) { -it / 6 } + fadeOut(tween(120)))
                    } else {
                        (slideInHorizontally(tween(180, easing = MediaProMotionEasing.SmoothOut)) { -it / 6 } + fadeIn(tween(160))) togetherWith
                            (slideOutHorizontally(tween(130)) { it / 5 } + fadeOut(tween(120)))
                    }
                },
                label = "contextual_subpage",
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { page ->
                if (page == ContextualSubpage.ROOT || clip == null || selected == null) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 6.dp, top = 6.dp, end = 12.dp, bottom = 52.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (selected?.trackType == TrackType.TEXT && clip != null) {
                            item(key = "inline_text_editor_preview", span = { GridItemSpan(3) }) {
                                val style = clip.textStyle?.sanitized() ?: com.projectmediapro.core.model.TextOverlayStyle()
                                var draftText by remember(clip.id) { mutableStateOf(clip.textContent) }
                                LaunchedEffect(clip.textContent) {
                                    if (clip.textContent != draftText) {
                                        draftText = clip.textContent
                                    }
                                }
                                val previewFont = when (style.fontFamily) {
                                    com.projectmediapro.core.model.TextFontFamily.SANS -> androidx.compose.ui.text.font.FontFamily.SansSerif
                                    com.projectmediapro.core.model.TextFontFamily.SERIF -> androidx.compose.ui.text.font.FontFamily.Serif
                                    com.projectmediapro.core.model.TextFontFamily.MONOSPACE -> androidx.compose.ui.text.font.FontFamily.Monospace
                                    com.projectmediapro.core.model.TextFontFamily.CONDENSED -> androidx.compose.ui.text.font.FontFamily.SansSerif
                                }
                                val previewAlign = when (style.alignment) {
                                    com.projectmediapro.core.model.TextAlignment.LEFT -> TextAlign.Start
                                    com.projectmediapro.core.model.TextAlignment.CENTER -> TextAlign.Center
                                    com.projectmediapro.core.model.TextAlignment.RIGHT -> TextAlign.End
                                }
                                val previewShadow = when {
                                    style.outerGlowEnabled -> androidx.compose.ui.graphics.Shadow(
                                        color = Color(style.outerGlowColorArgb.toInt()).copy(alpha = style.outerGlowStrength.coerceIn(0.15f, 1f)),
                                        offset = androidx.compose.ui.geometry.Offset.Zero,
                                        blurRadius = (style.outerGlowRadius * 1.4f).coerceIn(2f, 28f),
                                    )
                                    style.hasShadow -> androidx.compose.ui.graphics.Shadow(
                                        color = Color(style.shadowColorArgb.toInt()),
                                        offset = androidx.compose.ui.geometry.Offset(style.shadowOffsetX, style.shadowOffsetY),
                                        blurRadius = style.shadowBlurRadius.coerceAtLeast(0f),
                                    )
                                    else -> null
                                }
                                val borderColor = if (style.strokeWidthFraction > 0.001f) {
                                    Color(style.strokeColorArgb.toInt())
                                } else {
                                    EditorStudioTokens.Hairline
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp, max = 96.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (style.hasBackground) Color(style.backgroundColorArgb.toInt())
                                            else EditorStudioTokens.ChromeElevated,
                                        )
                                        .border(
                                            width = if (style.strokeWidthFraction > 0.001f) 1.5.dp else 1.dp,
                                            color = borderColor,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BasicTextField(
                                        value = draftText,
                                        onValueChange = { next ->
                                            draftText = next
                                            onEvent(
                                                EditorEvent.ApplyText(
                                                    text = next,
                                                    style = style,
                                                    clipId = clip.id,
                                                ),
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        textStyle = androidx.compose.ui.text.TextStyle(
                                            color = Color(style.textColorArgb.toInt()),
                                            fontSize = 15.sp,
                                            fontFamily = previewFont,
                                            fontWeight = if (style.isBold) FontWeight.Bold else FontWeight.Normal,
                                            fontStyle = if (style.isItalic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
                                            textAlign = previewAlign,
                                            letterSpacing = (style.letterSpacingEm * 12f).sp,
                                            shadow = previewShadow,
                                        ),
                                        cursorBrush = androidx.compose.ui.graphics.SolidColor(EditorStudioTokens.SelectionGold),
                                        decorationBox = { innerTextField ->
                                            if (draftText.isEmpty()) {
                                                Text(
                                                    text = "Type text here...",
                                                    fontSize = 13.sp,
                                                    color = EditorStudioTokens.TextMuted,
                                                    textAlign = previewAlign,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                            innerTextField()
                                        },
                                    )
                                }
                            }
                        }
                        items(items = tools, key = { it.id }) { item ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (item.highlighted) EditorStudioTokens.SelectionGold.copy(alpha = 0.16f)
                                        else EditorStudioTokens.ChromeElevated,
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (item.highlighted) EditorStudioTokens.SelectionGold.copy(alpha = 0.6f)
                                        else EditorStudioTokens.Hairline,
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                    .alpha(if (!isBusy) 1f else 0.45f)
                                    .clickable(enabled = !isBusy, role = Role.Button, onClick = item.onClick)
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(item.icon, contentDescription = null, tint = item.tint, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = item.label,
                                    fontSize = 10.5.sp,
                                    lineHeight = 12.sp,
                                    color = EditorStudioTokens.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else {
                    when (page) {
                        ContextualSubpage.TRIM -> ContextualTrimSubpage(clip, selected.trackType, playheadProvider, onEvent)
                        ContextualSubpage.COPY -> ContextualCopySubpage(playheadProvider, selected.trackType == TrackType.VIDEO, onEvent)
                        ContextualSubpage.VOLUME -> ContextualVolumeSubpage(clip, onEvent)
                        ContextualSubpage.EFFECTS_HUB -> ContextualEffectsHubSubpage(
                            onOpenAdjustments = { activeSubpage = ContextualSubpage.ADJUSTMENTS },
                            onOpenFilters = { activeSubpage = ContextualSubpage.FILTERS },
                            onOpenFx = { activeSubpage = ContextualSubpage.FX },
                        )
                        ContextualSubpage.ADJUSTMENTS -> if (clip.isFxLayer) {
                            ContextualFxAdjustmentsSubpage(clip, onEvent)
                        } else {
                            ContextualAdjustmentsSubpage(clip, onEvent)
                        }
                        ContextualSubpage.FILTERS -> ContextualFiltersSubpage(clip, onEvent)
                        ContextualSubpage.FX -> ContextualFxSubpage(playheadProvider, onEvent)
                        ContextualSubpage.CHROMA_KEY -> ContextualChromaKeySubpage(clip, onEvent)
                        ContextualSubpage.ANIMATION -> ContextualAnimationSubpage(clip, onEvent)
                        ContextualSubpage.SPEED -> ContextualSpeedSubpage(clip, onEvent)
                        ContextualSubpage.CROP -> ContextualCropSubpage(clip, onEvent)
                        ContextualSubpage.MASK -> ContextualMaskSubpage(clip, onEvent)
                        ContextualSubpage.PAN_ZOOM -> ContextualPanZoomSubpage(
                            clip = clip,
                            editingEnd = panZoomEditingEnd,
                            onEditingEndChange = { panZoomEditingEnd = it },
                            onEvent = onEvent,
                        )
                        ContextualSubpage.TRANSITION -> ContextualTransitionSubpage(clip, onEvent)
                        ContextualSubpage.TRANSFORM -> ContextualTransformSubpage(
                            clip = clip,
                            isOverlayTrack = selected.trackType == TrackType.OVERLAY,
                            onEvent = onEvent,
                            onDraftPreview = onTransformDraftPreview,
                            onRegisterCommit = { commitFn -> pendingTransformCommit = commitFn },
                        )
                        ContextualSubpage.SHAPE_PICKER -> ContextualShapePickerSubpage(clip, onEvent)
                        ContextualSubpage.SHAPE_COLOR -> ContextualShapeColorSubpage(clip, onEvent)
                        ContextualSubpage.SHAPE_OPACITY -> ContextualOpacitySubpage(clip, onEvent)
                        ContextualSubpage.SHAPE_BLEND -> ContextualBlendSubpage(clip, onEvent)
                        ContextualSubpage.SHAPE_BORDER -> ContextualShapeBorderSubpage(clip, onEvent)
                        ContextualSubpage.SHAPE_GLOW -> ContextualShapeGlowSubpage(clip, onEvent)
                        ContextualSubpage.SHAPE_SHADOW -> ContextualShapeShadowSubpage(clip, onEvent)
                        ContextualSubpage.TEXT_COLOR -> ContextualTextColorSubpage(clip, onEvent)
                        ContextualSubpage.TEXT_SHADOW -> ContextualTextShadowSubpage(clip, onEvent)
                        ContextualSubpage.TEXT_BACKGROUND -> ContextualTextBackgroundSubpage(clip, onEvent)
                        ContextualSubpage.TEXT_TRANSFORM -> ContextualTextTransformSubpage(clip, onEvent)
                        ContextualSubpage.TEXT_BORDER -> ContextualTextBorderSubpage(clip, onEvent)
                        ContextualSubpage.TEXT_GLOW -> ContextualTextGlowSubpage(clip, onEvent)
                        ContextualSubpage.TEXT_ALIGNMENT -> ContextualTextAlignmentSubpage(clip, onEvent)
                        ContextualSubpage.TEXT_3D -> ContextualText3dSubpage(clip, onEvent)
                        ContextualSubpage.TEXT_FONTS -> ContextualTextFontsSubpage(clip, onEvent)
                        ContextualSubpage.TEXT_CURVE -> ContextualTextCurveSubpage(clip, onEvent)
                        ContextualSubpage.ROOT -> Unit
                    }
                }
            }
        }
    }
}
