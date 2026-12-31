package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.contentGateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WAIT = 10_000L

/** docs/ui.md, "Detail pages": the page of a work with several sources lists each entry once, says where it plays from and manages the sources (ADR 0030). */
@OptIn(ExperimentalTestApi::class)
class WorkPageTest : UiTest() {
    private val db = testDatabase()
    private val server = WorkSourceInfo(WorkKey("my.server", "a"), "The Tidewatch Tapes", "https://server.test/a", null, ContentType.VIDEO)
    private val harbor = WorkSourceInfo(WorkKey("harbor.shows", "h"), "Tidewatch", "https://harbor.test/h", null, ContentType.VIDEO)
    private val harborEntries = mapOf(1 to listOf(1, 2), 2 to listOf(1, 2, 3, 4), 3 to listOf(1), 0 to listOf(null))
    private val played = mutableListOf<PlayItem>()

    /** A source that lists [sections]: the entries of each by number, null for one without. */
    private fun TestGraph.install(info: WorkSourceInfo, name: String, sections: Map<Int, List<Int?>>, broken: Boolean = false) {
        val (source, id) = info.key
        val site = info.url.substringAfter("//").substringBefore("/")
        val data = sections.entries.joinToString(",") { (s, entries) -> "s$s: [${entries.joinToString(",")}]" }
        val code = """
const DATA = { $data };
globalThis.extension = {
  async series(id) { return { id, title: "${info.name}", url: "${info.url}", type: "video", sections: Object.keys(DATA).map((s) => ({ id: s, title: s === "s0" ? "Specials" : "", number: Number(s.slice(1)) })) }; },
  async section(seriesId, sectionId) {
    if ($broken) throw new Error("gone");
    return { items: DATA[sectionId].map((n) => ({ id: "$id-" + sectionId + "-" + n, type: "video", title: n === null ? "The Lost Reel" : "Reel " + sectionId.slice(1) + "." + n, url: "https://$site/" + sectionId + "/" + n, language: "en",
      entry: { seriesId, seriesTitle: "${info.name}", sectionId, section: Number(sectionId.slice(1)), number: n } })) };
  } };"""
        val manifest = """{"id":"$source","name":"$name","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["$site"],"capabilities":["detail"]}"""
        runBlocking { extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf(site)) }
    }

    private val TestGraph.sources get() = get<WorkSourceRepository>()

    private fun TestGraph.order() = runBlocking { sources.sources(server.key).first().map { it.source } }

    /** A work of two sources: the second one has a later episode, a season and a special more. */
    private fun joined(broken: Boolean = false): TestGraph = testGraph(db).also { graph ->
        graph.install(server, "My server", mapOf(1 to listOf(1, 2), 2 to listOf(1, 2, 3)))
        graph.install(harbor, "Harbor Shows", harborEntries, broken)
        runBlocking { graph.sources.join(server, harbor) }
    }

    private fun watched(source: String, id: String, entry: EntryRef, finished: Boolean, at: Long) = runBlocking {
        db.history().upsert(HistoryEntry(source, id, ContentType.VIDEO, id, "https://v.test/$id", positionMillis = 750_000, durationMillis = 1_440_000, lastWatchedAtMillis = at, finished = finished, entry = entry))
    }

    private fun ComposeUiTest.show(graph: TestGraph, wide: Boolean = false, gate: ContentGate = ContentGate()) = setContent {
        val route = SeriesRoute("my.server", "a")
        TestHost(graph, shell = testShell(rail = wide, large = wide)) {
            CompositionLocalProvider(LocalContentGate provides gate) { SeriesScreen(route, { played += it }, onBack = {}, viewModel = remember { testSeriesViewModel(graph, route) }) }
        }
    }

    /** A comic of the same title saved from a general source, whose history rates it over the age limit, and a book that nothing rates. */
    private fun relatedOverTheLimit() = runBlocking {
        db.tracked().upsert(TrackedWork("comics.ext", "c", ContentType.COMIC, "The Tidewatch Tapes", status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1))
        db.tracked().upsert(TrackedWork("books.ext", "b", ContentType.BOOK, "The Tidewatch Tapes", status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1))
        db.history().upsert(HistoryEntry("comics.ext", "c-1", ContentType.COMIC, "c-1", "https://c.test/1", lastWatchedAtMillis = 1, entry = EntryRef("c", "The Tidewatch Tapes"), contentRating = ContentRating.EROTICA))
    }

    private fun ComposeUiTest.await(matcher: SemanticsMatcher) = waitUntilAtLeastOneExists(matcher, WAIT)

    private fun ComposeUiTest.season(n: Int) {
        await(hasTestTag("volume-work:$n"))
        onNodeWithTag("volume-work:$n").performClick()
        onNodeWithTag("volume-work:$n").assertIsSelected()
    }

    private fun reel(title: String) = hasTestTag("episode") and hasContentDescription(title, substring = true)

    private fun ComposeUiTest.openIn(entry: SemanticsMatcher) {
        onNode(hasContentDescription("More") and hasAnyAncestor(entry)).performClick()
        await(hasTestTag("entry-open-in"))
        onNodeWithTag("entry-open-in").performClick()
    }

    @Test fun eachEntryIsListedOnceWithTheSourceItPlaysFrom() = runComposeUiTest(420, 2000) {
        show(joined())
        season(2)
        await(reel("Reel 2.4") and hasContentDescription("Harbor Shows", substring = true))
        assertEquals(4, onAllNodesWithTag("episode").fetchSemanticsNodes().size)
        onNode(reel("Reel 2.1") and hasContentDescription("My server +1", substring = true)).performClick()
        onNode(reel("Reel 2.4")).performClick()
        assertEquals(listOf("my.server" to "a-s2-1", "harbor.shows" to "h-s2-4"), played.map { it.source to it.itemId })
        onNodeWithTag("volume-work:0").assertExists()
    }

    @Test fun oneSourceAloneIsListedAndPlayedFrom() = runComposeUiTest(420, 2000) {
        show(joined())
        season(2)
        await(reel("Reel 2.4"))
        onNodeWithTag("source-filter-harbor.shows").performClick()
        await(reel("Reel 2.1") and hasContentDescription("Harbor Shows +1", substring = true))
        onNodeWithTag("source-filter-my.server").performClick()
        waitUntilDoesNotExist(reel("Reel 2.4"), WAIT)
        season(3)
        await(hasText("All sources") and hasClickAction() and !hasAnyAncestor(hasTestTag("source-filter")))
    }

    @Test fun anEpisodeIsOpenedFromAnotherSourceByItsMenu() = runComposeUiTest(420, 2000) {
        show(joined())
        season(2)
        await(reel("Reel 2.1"))
        openIn(reel("Reel 2.1"))
        await(hasText("2.1 · Season 2", substring = true) and hasAnyAncestor(hasTestTag("open-in")))
        onNodeWithTag("open-in-my.server").assertIsSelected()
        onNodeWithTag("open-in-harbor.shows").performClick()
        waitForIdle()
        assertEquals("harbor.shows" to "h-s2-1", played.single().run { source to itemId })
    }

    @Test fun aSourceWithoutTheEpisodeSaysSo() = runComposeUiTest(420, 2000) {
        show(joined())
        season(2)
        await(reel("Reel 2.4"))
        openIn(reel("Reel 2.4"))
        await(hasText("Not there yet"))
        onNodeWithTag("open-in-my.server").assertIsNotEnabled()
    }

    @Test fun thePageGoesOnFromAnySource() = runComposeUiTest(420, 2000) {
        watched("harbor.shows", "h-s2-2", EntryRef("h", "Tidewatch", "s2", 2, 2.0), finished = false, at = 2)
        watched("my.server", "a-s2-1", EntryRef("a", "The Tidewatch Tapes", "s2", 2, 1.0), finished = true, at = 1)
        show(joined())
        await(hasText("Continue · S2 E2, 12:30"))
        await(hasTestTag("episode-current") and hasContentDescription("11 min left", substring = true))
        onNode(hasText("Continue · S2 E2, 12:30")).performClick()
        assertEquals("harbor.shows" to "h-s2-2", played.single().run { source to itemId })
    }

    @Test fun thePageGoesOnFromASourceThatDoesNotAnswer() = runComposeUiTest(420, 2000) {
        watched("harbor.shows", "h-s2-4", EntryRef("h", "Tidewatch", "s2", 2, 4.0), finished = false, at = 2)
        watched("my.server", "a-s2-1", EntryRef("a", "The Tidewatch Tapes", "s2", 2, 1.0), finished = true, at = 1)
        show(joined(broken = true))
        await(hasTestTag("volume-work:2"))
        await(hasText("Continue · S2 E4"))
        onNode(hasText("Continue · S2 E4")).performClick()
        assertEquals("harbor.shows" to "h-s2-4", played.single().run { source to itemId })
    }

    @Test fun pickedEpisodesAreMarkedAtTheirSources() = runComposeUiTest(420, 2000) {
        show(joined())
        season(2)
        await(reel("Reel 2.4"))
        onNode(reel("Reel 2.4")).performTouchInput { longClick() }
        await(hasTestTag("chapter-selection"))
        onNode(reel("Reel 2.1")).performClick()
        onNodeWithContentDescription("Mark as watched").performClick()
        waitUntil(timeoutMillis = WAIT) { runBlocking { db.history().list().count { it.finished } } == 2 }
        assertEquals(setOf("my.server" to "a-s2-1", "harbor.shows" to "h-s2-4"), runBlocking { db.history().list().map { it.source to it.itemId }.toSet() })
    }

    @Test fun theSourcesAreCountedOnAPhoneAndTheirOrderIsSetInTheirSheet() = runComposeUiTest(420, 2000) {
        val graph = joined()
        show(graph)
        await(hasTestTag("detail-sources-chip") and hasText("2 sources"))
        onNodeWithTag("detail-sources-chip").performClick()
        await(hasText("My server · preferred"))
        await(hasText("5 episodes") and hasAnyAncestor(hasTestTag("sources-sheet")))
        onNodeWithContentDescription("Options for Harbor Shows").performClick()
        await(hasText("Play from here first"))
        onNodeWithText("Play from here first").performClick()
        await(hasText("Harbor Shows · preferred"))
        assertEquals(listOf("harbor.shows", "my.server"), graph.order())
    }

    @Test fun aSourceIsTakenOutOfTheWorkOnceThatIsConfirmed() = runComposeUiTest(1300, 1400) {
        val graph = joined()
        show(graph, wide = true)
        await(hasTestTag("detail-sources"))
        onNodeWithTag("detail-sources-chip").assertDoesNotExist()
        onNodeWithContentDescription("Options for Harbor Shows").performClick()
        await(hasText("Remove from this work"))
        onNodeWithText("Remove from this work").performClick()
        await(hasText("Remove Harbor Shows from this work?"))
        onNode(hasText("Remove") and hasClickAction()).performClick()
        waitUntilDoesNotExist(hasTestTag("detail-sources"), WAIT)
        await(hasTestTag("volume-s2"))
        waitUntil(timeoutMillis = WAIT) { graph.order() == listOf("my.server") }
    }

    @Test fun theMatchingOfASourceIsToldGroupByGroup() = runComposeUiTest(1300, 1400) {
        show(joined(), wide = true)
        await(hasTestTag("detail-sources"))
        onNodeWithContentDescription("Options for Harbor Shows").performClick()
        await(hasText("Match episodes"))
        onNodeWithText("Match episodes").performClick()
        await(hasText("2 of 2 match"))
        for (line in listOf("3 match · 1 only in Harbor Shows", "Only in Harbor Shows", "1 could not be placed")) onNodeWithText(line).assertExists()
        onNodeWithTag("match-unplaced").performClick()
        await(hasText("The Lost Reel") and hasAnyAncestor(hasTestTag("source-match")))
    }

    private fun ComposeUiTest.openLostReel(wide: Boolean) {
        if (!wide) {
            await(hasTestTag("detail-sources-chip"))
            onNodeWithTag("detail-sources-chip").performClick()
        }
        await(hasContentDescription("Options for Harbor Shows"))
        onNodeWithContentDescription("Options for Harbor Shows").performClick()
        await(hasText("Match episodes"))
        onNodeWithText("Match episodes").performClick()
        await(hasTestTag("match-unplaced"))
        onNodeWithTag("match-unplaced").performClick()
        await(hasText("The Lost Reel") and hasText("Choose its place"))
        onNode(hasText("The Lost Reel") and hasText("Choose its place")).performClick()
        await(hasTestTag("place-entry"))
    }

    private fun places() = runBlocking { db.entryPlaces().listAll().map { Triple(it.itemId, it.section, it.number) } }

    @Test fun anEpisodeWithNoNumberIsPlacedByHandAndPutBack() = runComposeUiTest(1300, 1400) {
        show(joined(), wide = true)
        openLostReel(wide = true)
        onNodeWithText("Place episode").assertExists()
        onNodeWithText("Go back to what the source says").assertDoesNotExist()
        onNodeWithTag("place-save").assertIsNotEnabled()
        onNodeWithTag("place-section").performClick()
        await(hasTestTag("place-section-1"))
        onNodeWithTag("place-section-1").performClick()
        onNodeWithTag("place-number").performTextReplacement("2")
        await(hasText("Same episode as “Reel 1.2”, from My server"))
        onNodeWithTag("place-number").performTextReplacement("nine")
        onNodeWithTag("place-save").assertIsNotEnabled()
        onNodeWithTag("place-number").performTextReplacement("2,5")
        waitUntilDoesNotExist(hasText("Same episode as", substring = true), WAIT)
        onNodeWithTag("place-number").performTextReplacement("2")
        onNodeWithTag("place-save").performClick()

        await(hasText("Placed by you") and hasText("1 episode"))
        await(hasText("The Lost Reel") and hasText("Season 1, episode 2"))
        onNodeWithTag("match-unplaced").assertDoesNotExist()
        waitUntil(timeoutMillis = WAIT) { places() == listOf(Triple("h-s0-null", 1, 2.0)) }

        onNode(hasText("The Lost Reel") and hasText("Season 1, episode 2")).performClick()
        await(hasText("Go back to what the source says"))
        onNodeWithTag("place-source").performClick()
        onNodeWithTag("place-save").performClick()
        await(hasText("1 could not be placed"))
        onNodeWithTag("match-placed").assertDoesNotExist()
        waitUntil(timeoutMillis = WAIT) { places().isEmpty() }
    }

    @Test fun anEpisodeWithNoNumberIsKeptApartOnAPhone() = runComposeUiTest(420, 2000) {
        show(joined())
        openLostReel(wide = false)
        onNodeWithTag("place-apart").performClick()
        onNodeWithTag("place-number").assertDoesNotExist()
        onNodeWithText("Cancel").performClick()
        await(hasText("The Lost Reel") and hasText("Choose its place"))
        assertEquals(emptyList(), places())
        onNode(hasText("The Lost Reel") and hasText("Choose its place")).performClick()
        await(hasTestTag("place-apart"))
        onNodeWithTag("place-apart").performClick()
        onNodeWithTag("place-save").performClick()
        await(hasText("The Lost Reel") and hasText("Apart from the others"))
        waitUntil(timeoutMillis = WAIT) { places() == listOf(Triple<String, Int?, Double?>("h-s0-null", null, null)) }
    }

    @Test fun aSourceThatFailsLeavesTheOthersOnThePageAndIsAskedAgain() = runComposeUiTest(1300, 1400) {
        val graph = joined(broken = true)
        show(graph, wide = true)
        await(hasText("Could not be read"))
        await(reel("Reel 1.1") and hasContentDescription("My server", substring = true))
        graph.install(harbor, "Harbor Shows", harborEntries)
        onNodeWithContentDescription("Options for Harbor Shows").performClick()
        await(hasText("Try again"))
        onNodeWithText("Try again").performClick()
        await(hasText("8 episodes"))
        season(2)
        await(reel("Reel 2.4"))
    }

    @Test fun aWorkWhoseSourcesAllFailSaysWhy() = runComposeUiTest(1300, 1400) {
        val graph = testGraph(db)
        graph.install(server, "My server", mapOf(1 to listOf(1)), broken = true)
        graph.install(harbor, "Harbor Shows", harborEntries, broken = true)
        runBlocking { graph.sources.join(server, harbor) }
        show(graph, wide = true)
        await(hasText("gone", substring = true))
    }

    @Test fun theSameWorkInAnotherFormatIsRelated() = runComposeUiTest(1300, 1400) {
        runBlocking { db.tracked().upsert(TrackedWork("comics.ext", "c", ContentType.COMIC, "The Tidewatch Tapes", status = TrackStatus.CURRENT, progress = 4, total = 24, addedAtMillis = 1, updatedAtMillis = 1)) }
        show(joined(), wide = true)
        await(hasTestTag("related-comics.ext") and hasContentDescription("Comic, The Tidewatch Tapes, Reading · 4/24"))
    }

    @Test fun aRelatedWorkOverTheAgeLimitIsHidden() = runComposeUiTest(1300, 1400) {
        relatedOverTheLimit()
        show(joined(), wide = true, gate = ContentGate(max = ContentRating.SUGGESTIVE))
        await(hasTestTag("related-books.ext"))
        onNodeWithTag("related-comics.ext").assertDoesNotExist()
    }

    @Test fun aRelatedSeriesFollowedButNotSavedIsHiddenByItsStoredRating() = runComposeUiTest(1300, 1400) {
        runBlocking {
            db.subscriptions().upsert(Subscription("comics.ext", "c", "The Tidewatch Tapes", kind = SubscriptionKind.SERIES))
            // why: a follow's type is told by its entries
            db.feed().upsertAll(listOf(FeedItem("comics.ext", "c-1", "c", "The Tidewatch Tapes", ContentType.COMIC, "Chapter", "https://c.test/1")))
            db.tracked().upsert(TrackedWork("books.ext", "b", ContentType.BOOK, "The Tidewatch Tapes", status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1))
        }
        show(joined(), wide = true, gate = ContentGate(max = ContentRating.SUGGESTIVE, followRatings = mapOf(SubKey("comics.ext", "c") to ContentRating.EROTICA)))
        await(hasTestTag("related-books.ext"))
        onNodeWithTag("related-comics.ext").assertDoesNotExist()
    }

    @Test fun anUnratedRelatedWorkOfABuiltInSourceCountsAsItsOwnChannelDoes() = runComposeUiTest(1300, 1400) {
        val own = FakeBuiltInSources("@own").apply { sources.value = listOf(listed("calm"), listed("night", Audience.ADULT)) }
        runBlocking {
            for (id in listOf("calm:c", "night:c")) db.tracked().upsert(TrackedWork("@own", id, ContentType.COMIC, "The Tidewatch Tapes", status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1))
        }
        val channels = own.sources.value + own.sources.value.last().copy(sourceId = null)
        show(joined(), wide = true, gate = contentGateOf(ContentRating.SUGGESTIVE, sfwMode = false, SfwStyle.HIDE, channels))
        await(hasTestTag("related-@own"))
        onAllNodesWithTag("related-@own").assertCountEquals(1)
    }

    @Test fun aRelatedWorkThatSfwModeBlursDoesNotSayItsTitle() = runComposeUiTest(1300, 1400) {
        relatedOverTheLimit()
        show(joined(), wide = true, gate = ContentGate(sfwMode = true, style = SfwStyle.BLUR))
        await(hasTestTag("related-comics.ext") and hasContentDescription("Comic, ••• ••••••••• •••••", substring = true))
    }

    @Test fun theOpenPageFollowsItsWorkToMoreSourcesAndBack() = runComposeUiTest(420, 2000) {
        val graph = testGraph(db)
        graph.install(server, "My server", mapOf(2 to listOf(1, 2, 3)))
        graph.install(harbor, "Harbor Shows", harborEntries)
        show(graph)
        await(reel("Reel 2.3"))
        runBlocking { graph.sources.join(server, harbor) }
        season(2)
        await(reel("Reel 2.4"))
        runBlocking { graph.sources.reorder(server.key, listOf(harbor.key, server.key)) }
        await(reel("Reel 2.1") and hasContentDescription("Harbor Shows +1", substring = true))
        runBlocking { graph.sources.removeSource(server.key, harbor.key) }
        waitUntilDoesNotExist(reel("Reel 2.4"), WAIT)
        await(reel("Reel 2.3"))
    }

    @Test fun aWorkOfOneSourceHasNoneOfThis() = runComposeUiTest(420, 2000) {
        val graph = testGraph(db).also { it.install(server, "My server", mapOf(1 to listOf(1, 2))) }
        show(graph)
        await(hasContentDescription("Reel 1.2", substring = true))
        for (tag in listOf("detail-sources-chip", "source-filter")) onNodeWithTag(tag).assertDoesNotExist()
    }
}
