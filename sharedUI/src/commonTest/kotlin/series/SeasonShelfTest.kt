package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** docs/library.md: a video series' seasons are a shelf like a comic's volumes, and only the chosen season's episodes are listed. */
@OptIn(ExperimentalTestApi::class)
class SeasonShelfTest : UiTest() {
    // why: no artwork URLs, so no test outside the App creates Coil's singleton loader before the App's tests set theirs
    private val code = """
const ep = (s, n) => ({ id: "e" + s + "-" + n, type: "video", title: "Episode " + s + "-" + n, url: "https://v.test/" + s + "/" + n,
  entry: { seriesId: "a", seriesTitle: "Anime", sectionId: "s" + s, section: s, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Anime", url: "https://v.test/a", type: "video", sections: [
    { id: "s1", title: "", number: 1, entryCount: 2 },
    { id: "s2", title: "", number: 2, entryCount: 3 } ] }; },
  async section(seriesId, sectionId) { return sectionId === "s1" ? { items: [ep(1, 1), ep(1, 2)] } : { items: [ep(2, 1), ep(2, 2), ep(2, 3)] }; } };"""

    // why: the source's own terms and a release group
    private val arcsCode = """
const ep = (a, n) => ({ id: "a" + a + "-" + n, type: "video", title: "Part " + a + "-" + n, url: "https://v.test/" + a + "/" + n, group: "Harbor Subs",
  entry: { seriesId: "a", seriesTitle: "Anime", sectionId: "a" + a, section: a, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Anime", url: "https://v.test/a", type: "video", sectionLabel: "arc", entryLabel: "chapter", sections: [
    { id: "a1", title: "", number: 1, entryCount: 1 },
    { id: "a2", title: "", number: 2, entryCount: 1 } ] }; },
  async section(seriesId, sectionId) { return { items: [ep(Number(sectionId.slice(1)), 1)] }; } };"""

    private val db = testDatabase()

    // why: one section of one season, the case that used to show a plain list
    private val oneSeasonCode = """
const ep = (n) => ({ id: "e1-" + n, type: "video", title: "Episode 1-" + n, url: "https://v.test/1/" + n,
  entry: { seriesId: "a", seriesTitle: "Anime", sectionId: "s1", section: 1, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Anime", url: "https://v.test/a", type: "video", sections: [ { id: "s1", title: "", number: 1, entryCount: 3 } ] }; },
  async section() { return { items: [ep(1), ep(2), ep(3)] }; } };"""

