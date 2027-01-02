package com.projectmediapro.core.model

object OverlayTrackEngine {
    private fun defaultBoundaryKeyframes(
        durationMs: Long,
        centerX: Float = 0.5f,
        centerY: Float = 0.5f,
    ): List<OverlayKeyframe> {
        val safeDur = durationMs.coerceAtLeast(1L)
        return listOf(
            OverlayKeyframe(timeFraction = 0f, timeOffsetMs = 0L, centerX = centerX, centerY = centerY, scale = 1f, rotationDegrees = 0f, opacity = 1f),
            OverlayKeyframe(timeFraction = 1f, timeOffsetMs = safeDur, centerX = centerX, centerY = centerY, scale = 1f, rotationDegrees = 0f, opacity = 1f),
        )
    }

    fun addImageClip(project: Project, clipId: String, mediaUri: String, newTrackId: String, displayName: String = ""): Project {
        if (mediaUri.isBlank()) return project
        val totalVideoMs = videoDurationMs(project)
        val initialDurationMs = if (totalVideoMs > 0L) minOf(TimelineSanitizer.DEFAULT_OVERLAY_DURATION_MS, totalVideoMs) else TimelineSanitizer.DEFAULT_OVERLAY_DURATION_MS
        val safeDur = initialDurationMs.coerceAtLeast(TimelineSanitizer.MIN_CLIP_DURATION_MS); val overlayClip = Clip(id = clipId, mediaUri = mediaUri, startTimeMs = 0L, durationMs = safeDur, displayName = displayName, keyframes = defaultBoundaryKeyframes(safeDur))
        return TrackMutations.appendClip(project, overlayClip, newTrackId, TrackType.OVERLAY)
    }

    fun addVideoPipClip(project: Project, clipId: String, mediaUri: String, newTrackId: String, sourceDurationMs: Long, displayName: String = ""): Project {
        if (mediaUri.isBlank() || sourceDurationMs <= 0L) return project
        val totalVideoMs = videoDurationMs(project)
        val initialDurationMs = if (totalVideoMs > 0L) minOf(TimelineSanitizer.DEFAULT_OVERLAY_DURATION_MS, totalVideoMs, sourceDurationMs)
        else minOf(TimelineSanitizer.DEFAULT_OVERLAY_DURATION_MS, sourceDurationMs)
        val minDur = minOf(TimelineSanitizer.MIN_CLIP_DURATION_MS, sourceDurationMs)
        val safeDur = initialDurationMs.coerceIn(minDur, sourceDurationMs)
        val overlayClip = Clip(id = clipId, mediaUri = mediaUri, startTimeMs = 0L, durationMs = safeDur, trimStartMs = 0L, trimEndMs = safeDur, sourceDurationMs = sourceDurationMs, isVideo = true, muted = true, volumeBeforeMute = 1.0f, volume = 0f, displayName = displayName, keyframes = defaultBoundaryKeyframes(safeDur))
        return TrackMutations.appendClip(project, overlayClip, newTrackId, TrackType.OVERLAY)
    }


    fun addMorphShapeClip(
        project: Project,
        clipId: String,
        config: MorphShapeConfig,
        newTrackId: String,
        startTimeMs: Long = 0L,
        displayName: String = "",
    ): Project {
        val clean = config.sanitized()
        val totalVideoMs = videoDurationMs(project)
        val clampedStart = if (totalVideoMs > 0L) {
            startTimeMs.coerceIn(0L, (totalVideoMs - TimelineSanitizer.MIN_CLIP_DURATION_MS).coerceAtLeast(0L))
        } else {
            startTimeMs.coerceAtLeast(0L)
        }
        val remainingMs = if (totalVideoMs > clampedStart) totalVideoMs - clampedStart else TimelineSanitizer.DEFAULT_OVERLAY_DURATION_MS
        val initialDurationMs = minOf(TimelineSanitizer.DEFAULT_OVERLAY_DURATION_MS, remainingMs)
            .coerceAtLeast(TimelineSanitizer.MIN_CLIP_DURATION_MS)
        val resolvedName = displayName.trim().ifEmpty { clean.defaultDisplayName() }
        val shapeClip = Clip(
            id = clipId,
            mediaUri = "",
            startTimeMs = clampedStart,
            durationMs = initialDurationMs,
            overlayCenterX = 0.5f,
            overlayCenterY = 0.5f,
            overlayWidthFraction = 0.34f,
            displayName = resolvedName,
            morphShape = clean,
            keyframes = defaultBoundaryKeyframes(initialDurationMs, centerX = 0.5f, centerY = 0.5f),
        )
        return TrackMutations.appendClip(project, shapeClip, newTrackId, TrackType.OVERLAY)
    }

