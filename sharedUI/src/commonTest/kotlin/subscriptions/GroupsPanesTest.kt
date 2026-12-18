package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_channels_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_category_remove_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_discard_confirm
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_discard_title
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.groups_view_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md: the groups fill the window and the editor replaces them, on every window. */
@OptIn(ExperimentalTestApi::class)
class GroupsPanesTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource, vararg a: Any) = runBlocking { getString(r, *a) }
    private var systemBack: () -> Unit = {}

    /** Feeds the system back event the way the mouse's back button does (see `mouseNavigation`), as Android's back gesture or Esc would. */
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

    private val rows = hasTestTag("group-row") or hasTestTag("group-card")

    @Test fun onACompactWindowTheListGivesWayToTheEditorAndBackComesBack() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        runBlocking {
            graph.groups.create("Retro")
            graph.groups.create("Chill")
        }
        setContent { TestHost(graph, shell = testShell()) { SystemBack { GroupsScreen(onBack = {}, viewModel = testGroupsViewModel(graph)) } } }
        waitUntilAtLeastOneExists(rows)
        onAllNodes(rows).onFirst().performClick()
        waitUntilAtLeastOneExists(hasTestTag("group-editor-list"))
        waitUntilDoesNotExist(rows)
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(rows)
        waitUntilDoesNotExist(hasTestTag("group-editor-list"))
        onAllNodes(rows).onFirst().performClick()
        waitUntilAtLeastOneExists(hasTestTag("group-editor-list"))
        onNodeWithContentDescription(s(CoreRes.string.nav_back)).performClick()
        waitUntilAtLeastOneExists(rows)
    }

    @Test fun onACompactWindowBackAsksBeforeDroppingADraft() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        runBlocking { graph.groups.create("Retro") }
        setContent { TestHost(graph, shell = testShell()) { SystemBack { GroupsScreen(onBack = {}, viewModel = testGroupsViewModel(graph)) } } }
        waitUntilAtLeastOneExists(rows)
        onAllNodes(rows).onFirst().performClick()
        waitUntilAtLeastOneExists(hasTestTag("group-editor-list"))
        onNode(hasSetTextAction() and hasText("Retro")).performTextInput(" draft")
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(hasText(s(SubscriptionsRes.string.groups_discard_title)))
        onNodeWithText(s(SubscriptionsRes.string.groups_discard_confirm)).performClick()
        waitUntilAtLeastOneExists(rows)
    }

    @Test fun onAWideWindowTooTheEditorReplacesTheList() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        runBlocking {
            graph.groups.create("Retro")
            graph.groups.create("Chill")
        }
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { SystemBack { GroupsScreen(onBack = {}, viewModel = testGroupsViewModel(graph)) } } }
        waitUntilAtLeastOneExists(rows)
        onAllNodes(rows).onFirst().performClick()
        waitUntilAtLeastOneExists(hasTestTag("group-editor-list"))
        waitUntilDoesNotExist(rows)
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(rows)
        assertEquals(2, onAllNodes(rows).fetchSemanticsNodes().size)
    }

    @Test fun aGroupOfYourOwnShowsItsChannelsFromItsMenu() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        runBlocking { graph.groups.create("Retro") }
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { GroupsScreen(onBack = {}, viewModel = testGroupsViewModel(graph)) } }
        waitUntilAtLeastOneExists(rows)
        onAllNodesWithContentDescription(s(CoreRes.string.common_more)).onFirst().performClick()
        onNodeWithText(s(SubscriptionsRes.string.groups_view_channels)).performClick()
        waitUntilAtLeastOneExists(hasText(s(SubscriptionsRes.string.groups_category_channels_title, "Retro")))
        onNodeWithText(s(SubscriptionsRes.string.groups_category_remove_hint)).assertDoesNotExist()
    }
}
