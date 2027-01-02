package com.projectmediapro.app.editor

import android.graphics.Bitmap
import android.view.PixelCopy
import android.os.Looper
import android.os.Handler
import android.content.ContextWrapper
import android.app.Activity
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Typeface
import android.content.Context
import android.media.ExifInterface
import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.projectmediapro.app.playback.PlaybackDiagnostic
import com.projectmediapro.app.playback.StudioPlaybackEngine
import com.projectmediapro.core.designsystem.theme.MediaProTimecodeStyle
import com.projectmediapro.core.designsystem.theme.MediaProTransitions
import com.projectmediapro.app.playback.effects.ColorGradeParams
import com.projectmediapro.app.playback.effects.StudioLook
import com.projectmediapro.core.model.CanvasAspect
import com.projectmediapro.core.model.CanvasBackground
import com.projectmediapro.core.model.Clip
import com.projectmediapro.core.model.Project
import com.projectmediapro.core.model.ClipCrop
import com.projectmediapro.core.model.ChromaKeyConfig
import com.projectmediapro.core.model.ChromaKeyMath
import com.projectmediapro.core.model.PanZoomConfig
import com.projectmediapro.core.model.ClipTransition
import com.projectmediapro.core.model.ClipTransitionTransform
import com.projectmediapro.core.model.ClipAnimationEvaluator
import com.projectmediapro.core.model.FaceTrackEvaluator
import com.projectmediapro.core.model.FloraFxRuntime
import com.projectmediapro.core.model.KeyframeInterpolator
import com.projectmediapro.core.model.MainTrackTimeline
import com.projectmediapro.core.model.OverlayBlendMode
import com.projectmediapro.core.model.OverlayVisualStyle
import com.projectmediapro.core.model.TextAlignment
import com.projectmediapro.core.model.TextFontFamily
import com.projectmediapro.core.model.TextOverlayStyle
import com.projectmediapro.core.model.TimeFormat
import com.projectmediapro.core.model.TimelineSanitizer
import com.projectmediapro.core.model.overlayClips
import com.projectmediapro.core.model.textClips
import com.projectmediapro.core.model.videoClips
import com.projectmediapro.feature.captions.CaptionCanvasRenderer
import com.projectmediapro.feature.captions.LiveCaptionPreviewOverlay
import com.projectmediapro.feature.news.LiveNewsPreviewOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Live video preview stage using HWUI [TextureView] for both main video and transparent
 * Chroma Key PiP overlays (`isOpaque = false`), eliminating SurfaceView punch-through and
 * ensuring synchronized clipping, beat transforms, and clean premultiplied alpha compositing.
 */
