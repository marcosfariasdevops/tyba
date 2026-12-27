package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import coil3.ColorImage
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.annotation.ExperimentalCoilApi
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPiece
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentGateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaViewing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.fixtureOf
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import kotlinx.coroutines.flow.update
import okio.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SOURCE = RSS_SOURCE
private const val SHORT = 24_000L

/** A little more than a slideshow stays on a picture. */
private const val PICTURE = 6_000L
private val sfw = contentGateOf(ContentRating.PORNOGRAPHIC, sfwMode = true, SfwStyle.BLUR, emptyList())

/** #1652: the pictures and videos of a channel one after the other, over its page. */
@OptIn(ExperimentalTestApi::class, ExperimentalCoilApi::class, DelicateCoilApi::class)
class MediaViewerTest : UiTest() {
    private val harbor = CreatorRef("harbor", "Harbor Clips")
    private lateinit var player: PlayerUi
    private lateinit var engine: FakeEngine
    private lateinit var list: ChannelMedia
    private val cursors = mutableListOf<String?>()
    private var failing: Exception? = null
    private var sent = 100L

    /** Off while something else has the whole window, as picture-in-picture and the lock screen do. */
    private var drawn by mutableStateOf(true)

    /** The addresses of the pictures that are gone. */
    private val deleted = mutableSetOf<String>()

    @BeforeTest fun loadPictures() = SingletonImageLoader.setUnsafe { context ->
        ImageLoader.Builder(context).components {
            add(Interceptor { chain -> if (chain.request.data in deleted) ErrorResult(null, chain.request, IOException("gone")) else SuccessResult(ColorImage(), chain.request) })
        }.build()
    }

    @AfterTest fun resetPictures() = SingletonImageLoader.reset()

    private fun picture(id: String, rating: ContentRating = ContentRating.SAFE) = MediaPiece(id, MediaKind.PICTURE, "Picture $id", rating, picture = "https://h/$id.png")
    private fun video(id: String, rating: ContentRating = ContentRating.SAFE) = MediaPiece(id, MediaKind.VIDEO, "Clip $id", rating, durationSeconds = 24, item = Item(id, ContentType.VIDEO, "Clip $id", "https://h/$id.mp4", harbor))
    private val bells = MediaPiece("bells", MediaKind.AUDIO, "Harbor bells", ContentRating.SAFE, item = Item("bells", ContentType.MUSIC, "Harbor bells", "https://h/bells.mp3", harbor))
    private fun post(vararg pieces: MediaPiece, text: String = "", chapter: Item? = null) = MediaPost(pieces.first().id, sent-- * 1_000, text, pieces.toList(), chapter = chapter)

    /** Opens the viewer on [on] of the first of [pages]; each further page is asked for with its number. */
    private fun ComposeUiTest.open(on: String, vararg pages: List<MediaPost>, compact: Boolean = true, gate: ContentGate = ContentGate(), search: String = "") {
        val graph = testGraph()
        player = testPlayerUi(graph)
        engine = fixtureOf(graph).engine as FakeEngine
        setContent {
            TestHost(graph, player = player) {
                val scope = rememberCoroutineScope()
                list = remember {
                    ChannelMedia(scope, { _, _, cursor ->
                        cursors += cursor
                        if (cursor != null) failing?.let { throw it }
                        val at = cursor?.toInt() ?: 0
                        MediaPage(pages[at], (at + 1).takeIf { it < pages.size }?.toString())
                    }).also { it.start() }
                }
                CompositionLocalProvider(LocalContentGate provides gate, LocalCompactWindow provides compact) { if (drawn) MediaViewer(player) }
            }
        }
        waitUntil(timeoutMillis = 10_000) { list.state.value.posts != null }
        val post = pages.first().first { p -> p.pieces.any { it.id == on } }
        runOnUiThread { player.viewing = MediaViewing(SOURCE, harbor, list, post.id, on, search) }
        waitUntilAtLeastOneExists(hasTestTag("media-viewer"), 10_000)
        waitForIdle()
    }

