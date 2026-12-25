package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelClosed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPiece
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentGateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChannelRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Destination
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TelegramChannelsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import okio.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SOURCE = "@own"
private val ROUTE = ChannelRoute(SOURCE, "harbor", "Harbor Clips")

private class LeftChannel :
    IOException("the account left it"),
    ChannelClosed

/** #1649: the *Media* section of a channel whose source mixes pictures, videos, sounds and files in one list. */
@OptIn(ExperimentalTestApi::class)
class ChannelMediaPageTest : UiTest() {
    private val played = mutableListOf<PlayItem>()
    private val viewed = mutableListOf<String>()
    private val asked = mutableListOf<MediaFilter>()
    private lateinit var graph: TestGraph
    private lateinit var nav: Navigator
    private val stack = NavState()

    private fun item(id: String, type: ContentType, title: String) = Item(id, type, title, "https://h/$id", CreatorRef("harbor", "Harbor Clips"))
    private fun picture(id: String, rating: ContentRating = ContentRating.SAFE) = MediaPiece(id, MediaKind.PICTURE, "Picture $id", rating)
    private fun video(id: String, rating: ContentRating = ContentRating.SAFE) = MediaPiece(id, MediaKind.VIDEO, "Clip $id", rating, durationSeconds = 24, item = item(id, ContentType.VIDEO, "Clip $id"))
    private val bells = MediaPiece("bells", MediaKind.AUDIO, "Harbor bells", ContentRating.SAFE, durationSeconds = 245, item = item("bells", ContentType.MUSIC, "Harbor bells"))
    private val tides = MediaPiece("tides", MediaKind.FILE, "tides.epub", ContentRating.SAFE, sizeBytes = 2_100_000, item = item("tides", ContentType.BOOK, "Tide tables"))

    private var sent = 100L
    private fun post(vararg pieces: MediaPiece, text: String = "", chapter: Item? = null) = MediaPost(pieces.first().id, sent-- * 1_000, text, pieces.toList(), "https://h/${pieces.first().id}", chapter)

    private inner class Media(private val posts: List<MediaPost>, private val place: MediaPlace, private val failure: Exception?) : MediaSource {
        override suspend fun place(creatorId: String) = place
        override suspend fun page(creatorId: String, filter: MediaFilter, oldestFirst: Boolean, cursor: String?): MediaPage {
            asked += filter
            failure?.let { throw it }
            val shown = posts.mapNotNull { p -> p.copy(pieces = p.pieces.filter { filter.kind == null || it.kind == filter.kind }).takeIf { it.pieces.isNotEmpty() } }
            return MediaPage(if (oldestFirst) shown.reversed() else shown, null)
        }
    }

    private fun ComposeUiTest.open(vararg posts: MediaPost, place: MediaPlace = MediaPlace.FIRST, failure: Exception? = null, gate: ContentGate = ContentGate(), compact: Boolean = true) {
        val own = FakeBuiltInSources(SOURCE, listOf("harbor"), listOf(item("upload", ContentType.VIDEO, "An upload"))).apply { media = Media(posts.toList(), place, failure) }
        graph = testGraph(builtInSources = listOf(own))
        val shell = if (compact) testShell() else testShell(rail = true, large = true, stack = stack)
        nav = shell.nav
        val viewModel = testChannelViewModel(graph, ROUTE)
        setContent {
            TestHost(graph, shell = shell) {
                CompositionLocalProvider(LocalContentGate provides gate, LocalCompactWindow provides compact) {
                    ChannelScreen(ROUTE, { played += it }, onView = { viewed += it.piece }, onBack = {}, onOpenPlaylist = {}, viewModel = remember { viewModel })
                }
            }
        }
    }

    private fun ComposeUiTest.waitForPiece(words: String) = waitUntilAtLeastOneExists(hasContentDescription(words, substring = true), 10_000)

    @Test fun aMixedChannelOpensOnItsMediaWithOneTileForAnAlbum() = runComposeUiTest(420, 1400) {
        open(post(picture("a"), video("b"), picture("c"), text = "Friday boats"), post(video("d")), post(bells), post(tides))
        waitForPiece("Album: 3 items, Picture, Picture a")
        onAllNodesWithTag("media-piece").assertCountEquals(4)
        onNodeWithContentDescription("Video, Clip d, 0:24").assertExists()
        onNodeWithContentDescription("Audio, Harbor bells, 4:05").assertExists()
        onNodeWithContentDescription("File, tides.epub, 2.1 MB").performClick()
        assertEquals(listOf("tides"), played.map { it.itemId })
        onNodeWithText("An upload").assertDoesNotExist()
        onNodeWithText("Uploads").performClick()
        waitUntilAtLeastOneExists(hasText("An upload", substring = true) or hasContentDescription("An upload", substring = true), 10_000)
        onAllNodesWithTag("media-piece").assertCountEquals(0)
    }

