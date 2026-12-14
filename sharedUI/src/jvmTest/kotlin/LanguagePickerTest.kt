package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SectionContent
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** docs/ui.md: one language picker for every language selector. */
@OptIn(ExperimentalTestApi::class)
class LanguagePickerTest {
    private fun reading(library: Library) = runBlocking { library.prefs.prefValue(ReadingLanguagesPref) }

    @Test fun contentPickersOfferEveryIsoLanguageAndTheRegionsSourcesUse() {
        assertTrue(CONTENT_LANGUAGES.size > 150, "only ${CONTENT_LANGUAGES.size}")
        assertTrue(CONTENT_LANGUAGES.containsAll(listOf("pt-BR", "pt-PT", "es-419", "zh-Hans", "zh-Hant", "eo", "yo")))
        assertFalse("iw" in CONTENT_LANGUAGES)
        assertEquals(CONTENT_LANGUAGES.size, CONTENT_LANGUAGES.distinct().size)
    }

    @Test fun anEntryReadsTheNameThenTheNativeName() {
        assertEquals("Japanese · 日本語", languageEntryLabel("ja"))
        assertEquals("English", languageEntryLabel("en"))
    }

    @Test fun pickedComeFirstThenCommonThenTheRestByName() {
        val order = pickerLanguages(listOf("yo", "ja", "eo", "en", "pt-PT"), picked = listOf("pt-pt"), common = listOf("ja", "en"), query = "", ::languageName)
        assertEquals(listOf("pt-PT", "en", "ja", "eo", "yo"), order)
    }

    @Test fun searchFindsTheNameTheNativeNameOrTheTagWithoutAccents() {
        val all = listOf("ja", "pt-BR", "pt-PT", "en")
        assertEquals(listOf("ja"), pickerLanguages(all, emptyList(), emptyList(), "日本", ::languageEntryLabel))
        assertEquals(listOf("pt-BR", "pt-PT"), pickerLanguages(all, emptyList(), emptyList(), "portugues", ::languageEntryLabel))
        assertEquals(listOf("pt-PT"), pickerLanguages(all, emptyList(), emptyList(), "pt-pt", ::languageEntryLabel))
    }

    @Test fun aReadingLanguageOutsideTheOldListIsFoundPickedAndOrdered() = runDesktopComposeUiTest(1200, 1400) {
        val library = testLibrary()
        runBlocking { library.prefs.set(ReadingLanguagesPref, "en") }
        setContent { TestHost(library, shell = testShell(expanded = true)) { SectionContent(testSettingsModel(library), SettingsSection.READING, SettingsSection.READING) } }
        onNodeWithTag("reading-languages").performClick()
        onNodeWithTag("language-en").assertIsOn().assertIsNotEnabled()
        onNodeWithTag("language-search").performTextInput("portugal")
        onNodeWithTag("language-pt-pt").performClick()
        waitUntil { reading(library) == "en,pt-PT" }
        onNodeWithTag("language-search").performTextClearance()
        val actions = onNodeWithTag("language-pt-pt").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnUiThread { actions.first { it.label.endsWith("up") }.action() }
        waitUntil { reading(library) == "pt-PT,en" }
        val bounds = onNodeWithTag("language-picker").getBoundsInRoot()
        assertTrue(bounds.bottom - bounds.top <= DialogMaxHeight, "picker is ${bounds.bottom - bounds.top} tall")
    }

    @Test fun theAppLanguageListsOnlyTheTranslationsWithFlagsAndNativeNames() = runDesktopComposeUiTest(1200, 1400) {
        val library = testLibrary()
        setContent { TestHost(library) { SectionContent(testSettingsModel(library), SettingsSection.LANGUAGE, SettingsSection.LANGUAGE) } }
        onNodeWithTag("app-language").performClick()
        for (code in listOf("US", "BR", "CN")) onNodeWithTag("language-flag-$code", useUnmergedTree = true).assertExists()
        onNodeWithText(languageEntryLabel("pt-BR")).assertExists()
        assertTrue(languageEntryLabel("pt-BR").endsWith("Português (Brasil)"))
        onNodeWithTag("language-search").assertDoesNotExist()
        onNodeWithTag("language-ja").assertDoesNotExist()
    }

    @Test fun aSingleChoiceSearchesAndSaves() = runDesktopComposeUiTest(1200, 1400) {
        val library = testLibrary()
        setContent { TestHost(library) { SectionContent(testSettingsModel(library), SettingsSection.TITLES, SettingsSection.TITLES) } }
        onNodeWithTag("titles-language").performClick()
        onNodeWithTag("language-search").performTextInput("galic")
        onNodeWithTag("language-gl").performClick()
        waitUntil { runBlocking { library.prefs.prefValue(TitlesLanguagePref) } == "gl" }
    }
}
