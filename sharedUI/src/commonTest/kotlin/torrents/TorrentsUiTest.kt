package io.gitlab.marcosfariasdev.tyba.sharedui.torrents

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.AddedTorrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.FakeTorrentContent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.FakeTorrentEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsRoutedOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsUnavailableException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.torrentLink
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContentGateUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.series.SeriesScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.series.testSeriesViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.ByteString.Companion.encodeUtf8
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** docs/torrents.md: the Torrents section, Add torrent and the page of a torrent. */
@OptIn(ExperimentalTestApi::class)
class TorrentsUiTest : UiTest() {
    private val magnet = "magnet:?xt=urn:btih:${"a".repeat(40)}&dn=Harbor.Lights.S01.1080p"
    private val link = assertNotNull(torrentLink(magnet))
    private val film = "a film".encodeUtf8()
    private val engine = FakeTorrentEngine(
        listOf(
            FakeTorrentContent(link.id, setOf(link.source), mapOf("H/Harbor.Lights.S01E01.mkv" to ByteArray(20), "H/Harbor.Lights.S01E02.mkv" to ByteArray(20), "H/readme.txt" to ByteArray(3))),
            FakeTorrentContent("b".repeat(40), setOf(TorrentSource.File(film)), mapOf("The.Long.Tide.2024.mkv" to ByteArray(20))),
        ),
    )
    private val opened = mutableListOf<Pair<String, String?>>()

    private fun library(on: Boolean = true): TestGraph = testGraph(torrentEngine = engine).also { runBlocking { it.prefs.set(TorrentsOnPref, on) } }

    private fun model(lib: TestGraph) = TorrentsViewModel(lib.get(), lib.get(), lib.get(), lib.prefs, ContentGateUseCase(lib.prefs, lib.get()), SavedStateHandle())

    private fun ComposeUiTest.section(lib: TestGraph) = setContent {
        TestHost(lib, shell = testShell()) { TorrentsScreen(420.dp, SectionBar("Torrents", null), remember { model(lib) }) }
    }

    private fun ComposeUiTest.dialog(lib: TestGraph, request: TorrentRequest) = setContent {
        TestHost(lib, shell = testShell()) {
            val model = remember { model(lib) }
            val state by model.uiState.collectAsStateWithLifecycle()
            AddTorrentDialog(state, model.events, request, { id, title -> opened += id to title }) {}
        }
    }

