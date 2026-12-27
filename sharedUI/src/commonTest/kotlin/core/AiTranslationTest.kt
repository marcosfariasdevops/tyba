package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TranslationHistory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AI_FOR_SOURCE_NEVER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDescriptionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiTitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.FieldKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.MetadataTranslator
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationEndpoint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.sourceAiPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.player.OpenVideoDetails
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.series.testSeriesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** docs/ui.md, text translated by AI: the chip and its menu, the description's line, and the mark and the menu of a card. */
@OptIn(ExperimentalTestApi::class)
class AiTranslationTest : UiTest() {
    private var answers = true
    private val asked = mutableListOf<String>()

    /** Answers each text with "<text> PT", also in a list. */
    private val http = HttpClient(MockEngine) {
        followRedirects = false
        engine {
            addHandler { request ->
                val text = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject.getValue("messages").jsonArray.last().jsonObject.getValue("content").jsonPrimitive.content
                asked += text
                val reply = if (text.startsWith("[")) Json.encodeToString(Json.decodeFromString<List<String>>(text).map { "$it PT" }) else "$text PT"
                if (answers) respond("""{"model":"m1","choices":[{"message":{"content":${JsonPrimitive(reply)}}}]}""") else respond("", HttpStatusCode.InternalServerError)
            }
        }
    }

    private val code = """
globalThis.extension = {
  async series(id) { return { id, title: "Lighthouse", url: "https://c.test/m", type: "comic", sectionLabel: "volume", description: "Two keepers", textLanguage: "en",
    sections: [ { id: "v1", title: "Volume 1", number: 1, entryCount: 1 } ] }; },
  async section() { return { items: [ { id: "c1", type: "comic", title: "First night", url: "https://c.test/1", textLanguage: "en",
    entry: { seriesId: "m", seriesTitle: "Lighthouse", sectionId: "v1", section: 1, number: 1 } } ] }; } };"""

    private suspend fun graph(dispatcher: CoroutineDispatcher = Dispatchers.Unconfined): TestGraph = testFixture(newGraph = { db, clock -> coreTestGraph(http, db = db, clock = clock, defaultDispatcher = dispatcher) }).graph.also {
        it.prefs.set(AiEnabledPref, true)
        it.prefs.set(KeptLanguagesPref, "pt")
        it.prefs.set(OtherLanguagesPref, "pt-BR")
        it.get<TranslationProvider>().configure(TranslationEndpoint("http://127.0.0.1:11434/v1", "m1", name = "Home server"))
        val manifest = """{"id":"c.ext","name":"Harbor","version":"1.0.0","minApi":"2.2.0","audience":"general","domains":["c.test"],"capabilities":["detail"]}"""
        it.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test"))
    }

