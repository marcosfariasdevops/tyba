package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesBody
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesItemsUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeDialogs
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VolumeEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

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

    // why: the source says no season at all, so the app makes them
    private val seasonlessCode = """
const ep = (n) => ({ id: "e" + n, type: "video", title: "Episode " + n, url: "https://v.test/" + n, entry: { seriesId: "a", seriesTitle: "Anime", sectionId: "all", number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Anime", url: "https://v.test/a", type: "video", sections: [ { id: "all", title: "Episodes", entryCount: 3 } ] }; },
  async section() { return { items: [ep(1), ep(2), ep(3)] }; } };"""

    private fun seededGraph(code: String = this.code): TestGraph {
        val lib = testGraph(db)
        val mb = """{"id":"v.ext","name":"V","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["v.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("v.test")) }
        return lib
    }

    // why: an adult work whose groups have a name the source wrote and one made from a number
    private fun namedCode(type: String) = """
const ep = (s, n) => ({ id: "e" + s + "-" + n, type: "$type", title: "Episode " + s + "-" + n, url: "https://v.test/" + s + "/" + n,
  entry: { seriesId: "a", seriesTitle: "Anime", sectionId: "s" + s, section: s, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Anime", url: "https://v.test/a", type: "$type", contentRating: "erotica", sections: [
    { id: "s1", title: "The Drowned Choir", number: 1, entryCount: 3 },
    { id: "s2", title: "", number: 2, entryCount: 3 } ] }; },
  async section(seriesId, sectionId) { return { items: [1, 2, 3].map((n) => ep(Number(sectionId.slice(1)), n)) }; } };"""

    // why: episode 1 in two releases, and a special the source gives no number at all
    private val releasesCode = """
const ep = (id, title, s, n, group) => ({ id, type: "video", title, url: "https://v.test/" + id, group, entry: { seriesId: "a", seriesTitle: "Anime", sectionId: s, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Anime", url: "https://v.test/a", type: "video", sections: [
    { id: "s1", title: "", number: 1, entryCount: 1 },
    { id: "sp", title: "Specials", entryCount: 1 } ] }; },
  async section(seriesId, sectionId) { return { items: sectionId === "sp" ? [ep("special", "The Lost Reel", "sp", null, null)] : [ep("e1-1", "Pilot", "s1", 1, "Harbor Subs"), ep("e1-1b", "Pilot", "s1", 1, "Pier Subs")] }; } };"""

    // why: an adult work of sections that have no number, each counting from 1
    private val numberlessCode = """
const ep = (s, n) => ({ id: s + "-" + n, type: "video", title: "Episode " + n, url: "https://v.test/" + s + "/" + n, entry: { seriesId: "a", seriesTitle: "Anime", sectionId: s, number: n } });
globalThis.extension = {
  async series(id) { return { id, title: "Anime", url: "https://v.test/a", type: "video", contentRating: "erotica", sections: [ { id: "a", title: "The Drowned Choir" }, { id: "b", title: "" } ] }; },
  async section(seriesId, sectionId) { return { items: [1, 2, 3, 4].map((n) => ep(sectionId, n)) }; } };"""

    // why: no entry has a number, so only the app's own blocks group them
    private val unnumberedCode = """
