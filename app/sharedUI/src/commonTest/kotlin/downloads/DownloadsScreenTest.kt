package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.FakeDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsRoutedOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionDownloadsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Downloads drawn from DownloadsViewModel over a fake repository (docs/ui.md): a row says its state and its amount in words, and each action reaches the repository. */
@OptIn(ExperimentalTestApi::class)
class DownloadsScreenTest : UiTest() {
    private fun item(id: String, status: DownloadStatus, error: String? = null, got: Long = 0) = DownloadEntry(
        "s", id, ContentType.VIDEO, "Video $id", "u", kind = DownloadKind.MANUAL, status = status, height = 1080, sizeBytes = if (status == DownloadStatus.DONE) 640_000_000 else 0,
        downloadedBytes = got, totalBytes = 640_000_000, error = error, createdAtMillis = 1,
    )

    private fun episode(n: Int, status: DownloadStatus, type: ContentType = ContentType.VIDEO) = DownloadEntry(
        "s", "e$n", type, "The one with $n", "u", kind = DownloadKind.MANUAL, status = status, createdAtMillis = 1, entry = EntryRef("A", "Tidewatch", "s2", 2, n.toDouble()),
    )

    private val played = mutableListOf<String>()

    private fun ComposeUiTest.show(repo: FakeDownloads, width: Dp = 900.dp, density: FeedDensity? = null, desktop: Boolean = false, direction: LayoutDirection = LayoutDirection.Ltr, gate: ContentGate = ContentGate(), graph: TestGraph = testGraph()) {
        if (density != null) runBlocking { graph.prefs.set(LayoutScreen.DOWNLOADS.pref, density) }
        val vm = sectionDownloadsViewModel(graph, repo)
        setContent { TestHost(graph, shell = testShell(rail = desktop, expanded = width >= 600.dp), desktop = desktop) { CompositionLocalProvider(LocalLayoutDirection provides direction, LocalContentGate provides gate) { DownloadsScreen({ played += it.itemId }, width, SectionBar("Downloads", null), vm) } } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("downloads-storage")).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.row(text: String) = onNode(hasTestTag("download-row") and hasText(text, substring = true))

    private fun ComposeUiTest.button(row: String, label: String) = onNode(hasContentDescription(label) and hasAnyAncestor(hasTestTag("download-row") and hasText(row, substring = true)))

    @Test fun aRowSaysItsStateAndHowMuchIsThereInWords() = runComposeUiTest(900, 800) {
        show(FakeDownloads(listOf(item("a", DownloadStatus.RUNNING, got = 210_000_000), item("b", DownloadStatus.DONE), item("c", DownloadStatus.QUEUED), item("d", DownloadStatus.PAUSED, got = 210_000_000))))
        row("Video a").assert(hasStateDescription("Downloading")).assert(hasText("1080p · 210 MB of 640 MB", substring = true))
        row("Video b").assert(hasStateDescription("On this device")).assert(hasText("1080p · 640 MB", substring = true))
        row("Video c").assert(hasStateDescription("Queued"))
        row("Video d").assert(hasStateDescription("Paused")).assert(hasText("210 MB of 640 MB", substring = true))
    }

    @Test fun aFailedRowSaysWhyAndTriesAgain() = runComposeUiTest(900, 800) {
        val repo = FakeDownloads(listOf(item("a", DownloadStatus.FAILED, error = "Source did not answer")))
        show(repo)
        row("Video a").assert(hasStateDescription("Failed")).assert(hasText("Source did not answer", substring = true))
        button("Video a", "Retry").performClick()
        assertEquals(listOf("resume a"), repo.calls)
    }

    @Test fun aTorrentSaysThatItWaitsForTorrentsToBeTurnedOn() = runComposeUiTest(900, 800) {
        show(FakeDownloads(listOf(item("a", DownloadStatus.QUEUED).copy(source = TORRENT_SOURCE), item("b", DownloadStatus.QUEUED))))
        row("Video a").assert(hasText("Torrents are off", substring = true))
        row("Video b").assert(hasText("Torrents are off", substring = true).not())
    }

    @Test fun aTorrentSaysWhatItWaitsFor() {
        val waits = listOf<Pair<String, suspend (TestGraph) -> Unit>>(
            "Waiting for Wi-Fi" to { it.get<DeviceState>().metered.value = true },
            "Waiting for a proxy or the tunnel" to { it.prefs.set(TorrentsRoutedOnlyPref, true) },
        )
        for ((words, setUp) in waits) {
            runComposeUiTest(900, 800) {
                val graph = testGraph()
                runBlocking {
                    graph.prefs.set(TorrentsOnPref, true)
                    setUp(graph)
                }
                show(FakeDownloads(listOf(item("a", DownloadStatus.QUEUED).copy(source = TORRENT_SOURCE), item("b", DownloadStatus.QUEUED))), graph = graph)
                row("Video a").assert(hasText(words, substring = true))
                row("Video b").assert(hasText(words, substring = true).not())
            }
        }
    }

    @Test fun withoutAnEngineATorrentDoesNotAskToTurnTorrentsOn() = runComposeUiTest(900, 800) {
        show(FakeDownloads(listOf(item("a", DownloadStatus.QUEUED).copy(source = TORRENT_SOURCE))), graph = testGraph(torrentEngine = null))
        row("Video a").assert(hasText("This version of Tyba cannot open torrents.", substring = true))
    }

    @Test fun aTorrentWaitsForTheTunnelToConnect() = assertEquals(TorrentHold.TUNNEL, torrentHold(available = true, on = true, TorrentAccess.ROUTE_DOWN))

    @Test fun aSeasonSaysSoWhenItsFirstEpisodeIsHereAlready() = runComposeUiTest(900, 800) {
        show(FakeDownloads(listOf(episode(1, DownloadStatus.DONE), episode(2, DownloadStatus.QUEUED), episode(3, DownloadStatus.QUEUED)).map { it.copy(source = TORRENT_SOURCE) }))
        row("Tidewatch").assert(hasText("Torrents are off", substring = true))
    }

    @Test fun aNarrowRowNamesTheStateItHasNoLabelFor() = runComposeUiTest(400, 800) {
        show(FakeDownloads(listOf(item("a", DownloadStatus.QUEUED), item("b", DownloadStatus.FAILED, error = "HTTP 503"))), 400.dp)
        row("Video a").assert(hasText("Queued", substring = true))
        row("Video b").assert(hasText("Failed: HTTP 503", substring = true))
    }

    @Test fun eachRowPausesResumesAndPlays() = runComposeUiTest(900, 800) {
        val repo = FakeDownloads(listOf(item("a", DownloadStatus.RUNNING), item("b", DownloadStatus.PAUSED), item("c", DownloadStatus.DONE)))
        show(repo)
        button("Video a", "Pause").assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp).performClick()
        button("Video b", "Resume").performClick()
        button("Video c", "Play").performClick()
        row("Video c").performClick()
        assertEquals(listOf("pause a", "resume b"), repo.calls)
        assertEquals(listOf("c", "c"), played)
    }

