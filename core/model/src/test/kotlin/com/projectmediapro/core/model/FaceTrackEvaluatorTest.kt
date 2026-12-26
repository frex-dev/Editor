package com.projectmediapro.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceTrackEvaluatorTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `sampleAt interpolates linearly and respects gap bounds`() {
        val samples = listOf(
            FaceTrackSample(timeMs = 0L, centerX = 0.2f, centerY = 0.4f, radiusX = 0.10f, radiusY = 0.14f),
            FaceTrackSample(timeMs = 1_000L, centerX = 0.6f, centerY = 0.8f, radiusX = 0.20f, radiusY = 0.24f),
        )
        val mid = FaceTrackEvaluator.sampleAt(samples, 500L)
        assertNotNull(mid)
        assertEquals(0.4f, requireNotNull(mid).centerX, 1e-4f)
        assertEquals(0.6f, mid.centerY, 1e-4f)
        assertEquals(0.15f, mid.radiusX, 1e-4f)
        assertEquals(0.19f, mid.radiusY, 1e-4f)

        // Beyond MAX_EXTRAPOLATE_GAP_MS returns null
        assertNull(FaceTrackEvaluator.sampleAt(samples, 1_000L + FaceTrackEvaluator.MAX_EXTRAPOLATE_GAP_MS + 1L))
        assertNull(FaceTrackEvaluator.sampleAt(emptyList(), 500L))
    }

    @Test
    fun `smoothSamples reduces spike jitter while preserving count and bounds`() {
        val raw = listOf(
            FaceTrackSample(0L, 0.50f, 0.50f, 0.14f, 0.18f),
            FaceTrackSample(250L, 0.80f, 0.50f, 0.14f, 0.18f),
            FaceTrackSample(500L, 0.50f, 0.50f, 0.14f, 0.18f),
        )
        val smoothed = FaceTrackEvaluator.smoothSamples(raw, alpha = 0.35f)
        assertEquals(3, smoothed.size)
        assertTrue("spike should be damped", smoothed[1].centerX < 0.75f && smoothed[1].centerX > 0.50f)
    }

    @Test
    fun `applyParentLink tracks face delta and scale ratio 1 to 1`() {
        val faceConfig = FaceTrackConfig(
            samples = listOf(
                FaceTrackSample(0L, centerX = 0.30f, centerY = 0.40f, radiusX = 0.10f, radiusY = 0.14f),
                FaceTrackSample(2_000L, centerX = 0.50f, centerY = 0.60f, radiusX = 0.15f, radiusY = 0.21f),
            ),
            autoBlurEnabled = true,
        )
        val videoClip = Clip(
            id = "v1",
            mediaUri = "media/v1.mp4",
            startTimeMs = 0L,
            durationMs = 2_000L,
            visualEffects = ClipVisualEffects(faceTrack = faceConfig),
        )
        val overlayClip = Clip(
            id = "ov1",
            mediaUri = "media/sticker.png",
            startTimeMs = 0L,
            durationMs = 2_000L,
            overlayCenterX = 0.35f,
            overlayCenterY = 0.25f,
            parentLink = LayerParentLink(
                parentClipId = "v1",
                mode = ParentLinkMode.FACE_LOCK,
                followPosition = true,
                followScale = true,
                anchorTimeMs = 0L,
            ),
        )
        val project = Project(
            id = "p1",
            title = "Test",
            tracks = listOf(
                Track(id = "t-vid", type = TrackType.VIDEO, clips = listOf(videoClip)),
                Track(id = "t-ov", type = TrackType.OVERLAY, clips = listOf(overlayClip)),
            ),
        )
        val base = ResolvedOverlayTransform(0.35f, 0.25f, 1.0f, 0f, 1f)
        val atEnd = FaceTrackEvaluator.applyParentLink(project, overlayClip, 2_000L, base)
        assertEquals(0.55f, atEnd.centerX, 1e-4f)
        assertEquals(0.45f, atEnd.centerY, 1e-4f)
        assertEquals(1.50f, atEnd.scale, 1e-4f)
    }

    @Test
    fun `schema v1 backward compatibility for faceTrack and parentLink`() {
        val legacyFx = json.decodeFromString(ClipVisualEffects.serializer(), """{"brightness":0.0}""")
        assertNull(legacyFx.faceTrack)
        assertFalse(legacyFx.hasFaceTrack)

        val fx = ClipVisualEffects(
            faceTrack = FaceTrackConfig(
                samples = listOf(FaceTrackSample(100L, 0.5f, 0.5f, 0.12f, 0.16f)),
                autoBlurEnabled = true,
                blurStyle = FaceBlurStyle.PIXELATE,
            ),
        )
        val rt = json.decodeFromString(
            ClipVisualEffects.serializer(),
            json.encodeToString(ClipVisualEffects.serializer(), fx),
        )
        assertEquals(fx.faceTrack, rt.faceTrack)
        assertTrue(rt.hasActiveFaceBlur)
    }
}
