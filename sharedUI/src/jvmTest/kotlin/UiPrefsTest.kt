package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.checkModulePrefs
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class UiPrefsTest {
    @Test fun everyDeclaredPrefIsListedAndScoped() = runTest {
        checkModulePrefs(LibrarySection::class.java, listOf(LanguagePref, StartSectionPref))
    }
}
