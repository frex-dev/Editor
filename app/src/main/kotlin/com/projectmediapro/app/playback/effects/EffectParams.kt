package com.projectmediapro.app.playback.effects

import com.projectmediapro.core.model.ClipTransitionTransform
import com.projectmediapro.core.model.OverlayBlendMode
import com.projectmediapro.core.model.RainGlassConfig
import com.projectmediapro.core.model.GlowConfig
import com.projectmediapro.core.model.RainBlurType
import com.projectmediapro.core.model.RainGlassPreset
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin


/** Clean, timeless studio look names (app-wide naming rule — no gimmicks). */
enum class StudioLook { NONE, CINEMA, VINTAGE, NOIR, CYBER_NEON, MOODY, WARM, COOL, VIVID, MATTE, SEPIA, POSTERIZE, NEGATIVE, SOLARIZE, DUOTONE_CYBER, DUOTONE_SUNSET, THERMAL, XRAY, POP_ART }


/** Per-frame sound-reactive FX snapshot (flash / glitch / glow) fed by the beat evaluator. */
data class BeatFxSnapshot(
    val flashAlpha: Float = 0f,
    val glitchAmount: Float = 0f,
    val reactiveGlow: Float = 0f,
    val scale: Float = 1f,
    val translationXFraction: Float = 0f,
    val translationYFraction: Float = 0f,
) {
    fun sanitized(): BeatFxSnapshot = BeatFxSnapshot(
        flashAlpha = clamp01(flashAlpha),
        glitchAmount = clamp01(glitchAmount),
        reactiveGlow = clamp01(reactiveGlow),
        scale = if (scale.isFinite()) scale.coerceIn(0.5f, 2.5f) else 1f,
        translationXFraction = if (translationXFraction.isFinite()) translationXFraction.coerceIn(-0.5f, 0.5f) else 0f,
        translationYFraction = if (translationYFraction.isFinite()) translationYFraction.coerceIn(-0.5f, 0.5f) else 0f,
    )
}


/**
 * Immutable live-grade snapshot: ONE persistent shader consumes this via @Volatile — slider
 * drags never call setVideoEffects, so preview stays locked at 60 FPS and matches export 1:1.
 */
