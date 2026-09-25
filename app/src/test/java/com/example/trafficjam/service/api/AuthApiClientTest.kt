package com.example.trafficjam.service.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AuthApiClientTest {
    @Test
    fun createsBearerAuthorizationHeader() {
        assertEquals("Bearer abc123", authorizationHeader("abc123"))
    }

    @Test
    fun rejectsBlankAccessToken() {
        assertThrows(IllegalArgumentException::class.java) {
            authorizationHeader(" ")
        }
    }
}
