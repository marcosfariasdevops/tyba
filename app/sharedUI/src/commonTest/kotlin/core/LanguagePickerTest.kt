package io.gitlab.marcosfariasdev.tyba.sharedui.core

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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.APP_LANGUAGE
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CONTENT_LANGUAGES
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DialogMaxHeight
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageEntryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pickerLanguages
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SectionContent
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** docs/ui.md: one language picker for every language selector. */
@OptIn(ExperimentalTestApi::class)
class LanguagePickerTest : UiTest() {
    private fun reading(graph: TestGraph) = runBlocking { graph.prefs.prefValue(ReadingLanguagesPref) }
    private fun kept(graph: TestGraph) = runBlocking { graph.prefs.prefValue(KeptLanguagesPref) }
    private fun other(graph: TestGraph) = runBlocking { graph.prefs.prefValue(OtherLanguagesPref) }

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

    @Test fun aReadingLanguageOutsideTheOldListIsFoundPickedAndOrdered() = runComposeUiTest(1200, 1400) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(ReadingLanguagesPref, "en") }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SectionContent(testSettingsModel(graph), SettingsSection.READING, SettingsSection.READING, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("reading-languages").performClick()
        onNodeWithTag("language-en").assertIsOn().assertIsNotEnabled()
        onNodeWithTag("language-search").performTextInput("portugal")
        onNodeWithTag("language-pt-pt").performClick()
        waitUntil { reading(graph) == "en,pt-PT" }
        onNodeWithTag("language-search").performTextClearance()
        val actions = onNodeWithTag("language-pt-pt").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        runOnUiThread { actions.first { it.label.endsWith("up") }.action() }
        waitUntil { reading(graph) == "pt-PT,en" }
        val bounds = onNodeWithTag("language-picker").getBoundsInRoot()
        assertTrue(bounds.bottom - bounds.top <= DialogMaxHeight, "picker is ${bounds.bottom - bounds.top} tall")
    }

    @Test fun theAppLanguageListsOnlyTheTranslationsWithFlagsAndNativeNames() = runComposeUiTest(1200, 1400) {
        val graph = testGraph()
        setContent { TestHost(graph) { SectionContent(testSettingsModel(graph), SettingsSection.ACCESSIBILITY, SettingsSection.ACCESSIBILITY, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("app-language").performClick()
        for (code in listOf("US", "BR", "CN")) onNodeWithTag("language-flag-$code", useUnmergedTree = true).assertExists()
        onNodeWithText(languageEntryLabel("pt-BR")).assertExists()
        assertTrue(languageEntryLabel("pt-BR").endsWith("Português (Brasil)"))
        onNodeWithTag("language-search").assertDoesNotExist()
        onNodeWithTag("language-ja").assertDoesNotExist()
    }

    @Test fun aSingleChoiceSearchesAndSaves() = runComposeUiTest(1200, 1400) {
        val graph = testGraph()
        setContent { TestHost(graph) { SectionContent(testSettingsModel(graph), SettingsSection.TITLES, SettingsSection.TITLES, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("other-languages").performClick()
        onNodeWithTag("language-search").performTextInput("galic")
        onNodeWithTag("language-gl").performClick()
        waitUntil { other(graph) == "gl" }
    }

    @Test fun pickingTwoKeptLanguagesStoresThemInOrder() = runComposeUiTest(1200, 1400) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(KeptLanguagesPref, "en") }
        setContent { TestHost(graph) { SectionContent(testSettingsModel(graph), SettingsSection.TITLES, SettingsSection.TITLES, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("kept-languages").performClick()
        onNodeWithTag("language-search").performTextInput("japanese")
        onNodeWithTag("language-ja").performClick()
        waitUntil { kept(graph) == "en,ja" }
        onNodeWithTag("language-search").performTextClearance()
        onNodeWithTag("language-search").performTextInput("portugal")
        onNodeWithTag("language-pt-pt").performClick()
        waitUntil { kept(graph) == "en,ja,pt-PT" }
    }

    @Test fun pickingKeepOriginalStoresItInOtherLanguages() = runComposeUiTest(1200, 1400) {
        val graph = testGraph()
        setContent { TestHost(graph) { SectionContent(testSettingsModel(graph), SettingsSection.TITLES, SettingsSection.TITLES, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("other-languages").performClick()
        onNodeWithText("Keep original").performClick()
        waitUntil { other(graph) == ORIGINAL_TEXT }
    }

    @Test fun otherLanguagesShowsTheLegacyTitlesLanguageUntilChosen() = runComposeUiTest(1200, 1400) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(TitlesLanguagePref, ORIGINAL_TEXT) }
        setContent { TestHost(graph) { SectionContent(testSettingsModel(graph), SettingsSection.TITLES, SettingsSection.TITLES, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText("Keep original").assertExists()
    }

    @Test fun pickingTheAppLanguageStoresItInOtherLanguages() = runComposeUiTest(1200, 1400) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(OtherLanguagesPref, "ja") }
        setContent { TestHost(graph) { SectionContent(testSettingsModel(graph), SettingsSection.TITLES, SettingsSection.TITLES, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("other-languages").performClick()
        onNodeWithTag("language-extra-app").performClick()
        waitUntil { other(graph) == APP_LANGUAGE }
    }
}
