package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.failed_empty
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.FailedSubscriptionsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_unsubscribe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class FailedSubscriptionsTest : UiTest() {
    private fun seeded(db: TybaDatabase) = testGraph(db).also {
        runBlocking {
            db.subscriptions().upsert(Subscription("rss", "https://h/a", "Alpha", lastError = "boom"))
            db.subscriptions().upsert(Subscription("rss", "https://h/b", "Beta"))
        }
    }

    @Test
    fun listsAndUnsubscribes() = runComposeUiTest {
        val db = testDatabase()
        val graph = seeded(db)
        setContent { TestHost(graph) { FailedSubscriptionsScreen({}, testFailedSubscriptionsViewModel(graph)) } }
        waitUntil { onAllNodesWithTag("failed-row").fetchSemanticsNodes().size == 1 }
        onNodeWithText("Alpha", useUnmergedTree = true).assertExists()
        onNodeWithText("boom", substring = true, useUnmergedTree = true).assertExists()
        onNodeWithContentDescription(runBlocking { getString(CoreRes.string.common_more) }).performClick()
        onNodeWithText(runBlocking { getString(CoreRes.string.subs_unsubscribe) }).performClick()
        onAllNodesWithText(runBlocking { getString(CoreRes.string.subs_unsubscribe) }).onLast().performClick()
        waitUntil { runBlocking { db.subscriptions().list().none { it.name == "Alpha" } } }
        onNodeWithText(runBlocking { getString(SubscriptionsRes.string.failed_empty) }).assertExists()
    }

    @Test
    fun unsubscribingFromAFailingSourceLeavesTheOthersOfItsWork() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking {
            db.subscriptions().upsert(Subscription("a", "s", "Alpha", kind = SubscriptionKind.SERIES, lastError = "boom"))
            db.subscriptions().upsert(Subscription("b", "s", "Beta", kind = SubscriptionKind.SERIES))
            db.workSources().upsertAll(listOf("a", "b").mapIndexed { i, source -> WorkSource(source, "s", "a", "s", i, "Show", "", null, ContentType.COMIC, 1) })
        }
        setContent { TestHost(graph) { FailedSubscriptionsScreen({}, testFailedSubscriptionsViewModel(graph)) } }
        waitUntil { onAllNodesWithTag("failed-row").fetchSemanticsNodes().size == 1 }
        onNodeWithContentDescription(runBlocking { getString(CoreRes.string.common_more) }).performClick()
        onNodeWithText(runBlocking { getString(CoreRes.string.subs_unsubscribe) }).performClick()
        onAllNodesWithText(runBlocking { getString(CoreRes.string.subs_unsubscribe) }).onLast().performClick()
        waitUntil { runBlocking { db.subscriptions().list().none { it.name == "Alpha" } } }
        assertEquals(listOf("Beta"), runBlocking { db.subscriptions().list().map { it.name } })
    }

    @Test
    fun rightClickOnARowOpensItsMenu() = runComposeUiTest {
        val db = testDatabase()
        val graph = seeded(db)
        setContent { TestHost(graph) { FailedSubscriptionsScreen({}, testFailedSubscriptionsViewModel(graph)) } }
        waitUntil { onAllNodesWithTag("failed-row").fetchSemanticsNodes().size == 1 }
        onNodeWithTag("failed-row").performMouseInput { rightClick() }
        onNodeWithText(runBlocking { getString(CoreRes.string.subs_unsubscribe) }).performClick()
        onAllNodesWithText(runBlocking { getString(CoreRes.string.subs_unsubscribe) }).onLast().performClick()
        waitUntil { runBlocking { db.subscriptions().list().none { it.name == "Alpha" } } }
    }

    @Test
    fun subscriptionsShowBadge() = runComposeUiTest {
        val graph = seeded(testDatabase())
        setContent { TestHost(graph) { SubscriptionsScreen(onManageGroups = {}, onBack = {}, viewModel = testSubscriptionsViewModel(graph)) } }
        waitUntil { onAllNodesWithTag("failed-badge", useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
    }

    @Test
    fun settingsEntryOpensPage() = runComposeUiTest {
        val graph = seeded(testDatabase())
        val stack = NavState()
        setContent { TestHost(graph, shell = testShell(stack = stack)) { SettingsScreen(SettingsSection.SUBSCRIPTIONS, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithTag("failed-entry").performClick()
        assertEquals(FailedSubscriptionsRoute, stack.top)
    }
}
