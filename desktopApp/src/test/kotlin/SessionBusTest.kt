package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.desktop.tray.SniTray
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class SessionBusTest {
    // why: #2027, dbus-java looks for a bus for about 45 s on macOS, which has none, and the window waited for the answer
    @Test
    fun aSystemWithoutASessionBusIsNotAskedForOne() {
        listOf(DesktopOs.MACOS, DesktopOs.WINDOWS).forEach { os ->
            assertFailsWith<IllegalStateException> { openSessionBus(os) }
            assertFalse(SniTray.watcherPresent(os))
        }
    }
}
