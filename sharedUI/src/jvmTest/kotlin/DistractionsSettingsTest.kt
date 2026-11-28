package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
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
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.DISTRACTIONS, {}, null) } }
        onNode(hasAnyAncestor(hasTestTag("comments-below")) and isToggleable(), useUnmergedTree = true).assertIsOn()
        listOf("comments-below", "hide-shorts", "hide-lives", "hide-up-next", "hide-explore").forEach { toggle(it) }
        waitUntil { runBlocking { library.distractions().first() } == Distractions(true, true, true, true) }
        assertEquals(false, runBlocking { library.pref(CommentsBelowPref).first() })
    }

    @Test
    fun playbackNoLongerHoldsTheCommentsSwitch() =
        assertEquals(listOf(SettingsSection.DISTRACTIONS), SettingsCategory.DISTRACTIONS.sections)
}