    private fun ComposeUiTest.page(lib: TestGraph) = setContent {
        val route = SeriesRoute(TORRENT_SOURCE, link.id, link.name)
        TestHost(lib, shell = testShell()) { SeriesScreen(route, {}, onBack = { opened += "back" to null }, viewModel = remember { testSeriesViewModel(lib, route) }) }
    }

    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)
    private fun ComposeUiTest.has(m: SemanticsMatcher) = onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    @Test fun whileOffItSaysWhatOthersSeeAndTurnsOnByChoice() = runComposeUiTest(420, 900) {
        val lib = library(on = false)
        section(lib)
        waitFor(hasText("Others can see your IP address"))
        assertTrue(!has(hasTestTag("create-fab")))
        onNode(hasText("Only with proxy or tunnel")).performClick()
        waitUntil(timeoutMillis = 10_000) { runBlocking { lib.prefs.pref(TorrentsRoutedOnlyPref).first() } }
        onNode(hasTestTag("torrents-turn-on")).performClick()
        waitFor(hasText("No torrents yet"))
        assertTrue(runBlocking { lib.prefs.pref(TorrentsOnPref).first() })
        assertEquals(0, engine.starts)
    }

    @Test fun aPastedLinkIsAddedAndNothingConnectsYet() = runComposeUiTest(textDialogWidth, 900) {
        val lib = library()
        section(lib)
        waitFor(hasTestTag("create-fab"))
        onNode(hasTestTag("create-fab")).performClick()
        onNode(hasTestTag("torrent-add")).assertIsNotEnabled()
        onNode(hasTestTag("torrent-link")).performTextInput("https://example.com")
        waitFor(hasText("This is not a magnet link"))
        onNode(hasTestTag("torrent-add")).assertIsNotEnabled()
        onNode(hasTestTag("torrent-link")).performTextReplacement(magnet)
        onNode(hasTestTag("torrent-add")).assertIsEnabled().performClick()
        waitFor(hasTestTag("torrent-row") and hasText("Harbor Lights"))
        assertTrue(has(hasText("File list not known yet")))
        assertEquals(0, engine.starts)
    }

    @Test fun aLinkFromAnotherAppOnlyFillsInTheDialog() = runComposeUiTest(textDialogWidth, 900) {
        val lib = library()
        dialog(lib, TorrentRequest.Link(magnet))
        waitFor(hasTestTag("torrent-link") and hasText(magnet))
        assertEquals(emptyList(), runBlocking { lib.get<AddedTorrents>().all.first() })
        onNode(hasTestTag("torrent-add")).performClick()
        waitUntil(timeoutMillis = 10_000) { opened.isNotEmpty() }
        assertEquals(link.id to link.name, opened.single())
    }

    @Test fun aFileFromAnotherAppIsAddedByItsName() = runComposeUiTest(420, 900) {
        val lib = library()
        dialog(lib, TorrentRequest.File("tide.torrent", film))
        waitFor(hasText("tide.torrent"))
        onNode(hasTestTag("torrent-add")).performClick()
        waitUntil(timeoutMillis = 10_000) { opened.isNotEmpty() }
        assertEquals("The Long Tide", runBlocking { lib.get<AddedTorrents>().torrent(opened.single().first).first() }?.title?.substringBefore(" (")?.removeSuffix(" 2024"))
    }

    @Test fun aFileThatIsNoTorrentSaysSo() = runComposeUiTest(420, 900) {
        val lib = library()
        dialog(lib, TorrentRequest.File("notes.torrent", "x".encodeUtf8()))
        waitFor(hasText("notes.torrent"))
        onNode(hasTestTag("torrent-add")).performClick()
        waitFor(hasText("This file is not a torrent, or it is too large"))
        assertTrue(opened.isEmpty())
    }

    // why: a device whose library does not load finds that out at the first use of it
    @Test fun aFileIsNotBlamedForAnEngineThatIsNotThere() = runComposeUiTest(420, 900) {
        engine.failure = TorrentsUnavailableException()
        dialog(library(), TorrentRequest.File("tide.torrent", film))
        waitFor(hasText("tide.torrent"))
        onNode(hasTestTag("torrent-add")).performClick()
        waitFor(hasText("This version of Tyba cannot open torrents."))
        assertTrue(opened.isEmpty())
    }

    @Test fun aFileThatCouldNotBeReadCannotBeAdded() = runComposeUiTest(420, 900) {
        dialog(library(), TorrentRequest.File("big.torrent", null))
        waitFor(hasText("This file is not a torrent, or it is too large"))
        onNode(hasTestTag("torrent-add")).assertIsNotEnabled()
    }

    @Test fun aLinkThatArrivesWhileTorrentsAreOffAsksToTurnThemOnFirst() = runComposeUiTest(textDialogWidth, 900) {
        val lib = library(on = false)
        dialog(lib, TorrentRequest.Link(magnet))
        waitFor(hasText("Others can see your IP address"))
        assertTrue(!has(hasTestTag("torrent-link")))
        onNode(hasText("Turn on torrents")).performClick()
        waitFor(hasTestTag("torrent-link") and hasText(magnet))
    }

    // why: Downloads and History hide a torrent there too, and the list told of it all the same
    @Test fun aLimitThatHidesTorrentsHidesTheListToo() = runComposeUiTest(420, 900) {
        val lib = library()
        runBlocking {
            lib.get<AddedTorrents>().add(link)
            lib.prefs.set(MaxContentRatingPref, ContentRating.SAFE)
        }
        section(lib)
        waitFor(hasTestTag("gate-empty"))
        assertTrue(!has(hasTestTag("torrent-row")))
        runBlocking { lib.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE) }
        waitFor(hasTestTag("torrent-row") and hasText("Harbor Lights"))
    }

    @Test fun theListIsSearchedNarrowedAndRemovedFrom() = runComposeUiTest(420, 900) {
        val lib = library()
        runBlocking {
            val added = lib.get<AddedTorrents>()
            added.add(film)
            added.add(link)
            added.search(link.id)
            added.torrent(link.id).first { it?.content != null }
        }
        section(lib)
        waitFor(hasTestTag("torrent-row") and hasText("Harbor Lights"))
        waitFor(hasText("2 episodes", substring = true))
        onNode(hasText("Videos")).performClick()
        waitUntilDoesNotExist(hasTestTag("torrent-row") and hasText("Harbor Lights"), 10_000)
        onNode(hasText("All")).performClick()
        waitFor(hasTestTag("torrent-row") and hasText("Harbor Lights"))
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("torrent-row") and hasText("Harbor Lights"))).performClick()
        onNode(hasText("Remove torrent")).performClick()
        waitFor(hasText("Harbor Lights", substring = true) and hasAnyAncestor(isDialog()))
        onNode(hasText("Remove torrent") and hasClickAction()).performClick()
        waitUntilDoesNotExist(hasTestTag("torrent-row") and hasText("Harbor Lights"), 10_000)
    }

    @Test fun thePageLooksForTheFilesAndShowsThemAsEpisodes() = runComposeUiTest(420, 2400) {
        val lib = library()
        runBlocking { lib.get<AddedTorrents>().add(link) }
        page(lib)
        waitFor(hasText("Other files"))
        waitFor(hasTestTag("detail-primary"))
        assertTrue(!has(hasText("Follow")))
        onNode(hasText("Other files")).performClick()
        waitFor(hasText("readme", substring = true))
    }

    @Test fun aWidePageOffersDownloadsAndNoGroupingOfItsOwn() = runComposeUiTest(1200, 1600) {
        val lib = library()
        runBlocking { lib.get<AddedTorrents>().add(link) }
        page(lib)
        waitFor(hasTestTag("group-heading"))
        waitFor(hasText("Other files"))
        assertTrue(!has(hasTestTag("group-organize")))
        waitFor(hasTestTag("group-download"))
    }

    @Test fun whatIsSharedSaysHowFarAndStops() = runComposeUiTest(420, 900) {
        val lib = library()
        runBlocking { lib.get<AddedTorrents>().add(link) }
        section(lib)
        waitFor(hasTestTag("torrent-row"))
        val downloads = DownloadManager(lib, FakeDownloadHost()).apply { start() }
        runBlocking { downloads.download(PlayItem(TORRENT_SOURCE, "${link.id}/H/Harbor.Lights.S01E01.mkv", ContentType.VIDEO, "Harbor Lights", link.magnet)) }
        waitFor(hasText("On this device · sharing 0.0 of 1.0", substring = true))
        engine.report(link.id, TorrentStatus(uploaded = 12))
        waitFor(hasText("On this device · sharing 0.6 of 1.0", substring = true))
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("torrent-row"))).performClick()
        onNode(hasText("Stop sharing")).performClick()
        waitUntilDoesNotExist(hasText("sharing", substring = true), 10_000)
        assertTrue(!engine.isRunning)
    }

    @Test fun thePageSaysThatTorrentsAreOff() = runComposeUiTest(420, 1200) {
        val lib = library(on = false)
        runBlocking { lib.get<AddedTorrents>().add(link) }
        page(lib)
        waitFor(hasText("Torrents are off"))
        assertTrue(!has(hasTestTag("detail-primary")))
        assertEquals(0, engine.starts)
    }

    @Test fun aDeviceWithoutAnEngineIsNotToldToTurnTorrentsOn() = runComposeUiTest(420, 1200) {
        val lib = testGraph(torrentEngine = null)
        runBlocking { lib.get<AddedTorrents>().add(link) }
        page(lib)
        waitFor(hasText("This version of Tyba cannot open torrents."))
        assertTrue(!has(hasText("Torrents are off")))
    }

    @Test fun thePageOfATorrentThatIsNotHereSaysSoAndFindsItOnceItIsAdded() = runComposeUiTest(420, 2400) {
        val lib = library()
        page(lib)
        waitFor(hasText("This torrent is not on this device"))
        assertTrue(!has(hasText("Looking for the file list")))
        runBlocking { lib.get<AddedTorrents>().add(link) }
        waitFor(hasText("Other files"))
    }

    @Test fun aTorrentThatOnlyTheHistoryKnowsIsAddedByAsking() = runComposeUiTest(420, 2400) {
        val lib = library()
        // As sync leaves it on a device that never added the torrent
        runBlocking { lib.db.history().upsert(HistoryEntry(TORRENT_SOURCE, "${link.id}/a.mkv", ContentType.VIDEO, "a", link.magnet, lastWatchedAtMillis = 1, entry = EntryRef(link.id, "a", "files"))) }
        page(lib)
        waitFor(hasText("Your history or your library keeps its link. Add it to look for its files."))
        assertEquals(0, engine.starts)
        onNode(hasText("Add torrent")).performClick()
        waitFor(hasText("Other files"))
    }

    @Test fun aNameFromAnotherAppIsCleaned() = runComposeUiTest(420, 900) {
        dialog(library(), TorrentRequest.File("gpj\u202E.torrent", film))
        waitFor(hasText("gpj .torrent"))
    }

    @Test fun thePageSaysThatTheEngineFailedAndTriesAgain() = runComposeUiTest(420, 1200) {
        // An engine that knows no such torrent fails to open it
        val lib = testGraph(torrentEngine = FakeTorrentEngine())
        runBlocking {
            lib.prefs.set(TorrentsOnPref, true)
            lib.get<AddedTorrents>().add(link)
        }
        page(lib)
        waitFor(hasText("The file list could not be opened"))
        onNode(hasText("Try again")).performClick()
        waitFor(hasText("The file list could not be opened"))
    }

    @Test fun thePageForgetsTheTorrentAfterAsking() = runComposeUiTest(420, 2400) {
        val lib = library()
        runBlocking { lib.get<AddedTorrents>().add(link) }
        page(lib)
        waitFor(hasText("Other files"))
        onAllNodes(hasContentDescription("More options"))[0].performClick()
        onNode(hasText("Remove torrent")).performClick()
        waitFor(hasText("To open it again", substring = true))
        onNode(hasText("Remove torrent") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 10_000) { opened.isNotEmpty() }
        assertEquals(emptyList(), runBlocking { lib.get<AddedTorrents>().all.first() })
    }
}
