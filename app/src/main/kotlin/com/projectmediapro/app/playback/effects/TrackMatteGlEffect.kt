package com.projectmediapro.app.playback.effects

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.projectmediapro.core.model.TrackMatteConfig
import com.projectmediapro.core.model.TrackMatteMode

/**
 * Pure-JVM mirror of [TrackMatteGlEffect.FRAGMENT_SHADER] math so unit tests can verify
 * Alpha Matte, Alpha Inverted, Luma Matte, and Luma Inverted boundaries deterministically.
 */
object TrackMatteMath {

    fun modeIndex(mode: TrackMatteMode): Float = when (mode) {
        TrackMatteMode.NONE -> 0f
        TrackMatteMode.ALPHA -> 1f
        TrackMatteMode.ALPHA_INVERTED -> 2f
        TrackMatteMode.LUMA -> 3f
        TrackMatteMode.LUMA_INVERTED -> 4f
    }

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val denom = edge1 - edge0
        if (denom <= 1e-6f) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / denom).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Evaluates output premultiplied alpha for a single pixel matching the GLES 2.0 fragment shader.
     * Inputs [r], [g], [b] are premultiplied RGB in `[0, 1]` and [a] is alpha in `[0, 1]`.
     */
    fun evaluateOutputAlpha(
        r: Float,
        g: Float,
        b: Float,
        a: Float,
        params: TrackMatteParams,
    ): Float {
        val safe = params.sanitized()
        if (!safe.isActive) return a.coerceIn(0f, 1f)
        val clampedA = a.coerceIn(0f, 1f)
        val sr = if (clampedA > 0.001f) (r / clampedA).coerceIn(0f, 1f) else 0f
        val sg = if (clampedA > 0.001f) (g / clampedA).coerceIn(0f, 1f) else 0f
        val sb = if (clampedA > 0.001f) (b / clampedA).coerceIn(0f, 1f) else 0f
        val isLuma = safe.mode == TrackMatteMode.LUMA || safe.mode == TrackMatteMode.LUMA_INVERTED
        val isInverted = safe.mode == TrackMatteMode.ALPHA_INVERTED || safe.mode == TrackMatteMode.LUMA_INVERTED
        val rawSig = if (isLuma) {
            (0.2126f * sr + 0.7152f * sg + 0.0722f * sb) * clampedA
        } else {
            clampedA
        }
        val shaped = ((rawSig - 0.5f) * safe.contrast + 0.5f).coerceIn(0f, 1f)
        val center = (safe.threshold - safe.choke).coerceIn(0f, 1f)
        val halfF = safe.feather.coerceAtLeast(0.002f)
        val edge0 = (center - halfF).coerceAtLeast(0f)
        val edge1 = (center + halfF).coerceAtMost(1f).coerceAtLeast(edge0 + 0.0001f)
        var matte = smoothstep(edge0, edge1, shaped)
        if (isInverted) matte = 1f - matte
        return if (safe.mode == TrackMatteMode.ALPHA_INVERTED) {
            // Upstream premultiplied pixels with a <= 0.001 have zero recoverable RGB; keep them
            // transparent rather than turning cutout regions into opaque black.
            if (clampedA > 0.001f) matte.coerceIn(0f, 1f) else 0f
        } else {
            (matte * clampedA).coerceIn(0f, 1f)
        }
    }
}

/**
 * Runtime GLES 2.0 parameters for [TrackMatteGlEffect].
 */
data class TrackMatteParams(
    val mode: TrackMatteMode = TrackMatteMode.NONE,
    val threshold: Float = TrackMatteConfig.DEFAULT_THRESHOLD,
    val feather: Float = TrackMatteConfig.DEFAULT_FEATHER,
    val choke: Float = 0f,
    val contrast: Float = TrackMatteConfig.DEFAULT_CONTRAST,
) {
    val isActive: Boolean
        get() = mode != TrackMatteMode.NONE

    fun sanitized(): TrackMatteParams = TrackMatteParams(
        mode = mode,
        threshold = if (threshold.isFinite()) threshold.coerceIn(0f, 1f) else TrackMatteConfig.DEFAULT_THRESHOLD,
        feather = if (feather.isFinite()) {
            feather.coerceIn(TrackMatteConfig.MIN_FEATHER, TrackMatteConfig.MAX_FEATHER)
        } else {
            TrackMatteConfig.DEFAULT_FEATHER
        },
        choke = if (choke.isFinite()) {
            choke.coerceIn(TrackMatteConfig.MIN_CHOKE, TrackMatteConfig.MAX_CHOKE)
        } else {
            0f
        },
        contrast = if (contrast.isFinite()) {
            contrast.coerceIn(TrackMatteConfig.MIN_CONTRAST, TrackMatteConfig.MAX_CONTRAST)
        } else {
            TrackMatteConfig.DEFAULT_CONTRAST
        },
    )

    companion object {
        val DISABLED = TrackMatteParams(mode = TrackMatteMode.NONE)

        fun fromConfig(config: TrackMatteConfig?): TrackMatteParams {
            if (config == null) return DISABLED
            val safe = config.sanitized()
            if (safe.isIdentity) return DISABLED
            return TrackMatteParams(
                mode = safe.mode,
                threshold = safe.threshold,
                feather = safe.feather,
                choke = safe.choke,
                contrast = safe.contrast,
            ).sanitized()
        }
    }
}