globalThis.extension = {
  async series(id) { return { id, title: "Anime", url: "https://v.test/a", type: "video", sections: [ { id: "s1", title: "" } ] }; },
  async section() { return { items: [1, 2, 3, 4, 5, 6, 7].map((n) => ({ id: "n" + n, type: "video", title: "Reel " + n, url: "https://v.test/" + n, entry: { seriesId: "a", seriesTitle: "Anime", sectionId: "s1" } })) }; } };"""

    private val adult = ContentGate(max = ContentRating.PORNOGRAPHIC)
    private val blurredGate = adult.copy(sfwMode = true, style = SfwStyle.BLUR)

    private fun TestGraph.allow(sfw: Boolean) = runBlocking {
        prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        prefs.set(SfwModePref, sfw)
    }

    private fun ComposeUiTest.assertNowhere(vararg texts: String) = texts.forEach {
        onAllNodes(hasText(it, substring = true) or hasContentDescription(it, substring = true), useUnmergedTree = true).assertCountEquals(0)
    }

    private fun ComposeUiTest.show(lib: TestGraph, gate: ContentGate = ContentGate()) = setContent {
        TestHost(lib, shell = testShell()) {
            CompositionLocalProvider(LocalContentGate provides gate) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) }
        }
    }

    private fun ComposeUiTest.openOptions(description: String) {
        waitUntilAtLeastOneExists(hasContentDescription(description), 5_000)
        onNodeWithContentDescription(description).performClick()
    }

    // why: the shelf shows the source's seasons until the own ones are read and every episode walked, and a menu opened on one of them holds nothing of an
    // own season and closes as the walk starts on a blurred page
    private fun ComposeUiTest.awaitOwnSeason(volume: CustomVolume) = waitUntilAtLeastOneExists(hasTestTag("volume-custom:${volume.id}") and isSelected(), 5_000)

    private fun watched(s: Int, n: Int, finished: Boolean, positionMillis: Long = 0) = watched("e$s-$n", EntryRef("a", "Anime", "s$s", s, n.toDouble()), finished, positionMillis, n.toLong())

    private fun watched(id: String, entry: EntryRef, finished: Boolean, positionMillis: Long, at: Long) = runBlocking {
        db.history().upsert(
            HistoryEntry("v.ext", id, ContentType.VIDEO, id, "https://v.test/$id", positionMillis = positionMillis, durationMillis = 1_440_000, lastWatchedAtMillis = at, finished = finished, entry = entry),
        )
    }

    @Test fun theSeasonsAreAShelfAndPickingOneListsItsEpisodes() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-2", substring = true), 5_000)
        onNodeWithTag("volume-s1").assertIsSelected()
        waitUntilAtLeastOneExists(hasText("Season 2"), 5_000)
        onNodeWithTag("volume-s2").performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Episode 2-3", substring = true), 5_000)
        onNodeWithTag("volume-s2").assertIsSelected()
        openOptions("Season options")
        waitUntilAtLeastOneExists(hasText("Download season"), 5_000)
    }

    @Test fun itOpensOnTheSeasonBeingWatchedAndCountsWhatIsWatched() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        watched(2, 1, finished = true)
        watched(2, 2, finished = false)
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Episode 2-2", substring = true), 5_000)
        onNodeWithTag("volume-s2").assertIsSelected()
        waitUntilAtLeastOneExists(hasText("1 of 3"), 5_000)
    }

    @Test fun theOnlySeasonOfTheSourceIsAShelfOfOne() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(oneSeasonCode)
        setContent { TestHost(lib, shell = testShell()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-3", substring = true), 5_000)
        waitUntilAtLeastOneExists(hasTestTag("volume-volume:1") and hasText("Season 1"), 5_000)
        onNodeWithTag("volume-volume:1").assertIsSelected()
        onNodeWithTag("volume-new").assertDoesNotExist()
    }

    @Test fun aShowWithoutSeasonsIsSeasonOneAndOffersANewOne() = runComposeUiTest(420, 2000) {
        show(seededGraph(seasonlessCode))
        waitUntilAtLeastOneExists(hasTestTag("volume-block:1") and hasText("Season 1") and hasText("3 episodes"), 5_000)
        waitUntilAtLeastOneExists(hasText("E1–3 · 3 episodes"), 5_000)
        onNodeWithTag("volume-new").assertExists()
    }

    @Test fun theLastTileOfAShowWithoutSeasonsOpensTheFormOfANewOne() = runComposeUiTest(textDialogWidth, 2000) {
        show(seededGraph(seasonlessCode))
        waitUntilAtLeastOneExists(hasTestTag("volume-new"), 5_000)
        onNodeWithTag("volume-new").performClick()
        waitUntilAtLeastOneExists(hasTestTag("volume-title"), 5_000)
    }

    @Test fun theShelfTheHeadingAndTheEpisodesStartOnOneLine() = runComposeUiTest(1700, 1400) {
        val lib = seededGraph()
        var width by mutableIntStateOf(390)
        setContent {
            TestHost(lib, shell = testShell()) {
                Box(Modifier.width(width.dp).fillMaxHeight()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) }
            }
        }
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-2", substring = true), 5_000)
        for ((w, picture) in listOf(390 to "row-thumb", 700 to "card-thumb", 1700 to "card-thumb")) {
            width = w
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag(picture, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            waitForIdle()
            val cover = onNodeWithTag("volume-cover-s1", useUnmergedTree = true).getBoundsInRoot().left
            val heading = onNodeWithTag("group-heading").getBoundsInRoot().left
            val episode = onAllNodesWithTag(picture, useUnmergedTree = true).onFirst().getBoundsInRoot().left
            assertTrue(abs((cover - heading).value) <= 1f && abs((cover - episode).value) <= 1f, "$w: $cover $heading $episode")
        }
    }

    @Test fun theHeadingOrganizesAndDownloadsFromAMediumWidth() = runComposeUiTest(1300, 1400) {
        val lib = seededGraph()
        var width by mutableIntStateOf(420)
        setContent {
            TestHost(lib, shell = testShell()) {
                Box(Modifier.width(width.dp).fillMaxHeight()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) }
            }
        }
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-2", substring = true), 5_000)
        onNodeWithTag("group-organize").assertDoesNotExist()
        for (w in listOf(620, 1300)) {
            width = w
            waitUntilAtLeastOneExists(hasTestTag("group-organize"), 5_000)
            waitForIdle()
            val name = onNodeWithTag("group-heading").getBoundsInRoot()
            val organize = onNodeWithTag("group-organize").getBoundsInRoot()
            val download = onNode(hasText("Download season") and hasClickAction()).getBoundsInRoot()
            assertTrue(organize.right <= download.left && download.right <= w.dp, "$w: $organize $download")
            assertTrue(name.right <= organize.left || name.bottom <= organize.top, "$w: $name $organize")
            assertTrue(name.right - name.left >= 120.dp, "$w: $name")
        }
        onNodeWithTag("group-organize").performClick()
        waitUntilAtLeastOneExists(hasText("Organize seasons"), 5_000)
    }

    @Test fun onAWidePageTheSeasonsAndTheEpisodesShareTheMainPane() = runComposeUiTest(1300, 900) {
        val lib = seededGraph()
        setContent { TestHost(lib, shell = testShell(rail = true, large = true)) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) } }
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-1", substring = true), 5_000)
        waitUntilAtLeastOneExists(hasTestTag("volume-s2") and hasAnyAncestor(hasTestTag("series-main-pane")), 5_000)
    }

    @Test fun seasonsWithoutArtOfTheirOwnAreCoversToo() = runComposeUiTest(420, 2000) {
        show(seededGraph())
        waitUntilAtLeastOneExists(hasTestTag("volume-s2"), 5_000)
        onNodeWithTag("volume-shelf").assertExists()
        onNodeWithTag("volume-cover-s1", useUnmergedTree = true).assertExists()
        // why: the source sets the seasons, so a new one is in the menus alone
        onNodeWithTag("volume-new").assertDoesNotExist()
    }

    @Test fun theEpisodePartWatchedSaysWhereItResumes() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        watched(2, 2, finished = false, positionMillis = 750_000)
        show(lib)
        waitUntilAtLeastOneExists(hasText("Continue · S2 E2, 12:30"), 5_000)
        waitUntilAtLeastOneExists(hasContentDescription("Episode 2-2", substring = true) and hasContentDescription("11 min left", substring = true), 5_000)
    }

    @Test fun theEpisodeBeingWatchedSaysWhatIsLeftOfIt() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        watched(2, 2, finished = false, positionMillis = 750_000)
        show(lib)
        waitUntilAtLeastOneExists(hasTestTag("episode-current") and hasContentDescription("11 min left", substring = true), 5_000)
        onNodeWithTag("card-progress", useUnmergedTree = true).assertExists()
    }

    @Test fun anEpisodeOpenedButNotBegunReadsAsNotStarted() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        watched(2, 2, finished = false, positionMillis = 500)
        show(lib)
        waitUntilAtLeastOneExists(hasContentDescription("Episode 2-2", substring = true), 5_000)
        onNodeWithTag("episode-current").assertDoesNotExist()
        onNode(hasContentDescription("0:00 of", substring = true)).assertDoesNotExist()
        onNode(hasContentDescription("min left", substring = true)).assertDoesNotExist()
        onNodeWithTag("card-progress", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun episodesAreRowsOnAPhoneAndAGridOnAWidePage() = runComposeUiTest(1300, 1400) {
        val lib = seededGraph()
        var width by mutableIntStateOf(390)
        setContent {
            TestHost(lib, shell = testShell()) {
                Box(Modifier.width(width.dp).fillMaxHeight()) { SeriesScreen(SeriesRoute("v.ext", "a"), {}, onBack = {}, viewModel = remember { testSeriesViewModel(lib, SeriesRoute("v.ext", "a")) }) }
            }
        }
        fun bounds(n: Int) = onNode(hasContentDescription("Episode 1-$n", substring = true)).getBoundsInRoot()
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-2", substring = true), 5_000)
        assertTrue(bounds(1).bottom <= bounds(2).top)
        width = 1300
        waitUntil(timeoutMillis = 5_000) { bounds(1).top == bounds(2).top }
        assertTrue(bounds(1).right <= bounds(2).left)
    }

    @Test fun aPickedEpisodeIsSelectedInTheGrid() = runComposeUiTest(1300, 900) {
        show(seededGraph())
        val first = hasContentDescription("Episode 1-1", substring = true)
        waitUntilAtLeastOneExists(first, 5_000)
        onNode(first).performMouseInput { rightClick() }
        waitUntilAtLeastOneExists(hasTestTag("chapter-selection"), 5_000)
        onNode(first).assertIsSelected()
        onNode(hasContentDescription("Episode 1-2", substring = true)).performClick()
        waitUntilAtLeastOneExists(hasText("2 selected"), 5_000)
    }

    private val pilot = EntryRef("a", "Anime", "s1", 1, 1.0)

    @Test fun anEpisodesTimeIsThatOfTheReleaseWatchedLast() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(releasesCode)
        watched("e1-1", pilot, finished = false, positionMillis = 300_000, at = 1)
        watched("e1-1b", pilot, finished = false, positionMillis = 750_000, at = 2)
        show(lib)
        waitUntilAtLeastOneExists(hasText("Continue · S1 E1, 12:30"), 5_000)
        waitUntilAtLeastOneExists(hasContentDescription("Pilot", substring = true) and hasContentDescription("11 min left", substring = true), 5_000)
    }

    @Test fun anEpisodeWatchedInOneReleaseSaysNoTimeOfAnother() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(releasesCode)
        watched("e1-1b", pilot, finished = true, positionMillis = 1_440_000, at = 1)
        watched("e1-1", pilot, finished = false, positionMillis = 750_000, at = 2)
        show(lib)
        waitUntilAtLeastOneExists(hasContentDescription("Pilot", substring = true) and hasContentDescription("Watched", substring = true), 5_000)
        onNode(hasContentDescription("Pilot", substring = true) and hasContentDescription("11 min left", substring = true)).assertDoesNotExist()
    }

    @Test fun anEpisodeIsReadOutWithTheNumberItsTitleLeavesOut() = runComposeUiTest(420, 2000) {
        show(seededGraph(releasesCode))
        waitUntilAtLeastOneExists(hasTestTag("episode") and hasContentDescription("1. Pilot", substring = true), 5_000)
    }

    @Test fun aSpecialWithoutANumberIsOfferedByItsGroup() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(releasesCode)
        watched("special", EntryRef("a", "Anime", "sp", null, null), finished = false, positionMillis = 750_000, at = 1)
        show(lib)
        waitUntilAtLeastOneExists(hasText("Continue · Specials", substring = true), 5_000)
    }

    @Test fun oneSeasonIsChosenAndNoneWhileEpisodesArePicked() = runComposeUiTest(420, 2000) {
        show(seededGraph())
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-2", substring = true), 5_000)
        onNodeWithTag("volume-s2").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).assertIsEnabled()
        onNode(hasContentDescription("Episode 1-2", substring = true)).performTouchInput { longClick() }
        waitUntilAtLeastOneExists(hasTestTag("chapter-selection"), 5_000)
        onNodeWithTag("volume-s2").assertIsNotEnabled()
    }

    @Test fun aRightClickOnASeasonOpensItsMenu() = runComposeUiTest(420, 2000) {
        show(seededGraph())
        waitUntilAtLeastOneExists(hasContentDescription("Episode 1-2", substring = true), 5_000)
        onNodeWithTag("volume-s2").performMouseInput { rightClick() }
        waitUntilAtLeastOneExists(hasTestTag("volume-view-cover"), 5_000)
        onNodeWithTag("volume-organize").assertExists()
        onNodeWithTag("volume-s1").assertIsSelected()
    }

    @Test fun aBlurredShowsSeasonsTellNothing() = runComposeUiTest(420, 2000) { assertBlurredGroupsTellNothing("video", "Season 2", "Season options") }

    @Test fun aBlurredComicsVolumesTellNothing() = runComposeUiTest(420, 2000) { assertBlurredGroupsTellNothing("comic", "Volume 2", "Volume options") }

    private fun ComposeUiTest.assertBlurredGroupsTellNothing(type: String, numbered: String, options: String) {
        val lib = seededGraph(namedCode(type))
        lib.allow(sfw = true)
        watched(1, 1, finished = true)
        watched(1, 2, finished = false, positionMillis = 750_000)
        show(lib, blurredGate)
        waitUntilAtLeastOneExists(hasText(numbered), 5_000)
        waitUntilAtLeastOneExists(hasContentDescription(options), 5_000)
        waitForIdle()
        assertNowhere("The Drowned Choir", "1 of 3", "3 episodes", "3 chapters")
        onNodeWithTag("volume-s1").performMouseInput { rightClick() }
        waitUntilAtLeastOneExists(hasTestTag("volume-organize"), 5_000)
        onNodeWithTag("volume-view-cover").assertDoesNotExist()
    }

    @Test fun aBlurredShowsOwnSeasonsTellNothingInTheRowAndTheList() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(namedCode("video"))
        lib.allow(sfw = true)
        val own = runBlocking { (1..7).map { lib.seriesRepository.addCustomVolume("v.ext", "a", "Private pile $it", itemIds = if (it == 1) listOf("e1-1", "e1-2") else emptyList()) } }
        watched(1, 1, finished = true)
        show(lib, blurredGate)
        awaitOwnSeason(own.first())
        openOptions("Season options")
        waitUntilAtLeastOneExists(hasTestTag("volume-see-all"), 5_000)
        assertNowhere("Private pile", "1 of 2")
        onNodeWithTag("volume-see-all").performClick()
        waitUntilAtLeastOneExists(hasTestTag("volume-picker-list"), 5_000)
        waitUntilAtLeastOneExists(hasText("••••••• ••••", substring = true) and hasAnyAncestor(hasTestTag("volume-picker-list")), 5_000)
        assertNowhere("Private pile", "1 of 2")
    }

    @Test fun aBlurredShowsOwnSeasonHasNoFormThatOpensOnItsName() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(namedCode("video"))
        lib.allow(sfw = true)
        val own = runBlocking { lib.seriesRepository.addCustomVolume("v.ext", "a", "Private pile", itemIds = listOf("e1-1", "e1-2")) }
        watched(1, 1, finished = true)
        show(lib, blurredGate)
        awaitOwnSeason(own)
        openOptions("Season options")
        waitUntilAtLeastOneExists(hasTestTag("volume-delete"), 5_000)
        onNodeWithTag("volume-rename").assertDoesNotExist()
        onNodeWithTag("volume-change-entries").assertDoesNotExist()
    }

    private fun ComposeUiTest.showMove(gate: ContentGate) {
        val lib = testGraph(db)
        val own = CustomVolume("v.ext", "a", "1", "Private pile", 0)
        val series = Series("a", "Anime", "https://v.test/a", type = ContentType.VIDEO, contentRating = ContentRating.EROTICA)
        val body = SeriesBody(
            source = "v.ext", info = SeriesInfo("v.ext", series, followed = false), comic = false, shelved = true, sections = emptyList(), section = null, terms = Terms.of(ContentType.VIDEO),
            pages = emptyMap(), progress = emptyMap(), select = {}, more = {}, retry = {}, shelfState = ShelfState(custom = listOf(own)),
            items = SeriesItemsUi(ItemStatuses.EMPTY, NoMenu, {}, emptyMap()) { _, _, _ -> },
        )
        setContent {
            TestHost(lib, shell = testShell()) {
                CompositionLocalProvider(LocalContentGate provides gate) { VolumeDialogs(VolumeEvents({ _, _, _, _, _ -> }, {}, { _, _ -> }, { _, _ -> }, { _, _ -> }, {}), body, VolumeDialog.Move) {} }
            }
        }
    }

    @Test fun movingEpisodesNamesTheOwnSeasons() = runComposeUiTest(420, 2000) {
        showMove(adult)
        waitUntilAtLeastOneExists(hasText("Private pile"), 5_000)
    }

    @Test fun movingEpisodesOnABlurredPageMasksTheOwnSeasons() = runComposeUiTest(420, 2000) {
        showMove(blurredGate)
        waitUntilAtLeastOneExists(hasText("••••••• ••••"), 5_000)
        assertNowhere("Private pile")
    }

    @Test fun aBlockOverSectionsWithoutANumberSaysWhichSection() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(numberlessCode)
        lib.allow(sfw = false)
        runBlocking { lib.seriesRepository.setGrouping("v.ext", "a", 5, true) }
        show(lib, adult)
        waitUntilAtLeastOneExists(hasText("The Drowned Choir E1–Season 2 E1 · 5 episodes"), 5_000)
        waitUntilAtLeastOneExists(hasTestTag("volume-block:2") and hasText("Season 2"), 5_000)
        onNodeWithTag("volume-block:2").performClick()
        waitUntilAtLeastOneExists(hasText("Season 2 E2–E4 · 3 episodes"), 5_000)
    }

    @Test fun aBlockOverAWrittenSectionTellsNothingOnABlurredPage() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(numberlessCode)
        lib.allow(sfw = true)
        runBlocking { lib.seriesRepository.setGrouping("v.ext", "a", 5, true) }
        show(lib, blurredGate)
        waitUntilAtLeastOneExists(hasTestTag("volume-block:2") and hasText("Season 2"), 5_000)
        assertNowhere("The Drowned Choir", "E1–", "5 episodes")
    }

    @Test fun anEpisodeWithoutANumberIsNotOfferedByABlockOfTheApp() = runComposeUiTest(420, 2000) {
        val lib = seededGraph(unnumberedCode)
        runBlocking { lib.seriesRepository.setGrouping("v.ext", "a", 5, false) }
        watched("n6", EntryRef("a", "Anime", "s1", null, null), finished = false, positionMillis = 750_000, at = 1)
        show(lib)
        waitUntilAtLeastOneExists(hasTestTag("volume-block:2"), 5_000)
        waitUntilAtLeastOneExists(hasText("Continue · 12:30"), 5_000)
    }

    @Test fun blocksOverSeasonsSayTheirFirstAndLastEpisode() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        runBlocking { lib.seriesRepository.setGrouping("v.ext", "a", 5, true) }
        show(lib)
        waitUntilAtLeastOneExists(hasText("S1 E1–S2 E3 · 5 episodes"), 5_000)
    }

    @Test fun theGroupSizesCountInTheSourcesTerm() = runComposeUiTest(420, 2000) {
        show(seededGraph(arcsCode))
        waitUntilAtLeastOneExists(hasContentDescription("Arc options"), 5_000)
        onNode(hasContentDescription("Arc options")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("volume-organize"), 5_000)
        onNodeWithTag("volume-organize").performClick()
        waitUntilAtLeastOneExists(hasText("Organize arcs"), 5_000)
        waitUntilAtLeastOneExists(hasText("Default · 2 arcs, 1 chapter each", substring = true), 5_000)
    }

    @Test fun anEpisodeWatchedToTheEndGoesOnToTheNextOneFromItsStart() = runComposeUiTest(420, 2000) {
        val lib = seededGraph()
        watched(2, 1, finished = true, positionMillis = 1_440_000)
        show(lib)
        waitUntilAtLeastOneExists(hasText("Continue · S2 E2"), 5_000)
        waitUntilAtLeastOneExists(hasText("1 of 5 episodes"), 5_000)
    }

    @Test fun aSourceThatNamesArcsIsShownInItsOwnWords() = runComposeUiTest(420, 2000) {
        show(seededGraph(arcsCode))
        waitUntilAtLeastOneExists(hasText("Arc 2"), 5_000)
        waitUntilAtLeastOneExists(hasText("1 chapter", substring = true), 5_000)
        openOptions("Arc options")
        waitUntilAtLeastOneExists(hasText("Download arc"), 5_000)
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