data class ColorGradeParams(
    val look: StudioLook = StudioLook.NONE,
    val lookIntensity: Float = 1f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val hue: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val vignette: Float = 0f,
    val sharpen: Float = 0f,
    val filmGrain: Float = 0f,
    val halation: Float = 0f,
    val halftone: Float = 0f,
    val flowWarp: Float = 0f,
    val flowAura: Float = 0f,
    val selectiveHueStrength: Float = 0f,
    val selectiveHueTarget: Float = 0f,
    val crtRetro: Float = 0f,
    val slitScan: Float = 0f,
    val motionBlurIntensity: Float = 0f,
    val motionBlurAngleDegrees: Float = 0f,
    val fadeScrimAlpha: Float = 0f,
    val fadeScrimWhite: Boolean = false,
    val transitionScale: Float = 1f,
    val transitionOffsetX: Float = 0f,
    val transitionOffsetY: Float = 0f,
    val transitionRotationDegrees: Float = 0f,
    val transitionRadialBlur: Float = 0f,
    val transitionLumaBurn: Float = 0f,
    val transitionMirrorEdges: Boolean = false,
    val transitionSwirl: Float = 0f,
    val transitionRipple: Float = 0f,
    val transitionPixelate: Float = 0f,
    val transitionPrismSplit: Float = 0f,
    val transitionGlMode: Int = ClipTransitionTransform.GL_MODE_NONE,
    val transitionGlProgress: Float = 0f,
    /** Normalized [0..1] canvas bounds where FX grading applies (0,0,1,1 = full frame). */
    val fxRegionLeft: Float = 0f,
    val fxRegionTop: Float = 0f,
    val fxRegionRight: Float = 1f,
    val fxRegionBottom: Float = 1f,
    val glowIntensity: Float = 0f,
    val glowRadius: Float = 7f,
    val glowThreshold: Float = 0.45f,
    val glowColorR: Float = 1f,
    val glowColorG: Float = 0.92f,
    val glowColorB: Float = 0.78f,
) {
    fun sanitized(): ColorGradeParams {
        val rawGlMode = transitionGlMode.coerceIn(
            ClipTransitionTransform.GL_MODE_NONE,
            ClipTransitionTransform.MAX_GL_MODE,
        )
        val rawGlProgress = if (rawGlMode == ClipTransitionTransform.GL_MODE_NONE) {
            0f
        } else {
            clamp01(transitionGlProgress)
        }
        val cleanGlMode = if (rawGlProgress <= 0.001f) {
            ClipTransitionTransform.GL_MODE_NONE
        } else {
            rawGlMode
        }
        val cleanGlProgress = if (cleanGlMode == ClipTransitionTransform.GL_MODE_NONE) 0f else rawGlProgress
        return copy(
        lookIntensity = if (lookIntensity.isFinite()) lookIntensity.coerceIn(0f, 1f) else 1f,
        brightness = clampSigned(brightness),
        contrast = clampSigned(contrast),
        saturation = clampSigned(saturation),
        warmth = clampSigned(warmth),
        tint = clampSigned(tint),
        hue = if (hue.isFinite()) hue.coerceIn(-180f, 180f) else 0f,
        highlights = clampSigned(highlights),
        shadows = clampSigned(shadows),
        vignette = clamp01(vignette),
        sharpen = clamp01(sharpen),
        filmGrain = clamp01(filmGrain),
        halation = clamp01(halation),
        halftone = clamp01(halftone),
        flowWarp = clamp01(flowWarp),
        flowAura = clamp01(flowAura),
        selectiveHueStrength = clamp01(selectiveHueStrength),
        selectiveHueTarget = if (selectiveHueTarget.isFinite()) {
            ((selectiveHueTarget % 360f) + 360f) % 360f
        } else {
            0f
        },
        crtRetro = clamp01(crtRetro),
        slitScan = clamp01(slitScan),
        motionBlurIntensity = clamp01(motionBlurIntensity),
        motionBlurAngleDegrees = if (motionBlurAngleDegrees.isFinite()) {
            ((motionBlurAngleDegrees % 360f) + 360f) % 360f
        } else {
            0f
        },
        fadeScrimAlpha = clamp01(fadeScrimAlpha),
        transitionScale = if (transitionScale.isFinite()) transitionScale.coerceIn(0.35f, 2.0f) else 1f,
        transitionOffsetX = clampSigned(transitionOffsetX),
        transitionOffsetY = clampSigned(transitionOffsetY),
        transitionRotationDegrees = if (transitionRotationDegrees.isFinite()) transitionRotationDegrees.coerceIn(-180f, 180f) else 0f,
        transitionRadialBlur = clamp01(transitionRadialBlur),
        transitionLumaBurn = clamp01(transitionLumaBurn),
        transitionSwirl = clampSigned(transitionSwirl),
        transitionRipple = clamp01(transitionRipple),
        transitionPixelate = clamp01(transitionPixelate),
        transitionPrismSplit = clamp01(transitionPrismSplit),
        transitionGlMode = cleanGlMode,
        transitionGlProgress = cleanGlProgress,
        fxRegionLeft = if (fxRegionLeft.isFinite()) fxRegionLeft.coerceIn(0f, 0.98f) else 0f,
        fxRegionTop = if (fxRegionTop.isFinite()) fxRegionTop.coerceIn(0f, 0.98f) else 0f,
        fxRegionRight = if (fxRegionRight.isFinite()) fxRegionRight.coerceIn(0.02f, 1f) else 1f,
        fxRegionBottom = if (fxRegionBottom.isFinite()) fxRegionBottom.coerceIn(0.02f, 1f) else 1f,
        glowIntensity = if (glowIntensity.isFinite()) glowIntensity.coerceIn(0f, 10f) else 0f,
        glowRadius = if (glowRadius.isFinite()) glowRadius.coerceIn(0.5f, 15f) else 7f,
        glowThreshold = clamp01(glowThreshold),
        glowColorR = clamp01(glowColorR),
        glowColorG = clamp01(glowColorG),
        glowColorB = clamp01(glowColorB),
    )
    }

    /** Applies an evaluated per-frame clip transition identically for preview and export. */
    fun withTransition(trans: ClipTransitionTransform): ColorGradeParams {
        if (trans.isIdentity) return this
        val baseBlur = clamp01(motionBlurIntensity)
        val transBlur = clamp01(trans.blurIntensity)
        val baseAngle = if (motionBlurAngleDegrees.isFinite()) motionBlurAngleDegrees else 0f
        val transAngle = if (trans.blurAngleDegrees.isFinite()) trans.blurAngleDegrees else 0f
        val mergedAngle = when {
            transBlur <= 0.001f -> baseAngle
            baseBlur <= 0.001f -> transAngle
            else -> {
                val bRad = Math.toRadians(baseAngle.toDouble())
                val tRad = Math.toRadians(transAngle.toDouble())
                val vx = cos(bRad) * baseBlur + cos(tRad) * transBlur
                val vy = sin(bRad) * baseBlur + sin(tRad) * transBlur
                if (vx * vx + vy * vy > 1e-6) {
                    Math.toDegrees(atan2(vy, vx)).toFloat()
                } else {
                    transAngle
                }
            }
        }
        return copy(
            motionBlurIntensity = maxOf(baseBlur, transBlur),
            motionBlurAngleDegrees = mergedAngle,
            fadeScrimAlpha = trans.scrimAlpha,
            fadeScrimWhite = trans.scrimIsWhite,
            transitionScale = trans.scale,
            transitionOffsetX = trans.translationXFraction,
            transitionOffsetY = trans.translationYFraction,
            transitionRotationDegrees = trans.rotationDegrees,
            transitionRadialBlur = trans.radialBlur,
            transitionLumaBurn = trans.lumaBurn,
            transitionMirrorEdges = trans.mirrorEdges,
            transitionSwirl = trans.swirlStrength,
            transitionRipple = trans.rippleStrength,
            transitionPixelate = trans.pixelateStrength,
            transitionPrismSplit = trans.prismSplit,
            transitionGlMode = trans.glTransitionMode,
            transitionGlProgress = trans.glTransitionProgress,
        ).sanitized()
    }


    fun mergeFx(fx: ColorGradeParams?): ColorGradeParams {
        if (fx == null || fx.isIdentity) return this
        val b = sanitized()
        val f = fx.sanitized()
        return b.copy(
            look = if (f.look != StudioLook.NONE) f.look else b.look,
            lookIntensity = if (f.look != StudioLook.NONE) f.lookIntensity else b.lookIntensity,
            brightness = clampSigned(b.brightness + f.brightness),
            contrast = clampSigned(b.contrast + f.contrast),
            saturation = clampSigned(b.saturation + f.saturation),
            warmth = clampSigned(b.warmth + f.warmth),
            tint = clampSigned(b.tint + f.tint),
            hue = (b.hue + f.hue).let { raw ->
                var w = raw % 360f
                if (w > 180f) w -= 360f
                if (w < -180f) w += 360f
                w
            },
            highlights = clampSigned(b.highlights + f.highlights),
            shadows = clampSigned(b.shadows + f.shadows),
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
            motionBlurIntensity = maxOf(b.motionBlurIntensity, f.motionBlurIntensity),
            motionBlurAngleDegrees = if (f.motionBlurIntensity > b.motionBlurIntensity) f.motionBlurAngleDegrees else b.motionBlurAngleDegrees,
            fxRegionLeft = f.fxRegionLeft,
            fxRegionTop = f.fxRegionTop,
            fxRegionRight = f.fxRegionRight,
            fxRegionBottom = f.fxRegionBottom,
            glowIntensity = maxOf(b.glowIntensity, f.glowIntensity),
            glowRadius = if (f.glowIntensity > b.glowIntensity) f.glowRadius else b.glowRadius,
            glowThreshold = if (f.glowIntensity > b.glowIntensity) f.glowThreshold else b.glowThreshold,
            glowColorR = if (f.glowIntensity > 0.001f) f.glowColorR else b.glowColorR,
            glowColorG = if (f.glowIntensity > 0.001f) f.glowColorG else b.glowColorG,
            glowColorB = if (f.glowIntensity > 0.001f) f.glowColorB else b.glowColorB,
        ).sanitized()
    }


    val isIdentity: Boolean
        get() = sanitized().let {
            (look == StudioLook.NONE || it.lookIntensity <= 0.001f) &&
                it.brightness == 0f && it.contrast == 0f && it.saturation == 0f &&
                it.warmth == 0f && it.tint == 0f && it.hue == 0f && it.highlights == 0f &&
                it.shadows == 0f && it.vignette == 0f && it.sharpen == 0f &&
                it.filmGrain == 0f && it.halation == 0f && it.halftone == 0f && it.glowIntensity <= 0.001f &&
                it.flowWarp == 0f && it.flowAura == 0f &&
                it.selectiveHueStrength == 0f && it.crtRetro == 0f && it.slitScan == 0f &&
                it.motionBlurIntensity == 0f && it.fadeScrimAlpha == 0f &&
                it.transitionScale == 1f && it.transitionOffsetX == 0f && it.transitionOffsetY == 0f && it.transitionRotationDegrees == 0f &&
                it.transitionRadialBlur == 0f && it.transitionLumaBurn == 0f && !it.transitionMirrorEdges &&
                it.transitionSwirl == 0f && it.transitionRipple == 0f &&
                it.transitionPixelate == 0f && it.transitionPrismSplit == 0f &&
                it.transitionGlMode == ClipTransitionTransform.GL_MODE_NONE &&
                it.transitionGlProgress == 0f
        }


    fun lookLift(): FloatArray = when (look) {
        StudioLook.NONE -> floatArrayOf(0f, 0f, 0f)
        StudioLook.CINEMA -> floatArrayOf(0.015f, 0.025f, 0.065f)
        StudioLook.VINTAGE -> floatArrayOf(0.080f, 0.055f, 0.015f)
        StudioLook.NOIR -> floatArrayOf(0.015f, 0.015f, 0.015f)
        StudioLook.CYBER_NEON -> floatArrayOf(0.060f, 0.000f, 0.110f)
        StudioLook.MOODY -> floatArrayOf(0.005f, 0.020f, 0.055f)
        StudioLook.WARM -> floatArrayOf(0.075f, 0.035f, -0.015f)
        StudioLook.COOL -> floatArrayOf(-0.015f, 0.030f, 0.085f)
        StudioLook.VIVID -> floatArrayOf(0.015f, 0.015f, 0.015f)
        StudioLook.MATTE -> floatArrayOf(0.095f, 0.095f, 0.105f)
        StudioLook.SEPIA -> floatArrayOf(0.090f, 0.055f, 0.005f)
        StudioLook.POSTERIZE -> floatArrayOf(0.020f, 0.020f, 0.020f)
        StudioLook.SOLARIZE -> floatArrayOf(0.040f, 0.010f, 0.080f)
        StudioLook.DUOTONE_CYBER -> floatArrayOf(0.090f, 0.010f, 0.140f)
        StudioLook.DUOTONE_SUNSET -> floatArrayOf(0.140f, 0.045f, 0.010f)
        StudioLook.THERMAL -> floatArrayOf(0.120f, 0.020f, -0.040f)
        StudioLook.XRAY -> floatArrayOf(-0.040f, 0.060f, 0.120f)
        StudioLook.POP_ART -> floatArrayOf(0.030f, 0.015f, 0.030f)
        else -> floatArrayOf(0f, 0f, 0f)
    }


    fun lookGain(): FloatArray = when (look) {
        StudioLook.NONE -> floatArrayOf(1f, 1f, 1f)
        StudioLook.CINEMA -> floatArrayOf(1.10f, 1.00f, 0.90f)
        StudioLook.VINTAGE -> floatArrayOf(1.14f, 1.00f, 0.78f)
        StudioLook.NOIR -> floatArrayOf(1.08f, 1.08f, 1.08f)
        StudioLook.CYBER_NEON -> floatArrayOf(1.05f, 0.94f, 1.24f)
        StudioLook.MOODY -> floatArrayOf(0.86f, 0.94f, 1.12f)
        StudioLook.WARM -> floatArrayOf(1.18f, 1.02f, 0.80f)
        StudioLook.COOL -> floatArrayOf(0.82f, 1.02f, 1.20f)
        StudioLook.VIVID -> floatArrayOf(1.08f, 1.08f, 1.08f)
        StudioLook.MATTE -> floatArrayOf(0.88f, 0.88f, 0.88f)
        StudioLook.SEPIA -> floatArrayOf(1.16f, 0.98f, 0.72f)
        StudioLook.POSTERIZE -> floatArrayOf(1.14f, 1.14f, 1.14f)
        StudioLook.SOLARIZE -> floatArrayOf(1.12f, 0.92f, 1.22f)
        StudioLook.DUOTONE_CYBER -> floatArrayOf(1.18f, 0.82f, 1.28f)
        StudioLook.DUOTONE_SUNSET -> floatArrayOf(1.26f, 0.96f, 0.70f)
        StudioLook.THERMAL -> floatArrayOf(1.32f, 0.95f, 0.65f)
        StudioLook.XRAY -> floatArrayOf(0.65f, 1.10f, 1.32f)
        StudioLook.POP_ART -> floatArrayOf(1.16f, 1.12f, 1.16f)
        else -> floatArrayOf(1f, 1f, 1f)
    }


    fun lookSaturation(): Float = when (look) {
        StudioLook.NONE -> 1f
        StudioLook.CINEMA -> 0.88f
        StudioLook.VINTAGE -> 0.72f
        StudioLook.NOIR -> 0f
        StudioLook.CYBER_NEON -> 1.45f
        StudioLook.MOODY -> 0.74f
        StudioLook.WARM -> 1.18f
        StudioLook.COOL -> 0.92f
        StudioLook.VIVID -> 1.55f
        StudioLook.MATTE -> 0.78f
        StudioLook.SEPIA -> 0.35f
        StudioLook.POSTERIZE -> 1.45f
        StudioLook.SOLARIZE -> 1.35f
        StudioLook.DUOTONE_CYBER -> 1.50f
        StudioLook.DUOTONE_SUNSET -> 1.45f
        StudioLook.THERMAL -> 1.60f
        StudioLook.XRAY -> 0.40f
        StudioLook.POP_ART -> 1.70f
        else -> 1f
    }


    fun lookContrast(): Float = when (look) {
        StudioLook.NOIR -> 1.32f
        StudioLook.CINEMA -> 1.18f
        StudioLook.MOODY -> 1.16f
        StudioLook.MATTE -> 0.82f
        StudioLook.VIVID -> 1.15f
        StudioLook.POSTERIZE -> 1.35f
        StudioLook.SOLARIZE -> 1.30f
        StudioLook.THERMAL -> 1.35f
        StudioLook.XRAY -> 1.28f
        StudioLook.POP_ART -> 1.38f
        else -> 1f
    }

    /** Special GPU look mode for non-linear creative filters (0 = standard lift/gain/sat/contrast). */
    fun lookSpecialMode(): Float = when (look) {
        StudioLook.SEPIA -> 1f
        StudioLook.POSTERIZE -> 2f
        StudioLook.NEGATIVE -> 3f
        StudioLook.SOLARIZE -> 4f
        StudioLook.DUOTONE_CYBER -> 5f
        StudioLook.DUOTONE_SUNSET -> 6f
        StudioLook.THERMAL -> 7f
        StudioLook.XRAY -> 8f
        StudioLook.POP_ART -> 9f
        else -> 0f
    }
}


