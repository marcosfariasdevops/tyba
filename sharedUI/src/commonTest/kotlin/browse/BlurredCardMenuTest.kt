package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.SourcedItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.library.shelfEnv
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_subscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_menu
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WAIT = 15_000L

/** The menu of a series card in Browse (docs/ui.md): the media link dialog names the series, so only a card the gate shows offers it. */
@OptIn(ExperimentalTestApi::class)
class BlurredCardMenuTest : UiTest() {
    private val series = Item("s", ContentType.COMIC, "Lantern", "https://x/s", creator = CreatorRef("c", "Night Owl"), kind = ItemKind.SERIES, contentRating = ContentRating.EROTICA)

    private fun string(res: StringResource, vararg args: Any) = runBlocking { getString(res, *args) }

    private fun ComposeUiTest.count(text: String) = onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().size

    /** Opens the menu of [series]' card under [gate], and returns how many entries offer the media link. */
    private fun ComposeUiTest.mediaLinks(gate: ContentGate): Int {
        val graph = testGraph()
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalContentGate provides gate) {
                    SourcedEntry(SourcedItem("one", series), GridLayout(FeedDensity.AUTO, 400.dp), shelfEnv(400.dp, prefs = graph.prefs))
                }
            }
        }
        val more = hasContentDescription(string(CoreRes.string.common_more))
        waitUntil(timeoutMillis = WAIT) { onAllNodes(more).fetchSemanticsNodes().isNotEmpty() }
        onAllNodes(more).onFirst().performClick()
        // why: the act to follow the channel is there on either card, so the menu is open once it shows
        val follow = string(Res.string.browse_subscribe, "").trim()
        waitUntil(timeoutMillis = WAIT) { count(follow) > 0 }
        return count(string(CoreRes.string.media_link_menu))
    }

    @Test fun aBlurredSeriesCardOffersNoMediaLink() = runComposeUiTest(800, 1000) {
        assertEquals(0, mediaLinks(ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)))
    }

    @Test fun aSeriesCardTheGateShowsOffersTheMediaLink() = runComposeUiTest(800, 1000) {
        assertEquals(1, mediaLinks(ContentGate(max = ContentRating.PORNOGRAPHIC)))
    }
}
