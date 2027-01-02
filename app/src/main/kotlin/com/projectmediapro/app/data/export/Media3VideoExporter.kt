package com.projectmediapro.app.data.export

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.audio.SpeedChangingAudioProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Crop
import androidx.media3.effect.DebugTraceUtil
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.effect.TextureOverlay
import com.google.common.collect.ImmutableList
import com.projectmediapro.core.model.CanvasBackground
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.projectmediapro.app.data.media.ProjectMediaStorage
import com.projectmediapro.app.editor.EditorPlaybackMapper
import com.projectmediapro.app.editor.resolveActivePlaybackSpeed
import com.projectmediapro.app.playback.CaptionFrameSource
import com.projectmediapro.app.playback.LiveAudioEnhanceProcessor
import com.projectmediapro.app.playback.effects.BeatFxSnapshot
import com.projectmediapro.app.playback.effects.ColorGradeParams
import com.projectmediapro.app.playback.effects.LiveColorGradeGlEffect
import com.projectmediapro.app.playback.effects.MorphCutClipSpan
import com.projectmediapro.app.playback.effects.MorphCutGlEffect
import com.projectmediapro.app.playback.effects.MorphCutMath
import com.projectmediapro.app.playback.DeviceMemoryBudget
import com.projectmediapro.app.playback.effects.CornerPinGlEffect
import com.projectmediapro.app.playback.effects.CornerPinParams
import com.projectmediapro.app.playback.effects.CubeLutGlEffect
import com.projectmediapro.app.playback.effects.CubeLutParams
import com.projectmediapro.app.playback.effects.GlowGlEffect
import com.projectmediapro.app.playback.effects.GlowParams
import com.projectmediapro.app.playback.effects.RainGlassGlEffect
import com.projectmediapro.app.playback.effects.RainGlassParams
import com.projectmediapro.app.playback.effects.AutoCutoutGlEffect
import com.projectmediapro.app.playback.effects.AutoCutoutParams
import com.projectmediapro.app.playback.effects.DepthBlurGlEffect
import com.projectmediapro.app.playback.effects.DepthBlurParams
import com.projectmediapro.app.playback.effects.FaceBlurGlEffect
import com.projectmediapro.app.playback.effects.FaceBlurParams
import com.projectmediapro.app.playback.effects.LayerStyleGlEffect
import com.projectmediapro.app.playback.effects.LayerStyleParams
import com.projectmediapro.app.playback.effects.ShapeMaskGlEffect
import com.projectmediapro.app.playback.effects.ShapeMaskParams
import com.projectmediapro.app.playback.effects.TrackMatteGlEffect
import com.projectmediapro.app.playback.effects.TrackMatteParams
import com.projectmediapro.core.model.AudioDuckingEnvelope
import com.projectmediapro.core.model.BeatEffectKind
import com.projectmediapro.core.model.SpeechWindowMs
import com.projectmediapro.core.model.Clip
import com.projectmediapro.core.model.Project
import com.projectmediapro.core.model.SpeedRampEvaluator
import com.projectmediapro.core.model.SpeedRampPreset
import com.projectmediapro.core.model.TimelineSanitizer
import com.projectmediapro.core.model.TrackType
import com.projectmediapro.core.model.tracksOf
import com.projectmediapro.core.model.overlayClips
import com.projectmediapro.core.model.videoClips
import com.projectmediapro.feature.captions.CaptionCanvasRenderer
import com.projectmediapro.feature.captions.CaptionDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Media3 1.4.1 [Transformer] WYSIWYG exporter.
 *
 * All Media3 1.4.1 invariants verified:
 * - Uses `LiveAudioEnhanceProcessor.update(...)` for 4x boost + soft-knee limiter + EQ + sweep.
 * - Uses `Effects.createExperimentalSpeedChangingEffect(speedProvider)` for video & audio speed.
 * - Preserves positioned multi-lane audio offsets & gaps using a temporary silent PCM WAV file
 *   (Media3 1.4.1 predates 1.5.0's `addGap`) and spills overlapping clips into parallel sequences.
 * - Skips muted audio clips instead of setting both `removeVideo = true` and `removeAudio = true`.
 * - Rebuilds a fresh [Composition] on HEVC -> H.264 graceful fallback so no stateful processors
 *   or GL effects are ever reused across runs.
 * - Probes first video clip's source dimensions so `CanvasAspect.ORIGINAL` preserves portrait 9:16.
 * - Burns all 31 kinetic caption templates frame-for-frame via an isolated [CaptionCanvasRenderer]
 *   instance passed into [ExportOverlayCompositor].
 */
@androidx.annotation.OptIn(UnstableApi::class)
class Media3VideoExporter(
    context: Context,
) : VideoExporter {

    private val appContext = context.applicationContext

    @Volatile
    private var latestDiagnosticLog: ExportDiagnosticLog? = null

    @Volatile
    private var latestStatus: String? = null

    override fun currentExportLogSnapshot(): String? = latestDiagnosticLog?.render()

    override fun currentExportStatus(): String? = latestStatus

    override suspend fun export(
        project: Project,
        mediaStorage: ProjectMediaStorage,
        outputFile: File,
        captionDocument: CaptionDocument?,
        onProgress: (Int) -> Unit,
    ) {
        val log = ExportDiagnosticLog()
        latestDiagnosticLog = log
        latestStatus = "Preparing export…"
        log.add("INIT", "Device=${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}) SDK=${Build.VERSION.SDK_INT} HW=${Build.HARDWARE}")
        log.add(
            "PROJECT",
            "title='${project.title}' videoClips=${project.videoClips().size} audioTracks=${project.tracksOf(TrackType.AUDIO).sumOf { it.clips.size }} overlays=${project.overlayClips().size} texts=${project.tracksOf(TrackType.TEXT).sumOf { it.clips.size }} captions=${captionDocument?.lines?.size ?: 0} aspect=${project.canvasAspect} bg=${project.canvasBackground} req=${project.exportQuality}/${project.exportFrameRate}/${project.exportCodec}/${project.exportBitrate}",
        )
        logSourceClipDiagnostics(project, mediaStorage, log)

        val (srcW, srcH) = probeFirstVideoDimensions(project, mediaStorage)
        val rawSpec = ExportResolutionPlanner.plan(project, srcW, srcH)
        // Always 16-align output dimensions right on Pass 1 so non-macroblock-aligned screen
        // recordings (e.g. 1570x720 -> 1568x720) never trigger OEM hardware codec stride stalls.
        val spec = rawSpec.copy(
            width = alignTo16(rawSpec.width),
            height = alignTo16(rawSpec.height),
        )
        log.add(
            "PLAN",
            "probed=${srcW}x${srcH} planned=${rawSpec.width}x${rawSpec.height} aligned16=${spec.width}x${spec.height} fps=${spec.frameRate} enforceFps=${spec.enforceFrameRate} bitrate=${spec.videoBitrateBps} primaryMime=${spec.primaryVideoMimeType} fallbackMime=${spec.fallbackVideoMimeType}",
        )

        val silentGapFile = File(outputFile.parentFile ?: appContext.cacheDir, "silence_gap_${System.nanoTime()}.wav")

        data class ExportAttempt(
            val label: String,
            val spec: ExportSpec,
            val videoMimeType: String,
            val useDefaultEncoderSettings: Boolean,
            val simplifyHeavyEffects: Boolean,
            val forceAudioTrackOverride: Boolean,
        )

        val pass2Spec = spec.copy(
            width = alignTo16(spec.width),
            height = alignTo16(spec.height),
            enforceFrameRate = false,
            videoBitrateBps = spec.videoBitrateBps.coerceAtMost(4_000_000),
            primaryVideoMimeType = spec.fallbackVideoMimeType,
        )
        val (safeW, safeH) = scaleToShortEdge16(pass2Spec.width, pass2Spec.height, 540)
        val pass3Spec = pass2Spec.copy(
            width = safeW,
            height = safeH,
            enforceFrameRate = false,
            videoBitrateBps = pass2Spec.videoBitrateBps.coerceAtMost(2_500_000),
        )

        val attempts = listOf(
            ExportAttempt(
                label = "Pass 1/3 · ${spec.width}x${spec.height} ${shortMime(spec.primaryVideoMimeType)}",
                spec = spec,
                videoMimeType = spec.primaryVideoMimeType,
                useDefaultEncoderSettings = false,
                simplifyHeavyEffects = false,
                forceAudioTrackOverride = false,
            ),
            ExportAttempt(
                label = "Pass 2/3 · Safe ${pass2Spec.width}x${pass2Spec.height} H.264",
                spec = pass2Spec,
                videoMimeType = pass2Spec.fallbackVideoMimeType,
                useDefaultEncoderSettings = true,
                simplifyHeavyEffects = false,
                forceAudioTrackOverride = true,
            ),
            ExportAttempt(
                label = "Pass 3/3 · Compatibility ${pass3Spec.width}x${pass3Spec.height} H.264",
                spec = pass3Spec,
                videoMimeType = pass3Spec.fallbackVideoMimeType,
                useDefaultEncoderSettings = true,
                simplifyHeavyEffects = true,
                forceAudioTrackOverride = true,
            ),
        )

        var lastError: Throwable? = null
        try {
            for ((index, attempt) in attempts.withIndex()) {
                latestStatus = if (index == 0) attempt.label else "Recovering (${attempt.label})"
                log.add(
                    "PASS_START",
                    "${attempt.label} | ${attempt.spec.width}x${attempt.spec.height} mime=${attempt.videoMimeType} bitrate=${attempt.spec.videoBitrateBps} enforceFps=${attempt.spec.enforceFrameRate} defaultEnc=${attempt.useDefaultEncoderSettings} simpleFx=${attempt.simplifyHeavyEffects} forceAudio=${attempt.forceAudioTrackOverride} muxerTimeoutMs=$MAX_MUXER_DELAY_MS stallTimeoutMs=$STALL_TIMEOUT_MS",
                )
                runCatching { if (outputFile.exists()) outputFile.delete() }
                if (index > 0) {
                    onProgress(0)
                }
                var activeCompositor: ExportOverlayCompositor? = null
                try {
                    val (composition, compositor) = buildComposition(
                        project = project,
                        mediaStorage = mediaStorage,
                        spec = attempt.spec,
                        silentGapFile = silentGapFile,
                        captionDocument = captionDocument,
                        simplifyHeavyEffects = attempt.simplifyHeavyEffects,
                        forceAudioTrackOverride = attempt.forceAudioTrackOverride,
                        log = log,
                    )
                    activeCompositor = compositor
                    runTransformer(
                        composition = composition,
                        outputFile = outputFile,
                        spec = attempt.spec,
                        videoMimeType = attempt.videoMimeType,
                        onProgress = onProgress,
                        useDefaultEncoderSettings = attempt.useDefaultEncoderSettings,
                        maxDelayBetweenMuxerSamplesMs = MAX_MUXER_DELAY_MS,
                        passLabel = attempt.label,
                        log = log,
                    )
                    log.add("PASS_OK", "${attempt.label} succeeded. outputBytes=${outputFile.length()}")
                    latestStatus = null
                    return
                } catch (cancelled: CancellationException) {
                    log.add("CANCELLED", "Export cancelled by user during ${attempt.label}")
                    withContext(NonCancellable + Dispatchers.Main) {
                        kotlinx.coroutines.yield()
                    }
                    runCatching { if (outputFile.exists()) outputFile.delete() }
                    latestStatus = null
                    throw cancelled
                } catch (err: VideoExportException) {
                    runCatching { if (outputFile.exists()) outputFile.delete() }
                    log.add("PASS_FAIL", "${attempt.label} failed: reason=${err.reason} msg=${err.message}")
                    lastError = err
                    if (err.reason == VideoExportException.Reason.NO_SPACE) {
                        throw VideoExportException(
                            reason = err.reason,
                            message = err.message,
                            cause = err.cause ?: err,
                            diagnosticLog = log.render(),
                        )
                    }
                } catch (err: Throwable) {
                    runCatching { if (outputFile.exists()) outputFile.delete() }
                    log.add("PASS_FAIL", "${attempt.label} unexpected ${err.javaClass.simpleName}: ${err.message}")
                    lastError = err
                    if (isNoSpaceError(err)) {
                        throw VideoExportException(
                            reason = VideoExportException.Reason.NO_SPACE,
                            message = err.message,
                            cause = err,
                            diagnosticLog = log.render(),
                        )
                    }
                } finally {
                    activeCompositor?.releaseHostResources()
                }
            }

            latestStatus = null
            val finalErr = lastError
            log.add("EXPORT_ABORT", "All ${attempts.size} export passes failed. lastError=${finalErr?.message}")
            if (finalErr is VideoExportException) {
                throw VideoExportException(
                    reason = finalErr.reason,
                    message = finalErr.message,
                    cause = finalErr.cause ?: finalErr,
                    diagnosticLog = log.render(),
                )
            }
            throw VideoExportException(
                reason = VideoExportException.Reason.FAILED,
                message = finalErr?.message ?: "All export passes failed.",
                cause = finalErr,
                diagnosticLog = log.render(),
            )
        } finally {
            latestStatus = null
            runCatching { if (silentGapFile.exists()) silentGapFile.delete() }
        }
    }

    private fun buildComposition(
        project: Project,
        mediaStorage: ProjectMediaStorage,
        spec: ExportSpec,
        silentGapFile: File,
        captionDocument: CaptionDocument?,
        simplifyHeavyEffects: Boolean = false,
        forceAudioTrackOverride: Boolean = false,
        log: ExportDiagnosticLog? = null,
    ): Pair<Composition, ExportOverlayCompositor?> {
        val captionOffsetUs = captionDocument?.globalOffsetUs ?: 0L
        val speechWindows = AudioDuckingEnvelope.mergeWindows(
            captionDocument?.lines
                ?.filter { it.endTimeUs > it.startTimeUs }
                ?.mapNotNull { line ->
                    val startMs = ((line.startTimeUs + captionOffsetUs) / 1_000L).coerceAtLeast(0L)
                    val endMs = ((line.endTimeUs + captionOffsetUs) / 1_000L).coerceAtLeast(0L)
                    if (endMs > startMs) SpeechWindowMs(startMs = startMs, endMs = endMs) else null
                }
                .orEmpty(),
        )
        val duckGainAtTimelineMs: ((Long) -> Float)? = if (speechWindows.isNotEmpty()) {
            { timelineMs -> AudioDuckingEnvelope.gainAt(timelineMs, speechWindows).toFloat().coerceIn(0f, 1f) }
        } else {
            null
        }
        val hasBeatFx = project.beatMarkers.isNotEmpty() &&
            (project.soundReactiveEnabled || project.beatMarkers.any { it.effect != BeatEffectKind.NONE })

        val resolvedVideoEntries = mutableListOf<Triple<Clip, Uri, Long>>()
        val exportSpans = mutableListOf<MorphCutClipSpan>()
        var spanCursorMs = 0L
        for (clip in project.videoClips()) {
            val uri = resolvePlayableUri(mediaStorage, clip.mediaUri)
                ?: throw VideoExportException(
                    reason = VideoExportException.Reason.FAILED,
                    message = "Missing video or image file for clip ${clip.id}.",
                )
            val clipDurMs = TimelineSanitizer.effectiveDurationMs(clip)
            if (clipDurMs <= 0L) continue
            resolvedVideoEntries.add(Triple(clip, uri, clipDurMs))
            exportSpans.add(MorphCutClipSpan(clip.id, spanCursorMs, clipDurMs, clip.visualEffects))
            spanCursorMs += clipDurMs
        }
        val morphCutWindows = MorphCutMath.buildExportWindows(exportSpans)
        val hasAnyCornerPin = resolvedVideoEntries.any { it.first.visualEffects?.hasCornerPin == true }
        val hasAnyAutoCutout = resolvedVideoEntries.any { it.first.visualEffects?.hasAutoCutout == true }
        val hasAnyDepthBlur = resolvedVideoEntries.any { it.first.visualEffects?.hasDepthBlur == true }
        val hasAnyFaceBlur = resolvedVideoEntries.any { it.first.visualEffects?.hasActiveFaceBlur == true }
        val hasAnyMask = resolvedVideoEntries.any { it.first.hasActiveMask }
        val hasAnyTrackMatte = resolvedVideoEntries.any { it.first.visualEffects?.hasTrackMatte == true }
        val hasAnyLayerStyle = resolvedVideoEntries.any { it.first.visualEffects?.hasLayerStyle == true }
        val hasCompositionCanvasBg =
            (hasAnyMask || hasAnyCornerPin || hasAnyAutoCutout || hasAnyTrackMatte || hasAnyLayerStyle) &&
                project.canvasBackground != CanvasBackground.BLACK

        if (resolvedVideoEntries.isEmpty()) {
            throw VideoExportException(
                reason = VideoExportException.Reason.FAILED,
                message = "No playable video or image clips to export.",
            )
        }
        val exportVideoIntervals = mutableListOf<Triple<Long, Long, Clip>>()
        run {
            var intervalCursorMs = 0L
            for ((clip, _, clipDurMs) in resolvedVideoEntries) {
                exportVideoIntervals.add(Triple(intervalCursorMs, intervalCursorMs + clipDurMs, clip))
                intervalCursorMs += clipDurMs
            }
        }
        val memoryBudget = DeviceMemoryBudget.resolve(appContext)
        val hasOverlays = ExportOverlayCompositor.hasOverlayContent(project, captionDocument)
        val hasAnyLut = exportVideoIntervals.any { it.third.visualEffects?.hasCustomLut == true }
        val hasAnyRain = exportVideoIntervals.any { it.third.visualEffects?.rainGlass?.enabled == true }
        val hasAnyFxLayers = com.projectmediapro.core.model.FloraFxRuntime.hasAnyFxLayer(project)
        val hasAnyGlow = exportVideoIntervals.any { it.third.visualEffects?.hasGlow == true } ||
            project.overlayClips().any { it.isFxLayer && it.visualEffects?.hasGlow == true }
        val hasAnyFxRain = project.overlayClips().any { it.isFxLayer && it.visualEffects?.hasRainGlass == true }
        // hasAnyCornerPin and hasAnyMask hoisted above per-clip build so deferCanvasBgToComposition matches composition level.
        val hasAnyPanZoom = exportVideoIntervals.any { it.third.panZoom?.sanitized()?.isIdentity == false }
        val hasGlVideoEffects = hasBeatFx || hasAnyFxLayers || hasAnyPanZoom || hasAnyLut || hasAnyDepthBlur || hasAnyFaceBlur || hasAnyRain || hasAnyFxRain || hasAnyGlow || hasAnyCornerPin || hasAnyAutoCutout || hasAnyMask || hasAnyTrackMatte || hasAnyLayerStyle || project.videoClips().any { clip ->
            clip.visualEffects?.hasFades == true ||
                clip.hasActiveAnimation ||
                !EditorPlaybackMapper.toColorGradeParams(clip.visualEffects).isIdentity
        }

        val sharedVideoEffects = mutableListOf<Effect>()
        if (morphCutWindows.isNotEmpty()) {
            sharedVideoEffects.add(
                MorphCutGlEffect(
                    exportWindows = morphCutWindows,
                    maxWorkingDimension = minOf(maxOf(spec.width, spec.height), memoryBudget.maxWorkingDimension),
                ),
            )
        }
        // Composition-level ColorGrade, LUT, Rain, Glow, CornerPin, and ShapeMask avoid Media3 1.4.1 multi-item per-clip GlEffect drops.
        val hasAnyColorGrade = hasBeatFx || hasAnyFxLayers || hasAnyPanZoom || exportVideoIntervals.any { (_, _, clip) ->
            clip.visualEffects?.hasGradeTransitions == true ||
                clip.hasActiveAnimation ||
                !EditorPlaybackMapper.toColorGradeParams(clip.visualEffects).isIdentity
        }
        val pzSummary = exportVideoIntervals.joinToString("; ") { (s, e, c) ->
            val pz = c.panZoom?.sanitized()
            if (pz == null) "${c.id}[$s..$e]=null"
            else "${c.id}[$s..$e]=s:${pz.startScale}->${pz.endScale},x:${pz.startOffsetX}->${pz.endOffsetX},y:${pz.startOffsetY}->${pz.endOffsetY},lnk:${pz.linked},id:${pz.isIdentity}"
        }
        com.projectmediapro.app.diagnostics.FloraAppLogger.logInfo(
            "Export",
            "buildComp ${spec.width}x${spec.height} hasPanZoom=$hasAnyPanZoom hasGrade=$hasAnyColorGrade hasFx=$hasAnyFxLayers hasMask=$hasAnyMask hasOverlays=$hasOverlays | $pzSummary",
        )
        if (hasAnyColorGrade) {
            val gradeIntervals = exportVideoIntervals.toList()
            val loggedFirstGradeFrame = AtomicBoolean(false)
            val beatProvider: ((Long) -> BeatFxSnapshot)? = if (hasBeatFx) {
                { ptsUs ->
                    EditorPlaybackMapper.evaluateBeatFx(project, (ptsUs / 1_000L).coerceAtLeast(0L))
                }
            } else {
                null
            }
            val gradeProvider: (Long) -> ColorGradeParams = { ptsUs ->
                val timelineMs = (ptsUs / 1_000L).coerceAtLeast(0L)
                val activeFx = if (hasAnyFxLayers) {
                    com.projectmediapro.core.model.FloraFxRuntime.activeFxAt(project, timelineMs)
                } else {
                    null
                }
                val fxRegion = if (activeFx != null) {
                    com.projectmediapro.core.model.FloraFxRuntime.activeFxRegionAt(project, timelineMs)
                } else {
                    com.projectmediapro.core.model.FloraFxRegion.FULL_FRAME
                }
                val match = gradeIntervals.firstOrNull { (start, end, _) -> timelineMs in start until end }
                    ?: gradeIntervals.lastOrNull { (start, _, _) -> timelineMs >= start }
                    ?: gradeIntervals.firstOrNull()
                val baseParams = if (match == null) {
                    EditorPlaybackMapper.toColorGradeParams(activeFx)
                } else {
                    val (startMs, endMs, clip) = match
                    val durMs = (endMs - startMs).coerceAtLeast(1L)
                    val posInClipMs = (timelineMs - startMs).coerceIn(0L, durMs)
                    val mergedFx = if (activeFx != null) {
                        com.projectmediapro.core.model.FloraFxRuntime.mergeVisualEffects(clip.visualEffects, activeFx)
                    } else {
                        clip.visualEffects
                    }
                    val graded = EditorPlaybackMapper.toColorGradeParamsAt(mergedFx, posInClipMs, durMs, clip.animation)
                    val pzCfg = clip.panZoom?.sanitized()?.takeUnless { it.isIdentity }
                    if (pzCfg != null) {
                        val progress = (posInClipMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                        val pz = pzCfg.evaluateAt(progress)
                        graded.copy(
                            transitionScale = (graded.transitionScale * pz.scale).coerceIn(0.25f, 4.0f),
                            transitionOffsetX = (graded.transitionOffsetX + pz.offsetXFraction).coerceIn(-1f, 1f),
                            transitionOffsetY = (graded.transitionOffsetY - pz.offsetYFraction).coerceIn(-1f, 1f),
                        )
                    } else {
                        graded
                    }
                }
                val finalParams = if (activeFx != null && !fxRegion.isFullFrame) {
                    baseParams.copy(
                        fxRegionLeft = fxRegion.left,
                        fxRegionTop = fxRegion.top,
                        fxRegionRight = fxRegion.right,
                        fxRegionBottom = fxRegion.bottom,
                    )
                } else {
                    baseParams
                }
                if (loggedFirstGradeFrame.compareAndSet(false, true)) {
                    com.projectmediapro.app.diagnostics.FloraAppLogger.logInfo(
                        "Export",
                        "gradeFirstFrame ptsUs=$ptsUs tMs=$timelineMs scale=${finalParams.transitionScale} off=(${finalParams.transitionOffsetX},${finalParams.transitionOffsetY}) fxReg=(${finalParams.fxRegionLeft},${finalParams.fxRegionTop},${finalParams.fxRegionRight},${finalParams.fxRegionBottom})",
                    )
                }
                finalParams
            }
            sharedVideoEffects.add(
                LiveColorGradeGlEffect(
                    beatFxProvider = beatProvider,
                    paramsProvider = gradeProvider,
                ),
            )
        }
        if (!simplifyHeavyEffects && hasAnyLut) {
            val lutIntervals = exportVideoIntervals.map { (start, end, clip) ->
                Triple(start, end, EditorPlaybackMapper.toCubeLutParams(clip.visualEffects?.customLut))
            }
            sharedVideoEffects.add(
                CubeLutGlEffect(
                    context = appContext,
                    paramsProvider = { ptsUs ->
                        resolveIntervalParam(lutIntervals, ptsUs / 1_000L, CubeLutParams.DISABLED)
                    },
                    loadSynchronously = true,
                ),
            )
        }
        if (!simplifyHeavyEffects && hasAnyDepthBlur) {
            val depthBlurIntervals = exportVideoIntervals.map { (start, end, clip) ->
                Triple(start, end, DepthBlurParams.fromConfig(clip.visualEffects?.depthBlur))
            }
            sharedVideoEffects.add(
                DepthBlurGlEffect(
                    paramsProvider = { ptsUs ->
                        resolveIntervalParam(depthBlurIntervals, ptsUs / 1_000L, DepthBlurParams.DISABLED)
                    },
                    runSynchronously = true,
                ),
            )
        }
        if (!simplifyHeavyEffects && hasAnyFaceBlur) {
            val faceBlurIntervals = exportVideoIntervals.map { (start, end, clip) ->
                Triple(start, end, FaceBlurParams.fromConfig(clip.visualEffects?.faceTrack, clipStartMs = start))
            }
            sharedVideoEffects.add(
                FaceBlurGlEffect(
                    paramsProvider = { ptsUs ->
                        resolveIntervalParam(faceBlurIntervals, ptsUs / 1_000L, FaceBlurParams.DISABLED)
                    },
                ),
            )
        }
        if (!simplifyHeavyEffects && (hasAnyRain || hasAnyFxRain)) {
            val rainIntervals = exportVideoIntervals.map { (start, end, clip) ->
                Triple(start, end, EditorPlaybackMapper.toRainGlassParams(clip.visualEffects?.rainGlass))
            }
            sharedVideoEffects.add(
                RainGlassGlEffect(
                    paramsProvider = { ptsUs ->
                        val tMs = ptsUs / 1_000L
                        val fxRain = if (hasAnyFxRain) {
                            com.projectmediapro.core.model.FloraFxRuntime.activeFxAt(project, tMs)?.rainGlass
                                ?.let(EditorPlaybackMapper::toRainGlassParams)
                        } else {
                            null
                        }
                        if (fxRain?.enabled == true) fxRain
                        else resolveIntervalParam(rainIntervals, tMs, RainGlassParams(enabled = false))
                    },
                ),
            )
        }
        if (!simplifyHeavyEffects && hasAnyGlow) {
            val glowIntervals = exportVideoIntervals.map { (start, end, clip) ->
                Triple(start, end, EditorPlaybackMapper.toGlowParams(clip.visualEffects?.glow))
            }
            sharedVideoEffects.add(
                GlowGlEffect(
                    paramsProvider = { ptsUs ->
                        val tMs = ptsUs / 1_000L
                        val fxGlow = if (hasAnyFxLayers) {
                            com.projectmediapro.core.model.FloraFxRuntime.activeFxAt(project, tMs)?.glow
                                ?.let(EditorPlaybackMapper::toGlowParams)
                        } else {
                            null
                        }
                        if (fxGlow?.isActive == true) fxGlow
                        else resolveIntervalParam(glowIntervals, tMs, GlowParams.DISABLED)
                    },
                ),
            )
        }
        if (hasAnyCornerPin) {
            val cornerPinIntervals = exportVideoIntervals.map { (start, end, clip) ->
                Triple(start, end, CornerPinParams.fromConfig(clip.visualEffects?.cornerPin))
            }
            sharedVideoEffects.add(
                CornerPinGlEffect(
                    paramsProvider = { ptsUs ->
                        resolveIntervalParam(cornerPinIntervals, ptsUs / 1_000L, CornerPinParams.DISABLED)
                    },
                ),
            )
        }
        if (hasAnyAutoCutout) {
            val autoCutoutIntervals = exportVideoIntervals.map { (start, end, clip) ->
                val cfg = clip.visualEffects?.autoCutout
                val frozenFile = cfg?.frozenMatteUri?.let { mediaStorage.resolve(it) }
                Triple(
                    start,
                    end,
                    AutoCutoutParams.fromConfig(
                        config = cfg,
                        frozenMattePath = frozenFile?.absolutePath,
                        frozenMatteStamp = ((cfg?.frozenMatteRevision ?: 0L) shl 20) xor (frozenFile?.lastModified() ?: 0L),
                    ),
                )
            }
            sharedVideoEffects.add(
                AutoCutoutGlEffect(
                    paramsProvider = { ptsUs ->
                        resolveIntervalParam(autoCutoutIntervals, ptsUs / 1_000L, AutoCutoutParams.DISABLED)
                    },
                    runSynchronously = true,
                ),
            )
        }
        if (hasAnyMask) {
            val maskIntervals = exportVideoIntervals.map { (start, end, clip) ->
                Triple(start, end, ShapeMaskParams.fromStack(clip.mask))
            }
            sharedVideoEffects.add(
                ShapeMaskGlEffect(
                    paramsProvider = { ptsUs ->
                        resolveIntervalParam(maskIntervals, ptsUs / 1_000L, ShapeMaskParams.DISABLED)
                    },
                ),
            )
        }
        if (hasAnyTrackMatte) {
            val matteIntervals = exportVideoIntervals.map { (start, end, clip) ->
                Triple(start, end, TrackMatteParams.fromConfig(clip.visualEffects?.trackMatte))
            }
            sharedVideoEffects.add(
                TrackMatteGlEffect(
                    paramsProvider = { ptsUs ->
                        resolveIntervalParam(matteIntervals, ptsUs / 1_000L, TrackMatteParams.DISABLED)
                    },
                ),
            )
        }
        if (hasAnyLayerStyle) {
            val layerStyleIntervals = exportVideoIntervals.map { (start, end, clip) ->
                Triple(start, end, LayerStyleParams.fromConfig(clip.visualEffects?.layerStyle))
            }
            sharedVideoEffects.add(
                LayerStyleGlEffect(
                    paramsProvider = { ptsUs ->
                        resolveIntervalParam(layerStyleIntervals, ptsUs / 1_000L, LayerStyleParams.DISABLED)
                    },
                ),
            )
        }
        if (hasCompositionCanvasBg) {
            sharedVideoEffects.add(
                CanvasBackgroundGlEffect(
                    targetWidth = spec.width,
                    targetHeight = spec.height,
                    background = project.canvasBackground,
                    customColorArgb = project.canvasBackgroundColorArgb,
                ),
            )
        }
        var activeCompositor: ExportOverlayCompositor? = null
        if (hasOverlays) {
            var exportRendererRef: CaptionCanvasRenderer? = null
            val exportCaptionSource = if (captionDocument != null) {
                val exportRenderer = CaptionCanvasRenderer(File(appContext.filesDir, "fonts")).apply {
                    updateSpeedResolver { posMs -> resolveActivePlaybackSpeed(project, posMs) }
                    updateDanceSettings(project.lyricDanceSettings)
                    updateBeatMarkers(project.beatMarkers)
                    updateDocument(captionDocument)
                }.also { exportRendererRef = it }
                CaptionFrameSource { canvas, w, h, posMs ->
                    val glow = EditorPlaybackMapper.evaluateBeatFx(project, posMs).reactiveGlow
                    exportRenderer.drawFrame(canvas, w, h, posMs, glow)
                }
            } else {
                null
            }
            val compositor = try {
                ExportOverlayCompositor(
                    project = project,
                    mediaStorage = mediaStorage,
                    widthPx = spec.width,
                    heightPx = spec.height,
                    context = appContext,
                    captionDocument = captionDocument,
                    captionFrameSource = exportCaptionSource,
                    onHostRelease = { exportRendererRef?.release() },
                    maxCompositorLongEdge = memoryBudget.compositorMaxLongEdge,
                )
            } catch (t: Throwable) {
                runCatching { exportRendererRef?.release() }
                throw t
            }
            activeCompositor = compositor
            sharedVideoEffects.add(OverlayEffect(ImmutableList.of<TextureOverlay>(compositor)))
        }

        val videoItems = mutableListOf<EditedMediaItem>()
        data class VideoAudioEntry(
            val clip: Clip,
            val mediaUri: Uri,
            val clipDurMs: Long,
            val timelineStartMs: Long,
            val clipHasAudio: Boolean,
            val morphIn: Boolean,
            val morphOut: Boolean,
        )
        val videoAudioEntries = mutableListOf<VideoAudioEntry>()
        var videoCursorMs = 0L
        var hasAudioLessVideoItem = false
        var hasAudioBearingVideoItem = false
        for (idx in resolvedVideoEntries.indices) {
            val (clip, mediaUri, clipDurMs) = resolvedVideoEntries[idx]
            val clipHasAudio = !clip.isStillImage && !clip.muted && hasAudioTrack(mediaUri)
            if (!clipHasAudio) {
                hasAudioLessVideoItem = true
            } else {
                hasAudioBearingVideoItem = true
            }
            val morphIn = idx > 0 && MorphCutMath.junctionDurationMs(exportSpans[idx - 1], exportSpans[idx]) > 0L
            val morphOut = idx + 1 < exportSpans.size && MorphCutMath.junctionDurationMs(exportSpans[idx], exportSpans[idx + 1]) > 0L
            // Always emit pure video-only items in Sequence 0 (removeAudio = true) and place
            // video-clip audio into its own decoupled Sequence 1 (removeVideo = true). This breaks
            // Media3's single-sequence VFR/ClippingConfiguration muxer deadlock (androidx/media#3357)
            // and eliminates cross-track SpeedChangingAudioProcessor <-> TimestampAdjustment stalls.
            videoItems.add(
                buildVideoEditedItem(
                    project = project,
                    clip = clip,
                    mediaUri = mediaUri,
                    spec = spec,
                    clipTimelineStartMs = videoCursorMs,
                    duckGainAtTimelineMs = duckGainAtTimelineMs,
                    clipHasAudio = false,
                    morphAudioSeamIn = morphIn,
                    morphAudioSeamOut = morphOut,
                    deferCanvasBgToComposition = hasCompositionCanvasBg,
                    sharedVideoEffects = sharedVideoEffects,
                ),
            )
            videoAudioEntries.add(
                VideoAudioEntry(
                    clip = clip,
                    mediaUri = mediaUri,
                    clipDurMs = clipDurMs,
                    timelineStartMs = videoCursorMs,
                    clipHasAudio = clipHasAudio,
                    morphIn = morphIn,
                    morphOut = morphOut,
                ),
            )
            videoCursorMs += clipDurMs
        }
        if (videoItems.isEmpty()) {
            throw VideoExportException(
                reason = VideoExportException.Reason.FAILED,
                message = "No playable video or image clips to export.",
            )
        }

        val sequences = mutableListOf<EditedMediaItemSequence>()
        sequences.add(EditedMediaItemSequence(videoItems))

        val totalVideoDurationMs = videoCursorMs.coerceAtLeast(1L)
        var silenceReady = false

        // Decoupled Sequence 1 for primary video-track audio (keeps exact timeline alignment via silent gaps).
        if (hasAudioBearingVideoItem) {
            val videoAudioItems = mutableListOf<EditedMediaItem>()
            for (entry in videoAudioEntries) {
                if (entry.clipHasAudio) {
                    videoAudioItems.add(
                        buildVideoTrackAudioEditedItem(
                            clip = entry.clip,
                            mediaUri = entry.mediaUri,
                            durMs = entry.clipDurMs,
                            clipTimelineStartMs = entry.timelineStartMs,
                            duckGainAtTimelineMs = duckGainAtTimelineMs,
                            morphAudioSeamIn = entry.morphIn,
                            morphAudioSeamOut = entry.morphOut,
                        ),
                    )
                } else {
                    if (!silenceReady) {
                        writeSilentWav(silentGapFile, SILENT_WAV_CHUNK_MS)
                        silenceReady = true
                    }
                    appendSilentGapItems(videoAudioItems, silentGapFile, entry.clipDurMs)
                }
            }
            if (videoAudioItems.isNotEmpty()) {
                sequences.add(EditedMediaItemSequence(videoAudioItems))
            }
        }

        // Positioned multi-lane audio sequences clamped to totalVideoDurationMs so audio never outruns video.
        for (audioTrack in project.tracksOf(TrackType.AUDIO)) {
            val activeClips = audioTrack.clips
                .filter { !it.muted }
                .sortedBy { it.startTimeMs }
            if (activeClips.isEmpty()) continue

            val laneItems = mutableListOf<EditedMediaItem>()
            var cursorMs = 0L

            for (clip in activeClips) {
                val mediaUri = resolvePlayableUri(mediaStorage, clip.mediaUri) ?: continue
                val startMs = clip.startTimeMs.coerceAtLeast(0L)
                if (startMs >= totalVideoDurationMs) continue
                val rawDurMs = TimelineSanitizer.effectiveDurationMs(clip)
                val maxAllowedDurMs = (totalVideoDurationMs - startMs).coerceAtLeast(0L)
                val durMs = rawDurMs.coerceAtMost(maxAllowedDurMs)
                if (durMs <= 0L) continue

                if (startMs < cursorMs) {
                    // Overlap on same track: spill into its own positioned sequence
                    if (!silenceReady) {
                        writeSilentWav(silentGapFile, SILENT_WAV_CHUNK_MS)
                        silenceReady = true
                    }
                    val spillItems = mutableListOf<EditedMediaItem>()
                    appendSilentGapItems(spillItems, silentGapFile, startMs)
                    spillItems.add(buildAudioEditedItem(clip, mediaUri, startMs, maxAllowedDurMs, duckGainAtTimelineMs))
                    sequences.add(EditedMediaItemSequence(spillItems))
                } else {
                    val gapMs = startMs - cursorMs
                    if (gapMs > 0L) {
                        if (!silenceReady) {
                            writeSilentWav(silentGapFile, SILENT_WAV_CHUNK_MS)
                            silenceReady = true
                        }
                        appendSilentGapItems(laneItems, silentGapFile, gapMs)
                    }
                    laneItems.add(buildAudioEditedItem(clip, mediaUri, startMs, maxAllowedDurMs, duckGainAtTimelineMs))
                    cursorMs = startMs + durMs
                }
            }
            if (laneItems.isNotEmpty()) {
                sequences.add(EditedMediaItemSequence(laneItems))
            }
        }

        // Unmuted PiP video overlay audio (positioned & clamped to totalVideoDurationMs)
        for (pipClip in project.overlayClips().filter { it.isVideo && !it.muted }) {
            val pipUri = resolvePlayableUri(mediaStorage, pipClip.mediaUri) ?: continue
            if (!hasAudioTrack(pipUri)) continue
            val startMs = pipClip.startTimeMs.coerceAtLeast(0L)
            if (startMs >= totalVideoDurationMs) continue
            val maxAllowedDurMs = (totalVideoDurationMs - startMs).coerceAtLeast(0L)
            if (TimelineSanitizer.effectiveDurationMs(pipClip).coerceAtMost(maxAllowedDurMs) <= 0L) continue
            val pipAudioItems = mutableListOf<EditedMediaItem>()
            if (startMs > 0L) {
                if (!silenceReady) {
                    writeSilentWav(silentGapFile, SILENT_WAV_CHUNK_MS)
                    silenceReady = true
                }
                appendSilentGapItems(pipAudioItems, silentGapFile, startMs)
            }
            pipAudioItems.add(buildAudioEditedItem(pipClip, pipUri, startMs, maxAllowedDurMs, duckGainAtTimelineMs))
            sequences.add(EditedMediaItemSequence(pipAudioItems))
        }

        val compositionBuilder = Composition.Builder(sequences)
        if (forceAudioTrackOverride && sequences.size > 1) {
            compositionBuilder.experimentalSetForceAudioTrack(true)
        }
        log?.add(
            "COMP",
            "decoupledAV=true sequences=${sequences.size} videoItems=${videoItems.size} audioBearing=$hasAudioBearingVideoItem audioLess=$hasAudioLessVideoItem simpleFx=$simplifyHeavyEffects",
        )
        if (hasOverlays || hasGlVideoEffects || project.canvasBackground != CanvasBackground.BLACK) {
            compositionBuilder.setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
        }
        return compositionBuilder.build() to activeCompositor
    }

    private fun buildVideoEditedItem(
        project: Project,
        clip: Clip,
        mediaUri: Uri,
        spec: ExportSpec,
        clipTimelineStartMs: Long,
        duckGainAtTimelineMs: ((Long) -> Float)?,
        clipHasAudio: Boolean = true,
        morphAudioSeamIn: Boolean = false,
        morphAudioSeamOut: Boolean = false,
        deferCanvasBgToComposition: Boolean = false,
        sharedVideoEffects: List<Effect> = emptyList(),
    ): EditedMediaItem {
        val durMs = TimelineSanitizer.effectiveDurationMs(clip)
        val trimStart = TimelineSanitizer.effectiveTrimStartMs(clip)
        val trimEnd = TimelineSanitizer.effectiveTrimEndMs(clip)
        val speed = TimelineSanitizer.effectiveSpeed(clip)

        val mediaItemBuilder = MediaItem.Builder().setUri(mediaUri)
        val hasStartTrim = trimStart > 0L
        val hasEndTrim = clip.sourceDurationMs > 0L && trimEnd < clip.sourceDurationMs - 50L
        if (!clip.isStillImage && trimEnd > trimStart && (hasStartTrim || hasEndTrim)) {
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStart)
                    .setEndPositionMs(trimEnd)
                    .build(),
            )
        }

        val videoEffects = mutableListOf<Effect>()
        val audioProcessors = mutableListOf<AudioProcessor>()

        // Lock-free video-only speed retiming (no cross-track wait on SpeedChangingAudioProcessor).
        val hasSpeedRamp = clip.speedRamp != SpeedRampPreset.NONE
        if (!clip.isStillImage && (speed != 1.0f || hasSpeedRamp)) {
            if (hasSpeedRamp) {
                val sourceSpanUs = TimelineSanitizer.effectiveSourceSpanMs(clip).coerceAtLeast(1L) * 1_000L
                videoEffects.add(SpeedChangeEffect(rampSpeedProvider(clip.speedRamp, sourceSpanUs)))
            } else {
                videoEffects.add(SpeedChangeEffect(speed))
            }
        }

        val crop = clip.crop?.sanitized()?.takeUnless { it.isIdentity }
        if (crop != null) {
            val leftNdc = (crop.left * 2f) - 1f
            val rightNdc = (crop.right * 2f) - 1f
            val topNdc = 1f - (crop.top * 2f)
            val bottomNdc = 1f - (crop.bottom * 2f)
            videoEffects.add(Crop(leftNdc, rightNdc, bottomNdc, topNdc))
        }

        if (clip.rotationDegrees != 0 || clip.flipHorizontal || clip.flipVertical) {
            videoEffects.add(
                ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees((-clip.rotationDegrees).toFloat())
                    .setScale(
                        if (clip.flipHorizontal) -1f else 1f,
                        if (clip.flipVertical) -1f else 1f,
                    )
                    .build(),
            )
        }

        // Only insert FrameDropEffect when down-converting to < 60fps; at 60fps+ on VFR
        // Android screen recordings (e.g. RecorderX HEVC 60fps), FrameDropEffect can stall
        // Media3 1.4.1's frame pipeline on static-screen PTS jumps.
        if (spec.enforceFrameRate && spec.frameRate < 60 && !clip.isStillImage) {
            videoEffects.add(FrameDropEffect.createDefaultFrameDropEffect(spec.frameRate.toFloat()))
        }

        // LiveColorGradeGlEffect is applied at composition-level above so multi-clip exports never drop per-clip GlEffects.

        if (project.canvasBackground == CanvasBackground.BLACK || deferCanvasBgToComposition) {
            videoEffects.add(
                Presentation.createForWidthAndHeight(
                    spec.width,
                    spec.height,
                    Presentation.LAYOUT_SCALE_TO_FIT,
                ),
            )
        } else {
            videoEffects.add(
                CanvasBackgroundGlEffect(
                    targetWidth = spec.width,
                    targetHeight = spec.height,
                    background = project.canvasBackground,
                    customColorArgb = project.canvasBackgroundColorArgb,
                ),
            )
        }

        // Attach timeline-aware GL effects (PanZoom, ColorGrade, LUT, Mask, Overlays) directly to each
        // EditedMediaItem after Presentation: Media3 1.4.1 SingleInputVideoGraph ignores Composition-level
        // videoEffects for GlEffects, whereas per-item effects execute on every frame across all clips.
        if (sharedVideoEffects.isNotEmpty()) {
            videoEffects.addAll(sharedVideoEffects)
        }

        if (clipHasAudio) {
            val baseDsp = EditorPlaybackMapper.toAudioDspConfig(clip, durMs)
            val effectiveDsp = if (morphAudioSeamIn || morphAudioSeamOut) {
                baseDsp.copy(
                    fadeInMs = MorphCutMath.effectiveAudioSeamFadeMs(baseDsp.fadeInMs, morphAudioSeamIn, durMs),
                    fadeOutMs = MorphCutMath.effectiveAudioSeamFadeMs(baseDsp.fadeOutMs, morphAudioSeamOut, durMs),
                )
            } else {
                baseDsp
            }
            val dsp = LiveAudioEnhanceProcessor(
                clipTimelineStartMs = clipTimelineStartMs,
                duckGainAtTimelineMs = duckGainAtTimelineMs,
            ).apply {
                update(effectiveDsp)
            }
            audioProcessors.add(dsp)
        }

        val builder = EditedMediaItem.Builder(mediaItemBuilder.build())
            .setEffects(Effects(audioProcessors, videoEffects))
            .setRemoveAudio(!clipHasAudio)

        if (clip.isStillImage) {
            builder.setDurationUs(durMs.coerceAtLeast(1L) * 1_000L)
            builder.setFrameRate(spec.frameRate)
        }
        return builder.build()
    }

    private fun <T> resolveIntervalParam(
        intervals: List<Triple<Long, Long, T>>,
        timelineMs: Long,
        fallback: T,
    ): T {
        val ms = timelineMs.coerceAtLeast(0L)
        for ((start, end, value) in intervals) {
            if (ms >= start && ms < end) return value
        }
        val last = intervals.lastOrNull()
        if (last != null && ms >= last.second) return last.third
        return fallback
    }

    private fun buildAudioEditedItem(
        clip: Clip,
        mediaUri: Uri,
        clipTimelineStartMs: Long,
        maxTimelineDurationMs: Long,
        duckGainAtTimelineMs: ((Long) -> Float)?,
    ): EditedMediaItem {
        val rawDurMs = TimelineSanitizer.effectiveDurationMs(clip)
        val durMs = rawDurMs.coerceAtMost(maxTimelineDurationMs.coerceAtLeast(1L))
        val trimStart = TimelineSanitizer.effectiveTrimStartMs(clip)
        val rawTrimEnd = TimelineSanitizer.effectiveTrimEndMs(clip)
        val speed = TimelineSanitizer.effectiveSpeed(clip)
        val trimEnd = when {
            durMs < rawDurMs && rawTrimEnd > trimStart -> {
                val clampedSourceSpan = if (clip.speedRamp != SpeedRampPreset.NONE) {
                    SpeedRampEvaluator.timelineOffsetToSourceOffsetMs(
                        timelineOffsetMs = durMs,
                        sourceSpanMs = (rawTrimEnd - trimStart).coerceAtLeast(1L),
                        baseSpeed = speed,
                        preset = clip.speedRamp,
                    )
                } else {
                    (durMs.toDouble() * speed.toDouble()).toLong()
                }.coerceAtLeast(1L)
                (trimStart + clampedSourceSpan).coerceAtMost(rawTrimEnd)
            }
            rawTrimEnd <= trimStart && durMs > 0L -> {
                val fallbackSourceSpan = (durMs.toDouble() * speed.toDouble()).toLong().coerceAtLeast(1L)
                trimStart + fallbackSourceSpan
            }
            else -> rawTrimEnd
        }

        val mediaItemBuilder = MediaItem.Builder().setUri(mediaUri)
        if (trimEnd > trimStart) {
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStart)
                    .setEndPositionMs(trimEnd)
                    .build(),
            )
        }
        val audioProcessors = mutableListOf<AudioProcessor>()
        val hasSpeedRamp = clip.speedRamp != SpeedRampPreset.NONE
        if (hasSpeedRamp) {
            val sourceSpanUs = TimelineSanitizer.effectiveSourceSpanMs(clip).coerceAtLeast(1L) * 1_000L
            audioProcessors.add(SpeedChangingAudioProcessor(rampSpeedProvider(clip.speedRamp, sourceSpanUs)))
        } else if (speed != 1.0f) {
            audioProcessors.add(SonicAudioProcessor().apply { setSpeed(speed) })
        }
        val dsp = LiveAudioEnhanceProcessor(
            clipTimelineStartMs = clipTimelineStartMs,
            duckGainAtTimelineMs = duckGainAtTimelineMs,
        ).apply {
            update(EditorPlaybackMapper.toAudioDspConfig(clip, durMs))
        }
        audioProcessors.add(dsp)

        return EditedMediaItem.Builder(mediaItemBuilder.build())
            .setRemoveVideo(true)
            .setEffects(Effects(audioProcessors, emptyList()))
            .build()
    }

    private fun buildVideoTrackAudioEditedItem(
        clip: Clip,
        mediaUri: Uri,
        durMs: Long,
        clipTimelineStartMs: Long,
        duckGainAtTimelineMs: ((Long) -> Float)?,
        morphAudioSeamIn: Boolean,
        morphAudioSeamOut: Boolean,
    ): EditedMediaItem {
        val trimStart = TimelineSanitizer.effectiveTrimStartMs(clip)
        val trimEnd = TimelineSanitizer.effectiveTrimEndMs(clip)
        val speed = TimelineSanitizer.effectiveSpeed(clip)

        val mediaItemBuilder = MediaItem.Builder().setUri(mediaUri)
        val hasStartTrim = trimStart > 0L
        val hasEndTrim = clip.sourceDurationMs > 0L && trimEnd < clip.sourceDurationMs - 50L
        if (trimEnd > trimStart && (hasStartTrim || hasEndTrim)) {
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStart)
                    .setEndPositionMs(trimEnd)
                    .build(),
            )
        }

        val audioProcessors = mutableListOf<AudioProcessor>()
        val hasSpeedRamp = clip.speedRamp != SpeedRampPreset.NONE
        if (hasSpeedRamp) {
            val sourceSpanUs = TimelineSanitizer.effectiveSourceSpanMs(clip).coerceAtLeast(1L) * 1_000L
            audioProcessors.add(SpeedChangingAudioProcessor(rampSpeedProvider(clip.speedRamp, sourceSpanUs)))
        } else if (speed != 1.0f) {
            audioProcessors.add(SonicAudioProcessor().apply { setSpeed(speed) })
        }

        val baseDsp = EditorPlaybackMapper.toAudioDspConfig(clip, durMs)
        val effectiveDsp = if (morphAudioSeamIn || morphAudioSeamOut) {
            baseDsp.copy(
                fadeInMs = MorphCutMath.effectiveAudioSeamFadeMs(baseDsp.fadeInMs, morphAudioSeamIn, durMs),
                fadeOutMs = MorphCutMath.effectiveAudioSeamFadeMs(baseDsp.fadeOutMs, morphAudioSeamOut, durMs),
            )
        } else {
            baseDsp
        }
        val dsp = LiveAudioEnhanceProcessor(
            clipTimelineStartMs = clipTimelineStartMs,
            duckGainAtTimelineMs = duckGainAtTimelineMs,
        ).apply {
            update(effectiveDsp)
        }
        audioProcessors.add(dsp)

        return EditedMediaItem.Builder(mediaItemBuilder.build())
            .setRemoveVideo(true)
            .setEffects(Effects(audioProcessors, emptyList()))
            .build()
    }

    private fun constantSpeedProvider(speed: Float): SpeedProvider = object : SpeedProvider {
        override fun getSpeed(timeUs: Long): Float = speed
        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long = C.TIME_UNSET
    }

    private fun rampSpeedProvider(preset: SpeedRampPreset, sourceDurationUs: Long): SpeedProvider =
        object : SpeedProvider {
            override fun getSpeed(timeUs: Long): Float = SpeedRampEvaluator.speedAt(
                preset = preset,
                sourceTimeUs = timeUs.coerceIn(0L, sourceDurationUs),
                sourceDurationUs = sourceDurationUs,
            ).coerceIn(0.25f, 4.0f)

            override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
                val next = SpeedRampEvaluator.nextChangeTimeUs(preset, timeUs, sourceDurationUs)
                return if (next < 0L) C.TIME_UNSET else next
            }
        }

    private fun appendSilentGapItems(
        target: MutableList<EditedMediaItem>,
        silentWavFile: File,
        totalGapMs: Long,
    ) {
        var remaining = totalGapMs
        while (remaining > 0L) {
            val chunk = remaining.coerceAtMost(SILENT_WAV_CHUNK_MS)
            val item = MediaItem.Builder()
                .setUri(Uri.fromFile(silentWavFile))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(0L)
                        .setEndPositionMs(chunk)
                        .build(),
                )
                .build()
            target.add(
                EditedMediaItem.Builder(item)
                    .setRemoveVideo(true)
                    .build(),
            )
            remaining -= chunk
        }
    }

    private fun resolvePlayableUri(mediaStorage: ProjectMediaStorage, rawUri: String): Uri? {
        if (rawUri.isBlank()) return null
        if (mediaStorage.isContentUri(rawUri)) {
            val uri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return null
            val readable = runCatching {
                appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true }
                    ?: appContext.contentResolver.openInputStream(uri)?.use { true }
                    ?: false
            }.getOrDefault(false)
            return if (readable) uri else null
        }
        val file = mediaStorage.resolve(rawUri) ?: return null
        return if (file.exists() && file.length() > 0L) Uri.fromFile(file) else null
    }

    private fun hasAudioTrack(uri: Uri): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            if (uri.scheme.equals("file", ignoreCase = true) && !uri.path.isNullOrBlank()) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(appContext, uri)
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
        } catch (ignored: Exception) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun writeSilentWav(file: File, durationMs: Long) {
        val sampleRate = 48_000
        val channels = 2
        val bitsPerSample = 16
        val totalSamples = ((sampleRate * durationMs) / 1_000L).toInt().coerceAtLeast(160)
        val dataSize = totalSamples * channels * (bitsPerSample / 8)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(sampleRate * channels * (bitsPerSample / 8))
            putShort((channels * (bitsPerSample / 8)).toShort())
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()
        file.parentFile?.mkdirs()
        try {
            FileOutputStream(file).use { out ->
                out.write(header)
                val zeros = ByteArray(8_192)
                var left = dataSize
                while (left > 0) {
                    val n = left.coerceAtMost(zeros.size)
                    out.write(zeros, 0, n)
                    left -= n
                }
            }
        } catch (io: IOException) {
            if (isNoSpaceError(io)) {
                throw VideoExportException(
                    reason = VideoExportException.Reason.NO_SPACE,
                    message = io.message,
                    cause = io,
                )
            }
            throw io
        }
    }

    private fun probeFirstVideoDimensions(
        project: Project,
        mediaStorage: ProjectMediaStorage,
    ): Pair<Int?, Int?> {
        val first = project.videoClips().firstOrNull() ?: return null to null
        val userRot = ((first.rotationDegrees % 360) + 360) % 360
        val userQuarterTurn = userRot == 90 || userRot == 270
        val mediaUri = resolvePlayableUri(mediaStorage, first.mediaUri) ?: return null to null
        if (first.isStillImage) {
            return try {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                if (mediaUri.scheme.equals("file", ignoreCase = true) && !mediaUri.path.isNullOrBlank()) {
                    BitmapFactory.decodeFile(mediaUri.path, opts)
                } else {
                    appContext.contentResolver.openInputStream(mediaUri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }
                if (opts.outWidth > 0 && opts.outHeight > 0) {
                    val orientation = runCatching {
                        val localPath = mediaUri.path
                        if (mediaUri.scheme.equals("file", ignoreCase = true) && !localPath.isNullOrBlank()) {
                            ExifInterface(localPath).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL,
                            )
                        } else {
                            appContext.contentResolver.openInputStream(mediaUri)?.use { stream ->
                                ExifInterface(stream).getAttributeInt(
                                    ExifInterface.TAG_ORIENTATION,
                                    ExifInterface.ORIENTATION_NORMAL,
                                )
                            } ?: ExifInterface.ORIENTATION_NORMAL
                        }
                    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                    val exifQuarterTurn = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                        orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                        orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                        orientation == ExifInterface.ORIENTATION_TRANSVERSE
                    val swap = exifQuarterTurn xor userQuarterTurn
                    if (swap) opts.outHeight to opts.outWidth else opts.outWidth to opts.outHeight
                } else {
                    null to null
                }
            } catch (ignored: Exception) {
                null to null
            }
        }
        val retriever = MediaMetadataRetriever()
        return try {
            if (mediaUri.scheme.equals("file", ignoreCase = true) && !mediaUri.path.isNullOrBlank()) {
                retriever.setDataSource(mediaUri.path)
            } else {
                retriever.setDataSource(appContext, mediaUri)
            }
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val totalRot = (((rot + userRot) % 360) + 360) % 360
            if (w != null && h != null && (totalRot == 90 || totalRot == 270)) h to w else w to h
        } catch (ignored: Exception) {
            null to null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private suspend fun runTransformer(
        composition: Composition,
        outputFile: File,
        spec: ExportSpec,
        videoMimeType: String,
        onProgress: (Int) -> Unit,
        useDefaultEncoderSettings: Boolean = false,
        maxDelayBetweenMuxerSamplesMs: Long = MAX_MUXER_DELAY_MS,
        passLabel: String = "Pass",
        log: ExportDiagnosticLog? = null,
    ): Unit = withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine<Unit> { cont ->
            val mainHandler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            val finished = AtomicBoolean(false)

            val encoderFactoryBuilder = DefaultEncoderFactory.Builder(appContext)
                .setEnableFallback(true)
            if (!useDefaultEncoderSettings) {
                encoderFactoryBuilder.setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder()
                        .setBitrate(spec.videoBitrateBps)
                        .build(),
                )
            }
            val encoderFactory = encoderFactoryBuilder.build()

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (!finished.compareAndSet(false, true)) return
                    mainHandler.removeCallbacksAndMessages(null)
                    val doneMsg = "$passLabel completed | durationMs=${exportResult.durationMs} fileSize=${exportResult.fileSizeBytes} videoFrames=${exportResult.videoFrameCount} videoEncoder=${exportResult.videoEncoderName} audioEncoder=${exportResult.audioEncoderName}"
                    log?.add("TRANSFORMER_DONE", doneMsg)
                    com.projectmediapro.app.diagnostics.FloraAppLogger.logInfo("Export", doneMsg)
                    if (cont.isActive) {
                        onProgress(100)
                        cont.resume(Unit)
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    if (!finished.compareAndSet(false, true)) return
                    mainHandler.removeCallbacksAndMessages(null)
                    val codeName = exportException.errorCodeName
                    val rawMsg = exportException.message.orEmpty()
                    val detail = if (rawMsg.isNotBlank()) "$codeName: $rawMsg" else codeName
                    val causeChain = buildCauseChain(exportException)
                    log?.add(
                        "TRANSFORMER_ERR",
                        "$passLabel errorCode=${exportException.errorCode} ($codeName) msg='$rawMsg' videoEncoder=${exportResult.videoEncoderName} audioEncoder=${exportResult.audioEncoderName} frames=${exportResult.videoFrameCount} | causes: $causeChain",
                    )
                    if (cont.isActive) {
                        cont.resumeWithException(
                            VideoExportException(
                                reason = mapExportExceptionReason(exportException),
                                message = detail,
                                cause = exportException,
                                diagnosticLog = log?.render(),
                            ),
                        )
                    }
                }
            }

            val decoderFactory = DefaultDecoderFactory.Builder(appContext)
                .setEnableDecoderFallback(true)
                .build()
            val assetLoaderFactory = DefaultAssetLoaderFactory(
                appContext,
                decoderFactory,
                Clock.DEFAULT,
            )

            val transformer = Transformer.Builder(appContext)
                .setAssetLoaderFactory(assetLoaderFactory)
                .setVideoMimeType(videoMimeType)
                .setAudioMimeType(spec.audioMimeType)
                .setEncoderFactory(encoderFactory)
                .setMaxDelayBetweenMuxerSamplesMs(maxDelayBetweenMuxerSamplesMs)
                .addListener(listener)
                .build()

            var lastProgressAdvanceMs = SystemClock.elapsedRealtime()
            var lastPercent = -1
            var lastLoggedMilestone = -1
            var lastProgressState = -1

            val pollRunnable = object : Runnable {
                override fun run() {
                    if (finished.get() || !cont.isActive) return
                    val nowMs = SystemClock.elapsedRealtime()
                    val state = transformer.getProgress(progressHolder)
                    if (state != lastProgressState) {
                        lastProgressState = state
                        log?.add("STATE", "$passLabel progressState=${progressStateName(state)} pct=${progressHolder.progress}")
                    }
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        val pct = progressHolder.progress.coerceIn(0, 99)
                        if (pct > lastPercent) {
                            lastPercent = pct
                            lastProgressAdvanceMs = nowMs
                            val milestone = (pct / 10) * 10
                            if (milestone > lastLoggedMilestone || pct == 99) {
                                lastLoggedMilestone = milestone
                                log?.add("PROGRESS", "$passLabel ${pct}%")
                            }
                        }
                        onProgress(pct)
                    }
                    val stalledForMs = nowMs - lastProgressAdvanceMs
                    val timeoutMs = if (lastPercent <= 0) STARTUP_STALL_TIMEOUT_MS else STALL_TIMEOUT_MS
                    if (stalledForMs >= timeoutMs) {
                        if (finished.compareAndSet(false, true)) {
                            mainHandler.removeCallbacksAndMessages(null)
                            val frozenPct = lastPercent.coerceAtLeast(0)
                            log?.add(
                                "STALL_WATCHDOG",
                                "$passLabel FROZEN at ${frozenPct}% (state=${progressStateName(state)}) for ${stalledForMs}ms (limit=${timeoutMs}ms). Cancelling transformer to recover.",
                            )
                            runCatching { transformer.cancel() }
                            if (cont.isActive) {
                                cont.resumeWithException(
                                    VideoExportException(
                                        reason = VideoExportException.Reason.FAILED,
                                        message = "Export stalled at ${frozenPct}% for ${stalledForMs / 1000L}s ($passLabel)",
                                        diagnosticLog = log?.render(),
                                    ),
                                )
                            }
                        }
                        return
                    }
                    mainHandler.postDelayed(this, PROGRESS_POLL_MS)
                }
            }

            cont.invokeOnCancellation {
                finished.set(true)
                val cancelAction = Runnable {
                    mainHandler.removeCallbacksAndMessages(null)
                    runCatching { transformer.cancel() }
                }
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    cancelAction.run()
                } else {
                    mainHandler.post(cancelAction)
                }
            }

            try {
                DebugTraceUtil.enableTracing = true
                DebugTraceUtil.reset()
                transformer.start(composition, outputFile.absolutePath)
                mainHandler.postDelayed(pollRunnable, PROGRESS_POLL_MS)
            } catch (err: Exception) {
                if (finished.compareAndSet(false, true)) {
                    mainHandler.removeCallbacksAndMessages(null)
                    log?.add("START_ERR", "$passLabel transformer.start threw ${err.javaClass.simpleName}: ${err.message}")
                    if (cont.isActive) {
                        val reason = if (isNoSpaceError(err)) {
                            VideoExportException.Reason.NO_SPACE
                        } else {
                            VideoExportException.Reason.FAILED
                        }
                        cont.resumeWithException(
                            VideoExportException(
                                reason = reason,
                                message = err.message,
                                cause = err,
                                diagnosticLog = log?.render(),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun logSourceClipDiagnostics(
        project: Project,
        mediaStorage: ProjectMediaStorage,
        log: ExportDiagnosticLog,
    ) {
        val clips = project.videoClips()
        for ((idx, clip) in clips.withIndex()) {
            val uri = resolvePlayableUri(mediaStorage, clip.mediaUri)
            val tracksInfo = if (uri != null && !clip.isStillImage) {
                inspectTracks(uri)
            } else if (clip.isStillImage) {
                "still-image"
            } else {
                "unresolved-uri"
            }
            log.add(
                "CLIP[$idx]",
                "id=${clip.id.take(8)} scheme=${uri?.scheme ?: "null"} dur=${TimelineSanitizer.effectiveDurationMs(clip)}ms trim=${TimelineSanitizer.effectiveTrimStartMs(clip)}..${TimelineSanitizer.effectiveTrimEndMs(clip)}ms speed=${TimelineSanitizer.effectiveSpeed(clip)} ramp=${clip.speedRamp} rot=${clip.rotationDegrees} muted=${clip.muted} anim=${clip.hasActiveAnimation} tracks=[$tracksInfo]",
            )
        }
    }

    private fun inspectTracks(uri: Uri): String {
        val extractor = MediaExtractor()
        return try {
            val localPath = uri.path
            if (uri.scheme.equals("file", ignoreCase = true) && !localPath.isNullOrBlank()) {
                extractor.setDataSource(localPath)
            } else {
                extractor.setDataSource(appContext, uri, null)
            }
            val parts = mutableListOf<String>()
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: "?"
                if (mime.startsWith("video/")) {
                    val w = if (fmt.containsKey(MediaFormat.KEY_WIDTH)) fmt.getInteger(MediaFormat.KEY_WIDTH) else -1
                    val h = if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) fmt.getInteger(MediaFormat.KEY_HEIGHT) else -1
                    val fps = runCatching {
                        if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) fmt.getInteger(MediaFormat.KEY_FRAME_RATE) else -1
                    }.getOrDefault(-1)
                    val rot = if (fmt.containsKey(MediaFormat.KEY_ROTATION)) fmt.getInteger(MediaFormat.KEY_ROTATION) else 0
                    parts.add("$mime ${w}x${h}@${fps}fps rot=$rot")
                } else if (mime.startsWith("audio/")) {
                    val sr = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else -1
                    val ch = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else -1
                    parts.add("$mime ${sr}Hz/${ch}ch")
                } else {
                    parts.add(mime)
                }
            }
            parts.joinToString("; ")
        } catch (err: Exception) {
            "probeErr=${err.javaClass.simpleName}:${err.message}"
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun shortMime(mime: String): String = when (mime) {
        "video/hevc" -> "HEVC"
        "video/avc" -> "H.264"
        else -> mime.substringAfter('/')
    }

    private fun progressStateName(state: Int): String = when (state) {
        Transformer.PROGRESS_STATE_NOT_STARTED -> "NOT_STARTED"
        Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY -> "WAITING"
        Transformer.PROGRESS_STATE_AVAILABLE -> "AVAILABLE"
        Transformer.PROGRESS_STATE_UNAVAILABLE -> "UNAVAILABLE"
        else -> "STATE_$state"
    }

    private fun buildCauseChain(t: Throwable): String {
        val parts = mutableListOf<String>()
        var cur: Throwable? = t
        var depth = 0
        while (cur != null && depth < 6) {
            parts.add("${cur.javaClass.simpleName}(${cur.message.orEmpty().take(160)})")
            cur = cur.cause
            depth++
        }
        return parts.joinToString(" -> ")
    }

    private class ExportDiagnosticLog {
        private val startedAtElapsedMs = SystemClock.elapsedRealtime()
        private val startedWallClock = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        private val lines = ArrayList<String>(64)

        fun add(tag: String, message: String) {
            val dtSec = (SystemClock.elapsedRealtime() - startedAtElapsedMs) / 1000.0
            val entry = String.format(Locale.US, "+%06.2fs [%s] %s", dtSec, tag, message)
            synchronized(lines) {
                if (lines.size < MAX_LOG_LINES) {
                    lines.add(entry)
                }
            }
        }

        fun render(): String = synchronized(lines) {
            buildString {
                appendLine("=== Fantom Studio Export Diagnostic Log ===")
                appendLine("Started: $startedWallClock")
                for (line in lines) {
                    appendLine(line)
                }
            }.trimEnd()
        }
    }

    private fun mapExportExceptionReason(err: ExportException): VideoExportException.Reason {
        return when {
            isNoSpaceError(err) -> VideoExportException.Reason.NO_SPACE
            err.errorCode == ExportException.ERROR_CODE_ENCODER_INIT_FAILED ||
                err.errorCode == ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                err.errorCode == ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED ->
                VideoExportException.Reason.UNSUPPORTED
            else -> VideoExportException.Reason.FAILED
        }
    }

    private fun alignTo16(px: Int): Int {
        val aligned = ((px + 8) / 16) * 16
        return aligned.coerceAtLeast(16)
    }

    private fun scaleToShortEdge16(width: Int, height: Int, maxShortEdge: Int): Pair<Int, Int> {
        val shortEdge = minOf(width, height).coerceAtLeast(16)
        if (shortEdge <= maxShortEdge) return alignTo16(width) to alignTo16(height)
        val ratio = maxShortEdge.toFloat() / shortEdge.toFloat()
        val newW = alignTo16((width * ratio).toInt())
        val newH = alignTo16((height * ratio).toInt())
        return newW to newH
    }

    private companion object {
        const val PROGRESS_POLL_MS = 150L
        const val SILENT_WAV_CHUNK_MS = 10_000L
        const val MAX_MUXER_DELAY_MS = 20_000L
        const val STALL_TIMEOUT_MS = 22_000L
        const val STARTUP_STALL_TIMEOUT_MS = 25_000L
        const val MAX_LOG_LINES = 250
    }
}