/** GPU chroma key snapshot; updated lock-free on the persistent per-player effect. */
data class ChromaKeyParams(
    val enabled: Boolean = false,
    val keyColorArgb: Int = STUDIO_GREEN,
    val similarity: Float = 0.40f,
    val smoothness: Float = 0.08f,
    val spillSuppression: Float = 0.50f,
    val edgeChoke: Float = 0f,
    val edgeFeather: Float = 0f,
    val blendMode: OverlayBlendMode = OverlayBlendMode.NORMAL,
) {
    fun sanitized(): ChromaKeyParams = copy(
        similarity = if (similarity.isFinite()) similarity.coerceIn(0.01f, 1f) else 0.40f,
        smoothness = if (smoothness.isFinite()) smoothness.coerceIn(0f, 0.5f) else 0.08f,
        spillSuppression = clamp01(spillSuppression),
        edgeChoke = clampSigned(edgeChoke),
        edgeFeather = clamp01(edgeFeather),
    )


    fun keyRgb(): FloatArray {
        val r = ((keyColorArgb shr 16) and 0xFF) / 255f
        val g = ((keyColorArgb shr 8) and 0xFF) / 255f
        val b = (keyColorArgb and 0xFF) / 255f
        return floatArrayOf(r, g, b)
    }


    companion object {
        const val STUDIO_GREEN: Int = 0xFF00FF00.toInt()
        const val BROADCAST_BLUE: Int = 0xFF0000FF.toInt()
    }
}


