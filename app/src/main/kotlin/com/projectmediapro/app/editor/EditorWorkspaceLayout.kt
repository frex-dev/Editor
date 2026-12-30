package com.projectmediapro.app.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import com.projectmediapro.core.model.TrackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import com.projectmediapro.app.R
import com.projectmediapro.app.data.media.ProjectMediaStorage
import com.projectmediapro.app.data.media.VoiceoverRecorder
import com.projectmediapro.app.playback.PlaybackDiagnostic
import com.projectmediapro.app.playback.StudioPlaybackEngine
import com.projectmediapro.core.designsystem.theme.MediaProMotionEasing
import com.projectmediapro.core.designsystem.theme.MediaProTransitions
import kotlinx.coroutines.flow.StateFlow

/**
 * Forced dark charcoal Material color scheme scoped strictly to the editing workspace so all
 * docked panels, dialogs, sliders, and sheets match the studio aesthetic even if the rest of
 * the app uses Light theme.
 */
internal val EditorStudioColorScheme = darkColorScheme(
    primary = EditorStudioTokens.TrackVideo,
    onPrimary = Color(0xFF031926),
    primaryContainer = Color(0xFF14364B),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = EditorStudioTokens.TrackOverlay,
    onSecondary = Color(0xFF120E2E),
    secondaryContainer = Color(0xFF282348),
    onSecondaryContainer = Color(0xFFEDE9FE),
    tertiary = EditorStudioTokens.SelectionGold,
    onTertiary = Color(0xFF1A1500),
    tertiaryContainer = Color(0xFF3F3205),
    onTertiaryContainer = Color(0xFFFEF08A),
    background = EditorStudioTokens.PreviewVoid,
    onBackground = EditorStudioTokens.TextPrimary,
    surface = EditorStudioTokens.ChromePanel,
    onSurface = EditorStudioTokens.TextPrimary,
    surfaceVariant = EditorStudioTokens.ChromeElevated,
    onSurfaceVariant = EditorStudioTokens.TextSecondary,
    surfaceContainerLowest = EditorStudioTokens.TimelineBackground,
    surfaceContainerLow = EditorStudioTokens.ChromeBar,
    surfaceContainer = EditorStudioTokens.ChromePanel,
    surfaceContainerHigh = EditorStudioTokens.ChromeElevated,
    surfaceContainerHighest = EditorStudioTokens.ChromePressed,
    outline = EditorStudioTokens.BorderStrong,
    outlineVariant = EditorStudioTokens.Hairline,
    error = EditorStudioTokens.AccentDestructive,
    onError = Color(0xFF320505),
    errorContainer = Color(0xFF4C1414),
    onErrorContainer = Color(0xFFFEE2E2),
    scrim = Color(0xCC000000),
)

/**
 * Compact KineMaster-inspired studio top toolbar (`42dp`):
 * Back button, project title, Undo, Redo, Save as Template, and Export button on upper-right.
 */
@Composable
fun EditorStudioTopBar(
    uiState: EditorUiState,
    onNavigateBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSaveAsTemplate: () -> Unit,
    onExport: () -> Unit,
) {
    val loaded = uiState as? EditorUiState.Loaded
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EditorStudioTokens.ChromeBar),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(EditorStudioTokens.TopBarHeight)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onNavigateBack,
                enabled = loaded?.isBusy != true,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_navigate_back),
                    tint = EditorStudioTokens.TextPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = loaded?.project?.title ?: stringResource(R.string.editor_title_fallback),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = EditorStudioTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            )
            if (loaded != null) {
                IconButton(
                    onClick = onUndo,
                    enabled = loaded.canUndo && !loaded.isBusy,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.cd_undo),
                        tint = if (loaded.canUndo && !loaded.isBusy) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = onRedo,
                    enabled = loaded.canRedo && !loaded.isBusy,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = stringResource(R.string.cd_redo),
                        tint = if (loaded.canRedo && !loaded.isBusy) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = onSaveAsTemplate,
                    enabled = !loaded.isBusy,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DashboardCustomize,
                        contentDescription = "Save as Template",
                        tint = if (!loaded.isBusy) EditorStudioTokens.TextSecondary else EditorStudioTokens.TextMuted.copy(alpha = 0.45f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            if (!loaded.isBusy) EditorStudioTokens.AccentExport else EditorStudioTokens.ChromeElevated,
                        )
                        .alpha(if (!loaded.isBusy) 1f else 0.5f)
                        .clickable(
                            enabled = !loaded.isBusy,
                            role = Role.Button,
                            onClick = onExport,
                        )
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FileUpload,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.editor_export_confirm),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
        HorizontalDivider(color = EditorStudioTokens.Hairline)
    }
}

