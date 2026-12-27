package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import kotlin.test.Test
import kotlin.test.assertEquals

/** The section Library opens on is one that this build has (docs/library.md). */
@OptIn(ExperimentalTestApi::class)
class LibraryStartSettingsTest : UiTest() {
    private fun ComposeUiTest.offered(telegram: Boolean): Int {
        val graph = testGraph()
        val model = object : SettingsModel by testSettingsModel(graph) {
            override val hasTelegram = telegram
        }
        setContent { TestHost(graph) { LibraryDefaultsSection(model, null) } }
        onNode(hasClickAction() and hasAnyAncestor(hasTestTag("library-start"))).performClick()
        waitForIdle()
        return onAllNodesWithText("Telegram").fetchSemanticsNodes().size
    }

    @Test fun aBuildWithTelegramOffersIt() = runComposeUiTest { assertEquals(1, offered(telegram = true)) }

    @Test fun aBuildWithoutItDoesNot() = runComposeUiTest { assertEquals(0, offered(telegram = false)) }
}