/**
 * Immutable Raindrop-on-Glass snapshot. All animation is driven strictly from
 * presentationTimeUs (never wall clock) so scrubbing moves rain forward/backward deterministically
 * and preview matches the exported MP4 frame-for-frame.
 */
data class RainGlassParams(
    val enabled: Boolean = false,
    val density: Float = 0.6f,
    val dropSize: Float = 1.0f,
    val fallSpeed: Float = 1.0f,
    val refraction: Float = 0.7f,
    val fogBlur: Float = 0.5f,
    val gloss: Float = 0.7f,
    val blurType: RainBlurType = RainBlurType.GLASS,
    val preset: RainGlassPreset = RainGlassPreset.MIDNIGHT_RAIN,
) {
    fun sanitized(): RainGlassParams = copy(
        density = clamp01(density),
        dropSize = if (dropSize.isFinite()) dropSize.coerceIn(0.5f, 2.0f) else 1f,
        fallSpeed = if (fallSpeed.isFinite()) fallSpeed.coerceIn(0f, 2.5f) else 1f,
        refraction = if (refraction.isFinite()) refraction.coerceIn(0f, 1.5f) else 0f,
        fogBlur = if (fogBlur.isFinite()) fogBlur.coerceIn(0f, 2.0f) else 0f,
        gloss = if (gloss.isFinite()) gloss.coerceIn(0f, 1.5f) else 0f,
    )

    fun windSlant(): Float = when (preset) {
        RainGlassPreset.SOFT_MIST -> 0.00f
        RainGlassPreset.MIDNIGHT_RAIN -> 0.06f
        RainGlassPreset.HEAVY_STORM -> 0.26f
        RainGlassPreset.CLEAR_DROPS -> 0.00f
    }

    fun streakBoost(): Float = when (preset) {
        RainGlassPreset.SOFT_MIST -> 0.60f
        RainGlassPreset.MIDNIGHT_RAIN -> 1.15f
        RainGlassPreset.HEAVY_STORM -> 1.65f
        RainGlassPreset.CLEAR_DROPS -> 0.85f
    }

    fun microBoost(): Float = when (preset) {
        RainGlassPreset.SOFT_MIST -> 1.55f
        RainGlassPreset.MIDNIGHT_RAIN -> 1.00f
        RainGlassPreset.HEAVY_STORM -> 1.30f
        RainGlassPreset.CLEAR_DROPS -> 0.45f
    }

    fun fogTint(): FloatArray = when (preset) {
        RainGlassPreset.SOFT_MIST -> TINT_SOFT_MIST
        RainGlassPreset.MIDNIGHT_RAIN -> TINT_MIDNIGHT_RAIN
        RainGlassPreset.HEAVY_STORM -> TINT_HEAVY_STORM
        RainGlassPreset.CLEAR_DROPS -> TINT_CLEAR_DROPS
    }


    companion object {
        private val TINT_SOFT_MIST = floatArrayOf(0.95f, 0.97f, 1.01f)
        private val TINT_MIDNIGHT_RAIN = floatArrayOf(0.84f, 0.90f, 1.07f)
        private val TINT_HEAVY_STORM = floatArrayOf(0.81f, 0.87f, 0.97f)
        private val TINT_CLEAR_DROPS = floatArrayOf(1.00f, 1.00f, 1.00f)

        fun fromPreset(preset: RainGlassPreset): RainGlassParams {
            val cfg = RainGlassConfig.forPreset(preset = preset, enabled = true).sanitized()
            return RainGlassParams(
                enabled = cfg.enabled,
                density = cfg.density,
                dropSize = cfg.dropSize,
                fallSpeed = cfg.fallSpeed,
                refraction = cfg.refraction,
                fogBlur = cfg.fogBlur,
                gloss = cfg.gloss,
                blurType = cfg.blurType,
                preset = cfg.preset,
            ).sanitized()
        }
    }
}




