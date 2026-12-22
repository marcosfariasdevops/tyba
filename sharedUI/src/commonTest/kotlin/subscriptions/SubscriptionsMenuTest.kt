package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** The checkbox rows of a subscription's menu (docs/ui.md): "Always archive" and "Show in Inbox" say their state and leave the menu open. */
@OptIn(ExperimentalTestApi::class)
class SubscriptionsMenuTest : UiTest() {
    private fun state(value: ToggleableState) = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, value)

    @Test fun theCheckboxRowsLeaveTheMenuOpenAndSayTheirState() = runComposeUiTest(1000, 800) {
        val graph = testGraph(testDatabase())
        runBlocking { graph.db.subscriptions().insertIgnore(listOf(Subscription("rss", "https://h/alpha", "Alpha"))) }
        setContent { TestHost(graph, shell = testShell()) { SubscriptionsScreen({}, {}, viewModel = testSubscriptionsViewModel(graph)) } }
        val entry = hasTestTag("channel-row") or hasTestTag("channel-cell")
        waitUntilAtLeastOneExists(entry, timeoutMillis = 30_000)
        onNode(entry).performTouchInput { longClick() }
        listOf("Always archive" to false, "Show in Inbox" to true).forEach { (label, on) ->
            waitUntilAtLeastOneExists(hasText(label) and state(ToggleableState(on)))
            onNodeWithText(label).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)).performClick()
            waitUntilAtLeastOneExists(hasText(label) and state(ToggleableState(!on)))
        }
    }
}
