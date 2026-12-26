package com.projectmediapro.app.playback.effects

import com.projectmediapro.core.model.FaceBlurStyle
import com.projectmediapro.core.model.FaceTrackConfig
import com.projectmediapro.core.model.FaceTrackSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceBlurShaderTest {

    @Test
    fun `elliptical mask is 1 at center and 0 outside feathered radius`() {
        val center = FaceBlurMath.evaluateEllipticalMask(0.5f, 0.5f, 0.5f, 0.5f, 0.15f, 0.20f, 0.25f)
        assertEquals(1f, center, 1e-4f)

        val outside = FaceBlurMath.evaluateEllipticalMask(0.95f, 0.95f, 0.5f, 0.5f, 0.15f, 0.20f, 0.25f)
        assertEquals(0f, outside, 1e-4f)

        val edge = FaceBlurMath.evaluateEllipticalMask(0.65f, 0.5f, 0.5f, 0.5f, 0.15f, 0.20f, 0.25f)
        assertTrue("edge should be smoothly feathered", edge in 0.05f..0.95f)
    }

    @Test
    fun `face blur params handle disabled, empty samples, and active configs`() {
        assertFalse(FaceBlurParams.fromConfig(null).isActive)
        assertFalse(FaceBlurParams.fromConfig(FaceTrackConfig.EMPTY).isActive)
        assertFalse(FaceBlurParams.fromConfig(FaceTrackConfig(autoBlurEnabled = true)).isActive)

        val active = FaceBlurParams.fromConfig(
            FaceTrackConfig(
                samples = listOf(FaceTrackSample(0L, 0.5f, 0.5f, 0.14f, 0.18f)),
                autoBlurEnabled = true,
                blurStyle = FaceBlurStyle.PIXELATE,
                blurStrength = 0.8f,
            ),
            clipStartMs = 1_500L,
        )
        assertTrue(active.isActive)
        assertEquals(1_500L, active.clipStartMs)
        assertEquals(1f, FaceBlurMath.styleIndex(active.style), 1e-5f)
    }

    @Test
    fun `scanner computeAnalysisSize always yields even width within max edge`() {
        val (w1, h1) = FaceTrackScanner.computeAnalysisSize(1080, 1920)
        assertEquals(0, w1 % 2)
        assertTrue(w1 in 64..360 && h1 in 64..360)

        val (w2, h2) = FaceTrackScanner.computeAnalysisSize(1921, 1081)
        assertEquals(0, w2 % 2)
        assertTrue(w2 in 64..360 && h2 in 64..360)
    }
}
