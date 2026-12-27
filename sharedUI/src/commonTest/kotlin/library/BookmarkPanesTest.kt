package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StartSectionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test

/** docs/ui.md: a channel's bookmark items are Material's list-detail layout, one pane on a compact window and the items beside the item's page on a wide one. */
@OptIn(ExperimentalTestApi::class)
class BookmarkPanesTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource, vararg a: Any) = runBlocking { getString(r, *a) }
    private var systemBack: () -> Unit = {}

    @Composable
    private fun SystemBack(content: @Composable () -> Unit) {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
        val input = remember { DirectNavigationEventInput() }
        DisposableEffect(dispatcher) {
            dispatcher?.addInput(input)
            onDispose { dispatcher?.removeInput(input) }
        }
        systemBack = { input.backCompleted() }
        content()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.openChannel(wide: Boolean) {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(StartSectionPref, LibrarySection.BOOKMARKS)
            listOf("Alpha video", "Beta video").forEachIndexed { i, t ->
                val item = PlayItem("test", "id$i", ContentType.VIDEO, t, "https://x/$i", creatorId = "c1", creatorName = "Chan", durationSeconds = 600, thumbnails = listOf(SizedImage("https://x/$i.jpg", 320, 180)))
                graph.bookmarkRepository.add(item, 30_000L, "note $t")
                graph.bookmarkRepository.add(item, 90_000L)
            }
        }
        val card = hasContentDescription("Chan, ", substring = true)
        setContent { TestHost(graph, shell = testShell(rail = wide, large = wide)) { SystemBack { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } } }
        waitUntilAtLeastOneExists(card)
        onAllNodes(card)[0].performClick()
        waitUntilAtLeastOneExists(hasTestTag("bookmark-list-pane"))
    }

    @Test fun onACompactWindowTheItemsGiveWayToTheItemPageAndBackComesBack() = runComposeUiTest(400, 800) {
        openChannel(wide = false)
        onNodeWithTag("bookmark-item-empty").assertDoesNotExist()
        onNode(hasText("Alpha video")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("bookmark-item-page"))
        waitUntilDoesNotExist(hasTestTag("bookmark-list-pane"))
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(hasTestTag("bookmark-list-pane"))
        waitUntilDoesNotExist(hasTestTag("bookmark-item-page"))
        onNode(hasText("Beta video")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("bookmark-item-page"))
        onAllNodesWithContentDescription(s(CoreRes.string.nav_back))[0].performClick()
        waitUntilAtLeastOneExists(hasTestTag("bookmark-list-pane"))
    }

    @Test fun onAWideWindowTheItemsAndTheItemPageShowSideBySide() = runComposeUiTest(1300, 900) {
        openChannel(wide = true)
        onNodeWithTag("bookmark-list-pane").assertExists()
        onNodeWithTag("bookmark-item-empty").assertExists()
        onNodeWithTag("bookmark-pane-handle").assertExists()
        onAllNodes(hasText("Alpha video"))[0].performClick()
        waitUntilAtLeastOneExists(hasTestTag("bookmark-item-page"))
        onNodeWithTag("bookmark-list-pane").assertExists()
        onNodeWithTag("bookmark-item-empty").assertDoesNotExist()
        // why: with the items beside it the item page has no Back arrow of its own
        onAllNodesWithContentDescription(s(CoreRes.string.nav_back)).assertCountEquals(1)
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(hasTestTag("bookmark-item-empty"))
        onNodeWithTag("bookmark-list-pane").assertExists()
    }

    @Test fun theItemPageWithStoredThumbnailsRendersWithoutBrandingAndStillPlays() = runComposeUiTest(400, 800) {
        openChannel(wide = false)
        onNode(hasText("Alpha video")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("bookmark-item-page"))
        val play = s(CoreRes.string.player_play)
        waitUntilAtLeastOneExists(SemanticsMatcher("Play action") { it.config.getOrNull(SemanticsActions.OnClick)?.label == play })
    }

    @Test fun theItemPageIsTitledWithTheItemNotTheChannel() = runComposeUiTest(400, 800) {
        openChannel(wide = false)
        onNode(hasText("Alpha video")).performClick()
        waitUntilAtLeastOneExists(hasTestTag("bookmark-item-page"))
        onAllNodes(isHeading() and hasText("Alpha video")).assertCountEquals(1)
        onAllNodes(isHeading() and hasText("Chan")).assertCountEquals(0)
    }
}
