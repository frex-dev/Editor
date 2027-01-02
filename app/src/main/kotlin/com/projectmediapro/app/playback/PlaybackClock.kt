package com.projectmediapro.app.playback


import com.projectmediapro.core.model.SpeedRampEvaluator
import com.projectmediapro.core.model.SpeedRampPreset
import kotlin.math.abs
import kotlin.math.roundToLong


/**
 * Pure bidirectional master-clock mapping for the sequential main track.
 * Timeline domain honors per-segment speed + ramps; player domain is source-media milliseconds
 * relative to each item's clip start. Missing segments keep their timeline extent but have no
 * player index, so seeks through a gap clamp to the nearest playable boundary.
 *
 * Contiguous split segments of the same non-still, non-reversed video file are coalesced into a
 * single continuous [PlayerItem] so crossing a `+` split junction in preview never flushes the
 * hardware decoder or re-seeks to a keyframe, while per-segment speed, grade, Pan & Zoom, masks,
 * and DSP still switch on the exact boundary millisecond.
 */
class PlaybackClock(val segments: List<PlaybackVideoSegment>) {


    data class Entry(
        val index: Int,
        val segment: PlaybackVideoSegment,
        val timelineStartMs: Long,
        val timelineDurationMs: Long,
        val playerIndex: Int?,
        val playerOffsetInItemMs: Long = 0L,
    ) {
        val timelineEndMs: Long
            get() = PlaybackSanitize.saturatingAdd(timelineStartMs, timelineDurationMs)
    }


    /** One MediaItem fed to ExoPlayer (may span 1 or more contiguous split [Entry] segments). */
    data class PlayerItem(
        val playerIndex: Int,
        val path: String,
        val trimStartMs: Long,
        val trimEndMs: Long,
        val sourceDurationMs: Long,
        val isStillImage: Boolean,
        val stillDurationMs: Long,
    )


    data class VideoSeekTarget(
        val playerIndex: Int,
        val sourcePositionMs: Long,
        val entry: Entry,
    )


    val entries: List<Entry>
    val playerItems: List<PlayerItem>
    val playableCount: Int
    val totalTimelineMs: Long


    private val entriesByPlayerIndex: Map<Int, List<Entry>>


    init {
        val built = ArrayList<Entry>(segments.size)
        val builtItems = ArrayList<PlayerItem>(segments.size)
        var cursor = 0L
        var activeRunStartMs = 0L
        var lastPlayableSeg: PlaybackVideoSegment? = null
        var lastPlayableItemIdx = -1

        for (i in segments.indices) {
            val segment = segments[i]
            val duration = segment.timelineDurationMs
            if (!segment.isPlayable) {
                built.add(Entry(i, segment, cursor, duration, playerIndex = null, playerOffsetInItemMs = 0L))
                lastPlayableSeg = null
                lastPlayableItemIdx = -1
            } else {
                val prev = lastPlayableSeg
                val canCoalesce = prev != null &&
                    lastPlayableItemIdx >= 0 &&
                    !prev.isStillImage &&
                    !segment.isStillImage &&
                    !prev.isReversed &&
                    !segment.isReversed &&
                    prev.path == segment.path &&
                    segment.trimStartMs >= prev.trimEndMs - CONTIGUOUS_SPLIT_TOLERANCE_MS &&
                    abs(segment.trimStartMs - prev.trimEndMs) <= CONTIGUOUS_SPLIT_TOLERANCE_MS

                if (canCoalesce) {
                    val offsetInItem = (segment.trimStartMs - activeRunStartMs).coerceAtLeast(0L)
                    built.add(Entry(i, segment, cursor, duration, playerIndex = lastPlayableItemIdx, playerOffsetInItemMs = offsetInItem))
                    val existing = builtItems[lastPlayableItemIdx]
                    builtItems[lastPlayableItemIdx] = existing.copy(
                        trimEndMs = maxOf(existing.trimEndMs, segment.trimEndMs),
                        sourceDurationMs = maxOf(existing.sourceDurationMs, segment.sourceDurationMs),
                    )
                    lastPlayableSeg = segment
                } else {
                    val pIdx = builtItems.size
                    activeRunStartMs = segment.trimStartMs.coerceAtLeast(0L)
                    built.add(Entry(i, segment, cursor, duration, playerIndex = pIdx, playerOffsetInItemMs = 0L))
                    builtItems.add(
                        PlayerItem(
                            playerIndex = pIdx,
                            path = segment.path,
                            trimStartMs = activeRunStartMs,
                            trimEndMs = segment.trimEndMs,
                            sourceDurationMs = segment.sourceDurationMs,
                            isStillImage = segment.isStillImage,
                            stillDurationMs = segment.stillDurationMs,
                        ),
                    )
                    lastPlayableSeg = segment
                    lastPlayableItemIdx = pIdx
                }
            }
            cursor = PlaybackSanitize.saturatingAdd(cursor, duration)
        }
        entries = built
        playerItems = builtItems
        playableCount = builtItems.size
        totalTimelineMs = cursor
        entriesByPlayerIndex = built.filter { it.playerIndex != null }.groupBy { requireNotNull(it.playerIndex) }
    }


