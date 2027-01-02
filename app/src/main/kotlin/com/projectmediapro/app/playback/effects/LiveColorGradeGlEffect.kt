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
import kotlin.math.cos
import kotlin.math.sin


/**
 * ONE persistent lock-free live grade attached to preview ExoPlayer exactly once. Looks, LUT-style
 * lift/gain, brightness/contrast/saturation/warmth, directional shutter motion blur, transition
 * scrims, single-pass geometric/warp GL transitions (adapted from gl-transitions, MIT License,
 * https://github.com/gl-transitions/gl-transitions), and beat flash/glitch/glow all update through
 * immutable @Volatile snapshots — zero pipeline rebuilds, zero freezes, 60 FPS WYSIWYG identical to
 * the export grade pass.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class LiveColorGradeGlEffect(
    private val beatFxProvider: ((presentationTimeUs: Long) -> BeatFxSnapshot)? = null,
    private val paramsProvider: ((presentationTimeUs: Long) -> ColorGradeParams)? = null,
    private val onFrameSizeConfigured: ((width: Int, height: Int) -> Unit)? = null,
) : GlEffect {


    @Volatile
    private var params: ColorGradeParams = ColorGradeParams()


    @Volatile
    private var beat: BeatFxSnapshot = BeatFxSnapshot()


    fun update(params: ColorGradeParams) {
        this.params = params.sanitized()
    }


    fun updateBeat(beat: BeatFxSnapshot) {
        this.beat = beat.sanitized()
    }


    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram =
        Program(useHdr)


    private inner class Program(useHdr: Boolean) :
        BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {


        private val glProgram: GlProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
            setBufferAttribute(
                "aTexCoords",
                TEXTURE_COORDS,
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE,
            )
        }


        private var texelW: Float = 1f / 1920f
        private var texelH: Float = 1f / 1080f

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            texelW = 1f / inputWidth.coerceAtLeast(1).toFloat()
            texelH = 1f / inputHeight.coerceAtLeast(1).toFloat()
            if (inputWidth > 0 && inputHeight > 0) {
                onFrameSizeConfigured?.invoke(inputWidth, inputHeight)
            }
            return Size(inputWidth, inputHeight)
        }


        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val p = paramsProvider?.invoke(presentationTimeUs)?.sanitized() ?: params
                val fx = beatFxProvider?.invoke(presentationTimeUs)?.sanitized() ?: beat
                val angleRad = Math.toRadians(p.motionBlurAngleDegrees.toDouble())
                val blurScale = p.motionBlurIntensity * 0.012f
                val combinedScale = (p.transitionScale * fx.scale).coerceIn(0.25f, 4f)
                val combinedOffsetX = (p.transitionOffsetX + fx.translationXFraction).coerceIn(-2f, 2f)
                val combinedOffsetY = (p.transitionOffsetY + fx.translationYFraction).coerceIn(-2f, 2f)
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.setFloatsUniform("uLift", p.lookLift())
                glProgram.setFloatsUniform("uGain", p.lookGain())
                glProgram.setFloatUniform("uLookSat", p.lookSaturation())
                glProgram.setFloatUniform("uLookContrast", p.lookContrast())
                glProgram.setFloatUniform("uLookIntensity", if (p.look == StudioLook.NONE) 0f else p.lookIntensity)
                glProgram.setFloatUniform("uLookSpecialMode", p.lookSpecialMode())
                glProgram.setFloatUniform("uBrightness", p.brightness)
                glProgram.setFloatUniform("uContrast", p.contrast)
                glProgram.setFloatUniform("uSaturation", p.saturation)
                glProgram.setFloatUniform("uWarmth", p.warmth)
                glProgram.setFloatUniform("uTint", p.tint)
                glProgram.setFloatUniform("uHueRad", Math.toRadians(p.hue.toDouble()).toFloat())
                glProgram.setFloatUniform("uHighlights", p.highlights)
                glProgram.setFloatUniform("uShadows", p.shadows)
                glProgram.setFloatUniform("uVignette", p.vignette)
                glProgram.setFloatUniform("uSharpen", p.sharpen)
                glProgram.setFloatUniform("uFilmGrain", p.filmGrain)
                glProgram.setFloatUniform("uHalation", p.halation)
                glProgram.setFloatUniform("uHalftone", p.halftone)
                glProgram.setFloatUniform("uFlowWarp", p.flowWarp)
                glProgram.setFloatUniform("uFlowAura", p.flowAura)
                glProgram.setFloatsUniform(
                    "uNatronFx",
                    floatArrayOf(p.selectiveHueStrength, p.selectiveHueTarget, p.crtRetro, p.slitScan),
                )
                glProgram.setFloatsUniform("uTexelSize", floatArrayOf(texelW, texelH))
                glProgram.setFloatsUniform(
                    "uBlurVec",
                    floatArrayOf(
                        (cos(angleRad) * blurScale).toFloat(),
                        (sin(angleRad) * blurScale).toFloat(),
                    ),
                )
                glProgram.setFloatUniform("uBlurIntensity", p.motionBlurIntensity)
                glProgram.setFloatUniform("uScrimAlpha", p.fadeScrimAlpha)
                glProgram.setFloatUniform("uScrimWhite", if (p.fadeScrimWhite) 1f else 0f)
                glProgram.setFloatUniform("uTransScale", combinedScale)
                glProgram.setFloatsUniform("uTransOffset", floatArrayOf(combinedOffsetX, combinedOffsetY))
                glProgram.setFloatUniform("uTransRotRad", Math.toRadians(p.transitionRotationDegrees.toDouble()).toFloat())
                glProgram.setFloatUniform("uRadialBlur", p.transitionRadialBlur)
                glProgram.setFloatUniform("uLumaBurn", p.transitionLumaBurn)
                glProgram.setFloatUniform("uEdgeMirror", if (p.transitionMirrorEdges) 1f else 0f)
                glProgram.setFloatUniform("uSwirl", p.transitionSwirl)
                glProgram.setFloatUniform("uRipple", p.transitionRipple)
                glProgram.setFloatUniform("uPixelate", p.transitionPixelate)
                glProgram.setFloatUniform("uPrismSplit", p.transitionPrismSplit)
                glProgram.setFloatUniform("uGlTransMode", p.transitionGlMode.toFloat())
                glProgram.setFloatUniform("uGlTransProgress", p.transitionGlProgress)
                glProgram.setFloatUniform("uFlash", fx.flashAlpha)
                glProgram.setFloatUniform("uGlitch", fx.glitchAmount)
                glProgram.setFloatUniform("uGlow", fx.reactiveGlow)
                glProgram.setFloatsUniform("uFxGlowParams", floatArrayOf(p.glowIntensity, p.glowRadius, p.glowThreshold))
                glProgram.setFloatsUniform("uFxGlowColor", floatArrayOf(p.glowColorR, p.glowColorG, p.glowColorB))
                // Map normalized canvas [left, top, right, bottom] to GL texture coords (y=0 bottom, y=1 top)
                glProgram.setFloatsUniform(
                    "uFxRegion",
                    floatArrayOf(p.fxRegionLeft, 1f - p.fxRegionBottom, p.fxRegionRight, 1f - p.fxRegionTop),
                )
                val glitchPeriodSec = (2.0 * Math.PI) / 40.0
                val wrappedTimeSec = (((presentationTimeUs.toDouble() / 1_000_000.0) % glitchPeriodSec) + glitchPeriodSec) % glitchPeriodSec
                glProgram.setFloatUniform("uTimeSec", wrappedTimeSec.toFloat())
                val frameBucket = ((presentationTimeUs / 16_667L) % 997L + 997L) % 997L
                glProgram.setFloatUniform("uGrainSeed", frameBucket.toFloat() / 997f)
                val flowPeriodSec = (2.0 * Math.PI) / 0.85
                val wrappedFlowRad = ((((presentationTimeUs.toDouble() / 1_000_000.0) % flowPeriodSec) + flowPeriodSec) % flowPeriodSec) * 0.85
                glProgram.setFloatUniform("uFlowPhase", wrappedFlowRad.toFloat())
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
        internal val TEXTURE_COORDS: FloatArray = floatArrayOf(
            0f, 0f, 0f, 1f,
            1f, 0f, 0f, 1f,
            0f, 1f, 0f, 1f,
            1f, 1f, 0f, 1f,
        )


        const val VERTEX_SHADER: String =
            "attribute vec4 aFramePosition;\n" +
                "attribute vec4 aTexCoords;\n" +
                "varying vec2 vTexCoord;\n" +
                "void main() {\n" +
                "  gl_Position = aFramePosition;\n" +
                "  vTexCoord = aTexCoords.xy;\n" +
                "}\n"


        const val FRAGMENT_SHADER: String = """#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 vTexCoord;
uniform sampler2D uTexSampler;
uniform vec3 uLift;
uniform vec3 uGain;
uniform float uLookSat;
uniform float uLookContrast;
uniform float uLookIntensity;
uniform float uLookSpecialMode;
uniform float uBrightness;
uniform float uContrast;
uniform float uSaturation;
uniform float uWarmth;
uniform float uTint;
uniform float uHueRad;
uniform float uHighlights;
uniform float uShadows;
uniform float uVignette;
uniform float uSharpen;
uniform float uFilmGrain;
uniform float uHalation;
uniform float uHalftone;
uniform float uFlowWarp;
uniform float uFlowAura;
uniform float uFlowPhase;
uniform vec4 uNatronFx;
uniform vec2 uTexelSize;
uniform vec2 uBlurVec;
uniform float uBlurIntensity;
uniform float uScrimAlpha;
uniform float uScrimWhite;
uniform float uTransScale;
uniform vec2 uTransOffset;
uniform float uTransRotRad;
uniform float uRadialBlur;
uniform float uLumaBurn;
uniform float uEdgeMirror;
uniform float uSwirl;
uniform float uRipple;
uniform float uPixelate;
uniform float uPrismSplit;
uniform float uGlTransMode;
uniform float uGlTransProgress;
uniform float uFlash;
uniform float uGlitch;
uniform float uGlow;
uniform vec3 uFxGlowParams;
uniform vec3 uFxGlowColor;
uniform float uTimeSec;
uniform float uGrainSeed;
uniform vec4 uFxRegion;
float hashGrain(vec2 p, float seed) {
  vec2 k = fract(p * vec2(0.1031, 0.1030) + vec2(seed * 0.713, seed * 0.389));
  k = fract(k + dot(k, k.yx + vec2(7.13)));
  return fract((k.x + k.y) * 13.37 + k.x * 7.91);
}
float hashFlowAngle(vec2 p) {
  vec2 k = fract(mod(p, 16.0) * vec2(0.1031, 0.1030) + vec2(0.37, 0.71));
  k = fract(k + dot(k, k.yx + vec2(3.33)));
  return fract((k.x + k.y) * 13.37 + k.x * 7.91) * 6.2831853;
}
float psrdnoise(vec2 x, vec2 period, float alpha, out vec2 grad) {
  vec2 suv = vec2(x.x + x.y * 0.5, x.y);
  vec2 i0 = floor(suv);
  vec2 f0 = fract(suv);
  float cmp = step(f0.y, f0.x);
  vec2 o1 = vec2(cmp, 1.0 - cmp);
  vec2 i1 = i0 + o1;
  vec2 i2 = i0 + vec2(1.0, 1.0);
  vec2 v0 = vec2(i0.x - i0.y * 0.5, i0.y);
  vec2 v1 = vec2(v0.x + o1.x - o1.y * 0.5, v0.y + o1.y);
  vec2 v2 = vec2(v0.x + 0.5, v0.y + 1.0);
  vec2 x0 = x - v0;
  vec2 x1 = x - v1;
  vec2 x2 = x - v2;
  float a0 = hashFlowAngle(mod(i0, period)) + alpha;
  float a1 = hashFlowAngle(mod(i1, period)) + alpha;
  float a2 = hashFlowAngle(mod(i2, period)) + alpha;
  vec2 g0 = vec2(cos(a0), sin(a0));
  vec2 g1 = vec2(cos(a1), sin(a1));
  vec2 g2 = vec2(cos(a2), sin(a2));
  vec3 w = max(vec3(0.5) - vec3(dot(x0, x0), dot(x1, x1), dot(x2, x2)), vec3(0.0));
  vec3 w2 = w * w;
  vec3 w3 = w2 * w;
  vec3 w4 = w2 * w2;
  vec3 gdotx = vec3(dot(g0, x0), dot(g1, x1), dot(g2, x2));
  float n = 10.9 * dot(w4, gdotx);
  vec3 dw = -8.0 * w3 * gdotx;
  grad = 10.9 * (w4.x * g0 + dw.x * x0 + w4.y * g1 + dw.y * x1 + w4.z * g2 + dw.z * x2);
  return n;
}
vec3 blendSoftLight(vec3 base, vec3 blend) {
  return mix(
    2.0 * base * blend + base * base * (1.0 - 2.0 * blend),
    sqrt(max(base, vec3(0.0))) * (2.0 * blend - 1.0) + 2.0 * base * (1.0 - blend),
    step(0.5, blend)
  );
}
vec2 resolveUv(vec2 uv) {
  if (uEdgeMirror > 0.5) {
    vec2 m = abs(mod(uv + 1.0, 2.0) - 1.0);
    return clamp(m, 0.001, 0.999);
  }
  return clamp(uv, 0.001, 0.999);
}
vec3 applyLookGrade(vec3 c) {
  if (uLookIntensity <= 0.001) return c;
  vec3 g;
  if (uLookSpecialMode > 0.5) {
    float l = dot(c, vec3(0.299, 0.587, 0.114));
    if (uLookSpecialMode < 1.5) {
      g = vec3(dot(c, vec3(0.393, 0.769, 0.189)), dot(c, vec3(0.349, 0.686, 0.168)), dot(c, vec3(0.272, 0.534, 0.131)));
    } else if (uLookSpecialMode < 2.5) {
      g = floor(clamp(c, 0.0, 1.0) * 5.0 + 0.5) / 5.0;
    } else if (uLookSpecialMode < 3.5) {
      g = vec3(1.0) - clamp(c, 0.0, 1.0);
    } else if (uLookSpecialMode < 4.5) {
      g = mix(c, vec3(1.0) - c, step(vec3(0.5), c));
      g = clamp((g - 0.5) * 1.35 + 0.5, 0.0, 1.0);
    } else if (uLookSpecialMode < 5.5) {
      g = mix(vec3(0.06, 0.05, 0.24), vec3(0.95, 0.18, 0.78), smoothstep(0.0, 0.55, l));
      g = mix(g, vec3(0.18, 0.96, 0.98), smoothstep(0.52, 1.0, l));
    } else if (uLookSpecialMode < 6.5) {
      g = mix(vec3(0.12, 0.06, 0.26), vec3(0.92, 0.34, 0.18), smoothstep(0.0, 0.55, l));
      g = mix(g, vec3(1.0, 0.88, 0.42), smoothstep(0.52, 1.0, l));
    } else if (uLookSpecialMode < 7.5) {
      vec3 t0 = mix(vec3(0.04, 0.02, 0.28), vec3(0.75, 0.06, 0.52), smoothstep(0.0, 0.38, l));
      vec3 t1 = mix(t0, vec3(0.98, 0.42, 0.04), smoothstep(0.38, 0.72, l));
      g = mix(t1, vec3(1.0, 0.98, 0.72), smoothstep(0.72, 1.0, l));
    } else if (uLookSpecialMode < 8.5) {
      float invL = 1.0 - clamp(l, 0.0, 1.0);
      g = vec3(invL * 0.55, invL * 0.92, invL * 1.15);
    } else {
      vec3 q = floor(clamp(c, 0.0, 1.0) * 4.0 + 0.5) / 4.0;
      float ql = dot(q, vec3(0.299, 0.587, 0.114));
      g = clamp((mix(vec3(ql), q, 1.65) - 0.5) * 1.25 + 0.5, 0.0, 1.0);
    }
  } else {
    g = c * uGain + uLift;
    float luma = dot(g, vec3(0.299, 0.587, 0.114));
    g = mix(vec3(luma), g, uLookSat);
    g = (g - 0.5) * uLookContrast + 0.5;
  }
  return mix(c, clamp(g, 0.0, 1.0), clamp(uLookIntensity, 0.0, 1.0));
}
vec3 sampleBlurred(vec2 uv) {
  if (uBlurIntensity <= 0.001) return applyLookGrade(texture2D(uTexSampler, resolveUv(uv)).rgb);
  vec3 b = vec3(0.0);
  b += texture2D(uTexSampler, resolveUv(uv - 2.0 * uBlurVec)).rgb * 0.15;
  b += texture2D(uTexSampler, resolveUv(uv - uBlurVec)).rgb * 0.20;
  b += texture2D(uTexSampler, resolveUv(uv)).rgb * 0.30;
  b += texture2D(uTexSampler, resolveUv(uv + uBlurVec)).rgb * 0.20;
  b += texture2D(uTexSampler, resolveUv(uv + 2.0 * uBlurVec)).rgb * 0.15;
  return applyLookGrade(b);
}
vec3 sampleRadial(vec2 uv) {
  vec2 dir = (uv - vec2(0.5)) * (uRadialBlur * 0.045);
  vec2 chroma = dir * 0.35;
  vec3 acc = vec3(0.0);
  acc += texture2D(uTexSampler, resolveUv(uv)).rgb * 0.30;
  acc += texture2D(uTexSampler, resolveUv(uv - dir * 0.5)).rgb * 0.22;
  acc += texture2D(uTexSampler, resolveUv(uv - dir)).rgb * 0.20;
  acc += texture2D(uTexSampler, resolveUv(uv - dir * 1.5)).rgb * 0.16;
  vec2 outerUv = uv - dir * 2.0;
  vec3 outerCol;
  outerCol.r = texture2D(uTexSampler, resolveUv(outerUv + chroma)).r;
  outerCol.g = texture2D(uTexSampler, resolveUv(outerUv)).g;
  outerCol.b = texture2D(uTexSampler, resolveUv(outerUv - chroma)).b;
  acc += outerCol * 0.12;
  return applyLookGrade(acc);
}
vec3 sampleScene(vec2 uv) {
  if (uRadialBlur > 0.001) return sampleRadial(uv);
  return sampleBlurred(uv);
}
void main() {
  bool scopedFx = (uFxRegion.x > 0.002 || uFxRegion.y > 0.002 || uFxRegion.z < 0.998 || uFxRegion.w < 0.998);
  float fxMask = 1.0;
  if (scopedFx) {
    vec2 feather = max(uTexelSize * 2.0, vec2(0.002));
    float mx = smoothstep(uFxRegion.x - feather.x, uFxRegion.x + feather.x, vTexCoord.x) * (1.0 - smoothstep(uFxRegion.z - feather.x, uFxRegion.z + feather.x, vTexCoord.x));
    float my = smoothstep(uFxRegion.y - feather.y, uFxRegion.y + feather.y, vTexCoord.y) * (1.0 - smoothstep(uFxRegion.w - feather.y, uFxRegion.w + feather.y, vTexCoord.y));
    fxMask = clamp(mx * my, 0.0, 1.0);
    if (fxMask <= 0.0005 && uGlTransProgress <= 0.001 && abs(uTransScale - 1.0) <= 0.001 && length(uTransOffset) <= 0.001 && abs(uTransRotRad) <= 0.0005 && uScrimAlpha <= 0.001) {
      gl_FragColor = vec4(clamp(texture2D(uTexSampler, vTexCoord).rgb, 0.0, 1.0), 1.0);
      return;
    }
  }
  vec2 centered = (vTexCoord - vec2(0.5) - uTransOffset) / max(uTransScale, 0.001);
  if (abs(uTransRotRad) > 0.0005) {
    float rotAspect = uTexelSize.y / max(uTexelSize.x, 0.0001);
    float cRot = cos(uTransRotRad);
    float sRot = sin(uTransRotRad);
    vec2 ap = vec2(centered.x * rotAspect, centered.y);
    centered = vec2((ap.x * cRot - ap.y * sRot) / max(rotAspect, 0.001), ap.x * sRot + ap.y * cRot);
  }
  vec2 uv = centered + vec2(0.5);
  if (abs(uSwirl) > 0.001) {
    float swAspect = uTexelSize.y / max(uTexelSize.x, 0.0001);
    vec2 swD = uv - vec2(0.5);
    vec2 swDa = vec2(swD.x * swAspect, swD.y);
    float swR = length(swDa);
    float swMaxR = 0.72;
    if (swR < swMaxR) {
      float swPct = (swMaxR - swR) / swMaxR;
      float swTheta = swPct * swPct * uSwirl * 3.8;
      float swCs = cos(swTheta);
      float swSn = sin(swTheta);
      vec2 swRot = vec2(swDa.x * swCs - swDa.y * swSn, swDa.x * swSn + swDa.y * swCs);
      uv = vec2(swRot.x / max(swAspect, 0.001), swRot.y) + vec2(0.5);
    }
  }
  if (uRipple > 0.001) {
    float rpAspect = uTexelSize.y / max(uTexelSize.x, 0.0001);
    vec2 rpD = uv - vec2(0.5);
    vec2 rpDa = vec2(rpD.x * rpAspect, rpD.y);
    float rpDist = length(rpDa);
    if (rpDist > 0.0005) {
      float rpWave = sin(rpDist * 26.0 - uRipple * 10.5) * uRipple * 0.032 * (1.0 - smoothstep(0.0, 0.95, rpDist));
      vec2 rpDir = rpDa / rpDist;
      uv += vec2(rpDir.x / max(rpAspect, 0.001), rpDir.y) * rpWave;
    }
  }
  float flAspect = uTexelSize.y / max(uTexelSize.x, 0.0001);
  vec2 flP = vec2(uv.x * flAspect, uv.y) * 3.5;
  float flowVal = 0.0;
  vec2 flowGrad = vec2(0.0);
  if (uFlowWarp > 0.001 || uFlowAura > 0.001) {
    flowVal = psrdnoise(flP, vec2(8.0, 8.0), uFlowPhase, flowGrad);
  }
  if (uFlowWarp > 0.001) {
    vec2 curl = vec2(flowGrad.y, -flowGrad.x);
    float warpAmt = clamp(uFlowWarp, 0.0, 1.0) * 0.022;
    uv += vec2(curl.x / max(flAspect, 0.001), curl.y) * warpAmt;
  }
  if (uNatronFx.w > 0.001) {
    float ssAmt = clamp(uNatronFx.w, 0.0, 1.0);
    float ssWave = sin(uv.y * 22.0 + uFlowPhase * 3.0) * 0.028 + sin(uv.y * 54.0 - uFlowPhase * 5.0) * 0.010;
    uv.x += ssWave * ssAmt;
  }
  float crtBezelMask = 1.0;
  if (uNatronFx.z > 0.001) {
    vec2 crtD = uv - vec2(0.5);
    float crtR2 = dot(crtD, crtD);
    uv = vec2(0.5) + crtD * (1.0 + clamp(uNatronFx.z, 0.0, 1.0) * 0.24 * crtR2);
    crtBezelMask = step(0.0, uv.x) * step(uv.x, 1.0) * step(0.0, uv.y) * step(uv.y, 1.0);
  }
  float glTransMask = 1.0;
  if (uGlTransProgress > 0.001 && uGlTransMode > 0.5) {
    float gtAspect = uTexelSize.y / max(uTexelSize.x, 0.0001);
    if (uGlTransMode < 1.5) {
      vec2 rwD = vec2((vTexCoord.x - 0.5) * gtAspect, vTexCoord.y - 0.5);
      float rwAng = (abs(rwD.x) + abs(rwD.y) > 0.0001) ? atan(rwD.y, rwD.x) : 0.0;
      float rwNorm = fract((rwAng + 1.5707963) / 6.2831853);
      float rwSweep = uGlTransProgress * 1.12 - 0.06;
      glTransMask = smoothstep(rwSweep - 0.06, rwSweep + 0.06, rwNorm);
    } else if (uGlTransMode < 2.5) {
      vec2 ciD = vec2((vTexCoord.x - 0.5) * gtAspect, vTexCoord.y - 0.5);
      float ciMaxR = max(length(vec2(0.5 * gtAspect, 0.5)), 0.001);
      float ciR = length(ciD) / ciMaxR;
      float ciRad = (1.0 - uGlTransProgress) * 1.12 - 0.06;
      glTransMask = 1.0 - smoothstep(ciRad - 0.06, ciRad + 0.06, ciR);
    } else if (uGlTransMode < 3.5) {
      vec2 dgGrid = vec2(vTexCoord.x * gtAspect, vTexCoord.y) * 10.0;
      vec2 dgCell = abs(fract(dgGrid) - vec2(0.5));
      float dgVal = (dgCell.x + dgCell.y) * 0.65 + (vTexCoord.x + vTexCoord.y) * 0.175;
      float dgCut = uGlTransProgress * 1.12 - 0.06;
      glTransMask = smoothstep(dgCut - 0.06, dgCut + 0.06, dgVal);
    } else if (uGlTransMode < 4.5) {
      float dwShift = uGlTransProgress * 0.5;
      float dwHalf = step(0.5, vTexCoord.x);
      uv.x = mix(uv.x + dwShift, uv.x - dwShift, dwHalf);
      uv.y = (uv.y - 0.5) * (1.0 + uGlTransProgress * 0.18) + 0.5;
      float dwGap = uGlTransProgress * 0.52;
      glTransMask = smoothstep(dwGap - 0.015, dwGap + 0.015, abs(vTexCoord.x - 0.5));
    } else if (uGlTransMode < 5.5) {
      vec2 bwD = uv - vec2(0.5);
      vec2 bwDa = vec2(bwD.x * gtAspect, bwD.y);
      float bwR2 = dot(bwDa, bwDa);
      uv = vec2(0.5) + bwD * (1.0 + uGlTransProgress * 1.15 * bwR2);
    } else if (uGlTransMode < 6.5) {
      float gsBand = floor(uv.y * 18.0);
      float gsStep = floor(uGlTransProgress * 12.0);
      float gsRnd = hashGrain(vec2(gsBand, gsStep), 0.37) * 2.0 - 1.0;
      float gsGate = step(0.35, abs(gsRnd));
      uv.x += gsRnd * gsGate * uGlTransProgress * 0.22;
    } else if (uGlTransMode < 7.5) {
      vec2 ksD = uv - vec2(0.5);
      vec2 ksDa = vec2(ksD.x * gtAspect, ksD.y);
      float ksR = length(ksDa);
      float ksAng = (abs(ksDa.x) + abs(ksDa.y) > 0.0001) ? atan(ksDa.y, ksDa.x) : 0.0;
      float ksSeg = 1.0471975;
      float ksMod = mod(ksAng + uGlTransProgress * 2.4 + 6.2831853, ksSeg);
      float ksFold = abs(ksMod - ksSeg * 0.5) + uGlTransProgress * 0.8;
      vec2 ksPol = vec2(cos(ksFold), sin(ksFold)) * ksR;
      vec2 ksUv = vec2(ksPol.x / max(gtAspect, 0.001), ksPol.y) + vec2(0.5);
      uv = mix(uv, ksUv, smoothstep(0.0, 0.35, uGlTransProgress));
    } else if (uGlTransMode < 8.5) {
      float hxScale = mix(48.0, 10.0, sqrt(uGlTransProgress));
      vec2 hxP = vec2(uv.x * gtAspect, uv.y) * hxScale;
      vec2 hxR = vec2(1.0, 1.7320508);
      vec2 hxH = hxR * 0.5;
      vec2 hxA = mod(hxP, hxR) - hxH;
      vec2 hxB = mod(hxP - hxH, hxR) - hxH;
      vec2 hxGv = (dot(hxA, hxA) < dot(hxB, hxB)) ? hxA : hxB;
      vec2 hxId = hxP - hxGv;
      vec2 hxCenterUv = vec2(hxId.x / max(hxScale * gtAspect, 0.001), hxId.y / max(hxScale, 0.001));
      uv = mix(uv, hxCenterUv, smoothstep(0.0, 0.15, uGlTransProgress));
      float hxHash = hashGrain(mod(floor(vec2(hxId.x * 2.0, hxId.y / 0.8660254) + vec2(0.5)), 64.0), 0.53);
      float hxCut = uGlTransProgress * 1.14 - 0.07;
      glTransMask = smoothstep(hxCut - 0.07, hxCut + 0.07, hxHash);
    }
  }
  float inBounds = (uEdgeMirror > 0.5) ? 1.0 : step(0.0, uv.x) * step(uv.x, 1.0) * step(0.0, uv.y) * step(uv.y, 1.0);
  if (uPixelate > 0.001) {
    float pxAspect = uTexelSize.y / max(uTexelSize.x, 0.0001);
    float pxAmt = clamp(uPixelate, 0.0, 1.0);
    float pxCellsY = mix(140.0, 14.0, sqrt(pxAmt));
    vec2 pxGrid = floor(vec2(max(pxCellsY * pxAspect, 4.0), max(pxCellsY, 4.0)));
    vec2 pxUv = (floor(uv * pxGrid) + vec2(0.5)) / pxGrid;
    uv = mix(uv, pxUv, smoothstep(0.0, 0.12, pxAmt));
  }
  vec2 glitchOff = vec2(sin(uv.y * 90.0 + uTimeSec * 40.0) * uGlitch * 0.012, 0.0);
  vec3 c = sampleScene(uv);
  float effSharpen = uSharpen * (1.0 - clamp(max(max(uBlurIntensity, uRadialBlur), uPixelate), 0.0, 1.0));
  if (effSharpen > 0.001) {
    vec2 dx = vec2(uTexelSize.x, 0.0);
    vec2 dy = vec2(0.0, uTexelSize.y);
    vec3 blurN = (
      texture2D(uTexSampler, resolveUv(uv + dx)).rgb +
      texture2D(uTexSampler, resolveUv(uv - dx)).rgb +
      texture2D(uTexSampler, resolveUv(uv + dy)).rgb +
      texture2D(uTexSampler, resolveUv(uv - dy)).rgb
    ) * 0.25;
    vec3 detail = c - applyLookGrade(blurN);
    c += clamp(detail, vec3(-0.35), vec3(0.35)) * (effSharpen * 1.15);
  }
  if (uGlitch > 0.001) {
    float glitchMix = clamp(uGlitch * 1.4, 0.0, 1.0);
    vec3 gR = applyLookGrade(texture2D(uTexSampler, resolveUv(uv + glitchOff)).rgb);
    vec3 gB = applyLookGrade(texture2D(uTexSampler, resolveUv(uv - glitchOff)).rgb);
    c.r = mix(c.r, gR.r, glitchMix);
    c.b = mix(c.b, gB.b, glitchMix);
  }
  if (uPrismSplit > 0.001) {
    vec2 prDir = (uv - vec2(0.5)) * (uPrismSplit * 0.075);
    vec2 prShift = prDir + vec2(uPrismSplit * 0.012, -uPrismSplit * 0.006);
    vec3 prR = applyLookGrade(texture2D(uTexSampler, resolveUv(uv + prShift)).rgb);
    vec3 prB = applyLookGrade(texture2D(uTexSampler, resolveUv(uv - prShift)).rgb);
    float prMix = clamp(uPrismSplit * 1.15, 0.0, 1.0);
    c.r = mix(c.r, prR.r, prMix);
    c.b = mix(c.b, prB.b, prMix);
  }
  if (uGlTransProgress > 0.001 && uGlTransMode > 5.5 && uGlTransMode < 6.5) {
    vec2 gsRgbOff = vec2(uGlTransProgress * 0.028, 0.0);
    vec3 gsR = applyLookGrade(texture2D(uTexSampler, resolveUv(uv + gsRgbOff)).rgb);
    vec3 gsB = applyLookGrade(texture2D(uTexSampler, resolveUv(uv - gsRgbOff)).rgb);
    float gsMix = clamp(uGlTransProgress * 1.15, 0.0, 1.0);
    c.r = mix(c.r, gsR.r, gsMix);
    c.b = mix(c.b, gsB.b, gsMix);
  }
  c += uBrightness * 0.35;
  c = (c - 0.5) * (1.0 + uContrast) + 0.5;
  float toneLuma = dot(clamp(c, 0.0, 1.0), vec3(0.299, 0.587, 0.114));
  float highMask = smoothstep(0.42, 0.95, toneLuma);
  float shadMask = 1.0 - smoothstep(0.05, 0.58, toneLuma);
  c += vec3(uHighlights * 0.30 * highMask + uShadows * 0.30 * shadMask);
  float luma = dot(max(c, vec3(0.0)), vec3(0.299, 0.587, 0.114));
  c = mix(vec3(luma), c, clamp(1.0 + uSaturation, 0.0, 2.0));
  c.r += uWarmth * 0.08 + uTint * 0.04;
  c.g -= uTint * 0.08;
  c.b -= uWarmth * 0.08 - uTint * 0.04;
  if (abs(uHueRad) > 0.001) {
    float hCos = cos(uHueRad);
    float hSin = sin(uHueRad);
    vec3 hK = vec3(0.57735027);
    c = c * hCos + cross(hK, c) * hSin + hK * dot(hK, c) * (1.0 - hCos);
  }
  if (uNatronFx.x > 0.001) {
    vec3 shC = clamp(c, 0.0, 1.0);
    float shMax = max(shC.r, max(shC.g, shC.b));
    float shMin = min(shC.r, min(shC.g, shC.b));
    float shDelta = shMax - shMin;
    float shHue = 0.0;
    if (shDelta > 0.001) {
      if (shMax == shC.r) {
        shHue = mod((shC.g - shC.b) / shDelta, 6.0);
      } else if (shMax == shC.g) {
        shHue = ((shC.b - shC.r) / shDelta) + 2.0;
      } else {
        shHue = ((shC.r - shC.g) / shDelta) + 4.0;
      }
      shHue = mod(shHue * 60.0 + 360.0, 360.0);
    }
    float shDiff = abs(shHue - uNatronFx.y);
    shDiff = min(shDiff, 360.0 - shDiff);
    float shKeep = (1.0 - smoothstep(22.0, 58.0, shDiff)) * smoothstep(0.03, 0.14, shDelta);
    float shLuma = dot(shC, vec3(0.299, 0.587, 0.114));
    vec3 shOut = mix(vec3(shLuma), mix(vec3(shLuma), shC, 1.14), shKeep);
    c = mix(c, shOut, clamp(uNatronFx.x, 0.0, 1.0));
  }
  if (uHalation > 0.001) {
    vec2 hRad = uTexelSize * 4.5;
    vec3 h0 = applyLookGrade(texture2D(uTexSampler, resolveUv(uv + vec2( hRad.x,  hRad.y))).rgb);
    vec3 h1 = applyLookGrade(texture2D(uTexSampler, resolveUv(uv + vec2(-hRad.x,  hRad.y))).rgb);
    vec3 h2 = applyLookGrade(texture2D(uTexSampler, resolveUv(uv + vec2( hRad.x, -hRad.y))).rgb);
    vec3 h3 = applyLookGrade(texture2D(uTexSampler, resolveUv(uv + vec2(-hRad.x, -hRad.y))).rgb);
    vec3 hAvg = (h0 + h1 + h2 + h3) * 0.25;
    float hLuma = dot(clamp(hAvg, 0.0, 1.0), vec3(0.299, 0.587, 0.114));
    float hMask = smoothstep(0.62, 0.98, hLuma);
    vec3 halCol = vec3(1.0, 0.26, 0.08) * (hMask * clamp(uHalation, 0.0, 1.0) * 0.65);
    c = 1.0 - (1.0 - clamp(c, 0.0, 1.0)) * (1.0 - halCol);
  }
  if (uVignette > 0.001) {
    vec2 vDist = vTexCoord - vec2(0.5);
    float vig = smoothstep(0.32, 0.96, length(vDist) * 1.4142);
    c *= 1.0 - vig * clamp(uVignette, 0.0, 1.0) * 0.78;
  }
  if (uFilmGrain > 0.001) {
    float grAspect = uTexelSize.y / max(uTexelSize.x, 0.0001);
    vec2 grP = vec2(vTexCoord.x * grAspect, vTexCoord.y) * 360.0;
    float gn = hashGrain(mod(floor(grP), 128.0), uGrainSeed);
    vec3 baseC = clamp(c, 0.0, 1.0);
    float gLuma = dot(baseC, vec3(0.299, 0.587, 0.114));
    float midWeight = 0.35 + 0.65 * (4.0 * gLuma * (1.0 - gLuma));
    float gStrength = clamp(uFilmGrain, 0.0, 1.0) * midWeight * 0.55;
    vec3 grainLayer = vec3(mix(0.5, gn, gStrength));
    c = blendSoftLight(baseC, grainLayer);
  }
  if (uHalftone > 0.001) {
    float htAspect = uTexelSize.y / max(uTexelSize.x, 0.0001);
    vec2 htP = vec2((vTexCoord.x - 0.5) * htAspect, vTexCoord.y - 0.5);
    float c45 = 45.25;
    vec2 htRot = vec2(htP.x * c45 - htP.y * c45, htP.x * c45 + htP.y * c45);
    vec2 htCell = fract(htRot) - vec2(0.5);
    float htDist = length(htCell);
    vec3 htBase = clamp(c, 0.0, 1.0);
    float htLuma = dot(htBase, vec3(0.299, 0.587, 0.114));
    float htRadius = sqrt(clamp(1.0 - htLuma, 0.0, 1.0)) * 0.58;
    float htDot = smoothstep(htRadius - 0.08, htRadius + 0.08, htDist);
    vec3 htInk = mix(htBase * 0.16, min(htBase * 1.12 + vec3(0.06), vec3(1.0)), htDot);
    c = mix(c, htInk, clamp(uHalftone, 0.0, 1.0));
  }
  if (uFlowAura > 0.001) {
    vec2 g2;
    float n2 = psrdnoise(flP * 1.8 + flowGrad * 0.35, vec2(8.0, 8.0), -uFlowPhase, g2);
    float fbm = clamp(0.5 + 0.36 * flowVal + 0.24 * n2, 0.0, 1.0);
    vec3 auraCol = mix(vec3(0.06, 0.28, 0.44), vec3(0.18, 0.72, 0.86), smoothstep(0.22, 0.68, fbm));
    auraCol = mix(auraCol, vec3(0.96, 0.62, 0.28), smoothstep(0.62, 0.94, fbm));
    float auraAmt = clamp(uFlowAura, 0.0, 1.0);
    vec3 screenAura = 1.0 - (1.0 - clamp(c, 0.0, 1.0)) * (1.0 - auraCol * (auraAmt * 0.62));
    c = mix(c, screenAura, auraAmt);
  }
  if (uNatronFx.z > 0.001) {
    float crtAmt = clamp(uNatronFx.z, 0.0, 1.0);
    float scan = 0.86 + 0.14 * sin(fract(uv.y * 120.0) * 6.2831853);
    float triad = sin(fract(uv.x * 160.0) * 6.2831853);
    vec3 maskRgb = vec3(1.0 + 0.06 * triad, 1.0 - 0.04 * abs(triad), 1.0 - 0.06 * triad);
    vec2 crtEdge = abs(uv - vec2(0.5)) * 2.0;
    float crtVig = 1.0 - smoothstep(0.76, 1.08, max(crtEdge.x, crtEdge.y)) * 0.55;
    c = mix(c, c * scan * maskRgb * crtVig * crtBezelMask, crtAmt);
  }
  if (uNatronFx.w > 0.001) {
    float ssPulse = 0.5 + 0.5 * sin(fract(vTexCoord.y * 7.0) * 6.2831853 + uFlowPhase * 4.0);
    float ssBand = smoothstep(0.86, 0.99, ssPulse) * clamp(uNatronFx.w, 0.0, 1.0);
    c += vec3(0.18, 0.82, 0.98) * (ssBand * 0.22);
  }
  if (uFxGlowParams.x > 0.001) {
    vec2 gRad = uTexelSize * clamp(uFxGlowParams.y, 0.5, 15.0) * 1.65;
    vec3 gSum = vec3(0.0);
    vec3 gs0 = texture2D(uTexSampler, resolveUv(uv + vec2( gRad.x, 0.0))).rgb;
    vec3 gs1 = texture2D(uTexSampler, resolveUv(uv + vec2(-gRad.x, 0.0))).rgb;
    vec3 gs2 = texture2D(uTexSampler, resolveUv(uv + vec2(0.0,  gRad.y))).rgb;
    vec3 gs3 = texture2D(uTexSampler, resolveUv(uv + vec2(0.0, -gRad.y))).rgb;
    vec3 gs4 = texture2D(uTexSampler, resolveUv(uv + vec2( gRad.x * 0.7,  gRad.y * 0.7))).rgb;
    vec3 gs5 = texture2D(uTexSampler, resolveUv(uv + vec2(-gRad.x * 0.7,  gRad.y * 0.7))).rgb;
    vec3 gs6 = texture2D(uTexSampler, resolveUv(uv + vec2( gRad.x * 0.7, -gRad.y * 0.7))).rgb;
    vec3 gs7 = texture2D(uTexSampler, resolveUv(uv + vec2(-gRad.x * 0.7, -gRad.y * 0.7))).rgb;
    gSum = (gs0 + gs1 + gs2 + gs3 + gs4 + gs5 + gs6 + gs7) * 0.125;
    float gLuma = dot(clamp(gSum, 0.0, 1.0), vec3(0.299, 0.587, 0.114));
    float gThresh = clamp(uFxGlowParams.z, 0.0, 0.98);
    float gMask = smoothstep(gThresh, min(1.0, gThresh + 0.35), gLuma);
    vec3 gBloom = mix(gSum, gSum * uFxGlowColor, 0.78) * (gMask * clamp(uFxGlowParams.x, 0.0, 4.0) * 0.85);
    c = 1.0 - (1.0 - clamp(c, 0.0, 1.0)) * (1.0 - clamp(gBloom, 0.0, 1.0));
  }
  c += vec3(1.0, 0.85, 0.6) * (max(luma, 0.0) * uGlow * 0.25);
  c += vec3(uFlash * 0.9);
  if (uLumaBurn > 0.001) {
    float burnLuma = dot(clamp(c, 0.0, 1.0), vec3(0.299, 0.587, 0.114));
    float threshold = 1.0 - uLumaBurn * 1.15;
    float burnMask = smoothstep(threshold - 0.25, threshold + 0.20, burnLuma);
    float edgeGlow = burnMask * (1.0 - burnMask) * 4.0;
    vec3 hotTint = mix(vec3(1.0, 0.58, 0.20), vec3(1.0, 0.96, 0.88), uLumaBurn);
    c += vec3(1.0, 0.65, 0.25) * (edgeGlow * uLumaBurn * 0.55);
    c = mix(c, hotTint, clamp(burnMask * uLumaBurn * 1.15, 0.0, 1.0));
  }
  c *= inBounds * glTransMask;
  vec3 scrim = mix(vec3(0.0), vec3(1.0), uScrimWhite);
  c = mix(c, scrim, clamp(uScrimAlpha, 0.0, 1.0));
  if (scopedFx) {
    vec3 origCol = texture2D(uTexSampler, resolveUv(uv)).rgb * inBounds * glTransMask;
    c = mix(origCol, c, fxMask);
  }
  gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
"""

        val FRAGMENT_UNIFORMS: Set<String> = setOf(
            "uTexSampler", "uLift", "uGain", "uLookSat", "uLookContrast", "uLookIntensity", "uLookSpecialMode",
            "uBrightness", "uContrast", "uSaturation", "uWarmth", "uTint", "uHueRad",
            "uHighlights", "uShadows", "uVignette", "uSharpen", "uFilmGrain", "uHalation", "uHalftone", "uFlowWarp", "uFlowAura", "uFlowPhase",
            "uNatronFx", "uTexelSize",
            "uBlurVec", "uBlurIntensity", "uScrimAlpha", "uScrimWhite",
            "uTransScale", "uTransOffset", "uTransRotRad", "uRadialBlur", "uLumaBurn", "uEdgeMirror",
            "uSwirl", "uRipple", "uPixelate", "uPrismSplit",
            "uGlTransMode", "uGlTransProgress",
            "uFlash", "uGlitch", "uGlow", "uFxGlowParams", "uFxGlowColor", "uTimeSec", "uGrainSeed", "uFxRegion",
        )
    }
}