/**
 * Primary KineMaster-inspired landscape editing workspace:
 * - Upper Left: Large centered video preview with black backdrop and transport bar below.
 * - Upper Right: Circular radial editing menu (or contextual clip inspector when selected).
 * - Slim horizontal drag divider between upper workspace and timeline.
 * - Bottom: Full-width multi-track timeline with filmstrip thumbnails and waveforms.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun EditorLandscapeWorkspace(
    loaded: EditorUiState.Loaded,
    engine: StudioPlaybackEngine,
    playheadFlow: StateFlow<Long>,
    isPlayingFlow: StateFlow<Boolean>,
    masterMutedFlow: StateFlow<Boolean>,
    diagnosticFlow: StateFlow<PlaybackDiagnostic?>,
    totalHeightPx: Float,
    maxWidthDp: Dp,
    timelineFraction: Float,
    onTimelineFractionChange: (Float) -> Unit,
    lastMissingCount: Int,
    onEvent: (EditorEvent) -> Unit,
    onPickVideo: () -> Unit,
    onPickAudio: () -> Unit,
    onPickOverlay: () -> Unit,
    onReplaceClip: () -> Unit,
    onSaveAsTemplate: () -> Unit,
) {
    val hasSelection = loaded.selectedClipId != null ||
        loaded.isCaptionsSelected ||
        loaded.selectedNewsOverlayId != null
    val selectedTrackType = loaded.selectedLocation()?.trackType
    val isOverlayLayerSelected = selectedTrackType == TrackType.OVERLAY ||
        selectedTrackType == TrackType.TEXT ||
        loaded.selectedNewsOverlayId != null
    val isPlaying by isPlayingFlow.collectAsState()
    // Slightly wider right panel towards the left per Fantom Studio v2 workspace spec
    val rightPaneWidth = (maxWidthDp * 0.28f).coerceIn(192.dp, 268.dp)
    val clampedTimelineFraction = timelineFraction.coerceIn(0.24f, 0.64f)
    var magneticSnapEnabled by remember { mutableStateOf(true) }
    var topLayersExpanded by remember { mutableStateOf(false) }

    Row(modifier = Modifier.fillMaxSize()) {
        EditorLeftVerticalToolbar(
            hasKeyframeTarget = isOverlayLayerSelected,
            canUndo = loaded.canUndo && !loaded.isBusy,
            canRedo = loaded.canRedo && !loaded.isBusy,
            snapEnabled = magneticSnapEnabled,
            topLayersExpanded = topLayersExpanded,
            onCapture = { onEvent(EditorEvent.SaveFrameSnapshot(playheadFlow.value)) },
            onSettings = { onEvent(EditorEvent.OpenCanvas) },
            onUndo = { onEvent(EditorEvent.Undo) },
            onRedo = { onEvent(EditorEvent.Redo) },
            onAddKeyframe = {
                onEvent(EditorEvent.AddKeyframeAtPlayhead(playheadFlow.value))
            },
            onRemoveKeyframe = {
                onEvent(EditorEvent.RemoveKeyframeAtPlayhead(playheadFlow.value))
            },
            onToggleTopAlign = {
                topLayersExpanded = !topLayersExpanded
            },
            onPrev = {
                val clip = loaded.selectedLocation()?.clip
                if (clip != null) {
                    onEvent(EditorEvent.SeekTimeline(clip.startTimeMs, isScrubbing = false))
                } else {
                    onEvent(EditorEvent.JumpToStart)
                }
            },
            onNext = {
                val clip = loaded.selectedLocation()?.clip
                if (clip != null) {
                    onEvent(EditorEvent.SeekTimeline((clip.startTimeMs + clip.durationMs.coerceAtLeast(0L)), isScrubbing = false))
                } else {
                    onEvent(EditorEvent.JumpToEnd)
                }
            },
            onToggleSnap = { magneticSnapEnabled = !magneticSnapEnabled },
        )

        VerticalDivider(color = EditorStudioTokens.Hairline)

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
        AnimatedVisibility(
            visible = loaded.missingMediaCount > 0,
            enter = MediaProTransitions.bannerEnter,
            exit = MediaProTransitions.bannerExit,
        ) {
            MissingMediaBanner(
                missingCount = lastMissingCount,
                onRemoveMissing = { onEvent(EditorEvent.RemoveMissingMediaClips) },
            )
        }

        // Upper Workspace Row: Left Vertical Toolbar + Preview Stage + Radial Menu / Contextual Inspector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (topLayersExpanded) 0.30f else (1f - clampedTimelineFraction)),
        ) {

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(EditorStudioTokens.PreviewVoid),
            ) {
                EditorPreviewStage(
                    loaded = loaded,
                    engine = engine,
                    playheadFlow = playheadFlow,
                    isPlayingFlow = isPlayingFlow,
                    masterMutedFlow = masterMutedFlow,
                    diagnosticFlow = diagnosticFlow,
                    onEvent = onEvent,
                    compactLandscape = true,
                )
            }

            VerticalDivider(color = EditorStudioTokens.Hairline)

            Box(
                modifier = Modifier
                    .width(rightPaneWidth)
                    .fillMaxHeight()
                    .background(EditorStudioTokens.ChromePanel),
            ) {
                AnimatedContent(
                    targetState = hasSelection,
                    transitionSpec = {
                        fadeIn(tween(150, easing = MediaProMotionEasing.SmoothOut)) togetherWith
                            fadeOut(tween(100))
                    },
                    label = "right_pane_mode",
                ) { showContextual ->
                    if (showContextual) {
                        EditorContextualPanel(
                            loaded = loaded,
                            playheadProvider = { playheadFlow.value },
                            onEvent = onEvent,
                            onReplaceClip = onReplaceClip,
                        )
                    } else {
                        EditorRadialMenu(
                            loaded = loaded,
                            playheadProvider = { playheadFlow.value },
                            onEvent = onEvent,
                            onPickVideo = onPickVideo,
                            onPickAudio = onPickAudio,
                            onPickOverlay = onPickOverlay,
                            onSaveAsTemplate = onSaveAsTemplate,
                        )
                    }
                }

                Surface(
                    onClick = { onEvent(EditorEvent.TogglePlayPause) },
                    shape = CircleShape,
                    color = if (isPlaying) {
                        EditorStudioTokens.ChromeElevated
                    } else {
                        EditorStudioTokens.AccentExport
                    },
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) {
                                Icons.Rounded.Pause
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }
            }
        }

        // Slim draggable horizontal divider between preview workspace and timeline
        StudioTimelineResizeBar(
            onDragDeltaPx = { dy ->
                val deltaFraction = -dy / totalHeightPx.coerceAtLeast(1f)
                onTimelineFractionChange((clampedTimelineFraction + deltaFraction).coerceIn(0.24f, 0.64f))
            },
            onStepFraction = { delta ->
                onTimelineFractionChange((clampedTimelineFraction + delta).coerceIn(0.24f, 0.64f))
            },
        )

        // Full-width bottom multi-track timeline
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (topLayersExpanded) 0.70f else clampedTimelineFraction)
                .background(EditorStudioTokens.TimelineBackground),
        ) {
            EditorMultiTrackTimeline(
                loaded = loaded,
                playheadFlow = playheadFlow,
                onEvent = onEvent,
                snapEnabled = magneticSnapEnabled,
            )
        }
        }
    }
}

/**
 * Side-by-side landscape editing view when a live visual tuning panel (Effects, Animation,
 * Speed, Mask, Chroma Key, Position, Captions, News) is open next to the live preview.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun EditorStudioDockedWorkspace(
    loaded: EditorUiState.Loaded,
    engine: StudioPlaybackEngine,
    playheadFlow: StateFlow<Long>,
    isPlayingFlow: StateFlow<Boolean>,
    masterMutedFlow: StateFlow<Boolean>,
    diagnosticFlow: StateFlow<PlaybackDiagnostic?>,
    mediaStorage: ProjectMediaStorage,
    lastMissingCount: Int,
    onEvent: (EditorEvent) -> Unit,
    onImportSrt: () -> Unit,
    newVoiceoverRecorder: ((String) -> VoiceoverRecorder)?,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = loaded.missingMediaCount > 0,
            enter = MediaProTransitions.bannerEnter,
            exit = MediaProTransitions.bannerExit,
        ) {
            MissingMediaBanner(
                missingCount = lastMissingCount,
                onRemoveMissing = { onEvent(EditorEvent.RemoveMissingMediaClips) },
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .weight(0.56f)
                    .fillMaxHeight()
                    .background(EditorStudioTokens.PreviewVoid),
            ) {
                EditorPreviewStage(
                    loaded = loaded,
                    engine = engine,
                    playheadFlow = playheadFlow,
                    isPlayingFlow = isPlayingFlow,
                    masterMutedFlow = masterMutedFlow,
                    diagnosticFlow = diagnosticFlow,
                    onEvent = onEvent,
                    compactLandscape = true,
                )
            }
            VerticalDivider(color = EditorStudioTokens.Hairline)
            Surface(
                color = EditorStudioTokens.ChromePanel,
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight(),
            ) {
                EditorDockedPanelHost(
                    loaded = loaded,
                    playheadFlow = playheadFlow,
                    mediaStorage = mediaStorage,
                    onEvent = onEvent,
                    onImportSrt = onImportSrt,
                    newVoiceoverRecorder = newVoiceoverRecorder,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun StudioTimelineResizeBar(
    onDragDeltaPx: (Float) -> Unit,
    onStepFraction: (Float) -> Unit,
) {
    val currentOnDragDeltaPx by rememberUpdatedState(onDragDeltaPx)
    val currentOnStepFraction by rememberUpdatedState(onStepFraction)
    val resizeCd = stringResource(R.string.cd_timeline_resize_handle)
    val expandTimelineLabel = stringResource(R.string.cd_timeline_expand_action)
    val expandPreviewLabel = stringResource(R.string.cd_preview_expand_action)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(EditorStudioTokens.ResizeHandleVisualHeight)
            .background(EditorStudioTokens.ChromeBar)
            .border(width = 0.5.dp, color = EditorStudioTokens.Hairline)
            .semantics {
                contentDescription = resizeCd
                customActions = listOf(
                    CustomAccessibilityAction(expandTimelineLabel) {
                        currentOnStepFraction(0.06f)
                        true
                    },
                    CustomAccessibilityAction(expandPreviewLabel) {
                        currentOnStepFraction(-0.06f)
                        true
                    },
                )
            }
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    currentOnDragDeltaPx(dragAmount)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(EditorStudioTokens.BorderStrong),
        )
    }
}


/**
 * KineMaster-inspired left vertical utility toolbar.
 * Shows Capture, Settings, Undo, Redo when idle; replaces Undo/Redo with keyframe + / -
 * controls when a clip or layer is selected.
 */
