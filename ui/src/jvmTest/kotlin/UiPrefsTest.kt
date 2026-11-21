package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.checkModulePrefs
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class UiPrefsTest {
    private val prefs = mapOf("LanguagePref" to LanguagePref, "StartSectionPref" to StartSectionPref)

    @Test fun devicePrefsStayOnTheDevice() = runTest {
        for (p in prefs.values) assertEquals(PrefScope.DEVICE, p.scope, p.key)
        checkModulePrefs(prefs, File("src/commonMain/kotlin"))
    }
}
