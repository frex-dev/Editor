package com.projectmediapro.app.editor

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Transform
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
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
import com.projectmediapro.core.model.TrackType

/**
 * Pure, unit-testable policy mapping each selection kind to the contextual actions shown in
 * the KineMaster-inspired right-side inspector panel.
 */
object EditorContextualPanelPolicy {
    fun actionIdsFor(kind: ToolbarSelectionKind, isVideoOverlay: Boolean = false): List<String> = when (kind) {
        ToolbarSelectionKind.NONE -> emptyList()
        ToolbarSelectionKind.VIDEO -> listOf(
            "split", "trim", "from_here", "till_here",
            "speed", "volume", "mute", "extract_audio",
            "effects", "animate", "mask", "crop",
            "transform", "freeze", "silence", "duplicate",
            "copy_from", "copy_till",
            "replace", "snapshot", "beats", "delete",
        )
        ToolbarSelectionKind.VIDEO_STILL -> listOf(
            "duration", "animate", "effects", "mask",
            "crop", "transform", "duplicate", "replace", "snapshot", "delete",
        )
        ToolbarSelectionKind.AUDIO -> listOf(
            "split_audio", "audition", "volume", "mute_audio",
            "speed", "from_here", "till_here", "beats",
            "delete",
        )
        ToolbarSelectionKind.OVERLAY -> buildList {
            add("ov_pos")
            add("keyframes")
            add("animate")
            add("mask")
            if (isVideoOverlay) {
                add("chroma")
                add("speed")
            }
            add("ov_timing")
            add("from_here")
            add("till_here")
            add("ov_dup")
            add("ov_reset")
            add("delete")
        }
        ToolbarSelectionKind.TEXT -> listOf(
            "edit_text", "txt_pos", "keyframes", "animate",
            "txt_timing", "from_here", "till_here", "txt_dup",
            "txt_reset", "delete",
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
 * whenever a clip, captions lane, or news overlay is selected.
 */
@Composable
fun EditorContextualPanel(
    loaded: EditorUiState.Loaded,
    playheadProvider: () -> Long,
    onEvent: (EditorEvent) -> Unit,
    onReplaceClip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = loaded.selectedLocation()
    val clip = selected?.clip
    val isBusy = loaded.isBusy
    var activeCategory by remember(clip?.id, loaded.isCaptionsSelected, loaded.selectedNewsOverlayId) {
        mutableStateOf("All")
    }

    val (badgeLabel, badgeColor, clipTitle) = remember(
        selected?.trackType,
        clip?.id,
        clip?.isStillImage,
        clip?.displayName,
        clip?.textContent,
        clip?.mediaUri,
        loaded.isCaptionsSelected,
        loaded.selectedNewsOverlayId,
    ) {
        when {
            selected == null && loaded.isCaptionsSelected ->
                Triple("CAPTIONS", EditorStudioTokens.TrackCaptions, "Subtitles / Lyrics")
            selected == null && loaded.selectedNewsOverlayId != null ->
                Triple("NEWS", EditorStudioTokens.TrackNews, "Broadcast Graphic")
            selected?.trackType == TrackType.VIDEO && clip?.isStillImage == true ->
                Triple("IMAGE", EditorStudioTokens.TrackVideo, clipDisplayLabel(clip))
            selected?.trackType == TrackType.VIDEO ->
                Triple("VIDEO", EditorStudioTokens.TrackVideo, clip?.let(::clipDisplayLabel) ?: "Video")
            selected?.trackType == TrackType.AUDIO ->
                Triple("AUDIO", EditorStudioTokens.TrackAudio, clip?.let(::clipDisplayLabel) ?: "Audio")
            selected?.trackType == TrackType.OVERLAY ->
                Triple(
                    when {
                        clip?.isMorphShape == true -> "SHAPE"
                        clip?.isBrushStroke == true -> "DRAW"
                        else -> "LAYER"
                    },
                    EditorStudioTokens.TrackOverlay,
                    clip?.let(::clipDisplayLabel) ?: "Overlay",
                )
            selected?.trackType == TrackType.TEXT ->
                Triple("TEXT", EditorStudioTokens.TrackText, clip?.textContent?.ifBlank { "Text" } ?: "Text")
            else -> Triple("CLIP", EditorStudioTokens.TextSecondary, "")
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
        clip?.isMorphShape,
        clip?.isBrushStroke,
        clip?.muted,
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
                selected?.trackType == TrackType.VIDEO && clip != null && clip.isStillImage -> {
                    add(ContextualToolItem("duration", "Duration", Icons.Rounded.Schedule, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.OpenTrim) })
                    add(ContextualToolItem("animate", "Animation", Icons.Rounded.AutoAwesome, EditorStudioTokens.TrackVoice, clip.hasActiveAnimation) { onEvent(EditorEvent.OpenClipAnimation) })
                    add(ContextualToolItem("effects", "Effects", Icons.Rounded.AutoFixHigh, EditorStudioTokens.TrackOverlay) { onEvent(EditorEvent.OpenClipEffects) })
                    add(ContextualToolItem("mask", "Mask", Icons.Rounded.CropFree, EditorStudioTokens.TrackVideo, clip.hasActiveMask) { onEvent(EditorEvent.OpenClipMask) })
                    add(ContextualToolItem("crop", "Crop", Icons.Rounded.Crop, EditorStudioTokens.TextPrimary, clip.hasActiveCrop) { onEvent(EditorEvent.OpenCrop) })
                    add(ContextualToolItem("transform", "Transform", Icons.Rounded.Transform) { onEvent(EditorEvent.OpenTransform) })
                    add(ContextualToolItem("duplicate", "Duplicate", Icons.Rounded.ContentCopy, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.DuplicateSelected) })
                    add(ContextualToolItem("replace", "Replace", Icons.Rounded.SwapHoriz, onClick = onReplaceClip))
                    add(ContextualToolItem("snapshot", "Snapshot", Icons.Rounded.CameraAlt) { onEvent(EditorEvent.SaveFrameSnapshot(playheadProvider())) })
                    add(ContextualToolItem("delete", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.RequestRemoveClip(clip.id)) })
                }
                selected?.trackType == TrackType.VIDEO && clip != null -> {
                    add(ContextualToolItem("split", "Split", Icons.Rounded.ContentCut, EditorStudioTokens.SelectionGold) { onEvent(EditorEvent.SplitAtPlayhead(playheadProvider())) })
                    add(ContextualToolItem("trim", "Trim", Icons.Rounded.Tune, EditorStudioTokens.SelectionGold) { onEvent(EditorEvent.OpenTrim) })
                    add(ContextualToolItem("from_here", "Trim Left", Icons.Rounded.FirstPage, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.TrimLeftToPlayhead(playheadProvider())) })
                    add(ContextualToolItem("till_here", "Trim Right", Icons.Rounded.LastPage, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.TrimRightToPlayhead(playheadProvider())) })
                    add(ContextualToolItem("speed", "Speed", Icons.Rounded.Speed) { onEvent(EditorEvent.OpenSpeed) })
                    add(ContextualToolItem("volume", "Volume", Icons.AutoMirrored.Rounded.VolumeUp, EditorStudioTokens.TrackAudio) { onEvent(EditorEvent.OpenVolume) })
                    add(
                        ContextualToolItem(
                            id = "mute",
                            label = if (clip.muted) "Unmute" else "Mute",
                            icon = if (clip.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            tint = if (clip.muted) EditorStudioTokens.AccentDestructive else EditorStudioTokens.TextPrimary,
                            highlighted = clip.muted,
                        ) { onEvent(EditorEvent.ToggleSelectedMute) },
                    )
                    add(ContextualToolItem("extract_audio", "Extract Audio", Icons.Rounded.AudioFile, EditorStudioTokens.TrackAudio) { onEvent(EditorEvent.ExtractAudioFromSelected) })
                    add(ContextualToolItem("effects", "Effects", Icons.Rounded.AutoFixHigh, EditorStudioTokens.TrackOverlay) { onEvent(EditorEvent.OpenClipEffects) })
                    add(ContextualToolItem("animate", "Animation", Icons.Rounded.AutoAwesome, EditorStudioTokens.TrackVoice, clip.hasActiveAnimation) { onEvent(EditorEvent.OpenClipAnimation) })
                    add(ContextualToolItem("mask", "Mask", Icons.Rounded.CropFree, EditorStudioTokens.TrackVideo, clip.hasActiveMask) { onEvent(EditorEvent.OpenClipMask) })
                    add(ContextualToolItem("crop", "Crop", Icons.Rounded.Crop, EditorStudioTokens.TextPrimary, clip.hasActiveCrop) { onEvent(EditorEvent.OpenCrop) })
                    add(ContextualToolItem("transform", "Transform", Icons.Rounded.Transform) { onEvent(EditorEvent.OpenTransform) })
                    add(ContextualToolItem("freeze", "Freeze", Icons.Rounded.AcUnit) { onEvent(EditorEvent.OpenFreezeFrame) })
                    add(ContextualToolItem("silence", "Silence Cut", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackAudio) { onEvent(EditorEvent.OpenSilenceCut) })
                    add(ContextualToolItem("duplicate", "Duplicate", Icons.Rounded.ContentCopy, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.DuplicateSelected) })
                    add(ContextualToolItem("copy_from", "Copy From", Icons.Rounded.ContentCopy) { onEvent(EditorEvent.CopyFromHere(playheadProvider())) })
                    add(ContextualToolItem("copy_till", "Copy Till", Icons.Rounded.ContentCopy) { onEvent(EditorEvent.CopyTillHere(playheadProvider())) })
                    add(ContextualToolItem("replace", "Replace", Icons.Rounded.SwapHoriz, onClick = onReplaceClip))
                    add(ContextualToolItem("snapshot", "Snapshot", Icons.Rounded.CameraAlt) { onEvent(EditorEvent.SaveFrameSnapshot(playheadProvider())) })
                    add(ContextualToolItem("beats", "Beats", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackText) { onEvent(EditorEvent.OpenBeats) })
                    add(ContextualToolItem("delete", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.RequestRemoveClip(clip.id)) })
                }
                selected?.trackType == TrackType.AUDIO && clip != null -> {
                    add(ContextualToolItem("split_audio", "Split", Icons.Rounded.ContentCut, EditorStudioTokens.SelectionGold) { onEvent(EditorEvent.SplitSelectedAudioAtPlayhead(playheadProvider())) })
                    add(ContextualToolItem("audition", "Audition", Icons.Rounded.Headphones, EditorStudioTokens.TrackAudio) { onEvent(EditorEvent.AuditionSelectedAudioClip) })
                    add(ContextualToolItem("volume", "Volume & EQ", Icons.AutoMirrored.Rounded.VolumeUp, EditorStudioTokens.TrackAudio) { onEvent(EditorEvent.OpenVolume) })
                    add(
                        ContextualToolItem(
                            id = "mute_audio",
                            label = if (clip.muted) "Unmute" else "Mute",
                            icon = if (clip.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            tint = if (clip.muted) EditorStudioTokens.AccentDestructive else EditorStudioTokens.TextPrimary,
                            highlighted = clip.muted,
                        ) { onEvent(EditorEvent.ToggleSelectedMute) },
                    )
                    add(ContextualToolItem("speed", "Speed", Icons.Rounded.Speed) { onEvent(EditorEvent.OpenSpeed) })
                    add(ContextualToolItem("from_here", "Trim Left", Icons.Rounded.FirstPage, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.TrimLeftToPlayhead(playheadProvider())) })
                    add(ContextualToolItem("till_here", "Trim Right", Icons.Rounded.LastPage, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.TrimRightToPlayhead(playheadProvider())) })
                    add(ContextualToolItem("beats", "Beats", Icons.Rounded.GraphicEq, EditorStudioTokens.TrackText) { onEvent(EditorEvent.OpenBeats) })
                    add(ContextualToolItem("delete", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.RequestRemoveClip(clip.id)) })
                }
                selected?.trackType == TrackType.OVERLAY && clip != null -> {
                    if (clip.isMorphShape) {
                        add(ContextualToolItem("edit_shape", "Edit Shape", Icons.Rounded.Category, EditorStudioTokens.TrackCaptions) { onEvent(EditorEvent.OpenEditMorphShape) })
                    }
                    if (clip.isBrushStroke) {
                        add(ContextualToolItem("edit_draw", "Edit Draw", Icons.Rounded.Edit, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.OpenEditBrushStroke) })
                    }
                    add(ContextualToolItem("ov_pos", "Transform", Icons.Rounded.Tune, EditorStudioTokens.TrackOverlay) { onEvent(EditorEvent.OpenOverlayPosition) })
                    add(ContextualToolItem("keyframes", "Keyframes", Icons.Rounded.AutoFixHigh, EditorStudioTokens.SelectionGold, clip.hasKeyframes) { onEvent(EditorEvent.OpenKeyframes) })
                    add(ContextualToolItem("animate", "Animation", Icons.Rounded.AutoAwesome, EditorStudioTokens.TrackVoice, clip.hasActiveAnimation) { onEvent(EditorEvent.OpenClipAnimation) })
                    add(ContextualToolItem("mask", "Mask", Icons.Rounded.CropFree, EditorStudioTokens.TrackVideo, clip.hasActiveMask) { onEvent(EditorEvent.OpenClipMask) })
                    if (clip.isVideo) {
                        add(ContextualToolItem("chroma", "Chroma Key", Icons.Rounded.Key, EditorStudioTokens.TrackAudio, clip.hasActiveChromaKey) { onEvent(EditorEvent.OpenChromaKey) })
                        add(ContextualToolItem("speed", "Speed", Icons.Rounded.Speed) { onEvent(EditorEvent.OpenSpeed) })
                    }
                    add(ContextualToolItem("ov_timing", "Timing", Icons.Rounded.Schedule) { onEvent(EditorEvent.OpenOverlayTiming) })
                    add(ContextualToolItem("from_here", "Trim Left", Icons.Rounded.FirstPage, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.TrimLeftToPlayhead(playheadProvider())) })
                    add(ContextualToolItem("till_here", "Trim Right", Icons.Rounded.LastPage, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.TrimRightToPlayhead(playheadProvider())) })
                    add(ContextualToolItem("ov_dup", "Duplicate", Icons.Rounded.ContentCopy, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.DuplicateSelected) })
                    add(ContextualToolItem("ov_reset", "Reset", Icons.Rounded.Refresh) { onEvent(EditorEvent.ResetSelectedTransform) })
                    add(ContextualToolItem("delete", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.RequestRemoveClip(clip.id)) })
                }
                selected?.trackType == TrackType.TEXT && clip != null -> {
                    add(ContextualToolItem("edit_text", "Edit Text", Icons.Rounded.Title, EditorStudioTokens.TrackText) { onEvent(EditorEvent.OpenEditText) })
                    add(ContextualToolItem("txt_pos", "Transform", Icons.Rounded.Tune, EditorStudioTokens.TrackText) { onEvent(EditorEvent.OpenTextPosition) })
                    add(ContextualToolItem("keyframes", "Keyframes", Icons.Rounded.AutoFixHigh, EditorStudioTokens.SelectionGold, clip.hasKeyframes) { onEvent(EditorEvent.OpenKeyframes) })
                    add(ContextualToolItem("animate", "Animation", Icons.Rounded.AutoAwesome, EditorStudioTokens.TrackVoice, clip.hasActiveAnimation) { onEvent(EditorEvent.OpenClipAnimation) })
                    add(ContextualToolItem("txt_timing", "Timing", Icons.Rounded.Schedule) { onEvent(EditorEvent.OpenTextTiming) })
                    add(ContextualToolItem("from_here", "Trim Left", Icons.Rounded.FirstPage, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.TrimLeftToPlayhead(playheadProvider())) })
                    add(ContextualToolItem("till_here", "Trim Right", Icons.Rounded.LastPage, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.TrimRightToPlayhead(playheadProvider())) })
                    add(ContextualToolItem("txt_dup", "Duplicate", Icons.Rounded.ContentCopy, EditorStudioTokens.TrackVideo) { onEvent(EditorEvent.DuplicateSelected) })
                    add(ContextualToolItem("txt_reset", "Reset", Icons.Rounded.Refresh) { onEvent(EditorEvent.ResetSelectedTransform) })
                    add(ContextualToolItem("delete", "Delete", Icons.Rounded.Delete, EditorStudioTokens.AccentDestructive) { onEvent(EditorEvent.RequestRemoveClip(clip.id)) })
                }
            }
        }
    }

    Surface(
        color = EditorStudioTokens.ChromePanel,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Contextual header: Done/Back + Clip badge + Quick Delete
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .background(EditorStudioTokens.ChromeBar)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { onEvent(EditorEvent.ClearSelection) },
                    enabled = !isBusy,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Apply and close inspector",
                        tint = EditorStudioTokens.AccentConfirmGreen,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(badgeColor.copy(alpha = 0.2f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = badgeLabel,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = clipTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = EditorStudioTokens.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (deleteAction != null) {
                    IconButton(
                        onClick = deleteAction,
                        enabled = !isBusy,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = "Delete selected",
                            tint = EditorStudioTokens.AccentDestructive,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            HorizontalDivider(color = EditorStudioTokens.Hairline)

            // Fantom Studio v2 focused inspector category tabs inside existing panel
            val categories = listOf("All", "Animation", "Speed", "Trim", "Effects")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(EditorStudioTokens.ChromeBar)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                categories.forEach { cat ->
                    val selectedCat = activeCategory == cat
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (selectedCat) {
                                    EditorStudioTokens.AccentConfirmGreen.copy(alpha = 0.22f)
                                } else {
                                    EditorStudioTokens.ChromeElevated
                                },
                            )
                            .border(
                                width = 1.dp,
                                color = if (selectedCat) {
                                    EditorStudioTokens.AccentConfirmGreen.copy(alpha = 0.7f)
                                } else {
                                    EditorStudioTokens.Hairline
                                },
                                shape = RoundedCornerShape(4.dp),
                            )
                            .clickable { activeCategory = cat }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = cat,
                            fontSize = 10.sp,
                            fontWeight = if (selectedCat) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selectedCat) EditorStudioTokens.AccentConfirmGreen else EditorStudioTokens.TextSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }
            HorizontalDivider(color = EditorStudioTokens.Hairline)

            val filteredTools = remember(tools, activeCategory) {
                when (activeCategory) {
                    "Animation" -> tools.filter { it.id in setOf("animate", "keyframes", "transform", "ov_pos", "txt_pos") }
                    "Speed" -> tools.filter { it.id in setOf("speed", "duration", "ov_timing", "txt_timing") }
                    "Trim" -> tools.filter { it.id in setOf("split", "split_audio", "trim", "from_here", "till_here", "duration", "ov_timing", "txt_timing", "freeze", "silence") }
                    "Effects" -> tools.filter { it.id in setOf("effects", "mask", "crop", "chroma", "edit_text", "edit_shape", "edit_draw", "edit_captions", "edit_news") }
                    else -> tools
                }.ifEmpty { tools }
            }

            // Compact 2-column contextual tool grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                items(
                    items = filteredTools,
                    key = { it.id },
                ) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(
                                if (item.highlighted) {
                                    EditorStudioTokens.SelectionGold.copy(alpha = 0.16f)
                                } else {
                                    EditorStudioTokens.ChromeElevated
                                },
                            )
                            .border(
                                width = 1.dp,
                                color = if (item.highlighted) {
                                    EditorStudioTokens.SelectionGold.copy(alpha = 0.6f)
                                } else {
                                    EditorStudioTokens.Hairline
                                },
                                shape = RoundedCornerShape(6.dp),
                            )
                            .alpha(if (!isBusy) 1f else 0.45f)
                            .clickable(
                                enabled = !isBusy,
                                role = Role.Button,
                                onClick = item.onClick,
                            )
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = null,
                            tint = item.tint,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            color = EditorStudioTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

private fun clipDisplayLabel(clip: com.projectmediapro.core.model.Clip): String =
    clip.textContent.takeIf { it.isNotBlank() }
        ?: clip.displayName.takeIf { it.isNotBlank() }
        ?: clip.mediaUri.substringAfterLast('/').ifBlank { "Clip" }
