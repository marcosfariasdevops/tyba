package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseView
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Notices
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_subscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_subscribed
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_confirm
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subscribe_title
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WAIT = 15_000L

/** Following a channel from a Browse card (docs/ui.md): the menu, the dialog and the notice name the channel only where the card does. */
@OptIn(ExperimentalTestApi::class)
class BrowseSubscribeTest : UiTest() {
    private val creator = CreatorRef("c", "Night Owl")
    private val series = Item("s", ContentType.COMIC, "Lantern", "https://x/s", creator = creator, kind = ItemKind.SERIES, contentRating = ContentRating.EROTICA)
    private val followed = mutableListOf<CreatorRef>()

    private fun ComposeUiTest.count(text: String) = onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun ComposeUiTest.await(text: String) = waitUntil(timeoutMillis = WAIT) { count(text) > 0 }

    /** Draws the card of [item] under [gate] and opens its menu. */
    private fun ComposeUiTest.openMenu(gate: ContentGate, item: Item) {
        val graph = testGraph()
        val groups = runBlocking { graph.groups.grouped().first() }
        setContent {
            TestHost(graph) {
                val host = remember { SnackbarHostState() }
                CompositionLocalProvider(LocalContentGate provides gate, LocalNotices provides Notices(host, rememberCoroutineScope())) {
                    val subscribe = rememberSubscribe(BrowseUiState(groups = groups)) { _, to, _, _ -> followed += to }
                    SourcedEntry(SourcedItem("one", item), GridLayout(FeedDensity.AUTO, 400.dp), shelfEnv(400.dp, prefs = graph.prefs, onSubscribe = subscribe))
                    SnackbarHost(host)
                }
            }
        }
        val more = hasContentDescription(runBlocking { getString(CoreRes.string.common_more) })
        waitUntil(timeoutMillis = WAIT) { onAllNodes(more).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(more).onFirst().performClick()
    }

    /** Follows the channel of a card under [gate] through its menu, and returns whether its name was drawn at any step. */
    private fun ComposeUiTest.follow(gate: ContentGate, called: String): Boolean {
        openMenu(gate, Item("v", ContentType.VIDEO, "Title", "https://x/v", creator = creator, contentRating = ContentRating.EROTICA))
        val (follow, title, following) = runBlocking { Triple(getString(Res.string.browse_subscribe, called), getString(CoreRes.string.subscribe_title, called), getString(Res.string.browse_subscribed, called)) }
        await(follow)
        var named = count(creator.name) > 0
        onNodeWithText(follow).performClick()
        val confirm = runBlocking { getString(CoreRes.string.subscribe_confirm) }
        waitUntil(timeoutMillis = WAIT) { onAllNodesWithText(confirm).fetchSemanticsNodes().isNotEmpty() }
        await(title)
        named = named || count(creator.name) > 0
        onNodeWithText(confirm).performClick()
        await(following)
        return named || count(creator.name) > 0
    }

    @Test fun aBlurredCardFollowsItsChannelWithoutNamingIt() = runComposeUiTest(800, 1000) {
        assertEquals(false, follow(ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR), "••••• •••"))
        assertEquals(listOf(creator), followed)
    }

    // why: the dialog the act opens names the series, which the blurred card hides
    @Test fun aBlurredSeriesCardOffersNoMediaLink() = runComposeUiTest(800, 1000) {
        openMenu(ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR), series)
        await(runBlocking { getString(Res.string.browse_subscribe, "••••• •••") })
        assertEquals(0, count(runBlocking { getString(CoreRes.string.media_link_menu) }))
    }

    @Test fun aSeriesCardTheGateShowsOffersTheMediaLink() = runComposeUiTest(800, 1000) {
        openMenu(ContentGate(max = ContentRating.PORNOGRAPHIC), series)
        await(runBlocking { getString(CoreRes.string.media_link_menu) })
    }

    @Test fun theChannelsOfTheResultsLeaveOutTheOnesOfBlurredResults() = runComposeUiTest(1000, 1000) {
        val graph = testGraph()
        val session = testBrowseViewModel(graph).field
        val results = listOf(
            SourcedItem("one", Item("v", ContentType.VIDEO, "Blurred", "https://x/v", creator = creator, contentRating = ContentRating.EROTICA)),
            SourcedItem("one", Item("w", ContentType.VIDEO, "Shown", "https://x/w", creator = CreatorRef("d", "Day Lark"))),
        )
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalContentGate provides ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)) {
                    SearchResults(
                        session, SearchState(searched = "birds", results = results, loaded = results.size), BrowseView.RESULTS, listOf("one"), listOf("one"), "All sources",
                        shelfEnv(1000.dp, prefs = graph.prefs), FeedDensity.AUTO, {}, false, {}, {}, prefs = graph.prefs,
                    ) {}
                }
            }
        }
        await("Day Lark")
        assertEquals(0, count(creator.name))
    }

    @Test fun aCardTheGateShowsNamesTheChannelItFollows() = runComposeUiTest(800, 1000) {
        assertEquals(true, follow(ContentGate(max = ContentRating.PORNOGRAPHIC), "Night Owl"))
        assertEquals(listOf(creator), followed)
    }
}
