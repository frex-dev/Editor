package com.projectmediapro.app.editor

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.projectmediapro.core.designsystem.theme.MediaProTimecodeStyle
import com.projectmediapro.core.model.BeatEffectKind
import com.projectmediapro.core.model.BeatMarker
import com.projectmediapro.core.model.Clip
import com.projectmediapro.core.model.ClipTransition
import com.projectmediapro.core.model.TimeFormat
import com.projectmediapro.core.model.TimelineSanitizer
import com.projectmediapro.core.model.audioClips
import com.projectmediapro.core.model.overlayClips
import com.projectmediapro.core.model.textClips
import com.projectmediapro.core.model.videoClips
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * KineMaster-inspired multi-track timeline built for smooth landscape editing:
 * - Full-width timeline with every track lane visible and no fixed left header column.
 * - Fixed center red playhead with pointed ruler cap; horizontal scroll/fling scrubs continuously.
 * - Tiled video/still filmstrip thumbnails and decoded audio waveform bars cached off the main thread.
 * - Golden-yellow selection borders with thick tactile left/right trim handles.
 * - Preserves all track types, 2-finger pinch-to-zoom, long-press drag move/reorder, and edge trimming.
 */
@Composable
fun EditorMultiTrackTimeline(
    loaded: EditorUiState.Loaded,
    playheadFlow: StateFlow<Long>,
    onEvent: (EditorEvent) -> Unit,
    snapEnabled: Boolean = true,
    onOpenTransition: ((clipId: String) -> Unit)? = null,
) {
    val project = loaded.project
    val videoClips = remember(project) { project.videoClips() }
    val audioClips = remember(project) { project.audioClips() }
    val overlayClips = remember(project) { project.overlayClips() }
    val textClips = remember(project) { project.textClips() }
    val captionLines = loaded.captionDocument?.lines.orEmpty()
    val newsOverlays = project.newsOverlays
    val captionOffsetUs = loaded.captionDocument?.globalOffsetUs ?: 0L

    val videoDurationMs = remember(project) {
        TimelineSanitizer.videoDurationMs(project)
            .coerceAtLeast(project.durationMs)
    }
    val totalDurationMs = remember(project) {
        val newsEnd = project.newsOverlays.maxOfOrNull { it.endTimeMs } ?: 0L
        val latest = TimelineSanitizer.latestClipEndMs(project.tracks)
            .coerceAtLeast(TimelineSanitizer.videoDurationMs(project))
            .coerceAtLeast(newsEnd)
        if (latest > 0L) latest else 5_000L
    }

    var dpPerSecond by rememberSaveable { mutableFloatStateOf(48f) }

    val density = LocalDensity.current
    val totalSec = (totalDurationMs.toFloat() / 1_000f).coerceAtLeast(1f)
    val maxSafeDpPerSecond = (60_000f / (density.density.coerceAtLeast(1f) * totalSec)).coerceIn(0.25f, 420f)
    val minDpPerSecond = minOf(2.5f, maxSafeDpPerSecond * 0.15f).coerceAtLeast(0.25f)
    val effectiveDpPerSecond = dpPerSecond.coerceIn(minDpPerSecond, maxSafeDpPerSecond)
    val pxPerMs = with(density) { (effectiveDpPerSecond.dp.toPx()) / 1_000f }.coerceAtLeast(1e-5f)
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()
    val contentWidthDp = (totalSec * effectiveDpPerSecond).dp
    val latestOnEvent by rememberUpdatedState(onEvent)

    val isProgrammaticScroll = remember { booleanArrayOf(false) }
    val lastProgrammaticPx = remember { intArrayOf(-1) }
    val userScrollingState = remember { booleanArrayOf(false) }
    val lastUserSeekWallMs = remember { longArrayOf(-1_000L) }
    val isTimelineDragged by horizontalScroll.interactionSource.collectIsDraggedAsState()
    val latestIsDragged by rememberUpdatedState(isTimelineDragged)

    // 1. User horizontal drag/fling -> continuously scrubs playhead & video smoothly (60Hz throttled)
    LaunchedEffect(horizontalScroll, pxPerMs, totalDurationMs) {
        var lastScrubEmitWallMs = 0L
        var lastScrubTargetMs = Long.MIN_VALUE
        snapshotFlow { Triple(horizontalScroll.value, horizontalScroll.isScrollInProgress, latestIsDragged) }
            .collect { (scrollPx, isScrolling, isDragged) ->
                if (isProgrammaticScroll[0]) return@collect
                if (!isDragged && lastProgrammaticPx[0] >= 0 && abs(scrollPx - lastProgrammaticPx[0]) <= 2) {
                    return@collect
                }
                val targetMs = (scrollPx.toFloat() / pxPerMs).toLong().coerceIn(0L, totalDurationMs)
                val nowWallMs = SystemClock.elapsedRealtime()
                if (isDragged || (userScrollingState[0] && isScrolling)) {
                    userScrollingState[0] = true
                    lastProgrammaticPx[0] = -1
                    lastUserSeekWallMs[0] = nowWallMs
                    if (nowWallMs - lastScrubEmitWallMs >= 16L && abs(targetMs - lastScrubTargetMs) >= 8L) {
                        lastScrubEmitWallMs = nowWallMs
                        lastScrubTargetMs = targetMs
                        latestOnEvent(EditorEvent.SeekTimeline(targetMs, isScrubbing = true))
                    }
                } else if (userScrollingState[0]) {
                    userScrollingState[0] = false
                    lastUserSeekWallMs[0] = nowWallMs
                    lastScrubEmitWallMs = nowWallMs
                    lastScrubTargetMs = targetMs
                    latestOnEvent(EditorEvent.SeekTimeline(targetMs, isScrubbing = false))
                }
            }
    }

    // 2. External playhead updates (playback, zoom, caption tap, beat tap) -> smoothly glide timeline
    LaunchedEffect(playheadFlow, horizontalScroll, pxPerMs, totalDurationMs) {
        lastUserSeekWallMs[0] = -1_000L
        withFrameNanos { }
        playheadFlow.collectLatest { ms ->
            val elapsedSinceScrub = SystemClock.elapsedRealtime() - lastUserSeekWallMs[0]
            if (elapsedSinceScrub in 0L until 350L) {
                delay(350L - elapsedSinceScrub)
            }
            if (!latestIsDragged && !horizontalScroll.isScrollInProgress) {
                val targetPx = (ms.coerceIn(0L, totalDurationMs).toFloat() * pxPerMs)
                    .roundToInt()
                    .coerceIn(0, horizontalScroll.maxValue)
                if (abs(horizontalScroll.value - targetPx) > 2) {
                    userScrollingState[0] = false
                    lastProgrammaticPx[0] = targetPx
                    isProgrammaticScroll[0] = true
                    try {
                        horizontalScroll.scrollTo(targetPx)
                    } finally {
                        isProgrammaticScroll[0] = false
                    }
                }
            }
        }
    }

    val handleClipTap: (String) -> Unit = remember(loaded.selectedClipId, onEvent) {
        { clipId ->
            if (loaded.selectedClipId == clipId) {
                onEvent(EditorEvent.ClearSelection)
            } else {
                onEvent(EditorEvent.SelectClip(clipId))
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorStudioTokens.TimelineBackground),
    ) {
        // Multi-Track Canvas with Fixed Center Playhead Beam + 2-finger pinch-to-zoom
        val latestDpPerSec by rememberUpdatedState(effectiveDpPerSecond)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .systemGestureExclusion()
                .pointerInput(minDpPerSecond, maxSafeDpPerSecond) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                if (abs(zoomChange - 1f) > 0.01f) {
                                    dpPerSecond = (latestDpPerSec * zoomChange)
                                        .coerceIn(minDpPerSecond, maxSafeDpPerSecond)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
        ) {
            val viewportWidthDp = maxWidth.coerceAtLeast(1.dp)
            val halfViewportDp = viewportWidthDp / 2f
            val showVideoLane = true
            val showAudioLane = true
            val showOverlayLane = true
            val showTextLane = true
            val showCaptionsLane = true
            val showNewsLane = true

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { latestOnEvent(EditorEvent.ClearSelection) }
                    }
                    .verticalScroll(verticalScroll),
            ) {
                // One shared horizontal scroll area keeps the ruler and every lane aligned.
                Column(
                    modifier = Modifier.horizontalScroll(horizontalScroll),
                ) {
                    // 1. Time Ruler + Beat Marker Diamonds
                    Row(
                        modifier = Modifier
                            .height(EditorStudioTokens.TimelineRulerHeight)
                            .background(EditorStudioTokens.TimelineRulerBg),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Spacer(modifier = Modifier.width(halfViewportDp))
                        Box(
                            modifier = Modifier
                                .width(contentWidthDp)
                                .fillMaxHeight()
                                .pointerInput(totalDurationMs, pxPerMs) {
                                    detectTapGestures(
                                        onDoubleTap = { offset ->
                                            val targetMs = (offset.x / pxPerMs).toLong().coerceIn(0L, totalDurationMs)
                                            latestOnEvent(EditorEvent.ToggleMarkerAtPlayhead(targetMs))
                                        },
                                        onTap = { offset ->
                                            lastUserSeekWallMs[0] = -1_000L
                                            val rawTargetMs = (offset.x / pxPerMs).toLong().coerceIn(0L, totalDurationMs)
                                            val snappedMs = if (snapEnabled) {
                                                val nearestBeat = project.beatMarkers.minByOrNull { abs(it.timeMs - rawTargetMs) }
                                                if (nearestBeat != null && abs(nearestBeat.timeMs - rawTargetMs) <= 180L) {
                                                    nearestBeat.timeMs
                                                } else rawTargetMs
                                            } else rawTargetMs
                                            latestOnEvent(EditorEvent.SeekTimeline(snappedMs, isScrubbing = false))
                                        },
                                    )
                                },
                        ) {
                            TimeRulerBar(
                                totalDurationMs = totalDurationMs,
                                dpPerSecond = effectiveDpPerSecond,
                                widthDp = contentWidthDp,
                                beatMarkers = project.beatMarkers,
                                onBeatTap = { marker ->
                                    lastUserSeekWallMs[0] = -1_000L
                                    onEvent(EditorEvent.SeekTimeline(marker.timeMs, isScrubbing = false))
                                },
                            )
                        }
                        Spacer(modifier = Modifier.width(halfViewportDp))
                    }

                    // 2. Primary Video Lane (with filmstrip thumbnails + subtle bottom waveform)
                    if (showVideoLane) {
                        TimelineTrackRow(
                            laneColor = EditorStudioTokens.TrackVideo,
                            laneBackground = EditorStudioTokens.TimelineBackground,
                            laneHeight = 56.dp,
                            halfViewportDp = halfViewportDp,
                            contentWidth = contentWidthDp,
                            clips = videoClips,
                            clipFilePaths = loaded.clipFilePaths,
                            selectedClipId = loaded.selectedClipId,
                            dpPerSecond = effectiveDpPerSecond,
                            pxPerMs = pxPerMs,
                            isFreeTimedLane = false,
                            showFilmstrip = true,
                            showWaveform = true,
                            isVideoWaveform = true,
                            maxTimedEndMs = null,
                            emptyHint = "",
                            onSelectClip = handleClipTap,
                            onClearSelection = { onEvent(EditorEvent.ClearSelection) },
                            onMoveTimedClip = null,
                            onReorderVideoClip = { clipId, delta ->
                                onEvent(EditorEvent.SelectClip(clipId))
                                onEvent(EditorEvent.MoveSelected(delta))
                            },
                            onResizeStillClip = { clipId, newDurationMs ->
                                onEvent(EditorEvent.SetStillImageDuration(clipId, newDurationMs))
                            },
                            onTrimVideoClip = { clipId, newTrimStartMs, newTrimEndMs ->
                                onEvent(EditorEvent.SelectClip(clipId))
                                onEvent(EditorEvent.ApplyTrim(newTrimStartMs, newTrimEndMs))
                            },
                            onOpenTransition = onOpenTransition,
                        )
                    }

                    // 3. Audio Lane (with decoded waveform peaks)
                    if (showAudioLane) {
                        TimelineTrackRow(
                            laneColor = EditorStudioTokens.TrackAudio,
                            laneBackground = EditorStudioTokens.TimelineBackground,
                            laneHeight = 32.dp,
                            halfViewportDp = halfViewportDp,
                            contentWidth = contentWidthDp,
                            clips = audioClips,
                            clipFilePaths = loaded.clipFilePaths,
                            selectedClipId = loaded.selectedClipId,
                            dpPerSecond = effectiveDpPerSecond,
                            pxPerMs = pxPerMs,
                            isFreeTimedLane = true,
                            showFilmstrip = false,
                            showWaveform = true,
                            isVideoWaveform = false,
                            maxTimedEndMs = null,
                            emptyHint = "",
                            onSelectClip = handleClipTap,
                            onClearSelection = { onEvent(EditorEvent.ClearSelection) },
                            onMoveTimedClip = { clipId, newStartMs, durMs ->
                                onEvent(EditorEvent.ResizeTimedClip(clipId, newStartMs, durMs))
                            },
                            onReorderVideoClip = null,
                            allowTimedTrim = true,
                        )
                    }

                    // 4. Overlay / Layer Lane
                    if (showOverlayLane) {
                        TimelineTrackRow(
                            laneColor = EditorStudioTokens.TrackOverlay,
                            laneBackground = EditorStudioTokens.TimelineBackground,
                            laneHeight = 26.dp,
                            halfViewportDp = halfViewportDp,
                            contentWidth = contentWidthDp,
                            clips = overlayClips,
                            clipFilePaths = loaded.overlayFilePaths,
                            selectedClipId = loaded.selectedClipId,
                            dpPerSecond = effectiveDpPerSecond,
                            pxPerMs = pxPerMs,
                            isFreeTimedLane = true,
                            showFilmstrip = false,
                            showWaveform = false,
                            isVideoWaveform = false,
                            maxTimedEndMs = null,
                            emptyHint = "",
                            onSelectClip = handleClipTap,
                            onClearSelection = { onEvent(EditorEvent.ClearSelection) },
                            onMoveTimedClip = { clipId, newStartMs, durMs ->
                                onEvent(EditorEvent.ResizeTimedClip(clipId, newStartMs, durMs))
                            },
                            onReorderVideoClip = null,
                            allowTimedTrim = true,
                            onReorderLayerZ = { clipId, delta ->
                                onEvent(EditorEvent.ReorderLayerZ(clipId, delta))
                            },
                        )
                    }

                    // 5. Text Lane
                    if (showTextLane) {
                        TimelineTrackRow(
                            laneColor = EditorStudioTokens.TrackText,
                            laneBackground = EditorStudioTokens.TimelineBackground,
                            laneHeight = 26.dp,
                            halfViewportDp = halfViewportDp,
                            contentWidth = contentWidthDp,
                            clips = textClips,
                            clipFilePaths = emptyMap(),
                            selectedClipId = loaded.selectedClipId,
                            dpPerSecond = effectiveDpPerSecond,
                            pxPerMs = pxPerMs,
                            isFreeTimedLane = true,
                            showFilmstrip = false,
                            showWaveform = false,
                            isVideoWaveform = false,
                            maxTimedEndMs = null,
                            emptyHint = "",
                            onSelectClip = handleClipTap,
                            onClearSelection = { onEvent(EditorEvent.ClearSelection) },
                            onMoveTimedClip = { clipId, newStartMs, durMs ->
                                onEvent(EditorEvent.ResizeTimedClip(clipId, newStartMs, durMs))
                            },
                            onReorderVideoClip = null,
                            allowTimedTrim = true,
                            onReorderLayerZ = { clipId, delta ->
                                onEvent(EditorEvent.ReorderLayerZ(clipId, delta))
                            },
                        )
                    }

                    // 6. Captions Lane
                    if (showCaptionsLane) {
                        Row(
                            modifier = Modifier
                                .height(24.dp)
                                .background(EditorStudioTokens.TimelineBackground),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(modifier = Modifier.width(halfViewportDp))
                            Box(
                                modifier = Modifier
                                    .width(contentWidthDp)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (captionLines.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clickable { onEvent(EditorEvent.OpenCaptions) },
                                    )
                                } else {
                                    for (line in captionLines) {
                                        key(line.startTimeUs, line.endTimeUs, line.text) {
                                            val startUs = (line.startTimeUs + captionOffsetUs).coerceAtLeast(0L)
                                            val durUs = (line.endTimeUs - line.startTimeUs).coerceAtLeast(250_000L)
                                            val startDp = ((startUs / 1_000_000f) * effectiveDpPerSecond).dp
                                            val durDp = ((durUs / 1_000_000f) * effectiveDpPerSecond).dp
                                            val isCapSelected = loaded.isCaptionsSelected
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = startDp)
                                                    .width(durDp.coerceAtLeast(28.dp))
                                                    .fillMaxHeight()
                                                    .padding(vertical = 2.dp)
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(
                                                        if (isCapSelected) Color(0xFF701A43) else Color(0xFF3E182B),
                                                    )
                                                    .border(
                                                        width = if (isCapSelected) 1.2.dp else 0.75.dp,
                                                        color = if (isCapSelected) EditorStudioTokens.SelectionGold else EditorStudioTokens.TrackCaptions.copy(alpha = 0.6f),
                                                        shape = RoundedCornerShape(3.dp),
                                                    )
                                                    .clickable {
                                                        if (isCapSelected) {
                                                            onEvent(EditorEvent.OpenCaptions)
                                                        } else {
                                                            onEvent(EditorEvent.SelectCaptions)
                                                        }
                                                    }
                                                    .padding(horizontal = 4.dp),
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                Text(
                                                    text = line.text,
                                                    fontSize = 9.sp,
                                                    color = Color(0xFFFCE7F3),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(halfViewportDp))
                        }
                    }

                    // 7. Broadcast News Lane
                    if (showNewsLane) {
                        Row(
                            modifier = Modifier
                                .height(24.dp)
                                .background(EditorStudioTokens.TimelineBackground),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(modifier = Modifier.width(halfViewportDp))
                            Box(
                                modifier = Modifier
                                    .width(contentWidthDp)
                                    .fillMaxHeight(),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (newsOverlays.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clickable { onEvent(EditorEvent.OpenNewsStudio) },
                                    )
                                } else {
                                    for (item in newsOverlays) {
                                        key(item.id) {
                                            val startDp = ((item.startTimeMs.coerceAtLeast(0L) / 1_000f) * effectiveDpPerSecond).dp
                                            val durDp = ((item.durationMs.coerceAtLeast(600L) / 1_000f) * effectiveDpPerSecond).dp
                                            val isNewsSelected = loaded.selectedNewsOverlayId == item.id
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = startDp)
                                                    .width(durDp.coerceAtLeast(32.dp))
                                                    .fillMaxHeight()
                                                    .padding(vertical = 2.dp)
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(
                                                        if (isNewsSelected) Color(0xFF7F1D1D) else Color(0xFF471618),
                                                    )
                                                    .border(
                                                        width = if (isNewsSelected) 1.2.dp else 0.75.dp,
                                                        color = if (isNewsSelected) EditorStudioTokens.SelectionGold else EditorStudioTokens.TrackNews.copy(alpha = 0.7f),
                                                        shape = RoundedCornerShape(3.dp),
                                                    )
                                                    .clickable {
                                                        if (isNewsSelected) {
                                                            onEvent(EditorEvent.OpenNewsStudio)
                                                        } else {
                                                            onEvent(EditorEvent.SelectNewsOverlay(item.id))
                                                        }
                                                    }
                                                    .padding(horizontal = 4.dp),
                                                contentAlignment = Alignment.CenterStart,
                                            ) {
                                                Text(
                                                    text = item.headline.ifBlank { item.badgeLabel.ifBlank { "NEWS" } },
                                                    fontSize = 9.sp,
                                                    color = Color(0xFFFEE2E2),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(halfViewportDp))
                        }
                    }
                }
            }

            // Fixed Center Playhead Line Overlay (tap cap to toggle marker at playhead)
            CenterFixedPlayheadBeam(
                playheadFlow = playheadFlow,
                beatMarkers = project.beatMarkers,
                onToggleMarker = {
                    onEvent(EditorEvent.ToggleMarkerAtPlayhead(playheadFlow.value))
                },
            )
        }
    }
}

@Composable
private fun CenterFixedPlayheadBeam(
    playheadFlow: StateFlow<Long>,
    beatMarkers: List<BeatMarker>,
    onToggleMarker: () -> Unit,
) {
    val playheadMs by playheadFlow.collectAsStateWithLifecycle()
    val safeMs = playheadMs.coerceAtLeast(0L)
    val totalSec = safeMs / 1_000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val tenths = (safeMs % 1_000L) / 100L
    val stampText = "%02d:%02d.%d".format(mins, secs, tenths)
    val onMarker = remember(safeMs, beatMarkers) {
        beatMarkers.any { abs(it.timeMs - safeMs) <= 130L }
    }
    val beamColor by animateColorAsState(
        targetValue = if (onMarker) EditorStudioTokens.TrackFx else EditorStudioTokens.PlayheadRed,
        animationSpec = tween(durationMillis = if (onMarker) 70 else 260),
        label = "playhead_marker_pink",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        val capPath = remember { Path() }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val x = size.width / 2f
            val capHeight = 16.dp.toPx()
            val capHalfW = 5.dp.toPx()
            val red = beamColor

            drawLine(
                color = Color.Black.copy(alpha = 0.55f),
                start = Offset(x, capHeight),
                end = Offset(x, size.height),
                strokeWidth = 4.dp.toPx(),
            )
            drawLine(
                color = red,
                start = Offset(x, capHeight),
                end = Offset(x, size.height),
                strokeWidth = 1.75.dp.toPx(),
            )
            capPath.rewind()
            capPath.moveTo(x - capHalfW, capHeight - 4.dp.toPx())
            capPath.lineTo(x + capHalfW, capHeight - 4.dp.toPx())
            capPath.lineTo(x, capHeight + 3.dp.toPx())
            capPath.close()
            drawPath(path = capPath, color = red)
        }
        // Live timestamp pill right on the playhead cap; tapping toggles a beat marker.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 1.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(beamColor.copy(alpha = 0.94f))
                .border(0.75.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                .clickable(onClick = onToggleMarker)
                .padding(horizontal = 6.dp, vertical = 1.5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stampText,
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun TimeRulerBar(
    totalDurationMs: Long,
    dpPerSecond: Float,
    widthDp: Dp,
    beatMarkers: List<BeatMarker>,
    onBeatTap: (BeatMarker) -> Unit,
) {
    val totalSeconds = (totalDurationMs / 1_000L).coerceIn(5L, 86_400L).toInt()
    val baseStepSec = when {
        dpPerSecond >= 60f -> 1
        dpPerSecond >= 28f -> 2
        dpPerSecond >= 12f -> 5
        dpPerSecond >= 5f -> 15
        else -> 30
    }
    val minStepForLabelWidth = ceil(64f / dpPerSecond.coerceAtLeast(0.5f)).toInt().coerceAtLeast(1)
    val minStepForCap = maxOf(baseStepSec, minStepForLabelWidth, (totalSeconds / 120).coerceAtLeast(1))
    val cleanSteps = intArrayOf(1, 2, 5, 10, 15, 30, 60, 120, 300, 600)
    val tickStepSec = cleanSteps.firstOrNull { it >= minStepForCap } ?: 600

    Box(
        modifier = Modifier
            .width(widthDp)
            .fillMaxHeight(),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pxPerSec = dpPerSecond.dp.toPx()
            val minorStepSec = if (pxPerSec < 8f) tickStepSec else (tickStepSec / 5).coerceAtLeast(1)
            for (sec in 0..totalSeconds step minorStepSec) {
                val x = sec * pxPerSec
                val major = sec % tickStepSec == 0
                drawLine(
                    color = if (major) EditorStudioTokens.TextSecondary.copy(alpha = 0.7f) else EditorStudioTokens.BorderSubtle,
                    start = Offset(x, if (major) size.height * 0.42f else size.height * 0.72f),
                    end = Offset(x, size.height),
                    strokeWidth = if (major) 1.25f else 1f,
                )
            }
            // Baseline separator
            drawLine(
                color = EditorStudioTokens.Hairline,
                start = Offset(0f, size.height - 0.5f),
                end = Offset(size.width, size.height - 0.5f),
                strokeWidth = 1f,
            )
        }
        for (sec in 0..totalSeconds step tickStepSec) {
            Text(
                text = TimeFormat.standard(sec * 1_000L),
                style = MediaProTimecodeStyle.copy(fontSize = 9.sp, lineHeight = 11.sp),
                color = EditorStudioTokens.TextMuted,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset(x = (sec * dpPerSecond + 3f).dp, y = 2.dp),
            )
        }
        for (marker in beatMarkers) {
            val pinColor = when (marker.effect) {
                BeatEffectKind.FLASH -> EditorStudioTokens.SelectionGold
                BeatEffectKind.ZOOM_PUNCH, BeatEffectKind.ZOOM_PULSE -> EditorStudioTokens.TrackVideo
                BeatEffectKind.GLITCH -> EditorStudioTokens.TrackCaptions
                BeatEffectKind.SHAKE -> Color(0xFFFB923C)
                BeatEffectKind.NONE -> EditorStudioTokens.MarkerPink
            }
            Box(
                modifier = Modifier
                    .offset(x = ((marker.timeMs / 1_000f) * dpPerSecond).dp - 16.dp, y = 0.dp)
                    .size(32.dp)
                    .clickable { onBeatTap(marker) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(pinColor),
                )
            }
        }
    }
}

/**
 * Edge handle side for direct timeline clip trimming (P1-F).
 */
enum class TimelineTrimEdge {
    LEFT,
    RIGHT,
}

/**
 * Pure, unit-testable edge-trim math matching [VideoTrackEngine.trimClip] and
 * [OverlayTrackEngine.updateTiming] / [TextTrackEngine.updateTiming] bounds.
 */
object TimelineEdgeTrimMath {
    fun computeVideoTrim(
        clip: Clip,
        edge: TimelineTrimEdge,
        deltaTimelineMs: Long,
    ): Pair<Long, Long> {
        val sourceDurationMs = TimelineSanitizer.effectiveSourceDurationMs(clip)
        val currentStartMs = TimelineSanitizer.effectiveTrimStartMs(clip)
        val currentEndMs = TimelineSanitizer.effectiveTrimEndMs(clip)
        val speed = clip.playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
        val deltaSourceMs = (deltaTimelineMs * speed).roundToLong()
        val minDur = TimelineSanitizer.MIN_CLIP_DURATION_MS
        return when (edge) {
            TimelineTrimEdge.LEFT -> {
                val maxStart = (currentEndMs - minDur).coerceAtLeast(0L)
                val nextStart = (currentStartMs + deltaSourceMs).coerceIn(0L, maxStart)
                nextStart to currentEndMs
            }
            TimelineTrimEdge.RIGHT -> {
                val maxEnd = if (clip.loopEnabled) {
                    maxOf(sourceDurationMs, TimelineSanitizer.MAX_LOOP_DURATION_MS)
                } else {
                    sourceDurationMs
                }
                val minEnd = (currentStartMs + minDur).coerceAtMost(maxEnd)
                val nextEnd = (currentEndMs + deltaSourceMs).coerceIn(minEnd, maxEnd)
                currentStartMs to nextEnd
            }
        }
    }

    fun computeTimedTrim(
        startTimeMs: Long,
        durationMs: Long,
        maxEndMs: Long?,
        edge: TimelineTrimEdge,
        deltaTimelineMs: Long,
    ): Pair<Long, Long> {
        val safeStart = startTimeMs.coerceAtLeast(0L)
        val minDur = TimelineSanitizer.MIN_CLIP_DURATION_MS
        val safeDur = durationMs.coerceAtLeast(minDur)
        val endMs = safeStart + safeDur
        return when (edge) {
            TimelineTrimEdge.LEFT -> {
                val maxStart = (endMs - minDur).coerceAtLeast(0L)
                val nextStart = (safeStart + deltaTimelineMs).coerceIn(0L, maxStart)
                val nextDur = (endMs - nextStart).coerceAtLeast(minDur)
                nextStart to nextDur
            }
            TimelineTrimEdge.RIGHT -> {
                val maxDur = if (maxEndMs != null) {
                    (maxEndMs - safeStart).coerceAtLeast(minDur)
                } else {
                    Long.MAX_VALUE
                }
                val nextDur = (safeDur + deltaTimelineMs).coerceIn(minDur, maxDur)
                safeStart to nextDur
            }
        }
    }
}

@Composable
private fun TimelineFilmstripLayer(
    filePath: String?,
    trimStartMs: Long,
    trimEndMs: Long,
    isStillImage: Boolean,
    clipWidthDp: Dp,
    tileWidthDp: Dp = 44.dp,
) {
    if (filePath.isNullOrBlank()) return
    val density = LocalDensity.current
    val clipWidthPx = with(density) { clipWidthDp.toPx() }
    val tileWidthPx = with(density) { tileWidthDp.toPx() }
    val slotCount = remember(clipWidthPx, tileWidthPx) {
        TimelineFilmstripMath.computeSlotCount(clipWidthPx, tileWidthPx, maxSlots = 20)
    }
    val sampleTimes = remember(trimStartMs, trimEndMs, slotCount, isStillImage) {
        TimelineFilmstripMath.computeSampleTimesMs(
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            slotCount = slotCount,
            isStillImage = isStillImage,
            quantizeMs = 500L,
        )
    }
    val appContext = LocalContext.current.applicationContext
    val frames by produceState<Map<Long, ImageBitmap>>(
        initialValue = emptyMap(),
        key1 = filePath,
        key2 = sampleTimes,
    ) {
        value = TimelineMediaCaches.loadThumbnails(
            filePath = filePath,
            sampleTimesMs = sampleTimes,
            isStillImage = isStillImage,
            context = appContext,
        )
    }
    if (frames.isEmpty()) return

    Row(modifier = Modifier.fillMaxSize()) {
        var lastGood: ImageBitmap? = null
        for (timeMs in sampleTimes) {
            val img = frames[timeMs] ?: lastGood
            if (img != null) {
                lastGood = img
                Image(
                    bitmap = img,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            } else {
                Spacer(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
        }
    }
    // Subtle dark gradient scrim along bottom edge so clip metadata stays legible
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = 0.08f),
                        Color.Black.copy(alpha = 0.58f),
                    ),
                ),
            ),
    )
}

@Composable
private fun TimelineWaveformLayer(
    filePath: String?,
    sourceDurationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    clipWidthDp: Dp,
    waveColor: Color,
    isMuted: Boolean,
    bottomAligned: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (filePath.isNullOrBlank()) return
    val appContext = LocalContext.current.applicationContext
    val fullPeaks by produceState<FloatArray>(
        initialValue = FloatArray(0),
        key1 = filePath,
    ) {
        value = TimelineMediaCaches.loadWaveformPeaks(filePath, context = appContext)
    }
    val safeSrcDur = sourceDurationMs.coerceAtLeast(1L)
    val startFrac = (trimStartMs.coerceIn(0L, safeSrcDur).toFloat() / safeSrcDur.toFloat()).coerceIn(0f, 1f)
    val endFrac = (trimEndMs.coerceIn(trimStartMs, safeSrcDur).toFloat() / safeSrcDur.toFloat()).coerceIn(startFrac, 1f)
    Canvas(modifier = modifier.fillMaxSize()) {
        val midY = size.height / 2f
        val drawColor = if (isMuted) waveColor.copy(alpha = 0.25f) else waveColor
        if (fullPeaks.isEmpty() || size.width <= 1f) {
            val baseY = if (bottomAligned) size.height - 1.5.dp.toPx() else midY
            drawLine(
                color = drawColor.copy(alpha = 0.35f),
                start = Offset(0f, baseY),
                end = Offset(size.width, baseY),
                strokeWidth = 0.85.dp.toPx(),
            )
            return@Canvas
        }
        val stickPitchPx = 1.65.dp.toPx().coerceAtLeast(2f)
        val stickW = 0.85.dp.toPx().coerceAtLeast(1f)
        val stickCount = (size.width / stickPitchPx).toInt().coerceIn(8, 3600)
        val step = size.width / stickCount.toFloat()
        val lastPeakIdx = (fullPeaks.size - 1).coerceAtLeast(0)
        val spanFrac = (endFrac - startFrac).coerceAtLeast(0.0001f)
        if (bottomAligned) {
            val bottomY = size.height - 0.8.dp.toPx()
            val maxH = (size.height - 1.2.dp.toPx()).coerceAtLeast(2.dp.toPx())
            val startIdx = (startFrac * lastPeakIdx).toInt().coerceIn(0, lastPeakIdx)
            val endIdx = (endFrac * lastPeakIdx).toInt().coerceIn(startIdx, lastPeakIdx)
            var windowMax = 0f
            for (k in startIdx..endIdx) {
                if (fullPeaks[k] > windowMax) windowMax = fullPeaks[k]
            }
            val windowNorm = windowMax.coerceAtLeast(0.15f)
            for (i in 0 until stickCount) {
                val u = (i + 0.5f) / stickCount.toFloat()
                val fIdx = (startFrac + u * spanFrac) * lastPeakIdx
                val i0 = fIdx.toInt().coerceIn(0, lastPeakIdx)
                val i1 = (i0 + 1).coerceIn(0, lastPeakIdx)
                val frac = (fIdx - i0).coerceIn(0f, 1f)
                val rawAmp = (fullPeaks[i0] * (1f - frac) + fullPeaks[i1] * frac)
                val amp = (rawAmp / windowNorm).coerceIn(0f, 1f)
                val stickH = (amp * maxH).coerceAtLeast(1.2.dp.toPx())
                val x = i * step + step * 0.5f
                drawLine(
                    color = drawColor,
                    start = Offset(x, bottomY),
                    end = Offset(x, (bottomY - stickH).coerceAtLeast(0.4.dp.toPx())),
                    strokeWidth = stickW,
                    cap = StrokeCap.Round,
                )
            }
        } else {
            val maxHalfH = (size.height * 0.44f).coerceAtLeast(1.5.dp.toPx())
            for (i in 0 until stickCount) {
                val u = (i + 0.5f) / stickCount.toFloat()
                val fIdx = (startFrac + u * spanFrac) * lastPeakIdx
                val i0 = fIdx.toInt().coerceIn(0, lastPeakIdx)
                val i1 = (i0 + 1).coerceIn(0, lastPeakIdx)
                val frac = (fIdx - i0).coerceIn(0f, 1f)
                val amp = (fullPeaks[i0] * (1f - frac) + fullPeaks[i1] * frac).coerceIn(0f, 1f)
                val halfH = (amp * maxHalfH).coerceAtLeast(1.0.dp.toPx())
                val x = i * step + step * 0.5f
                drawLine(
                    color = drawColor,
                    start = Offset(x, midY - halfH),
                    end = Offset(x, midY + halfH),
                    strokeWidth = stickW,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun TimelineTrackRow(
    laneColor: Color,
    laneBackground: Color,
    laneHeight: Dp,
    halfViewportDp: Dp,
    contentWidth: Dp,
    clips: List<Clip>,
    clipFilePaths: Map<String, String>,
    selectedClipId: String?,
    dpPerSecond: Float,
    pxPerMs: Float,
    isFreeTimedLane: Boolean,
    showFilmstrip: Boolean,
    showWaveform: Boolean,
    isVideoWaveform: Boolean,
    maxTimedEndMs: Long?,
    emptyHint: String,
    onSelectClip: (String) -> Unit,
    onClearSelection: () -> Unit,
    onMoveTimedClip: ((clipId: String, newStartMs: Long, durationMs: Long) -> Unit)?,
    onReorderVideoClip: ((clipId: String, delta: Int) -> Unit)?,
    onResizeStillClip: ((clipId: String, newDurationMs: Long) -> Unit)? = null,
    onTrimVideoClip: ((clipId: String, newTrimStartMs: Long, newTrimEndMs: Long) -> Unit)? = null,
    allowTimedTrim: Boolean = false,
    onReorderLayerZ: ((clipId: String, delta: Int) -> Unit)? = null,
    onOpenTransition: ((clipId: String) -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    Row(
        modifier = Modifier
            .height(laneHeight)
            .background(laneBackground)
            .pointerInput(Unit) {
                detectTapGestures { onClearSelection() }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(modifier = Modifier.width(halfViewportDp))
        Box(
            modifier = Modifier
                .width(contentWidth)
                .fillMaxHeight(),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (clips.isEmpty()) {
                if (emptyHint.isNotBlank()) {
                    Text(
                        text = emptyHint,
                        fontSize = 10.sp,
                        color = EditorStudioTokens.TextMuted,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
            } else {
                for (clip in clips) {
                    key(clip.id) {
                        val baseStartMs = clip.startTimeMs.coerceAtLeast(0L)
                        val durMs = TimelineSanitizer.effectiveDurationMs(clip)
                        val srcDurMs = TimelineSanitizer.effectiveSourceDurationMs(clip)
                        val trimStartMs = TimelineSanitizer.effectiveTrimStartMs(clip)
                        val trimEndMs = TimelineSanitizer.effectiveTrimEndMs(clip)
                        val mediaPath = clipFilePaths[clip.id]
                        val isSelected = clip.id == selectedClipId
                        val canTrimVideo = !clip.isStillImage && !isFreeTimedLane && onTrimVideoClip != null
                        val canTrimTimed = isFreeTimedLane && allowTimedTrim && onMoveTimedClip != null
                        val showLeftTrimHandle = isSelected && (canTrimVideo || canTrimTimed)
                        val showRightTrimHandle = isSelected && (canTrimVideo || canTrimTimed || (clip.isStillImage && onResizeStillClip != null))
                        val handleW = EditorStudioTokens.TrimHandleWidth
                        val minClipWidthDp = when {
                            showLeftTrimHandle && showRightTrimHandle -> 36.dp
                            showRightTrimHandle -> 28.dp
                            else -> 20.dp
                        }
                        val widthDp = ((durMs / 1_000f) * dpPerSecond).dp.coerceAtLeast(minClipWidthDp)
                        val label = clip.textContent.takeIf { it.isNotBlank() }
                            ?: clip.displayName.takeIf { it.isNotBlank() }
                            ?: clip.mediaUri.substringAfterLast('/').ifBlank { "Clip" }

                        var isDragging by remember(clip.id) { mutableStateOf(false) }
                        var dragDeltaPx by remember(clip.id) { mutableFloatStateOf(0f) }
                        var dragDeltaYPx by remember(clip.id) { mutableFloatStateOf(0f) }
                        var isResizingStill by remember(clip.id) { mutableStateOf(false) }
                        var resizeDeltaPx by remember(clip.id) { mutableFloatStateOf(0f) }
                        var activeTrimEdge by remember(clip.id) { mutableStateOf<TimelineTrimEdge?>(null) }
                        var trimDeltaPx by remember(clip.id) { mutableFloatStateOf(0f) }
                        // Absolute target timestamps held across async ViewModel persistence (zero snap-back & zero double-delta)
                        var pendingStartMs by remember(clip.id) { mutableStateOf<Long?>(null) }
                        var pendingDurMs by remember(clip.id) { mutableStateOf<Long?>(null) }
                        var pendingCommitNonce by remember(clip.id) { mutableIntStateOf(0) }

                        LaunchedEffect(baseStartMs, durMs, trimStartMs, trimEndMs) {
                            if (pendingStartMs != null || pendingDurMs != null) {
                                pendingStartMs = null
                                pendingDurMs = null
                                pendingCommitNonce = 0
                            }
                        }
                        LaunchedEffect(pendingCommitNonce) {
                            if (pendingCommitNonce > 0) {
                                kotlinx.coroutines.delay(500L)
                                pendingStartMs = null
                                pendingDurMs = null
                                pendingCommitNonce = 0
                            }
                        }

                        val latestClip by rememberUpdatedState(clip)
                        val latestBaseStartMs by rememberUpdatedState(baseStartMs)
                        val latestDurMs by rememberUpdatedState(durMs)
                        val latestPxPerMs by rememberUpdatedState(pxPerMs)
                        val latestMaxTimedEndMs by rememberUpdatedState(maxTimedEndMs)
                        val latestMoveTimed by rememberUpdatedState(onMoveTimedClip)
                        val latestReorderVideo by rememberUpdatedState(onReorderVideoClip)
                        val latestReorderLayerZ by rememberUpdatedState(onReorderLayerZ)
                        val latestResizeStill by rememberUpdatedState(onResizeStillClip)
                        val latestTrimVideo by rememberUpdatedState(onTrimVideoClip)
                        val isTrimmingEdge = activeTrimEdge != null
                        val latestIsResizingStill by rememberUpdatedState(isResizingStill || isTrimmingEdge)

                        val previewStillDurMs = if (isResizingStill) {
                            val maxStill = if (clip.loopEnabled) 3_600_000L else TimelineSanitizer.MAX_STILL_IMAGE_DURATION_MS
                            (durMs + (resizeDeltaPx / pxPerMs).toLong()).coerceIn(
                                TimelineSanitizer.MIN_CLIP_DURATION_MS,
                                maxStill,
                            )
                        } else {
                            durMs
                        }
                        val trimDeltaTimelineMs = if (isTrimmingEdge) (trimDeltaPx / pxPerMs).toLong() else 0L
                        val previewTrimDurMs = when {
                            !isTrimmingEdge -> durMs
                            canTrimVideo -> {
                                val (ns, ne) = TimelineEdgeTrimMath.computeVideoTrim(
                                    clip = clip,
                                    edge = activeTrimEdge ?: TimelineTrimEdge.RIGHT,
                                    deltaTimelineMs = trimDeltaTimelineMs,
                                )
                                val speed = clip.playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
                                ((ne - ns) / speed).roundToLong().coerceAtLeast(TimelineSanitizer.MIN_CLIP_DURATION_MS)
                            }
                            canTrimTimed -> {
                                val (_, nd) = TimelineEdgeTrimMath.computeTimedTrim(
                                    startTimeMs = baseStartMs,
                                    durationMs = durMs,
                                    maxEndMs = if (activeTrimEdge == TimelineTrimEdge.RIGHT) null else maxTimedEndMs,
                                    edge = activeTrimEdge ?: TimelineTrimEdge.RIGHT,
                                    deltaTimelineMs = trimDeltaTimelineMs,
                                )
                                nd
                            }
                            else -> durMs
                        }
                        val previewTrimLeftShiftMs = if (activeTrimEdge == TimelineTrimEdge.LEFT) {
                            (durMs - previewTrimDurMs).coerceAtLeast(-baseStartMs)
                        } else {
                            0L
                        }
                        val heldDurMs = pendingDurMs
                        val displayDurMs = when {
                            isResizingStill -> previewStillDurMs
                            isTrimmingEdge -> previewTrimDurMs
                            heldDurMs != null -> heldDurMs
                            else -> durMs
                        }
                        val effectiveWidthDp = ((displayDurMs / 1_000f) * dpPerSecond).dp.coerceAtLeast(minClipWidthDp)
                        val maxAllowedStartMs = if (isFreeTimedLane && maxTimedEndMs != null) {
                            (maxTimedEndMs - durMs).coerceAtLeast(0L)
                        } else {
                            Long.MAX_VALUE
                        }
                        val previewStartMs = if (isDragging && isFreeTimedLane) {
                            (baseStartMs + (dragDeltaPx / pxPerMs).toLong()).coerceIn(0L, maxAllowedStartMs)
                        } else {
                            baseStartMs
                        }
                        val visualOffsetDp = when {
                            isDragging -> if (isFreeTimedLane) {
                                ((previewStartMs / 1_000f) * dpPerSecond).dp
                            } else {
                                val baseDp = ((baseStartMs / 1_000f) * dpPerSecond).dp
                                val deltaDp = with(density) { dragDeltaPx.toDp() }
                                (baseDp + deltaDp).coerceAtLeast(0.dp)
                            }
                            activeTrimEdge == TimelineTrimEdge.LEFT -> {
                                (((baseStartMs + previewTrimLeftShiftMs).coerceAtLeast(0L) / 1_000f) * dpPerSecond).dp
                            }
                            else -> {
                                val heldStart = pendingStartMs ?: baseStartMs
                                ((heldStart.coerceAtLeast(0L) / 1_000f) * dpPerSecond).dp
                            }
                        }

                        val clipCorner = RoundedCornerShape(4.dp)

                        Box(
                            modifier = Modifier
                                .zIndex(if (isDragging || isResizingStill || isTrimmingEdge) 10f else if (isSelected) 2f else 0f)
                                .offset(
                                    x = visualOffsetDp,
                                    y = if (isDragging && latestReorderLayerZ != null) with(density) { (dragDeltaYPx * 0.4f).toDp() } else 0.dp,
                                )
                                .width(effectiveWidthDp)
                                .fillMaxHeight()
                                .padding(
                                    horizontal = if (!isFreeTimedLane) 1.5.dp else 0.dp,
                                    vertical = 2.dp,
                                )
                                .clip(clipCorner)
                                .background(
                                    run {
                                        val effectiveColor = if (clip.isFxLayer) EditorStudioTokens.TrackFx else laneColor
                                        when {
                                            showFilmstrip -> Color(0xFF1D2430)
                                            isDragging -> effectiveColor.copy(alpha = 0.55f)
                                            isSelected -> effectiveColor.copy(alpha = 0.36f)
                                            else -> effectiveColor.copy(alpha = 0.24f)
                                        }
                                    },
                                )
                                .clickable { onSelectClip(clip.id) }
                                .pointerInput(clip.id, isFreeTimedLane) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            if (latestIsResizingStill) return@detectDragGesturesAfterLongPress
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            isDragging = true
                                            dragDeltaPx = 0f
                                            dragDeltaYPx = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            if (!isDragging || latestIsResizingStill) return@detectDragGesturesAfterLongPress
                                            change.consume()
                                            if (latestReorderLayerZ != null) {
                                                dragDeltaYPx = (dragDeltaYPx + dragAmount.y).coerceIn(-120f, 120f)
                                            }
                                            val basePx = latestBaseStartMs.toFloat() * latestPxPerMs
                                            val nextDelta = dragDeltaPx + dragAmount.x
                                            if (isFreeTimedLane) {
                                                val minDelta = -basePx
                                                val maxEnd = latestMaxTimedEndMs
                                                val maxDelta = if (maxEnd != null) {
                                                    val maxStartPx = (maxEnd - latestDurMs).coerceAtLeast(0L).toFloat() * latestPxPerMs
                                                    (maxStartPx - basePx).coerceAtLeast(minDelta)
                                                } else {
                                                    Float.MAX_VALUE
                                                }
                                                dragDeltaPx = nextDelta.coerceIn(minDelta, maxDelta)
                                            } else {
                                                dragDeltaPx = nextDelta.coerceAtLeast(-basePx)
                                            }
                                        },
                                        onDragEnd = {
                                            if (!isDragging) return@detectDragGesturesAfterLongPress
                                            val totalPx = dragDeltaPx
                                            val totalYPx = dragDeltaYPx
                                            dragDeltaYPx = 0f
                                            val zThresholdPx = with(density) { 24.dp.toPx() }
                                            if (latestReorderLayerZ != null && abs(totalYPx) >= zThresholdPx) {
                                                val zDelta = if (totalYPx < 0f) 1 else -1
                                                latestReorderLayerZ?.invoke(clip.id, zDelta)
                                            }
                                            var committedMove = false
                                            if (isFreeTimedLane) {
                                                val deltaMs = (totalPx / latestPxPerMs).toLong()
                                                val maxEnd = latestMaxTimedEndMs
                                                val maxStart = if (maxEnd != null) {
                                                    (maxEnd - latestDurMs).coerceAtLeast(0L)
                                                } else {
                                                    Long.MAX_VALUE
                                                }
                                                val newStartMs = (latestBaseStartMs + deltaMs).coerceIn(0L, maxStart)
                                                if (newStartMs != latestBaseStartMs) {
                                                    committedMove = true
                                                    pendingStartMs = newStartMs
                                                    pendingDurMs = latestDurMs
                                                    pendingCommitNonce += 1
                                                    latestMoveTimed?.invoke(clip.id, newStartMs, latestDurMs)
                                                }
                                            } else {
                                                val maxThresholdPx = with(density) { 64.dp.toPx() }
                                                val thresholdPx = (size.width * 0.35f).coerceIn(24f, maxThresholdPx)
                                                if (totalPx <= -thresholdPx) {
                                                    latestReorderVideo?.invoke(clip.id, -1)
                                                } else if (totalPx >= thresholdPx) {
                                                    latestReorderVideo?.invoke(clip.id, 1)
                                                }
                                            }
                                            isDragging = false
                                            dragDeltaPx = 0f
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                            dragDeltaPx = 0f
                                            dragDeltaYPx = 0f
                                        },
                                    )
                                },
                        ) {
                            // 1. Filmstrip Thumbnails (video / still image track)
                            if (showFilmstrip) {
                                TimelineFilmstripLayer(
                                    filePath = mediaPath,
                                    trimStartMs = trimStartMs,
                                    trimEndMs = trimEndMs,
                                    isStillImage = clip.isStillImage,
                                    clipWidthDp = widthDp,
                                )
                            }

                            // 2. Waveform Bars (full height on audio clips; subtle bottom strip on video clips)
                            if (showWaveform && !clip.isStillImage) {
                                TimelineWaveformLayer(
                                    filePath = mediaPath,
                                    sourceDurationMs = srcDurMs,
                                    trimStartMs = trimStartMs,
                                    trimEndMs = trimEndMs,
                                    clipWidthDp = widthDp,
                                    waveColor = if (isVideoWaveform) {
                                        Color(0xFF7DD3FC).copy(alpha = 0.78f)
                                    } else {
                                        EditorStudioTokens.TrackAudio.copy(alpha = 0.90f)
                                    },
                                    isMuted = clip.muted,
                                    bottomAligned = isVideoWaveform,
                                    modifier = if (isVideoWaveform) {
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .fillMaxHeight(0.60f)
                                            .padding(horizontal = 2.dp)
                                    } else {
                                        Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
                                    },
                                )
                            }

                            // 3. Border overlay (golden-yellow when selected/dragging, subtle lane outline otherwise)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .border(
                                        width = if (isDragging || isSelected) 1.2.dp else 0.75.dp,
                                        color = if (isDragging || isSelected) EditorStudioTokens.SelectionGold else (if (clip.isFxLayer) EditorStudioTokens.TrackFx else laneColor).copy(alpha = 0.72f),
                                        shape = clipCorner,
                                    ),
                            )

                            // 4. Compact clip metadata label & status badges
                            Row(
                                modifier = Modifier
                                    .align(if (showFilmstrip) Alignment.TopStart else Alignment.CenterStart)
                                    .fillMaxWidth()
                                    .padding(
                                        start = if (showLeftTrimHandle) (handleW + 4.dp) else 5.dp,
                                        end = if (showRightTrimHandle) (handleW + 4.dp) else 5.dp,
                                        top = if (showFilmstrip) 2.dp else 0.dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                if (clip.isStillImage) {
                                    Icon(
                                        imageVector = Icons.Rounded.Image,
                                        contentDescription = "Photo clip",
                                        tint = Color(0xFFBAE6FD),
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                                val showClipLabel = isTrimmingEdge || isResizingStill || (isDragging && isFreeTimedLane) || !showFilmstrip
                                if (showClipLabel) {
                                    Text(
                                        text = when {
                                            isTrimmingEdge -> TimeFormat.standard(previewTrimDurMs)
                                            isResizingStill -> TimeFormat.standard(previewStillDurMs)
                                            isDragging && isFreeTimedLane -> TimeFormat.standard(previewStartMs)
                                            else -> label
                                        },
                                        style = if (isTrimmingEdge || isResizingStill || (isDragging && isFreeTimedLane)) {
                                            MediaProTimecodeStyle.copy(fontSize = 9.sp, lineHeight = 11.sp)
                                        } else {
                                            MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, lineHeight = 11.sp)
                                        },
                                        color = if (isDragging || isResizingStill || isTrimmingEdge) EditorStudioTokens.SelectionGold else Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                }
                                if (abs(clip.playbackSpeed - 1f) > 0.01f) {
                                    Text(
                                        text = String.format(Locale.US, "%.1fx", clip.playbackSpeed),
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EditorStudioTokens.SelectionGold,
                                        maxLines = 1,
                                    )
                                }
                                if (clip.muted) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                                        contentDescription = "Muted",
                                        tint = EditorStudioTokens.AccentDestructive,
                                        modifier = Modifier.size(10.dp),
                                    )
                                }
                                if (clip.isFxLayer || clip.chromaKey.enabled || clip.visualEffects?.rainGlass?.enabled == true || clip.visualEffects?.hasGlow == true) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "FX active",
                                        tint = EditorStudioTokens.SelectionGold,
                                        modifier = Modifier.size(10.dp),
                                    )
                                }
                            }

                            // 4b. Keyframe Diamond Markers along the layer bar
                            if (clip.keyframes.isNotEmpty()) {
                                androidx.compose.foundation.Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = if (showLeftTrimHandle) handleW else 4.dp),
                                ) {
                                    val cy = size.height * 0.5f
                                    val r = 4.5.dp.toPx()
                                    for (kf in clip.keyframes) {
                                        val cx = (kf.timeFraction.coerceIn(0f, 1f) * size.width).coerceIn(r, (size.width - r).coerceAtLeast(r))
                                        val diamond = androidx.compose.ui.graphics.Path().apply {
                                            moveTo(cx, cy - r)
                                            lineTo(cx + r, cy)
                                            lineTo(cx, cy + r)
                                            lineTo(cx - r, cy)
                                            close()
                                        }
                                        drawPath(path = diamond, color = Color(0xFFFFFFFF))
                                        drawPath(
                                            path = diamond,
                                            color = Color(0xFF0F172A).copy(alpha = 0.90f),
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.25.dp.toPx()),
                                        )
                                    }
                                }
                            }

                            // 5. Left Trim Handle (window-coordinate tracking prevents self-cancelling layout feedback & scroll steal)
                            if (showLeftTrimHandle) {
                                var leftHandleCoords by remember(clip.id) { mutableStateOf<LayoutCoordinates?>(null) }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(handleW + 10.dp)
                                        .fillMaxHeight()
                                        .onGloballyPositioned { leftHandleCoords = it }
                                        .pointerInput(clip.id, TimelineTrimEdge.LEFT) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()
                                                val startWinX = leftHandleCoords?.localToWindow(down.position)?.x ?: down.position.x
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pendingCommitNonce = 0
                                                activeTrimEdge = TimelineTrimEdge.LEFT
                                                trimDeltaPx = 0f
                                                var lastDelta = 0f
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val pt = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                                    if (pt == null || !pt.pressed) break
                                                    pt.consume()
                                                    val curWinX = leftHandleCoords?.localToWindow(pt.position)?.x ?: pt.position.x
                                                    lastDelta = curWinX - startWinX
                                                    trimDeltaPx = lastDelta
                                                }
                                                val deltaMs = (lastDelta / latestPxPerMs).toLong()
                                                if (deltaMs != 0L && (canTrimVideo || canTrimTimed)) {
                                                    if (canTrimVideo) {
                                                        val (ns, ne) = TimelineEdgeTrimMath.computeVideoTrim(
                                                            clip = latestClip,
                                                            edge = TimelineTrimEdge.LEFT,
                                                            deltaTimelineMs = deltaMs,
                                                        )
                                                        val speed = latestClip.playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
                                                        val targetDur = ((ne - ns) / speed).roundToLong().coerceAtLeast(TimelineSanitizer.MIN_CLIP_DURATION_MS)
                                                        pendingStartMs = (latestBaseStartMs + (latestDurMs - targetDur)).coerceAtLeast(0L)
                                                        pendingDurMs = targetDur
                                                        pendingCommitNonce += 1
                                                        latestTrimVideo?.invoke(latestClip.id, ns, ne)
                                                    } else if (canTrimTimed) {
                                                        val (ns, nd) = TimelineEdgeTrimMath.computeTimedTrim(
                                                            startTimeMs = latestBaseStartMs,
                                                            durationMs = latestDurMs,
                                                            maxEndMs = latestMaxTimedEndMs,
                                                            edge = TimelineTrimEdge.LEFT,
                                                            deltaTimelineMs = deltaMs,
                                                        )
                                                        pendingStartMs = ns
                                                        pendingDurMs = nd
                                                        pendingCommitNonce += 1
                                                        latestMoveTimed?.invoke(latestClip.id, ns, nd)
                                                    }
                                                }
                                                activeTrimEdge = null
                                                trimDeltaPx = 0f
                                            }
                                        },
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(handleW)
                                            .fillMaxHeight()
                                            .background(
                                                EditorStudioTokens.SelectionGold,
                                                RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.8.dp)
                                                .height(12.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(EditorStudioTokens.SelectionGoldDark),
                                        )
                                    }
                                }
                            }

                            // 6. Right Trim Handle (window-coordinate tracking enables smooth 1:1 pulling & loop extension)
                            if (showRightTrimHandle && !(clip.isStillImage && onResizeStillClip != null)) {
                                var rightHandleCoords by remember(clip.id) { mutableStateOf<LayoutCoordinates?>(null) }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(handleW + 10.dp)
                                        .fillMaxHeight()
                                        .onGloballyPositioned { rightHandleCoords = it }
                                        .pointerInput(clip.id, TimelineTrimEdge.RIGHT) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()
                                                val startWinX = rightHandleCoords?.localToWindow(down.position)?.x ?: down.position.x
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pendingCommitNonce = 0
                                                activeTrimEdge = TimelineTrimEdge.RIGHT
                                                trimDeltaPx = 0f
                                                var lastDelta = 0f
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val pt = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                                    if (pt == null || !pt.pressed) break
                                                    pt.consume()
                                                    val curWinX = rightHandleCoords?.localToWindow(pt.position)?.x ?: pt.position.x
                                                    lastDelta = curWinX - startWinX
                                                    trimDeltaPx = lastDelta
                                                }
                                                val deltaMs = (lastDelta / latestPxPerMs).toLong()
                                                if (deltaMs != 0L && (canTrimVideo || canTrimTimed)) {
                                                    if (canTrimVideo) {
                                                        val (ns, ne) = TimelineEdgeTrimMath.computeVideoTrim(
                                                            clip = latestClip,
                                                            edge = TimelineTrimEdge.RIGHT,
                                                            deltaTimelineMs = deltaMs,
                                                        )
                                                        val speed = latestClip.playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
                                                        pendingStartMs = latestBaseStartMs
                                                        pendingDurMs = ((ne - ns) / speed).roundToLong().coerceAtLeast(TimelineSanitizer.MIN_CLIP_DURATION_MS)
                                                        pendingCommitNonce += 1
                                                        latestTrimVideo?.invoke(latestClip.id, ns, ne)
                                                    } else if (canTrimTimed) {
                                                        val (ns, nd) = TimelineEdgeTrimMath.computeTimedTrim(
                                                            startTimeMs = latestBaseStartMs,
                                                            durationMs = latestDurMs,
                                                            maxEndMs = null,
                                                            edge = TimelineTrimEdge.RIGHT,
                                                            deltaTimelineMs = deltaMs,
                                                        )
                                                        pendingStartMs = ns
                                                        pendingDurMs = nd
                                                        pendingCommitNonce += 1
                                                        latestMoveTimed?.invoke(latestClip.id, ns, nd)
                                                    }
                                                }
                                                activeTrimEdge = null
                                                trimDeltaPx = 0f
                                            }
                                        },
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(handleW)
                                            .fillMaxHeight()
                                            .background(
                                                EditorStudioTokens.SelectionGold,
                                                RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.8.dp)
                                                .height(12.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(EditorStudioTokens.SelectionGoldDark),
                                        )
                                    }
                                }
                            }

                            // 7. Still Image Duration Resize Handle (window-coordinate tracking + loop-aware max duration)
                            if (isSelected && clip.isStillImage && onResizeStillClip != null) {
                                var stillHandleCoords by remember(clip.id) { mutableStateOf<LayoutCoordinates?>(null) }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(handleW + 10.dp)
                                        .fillMaxHeight()
                                        .onGloballyPositioned { stillHandleCoords = it }
                                        .pointerInput(clip.id) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                down.consume()
                                                val startWinX = stillHandleCoords?.localToWindow(down.position)?.x ?: down.position.x
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pendingCommitNonce = 0
                                                isResizingStill = true
                                                resizeDeltaPx = 0f
                                                var lastDelta = 0f
                                                while (true) {
                                                    val ev = awaitPointerEvent()
                                                    val pt = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.firstOrNull()
                                                    if (pt == null || !pt.pressed) break
                                                    pt.consume()
                                                    val curWinX = stillHandleCoords?.localToWindow(pt.position)?.x ?: pt.position.x
                                                    lastDelta = curWinX - startWinX
                                                    resizeDeltaPx = lastDelta
                                                }
                                                val deltaMs = (lastDelta / latestPxPerMs).toLong()
                                                val maxStill = if (latestClip.loopEnabled) 3_600_000L else TimelineSanitizer.MAX_STILL_IMAGE_DURATION_MS
                                                val targetMs = (latestDurMs + deltaMs).coerceIn(
                                                    TimelineSanitizer.MIN_CLIP_DURATION_MS,
                                                    maxStill,
                                                )
                                                if (targetMs != latestDurMs) {
                                                    pendingStartMs = latestBaseStartMs
                                                    pendingDurMs = targetMs
                                                    pendingCommitNonce += 1
                                                    latestResizeStill?.invoke(clip.id, targetMs)
                                                }
                                                isResizingStill = false
                                                resizeDeltaPx = 0f
                                            }
                                        },
                                    contentAlignment = Alignment.CenterEnd,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(handleW)
                                            .fillMaxHeight()
                                            .background(
                                                EditorStudioTokens.SelectionGold,
                                                RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.8.dp)
                                                .height(12.dp)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(EditorStudioTokens.SelectionGoldDark),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // Visual '+' transition button between every 2 adjacent main media clips (not layers)
                if (!isFreeTimedLane && clips.size >= 2 && onOpenTransition != null) {
                    for (idx in 0 until clips.lastIndex) {
                        val nextClip = clips[idx + 1]
                        val junctionMs = nextClip.startTimeMs.coerceAtLeast(0L)
                        val junctionXDp = ((junctionMs / 1_000f) * dpPerSecond).dp
                        val hasTransition = nextClip.visualEffects?.transitionIn != null && nextClip.visualEffects?.transitionIn != ClipTransition.NONE
                        key("trans_${nextClip.id}") {
                            Box(
                                modifier = Modifier
                                    .offset(x = junctionXDp - 10.dp)
                                    .align(Alignment.CenterStart)
                                    .zIndex(25f)
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (hasTransition) {
                                            EditorStudioTokens.SelectionGold
                                        } else {
                                            EditorStudioTokens.ChromeElevated
                                        },
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (hasTransition) {
                                            Color.Black.copy(alpha = 0.7f)
                                        } else {
                                            EditorStudioTokens.TextPrimary.copy(alpha = 0.75f)
                                        },
                                        shape = CircleShape,
                                    )
                                    .clickable { onOpenTransition(nextClip.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add transition",
                                    tint = if (hasTransition) Color.Black else EditorStudioTokens.TextPrimary,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.width(halfViewportDp))
    }
}