    private fun ComposeUiTest.key(key: Key) {
        onNodeWithTag("media-viewer").performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private val playing get() = player.controller.nowPlaying.value?.takeUnless { it.loading }?.item?.itemId

    private fun ComposeUiTest.waitForClip(id: String?) = waitUntil("$id plays", 10_000) { playing == id && (id == null || player.controller.nowPlaying.value?.loading == false) }

    private fun ComposeUiTest.at(id: String) = onNode(isSelected() and hasContentDescription(id, substring = true)).assertExists()

    @Test fun itGoesFromPicturesToVideosWhichPlayWhereTheyAre() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a"), text = "Low tide"), post(bells), post(video("b"), text = "First light"), post(picture("c"))))
        at("Picture a")
        onNodeWithText("Low tide").assertExists()
        onNodeWithTag("viewer-play").assertDoesNotExist()
        key(Key.DirectionRight)
        waitForClip("b")
        assertTrue(checkNotNull(player.controller.nowPlaying.value).clip)
        onNodeWithText("First light").assertExists()
        onNodeWithTag("viewer-video", useUnmergedTree = true).assertExists()
        key(Key.DirectionRight)
        at("Picture c")
        waitForClip(null)
        key(Key.DirectionRight)
        onNodeWithTag("viewer-end").assertExists()
        onNodeWithText("Back to the channel").performClick()
        waitForIdle()
        assertNull(player.viewing)
    }

    @Test fun leavingInTheMiddleOfAVideoEndsIt() = runComposeUiTest(420, 844) {
        open("b", listOf(post(video("b"))))
        waitForClip("b")
        key(Key.Escape)
        assertNull(player.viewing)
        waitForClip(null)
    }

    @Test fun theVideoGoesOnInThePlayer() = runComposeUiTest(420, 844) {
        open("b", listOf(post(video("b"))))
        waitForClip("b")
        val loads = engine.loaded.size
        onNodeWithTag("viewer-open-player").performClick()
        waitForIdle()
        assertTrue(player.expanded)
        assertFalse(checkNotNull(player.controller.nowPlaying.value).clip)
        assertEquals(loads, engine.loaded.size)
        runOnUiThread { player.viewing = null }
        waitForIdle()
        assertEquals("b", playing)
    }