    private fun ComposeUiTest.showSeries(graph: TestGraph, shell: Shell = testShell()) = setContent {
        TestHost(graph, shell = shell) { SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(graph, SeriesRoute("c.ext", "m")) }) }
    }

    private fun title(text: String) = hasTestTag("detail-title") and hasText(text)

    private fun ComposeUiTest.pick(line: String) {
        onNodeWithTag("ai-title-chip").performClick()
        onNode(hasText(line) and hasAnyAncestor(hasTestTag("ai-title-menu"))).performClick()
    }

    @Test fun theChipSwitchesBetweenTheTranslationAndTheOriginalOfTheWholePage() = runComposeUiTest(420, 2000) {
        showSeries(graph())
        waitUntilAtLeastOneExists(title("Lighthouse PT"), 10_000)
        onNodeWithTag("ai-title-chip").assertTextContains("Translated by AI")
        waitUntilAtLeastOneExists(hasContentDescription("First night PT", substring = true), 10_000)
        pick("English")
        waitUntilAtLeastOneExists(title("Lighthouse"), 5_000)
        onNodeWithTag("ai-title-chip").assertTextContains("Original · English")
        waitUntilDoesNotExist(hasContentDescription("First night PT", substring = true), 5_000)
        pick("Portuguese (Brazil)")
        waitUntilAtLeastOneExists(title("Lighthouse PT"), 5_000)
    }

    @Test fun aboutSaysWhoTranslatedAndLeadsToTheHistory() = runComposeUiTest(420, 2000) {
        val shell = testShell()
        val graph = graph()
        showSeries(graph, shell)
        waitUntilAtLeastOneExists(title("Lighthouse PT"), 10_000)
        pick("About this translation")
        listOf("Lighthouse", "Original · English", "Lighthouse PT", "AI translation · Portuguese (Brazil)", "Home server", "m1").forEach { onNode(hasText(it) and hasAnyAncestor(hasTestTag("about-translation"))).assertExists() }
        onNodeWithText("See in the history").performClick()
        val entry = graph.db.translationHistory().page(field = "title", limit = 10, offset = 0).first { it.workId == "m" }
        assertEquals(entry.id, assertIs<TranslationFocus.Entry>(shell.nav.translationFocus).id)
        assertEquals(SettingsSection.AI, shell.nav.settingsSection)
    }

    @Test fun neverForASourceStopsItAndCanBeAllowedAgain() = runComposeUiTest(420, 2000) {
        val graph = graph()
        showSeries(graph)
        waitUntilAtLeastOneExists(title("Lighthouse PT"), 10_000)
        pick("Never for Harbor")
        waitUntilAtLeastOneExists(title("Lighthouse"), 5_000)
        assertEquals(AI_FOR_SOURCE_NEVER, graph.prefs.prefValue(sourceAiPref("c.ext")))
        pick("Allow AI for Harbor")
        waitUntilAtLeastOneExists(title("Lighthouse PT"), 5_000)
    }

    @Test fun aTitleThatFailedCanBeTriedAgain() = runComposeUiTest(420, 2000) {
        answers = false
        showSeries(graph())
        waitUntilAtLeastOneExists(hasTestTag("ai-title-chip") and hasText("Not translated"), 10_000)
        onNodeWithTag("detail-title").assertTextContains("Lighthouse")
        onNodeWithTag("ai-title-chip").performClick()
        waitUntilAtLeastOneExists(hasText("Home server does not answer"), 5_000)
        answers = true
        onNodeWithText("Try again").performClick()
        waitUntilAtLeastOneExists(title("Lighthouse PT"), 10_000)
    }

    @Test fun onDemandThePressTranslatesTheTitleAndItsList() = runComposeUiTest(420, 2000) {
        val graph = graph()
        graph.prefs.set(AiTitlesPref, "manual")
        showSeries(graph)
        waitUntilAtLeastOneExists(hasTestTag("ai-title-chip") and hasText("Translate"), 10_000)
        waitUntilAtLeastOneExists(hasContentDescription("First night", substring = true), 10_000)
        onNodeWithTag("ai-title-chip").performClick()
        waitUntilAtLeastOneExists(title("Lighthouse PT"), 10_000)
        waitUntilAtLeastOneExists(hasContentDescription("First night PT", substring = true), 10_000)
    }

    @Test fun aDescriptionIsTranslatedWhenAskedAndGoesBack() = runComposeUiTest(420, 2000) {
        showSeries(graph())
        waitUntilAtLeastOneExists(hasTestTag("detail-tab-about"), 10_000)
        onNodeWithTag("detail-tab-about").performClick()
        waitUntilAtLeastOneExists(hasText("Translate description"), 10_000)
        onNodeWithText("Translate description").performScrollTo().performClick()
        waitUntilAtLeastOneExists(hasText("Two keepers PT"), 10_000)
        onNodeWithText("Show original").performClick()
        waitUntilAtLeastOneExists(hasText("Two keepers"), 5_000)
        onNodeWithText("Show translation").performClick()
        waitUntilAtLeastOneExists(hasText("Two keepers PT"), 5_000)
    }

    @Test fun aCardIsMarkedAndItsMenuGoesBackToTheOriginal() = runComposeUiTest(420, 1200) {
        val graph = graph()
        graph.db.textVariants().upsert(TextVariant("c.ext", "v", "en", "Low water", null, 0))
        val item = PlayItem("c.ext", "v", ContentType.VIDEO, "Low water", "https://c.test/v", creatorName = "Mara")
        setContent { TestHost(graph) { MediaRow(MediaItemUi(item), testItemActions(graph).menuEvents(), {}) } }
        waitUntilAtLeastOneExists(hasText("Low water PT") or hasContentDescription("Low water PT", substring = true), 10_000)
        onAllNodesWithTag("ai-mark", useUnmergedTree = true).assertCountEquals(1)
        onNode(hasContentDescription("Translated by AI", substring = true)).assertExists()
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("About this translation").assertExists()
        onNodeWithText("Show original").performClick()
        waitUntilDoesNotExist(hasTestTag("ai-mark"), 5_000)
        onNodeWithContentDescription("More").performClick()
        onNodeWithText("Show translation").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Low water PT", substring = true), 5_000)
    }

    @Test fun theVideoPageSaysWhatWasTranslated() = runComposeUiTest(900, 1600) {
        val graph = graph()
        val item = Item("v", ContentType.VIDEO, "Low water", "https://c.test/v", textLanguage = "en")
        val playing = NowPlaying(PlayItem("c.ext", "v", ContentType.VIDEO, "Low water", "https://c.test/v"), loading = false, detail = Detail(item, description = "The tide goes out"))
        setContent { TestHost(graph) { OpenVideoDetails(graph, playing) } }
        waitUntilAtLeastOneExists(hasText("Low water PT"), 10_000)
        onNodeWithTag("ai-title-chip").assertTextContains("Translated by AI")
        onNodeWithText("Translate description").performScrollTo().performClick()
        waitUntilAtLeastOneExists(hasText("The tide goes out PT"), 10_000)
        pick("Never for Fixture Tube")
        waitUntilAtLeastOneExists(hasText("The tide goes out"), 5_000)
    }

    @Test fun aLinkToATranslationOpensItInTheHistory() = runComposeUiTest(390, 1600) {
        val graph = graph()
        val shell = testShell()
        val entry = TranslationHistory("t1", "c.ext", "v", "item", "title", "Low water", "Low water", "en", "pt-BR", 1_600_000_000_000, "Home server", "m1", null, null, "Maré baixa")
        graph.db.translationHistory().record(entry, "key")
        shell.nav.openTranslation(TranslationFocus.Entry("t1"))
        setContent {
            TestHost(graph, shell = shell) { SettingsScreen(shell.nav.settingsSection, { shell.nav.settingsSection = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) }
        }
        waitUntilAtLeastOneExists(hasText("Home server"), 10_000)
        onAllNodes(hasText("Maré baixa")).onFirst().assertExists()
        assertEquals(null, shell.nav.translationFocus)
    }

    @Test fun aPageTheGateHidesSendsNothing() = runComposeUiTest(420, 2000) {
        val graph = graph()
        graph.prefs.set(AiDescriptionsPref, "auto")
        var gate by mutableStateOf(ContentGate(sfwMode = true, style = SfwStyle.HIDE, adultSources = setOf("c.ext")))
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalContentGate provides gate) {
                    SeriesScreen(SeriesRoute("c.ext", "m"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(graph, SeriesRoute("c.ext", "m")) })
                }
            }
        }
        waitUntilAtLeastOneExists(hasText("Everything here is hidden while SFW mode is on."), 10_000)
        // why: longer than a title has to stay on screen before it is sent
        mainClock.advanceTimeBy(2_000)
        waitForIdle()
        val key = FieldKey("c.ext", "m", TextVariantKind.SERIES, TranslatedField.TITLE)
        val translator = graph.get<MetadataTranslator>()
        listOf(key, key.copy(field = TranslatedField.DESCRIPTION)).forEach { assertEquals(null, translator.stateNow(it)) }
        assertEquals(emptyList(), asked.toList())
        gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = false)
        waitUntilAtLeastOneExists(title("Lighthouse PT"), 10_000)
    }

    @Test fun nothingShowsWhileAiIsOff() = runComposeUiTest(420, 2000) {
        val graph = graph()
        graph.prefs.set(AiEnabledPref, false)
        showSeries(graph)
        waitUntilAtLeastOneExists(title("Lighthouse"), 10_000)
        onAllNodesWithTag("ai-title-chip").assertCountEquals(0)
        assertEquals(emptyList(), graph.db.translationHistory().page(limit = 10, offset = 0))
    }
}
