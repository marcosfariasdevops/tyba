package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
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

private const val WAIT = 10_000L

/** docs/ui.md, "Detail pages": another source is found by the title of the work and added once its matching was shown (ADR 0030). */
@OptIn(ExperimentalTestApi::class)
class AddSourceTest : UiTest() {
    private val db = testDatabase()
    private val home = WorkKey("my.server", "a")

    /** A source that lists season 1 of [episodes] entries, with [extra] as one more that has no number, and finds [found], series of [type], by any query but "nothing". */
    private fun TestGraph.install(source: String, name: String, id: String, title: String, episodes: Int, type: String = "video", found: String = title, extra: String? = null) {
        val site = "$source.test"
        val code = """
const series = { id: "$id", title: "$title", url: "https://$site/$id", type: "$type", sections: [{ id: "s1", title: "", number: 1 }] };
globalThis.extension = {
  async series() { return series; },
  async section() { return { items: [${extra?.let { """{ id: "$id-extra", type: "$type", title: "$it", url: "https://$site/extra", entry: { seriesId: "$id", seriesTitle: "$title", sectionId: "s1", section: 1 } }, """ }.orEmpty()}...Array.from({ length: $episodes }, (_, i) => ({ id: "$id-" + (i + 1), type: "$type", title: "Reel " + (i + 1), url: "https://$site/" + i, entry: { seriesId: "$id", seriesTitle: "$title", sectionId: "s1", section: 1, number: i + 1 } }))] }; },
  async search(query) { return { items: query === "nothing" ? [] : [{ id: "$id", type: "$type", title: "$found", url: "https://$site/$id", kind: "series" }, { id: "clip", type: "$type", title: "A clip", url: "https://$site/clip" }] }; },
};"""
        val manifest = """{"id":"$source","name":"$name","version":"1.0.0","minApi":"2.0.0","audience":"general","types":["$type"],"domains":["$site"],"capabilities":["detail","search"]}"""
        runBlocking { extensions.installUnsigned(parseUnsignedExtension(manifest.encodeToByteArray(), code.encodeToByteArray()), approved = setOf(site)) }
    }

    private fun installed(): TestGraph = testGraph(db).also { graph ->
        graph.install("my.server", "My server", "a", "The Tidewatch Tapes", episodes = 2)
        graph.install("harbor.shows", "Harbor Shows", "h", "Tidewatch", episodes = 3)
        graph.install("pier.comics", "Pier Comics", "c", "The Tidewatch Tapes", episodes = 4, type = "comic", found = "Tidewatch, the comic")
    }

    private fun TestGraph.sources() = runBlocking { get<WorkSourceRepository>().sources(home).first().map { it.source } }

    private fun TestGraph.searched() = runBlocking { browse.searchHistory().first() }

    private fun ComposeUiTest.show(graph: TestGraph, wide: Boolean = false) = setContent {
        val route = SeriesRoute(home.source, home.seriesId)
        TestHost(graph, shell = testShell(rail = wide, large = wide)) { SeriesScreen(route, {}, onBack = {}, viewModel = remember { testSeriesViewModel(graph, route) }) }
    }

    private fun ComposeUiTest.await(matcher: SemanticsMatcher) = waitUntilAtLeastOneExists(matcher, WAIT)

    private fun ComposeUiTest.openFromMenu() {
        await(hasContentDescription("Reel 2", substring = true))
        onNodeWithContentDescription("More options").performClick()
        await(hasText("Add another source"))
        onNodeWithText("Add another source").performClick()
        await(hasTestTag("add-source"))
    }

    private val add = hasContentDescription("Add Tidewatch from Harbor Shows")

    @Test fun anotherSourceIsAddedOnceItsMatchingWasShown() = runComposeUiTest(420, 2000) {
        val graph = installed()
        show(graph)
        openFromMenu()
        await(add)
        assertEquals(1, onAllNodesWithTag("add-source-result").fetchSemanticsNodes().size)
        onNode(add).performClick()
        await(hasText("2 match · 1 only in Harbor Shows"))
        onNodeWithText("Add Harbor Shows").assertExists()
        assertEquals(emptyList(), graph.sources())
        onNodeWithTag("source-match-add").performClick()
        await(hasTestTag("detail-sources-chip") and hasText("2 sources"))
        onNodeWithTag("add-source").assertDoesNotExist()
        await(hasTestTag("episode") and hasContentDescription("Reel 3", substring = true) and hasContentDescription("Harbor Shows", substring = true))
        assertEquals(listOf("my.server", "harbor.shows"), graph.sources())
    }

    private fun ComposeUiTest.placeTheExtra() {
        onNode(add).performClick()
        await(hasTestTag("match-unplaced"))
        onNodeWithTag("match-unplaced").performClick()
        await(hasText("Outtakes") and hasText("Choose its place"))
        onNode(hasText("Outtakes") and hasText("Choose its place")).performClick()
        await(hasTestTag("place-number"))
        onNodeWithTag("place-number").performTextReplacement("2")
        onNodeWithTag("place-save").performClick()
        await(hasText("Outtakes") and hasText("Season 1, episode 2"))
    }

