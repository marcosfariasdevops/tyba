package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilExactlyOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Retention
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.historyKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.historyRecordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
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
        // why: the installed sources load from Room on another dispatcher, so the row can come after the click above (#316)
        waitUntilExactlyOneExists(hasTestTag("history-source-rss"), 5_000)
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
        waitUntilExactlyOneExists(hasTestTag("history-clear-rss"), 5_000)
        onNodeWithTag("history-clear-rss").performScrollTo()
        onNode(hasAnyAncestor(hasTestTag("history-clear-rss")) and hasClickAction(), useUnmergedTree = true).performClick()
        assertEquals(2, runBlocking { db.history().list().size })
        waitUntilExactlyOneExists(hasText("Clear") and hasAnyAncestor(isDialog()), 5_000)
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
        waitUntilAtLeastOneExists(hasText("1 of 1 changed", substring = true), 5_000)
        onNodeWithText("1 of 1 changed").performScrollTo().assertExists()
        onAllNodesWithTag("history-record-rss").assertCountEquals(0)
    }

    @Test
    fun settingsSearchFindsTheRetentionRows() {
        val titles = Setting.all.filter { it.section == SettingsSection.HISTORY }.map { it.title.key }
        assertEquals(listOf("playback_pause_history", "history_keep", "history_per_source", "history_source_record", "history_source_keep", "history_source_clear", "tracking_auto", "tracking_scale_video", "tracking_scale_podcast", "tracking_scale_music", "tracking_scale_comic"), titles)
    }
}
