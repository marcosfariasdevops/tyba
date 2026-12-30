package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.UpNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.ComicWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.ProviderDraft
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.FakeSessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Participant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionQueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.ItemDownloadRow
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.RowEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.RowLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.ComicWorkCard
import io.gitlab.marcosfariasdev.tyba.sharedui.feed.HighlightCard
import io.gitlab.marcosfariasdev.tyba.sharedui.fixtureOf
import io.gitlab.marcosfariasdev.tyba.sharedui.player.AudioPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.player.AudioPlayerEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.player.EntriesList
import io.gitlab.marcosfariasdev.tyba.sharedui.player.HudTopActions
import io.gitlab.marcosfariasdev.tyba.sharedui.player.HudTopChrome
import io.gitlab.marcosfariasdev.tyba.sharedui.player.MiniPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.player.OpenVideoDetails
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerActionsTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerQueue
import io.gitlab.marcosfariasdev.tyba.sharedui.player.QueuePanel
import io.gitlab.marcosfariasdev.tyba.sharedui.player.emptyQueue
import io.gitlab.marcosfariasdev.tyba.sharedui.queue.QueueScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.CollectionContinue
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackedCard
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.TrackingUiState
import io.gitlab.marcosfariasdev.tyba.sharedui.watch.WatchQueueSheet
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

