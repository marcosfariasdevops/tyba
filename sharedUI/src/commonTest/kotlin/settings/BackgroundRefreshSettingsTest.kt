package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class BackgroundRefreshSettingsTest : UiTest() {
    private val refresh = Setting.all.single { it.pref == BackgroundRefreshPref }
    private val every = Setting.all.single { it.pref == BackgroundCheckPref }

    @Test
    fun theCatalogueListsBackgroundRefreshAboveTheRefreshInterval() = runBlocking {
        assertEquals(SettingsSection.NOTIFICATIONS, refresh.section)
        assertEquals("Background refresh", getString(refresh.title))
        assertEquals("Check followed sources for new releases", refresh.searchHint?.let { getString(it) })
        assertTrue(Setting.all.indexOf(refresh) < Setting.all.indexOf(every))
    }

    @Test
    fun backgroundRefreshAndIntervalShowWithNotificationsOff() = runComposeUiTest {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(NewUploadsPref, false)
            graph.prefs.set(BackgroundRefreshPref, false)
            graph.prefs.prefState(NewUploadsPref).first { !it }
            graph.prefs.prefState(BackgroundRefreshPref).first { !it }
        }
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                SettingsScreen(SettingsSection.NOTIFICATIONS, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {}))
            }
        }
        val refreshTitle = runBlocking { getString(refresh.title) }
        val everyTitle = runBlocking { getString(every.title) }
        onNodeWithText(everyTitle).assertExists()
        onNode(hasText(refreshTitle) and isToggleable()).performClick()
        waitUntil { runBlocking { graph.prefs.pref(BackgroundRefreshPref).first() } }
    }
}
