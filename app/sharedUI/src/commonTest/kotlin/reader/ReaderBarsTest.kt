package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeRight
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Page
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.Pages
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.FirstPageAlonePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.OpenedChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionWalk
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WalkUnfinishedException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalWindowControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.setAndShow
import io.gitlab.marcosfariasdev.tyba.sharedui.testAppModule
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val SRC = "bar.ext"
private const val PAGES = 24

private fun entry(number: Int) = EntryRef("w", "The Lighthouse Ledger", "v3", 3, number.toDouble())

/**
 * [real], with one volume of three chapters of [pages] pages each, after [before] pages of ten chapters; while [failing], the list of chapters cannot
 * be had. With [longBefore] the lookup of the previous chapter stops at the opening's pages, and [wentOn] counts how often it was told to go on. */
private class OneVolume(real: SeriesRepository, private val pages: Int, private val before: Int) : SeriesRepository by real {
    var failing = false
    var longBefore = false
    var wentOn = 0

    /** What the lookup of the previous chapter waits for when it is told to go on; while [lost], it then fails. */
    var held: CompletableDeferred<Unit>? = null
    var lost = false
    private val chapters = listOf("The storm glass", "The keeper’s first night", "Ninety-two stairs").mapIndexed { i, title -> Item("c${10 + i}", ContentType.COMIC, title, "https://bar.test/${10 + i}", entry = entry(10 + i)) }

    override suspend fun openChapter(source: String, itemId: String, onProgress: (done: Long, total: Long) -> Unit): OpenedChapter = OpenedChapter(Pages(List(pages) { PageImage("file:///absent-$it.png", 1000, 1500) }))
    override suspend fun info(source: String, seriesId: String): SeriesInfo = SeriesInfo(source, Series("w", "The Lighthouse Ledger", "", type = ContentType.COMIC, sections = listOf(Section("v3", "Volume 3", 3))), followed = false)
    override suspend fun cachedSectionEntries(source: String, seriesId: String, sectionId: String, series: Series?): Page<Item>? = null
    override suspend fun sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String?, series: Series?): Page<Item> = if (failing) error("offline") else page(cursor?.toInt() ?: 0)
    override fun walk(source: String, ref: EntryRef, items: List<Item>, cursor: String?): SectionWalk = SectionWalk(this, source, ref, items, cursor)
    override suspend fun readerNext(source: String, ref: EntryRef, currentId: String, skipRead: Boolean, further: Boolean): Item = chapters.last()
    override suspend fun readerPrevious(source: String, ref: EntryRef, currentId: String, further: Boolean): Item {
        if (further) {
            wentOn++
            held?.await()
            if (lost) error("offline")
        } else if (longBefore) {
            throw WalkUnfinishedException()
        }
        return chapters.first()
    }

    private fun page(at: Int): Page<Item> = when {
        // why: a source may give a chapter any id, also the name of the row for the pages not loaded, which comes right after this one
        at < before -> Page(List(10) { chapter(if (at == 19 && it == 9) "rest" else "e$at-$it", "Early", -1000 + at * 10 + it) }, "${at + 1}")

        at == before && before > 0 -> Page(chapters, "${at + 1}")

        at == before -> Page(chapters)

        else -> Page(List(30) { chapter("l$it", "Late", 20 + it) })
    }

    private fun chapter(id: String, title: String, number: Int) = Item(id, ContentType.COMIC, title, "https://bar.test/$id", entry = entry(number))
}

/** A desktop window that counts the drags its bar lets through to it. */
private class DraggedWindow : WindowControls {
    var drags = 0
    override val maximized = false
    override fun minimize() = Unit
    override fun toggleMaximize() = Unit
    override fun close() = Unit

    @Composable override fun DragArea(modifier: Modifier, content: @Composable () -> Unit) = Box(modifier.pointerInput(Unit) { detectDragGestures(onDragStart = { drags++ }) { _, _ -> } }) { content() }
}

/** docs/reader.md, "Chrome": the comic reader's bars, its progress and the panel beside the page. */
@OptIn(ExperimentalTestApi::class)
class ReaderBarsTest : UiTest() {
    private lateinit var ui: PlayerUi
    private lateinit var volume: OneVolume
    private val openChapter = PlayItem(SRC, "c11", ContentType.COMIC, "The keeper’s first night", "https://bar.test/11", entry = entry(11))