@Composable
private fun EditorLeftVerticalToolbar(
    hasKeyframeTarget: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    snapEnabled: Boolean,
    topLayersExpanded: Boolean,
    onCapture: () -> Unit,
    onSettings: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAddKeyframe: () -> Unit,
    onRemoveKeyframe: () -> Unit,
    onToggleTopAlign: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleSnap: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .width(48.dp)
            .fillMaxHeight()
            .background(EditorStudioTokens.ChromeBar)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        IconButton(
            onClick = onCapture,
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
        ) {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = "Capture frame",
                tint = EditorStudioTokens.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = onSettings,
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
        ) {
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = "Project settings",
                tint = EditorStudioTokens.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        if (hasKeyframeTarget) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onAddKeyframe),
                contentAlignment = Alignment.Center,
            ) {
                KeyframeDiamondSymbol(
                    isAdd = true,
                    color = accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(EditorStudioTokens.AccentDestructive.copy(alpha = 0.14f))
                    .border(1.dp, EditorStudioTokens.AccentDestructive.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onRemoveKeyframe),
                contentAlignment = Alignment.Center,
            ) {
                KeyframeDiamondSymbol(
                    isAdd = false,
                    color = EditorStudioTokens.AccentDestructive,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (canUndo) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = canRedo,
                modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (canRedo) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (topLayersExpanded) accent.copy(alpha = 0.16f) else Color.Transparent)
                .clickable(onClick = onToggleTopAlign),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.VerticalAlignTop,
                contentDescription = "Expand layers to top",
                tint = if (topLayersExpanded) accent else EditorStudioTokens.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = onPrev,
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous clip or start",
                tint = EditorStudioTokens.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = onNext,
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(8.dp)),
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next clip or end",
                tint = EditorStudioTokens.TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (snapEnabled) accent.copy(alpha = 0.16f) else Color.Transparent)
                .border(
                    width = if (snapEnabled) 1.dp else 0.dp,
                    color = if (snapEnabled) accent.copy(alpha = 0.45f) else Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                )
                .clickable(onClick = onToggleSnap)
                .padding(horizontal = 5.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorseshoeMagnetSymbol(
                color = if (snapEnabled) accent else EditorStudioTokens.TextMuted,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Snap",
                fontSize = 8.sp,
                fontWeight = if (snapEnabled) FontWeight.SemiBold else FontWeight.Normal,
                color = if (snapEnabled) accent else EditorStudioTokens.TextMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun KeyframeDiamondSymbol(
    isAdd: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) * 0.42f
        val diamond = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + r, cy)
            lineTo(cx, cy + r)
            lineTo(cx - r, cy)
            close()
        }
        drawPath(
            path = diamond,
            color = color.copy(alpha = 0.16f),
        )
        drawPath(
            path = diamond,
            color = color,
            style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round),
        )
        val arm = r * 0.42f
        val strokeW = 1.9.dp.toPx()
        drawLine(
            color = color,
            start = Offset(cx - arm, cy),
            end = Offset(cx + arm, cy),
            strokeWidth = strokeW,
            cap = StrokeCap.Round,
        )
        if (isAdd) {
            drawLine(
                color = color,
                start = Offset(cx, cy - arm),
                end = Offset(cx, cy + arm),
                strokeWidth = strokeW,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun HorseshoeMagnetSymbol(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = 2.0.dp.toPx()
        val leftX = w * 0.24f
        val rightX = w * 0.76f
        val topY = h * 0.16f
        val curveTopY = h * 0.50f
        val bottomY = h * 0.84f
        val path = Path().apply {
            moveTo(leftX, topY)
            lineTo(leftX, curveTopY)
            cubicTo(
                leftX, bottomY,
                rightX, bottomY,
                rightX, curveTopY,
            )
            lineTo(rightX, topY)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeW, cap = StrokeCap.Butt, join = StrokeJoin.Round),
        )
        // Pole tips
        drawLine(
            color = color,
            start = Offset(leftX - strokeW * 0.4f, topY + strokeW * 0.7f),
            end = Offset(leftX + strokeW * 0.4f, topY + strokeW * 0.7f),
            strokeWidth = strokeW * 1.1f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = color,
            start = Offset(rightX - strokeW * 0.4f, topY + strokeW * 0.7f),
            end = Offset(rightX + strokeW * 0.4f, topY + strokeW * 0.7f),
            strokeWidth = strokeW * 1.1f,
            cap = StrokeCap.Round,
        )
    }
}
