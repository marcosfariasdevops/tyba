package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** ADR 0059: Subscriptions is Material's list-detail layout, the opened channel its detail pane. */
@OptIn(ExperimentalTestApi::class)
class SubscriptionsPanesTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }
    private var systemBack: () -> Unit = {}

    @Composable
    private fun SystemBack(content: @Composable () -> Unit) {
        val dispatcher = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
        val input = remember { DirectNavigationEventInput() }
        DisposableEffect(dispatcher) { dispatcher?.addInput(input); onDispose { dispatcher?.removeInput(input) } }
        systemBack = { input.backCompleted() }
        content()
    }

    private fun seeded() = testDatabase().let { db ->
        testLibrary(db).also {
            runBlocking {
                db.subscriptions().upsert(Subscription("rss", "https://h/a", "Alpha"))
                db.subscriptions().upsert(Subscription("rss", "https://h/b", "Beta"))
            }
        }
    }

    private val cells = hasTestTag("channel-cell") or hasTestTag("channel-row")

    @Test fun paneKeysRoundTrip() {
        val channel = ChannelRoute("rss", "https://h/a", "Alpha", null)
        assertEquals(channel, paneRoute(channel.paneKey()))
        val creator = CreatorRoute(7, "Seven")
        assertEquals(creator, paneRoute(creator.paneKey()))
    }

    @Test fun onACompactWindowTheChannelReplacesTheListAndBackComesBack() = runDesktopComposeUiTest(400, 800) {
        val library = seeded()
        setContent { TestHost(library, shell = testShell()) { SystemBack { SubscriptionsScreen(library, onManageGroups = {}, onBack = {}) } } }
        waitUntilAtLeastOneExists(cells)
        onNodeWithTag("subs-detail-empty").assertDoesNotExist()
        onAllNodes(cells)[0].performClick()
        waitUntilDoesNotExist(cells)
        onNodeWithTag("subs-detail-pane").assertExists()
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(cells)
        onAllNodes(cells)[0].performClick()
        waitUntilDoesNotExist(cells)
        // why: on one pane the channel keeps its Back arrow, and it leads back to the list
        onNodeWithContentDescription(s(Res.string.nav_back)).performClick()
        waitUntilAtLeastOneExists(cells)
    }

    @Test fun onAWideWindowTheChannelShowsBesideTheList() = runDesktopComposeUiTest(1300, 900) {
        val library = seeded()
        setContent { TestHost(library, shell = testShell(rail = true, large = true)) { SystemBack { SubscriptionsScreen(library, onManageGroups = {}, onBack = {}) } } }
        waitUntilAtLeastOneExists(cells)
        onNodeWithTag("subs-detail-empty").assertExists()
        onNodeWithTag("subs-pane-handle").assertExists()
        onAllNodes(cells)[0].performClick()
        waitUntilDoesNotExist(hasTestTag("subs-detail-empty"))
        onAllNodes(cells).assertCountEquals(2)
        onAllNodes(cells)[0].assertIsSelected()
        waitUntilAtLeastOneExists(hasText("Alpha") and !cells)
        // why: with the list beside it the channel has no Back arrow; only the list's (out of Subscriptions) is left
        onAllNodesWithContentDescription(s(Res.string.nav_back)).assertCountEquals(1)
        onAllNodes(cells)[1].performClick()
        waitUntilAtLeastOneExists(hasText("Beta") and !cells)
        onAllNodes(cells)[1].assertIsSelected()
        runOnIdle { systemBack() }
        waitUntilAtLeastOneExists(hasTestTag("subs-detail-empty"))
        onAllNodes(cells).assertCountEquals(2)
    }
}