/** Immutable GPU Highlight Bloom / Glow snapshot shared 1:1 between preview and export. */
data class GlowParams(
    val enabled: Boolean = false,
    val scattering: Float = 7.0f,
    val threshold: Float = 0.45f,
    val intensity: Float = 1.5f,
    val glowColorArgb: Int = GlowConfig.DEFAULT_GLOW_COLOR_ARGB,
) {
    val isActive: Boolean
        get() = enabled && intensity > 0.001f && threshold < 0.999f

    fun sanitized(): GlowParams = copy(
        scattering = if (scattering.isFinite()) scattering.coerceIn(0f, 15.0f) else 7.0f,
        threshold = clamp01(threshold),
        intensity = if (intensity.isFinite()) intensity.coerceIn(0f, 100.0f) else 0f,
    )

    fun colorRgb(): FloatArray {
        val r = ((glowColorArgb shr 16) and 0xFF) / 255f
        val g = ((glowColorArgb shr 8) and 0xFF) / 255f
        val b = (glowColorArgb and 0xFF) / 255f
        return floatArrayOf(r, g, b)
    }

    companion object {
        val DISABLED = GlowParams(enabled = false)
    }
}

/** Immutable GPU 3D `.cube` LUT snapshot shared 1:1 between preview and export. */
data class CubeLutParams(
    val enabled: Boolean = false,
    val lutId: String = "",
    val intensity: Float = 1f,
) {
    val isActive: Boolean
        get() = enabled && lutId.isNotBlank() && intensity > 0.001f

    fun sanitized(): CubeLutParams {
        val trimmed = lutId.trim()
        val safeId = if (SAFE_LUT_ID_REGEX.matches(trimmed)) trimmed else ""
        val safeIntensity = clamp01(intensity)
        return copy(
            enabled = enabled && safeId.isNotEmpty() && safeIntensity > 0.001f,
            lutId = safeId,
            intensity = safeIntensity,
        )
    }

    companion object {
        private val SAFE_LUT_ID_REGEX = Regex("^[a-z0-9_-]{1,64}$")
        val DISABLED = CubeLutParams(enabled = false)
    }
}

/** Deterministic shader timebase helpers shared by preview and export. */
object RainGlassTimeline {
    private const val WRAP_US: Long = 3_600_000_000L // 1 h wrap keeps mediump float precision


    fun shaderTimeSeconds(presentationTimeUs: Long): Float {
        val wrapped = ((presentationTimeUs % WRAP_US) + WRAP_US) % WRAP_US
        return wrapped.toFloat() / 1_000_000f
    }
}


internal fun clamp01(value: Float): Float =
    if (value.isFinite()) value.coerceIn(0f, 1f) else 0f


internal fun clampSigned(value: Float): Float =
    if (value.isFinite()) value.coerceIn(-1f, 1f) else 0f
