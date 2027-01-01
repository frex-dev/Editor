package com.projectmediapro.core.model

/**
 * Pure, schema-v1-safe FX effect layer runtime shared identically by live preview and export.
 *
 * FX effect layers are stored as standard `TrackType.OVERLAY` clips whose `mediaUri` starts with
 * [FX_MEDIA_URI_PREFIX] and whose `visualEffects` hold the effect payload. They render **no** box
 * or label on the video canvas — they only apply their visual processing over `[startTimeMs, endMs)`.
 */
/** Normalized [0..1] viewport rectangle covered by an active FX layer. */
data class FloraFxRegion(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val isFullFrame: Boolean
        get() = left <= 0.002f && top <= 0.002f && right >= 0.998f && bottom >= 0.998f

    fun sanitized(): FloraFxRegion {
        val l = if (left.isFinite()) left.coerceIn(0f, 0.98f) else 0f
        val t = if (top.isFinite()) top.coerceIn(0f, 0.98f) else 0f
        val r = if (right.isFinite()) right.coerceIn(l + 0.02f, 1f) else 1f
        val b = if (bottom.isFinite()) bottom.coerceIn(t + 0.02f, 1f) else 1f
        return FloraFxRegion(l, t, r, b)
    }

    companion object {
        val FULL_FRAME = FloraFxRegion(0f, 0f, 1f, 1f)
    }
}

object FloraFxRuntime {
    const val FX_MEDIA_URI_PREFIX: String = "flora://fx/"
    const val DEFAULT_FX_DURATION_MS: Long = 3_000L

    fun isFxLayer(clip: Clip): Boolean = clip.mediaUri.startsWith(FX_MEDIA_URI_PREFIX)

    fun fxIdFromClip(clip: Clip): String? =
        if (isFxLayer(clip)) clip.mediaUri.removePrefix(FX_MEDIA_URI_PREFIX).ifBlank { null } else null

    /**
     * Tuned, unmistakably visible FX presets using exact [ClipVisualEffects] scales
     * (note: `saturation` is `-100f..100f`, `brightness`/`contrast`/`warmth`/`tint` are `-0.5f..0.5f`).
     */
    fun fxPresetEffects(fxId: String): ClipVisualEffects = when (fxId) {
        "fx_auto_hdr" -> ClipVisualEffects(
            contrast = 0.28f,
            saturation = 32f,
            brightness = 0.05f,
            highlights = -0.25f,
            shadows = 0.32f,
            sharpen = 0.55f,
        )
        "fx_glow" -> ClipVisualEffects(
            glow = GlowConfig(enabled = true, intensity = 2.8f, scattering = 9f, threshold = 0.32f),
            brightness = 0.04f,
        )
        "fx_glitch" -> ClipVisualEffects(
            filter = VideoFilterPreset.CYBER_NEON,
            crtRetro = 0.65f,
            slitScan = 0.45f,
            contrast = 0.22f,
        )
        "fx_slow" -> ClipVisualEffects(
            motionBlur = MotionBlurConfig(intensity = 0.78f, angleDegrees = 0f),
        )
        "fx_sparkle" -> ClipVisualEffects(
            filter = VideoFilterPreset.AURORA_GLOW,
            halation = 0.78f,
            glow = GlowConfig(enabled = true, intensity = 2.2f, scattering = 7f, threshold = 0.38f),
        )
        "fx_rgb_split" -> ClipVisualEffects(
            filter = VideoFilterPreset.TOKYO_NIGHT,
            crtRetro = 0.48f,
            slitScan = 0.58f,
            contrast = 0.16f,
        )
        "fx_vignette" -> ClipVisualEffects(
            vignette = 0.86f,
        )
        "fx_grain" -> ClipVisualEffects(
            filter = VideoFilterPreset.RETRO_FILM,
            filmGrain = 0.86f,
            contrast = 0.10f,
        )
        "fx_pixelate" -> ClipVisualEffects(
            halftone = 0.82f,
            sharpen = 0.65f,
        )
        "fx_distortion" -> ClipVisualEffects(
            flowWarp = 0.78f,
            slitScan = 0.28f,
            rainGlass = RainGlassConfig.forPreset(RainGlassPreset.SOFT_MIST),
        )
        "fx_light_leak" -> ClipVisualEffects(
            filter = VideoFilterPreset.GOLDEN_SUNSET,
            halation = 0.88f,
            warmth = 0.32f,
            brightness = 0.10f,
        )
        "fx_color_iso" -> ClipVisualEffects(
            selectiveHueStrength = 0.92f,
            contrast = 0.22f,
        )
        else -> ClipVisualEffects(filter = VideoFilterPreset.VIVID)
    }.sanitized()