    fun updateMorphShape(
        project: Project,
        clipId: String,
        config: MorphShapeConfig,
        displayName: String? = null,
    ): Project {
        val clean = config.sanitized()
        return TrackMutations.modifyClipTrack(project, clipId, requiredTrackType = TrackType.OVERLAY) { clips, clipIndex ->
            val clip = clips[clipIndex]
            if (!clip.isMorphShape) return@modifyClipTrack null
            val nextName = displayName?.trim()?.ifEmpty { clean.defaultDisplayName() } ?: clean.defaultDisplayName()
            if (clip.morphShape == clean && clip.displayName == nextName) return@modifyClipTrack null
            clips.toMutableList().apply {
                set(clipIndex, clip.copy(morphShape = clean, displayName = nextName))
            }
        }
    }

    fun addBrushStrokeClip(
        project: Project,
        clipId: String,
        config: BrushStrokeConfig,
        newTrackId: String,
        startTimeMs: Long = 0L,
        displayName: String = "",
    ): Project {
        val clean = config.sanitized()
        if (clean.isEmpty) return project
        val totalVideoMs = videoDurationMs(project)
        val clampedStart = if (totalVideoMs > 0L) {
            startTimeMs.coerceIn(0L, (totalVideoMs - TimelineSanitizer.MIN_CLIP_DURATION_MS).coerceAtLeast(0L))
        } else {
            startTimeMs.coerceAtLeast(0L)
        }
        val remainingMs = if (totalVideoMs > clampedStart) totalVideoMs - clampedStart else TimelineSanitizer.DEFAULT_OVERLAY_DURATION_MS
        val initialDurationMs = minOf(TimelineSanitizer.DEFAULT_OVERLAY_DURATION_MS, remainingMs)
            .coerceAtLeast(TimelineSanitizer.MIN_CLIP_DURATION_MS)
        val resolvedName = displayName.trim().ifEmpty { clean.defaultDisplayName() }
        val brushClip = Clip(
            id = clipId,
            mediaUri = "",
            startTimeMs = clampedStart,
            durationMs = initialDurationMs,
            overlayCenterX = 0.5f,
            overlayCenterY = 0.5f,
            overlayWidthFraction = 1.0f,
            displayName = resolvedName,
            brushStroke = clean,
            keyframes = defaultBoundaryKeyframes(initialDurationMs, centerX = 0.5f, centerY = 0.5f),
        )
        return TrackMutations.appendClip(project, brushClip, newTrackId, TrackType.OVERLAY)
    }

    fun updateBrushStroke(
        project: Project,
        clipId: String,
        config: BrushStrokeConfig,
        displayName: String? = null,
    ): Project {
        val clean = config.sanitized()
        if (clean.isEmpty) return project
        return TrackMutations.modifyClipTrack(project, clipId, requiredTrackType = TrackType.OVERLAY) { clips, clipIndex ->
            val clip = clips[clipIndex]
            if (!clip.isBrushStroke) return@modifyClipTrack null
            val nextName = displayName?.trim()?.ifEmpty { clean.defaultDisplayName() } ?: clean.defaultDisplayName()
            if (clip.brushStroke == clean && clip.displayName == nextName) return@modifyClipTrack null
            clips.toMutableList().apply {
                set(clipIndex, clip.copy(brushStroke = clean, displayName = nextName))
            }
        }
    }

