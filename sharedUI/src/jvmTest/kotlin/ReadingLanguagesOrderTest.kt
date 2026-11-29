package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** ADR 0116: Settings › Language › Reading languages is an ordered list; the first is the default. */
@OptIn(ExperimentalTestApi::class)
class ReadingLanguagesOrderTest {
    private fun pref(library: io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library) = runBlocking { library.prefValue(ReadingLanguagesPref) }

    @Test fun movingUpCheckingAndTheLastOneStaysChecked() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(ReadingLanguagesPref, "en,pt") }
        setContent { TestHost(library) { LanguageSettings(library, SettingsSection.READING) } }
        val actions = onNodeWithTag("reading-language-pt").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnUiThread { actions.first { it.label.endsWith("up") }.action() }
        waitForIdle()
        assertEquals("pt,en", pref(library))
        // why: the row sits below the fold of the test window, which has no scroll here, so the click action is used instead of a pointer click
        onNodeWithTag("reading-language-ja").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals("pt,en,ja", pref(library))
        runBlocking { library.set(ReadingLanguagesPref, "en") }
        waitForIdle()
        onNodeWithTag("reading-language-en").assertIsNotEnabled()
    }
}
