package com.projectmediapro.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FloraFxRuntimeTest {

    @Test
    fun `hue is sanitized into -180 to 180 and breaks identity when nonzero`() {
        val identity = ClipVisualEffects()
        assertTrue(identity.isIdentity)

        val shifted = ClipVisualEffects(hue = 240f).sanitized()
        assertEquals(180f, shifted.hue, 0.001f)
        assertFalse(shifted.isIdentity)

        val negShifted = ClipVisualEffects(hue = -200f).sanitized()
        assertEquals(-180f, negShifted.hue, 0.001f)
    }

    @Test
    fun `all 12 fx presets produce non-identity visual effects with proper saturation scale`() {
        val ids = listOf(
            "fx_auto_hdr", "fx_glow", "fx_glitch", "fx_slow", "fx_sparkle", "fx_rgb_split",
            "fx_vignette", "fx_grain", "fx_pixelate", "fx_distortion", "fx_light_leak", "fx_color_iso",
        )
        for (id in ids) {
            val fx = FloraFxRuntime.fxPresetEffects(id)
            assertFalse("FX preset $id should not be identity", fx.isIdentity)
        }
        assertTrue(FloraFxRuntime.fxPresetEffects("fx_auto_hdr").saturation >= 20f)
    }

    @Test
    fun `activeFxAt applies only inside FX layer time range and merges cleanly`() {
        val fxClip = Clip(
            id = "fx1",
            mediaUri = "${FloraFxRuntime.FX_MEDIA_URI_PREFIX}fx_vignette",
            startTimeMs = 1_000L,
            durationMs = 2_000L,
            visualEffects = FloraFxRuntime.fxPresetEffects("fx_vignette"),
        )
        assertTrue(fxClip.isFxLayer)
        val project = Project(
            id = "p1",
            title = "Test",
            tracks = listOf(Track(id = "ov1", type = TrackType.OVERLAY, clips = listOf(fxClip))),
        )
        assertTrue(FloraFxRuntime.hasAnyFxLayer(project))
        assertNull(FloraFxRuntime.activeFxAt(project, 500L))
        val active = FloraFxRuntime.activeFxAt(project, 1_500L)
        assertNotNull(active)
        assertTrue((active?.vignette ?: 0f) > 0.5f)
        assertNull(FloraFxRuntime.activeFxAt(project, 3_500L))

        val merged = FloraFxRuntime.mergeVisualEffects(ClipVisualEffects(brightness = 0.1f, hue = 45f), active)
        assertEquals(0.1f, merged.brightness, 0.001f)
        assertEquals(45f, merged.hue, 0.001f)
        assertTrue(merged.vignette > 0.5f)
    }
}