    fun updateTransform(
        project: Project,
        clipId: String,
        centerX: Float,
        centerY: Float,
        widthFraction: Float,
        rotationDegrees: Int? = null,
        heightFraction: Float? = null,
    ): Project {
        return TrackMutations.modifyClipTrack(project, clipId, requiredTrackType = TrackType.OVERLAY) { clips, clipIndex ->
            val clip = clips[clipIndex]
            val maxDim = if (clip.isFxLayer) Clip.MAX_FX_OVERLAY_WIDTH_FRACTION else Clip.MAX_OVERLAY_WIDTH_FRACTION
            val clampedX = if (centerX.isFinite()) centerX.coerceIn(-1.5f, 2.5f) else Clip.DEFAULT_OVERLAY_CENTER_X
            val clampedY = if (centerY.isFinite()) centerY.coerceIn(-1.5f, 2.5f) else Clip.DEFAULT_OVERLAY_CENTER_Y
            val clampedWidth = if (widthFraction.isFinite()) widthFraction.coerceIn(Clip.MIN_OVERLAY_WIDTH_FRACTION, maxDim) else Clip.DEFAULT_OVERLAY_WIDTH_FRACTION
            val nextHeight = when {
                heightFraction == null -> clip.overlayHeightFraction
                !heightFraction.isFinite() || heightFraction <= 0.001f -> 0f
                else -> heightFraction.coerceIn(Clip.MIN_OVERLAY_WIDTH_FRACTION, maxDim)
            }
            val nextRotation = rotationDegrees?.let { ((it % 360) + 360) % 360 } ?: clip.rotationDegrees
            if (clip.overlayCenterX == clampedX && clip.overlayCenterY == clampedY && clip.overlayWidthFraction == clampedWidth && clip.overlayHeightFraction == nextHeight && clip.rotationDegrees == nextRotation) return@modifyClipTrack null
            val baseX = if (clip.overlayCenterX.isFinite()) clip.overlayCenterX else Clip.DEFAULT_OVERLAY_CENTER_X
            val baseY = if (clip.overlayCenterY.isFinite()) clip.overlayCenterY else Clip.DEFAULT_OVERLAY_CENTER_Y
            val dx = clampedX - baseX
            val dy = clampedY - baseY
            val shiftedKeyframes = if (clip.keyframes.isNotEmpty() && (dx != 0f || dy != 0f)) {
                clip.keyframes.map { kf ->
                    val kx = if (kf.centerX.isFinite()) kf.centerX else baseX
                    val ky = if (kf.centerY.isFinite()) kf.centerY else baseY
                    kf.copy(centerX = (kx + dx).coerceIn(0f, 1f), centerY = (ky + dy).coerceIn(0f, 1f))
                }
            } else clip.keyframes
            clips.toMutableList().apply {
                set(
                    clipIndex,
                    clip.copy(
                        overlayCenterX = clampedX,
                        overlayCenterY = clampedY,
                        overlayWidthFraction = clampedWidth,
                        overlayHeightFraction = nextHeight,
                        rotationDegrees = nextRotation,
                        keyframes = shiftedKeyframes,
                    ),
                )
            }
        }
    }

    fun updateTiming(project: Project, clipId: String, startTimeMs: Long, durationMs: Long): Project {
        val totalVideoMs = videoDurationMs(project)
        val existingClip = project.tracks
            .asSequence()
            .filter { it.type == TrackType.OVERLAY }
            .flatMap { it.clips.asSequence() }
            .firstOrNull { it.id == clipId }
        val allowFreeExtend = existingClip == null || !existingClip.isVideo || existingClip.loopEnabled
        if (!allowFreeExtend && totalVideoMs < TimelineSanitizer.MIN_CLIP_DURATION_MS) return project
        val (clampedStartMs, clampedDurationMs) = if (allowFreeExtend) {
            startTimeMs.coerceAtLeast(0L) to durationMs.coerceIn(TimelineSanitizer.MIN_CLIP_DURATION_MS, MAX_LOOP_DURATION_MS)
        } else {
            val safeStart = startTimeMs.coerceAtLeast(0L)
            val safeDur = durationMs.coerceIn(TimelineSanitizer.MIN_CLIP_DURATION_MS, MAX_LOOP_DURATION_MS)
            safeStart to safeDur
        }
        return TrackMutations.modifyClipTrack(project, clipId, requiredTrackType = TrackType.OVERLAY) { clips, clipIndex ->
            val clip = clips[clipIndex]
            if (clip.startTimeMs == clampedStartMs && clip.durationMs == clampedDurationMs) return@modifyClipTrack null
            val updated = if (clip.isVideo && !clip.loopEnabled) {
                val trimStart = TimelineSanitizer.effectiveTrimStartMs(clip)
                val maxSource = TimelineSanitizer.effectiveSourceDurationMs(clip)
                val speed = TimelineSanitizer.effectiveSpeed(clip)
                val desiredSpan = (clampedDurationMs.toDouble() * speed.toDouble()).toLong().coerceAtLeast(TimelineSanitizer.MIN_CLIP_DURATION_MS)
                val rawTrimEnd = TimelineSanitizer.saturatingAdd(trimStart, desiredSpan)
                val nextTrimEnd = if (maxSource > trimStart) {
                    rawTrimEnd.coerceAtMost(maxSource)
                } else {
                    rawTrimEnd
                }
                val actualDuration = TimelineSanitizer.scaledDurationMs(nextTrimEnd - trimStart, speed)
                clip.copy(startTimeMs = clampedStartMs, durationMs = actualDuration, trimEndMs = nextTrimEnd)
            } else if (!clip.isVideo) {
                clip.copy(
                    startTimeMs = clampedStartMs,
                    durationMs = clampedDurationMs,
                    trimStartMs = 0L,
                    trimEndMs = clampedDurationMs,
                    sourceDurationMs = maxOf(clip.sourceDurationMs, clampedDurationMs),
                )
            } else {
                clip.copy(startTimeMs = clampedStartMs, durationMs = clampedDurationMs)
            }
            clips.toMutableList().apply { set(clipIndex, updated) }
        }
    }

