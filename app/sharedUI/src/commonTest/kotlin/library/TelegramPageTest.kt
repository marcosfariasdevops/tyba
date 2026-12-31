package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TELEGRAM_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPicks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPicksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSessionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StartSectionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TelegramAccountRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TelegramChannelsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.fakeTelegram
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.telegramGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.telegram.testTelegramKey
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Telegram's page in Library (docs/telegram.md): the chosen channels, what is kept from them, and what it offers before there is any. */
@OptIn(ExperimentalTestApi::class)
class TelegramPageTest : UiTest() {
    private fun item(id: String, type: ContentType, title: String = "Title $id") = PlayItem(TELEGRAM_SOURCE, id, type, title, "https://t.me/c/1/$id", creatorId = "1", creatorName = "Channel 1", durationSeconds = 200)

    /** A library on Telegram's page, with an account when [connected], this many [channels] chosen in it, and [kept] liked. */
    private fun seeded(connected: Boolean = true, channels: Int = 0, kept: List<PlayItem> = emptyList(), start: LibrarySection = LibrarySection.TELEGRAM): TestGraph = telegramGraph(fakeTelegram()).also { graph ->
        runBlocking {
            graph.prefs.set(StartSectionPref, start)
            if (connected) {
                graph.prefs.set(TelegramKeyPref, testTelegramKey)
                graph.prefs.set(TelegramSessionPref, TelegramSession(ACCOUNT, "Ana", "AAAA"))
                graph.prefs.set(TelegramPicksPref, TelegramPicks(ACCOUNT, (1..channels).map { TelegramPick(it.toLong(), "Channel $it") }))
            }
            kept.forEach { graph.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, it) }
        }
    }

    private fun ComposeUiTest.open(graph: TestGraph, wide: Boolean = true, stack: NavState = NavState(), onPlay: (PlayItem) -> Unit = {}) = setContent {
        TestHost(graph, shell = testShell(rail = wide, large = wide, stack = stack)) { LibraryScreen(onPlay = onPlay, onPlayFrom = { _, _ -> }, onShowPlayer = {}) }
    }

    private fun ComposeUiTest.waitFor(tag: String) = waitUntilAtLeastOneExists(hasTestTag(tag), 10_000)

    private val some = listOf(item("10", ContentType.VIDEO), item("11", ContentType.MUSIC), item("12", ContentType.AUDIOBOOK))

    @Test fun thePageHasTheChannelsAndAShelfForEachTypeKept() = runComposeUiTest(1300, 900) {
        val played = mutableListOf<String>()
        open(seeded(channels = 8, kept = some)) { played += it.itemId }
        waitFor("telegram-shelves")
        waitUntilAtLeastOneExists(hasText("Show all 8 channels"), 10_000)
        assertEquals(6, onAllNodesWithTag("joint-channel").fetchSemanticsNodes().size)
        listOf("VIDEOS", "MUSIC", "BOOKS").forEach { onNodeWithTag("telegram-shelves").performScrollToNode(hasTestTag("shelf-$it")) }
        onNodeWithTag("shelf-COMICS").assertDoesNotExist()
        onNodeWithTag("telegram-shelves").performScrollToNode(hasTestTag("see-all-MUSIC"))
        onNodeWithTag("see-all-MUSIC").performClick()
        waitFor("telegram-songs")
        onNodeWithTag("telegram-part-MUSIC").assertIsSelected()
        onNodeWithTag("song-row").performClick()
        waitUntil(timeoutMillis = 10_000) { played == listOf("11") }
    }

    @Test fun aPhoneHasTwoChannelsInARowAndShowsTheOthersOnTheirPart() = runComposeUiTest(400, 800) {
        open(seeded(channels = 5), wide = false)
        waitUntilAtLeastOneExists(hasText("Show all 5 channels"), 10_000)
        val cards = onAllNodesWithTag("joint-channel").fetchSemanticsNodes().map { it.boundsInRoot.top }
        assertEquals(4 to 2, cards.size to cards.distinct().size)
        onNode(hasText("Show all 5 channels")).performClick()
        waitUntilDoesNotExist(hasText("Show all 5 channels"), 10_000)
        onNodeWithTag("telegram-part-CHANNELS").assertIsSelected()
        assertEquals(5, onAllNodesWithTag("joint-channel").fetchSemanticsNodes().size)
    }

    @Test fun withNoAccountThePageLeadsToConnectingOne() = runComposeUiTest(1300, 900) {
        val stack = NavState()
        open(seeded(connected = false), stack = stack)
        waitUntilAtLeastOneExists(hasText("Telegram is not connected"), 10_000)
        onNodeWithTag("telegram-parts").assertDoesNotExist()
        onNode(hasText("Connect Telegram") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 10_000) { stack.top == TelegramAccountRoute }
    }

    @Test fun withNoChannelChosenThePageLeadsToChoosingThem() = runComposeUiTest(1300, 900) {
        val stack = NavState()
        open(seeded(), stack = stack)
        waitUntilAtLeastOneExists(hasText("No channels chosen yet"), 10_000)
        onNode(hasText("Choose channels") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 10_000) { stack.top == TelegramChannelsRoute }
    }

    @Test fun whatWasKeptStaysWithNoAccountBesideTheWayToConnect() = runComposeUiTest(1300, 900) {
        val stack = NavState()
        open(seeded(connected = false, kept = some), stack = stack)
        waitFor("shelf-VIDEOS")
        onNodeWithTag("telegram-choose").performClick()
        waitUntil(timeoutMillis = 10_000) { stack.top == TelegramAccountRoute }
    }

    @Test fun aSearchFindsChannelsAndItemsAndSaysWhenNothingMatches() = runComposeUiTest(1300, 900) {
        open(seeded(channels = 3, kept = listOf(item("10", ContentType.VIDEO, "Fog at dawn"), item("11", ContentType.MUSIC, "Rain"))))
        waitFor("shelf-VIDEOS")
        onNodeWithTag("bar-search").performClick()
        waitUntilAtLeastOneExists(hasSetTextAction())
        onNode(hasSetTextAction()).performTextInput("dawn")
        waitUntilDoesNotExist(hasTestTag("shelf-MUSIC"), 10_000)
        onNodeWithTag("shelf-VIDEOS").assertExists()
        onNodeWithTag("joint-channel").assertDoesNotExist()
        onNode(hasSetTextAction()).performTextReplacement("nowhere")
        waitUntilDoesNotExist(hasTestTag("telegram-shelves"), 10_000)
        onNode(hasText("Clear", substring = true) and hasClickAction()).assertExists()
    }

    @Test fun aHiddenChannelAndWhatIsKeptFromItLeaveAtOnce() = runComposeUiTest(1300, 900) {
        var gate by mutableStateOf(ContentGate(adultSources = setOf(TELEGRAM_SOURCE)))
        val graph = seeded(channels = 1, kept = some)
        setContent {
            TestHost(graph, shell = testShell(rail = true, large = true)) { CompositionLocalProvider(LocalContentGate provides gate) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        }
        waitFor("shelf-VIDEOS")
        runOnIdle { gate = gate.copy(sfwMode = true, style = SfwStyle.HIDE) }
        waitUntilDoesNotExist(hasTestTag("shelf-VIDEOS"), 10_000)
        onNodeWithTag("joint-channel").assertDoesNotExist()
    }

    @Test fun aPartThatTheGateEmptiesSaysSoWhileTheOthersShow() = runComposeUiTest(1300, 900) {
        val adult = sourceKey(TELEGRAM_SOURCE, "1")
        val gate = ContentGate(sfwMode = true, style = SfwStyle.HIDE, adultSources = setOf(adult), builtInSources = setOf(adult, sourceKey(TELEGRAM_SOURCE, "2")))
        val graph = seeded(channels = 2, kept = listOf(item("10", ContentType.VIDEO), item("11", ContentType.MUSIC).copy(creatorId = "2")))
        setContent {
            TestHost(graph, shell = testShell(rail = true, large = true)) { CompositionLocalProvider(LocalContentGate provides gate) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        }
        waitFor("shelf-MUSIC")
        assertEquals(1, onAllNodesWithTag("joint-channel").fetchSemanticsNodes().size)
        onNodeWithTag("shelf-VIDEOS").assertDoesNotExist()
        onNodeWithTag("telegram-part-VIDEOS").performClick()
        waitFor("gate-empty")
        onNodeWithTag("telegram-part-COMICS").performClick()
        waitUntilDoesNotExist(hasTestTag("gate-empty"), 10_000)
    }

    @Test fun theOrderHoldsForTheChannelsToo() = runComposeUiTest(1300, 900) {
        val graph = seeded(channels = 3)
        runBlocking { graph.prefs.set(TelegramPicksPref, TelegramPicks(ACCOUNT, listOf("Tide", "bells", "Fog").mapIndexed { i, name -> TelegramPick(i + 1L, name) })) }
        open(graph)
        waitUntilAtLeastOneExists(hasText("bells"), 10_000)
        fun names() = listOf("Tide", "bells", "Fog").sortedBy { onNode(hasText(it)).fetchSemanticsNode().boundsInRoot.left }
        assertEquals(listOf("Tide", "bells", "Fog"), names())
        onNodeWithTag("volume-sort").performClick()
        waitFor("media-sort-title")
        onNodeWithTag("media-sort-title").performClick()
        waitUntil(timeoutMillis = 10_000) { names() == listOf("bells", "Fog", "Tide") }
    }

    @Test fun theListCountsTheChannels() = runComposeUiTest(1300, 900) {
        open(seeded(channels = 3, start = LibrarySection.DOWNLOADS))
        waitUntilAtLeastOneExists(hasText("Telegram") and hasText("3"), 10_000)
    }

    @Test fun aVersionWithoutTelegramHasNoEntryForIt() = runComposeUiTest(1300, 900) {
        open(testGraph())
        waitUntilAtLeastOneExists(hasText("Audiobooks"), 10_000)
        onNode(hasText("Telegram")).assertDoesNotExist()
    }

    @Test fun thePartTheSearchAndTheOrderSurviveProcessDeath() {
        val handle = SavedStateHandle()
        page(handle).run {
            pick(TelegramPart.VIDEOS)
            search("fog")
            sortBy(MediaSort.TITLE)
        }
        val restored = page(SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) }))
        assertEquals("fog", restored.query)
        val state = restored.uiState.value
        assertEquals(Triple(TelegramPart.VIDEOS, "fog", MediaSort.TITLE), Triple(state.part, state.query, state.sort))
        assertEquals(TelegramPart.ALL, page(SavedStateHandle(mapOf("part" to "GONE"))).uiState.value.part)
    }

    private val graph by lazy { telegramGraph(fakeTelegram()) }

    private fun page(handle: SavedStateHandle, default: CoroutineDispatcher = Dispatchers.Unconfined) = TelegramPageViewModel(
        handle,
        graph.get(),
        graph.channels,
        graph.inbox,
        graph.subscriptions,
        sectionKeptMedia(graph),
        graph.prefs,
        sectionItemStatus(graph),
        sectionDensity(graph),
        sectionItemActions(graph),
        default,
    )

    @Test fun aBookToListenToIsOneOfTheBooks() = assertTrue(TelegramPart.BOOKS.holds(ContentType.AUDIOBOOK) && TelegramPart.BOOKS.holds(ContentType.BOOK) && !TelegramPart.MUSIC.holds(ContentType.AUDIOBOOK))

    private companion object {
        const val ACCOUNT = 7L
    }

    @Test fun aPartOfCardsHasTheLayoutOfTheLibrarysVideos() = runComposeUiTest(1300, 900) {
        val graph = seeded(channels = 1, kept = some)
        open(graph)
        waitFor("shelf-VIDEOS")
        onNode(hasContentDescription("View")).assertDoesNotExist()
        onNodeWithTag("telegram-part-MUSIC").performClick()
        waitFor("telegram-songs")
        onNode(hasContentDescription("View")).assertDoesNotExist()
        onNodeWithTag("telegram-part-VIDEOS").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("View"), 10_000)
        onNode(hasContentDescription("View")).performClick()
        waitFor("view-options")
        onNode(hasText("Grid") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { graph.prefs.density(LayoutScreen.LIBRARY_VIDEOS).first() } == FeedDensity.AUTO }
    }
}
