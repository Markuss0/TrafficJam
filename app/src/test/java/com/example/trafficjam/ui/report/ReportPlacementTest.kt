package com.example.trafficjam.ui.report

import com.example.trafficjam.model.GeoPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportPlacementTest {
    private val own = GeoPosition(47.0, 15.0)

    @Test
    fun pinNearOwnPositionUsesOwnPosition() {
        assertNull(chosenReportPlace(own, GeoPosition(47.0002, 15.0)))
    }

    @Test
    fun movedPinIsSent() {
        val pin = GeoPosition(47.005, 15.0)
        assertEquals(pin, chosenReportPlace(own, pin))
        assertTrue(isPlacementAllowed(own, pin))
    }

    @Test
    fun pinMoreThanTwoKilometersAwayIsNotAllowed() {
        // About 3.3 km north.
        assertFalse(isPlacementAllowed(own, GeoPosition(47.03, 15.0)))
        assertEquals(3_336.0, placementDistanceMeters(own, GeoPosition(47.03, 15.0)), 5.0)
    }
}
