package com.example.trafficjam.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AuthConflictParserTest {
    @Test
    fun `reads email conflict`() {
        assertEquals("email", parseConflictField("""{"error":"Email already in use","field":"email"}"""))
    }

    @Test
    fun `reads username conflict`() {
        assertEquals("username", parseConflictField("""{"error":"Username already in use","field":"username"}"""))
    }

    @Test
    fun `ignores old or unknown conflict responses`() {
        assertNull(parseConflictField("""{"error":"Email or username already in use"}"""))
        assertNull(parseConflictField("""{"field":"unknown"}"""))
    }
}
