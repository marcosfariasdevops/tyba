package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_NEVER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDescriptionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiMeteredPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiTitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.sourceAiPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/ui.md, Settings › Artificial intelligence: what the page says while AI is off, before there is a provider and after, and the pages it opens. */
@OptIn(ExperimentalTestApi::class)
class AiSettingsTest : UiTest() {
    private fun ComposeUiTest.show(graph: TestGraph) {
        setContent {
            TestHost(graph, shell = testShell(expanded = false)) {
                SettingsScreen(SettingsSection.AI, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
            }
        }
        waitFor("Use AI")
    }

    private fun ComposeUiTest.waitFor(text: String) = waitUntilAtLeastOneExists(hasText(text, substring = true), 5_000)

    private fun ComposeUiTest.open(row: String) = onNode(hasText(row) and hasClickAction()).performScrollTo().performClick()

    /** Presses a button of a dialog, which does not scroll. */
    private fun ComposeUiTest.answer(button: String) {
        onNode(hasText(button) and hasClickAction()).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.absent(text: String) = onAllNodes(hasText(text, substring = true)).assertCountEquals(0)

    private suspend fun translating(): TestGraph = testGraph().also {
        it.prefs.set(AiEnabledPref, true)
        it.prefs.set(KeptLanguagesPref, "pt")
        it.prefs.set(OtherLanguagesPref, "pt-BR")
    }

    private suspend fun graph(): TestGraph = translating().also { it.get<TranslationProviders>().save(ProviderDraft(name = "Home server", baseUrl = "http://127.0.0.1:11434/v1", model = "m1")) }

    /** [graph] with one source installed, "Harbor". */
    private suspend fun sourceGraph(): TestGraph = graph().also {
        val manifest = """{"id":"c.ext","name":"Harbor","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        it.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), "globalThis.extension = {};".encodeToByteArray()), approved = setOf("c.test"))
    }

    /** A graph whose one provider is an outside service that got no permission. */
    private suspend fun waitingGraph(): TestGraph = translating().also {
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m1", external = true, inUse = true)
        it.koin.loadModules(listOf(module { single<TranslationProviders> { FakeTranslationProviders(listOf(service)) } }))
    }

    private suspend fun TestGraph.translated() = db.translationHistory().insert(
        TranslationHistory("t1", "s", "v", "item", "title", "Low water", "Low water", "en", "pt-BR", 1_600_000_000_000, "Home server", "m1", null, null, "Maré baixa", "p1"),
    )

    @Test fun whileOffItSaysWhatAiDoesAndKeepsTheHistory() = runComposeUiTest(390, 1200) {
        val graph = testGraph()
        graph.translated()
        show(graph)
        waitFor("Kept from before")
        listOf("Your source comes first", "You choose where it runs", "Nothing leaves without your word", "The original is always there", "1 translation, on").forEach { onNode(hasText(it, substring = true)).assertExists() }
        listOf("What to translate", "Usage and limits", "Provider").forEach { absent(it) }
    }

    @Test fun whileOffWithNoHistoryNothingIsKept() = runComposeUiTest(390, 1200) {
        show(testGraph())
        waitFor("Your source comes first")
        absent("Kept from before")
    }

    @Test fun withNoProviderItAsksWhereToTranslate() = runComposeUiTest(390, 1200) {
        val graph = testGraph()
        graph.prefs.set(AiEnabledPref, true)
        show(graph)
        waitFor("Where should text be translated?")
        onNode(hasText("What to translate") and hasText("Needs a provider")).assertIsNotEnabled()
        listOf("Your own server", "Outside service", "Languages").forEach { onNode(hasText(it) and hasClickAction()).assertIsEnabled() }
        absent("Privacy and saved text")
    }

    @Test fun aKindOfProviderOpensItsFormAndBackLeavesItForTheChoice() = runComposeUiTest(390, 1200) {
        val graph = testGraph()
        graph.prefs.set(AiEnabledPref, true)
        show(graph)
        listOf("Your own server" to false, "Outside service" to true).forEach { (kind, asks) ->
            waitFor("Where should text be translated?")
            open(kind)
            waitFor("API address")
            onAllNodes(hasText("Send text to this service")).assertCountEquals(if (asks) 1 else 0)
            onNodeWithContentDescription("Back").performClick()
        }
        waitFor("Where should text be translated?")
    }

    @Test fun theFirstProviderIsListedOnceSaved() = runComposeUiTest(390, 1200) {
        val graph = testGraph()
        graph.prefs.set(AiEnabledPref, true)
        show(graph)
        waitFor("Where should text be translated?")
        open("Your own server")
        waitFor("API address")
        listOf("Name" to "Home", "API address" to "http://127.0.0.1:11434/v1").forEach { (field, text) -> onNode(hasText(field) and hasSetTextAction()).performScrollTo().performTextInput(text) }
        onNodeWithContentDescription("Choose the model").performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("ai-provider-model-name").performTextInput("m1")
        answer("Use")
        answer("Save")
        waitFor("Add provider")
        onNodeWithContentDescription("Back").performClick()
        waitFor("What to translate")
        absent("Where should text be translated?")
    }

    @Test fun eachRowSumsUpItsPage() = runComposeUiTest(390, 1200) {
        show(graph())
        waitFor("Home server")
        listOf(
            "What to translate" to "Titles automatic, descriptions on demand",
            "Languages" to "You read Portuguese. The rest goes to Portuguese (Brazil)",
            "Translation history" to "Nothing translated yet",
            "Usage and limits" to "0 of 200 requests today",
            "Privacy and saved text" to "Text stays on your network",
        ).forEach { (title, summary) -> onNode(hasText(title) and hasText(summary)).assertExists() }
        onNode(hasText("Home server") and hasText("m1", substring = true)).assertExists()
    }

    @Test fun theModesAreOnePressAway() = runComposeUiTest(390, 1200) {
        val graph = graph()
        show(graph)
        waitFor("What to translate")
        open("What to translate")
        waitFor("AI translates only what it does not offer in Portuguese (Brazil).")
        onAllNodes(hasText("Automatic") and isOn()).assertCountEquals(1)
        onAllNodes(hasText("Off") and isToggleable())[0].performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(AiTitlesPref) } == "off" }
        onAllNodes(hasText("Automatic") and isToggleable())[1].performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(AiDescriptionsPref) } == "auto" }
    }

    @Test fun aSourceGetsAChoiceOfItsOwn() = runComposeUiTest(390, 1200) {
        val graph = sourceGraph()
        show(graph)
        waitFor("What to translate")
        open("What to translate")
        waitFor("1 follows the choices above")
        absent("Harbor")
        open("Choose for another source")
        waitFor("Same as for the other sources")
        open("Harbor")
        onNode(hasText("Never translated by AI") and isSelectable()).performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(sourceAiPref("c.ext")) } == AI_FOR_SOURCE_NEVER }
        onNodeWithContentDescription("Back").performClick()
        waitFor("0 follow the choices above")
        onNode(hasText("Harbor") and hasText("Never translated by AI")).assertExists()
    }

    @Test fun backFromTheSourcesAfterAHitStillReturnsToTheResults() = runComposeUiTest(390, 1200) {
        val graph = sourceGraph()
        var section by mutableStateOf<SettingsSection?>(null)
        setContent {
            TestHost(graph, shell = testShell(expanded = false)) {
                SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
            }
        }
        val result = hasText("Descriptions") and hasText("Artificial intelligence", substring = true)
        onNodeWithTag("settings-search").performClick()
        waitForIdle()
        onAllNodes(hasSetTextAction()).onLast().performTextInput("Descriptions")
        waitUntilAtLeastOneExists(result, 5_000)
        onAllNodes(result).onFirst().performClick()
        waitFor("AI translates only what it does not offer")
        open("Choose for another source")
        waitFor("Same as for the other sources")
        onNodeWithContentDescription("Back").performClick()
        waitFor("AI translates only what it does not offer")
        onNodeWithContentDescription("Back").performClick()
        waitUntilAtLeastOneExists(result, 5_000)
        assertNull(section)
    }

    @Test fun usageSaysTheDayAndSetsItsLimits() = runComposeUiTest(390, 1200) {
        val graph = graph()
        show(graph)
        waitFor("Usage and limits")
        open("Usage and limits")
        waitFor("of 200 requests today")
        waitFor("2,000 characters. A longer one waits for you to ask")
        open("On metered connections")
        onNode(hasText("Nothing") and isSelectable()).performClick()
        waitUntil { runBlocking { graph.prefs.prefValue(AiMeteredPref) } == "off" }
    }

    @Test fun anOutsideServiceGetsNothingUntilItIsAllowed() = runComposeUiTest(390, 1200) {
        val graph = waitingGraph()
        show(graph)
        waitFor("Waiting for your permission")
        open("Privacy and saved text")
        waitFor("Only the text to translate and its languages are sent.")
        val allowed = suspend { graph.get<TranslationProviders>().saved.first().single().allowedAtMillis != null }
        val switch = onNode(hasText("Nothing goes to example.org until you allow it"))
        switch.performClick()
        waitFor("Send text to example.org?")
        answer("Not now")
        assertFalse(allowed())
        switch.performClick()
        answer("Allow")
        waitFor("Allowed on")
        assertTrue(allowed())
        onNode(hasText("Router")).performClick()
        waitFor("Nothing goes to example.org until you allow it")
        assertFalse(allowed())
        onNode(hasText("Clear saved text")).assertIsNotEnabled()
    }
}
