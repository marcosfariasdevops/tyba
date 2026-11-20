package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.extension.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PlaybackCommentsSettingTest {
    @Test
    fun theSwitchTurnsCommentsOffForEverySource() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(wide = true)) { SettingsScreen(library, SettingsSection.COMMENTS, {}, null) } }
        onNode(hasAnyAncestor(hasTestTag("comments-below")) and isToggleable(), useUnmergedTree = true).assertIsOn().performClick()
        waitUntil { !runBlocking { library.pref(CommentsBelowPref).first() } }
    }
}