/** docs/ui.md, text translated by AI: every place that names a work or what plays, besides the cards and pages of AiTranslationTest. */
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class AiNamesTest : UiTest() {
    /** What was sent to be translated, one entry a request. */
    private val asked = MutableStateFlow(emptyList<String>())

    /** Answers each text with "<text> PT", also in a list. */
    private val http = HttpClient(MockEngine) {
        followRedirects = false
        engine {
            addHandler { request ->
                val text = Json.parseToJsonElement(request.body.toByteArray().decodeToString()).jsonObject.getValue("messages").jsonArray.last().jsonObject.getValue("content").jsonPrimitive.content
                asked.update { it + text }
                val reply = if (text.startsWith("[")) Json.encodeToString(Json.decodeFromString<List<String>>(text).map { "$it PT" }) else "$text PT"
                respond("""{"model":"m1","choices":[{"message":{"content":${JsonPrimitive(reply)}}}]}""")
            }
        }
    }

    private val item = PlayItem("c.ext", "e1", ContentType.VIDEO, "Low water", "https://c.test/e1", creatorId = "ch", creatorName = "Harbor", thumbnail = "https://c.test/e1.png", entry = EntryRef("m", "Lighthouse", section = 1, number = 2.0), contentRating = ContentRating.SAFE)

    /** A graph that translates English to Portuguese, with a series "Lighthouse" and an entry "Low water" in English. */
    private suspend fun graph(dispatcher: CoroutineDispatcher = Dispatchers.Unconfined): TestGraph = testFixture(newGraph = { db, clock -> coreTestGraph(http, db = db, clock = clock, defaultDispatcher = dispatcher) }).graph.also {
        it.prefs.set(AiEnabledPref, true)
        it.prefs.set(KeptLanguagesPref, "pt")
        it.prefs.set(OtherLanguagesPref, "pt-BR")
        it.get<TranslationProviders>().save(ProviderDraft(name = "Home server", baseUrl = "http://127.0.0.1:11434/v1", model = "m1"))
        it.db.textVariants().upsert(TextVariant("c.ext", "m", "en", "Lighthouse", null, 0, TextVariantKind.SERIES))
        it.db.textVariants().upsert(TextVariant("c.ext", "e1", "en", "Low water", null, 0))
        it.db.textVariants().upsert(TextVariant("c.ext", "e2", "en", "Ebb tide", null, 0))
    }

    private fun ComposeUiTest.waitForText(text: String) = waitUntilAtLeastOneExists(hasText(text, substring = true) or hasContentDescription(text, substring = true), 10_000)

    /** That [content], which SFW mode masks, sends no text once it is as [open] leaves it, while a card that shows after it is translated. */
    private fun ComposeUiTest.assertNotSent(graph: TestGraph, open: () -> Unit = {}, content: @Composable () -> Unit) {
        var next by mutableStateOf(false)
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalContentGate provides ContentGate(sfwMode = true, style = SfwStyle.BLUR)) {
                    Column {
                        if (next) MediaRow(MediaItemUi(item.copy(itemId = "e2", title = "Ebb tide", entry = null)), testItemActions(graph).menuEvents(), {})
                        Box(Modifier.weight(1f)) { content() }
                    }
                }
            }
        }
        waitForIdle()
        open()
        // why: longer than a title has to stay on screen before it is sent
        mainClock.advanceTimeBy(2_000)
        waitForIdle()
        next = true
        waitForText("Ebb tide PT")
        assertEquals(emptyList(), asked.value.filter { "Low water" in it || "Lighthouse" in it })
    }

    @Test fun thePageOfWhatPlaysGoesByTheStricterRating() = runComposeUiTest(900, 1600) {
        val graph = graph()
        val sent = Item("e1", ContentType.VIDEO, "Low water", "https://c.test/e1", textLanguage = "en", contentRating = ContentRating.SAFE)
        assertNotSent(graph) { OpenVideoDetails(graph, NowPlaying(item.copy(contentRating = ContentRating.EROTICA), loading = false, detail = Detail(sent))) }
    }

    @Test fun theMenuOfWhatPlaysGoesByTheStricterRating() = runComposeUiTest(900, 1600) {
        val graph = graph()
        val sent = Item("e1", ContentType.VIDEO, "Low water", "https://c.test/e1", textLanguage = "en", contentRating = ContentRating.EROTICA)
        assertNotSent(graph, open = { onNodeWithContentDescription("More options").performClick() }) { OpenVideoDetails(graph, NowPlaying(item, loading = false, detail = Detail(sent))) }
    }

    /** Playing [item], which has no rating of its own while its page is an adult one. */
    private val unratedPlaying = item.copy(contentRating = null).let { played ->
        val page = Item("e1", ContentType.VIDEO, "Low water", "https://c.test/e1", textLanguage = "en", contentRating = ContentRating.EROTICA)
        val listed = Item("e1", ContentType.VIDEO, "Low water", "https://c.test/e1", textLanguage = "en", entry = item.entry)
        NowPlaying(played, loading = false, detail = Detail(page), entries = listOf(listed, Item("e3", ContentType.VIDEO, "Slack water", "https://c.test/e3")))
    }

    @Test fun theRowOfWhatPlaysInTheQueueGoesByTheStricterRating() = runComposeUiTest(1280, 900) {
        val graph = graph()
        val row = QueueEntry(1, 0, "c.ext", "e1", ContentType.VIDEO, "Low water", "https://c.test/e1", current = true, entry = item.entry)
        val queue = PlayerQueue(listOf(row), {}, {}, {}, { _, _ -> }, {}, { _, _ -> })
        assertNotSent(graph, open = { onAllNodes(hasText("Low water", substring = true) or hasContentDescription("Low water", substring = true), useUnmergedTree = true).assertCountEquals(0) }) {
            QueuePanel(queue, testItemActions(graph).menuEvents(), playing = unratedPlaying)
        }
    }

    @Test fun theRowOfWhatPlaysUnderEpisodesIsMaskedWithItsMenu() = runComposeUiTest(900, 900) {
        val graph = graph()
        val open: () -> Unit = {
            onAllNodesWithContentDescription("More").onFirst().performClick()
            waitForIdle()
            onAllNodes(hasText("Low water", substring = true) or hasContentDescription("Low water", substring = true), useUnmergedTree = true).assertCountEquals(0)
            onNode(hasText("Slack water"), useUnmergedTree = true).assertExists()
        }
        assertNotSent(graph, open) { EntriesList(unratedPlaying, emptyMap(), {}, {}, menu = testItemActions(graph).menuEvents()) }
    }

    @Test fun theQueueLeavesOutWhatPlaysUnderHide() = runComposeUiTest(900, 900) {
        val graph = graph()
        val rows = listOf("e1" to "Low water", "e2" to "Ebb tide").mapIndexed { i, (id, title) -> QueueEntry(i + 1L, i, "c.ext", id, ContentType.VIDEO, title, "https://c.test/$id", current = i == 0) }
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalContentGate provides ContentGate(sfwMode = true, style = SfwStyle.HIDE)) {
                    QueuePanel(PlayerQueue(rows, {}, {}, {}, { _, _ -> }, {}, { _, _ -> }), testItemActions(graph).menuEvents(), playing = unratedPlaying)
                }
            }
        }
        waitForText("Ebb tide")
        onNodeWithText("Now playing", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun anotherEpisodeIsMaskedByItsOwnRating() = runComposeUiTest(900, 900) {
        val graph = graph()
        val adult = Item("e4", ContentType.VIDEO, "Secret water", "https://c.test/e4", contentRating = ContentRating.EROTICA)
        val playing = NowPlaying(item, loading = false, entries = listOf(Item("e1", ContentType.VIDEO, "Low water", "https://c.test/e1"), adult))
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalContentGate provides ContentGate(sfwMode = true, style = SfwStyle.BLUR)) { EntriesList(playing, emptyMap(), {}, {}) }
            }
        }
        waitForText("Low water")
        onNodeWithText("Secret water", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun whatPlaysInTheQueueOfASessionGoesByTheStricterRating() = runComposeUiTest(900, 1200) {
        val graph = graph()
        val wire = unratedPlaying.item.toWire()
        val session = FakeSessionControl("host") { 1_000 }
        session.state.value = SessionState(
            revision = 1,
            hostId = "host",
            item = wire,
            participants = listOf(Participant("host", "Host", Readiness.Ready)),
            queue = listOf(SessionQueueEntry(1, wire, "host", mapOf("host" to null))),
            currentQueueId = 1,
            nextQueueId = 2,
        )
        assertNotSent(graph, open = { onAllNodes(hasText("Low water", substring = true), useUnmergedTree = true).assertCountEquals(0) }) { WatchQueueSheet(session, unratedPlaying, {}, {}) }
    }

    @Test fun whatPlaysInTheLibrarysQueueGoesByTheStricterRating() {
        for (width in listOf(420, 1280)) {
            asked.value = emptyList()
            runComposeUiTest(width, 900) {
                val graph = graph()
                val manifest = """{"id":"c.ext","name":"C","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["c.test"],"capabilities":[]}"""
                val code = """globalThis.extension = { async detail(id) { return { item: { id, type: "video", title: "Low water", url: "https://c.test/e1", contentRating: "erotica" } }; }, async streams() { return { streams: [{ url: "https://c.test/e1.mp4", kind: "progressive", mimeType: "video/mp4" }] }; } };"""
                graph.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("c.test"))
                val controller = fixtureOf(graph).controller
                controller.play(unratedPlaying.item)
                waitUntil(timeoutMillis = 10_000) { controller.nowPlaying.value?.detail != null }
                assertNotSent(graph, open = { onAllNodes(hasText("Low water", substring = true) or hasContentDescription("Low water", substring = true), useUnmergedTree = true).assertCountEquals(0) }) {
                    QueueScreen({}, {}, width.dp, SectionBar("Queue", null))
                }
            }
        }
    }

    @Test fun aDownloadMaskedWithItsSeriesIsNotSentNorByItsMenu() = runComposeUiTest(420, 900) {
        val graph = graph()
        val download = DownloadEntry("c.ext", "e1", ContentType.VIDEO, "Low water", "https://c.test/e1", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, createdAtMillis = 1, entry = item.entry, contentRating = ContentRating.SAFE)
        val events = RowEvents({}, {}, {}, { _, _ -> }, {}, { _, _ -> }, testItemActions(graph).menuEvents())
        assertNotSent(graph, open = { onNodeWithContentDescription("More").performClick() }) { ItemDownloadRow(download, null, RowLayout(labelled = false), events, {}, inSeries = true, seriesBlurred = true) }
    }

    @Test fun historyKeepsTheWorkOfACard() = runComposeUiTest(420, 1200) {
        val graph = graph()
        setContent { TestHost(graph) { MediaRow(MediaItemUi(item), testItemActions(graph).menuEvents(), {}) } }
        waitForText("Low water PT")
        val entry = graph.db.translationHistory().page(field = "title", limit = 10, offset = 0).first { it.workId == "e1" }
        val kept = WorkInfo(entry.workType, entry.workCover, entry.workUrl, entry.contentRating, entry.entry, entry.creatorId, entry.creatorName)
        assertEquals(WorkInfo(ContentType.VIDEO, "https://c.test/e1.png", "https://c.test/e1", ContentRating.SAFE, item.entry, "ch", "Harbor"), kept)
    }

    /** The age rating that history keeps of the title once [content] has it translated. */
    private fun ComposeUiTest.keptRating(graph: TestGraph, content: @Composable () -> Unit): ContentRating? {
        setContent { TestHost(graph) { content() } }
        waitForText("Lighthouse PT")
        return runBlocking { graph.db.translationHistory().page(field = "title", limit = 10, offset = 0).single { it.sourceText == "Lighthouse" }.contentRating }
    }

    @Test fun historyKeepsTheRatingAWorkOfAlsoNewGoesBy() = runComposeUiTest(420, 600) {
        val graph = graph()
        val work = HighlightEntry(SubKey("c.ext", "m"), "Lighthouse", null, 1, 1, workType = ContentType.COMIC, rating = ContentRating.EROTICA)
        assertEquals(ContentRating.EROTICA, keptRating(graph) { HighlightCard(HighlightKind.COMICS, work, {}) })
    }

    @Test fun historyKeepsTheStricterRatingOfAWorkToContinue() = runComposeUiTest(420, 600) {
        val graph = graph()
        val work = TrackedWork("c.ext", "m", ContentType.VIDEO, "Lighthouse", "https://c.test/m", addedAtMillis = 1, updatedAtMillis = 1)
        val last = HistoryEntry("c.ext", "e1", ContentType.VIDEO, "Low water", "https://c.test/e1", lastWatchedAtMillis = 1, positionMillis = 100, durationMillis = 500, entry = item.entry, contentRating = ContentRating.SAFE)
        val state = TrackingUiState(ratings = mapOf(SubKey("c.ext", "m") to ContentRating.EROTICA))
        assertEquals(ContentRating.EROTICA, keptRating(graph) { CollectionContinue(listOf(ContinueItem(last, work)), state, 16.dp, {}) { null } })
    }

    @Test fun aFilmOfTheLibraryIsTranslatedAsItsVideo() = runComposeUiTest(420, 900) {
        val graph = graph()
        val film = TrackedWork("c.ext", filmId("e1"), ContentType.VIDEO, "Low water", "https://c.test/e1", addedAtMillis = 1, updatedAtMillis = 1)
        setContent { TestHost(graph) { TrackedCard(film, null, null, ScoreScale.STARS_5, null, blurred = false, onLists = {}) {} } }
        waitForText("Low water PT")
        val entry = graph.db.translationHistory().page(limit = 10, offset = 0).single()
        assertEquals(listOf("e1", "item"), listOf(entry.workId, entry.workKind))
    }

    @Test fun aWorkOfAlsoNewHasItsTranslatedNameAndTheMark() = runComposeUiTest(420, 600) {
        val graph = graph()
        val work = HighlightEntry(SubKey("c.ext", "m"), "Lighthouse", null, 1, 1, workType = ContentType.COMIC)
        setContent { TestHost(graph) { HighlightCard(HighlightKind.COMICS, work, {}) } }
        waitForText("Lighthouse PT")
        onAllNodesWithTag("ai-mark", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test fun aChannelOfAlsoNewKeepsItsName() = runComposeUiTest(420, 600) {
        val graph = graph()
        setContent { TestHost(graph) { HighlightCard(HighlightKind.VIDEOS, HighlightEntry(SubKey("c.ext", "m"), "Lighthouse", null, 1, 1), {}) } }
        // why: longer than a title has to stay on screen before it is sent
        mainClock.advanceTimeBy(2_000)
        waitForIdle()
        onNodeWithTag("feed-highlight-work-c.ext-m").assertTextContains("Lighthouse")
    }

    @Test fun aComicOfTheFeedIsMarked() = runComposeUiTest(420, 900) {
        val graph = graph()
        val chapter = FeedItem("c.ext", "c1", "m", "Lighthouse", ContentType.COMIC, "Chapter 1", "c1", publishedAtMillis = 1, fetchedAtMillis = 1, entry = EntryRef("m", "Lighthouse", section = 1, number = 1.0))
        val work = ComicWork(SubKey("c.ext", "m"), "Lighthouse", null, 1, 1, chapter, newest = chapter)
        setContent { TestHost(graph) { ComicWorkCard(work, null, {}, {}, Modifier.width(180.dp)) } }
        waitForText("Lighthouse PT")
        onNode(hasContentDescription("Translated by AI", substring = true)).assertExists()
    }

    @Test fun theVideoPageNamesTheSeriesInItsLanguage() = runComposeUiTest(900, 1600) {
        val graph = graph()
        val sent = Item("e1", ContentType.VIDEO, "Low water", "https://c.test/e1", textLanguage = "en")
        setContent { TestHost(graph) { OpenVideoDetails(graph, NowPlaying(item, loading = false, detail = Detail(sent))) } }
        waitForText("Lighthouse PT")
    }

    @Test fun theVideosTopBarHasBothNames() = runComposeUiTest(1280, 800) {
        val graph = graph()
        setContent {
            TestHost(graph) {
                PlayerActionsTestHost(graph) {
                    HudTopChrome(NowPlaying(item, loading = false), VideoScaleMode.entries.first(), fullscreen = true, narrow = false, sideways = false, actions = false, failed = false, showLock = false, panelOpen = false, on = HudTopActions({}, {}, {}, {}, {}), pickers = {})
                }
            }
        }
        waitForText("Low water PT")
        waitForText("Lighthouse PT")
    }

    @Test fun theAudioPlayersNextIsTranslated() = runComposeUiTest(420, 900) {
        val graph = graph()
        val song = PlayItem("c.ext", "a", ContentType.MUSIC, "First", "https://c.test/a")
        val next = UpNext(listOf(Item("e1", ContentType.MUSIC, "Low water", "https://c.test/e1")), hidden = false)
        setContent { PlayerTestHost(graph) { player -> PlayerActionsTestHost(graph, next) { AudioPlayer(player, NowPlaying(song, loading = false), EngineState(), emptyQueue(), AudioPlayerEvents({})) } } }
        waitUntilAtLeastOneExists(hasTestTag("audio-next") and hasText("Low water PT", substring = true), 10_000)
    }

    @Test fun theBarsOverOtherPagesNameWhatPlaysInItsLanguage() = runComposeUiTest(420, 900) {
        val graph = graph()
        lateinit var ui: PlayerUi
        var reading by mutableStateOf(false)
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                Box(Modifier.fillMaxSize()) {
                    if (reading) ReaderPlayer(player, rememberPref(graph.prefs, ReaderPlayerTuckPref), chrome = false) else MiniPlayer(player)
                }
            }
        }
        runBlocking { ui.controller.play(item) }
        waitUntilAtLeastOneExists(hasText("Low water PT"), 10_000)
        waitForText("Lighthouse PT")
        reading = true
        waitUntilAtLeastOneExists(hasContentDescription("Now playing: Low water PT", substring = true), 10_000)
    }

    @Test fun theQueueOfASessionIsTranslated() = runComposeUiTest(900, 1200) {
        val graph = graph()
        val session = FakeSessionControl("host") { 1_000 }
        session.state.value = SessionState(
            revision = 1,
            hostId = "host",
            item = item.toWire(),
            participants = listOf(Participant("host", "Host", Readiness.Ready)),
            queue = listOf(SessionQueueEntry(1, item.toWire(), "host", mapOf("host" to null))),
            currentQueueId = 1,
            nextQueueId = 2,
        )
        setContent { TestHost(graph) { WatchQueueSheet(session, null, {}, {}) } }
        waitUntilAtLeastOneExists(hasText("Low water PT"), 10_000)
    }
}
