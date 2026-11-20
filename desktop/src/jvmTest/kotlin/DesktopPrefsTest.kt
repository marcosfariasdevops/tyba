package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.checkModulePrefs
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopPrefsTest {
    @Test fun devicePrefsStayOnTheDevice() = runTest {
        assertEquals(PrefScope.DEVICE, TrayAnnouncedPref.scope)
        checkModulePrefs(mapOf("TrayAnnouncedPref" to TrayAnnouncedPref), File("src/jvmMain/kotlin"))
    }
}
