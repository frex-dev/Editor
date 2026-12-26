package com.projectmediapro.app.playback.effects

import com.projectmediapro.core.model.LayerStyleConfig
import com.projectmediapro.core.model.TrackMatteConfig
import com.projectmediapro.core.model.TrackMatteMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LayerStyleAndTrackMatteShaderTest {

    @Test
    fun `track matte math evaluates alpha, alpha inverted, luma, and luma inverted boundaries`() {
        val alphaParams = TrackMatteParams(
            mode = TrackMatteMode.ALPHA,
            threshold = 0.5f,
            feather = 0.1f,
            choke = 0f,
            contrast = 1f,
        )
        assertEquals(0f, TrackMatteMath.evaluateOutputAlpha(0f, 0f, 0f, 0f, alphaParams), 1e-4f)
        assertEquals(1f, TrackMatteMath.evaluateOutputAlpha(1f, 1f, 1f, 1f, alphaParams), 1e-4f)

        val alphaInvParams = alphaParams.copy(mode = TrackMatteMode.ALPHA_INVERTED)
        // Zero-alpha upstream cutout stays transparent (never becomes opaque black)
        assertEquals(0f, TrackMatteMath.evaluateOutputAlpha(0f, 0f, 0f, 0f, alphaInvParams), 1e-4f)
        // Low non-zero alpha (0.2) inverts to opaque (1.0), full alpha (1.0) inverts to transparent (0.0)
        assertEquals(1f, TrackMatteMath.evaluateOutputAlpha(0.2f, 0.2f, 0.2f, 0.2f, alphaInvParams), 1e-4f)
        assertEquals(0f, TrackMatteMath.evaluateOutputAlpha(1f, 1f, 1f, 1f, alphaInvParams), 1e-4f)

        val lumaParams = alphaParams.copy(mode = TrackMatteMode.LUMA)
        assertEquals(1f, TrackMatteMath.evaluateOutputAlpha(1f, 1f, 1f, 1f, lumaParams), 1e-4f)
        assertEquals(0f, TrackMatteMath.evaluateOutputAlpha(0f, 0f, 0f, 1f, lumaParams), 1e-4f)

        val lumaInvParams = alphaParams.copy(mode = TrackMatteMode.LUMA_INVERTED)
        assertEquals(0f, TrackMatteMath.evaluateOutputAlpha(1f, 1f, 1f, 1f, lumaInvParams), 1e-4f)
        assertEquals(1f, TrackMatteMath.evaluateOutputAlpha(0f, 0f, 0f, 1f, lumaInvParams), 1e-4f)
        // Upstream cutout transparency (a = 0) stays transparent under LUMA_INVERTED
        assertEquals(0f, TrackMatteMath.evaluateOutputAlpha(0f, 0f, 0f, 0f, lumaInvParams), 1e-4f)
    }

    @Test
    fun `layer style params and premultiplied over math`() {
        assertFalse(LayerStyleParams.fromConfig(null).isActive)
        assertFalse(LayerStyleParams.fromConfig(LayerStyleConfig.DISABLED).isActive)
        assertTrue(LayerStyleParams.fromConfig(LayerStyleConfig.STICKER_WHITE).isActive)
        assertTrue(LayerStyleParams.fromConfig(LayerStyleConfig.EMBOSS_3D).isActive)

        // Opaque red over opaque blue yields opaque red
        val red = floatArrayOf(1f, 0f, 0f, 1f)
        val blue = floatArrayOf(0f, 0f, 1f, 1f)
        val overOpaque = LayerStyleMath.premulOver(red, blue)
        assertEquals(1f, overOpaque[0], 1e-5f)
        assertEquals(0f, overOpaque[2], 1e-5f)
        assertEquals(1f, overOpaque[3], 1e-5f)

        // Transparent top over 50% cyan shadow yields 50% cyan shadow
        val clear = floatArrayOf(0f, 0f, 0f, 0f)
        val halfCyan = floatArrayOf(0f, 0.5f, 0.5f, 0.5f)
        val overClear = LayerStyleMath.premulOver(clear, halfCyan)
        assertEquals(0.5f, overClear[1], 1e-5f)
        assertEquals(0.5f, overClear[2], 1e-5f)
        assertEquals(0.5f, overClear[3], 1e-5f)

        // 0 degrees shadow offset points right (+X, 0Y); 90 degrees points down (0X, -Y in GL)
        val right = LayerStyleMath.shadowOffsetPx(10f, 0f)
        assertEquals(10f, right[0], 1e-4f)
        assertEquals(0f, right[1], 1e-4f)
        val down = LayerStyleMath.shadowOffsetPx(10f, 90f)
        assertEquals(0f, down[0], 1e-4f)
        assertEquals(-10f, down[1], 1e-4f)
        val bevelDown = LayerStyleMath.bevelLightDir(90f)
        assertEquals(0f, bevelDown[0], 1e-4f)
        assertEquals(-1f, bevelDown[1], 1e-4f)
    }

    @Test
    fun `track matte and layer style params handle null and disabled cleanly`() {
        assertFalse(TrackMatteParams.fromConfig(null).isActive)
        assertFalse(TrackMatteParams.fromConfig(TrackMatteConfig.DISABLED).isActive)
        assertTrue(TrackMatteParams.fromConfig(TrackMatteConfig(mode = TrackMatteMode.ALPHA)).isActive)
    }
}
