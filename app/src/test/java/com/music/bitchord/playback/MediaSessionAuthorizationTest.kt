package com.luminous.music.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaSessionAuthorizationTest {

    @Test
    fun `own app and system media controllers are allowed`() {
        assertTrue(isControllerAllowed("com.luminous.music", "com.luminous.music", false, false, false))
        assertTrue(isControllerAllowed("com.android.systemui", "com.luminous.music", false, false, false))
        assertTrue(isControllerAllowed("com.google.android.projection.gearhead", "com.luminous.music", false, false, false))
    }

    @Test
    fun `automotive and trusted controllers keep working`() {
        assertTrue(isControllerAllowed("vendor.car", "com.luminous.music", false, true, false))
        assertTrue(isControllerAllowed("vendor.companion", "com.luminous.music", false, false, true))
        assertTrue(isControllerAllowed("vendor.trusted", "com.luminous.music", true, false, false))
    }

    @Test
    fun `an unknown third-party app is rejected`() {
        assertFalse(isControllerAllowed("com.example.malware", "com.luminous.music", false, false, false))
    }
}