    @Test fun aChannelSetToOneKindKeepsItsMediaAsATab() = runComposeUiTest(420, 1000) {
        open(post(picture("a")), place = MediaPlace.TAB)
        waitUntilAtLeastOneExists(hasText("An upload", substring = true) or hasContentDescription("An upload", substring = true), 10_000)
        assertEquals(emptyList(), asked)
        onNodeWithText("Media").performClick()
        waitForPiece("Picture a")
    }

    @Test fun theChipsAskForOneKindAndTheOrderTurns() = runComposeUiTest(620, 1000) {
        open(post(picture("a")), post(video("b")), post(video("c")))
        waitForPiece("Picture a")
        onNodeWithTag("media-filter-videos").performClick()
        waitForPiece("Clip b")
        onNodeWithTag("media-filter-videos").assertIsSelected()
        onNodeWithContentDescription("Picture a", substring = true).assertDoesNotExist()
        assertEquals(listOf(MediaFilter.ALL, MediaFilter.VIDEOS), asked)
        onNodeWithTag("volume-sort").performClick()
        onNodeWithTag("media-oldest").performClick()
        waitForIdle()
        val order = onAllNodesWithTag("media-piece").fetchSemanticsNodes().sortedBy { it.positionInRoot.x }.map { it.config[SemanticsProperties.ContentDescription].single() }
        assertEquals(listOf("Video, Clip c, 0:24", "Video, Clip b, 0:24"), order)
        onNodeWithTag("media-filter-audio").performClick()
        waitUntilAtLeastOneExists(hasText("Nothing here yet"), 10_000)
    }

    @Test fun theTimelineShowsAPostWholeAndIsKept() = runComposeUiTest(420, 1400) {
        open(post(picture("a"), picture("b"), picture("c"), picture("d"), video("e"), picture("f"), picture("g"), bells, text = "Friday boats"))
        waitForPiece("Album: 8 items")
        onNodeWithTag("media-timeline").performClick()
        waitUntilAtLeastOneExists(hasTestTag("media-post"), 10_000)
        onNodeWithText("Friday boats").assertExists()
        // why: five of the seven pictures, the last with how many are left, and the sound by name
        onNodeWithText("+2", useUnmergedTree = true).assertExists()
        onAllNodesWithTag("media-piece").assertCountEquals(6)
        onNodeWithContentDescription("Video, Clip e, 0:24").performClick()
        assertEquals(listOf("e"), viewed)
        assertEquals(MediaLayout.TIMELINE, runBlocking { graph.prefs.prefValue(MediaLayoutPref) })
    }

    @Test fun anAlbumOfAComicsChannelOpensAsItsChapter() = runComposeUiTest(420, 1000) {
        open(post(picture("a"), picture("b"), chapter = item("a", ContentType.COMIC, "Chapter 1")), place = MediaPlace.FIRST)
        waitForPiece("Album: 2 items")
        onNodeWithTag("media-piece").performClick()
        assertEquals(listOf(ContentType.COMIC), played.map { it.type })
    }

    @Test fun aPictureOpensInTheViewer() = runComposeUiTest(420, 1000) {
        open(post(picture("a")))
        waitForPiece("Picture a")
        onNodeWithTag("media-piece").performClick()
        assertEquals(listOf("a"), viewed)
    }

    @Test fun sfwModeMasksPicturesAndVideosAlike() = runComposeUiTest(420, 1000) {
        val gate = contentGateOf(ContentRating.PORNOGRAPHIC, sfwMode = true, SfwStyle.BLUR, emptyList())
        open(post(picture("a", ContentRating.EROTICA)), post(video("b", ContentRating.EROTICA)), post(video("c")), gate = gate)
        waitForPiece("Clip c")
        onAllNodes(hasContentDescription("Adult content, blurred") and hasTestTag("media-piece")).assertCountEquals(2)
        onNodeWithContentDescription("Picture a", substring = true).assertDoesNotExist()
        onNodeWithContentDescription("Clip b", substring = true).assertDoesNotExist()
    }

