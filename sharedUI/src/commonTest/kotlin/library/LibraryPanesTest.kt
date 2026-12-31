package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.Density
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.FakeTorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.torrentLink
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StartSectionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LibraryPanesTest : UiTest() {
    private fun androidx.compose.ui.test.ComposeUiTest.sections(wide: Boolean) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(rail = wide, large = wide)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.back() = onNode(hasContentDescription("Back")).performClick()

    @Test fun onAOnePaneWindowLibraryOpensOnItsTilesAndASectionIsOneBackAway() = runComposeUiTest(400, 800) {
        sections(wide = false)
        onNodeWithTag("library-list-pane").assertExists()
        onNodeWithTag("library-detail-pane").assertDoesNotExist()
        // why: nothing is open beside the list
        onAllNodes(isSelected() and hasAnyAncestor(hasTestTag("library-list-pane"))).assertCountEquals(0)
        onNodeWithTag("library-tile-MUSIC").performClick()
        waitForIdle()
        onNodeWithTag("library-detail-pane").assertExists()
        onNodeWithTag("library-list-pane").assertDoesNotExist()
        back()
        waitForIdle()
        onNode(hasText("Downloads")).performScrollTo().performClick()
        waitForIdle()
        onNodeWithTag("library-detail-pane").assertExists()
        back()
        waitForIdle()
        onNodeWithTag("library-list-pane").assertExists()
    }

    @Test fun aStartSectionOfTheUsersOwnOpensWithTheTilesOneBackAway() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(StartSectionPref, LibrarySection.DOWNLOADS) }
        setContent { TestHost(graph) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        waitForIdle()
        onNodeWithTag("library-detail-pane").assertExists()
        back()
        waitForIdle()
        onNodeWithTag("library-tile-WORKS").assertExists()
    }

    @Test fun theTilesStandInTwoColumnsAndInOneWithALargeFont() {
        fun tops(fontScale: Float): Set<Float> {
            var found = emptySet<Float>()
            runComposeUiTest(360, 800) {
                setContent { CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) { TestHost(testGraph()) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } } }
                waitForIdle()
                val tiles = listOf("WORKS", "VIDEOS").map { onNodeWithTag("library-tile-$it").fetchSemanticsNode().boundsInRoot }
                assertTrue(tiles.all { it.height >= 48f }, "$tiles")
                found = tiles.map { it.top }.toSet()
            }
            return found
        }
        assertEquals(1, tops(1f).size)
        assertEquals(2, tops(2f).size)
    }

    @Test fun torrentsStandLastAmongTheMediaWithHowManyThereAre() = runComposeUiTest(400, 900) {
        val graph = testGraph(torrentEngine = FakeTorrentEngine())
        runBlocking { graph.get<AddedTorrents>().add(assertNotNull(torrentLink("magnet:?xt=urn:btih:${"a".repeat(40)}&dn=Harbor.Lights"))) }
        setContent { TestHost(graph, shell = testShell()) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasTestTag("library-tile-TORRENTS") and hasText("1")).fetchSemanticsNodes().isNotEmpty() }
        val before = onNodeWithTag("library-tile-AUDIOBOOKS").fetchSemanticsNode().boundsInRoot
        val torrents = onNodeWithTag("library-tile-TORRENTS").fetchSemanticsNode().boundsInRoot
        assertTrue(torrents.top > before.top || torrents.left > before.left, "$torrents before $before")
        onNodeWithTag("library-tile-TORRENTS").performClick()
        waitForIdle()
        onNodeWithTag("library-detail-pane").assertExists()
    }

    @Test fun anAppThatCanOpenNoTorrentHasNoTile() = runComposeUiTest(400, 900) {
        val graph = testGraph(torrentEngine = null)
        setContent { TestHost(graph, shell = testShell()) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        waitForIdle()
        onNodeWithTag("library-tile-AUDIOBOOKS").assertExists()
        onNodeWithTag("library-tile-TORRENTS").assertDoesNotExist()
    }

    @Test fun theSearchOfTheTilesOpensOnEveryWork() = runComposeUiTest(400, 800) {
        sections(wide = false)
        onNodeWithTag("library-search").performClick()
        waitForIdle()
        onNodeWithTag("library-detail-pane").assertExists()
        onNode(hasSetTextAction()).assertIsFocused()
    }

    @Test fun onATwoPaneWindowTheSectionsAndTheChosenSectionShowSideBySide() = runComposeUiTest(1300, 900) {
        sections(wide = true)
        onNodeWithTag("library-list-pane").assertExists()
        onNodeWithTag("library-detail-pane").assertExists()
        onNodeWithTag("library-pane-handle").assertExists()
        onNode(hasContentDescription("Back")).assertDoesNotExist()
        onAllNodes(isSelected() and hasAnyAncestor(hasTestTag("library-list-pane"))).assertCountEquals(1)
        onNode(hasText("Downloads")).performClick()
        waitForIdle()
        onNodeWithTag("library-list-pane").assertExists()
        onNodeWithTag("library-detail-pane").assertExists()
    }

    @Test fun aPageThatOpensDownloadsLandsOnThemWhateverTheLibraryWasLeftOn() = runComposeUiTest(400, 800) {
        val shell = testShell()
        setContent { TestHost(testGraph(), shell = shell) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        waitForIdle()
        onNode(hasText("Nothing downloaded yet.")).assertDoesNotExist()
        runOnIdle { shell.nav.openDownloads() }
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasText("Nothing downloaded yet.")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(null, shell.nav.libraryFocus)
    }

    /** Each section's row in the list, from the top. */
    private fun androidx.compose.ui.test.ComposeUiTest.rows() = onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton) and hasAnyAncestor(hasTestTag("library-list-pane")))
        .fetchSemanticsNodes().map { it.boundsInRoot }

    @Test fun aSectionIsAFullTouchTargetThatEndsBeforeTheHandle() = runComposeUiTest(1300, 1200) {
        sections(wide = true)
        waitForIdle()
        val rows = rows()
        assertTrue(rows.all { it.height >= 48f }, "$rows")
        val _ = rows.zipWithNext { a, b -> assertTrue(a.bottom <= b.top, "$a covers $b") }
        val handle = onNodeWithTag("library-pane-handle").fetchSemanticsNode().boundsInRoot
        assertTrue(rows.all { it.right <= handle.center.x - 24f }, "$rows reach under $handle")
    }

    @Test fun withAMouseEverySectionIsInTheList() = runComposeUiTest(1176, 1200) {
        setContent { TestHost(testGraph(), shell = testShell(rail = true, large = true), desktop = true) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        waitForIdle()
        val rows = rows()
        assertEquals(17, rows.size)
        assertTrue(rows.all { it.height >= 56f }, "$rows")
        val handle = onNodeWithTag("library-pane-handle").fetchSemanticsNode().boundsInRoot
        assertEquals(24f, handle.width)
        assertTrue(rows.all { it.right <= handle.left }, "$rows reach under $handle")
    }

    @Test fun theListIsAGapAwayFromTheCardOfItsSection() = runComposeUiTest(1176, 784) {
        sections(wide = true)
        waitForIdle()
        val list = onNodeWithTag("library-list-pane").fetchSemanticsNode().boundsInRoot
        val detail = onNodeWithTag("library-detail-pane").fetchSemanticsNode().boundsInRoot
        assertEquals(320f, list.width)
        assertEquals(8f, detail.left - list.right)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.queue(wide: Boolean) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(StartSectionPref, LibrarySection.QUEUE) }
        setContent {
            PlayerTestHost(graph, shell = testShell(rail = wide, large = wide)) { ui ->
                androidx.compose.runtime.DisposableEffect(Unit) {
                    ui.controller.open(PlayItem(RSS_SOURCE, "q", ContentType.VIDEO, "Queued now", "https://x/q.mp4"))
                    ui.platform.engine.pause()
                    onDispose {}
                }
                LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {})
            }
        }
        waitForIdle()
    }

    @Test fun onAOnePaneWindowNowPlayingIsARowInTheQueue() = runComposeUiTest(400, 800) {
        queue(wide = false)
        onNodeWithTag("queue-now-playing-pane").assertDoesNotExist()
        onNode(hasContentDescription("Queued now", substring = true)).assertExists()
    }

    @Test fun onAWideWindowNowPlayingIsASupportingPaneBesideTheQueue() = runComposeUiTest(1600, 900) {
        queue(wide = true)
        onNodeWithTag("queue-main-pane").assertExists()
        onNodeWithTag("queue-now-playing-pane").assertExists()
        onNodeWithTag("queue-pane-handle").assertExists()
        onNode(hasContentDescription("Queued now", substring = true)).assertExists()
    }

    @Test fun onATwoPaneWindowTooNarrowForThreeColumnsNowPlayingStaysARow() = runComposeUiTest(1000, 800) {
        queue(wide = true)
        onNodeWithTag("queue-now-playing-pane").assertDoesNotExist()
        onNode(hasContentDescription("Queued now", substring = true)).assertExists()
    }
}
