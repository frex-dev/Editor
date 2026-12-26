package com.projectmediapro.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LayerStyleAndTrackMatteConfigTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `layer style defaults are identity and sanitized clamps NaN Infinity and angles`() {
        val def = LayerStyleConfig()
        assertTrue(def.isIdentity)
        assertFalse(def.hasStroke)
        assertFalse(def.hasOuterGlow)
        assertFalse(def.hasDropShadow)
        assertFalse(def.hasBevel)

        val dirty = LayerStyleConfig(
            enabled = true,
            strokeWidthPx = Float.NaN,
            strokeOpacity = 2.5f,
            strokeFeather = -1f,
            outerGlowRadiusPx = Float.POSITIVE_INFINITY,
            outerGlowIntensity = -0.5f,
            shadowDistancePx = 999f,
            shadowAngleDeg = -45f,
            shadowBlurPx = 100f,
            shadowOpacity = 1.8f,
            bevelSizePx = 50f,
            bevelAngleDeg = 495f,
            bevelStrength = Float.NEGATIVE_INFINITY,
        ).sanitized()

        assertEquals(0f, dirty.strokeWidthPx, 1e-5f)
        assertEquals(1f, dirty.strokeOpacity, 1e-5f)
        assertEquals(LayerStyleConfig.MIN_STROKE_FEATHER, dirty.strokeFeather, 1e-5f)
        assertEquals(0f, dirty.outerGlowRadiusPx, 1e-5f)
        assertEquals(0f, dirty.outerGlowIntensity, 1e-5f)
        assertEquals(LayerStyleConfig.MAX_SHADOW_DISTANCE_PX, dirty.shadowDistancePx, 1e-5f)
        assertEquals(315f, dirty.shadowAngleDeg, 1e-4f)
        assertEquals(LayerStyleConfig.MAX_SHADOW_BLUR_PX, dirty.shadowBlurPx, 1e-5f)
        assertEquals(1f, dirty.shadowOpacity, 1e-5f)
        assertEquals(LayerStyleConfig.MAX_BEVEL_SIZE_PX, dirty.bevelSizePx, 1e-5f)
        assertEquals(135f, dirty.bevelAngleDeg, 1e-4f)
        assertEquals(0f, dirty.bevelStrength, 1e-5f)
        assertTrue(dirty.hasDropShadow)
        assertFalse(dirty.isIdentity)
    }

    @Test
    fun `layer style presets are active and survive sanitization`() {
        val presets = listOf(
            LayerStyleConfig.STICKER_WHITE,
            LayerStyleConfig.NEON_HALO,
            LayerStyleConfig.DROP_CARD,
            LayerStyleConfig.EMBOSS_3D,
        )
        for (preset in presets) {
            assertFalse(preset.isIdentity)
            assertFalse(preset.sanitized().isIdentity)
        }
    }

    @Test
    fun `track matte defaults are identity and sanitized clamps bounds`() {
        val def = TrackMatteConfig()
        assertTrue(def.isIdentity)

        val dirty = TrackMatteConfig(
            mode = TrackMatteMode.LUMA_INVERTED,
            threshold = 5f,
            feather = Float.NaN,
            choke = -9f,
            contrast = 99f,
        ).sanitized()

        assertFalse(dirty.isIdentity)
        assertEquals(TrackMatteMode.LUMA_INVERTED, dirty.mode)
        assertEquals(1f, dirty.threshold, 1e-5f)
        assertEquals(TrackMatteConfig.DEFAULT_FEATHER, dirty.feather, 1e-5f)
        assertEquals(TrackMatteConfig.MIN_CHOKE, dirty.choke, 1e-5f)
        assertEquals(TrackMatteConfig.MAX_CONTRAST, dirty.contrast, 1e-5f)
    }

    @Test
    fun `clip visual effects schema v1 backward compatibility and round trip`() {
        val legacyJson = """{"filter":"CINEMA","brightness":0.1}"""
        val decodedLegacy = json.decodeFromString(ClipVisualEffects.serializer(), legacyJson)
        assertNull(decodedLegacy.layerStyle)
        assertNull(decodedLegacy.trackMatte)
        assertFalse(decodedLegacy.hasLayerStyle)
        assertFalse(decodedLegacy.hasTrackMatte)

        val rich = ClipVisualEffects(
            layerStyle = LayerStyleConfig.NEON_HALO,
            trackMatte = TrackMatteConfig(mode = TrackMatteMode.LUMA, threshold = 0.4f, feather = 0.1f),
        )
        assertTrue(rich.hasLayerStyle)
        assertTrue(rich.hasTrackMatte)
        assertFalse(rich.isIdentity)

        val encoded = json.encodeToString(ClipVisualEffects.serializer(), rich)
        val roundTrip = json.decodeFromString(ClipVisualEffects.serializer(), encoded)
        assertEquals(rich.layerStyle, roundTrip.layerStyle)
        assertEquals(rich.trackMatte, roundTrip.trackMatte)

        val stripped = ClipVisualEffects(
            layerStyle = LayerStyleConfig.DISABLED,
            trackMatte = TrackMatteConfig.DISABLED,
        ).sanitized()
        assertNull(stripped.layerStyle)
        assertNull(stripped.trackMatte)
        assertTrue(stripped.isIdentity)
    }
}
