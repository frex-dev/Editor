package com.projectmediapro.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class TextFontFamily {
    SANS,
    SERIF,
    MONOSPACE,
    CONDENSED,
}

@Serializable
enum class TextAlignment {
    LEFT,
    CENTER,
    RIGHT,
}

@Serializable
data class TextOverlayStyle(
    val fontFamily: TextFontFamily = TextFontFamily.SANS,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val textSizeFraction: Float = DEFAULT_TEXT_SIZE_FRACTION,
    val textColorArgb: Long = COLOR_WHITE,
    val strokeColorArgb: Long = COLOR_BLACK,
    val strokeWidthFraction: Float = DEFAULT_STROKE_WIDTH_FRACTION,
    val backgroundColorArgb: Long = COLOR_BG_DARK_GLASS,
    val hasBackground: Boolean = false,
    val backgroundPaddingHFraction: Float = DEFAULT_BG_PADDING_H_FRACTION,
    val backgroundPaddingVFraction: Float = DEFAULT_BG_PADDING_V_FRACTION,
    val hasShadow: Boolean = false,
    val shadowColorArgb: Long = COLOR_SHADOW_TRANSLUCENT,
    val shadowBlurRadius: Float = DEFAULT_SHADOW_BLUR_RADIUS,
    val shadowOffsetX: Float = DEFAULT_SHADOW_OFFSET,
    val shadowOffsetY: Float = DEFAULT_SHADOW_OFFSET,
    val alignment: TextAlignment = TextAlignment.CENTER,
    val letterSpacingEm: Float = DEFAULT_LETTER_SPACING_EM,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val aspectRatioLocked: Boolean = true,
    val outerGlowEnabled: Boolean = false,
    val outerGlowColorArgb: Long = COLOR_DEFAULT_OUTER_GLOW,
    val outerGlowRadius: Float = DEFAULT_OUTER_GLOW_RADIUS,
    val outerGlowStrength: Float = DEFAULT_OUTER_GLOW_STRENGTH,
    val innerGlowEnabled: Boolean = false,
    val innerGlowColorArgb: Long = COLOR_WHITE,
    val innerGlowRadius: Float = DEFAULT_INNER_GLOW_RADIUS,
    val innerGlowStrength: Float = DEFAULT_INNER_GLOW_STRENGTH,
    val is3dEnabled: Boolean = false,
    val depth3d: Float = DEFAULT_3D_DEPTH,
    val angle3dDegrees: Float = DEFAULT_3D_ANGLE_DEGREES,
    val color3dArgb: Long = COLOR_DEFAULT_3D,
    val customFontPath: String? = null,
    val rangeAnimator: TextRangeAnimatorConfig? = null,
    val curveAmount: Float = 0f,
) {
    val fontSizeSp: Float
        get() {
            val safe = if (textSizeFraction.isFinite()) textSizeFraction else DEFAULT_TEXT_SIZE_FRACTION
            return (safe * 360f).coerceIn(12f, 56f)
        }

    fun sanitized(): TextOverlayStyle = copy(
        textSizeFraction = if (textSizeFraction.isNaN() || textSizeFraction.isInfinite()) {
            DEFAULT_TEXT_SIZE_FRACTION
        } else {
            textSizeFraction.coerceIn(MIN_TEXT_SIZE_FRACTION, MAX_TEXT_SIZE_FRACTION)
        },
        strokeWidthFraction = if (strokeWidthFraction.isNaN() || strokeWidthFraction.isInfinite()) {
            DEFAULT_STROKE_WIDTH_FRACTION
        } else {
            strokeWidthFraction.coerceIn(MIN_STROKE_WIDTH_FRACTION, MAX_STROKE_WIDTH_FRACTION)
        },
        backgroundPaddingHFraction = if (backgroundPaddingHFraction.isFinite()) {
            backgroundPaddingHFraction.coerceIn(0f, 0.25f)
        } else {
            DEFAULT_BG_PADDING_H_FRACTION
        },
        backgroundPaddingVFraction = if (backgroundPaddingVFraction.isFinite()) {
            backgroundPaddingVFraction.coerceIn(0f, 0.18f)
        } else {
            DEFAULT_BG_PADDING_V_FRACTION
        },
        shadowBlurRadius = if (shadowBlurRadius.isFinite()) shadowBlurRadius.coerceIn(0f, 24f) else DEFAULT_SHADOW_BLUR_RADIUS,
        shadowOffsetX = if (shadowOffsetX.isFinite()) shadowOffsetX.coerceIn(-16f, 16f) else DEFAULT_SHADOW_OFFSET,
        shadowOffsetY = if (shadowOffsetY.isFinite()) shadowOffsetY.coerceIn(-16f, 16f) else DEFAULT_SHADOW_OFFSET,
        letterSpacingEm = if (letterSpacingEm.isNaN() || letterSpacingEm.isInfinite()) {
            DEFAULT_LETTER_SPACING_EM
        } else {
            letterSpacingEm.coerceIn(MIN_LETTER_SPACING_EM, MAX_LETTER_SPACING_EM)
        },
        scaleX = if (scaleX.isFinite()) scaleX.coerceIn(0.25f, 3.0f) else 1f,
        scaleY = if (scaleY.isFinite()) scaleY.coerceIn(0.25f, 3.0f) else 1f,
        outerGlowRadius = if (outerGlowRadius.isFinite()) outerGlowRadius.coerceIn(1f, 32f) else DEFAULT_OUTER_GLOW_RADIUS,
        outerGlowStrength = if (outerGlowStrength.isFinite()) outerGlowStrength.coerceIn(0f, 1f) else DEFAULT_OUTER_GLOW_STRENGTH,
        innerGlowRadius = if (innerGlowRadius.isFinite()) innerGlowRadius.coerceIn(1f, 24f) else DEFAULT_INNER_GLOW_RADIUS,
        innerGlowStrength = if (innerGlowStrength.isFinite()) innerGlowStrength.coerceIn(0f, 1f) else DEFAULT_INNER_GLOW_STRENGTH,
        depth3d = if (depth3d.isFinite()) depth3d.coerceIn(1f, 20f) else DEFAULT_3D_DEPTH,
        angle3dDegrees = if (angle3dDegrees.isFinite()) ((angle3dDegrees % 360f) + 360f) % 360f else DEFAULT_3D_ANGLE_DEGREES,
        customFontPath = customFontPath?.trim()?.takeIf { path ->
            path.isNotEmpty() &&
                '\u0000' !in path &&
                !path.split('/', '\\').any { it == ".." }
        },
        rangeAnimator = rangeAnimator?.sanitized()?.takeIf { it.isActive },
        curveAmount = if (curveAmount.isFinite()) curveAmount.coerceIn(-1f, 1f) else 0f,
    )

    companion object {
        const val DEFAULT_TEXT_SIZE_FRACTION: Float = 0.055f
        const val MIN_TEXT_SIZE_FRACTION: Float = 0.025f
        const val MAX_TEXT_SIZE_FRACTION: Float = 0.14f
        const val DEFAULT_STROKE_WIDTH_FRACTION: Float = 0.0f
        const val MIN_STROKE_WIDTH_FRACTION: Float = 0.0f
        const val MAX_STROKE_WIDTH_FRACTION: Float = 0.22f
        const val DEFAULT_LETTER_SPACING_EM: Float = 0.0f
        const val MIN_LETTER_SPACING_EM: Float = 0.0f
        const val MAX_LETTER_SPACING_EM: Float = 0.25f

        const val DEFAULT_BG_PADDING_H_FRACTION: Float = 0.04f
        const val DEFAULT_BG_PADDING_V_FRACTION: Float = 0.02f
        const val DEFAULT_SHADOW_BLUR_RADIUS: Float = 4f
        const val DEFAULT_SHADOW_OFFSET: Float = 2f
        const val DEFAULT_OUTER_GLOW_RADIUS: Float = 10f
        const val DEFAULT_OUTER_GLOW_STRENGTH: Float = 0.75f
        const val DEFAULT_INNER_GLOW_RADIUS: Float = 6f
        const val DEFAULT_INNER_GLOW_STRENGTH: Float = 0.65f
        const val DEFAULT_3D_DEPTH: Float = 6f
        const val DEFAULT_3D_ANGLE_DEGREES: Float = 135f

        const val COLOR_WHITE: Long = 0xFFFFFFFFL
        const val COLOR_BLACK: Long = 0xFF000000L
        const val COLOR_SHADOW_TRANSLUCENT: Long = 0x80000000L
        const val COLOR_DEFAULT_OUTER_GLOW: Long = 0xFF38BDF8L
        const val COLOR_DEFAULT_3D: Long = 0xFF1E293BL

        const val COLOR_BG_DARK_GLASS: Long = 0xB30B0F19L
    }
}
