package com.example.trafficjam.ui.theme

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NightModeTest {
    private val vienna = ZoneId.of("Europe/Vienna")
    private val graz = 47.07 to 15.44

    @Test
    fun sunTimesInGrazAreRealistic() {
        // 31 October: sunrise about 06:40, sunset about 16:40 (CET).
        val (sunrise, sunset) = sunTimes(LocalDate.of(2026, 10, 31), graz.first, graz.second, vienna)!!
        assertEquals(6, sunrise.hour)
        assertEquals(16, sunset.hour)
        // Midsummer: sunset after 20:30 (CEST).
        val (_, summerSunset) = sunTimes(LocalDate.of(2026, 6, 21), graz.first, graz.second, vienna)!!
        assertEquals(20, summerSunset.hour)
    }

    @Test
    fun nightFollowsTheSun() {
        val evening = ZonedDateTime.of(2026, 10, 31, 17, 30, 0, 0, vienna)
        val afternoon = ZonedDateTime.of(2026, 10, 31, 14, 0, 0, 0, vienna)
        val earlyMorning = ZonedDateTime.of(2026, 10, 31, 5, 0, 0, 0, vienna)
        assertTrue(isNight(evening, graz))
        assertFalse(isNight(afternoon, graz))
        assertTrue(isNight(earlyMorning, graz))
    }

    @Test
    fun withoutPositionNightIsSevenToSeven() {
        assertTrue(isNight(ZonedDateTime.of(2026, 6, 21, 19, 0, 0, 0, vienna), null))
        assertFalse(isNight(ZonedDateTime.of(2026, 6, 21, 18, 59, 0, 0, vienna), null))
        assertFalse(isNight(ZonedDateTime.of(2026, 6, 21, 7, 0, 0, 0, vienna), null))
    }

    @Test
    fun polarNightHasNoSunTimes() {
        assertNull(sunTimes(LocalDate.of(2026, 12, 21), 78.2, 15.6, ZoneId.of("Arctic/Longyearbyen")))
    }
}
