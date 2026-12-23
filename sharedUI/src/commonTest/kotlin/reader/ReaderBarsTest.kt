package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testAppModule
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import kotlinx.coroutines.runBlocking
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SRC = "bar.ext"
private const val PAGES = 24

private fun entry(number: Int) = EntryRef("w", "The Lighthouse Ledger", "v3", 3, number.toDouble())

/** [real], with one volume of three chapters of [PAGES] pages each; while [failing], the list of chapters cannot be had. */
private class OneVolume(real: SeriesRepository) : SeriesRepository by real {
    var failing = false
    private val chapters = listOf("The storm glass", "The keeper’s first night", "Ninety-two stairs").mapIndexed { i, title -> Item("c${10 + i}", ContentType.COMIC, title, "https://bar.test/${10 + i}", entry = entry(10 + i)) }

    override suspend fun chapterPages(source: String, itemId: String, forDownload: Boolean): Pages = Pages(List(PAGES) { PageImage("file:///absent-$it.png", 1000, 1500) })
    override suspend fun info(source: String, seriesId: String): SeriesInfo = SeriesInfo(source, Series("w", "The Lighthouse Ledger", "", type = ContentType.COMIC, sections = listOf(Section("v3", "Volume 3", 3))), followed = false)
    override suspend fun cachedSectionEntries(source: String, seriesId: String, sectionId: String, series: Series?): Page<Item>? = null
    override suspend fun sectionEntries(source: String, seriesId: String, sectionId: String, cursor: String?, series: Series?): Page<Item> = if (failing) error("offline") else Page(chapters)
    override suspend fun readerPrevious(source: String, ref: EntryRef, currentId: String): Item = chapters.first()
    override suspend fun readerNext(source: String, ref: EntryRef, currentId: String, skipRead: Boolean): Item = chapters.last()
}

/** docs/reader.md, "Chrome": the comic reader's bars, its progress and the panel beside the page. */
@OptIn(ExperimentalTestApi::class)
class ReaderBarsTest : UiTest() {
    private lateinit var ui: PlayerUi
    private lateinit var volume: OneVolume

    private fun ComposeUiTest.open(startPage: Int = 0, mode: ReadingMode = ReadingMode.PAGED_LTR, together: WatchControls = WatchControls(null, {}) { _, _, _ -> }) {
        val graph = testGraph()
        volume = OneVolume(graph.seriesRepository)
        // why: the overlay of the tap zones covers the first chapter a device opens
        runBlocking {
            graph.prefs.set(TapZonesSeenPref, true)
            graph.prefs.set(ReadingModePref, mode)
            graph.prefs.set(FirstPageAlonePref, false)
        }
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                ui = player
                val koin = remember { koinApplication { modules(testAppModule(graph, player), module { single<SeriesRepository> { volume } }) } }
                DisposableEffect(koin) { onDispose { koin.close() } }
                KoinIsolatedContext(koin) { ReaderScreen(player, together) }
            }
        }
        runOnIdle {
            ui.readingStartPage = startPage
            ui.reading = PlayItem(SRC, "c11", ContentType.COMIC, "The keeper’s first night", "https://bar.test/11", entry = entry(11))
        }
        waitFor { shows("reader-bottom-bar") }
        waitForIdle()
    }

    private fun ComposeUiTest.shows(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun ComposeUiTest.says(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    private fun SemanticsNodeInteraction.bounds(): Rect = fetchSemanticsNode().boundsInRoot
    private fun ComposeUiTest.inBar(bar: String) = onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(bar))).fetchSemanticsNodes().map { it.touchBoundsInRoot }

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

    @Test fun theBarsHoldTheirOwnTapsAndTheirTargetsDoNotOverlap() {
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
                onNodeWithText("The Lighthouse Ledger").performTouchInput { click() }
                waitForIdle()
                assertTrue(shows("reader-top-bar"), "a tap on the bar at $width is not one on the page")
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

    @Test fun chaptersThatCannotBeHadAreAskedForAgain() = runComposeUiTest(400, 800) {
        open()
        volume.failing = true
        onNodeWithContentDescription("Chapters").performClick()
        waitFor { says("The list of chapters did not load") }
        volume.failing = false
        onNode(hasText("Retry") and hasAnyAncestor(hasTestTag("reader-chapters"))).performClick()
        waitFor { says("Ch. 10 · The storm glass") }
    }
}
