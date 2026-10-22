package com.example.trafficjam.service.location

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatInputPolicyTest {
    @Test
    fun typingIsAllowedWithoutDrivingSignal() {
        assertTrue(ChatInputPolicy.canType(false, null, 100_000L))
    }

    @Test
    fun typingIsBlockedWhileDriving() {
        assertFalse(ChatInputPolicy.canType(false, 95_000L, 100_000L))
    }

    @Test
    fun passengerMayTypeWhileDriving() {
        assertTrue(ChatInputPolicy.canType(true, 95_000L, 100_000L))
    }

    @Test
    fun staleDrivingSignalCountsAsStationary() {
        val lastDriving = 100_000L
        assertFalse(ChatInputPolicy.canType(false, lastDriving, lastDriving + 29_999L))
        assertTrue(ChatInputPolicy.canType(false, lastDriving, lastDriving + 30_000L))
    }
}
