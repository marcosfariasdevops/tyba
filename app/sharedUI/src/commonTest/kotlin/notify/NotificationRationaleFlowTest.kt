package io.gitlab.marcosfariasdev.tyba.sharedui.notify

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotificationAskedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotificationNeed
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.devices.BackgroundReach
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.empty_feed_no_sources_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_refused_sync
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md, asking for notifications: a short reason when something first needs them, and the action goes on whatever the answer. */
@OptIn(ExperimentalTestApi::class)
class NotificationRationaleFlowTest : UiTest() {
    private class Reach(override var needsNotificationPermission: Boolean = true, private val answer: CompletableDeferred<Boolean> = CompletableDeferred(false)) : BackgroundReach {
        var requests = 0
        override val batteryExempt = MutableStateFlow(true)
        override fun requestBatteryExemption() = Unit
        override suspend fun requestNotifications(): Boolean {
            requests++
            return answer.await()
        }
    }

    private fun s(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.sheets() = onAllNodesWithTag("notification-rationale").fetchSemanticsNodes().size

    private fun ComposeUiTest.start(graph: TestGraph, reach: Reach) {
        setContent { TestApp(graph, testPlayerUi(graph), backgroundReach = reach) }
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(s(Res.string.empty_feed_no_sources_title)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.keepSyncing(graph: TestGraph) {
        runBlocking { graph.prefs.set(SyncReachablePref, true) }
        waitForIdle()
    }

    private fun asked(graph: TestGraph) = runBlocking { graph.prefs.prefValue(NotificationAskedPref) }

    @Test fun allowingAsksTheSystemAndARefusalSaysTheActionGoesOn() = runComposeUiTest(textDialogWidth, 900) {
        val graph = testGraph()
        val reach = Reach()
        start(graph, reach)
        assertEquals(0, sheets())
        keepSyncing(graph)
        waitUntil(timeoutMillis = 15_000) { sheets() == 1 }
        onNodeWithTag("notify-ask-allow").performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(s(Res.string.notify_refused_sync)).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, reach.requests)
        assertEquals(0, sheets())
        assertEquals(setOf(NotificationNeed.SYNC), asked(graph))
    }

    @Test fun theReasonCountsAsGivenWhileTheSystemStillAsks() = runComposeUiTest(textDialogWidth, 900) {
        val graph = testGraph()
        val answer = CompletableDeferred<Boolean>()
        val reach = Reach(answer = answer)
        start(graph, reach)
        keepSyncing(graph)
        waitUntil(timeoutMillis = 15_000) { sheets() == 1 }
        onNodeWithTag("notify-ask-allow").performClick()
        waitForIdle()
        assertEquals(0, sheets())
        assertEquals(setOf(NotificationNeed.SYNC), asked(graph))
        answer.complete(false)
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(s(Res.string.notify_refused_sync)).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, reach.requests)
    }

    @Test fun notNowDoesNotAskTheSystemNorAskAgain() = runComposeUiTest(textDialogWidth, 900) {
        val graph = testGraph()
        val reach = Reach()
        start(graph, reach)
        keepSyncing(graph)
        waitUntil(timeoutMillis = 15_000) { sheets() == 1 }
        onNodeWithTag("notify-ask-later").performClick()
        waitForIdle()
        assertEquals(0, reach.requests)
        runBlocking { graph.prefs.set(SyncReachablePref, false) }
        waitForIdle()
        keepSyncing(graph)
        onNodeWithTag("notification-rationale").assertDoesNotExist()
    }

    @Test fun nothingIsAskedWhereThePermissionIsNotNeeded() = runComposeUiTest(textDialogWidth, 900) {
        val graph = testGraph()
        start(graph, Reach(needsNotificationPermission = false))
        keepSyncing(graph)
        assertEquals(0, sheets())
        assertEquals(emptySet(), asked(graph))
    }
}
