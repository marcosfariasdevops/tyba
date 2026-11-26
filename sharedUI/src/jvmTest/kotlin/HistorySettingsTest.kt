package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.core.library.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Repo
import io.gitlab.marcosfariasdev.tyba.core.library.Retention
import io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.core.library.historyKeepPref
import io.gitlab.marcosfariasdev.tyba.core.library.historyRecordPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.set
import io.gitlab.marcosfariasdev.tyba.core.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class HistorySettingsTest {
    private fun ComposeUiTest.history(db: TybaDatabase, library: Library) {
        runBlocking {
            db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))
            db.extensions().upsertInstalled(InstalledExtension("rss", "https://r/index.json", "RSS", "1", "{}", "", "sig", 0))
            db.history().upsert(HistoryEntry("rss", "v", ContentType.VIDEO, "V", "u", lastWatchedAtMillis = 1))
            db.history().upsert(HistoryEntry("other", "w", ContentType.VIDEO, "W", "u", lastWatchedAtMillis = 1))
        }
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.HISTORY, {}, null) } }
        onNodeWithText("Per source").performScrollTo().performClick()
        onNodeWithTag("history-source-rss").performClick()
    }

    @Test
    fun theRecordSwitchWritesThePerSourcePref() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        history(db, library)
        val tag = "history-record-rss"
        onNodeWithTag(tag).performScrollTo()
        onNode(hasAnyAncestor(hasTestTag(tag)) and isToggleable(), useUnmergedTree = true).assertIsOn().performClick()
        waitUntil { !runBlocking { library.pref(historyRecordPref("rss")).first() } }
    }

    @Test
    fun keepForPicksAndDefaultFollowsTheGlobalChoice() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        history(db, library)
        assertNull(runBlocking { library.pref(historyKeepPref("rss")).first() })
        onNodeWithTag("history-keep-rss").performScrollTo().performClick()
        onNodeWithText("30 days").performClick()
        waitUntil { runBlocking { library.pref(historyKeepPref("rss")).first() } == Retention.DAYS_30 }
        assertEquals(Retention.FOREVER, runBlocking { library.pref(HistoryKeepPref).first() })
    }

    @Test
    fun clearingASourceAsksFirstAndLeavesOthers() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        history(db, library)
        onNodeWithTag("history-clear-rss").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("history-clear-rss")) and hasClickAction(), useUnmergedTree = true).performClick()
        assertEquals(2, runBlocking { db.history().list().size })
        onNode(hasText("Clear") and hasAnyAncestor(isDialog()), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { db.history().list().map { it.source } } == listOf("other") }
    }

    @Test
    fun perSourceIsOneTileSayingWhatChanged() = runComposeUiTest {
        val db = testDatabase()
        val library = testLibrary(db)
        runBlocking {
            db.extensions().insertRepos(listOf(Repo("https://r/index.json", "k")))
            db.extensions().upsertInstalled(InstalledExtension("rss", "https://r/index.json", "RSS", "1", "{}", "", "sig", 0))
            library.set(historyKeepPref("rss"), Retention.DAYS_7)
        }
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.HISTORY, {}, null) } }
        onNodeWithText("1 of 1 changed").performScrollTo().assertExists()
        onAllNodesWithTag("history-record-rss").assertCountEquals(0)
    }

    @Test
    fun settingsSearchFindsTheRetentionRows() {
        val titles = Setting.all.filter { it.section == SettingsSection.HISTORY }.map { it.title.key }
        assertEquals(listOf("playback_pause_history", "history_keep", "history_per_source", "history_source_record", "history_source_keep", "history_source_clear", "tracking_auto", "tracking_scale"), titles)
    }
}