    @Test fun theMenuCancelsAndAsksBeforeItDeletes() = runComposeUiTest(900, 800) {
        val repo = FakeDownloads(listOf(item("a", DownloadStatus.RUNNING), item("c", DownloadStatus.DONE)))
        show(repo)
        button("Video a", "More").performClick()
        onNode(hasText("Cancel")).performClick()
        button("Video c", "More").performClick()
        onNode(hasText("Delete")).performClick()
        assertEquals(listOf("cancel a"), repo.calls)
        onNode(hasText("Delete") and hasAnyAncestor(isDialog()), useUnmergedTree = true).performClick()
        assertEquals(listOf("cancel a", "delete c"), repo.calls)
    }

    @Test fun aLongPressOpensTheMenuOfARowNothingPlaysYet() = runComposeUiTest(900, 800) {
        show(FakeDownloads(listOf(item("a", DownloadStatus.RUNNING))))
        row("Video a").performTouchInput { longClick() }
        onNode(hasText("Pin")).assertExists()
    }

    // why: on Android a menu is a window of its own, so its place in the window says nothing about the row's
    private fun SemanticsNodeInteraction.boundsOnScreen() = fetchSemanticsNode().let { Rect(it.positionOnScreen, it.size.toSize()) }

    // why: the window has room for the whole menu under the row, or it would move up over it
    @Test fun theMenuOpensAtItsButtonOrWhereTheRowIsPressed() = runComposeUiTest(900, 1100) {
        show(FakeDownloads(listOf(item("a", DownloadStatus.RUNNING))), desktop = true)
        val pin = hasText("Pin") and hasClickAction()
        val button = button("Video a", "More").boundsOnScreen()
        button("Video a", "More").performClick()
        val atButton = onNode(pin).boundsOnScreen()
        // why: the button's touch target is wider than what it draws
        assertTrue(atButton.right in button.left..button.right + 8f, "$atButton is not under $button")
        assertTrue(atButton.top >= button.bottom - 1f, "$atButton covers $button")
        onNode(hasText("Cancel") and hasClickAction()).performClick()
        waitForIdle()
        val row = row("Video a").boundsOnScreen()
        row("Video a").performTouchInput { longClick(Offset(200f, height / 2f)) }
        val atPress = onNode(pin).boundsOnScreen()
        assertTrue(atPress.left - (row.left + 200f) in -1f..24f, "$atPress is not at the press in $row")
    }

