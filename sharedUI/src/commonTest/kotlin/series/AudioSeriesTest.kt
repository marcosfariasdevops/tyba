package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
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

/** docs/ui.md: what is listened to has its tracks, episodes or parts as numbered rows with their length, and says only what its source gave. */
@OptIn(ExperimentalTestApi::class)
class AudioSeriesTest : UiTest() {
    private val played = mutableListOf<PlayItem>()

    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private fun graph(series: String, items: String): TestGraph {
        val lib = testGraph()
        val manifest = """{"id":"$SRC","name":"A","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["a.test"],"capabilities":["detail"]}"""
        val code = """
const entry = (section, number) => ({ seriesId: "w", seriesTitle: "Work", sectionId: "s" + section, section, number });
globalThis.extension = {
  async series(id) { return { id, title: "Work", url: "https://a.test/w", $series }; },
  async section(seriesId, sectionId) { const s = Number(sectionId.slice(1)); return { items: $items }; } };"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("a.test")) }
        return lib
    }

    private val album = """type: "music", sections: [{ id: "s1", title: "Disc one", number: 1 }, { id: "s2", title: "Disc two", number: 2 }]"""
    private val tracks = """[1, 2].map((n) => ({ id: "t" + s + n, type: "music", title: "Song " + s + n, url: "https://a.test/" + s + n, durationSeconds: 200, entry: entry(s, n) }))"""
    private val show = """type: "podcast", sections: [{ id: "s1", title: "Episodes", number: 1 }]"""
    private val episodes = """[1, 2].map((n) => ({ id: "e" + n, type: "podcast", title: "Talk " + n, url: "https://a.test/" + n, durationSeconds: 1800, entry: entry(1, n) }))"""
    private val audiobook = """type: "audiobook", sections: [{ id: "s1", title: "", number: 1 }]"""
    private val parts = """[1, 2].map((n) => ({ id: "b" + n, type: "audiobook", title: "Part " + n, url: "https://a.test/" + n, durationSeconds: n === 1 ? 600 : undefined, narrators: ["Nora Voice"], entry: entry(1, n) }))"""

    private fun ComposeUiTest.open(lib: TestGraph) = setContent {
        TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute(SRC, "w"), { played += it }, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute(SRC, "w")) }) }
    }

    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)
    private fun row(title: String) = hasContentDescription(title, substring = true)

    @Test fun anAlbumHasItsDiscsBesideAboutAndItsTracksUnderThem() = runComposeUiTest(420, 2000) {
        open(graph(album, tracks))
        waitFor(row("Song 11"))
        onAllNodesWithTag("detail-section").assertCountEquals(2)
        onNodeWithTag("detail-tab-about").assertExists()
        onNode(row("Song 11") and row("3:20")).assertExists()
        onAllNodesWithTag("chapter-number", useUnmergedTree = true).assertCountEquals(2)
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

    @Test fun aPodcastSaysHowMuchThereIsAndWhereItGoesOn() = runComposeUiTest(420, 2000) {
        val lib = graph(show, episodes)
        val second = PlayItem(SRC, "e2", ContentType.PODCAST, "Talk 2", "https://a.test/2", durationSeconds = 1800, entry = EntryRef("w", "Work", "s1", 1, 2.0))
        runBlocking { lib.history.recordProgress(second, 600_000, 1_800_000, live = false) }
        open(lib)
        waitFor(hasText("2 episodes · 1:00:00", substring = true))
        waitFor(hasTestTag("detail-primary") and hasText("Continue listening · E2"))
        onNode(hasText("Resumes at 10:00 of 30:00")).assertExists()
        onNode(row("Talk 2") and row("10:00 of 30:00")).assertExists()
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
        waitFor(hasText("Resumes at 10:00 of 30:00"))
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
}