    /** Merges an active FX layer's visual payload on top of a base clip's visual effects. */
    fun mergeVisualEffects(base: ClipVisualEffects?, fx: ClipVisualEffects?): ClipVisualEffects {
        if (fx == null || fx.isIdentity) return base?.sanitized() ?: ClipVisualEffects()
        val b = base?.sanitized() ?: ClipVisualEffects()
        val f = fx.sanitized()
        return b.copy(
            filter = if (f.filter != VideoFilterPreset.NONE) f.filter else b.filter,
            lookIntensity = if (f.filter != VideoFilterPreset.NONE) f.lookIntensity else b.lookIntensity,
            brightness = (b.brightness + f.brightness).coerceIn(ClipVisualEffects.MIN_BRIGHTNESS, ClipVisualEffects.MAX_BRIGHTNESS),
            contrast = (b.contrast + f.contrast).coerceIn(ClipVisualEffects.MIN_CONTRAST, ClipVisualEffects.MAX_CONTRAST),
            saturation = (b.saturation + f.saturation).coerceIn(ClipVisualEffects.MIN_SATURATION, ClipVisualEffects.MAX_SATURATION),
            warmth = (b.warmth + f.warmth).coerceIn(ClipVisualEffects.MIN_WARMTH, ClipVisualEffects.MAX_WARMTH),
            tint = (b.tint + f.tint).coerceIn(ClipVisualEffects.MIN_TINT, ClipVisualEffects.MAX_TINT),
            hue = wrapHueDegrees(b.hue + f.hue),
            highlights = (b.highlights + f.highlights).coerceIn(ClipVisualEffects.MIN_TONE, ClipVisualEffects.MAX_TONE),
            shadows = (b.shadows + f.shadows).coerceIn(ClipVisualEffects.MIN_TONE, ClipVisualEffects.MAX_TONE),
            vignette = maxOf(b.vignette, f.vignette),
            sharpen = maxOf(b.sharpen, f.sharpen),
            filmGrain = maxOf(b.filmGrain, f.filmGrain),
            halation = maxOf(b.halation, f.halation),
            halftone = maxOf(b.halftone, f.halftone),
            flowWarp = maxOf(b.flowWarp, f.flowWarp),
            flowAura = maxOf(b.flowAura, f.flowAura),
            selectiveHueStrength = maxOf(b.selectiveHueStrength, f.selectiveHueStrength),
            selectiveHueTarget = if (f.selectiveHueStrength > 0.001f) f.selectiveHueTarget else b.selectiveHueTarget,
            crtRetro = maxOf(b.crtRetro, f.crtRetro),
            slitScan = maxOf(b.slitScan, f.slitScan),
            glow = f.glow ?: b.glow,
            motionBlur = f.motionBlur ?: b.motionBlur,
            rainGlass = f.rainGlass ?: b.rainGlass,
        ).sanitized()
    }

    /** Returns the merged visual payload of all FX layers active at [timelineMs], or null if none. */
    fun activeFxAt(project: Project, timelineMs: Long): ClipVisualEffects? {
        var merged: ClipVisualEffects? = null
        val t = timelineMs.coerceAtLeast(0L)
        for (track in project.tracks) {
            if (track.type != TrackType.OVERLAY) continue
            for (clip in track.clips) {
                if (!isFxLayer(clip)) continue
                val start = clip.startTimeMs.coerceAtLeast(0L)
                val dur = TimelineSanitizer.effectiveDurationMs(clip)
                if (t >= start && t < start + dur) {
                    val fx = clip.visualEffects ?: fxIdFromClip(clip)?.let(::fxPresetEffects)
                    if (fx != null && !fx.isIdentity) {
                        merged = if (merged == null) fx.sanitized() else mergeVisualEffects(merged, fx)
                    }
                }
            }
        }
        return merged
    }

    /** Computes the normalized [0..1] canvas region covered by an FX layer clip. */
    fun fxRegionFor(clip: Clip): FloraFxRegion {
        val cx = if (clip.overlayCenterX.isFinite()) clip.overlayCenterX else 0.5f
        val cy = if (clip.overlayCenterY.isFinite()) clip.overlayCenterY else 0.5f
        val w = if (clip.overlayWidthFraction.isFinite() && clip.overlayWidthFraction > 0.02f) {
            clip.overlayWidthFraction
        } else {
            1f
        }
        val h = if (clip.overlayHeightFraction.isFinite() && clip.overlayHeightFraction > 0.02f) {
            clip.overlayHeightFraction
        } else {
            w
        }
        val halfW = w * 0.5f
        val halfH = h * 0.5f
        return FloraFxRegion(
            left = (cx - halfW).coerceIn(0f, 1f),
            top = (cy - halfH).coerceIn(0f, 1f),
            right = (cx + halfW).coerceIn(0f, 1f),
            bottom = (cy + halfH).coerceIn(0f, 1f),
        ).sanitized()
    }

    /** Returns the union region of all FX layers active at [timelineMs], or FULL_FRAME if none. */
    fun activeFxRegionAt(project: Project, timelineMs: Long): FloraFxRegion {
        val t = timelineMs.coerceAtLeast(0L)
        var any = false
        var minL = 1f
        var minT = 1f
        var maxR = 0f
        var maxB = 0f
        for (track in project.tracks) {
            if (track.type != TrackType.OVERLAY) continue
            for (clip in track.clips) {
                if (!isFxLayer(clip)) continue
                val start = clip.startTimeMs.coerceAtLeast(0L)
                val dur = TimelineSanitizer.effectiveDurationMs(clip)
                if (t >= start && t < start + dur) {
                    val r = fxRegionFor(clip)
                    any = true
                    minL = minOf(minL, r.left)
                    minT = minOf(minT, r.top)
                    maxR = maxOf(maxR, r.right)
                    maxB = maxOf(maxB, r.bottom)
                }
            }
        }
        return if (!any) FloraFxRegion.FULL_FRAME else FloraFxRegion(minL, minT, maxR, maxB).sanitized()
    }

    fun hasAnyFxLayer(project: Project): Boolean =
        project.tracks.any { track -> track.type == TrackType.OVERLAY && track.clips.any(::isFxLayer) }

    fun wrapHueDegrees(deg: Float): Float {
        if (!deg.isFinite()) return 0f
        var wrapped = deg % 360f
        if (wrapped > 180f) wrapped -= 360f
        if (wrapped < -180f) wrapped += 360f
        return wrapped
    }
}