    @Test fun aBlurredPictureDoesNotOpenAndNothingBlurredIsWritten() = runComposeUiTest(420, 1400) {
        val gate = contentGateOf(ContentRating.PORNOGRAPHIC, sfwMode = true, SfwStyle.BLUR, emptyList())
        open(post(picture("a", ContentRating.EROTICA)), post(bells.copy(contentRating = ContentRating.EROTICA), text = "Bells at night"), post(video("c")), gate = gate)
        waitForPiece("Clip c")
        onAllNodesWithTag("media-piece")[0].performClick()
        waitForIdle()
        onNodeWithTag("cover-viewer").assertDoesNotExist()
        onNodeWithText("Harbor bells", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("media-timeline").performClick()
        waitUntilAtLeastOneExists(hasTestTag("media-post"), 10_000)
        onNodeWithText("Harbor bells", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText("Bells at night", useUnmergedTree = true).assertDoesNotExist()
        onAllNodes(hasTestTag("media-post")).assertCountEquals(3)
    }

    @Test fun whatIsWrittenWithAPieceTheGateHidesIsLeftOut() = runComposeUiTest(420, 1400) {
        val gate = contentGateOf(ContentRating.SAFE, sfwMode = false, SfwStyle.BLUR, emptyList())
        open(post(picture("a", ContentRating.EROTICA), picture("b"), text = "Friday boats", chapter = item("a", ContentType.COMIC, "Chapter 1")), gate = gate)
        waitForPiece("Picture b")
        onNodeWithTag("media-piece").performClick()
        assertEquals(listOf("b"), viewed)
        assertEquals(emptyList(), played)
    }

    @Test fun theTimelineLeavesOutTheTextOfAPieceTheGateHides() = runComposeUiTest(420, 1400) {
        val gate = contentGateOf(ContentRating.SAFE, sfwMode = false, SfwStyle.BLUR, emptyList())
        open(post(picture("a", ContentRating.EROTICA), picture("b"), text = "Friday boats"), post(picture("c"), text = "Monday boats"), gate = gate)
        waitForPiece("Picture b")
        onNodeWithTag("media-timeline").performClick()
        waitUntilAtLeastOneExists(hasText("Monday boats"), 10_000)
        onNodeWithText("Friday boats").assertDoesNotExist()
    }

    @Test fun sfwModeThatHidesTakesThemAllOutAndSaysSo() = runComposeUiTest(420, 1000) {
        val gate = contentGateOf(ContentRating.PORNOGRAPHIC, sfwMode = true, SfwStyle.HIDE, emptyList())
        open(post(picture("a", ContentRating.EROTICA)), post(video("b", ContentRating.EROTICA)), gate = gate)
        waitUntilAtLeastOneExists(hasText("SFW", substring = true), 10_000)
        onAllNodesWithTag("media-piece").assertCountEquals(0)
    }

    @Test fun aSearchLeavesThePostsItFinds() = runComposeUiTest(420, 1000) {
        open(post(picture("a"), text = "Friday boats"), post(video("b")))
        waitForPiece("Picture a")
        onNodeWithContentDescription("Search this channel").performClick()
        waitUntilAtLeastOneExists(hasSetTextAction(), 5_000)
        onNode(hasSetTextAction()).performTextInput("boats")
        waitForIdle()
        onAllNodesWithTag("media-piece").assertCountEquals(1)
        onNodeWithContentDescription("Picture a", substring = true).assertExists()
    }

    @Test fun aChannelWithOnlyTextSaysSo() = runComposeUiTest(420, 1000) {
        open()
        waitUntilAtLeastOneExists(hasText("Nothing to see yet"), 10_000)
        onNodeWithTag("media-filter-all").assertDoesNotExist()
    }

    @Test fun aChannelThePersonLeftPointsToTheDownloads() = runComposeUiTest(420, 1000) {
        open(failure = LeftChannel())
        waitUntilAtLeastOneExists(hasText("This channel is closed to you"), 10_000)
        onNodeWithText("Open Downloads").performClick()
        waitForIdle()
        assertEquals(Destination.Library, nav.lastDestination)
        assertEquals(LibrarySection.DOWNLOADS, nav.libraryFocus)
    }

    @Test fun aFailureOffersToTryAgain() = runComposeUiTest(420, 1000) {
        open(failure = IOException("the lamp is out"))
        waitUntilAtLeastOneExists(hasText("Try again"), 10_000)
        onNodeWithText("Try again").performClick()
        waitForIdle()
        assertEquals(listOf(MediaFilter.ALL, MediaFilter.ALL), asked)
    }

    @Test fun theDetailsSayWhatThePageOpensOnAndWhoItIsFor() = runComposeUiTest(1280, 900) {
        val key = sourceKey(SOURCE, "harbor")
        open(post(picture("a")), gate = ContentGate(mixedSources = setOf(key), builtInSources = setOf(key)), compact = false)
        waitForPiece("Picture a")
        waitUntilAtLeastOneExists(hasText("Opens on"), 10_000)
        onNodeWithText("Audience").assertExists()
        onNodeWithText("Mixed").performClick()
        assertEquals(TelegramChannelsRoute, stack.top)
    }

    @Test fun aWidePageHasItsToolsBesideTheChips() = runComposeUiTest(1280, 900) {
        open(post(picture("a")), post(video("b")), compact = false)
        waitForPiece("Picture a")
        val chip = onNodeWithTag("media-filter-all").fetchSemanticsNode().boundsInRoot
        val toggle = onNodeWithTag("media-timeline").fetchSemanticsNode().boundsInRoot
        assertEquals(true, toggle.center.y in chip.top..chip.bottom)
    }
}
