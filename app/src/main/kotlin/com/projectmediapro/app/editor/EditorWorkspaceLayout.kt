package com.projectmediapro.app.editor

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.foundation.shape.CircleShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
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
import com.projectmediapro.app.playback.LiveAudioMeterBus
import com.projectmediapro.app.playback.PlaybackDiagnostic
import com.projectmediapro.app.playback.StudioPlaybackEngine
import com.projectmediapro.core.designsystem.theme.MediaProMotionEasing
import com.projectmediapro.core.designsystem.theme.MediaProTransitions
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay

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
    onNavigateBack: () -> Unit = {},
    isCapturingPreview: Boolean = false,
    onStageBoundsChanged: PreviewBoundsCallback? = null,
) {
    val hasSelection = loaded.selectedClipId != null ||
        loaded.isCaptionsSelected ||
        loaded.selectedNewsOverlayId != null
    val selectedTrackType = loaded.selectedLocation()?.trackType
    val isOverlayLayerSelected = selectedTrackType == TrackType.OVERLAY ||
        selectedTrackType == TrackType.TEXT ||
        loaded.selectedNewsOverlayId != null
    // Fixed right menu pane width so selecting/deselecting layers never stretches the menu box
    // or forces AndroidViewHolder/TextureView relayout stalls on the preview surface.
    val rightPaneWidth = (maxWidthDp * 0.31f).coerceIn(218.dp, 296.dp)
    val clampedTimelineFraction = timelineFraction.coerceIn(0.24f, 0.64f)
    var magneticSnapEnabled by remember { mutableStateOf(true) }
    var topLayersExpanded by remember { mutableStateOf(false) }
    var isFullscreenPreview by remember { mutableStateOf(false) }
    BackHandler(enabled = isFullscreenPreview) { isFullscreenPreview = false }
    var requestedSubpage by remember { mutableStateOf<ContextualSubpage?>(null) }
    var panZoomEditClipId by remember { mutableStateOf<String?>(null) }
    var panZoomEditingEnd by remember { mutableStateOf(false) }
    var cropEditClipId by remember { mutableStateOf<String?>(null) }
    var transformDraftOverride by remember { mutableStateOf<CanvasLiveOverride?>(null) }
    var activeEyedropperRequest by remember { mutableStateOf<PreviewEyedropperRequest?>(null) }
    val isPlaying by isPlayingFlow.collectAsStateWithLifecycle()
    val masterMuted by masterMutedFlow.collectAsStateWithLifecycle()
    LaunchedEffect(hasSelection) {
        if (!hasSelection) {
            panZoomEditClipId = null
            cropEditClipId = null
            transformDraftOverride = null
        }
    }

    CompositionLocalProvider(
        LocalPreviewColorSampler provides { initialArgb, onPicked, onCancel ->
            activeEyedropperRequest = PreviewEyedropperRequest(
                initialArgb = initialArgb,
                onPicked = { picked ->
                    activeEyedropperRequest = null
                    onPicked(picked)
                },
                onCancel = {
                    activeEyedropperRequest = null
                    onCancel()
                },
            )
        },
    ) {
    if (isFullscreenPreview) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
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
                isCapturing = isCapturingPreview,
                onStageBoundsChanged = onStageBoundsChanged,
                panZoomEditClipId = null,
                panZoomEditingEnd = false,
                cropEditClipId = null,
                externalLiveOverride = null,
                eyedropperRequest = null,
                snapEnabled = magneticSnapEnabled,
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(14.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = { onEvent(EditorEvent.TogglePlayPause) },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(
                    onClick = { isFullscreenPreview = false },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = "Exit fullscreen preview",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    } else {
    Row(modifier = Modifier.fillMaxSize().background(EditorStudioTokens.ChromeBar)) {
        EditorLeftVerticalToolbar(
            isPlaying = isPlaying,
            masterMuted = masterMuted,
            playheadFlow = playheadFlow,
            loaded = loaded,
            hasKeyframeTarget = isOverlayLayerSelected,
            canUndo = loaded.canUndo && !loaded.isBusy,
            canRedo = loaded.canRedo && !loaded.isBusy,
            snapEnabled = magneticSnapEnabled,
            topLayersExpanded = topLayersExpanded,
            onCaptureSave = { onEvent(EditorEvent.SaveFrameSnapshot(playheadFlow.value)) },
            onCaptureAddLayer = { onEvent(EditorEvent.CaptureAndAddAsLayer(playheadFlow.value)) },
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

        // Upper Workspace Row: Preview Stage + Radial Menu / Contextual Inspector (with always-visible Play/Pause)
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
                    isCapturing = isCapturingPreview,
                    onStageBoundsChanged = onStageBoundsChanged,
                    panZoomEditClipId = panZoomEditClipId,
                    panZoomEditingEnd = panZoomEditingEnd,
                    cropEditClipId = cropEditClipId,
                    externalLiveOverride = transformDraftOverride,
                    eyedropperRequest = activeEyedropperRequest,
                    snapEnabled = magneticSnapEnabled,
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
                            requestedSubpage = requestedSubpage,
                            onRequestedSubpageConsumed = { requestedSubpage = null },
                            onPanZoomModeChange = { clipId, editingEnd ->
                                panZoomEditClipId = clipId
                                panZoomEditingEnd = editingEnd
                            },
                            onCropModeChange = { clipId ->
                                cropEditClipId = clipId
                            },
                            onTransformDraftPreview = { draft ->
                                transformDraftOverride = draft
                            },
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
                            onNavigateBack = onNavigateBack,
                            onToggleFullscreenPreview = { isFullscreenPreview = true },
                        )
                    }
                }
                MenuBoxPlayPauseButton(
                    isPlayingFlow = isPlayingFlow,
                    onToggle = { onEvent(EditorEvent.TogglePlayPause) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 8.dp),
                )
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
                onOpenTransition = { clipId ->
                    onEvent(EditorEvent.SelectClip(clipId))
                    requestedSubpage = ContextualSubpage.TRANSITION
                },
            )
        }
        }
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
    isPlaying: Boolean,
    masterMuted: Boolean,
    playheadFlow: StateFlow<Long>,
    loaded: EditorUiState.Loaded,
    hasKeyframeTarget: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    snapEnabled: Boolean,
    topLayersExpanded: Boolean,
    onCaptureSave: () -> Unit,
    onCaptureAddLayer: () -> Unit,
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
    var showCaptureMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .width(56.dp)
            .fillMaxHeight()
            .background(EditorStudioTokens.ChromeBar)
            .padding(horizontal = 3.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (isPlaying) {
            LeftToolbarLiveStereoMeter(
                loaded = loaded,
                masterMuted = masterMuted,
                playheadFlow = playheadFlow,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(5f)
                    .padding(vertical = 4.dp),
            )
        } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            LeftToolbarLabeledAction(
                label = "Capture",
                contentDescription = "Capture frame options",
                color = EditorStudioTokens.TextSecondary,
                onClick = { showCaptureMenu = true },
                modifier = Modifier.fillMaxSize(),
            ) { tint ->
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(21.dp),
                )
            }
            DropdownMenu(
                expanded = showCaptureMenu,
                onDismissRequest = { showCaptureMenu = false },
                modifier = Modifier.background(EditorStudioTokens.ChromeElevated),
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Capture & Save",
                            color = EditorStudioTokens.TextPrimary,
                            fontSize = 13.sp,
                        )
                    },
                    onClick = {
                        showCaptureMenu = false
                        onCaptureSave()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Capture & Add as Layer",
                            color = accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    },
                    onClick = {
                        showCaptureMenu = false
                        onCaptureAddLayer()
                    },
                )
            }
        }
        LeftToolbarLabeledAction(
            label = "Settings",
            contentDescription = "Project settings",
            color = EditorStudioTokens.TextSecondary,
            onClick = onSettings,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { tint ->
            Icon(
                imageVector = Icons.Rounded.Settings,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
        }
        if (hasKeyframeTarget) {
            val currentPlayheadMs by playheadFlow.collectAsStateWithLifecycle()
            val selectedClip = loaded.selectedLocation()?.clip
            val clipDurMs = selectedClip?.let {
                com.projectmediapro.core.model.TimelineSanitizer.effectiveDurationMs(it).coerceAtLeast(1L)
            } ?: 1L
            val clipStartMs = selectedClip?.startTimeMs ?: 0L
            val isInsideClip = selectedClip != null &&
                currentPlayheadMs >= clipStartMs &&
                currentPlayheadMs <= clipStartMs + clipDurMs
            val localMs = (currentPlayheadMs - clipStartMs).coerceIn(0L, clipDurMs)
            val playheadFrac = (localMs.toFloat() / clipDurMs.toFloat()).coerceIn(0f, 1f)
            val hasKeyAtPlayhead = isInsideClip && selectedClip != null && selectedClip.keyframes.any { kf ->
                val kfMs = if (kf.timeOffsetMs > 0L) kf.timeOffsetMs else (kf.timeFraction * clipDurMs).toLong()
                kotlin.math.abs(kf.timeFraction - playheadFrac) < 0.02f ||
                    kotlin.math.abs(kfMs - localMs) <= 80L
            }
            val canAddKey = isInsideClip && !hasKeyAtPlayhead
            val canRemoveKey = isInsideClip && hasKeyAtPlayhead
            LeftToolbarLabeledAction(
                label = "+ Key",
                contentDescription = "Add keyframe",
                color = if (canAddKey) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextMuted.copy(alpha = 0.35f),
                enabled = canAddKey,
                onClick = onAddKeyframe,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { tint ->
                KeyframeDiamondSymbol(
                    isAdd = true,
                    color = tint,
                    modifier = Modifier.size(21.dp),
                )
            }
            LeftToolbarLabeledAction(
                label = "− Key",
                contentDescription = "Remove keyframe",
                color = if (canRemoveKey) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextMuted.copy(alpha = 0.35f),
                enabled = canRemoveKey,
                onClick = onRemoveKeyframe,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { tint ->
                KeyframeDiamondSymbol(
                    isAdd = false,
                    color = tint,
                    modifier = Modifier.size(21.dp),
                )
            }
        } else {
            LeftToolbarLabeledAction(
                label = "Undo",
                contentDescription = "Undo",
                color = if (canUndo) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextMuted.copy(alpha = 0.35f),
                enabled = canUndo,
                onClick = onUndo,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { tint ->
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(21.dp),
                )
            }
            LeftToolbarLabeledAction(
                label = "Redo",
                contentDescription = "Redo",
                color = if (canRedo) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextMuted.copy(alpha = 0.35f),
                enabled = canRedo,
                onClick = onRedo,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { tint ->
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
        LeftToolbarLabeledAction(
            label = "Layers",
            contentDescription = "Expand layers to top",
            color = if (topLayersExpanded) accent else EditorStudioTokens.TextSecondary,
            highlighted = topLayersExpanded,
            highlightColor = accent,
            onClick = onToggleTopAlign,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { tint ->
            Icon(
                imageVector = Icons.Rounded.VerticalAlignTop,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
        }
        }
        LeftToolbarLabeledAction(
            label = "Prev",
            contentDescription = "Previous clip or start",
            color = EditorStudioTokens.TextSecondary,
            onClick = onPrev,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { tint ->
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
        }
        LeftToolbarLabeledAction(
            label = "Next",
            contentDescription = "Next clip or end",
            color = EditorStudioTokens.TextSecondary,
            onClick = onNext,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { tint ->
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(21.dp),
            )
        }
        LeftToolbarLabeledAction(
            label = "Snap",
            contentDescription = if (snapEnabled) "Disable magnetic snapping" else "Enable magnetic snapping",
            color = if (snapEnabled) accent else EditorStudioTokens.TextMuted,
            highlighted = snapEnabled,
            highlightColor = accent,
            onClick = onToggleSnap,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { tint ->
            HorseshoeMagnetSymbol(
                color = tint,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun LeftToolbarLabeledAction(
    label: String,
    contentDescription: String,
    color: Color,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    highlightColor: Color = color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (Color) -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (highlighted) highlightColor.copy(alpha = 0.16f) else Color.Transparent)
            .border(
                width = if (highlighted) 1.dp else 0.dp,
                color = if (highlighted) highlightColor.copy(alpha = 0.45f) else Color.Transparent,
                shape = RoundedCornerShape(8.dp),
            )
            .semantics { this.contentDescription = contentDescription }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon(color)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 8.5.sp,
            lineHeight = 10.sp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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

@Composable
private fun MenuBoxPlayPauseButton(
    isPlayingFlow: StateFlow<Boolean>,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isPlaying by isPlayingFlow.collectAsStateWithLifecycle()
    val accent = EditorStudioTokens.AccentExport
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = if (isPlaying) EditorStudioTokens.ChromeElevated else accent,
        contentColor = Color.White,
        modifier = modifier
            .size(38.dp)
            .border(
                width = 1.dp,
                color = if (isPlaying) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.3f),
                shape = CircleShape,
            ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                modifier = Modifier.size(22.dp),
            )
        }
    }
}


@Composable
private fun LeftToolbarLiveStereoMeter(
    loaded: EditorUiState.Loaded,
    masterMuted: Boolean,
    playheadFlow: StateFlow<Long>,
    modifier: Modifier = Modifier,
) {
    val latestMuted by rememberUpdatedState(masterMuted)
    var leftLevel by remember { mutableFloatStateOf(0f) }
    var rightLevel by remember { mutableFloatStateOf(0f) }

    // Real-time stereo PCM meter fed directly by LiveAudioMeterBus (zero fake animation)
    LaunchedEffect(Unit) {
        var smoothL = 0f
        var smoothR = 0f
        while (true) {
            val (rawL, rawR) = if (latestMuted) {
                0f to 0f
            } else {
                LiveAudioMeterBus.readLevels()
            }
            // Fast attack on transients, natural ballistic decay to 0 on silence
            smoothL = if (rawL > smoothL) smoothL + (rawL - smoothL) * 0.48f else smoothL + (rawL - smoothL) * 0.22f
            smoothR = if (rawR > smoothR) smoothR + (rawR - smoothR) * 0.48f else smoothR + (rawR - smoothR) * 0.22f
            leftLevel = if (smoothL < 0.005f) 0f else smoothL.coerceIn(0f, 1f)
            rightLevel = if (smoothR < 0.005f) 0f else smoothR.coerceIn(0f, 1f)
            delay(24L)
        }
    }

    val gradientColors = remember {
        listOf(
            Color(0xFFEF4444), // Red peak
            Color(0xFFFACC15), // Yellow hot
            Color(0xFFA3E635), // Lime mid
            Color(0xFF22C55E), // Green base
        )
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(EditorStudioTokens.ChromePanel)
            .padding(horizontal = 5.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            val gap = 3.dp.toPx()
            val barW = ((size.width - gap) / 2f).coerceIn(3.dp.toPx(), 5.5.dp.toPx())
            val pairW = barW * 2f + gap
            val leftX = ((size.width - pairW) / 2f).coerceAtLeast(0f)
            val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            val trackBg = Color(0xFF151922)
            val fullGradient = Brush.verticalGradient(
                colors = gradientColors,
                startY = 0f,
                endY = size.height,
            )

            // Left channel track + dancing gradient fill
            drawRoundRect(
                color = trackBg,
                topLeft = Offset(leftX, 0f),
                size = Size(barW, size.height),
                cornerRadius = radius,
            )
            if (leftLevel > 0.001f) {
                val leftH = (size.height * leftLevel).coerceIn(2f, size.height)
                drawRoundRect(
                    brush = fullGradient,
                    topLeft = Offset(leftX, size.height - leftH),
                    size = Size(barW, leftH),
                    cornerRadius = radius,
                )
            }

            // Right channel track + real PCM level fill
            val rightX = leftX + barW + gap
            drawRoundRect(
                color = trackBg,
                topLeft = Offset(rightX, 0f),
                size = Size(barW, size.height),
                cornerRadius = radius,
            )
            if (rightLevel > 0.001f) {
                val rightH = (size.height * rightLevel).coerceIn(2f, size.height)
                drawRoundRect(
                    brush = fullGradient,
                    topLeft = Offset(rightX, size.height - rightH),
                    size = Size(barW, rightH),
                    cornerRadius = radius,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Text(
                text = "L",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF22C55E),
            )
            Text(
                text = "R",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF22C55E),
            )
        }
    }
}