    @Test fun rightToLeftTheMenuOpensAtItsButtonOrWhereTheRowIsPressed() = runComposeUiTest(900, 1100) {
        show(FakeDownloads(listOf(item("a", DownloadStatus.RUNNING))), desktop = true, direction = LayoutDirection.Rtl)
        val pin = hasText("Pin") and hasClickAction()
        val button = button("Video a", "More").boundsOnScreen()
        val row = row("Video a").boundsOnScreen()
        assertTrue(button.center.x < row.center.x, "$button is not at the left end of $row")
        button("Video a", "More").performClick()
        val atButton = onNode(pin).boundsOnScreen()
        // why: the button is at the window's edge, where the menu has room on its other side only
        assertTrue(atButton.left - button.left in -8f..8f && atButton.top >= button.bottom - 1f, "$atButton is not under $button")
        val at = Offset(600f, 40f)
        for ((name, press) in listOf<Pair<String, () -> Unit>>("long press" to { row("Video a").performTouchInput { longClick(at) } }, "right click" to { row("Video a").performMouseInput { rightClick(at) } })) {
            onNode(hasText("Cancel") and hasClickAction()).performClick()
            waitForIdle()
            press()
            val menu = onNode(pin).boundsOnScreen()
            assertTrue(menu.right - (row.left + at.x) in -24f..1f, "$menu is not at the $name in $row")
        }
    }

    @Test fun theStorageCardTellsWhatIsUsedAndPausesOrResumesAll() = runComposeUiTest(900, 800) {
        val repo = FakeDownloads(listOf(item("a", DownloadStatus.RUNNING, got = 60_000_000), item("b", DownloadStatus.DONE), item("c", DownloadStatus.PAUSED)), free = 41_000_000_000)
        show(repo)
        onNode(hasText("700 MB used")).assertExists()
        onNode(hasText("41 GB free")).assertExists()
        onNode(hasText("Pause all")).performClick()
        repo.rows.value = listOf(item("a", DownloadStatus.PAUSED), item("b", DownloadStatus.DONE), item("c", DownloadStatus.PAUSED))
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Resume all")).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasText("Resume all")).performClick()
        assertEquals(listOf("pauseAll a", "resumeAll a, b, c"), repo.calls)
        repo.rows.value = listOf(item("b", DownloadStatus.DONE))
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Resume all")).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun theStorageCardNamesTheArchivesShareOnceSomethingIsArchived() = runComposeUiTest(400, 800) {
        show(FakeDownloads(listOf(item("b", DownloadStatus.DONE).copy(kind = DownloadKind.ARCHIVE))), 400.dp)
        onNode(hasText("Archive · 640 MB of", substring = true) and !hasTestTag("download-row")).assertExists()
    }

