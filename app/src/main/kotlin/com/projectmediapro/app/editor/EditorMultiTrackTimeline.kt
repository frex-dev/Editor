package com.projectmediapro.app.editor

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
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
import com.projectmediapro.core.model.TimeFormat
import com.projectmediapro.core.model.TimelineSanitizer
import com.projectmediapro.core.model.TrackType
import com.projectmediapro.core.model.audioClips
import com.projectmediapro.core.model.overlayClips
import com.projectmediapro.core.model.textClips
import com.projectmediapro.core.model.videoClips
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class TimelineTrackFilter(val label: String) {
    ALL("All"),
    VIDEO("Video"),
    AUDIO("Audio"),
    OVERLAY("Layer"),
    TEXT("Text"),
    CAPTIONS("Captions"),
    NEWS("News"),
}

/**
 * KineMaster-inspired multi-track timeline built for smooth landscape editing:
 * - Compact dark charcoal utility strip with track filters, quick Split at Playhead, and Zoom.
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
) {
    val project = loaded.project
    val videoClips = remember(project) { project.videoClips() }
    val audioClips = remember(project) { project.audioClips() }
    val overlayClips = remember(project) { project.overlayClips() }
    val textClips = remember(project) { project.textClips() }
    val captionLines = loaded.captionDocument?.lines.orEmpty()
    val newsOverlays = project.newsOverlays
    val captionOffsetUs = loaded.captionDocument?.globalOffsetUs ?: 0L
    val selectedLocation = loaded.selectedLocation()

    val videoDurationMs = remember(project) {
        TimelineSanitizer.videoDurationMs(project)
            .coerceAtLeast(project.durationMs)
    }
    val totalDurationMs = remember(project) {
        val newsEnd = project.newsOverlays.maxOfOrNull { it.endTimeMs } ?: 0L
        TimelineSanitizer.latestClipEndMs(project.tracks)
            .coerceAtLeast(project.durationMs)
            .coerceAtLeast(newsEnd)
            .coerceAtLeast(5_000L)
    }

    var filter by rememberSaveable { mutableStateOf(TimelineTrackFilter.ALL) }
    var dpPerSecond by rememberSaveable { mutableFloatStateOf(48f) }

    val density = LocalDensity.current
    val totalSec = (totalDurationMs.toFloat() / 1_000f).coerceAtLeast(1f)
    val maxSafeDpPerSecond = (30_000f / (density.density.coerceAtLeast(1f) * totalSec)).coerceIn(0.25f, 160f)
    val minDpPerSecond = minOf(16f, maxSafeDpPerSecond * 0.25f).coerceAtLeast(0.25f)
    val effectiveDpPerSecond = dpPerSecond.coerceIn(minDpPerSecond, maxSafeDpPerSecond)
    val pxPerMs = with(density) { (effectiveDpPerSecond.dp.toPx()) / 1_000f }.coerceAtLeast(1e-5f)
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()
    val headerWidth = EditorStudioTokens.TimelineHeaderWidth
    val contentWidthDp = (totalSec * effectiveDpPerSecond).dp
    val latestOnEvent by rememberUpdatedState(onEvent)

    val isProgrammaticScroll = remember { booleanArrayOf(false) }
    val lastProgrammaticPx = remember { intArrayOf(-1) }
    val userScrollingState = remember { booleanArrayOf(false) }
    val lastUserSeekWallMs = remember { longArrayOf(-1_000L) }
    val isTimelineDragged by horizontalScroll.interactionSource.collectIsDraggedAsState()
    val latestIsDragged by rememberUpdatedState(isTimelineDragged)

    // 1. User horizontal drag/fling -> continuously scrubs playhead & video
    LaunchedEffect(horizontalScroll, pxPerMs, totalDurationMs) {
        snapshotFlow { Triple(horizontalScroll.value, horizontalScroll.isScrollInProgress, latestIsDragged) }
            .collect { (scrollPx, isScrolling, isDragged) ->
                if (isProgrammaticScroll[0]) return@collect
                if (!isDragged && lastProgrammaticPx[0] >= 0 && abs(scrollPx - lastProgrammaticPx[0]) <= 2) {
                    return@collect
                }
                val targetMs = (scrollPx.toFloat() / pxPerMs).toLong().coerceIn(0L, totalDurationMs)
                if (isDragged || (userScrollingState[0] && isScrolling)) {
                    userScrollingState[0] = true
                    lastProgrammaticPx[0] = -1
                    lastUserSeekWallMs[0] = SystemClock.elapsedRealtime()
                    latestOnEvent(EditorEvent.SeekTimeline(targetMs, isScrubbing = true))
                } else if (userScrollingState[0]) {
                    userScrollingState[0] = false
                    lastUserSeekWallMs[0] = SystemClock.elapsedRealtime()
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

    val canQuickSplit = selectedLocation != null && !loaded.isBusy && (
        (selectedLocation.trackType == TrackType.VIDEO && !selectedLocation.clip.isStillImage) ||
            selectedLocation.trackType == TrackType.AUDIO
        )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(EditorStudioTokens.TimelineBackground),
    ) {
        // Slim Studio Timeline Utility Strip (Filters + Quick Split + Zoom)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(EditorStudioTokens.TimelineToolbarHeight)
                .background(EditorStudioTokens.ChromeBar)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                modifier = Modifier
                    .weight(1f)
                    .horizontalEdgeFade(edgeWidth = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(
                    items = TimelineTrackFilter.entries,
                    key = { it.name },
                ) { item ->
                    val count = when (item) {
                        TimelineTrackFilter.ALL -> 0
                        TimelineTrackFilter.VIDEO -> videoClips.size
                        TimelineTrackFilter.AUDIO -> audioClips.size
                        TimelineTrackFilter.OVERLAY -> overlayClips.size
                        TimelineTrackFilter.TEXT -> textClips.size
                        TimelineTrackFilter.CAPTIONS -> captionLines.size
                        TimelineTrackFilter.NEWS -> newsOverlays.size
                    }
                    val isSelected = filter == item
                    val accent = when (item) {
                        TimelineTrackFilter.ALL -> EditorStudioTokens.TextPrimary
                        TimelineTrackFilter.VIDEO -> EditorStudioTokens.TrackVideo
                        TimelineTrackFilter.AUDIO -> EditorStudioTokens.TrackAudio
                        TimelineTrackFilter.OVERLAY -> EditorStudioTokens.TrackOverlay
                        TimelineTrackFilter.TEXT -> EditorStudioTokens.TrackText
                        TimelineTrackFilter.CAPTIONS -> EditorStudioTokens.TrackCaptions
                        TimelineTrackFilter.NEWS -> EditorStudioTokens.TrackNews
                    }
                    Row(
                        modifier = Modifier
                            .height(24.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (isSelected) accent.copy(alpha = 0.22f) else EditorStudioTokens.ChromeElevated,
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) accent.copy(alpha = 0.8f) else EditorStudioTokens.Hairline,
                                shape = RoundedCornerShape(4.dp),
                            )
                            .clickable(role = Role.Tab) { filter = item }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = item.label,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) EditorStudioTokens.TextPrimary else EditorStudioTokens.TextSecondary,
                            maxLines = 1,
                            softWrap = false,
                        )
                        if (count > 0) {
                            Text(
                                text = count.toString(),
                                fontSize = 9.sp,
                                style = MediaProTimecodeStyle.copy(fontSize = 9.sp, lineHeight = 10.sp),
                                color = if (isSelected) accent else EditorStudioTokens.TextMuted,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Quick Split at Playhead
            Box(
                modifier = Modifier
                    .height(26.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        if (canQuickSplit) EditorStudioTokens.SelectionGold.copy(alpha = 0.16f) else Color.Transparent,
                    )
                    .border(
                        width = 1.dp,
                        color = if (canQuickSplit) EditorStudioTokens.SelectionGold.copy(alpha = 0.6f) else EditorStudioTokens.Hairline,
                        shape = RoundedCornerShape(4.dp),
                    )
                    .alpha(if (canQuickSplit) 1f else 0.35f)
                    .clickable(enabled = canQuickSplit, role = Role.Button) {
                        val ms = playheadFlow.value
                        if (selectedLocation?.trackType == TrackType.AUDIO) {
                            onEvent(EditorEvent.SplitSelectedAudioAtPlayhead(ms))
                        } else {
                            onEvent(EditorEvent.SplitAtPlayhead(ms))
                        }
                    }
                    .padding(horizontal = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCut,
                        contentDescription = "Split at playhead",
                        tint = if (canQuickSplit) EditorStudioTokens.SelectionGold else EditorStudioTokens.TextMuted,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = "Split",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (canQuickSplit) EditorStudioTokens.SelectionGold else EditorStudioTokens.TextMuted,
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Zoom Controls
            IconButton(
                onClick = { dpPerSecond = (effectiveDpPerSecond * 0.78f).coerceIn(minDpPerSecond, maxSafeDpPerSecond) },
                enabled = effectiveDpPerSecond > minDpPerSecond + 0.05f,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    Icons.Rounded.ZoomOut,
                    contentDescription = "Zoom out timeline",
                    tint = EditorStudioTokens.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = String.format(Locale.US, "%.1fx", effectiveDpPerSecond / 48f),
                style = MediaProTimecodeStyle.copy(fontSize = 9.sp, lineHeight = 11.sp),
                color = EditorStudioTokens.TextMuted,
                maxLines = 1,
                softWrap = false,
            )
            IconButton(
                onClick = { dpPerSecond = (effectiveDpPerSecond * 1.28f).coerceIn(minDpPerSecond, maxSafeDpPerSecond) },
                enabled = effectiveDpPerSecond < maxSafeDpPerSecond - 0.05f,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(
                    Icons.Rounded.ZoomIn,
                    contentDescription = "Zoom in timeline",
                    tint = EditorStudioTokens.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        HorizontalDivider(color = EditorStudioTokens.Hairline)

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
            val viewportWidthDp = (maxWidth - headerWidth).coerceAtLeast(1.dp)
            val halfViewportDp = viewportWidthDp / 2f
            val showVideoLane = filter == TimelineTrackFilter.ALL || filter == TimelineTrackFilter.VIDEO
            val showAudioLane = filter == TimelineTrackFilter.ALL || filter == TimelineTrackFilter.AUDIO
            val showOverlayLane = filter == TimelineTrackFilter.ALL || filter == TimelineTrackFilter.OVERLAY
            val showTextLane = filter == TimelineTrackFilter.ALL || filter == TimelineTrackFilter.TEXT
            val showCaptionsLane = filter == TimelineTrackFilter.CAPTIONS ||
                (filter == TimelineTrackFilter.ALL && captionLines.isNotEmpty())
            val showNewsLane = filter == TimelineTrackFilter.NEWS ||
                (filter == TimelineTrackFilter.ALL && newsOverlays.isNotEmpty())

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(verticalScroll),
            ) {
                // Fixed left lane icon headers
                Column(
                    modifier = Modifier
                        .width(headerWidth)
                        .background(EditorStudioTokens.TimelineHeaderBg),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(EditorStudioTokens.TimelineRulerHeight)
                            .background(EditorStudioTokens.TimelineRulerBg)
                            .clickable { onEvent(EditorEvent.OpenBeats) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Beat markers",
                            tint = EditorStudioTokens.SelectionGold,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    if (showVideoLane) {
                        TimelineLaneHeader(
                            icon = Icons.Rounded.Videocam,
                            laneColor = EditorStudioTokens.TrackVideo,
                            laneHeight = 46.dp,
                            contentDescription = "Video track",
                        )
                    }
                    if (showAudioLane) {
                        TimelineLaneHeader(
                            icon = Icons.Rounded.MusicNote,
                            laneColor = EditorStudioTokens.TrackAudio,
                            laneHeight = 32.dp,
                            contentDescription = "Audio track",
                        )
                    }
                    if (showOverlayLane) {
                        TimelineLaneHeader(
                            icon = Icons.Rounded.Layers,
                            laneColor = EditorStudioTokens.TrackOverlay,
                            laneHeight = 26.dp,
                            contentDescription = "Layer track",
                        )
                    }
                    if (showTextLane) {
                        TimelineLaneHeader(
                            icon = Icons.Rounded.Title,
                            laneColor = EditorStudioTokens.TrackText,
                            laneHeight = 26.dp,
                            contentDescription = "Text track",
                        )
                    }
                    if (showCaptionsLane) {
                        TimelineLaneHeader(
                            icon = Icons.Rounded.Subtitles,
                            laneColor = EditorStudioTokens.TrackCaptions,
                            laneHeight = 24.dp,
                            contentDescription = "Captions track",
                            onClick = { onEvent(EditorEvent.OpenCaptions) },
                        )
                    }
                    if (showNewsLane) {
                        TimelineLaneHeader(
                            icon = Icons.Rounded.Newspaper,
                            laneColor = EditorStudioTokens.TrackNews,
                            laneHeight = 24.dp,
                            contentDescription = "News graphics track",
                            onClick = { onEvent(EditorEvent.OpenNewsStudio) },
                        )
                    }
                }

                // Shared horizontal scroll container for ruler + all track lanes
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(horizontalScroll),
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
                                    detectTapGestures { offset ->
                                        lastUserSeekWallMs[0] = -1_000L
                                        val targetMs = (offset.x / pxPerMs).toLong().coerceIn(0L, totalDurationMs)
                                        latestOnEvent(EditorEvent.SeekTimeline(targetMs, isScrubbing = false))
                                    }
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
                            laneBackground = EditorStudioTokens.TimelineLaneBg,
                            laneHeight = 46.dp,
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
                            emptyHint = "Tap Media on the wheel to add video or photos",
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
                        )
                    }

                    // 3. Audio Lane (with decoded waveform peaks)
                    if (showAudioLane) {
                        TimelineTrackRow(
                            laneColor = EditorStudioTokens.TrackAudio,
                            laneBackground = EditorStudioTokens.TimelineLaneAltBg,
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
                            emptyHint = "Audio / Music / Voiceover",
                            onSelectClip = handleClipTap,
                            onClearSelection = { onEvent(EditorEvent.ClearSelection) },
                            onMoveTimedClip = { clipId, newStartMs, durMs ->
                                onEvent(EditorEvent.ResizeTimedClip(clipId, newStartMs, durMs))
                            },
                            onReorderVideoClip = null,
                        )
                    }

                    // 4. Overlay / Layer Lane
                    if (showOverlayLane) {
                        TimelineTrackRow(
                            laneColor = EditorStudioTokens.TrackOverlay,
                            laneBackground = EditorStudioTokens.TimelineLaneBg,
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
                            maxTimedEndMs = videoDurationMs.takeIf { it > 0L },
                            emptyHint = "Overlays / Stickers / Drawing",
                            onSelectClip = handleClipTap,
                            onClearSelection = { onEvent(EditorEvent.ClearSelection) },
                            onMoveTimedClip = { clipId, newStartMs, durMs ->
                                onEvent(EditorEvent.ResizeTimedClip(clipId, newStartMs, durMs))
                            },
                            onReorderVideoClip = null,
                            allowTimedTrim = true,
                        )
                    }

                    // 5. Text Lane
                    if (showTextLane) {
                        TimelineTrackRow(
                            laneColor = EditorStudioTokens.TrackText,
                            laneBackground = EditorStudioTokens.TimelineLaneAltBg,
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
                            maxTimedEndMs = videoDurationMs.takeIf { it > 0L },
                            emptyHint = "Text layers",
                            onSelectClip = handleClipTap,
                            onClearSelection = { onEvent(EditorEvent.ClearSelection) },
                            onMoveTimedClip = { clipId, newStartMs, durMs ->
                                onEvent(EditorEvent.ResizeTimedClip(clipId, newStartMs, durMs))
                            },
                            onReorderVideoClip = null,
                            allowTimedTrim = true,
                        )
                    }

                    // 6. Captions Lane
                    if (showCaptionsLane) {
                        Row(
                            modifier = Modifier
                                .height(24.dp)
                                .background(EditorStudioTokens.TimelineLaneBg),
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
                                    Text(
                                        text = "Tap Captions to generate or import",
                                        fontSize = 10.sp,
                                        color = EditorStudioTokens.TextMuted,
                                        modifier = Modifier
                                            .clickable { onEvent(EditorEvent.OpenCaptions) }
                                            .padding(start = 10.dp),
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
                                                        width = if (isCapSelected) 1.5.dp else 1.dp,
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
                                .background(EditorStudioTokens.TimelineLaneAltBg),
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
                                    Text(
                                        text = "Tap News to add broadcast graphics",
                                        fontSize = 10.sp,
                                        color = EditorStudioTokens.TextMuted,
                                        modifier = Modifier
                                            .clickable { onEvent(EditorEvent.OpenNewsStudio) }
                                            .padding(start = 10.dp),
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
                                                        width = if (isNewsSelected) 1.5.dp else 1.dp,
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

            // Fixed Center Playhead Line Overlay (KineMaster-style crisp vertical red beam)
            CenterFixedPlayheadBeam(headerWidth = headerWidth)
        }
    }
}

@Composable
private fun CenterFixedPlayheadBeam(headerWidth: Dp) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = headerWidth)
            .clipToBounds(),
    ) {
        val capPath = remember { Path() }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val x = size.width / 2f
            val capHeight = 13.dp.toPx()
            val capHalfW = 6.dp.toPx()
            val red = EditorStudioTokens.PlayheadRed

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
            capPath.moveTo(x - capHalfW, 0.5.dp.toPx())
            capPath.lineTo(x + capHalfW, 0.5.dp.toPx())
            capPath.lineTo(x + capHalfW, capHeight * 0.58f)
            capPath.lineTo(x, capHeight)
            capPath.lineTo(x - capHalfW, capHeight * 0.58f)
            capPath.close()
            drawPath(path = capPath, color = red)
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
                BeatEffectKind.NONE -> EditorStudioTokens.TextSecondary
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

@Composable
private fun TimelineLaneHeader(
    icon: ImageVector,
    laneColor: Color,
    laneHeight: Dp,
    contentDescription: String,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(laneHeight)
            .border(width = 0.5.dp, color = EditorStudioTokens.Hairline.copy(alpha = 0.5f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(laneColor.copy(alpha = 0.85f)),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = laneColor,
                modifier = Modifier.size(15.dp),
            )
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
                val minEnd = (currentStartMs + minDur).coerceAtMost(sourceDurationMs)
                val nextEnd = (currentEndMs + deltaSourceMs).coerceIn(minEnd, sourceDurationMs)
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
    val frames by produceState<Map<Long, ImageBitmap>>(
        initialValue = emptyMap(),
        key1 = filePath,
        key2 = sampleTimes,
    ) {
        value = TimelineMediaCaches.loadThumbnails(
            filePath = filePath,
            sampleTimesMs = sampleTimes,
            isStillImage = isStillImage,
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
    modifier: Modifier = Modifier,
) {
    if (filePath.isNullOrBlank()) return
    val fullPeaks by produceState<FloatArray>(
        initialValue = FloatArray(0),
        key1 = filePath,
    ) {
        value = TimelineMediaCaches.loadWaveformPeaks(filePath)
    }
    val density = LocalDensity.current
    val clipWidthPx = with(density) { clipWidthDp.toPx() }
    val barCount = remember(clipWidthPx) {
        (clipWidthPx / with(density) { 4.dp.toPx() }).toInt().coerceIn(4, 180)
    }
    val bars = remember(fullPeaks, sourceDurationMs, trimStartMs, trimEndMs, barCount) {
        TimelineWaveformMath.sliceAndResample(
            fullPeaks = fullPeaks,
            sourceDurationMs = sourceDurationMs,
            trimStartMs = trimStartMs,
            trimEndMs = trimEndMs,
            targetBars = barCount,
        )
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        val midY = size.height / 2f
        val drawColor = if (isMuted) waveColor.copy(alpha = 0.25f) else waveColor
        if (bars.isEmpty()) {
            drawLine(
                color = drawColor.copy(alpha = 0.35f),
                start = Offset(0f, midY),
                end = Offset(size.width, midY),
                strokeWidth = 1.dp.toPx(),
            )
            return@Canvas
        }
        val step = size.width / bars.size.toFloat()
        val barW = (step * 0.58f).coerceAtLeast(1.2.dp.toPx())
        val maxHalfH = (size.height * 0.44f).coerceAtLeast(1.5.dp.toPx())
        for (i in bars.indices) {
            val amp = bars[i]
            val halfH = (amp * maxHalfH).coerceAtLeast(1.dp.toPx())
            val x = i * step + (step - barW) * 0.5f
            drawRoundRect(
                color = drawColor,
                topLeft = Offset(x, midY - halfH),
                size = Size(barW, halfH * 2f),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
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
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    Row(
        modifier = Modifier
            .height(laneHeight)
            .background(laneBackground)
            .border(width = 0.5.dp, color = EditorStudioTokens.Hairline.copy(alpha = 0.45f))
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
                Text(
                    text = emptyHint,
                    fontSize = 10.sp,
                    color = EditorStudioTokens.TextMuted,
                    modifier = Modifier.padding(start = 10.dp),
                )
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
                            showLeftTrimHandle && showRightTrimHandle -> 56.dp
                            showRightTrimHandle -> 38.dp
                            else -> 22.dp
                        }
                        val widthDp = ((durMs / 1_000f) * dpPerSecond).dp.coerceAtLeast(minClipWidthDp)
                        val label = clip.textContent.takeIf { it.isNotBlank() }
                            ?: clip.displayName.takeIf { it.isNotBlank() }
                            ?: clip.mediaUri.substringAfterLast('/').ifBlank { "Clip" }

                        var isDragging by remember(clip.id) { mutableStateOf(false) }
                        var dragDeltaPx by remember(clip.id) { mutableFloatStateOf(0f) }
                        var isResizingStill by remember(clip.id) { mutableStateOf(false) }
                        var resizeDeltaPx by remember(clip.id) { mutableFloatStateOf(0f) }
                        var activeTrimEdge by remember(clip.id) { mutableStateOf<TimelineTrimEdge?>(null) }
                        var trimDeltaPx by remember(clip.id) { mutableFloatStateOf(0f) }

                        val latestClip by rememberUpdatedState(clip)
                        val latestBaseStartMs by rememberUpdatedState(baseStartMs)
                        val latestDurMs by rememberUpdatedState(durMs)
                        val latestPxPerMs by rememberUpdatedState(pxPerMs)
                        val latestMaxTimedEndMs by rememberUpdatedState(maxTimedEndMs)
                        val latestMoveTimed by rememberUpdatedState(onMoveTimedClip)
                        val latestReorderVideo by rememberUpdatedState(onReorderVideoClip)
                        val latestResizeStill by rememberUpdatedState(onResizeStillClip)
                        val latestTrimVideo by rememberUpdatedState(onTrimVideoClip)
                        val isTrimmingEdge = activeTrimEdge != null
                        val latestIsResizingStill by rememberUpdatedState(isResizingStill || isTrimmingEdge)

                        val previewStillDurMs = if (isResizingStill) {
                            (durMs + (resizeDeltaPx / pxPerMs).toLong()).coerceIn(
                                TimelineSanitizer.MIN_CLIP_DURATION_MS,
                                TimelineSanitizer.MAX_STILL_IMAGE_DURATION_MS,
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
                                    maxEndMs = maxTimedEndMs,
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
                        val effectiveWidthDp = when {
                            isResizingStill -> ((previewStillDurMs / 1_000f) * dpPerSecond).dp.coerceAtLeast(minClipWidthDp)
                            isTrimmingEdge -> ((previewTrimDurMs / 1_000f) * dpPerSecond).dp.coerceAtLeast(minClipWidthDp)
                            else -> widthDp
                        }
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
                        val visualOffsetDp = if (isDragging) {
                            if (isFreeTimedLane) {
                                ((previewStartMs / 1_000f) * dpPerSecond).dp
                            } else {
                                val baseDp = ((baseStartMs / 1_000f) * dpPerSecond).dp
                                val deltaDp = with(density) { dragDeltaPx.toDp() }
                                (baseDp + deltaDp).coerceAtLeast(0.dp)
                            }
                        } else if (activeTrimEdge == TimelineTrimEdge.LEFT) {
                            (((baseStartMs + previewTrimLeftShiftMs).coerceAtLeast(0L) / 1_000f) * dpPerSecond).dp
                        } else {
                            ((baseStartMs / 1_000f) * dpPerSecond).dp
                        }

                        val clipCorner = RoundedCornerShape(4.dp)

                        Box(
                            modifier = Modifier
                                .zIndex(if (isDragging || isResizingStill || isTrimmingEdge) 10f else if (isSelected) 2f else 0f)
                                .offset(x = visualOffsetDp)
                                .width(effectiveWidthDp)
                                .fillMaxHeight()
                                .padding(vertical = 2.dp)
                                .clip(clipCorner)
                                .background(
                                    when {
                                        showFilmstrip -> Color(0xFF1D2430)
                                        isDragging -> laneColor.copy(alpha = 0.52f)
                                        isSelected -> laneColor.copy(alpha = 0.32f)
                                        else -> laneColor.copy(alpha = 0.22f)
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
                                        },
                                        onDrag = { change, dragAmount ->
                                            if (!isDragging || latestIsResizingStill) return@detectDragGesturesAfterLongPress
                                            change.consume()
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
                                            isDragging = false
                                            dragDeltaPx = 0f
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
                                        },
                                        onDragCancel = {
                                            isDragging = false
                                            dragDeltaPx = 0f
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
                                        EditorStudioTokens.TrackVideo.copy(alpha = 0.55f)
                                    } else {
                                        EditorStudioTokens.TrackAudio.copy(alpha = 0.85f)
                                    },
                                    isMuted = clip.muted,
                                    modifier = if (isVideoWaveform) {
                                        Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .height(14.dp)
                                            .padding(horizontal = 2.dp, vertical = 1.dp)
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
                                        width = if (isDragging || isSelected) 2.dp else 1.dp,
                                        color = if (isDragging || isSelected) EditorStudioTokens.SelectionGold else laneColor.copy(alpha = 0.65f),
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
                                if (clip.chromaKey.enabled || clip.visualEffects?.rainGlass?.enabled == true || clip.visualEffects?.hasGlow == true) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "FX active",
                                        tint = EditorStudioTokens.SelectionGold,
                                        modifier = Modifier.size(10.dp),
                                    )
                                }
                            }

                            // 5. Left Trim Handle (KineMaster golden bar)
                            if (showLeftTrimHandle) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(handleW)
                                        .fillMaxHeight()
                                        .background(
                                            EditorStudioTokens.SelectionGold,
                                            RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp),
                                        )
                                        .pointerInput(clip.id, TimelineTrimEdge.LEFT) {
                                            detectHorizontalDragGestures(
                                                onDragStart = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    activeTrimEdge = TimelineTrimEdge.LEFT
                                                    trimDeltaPx = 0f
                                                },
                                                onHorizontalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    trimDeltaPx += dragAmount
                                                },
                                                onDragEnd = {
                                                    val deltaMs = (trimDeltaPx / latestPxPerMs).toLong()
                                                    activeTrimEdge = null
                                                    trimDeltaPx = 0f
                                                    if (canTrimVideo) {
                                                        val (ns, ne) = TimelineEdgeTrimMath.computeVideoTrim(
                                                            clip = latestClip,
                                                            edge = TimelineTrimEdge.LEFT,
                                                            deltaTimelineMs = deltaMs,
                                                        )
                                                        latestTrimVideo?.invoke(latestClip.id, ns, ne)
                                                    } else if (canTrimTimed) {
                                                        val (ns, nd) = TimelineEdgeTrimMath.computeTimedTrim(
                                                            startTimeMs = latestBaseStartMs,
                                                            durationMs = latestDurMs,
                                                            maxEndMs = latestMaxTimedEndMs,
                                                            edge = TimelineTrimEdge.LEFT,
                                                            deltaTimelineMs = deltaMs,
                                                        )
                                                        latestMoveTimed?.invoke(latestClip.id, ns, nd)
                                                    }
                                                },
                                                onDragCancel = {
                                                    activeTrimEdge = null
                                                    trimDeltaPx = 0f
                                                },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.5.dp)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(EditorStudioTokens.SelectionGoldDark),
                                    )
                                }
                            }

                            // 6. Right Trim Handle
                            if (showRightTrimHandle && !(clip.isStillImage && onResizeStillClip != null)) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(handleW)
                                        .fillMaxHeight()
                                        .background(
                                            EditorStudioTokens.SelectionGold,
                                            RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                                        )
                                        .pointerInput(clip.id, TimelineTrimEdge.RIGHT) {
                                            detectHorizontalDragGestures(
                                                onDragStart = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    activeTrimEdge = TimelineTrimEdge.RIGHT
                                                    trimDeltaPx = 0f
                                                },
                                                onHorizontalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    trimDeltaPx += dragAmount
                                                },
                                                onDragEnd = {
                                                    val deltaMs = (trimDeltaPx / latestPxPerMs).toLong()
                                                    activeTrimEdge = null
                                                    trimDeltaPx = 0f
                                                    if (canTrimVideo) {
                                                        val (ns, ne) = TimelineEdgeTrimMath.computeVideoTrim(
                                                            clip = latestClip,
                                                            edge = TimelineTrimEdge.RIGHT,
                                                            deltaTimelineMs = deltaMs,
                                                        )
                                                        latestTrimVideo?.invoke(latestClip.id, ns, ne)
                                                    } else if (canTrimTimed) {
                                                        val (ns, nd) = TimelineEdgeTrimMath.computeTimedTrim(
                                                            startTimeMs = latestBaseStartMs,
                                                            durationMs = latestDurMs,
                                                            maxEndMs = latestMaxTimedEndMs,
                                                            edge = TimelineTrimEdge.RIGHT,
                                                            deltaTimelineMs = deltaMs,
                                                        )
                                                        latestMoveTimed?.invoke(latestClip.id, ns, nd)
                                                    }
                                                },
                                                onDragCancel = {
                                                    activeTrimEdge = null
                                                    trimDeltaPx = 0f
                                                },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.5.dp)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(EditorStudioTokens.SelectionGoldDark),
                                    )
                                }
                            }

                            // 7. Still Image Duration Resize Handle
                            if (isSelected && clip.isStillImage && onResizeStillClip != null) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(handleW + 4.dp)
                                        .fillMaxHeight()
                                        .background(
                                            EditorStudioTokens.SelectionGold,
                                            RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp),
                                        )
                                        .pointerInput(clip.id) {
                                            detectHorizontalDragGestures(
                                                onDragStart = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    isResizingStill = true
                                                    resizeDeltaPx = 0f
                                                },
                                                onHorizontalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    resizeDeltaPx += dragAmount
                                                },
                                                onDragEnd = {
                                                    val deltaMs = (resizeDeltaPx / latestPxPerMs).toLong()
                                                    val targetMs = (latestDurMs + deltaMs).coerceIn(
                                                        TimelineSanitizer.MIN_CLIP_DURATION_MS,
                                                        TimelineSanitizer.MAX_STILL_IMAGE_DURATION_MS,
                                                    )
                                                    isResizingStill = false
                                                    resizeDeltaPx = 0f
                                                    if (targetMs != latestDurMs) {
                                                        latestResizeStill?.invoke(clip.id, targetMs)
                                                    }
                                                },
                                                onDragCancel = {
                                                    isResizingStill = false
                                                    resizeDeltaPx = 0f
                                                },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.5.dp)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(EditorStudioTokens.SelectionGoldDark),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.width(halfViewportDp))
    }
}
