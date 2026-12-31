package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.maxColumnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.FakeDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.FakeHistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.browse.SearchResults
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionBar
import io.gitlab.marcosfariasdev.tyba.sharedui.downloads.DownloadsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistoryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionDownloadsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionHistoryViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.SubscriptionsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.testSubscriptionsViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WAIT = 15_000L

/** The View panel of the lists whose filter editor is a pane beside them (docs/ui.md): with the editor open it offers only the columns that fit what is left. */
@OptIn(ExperimentalTestApi::class)
class ViewBesideFiltersTest : UiTest() {
    private val types = listOf(ContentType.VIDEO, ContentType.COMIC)
    private val columns = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress) and hasAnyAncestor(hasTestTag("view-options"))

    /** Opens the filters of the list [tag], then its View with [openView]; the most columns the slider goes to. */
    private fun ComposeUiTest.mostBesideFilters(tag: String, openView: () -> Unit): Int {
        waitUntilAtLeastOneExists(hasTestTag("$tag-filter-action"), WAIT)
        onNodeWithTag("$tag-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("$tag-filter-pane"), WAIT)
        waitForIdle()
        openView()
        waitUntilAtLeastOneExists(columns, WAIT)
        return onNode(columns).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].range.endInclusive.toInt()
    }

    /** The most columns of [screen] that fit the list [tag] as wide as it is now. */
    private fun ComposeUiTest.fitting(screen: LayoutScreen, tag: String, list: Boolean): Int = onNodeWithTag("$tag-main-pane").getUnclippedBoundsInRoot().let { screen.maxColumnsFor(list, (it.right - it.left).value.toInt()) }

    private fun ComposeUiTest.pressView() = onNode(hasContentDescription("View")).performClick()

    private fun ComposeUiTest.pressViewItem() = onNode(hasText("View") and hasClickAction()).performClick()

    @Test fun historyOffersWhatFits() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val rows = types.mapIndexed { i, type -> HistoryEntry("s", "$i", type, "Title $i", "u", lastWatchedAtMillis = i + 1L) }
        val model = sectionHistoryViewModel(graph, history = FakeHistoryRepository(rows))
        setContent { TestHost(graph, shell = testShell(expanded = true)) { HistoryScreen({}, 1300.dp, SectionBar("History", null), model) } }
        val most = mostBesideFilters("history") { pressView() }
        assertEquals(fitting(LayoutScreen.HISTORY, "history", list = false), most)
    }

    @Test fun downloadsOfferWhatFits() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val rows = types.mapIndexed { i, type -> DownloadEntry("s", "$i", type, "Title $i", "u", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, createdAtMillis = 1) }
        val model = sectionDownloadsViewModel(graph, FakeDownloads(rows))
        setContent { TestHost(graph, shell = testShell(expanded = true)) { DownloadsScreen({}, 1300.dp, SectionBar("Downloads", null), model) } }
        val most = mostBesideFilters("downloads") {
            onNode(hasContentDescription("More options")).performClick()
            pressViewItem()
        }
        assertEquals(fitting(LayoutScreen.DOWNLOADS, "downloads", list = true), most)
    }

    @Test fun aSearchOffersWhatFits() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        val session = testBrowseViewModel(graph).field
        val filters = FacetFilters(SavedStateHandle())
        val rows = types.mapIndexed { i, type -> SourcedItem("one", Item("$i", type, "Title $i", "https://x/$i")) }
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                SearchResults(
                    session, SearchState(searched = "cats", results = rows, loaded = rows.size), BrowseView.RESULTS, listOf("one", "two"), listOf("one", "two"), "All sources",
                    shelfEnv(1300.dp, names = mapOf("one" to "First source", "two" to "Second source"), prefs = graph.prefs), FeedDensity.AUTO, {}, false, {}, {}, prefs = graph.prefs, filters = filters,
                ) {}
            }
        }
        val most = mostBesideFilters("results") { pressView() }
        assertEquals(fitting(LayoutScreen.SEARCH, "results", list = false), most)
    }

    @Test fun subscriptionsShowEveryNumberOfColumnsTheyOffer() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        runBlocking { graph.db.subscriptions().insertIgnore((1..6).map { Subscription("source-${it % 2}", "https://h/$it", "Follow $it") }) }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SubscriptionsScreen({}, {}, viewModel = testSubscriptionsViewModel(graph)) } }
        val most = mostBesideFilters("subs") {
            onNodeWithTag("subs-more").performClick()
            pressViewItem()
        }
        onNode(columns).performSemanticsAction(SemanticsActions.SetProgress) { val _ = it(most.toFloat()) }
        waitUntil(timeoutMillis = WAIT) {
            val tops = onAllNodesWithTag("channel-cell").fetchSemanticsNodes().map { it.boundsInRoot.top }
            tops.count { it == tops.first() } == most
        }
    }
}
