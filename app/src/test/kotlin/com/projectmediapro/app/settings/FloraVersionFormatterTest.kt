package com.projectmediapro.app.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class FloraVersionFormatterTest {
    @Test
    fun formatFloraVersion_follows260BuildMajorRollover() {
        assertEquals("1.0.0", formatFloraVersion(0))
        assertEquals("1.0.1", formatFloraVersion(1))
        assertEquals("1.0.9", formatFloraVersion(9))
        assertEquals("1.1.0", formatFloraVersion(10))
        assertEquals("1.1.1", formatFloraVersion(11))
        assertEquals("1.25.0", formatFloraVersion(250))
        assertEquals("1.25.9", formatFloraVersion(259))
        assertEquals("2.0.0", formatFloraVersion(260))
        assertEquals("2.1.5", formatFloraVersion(275))
    }
}