    fun activeAt(timelineMs: Long): Entry? {
        if (entries.isEmpty()) return null
        val target = timelineMs.coerceAtLeast(0L)
        for (entry in entries) {
            if (entry.timelineDurationMs <= 0L) continue
            if (target < entry.timelineEndMs) return entry
        }
        return entries.last()
    }


    fun timelineToSource(timelineMs: Long): VideoSeekTarget? {
        val active = activeAt(timelineMs) ?: return null
        val target = timelineMs.coerceIn(0L, totalTimelineMs)
        val resolved = if (active.playerIndex != null) {
            active
        } else {
            entries.firstOrNull { it.index > active.index && it.playerIndex != null }
                ?: entries.lastOrNull { it.index < active.index && it.playerIndex != null }
                ?: return null
        }
        val posInClip = (target - resolved.timelineStartMs).coerceIn(0L, resolved.timelineDurationMs)
        val playerIndex = requireNotNull(resolved.playerIndex)
        val itemPos = PlaybackSanitize.saturatingAdd(resolved.playerOffsetInItemMs, toSourcePosition(resolved, posInClip))
        return VideoSeekTarget(playerIndex, itemPos, resolved)
    }


    fun playerToTimeline(playerIndex: Int, sourcePositionMs: Long): Long {
        val group = entriesByPlayerIndex[playerIndex] ?: return 0L
        val rawPos = sourcePositionMs.coerceAtLeast(0L)
        if (group.size == 1) {
            val entry = group[0]
            val posInClip = fromSourcePosition(entry, rawPos)
            return PlaybackSanitize.saturatingAdd(entry.timelineStartMs, posInClip)
        }
        var chosen = group.last()
        for (entry in group) {
            val endInItem = PlaybackSanitize.saturatingAdd(entry.playerOffsetInItemMs, entry.segment.sourceSpanMs)
            if (rawPos < endInItem) {
                chosen = entry
                break
            }
        }
        val localSourcePos = (rawPos - chosen.playerOffsetInItemMs).coerceIn(0L, chosen.segment.sourceSpanMs)
        val posInClip = fromSourcePosition(chosen, localSourcePos)
        return PlaybackSanitize.saturatingAdd(chosen.timelineStartMs, posInClip)
    }


    fun toSourcePosition(entry: Entry, positionInClipMs: Long): Long {
        val segment = entry.segment
        if (segment.isStillImage) {
            return positionInClipMs.coerceIn(0L, entry.timelineDurationMs)
        }
        val span = segment.sourceSpanMs.coerceAtLeast(1L)
        val speed = PlaybackSanitize.speed(segment.playbackSpeed)
        val forward = if (segment.speedRamp != SpeedRampPreset.NONE) {
            SpeedRampEvaluator.timelineOffsetToSourceOffsetMs(
                timelineOffsetMs = positionInClipMs,
                sourceSpanMs = span,
                baseSpeed = speed,
                preset = segment.speedRamp,
            ).coerceIn(0L, span)
        } else {
            (positionInClipMs * speed).roundToLong().coerceIn(0L, span)
        }
        return if (segment.isReversed) (span - forward).coerceIn(0L, span) else forward
    }


    fun fromSourcePosition(entry: Entry, sourcePositionMs: Long): Long {
        val segment = entry.segment
        if (segment.isStillImage) {
            return sourcePositionMs.coerceIn(0L, entry.timelineDurationMs)
        }
        val span = segment.sourceSpanMs.coerceAtLeast(1L)
        val speed = PlaybackSanitize.speed(segment.playbackSpeed)
        val effectiveSource = if (segment.isReversed) {
            (span - sourcePositionMs.coerceIn(0L, span)).coerceIn(0L, span)
        } else {
            sourcePositionMs.coerceIn(0L, span)
        }
        return if (segment.speedRamp != SpeedRampPreset.NONE) {
            SpeedRampEvaluator.sourceOffsetToTimelineOffsetMs(
                sourceOffsetMs = effectiveSource,
                sourceSpanMs = span,
                baseSpeed = speed,
                preset = segment.speedRamp,
            ).coerceIn(0L, entry.timelineDurationMs)
        } else {
            (effectiveSource / speed).roundToLong().coerceIn(0L, entry.timelineDurationMs)
        }
    }


    companion object {
        private const val CONTIGUOUS_SPLIT_TOLERANCE_MS: Long = 25L

        fun frameStepMs(frameRate: Float, frames: Int): Long {
            val perFrame = 1_000f / PlaybackSanitize.frameRate(frameRate)
            return (perFrame * frames).roundToLong()
        }
    }
}