    @Test fun aPlaceGivenBeforeTheSourceIsAddedIsStoredWithIt() = runComposeUiTest(420, 2000) {
        val graph = installed().also { it.install("harbor.shows", "Harbor Shows", "h", "Tidewatch", episodes = 3, extra = "Outtakes") }
        fun places() = runBlocking { db.entryPlaces().listAll().map { Triple(it.itemId, it.section, it.number) } }
        show(graph)
        openFromMenu()
        await(add)
        placeTheExtra()
        onNodeWithText("Cancel").performClick()
        waitUntilDoesNotExist(hasTestTag("source-match"), WAIT)
        waitForIdle()
        assertEquals(emptyList(), places(), "a source that is not added leaves nothing")

        placeTheExtra()
        assertEquals(emptyList(), places())
        onNodeWithTag("source-match-add").performClick()
        waitUntil(timeoutMillis = WAIT) { places() == listOf(Triple("h-extra", 1, 2.0)) }
        assertEquals(listOf("my.server", "harbor.shows"), graph.sources())
    }

    @Test fun cancelGoesBackToTheResultsAndAddsNothing() = runComposeUiTest(420, 2000) {
        val graph = installed()
        show(graph)
        openFromMenu()
        await(add)
        onNode(add).performClick()
        await(hasTestTag("source-match"))
        onNodeWithText("Cancel").performClick()
        waitUntilDoesNotExist(hasTestTag("source-match"), WAIT)
        onNode(add).assertExists()
        onNode(hasContentDescription("Back") and hasAnyAncestor(hasTestTag("add-source"))).performClick()
        waitUntilDoesNotExist(hasTestTag("add-source"), WAIT)
        assertEquals(emptyList(), graph.sources())
    }

    @Test fun anotherTitleIsSearchedAndASourceCanHaveNothing() = runComposeUiTest(420, 2000) {
        val graph = installed()
        show(graph)
        openFromMenu()
        await(add)
        onNodeWithTag("add-source-typed").performClick()
        await(add)
        val field = hasSetTextAction() and hasAnyAncestor(hasTestTag("add-source"))
        onAllNodes(field).onFirst().performTextReplacement("nothing")
        onAllNodes(field).onFirst().performImeAction()
        await(hasText("Nothing found. Try another title."))
        // why: only what the user searched for is history, not the title the page looked for by itself
        waitUntil(timeoutMillis = WAIT) { graph.searched().isNotEmpty() }
        assertEquals(listOf("nothing"), graph.searched())
    }

    @Test fun aWorkWhoseEntriesDoNotMergeIsGivenNoSource() = runComposeUiTest(420, 2000) {
        val graph = testGraph(db).also { it.install("my.server", "My server", "a", "The Tidewatch Tapes", episodes = 2, type = "music") }
        show(graph)
        await(hasText("Reel 2", substring = true) or hasContentDescription("Reel 2", substring = true))
        onNodeWithContentDescription("More options").performClick()
        await(hasText("Add to media link…"))
        onNodeWithText("Add another source").assertDoesNotExist()
    }

    @Test fun aWorkOfSeveralSourcesIsGivenAnotherFromItsSources() = runComposeUiTest(1300, 1400) {
        val graph = installed().also { it.install("pier.archive", "Pier Archive", "p", "Tidewatch Tapes", episodes = 1) }
        val harbor = WorkSourceInfo(WorkKey("harbor.shows", "h"), "Tidewatch", "https://harbor.shows.test/h", null, ContentType.VIDEO)
        runBlocking { graph.get<WorkSourceRepository>().join(WorkSourceInfo(home, "The Tidewatch Tapes", "https://my.server.test/a", null, ContentType.VIDEO), harbor) }
        show(graph, wide = true)
        await(hasText("Add source") and hasClickAction())
        onNodeWithText("Add source").performClick()
        await(hasText("Pick the result that is this same work."))
        await(hasContentDescription("Add Tidewatch Tapes from Pier Archive"))
        onNode(add).assertDoesNotExist()
        onNodeWithContentDescription("Add Tidewatch Tapes from Pier Archive").performClick()
        await(hasText("1 of 1 match"))
        onNodeWithTag("add-source").assertDoesNotExist()
        onNodeWithText("Cancel").performClick()
        await(hasContentDescription("Add Tidewatch Tapes from Pier Archive"))
        onNodeWithContentDescription("Add Tidewatch Tapes from Pier Archive").performClick()
        await(hasText("1 of 1 match"))
        onNodeWithTag("source-match-add").performClick()
        waitUntil(timeoutMillis = WAIT) { graph.sources() == listOf("my.server", "harbor.shows", "pier.archive") }
        await(hasText("Pier Archive") and hasAnyAncestor(hasTestTag("detail-sources")))
    }

    @Test fun onlySeriesOfTheWorksTypeThatItDoesNotHaveCanBeAdded() {
        fun result(source: String, id: String, type: ContentType = ContentType.VIDEO, kind: ItemKind = ItemKind.SERIES) = SourcedItem(source, Item(id, type, id, "https://v.test/$id", kind = kind))
        val results = listOf(result("a", "has"), result("a", "new"), result("a", "new"), result("b", "comic", ContentType.COMIC), result("b", "clip", kind = ItemKind.MEDIA), result("b", "new"))
        val found = SearchState(results = results).sourcesFor(SoughtWork("Tapes", ContentType.VIDEO, setOf(WorkKey("a", "has"))))
        assertEquals(listOf("a" to "new", "b" to "new"), found.map { it.source to it.item.id })
    }
}
