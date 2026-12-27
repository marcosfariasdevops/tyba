package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.checkModulePrefs
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.HideSubscribedInSearchPref
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class UiPrefsTest {
    @Test fun everyDeclaredPrefIsListedAndScoped() = runTest {
        checkModulePrefs(
            LibrarySection::class.java,
            listOf(LanguagePref, StartSectionPref, HideSubscribedInSearchPref, lastCardShapePref("browse")),
            families = setOf("PrefsKt.lastCardShapePref"),
        )
    }
}
