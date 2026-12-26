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
import com.projectmediapro.core.model.FaceBlurStyle
import com.projectmediapro.core.model.FaceTrackConfig
import com.projectmediapro.core.model.FaceTrackEvaluator
import com.projectmediapro.core.model.FaceTrackSample

/**
 * Pure-JVM helper for [FaceBlurGlEffect] style indexing and elliptical feather mask verification.
 */
object FaceBlurMath {

    fun styleIndex(style: FaceBlurStyle): Float = when (style) {
        FaceBlurStyle.GAUSSIAN -> 0f
        FaceBlurStyle.PIXELATE -> 1f
        FaceBlurStyle.DARKEN -> 2f
    }

    /**
     * Evaluates smooth elliptical matte coverage in `[0, 1]` matching [FaceBlurGlEffect.FRAGMENT_SHADER].
     */
    fun evaluateEllipticalMask(
        uvX: Float,
        uvY: Float,
        centerX: Float,
        centerY: Float,
        radiusX: Float,
        radiusY: Float,
        feather: Float,
    ): Float {
        val rx = radiusX.coerceAtLeast(0.005f)
        val ry = radiusY.coerceAtLeast(0.005f)
        val dx = (uvX - centerX) / rx
        val dy = (uvY - centerY) / ry
        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
        val f = feather.coerceIn(0.02f, 0.60f)
        val edge0 = (1f - f).coerceAtLeast(0f)
        val edge1 = 1f + f * 0.5f
        val t = ((dist - edge0) / (edge1 - edge0).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
        return 1f - (t * t * (3f - 2f * t))
    }
}

/**
 * Runtime GLES 2.0 parameters for [FaceBlurGlEffect].
 */
data class FaceBlurParams(
    val enabled: Boolean = false,
    val samples: List<FaceTrackSample> = emptyList(),
    val style: FaceBlurStyle = FaceBlurStyle.GAUSSIAN,
    val strength: Float = FaceTrackConfig.DEFAULT_BLUR_STRENGTH,
    val feather: Float = FaceTrackConfig.DEFAULT_BLUR_FEATHER,
    val scale: Float = FaceTrackConfig.DEFAULT_BLUR_SCALE,
    val clipStartMs: Long = 0L,
) {
    val isActive: Boolean
        get() = enabled && samples.isNotEmpty() && strength > 0.001f

    fun sanitized(): FaceBlurParams = FaceBlurParams(
        enabled = enabled && samples.isNotEmpty(),
        samples = samples.take(FaceTrackConfig.MAX_SAMPLES).map { it.sanitized() }.sortedBy { it.timeMs },
        style = style,
        strength = if (strength.isFinite()) strength.coerceIn(0f, 1f) else FaceTrackConfig.DEFAULT_BLUR_STRENGTH,
        feather = if (feather.isFinite()) {
            feather.coerceIn(FaceTrackConfig.MIN_BLUR_FEATHER, FaceTrackConfig.MAX_BLUR_FEATHER)
        } else {
            FaceTrackConfig.DEFAULT_BLUR_FEATHER
        },
        scale = if (scale.isFinite()) {
            scale.coerceIn(FaceTrackConfig.MIN_BLUR_SCALE, FaceTrackConfig.MAX_BLUR_SCALE)
        } else {
            FaceTrackConfig.DEFAULT_BLUR_SCALE
        },
        clipStartMs = clipStartMs.coerceAtLeast(0L),
    )

    companion object {
        val DISABLED = FaceBlurParams(enabled = false)

        fun fromConfig(config: FaceTrackConfig?, clipStartMs: Long = 0L): FaceBlurParams {
            if (config == null) return DISABLED
            val safe = config.sanitized()
            if (!safe.hasActiveBlur) return DISABLED
            return FaceBlurParams(
                enabled = true,
                samples = safe.samples,
                style = safe.blurStyle,
                strength = safe.blurStrength,
                feather = safe.blurFeather,
                scale = safe.blurScale,
                clipStartMs = clipStartMs.coerceAtLeast(0L),
            )
        }
    }
}

/**
 * Single-pass real-time GLES 2.0 Auto Face Blur Track Matte effect (Gaussian, Pixelate, Darken)
 * driven by frozen [FaceTrackSample] keyframes (zero live AI during preview or export).
 *
 * Shared 1:1 between [StudioPlaybackEngine] and [Media3VideoExporter].
 */
@androidx.annotation.OptIn(UnstableApi::class)
class FaceBlurGlEffect(
    private val paramsProvider: ((Long) -> FaceBlurParams)? = null,
) : GlEffect {

    @Volatile
    private var params: FaceBlurParams = FaceBlurParams.DISABLED

    @Volatile
    private var liveLocalPosMs: Long = 0L

    fun update(params: FaceBlurParams) {
        this.params = params.sanitized()
    }

    fun updateLivePositionMs(localClipPosMs: Long) {
        this.liveLocalPosMs = localClipPosMs.coerceAtLeast(0L)
    }

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        Program(useHdr)

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false

    private inner class Program(useHdr: Boolean) :
        BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

        private val texelSize = FloatArray(2) { 1f / 1080f }
        private val faceCenter = FloatArray(2) { 0.5f }
        private val faceRadius = FloatArray(2) { 0.14f }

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

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            val w = inputWidth.coerceAtLeast(1)
            val h = inputHeight.coerceAtLeast(1)
            texelSize[0] = 1f / w.toFloat()
            texelSize[1] = 1f / h.toFloat()
            return Size(w, h)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val p = paramsProvider?.invoke(presentationTimeUs) ?: params
                val localMs = if (paramsProvider != null) {
                    (presentationTimeUs / 1_000L - p.clipStartMs).coerceAtLeast(0L)
                } else {
                    liveLocalPosMs
                }
                val sample = if (p.isActive) FaceTrackEvaluator.sampleAt(p.samples, localMs) else null
                val active = sample != null
                if (sample != null) {
                    faceCenter[0] = sample.centerX
                    faceCenter[1] = sample.centerY
                    faceRadius[0] = (sample.radiusX * p.scale).coerceIn(0.02f, 0.75f)
                    faceRadius[1] = (sample.radiusY * p.scale).coerceIn(0.02f, 0.75f)
                }

                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setFloatsUniform("uTexelSize", texelSize)
                glProgram.setFloatUniform("uEnabled", if (active) 1f else 0f)
                glProgram.setFloatsUniform("uFaceCenter", faceCenter)
                glProgram.setFloatsUniform("uFaceRadius", faceRadius)
                glProgram.setFloatUniform("uStyle", FaceBlurMath.styleIndex(p.style))
                glProgram.setFloatUniform("uStrength", p.strength)
                glProgram.setFloatUniform("uFeather", p.feather)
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
                "uniform vec2 uTexelSize;\n" +
                "uniform float uEnabled;\n" +
                "uniform vec2 uFaceCenter;\n" +
                "uniform vec2 uFaceRadius;\n" +
                "uniform float uStyle;\n" +
                "uniform float uStrength;\n" +
                "uniform float uFeather;\n" +
                "void main() {\n" +
                "  vec2 uv = clamp(vTexCoord, 0.0, 1.0);\n" +
                "  vec4 baseTex = texture2D(uTexSampler, uv);\n" +
                "  if (uEnabled < 0.5 || uStrength <= 0.001) {\n" +
                "    gl_FragColor = baseTex;\n" +
                "    return;\n" +
                "  }\n" +
                "  vec2 screenUv = vec2(uv.x, 1.0 - uv.y);\n" +
                "  vec2 rad = max(uFaceRadius, vec2(0.005));\n" +
                "  vec2 d = (screenUv - uFaceCenter) / rad;\n" +
                "  float dist = length(d);\n" +
                "  float f = clamp(uFeather, 0.02, 0.60);\n" +
                "  float edge0 = max(0.0, 1.0 - f);\n" +
                "  float edge1 = 1.0 + f * 0.5;\n" +
                "  float mask = 1.0 - smoothstep(edge0, edge1, dist);\n" +
                "  if (mask <= 0.001) {\n" +
                "    gl_FragColor = baseTex;\n" +
                "    return;\n" +
                "  }\n" +
                "  vec3 fxRgb = baseTex.rgb;\n" +
                "  if (uStyle > 1.5) {\n" +
                "    fxRgb = baseTex.rgb * (1.0 - clamp(uStrength, 0.0, 1.0));\n" +
                "  } else if (uStyle > 0.5) {\n" +
                "    float blockPx = mix(4.0, 34.0, clamp(uStrength, 0.0, 1.0));\n" +
                "    vec2 stepUv = max(uTexelSize * blockPx, vec2(0.001));\n" +
                "    vec2 qUv = clamp((floor(uv / stepUv) + 0.5) * stepUv, 0.0, 1.0);\n" +
                "    fxRgb = texture2D(uTexSampler, qUv).rgb;\n" +
                "  } else {\n" +
                "    vec2 blurRad = uTexelSize * mix(2.0, 22.0, clamp(uStrength, 0.0, 1.0));\n" +
                "    vec3 acc = baseTex.rgb;\n" +
                "    float wSum = 1.0;\n" +
                "    for (int i = 0; i < 12; i++) {\n" +
                "      float fi = float(i);\n" +
                "      float rNorm = sqrt((fi + 0.5) / 12.0);\n" +
                "      float ang = fi * 2.39996323;\n" +
                "      vec2 off = vec2(cos(ang), sin(ang)) * rNorm * blurRad;\n" +
                "      float w = 1.1 - 0.5 * rNorm;\n" +
                "      acc += texture2D(uTexSampler, clamp(uv + off, 0.0, 1.0)).rgb * w;\n" +
                "      wSum += w;\n" +
                "    }\n" +
                "    fxRgb = acc / max(wSum, 0.0001);\n" +
                "  }\n" +
                "  vec3 outRgb = mix(baseTex.rgb, fxRgb, mask);\n" +
                "  gl_FragColor = vec4(outRgb, baseTex.a);\n" +
                "}\n"

        val FRAGMENT_UNIFORMS: Set<String> = setOf(
            "uTexSampler",
            "uTexelSize",
            "uEnabled",
            "uFaceCenter",
            "uFaceRadius",
            "uStyle",
            "uStrength",
            "uFeather",
        )
    }
}
