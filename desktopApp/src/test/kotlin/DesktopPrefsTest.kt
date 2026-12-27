package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.checkModulePrefs
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class DesktopPrefsTest {
    @Test fun everyDeclaredPrefIsListedAndScoped() = runTest {
        checkModulePrefs(Class.forName("io.gitlab.marcosfariasdev.tyba.desktop.MainKt"), listOf(TrayAnnouncedPref))
    }
}
