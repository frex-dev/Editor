package com.projectmediapro.app.editor

import android.content.pm.ActivityInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorLandscapeRedesignTest {

    @Test
    fun orientationPolicy_restoresNonLandscapeAndClearsInheritedLandscape() {
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            EditorOrientationPolicy.resolveRestoreOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            EditorOrientationPolicy.resolveRestoreOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            EditorOrientationPolicy.resolveRestoreOrientation(ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            EditorOrientationPolicy.resolveRestoreOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
            EditorOrientationPolicy.resolveRestoreOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            EditorOrientationPolicy.resolveRestoreOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
            EditorOrientationPolicy.EDITOR_ORIENTATION,
        )
    }

    @Test
    fun filmstripMath_handlesStillImagesAndVideoTrimQuantization() {
        val stillTimes = TimelineFilmstripMath.computeSampleTimesMs(
            trimStartMs = 0L,
            trimEndMs = 4_000L,
            slotCount = 4,
            isStillImage = true,
        )
        assertEquals(listOf(0L, 0L, 0L, 0L), stillTimes)

        val videoTimes = TimelineFilmstripMath.computeSampleTimesMs(
            trimStartMs = 2_000L,
            trimEndMs = 10_000L,
            slotCount = 4,
            isStillImage = false,
            quantizeMs = 500L,
        )
        assertEquals(4, videoTimes.size)
        assertTrue(videoTimes.all { it in 2_000L..10_000L })
        assertTrue(videoTimes.zipWithNext().all { (a, b) -> a <= b })
        assertTrue(videoTimes.all { it % 500L == 0L })

        assertEquals(1, TimelineFilmstripMath.computeSlotCount(0f, 44f))
        assertEquals(5, TimelineFilmstripMath.computeSlotCount(200f, 44f))
        assertEquals(20, TimelineFilmstripMath.computeSlotCount(5000f, 44f, maxSlots = 20))
    }

    @Test
    fun waveformMath_slicesTrimRangeAndClampsNormalizedPeaks() {
        val empty = TimelineWaveformMath.sliceAndResample(FloatArray(0), 10_000L, 0L, 5_000L, 8)
        assertEquals(0, empty.size)

        val peaks = floatArrayOf(0.1f, 0.2f, 0.8f, 0.9f, 0.3f, 0.4f, 1.5f, 0.5f)
        val firstHalf = TimelineWaveformMath.sliceAndResample(
            fullPeaks = peaks,
            sourceDurationMs = 8_000L,
            trimStartMs = 0L,
            trimEndMs = 4_000L,
            targetBars = 4,
        )
        assertEquals(4, firstHalf.size)
        assertEquals(0.1f, firstHalf[0], 0.001f)
        assertEquals(0.9f, firstHalf[3], 0.001f)

        val secondHalf = TimelineWaveformMath.sliceAndResample(
            fullPeaks = peaks,
            sourceDurationMs = 8_000L,
            trimStartMs = 4_000L,
            trimEndMs = 8_000L,
            targetBars = 4,
        )
        assertEquals(4, secondHalf.size)
        assertEquals(1.0f, secondHalf[2], 0.001f) // clamped from 1.5f
        assertEquals(0.5f, secondHalf[3], 0.001f)
    }

    @Test
    fun contextualPanelPolicy_tailorsActionsPerClipType() {
        val videoActions = EditorContextualPanelPolicy.actionIdsFor(ToolbarSelectionKind.VIDEO)
        assertTrue(
            videoActions.containsAll(
                listOf("trim", "copy", "volume", "speed", "adjustments", "filters", "animate", "crop", "transform", "mask", "loop", "replace", "delete"),
            ),
        )
        assertFalse(videoActions.contains("fx"))

        val stillActions = EditorContextualPanelPolicy.actionIdsFor(ToolbarSelectionKind.VIDEO_STILL)
        assertTrue(stillActions.containsAll(listOf("trim", "copy", "animate", "speed", "adjustments", "filters", "crop", "transform", "loop", "replace", "delete")))
        assertFalse(stillActions.contains("fx"))
        assertFalse(stillActions.contains("volume"))

        val audioActions = EditorContextualPanelPolicy.actionIdsFor(ToolbarSelectionKind.AUDIO)
        assertTrue(audioActions.containsAll(listOf("trim", "copy", "volume", "speed", "audition", "loop", "delete")))
        assertFalse(audioActions.contains("crop"))

        val imgOverlayActions = EditorContextualPanelPolicy.actionIdsFor(ToolbarSelectionKind.OVERLAY, isVideoOverlay = false)
        assertTrue(imgOverlayActions.containsAll(listOf("trim", "copy", "animate", "speed", "opacity", "blending", "crop", "transform", "filters", "adjustments", "loop", "delete")))
        assertFalse(imgOverlayActions.contains("fx"))
        assertTrue(imgOverlayActions.contains("chroma"))

        val vidOverlayActions = EditorContextualPanelPolicy.actionIdsFor(ToolbarSelectionKind.OVERLAY, isVideoOverlay = true)
        assertTrue(vidOverlayActions.containsAll(listOf("chroma", "volume", "speed")))

        val shapeActions = EditorContextualPanelPolicy.actionIdsFor(ToolbarSelectionKind.OVERLAY, isMorphShape = true)
        assertTrue(shapeActions.containsAll(listOf("shapes", "color", "opacity", "blending", "border", "glow", "shadow", "animate", "filters", "adjustments", "crop", "transform", "trim", "loop", "delete")))

        val textActions = EditorContextualPanelPolicy.actionIdsFor(ToolbarSelectionKind.TEXT)
        assertTrue(textActions.containsAll(listOf("edit_text", "text_color", "text_shadow", "text_background", "transform", "text_border", "text_glow", "text_alignment", "text_3d", "animate", "opacity", "blending", "trim", "copy", "loop", "delete")))

        assertEquals(
            listOf("edit_captions", "reset_xform", "delete_captions"),
            EditorContextualPanelPolicy.actionIdsFor(ToolbarSelectionKind.CAPTIONS),
        )
        assertEquals(
            listOf("edit_news", "reset_xform", "delete_news"),
            EditorContextualPanelPolicy.actionIdsFor(ToolbarSelectionKind.NEWS),
        )
        assertTrue(EditorContextualPanelPolicy.actionIdsFor(ToolbarSelectionKind.NONE).isEmpty())
    }
}
