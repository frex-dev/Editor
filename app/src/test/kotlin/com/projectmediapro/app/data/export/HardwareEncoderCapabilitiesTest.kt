package com.projectmediapro.app.data.export

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HardwareEncoderCapabilitiesTest {

    @Before
    fun setUp() {
        HardwareEncoderCapabilities.clearCache()
    }

    @After
    fun tearDown() {
        HardwareEncoderCapabilities.clearCache()
    }

    @Test
    fun `hardware codec name classification distinguishes hardware from software encoders`() {
        assertTrue(HardwareEncoderCapabilities.isHardwareEncoderName("c2.qti.hevc.encoder"))
        assertTrue(HardwareEncoderCapabilities.isHardwareEncoderName("c2.qti.avc.encoder"))
        assertTrue(HardwareEncoderCapabilities.isHardwareEncoderName("c2.exynos.h264.encoder"))
        assertTrue(HardwareEncoderCapabilities.isHardwareEncoderName("OMX.qcom.video.encoder.avc"))
        assertTrue(HardwareEncoderCapabilities.isHardwareEncoderName("c2.mtk.hevc.encoder"))

        assertFalse(HardwareEncoderCapabilities.isHardwareEncoderName("c2.android.avc.encoder"))
        assertFalse(HardwareEncoderCapabilities.isHardwareEncoderName("c2.android.hevc.encoder"))
        assertFalse(HardwareEncoderCapabilities.isHardwareEncoderName("OMX.google.h264.encoder"))
        assertFalse(HardwareEncoderCapabilities.isHardwareEncoderName("OMX.SEC.avc.sw.enc"))
        assertFalse(HardwareEncoderCapabilities.isHardwareEncoderName(""))
        assertFalse(HardwareEncoderCapabilities.isHardwareEncoderName("   "))
    }

    @Test
    fun `buildReport identifies H264 and HEVC hardware encoders and excludes software`() {
        val hwH264 = HardwareCodecInfo(
            codecName = "c2.qti.avc.encoder",
            mimeType = ExportSpec.MIME_H264,
            isHardwareAccelerated = true,
            minWidth = 96,
            maxWidth = 3840,
            minHeight = 96,
            maxHeight = 2160,
            minFrameRate = 1,
            maxFrameRate = 60,
            supportedResolutions = listOf(
                ResolutionCapability("720p", 1280, 720, 60),
                ResolutionCapability("1080p", 1920, 1080, 60),
                ResolutionCapability("2160p", 3840, 2160, 30),
            ),
        )
        val hwHevc = HardwareCodecInfo(
            codecName = "c2.qti.hevc.encoder",
            mimeType = ExportSpec.MIME_HEVC,
            isHardwareAccelerated = true,
            minWidth = 96,
            maxWidth = 3840,
            minHeight = 96,
            maxHeight = 2160,
            minFrameRate = 1,
            maxFrameRate = 60,
            supportedResolutions = listOf(
                ResolutionCapability("1080p", 1920, 1080, 60),
                ResolutionCapability("2160p", 3840, 2160, 60),
            ),
        )
        val swH264 = HardwareCodecInfo(
            codecName = "c2.android.avc.encoder",
            mimeType = ExportSpec.MIME_H264,
            isHardwareAccelerated = false,
            minWidth = 64,
            maxWidth = 1920,
            minHeight = 64,
            maxHeight = 1080,
            minFrameRate = 1,
            maxFrameRate = 30,
        )

        val report = HardwareEncoderCapabilities.buildReport(listOf(hwH264, hwHevc, swH264))

        assertFalse(report.detectionFailed)
        assertTrue(report.supportsHardwareH264)
        assertTrue(report.supportsHardwareHevc)
        assertEquals(1, report.h264Encoders.size)
        assertEquals(1, report.hevcEncoders.size)
        assertEquals("c2.qti.avc.encoder", report.preferredH264?.codecName)
        assertEquals("c2.qti.hevc.encoder", report.preferredHevc?.codecName)
        assertTrue(report.supports(ExportSpec.MIME_H264, 1920, 1080, 60))
        assertTrue(report.supports(ExportSpec.MIME_H264, 1080, 1920, 60)) // portrait
        assertFalse(report.supports(ExportSpec.MIME_H264, 3840, 2160, 60)) // 2160p capped at 30fps
        assertTrue(report.supports(ExportSpec.MIME_HEVC, 3840, 2160, 60))
    }

    @Test
    fun `unsupported device returns empty report without crashing`() {
        val report = HardwareEncoderCapabilities.buildReport(emptyList())

        assertFalse(report.detectionFailed)
        assertFalse(report.supportsHardwareH264)
        assertFalse(report.supportsHardwareHevc)
        assertNull(report.preferredH264)
        assertNull(report.preferredHevc)
        assertFalse(report.supports(ExportSpec.MIME_H264, 1280, 720, 30))
        assertTrue(report.formatSummary().contains("H.264=none"))
        assertTrue(report.formatSummary().contains("HEVC=none"))
    }

    @Test
    fun `detection failure is caught safely and cached`() {
        var calls = 0
        val first = HardwareEncoderCapabilities.detectWithProvider {
            calls += 1
            throw IllegalStateException("MediaCodecList unavailable")
        }
        val second = HardwareEncoderCapabilities.detectWithProvider {
            calls += 1
            HardwareEncoderReport()
        }

        assertTrue(first.detectionFailed)
        assertEquals("MediaCodecList unavailable", first.failureReason)
        assertEquals(first, second)
        assertEquals(1, calls)
    }

    @Test
    fun `caching reuses result until forceRefresh or clearCache`() {
        var calls = 0
        val sample = HardwareCodecInfo(
            codecName = "c2.qti.avc.encoder",
            mimeType = ExportSpec.MIME_H264,
            isHardwareAccelerated = true,
            minWidth = 64,
            maxWidth = 1920,
            minHeight = 64,
            maxHeight = 1080,
            minFrameRate = 1,
            maxFrameRate = 60,
            supportedResolutions = listOf(ResolutionCapability("1080p", 1920, 1080, 60)),
        )

        val r1 = HardwareEncoderCapabilities.detectWithProvider {
            calls += 1
            HardwareEncoderCapabilities.buildReport(listOf(sample))
        }
        val r2 = HardwareEncoderCapabilities.detectWithProvider {
            calls += 1
            HardwareEncoderReport()
        }
        assertEquals(1, calls)
        assertNotNull(r1.preferredH264)
        assertEquals(r1, r2)

        val r3 = HardwareEncoderCapabilities.detectWithProvider(forceRefresh = true) {
            calls += 1
            HardwareEncoderReport()
        }
        assertEquals(2, calls)
        assertFalse(r3.supportsHardwareH264)
    }
}