typealias PreviewBoundsCallback = (android.graphics.Rect) -> Unit

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun EditorPreviewStage(
    loaded: EditorUiState.Loaded,
    engine: StudioPlaybackEngine,
    playheadFlow: StateFlow<Long>,
    isPlayingFlow: StateFlow<Boolean>,
    masterMutedFlow: StateFlow<Boolean>,
    diagnosticFlow: StateFlow<PlaybackDiagnostic?>,
    onEvent: (EditorEvent) -> Unit,
    compactLandscape: Boolean = false,
    isCapturing: Boolean = false,
    onStageBoundsChanged: PreviewBoundsCallback? = null,
    panZoomEditClipId: String? = null,
    panZoomEditingEnd: Boolean = false,
    cropEditClipId: String? = null,
    externalLiveOverride: CanvasLiveOverride? = null,
    eyedropperRequest: PreviewEyedropperRequest? = null,
    snapEnabled: Boolean = true,
) {
    val project = loaded.project
    val stageContext = LocalContext.current
    val captionRenderer = remember(stageContext) { CaptionCanvasRenderer(java.io.File(stageContext.filesDir, "fonts")) }
    DisposableEffect(captionRenderer) {
        onDispose {
            captionRenderer.release()
        }
    }
    LaunchedEffect(loaded.captionDocument, project, project.lyricDanceSettings, project.beatMarkers) {
        captionRenderer.updateSpeedResolver { posMs -> resolveActivePlaybackSpeed(project, posMs) }
        captionRenderer.updateDanceSettings(project.lyricDanceSettings)
        captionRenderer.updateBeatMarkers(project.beatMarkers)
        captionRenderer.updateDocument(loaded.captionDocument)
    }
    val totalMs = remember(project) {
        TimelineSanitizer.latestClipEndMs(project.tracks).coerceAtLeast(project.durationMs)
    }
    val isPlaying by isPlayingFlow.collectAsStateWithLifecycle()
    val masterMuted by masterMutedFlow.collectAsStateWithLifecycle()
    val diagnostic by diagnosticFlow.collectAsStateWithLifecycle()

    val observedVideoRatio by engine.videoAspectRatio.collectAsStateWithLifecycle()
    val bypassedPreviewEffects by engine.bypassedPreviewEffects.collectAsStateWithLifecycle()
    // Swap-aware master player: the engine replaces its video player whenever the required
    // effects set changes (Media3 1.4.1 cannot change effects on an already-prepared player).
    // Collecting the flow recomposes the stage so the preview TextureView rebinds to the fresh
    // player and the first frame renders again instead of a dead black surface.
    val activeVideoPlayer by engine.videoPlayerFlow.collectAsStateWithLifecycle()
    val videoSize = activeVideoPlayer.videoSize
    val firstMainClipAspect = remember(project.tracks, loaded.clipFilePaths) {
        val firstMain = project.videoClips().firstOrNull() ?: return@remember null
        val path = loaded.clipFilePaths[firstMain.id]
        if (path.isNullOrBlank()) return@remember null
        if (firstMain.isStillImage) {
            resolveOverlayImageAspect(path).coerceIn(0.25f, 3.2f)
        } else {
            resolveVideoFileAspect(stageContext, path)
        }
    }
    val originalRatio = observedVideoRatio ?: if (videoSize.width > 0 && videoSize.height > 0) {
        val rot = ((videoSize.unappliedRotationDegrees % 360) + 360) % 360
        val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
        val dispW = if (rot == 90 || rot == 270) videoSize.height.toFloat() else videoSize.width.toFloat() * par
        val dispH = if (rot == 90 || rot == 270) videoSize.width.toFloat() * par else videoSize.height.toFloat()
        val ratio = if (dispH > 0f) dispW / dispH else 0f
        if (ratio.isFinite() && ratio > 0f) ratio.coerceIn(0.25f, 3.2f) else (firstMainClipAspect ?: (16f / 9f))
    } else {
        firstMainClipAspect ?: (16f / 9f)
    }
    val canvasRatio = when (project.canvasAspect) {
        CanvasAspect.ORIGINAL -> originalRatio
        CanvasAspect.RATIO_16_9 -> 16f / 9f
        CanvasAspect.RATIO_9_16 -> 9f / 16f
        CanvasAspect.RATIO_1_1 -> 1f
        CanvasAspect.RATIO_4_5 -> 4f / 5f
        CanvasAspect.RATIO_5_4 -> 5f / 4f
        CanvasAspect.RATIO_3_4 -> 3f / 4f
        CanvasAspect.RATIO_4_3 -> 4f / 3f
        CanvasAspect.RATIO_21_9 -> 21f / 9f
        CanvasAspect.CUSTOM -> {
            val cw = project.customAspectWidth.coerceAtLeast(1).toFloat()
            val ch = project.customAspectHeight.coerceAtLeast(1).toFloat()
            (cw / ch).coerceIn(0.35f, 3.0f)
        }
    }
    val aspectBadgeLabel = when (project.canvasAspect) {
        CanvasAspect.ORIGINAL -> "FIT"
        CanvasAspect.RATIO_16_9 -> "16:9"
        CanvasAspect.RATIO_9_16 -> "9:16"
        CanvasAspect.RATIO_1_1 -> "1:1"
        CanvasAspect.RATIO_4_5 -> "4:5"
        CanvasAspect.RATIO_5_4 -> "5:4"
        CanvasAspect.RATIO_3_4 -> "3:4"
        CanvasAspect.RATIO_4_3 -> "4:3"
        CanvasAspect.RATIO_21_9 -> "21:9"
        CanvasAspect.CUSTOM -> "${project.customAspectWidth}:${project.customAspectHeight}"
    }
    val canvasColor = when (project.canvasBackground) {
        CanvasBackground.BLACK -> EditorStudioTokens.VideoCanvasDarkBg
        CanvasBackground.WHITE -> Color.White
        CanvasBackground.GREY -> MaterialTheme.colorScheme.surfaceVariant
        CanvasBackground.BLURRED_FILL -> EditorStudioTokens.VideoCanvasDarkBg
        CanvasBackground.CUSTOM -> Color(project.canvasBackgroundColorArgb.toInt())
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (compactLandscape) EditorStudioTokens.PreviewVoid else MaterialTheme.colorScheme.background),
    ) {
        LaunchedEffect(canvasRatio, observedVideoRatio, firstMainClipAspect, project.canvasAspect) {
            engine.setStageAspectRatio(canvasRatio)
            com.projectmediapro.app.diagnostics.FloraAppLogger.logInfo(
                "Canvas",
                "aspect=${project.canvasAspect} observedVideo=$observedVideoRatio firstClip=$firstMainClipAspect canvasRatio=$canvasRatio",
            )
        }
        // Video Canvas Area
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(
                    horizontal = if (compactLandscape) 4.dp else 8.dp,
                    vertical = if (compactLandscape) 2.dp else 4.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            val availW = this.maxWidth
            val availH = this.maxHeight
            val availRatio = if (availH > 0.dp) (availW / availH) else (16f / 9f)
            val fittedW = if (canvasRatio >= availRatio) availW else (availH * canvasRatio)
            val fittedH = if (canvasRatio >= availRatio) (availW / canvasRatio) else availH
            val stageDensity = LocalDensity.current
            val stageWidthPx = with(stageDensity) { fittedW.toPx() }.coerceAtLeast(1f)
            val stageHeightPx = with(stageDensity) { fittedH.toPx() }.coerceAtLeast(1f)
            val frameShape = if (compactLandscape) RoundedCornerShape(2.dp) else RoundedCornerShape(8.dp)
            var stageWindowRect by remember { mutableStateOf<android.graphics.Rect?>(null) }
            Box(
                modifier = Modifier
                    .size(width = fittedW, height = fittedH)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInWindow()
                        val w = coords.size.width
                        val h = coords.size.height
                        if (w > 2 && h > 2) {
                            stageWindowRect = android.graphics.Rect(
                                pos.x.roundToInt().coerceAtLeast(0),
                                pos.y.roundToInt().coerceAtLeast(0),
                                (pos.x + w).roundToInt().coerceAtLeast(pos.x.roundToInt() + 2),
                                (pos.y + h).roundToInt().coerceAtLeast(pos.y.roundToInt() + 2),
                            )
                            onStageBoundsChanged?.invoke(
                                android.graphics.Rect(
                                    pos.x.roundToInt(),
                                    pos.y.roundToInt(),
                                    (pos.x + w).roundToInt(),
                                    (pos.y + h).roundToInt(),
                                ),
                            )
                        }
                    }
            ) {
                var liveOverride by remember { mutableStateOf<CanvasLiveOverride?>(null) }
                var activeSnap by remember { mutableStateOf<SnapGuideResult?>(null) }
                var livePanZoomOverride by remember { mutableStateOf<Pair<String, PanZoomConfig>?>(null) }
                LaunchedEffect(project.id) {
                    liveOverride = null
                    activeSnap = null
                    livePanZoomOverride = null
                    engine.updateLiveFxRegion(null, null)
                }
                LaunchedEffect(panZoomEditClipId) {
                    if (panZoomEditClipId == null || livePanZoomOverride?.first != panZoomEditClipId) {
                        livePanZoomOverride = null
                    }
                }
                LaunchedEffect(isPlaying) {
                    if (isPlaying) {
                        livePanZoomOverride = null
                    }
                }
                LaunchedEffect(project, panZoomEditClipId) {
                    val ov = livePanZoomOverride
                    if (ov != null) {
                        val persistedClip = project.videoClips().firstOrNull { it.id == ov.first }
                        if (persistedClip == null) {
                            livePanZoomOverride = null
                        } else {
                            val persisted = (persistedClip.panZoom ?: PanZoomConfig()).sanitized()
                            if (persisted == ov.second.sanitized()) {
                                livePanZoomOverride = null
                            }
                        }
                    }
                }
                LaunchedEffect(project, loaded.captionDocument) {
                    val ov = liveOverride ?: return@LaunchedEffect
                    val matched = when (val t = ov.target) {
                        is CanvasTransformTarget.OverlayClip -> {
                            val persisted = project.overlayClips().firstOrNull { it.id == t.clipId }
                            if (persisted == null) {
                                true
                            } else if (persisted.keyframes.isNotEmpty() && !persisted.isFxLayer) {
                                val dur = TimelineSanitizer.effectiveDurationMs(persisted).coerceAtLeast(1L)
                                val local = (playheadFlow.value - persisted.startTimeMs).coerceIn(0L, dur)
                                val ev = KeyframeInterpolator.evaluateAtTime(
                                    baseCenterX = persisted.overlayCenterX,
                                    baseCenterY = persisted.overlayCenterY,
                                    keyframes = persisted.keyframes,
                                    elapsedTime = local,
                                    totalDuration = dur,
                                )
                                kotlin.math.abs(ev.centerX - ov.centerX) < 0.006f &&
                                    kotlin.math.abs(ev.centerY - ov.centerY) < 0.006f
                            } else {
                                kotlin.math.abs(persisted.overlayCenterX - ov.centerX) < 0.004f &&
                                    kotlin.math.abs(persisted.overlayCenterY - ov.centerY) < 0.004f &&
                                    kotlin.math.abs(persisted.overlayWidthFraction - ov.sizeValue) < 0.004f &&
                                    (ov.heightFraction <= 0.001f || kotlin.math.abs(persisted.overlayHeightFraction - ov.heightFraction) < 0.004f)
                            }
                        }
                        is CanvasTransformTarget.TextClip -> {
                            val persisted = project.textClips().firstOrNull { it.id == t.clipId }
                            if (persisted == null) {
                                true
                            } else if (persisted.keyframes.isNotEmpty()) {
                                val dur = TimelineSanitizer.effectiveDurationMs(persisted).coerceAtLeast(1L)
                                val local = (playheadFlow.value - persisted.startTimeMs).coerceIn(0L, dur)
                                val ev = KeyframeInterpolator.evaluateAtTime(
                                    baseCenterX = persisted.overlayCenterX,
                                    baseCenterY = persisted.overlayCenterY,
                                    keyframes = persisted.keyframes,
                                    elapsedTime = local,
                                    totalDuration = dur,
                                )
                                kotlin.math.abs(ev.centerX - ov.centerX) < 0.006f &&
                                    kotlin.math.abs(ev.centerY - ov.centerY) < 0.006f
                            } else {
                                kotlin.math.abs(persisted.overlayCenterX - ov.centerX) < 0.004f &&
                                    kotlin.math.abs(persisted.overlayCenterY - ov.centerY) < 0.004f &&
                                    kotlin.math.abs(persisted.overlayWidthFraction - ov.sizeValue) < 0.004f
                            }
                        }
                        else -> true
                    }
                    if (matched) {
                        liveOverride = null
                    }
                }
                // Mirror Transform-panel slider drafts (externalLiveOverride) directly to the live FX shader.
                // Direct-manipulation drags already stream via CanvasDirectManipulationOverlay, and
                // StudioPlaybackEngine.submitTimeline clears the override atomically once persisted.
                LaunchedEffect(externalLiveOverride, project) {
                    val ov = externalLiveOverride ?: return@LaunchedEffect
                    val target = ov.target as? CanvasTransformTarget.OverlayClip ?: return@LaunchedEffect
                    val fxClip = project.overlayClips().firstOrNull { it.id == target.clipId && it.isFxLayer } ?: return@LaunchedEffect
                    val w = ov.sizeValue.coerceIn(Clip.MIN_OVERLAY_WIDTH_FRACTION, Clip.MAX_FX_OVERLAY_WIDTH_FRACTION)
                    val h = if (ov.heightFraction > 0.001f) {
                        ov.heightFraction.coerceIn(Clip.MIN_OVERLAY_WIDTH_FRACTION, Clip.MAX_FX_OVERLAY_WIDTH_FRACTION)
                    } else if (fxClip.overlayHeightFraction > 0.001f) {
                        fxClip.overlayHeightFraction.coerceIn(Clip.MIN_OVERLAY_WIDTH_FRACTION, Clip.MAX_FX_OVERLAY_WIDTH_FRACTION)
                    } else {
                        w
                    }
                    val region = com.projectmediapro.core.model.FloraFxRegion(
                        left = (ov.centerX - w * 0.5f).coerceIn(0f, 1f),
                        top = (ov.centerY - h * 0.5f).coerceIn(0f, 1f),
                        right = (ov.centerX + w * 0.5f).coerceIn(0f, 1f),
                        bottom = (ov.centerY + h * 0.5f).coerceIn(0f, 1f),
                    )
                    engine.updateLiveFxRegion(fxClip.id, region)
                }

                // Clipped media & overlay canvas container; manipulation borders sit outside so they extend smoothly beyond canvas edges
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(frameShape)
                        .background(canvasColor)
                        .border(
                            width = if (isCapturing) 0.dp else 1.dp,
                            color = if (isCapturing) Color.Transparent else MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            shape = frameShape,
                        ),
                ) {
                // 1. Main Video Surface with leaf-isolated crop/rotate/flip transform (slot avoids 60 Hz TextureView recompose)
                MainVideoTransformLayer(
                    project = project,
                    playheadFlow = playheadFlow,
                    isPlaying = isPlaying,
                    bypassedPreviewEffects = bypassedPreviewEffects,
                    livePanZoomOverride = livePanZoomOverride,
                    panZoomEditClipId = panZoomEditClipId,
                    panZoomEditingEnd = panZoomEditingEnd,
                    cropEditClipId = cropEditClipId,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    MainVideoTextureSurface(
                        player = activeVideoPlayer,
                        fillContainer = project.canvasAspect == CanvasAspect.ORIGINAL,
                        onObservedVideoRatio = { r -> engine.reportObservedVideoRatio(r) },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // 1b. Main-Track Still Photo Layer (renders active JPG/PNG/WebP clip above TextureView)
                MainStillImageLayer(
                    project = project,
                    clipFilePaths = loaded.clipFilePaths,
                    engine = engine,
                    playheadFlow = playheadFlow,
                    isPlaying = isPlaying,
                    canvasColor = canvasColor,
                    stageWidthPx = stageWidthPx,
                    stageHeightPx = stageHeightPx,
                    livePanZoomOverride = livePanZoomOverride,
                    panZoomEditClipId = panZoomEditClipId,
                    panZoomEditingEnd = panZoomEditingEnd,
                    cropEditClipId = cropEditClipId,
                    modifier = Modifier.fillMaxSize(),
                )

                // 2. Leaf-isolated Overlays, Text & Beat Flash (collects playheadFlow in leaf scope only)
                PreviewDynamicLayers(
                    loaded = loaded,
                    engine = engine,
                    playheadFlow = playheadFlow,
                    stageMaxWidth = fittedW,
                    stageMaxHeight = fittedH,
                    stageWidthPx = stageWidthPx,
                    stageHeightPx = stageHeightPx,
                    liveOverride = externalLiveOverride ?: liveOverride,
                    hideSelectionChrome = isCapturing,
                )

                // 2b. Live Broadcast News Overlays (draw-only leaf composable; 1:1 with export)
                if (project.newsOverlays.isNotEmpty()) {
                    LiveNewsPreviewOverlay(
                        overlays = project.newsOverlays,
                        playheadFlow = playheadFlow,
                        captionsActive = loaded.captionDocument?.lines?.isNotEmpty() == true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // 3. Live Kinetic Captions (GPU RainGlassGlEffect & GlowGlEffect handle video shaders)
                if (loaded.captionDocument != null) {
                    LiveCaptionPreviewOverlay(
                        renderer = captionRenderer,
                        playheadFlow = playheadFlow,
                        beatGlowProvider = { ms -> EditorPlaybackMapper.evaluateBeatFx(project, ms).reactiveGlow },
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                } // end clipped media & overlay canvas container

                // 3b. Unclipped Direct On-Canvas Manipulation / Pan & Zoom / Crop / Eyedropper Overlay
                // Mutually exclusive so Pan & Zoom and Crop gestures are never stolen by CanvasDirectManipulationOverlay.
                if (!isCapturing) {
                    val panZoomClip = remember(project, panZoomEditClipId) {
                        if (panZoomEditClipId == null) null
                        else project.videoClips().firstOrNull { it.id == panZoomEditClipId }
                    }
                    val cropClip = remember(project, cropEditClipId) {
                        if (cropEditClipId == null) null
                        else project.findClipLocation(cropEditClipId)?.clip
                    }
                    when {
                        eyedropperRequest != null -> {
                            PreviewEyedropperOverlay(
                                request = eyedropperRequest,
                                stageWindowRect = stageWindowRect,
                                stageWidthPx = stageWidthPx,
                                stageHeightPx = stageHeightPx,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        panZoomClip != null && !isPlaying -> {
                            PanZoomPreviewGestureOverlay(
                                clip = panZoomClip,
                                liveConfig = livePanZoomOverride?.takeIf { it.first == panZoomClip.id }?.second,
                                editingEnd = panZoomEditingEnd,
                                stageWidthPx = stageWidthPx,
                                stageHeightPx = stageHeightPx,
                                onLivePreview = { cfg ->
                                    livePanZoomOverride = if (cfg != null) panZoomClip.id to cfg else null
                                },
                                onEvent = onEvent,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        cropClip != null -> {
                            CropPreviewGestureOverlay(
                                clip = cropClip,
                                stageWidthPx = stageWidthPx,
                                stageHeightPx = stageHeightPx,
                                onEvent = onEvent,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        else -> {
                            CanvasDirectManipulationOverlay(
                                loaded = loaded,
                                engine = engine,
                                playheadFlow = playheadFlow,
                                stageWidthPx = stageWidthPx,
                                stageHeightPx = stageHeightPx,
                                liveOverride = externalLiveOverride ?: liveOverride,
                                activeSnap = activeSnap,
                                onLiveOverrideChange = { liveOverride = it },
                                onActiveSnapChange = { activeSnap = it },
                                onEvent = onEvent,
                                snapEnabled = snapEnabled,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                // 4. Playback Diagnostic Pill
                val diagMsg = if (isCapturing) null else diagnostic?.message
                if (diagMsg != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                        ) {
                            Text(
                                text = diagMsg,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            IconButton(
                                onClick = { onEvent(EditorEvent.ClearPlaybackDiagnostic) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss warning",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!compactLandscape) {
            // 360dp-safe Transport Bar (portrait / narrow fallback)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    PreviewTimecodeRow(
                        playheadFlow = playheadFlow,
                        totalMs = totalMs,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            IconButton(onClick = { onEvent(EditorEvent.JumpToStart) }) {
                                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Jump to start")
                            }
                            IconButton(onClick = { onEvent(EditorEvent.StepFrames(-1)) }) {
                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous frame")
                            }
                            Surface(
                                onClick = { onEvent(EditorEvent.TogglePlayPause) },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(48.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    AnimatedContent(
                                        targetState = isPlaying,
                                        transitionSpec = { MediaProTransitions.iconSwapSpec },
                                        label = "play_pause_icon_swap",
                                    ) { playing ->
                                        Icon(
                                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (playing) "Pause" else "Play",
                                            modifier = Modifier.size(26.dp),
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = { onEvent(EditorEvent.StepFrames(1)) }) {
                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Next frame")
                            }
                            IconButton(onClick = { onEvent(EditorEvent.JumpToEnd) }) {
                                Icon(Icons.Rounded.SkipNext, contentDescription = "Jump to end")
                            }
                        }

                        IconButton(onClick = { onEvent(EditorEvent.ToggleMasterMute) }) {
                            AnimatedContent(
                                targetState = masterMuted,
                                transitionSpec = { MediaProTransitions.iconSwapSpec },
                                label = "master_mute_icon_swap",
                            ) { muted ->
                                Icon(
                                    imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = if (muted) "Unmute preview" else "Mute preview",
                                    tint = if (muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewTimecodeRow(
    playheadFlow: StateFlow<Long>,
    totalMs: Long,
) {
    val playheadMs by playheadFlow.collectAsStateWithLifecycle()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "${TimeFormat.precise(playheadMs)} / ${TimeFormat.standard(totalMs)}",
            style = MediaProTimecodeStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun PreviewDynamicLayers(
    loaded: EditorUiState.Loaded,
    engine: StudioPlaybackEngine,
    playheadFlow: StateFlow<Long>,
    stageMaxWidth: Dp,
    stageMaxHeight: Dp,
    stageWidthPx: Float,
    stageHeightPx: Float,
    liveOverride: CanvasLiveOverride? = null,
    hideSelectionChrome: Boolean = false,
) {
    val project = loaded.project
    val playheadMs by playheadFlow.collectAsStateWithLifecycle()
    val pipPoolVersion by engine.pipPoolVersion.collectAsStateWithLifecycle()
    val morphShapeRenderer = remember { MorphShapeCanvasRenderer() }
    val brushStrokeRenderer = remember { BrushStrokeCanvasRenderer() }
    val beatFx = remember(project.beatMarkers, project.soundReactiveEnabled, playheadMs) {
        EditorPlaybackMapper.evaluateBeatFx(project, playheadMs)
    }
    val beatScale = 1f + (beatFx.reactiveGlow * 0.04f).coerceIn(0f, 0.08f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = beatScale
                scaleY = beatScale
            },
    ) {
        val overlayWindows = remember(project) {
            project.overlayClips()
                .filterNot { it.isFxLayer }
                .mapNotNull { clip ->
                    val start = clip.startTimeMs.coerceAtLeast(0L)
                    val dur = TimelineSanitizer.effectiveDurationMs(clip)
                    val end = start + dur
                    if (end > start) PreviewClipWindow(clip, start, end, dur.coerceAtLeast(1L)) else null
                }
        }
        for (window in overlayWindows) {
            if (playheadMs < window.startMs || playheadMs > window.endMs) continue
            val overlay = window.clip
            key(overlay.id) {
                val startMs = window.startMs
                val durMs = window.durationMs
                val localOffsetMs = (playheadMs - startMs).coerceIn(0L, durMs)
                val baseResolved = KeyframeInterpolator.evaluateAtTime(
                    baseCenterX = overlay.overlayCenterX,
                    baseCenterY = overlay.overlayCenterY,
                    keyframes = overlay.keyframes,
                    elapsedTime = localOffsetMs,
                    totalDuration = durMs,
                )
                val animatedResolved = ClipAnimationEvaluator.combineWithOverlay(
                    base = baseResolved,
                    anim = ClipAnimationEvaluator.evaluate(overlay.animation, localOffsetMs, durMs),
                )
                val resolved = FaceTrackEvaluator.applyParentLink(
                    project = project,
                    overlayClip = overlay,
                    timelineMs = playheadMs,
                    base = animatedResolved,
                )
                val activeOverlayOverride = liveOverride?.takeIf {
                    it.target == CanvasTransformTarget.OverlayClip(overlay.id)
                }
                val effCenterX = activeOverlayOverride?.centerX ?: resolved.centerX
                val effCenterY = activeOverlayOverride?.centerY ?: resolved.centerY
                val maxDim = if (overlay.isFxLayer) Clip.MAX_FX_OVERLAY_WIDTH_FRACTION else Clip.MAX_OVERLAY_WIDTH_FRACTION
                val effWidthFrac = (activeOverlayOverride?.sizeValue ?: overlay.overlayWidthFraction)
                    .coerceIn(Clip.MIN_OVERLAY_WIDTH_FRACTION, maxDim)
                val effHeightFrac = when {
                    activeOverlayOverride != null && activeOverlayOverride.heightFraction > 0.001f ->
                        activeOverlayOverride.heightFraction.coerceIn(Clip.MIN_OVERLAY_WIDTH_FRACTION, maxDim)
                    overlay.overlayHeightFraction > 0.001f ->
                        overlay.overlayHeightFraction.coerceIn(Clip.MIN_OVERLAY_WIDTH_FRACTION, maxDim)
                    else -> 0f
                }
                val effRotation = activeOverlayOverride?.rotationDegrees ?: if (overlay.keyframes.isEmpty()) overlay.rotationDegrees.toFloat() else resolved.rotationDegrees
                val effScale = if (activeOverlayOverride != null) 1f else resolved.scale
                val style = overlay.overlayStyle?.sanitized()
                val combinedOpacity = (resolved.opacity * (style?.opacity ?: 1f)).coerceIn(0f, 1f)
                if (combinedOpacity > 0.005f) {
                    val widthFrac = effWidthFrac
                    val boxW = stageMaxWidth * widthFrac
                    val offsetXPx = ((effCenterX - 0.5f) * stageWidthPx).roundToInt()
                    val offsetYPx = ((effCenterY - 0.5f) * stageHeightPx).roundToInt()
                    val isSelected = !hideSelectionChrome && overlay.id == loaded.selectedClipId
                    val cornerPercent = ((style?.cornerRadiusFraction ?: 0f) * 50f).roundToInt().coerceIn(0, 50)
                    val overlayShape = RoundedCornerShape(percent = cornerPercent)
                    val borderFrac = style?.borderWidthFraction ?: 0f
                    val borderColor = if (style != null) Color(style.borderColorArgb.toInt()) else Color.White
                    val overlayGrade = remember(overlay.visualEffects) {
                        EditorPlaybackMapper.toColorGradeParams(overlay.visualEffects)
                    }
                    val overlayColorFilter = remember(overlayGrade) {
                        buildStillColorFilter(overlayGrade)
                    }
                    val overlayCrop = remember(overlay.crop) {
                        overlay.crop?.sanitized()?.takeUnless { it.isIdentity }
                    }
                    val oCropScaleX = if (overlayCrop != null) (1f / (overlayCrop.right - overlayCrop.left).coerceAtLeast(0.05f)).coerceIn(1f, 20f) else 1f
                    val oCropScaleY = if (overlayCrop != null) (1f / (overlayCrop.bottom - overlayCrop.top).coerceAtLeast(0.05f)).coerceIn(1f, 20f) else 1f
                    val oCropCenterX = if (overlayCrop != null) (overlayCrop.left + overlayCrop.right) * 0.5f else 0.5f
                    val oCropCenterY = if (overlayCrop != null) (overlayCrop.top + overlayCrop.bottom) * 0.5f else 0.5f

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset { IntOffset(offsetXPx, offsetYPx) }
                            .width(boxW)
                            .then(if (effHeightFrac > 0.001f) Modifier.height(stageMaxHeight * effHeightFrac) else Modifier)
                            .graphicsLayer {
                                scaleX = effScale
                                scaleY = effScale
                                rotationZ = effRotation
                                alpha = combinedOpacity
                            },
                    ) {
                        val overlayMaskModifier = if (overlay.hasActiveMask) {
                            val maskStack = overlay.mask
                            Modifier
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                }
                                .drawWithContent {
                                    drawContent()
                                    val maskImg = ClipMaskBitmapHelper.getOrCreateImageBitmap(
                                        stack = maskStack,
                                        targetWidthPx = size.width,
                                        targetHeightPx = size.height,
                                    )
                                    if (maskImg != null) {
                                        drawImage(
                                            image = maskImg,
                                            dstSize = IntSize(
                                                size.width.roundToInt().coerceAtLeast(1),
                                                size.height.roundToInt().coerceAtLeast(1),
                                            ),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    }
                                }
                        } else {
                            Modifier
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(overlayMaskModifier)
                                .then(
                                    if (overlayCrop != null) {
                                        Modifier.clipToBounds().graphicsLayer {
                                            scaleX = oCropScaleX
                                            scaleY = oCropScaleY
                                            translationX = (0.5f - oCropCenterX) * size.width * oCropScaleX
                                            translationY = (0.5f - oCropCenterY) * size.height * oCropScaleY
                                        }
                                    } else {
                                        Modifier
                                    },
                                ),
                        ) {
                            val morphConfig = overlay.morphShape
                            val brushConfig = overlay.brushStroke
                            if (morphConfig != null) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .graphicsLayer {
                                            if (overlayColorFilter != null) {
                                                compositingStrategy = CompositingStrategy.Offscreen
                                            }
                                        },
                                ) {
                                    val diameter = minOf(size.width, size.height)
                                    drawIntoCanvas { canvas ->
                                        val native = canvas.nativeCanvas
                                        val layerId = if (overlayColorFilter != null) {
                                            val paint = android.graphics.Paint().apply {
                                                colorFilter = buildAndroidColorFilter(overlayGrade)
                                            }
                                            native.saveLayer(0f, 0f, size.width, size.height, paint)
                                        } else {
                                            -1
                                        }
                                        morphShapeRenderer.drawMorphShape(
                                            canvas = native,
                                            config = morphConfig,
                                            centerX = size.width * 0.5f,
                                            centerY = size.height * 0.5f,
                                            diameterPx = diameter,
                                            elapsedMs = localOffsetMs,
                                            durationMs = durMs,
                                            opacity = 1f,
                                            extraRotationDeg = overlay.rotationDegrees.toFloat(),
                                            flipHorizontal = overlay.flipHorizontal,
                                            flipVertical = overlay.flipVertical,
                                        )
                                        if (layerId >= 0) {
                                            native.restoreToCount(layerId)
                                        }
                                    }
                                }
                            } else if (brushConfig != null) {
                                val stageAspect = if (stageWidthPx > 1f && stageHeightPx > 1f) {
                                    (stageWidthPx / stageHeightPx).coerceIn(0.25f, 4f)
                                } else {
                                    16f / 9f
                                }
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(stageAspect),
                                ) {
                                    drawIntoCanvas { canvas ->
                                        val native = canvas.nativeCanvas
                                        native.save()
                                        if (overlay.rotationDegrees != 0) {
                                            native.rotate(overlay.rotationDegrees.toFloat(), size.width * 0.5f, size.height * 0.5f)
                                        }
                                        if (overlay.flipHorizontal || overlay.flipVertical) {
                                            native.scale(
                                                if (overlay.flipHorizontal) -1f else 1f,
                                                if (overlay.flipVertical) -1f else 1f,
                                                size.width * 0.5f,
                                                size.height * 0.5f,
                                            )
                                        }
                                        brushStrokeRenderer.drawBrushConfig(
                                            canvas = native,
                                            config = brushConfig,
                                            widthPx = size.width,
                                            heightPx = size.height,
                                            elapsedMs = localOffsetMs,
                                            durationMs = durMs,
                                            opacity = 1f,
                                        )
                                        native.restore()
                                    }
                                }
                            } else if (overlay.isVideo) {
                                val pipPlayer = remember(overlay.id, pipPoolVersion) { engine.pipPlayer(overlay.id) }
                                val vs = pipPlayer?.videoSize
                                val pipRatio = if (vs != null && vs.width > 0 && vs.height > 0) {
                                    (vs.width.toFloat() / vs.height.toFloat()).coerceIn(0.25f, 4f)
                                } else {
                                    16f / 9f
                                }
                                val minEdgeDp = minOf(boxW, boxW / pipRatio)
                                val pipBorderDp = if (borderFrac > OverlayVisualStyle.MIN_VISIBLE_FRACTION) {
                                    minEdgeDp * borderFrac
                                } else {
                                    0.dp
                                }
                                val hasCustomHeight = effHeightFrac > 0.001f
                                Box(
                                    modifier = Modifier
                                        .then(if (hasCustomHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                                        .clip(overlayShape)
                                        .then(
                                            if (pipBorderDp > 0.dp) {
                                                Modifier.border(pipBorderDp, borderColor, overlayShape)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .graphicsLayer {
                                            scaleX = if (overlay.flipHorizontal) -1f else 1f
                                            scaleY = if (overlay.flipVertical) -1f else 1f
                                        },
                                ) {
                                    ChromaTransparentPipTexture(
                                        clipId = overlay.id,
                                        player = pipPlayer,
                                        modifier = if (hasCustomHeight) {
                                            Modifier.fillMaxSize()
                                        } else {
                                            Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(pipRatio)
                                        },
                                    )
                                }
                            } else {
                                val imgPath = loaded.overlayFilePaths[overlay.id]
                                val hasCustomImgHeight = effHeightFrac > 0.001f
                                StaticOverlayImage(
                                    path = imgPath,
                                    boxWidth = boxW,
                                    overlayShape = overlayShape,
                                    borderWidthFraction = borderFrac,
                                    borderColor = borderColor,
                                    blendMode = style?.blendMode ?: OverlayBlendMode.NORMAL,
                                    chromaKey = overlay.chromaKey,
                                    colorFilter = overlayColorFilter,
                                    fillBounds = hasCustomImgHeight,
                                    modifier = Modifier
                                        .then(if (hasCustomImgHeight) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                                        .graphicsLayer {
                                            scaleX = if (overlay.flipHorizontal) -1f else 1f
                                            scaleY = if (overlay.flipVertical) -1f else 1f
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }

        val textWindows = remember(project) {
            project.textClips().mapNotNull { clip ->
                val start = clip.startTimeMs.coerceAtLeast(0L)
                val dur = TimelineSanitizer.effectiveDurationMs(clip)
                val end = start + dur
                if (end > start) PreviewClipWindow(clip, start, end, dur.coerceAtLeast(1L)) else null
            }
        }
        for (window in textWindows) {
            if (playheadMs < window.startMs || playheadMs > window.endMs) continue
            val textClip = window.clip
            key(textClip.id) {
                val startMs = window.startMs
                val durMs = window.durationMs
                val localOffsetMs = (playheadMs - startMs).coerceIn(0L, durMs)
                val baseResolved = KeyframeInterpolator.evaluateAtTime(
                    baseCenterX = textClip.overlayCenterX,
                    baseCenterY = textClip.overlayCenterY,
                    keyframes = textClip.keyframes,
                    elapsedTime = localOffsetMs,
                    totalDuration = durMs,
                )
                val animatedResolved = ClipAnimationEvaluator.combineWithOverlay(
                    base = baseResolved,
                    anim = ClipAnimationEvaluator.evaluate(textClip.animation, localOffsetMs, durMs),
                )
                val resolved = FaceTrackEvaluator.applyParentLink(
                    project = project,
                    overlayClip = textClip,
                    timelineMs = playheadMs,
                    base = animatedResolved,
                )
                if (resolved.opacity > 0.005f) {
                    val activeTextOverride = liveOverride?.takeIf {
                        it.target == CanvasTransformTarget.TextClip(textClip.id)
                    }
                    val density = LocalDensity.current
                    val widthFrac = (activeTextOverride?.sizeValue ?: textClip.overlayWidthFraction).coerceIn(CanvasDirectManipulation.MIN_TEXT_WIDTH_FRAC, CanvasDirectManipulation.MAX_TEXT_WIDTH_FRAC)
                    val boxW = stageMaxWidth * widthFrac
                    val clampedX = (activeTextOverride?.centerX ?: resolved.centerX).coerceIn(-0.5f, 1.5f)
                    val clampedY = (activeTextOverride?.centerY ?: resolved.centerY).coerceIn(-0.5f, 1.5f)
                    val effTextRotation = activeTextOverride?.rotationDegrees ?: if (textClip.keyframes.isEmpty()) textClip.rotationDegrees.toFloat() else resolved.rotationDegrees
                    val effTextScale = if (activeTextOverride != null) 1f else resolved.scale
                    val offsetXPx = ((clampedX - 0.5f) * stageWidthPx).roundToInt()
                    val offsetYPx = ((clampedY - 0.5f) * stageHeightPx).roundToInt()
                    val isSelected = textClip.id == loaded.selectedClipId
                    val style = textClip.textStyle?.sanitized()
                    val textColor = if (style != null) Color(style.textColorArgb.toInt()) else Color.White
                    val scaleFactor = stageWidthPx / 360f
                    val textSizePx = ((style?.fontSizeSp ?: 20f).coerceIn(12f, 64f)) * scaleFactor
                    val fontSp = with(density) { textSizePx.toSp() }
                    val isBold = style?.isBold == true
                    val isItalic = style?.isItalic == true
                    val fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal
                    val fontStyle = if (isItalic) FontStyle.Italic else FontStyle.Normal
                    val typefaceStyle = when {
                        isBold && isItalic -> Typeface.BOLD_ITALIC
                        isBold -> Typeface.BOLD
                        isItalic -> Typeface.ITALIC
                        else -> Typeface.NORMAL
                    }
                    val localContext = LocalContext.current
                    val resolvedAndroidTypeface = remember(localContext, style?.fontFamily, style?.customFontPath, typefaceStyle) {
                        val customPath = style?.customFontPath
                        val customTf = if (!customPath.isNullOrBlank()) {
                            runCatching {
                                val fontsRoot = java.io.File(localContext.filesDir, "fonts").canonicalFile.path.let { root ->
                                    if (root.endsWith(java.io.File.separator)) root else "$root${java.io.File.separator}"
                                }
                                val f = java.io.File(customPath).canonicalFile
                                if (f.path.startsWith(fontsRoot) && f.isFile) {
                                    Typeface.create(Typeface.createFromFile(f), typefaceStyle)
                                } else {
                                    null
                                }
                            }.getOrNull()
                        } else {
                            null
                        }
                        customTf ?: when (style?.fontFamily ?: TextFontFamily.SANS) {
                            TextFontFamily.SANS -> Typeface.create(Typeface.SANS_SERIF, typefaceStyle)
                            TextFontFamily.SERIF -> Typeface.create(Typeface.SERIF, typefaceStyle)
                            TextFontFamily.MONOSPACE -> Typeface.create(Typeface.MONOSPACE, typefaceStyle)
                            TextFontFamily.CONDENSED -> Typeface.create("sans-serif-condensed", typefaceStyle)
                        }
                    }
                    val fontFamily = remember(resolvedAndroidTypeface, style?.fontFamily, style?.customFontPath) {
                        if (!style?.customFontPath.isNullOrBlank() || style?.fontFamily == TextFontFamily.CONDENSED) {
                            FontFamily(resolvedAndroidTypeface)
                        } else {
                            when (style?.fontFamily ?: TextFontFamily.SANS) {
                                TextFontFamily.SANS -> FontFamily.SansSerif
                                TextFontFamily.SERIF -> FontFamily.Serif
                                TextFontFamily.MONOSPACE -> FontFamily.Monospace
                                TextFontFamily.CONDENSED -> FontFamily(resolvedAndroidTypeface)
                            }
                        }
                    }
                    val textAlign = when (style?.alignment ?: TextAlignment.CENTER) {
                        TextAlignment.LEFT -> TextAlign.Start
                        TextAlignment.CENTER -> TextAlign.Center
                        TextAlignment.RIGHT -> TextAlign.End
                    }
                    val shadow = if (style?.hasShadow == true) {
                        val sColor = if (style != null) Color(style.shadowColorArgb.toInt()) else Color(TextOverlayStyle.COLOR_SHADOW_TRANSLUCENT.toInt())
                        val sx = (style?.shadowOffsetX ?: TextOverlayStyle.DEFAULT_SHADOW_OFFSET) * scaleFactor
                        val sy = (style?.shadowOffsetY ?: TextOverlayStyle.DEFAULT_SHADOW_OFFSET) * scaleFactor
                        val sBlur = ((style?.shadowBlurRadius ?: TextOverlayStyle.DEFAULT_SHADOW_BLUR_RADIUS) * scaleFactor).coerceAtLeast(0f)
                        Shadow(color = sColor, offset = Offset(sx, sy), blurRadius = sBlur)
                    } else {
                        null
                    }
                    val strokePx = (style?.strokeWidthFraction ?: 0f) * textSizePx
                    val bgPadH = if (style?.hasBackground == true) {
                        (style.backgroundPaddingHFraction * stageMaxWidth.value).dp.coerceIn(4.dp, 64.dp)
                    } else {
                        6.dp
                    }
                    val bgPadV = if (style?.hasBackground == true) {
                        (style.backgroundPaddingVFraction * stageMaxWidth.value).dp.coerceIn(2.dp, 48.dp)
                    } else {
                        4.dp
                    }
                    val textMaskModifier = if (textClip.hasActiveMask) {
                        val maskStack = textClip.mask
                        Modifier
                            .graphicsLayer {
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                            .drawWithContent {
                                drawContent()
                                val maskImg = ClipMaskBitmapHelper.getOrCreateImageBitmap(
                                    stack = maskStack,
                                    targetWidthPx = size.width,
                                    targetHeightPx = size.height,
                                )
                                if (maskImg != null) {
                                    drawImage(
                                        image = maskImg,
                                        dstSize = IntSize(
                                            size.width.roundToInt().coerceAtLeast(1),
                                            size.height.roundToInt().coerceAtLeast(1),
                                        ),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                            }
                    } else {
                        Modifier
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset { IntOffset(offsetXPx, offsetYPx) }
                            .width(boxW)
                            .graphicsLayer {
                                scaleX = effTextScale * (style?.scaleX ?: 1f)
                                scaleY = effTextScale * (style?.scaleY ?: 1f)
                                rotationZ = effTextRotation
                                alpha = resolved.opacity
                            }
                            .then(textMaskModifier)
                            .then(
                                if (style?.hasBackground == true) {
                                    Modifier.background(
                                        color = Color(style.backgroundColorArgb.toInt()),
                                        shape = RoundedCornerShape(6.dp),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .then(
                                if (isSelected) {
                                    Modifier.border(1.dp, MaterialTheme.colorScheme.tertiary, RoundedCornerShape(4.dp))
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = bgPadH, vertical = bgPadV),
                    ) {
                        val activeRangeAnimator = style?.rangeAnimator?.takeIf { it.isActive }
                        if (activeRangeAnimator != null && style != null) {
                            val textContent = textClip.textContent.orEmpty()
                            val rangeRenderer = remember { TextRangeCanvasRenderer() }
                            val maxLayoutW = (stageWidthPx * widthFrac).roundToInt().coerceAtLeast(64)
                            val measuredHeightPx = remember(textContent, style, resolvedAndroidTypeface, textSizePx, maxLayoutW) {
                                rangeRenderer.measureLayoutHeightPx(
                                    text = textContent,
                                    style = style,
                                    typeface = resolvedAndroidTypeface,
                                    textSizePx = textSizePx,
                                    maxLayoutWidthPx = maxLayoutW,
                                )
                            }
                            val canvasHeightDp = with(density) { measuredHeightPx.toDp() }
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(canvasHeightDp),
                            ) {
                                drawIntoCanvas { composeCanvas ->
                                    rangeRenderer.draw(
                                        canvas = composeCanvas.nativeCanvas,
                                        text = textContent,
                                        style = style,
                                        rangeAnimator = activeRangeAnimator,
                                        typeface = resolvedAndroidTypeface,
                                        textSizePx = textSizePx,
                                        maxLayoutWidthPx = size.width.roundToInt().coerceAtLeast(32),
                                        leftPx = 0f,
                                        topPx = 0f,
                                        baseAlphaInt = 255,
                                        scaleFactor = scaleFactor,
                                        elapsedMs = localOffsetMs,
                                        clipDurationMs = durMs,
                                    )
                                }
                            }
                        } else if (style != null && kotlin.math.abs(style.curveAmount) > 0.01f) {
                            val txt = textClip.textContent.orEmpty()
                            val curveAmt = style.curveAmount.coerceIn(-1f, 1f)
                            val curveHeightDp = with(density) { (textSizePx * (1.8f + kotlin.math.abs(curveAmt) * 2.2f)).toDp() }
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(curveHeightDp),
                            ) {
                                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                    textSize = textSizePx
                                    typeface = resolvedAndroidTypeface
                                    setTextAlign(android.graphics.Paint.Align.CENTER)
                                    letterSpacing = style.letterSpacingEm
                                }
                                val w = size.width.coerceAtLeast(16f)
                                val h = size.height.coerceAtLeast(16f)
                                val cy = h * 0.5f + textSizePx * 0.35f
                                val archDy = -curveAmt * (w * 0.28f)
                                val path = android.graphics.Path().apply {
                                    moveTo(w * 0.04f, cy)
                                    quadTo(w * 0.5f, cy + archDy, w * 0.96f, cy)
                                }
                                drawIntoCanvas { composeCanvas ->
                                    val nc = composeCanvas.nativeCanvas
                                    if (style.strokeWidthFraction > 0.001f) {
                                        paint.style = android.graphics.Paint.Style.STROKE
                                        paint.strokeWidth = strokePx
                                        paint.strokeJoin = android.graphics.Paint.Join.ROUND
                                        paint.color = style.strokeColorArgb.toInt()
                                        nc.drawTextOnPath(txt, path, 0f, 0f, paint)
                                    }
                                    paint.style = android.graphics.Paint.Style.FILL
                                    paint.color = style.textColorArgb.toInt()
                                    if (style.hasShadow) {
                                        paint.setShadowLayer(
                                            (style.shadowBlurRadius * scaleFactor).coerceAtLeast(0.5f),
                                            style.shadowOffsetX * scaleFactor,
                                            style.shadowOffsetY * scaleFactor,
                                            style.shadowColorArgb.toInt(),
                                        )
                                    } else if (style.outerGlowEnabled) {
                                        paint.setShadowLayer(
                                            (style.outerGlowRadius * scaleFactor * 1.4f).coerceAtLeast(1f),
                                            0f,
                                            0f,
                                            style.outerGlowColorArgb.toInt(),
                                        )
                                    }
                                    nc.drawTextOnPath(txt, path, 0f, 0f, paint)
                                }
                            }
                        } else {
                            val txt = textClip.textContent.orEmpty()
                            val letterSp = (style?.letterSpacingEm ?: 0f).em
                            // 1. 3D Text extrusion layers behind main text
                            if (style?.is3dEnabled == true) {
                                val steps = style.depth3d.roundToInt().coerceIn(1, 16)
                                val rad = Math.toRadians(style.angle3dDegrees.toDouble())
                                val dxStep = (kotlin.math.cos(rad) * scaleFactor * 0.9f).toFloat()
                                val dyStep = (kotlin.math.sin(rad) * scaleFactor * 0.9f).toFloat()
                                val col3d = Color(style.color3dArgb.toInt())
                                for (step in steps downTo 1) {
                                    val ox = (dxStep * step).roundToInt()
                                    val oy = (dyStep * step).roundToInt()
                                    Text(
                                        text = txt,
                                        color = col3d.copy(alpha = (0.95f - (step.toFloat() / (steps + 3)) * 0.35f).coerceIn(0.4f, 1f)),
                                        fontSize = fontSp,
                                        fontWeight = fontWeight,
                                        fontStyle = fontStyle,
                                        fontFamily = fontFamily,
                                        textAlign = textAlign,
                                        letterSpacing = letterSp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .offset { IntOffset(ox, oy) },
                                    )
                                }
                            }
                            // 2. Outer Glow behind main text
                            if (style?.outerGlowEnabled == true && style.outerGlowStrength > 0.01f) {
                                val glowColor = Color(style.outerGlowColorArgb.toInt()).copy(
                                    alpha = style.outerGlowStrength.coerceIn(0f, 1f),
                                )
                                val glowRadius = (style.outerGlowRadius * scaleFactor).coerceAtLeast(1f)
                                Text(
                                    text = txt,
                                    color = glowColor.copy(alpha = 0.02f),
                                    fontSize = fontSp,
                                    fontWeight = fontWeight,
                                    fontStyle = fontStyle,
                                    fontFamily = fontFamily,
                                    textAlign = textAlign,
                                    letterSpacing = letterSp,
                                    style = TextStyle(
                                        shadow = Shadow(color = glowColor, offset = Offset.Zero, blurRadius = glowRadius),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            // 3. Border / Stroke (only when strokePx > 0.5f; default is 0 = no border)
                            if (strokePx > 0.5f && style != null) {
                                Text(
                                    text = txt,
                                    color = Color(style.strokeColorArgb.toInt()),
                                    fontSize = fontSp,
                                    fontWeight = fontWeight,
                                    fontStyle = fontStyle,
                                    fontFamily = fontFamily,
                                    textAlign = textAlign,
                                    letterSpacing = letterSp,
                                    style = TextStyle(
                                        drawStyle = Stroke(width = strokePx, join = StrokeJoin.Round),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            // 4. Main fill + Shadow
                            Text(
                                text = txt,
                                color = textColor,
                                fontSize = fontSp,
                                fontWeight = fontWeight,
                                fontStyle = fontStyle,
                                fontFamily = fontFamily,
                                textAlign = textAlign,
                                letterSpacing = letterSp,
                                style = TextStyle(shadow = shadow),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            // 5. Inner Glow highlight pass
                            if (style?.innerGlowEnabled == true && style.innerGlowStrength > 0.01f) {
                                val innerColor = Color(style.innerGlowColorArgb.toInt()).copy(
                                    alpha = (style.innerGlowStrength * 0.6f).coerceIn(0f, 0.85f),
                                )
                                val innerStroke = (style.innerGlowRadius * 0.25f * scaleFactor).coerceIn(1f, textSizePx * 0.14f)
                                Text(
                                    text = txt,
                                    color = innerColor,
                                    fontSize = fontSp,
                                    fontWeight = fontWeight,
                                    fontStyle = fontStyle,
                                    fontFamily = fontFamily,
                                    textAlign = textAlign,
                                    letterSpacing = letterSp,
                                    style = TextStyle(
                                        drawStyle = Stroke(width = innerStroke, join = StrokeJoin.Round),
                                        shadow = Shadow(
                                            color = innerColor,
                                            offset = Offset.Zero,
                                            blurRadius = (style.innerGlowRadius * 0.5f * scaleFactor).coerceAtLeast(1f),
                                        ),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (beatFx.flashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = beatFx.flashAlpha.coerceIn(0f, 0.85f))),
            )
        }
    }
}

@Composable
private fun MainVideoTransformLayer(
    project: Project,
    playheadFlow: StateFlow<Long>,
    isPlaying: Boolean = false,
    bypassedPreviewEffects: List<String> = emptyList(),
    livePanZoomOverride: Pair<String, PanZoomConfig>? = null,
    panZoomEditClipId: String? = null,
    panZoomEditingEnd: Boolean = false,
    cropEditClipId: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val playheadMs by playheadFlow.collectAsStateWithLifecycle()
    val videoWindows = remember(project) { MainTrackTimeline.windows(project.videoClips()) }
    val activeWindow = remember(videoWindows, playheadMs) {
        MainTrackTimeline.activeAt(videoWindows, playheadMs)
    }
    val activeClip = activeWindow?.clip
    // Transitions and clip animations preview in Compose using the same ClipTransitionTransform /
    // ClipAnimationEvaluator math as export, avoiding a GL effect mount or ExoPlayer rebuild for
    // every transition edit. Still clips are rendered above by MainStillImageLayer.
    val clipProgress = if (activeWindow != null) {
        val durMs = activeWindow.durationMs.coerceAtLeast(1L)
        ((playheadMs - activeWindow.startMs).toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val effectivePanZoom = if (livePanZoomOverride != null && livePanZoomOverride.first == activeClip?.id) {
        livePanZoomOverride.second
    } else {
        activeClip?.panZoom
    }
    val pzEvalProgress = if (!isPlaying && panZoomEditClipId != null && panZoomEditClipId == activeClip?.id) {
        if (panZoomEditingEnd) 1f else 0f
    } else {
        clipProgress
    }
    val panZoomEval = effectivePanZoom?.evaluateAt(pzEvalProgress) ?: com.projectmediapro.core.model.EvaluatedPanZoom.IDENTITY
    val stageTrans = if (activeWindow != null && activeClip?.isStillImage != true) {
        val durMs = activeWindow.durationMs.coerceAtLeast(1L)
        val posInClipMs = (playheadMs - activeWindow.startMs).coerceIn(0L, durMs)
        evaluateSafeStageTransition(activeClip, posInClipMs, durMs)
    } else {
        SafeStageTransition.IDENTITY
    }

    val geometryClip = activeClip
    val isEditingCropHere = cropEditClipId != null && cropEditClipId == geometryClip?.id
    val safeCrop = if (isEditingCropHere) null else geometryClip?.crop?.sanitized()?.takeUnless { it.isIdentity }
    val cropScaleX = if (safeCrop != null) (1f / (safeCrop.right - safeCrop.left).coerceAtLeast(0.05f)).coerceIn(1f, 20f) else 1f
    val cropScaleY = if (safeCrop != null) (1f / (safeCrop.bottom - safeCrop.top).coerceAtLeast(0.05f)).coerceIn(1f, 20f) else 1f
    val cropCenterX = if (safeCrop != null) (safeCrop.left + safeCrop.right) * 0.5f else 0.5f
    val cropCenterY = if (safeCrop != null) (safeCrop.top + safeCrop.bottom) * 0.5f else 0.5f
    val flipX = if (geometryClip?.flipHorizontal == true) -1f else 1f
    val flipY = if (geometryClip?.flipVertical == true) -1f else 1f
    val rotDeg = (geometryClip?.rotationDegrees ?: 0).toFloat()

    Box(modifier.clipToBounds()) {
        // Transition motion wraps the clip transform (matching MainStillImageLayer order).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = stageTrans.rotationDegrees
                    scaleX = stageTrans.scale * panZoomEval.scale
                    scaleY = stageTrans.scale * panZoomEval.scale
                    translationX = (stageTrans.translationXFraction + panZoomEval.offsetXFraction) * size.width
                    translationY = (-stageTrans.translationYFraction + panZoomEval.offsetYFraction) * size.height
                },
        ) {
            // Outer layer applies rotation/flip; inner layer applies normalized crop first (matches Media3VideoExporter).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = rotDeg
                        scaleX = flipX
                        scaleY = flipY
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = cropScaleX
                            scaleY = cropScaleY
                            translationX = (0.5f - cropCenterX) * size.width * cropScaleX
                            translationY = (0.5f - cropCenterY) * size.height * cropScaleY
                        },
                ) {
                    content()
                }
            }
        }
        if (stageTrans.lumaBurn > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFFA640).copy(alpha = (stageTrans.lumaBurn * 0.45f).coerceIn(0f, 0.55f))),
            )
        }
        if (stageTrans.scrimAlpha > 0.001f) {
            val scrimColor = if (stageTrans.scrimIsWhite) Color.White else Color.Black
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor.copy(alpha = stageTrans.scrimAlpha)),
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun MainVideoTextureSurface(
    player: ExoPlayer,
    fillContainer: Boolean = false,
    onObservedVideoRatio: ((Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // Key on `player` so every swapVideoPlayer() creates a brand-new TextureView + SurfaceTexture.
    // Reusing the same TextureView across an ExoPlayer release/create with Media3 GL VideoEffects
    // collides with the dying player's async EGLSurface teardown (EGL_BAD_NATIVE_WINDOW -> black screen).
    key(player) {
        val textureRef = remember { arrayOfNulls<TextureView>(1) }
        val videoSizeRef = remember { floatArrayOf(0f, 0f) }
        val fillContainerState = rememberUpdatedState(fillContainer)
        val onRatioState = rememberUpdatedState(onObservedVideoRatio)

        val applyFitTransform = remember {
            { tv: TextureView ->
                val tw = tv.width.toFloat()
                val th = tv.height.toFloat()
                if (fillContainerState.value) {
                    // Auto Canvas already sizes the stage Box to the video's exact aspect ratio:
                    // keep identity matrix so TextureView fills edge-to-edge with zero black bars.
                    tv.setTransform(Matrix())
                } else {
                    val vw = videoSizeRef[0]
                    val vh = videoSizeRef[1]
                    if (vw > 0f && vh > 0f && tw > 0f && th > 0f) {
                        val videoRatio = vw / vh
                        val viewRatio = tw / th
                        val scaleX: Float
                        val scaleY: Float
                        if (kotlin.math.abs(videoRatio - viewRatio) / viewRatio < 0.02f) {
                            scaleX = 1f
                            scaleY = 1f
                        } else if (videoRatio > viewRatio) {
                            scaleX = 1f
                            scaleY = viewRatio / videoRatio
                        } else {
                            scaleX = videoRatio / viewRatio
                            scaleY = 1f
                        }
                        val matrix = Matrix().apply {
                            setScale(scaleX, scaleY, tw * 0.5f, th * 0.5f)
                        }
                        tv.setTransform(matrix)
                    }
                }
            }
        }

        DisposableEffect(player) {
            fun recordSize(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val rot = ((videoSize.unappliedRotationDegrees % 360) + 360) % 360
                    val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f
                    val dispW = if (rot == 90 || rot == 270) videoSize.height.toFloat() else videoSize.width.toFloat() * par
                    val dispH = if (rot == 90 || rot == 270) videoSize.width.toFloat() * par else videoSize.height.toFloat()
                    videoSizeRef[0] = dispW
                    videoSizeRef[1] = dispH
                    if (dispH > 0f) {
                        val ratio = dispW / dispH
                        if (ratio.isFinite() && ratio > 0f) {
                            onRatioState.value?.invoke(ratio)
                        }
                    }
                    textureRef[0]?.let(applyFitTransform)
                }
            }
            recordSize(player.videoSize)
            val listener = object : androidx.media3.common.Player.Listener {
                override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                    recordSize(videoSize)
                }
            }
            player.addListener(listener)
            onDispose {
                player.removeListener(listener)
                textureRef[0]?.let { tv -> runCatching { player.clearVideoTextureView(tv) } }
                textureRef[0] = null
            }
        }

        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        (v as? TextureView)?.let(applyFitTransform)
                    }
                    textureRef[0] = this
                    player.setVideoTextureView(this)
                    applyFitTransform(this)
                }
            },
            update = { tv ->
                tv.isOpaque = false
                textureRef[0] = tv
                applyFitTransform(tv)
            },
        )
    }
}

/**
 * Renders a pooled PiP ExoPlayer into a transparent [TextureView] (`isOpaque = false`) so
 * [ChromaKeyGlEffect]'s premultiplied alpha keys out green/blue backgrounds cleanly on device.
 * Deduplicates `setVideoTextureView` calls so 60 Hz playhead ticks never re-attach the surface.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun ChromaTransparentPipTexture(
    clipId: String,
    player: ExoPlayer?,
    modifier: Modifier = Modifier,
) {
    val textureRef = remember(clipId) { arrayOfNulls<TextureView>(1) }
    val boundPlayerRef = remember(clipId) { arrayOfNulls<ExoPlayer>(1) }

    DisposableEffect(clipId, player) {
        val captured = player
        val existingTv = textureRef[0]
        if (existingTv != null && boundPlayerRef[0] !== captured) {
            boundPlayerRef[0]?.clearVideoTextureView(existingTv)
            if (captured != null) captured.setVideoTextureView(existingTv)
            boundPlayerRef[0] = captured
        }
        onDispose {
            val tv = textureRef[0]
            if (tv != null && boundPlayerRef[0] === captured) {
                captured?.clearVideoTextureView(tv)
                boundPlayerRef[0] = null
            }
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                textureRef[0] = this
                if (player != null) {
                    player.setVideoTextureView(this)
                    boundPlayerRef[0] = player
                }
            }
        },
        update = { tv ->
            tv.isOpaque = false
            textureRef[0] = tv
            if (boundPlayerRef[0] !== player) {
                boundPlayerRef[0]?.clearVideoTextureView(tv)
                if (player != null) {
                    player.setVideoTextureView(tv)
                }
                boundPlayerRef[0] = player
            }
        },
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun MainStillImageLayer(
    project: com.projectmediapro.core.model.Project,
    clipFilePaths: Map<String, String>,
    engine: StudioPlaybackEngine,
    playheadFlow: StateFlow<Long>,
    isPlaying: Boolean = false,
    canvasColor: Color,
    stageWidthPx: Float,
    stageHeightPx: Float,
    livePanZoomOverride: Pair<String, PanZoomConfig>? = null,
    panZoomEditClipId: String? = null,
    panZoomEditingEnd: Boolean = false,
    cropEditClipId: String? = null,
    modifier: Modifier = Modifier,
) {
    val playheadMs by playheadFlow.collectAsStateWithLifecycle()
    val videoWindows = remember(project) { MainTrackTimeline.windows(project.videoClips()) }
    val activeWindow = remember(videoWindows, playheadMs) {
        MainTrackTimeline.activeAt(videoWindows, playheadMs)
    }
    if (activeWindow?.clip?.isStillImage != true) return
    val activeClip = activeWindow.clip
    val imagePath = clipFilePaths[activeClip.id] ?: engine.stillImagePathFor(activeClip.id)
    val isEditingStillCrop = cropEditClipId != null && cropEditClipId == activeClip.id
    val activeCrop = remember(activeClip.crop, isEditingStillCrop) {
        if (isEditingStillCrop) null else activeClip.crop?.sanitized()?.takeUnless { it.isIdentity }
    }
    val clipStartMs = activeWindow.startMs
    val clipDurMs = activeWindow.durationMs.coerceAtLeast(1L)
    val posInClipMs = (playheadMs - clipStartMs).coerceIn(0L, clipDurMs)
    val stillProgress = (posInClipMs.toFloat() / clipDurMs.toFloat()).coerceIn(0f, 1f)
    val effectiveStillPz = if (livePanZoomOverride != null && livePanZoomOverride.first == activeClip.id) {
        livePanZoomOverride.second
    } else {
        activeClip.panZoom
    }
    val stillPzProgress = if (!isPlaying && panZoomEditClipId != null && panZoomEditClipId == activeClip.id) {
        if (panZoomEditingEnd) 1f else 0f
    } else {
        stillProgress
    }
    val stillPanZoom = effectiveStillPz?.evaluateAt(stillPzProgress) ?: com.projectmediapro.core.model.EvaluatedPanZoom.IDENTITY
    val stageTrans = evaluateSafeStageTransition(activeClip, posInClipMs, clipDurMs)
    val activeFxLayer = remember(project, playheadMs) {
        FloraFxRuntime.activeFxAt(project, playheadMs)
    }
    val effectiveFx = remember(activeClip.visualEffects, activeFxLayer) {
        if (activeFxLayer != null) {
            FloraFxRuntime.mergeVisualEffects(activeClip.visualEffects, activeFxLayer)
        } else {
            activeClip.visualEffects
        }
    }
    val gradeParams = remember(effectiveFx) {
        EditorPlaybackMapper.toColorGradeParams(effectiveFx)
    }
    val colorFilter = remember(gradeParams) {
        buildStillColorFilter(gradeParams)
    }
    val stillContext = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = imagePath, key2 = activeCrop) {
        value = if (imagePath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                decodeSampledBitmap(stillContext, imagePath, maxDimPx = 1440, crop = activeCrop)
            }
        }
    }
    Box(
        modifier = modifier.background(canvasColor),
        contentAlignment = Alignment.Center,
    ) {
        val img = bitmap
        if (img != null) {
            val rotated90 = (activeClip.rotationDegrees % 180) != 0
            val displayW = (if (rotated90) img.height else img.width).toFloat().coerceAtLeast(1f)
            val displayH = (if (rotated90) img.width else img.height).toFloat().coerceAtLeast(1f)
            val stillMaskBitmap = remember(activeClip.mask, displayW, displayH) {
                if (activeClip.hasActiveMask) {
                    ClipMaskBitmapHelper.getOrCreateImageBitmap(
                        stack = activeClip.mask,
                        targetWidthPx = displayW,
                        targetHeightPx = displayH,
                    )
                } else {
                    null
                }
            }
            val stillMaskModifier = if (stillMaskBitmap != null) {
                Modifier
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        val imgAspect = displayW / displayH
                        val boxAspect = size.width / size.height.coerceAtLeast(1f)
                        val drawW: Float
                        val drawH: Float
                        if (imgAspect >= boxAspect) {
                            drawW = size.width
                            drawH = size.width / imgAspect
                        } else {
                            drawH = size.height
                            drawW = size.height * imgAspect
                        }
                        val left = ((size.width - drawW) * 0.5f).toInt().coerceAtLeast(0)
                        val top = ((size.height - drawH) * 0.5f).toInt().coerceAtLeast(0)
                        val right = (left + drawW.roundToInt()).coerceAtMost(size.width.roundToInt())
                        val bottom = (top + drawH.roundToInt()).coerceAtMost(size.height.roundToInt())
                        val dstW = (right - left).coerceAtLeast(1)
                        val dstH = (bottom - top).coerceAtLeast(1)
                        // Clear any 1px subpixel border outside dst so DstIn masks cleanly
                        if (top > 0) drawRect(Color.Transparent, size = androidx.compose.ui.geometry.Size(size.width, top.toFloat()), blendMode = BlendMode.Clear)
                        if (bottom < size.height) drawRect(Color.Transparent, topLeft = Offset(0f, bottom.toFloat()), size = androidx.compose.ui.geometry.Size(size.width, size.height - bottom), blendMode = BlendMode.Clear)
                        if (left > 0) drawRect(Color.Transparent, size = androidx.compose.ui.geometry.Size(left.toFloat(), size.height), blendMode = BlendMode.Clear)
                        if (right < size.width) drawRect(Color.Transparent, topLeft = Offset(right.toFloat(), 0f), size = androidx.compose.ui.geometry.Size(size.width - right, size.height), blendMode = BlendMode.Clear)
                        drawImage(
                            image = stillMaskBitmap,
                            dstOffset = IntOffset(left, top),
                            dstSize = IntSize(dstW, dstH),
                            blendMode = BlendMode.DstIn,
                        )
                    }
            } else {
                Modifier
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = stageTrans.rotationDegrees
                        scaleX = stageTrans.scale * stillPanZoom.scale
                        scaleY = stageTrans.scale * stillPanZoom.scale
                        translationX = (stageTrans.translationXFraction + stillPanZoom.offsetXFraction) * stageWidthPx
                        translationY = (-stageTrans.translationYFraction + stillPanZoom.offsetYFraction) * stageHeightPx
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(stillMaskModifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        bitmap = img,
                        contentDescription = "Photo clip preview",
                        contentScale = ContentScale.Fit,
                        colorFilter = colorFilter,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                rotationZ = activeClip.rotationDegrees.toFloat()
                                scaleX = if (activeClip.flipHorizontal) -1f else 1f
                                scaleY = if (activeClip.flipVertical) -1f else 1f
                            },
                    )
                }
            }
        }
        if (stageTrans.lumaBurn > 0.001f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFFFA640).copy(alpha = (stageTrans.lumaBurn * 0.45f).coerceIn(0f, 0.55f))),
            )
        }
        if (stageTrans.scrimAlpha > 0.001f) {
            val scrimColor = if (stageTrans.scrimIsWhite) Color.White else Color.Black
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(scrimColor.copy(alpha = stageTrans.scrimAlpha)),
            )
        }
        if (gradeParams.vignette > 0.01f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = (gradeParams.vignette * 0.8f).coerceIn(0f, 0.9f))),
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = maxOf(size.width, size.height) * 0.65f,
                    ),
                )
            }
        }
        if (gradeParams.halation > 0.01f || effectiveFx?.hasGlow == true) {
            val leakAlpha = maxOf(gradeParams.halation * 0.28f, if (effectiveFx?.hasGlow == true) 0.16f else 0f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                        colors = listOf(Color(0xFFFF8C42).copy(alpha = leakAlpha), Color.Transparent, Color(0xFFFFD166).copy(alpha = leakAlpha * 0.6f)),
                    ),
                )
            }
        }
    }
}

private fun buildColorMatrixValues(params: ColorGradeParams): FloatArray? {
    val hasLook = params.look != StudioLook.NONE && params.lookIntensity > 0.001f
    if (!hasLook && params.brightness == 0f && params.contrast == 0f && params.saturation == 0f &&
        params.warmth == 0f && params.tint == 0f && params.hue == 0f
    ) {
        return null
    }
    val lookAmt = if (hasLook) params.lookIntensity.coerceIn(0f, 1f) else 0f
    val lookSat = 1f + (params.lookSaturation() - 1f) * lookAmt
    val lookContrast = 1f + (params.lookContrast() - 1f) * lookAmt
    val gain = params.lookGain()
    val lift = params.lookLift()
    val effSat = (lookSat * (1f + params.saturation)).coerceIn(0f, 2.5f)
    val effContrast = (lookContrast * (1f + params.contrast)).coerceIn(0.2f, 2.4f)

    // Base saturation matrix
    val satMatrix = ColorMatrix().apply { setToSaturation(effSat) }

    // Rodrigues RGB hue rotation matrix preserving luminance
    val rad = Math.toRadians(params.hue.toDouble())
    val cosA = kotlin.math.cos(rad).toFloat()
    val sinA = kotlin.math.sin(rad).toFloat()
    val k = 1f / 3f
    val s = kotlin.math.sqrt(k.toDouble()).toFloat()
    val hueMatrix = ColorMatrix(
        floatArrayOf(
            cosA + (1f - cosA) * k, (1f - cosA) * k - s * sinA, (1f - cosA) * k + s * sinA, 0f, 0f,
            (1f - cosA) * k + s * sinA, cosA + (1f - cosA) * k, (1f - cosA) * k - s * sinA, 0f, 0f,
            (1f - cosA) * k - s * sinA, (1f - cosA) * k + s * sinA, cosA + (1f - cosA) * k, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )

    val gR = 1f + (gain[0] - 1f) * lookAmt
    val gG = 1f + (gain[1] - 1f) * lookAmt
    val gB = 1f + (gain[2] - 1f) * lookAmt
    val baseTranslate = (1f - effContrast) * 127.5f + params.brightness * 0.35f * 255f * effContrast
    val redTranslate = baseTranslate + (lift[0] * lookAmt + params.warmth * 0.08f + params.tint * 0.04f) * 255f
    val greenTranslate = baseTranslate + (lift[1] * lookAmt - params.tint * 0.08f) * 255f
    val blueTranslate = baseTranslate + (lift[2] * lookAmt - params.warmth * 0.08f + params.tint * 0.04f) * 255f

    val toneMatrix = ColorMatrix(
        floatArrayOf(
            effContrast * gR, 0f, 0f, 0f, redTranslate,
            0f, effContrast * gG, 0f, 0f, greenTranslate,
            0f, 0f, effContrast * gB, 0f, blueTranslate,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    toneMatrix.timesAssign(hueMatrix)
    toneMatrix.timesAssign(satMatrix)
    if (hasLook && (params.look == StudioLook.NEGATIVE || params.look == StudioLook.XRAY)) {
        val invAmt = lookAmt.coerceIn(0f, 1f)
        val diag = 1f - 2f * invAmt
        val shift = 255f * invAmt
        val invertMatrix = ColorMatrix(
            floatArrayOf(
                diag, 0f, 0f, 0f, shift,
                0f, diag, 0f, 0f, shift,
                0f, 0f, diag, 0f, shift,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
        toneMatrix.timesAssign(invertMatrix)
    }
    return toneMatrix.values
}

private fun buildStillColorFilter(params: ColorGradeParams): ColorFilter? {
    val values = buildColorMatrixValues(params) ?: return null
    return ColorFilter.colorMatrix(ColorMatrix(values))
}

private fun buildAndroidColorFilter(params: ColorGradeParams): android.graphics.ColorFilter? {
    val values = buildColorMatrixValues(params) ?: return null
    return android.graphics.ColorMatrixColorFilter(values)
}

@Composable
private fun StaticOverlayImage(
    path: String?,
    boxWidth: Dp,
    overlayShape: RoundedCornerShape,
    borderWidthFraction: Float,
    borderColor: Color,
    blendMode: OverlayBlendMode = OverlayBlendMode.NORMAL,
    chromaKey: ChromaKeyConfig = ChromaKeyConfig(),
    colorFilter: ColorFilter? = null,
    fillBounds: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val overlayContext = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = path, key2 = blendMode, key3 = chromaKey) {
        value = if (path.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                decodeSampledBitmap(
                    context = overlayContext,
                    path = path,
                    maxDimPx = 1024,
                    blendMode = blendMode,
                    chromaKey = chromaKey,
                )
            }
        }
    }
    val img = bitmap
    if (img != null) {
        val ratio = (img.width.toFloat() / img.height.toFloat().coerceAtLeast(1f)).coerceIn(0.25f, 4f)
        val minEdgeDp = minOf(boxWidth, boxWidth / ratio)
        val borderDp = if (borderWidthFraction > OverlayVisualStyle.MIN_VISIBLE_FRACTION) {
            minEdgeDp * borderWidthFraction
        } else {
            0.dp
        }
        Box(
            modifier = modifier
                .then(if (fillBounds) Modifier.fillMaxSize() else Modifier.aspectRatio(ratio))
                .clip(overlayShape)
                .then(
                    if (borderDp > 0.dp) {
                        Modifier.border(borderDp, borderColor, overlayShape)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Image(
                bitmap = img,
                contentDescription = "Overlay image",
                contentScale = if (fillBounds) ContentScale.FillBounds else ContentScale.Fit,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun decodeSampledBitmap(
    context: Context,
    path: String,
    maxDimPx: Int,
    crop: ClipCrop? = null,
    blendMode: OverlayBlendMode = OverlayBlendMode.NORMAL,
    chromaKey: ChromaKeyConfig = ChromaKeyConfig(),
): ImageBitmap? {
    val isContentUri = path.startsWith("content://")
    val uri = if (isContentUri) runCatching { Uri.parse(path) }.getOrNull() else null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    if (uri != null) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
        }
    } else {
        BitmapFactory.decodeFile(path, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDimPx || bounds.outHeight / sampleSize > maxDimPx) {
        sampleSize *= 2
    }
    // Always decode as ARGB_8888 so PNG alpha transparency is preserved accurately.
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val raw = if (uri != null) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull()
    } else {
        BitmapFactory.decodeFile(path, opts)
    } ?: return null
    val oriented = applyExifOrientationWithContext(context, path, raw)
    val cropped = if (crop != null) applyNormalizedCrop(oriented, crop) else oriented
    val keyedBitmap = if (chromaKey.enabled) {
        applyChromaKeyToBitmap(cropped, chromaKey).also {
            if (it !== cropped && !cropped.isRecycled) cropped.recycle()
        }
    } else {
        cropped
    }
    val finalBitmap = if (blendMode != OverlayBlendMode.NORMAL) {
        applyOverlayBlendMode(keyedBitmap, blendMode).also {
            if (it !== keyedBitmap && !keyedBitmap.isRecycled) keyedBitmap.recycle()
        }
    } else {
        keyedBitmap
    }
    return finalBitmap.asImageBitmap()
}

private fun applyOverlayBlendMode(src: Bitmap, mode: OverlayBlendMode): Bitmap {
    if (mode == OverlayBlendMode.NORMAL) return src
    return try {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            pixels[i] = OverlayVisualStyle.transformPixel(pixels[i], mode)
        }
        val out = if (src.isMutable && src.config == Bitmap.Config.ARGB_8888) {
            src
        } else {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        out
    } catch (_: OutOfMemoryError) {
        src
    }
}

private fun applyNormalizedCrop(bitmap: Bitmap, crop: ClipCrop): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 1 || h <= 1) return bitmap
    val safeLeft = crop.left.coerceIn(0f, 0.95f)
    val safeTop = crop.top.coerceIn(0f, 0.95f)
    val left = (safeLeft * w).roundToInt().coerceIn(0, w - 1)
    val top = (safeTop * h).roundToInt().coerceIn(0, h - 1)
    val right = (crop.right.coerceIn(safeLeft + 0.05f, 1f) * w).roundToInt().coerceIn(left + 1, w)
    val bottom = (crop.bottom.coerceIn(safeTop + 0.05f, 1f) * h).roundToInt().coerceIn(top + 1, h)
    val cropW = (right - left).coerceAtLeast(1)
    val cropH = (bottom - top).coerceAtLeast(1)
    if (left == 0 && top == 0 && cropW == w && cropH == h) return bitmap
    return runCatching {
        val cropped = Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
        if (cropped !== bitmap) bitmap.recycle()
        cropped
    }.getOrDefault(bitmap)
}

private fun applyExifOrientationWithContext(context: Context, path: String, bitmap: Bitmap): Bitmap {
    val orientation = runCatching {
        val exif = if (path.startsWith("content://")) {
            val stream = context.contentResolver.openInputStream(Uri.parse(path)) ?: return@runCatching ExifInterface.ORIENTATION_NORMAL
            stream.use { ExifInterface(it) }
        } else {
            ExifInterface(path)
        }
        exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL,
        )
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        else -> return bitmap
    }
    return runCatching {
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed !== bitmap) bitmap.recycle()
        transformed
    }.getOrDefault(bitmap)
}

// Transitions whose primary motion/scrim/flash preview in Compose (export adds directional/radial
// blur and edge mirroring where applicable).
private val COMPOSE_PREVIEWED_TRANSITIONS: Set<ClipTransition> = setOf(
    ClipTransition.NONE,
    ClipTransition.FADE_BLACK,
    ClipTransition.FADE_WHITE,
    ClipTransition.ZOOM_IN,
    ClipTransition.ZOOM_OUT,
    ClipTransition.WHIP_LEFT,
    ClipTransition.WHIP_RIGHT,
    ClipTransition.SLIDE_UP,
    ClipTransition.SLIDE_DOWN,
    ClipTransition.SPIN_CW,
    ClipTransition.SPIN_CCW,
    ClipTransition.FLASH_ZOOM,
    ClipTransition.LUMA_BURN,
    ClipTransition.PULSE,
    ClipTransition.MIRROR,
    ClipTransition.PAGE_TURN,
)

// Video clips also preview MORPH_CUT live via MorphCutGlEffect unless bypassed in bypassedPreviewEffects.
private val VIDEO_LIVE_PREVIEWED_TRANSITIONS: Set<ClipTransition> =
    COMPOSE_PREVIEWED_TRANSITIONS + ClipTransition.MORPH_CUT

private data class SafeStageTransition(
    val scale: Float = 1f,
    val rotationDegrees: Float = 0f,
    val translationXFraction: Float = 0f,
    val translationYFraction: Float = 0f,
    val scrimAlpha: Float = 0f,
    val scrimIsWhite: Boolean = false,
    val lumaBurn: Float = 0f,
) {
    companion object {
        val IDENTITY = SafeStageTransition()
    }
}

private fun evaluateSafeStageTransition(
    clip: Clip?,
    posInClipMs: Long,
    durMs: Long,
): SafeStageTransition {
    if (clip == null) return SafeStageTransition.IDENTITY
    val fx = clip.visualEffects
    val base = if (fx?.hasGradeTransitions == true) {
        fx.transitionTransformAt(posInClipMs, durMs)
    } else {
        ClipTransitionTransform.IDENTITY
    }
    val animTrans = clip.animation?.takeIf { !it.isIdentity }?.let {
        ClipAnimationEvaluator.toVideoTransitionTransform(
            ClipAnimationEvaluator.evaluate(it, posInClipMs, durMs),
        )
    } ?: ClipTransitionTransform.IDENTITY
    val combined = base.combine(animTrans)
    return SafeStageTransition(
        scale = safeFinite(combined.scale, 1f).coerceIn(0.05f, 10f),
        rotationDegrees = safeFinite(combined.rotationDegrees, 0f),
        translationXFraction = safeFinite(combined.translationXFraction, 0f).coerceIn(-4f, 4f),
        translationYFraction = safeFinite(combined.translationYFraction, 0f).coerceIn(-4f, 4f),
        scrimAlpha = safeFinite(combined.scrimAlpha, 0f).coerceIn(0f, 1f),
        scrimIsWhite = combined.scrimIsWhite,
        lumaBurn = safeFinite(combined.lumaBurn, 0f).coerceIn(0f, 1f),
    )
}

private fun safeFinite(value: Float, fallback: Float = 0f): Float =
    if (value.isFinite()) value else fallback

private data class PreviewClipWindow(
    val clip: Clip,
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long,
)


private fun applyChromaKeyToBitmap(src: Bitmap, config: ChromaKeyConfig): Bitmap {
    if (!config.enabled) return src
    return try {
        val safe = config.sanitized()
        val (keyCb, keyCr) = safe.keyChroma()
        val sim = safe.similarity
        val smooth = safe.smoothness
        val spill = safe.spillSuppression
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val px = pixels[i]
            val srcA = (px ushr 24) and 0xFF
            if (srcA == 0) continue
            val r = ((px ushr 16) and 0xFF) / 255f
            val g = ((px ushr 8) and 0xFF) / 255f
            val b = (px and 0xFF) / 255f
            val (cb, cr) = ChromaKeyMath.rgbToCbCr(r, g, b)
            val dist = ChromaKeyMath.chromaDistance(cb, cr, keyCb, keyCr)
            val mask = ChromaKeyMath.keyAlpha(dist, sim, smooth)
            val outA = (srcA * mask).roundToInt().coerceIn(0, 255)
            if (outA == 0) {
                pixels[i] = 0
            } else if (spill > 0.001f && mask < 0.999f) {
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val despillAmt = ((1f - mask) * spill).coerceIn(0f, 1f)
                val nr = ((r + (luma - r) * despillAmt) * 255f).roundToInt().coerceIn(0, 255)
                val ng = ((g + (luma - g) * despillAmt) * 255f).roundToInt().coerceIn(0, 255)
                val nb = ((b + (luma - b) * despillAmt) * 255f).roundToInt().coerceIn(0, 255)
                pixels[i] = (outA shl 24) or (nr shl 16) or (ng shl 8) or nb
            } else {
                pixels[i] = (outA shl 24) or (px and 0x00FFFFFF)
            }
        }
        val out = if (src.isMutable && src.config == Bitmap.Config.ARGB_8888) {
            src
        } else {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        out
    } catch (_: OutOfMemoryError) {
        src
    }
}

@Composable
private fun PanZoomPreviewGestureOverlay(
    clip: Clip,
    liveConfig: PanZoomConfig?,
    editingEnd: Boolean,
    stageWidthPx: Float,
    stageHeightPx: Float,
    onLivePreview: (PanZoomConfig?) -> Unit,
    onEvent: (EditorEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestClip by rememberUpdatedState(clip)
    val latestLiveConfig by rememberUpdatedState(liveConfig)
    val latestEditingEnd by rememberUpdatedState(editingEnd)
    val latestOnLivePreview by rememberUpdatedState(onLivePreview)
    val latestOnEvent by rememberUpdatedState(onEvent)
    val latestW by rememberUpdatedState(stageWidthPx.coerceAtLeast(1f))
    val latestH by rememberUpdatedState(stageHeightPx.coerceAtLeast(1f))
    val activePz = (clip.panZoom ?: PanZoomConfig()).sanitized()
    val badgeText = when {
        activePz.linked -> "PAN & ZOOM · START = END (PINCH / DRAG)"
        editingEnd -> "PAN & ZOOM · END FRAME (PINCH / DRAG)"
        else -> "PAN & ZOOM · START FRAME (PINCH / DRAG)"
    }

    Box(
        modifier = modifier
            .border(1.5.dp, EditorStudioTokens.SelectionGold.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
            .pointerInput(clip.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    var working = (latestLiveConfig ?: latestClip.panZoom ?: PanZoomConfig()).sanitized()
                    var mutated = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        val zoom = event.calculateZoom().let { if (it.isFinite() && it > 0f) it else 1f }
                        val pan = event.calculatePan()
                        if (kotlin.math.abs(zoom - 1f) > 0.0005f || pan != Offset.Zero) {
                            val isEnd = latestEditingEnd && !working.linked
                            val curScale = if (isEnd) working.endScale else working.startScale
                            val curX = if (isEnd) working.endOffsetX else working.startOffsetX
                            val curY = if (isEnd) working.endOffsetY else working.startOffsetY
                            val nextScale = (curScale * zoom).coerceIn(PanZoomConfig.MIN_SCALE, PanZoomConfig.MAX_SCALE)
                            val dxFrac = pan.x / latestW
                            val dyFrac = pan.y / latestH
                            val nextX = (curX + dxFrac).coerceIn(PanZoomConfig.MIN_OFFSET, PanZoomConfig.MAX_OFFSET)
                            val nextY = (curY + dyFrac).coerceIn(PanZoomConfig.MIN_OFFSET, PanZoomConfig.MAX_OFFSET)
                            working = when {
                                working.linked -> working.copy(
                                    startScale = nextScale,
                                    startOffsetX = nextX,
                                    startOffsetY = nextY,
                                    endScale = nextScale,
                                    endOffsetX = nextX,
                                    endOffsetY = nextY,
                                )
                                isEnd -> working.copy(
                                    endScale = nextScale,
                                    endOffsetX = nextX,
                                    endOffsetY = nextY,
                                )
                                else -> working.copy(
                                    startScale = nextScale,
                                    startOffsetX = nextX,
                                    startOffsetY = nextY,
                                )
                            }.sanitized()
                            mutated = true
                            latestOnLivePreview(working)
                            event.changes.forEach { it.consume() }
                        }
                        if (!anyPressed) break
                    }
                    if (mutated) {
                        // Keep live preview active until persisted clip.panZoom catches up (zero snap-back flicker)
                        latestOnLivePreview(working)
                        latestOnEvent(EditorEvent.ApplyPanZoom(working, latestClip.id))
                    }
                }
            },
    ) {
        Surface(
            color = EditorStudioTokens.ChromePanel.copy(alpha = 0.82f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 6.dp),
        ) {
            Text(
                text = badgeText,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = EditorStudioTokens.SelectionGold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun CropPreviewGestureOverlay(
    clip: Clip,
    stageWidthPx: Float,
    stageHeightPx: Float,
    onEvent: (EditorEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestClip by rememberUpdatedState(clip)
    val latestOnEvent by rememberUpdatedState(onEvent)
    val latestW by rememberUpdatedState(stageWidthPx.coerceAtLeast(1f))
    val latestH by rememberUpdatedState(stageHeightPx.coerceAtLeast(1f))
    val activeCrop = (clip.crop ?: ClipCrop()).sanitized()
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier.pointerInput(clip.id) {
            awaitPointerEventScope {
                while (true) {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cur = (latestClip.crop ?: ClipCrop()).sanitized()
                    val lPx = cur.left * latestW
                    val rPx = cur.right * latestW
                    val tPx = cur.top * latestH
                    val bPx = cur.bottom * latestH
                    val px = down.position.x
                    val py = down.position.y
                    val slop = 44f
                    val nearL = kotlin.math.abs(px - lPx) <= slop
                    val nearR = kotlin.math.abs(px - rPx) <= slop
                    val nearT = kotlin.math.abs(py - tPx) <= slop
                    val nearB = kotlin.math.abs(py - bPx) <= slop
                    val dragL = nearL || (!nearR && !nearT && !nearB && px < (lPx + rPx) * 0.5f && kotlin.math.abs(px - lPx) < kotlin.math.abs(py - tPx))
                    val dragR = nearR
                    val dragT = nearT
                    val dragB = nearB
                    val startX = px
                    val startY = py
                    down.consume()
                    while (true) {
                        val ev = awaitPointerEvent()
                        val p = ev.changes.firstOrNull { it.pressed } ?: break
                        val dxFrac = (p.position.x - startX) / latestW
                        val dyFrac = (p.position.y - startY) / latestH
                        val nextL = if (dragL) (cur.left + dxFrac).coerceIn(0f, (cur.right - 0.1f).coerceAtLeast(0f)) else cur.left
                        val nextR = if (dragR) (cur.right + dxFrac).coerceIn((nextL + 0.1f).coerceAtMost(1f), 1f) else cur.right
                        val nextT = if (dragT) (cur.top + dyFrac).coerceIn(0f, (cur.bottom - 0.1f).coerceAtLeast(0f)) else cur.top
                        val nextB = if (dragB) (cur.bottom + dyFrac).coerceIn((nextT + 0.1f).coerceAtMost(1f), 1f) else cur.bottom
                        val next = ClipCrop(nextL, nextT, nextR, nextB).sanitized()
                        latestOnEvent(EditorEvent.ApplyCrop(if (next.isIdentity) null else next))
                        p.consume()
                    }
                }
            }
        },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val l = activeCrop.left * size.width
            val r = activeCrop.right * size.width
            val t = activeCrop.top * size.height
            val b = activeCrop.bottom * size.height
            val scrim = Color.Black.copy(alpha = 0.56f)
            if (t > 0f) drawRect(scrim, topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(size.width, t))
            if (b < size.height) drawRect(scrim, topLeft = Offset(0f, b), size = androidx.compose.ui.geometry.Size(size.width, size.height - b))
            if (l > 0f) drawRect(scrim, topLeft = Offset(0f, t), size = androidx.compose.ui.geometry.Size(l, (b - t).coerceAtLeast(0f)))
            if (r < size.width) drawRect(scrim, topLeft = Offset(r, t), size = androidx.compose.ui.geometry.Size(size.width - r, (b - t).coerceAtLeast(0f)))
            // Crop frame + rule-of-thirds grid
            val cw = (r - l).coerceAtLeast(1f)
            val ch = (b - t).coerceAtLeast(1f)
            drawRect(color = primary, topLeft = Offset(l, t), size = androidx.compose.ui.geometry.Size(cw, ch), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
            for (i in 1..2) {
                val gx = l + cw * (i / 3f)
                val gy = t + ch * (i / 3f)
                drawLine(Color.White.copy(alpha = 0.35f), Offset(gx, t), Offset(gx, b), strokeWidth = 1.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.35f), Offset(l, gy), Offset(r, gy), strokeWidth = 1.dp.toPx())
            }
            // Corner & edge grab handles
            val hr = 6.dp.toPx()
            val handles = listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b), Offset((l + r) * 0.5f, t), Offset((l + r) * 0.5f, b), Offset(l, (t + b) * 0.5f), Offset(r, (t + b) * 0.5f))
            for (h in handles) {
                drawCircle(Color.White, radius = hr, center = h)
                drawCircle(primary, radius = hr, center = h, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
            }
        }
        Surface(
            color = EditorStudioTokens.ChromePanel.copy(alpha = 0.85f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp),
        ) {
            Text(
                text = "CROP · DRAG EDGES OR CORNERS",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}


private tailrec fun android.content.Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

/**
 * Interactive preview eyedropper overlay that captures the live preview stage (video TextureView +
 * Compose layers) via PixelCopy on API 26+, letting the user drag or tap anywhere on the canvas
 * with a live magnifying crosshair loupe to sample an exact pixel color.
 */
@Composable
private fun PreviewEyedropperOverlay(
    request: PreviewEyedropperRequest,
    stageWindowRect: android.graphics.Rect?,
    stageWidthPx: Float,
    stageHeightPx: Float,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var snapshotBitmap by remember(request) { mutableStateOf<Bitmap?>(null) }
    var touchPos by remember(request) {
        mutableStateOf(
            Offset(
                (stageWidthPx * 0.5f).coerceAtLeast(1f),
                (stageHeightPx * 0.5f).coerceAtLeast(1f),
            ),
        )
    }
    var sampledArgb by remember(request) { mutableStateOf(request.initialArgb) }

    LaunchedEffect(request, stageWindowRect) {
        val srcRect = stageWindowRect ?: return@LaunchedEffect
        val w = srcRect.width().coerceAtLeast(2)
        val h = srcRect.height().coerceAtLeast(2)
        val activity = context.findActivityOrNull() ?: return@LaunchedEffect
        val window = activity.window ?: return@LaunchedEffect
        runCatching {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            PixelCopy.request(
                window,
                srcRect,
                bmp,
                { copyResult ->
                    if (copyResult == PixelCopy.SUCCESS) {
                        snapshotBitmap = bmp
                        val cx = (bmp.width / 2).coerceIn(0, bmp.width - 1)
                        val cy = (bmp.height / 2).coerceIn(0, bmp.height - 1)
                        sampledArgb = (bmp.getPixel(cx, cy).toLong() and 0xFFFFFFFFL) or 0xFF000000L
                    } else {
                        bmp.recycle()
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        }
    }

    DisposableEffect(request) {
        onDispose {
            snapshotBitmap?.recycle()
            snapshotBitmap = null
        }
    }

    fun sampleAt(pos: Offset): Long {
        val bmp = snapshotBitmap ?: return sampledArgb
        if (bmp.isRecycled || stageWidthPx <= 1f || stageHeightPx <= 1f) return sampledArgb
        val px = ((pos.x / stageWidthPx) * bmp.width).roundToInt().coerceIn(0, bmp.width - 1)
        val py = ((pos.y / stageHeightPx) * bmp.height).roundToInt().coerceIn(0, bmp.height - 1)
        val pixel = bmp.getPixel(px, py)
        return (pixel.toLong() and 0xFFFFFFFFL) or 0xFF000000L
    }

    val sampledInt = sampledArgb.toInt()
    val hexText = remember(sampledInt) { String.format("#%06X", sampledInt and 0xFFFFFF) }

    Box(
        modifier = modifier
            .pointerInput(request, stageWidthPx, stageHeightPx) {
                detectTapGestures { offset ->
                    touchPos = offset
                    val picked = sampleAt(offset)
                    sampledArgb = picked
                    request.onPicked(picked)
                }
            }
            .pointerInput(request, stageWidthPx, stageHeightPx) {
                detectDragGestures(
                    onDragStart = { offset ->
                        touchPos = offset
                        sampledArgb = sampleAt(offset)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        touchPos = change.position
                        sampledArgb = sampleAt(change.position)
                    },
                    onDragEnd = {
                        request.onPicked(sampledArgb)
                    },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = touchPos.x.coerceIn(0f, size.width)
            val cy = touchPos.y.coerceIn(0f, size.height)
            val loupeY = (cy - 44.dp.toPx()).coerceAtLeast(36.dp.toPx())
            val loupeRadius = 22.dp.toPx()

            drawCircle(
                color = Color.White,
                radius = 9.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 2.dp.toPx()),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.7f),
                radius = 10.5.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = Color(sampledInt),
                radius = 3.dp.toPx(),
                center = Offset(cx, cy),
            )
            drawCircle(
                color = Color(sampledInt),
                radius = loupeRadius,
                center = Offset(cx, loupeY),
            )
            drawCircle(
                color = Color.White,
                radius = loupeRadius,
                center = Offset(cx, loupeY),
                style = Stroke(width = 3.dp.toPx()),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.6f),
                radius = loupeRadius + 1.5.dp.toPx(),
                center = Offset(cx, loupeY),
                style = Stroke(width = 1.dp.toPx()),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xE6101016))
                .border(1.dp, EditorStudioTokens.SelectionGold.copy(alpha = 0.75f), RoundedCornerShape(20.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color(sampledInt))
                    .border(1.dp, Color.White, CircleShape),
            )
            Text(
                text = "Tap or drag preview · $hexText",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            Text(
                text = "Cancel",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = EditorStudioTokens.AccentDestructive,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { request.onCancel() }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

private val videoFileAspectCache = android.util.LruCache<String, Float>(32)

private fun resolveVideoFileAspect(context: android.content.Context, filePath: String?): Float? {
    if (filePath.isNullOrBlank()) return null
    val cached = synchronized(videoFileAspectCache) {
        videoFileAspectCache.get(filePath)
    }
    if (cached != null) return cached
    val ratio = runCatching {
        val mmr = android.media.MediaMetadataRetriever()
        try {
            if (filePath.startsWith("content://", ignoreCase = true)) {
                mmr.setDataSource(context, android.net.Uri.parse(filePath))
            } else {
                mmr.setDataSource(filePath)
            }
            val w = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = ((mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0) % 360 + 360) % 360
            if (w <= 0 || h <= 0) return@runCatching null
            val dispW = if (rot == 90 || rot == 270) h.toFloat() else w.toFloat()
            val dispH = if (rot == 90 || rot == 270) w.toFloat() else h.toFloat()
            (dispW / dispH).coerceIn(0.25f, 3.2f)
        } finally {
            runCatching { mmr.release() }
        }
    }.getOrNull()
    if (ratio != null) {
        synchronized(videoFileAspectCache) {
            videoFileAspectCache.put(filePath, ratio)
        }
    }
    return ratio
}
