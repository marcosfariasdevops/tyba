package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class FailedSubscriptionsTest {
    private fun seeded(db: TybaDatabase) = testLibrary(db).also {
        runBlocking {
            db.subscriptions().upsert(Subscription("rss", "https://h/a", "Alpha", lastError = "boom"))
            db.subscriptions().upsert(Subscription("rss", "https://h/b", "Beta"))
        }
    }

    @Test
    fun listsAndUnsubscribes() = runComposeUiTest {
        val db = testDatabase()
        val library = seeded(db)
        setContent { TestHost(library) { FailedSubscriptionsScreen(library) {} } }
        waitUntil { onAllNodesWithTag("failed-row").fetchSemanticsNodes().size == 1 }
        onNodeWithText("Alpha", useUnmergedTree = true).assertExists()
        onNodeWithText("boom", substring = true, useUnmergedTree = true).assertExists()
        onNodeWithContentDescription(runBlocking { getString(Res.string.common_more) }).performClick()
        onNodeWithText(runBlocking { getString(Res.string.subs_unsubscribe) }).performClick()
        onAllNodesWithText(runBlocking { getString(Res.string.subs_unsubscribe) }).onLast().performClick()
        waitUntil { runBlocking { db.subscriptions().list().none { it.name == "Alpha" } } }
        onNodeWithText(runBlocking { getString(Res.string.failed_empty) }).assertExists()
    }

    @Test
    fun subscriptionsShowBadge() = runComposeUiTest {
        val library = seeded(testDatabase())
        setContent { TestHost(library) { SubscriptionsScreen(library, onManageGroups = {}, onBack = {}) } }
        waitUntil { onAllNodesWithTag("failed-badge", useUnmergedTree = true).fetchSemanticsNodes().size == 1 }
    }

    @Test
    fun settingsEntryOpensPage() = runComposeUiTest {
        val library = seeded(testDatabase())
        var opened = false
        val shell = Shell(rail = false, wide = false, openSettings = {}, openChannel = {}, reselectedRoutes = MutableSharedFlow(), openFailedSubscriptions = { opened = true })
        setContent { TestHost(library, shell = shell) { SettingsScreen(library, SettingsSection.SUBSCRIPTIONS, {}, null) } }
        onNodeWithTag("failed-entry").performClick()
        assertTrue(opened)
    }
}
