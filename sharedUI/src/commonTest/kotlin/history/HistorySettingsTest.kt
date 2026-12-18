package io.gitlab.marcosfariasdev.tyba.sharedui.history

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.Retention
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.historyKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.historyRecordPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class HistorySettingsTest : UiTest() {
    private fun ComposeUiTest.history(db: TybaDatabase, graph: TestGraph) {
        runBlocking {
            db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))
            db.extensions().upsertInstalled(InstalledExtension("rss", "https://r/index.json", "RSS", "1", "{}", "", "sig", 0))
            db.history().upsert(HistoryEntry("rss", "v", ContentType.VIDEO, "V", "u", lastWatchedAtMillis = 1))
            db.history().upsert(HistoryEntry("other", "w", ContentType.VIDEO, "W", "u", lastWatchedAtMillis = 1))
        }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.HISTORY, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNodeWithText("Per source").performScrollTo().performClick()
        onNodeWithTag("history-source-rss").performClick()
    }

    @Test
    fun theRecordSwitchWritesThePerSourcePref() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        history(db, graph)
        val tag = "history-record-rss"
        onNodeWithTag(tag).performScrollTo()
        onNode(hasAnyAncestor(hasTestTag(tag)) and isToggleable(), useUnmergedTree = true).assertIsOn().performClick()
        waitUntil { !runBlocking { graph.prefs.pref(historyRecordPref("rss")).first() } }
    }

    @Test
    fun keepForPicksAndDefaultFollowsTheGlobalChoice() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        history(db, graph)
        assertNull(runBlocking { graph.prefs.pref(historyKeepPref("rss")).first() })
        onNodeWithTag("history-keep-rss").performScrollTo().performClick()
        onNodeWithText("30 days").performClick()
        waitUntil { runBlocking { graph.prefs.pref(historyKeepPref("rss")).first() } == Retention.DAYS_30 }
        assertEquals(Retention.FOREVER, runBlocking { graph.prefs.pref(HistoryKeepPref).first() })
    }

    @Test
    fun clearingASourceAsksFirstAndLeavesOthers() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        history(db, graph)
        onNodeWithTag("history-clear-rss").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("history-clear-rss")) and hasClickAction(), useUnmergedTree = true).performClick()
        assertEquals(2, runBlocking { db.history().list().size })
        onNode(hasText("Clear") and hasAnyAncestor(isDialog()), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { db.history().list().map { it.source } } == listOf("other") }
    }

    @Test
    fun perSourceIsOneTileSayingWhatChanged() = runComposeUiTest {
        val db = testDatabase()
        val graph = testGraph(db)
        runBlocking {
            db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))
            db.extensions().upsertInstalled(InstalledExtension("rss", "https://r/index.json", "RSS", "1", "{}", "", "sig", 0))
            graph.prefs.set(historyKeepPref("rss"), Retention.DAYS_7)
        }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.HISTORY, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitUntilAtLeastOneExists(hasText("1 of 1 changed", substring = true), 5_000)
        onNodeWithText("1 of 1 changed").performScrollTo().assertExists()
        onAllNodesWithTag("history-record-rss").assertCountEquals(0)
    }

    @Test
    fun settingsSearchFindsTheRetentionRows() {
        val titles = Setting.all.filter { it.section == SettingsSection.HISTORY }.map { it.title.key }
        assertEquals(listOf("playback_pause_history", "history_keep", "history_per_source", "history_source_record", "history_source_keep", "history_source_clear"), titles)
    }
}
