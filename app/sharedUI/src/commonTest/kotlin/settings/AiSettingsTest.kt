package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_NEVER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiMeteredPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FakeTranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderHealth
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderSave
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.SavedProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DEVICE_PROVIDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceFiles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceSpeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceSpeedState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.FakeDeviceSpeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.OnDevice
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m1", external = true, translates = TranslatedField.entries.toSet())
        it.koin.loadModules(listOf(module { single<TranslationProviders> { FakeTranslationProviders(listOf(service)) } }))
    }

    private suspend fun TestGraph.translated() = db.translationHistory().put(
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
            "What to translate" to "Titles: automatic · Descriptions: on demand · Comments: off · Subtitles: off",
            "Languages" to "You read Portuguese. The rest goes to Portuguese (Brazil)",
            "Translation history" to "Nothing translated yet",
            "Usage and limits" to "0 of 200 requests today",
            "Privacy and saved text" to "Text stays on your network",
        ).forEach { (title, summary) -> onNode(hasText(title) and hasText(summary)).assertExists() }
        onNode(hasText("Home server") and hasText("m1", substring = true)).assertExists()
    }

    /** Every provider that translates, with its kinds of text and whether it does as they show. */
    private fun TestGraph.choices(): Map<String, String> = runBlocking {
        val providers = get<TranslationProviders>().saved.first()
        TranslatedField.entries.associate { field -> field.id to listOfNotNull(providers.firstOrNull { field in it.translates }?.name, prefs.prefValue(field.mode)).joinToString(" ") }
    }

    private fun ComposeUiTest.wait(graph: TestGraph, titles: String, descriptions: String, others: String = "off") = waitUntil(timeoutMillis = 5_000) { graph.choices() == mapOf("title" to titles, "description" to descriptions, "comment" to others, "subtitle" to others) }

    private fun ComposeUiTest.tile(id: String) = onNodeWithTag("ai-choose-$id")

    @Test fun eachKindOfTextHasWhoTranslatesItAndWhen() = runComposeUiTest(390, 1200) {
        val graph = graph()
        val spare = (graph.get<TranslationProviders>().save(ProviderDraft(name = "Spare", baseUrl = "http://127.0.0.2:11434/v1", model = "m2")) as ProviderSave.Saved).id
        show(graph)
        waitFor("What to translate")
        open("What to translate")
        waitFor("AI translates only what it does not offer in Portuguese (Brazil).")
        // the ones that came later start with nobody
        listOf("Comments", "Subtitles").forEach { onNode(hasText(it) and hasText("Off")).assertExists() }
        absent("Books")
        onNode(hasText("Titles") and hasText("Home server · Automatic")).performClick()
        waitForIdle()
        onNode(hasText("Spare") and hasText("127.0.0.2 · m2")).assertIsNotSelected()
        tile(spare).performClick()
        wait(graph, "Spare auto", "Home server manual")
        tile(spare).assertIsSelected()
        answer("On demand")
        wait(graph, "Spare manual", "Home server manual")
        // nobody leaves nothing to say of when, and the one picked after it takes what was said before
        tile("nobody").performClick()
        wait(graph, "off", "Home server manual")
        onNode(hasText("On demand") and isToggleable()).assertIsNotEnabled()
        tile(spare).performClick()
        wait(graph, "Spare manual", "Home server manual")
        // a press outside closes it, and the rows say what was chosen
        onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).performSemanticsAction(SemanticsActions.Dismiss)
        waitUntilAtLeastOneExists(hasText("Titles") and hasText("Spare · On demand"), 5_000)
        onNode(hasText("Descriptions") and hasText("Home server · On demand")).assertExists()
    }

    @Test fun oneChoiceIsMadeForEverythingWithItsButton() = runComposeUiTest(390, 1200) {
        val graph = graph()
        val spare = (graph.get<TranslationProviders>().save(ProviderDraft(name = "Spare", baseUrl = "http://127.0.0.2:11434/v1", model = "m2")) as ProviderSave.Saved).id
        show(graph)
        waitFor("What to translate")
        open("What to translate")
        waitFor("Set who and when in one go")
        open("Same for everything")
        onAllNodes(hasText("Nobody")).assertCountEquals(0)
        tile(spare).performClick()
        waitForIdle()
        answer("On demand")
        wait(graph, "Home server auto", "Home server manual")
        answer("Apply to everything")
        wait(graph, "Spare manual", "Spare manual", "Spare manual")
        waitUntilDoesNotExist(hasText("Apply to everything"), 5_000)
    }

    @Test fun anOutsideServiceIsChosenOnlyWithThePermission() = runComposeUiTest(390, 1200) {
        val graph = translating()
        val home = SavedProvider("h", "Home server", "http://127.0.0.1:11434/v1", "m1", translates = TranslatedField.entries.toSet())
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m1", external = true)
        val providers = FakeTranslationProviders(listOf(home, service), clock = { 7 })
        graph.koin.loadModules(listOf(module { single<TranslationProviders> { providers } }))
        show(graph)
        waitFor("What to translate")
        open("What to translate")
        waitFor("Each kind of text")
        open("Descriptions")
        waitForIdle()
        onNode(hasText("Router") and hasText("Waiting for your permission")).performClick()
        waitFor("Send text to example.org?")
        answer("Not now")
        assertEquals(home.translates, providers.saved.value.first().translates)
        tile("p").performClick()
        waitForIdle()
        answer("Allow")
        waitUntil { providers.saved.value.last() == service.copy(allowedAtMillis = 7, translates = setOf(TranslatedField.DESCRIPTION)) }
        assertEquals(TranslatedField.entries.toSet() - TranslatedField.DESCRIPTION, providers.saved.value.first().translates)
    }

    @Test fun everythingGoesToAnOutsideServiceOnlyWithThePermission() = runComposeUiTest(390, 1200) {
        // its permission was taken back while it translated titles
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m1", external = true, translates = setOf(TranslatedField.TITLE))
        val providers = FakeTranslationProviders(listOf(service), clock = { 7 })
        val graph = translating()
        graph.koin.loadModules(listOf(module { single<TranslationProviders> { providers } }))
        show(graph)
        waitFor("What to translate")
        open("What to translate")
        waitFor("Set who and when in one go")
        open("Same for everything")
        waitForIdle()
        onNode(hasText("Apply to everything") and hasClickAction()).assertIsNotEnabled()
        tile("p").performClick()
        waitForIdle()
        answer("Allow")
        answer("Apply to everything")
        waitUntil { providers.saved.value.single() == service.copy(allowedAtMillis = 7, translates = TranslatedField.entries.toSet()) }
    }

    @Test fun thisDeviceIsTestedForSubtitlesBeforeItIsChosen() = runComposeUiTest(390, 1200) {
        val graph = translating()
        val here = SavedProvider(DEVICE_PROVIDER, "This device", "", "TinyTranslate", translates = setOf(TranslatedField.TITLE), device = OnDevice("pt-BR", DeviceFiles.READY))
        val providers = FakeTranslationProviders(listOf(here))
        val speed = FakeDeviceSpeed()
        graph.koin.loadModules(
            listOf(
                module {
                    single<TranslationProviders> { providers }
                    single<DeviceSpeed> { speed }
                },
            ),
        )
        show(graph)
        waitFor("What to translate")
        open("What to translate")
        waitFor("Each kind of text")
        open("Comments")
        waitForIdle()
        onNode(hasText("This device") and hasText("Text never leaves this device")).assertExists()
        absent("Test this device")
        onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).performSemanticsAction(SemanticsActions.Dismiss)
        waitForIdle()
        open("Subtitles")
        waitForIdle()
        onNode(hasText("This device") and hasText("Not tested on this device yet")).assertExists()
        answer("Test this device")
        onNodeWithTag("ai-test-device").assertIsNotEnabled()
        waitFor("Testing this device")
        speed.state.value = DeviceSpeedState(failed = true)
        waitFor("The test did not finish")
        onNodeWithTag("ai-test-device").assertIsEnabled()
        listOf(6.4.seconds to "about 6 s", 21.seconds to "about 20 s", 89.seconds to "about 90 s", 4.minutes to "about 4 min").forEach { (time, words) ->
            speed.state.value = DeviceSpeedState(time)
            waitFor("Tested: an episode takes $words")
        }
        onNodeWithTag("ai-test-device").assertDoesNotExist()
        tile(DEVICE_PROVIDER).performClick()
        waitUntil { providers.automatics[TranslatedField.SUBTITLE] == false }
    }

    @Test fun eachProviderThatTranslatesHasARowOfItsOwn() = runComposeUiTest(390, 1400) {
        val graph = translating()
        val home = SavedProvider("h", "Home server", "http://127.0.0.1:11434/v1", "m1", translates = setOf(TranslatedField.TITLE), health = ProviderHealth(ProviderProblem.UNREACHABLE, 0))
        val service = SavedProvider("p", "Router", "https://example.org/v1", "m2", external = true, allowedAtMillis = 5, translates = setOf(TranslatedField.DESCRIPTION))
        val providers = FakeTranslationProviders(listOf(home, service, home.copy(id = "s", name = "Spare", translates = emptySet())))
        graph.koin.loadModules(listOf(module { single<TranslationProviders> { providers } }))
        show(graph)
        waitUntilAtLeastOneExists(hasText("Home server") and hasText("m1 · Not answering"), 5_000)
        onNode(hasText("Router") and hasText("m2")).assertExists()
        absent("Spare")
        onNode(hasText("Privacy and saved text") and hasText("Text goes to example.org")).assertExists()
        runBlocking { providers.choose(null) }
        waitFor("None is chosen. Pick one in What to translate")
        onNode(hasText("Privacy and saved text") and hasText("Text goes nowhere now")).assertExists()
        // a server may still be asked for the rules of a list
        providers.saved.update { all -> all.map { it.copy(assists = it.id == "p") } }
        waitUntilAtLeastOneExists(hasText("Privacy and saved text") and hasText("Text goes to example.org"), 5_000)
        onNode(hasText("What to translate") and hasText("Titles: off · Descriptions: off · Comments: off · Subtitles: off")).assertExists()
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
