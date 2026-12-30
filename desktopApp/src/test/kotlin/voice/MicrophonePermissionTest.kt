package io.gitlab.marcosfariasdev.tyba.desktop.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import kotlin.test.Test
import kotlin.test.assertEquals

class MicrophonePermissionTest {
    @Test
    fun macOSTellsApartNotAskedRefusedAndAllowed() {
        // why: AVAuthorizationStatus counts not determined, restricted, denied, authorized
        assertEquals(listOf(null, false, false, true), (0L..3L).map { macMicrophonePermission { it }() })
    }

    @Test
    fun anySwitchOfWindowsTurnsTheMicrophoneOff() {
        val off = mutableSetOf<Pair<Hive, String>>()
        val asked = mutableSetOf<Pair<Hive, String>>()
        val allowed = windowsMicrophonePermission { hive, key ->
            asked += hive to key
            if (hive to key in off) "Deny" else "Allow"
        }
        assertEquals(true, allowed())
        assertEquals(3, asked.size)
        for (switch in asked.toList()) {
            off += switch
            assertEquals(false, allowed(), "$switch")
            off.clear()
        }
        assertEquals(true, windowsMicrophonePermission { _, _ -> null }(), "an older Windows has no switches")
    }

    @Test
    fun linuxAsksNobody() {
        assertEquals(true, microphonePermission(DesktopOs.LINUX)())
    }
}