    private fun ComposeUiTest.open(startPage: Int = 0, mode: ReadingMode = ReadingMode.PAGED_LTR, pages: Int = PAGES, window: WindowControls? = null, graph: TestGraph = testGraph(), before: Int = 0, longBefore: Boolean = false) {
        volume = OneVolume(graph.seriesRepository, pages, before).also { it.longBefore = longBefore }
        // why: the overlay of the tap zones covers the first chapter a device opens
        runBlocking {
            graph.prefs.setAndShow(TapZonesSeenPref, true)
            graph.prefs.setAndShow(ReadingModePref, mode)
            graph.prefs.setAndShow(FirstPageAlonePref, false)
        }
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                ui = player
                val koin = remember { koinApplication { modules(testAppModule(graph, player), module { single<SeriesRepository> { volume } }) } }
                DisposableEffect(koin) { onDispose { koin.close() } }
                CompositionLocalProvider(LocalWindowControls provides window) { KoinIsolatedContext(koin) { ReaderScreen(player, WatchControls(null, {}) { _, _, _ -> }) } }
            }
        }
        runOnIdle {
            ui.readingStartPage = startPage
            ui.reading = openChapter
        }
        waitFor { shows("reader-bottom-bar") }
        waitForIdle()
    }

    private fun ComposeUiTest.shows(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun ComposeUiTest.says(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun SemanticsNodeInteraction.bounds(): Rect = fetchSemanticsNode().boundsInRoot
    private fun ComposeUiTest.inBar(bar: String) = onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(bar))).fetchSemanticsNodes().map { it.touchBoundsInRoot }

    /** The slider of the pages, which describes the page it stands at. */
    private fun ComposeUiTest.slider() = onNode(hasContentDescription("p. ", substring = true) and hasAnyAncestor(hasTestTag("reader-bottom-bar")))
    private fun ComposeUiTest.slideTo(screen: Int) = slider().performSemanticsAction(SemanticsActions.SetProgress) { val _ = it(screen.toFloat()) }

    /** Lets what a tap or the wheel does to a page happen: a page waits for a second tap before it takes the first. */
    private fun ComposeUiTest.settle() {
        waitForIdle()
        mainClock.advanceTimeBy(1_000)
        waitForIdle()
    }

    @Test fun theWayToAFarPreviousChapterWaitsForItsButton() = runComposeUiTest(1280, 800) {
        open(longBefore = true)
        settle()
        assertEquals(0, volume.wentOn, "opening the first page did not go on by itself")
        onNodeWithContentDescription("Previous chapter").performClick()
        waitFor { ui.reading?.itemId == "c10" }
        assertEquals(1, volume.wentOn)
    }

    @Test fun aChapterThatWasNotFoundOpensOnlyAtAnotherPress() = runComposeUiTest(1280, 800) {
        open(longBefore = true)
        volume.lost = true
        onNodeWithContentDescription("Previous chapter").performClick()
        waitFor { volume.wentOn == 1 }
        settle()
        volume.lost = false
        // why: the button keeps the focus and its tooltip, a root of its own, so the page is turned by touch
        onAllNodes(isRoot())[0].performTouchInput { swipeRight() }
        waitFor { says("The previous chapter did not load") }
        // why: the page's Retry only looks; the button's press is over
        onNode(hasText("Retry") and hasAnySibling(hasText("The previous chapter did not load"))).performClick()
        waitFor { says("Read previous") }
        settle()
        assertEquals("c11", ui.reading?.itemId)
    }

    @Test fun aChapterAskedForStaysShutOnceThePageIsTurned() = runComposeUiTest(1280, 800) {
        open(longBefore = true)
        val held = CompletableDeferred<Unit>().also { volume.held = it }
        onNodeWithContentDescription("Previous chapter").performClick()
        waitFor { volume.wentOn == 1 }
        slideTo(3)
        settle()
        held.complete(Unit)
        settle()
        assertEquals("c11", ui.reading?.itemId)
    }

    @Test fun theWayToAFarPreviousChapterGoesOnWhereThePageNamesIt() {
        for (mode in listOf(ReadingMode.PAGED_LTR, ReadingMode.VERTICAL)) {
            runComposeUiTest(400, 800) {
                open(mode = mode, longBefore = true)
                settle()
                assertEquals(0, volume.wentOn, "$mode")
                onRoot().performKeyInput { pressKey(Key.PageUp) }
                waitFor { says("Read previous") }
                assertEquals("c11", ui.reading?.itemId, "the page is a stop")
            }
        }
    }

    @Test fun aWideTopBarNamesTheChapterAndShowsItsActionsAsButtons() = runComposeUiTest(1280, 800) {
        open()
        onNodeWithText("The Lighthouse Ledger").assertIsDisplayed()
        onNodeWithText("Vol. 3 Ch. 11 · The keeper’s first night").assertIsDisplayed()
        listOf("reader-bookmark", "reader-fullscreen", "reader-info-open").forEach { onNodeWithTag(it).assertIsDisplayed() }
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        assertTrue(says("Chapters") && says("Watch together"))
    }

    @Test fun aNarrowTopBarKeepsTheBookmarkAndPutsTheRestInItsMenu() = runComposeUiTest(400, 800) {
        open()
        onNodeWithText("Vol. 3 Ch. 11").assertIsDisplayed()
        onNodeWithTag("reader-bookmark").assertIsDisplayed()
        onNodeWithTag("reader-fullscreen").assertDoesNotExist()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        listOf("Enter fullscreen", "Information", "Watch together").forEach { assertTrue(says(it), it) }
        onNodeWithText("Information").performClick()
        waitFor { shows("reader-info") }
    }

    @Test fun theProgressNamesThePagesOnScreenAndFollowsATurn() = runComposeUiTest(1280, 800) {
        open(startPage = 6)
        onNodeWithText("7–8").assertIsDisplayed()
        onNodeWithText("24").assertIsDisplayed()
        onNodeWithContentDescription("p. 7/24").assertIsDisplayed()
        onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        waitFor { says("9–10") }
    }

    @Test fun theProgressOfASinglePageIsItsNumber() = runComposeUiTest(400, 800) {
        open(startPage = 6)
        onNodeWithText("7").assertIsDisplayed()
        onNodeWithText("24").assertIsDisplayed()
    }

    @Test fun rightToLeftTheProgressStartsOnTheRight() = runComposeUiTest(1280, 800) {
        open(startPage = 6, mode = ReadingMode.PAGED_RTL)
        // why: the bar merges the texts it holds into one node
        val (pages, total) = onNodeWithText("7–8", useUnmergedTree = true).bounds() to onNodeWithText("24", useUnmergedTree = true).bounds()
        assertTrue(pages.left >= total.right, "$pages, $total")
        assertTrue(onNodeWithContentDescription("Next chapter").bounds().right <= total.left)
    }

    @Test fun aTapOrTheWheelOnABarStaysOffThePage() {
        for (width in listOf(400, 700, 1280)) {
            runComposeUiTest(width, 800) {
                open(startPage = 6)
                val shown = if (width == 1280) "7–8" else "7"
                val next = onNodeWithContentDescription("Next chapter").bounds()
                val spots = listOf("The Lighthouse Ledger", shown, "24").map { it to onNodeWithText(it, useUnmergedTree = true).bounds().center } + ("beside Next chapter" to Offset(next.right + 6f, next.center.y))
                for ((name, at) in spots) {
                    onRoot().performTouchInput { click(at) }
                    settle()
                    assertTrue(shows("reader-top-bar"), "a tap on $name at $width hid the bars")
                    assertTrue(says(shown), "a tap on $name at $width turned the page")
                    onRoot().performMouseInput {
                        moveTo(at)
                        scroll(1f)
                    }
                    settle()
                    assertTrue(says(shown), "the wheel over $name at $width turned the page")
                }
            }
        }
    }

    @Test fun theTopBarStillMovesTheDesktopWindow() = runComposeUiTest(1280, 800) {
        val window = DraggedWindow()
        open(startPage = 6, window = window)
        val title = onNodeWithText("The Lighthouse Ledger", useUnmergedTree = true).bounds().center
        onRoot().performMouseInput {
            moveTo(title)
            press()
            moveBy(Offset(60f, 0f))
            moveBy(Offset(60f, 0f))
            release()
        }
        settle()
        assertEquals(1, window.drags)
        assertTrue(says("7–8"))
    }

    @Test fun besideAPanelTheBarKeepsOnlyTheActionsItHasRoomFor() = runComposeUiTest(1000, 800) {
        open(window = DraggedWindow())
        onNodeWithTag("reader-fullscreen").assertIsDisplayed()
        onNodeWithContentDescription("Reading settings").performClick()
        waitFor { shows("reader-settings") }
        onNodeWithTag("reader-fullscreen").assertDoesNotExist()
        onNodeWithTag("reader-info-open").assertDoesNotExist()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        listOf("Enter fullscreen", "Information", "Chapters", "Watch together").forEach { assertTrue(says(it), it) }
    }

    @Test fun theNumberFollowsTheThumbAndLettingGoOpensThatSpread() = runComposeUiTest(1280, 800) {
        open()
        val spread = Regex("""(\d+)–(\d+)""")
        fun number() = onAllNodes(hasText("–", substring = true) and hasAnyAncestor(hasTestTag("reader-bottom-bar")), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config[SemanticsProperties.Text] }.firstNotNullOf { spread.matchEntire(it.text) }.groupValues[1].toInt()
        slider().performTouchInput {
            // why: Material reports a slider 10 dp wider at each end than what it takes a press on
            down(Offset(20f, centerY))
            moveTo(center)
        }
        waitForIdle()
        val halfway = number()
        assertTrue(halfway in 9..15, "the number says where the thumb is: $halfway")
        slider().performTouchInput { moveTo(percentOffset(0.8f, 0.5f)) }
        waitForIdle()
        val further = number()
        assertTrue(further > halfway, "$further")
        slider().performTouchInput { up() }
        settle()
        assertEquals(further, number(), "the page stays where the thumb was let go")
        onRoot().performKeyInput { pressKey(Key.DirectionLeft) }
        waitFor { number() == further - 2 }
    }

    @Test fun lettingGoBetweenTwoPagesOpensTheNearerOne() = runComposeUiTest(400, 800) {
        // why: past 200 stops the slider rests between pages, here at 99.67
        open(pages = 300)
        slideTo(100)
        waitFor { says("101") }
        onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        waitFor { says("102") }
    }

    @Test fun theSliderReachesTheLastPages() = runComposeUiTest(1280, 800) {
        open()
        slideTo(PAGES / 2 - 1)
        waitFor { says("23–24") }
        onNodeWithContentDescription("p. 23/24").assertIsDisplayed()
    }

    @Test fun rightToLeftTheSliderEndsOnTheLeft() = runComposeUiTest(1280, 800) {
        open(mode = ReadingMode.PAGED_RTL)
        slider().performTouchInput {
            down(center)
            moveTo(Offset(1f, centerY))
            up()
        }
        settle()
        assertTrue(says("23–24"))
        onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        waitFor { says("21–22") }
    }

    @Test fun theTargetsOfTheBarsDoNotOverlap() {
        for (width in listOf(360, 600, 1280)) {
            runComposeUiTest(width, 800) {
                open()
                for (bar in listOf("reader-top-bar", "reader-bottom-bar")) {
                    val targets = inBar(bar)
                    assertTrue(targets.size >= 3, "$bar at $width")
                    targets.forEachIndexed { i, a ->
                        assertTrue(a.width >= 48f && a.height >= 48f && a.left >= 0f && a.right <= width, "$bar at $width: $a")
                        targets.drop(i + 1).forEach { b -> assertTrue(a.intersect(b).let { it.width <= 0.5f || it.height <= 0.5f }, "$bar at $width: $a over $b") }
                    }
                }
            }
        }
    }

    @Test fun whatPlaysStaysClearOfTheBars() {
        for (width in listOf(400, 1280)) {
            runComposeUiTest(width, 800) {
                open()
                runBlocking { ui.controller.play(PlayItem("s", "m1", ContentType.VIDEO, "A song", "u")) }
                ui.expanded = false
                waitFor { shows("reader-player") }
                val slider = onNodeWithContentDescription("p. 1/24").bounds()
                assertTrue(onNodeWithTag("reader-player").bounds().bottom <= slider.top - 8f, "at $width")
            }
        }
    }

    @Test fun theSettingsStandBesideAPageThatStaysInUse() = runComposeUiTest(1280, 800) {
        open()
        onNodeWithContentDescription("Reading settings").performClick()
        waitForIdle()
        val panel = onNodeWithTag("reader-settings").bounds()
        assertTrue(panel.width <= 400f && panel.right > 1240f, "$panel")
        assertTrue(onNodeWithTag("reader-top-bar").bounds().right <= panel.left)
        assertTrue(onNodeWithTag("reader-bottom-bar").bounds().right <= panel.left)
        // why: the keys belong to the panel until the page is tapped
        onRoot().performKeyInput { pressKey(Key.PageDown) }
        waitForIdle()
        onNodeWithText("1–2").assertExists()
        onRoot().performTouchInput { click(Offset(width * 0.5f, height * 0.5f)) }
        waitFor { !shows("reader-bottom-bar") }
        onNodeWithTag("reader-settings").assertIsDisplayed()
        assertEquals(panel.left / 2, onNodeWithTag("reader-page-chip").bounds().center.x, 12f)
        onRoot().performKeyInput { pressKey(Key.PageDown) }
        waitForIdle()
        onRoot().performTouchInput { click(Offset(width * 0.5f, height * 0.5f)) }
        waitFor { says("3–4") }
        onNodeWithContentDescription("Close reading settings").performClick()
        waitFor { !shows("reader-settings") }
    }

    @Test fun escapeClosesThePanelAndNotTheReader() = runComposeUiTest(1280, 800) {
        open()
        onNodeWithContentDescription("Reading settings").performClick()
        waitForIdle()
        onRoot().performKeyInput { pressKey(Key.Escape) }
        waitFor { !shows("reader-settings") }
        assertTrue(shows("reader-top-bar"))
        onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        waitFor { says("3–4") }
    }

    @Test fun oneListReplacesTheOtherBesideThePage() = runComposeUiTest(1280, 800) {
        open()
        onNodeWithContentDescription("Reading settings").performClick()
        waitForIdle()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        onNodeWithText("Chapters").performClick()
        waitFor { shows("reader-chapters") }
        onNodeWithTag("reader-settings").assertDoesNotExist()
        onNodeWithContentDescription("Reading settings").performClick()
        waitFor { shows("reader-settings") }
        onNodeWithTag("reader-chapters").assertDoesNotExist()
        onNodeWithContentDescription("Reading settings").performClick()
        waitFor { !shows("reader-settings") }
    }

    @Test fun theChaptersMarkTheOpenOneAndOpenAnother() = runComposeUiTest(400, 800) {
        open()
        onNodeWithContentDescription("Chapters").performClick()
        waitFor { says("Ch. 11 · The keeper’s first night") }
        onNode(hasText("Ch. 11 · The keeper’s first night") and hasClickAction()).assertIsSelected()
        onNodeWithText("Ch. 12 · Ninety-two stairs").performClick()
        waitFor { ui.reading?.itemId == "c12" }
        waitFor { !shows("reader-chapters") }
        assertEquals(null, ui.readingStartPage)
    }

    @Test fun aChapterPickedInASessionOpensAtItsFirstPageForEveryone() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        runBlocking { graph.watchTogether.host() }
        try {
            val session = assertNotNull(graph.watchTogether.session.value)
            runBlocking { session.command(Command.Open(openChapter.toWire(), reader = ReaderPosition(6, 0L))) }
            open(startPage = 6, graph = graph)
            onNodeWithContentDescription("Chapters").performClick()
            waitFor { says("Ch. 12 · Ninety-two stairs") }
            onNodeWithText("Ch. 12 · Ninety-two stairs").performClick()
            waitFor { session.state.value?.item?.itemId == "c12" }
            assertEquals(ReaderPosition(0, 0L), session.state.value?.reader)
        } finally {
            runBlocking { graph.watchTogether.end() }
        }
    }

    @Test fun chaptersThatCannotBeHadAreAskedForAgain() = runComposeUiTest(400, 800) {
        open()
        volume.failing = true
        onNodeWithContentDescription("Chapters").performClick()
        waitFor { says("The list of chapters did not load") }
        volume.failing = false
        onNode(hasText("Retry") and hasAnyAncestor(hasTestTag("reader-chapters"))).performClick()
        waitFor { says("Ch. 10 · The storm glass") }
    }

    private val current = hasText("Ch. 11 · The keeper’s first night") and hasClickAction()

    private fun ComposeUiTest.assertCurrentInView() {
        waitFor { onAllNodes(current).fetchSemanticsNodes().isNotEmpty() }
        waitForIdle()
        onNode(current).assertIsDisplayed().assertIsSelected()
    }

    @Test fun aLongListOpensOnTheChapterBeingReadAndGoesOnAsItIsScrolled() = runComposeUiTest(400, 800) {
        open(before = 8)
        onNodeWithContentDescription("Chapters").performClick()
        assertCurrentInView()
        onNode(hasScrollToNodeAction() and hasAnyAncestor(hasTestTag("reader-chapters"))).performScrollToNode(hasText("Ch. 12 · Ninety-two stairs"))
        waitFor { says("Ch. 20 · Late") }
        onNode(hasScrollToNodeAction() and hasAnyAncestor(hasTestTag("reader-chapters"))).performScrollToNode(hasText("Ch. 49 · Late"))
        onNodeWithText("Load more").assertDoesNotExist()
    }

    @Test fun aListThatDidNotGetToTheOpenChapterSaysSoAndKeepsItInView() = runComposeUiTest(400, 800) {
        open(before = 25)
        onNodeWithContentDescription("Chapters").performClick()
        assertCurrentInView()
        onNodeWithText("Not all of the chapters are loaded").assertIsDisplayed()
        volume.failing = true
        onNodeWithText("Load more").performClick()
        waitFor { says("The other chapters did not load") }
        assertCurrentInView()
        volume.failing = false
        onNode(hasText("Retry") and hasAnyAncestor(hasTestTag("reader-chapters"))).performClick()
        waitFor { says("Ch. 12 · Ninety-two stairs") }
        assertCurrentInView()
        onNodeWithText("Ch. 10 · The storm glass").assertIsDisplayed()
    }
}
