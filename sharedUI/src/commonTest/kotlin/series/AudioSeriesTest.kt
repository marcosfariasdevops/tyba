package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPlayingNow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayingNow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayingState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SRC = "a.ext"

/** docs/ui.md: what is listened to has its tracks, episodes or parts as rows with a play button of their own, and says only what its source gave. */
@OptIn(ExperimentalTestApi::class)
class AudioSeriesTest : UiTest() {
    private val played = mutableListOf<PlayItem>()

    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private fun graph(series: String, items: String, next: String = "undefined"): TestGraph {
        val lib = testGraph()
        val manifest = """{"id":"$SRC","name":"A","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["a.test"],"capabilities":["detail"]}"""
        val code = """
const entry = (section, number) => ({ seriesId: "w", seriesTitle: "Work", sectionId: "s" + section, section, number });
globalThis.extension = {
  async series(id) { return { id, title: "Work", url: "https://a.test/w", $series }; },
  async section(seriesId, sectionId, cursor) { const s = Number(sectionId.slice(1)); return { items: $items, nextCursor: $next }; } };"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("a.test")) }
        return lib
    }

    private val album = """type: "music", sections: [{ id: "s1", title: "Disc one", number: 1 }, { id: "s2", title: "Disc two", number: 2 }]"""
    private val tracks = """[1, 2].map((n) => ({ id: "t" + s + n, type: "music", title: "Song " + s + n, url: "https://a.test/" + s + n, durationSeconds: 200, entry: entry(s, n) }))"""
    private val show = """type: "podcast", sections: [{ id: "s1", title: "Episodes", number: 1 }]"""
    private val episodes = """[1, 2].map((n) => ({ id: "e" + n, type: "podcast", title: "Talk " + n, url: "https://a.test/" + n, durationSeconds: 1800, entry: entry(1, n) }))"""
    private val audiobook = """type: "audiobook", sections: [{ id: "s1", title: "", number: 1 }]"""
    private val parts = """[1, 2].map((n) => ({ id: "b" + n, type: "audiobook", title: "Part " + n, url: "https://a.test/" + n, durationSeconds: n === 1 ? 600 : undefined, narrators: ["Nora Voice"], entry: entry(1, n) }))"""

    private fun ComposeUiTest.open(lib: TestGraph, playing: PlayingNow = PlayingNow(), gate: ContentGate = ContentGate()) = setContent {
        TestHost(lib, shell = testShell()) {
            CompositionLocalProvider(LocalPlayingNow provides playing, LocalContentGate provides gate) {
                SeriesScreen(SeriesRoute(SRC, "w"), { played += it }, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "w")) })
            }
        }
    }

    private fun talk(n: Int) = PlayItem(SRC, "e$n", ContentType.PODCAST, "Talk $n", "https://a.test/$n", durationSeconds = 1800, entry = EntryRef("w", "Work", "s1", 1, n.toDouble()))

    // why: eight pages of forty talks, so the list on the page reads only its first ones and Continue stops before the last
    private val manyTalks = Array(40) { "$it" }.joinToString(prefix = "[", postfix = "]") + """.map((i) => 40 * (Number(cursor || 1) - 1) + i + 1)
        .map((n) => ({ id: "e" + n, type: "podcast", title: "Talk " + n, url: "https://a.test/" + n, entry: entry(1, n) }))"""
    private val eightPages = "Number(cursor || 1) < 8 ? String(Number(cursor || 1) + 1) : undefined"

    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)

    // why: the row's play button and its menu name the entry too
    private fun row(title: String) = (hasTestTag("audio-row") or hasTestTag("audio-current")) and hasContentDescription(title, substring = true)

    @Test fun anAlbumHasItsDiscsBesideAboutAndItsTracksUnderThem() = runComposeUiTest(420, 2000) {
        open(graph(album, tracks))
        waitFor(row("Song 11"))
        onAllNodesWithTag("detail-section").assertCountEquals(2)
        onNodeWithTag("detail-tab-about").assertExists()
        onNode(row("Song 11") and row("3:20")).assertExists()
        onAllNodesWithTag("audio-play").assertCountEquals(2)
        // why: an album's tracks are few and play in their order
        onNodeWithTag("volume-sort").assertDoesNotExist()
        onNode(hasTestTag("detail-section") and hasText("Disc two")).performClick()
        waitFor(row("Song 21"))
        waitUntilDoesNotExist(row("Song 11"), 10_000)
        // why: with a second disc still to list, the page does not know how many tracks there are
        onNode(hasText(" tracks", substring = true)).assertDoesNotExist()
    }

    @Test fun anAlbumIsPlayedOrShuffledAndNotFollowed() = runComposeUiTest(420, 2000) {
        val lib = graph(album, tracks)
        open(lib)
        waitFor(row("Song 11"))
        onNodeWithTag("detail-follow").assertDoesNotExist()
        onNodeWithTag("detail-primary").assertTextEquals("Play").performClick()
        runOnIdle { assertEquals(listOf("t11"), played.map { it.itemId }) }
        onNodeWithTag("detail-secondary").assertTextEquals("Shuffle").performClick()
        waitUntil(timeoutMillis = 10_000) { played.size == 2 }
        val queued = runBlocking { lib.queueRepository.queue().first() }.map { it.itemId }
        assertEquals(setOf("t11", "t12"), (queued + played.last().itemId).toSet())
    }

    @Test fun continueLooksForTheEntryAfterAFinishedOneThatIsManyPagesAway() = runComposeUiTest(420, 900) {
        val lib = graph(show, manyTalks, eightPages)
        runBlocking { lib.history.markWatched(talk(280)) }
        open(lib)
        waitFor(hasTestTag("detail-primary") and hasText("E280", substring = true))
        onNodeWithTag("detail-primary").performClick()
        waitUntil(timeoutMillis = 10_000) { played.isNotEmpty() }
        assertEquals(listOf("e281"), played.map { it.itemId })
    }

    @Test fun continueDoesNotOpenTheLastEntryAgain() = runComposeUiTest(420, 900) {
        val lib = graph(show, manyTalks, eightPages)
        runBlocking { lib.history.markWatched(talk(320)) }
        val notices = SnackbarHostState()
        setContent {
            TestHost(lib, shell = testShell()) {
                CompositionLocalProvider(LocalNotices provides Notices(notices, rememberCoroutineScope())) {
                    SeriesScreen(SeriesRoute(SRC, "w"), { played += it }, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "w")) })
                }
            }
        }
        waitFor(hasTestTag("detail-primary") and hasText("E320", substring = true))
        onNodeWithTag("detail-primary").performClick()
        waitUntil(timeoutMillis = 10_000) { notices.currentSnackbarData?.visuals?.message == "Nothing comes after the last one you finished" }
        assertEquals(emptyList(), played)
    }

    @Test fun aPodcastSaysHowMuchThereIsAndWhereItGoesOn() = runComposeUiTest(420, 2000) {
        val lib = graph(show, episodes)
        runBlocking { lib.history.recordProgress(talk(2), 600_000, 1_800_000, live = false) }
        open(lib)
        waitFor(hasText("0 of 2 episodes"))
        // why: it is not followed, so nothing says how often it comes
        onNode(hasText("Podcast", substring = true) and hasText("1:00:00", substring = true)).assertExists()
        waitFor(hasTestTag("detail-primary") and hasText("Continue · E2, 10:00"))
        onNode(row("Talk 2") and row("20 min left")).assertExists()
        onNode(hasTestTag("audio-current") and row("Talk 2")).assertExists()
        onNodeWithTag("detail-follow").assertExists()
        // why: rows of one kind have one layout, so there is no View button
        onNode(hasContentDescription("View")).assertDoesNotExist()
    }

    @Test fun theButtonSaysWhereAnEpisodeOfASeasonNotShownGoesOn() = runComposeUiTest(420, 2000) {
        val lib = graph("""type: "podcast", sections: [{ id: "s1", title: "First", number: 1 }, { id: "s2", title: "Second", number: 2 }]""", """[{ id: "e" + s, type: "podcast", title: "Talk " + s, url: "https://a.test/" + s, durationSeconds: 1800, entry: entry(s, 1) }]""")
        val second = PlayItem(SRC, "e2", ContentType.PODCAST, "Talk 2", "https://a.test/2", durationSeconds = 1800, entry = EntryRef("w", "Work", "s2", 2, 1.0))
        runBlocking { lib.history.recordProgress(second, 600_000, 1_800_000, live = false) }
        open(lib)
        waitFor(row("Talk 1"))
        waitFor(hasTestTag("detail-primary") and hasText("Continue · S2 E1, 10:00"))
        onNode(row("Talk 2")).assertDoesNotExist()
    }

    @Test fun anAudiobookNamesItsNarratorAndLeavesOutALengthItDoesNotKnow() = runComposeUiTest(420, 2000) {
        open(graph(audiobook, parts))
        waitFor(hasText("2 chapters", substring = true))
        waitFor(hasTestTag("detail-primary") and hasText("Start listening · Ch. 1"))
        onNode(hasText("10:00", substring = true)).assertDoesNotExist()
        onNodeWithTag("detail-tab-about").performClick()
        waitFor(hasText("Nora Voice", substring = true))
    }

    @Test fun aBlurredRowsButtonSaysSoAsTheRowDoes() = runComposeUiTest(420, 2000) {
        open(graph(show, episodes), gate = ContentGate(sfwMode = true, adultSources = setOf(SRC)))
        waitFor(row("Adult content, blurred"))
        onAllNodesWithTag("audio-play")[0].assertContentDescriptionEquals("Play Adult content, blurred")
    }

    @Test fun aRowPlaysFromItsOwnButton() = runComposeUiTest(420, 2000) {
        open(graph(show, episodes))
        waitFor(row("Talk 2"))
        onAllNodesWithTag("audio-play")[1].assertContentDescriptionEquals("Play Talk 2").performClick()
        runOnIdle { assertEquals(listOf("e2"), played.map { it.itemId }) }
    }

    @Test fun theEpisodeInThePlayerIsLitAndPausedFromItsRow() = runComposeUiTest(420, 2000) {
        val lib = graph(show, episodes)
        runBlocking { lib.history.recordProgress(talk(2), 600_000, 1_800_000, live = false) }
        var toggled = 0
        val started = mutableListOf<String>()
        open(lib, PlayingNow(talk(1), PlayingState.PLAYING, toggle = { toggled++ }, play = { started += it.itemId }))
        waitFor(hasTestTag("audio-current") and row("Talk 1"))
        // why: one row is lit, and the one the page would go on with gives way to the one playing
        onAllNodesWithTag("audio-current").assertCountEquals(1)
        onAllNodesWithTag("audio-play")[0].assertContentDescriptionEquals("Pause Talk 1").performClick()
        onAllNodesWithTag("audio-play")[1].performClick()
        runOnIdle {
            assertEquals(1, toggled)
            assertEquals(listOf("e2"), started)
            assertEquals(emptyList(), played)
        }
    }

    @Test fun aRowSaysThatItsEpisodeLoads() = runComposeUiTest(420, 2000) {
        var toggled = 0
        open(graph(show, episodes), PlayingNow(talk(1), PlayingState.LOADING, toggle = { toggled++ }))
        waitFor(hasContentDescription("Loading Talk 1"))
        onAllNodesWithTag("audio-play")[0].performClick()
        runOnIdle { assertEquals(0, toggled) }
    }

    @Test fun aPageThatFailsKeepsTheWayToTheRest() = runComposeUiTest(420, 2000) {
        val failing = """cursor ? (() => { throw new Error("down"); })() : $episodes"""
        open(graph(show, failing, next = "\"p2\""))
        waitFor(hasText("down", substring = true))
        onNode(hasText("Loaded so far: 2 episodes")).assertExists()
        onNodeWithTag("entry-load-all").performClick()
        waitFor(hasTestTag("entry-load-all"))
        onNode(row("Talk 1")).assertExists()
    }

    @Test fun aPodcastsEpisodesAreFilteredSearchedAndTurnedAround() = runComposeUiTest(420, 2000) {
        val lib = graph(show, episodes)
        runBlocking { lib.history.markWatched(talk(1)) }
        open(lib)
        waitFor(row("Talk 1"))
        onNodeWithTag("entry-unfinished").assertTextEquals("Not played").performClick()
        waitUntilDoesNotExist(row("Talk 1"), 10_000)
        onNodeWithTag("entry-unfinished").performClick()
        waitFor(row("Talk 1"))
        onNodeWithTag("volume-sort").performClick()
        onNodeWithTag("entry-newest").performClick()
        waitUntil(timeoutMillis = 10_000) { onNode(row("Talk 2")).getBoundsInRoot().top < onNode(row("Talk 1")).getBoundsInRoot().top }
        onNodeWithTag("volume-tools").performClick()
        onNodeWithTag("entry-search").performTextInput("no such")
        waitUntilDoesNotExist(row("Talk 2"), 10_000)
        onNode(hasText("Clear", substring = true) and hasClickAction()).performClick()
        waitFor(row("Talk 2"))
    }

    @Test fun aPodcastsEpisodesAreDownloadedFromASheet() = runComposeUiTest(420, 2000) {
        open(graph(show, episodes))
        waitFor(row("Talk 1"))
        onNode(hasContentDescription("Download…") and hasClickAction()).performClick()
        waitFor(hasTestTag("series-download-sheet"))
        onNode(hasText("Not played") and hasAnyAncestor(hasTestTag("series-download-sheet"))).assertExists()
    }
}
