package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_title
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class AppLanguageFlagsTest {
    @Test
    fun theAppLanguagePickerShowsAFlagPerLanguage() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { LanguageSettings(library, SettingsSection.LANGUAGE) } }
        onNodeWithText(runBlocking { getString(Res.string.lang_title) }).performClick()
        for (code in listOf("US", "BR", "CN")) onNodeWithTag("language-flag-$code", useUnmergedTree = true).assertExists()
    }
}
