package com.example.trafficjam.service.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class JamAheadTest {
    // Driving north; 0.01 degrees of latitude are about 1.1 km.
    private val fast = 100f / 3.6f
    private fun jamNorth(id: String = "a", bearing: Double? = 0.0, offset: Double = 0.015) =
        JamAheadTarget(id, listOf((47.0 + offset) to 16.0), bearing)

    private fun find(target: JamAheadTarget, speed: Float = fast, bearing: Double = 0.0) =
        JamAhead.find(47.0, 16.0, speed, bearing, listOf(target))

    @Test
    fun warnsAboutAJamAheadInTheSameDirection() {
        val warning = find(jamNorth())
        assertNotNull(warning)
        assertEquals(1_700, warning!!.distanceMeters)
    }

    @Test
    fun onlyAboveSixtyKilometersPerHour() {
        assertNull(find(jamNorth(), speed = 50f / 3.6f))
        assertNull(find(jamNorth(), speed = 60f / 3.6f))
        assertNotNull(find(jamNorth(), speed = 61f / 3.6f))
    }

    @Test
    fun oncomingTrafficAndUnknownDirectionsAreLeftOut() {
        assertNull(find(jamNorth(bearing = 180.0)))
        assertNull(find(jamNorth(bearing = null)))
    }

    @Test
    fun aJamBehindOrToTheSideIsLeftOut() {
        assertNull(find(jamNorth(offset = -0.015)))
        assertNull(find(jamNorth(), bearing = 90.0))
        assertNull(find(JamAheadTarget("side", listOf(47.0 to 16.02), 0.0)))
    }

    @Test
    fun tooFarAndAlreadyThereGiveNoWarning() {
        assertNull(find(jamNorth(offset = 0.03)))
        assertNull(find(jamNorth(offset = 0.0005)))
    }

    @Test
    fun theNearestPointCounts() {
        val target = JamAheadTarget("long", listOf(47.03 to 16.0, 47.01 to 16.0), 0.0)
        assertEquals(1_100, find(target)!!.distanceMeters)
    }

    @Test
    fun aJamWarnsOnlyOnceAlsoWhenReportedTwice() {
        val tracker = JamAheadTracker()
        val targets = listOf(jamNorth("group"), jamNorth("report", offset = 0.016))
        assertNotNull(tracker.check(47.0, 16.0, fast, 0.0, targets))
        assertNull(tracker.check(47.001, 16.0, fast, 0.0, targets))
        assertNotNull(tracker.check(47.0, 16.0, fast, 0.0, targets + jamNorth("new")))
    }
}