/**
 * Single-pass real-time GLES 2.0 Track Matte effect (Alpha Matte, Alpha Inverted, Luma Matte,
 * Luma Inverted) shared 1:1 between live preview and Media3 export.
 *
 * Outputs premultiplied alpha so downstream [LayerStyleGlEffect] and [CanvasBackgroundGlEffect]
 * composite cleanly without dark edge fringes.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class TrackMatteGlEffect(
    private val paramsProvider: ((Long) -> TrackMatteParams)? = null,
) : GlEffect {

    @Volatile
    private var params: TrackMatteParams = TrackMatteParams.DISABLED

    fun update(params: TrackMatteParams) {
        this.params = params.sanitized()
    }

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        Program(useHdr)

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false

    private inner class Program(useHdr: Boolean) :
        BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

        private val glProgram: GlProgram = GlProgram(
            LiveColorGradeGlEffect.VERTEX_SHADER,
            FRAGMENT_SHADER,
        ).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
            setBufferAttribute(
                "aTexCoords",
                LiveColorGradeGlEffect.TEXTURE_COORDS,
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size =
            Size(inputWidth.coerceAtLeast(1), inputHeight.coerceAtLeast(1))

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val p = paramsProvider?.invoke(presentationTimeUs) ?: params
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setFloatUniform("uMode", TrackMatteMath.modeIndex(p.mode))
                glProgram.setFloatUniform("uThreshold", p.threshold)
                glProgram.setFloatUniform("uFeather", p.feather)
                glProgram.setFloatUniform("uChoke", p.choke)
                glProgram.setFloatUniform("uContrast", p.contrast)
                glProgram.bindAttributesAndUniforms()
                GlUtil.clearFocusedBuffers()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            glProgram.delete()
            super.release()
        }
    }

    companion object {
        const val FRAGMENT_SHADER: String =
            "#ifdef GL_FRAGMENT_PRECISION_HIGH\n" +
                "precision highp float;\n" +
                "#else\n" +
                "precision mediump float;\n" +
                "#endif\n" +
                "varying vec2 vTexCoord;\n" +
                "uniform sampler2D uTexSampler;\n" +
                "uniform float uMode;\n" +
                "uniform float uThreshold;\n" +
                "uniform float uFeather;\n" +
                "uniform float uChoke;\n" +
                "uniform float uContrast;\n" +
                "void main() {\n" +
                "  vec2 uv = clamp(vTexCoord, 0.0, 1.0);\n" +
                "  vec4 tex = texture2D(uTexSampler, uv);\n" +
                "  if (uMode < 0.5) {\n" +
                "    gl_FragColor = tex;\n" +
                "    return;\n" +
                "  }\n" +
                "  float a = clamp(tex.a, 0.0, 1.0);\n" +
                "  vec3 straightRgb = a > 0.001 ? clamp(tex.rgb / a, 0.0, 1.0) : vec3(0.0);\n" +
                "  float rawSig = (uMode > 2.5)\n" +
                "    ? dot(straightRgb, vec3(0.2126, 0.7152, 0.0722)) * a\n" +
                "    : a;\n" +
                "  float shaped = clamp((rawSig - 0.5) * uContrast + 0.5, 0.0, 1.0);\n" +
                "  float center = clamp(uThreshold - uChoke, 0.0, 1.0);\n" +
                "  float halfF = max(uFeather, 0.002);\n" +
                "  float edge0 = max(0.0, center - halfF);\n" +
                "  float edge1 = max(min(1.0, center + halfF), edge0 + 0.0001);\n" +
                "  float matte = smoothstep(edge0, edge1, shaped);\n" +
                "  if ((uMode > 1.5 && uMode < 2.5) || uMode > 3.5) {\n" +
                "    matte = 1.0 - matte;\n" +
                "  }\n" +
                "  float outAlpha = (uMode > 1.5 && uMode < 2.5)\n" +
                "    ? (a > 0.001 ? clamp(matte, 0.0, 1.0) : 0.0)\n" +
                "    : clamp(matte * a, 0.0, 1.0);\n" +
                "  gl_FragColor = vec4(straightRgb * outAlpha, outAlpha);\n" +
                "}\n"

        val FRAGMENT_UNIFORMS: Set<String> = setOf(
            "uTexSampler",
            "uMode",
            "uThreshold",
            "uFeather",
            "uChoke",
            "uContrast",
        )
    }
}