    @Test fun musicThatIsOnGoesOnUntilTheVideoIsAskedFor() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a")), post(video("b"))))
        runOnUiThread { player.open(checkNotNull(bells.item).toPlayItem(SOURCE), expand = false) }
        waitUntil(timeoutMillis = 10_000) { playing == "bells" && engine.state.value.playing }
        key(Key.DirectionRight)
        at("Clip b")
        assertEquals("bells", playing)
        onNodeWithTag("viewer-play").performClick()
        waitForClip("b")
    }

    @Test fun anAlbumSaysWhichOfItIsShown() = runComposeUiTest(420, 844) {
        open("b", listOf(post(picture("a"), picture("b"), video("c")), post(picture("d"))))
        onNodeWithText("2 of 3", substring = true).assertExists()
        key(Key.DirectionRight)
        onNodeWithText("3 of 3", substring = true).assertExists()
        key(Key.DirectionRight)
        at("Picture d")
        onNodeWithText(" of ", substring = true).assertDoesNotExist()
    }

    @Test fun aPictureThatIsGoneSaysSoAndDoesNotStopTheRest() = runComposeUiTest(420, 844) {
        deleted += "https://h/b.png"
        open("a", listOf(post(picture("a")), post(picture("b")), post(picture("c"))))
        onNodeWithTag("viewer-failed").assertDoesNotExist()
        key(Key.DirectionRight)
        waitUntilAtLeastOneExists(hasTestTag("viewer-failed"), 10_000)
        deleted.clear()
        onNodeWithText("Try again").performClick()
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("viewer-failed").fetchSemanticsNodes().isEmpty() }
        key(Key.DirectionRight)
        at("Picture c")
    }

    @Test fun aSwipeTurnsThePageUnlessThePictureIsZoomed() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a")), post(picture("b"))))
        onNodeWithTag("viewer-picture").performTouchInput { doubleClick() }
        waitForIdle()
        onNodeWithTag("media-viewer").performTouchInput { swipeLeft(startX = centerX + 60, endX = centerX - 60) }
        waitForIdle()
        at("Picture a")
        onNodeWithTag("viewer-picture").performTouchInput { doubleClick() }
        waitForIdle()
        onNodeWithTag("media-viewer").performTouchInput { swipeLeft() }
        waitForIdle()
        at("Picture b")
    }

    @Test fun aTapHidesTheBarsAndBringsThemBack() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a"), text = "Low tide")))
        onNodeWithTag("viewer-picture").performTouchInput { click() }
        waitUntil(timeoutMillis = 10_000) { onAllNodesWithTag("viewer-back").fetchSemanticsNodes().isEmpty() }
        onNodeWithText("Low tide").assertDoesNotExist()
        onNodeWithTag("media-viewer").performSemanticsAction(SemanticsActions.OnClick)
        waitUntilAtLeastOneExists(hasTestTag("viewer-back"), 10_000)
    }

    @Test fun aChapterIsLeftToTheReader() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a")), post(picture("p1"), picture("p2"), chapter = Item("p1", ContentType.COMIC, "Chapter 1", "https://h/p1", harbor)), post(picture("z"))))
        key(Key.DirectionRight)
        at("Picture z")
    }

    @Test fun theSearchOfThePageNarrowsIt() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a"), text = "Boats"), post(picture("b"), text = "Gulls"), post(picture("c"), text = "Boats again")), listOf(post(picture("d"))), search = "boats")
        key(Key.DirectionRight)
        at("Picture c")
        // why: a search that finds little is not read to the end of the channel by itself
        assertEquals(listOf<String?>(null), cursors)
        key(Key.DirectionRight)
        onNodeWithText("Load more").assertExists()
    }

    @Test fun olderMessagesLoadBeforeTheEnd() = runComposeUiTest(420, 844) {
        open("a", List(8) { post(picture(('a' + it).toString())) }, listOf(post(picture("older"))))
        assertEquals(listOf<String?>(null), cursors)
        repeat(3) { key(Key.DirectionRight) }
        waitUntil(timeoutMillis = 10_000) { cursors == listOf(null, "1") }
        repeat(5) { key(Key.DirectionRight) }
        at("Picture older")
    }

    @Test fun aPageThatFailsIsAskedForAgain() = runComposeUiTest(420, 844) {
        failing = IOException("no network")
        open("a", listOf(post(picture("a"))), listOf(post(picture("b"))))
        waitUntil(timeoutMillis = 10_000) { list.state.value.error != null }
        key(Key.DirectionRight)
        onNodeWithTag("viewer-failed").assertExists()
        assertEquals(2, cursors.size)
        failing = null
        onNodeWithText("Try again").performClick()
        waitUntil(timeoutMillis = 10_000) { list.state.value.posts?.size == 2 }
        waitForIdle()
        at("Picture b")
    }

    @Test fun aVideoThatFailsSaysSoAndTheNextOneFollows() = runComposeUiTest(420, 844) {
        open("b", listOf(post(video("b")), post(video("c"))))
        waitForClip("b")
        engine.state.update { it.copy(error = "gone", playing = false) }
        waitUntilAtLeastOneExists(hasTestTag("viewer-failed"), 10_000)
        key(Key.DirectionRight)
        waitForClip("c")
        onNodeWithTag("viewer-failed").assertDoesNotExist()
    }

    @Test fun whatTheGateBlursIsPassedMasked() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a")), post(video("b", ContentRating.EROTICA), text = "At night")), gate = sfw)
        key(Key.DirectionRight)
        onNodeWithTag("viewer-play").assertDoesNotExist()
        onNodeWithTag("viewer-open-player").assertDoesNotExist()
        onNodeWithText("At night").assertDoesNotExist()
        onNodeWithContentDescription("Clip b", substring = true).assertDoesNotExist()
        assertEquals(emptyList(), engine.loaded.toList())
    }

    @Test fun aSlideshowWaitsForAVideoAndStopsAtTheEnd() = runComposeUiTest(420, 844) {
        open("b", listOf(post(video("b")), post(video("c"))))
        waitForClip("b")
        onNodeWithTag("viewer-slideshow").performClick()
        engine.state.update { it.copy(durationMillis = SHORT) }
        engine.finish()
        waitForClip("c")
        engine.finish()
        waitUntilAtLeastOneExists(hasTestTag("viewer-end"), 10_000)
        waitForClip(null)
    }

    @Test fun aSlideshowOfPicturesGoesThroughThemAll() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a")), post(picture("b")), post(picture("c", ContentRating.EROTICA)), post(picture("d"))), gate = sfw)
        onNodeWithTag("viewer-slideshow").performClick()
        for (id in listOf("b", null, "d")) {
            mainClock.advanceTimeBy(PICTURE)
            waitForIdle()
            if (id != null) at("Picture $id")
        }
        mainClock.advanceTimeBy(PICTURE)
        waitUntilAtLeastOneExists(hasTestTag("viewer-end"), 10_000)
    }

    @Test fun picturesInAMixedAlbumSayNothingOfItsText() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a"), picture("b", ContentRating.EROTICA), text = "At night")), gate = sfw)
        at("Picture a")
        onNodeWithText("At night").assertDoesNotExist()
    }

    @Test fun aVideoGoesOnWhereItIsWhileTheViewerIsNotDrawn() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a")), post(video("b"))))
        key(Key.DirectionRight)
        waitForClip("b")
        val loads = engine.loaded.size
        drawn = false
        waitForIdle()
        assertEquals("b", playing)
        drawn = true
        waitForIdle()
        at("Clip b")
        assertEquals("b", playing)
        assertEquals(loads, engine.loaded.size)
        drawn = false
        waitForIdle()
        runOnUiThread { player.viewing = null }
        waitForClip(null)
    }

    @Test fun theBarsWaitForADialogOfTheMenu() = runComposeUiTest(420, 844) {
        open("b", listOf(post(video("b"))))
        waitForClip("b")
        onNodeWithTag("viewer-more").performClick()
        waitForIdle()
        onNodeWithText("Save to playlist", substring = true).performClick()
        waitUntilAtLeastOneExists(hasTestTag("save-to-playlist-dialog"), 10_000)
        mainClock.advanceTimeBy(10_000)
        waitForIdle()
        onNodeWithTag("save-to-playlist-dialog").assertExists()
    }

    @Test fun aSlideshowWaitsForAnOpenMenu() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a")).copy(url = "https://h/1"), post(picture("b"))))
        onNodeWithTag("viewer-slideshow").performClick()
        onNodeWithTag("viewer-more").performClick()
        mainClock.advanceTimeBy(PICTURE * 2)
        waitForIdle()
        at("Picture a")
    }

    @Test fun thePictureZoomsWithTheKeys() = runComposeUiTest(420, 844) {
        open("a", listOf(post(picture("a")), post(picture("b"))))
        repeat(4) { key(Key.Equals) }
        onNodeWithTag("media-viewer").performTouchInput { swipeLeft(startX = centerX + 60, endX = centerX - 60) }
        waitForIdle()
        at("Picture a")
        key(Key.Zero)
        onNodeWithTag("media-viewer").performTouchInput { swipeLeft() }
        waitForIdle()
        at("Picture b")
    }

    @Test fun aWideWindowTurnsWithButtons() = runComposeUiTest(1280, 800) {
        open("a", listOf(post(picture("a")), post(picture("b"))), compact = false)
        onNodeWithTag("viewer-previous").assertDoesNotExist()
        onNodeWithTag("viewer-next").performClick()
        waitForIdle()
        at("Picture b")
        onNodeWithTag("viewer-previous").performClick()
        waitForIdle()
        at("Picture a")
    }
}
