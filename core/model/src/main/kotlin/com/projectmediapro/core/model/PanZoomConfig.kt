package com.projectmediapro.core.model

import kotlinx.serialization.Serializable
import kotlin.math.abs

/**
 * KineMaster-style Pan & Zoom (Ken Burns) configuration for main-track video and photo clips.
 * Allows independent Start and End screen zoom/position or locking them together ([linked]).
 */
@Serializable
data class PanZoomConfig(
    val startScale: Float = DEFAULT_SCALE,
    val startOffsetX: Float = 0f,
    val startOffsetY: Float = 0f,
    val endScale: Float = DEFAULT_SCALE,
    val endOffsetX: Float = 0f,
    val endOffsetY: Float = 0f,
    val linked: Boolean = false,
) {
    val isIdentity: Boolean
        get() = !linked &&
            abs(startScale - 1f) < EPSILON &&
            abs(endScale - 1f) < EPSILON &&
            abs(startOffsetX) < EPSILON &&
            abs(startOffsetY) < EPSILON &&
            abs(endOffsetX) < EPSILON &&
            abs(endOffsetY) < EPSILON

    fun sanitized(): PanZoomConfig {
        val sScale = cleanFinite(startScale, DEFAULT_SCALE).coerceIn(MIN_SCALE, MAX_SCALE)
        val sX = cleanFinite(startOffsetX, 0f).coerceIn(MIN_OFFSET, MAX_OFFSET)
        val sY = cleanFinite(startOffsetY, 0f).coerceIn(MIN_OFFSET, MAX_OFFSET)
        val eScale = if (linked) sScale else cleanFinite(endScale, DEFAULT_SCALE).coerceIn(MIN_SCALE, MAX_SCALE)
        val eX = if (linked) sX else cleanFinite(endOffsetX, 0f).coerceIn(MIN_OFFSET, MAX_OFFSET)
        val eY = if (linked) sY else cleanFinite(endOffsetY, 0f).coerceIn(MIN_OFFSET, MAX_OFFSET)
        return copy(
            startScale = sScale,
            startOffsetX = sX,
            startOffsetY = sY,
            endScale = eScale,
            endOffsetX = eX,
            endOffsetY = eY,
        )
    }

    /** Evaluates smooth linear interpolation between Start and End at normalized [progress] in `[0, 1]`. */
    fun evaluateAt(progress: Float): EvaluatedPanZoom {
        val safe = sanitized()
        val t = if (progress.isNaN() || progress.isInfinite()) 0f else progress.coerceIn(0f, 1f)
        return EvaluatedPanZoom(
            scale = safe.startScale + (safe.endScale - safe.startScale) * t,
            offsetXFraction = safe.startOffsetX + (safe.endOffsetX - safe.startOffsetX) * t,
            offsetYFraction = safe.startOffsetY + (safe.endOffsetY - safe.startOffsetY) * t,
        )
    }

    companion object {
        const val DEFAULT_SCALE: Float = 1.0f
        const val MIN_SCALE: Float = 1.0f
        const val MAX_SCALE: Float = 4.0f
        const val MIN_OFFSET: Float = -1.0f
        const val MAX_OFFSET: Float = 1.0f
        private const val EPSILON: Float = 0.001f

        private fun cleanFinite(value: Float, fallback: Float): Float =
            if (value.isNaN() || value.isInfinite()) fallback else value
    }
}

data class EvaluatedPanZoom(
    val scale: Float = 1f,
    val offsetXFraction: Float = 0f,
    val offsetYFraction: Float = 0f,
) {
    companion object {
        val IDENTITY = EvaluatedPanZoom()
    }
}