    private fun seededGraph(code: String = this.code): TestGraph {
        val lib = testGraph(db)
        val mb = """{"id":"v.ext","name":"V","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["v.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("v.test")) }
        return lib
    }

    private fun ComposeUiTest.show(lib: TestGraph) = setContent {
        TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) }
    }

    private fun watched(s: Int, n: Int, finished: Boolean, positionMillis: Long = 0) = runBlocking {
        db.history().upsert(
            HistoryEntry("v.ext", "e$s-$n", ContentType.VIDEO, "Episode $s-$n", "https://v.test/$s/$n", positionMillis = positionMillis, durationMillis = 1_440_000, lastWatchedAtMillis = n.toLong(), finished = finished, entry = EntryRef("a", "Anime", "s$s", s, n.toDouble())),
        )
    }

    @Test fun theSeasonsAreAShelfAndPickingOneListsItsEpisodes() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-2", substring = true), 5_000)
        onNodeWithTag("volume-s1").assertIsSelected()
        waitUntilAtLeastOneExists(hasText("Season 2"), 5_000)
        waitUntilAtLeastOneExists(hasText("Download season"), 5_000)
        onNodeWithTag("volume-s2").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Episode 2-3", substring = true), 5_000)
        onNodeWithTag("volume-s2").assertIsSelected()
    }

    @Test fun itOpensOnTheSeasonBeingWatchedAndCountsWhatIsWatched() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        watched(2, 1, finished = true)
        watched(2, 2, finished = false)
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Episode 2-2", substring = true), 5_000)
        onNodeWithTag("volume-s2").assertIsSelected()
        waitUntilAtLeastOneExists(hasText("1/3"), 5_000)
    }

    @Test fun theOnlySeasonIsNamedByItsHeadingWithoutAShelf() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(oneSeasonCode)
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-3", substring = true), 5_000)
        waitUntilAtLeastOneExists(hasText("Season 1"), 5_000)
        onNodeWithTag("volume-shelf").assertDoesNotExist()
    }

    @Test fun onAWidePageTheSeasonsAndTheEpisodesShareTheMainPane() = runComposeUiTest(1300, 900) {
        val lib = seededGraph()
        setContent { TestHost(lib, shell = testShell(rail = true, large = true)) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-1", substring = true), 5_000)
        waitUntilAtLeastOneExists(hasTestTag("volume-s2") and hasAnyAncestor(hasTestTag("series-main-pane")), 5_000)
    }

    @Test fun seasonsWithoutArtOfTheirOwnAreNamedAndNotDrawnAsCovers() = runComposeUiTest(420, 2000) {
        show(seededGraph())
        waitUntilAtLeastOneExists(hasTestTag("volume-s2"), 5_000)
        onNodeWithTag("volume-shelf").assertExists()
        onNodeWithTag("volume-cover-s1", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("volume-new").assertDoesNotExist()
    }

    @Test fun theEpisodePartWatchedSaysWhereItResumes() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        watched(2, 2, finished = false, positionMillis = 750_000)
        show(lib)
        waitUntilAtLeastOneExists(hasText("Continue watching · S2 E2", substring = true), 5_000)
        waitUntilAtLeastOneExists(hasText("Resumes at 12:30 of 24:00"), 5_000)
        waitUntilAtLeastOneExists(hasContentDescription("Episode 2-2", substring = true) and hasContentDescription("12:30 of 24:00", substring = true), 5_000)
    }

    @Test fun anEpisodeWatchedToTheEndGoesOnToTheNextOneFromItsStart() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        watched(2, 1, finished = true, positionMillis = 1_440_000)
        show(lib)
        waitUntilAtLeastOneExists(hasText("Continue watching · S2 E2", substring = true), 5_000)
        waitUntilAtLeastOneExists(hasText("Finished: 1 of 5 episodes"), 5_000)
        onNode(hasText("Resumes at", substring = true)).assertDoesNotExist()
    }

    @Test fun aSourceThatNamesArcsIsShownInItsOwnWords() = runComposeUiTest(420, 2000) {
        show(seededGraph(arcsCode))
        waitUntilAtLeastOneExists(hasText("Arc 2"), 5_000)
        waitUntilAtLeastOneExists(hasText("Download arc"), 5_000)
        onNode(hasContentDescription("Arc options")).assertExists()
        waitUntilAtLeastOneExists(hasText("1 chapter", substring = true), 5_000)
        waitUntilAtLeastOneExists(hasContentDescription("Part 1-1", substring = true) and hasContentDescription("Harbor Subs", substring = true), 5_000)
    }

    @Test fun thePickedSeasonStaysPickedOverAResize() = runComposeUiTest(1300, 1400) {
        val lib = seededGraph()
        var width by mutableIntStateOf(420)
        setContent {
            TestHost(lib, shell = testShell()) {
                Box(Modifier.width(width.dp).fillMaxHeight()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("volume-s2"), 5_000)
        onNodeWithTag("volume-s2").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Episode 2-3", substring = true), 5_000)
        listOf(1300, 420).forEach {
            width = it
            waitForIdle()
            onNodeWithTag("volume-s2").assertIsSelected()
            waitUntilAtLeastOneExists(hasContentDescription("Episode 2-3", substring = true), 5_000)
        }
    }
}
