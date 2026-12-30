package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toDownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepState
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MINUTE = 60_000L

/** docs/player.md, "Audio page": what only sounds has its cover, transport and tools on one side and the panel beside it or in a sheet. */
@OptIn(ExperimentalTestApi::class)
class AudioPlayerTest : UiTest() {
    private lateinit var ui: PlayerUi
    private lateinit var graph: TestGraph
    private lateinit var notices: Notices
    private var systemBack: () -> Unit = {}

    private fun item(id: String, type: ContentType = ContentType.PODCAST) = PlayItem(RSS_SOURCE, id, type, "Title $id", "https://x/$id.mp3", creatorName = "Dockside Radio", durationSeconds = 2_880)

    private val engine get() = ui.platform.engine as FakeEngine

    /** The player open on an item of [type], at 10 of its 48 minutes, with [queued] after it, in the room [page] gives it. */
    private fun ComposeUiTest.audio(type: ContentType = ContentType.PODCAST, queued: Int = 0, desktop: Boolean = true, together: WatchControls = WatchControls.None, fontScale: Float = 1f, page: () -> Modifier = { Modifier }) {
        graph = testGraph()
        val playing = item("now", type)
        runBlocking {
            if (type == ContentType.MUSIC) graph.prefs.set(AudioOnlyPref, true)
            if (queued > 0) {
                graph.queueRepository.enqueue(playing)
                repeat(queued) { graph.queueRepository.enqueue(item("q$it")) }
                graph.queueRepository.advanceQueue()
            }
        }
        setContent {
            PlayerTestHost(graph, desktop = desktop) { player ->
                ui = player
                notices = LocalNotices.current
                val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
                val input = remember { DirectNavigationEventInput() }
                DisposableEffect(dispatcher) {
                    dispatcher?.addInput(input)
                    onDispose { dispatcher?.removeInput(input) }
                }
                systemBack = { input.backCompleted() }
                DisposableEffect(Unit) {
                    ui.controller.open(playing)
                    ui.expanded = true
                    onDispose {}
                }
                BackHandler(enabled = true) { ui.expanded = false }
                CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) { Box(page()) { ExpandedPlayer(ui, titleBar = false, together = together) } }
            }
        }
        waitForIdle()
        engine.state.update { it.copy(positionMillis = 10 * MINUTE, durationMillis = 48 * MINUTE) }
        waitForIdle()
    }

    private fun ComposeUiTest.press(label: String) {
        onNodeWithContentDescription(label).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.option(text: String) {
        // why: a menu may be a sheet with this row under the window's end, where a test cannot press it
        onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
    }

    private fun ComposeUiTest.queueRow(id: String) = onNodeWithContentDescription("Title $id", substring = true)

    private fun upNext() = runBlocking { graph.queueRepository.queue().first() }.map { it.itemId }.drop(1)

    @Test fun onAWideWindowThePanelIsBesideThePlayer() = runComposeUiTest(1280, 800) {
        audio(queued = 2)
        onNodeWithTag("audio-cover").assertExists()
        onNodeWithTag("audio-sheet").assertDoesNotExist()
        val panel = onNodeWithTag("player-panel").getUnclippedBoundsInRoot()
        assertTrue(panel.left >= onNodeWithTag("audio-transport").getUnclippedBoundsInRoot().right)
        queueRow("q0").assertExists()
        assertEquals(3, onAllNodesWithTag("queue-cover", useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test fun onACompactWindowTheSheetPeeksWithWhatIsNextAndBackClosesItBeforeThePlayer() = runComposeUiTest(390, 844) {
        audio(queued = 2)
        onNodeWithText("Next in queue").assertExists()
        onNodeWithText("Title q0").assertExists()
        onNodeWithTag("player-panel").assertDoesNotExist()
        onNodeWithTag("audio-next").performClick()
        waitForIdle()
        onNodeWithTag("player-panel").assertExists()
        queueRow("q1").assertExists()
        runOnIdle { systemBack() }
        waitForIdle()
        onNodeWithTag("player-panel").assertDoesNotExist()
        assertTrue(ui.expanded, "the first Back closes the sheet and leaves the player open")
        runOnIdle { systemBack() }
        waitForIdle()
        assertFalse(ui.expanded)
    }

    @Test fun escapeClosesTheSheetBeforeThePlayer() = runComposeUiTest(390, 844) {
        audio(queued = 1)
        onNodeWithTag("audio-next").performClick()
        waitForIdle()
        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("player-panel").assertDoesNotExist()
        assertTrue(ui.expanded)
        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertFalse(ui.expanded)
    }

    @Test fun withNothingNextTheSheetSaysSoAndStillOpens() = runComposeUiTest(390, 844) {
        audio()
        onNodeWithText("The queue is empty", substring = true).assertExists()
        onNodeWithTag("audio-next").performClick()
        waitForIdle()
        onNodeWithTag("audio-tab-about").assertExists()
    }

    @Test fun speechSkipsTenSecondsAndHasPreviousAndNextInItsMenu() = runComposeUiTest(1280, 800) {
        audio(queued = 2)
        press("Back 10 s")
        press("Forward 10 s")
        assertEquals(listOf(10 * MINUTE - 10_000, 10 * MINUTE), engine.seeks.takeLast(2))
        press("More options")
        option("Next")
        assertEquals("q0", ui.controller.nowPlaying.value?.item?.itemId)
    }

    @Test fun musicHasPreviousAndNextInItsTransport() = runComposeUiTest(1280, 800) {
        audio(ContentType.MUSIC, queued = 2)
        onNodeWithContentDescription("Back 10 s").assertDoesNotExist()
        press("Next")
        assertEquals("q0", ui.controller.nowPlaying.value?.item?.itemId)
    }

    @Test fun shuffleReordersWhatIsUpNextWithUndo() = runComposeUiTest(1280, 800) {
        audio(queued = 12)
        val before = upNext()
        press("Shuffle what is up next")
        assertNotEquals(before, upNext())
        assertEquals(before.toSet(), upNext().toSet())
        runOnIdle { notices.host.currentSnackbarData?.performAction() }
        waitForIdle()
        assertEquals(before, upNext())
    }

    @Test fun aSecondShufflesUndoTakesThePlaceOfTheFirst() = runComposeUiTest(1280, 800) {
        audio(queued = 12)
        press("Shuffle what is up next")
        val once = upNext()
        press("Shuffle what is up next")
        runOnIdle { notices.host.currentSnackbarData?.performAction() }
        waitForIdle()
        assertEquals(once, upNext())
        runOnIdle { assertNull(notices.host.currentSnackbarData, "no Undo of the first shuffle waits behind it") }
    }

    @Test fun theRowPlayingCountsDown() = runComposeUiTest(1280, 800) {
        audio(queued = 1)
        queueRow("now").assert(hasContentDescription("38:00 left", substring = true))
        queueRow("q0").assert(!hasContentDescription(" left", substring = true))
        engine.state.update { it.copy(positionMillis = 11 * MINUTE) }
        waitForIdle()
        queueRow("now").assert(hasContentDescription("37:00 left", substring = true))
    }

    @Test fun theSheetOpensAgainOnTheTabItWasLeftOn() = runComposeUiTest(390, 844) {
        audio(queued = 1)
        onNodeWithTag("audio-next").performClick()
        waitForIdle()
        onNodeWithTag("audio-tab-about").performClick().assertIsSelected()
        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNodeWithTag("player-panel").assertDoesNotExist()
        onNodeWithTag("audio-next").performClick()
        waitForIdle()
        onNodeWithTag("audio-tab-about").assertIsSelected()
    }

    @Test fun aLivePageHasItsChipAndNoSkipsOrBookmark() = runComposeUiTest(1280, 800) {
        audio()
        engine.state.update { it.copy(live = true, durationMillis = null) }
        waitForIdle()
        onNode(hasText("Live") and hasClickAction()).assertExists()
        listOf("Back 10 s", "Forward 10 s").forEach { onNodeWithContentDescription(it).assertDoesNotExist() }
        listOf("audio-bookmark", "audio-time-end").forEach { onNodeWithTag(it).assertDoesNotExist() }
        onNodeWithTag("audio-transport").assertExists()
    }

    @Test fun shuffleNeedsTwoItemsUpNext() = runComposeUiTest(1280, 800) {
        audio(queued = 1)
        onNodeWithContentDescription("Shuffle what is up next").assertIsNotEnabled()
        runBlocking { graph.queueRepository.enqueue(item("later")) }
        waitForIdle()
        onNodeWithContentDescription("Shuffle what is up next").assertIsEnabled()
    }

    @Test fun theSleepTimerIsSetFromTheTransportAndHasAChipWhileItRuns() = runComposeUiTest(1280, 800) {
        audio()
        onNodeWithTag("audio-sleep").assertDoesNotExist()
        press("Sleep timer")
        option("End of current item")
        assertNotEquals(SleepState.Off, ui.controller.sleepTimer.state.value)
        onNodeWithTag("audio-sleep").assertExists()
    }

    @Test fun theSpeedChipOpensTheSpeeds() = runComposeUiTest(390, 844) {
        audio(desktop = false)
        onNodeWithTag("audio-speed").performScrollTo().performClick()
        waitForIdle()
        option("1.5×")
        assertEquals(1.5f, engine.state.value.speed)
    }

    @Test fun theChipsToggleSilenceAndRepeatAndSaveABookmark() = runComposeUiTest(1280, 800) {
        audio(ContentType.MUSIC)
        fun chip(text: String) = onNode(hasText(text) and hasClickAction() and hasAnyAncestor(hasTestTag("audio-chips")))
        chip("Skip silence").assertIsNotSelected().performClick()
        waitForIdle()
        chip("Skip silence").assertIsSelected()
        assertTrue(engine.silenceSkipped)
        chip("Repeat").assertIsNotSelected().performClick()
        waitForIdle()
        chip("Repeat").assertIsSelected()
        chip("Bookmark").performClick()
        waitForIdle()
        onNodeWithText("Save").performClick()
        waitForIdle()
        onNodeWithTag("audio-tab-bookmarks").assertExists()
    }

    @Test fun theVolumeIsAChipOnAWideWindowAndAnOptionOnAPhone() = runComposeUiTest(1280, 800) {
        audio()
        onNodeWithTag("audio-volume").performClick()
        waitForIdle()
        press("Mute")
        assertTrue(ui.controller.controls.value?.muted == true)
        onNodeWithTag("audio-volume").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Muted")).assert(!hasContentDescription("Unmute"))
    }

    @Test fun thePlaybackOptionsAreInTheMenu() = runComposeUiTest(390, 844) {
        audio(desktop = false)
        onNodeWithTag("audio-volume").assertDoesNotExist()
        press("More options")
        option("Playback options")
        listOf("Speed", "Sleep timer", "Volume", "Volume boost", "A–B loop", "Skip silence", "Normalize volume", "Stats").forEach { onNode(hasText(it) and !hasAnyAncestor(hasTestTag("audio-chips"))).assertExists(it) }
    }

    @Test fun aSessionToListenTogetherStartsFromTheMenuAtThePosition() = runComposeUiTest(1280, 800) {
        var started: Pair<String, Long>? = null
        audio(ContentType.MUSIC, together = WatchControls(null, {}) { item, position, _ -> started = item.itemId to position })
        press("More options")
        option("Watch together")
        assertEquals("now" to 10 * MINUTE, started)
    }

    @Test fun theTimeLeftSwapsWithTheLength() = runComposeUiTest(1280, 800) {
        audio()
        onNodeWithTag("audio-position").assertExists()
        onNodeWithText("-38:00").performClick()
        waitForIdle()
        onNodeWithText("48:00", substring = true).assertExists()
        onNodeWithText("-38:00").assertDoesNotExist()
        assertNotEquals(null, onNodeWithTag("audio-time-end").fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription))
    }

    private fun ComposeUiTest.showLength() {
        onNodeWithTag("audio-time-end").performScrollTo().performClick()
        waitForIdle()
    }

    @Test fun theLengthSaysWhenTheItemEnds() = runComposeUiTest(390, 844) {
        audio(desktop = false)
        showLength()
        onNodeWithTag("audio-time-end").assertTextContains("48:00 · Ends at", substring = true)
    }

    @Test fun inLargeTextTheEndLeavesTheLengthItsRoom() = runComposeUiTest(320, 640) {
        audio(desktop = false, fontScale = 2f)
        showLength()
        onNodeWithTag("audio-time-end").assertTextEquals("48:00")
    }

    @Test fun aFailedDownloadIsTriedAgainFromTheMenu() = runComposeUiTest(1280, 800) {
        audio()
        suspend fun row() = graph.db.downloads().get(RSS_SOURCE, "now")
        runBlocking { graph.db.downloads().upsert(item("now").toDownloadEntry(DownloadKind.MANUAL, audioOnly = false, height = null, nowMillis = 1).copy(status = DownloadStatus.FAILED, error = "HTTP 503")) }
        waitForIdle()
        press("More options")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Download") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        option("Download")
        waitUntil(timeoutMillis = 5_000) { runBlocking { row() }?.error == null }
    }

    private fun ComposeUiTest.failedDownload(type: ContentType, audioOnly: Boolean) {
        audio(type)
        runOnIdle { ui.controller.setAudioOnly(true, remember = false) }
        runBlocking { graph.db.downloads().upsert(item("now", type).toDownloadEntry(DownloadKind.MANUAL, audioOnly = audioOnly, height = null, nowMillis = 1).copy(status = DownloadStatus.FAILED, error = "HTTP 503")) }
        waitForIdle()
        press("More options")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Download") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aFailedDownloadOfASongWithAPictureIsAlsoTriedInTheOtherFormat() = listOf(true to "Download video", false to "Download audio only").forEach { (audioOnly, other) ->
        runComposeUiTest(1280, 800) {
            failedDownload(ContentType.MUSIC, audioOnly)
            option(other)
            waitUntil(timeoutMillis = 5_000) { runBlocking { graph.db.downloads().get(RSS_SOURCE, "now") }?.audioOnly == !audioOnly }
        }
    }

    @Test fun aFailedDownloadOfSoundAloneHasNoOtherFormat() = runComposeUiTest(1280, 800) {
        failedDownload(ContentType.PODCAST, audioOnly = false)
        onNode(hasText("Download audio only") and hasClickAction()).assertDoesNotExist()
        onNode(hasText("Download video") and hasClickAction()).assertDoesNotExist()
    }

    @Test fun theKeysStillWorkOnceTheVideoTookThePagesPlace() = runComposeUiTest(1280, 800) {
        audio(ContentType.MUSIC)
        onNodeWithContentDescription("More options").requestFocus()
        press("More options")
        option("Play video")
        onNodeWithTag("audio-transport").assertDoesNotExist()
        onNodeWithTag("player-video").assertExists()
        onNode(isFocused()).performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertFalse(ui.expanded)
    }

    @Test fun swipingTheCoverDownCollapsesThePlayer() = runComposeUiTest(390, 844) {
        audio(desktop = false)
        onNodeWithTag("audio-cover").performTouchInput { swipeDown() }
        waitForIdle()
        assertFalse(ui.expanded)
    }

    @Test fun onAShortWindowTheCoverScrollsThePageAndCollapsesItOnlyFromTheTop() = runComposeUiTest(390, 640) {
        audio(desktop = false, fontScale = 2f)
        val cover = onNodeWithTag("audio-cover").fetchSemanticsNode().boundsInRoot
        fun top() = onNodeWithTag("audio-transport").getUnclippedBoundsInRoot().top
        val before = top()
        fun drag(from: Float, to: Float) {
            onRoot().performTouchInput { swipe(Offset(cover.center.x, from), Offset(cover.center.x, to), durationMillis = 400) }
            waitForIdle()
        }
        drag(cover.bottom - 10f, cover.top + 10f)
        assertTrue(top() < before, "an upward swipe scrolls to the controls")
        drag(cover.top + 5f, cover.top + 45f)
        assertTrue(ui.expanded, "a downward one scrolls back and leaves the player open")
        repeat(3) { if (top() < before) drag(cover.top + 5f, cover.bottom) }
        assertEquals(before, top())
        assertTrue(ui.expanded)
        drag(cover.top + 10f, cover.bottom - 10f)
        assertFalse(ui.expanded, "from the top it collapses")
    }

    @Test fun aSwipeStillCollapsesAScrolledPageTurnedLow() = runComposeUiTest(800, 800) {
        var size by mutableStateOf(DpSize(390.dp, 640.dp))
        audio(desktop = false, fontScale = 2f, page = { Modifier.size(size) })
        val before = onNodeWithTag("audio-transport").getUnclippedBoundsInRoot().top
        onNodeWithTag("audio-cover").performTouchInput { swipeUp(durationMillis = 400) }
        waitForIdle()
        val after = onNodeWithTag("audio-transport").getUnclippedBoundsInRoot().top
        assertTrue(after < before, "the page did not scroll: the transport is at $after, from $before, the cover at ${onNodeWithTag("audio-cover").getUnclippedBoundsInRoot()}")
        size = DpSize(800.dp, 390.dp)
        waitForIdle()
        val cover = onNodeWithTag("audio-cover")
        assertTrue(cover.getUnclippedBoundsInRoot().right <= onNodeWithTag("audio-transport").getUnclippedBoundsInRoot().left, "the cover is beside the controls")
        cover.performTouchInput { swipeDown() }
        waitForIdle()
        assertFalse(ui.expanded)
    }

    @Test fun aFailureTakesThePlaceOfTheControls() = runComposeUiTest(1280, 800) {
        audio()
        engine.state.update { it.copy(started = true, error = "HTTP 403") }
        waitForIdle()
        onNodeWithTag("audio-transport").assertDoesNotExist()
        onNode(hasText("Retry", substring = true) and hasClickAction()).assertExists()
        onNodeWithTag("audio-cover").assertExists()
    }

    @Test fun aLowWindowHasTheCoverBesideTheControls() = runComposeUiTest(844, 390) {
        audio(desktop = false)
        val cover = onNodeWithTag("audio-cover").getUnclippedBoundsInRoot()
        assertTrue(cover.right <= onNodeWithTag("audio-transport").getUnclippedBoundsInRoot().left)
        assertTrue(abs((cover.width - cover.height).value) < 1f, "the cover stays square")
    }

    @Test fun everyControlOfTheTransportIsATouchTargetOfItsOwn() = runComposeUiTest(320, 640) {
        audio(desktop = false)
        val controls = listOf("Shuffle what is up next", "Back 10 s", if (engine.state.value.playing) "Pause" else "Play", "Forward 10 s", "Sleep timer").map {
            onNodeWithContentDescription(it).performScrollTo().fetchSemanticsNode()
        }
        // why: the touch bounds are widened to 48 dp whatever a control measures, so the room it takes is what tells
        controls.map { it.layoutInfo }.forEach { assertTrue(it.width >= 48 * density.density && it.height >= 48 * density.density, "${it.width} x ${it.height}") }
        val bounds = controls.map { it.touchBoundsInRoot }
        val _ = bounds.zipWithNext { a, b -> assertTrue(a.right <= b.left, "$a runs into $b") }
    }
}
