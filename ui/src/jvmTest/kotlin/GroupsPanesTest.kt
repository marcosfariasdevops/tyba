package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.core.library.createGroup
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** ADR 0046: Groups is Material's list-detail layout, one pane on a compact window and both side by side on a wide one. */
@OptIn(ExperimentalTestApi::class)
class GroupsPanesTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource, vararg a: Any) = runBlocking { getString(r, *a) }
    private var systemBack: () -> Unit = {}

    /** Feeds the system back event the way the mouse's back button does (see `mouseNavigation`), as Android's back gesture or Esc would. */
    @Composable
    private fun SystemBack(content: @Composable () -> Unit) {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
        val input = remember { DirectNavigationEventInput() }
        DisposableEffect(dispatcher) { dispatcher?.addInput(input); onDispose { dispatcher?.removeInput(input) } }
        systemBack = { input.backCompleted() }
        content()
    }

    private val rows = hasTestTag("group-row") or hasTestTag("group-card")

    @Test fun onACompactWindowTheListGivesWayToTheEditorAndBackComesBack() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        runBlocking { library.createGroup("Retro"); library.createGroup("Chill") }
        setContent { TestHost(library, shell = testShell()) { SystemBack { GroupsScreen(library, onBack = {}) } } }
        waitUntilAtLeastOneExists(rows)
        onNodeWithTag("group-detail-empty").assertDoesNotExist()
        onAllNodes(rows).onFirst().performClick()
        waitUntilAtLeastOneExists(hasTestTag("group-editor-list"))
        waitUntilDoesNotExist(rows)
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(rows)
        waitUntilDoesNotExist(hasTestTag("group-editor-list"))
        onAllNodes(rows).onFirst().performClick()
        waitUntilAtLeastOneExists(hasTestTag("group-editor-list"))
        onNodeWithContentDescription(s(Res.string.nav_back)).performClick()
        waitUntilAtLeastOneExists(rows)
    }

    @Test fun onACompactWindowBackAsksBeforeDroppingADraft() = runDesktopComposeUiTest(400, 800) {
        val library = testLibrary()
        runBlocking { library.createGroup("Retro") }
        setContent { TestHost(library, shell = testShell()) { SystemBack { GroupsScreen(library, onBack = {}) } } }
        waitUntilAtLeastOneExists(rows)
        onAllNodes(rows).onFirst().performClick()
        waitUntilAtLeastOneExists(hasTestTag("group-editor-list"))
        onNode(hasSetTextAction() and hasText("Retro")).performTextInput(" draft")
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(hasText(s(Res.string.groups_discard_title)))
        onNodeWithText(s(Res.string.groups_discard_confirm)).performClick()
        waitUntilAtLeastOneExists(rows)
    }

    @Test fun onAWideWindowTheListAndTheEditorShowSideBySide() = runDesktopComposeUiTest(1300, 900) {
        val library = testLibrary()
        runBlocking { library.createGroup("Retro"); library.createGroup("Chill") }
        setContent { TestHost(library, shell = testShell(rail = true, large = true)) { SystemBack { GroupsScreen(library, onBack = {}) } } }
        waitUntilAtLeastOneExists(rows)
        onNodeWithTag("groups-list-pane").assertExists()
        onNodeWithTag("group-detail-empty").assertExists()
        onNodeWithTag("groups-pane-handle").assertExists()
        onAllNodes(rows).onFirst().performClick()
        waitUntilAtLeastOneExists(hasTestTag("group-editor-list"))
        onNodeWithTag("group-detail-empty").assertDoesNotExist()
        onAllNodes(rows).assertCountEquals(2)
        onAllNodes(rows).onFirst().assertIsSelected()
        onNodeWithTag("groups-pane-handle").assertExists()
        // why: picking another group swaps the editor without leaving the list
        onAllNodes(rows)[1].performClick()
        waitUntilAtLeastOneExists(hasSetTextAction() and hasText("Chill"))
        onAllNodes(rows)[1].assertIsSelected()
        // why: with the list beside it the editor has no Back arrow of its own; only the list's arrow (out of Groups) is left
        onAllNodesWithContentDescription(s(Res.string.nav_back)).assertCountEquals(1)
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(hasTestTag("group-detail-empty"))
        waitUntilDoesNotExist(hasTestTag("group-editor-list"))
        assertEquals(2, onAllNodes(rows).fetchSemanticsNodes().size)
    }
}