    private const val MAX_LOOP_DURATION_MS: Long = 3_600_000L

    fun updateStyle(project: Project, clipId: String, style: OverlayVisualStyle): Project =
        TrackMutations.modifyClipTrack(project, clipId, requiredTrackType = TrackType.OVERLAY) { clips, clipIndex ->
            val clip = clips[clipIndex]
            val sanitized = style.sanitized()
            val normalized: OverlayVisualStyle? = if (sanitized.isIdentity) null else sanitized
            if (clip.overlayStyle == normalized) return@modifyClipTrack null
            clips.toMutableList().apply { set(clipIndex, clip.copy(overlayStyle = normalized)) }
        }

    fun setChromaKey(project: Project, clipId: String, config: ChromaKeyConfig): Project =
        TrackMutations.modifyClipTrack(project, clipId, requiredTrackType = TrackType.OVERLAY) { clips, index ->
            val clip = clips[index]
            val clean = config.sanitized()
            if (clip.chromaKey == clean) return@modifyClipTrack null
            clips.toMutableList().apply { set(index, clip.copy(chromaKey = clean)) }
        }

    fun setPipSpeed(project: Project, clipId: String, speed: Float): Project {
        val safeSpeed = TimelineSanitizer.sanitizeSpeed(speed)
        return TrackMutations.modifyClipTrack(project, clipId, requiredTrackType = TrackType.OVERLAY) { clips, index ->
            val clip = clips[index]
            if (!clip.isVideo) return@modifyClipTrack null
            val sourceSpanMs = TimelineSanitizer.effectiveSourceSpanMs(clip)
            val newDurationMs = SpeedRampEvaluator.scaledDurationMs(sourceSpanMs, safeSpeed, SpeedRampPreset.NONE)
            if (clip.playbackSpeed == safeSpeed && clip.durationMs == newDurationMs && clip.speedRamp == SpeedRampPreset.NONE) return@modifyClipTrack null
            clips.toMutableList().apply { set(index, clip.copy(playbackSpeed = safeSpeed, durationMs = newDurationMs, speedRamp = SpeedRampPreset.NONE)) }
        }
    }

    fun togglePipMute(project: Project, clipId: String): Project = VideoAudioSharedMute.toggleOverlayClipMute(project, clipId)

    fun duplicateClip(project: Project, clipId: String, newClipId: String): Project {
        if (newClipId.isBlank() || newClipId == clipId) return project
        if (project.tracks.any { track -> track.clips.any { it.id == newClipId } }) return project
        return TrackMutations.modifyClipTrack(project, clipId, requiredTrackType = TrackType.OVERLAY) { clips, clipIndex ->
            val duplicate = clips[clipIndex].copy(id = newClipId)
            buildList(clips.size + 1) {
                clips.forEachIndexed { index, existing -> add(existing); if (index == clipIndex) add(duplicate) }
            }
        }
    }

    fun removeClip(project: Project, clipId: String): Project =
        TrackMutations.modifyClipTrack(project, clipId, requiredTrackType = TrackType.OVERLAY) { clips, clipIndex ->
            clips.toMutableList().apply { removeAt(clipIndex) }
        }

    private fun videoDurationMs(project: Project): Long {
        var total = 0L
        for (clip in project.videoClips()) total = TimelineSanitizer.saturatingAdd(total, TimelineSanitizer.effectiveDurationMs(clip))
        return total
    }
}
