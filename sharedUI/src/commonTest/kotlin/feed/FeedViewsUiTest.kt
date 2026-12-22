package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.GROUP_FACET
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.SavedViewRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewQuery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md: the Feed's saved views are picked, saved and managed from one menu, behind a button or, on a compact window, in the bar's overflow menu, and a view that lost its picks shows no items. */
@OptIn(ExperimentalTestApi::class)
class FeedViewsUiTest : UiTest() {
    private val now = System.currentTimeMillis()

    private fun seeded(): TestGraph = testGraph().also { graph ->
        runBlocking {
            graph.prefs.set(LayoutScreen.FEED.pref, FeedDensity.LIST)
            listOf("c1" to ContentType.VIDEO, "c2" to ContentType.PODCAST).forEach { (creator, type) ->
                graph.db.subscriptions().upsert(Subscription("rss", creator, "Channel $creator", family = type.name))
                graph.db.feed().upsertAll(listOf(FeedItem("rss", creator, creator, "Channel $creator", type, "${type.name} upload", "u$creator", publishedAtMillis = now, fetchedAtMillis = now)))
            }
        }
    }

    private val TestGraph.views: SavedViewRepository get() = get()

    private fun TestGraph.saved(name: String, vararg facets: ViewFacet): String = runBlocking { views.create(ViewSurface.FEED, name, ViewQuery(facets.toList(), mode = "RECENT")) }

    private fun item(type: ContentType) = hasContentDescription("${type.name} upload", substring = true)

    private fun ComposeUiTest.open(graph: TestGraph, compact: Boolean = true) {
        setContent { TestHost(graph, shell = testShell(expanded = !compact)) { FeedScreen({}, onOpenSubscriptions = {}) } }
        waitUntilAtLeastOneExists(hasTestTag("feed-filter-action"), 10_000)
    }

    private fun ComposeUiTest.click(tag: String) {
        waitUntilAtLeastOneExists(hasTestTag(tag), 10_000)
        onNodeWithTag(tag).performClick()
    }

    private fun ComposeUiTest.pickInMenu(label: String, compact: Boolean = true) {
        if (compact) {
            onNodeWithTag("feed-views-action").assertDoesNotExist()
            onNodeWithContentDescription("More options").performClick()
            waitUntilAtLeastOneExists(hasText("Saved views"), 10_000)
            onNode(hasText("Saved views") and hasClickAction()).performClick()
        } else {
            click("feed-views-action")
        }
        waitUntilAtLeastOneExists(hasText(label), 10_000)
        onNode(hasText(label) and hasClickAction()).performClick()
    }

    private fun ComposeUiTest.name(text: String) {
        waitUntilAtLeastOneExists(hasTestTag("feed-view-name"), 10_000)
        onNodeWithTag("feed-view-name").performTextReplacement(text)
    }

    @Test fun whatTheFeedShowsIsSavedAndComesBack() = runComposeUiTest(textDialogWidth, 891) {
        open(seeded())
        click("feed-media-PODCASTS")
        waitUntilDoesNotExist(item(ContentType.VIDEO), 10_000)
        pickInMenu("Save as new view")
        name("Listen")
        click("feed-view-confirm")
        waitUntilAtLeastOneExists(hasTestTag("feed-views-active") and hasContentDescription("Saved view: Listen"), 10_000)

        click("feed-media-all")
        waitUntilAtLeastOneExists(hasTestTag("feed-views-active") and hasContentDescription("Saved view: Listen (changed)"), 10_000)
        waitUntilAtLeastOneExists(item(ContentType.VIDEO), 10_000)

        pickInMenu("Default")
        waitUntilDoesNotExist(hasTestTag("feed-views-active"), 10_000)
        pickInMenu("Listen")
        waitUntilAtLeastOneExists(hasTestTag("feed-views-active") and hasContentDescription("Saved view: Listen"), 10_000)
        waitUntilDoesNotExist(item(ContentType.VIDEO), 10_000)
    }

    @Test fun aViewWhoseGroupIsGoneShowsNoItemsAndLeadsBackToTheDefault() = runComposeUiTest(411, 891) {
        val graph = seeded()
        val id = graph.saved("Morning", ViewFacet(GROUP_FACET, "404", name = "News"))
        runBlocking {
            graph.views.setStartView(ViewSurface.FEED, id)
            graph.views.startView(ViewSurface.FEED).first { it == id }
        }
        open(graph)
        waitUntilAtLeastOneExists(hasTestTag("feed-views-blocked"), 10_000)
        onNode(hasText("News", substring = true) and hasAnyAncestor(hasTestTag("feed-views-blocked"))).assertExists()
        onNode(item(ContentType.VIDEO)).assertDoesNotExist()
        onNode(hasText("Open the default") and hasClickAction()).performClick()
        waitUntilAtLeastOneExists(item(ContentType.VIDEO), 10_000)
        onNodeWithTag("feed-views-active").assertDoesNotExist()
    }

    @Test fun viewsAreRenamedPinnedAndDeletedInTheirDialog() = runComposeUiTest(1300, 900) {
        val graph = seeded()
        val first = graph.saved("Podcasts", ViewFacet(FacetKind.MEDIA.name, ContentType.PODCAST.name))
        val second = graph.saved("Videos", ViewFacet(FacetKind.MEDIA.name, ContentType.VIDEO.name))
        open(graph, compact = false)
        pickInMenu("Manage views", compact = false)
        click("feed-view-more-$first")
        waitUntilAtLeastOneExists(hasText("Rename view"), 10_000)
        onNode(hasText("Rename view") and hasClickAction()).performClick()
        name(" videos ")
        // why: two views of one name could not be told apart in the menu
        waitUntilAtLeastOneExists(hasText("Another view has this name"), 10_000)
        onNodeWithTag("feed-view-confirm").assertIsNotEnabled()
        name("Listen")
        click("feed-view-confirm")
        waitUntilAtLeastOneExists(hasTestTag("feed-view-row-$first") and hasText("Listen"), 10_000)

        click("feed-view-start-$second")
        waitUntil(timeoutMillis = 10_000) { graph.views.startView(ViewSurface.FEED).value == second }

        click("feed-view-more-$first")
        waitUntilAtLeastOneExists(hasText("Delete"), 10_000)
        onNode(hasText("Delete") and hasClickAction()).performClick()
        waitUntilAtLeastOneExists(hasText("Delete “Listen”?"), 10_000)
        onAllNodes(hasText("Delete") and hasClickAction()).onLast().performClick()
        waitUntilDoesNotExist(hasTestTag("feed-view-row-$first"), 10_000)
        assertEquals(listOf(second), graph.views.views(ViewSurface.FEED).value.map { it.id })
    }

    /** On a wider window the button has the room, so the overflow menu does not name the views a second time. */
    @Test fun aWiderWindowKeepsTheButtonAlone() = runComposeUiTest(1300, 900) {
        open(seeded(), compact = false)
        onNodeWithTag("feed-views-action").assertExists()
        onNodeWithContentDescription("More options").performClick()
        waitUntilAtLeastOneExists(hasText("Refresh all"), 10_000)
        onNode(hasText("Saved views") and hasClickAction()).assertDoesNotExist()
    }
}
