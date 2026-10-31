package com.example.trafficjam.model.radio

import org.junit.Assert.assertEquals
import org.junit.Test

class TruckerChannelTest {
    @Test
    fun nameContainsTheRoadWhenKnown() {
        assertEquals("trucker a2", truckerChannelName("Trucker", "A2"))
        assertEquals("tırcılar e80", truckerChannelName("Tırcılar", " E80 "))
    }

    @Test
    fun withoutRoadOnlyTheWord() {
        assertEquals("trucker", truckerChannelName("Trucker", null))
        assertEquals("trucker", truckerChannelName("Trucker", " "))
    }

    @Test
    fun tooLongRoadFallsBackToTheWord() {
        assertEquals("trucker", truckerChannelName("Trucker", "Eine sehr lange Straße mit vielen Namen"))
    }
}
