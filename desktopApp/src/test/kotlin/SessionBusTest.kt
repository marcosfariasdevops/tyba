package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.desktop.tray.SniTray
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class SessionBusTest {
    // why: #2027, macOS has no bus, and dbus-java looks this computer's name up and then tries for about 10 s before it says so, while the window waits
    @Test
    fun aSystemWithoutASessionBusIsNotAskedForOne() {
        listOf(DesktopOs.MACOS, DesktopOs.WINDOWS).forEach { os ->
            assertFailsWith<IllegalStateException> { openSessionBus(os) }
            assertFalse(SniTray.watcherPresent(os))
        }
    }
}
