package com.projectmediapro.app.playback.effects

import com.projectmediapro.core.model.AutoCutoutConfig
import com.projectmediapro.core.model.RotoSeedPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RotoMatteEngineTest {

    private fun makeSyntheticSceneRgba(): ByteArray {
        val rgba = ByteArray(AutoCutoutMath.RGBA_BYTE_COUNT)
        for (y in 0 until RotoMatteEngine.SIZE) {
            for (x in 0 until RotoMatteEngine.SIZE) {
                val idx = (y * RotoMatteEngine.SIZE + x) * 4
                val inBox = x in 100..220 && y in 100..220
                if (inBox) {
                    // Bright crimson subject box in center
                    rgba[idx] = 220.toByte()
                    rgba[idx + 1] = 35.toByte()
                    rgba[idx + 2] = 45.toByte()
                    rgba[idx + 3] = 255.toByte()
                } else {
                    // Dark cool slate background
                    rgba[idx] = 20.toByte()
                    rgba[idx + 1] = 30.toByte()
                    rgba[idx + 2] = 55.toByte()
                    rgba[idx + 3] = 255.toByte()
                }
            }
        }
        return rgba
    }

    @Test
    fun singleForegroundTap_isolatesCenterObjectFromPerimeterBackground() {
        val rgba = makeSyntheticSceneRgba()
        val matte = RotoMatteEngine.segmentFromRgba320(
            rgbaBytes = rgba,
            seeds = listOf(RotoSeedPoint(x = 0.5f, y = 0.5f, foreground = true)),
        )
        assertEquals(RotoMatteEngine.PIXEL_COUNT, matte.size)
        val centerAlpha = matte[160 * RotoMatteEngine.SIZE + 160].toInt() and 0xFF
        val cornerAlpha = matte[10 * RotoMatteEngine.SIZE + 10].toInt() and 0xFF
        assertTrue("Center subject should have high alpha, got $centerAlpha", centerAlpha >= 200)
        assertTrue("Corner background should have low alpha, got $cornerAlpha", cornerAlpha <= 50)
    }

    @Test
    fun explicitBackgroundSeed_refinesNegativeRegion() {
        val rgba = makeSyntheticSceneRgba()
        val matte = RotoMatteEngine.segmentFromRgba320(
            rgbaBytes = rgba,
            seeds = listOf(
                RotoSeedPoint(x = 0.5f, y = 0.5f, foreground = true),
                RotoSeedPoint(x = 0.05f, y = 0.05f, foreground = false),
            ),
        )
        val centerAlpha = matte[160 * RotoMatteEngine.SIZE + 160].toInt() and 0xFF
        val bgAlpha = matte[16 * RotoMatteEngine.SIZE + 16].toInt() and 0xFF
        assertTrue("Center subject should stay opaque, got $centerAlpha", centerAlpha >= 200)
        assertTrue("Excluded background should stay transparent, got $bgAlpha", bgAlpha <= 40)
    }

    @Test
    fun noForegroundSeeds_returnsEmptyOrPriorMatteSafely() {
        val rgba = makeSyntheticSceneRgba()
        val empty = RotoMatteEngine.segmentFromRgba320(rgba, emptyList())
        assertTrue(empty.all { it == 0.toByte() })

        val prior = ByteArray(RotoMatteEngine.PIXEL_COUNT) { 180.toByte() }
        val fallback = RotoMatteEngine.segmentFromRgba320(rgba, emptyList(), prior)
        assertEquals(180, fallback[0].toInt() and 0xFF)
    }

    @Test
    fun autoCutoutConfigSanitized_capsSeedsAndRejectsPathTraversal() {
        val manySeeds = List(50) { RotoSeedPoint(x = 2.5f, y = -1f, foreground = true) }
        val cfg = AutoCutoutConfig(
            enabled = true,
            frozenMatteUri = "../etc/passwd",
            rotoSeeds = manySeeds,
        ).sanitized()
        assertEquals(AutoCutoutConfig.MAX_ROTO_SEEDS, cfg.rotoSeeds.size)
        assertEquals(1f, cfg.rotoSeeds.first().x, 1e-4f)
        assertEquals(0f, cfg.rotoSeeds.first().y, 1e-4f)
        assertFalse(cfg.hasFrozenMatte)
    }
}
