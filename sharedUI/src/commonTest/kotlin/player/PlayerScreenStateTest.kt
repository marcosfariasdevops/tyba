package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerNotice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Screenshots
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VideoDim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowMode
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerScreenStateTest {
    private val threads = TestThreads()

    @AfterTest fun closeThreads() = threads.close()

    private class Window : WindowMode {
        override val fullscreen = MutableStateFlow(false)
        override fun setFullscreen(on: Boolean) {
            fullscreen.value = on
        }
        override val inPictureInPicture: StateFlow<Boolean> = MutableStateFlow(false)
        override fun enterPictureInPicture() {}
    }

    private class SystemLevels : Levels {
        var screen = 0.5f
        var volume = 0.2f
        var wroteSystem: Boolean? = null
        override val offersSystem = true
        override fun brightness(system: Boolean) = screen
        override fun setBrightness(level: Float, system: Boolean) {
            screen = level
            wroteSystem = system
        }
        override fun systemVolume() = volume
        override fun setSystemVolume(level: Float) {
            volume = level
        }
    }

    private class Platform(shot: String?, override val levels: Levels = VideoDim()) : PlayerPlatform {
        override val engine = FakeEngine()

        @Composable override fun VideoSurface(modifier: Modifier) {}
        override val windowMode = Window()
        override val screenshots = Screenshots { shot }
    }

    private class Screen(val graph: TestGraph, val s: PlayerScreenState, val platform: Platform, val controller: PlayerController) {
        var collapsed = 0
        val engine get() = platform.engine
        val fullscreen get() = platform.windowMode.fullscreen.value
    }

    private fun TestScope.screen(graph: TestGraph = testGraph(), shot: String? = null, levels: Levels = VideoDim()): Screen {
        val platform = Platform(shot, levels)
        val controller = PlayerController(graph, platform.engine, CoroutineScope(UnconfinedTestDispatcher()))
        val ui = PlayerUi(graph.watchTogether, controller, platform, DownloadManager(graph, FakeDownloadHost(manifestsOn = true)))
        lateinit var screen: Screen
        val s = PlayerScreenState(ui, backgroundScope, { screen.collapsed++ }, { graph.watchTogether.session.value }, { item, at, note -> graph.bookmarkRepository.add(item, at, note) }, now = { testScheduler.currentTime })
        screen = Screen(graph, s, platform, controller)
        return screen
    }

    private fun rss(id: String, type: ContentType = ContentType.VIDEO) = PlayItem(RSS_SOURCE, id, type, "T$id", "https://x/$id.mp4")

    private suspend fun until(check: () -> Boolean) = threads.run { withTimeout(5_000) { while (!check()) delay(10) } }

    private val sponsor = Segment(10.0, 20.0, SegmentCategory.SPONSOR)

    @Test fun aSystemVolumeDragMovesTheSystemAndKeepsThePlayerFull() = runTest {
        val levels = SystemLevels()
        val t = screen(levels = levels)
        t.engine.setVolume(0.4f)
        t.s.dragVolume(0.3f, system = true)
        assertEquals(0.5f, levels.volume, 0.001f)
        assertEquals(0.5f, t.s.dragVolume!!, 0.001f)
        assertEquals(1f, t.engine.state.value.volume)
        t.s.endLevelDrag()
        assertNull(t.s.dragVolume)
    }

    @Test fun anAppOnlyVolumeDragMovesThePlayer() = runTest {
        val levels = SystemLevels()
        val t = screen(levels = levels)
        t.engine.setVolume(0.4f)
        t.s.dragVolume(0.3f, system = false)
        assertEquals(0.7f, t.engine.state.value.volume, 0.001f)
        assertEquals(0.2f, levels.volume)
    }

    @Test fun aBrightnessDragStartsFromTheScreenAndAddsUp() = runTest {
        val levels = SystemLevels()
        val t = screen(levels = levels)
        t.s.dragBrightness(0.25f, system = true)
        t.s.dragBrightness(0.1f, system = true)
        assertEquals(0.85f, levels.screen, 0.001f)
        assertEquals(true, levels.wroteSystem)
        assertEquals(0.85f, t.s.dragBrightness!!, 0.001f)
        t.s.endLevelDrag()
        assertNull(t.s.dragBrightness)
    }

    @Test fun escapeInFullscreenLeavesFullscreenFirstThenCollapses() = runTest {
        val t = screen()
        t.platform.windowMode.setFullscreen(true)
        t.s.collapse()
        assertFalse(t.fullscreen)
        assertEquals(0, t.collapsed)
        t.s.collapse()
        assertEquals(1, t.collapsed)
    }

    @Test fun aBookmarkIsTakenAtThePressAndSaved() = runTest {
        val t = screen()
        t.s.addBookmark()
        assertNull(t.s.bookmarkAt, "nothing plays")
        val item = rss("a")
        t.controller.play(item)
        t.engine.seekTo(42_000)
        t.s.addBookmark()
        assertEquals(42_000L, t.s.bookmarkAt)
        t.engine.seekTo(50_000)
        val saved = async { t.s.snacks.first() }
        runCurrent()
        t.s.saveBookmark(item, 42_000L, "note")
        t.s.dismissBookmark()
        assertEquals(42_000L, assertIs<PlayerSnack.BookmarkSaved>(threads.run { withTimeout(5_000) { saved.await() } }).atMillis)
        assertNull(t.s.bookmarkAt)
        assertEquals(listOf(42_000L to "note"), t.graph.bookmarkRepository.of(item).first().map { it.positionMillis to it.note })
    }

    @Test fun noBookmarkOnLiveOrOnError() = runTest {
        val t = screen()
        t.controller.play(rss("l", ContentType.LIVE))
        assertTrue(t.controller.nowPlaying.value!!.live)
        t.s.addBookmark()
        assertNull(t.s.bookmarkAt)
        t.controller.play(PlayItem("missing.ext", "x", ContentType.VIDEO, "X", "https://e/x"))
        assertNotNull(t.controller.nowPlaying.value!!.error)
        t.s.addBookmark()
        assertNull(t.s.bookmarkAt)
    }

    @Test fun noBookmarkWhileLoading() = runTest {
        val gate = CompletableDeferred<Unit>()
        // why: the chapters fetch holds the load open until the gate opens, and then fails without touching the network
        val http = HttpClient().apply {
            plugin(HttpSend).intercept {
                gate.await()
                throw IOException("offline")
            }
        }
        val db = testDatabase()
        val graph = testGraph(http = http, db = db)
        db.subscriptions().upsert(Subscription(RSS_SOURCE, "c", "C"))
        db.feed().upsertAll(listOf(FeedItem(RSS_SOURCE, "p", "c", "C", ContentType.VIDEO, "Tp", "https://x/p.mp4", chaptersUrl = "https://x/ch.json")))
        val t = screen(graph)
        t.controller.open(rss("p"))
        until { t.controller.nowPlaying.value?.loading == true }
        t.s.addBookmark()
        assertNull(t.s.bookmarkAt)
        gate.complete(Unit)
        until { t.controller.nowPlaying.value?.loading == false }
        t.s.addBookmark()
        assertNotNull(t.s.bookmarkAt)
    }

    @Test fun anAskedSkipOffersAcceptAndASkipOffersUndo() = runTest {
        val t = screen()
        assertIs<PlayerSnack.AskSkip>(t.s.snackFor(PlayerNotice.AskSkip(sponsor))).accept()
        assertEquals(20_000L, t.engine.seeks.last())
        assertIs<PlayerSnack.Skipped>(t.s.snackFor(PlayerNotice.Skipped(sponsor))).undo()
        assertEquals(10_000L, t.engine.seeks.last())
    }

    @Test fun aFailureShowsOnlyWhenTheScreenDoesNotAlready() = runTest {
        val t = screen()
        assertIs<PlayerSnack.Failed>(t.s.snackFor(PlayerNotice.Failed("boom")))
        t.controller.play(PlayItem("missing.ext", "x", ContentType.VIDEO, "X", "https://e/x"))
        val shown = t.controller.nowPlaying.value!!.error!!
        assertNull(t.s.snackFor(PlayerNotice.Failed(shown)))
        assertIs<PlayerSnack.Failed>(t.s.snackFor(PlayerNotice.Failed("other")))
    }

    @Test fun anEntryThatWasNotFoundIsLookedForAgainForTheSameItemOnly() = runTest {
        val t = screen()
        t.controller.play(rss("a"))
        t.controller.play(rss("b"))
        val stale = assertIs<PlayerSnack.EntryFailed>(t.s.snackFor(PlayerNotice.EntryFailed(forward = false)))
        t.controller.play(rss("c"))
        stale.retry()
        runCurrent()
        assertEquals("c", t.controller.nowPlaying.value?.item?.itemId)
        t.engine.seekTo(8_000)
        assertIs<PlayerSnack.EntryFailed>(t.s.snackFor(PlayerNotice.EntryFailed(forward = false))).retry()
        until { t.controller.nowPlaying.value?.item?.itemId == "b" }
    }

    @Test fun aKeyTheControllerHandlesNeverReachesTheLocalActions() = runTest {
        val t = screen()
        t.controller.play(rss("a"))
        val playing = t.engine.state.value.playing
        for (a in listOf(PlayerAction.TogglePlay, PlayerAction.SeekBy(5_000), PlayerAction.ToggleMute, PlayerAction.ToggleSubtitles)) t.s.perform(a)
        assertEquals(!playing, t.engine.state.value.playing)
        assertEquals(listOf(5_000L), t.engine.seeks.filter { it == 5_000L })
        assertFalse(t.s.theater)
        assertFalse(t.s.showStats)
        assertFalse(t.fullscreen)
        assertNull(t.s.bookmarkAt)
    }

    @Test fun theWindowAndViewKeysActLocally() = runTest {
        val t = screen()
        t.controller.play(rss("a"))
        t.engine.seekTo(7_000)
        t.s.perform(PlayerAction.ToggleTheater)
        t.s.perform(PlayerAction.ToggleStats)
        t.s.perform(PlayerAction.ToggleFullscreen)
        t.s.perform(PlayerAction.AddBookmark)
        assertTrue(t.s.theater)
        assertTrue(t.s.showStats)
        assertTrue(t.fullscreen)
        assertEquals(7_000L, t.s.bookmarkAt)
    }

    @Test fun aScreenshotReportsWhereItWent() = runTest {
        val t = screen(shot = "/tmp/frame.png")
        val snack = async { t.s.snacks.first() }
        runCurrent()
        t.s.shoot()
        runCurrent()
        assertEquals("/tmp/frame.png", assertIs<PlayerSnack.Screenshot>(snack.await()).where)
    }

    @Test fun doubleTapsOnOneSideAddUpAndTheOtherSideStartsOver() = runTest {
        val t = screen()
        t.s.pointer(touch = true)
        t.s.doubleTap(forward = true, seekGesture = true)
        t.s.doubleTap(forward = true, seekGesture = true)
        assertEquals(20_000L, t.s.seekBadge)
        t.s.doubleTap(forward = false, seekGesture = true)
        assertEquals(-10_000L, t.s.seekBadge)
        advanceTimeBy(801)
        assertNull(t.s.seekBadge)
        t.s.doubleTap(forward = true, seekGesture = false)
        assertNull(t.s.seekBadge)
        assertFalse(t.fullscreen)
    }

    @Test fun aClickFlashesTheBadgeForHalfASecond() = runTest {
        val t = screen()
        t.controller.play(rss("a"))
        t.s.pointer(touch = false)
        t.s.tap()
        assertEquals(false, t.s.flash, "playing, so the click pauses")
        advanceTimeBy(501)
        assertNull(t.s.flash)
    }

    @Test fun theControlsHideWhilePlayingUnlessADialogIsOpen() = runTest {
        val t = screen()
        t.s.syncAutoHide(playing = true)
        advanceTimeBy(2_999)
        assertTrue(t.s.controlsShown)
        advanceTimeBy(2)
        assertFalse(t.s.controlsShown)
        t.s.poke()
        assertTrue(t.s.controlsShown)
        t.s.translating = true
        t.s.syncAutoHide(playing = true)
        advanceTimeBy(10_000)
        assertTrue(t.s.controlsShown)
    }

    @Test fun aPressOnTheTimeSwapsItAndBack() = runTest {
        val t = screen()
        assertFalse(t.s.timeSwapped)
        t.s.swapTime()
        assertTrue(t.s.timeSwapped)
        t.s.swapTime()
        assertFalse(t.s.timeSwapped)
    }

    @Test fun thePanelButtonBringsBackAListAndLeavingTheaterClosesOnlyLists() = runTest {
        val t = screen()
        t.s.toggleTheater()
        t.s.openDrawer(PlayerDrawerTab.CHAPTERS)
        t.s.openDrawer(PlayerDrawerTab.OPTIONS)
        assertEquals(PlayerDrawerTab.CHAPTERS, t.s.lastDrawerTab)
        t.s.toggleTheater()
        assertEquals(PlayerDrawerTab.OPTIONS, t.s.drawerTab)
        t.s.toggleTheater()
        t.s.openDrawer(PlayerDrawerTab.QUEUE)
        t.s.toggleTheater()
        assertNull(t.s.drawerTab)
    }

    @Test fun openDrawerKeepsControlsShownWhilePlayingAndCollapseClosesItFirst() = runTest {
        val t = screen()
        t.platform.windowMode.setFullscreen(true)
        t.s.openDrawer(PlayerDrawerTab.CHAPTERS)
        t.s.syncAutoHide(playing = true)
        advanceTimeBy(10_000)
        assertTrue(t.s.controlsShown)
        assertEquals(PlayerDrawerTab.CHAPTERS, t.s.drawerTab)

        t.s.collapse()
        assertNull(t.s.drawerTab)
        assertTrue(t.fullscreen)
        assertEquals(0, t.collapsed)

        t.s.collapse()
        assertFalse(t.fullscreen)
        assertEquals(0, t.collapsed)

        t.s.collapse()
        assertEquals(1, t.collapsed)
    }

    @Test fun lockControlsIgnoresPlaybackTapAndUnlocksOnCollapse() = runTest {
        val t = screen()
        t.controller.play(rss("a"))
        t.s.lockControls()
        assertTrue(t.s.controlsLocked)

        val playingBefore = t.engine.state.value.playing
        t.s.pointer(touch = false)
        t.s.tap()
        assertEquals(playingBefore, t.engine.state.value.playing)
        assertNull(t.s.flash)

        t.s.pointer(touch = true)
        t.s.doubleTap(forward = true, seekGesture = true)
        assertNull(t.s.seekBadge)

        t.s.collapse()
        assertFalse(t.s.controlsLocked)
        assertEquals(0, t.collapsed)
    }

    @Test fun leavingTheVideoLeavesItsLockAndDrawerBehind() = runTest {
        val t = screen()
        t.controller.play(rss("a"))
        t.s.lockControls()
        t.s.leaveVideo()
        assertFalse(t.s.controlsLocked)
        t.s.openDrawer(PlayerDrawerTab.CHAPTERS)
        t.s.leaveVideo()
        assertNull(t.s.drawerTab)
        t.s.collapse()
        assertEquals(1, t.collapsed, "the first press collapses")
    }

    @Test fun holdSpeedBoostsTemporarilyAndRestoresPreviousSpeed() = runTest {
        val t = screen()
        t.controller.play(rss("a"))
        t.controller.setSpeed(1.25f)
        t.engine.play()

        t.s.startHoldSpeed(enabled = true)
        assertTrue(t.s.holdSpeedActive)
        assertEquals(2f, t.s.holdSpeedTarget)
        assertEquals(2f, t.engine.state.value.speed)

        t.s.endHoldSpeed()
        assertFalse(t.s.holdSpeedActive)
        assertEquals(1.25f, t.engine.state.value.speed)

        // When already >= 2x, hold jumps to 3x and restores
        t.controller.setSpeed(2f)
        t.s.startHoldSpeed(enabled = true)
        assertEquals(3f, t.s.holdSpeedTarget)
        assertEquals(3f, t.engine.state.value.speed)
        t.s.endHoldSpeed()
        assertEquals(2f, t.engine.state.value.speed)

        // Ignored when disabled
        t.s.startHoldSpeed(enabled = false)
        assertFalse(t.s.holdSpeedActive)
    }

    @Test fun hudFeedbackClearsAfterTimeout() = runTest {
        val t = screen()
        t.s.showFeedback("Fill")
        assertEquals("Fill", t.s.hudFeedback)
        advanceTimeBy(1201)
        assertNull(t.s.hudFeedback)
    }
}
