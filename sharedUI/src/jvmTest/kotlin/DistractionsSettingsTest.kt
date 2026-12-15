package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SectionContent
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class DistractionsSettingsTest {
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
                    SectionContent(testSettingsModel(graph), SettingsSection.QUALITY, null)
                    SectionContent(testSettingsModel(graph), SettingsSection.DISTRACTIONS, null)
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
