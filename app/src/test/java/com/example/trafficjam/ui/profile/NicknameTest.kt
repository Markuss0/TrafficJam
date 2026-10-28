package com.example.trafficjam.ui.profile

import com.example.trafficjam.model.auth.UserProfile
import com.example.trafficjam.model.auth.displayName
import org.junit.Assert.assertEquals
import org.junit.Test

class NicknameTest {
    private fun profile(nickname: String?) = UserProfile(
        id = "user-1",
        email = "driver@example.com",
        username = "Fahrer-2006",
        nickname = nickname,
        visibilityEnabled = true
    )

    @Test
    fun cleanNicknameRemovesControlCharactersAndExtraSpaces() {
        assertEquals("Stau Lena", cleanNickname("  Stau\u0000   Lena ​ "))
        assertEquals("", cleanNickname("   "))
    }

    @Test
    fun displayNameFallsBackToUsername() {
        assertEquals("Fahrer-2006", profile(null).displayName)
        assertEquals("Fahrer-2006", profile(" ").displayName)
        assertEquals("Georg", profile("Georg").displayName)
    }
}
