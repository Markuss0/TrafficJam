package com.example.trafficjam.service.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceDurationTest {
    @Test
    fun formatsSecondsLikeTheDesign() {
        assertEquals("0:07", formatVoiceDuration(7_200))
        assertEquals("0:00", formatVoiceDuration(0))
        assertEquals("1:00", formatVoiceDuration(59_600))
    }
}
