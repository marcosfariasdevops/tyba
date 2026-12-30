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
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StartSectionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** The page of a type of media in Library (docs/ui.md): the chips, the shelves, the lists, a playlist over the page and the empty page. */
@OptIn(ExperimentalTestApi::class)
class MediaPageTest : UiTest() {
    private fun item(id: String, type: ContentType = ContentType.MUSIC) = PlayItem("x", id, type, "Title $id", "https://x.test/$id", creatorName = "Maker $id", durationSeconds = 200)

    private fun seeded(start: LibrarySection, type: ContentType = ContentType.MUSIC): TestGraph = testGraph().also { graph ->
        runBlocking {
            graph.prefs.set(StartSectionPref, start)
            graph.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, item("liked", type))
            graph.playlistRepository.toggleBuiltin(BuiltinPlaylist.WATCH_LATER, item("later", type))
            val list = graph.playlistRepository.createPlaylist("Road trip")
            (1..7).forEach { graph.playlistRepository.addToPlaylist(list, item("$it", type)) }
            graph.db.subscriptions().upsert(Subscription("x", "band", "Band", family = type.name))
        }
    }

    private fun ComposeUiTest.open(graph: TestGraph, wide: Boolean = true, stack: NavState = NavState(), onPlay: (PlayItem) -> Unit = {}) = setContent {
        TestHost(graph, shell = testShell(rail = wide, large = wide, stack = stack)) { LibraryScreen(onPlay = onPlay, onPlayFrom = { _, _ -> }, onShowPlayer = {}) }
    }

    private fun ComposeUiTest.scrollTo(tag: String) = onNodeWithTag("media-shelves").performScrollToNode(hasTestTag(tag))

    @Test fun musicOpensOnItsShelvesAndSeeAllOpensThePart() = runComposeUiTest(1300, 900) {
        open(seeded(LibrarySection.MUSIC))
        waitUntilAtLeastOneExists(hasTestTag("quick-LIKED"), 10_000)
        onNodeWithTag("media-part-ALL").assertIsSelected()
        onNodeWithTag("shelf-CREATORS").assertExists()
        scrollTo("see-all-ITEMS")
        onNodeWithTag("see-all-ITEMS").performClick()
        waitUntilAtLeastOneExists(hasTestTag("media-songs"), 10_000)
        onNodeWithTag("media-part-ITEMS").assertIsSelected()
        onNode(hasText("9 songs", substring = true)).assertExists()
        assertEquals(9, onAllNodesWithTag("song-row").fetchSemanticsNodes().size)
    }

    @Test fun aSongPlaysAndShufflePlaysOneOfThePart() = runComposeUiTest(1300, 900) {
        val played = mutableListOf<String>()
        open(seeded(LibrarySection.MUSIC)) { played += it.itemId }
        waitUntilAtLeastOneExists(hasTestTag("media-part-LIKED").or(hasTestTag("quick-LIKED")), 10_000)
        onNodeWithTag("quick-LIKED").performClick()
        // why: Liked has no chip of its own in music, so the one that opened it says where the page is
        waitUntilAtLeastOneExists(hasTestTag("media-part-LIKED"), 10_000)
        onNodeWithTag("song-row").performClick()
        onNodeWithTag("media-shuffle").performClick()
        waitUntil(timeoutMillis = 10_000) { played.size == 2 }
        assertEquals(listOf("liked", "liked"), played)
    }

    @Test fun aPlaylistOpensOverThePageAndBackReturnsToIt() = runComposeUiTest(1300, 900) {
        open(seeded(LibrarySection.MUSIC))
        waitUntilAtLeastOneExists(hasTestTag("media-part-PLAYLISTS"), 10_000)
        onNodeWithTag("media-part-PLAYLISTS").performClick()
        waitUntilAtLeastOneExists(hasTestTag("cover-card"), 10_000)
        onNodeWithTag("cover-card").performClick()
        waitUntilDoesNotExist(hasTestTag("media-parts"), 10_000)
        onNode(hasContentDescription("Back")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("media-parts"), 10_000)
        onNodeWithTag("media-part-PLAYLISTS").assertIsSelected()
    }

    @Test fun videosHaveWatchLaterAndTheirChannelsAndNoShuffle() = runComposeUiTest(400, 800) {
        open(seeded(LibrarySection.VIDEOS, ContentType.VIDEO), wide = false)
        waitUntilAtLeastOneExists(hasTestTag("shelf-WATCH_LATER"), 10_000)
        onNodeWithTag("media-shuffle").assertDoesNotExist()
        onNodeWithTag("media-part-WATCH_LATER").performClick()
        waitUntilAtLeastOneExists(hasText("1 video", substring = true), 10_000)
        scrollChips("media-part-CREATORS")
        onNodeWithTag("media-part-CREATORS").performClick()
        waitUntilAtLeastOneExists(hasTestTag("media-creator"), 10_000)
    }

    private fun ComposeUiTest.scrollChips(tag: String) = onNodeWithTag("media-parts").performScrollToNode(hasTestTag(tag))

    @Test fun aSearchShowsALikedVideoAndSaysWhenNothingMatches() = runComposeUiTest(1300, 900) {
        open(seeded(LibrarySection.VIDEOS, ContentType.VIDEO))
        waitUntilAtLeastOneExists(hasTestTag("quick-LIKED"), 10_000)
        onNodeWithTag("bar-search").performClick()
        waitUntilAtLeastOneExists(hasSetTextAction())
        onNode(hasSetTextAction()).performTextInput("Title liked")
        waitUntilDoesNotExist(hasTestTag("quick-LIKED"), 10_000)
        onNodeWithTag("shelf-ITEMS").assertExists()
        onNode(hasSetTextAction()).performTextReplacement("nowhere")
        waitUntilDoesNotExist(hasTestTag("media-shelves"), 10_000)
        onNode(hasText("Clear", substring = true) and hasClickAction()).assertExists()
    }

    @Test fun anArtistOfASourceTheGateHidesLeavesThePageAtOnce() = runComposeUiTest(1300, 900) {
        var gate by mutableStateOf(ContentGate(adultSources = setOf("x")))
        val graph = seeded(LibrarySection.MUSIC)
        setContent {
            TestHost(graph, shell = testShell(rail = true, large = true)) { CompositionLocalProvider(LocalContentGate provides gate) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        }
        waitUntilAtLeastOneExists(hasTestTag("media-creator"), 10_000)
        runOnIdle { gate = gate.copy(sfwMode = true, style = SfwStyle.HIDE) }
        waitUntilDoesNotExist(hasTestTag("media-creator"), 10_000)
    }

    // why: a built-in source's channel has an audience of its own, which only its creator id finds (docs/telegram.md)
    @Test fun aBuiltInSourcesAdultChannelIsMaskedOrHiddenHere() = runComposeUiTest(1300, 900) {
        val source = "@built"
        val channel = sourceKey(source, "7")
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(StartSectionPref, LibrarySection.MUSIC)
            graph.db.subscriptions().upsert(Subscription(source, "7", "Night band", family = ContentType.MUSIC.name))
            graph.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, item("liked"))
        }
        var gate by mutableStateOf(ContentGate(adultSources = setOf(channel), builtInSources = setOf(channel)))
        setContent {
            TestHost(graph, shell = testShell(rail = true, large = true)) { CompositionLocalProvider(LocalContentGate provides gate) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        }
        waitUntilAtLeastOneExists(hasText("Night band"), 10_000)
        runOnIdle { gate = gate.copy(sfwMode = true, style = SfwStyle.BLUR) }
        waitUntilDoesNotExist(hasText("Night band"), 10_000)
        onNodeWithTag("media-creator").assertExists()
        runOnIdle { gate = gate.copy(style = SfwStyle.HIDE) }
        waitUntilDoesNotExist(hasTestTag("media-creator"), 10_000)
    }

    @Test fun theRecentCardMasksATitleTheGateBlurs() = runComposeUiTest(1300, 900) {
        val graph = seeded(LibrarySection.MUSIC)
        runBlocking { graph.db.history().upsert(HistoryEntry("x", "heard", ContentType.MUSIC, "Secret song", "https://x.test/heard", lastWatchedAtMillis = 1)) }
        var gate by mutableStateOf(ContentGate(adultSources = setOf("x")))
        setContent {
            TestHost(graph, shell = testShell(rail = true, large = true)) { CompositionLocalProvider(LocalContentGate provides gate) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        }
        waitUntilAtLeastOneExists(hasText("Secret song"), 10_000)
        runOnIdle { gate = gate.copy(sfwMode = true, style = SfwStyle.BLUR) }
        waitUntilDoesNotExist(hasText("Secret song"), 10_000)
        onNodeWithTag("quick-RECENT").assertExists()
    }

    @Test fun anEmptyPageLeadsToBrowseOnItsType() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(StartSectionPref, LibrarySection.MUSIC) }
        val stack = NavState()
        open(graph, stack = stack)
        waitUntilAtLeastOneExists(hasText("No music yet"), 10_000)
        onNodeWithTag("media-parts").assertDoesNotExist()
        onNode(hasText("Find music")).performClick()
        waitUntil(timeoutMillis = 10_000) { stack.current == BrowseRoute }
        assertEquals(ContentType.MUSIC, runBlocking { graph.prefs.pref(BrowseTypePref).first() })
    }

    @Test fun theListCountsWhatIsKeptOfEachType() = runComposeUiTest(1300, 900) {
        open(seeded(LibrarySection.DOWNLOADS))
        waitUntilAtLeastOneExists(hasText("Music") and hasText("9"), 10_000)
    }

    @Test fun aPartOfVideosHasALayoutOfItsOwnAndTheShelvesHaveNone() = runComposeUiTest(400, 800) {
        val graph = seeded(LibrarySection.VIDEOS, ContentType.VIDEO)
        open(graph, wide = false)
        waitUntilAtLeastOneExists(hasTestTag("shelf-WATCH_LATER"), 10_000)
        onNode(hasContentDescription("View")).assertDoesNotExist()
        onNodeWithTag("media-part-WATCH_LATER").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("View"), 10_000)
        onNode(hasContentDescription("View")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("view-options"), 10_000)
        onNode(hasText("Grid") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { graph.prefs.density(LayoutScreen.LIBRARY_VIDEOS).first() } == FeedDensity.AUTO }
        assertEquals(FeedDensity.LIST, runBlocking { graph.prefs.density(LayoutScreen.PLAYLIST).first() })
    }

    @Test fun theAlbumsFollowTheLibrarysLayout() = runComposeUiTest(1300, 900) {
        val graph = seeded(LibrarySection.MUSIC)
        runBlocking { graph.tracking.save(TrackedWork("x", "tides", ContentType.MUSIC, "Tides", status = TrackStatus.PLANNED, addedAtMillis = 1, updatedAtMillis = 1)) }
        open(graph)
        waitUntilAtLeastOneExists(hasTestTag("tracked-card"), 10_000)
        onNode(hasContentDescription("View")).assertDoesNotExist()
        onNodeWithTag("media-part-ALBUMS").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("View"), 10_000)
        onNode(hasContentDescription("View")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("view-options"), 10_000)
        onNode(hasText("List") and hasClickAction()).performClick()
        waitUntilAtLeastOneExists(hasTestTag("tracked-row") and hasContentDescription("Tides"), 10_000)
        assertEquals(FeedDensity.LIST, runBlocking { graph.prefs.density(LayoutScreen.LIBRARY).first() })
        // why: on the desktop a tap outside the open menu only closes it; on Android the menu is a window of its own, which lets this tap and the next through
        onNodeWithTag("media-part-ALBUMS").performClick()
        waitForIdle()
        onNodeWithTag("media-part-ITEMS").performClick()
        waitUntilAtLeastOneExists(hasTestTag("media-songs"), 10_000)
        onNode(hasContentDescription("View")).assertDoesNotExist()
    }
}
