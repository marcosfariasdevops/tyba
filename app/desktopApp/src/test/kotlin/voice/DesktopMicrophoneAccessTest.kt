package io.gitlab.marcosfariasdev.tyba.desktop.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class DesktopMicrophoneAccessTest {
    @Test
    fun theSettingsOfTheMicrophoneOpenWhereTheSystemHasThem() {
        assertEquals("open", microphoneSettings(DesktopOs.MACOS)?.first())
        assertEquals("ms-settings:privacy-microphone", microphoneSettings(DesktopOs.WINDOWS)?.last())
        assertNull(microphoneSettings(DesktopOs.LINUX))
    }

    @Test
    fun aDesktopIsNeverAsked() = runTest {
        val access = DesktopMicrophoneAccess(DesktopOs.LINUX)
        assertFalse(access.request())
        access.openSettings()
    }
}
