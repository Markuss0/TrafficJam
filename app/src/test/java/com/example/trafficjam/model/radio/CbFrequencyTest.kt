package com.example.trafficjam.model.radio

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CbFrequencyTest {
    @Test
    fun standardChannelsHaveTheirFrequency() {
        assertEquals("27,185 MHz", cbFrequency("19", Locale.GERMAN))
        assertEquals("27.185 MHz", cbFrequency("19", Locale.ENGLISH))
        assertEquals("26,965 MHz", cbFrequency("1", Locale.GERMAN))
        assertEquals("27,065 MHz", cbFrequency("9", Locale.GERMAN))
        // Channels 23 to 25 are out of order on real CB radios.
        assertEquals("27,255 MHz", cbFrequency("23", Locale.GERMAN))
        assertEquals("27,235 MHz", cbFrequency("24", Locale.GERMAN))
        assertEquals("27,405 MHz", cbFrequency("40", Locale.GERMAN))
    }

    @Test
    fun otherChannelsHaveNone() {
        assertNull(cbFrequency("41"))
        assertNull(cbFrequency("0"))
        assertNull(cbFrequency("trucker graz"))
    }
}
