package com.example.trafficjam.ui.jam

import com.example.trafficjam.model.jam.JamGroup
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JamClosingNoteTest {
    private fun group(closesAt: String?) = JamGroup(
        id = "jam-1",
        name = "Stau",
        centerLatitude = 47.0,
        centerLongitude = 15.0,
        memberCount = 5,
        lengthMeters = 800,
        averageSpeedKmh = 6,
        startedAt = "2030-01-01T10:00:00.000Z",
        closesAt = closesAt,
        distanceMeters = null,
        membership = "member"
    )

    @Test
    fun closingNoteShowsLocalTime() {
        assertEquals(
            "Stau vorbei – Gruppe schließt um 04:15",
            jamClosingNote("2030-01-02T03:15:00.000Z", ZoneId.of("Europe/Vienna"))
        )
    }

    @Test
    fun invalidTimeStillShowsNote() {
        assertEquals("Stau vorbei – Gruppe schließt bald", jamClosingNote("kaputt"))
    }

    @Test
    fun groupIsOverOnlyWithClosingTime() {
        assertFalse(group(null).isOver)
        assertTrue(group("2030-01-02T03:15:00.000Z").isOver)
        assertTrue(jamStats(group("2030-01-02T03:15:00.000Z")).startsWith("Stau vorbei"))
        assertTrue(jamStats(group(null)).contains("km/h"))
    }
}
