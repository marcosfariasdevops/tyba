package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.integrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.integrations_bad_url
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.integrations_save
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.segment_recap
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AniSkipSettingsTest {
    private fun str(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.show(library: Library) = setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsScreen(library, SettingsSection.ANISKIP, {}, null) } }

    @Test fun theSwitchWritesTheSetting() = runComposeUiTest {
        val library = testLibrary()
        show(library)
        onNode(isToggleable(), useUnmergedTree = true).performClick()
        waitUntil { runBlocking { library.pref(IntegrationSwitch.ANISKIP.pref).first() } }
    }

    @Test fun theServerFieldRejectsANonUrl() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(IntegrationSwitch.ANISKIP.pref, true) }
        show(library)
        onNode(hasSetTextAction() and hasText(IntegrationServer.ANISKIP.default)).performTextReplacement("not a url")
        onNodeWithText(str(Res.string.integrations_save)).performClick()
        waitUntil { onAllNodes(hasText(str(Res.string.integrations_bad_url))).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(IntegrationServer.ANISKIP.default, runBlocking { library.integrationServer(IntegrationServer.ANISKIP).first() })
    }

    @Test fun theRecapRowIsThere() = runComposeUiTest {
        show(testLibrary())
        onNodeWithText(str(Res.string.segment_recap)).assertExists()
    }
}
