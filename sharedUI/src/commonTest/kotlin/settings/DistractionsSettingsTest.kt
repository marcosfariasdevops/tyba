package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class DistractionsSettingsTest : UiTest() {
    private fun ComposeUiTest.toggle(tag: String) {
        onNodeWithTag(tag).performScrollTo()
        onNode(hasAnyAncestor(hasTestTag(tag)) and isToggleable(), useUnmergedTree = true).performClick()
    }

    @Test
    fun eachSwitchWritesItsSetting() = runComposeUiTest {
        val graph = testGraph()
        setContent {
            TestHost(graph, shell = testShell(expanded = true)) {
                SettingsPage {
                    SectionContent(testSettingsModel(graph), SettingsSection.QUALITY, null, rememberSettingsSlots(lock = null, onJoinWatch = {}))
                    SectionContent(testSettingsModel(graph), SettingsSection.DISTRACTIONS, null, rememberSettingsSlots(lock = null, onJoinWatch = {}))
                }
            }
        }
        onNode(hasAnyAncestor(hasTestTag("comments-below")) and isToggleable(), useUnmergedTree = true).assertIsOn()
        listOf("comments-below", "hide-shorts", "hide-lives", "hide-up-next", "hide-explore").forEach { toggle(it) }
        waitUntil { runBlocking { graph.channels.distractions().first() } == Distractions(true, true, true, true) }
        assertEquals(false, runBlocking { graph.prefs.pref(CommentsBelowPref).first() })
    }

    @Test
    fun theCommentsSwitchSitsWithPlaybackAndTheHideSwitchesWithContent() {
        assertEquals(SettingsCategory.WATCHING, Setting.distractionsComments.section.category)
        assertEquals(SettingsCategory.CONTENT, Setting.distractionsShorts.section.category)
    }
}