    @Test fun episodesOfASeriesAreOneRowThatOpensThemWithTheirOwnActions() = runComposeUiTest(900, 800) {
        val repo = FakeDownloads(listOf(episode(1, DownloadStatus.DONE), episode(2, DownloadStatus.RUNNING), episode(3, DownloadStatus.QUEUED)))
        show(repo)
        onAllNodesWithTag("download-row").assertCountEquals(1)
        row("Tidewatch").assert(hasStateDescription("Downloading")).assert(hasText("Season 2 · 1 of 3 episodes", substring = true))
        button("Tidewatch", "Pause all").performClick()
        assertEquals(listOf("pauseAll e2, e3"), repo.calls)
        row("Tidewatch").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("downloads-series").fetchSemanticsNodes().isNotEmpty() }
        row("Tidewatch").assertIsSelected()
        button("The one with 2", "Pause").performClick()
        assertEquals("pause e2", repo.calls.last())
    }

    @Test fun aFinishedSeriesPlaysFromItsRow() = runComposeUiTest(900, 800) {
        show(FakeDownloads(listOf(episode(1, DownloadStatus.DONE), episode(2, DownloadStatus.DONE))))
        row("Tidewatch").assert(hasText("Season 2 · 2 episodes", substring = true))
        button("Tidewatch", "Play").performClick()
        assertEquals(listOf("e1"), played)
    }

    @Test fun theSeriesMenuCancelsWhatIsOnItsWayAndAsksBeforeItDeletesAll() = runComposeUiTest(900, 800) {
        val repo = FakeDownloads(listOf(episode(1, DownloadStatus.DONE), episode(2, DownloadStatus.RUNNING)))
        show(repo)
        button("Tidewatch", "More").performClick()
        onNode(hasText("Cancel 1")).performClick()
        assertEquals(listOf("cancelAll e2"), repo.calls)
        button("Tidewatch", "More").performClick()
        onNode(hasText("Delete all")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("This removes 2 episodes from this device.")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf("cancelAll e2"), repo.calls)
    }

    @Test fun deletingTracksNamesThemAsTheRowDoes() = runComposeUiTest(900, 800) {
        show(FakeDownloads(listOf(episode(1, DownloadStatus.DONE, ContentType.MUSIC), episode(2, DownloadStatus.DONE, ContentType.MUSIC))))
        row("Tidewatch").assert(hasText("2 tracks", substring = true)).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("downloads-series").fetchSemanticsNodes().isNotEmpty() }
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("downloads-series"))).performClick()
        onNode(hasText("Delete finished tracks")).assertExists()
        onNode(hasText("Delete all")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("This removes 2 tracks from this device.")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aNarrowSeriesRowSaysThatAFileIsMissing() = runComposeUiTest(400, 800) {
        show(FakeDownloads(listOf(episode(1, DownloadStatus.DONE), episode(2, DownloadStatus.MISSING))), 400.dp)
        row("Tidewatch").assert(hasStateDescription("File missing")).assert(hasText("File missing", substring = true))
    }

    private val blur = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)

    // why: a source may rate only some entries, so the first one here says nothing
    private fun adultSeries(type: ContentType) = listOf(episode(1, DownloadStatus.DONE, type), episode(2, DownloadStatus.DONE, type).copy(contentRating = ContentRating.PORNOGRAPHIC))

    private fun ComposeUiTest.assertNoNames() = listOf("Tidewatch", "The one with").forEach { onAllNodes(hasText(it, substring = true), useUnmergedTree = true).assertCountEquals(0) }

    @Test fun aBlurredSeriesHasNoNameInTheGrid() = runComposeUiTest(900, 800) {
        show(FakeDownloads(adultSeries(ContentType.VIDEO)), density = FeedDensity.AUTO, gate = blur)
        onNodeWithTag("downloads-series-tile").assert(hasContentDescription("Adult content, blurred"))
        assertNoNames()
    }

    private fun ComposeUiTest.assertBlurredPage(type: ContentType, width: Dp) {
        show(FakeDownloads(adultSeries(type)), width, gate = blur)
        assertNoNames()
        onNodeWithTag("download-row").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("downloads-series").fetchSemanticsNodes().isNotEmpty() }
        assertNoNames()
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("downloads-series"))).performClick()
        onNode(hasText("Delete all")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("This removes 2", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        assertNoNames()
    }

    @Test fun aBlurredSeriesHasNoNameOnItsPageOrInItsDialog() = runComposeUiTest(400, 800) { assertBlurredPage(ContentType.VIDEO, 400.dp) }

    @Test fun theMenuOfAnUnratedEpisodeIsBlurredWithItsSeries() = runComposeUiTest(400, 800) {
        show(FakeDownloads(adultSeries(ContentType.VIDEO)), 400.dp, gate = blur)
        onNodeWithTag("download-row").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription("More") and hasAnyAncestor(hasTestTag("downloads-series"))).fetchSemanticsNodes().size == 2 }
        onAllNodes(hasContentDescription("More") and hasAnyAncestor(hasTestTag("downloads-series")))[0].performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Pin")).fetchSemanticsNodes().isNotEmpty() }
        assertNoNames()
        onNode(hasText("View thumbnail")).assertDoesNotExist()
    }

    @Test fun aBlurredComicsChaptersHaveNoNameInThePane() = runComposeUiTest(900, 800) { assertBlurredPage(ContentType.COMIC, 900.dp) }

    @Test fun aSectionOfTheGridCountsOnlyWhatItLists() = runComposeUiTest(900, 800) {
        val sized = DownloadStatus.DONE
        val episodes = listOf(episode(1, sized), episode(2, sized), episode(3, sized).copy(kind = DownloadKind.ARCHIVE)).map { it.copy(sizeBytes = 700_000_000) }
        show(FakeDownloads(episodes + item("b", sized)), density = FeedDensity.AUTO)
        onNode(hasText("Manual downloads · 640 MB")).assertExists()
        onNode(hasText("Archive · 0 MB")).assertExists()
    }

    @Test fun theShelfCountsWhatHasArrivedOfItsUnfinishedEntries() = runComposeUiTest(900, 800) {
        val half = episode(2, DownloadStatus.PAUSED).copy(downloadedBytes = 300_000_000, totalBytes = 700_000_000)
        show(FakeDownloads(listOf(episode(1, DownloadStatus.DONE).copy(sizeBytes = 700_000_000), half, episode(3, DownloadStatus.MISSING).copy(sizeBytes = 700_000_000))), density = FeedDensity.AUTO)
        onNode(hasText("1 series · 1.0 GB")).assertExists()
    }

    @Test fun aSeriesThatIsReadAndPlayedIsTwoRowsInAnyLayout() = runComposeUiTest(900, 800) {
        val rows = List(2) { episode(it, DownloadStatus.DONE) } + List(2) { episode(it + 2, DownloadStatus.DONE, ContentType.COMIC) }
        val graph = testGraph()
        val vm = sectionDownloadsViewModel(graph, FakeDownloads(rows))
        setContent { TestHost(graph, shell = testShell(expanded = true)) { DownloadsScreen({}, 900.dp, SectionBar("Downloads", null), vm) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("download-row").fetchSemanticsNodes().size == 2 }
        onNode(hasTestTag("download-row") and hasText("2 episodes", substring = true)).assertExists()
        onNode(hasTestTag("download-row") and hasText("2 chapters", substring = true)).assertExists()
        vm.setDensity(FeedDensity.AUTO)
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("downloads-series-tile").fetchSemanticsNodes().size == 2 }
    }

    @Test fun theGridKeepsTheShelfAndTheCards() = runComposeUiTest(900, 800) {
        show(FakeDownloads(listOf(episode(1, DownloadStatus.DONE, ContentType.COMIC), item("b", DownloadStatus.DONE))), density = FeedDensity.AUTO)
        onNodeWithTag("downloads-series-tile").assertExists()
        onAllNodesWithTag("download-row").assertCountEquals(0)
        onAllNodesWithTag("card-thumb", useUnmergedTree = true).assertCountEquals(1)
    }

    @Test fun onAPhoneTheOrderAndTheLayoutAreInTheOverflowMenu() = runComposeUiTest(400, 800) {
        show(FakeDownloads(listOf(item("a", DownloadStatus.DONE), item("b", DownloadStatus.DONE))), 400.dp)
        onAllNodes(hasContentDescription("Sort")).assertCountEquals(0)
        onNode(hasContentDescription("More options")).performClick()
        onNode(hasText("Storage")).assertExists()
        onNode(hasText("Sort")).performClick()
        onNode(hasText("Size")).performClick()
        onNode(hasContentDescription("More options")).performClick()
        onNode(hasText("View")).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("view-options").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun onlyTheRowsInViewAreComposed() = runComposeUiTest(900, 800) {
        show(FakeDownloads(List(3_000) { item("$it", DownloadStatus.DONE) }))
        assertTrue(onAllNodesWithTag("download-row").fetchSemanticsNodes().size in 5..20)
    }
}
