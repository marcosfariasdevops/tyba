package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.checkModulePrefs
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.HideSubscribedInSearchPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.library.StartSectionPref
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class UiPrefsTest {
    @Test fun everyDeclaredPrefIsListedAndScoped() = runTest {
        checkModulePrefs(LibrarySection::class.java, listOf(LanguagePref, StartSectionPref, HideSubscribedInSearchPref))
    }
}
