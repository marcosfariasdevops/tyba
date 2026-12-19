package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownloadsPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** docs/ui.md: the removed list is one tile on the Archive section, opening a page that filters it and grows a page at a time. */
@OptIn(ExperimentalTestApi::class)
class RemovedDownloadsPageTest : UiTest() {
    @Test
    fun oneTileOpensAPageThatFiltersAndPages() = runComposeUiTest {
        val graph = testGraph(testDatabase())
        runBlocking { graph.prefs.set(RemovedDownloadsPref, (1..60).map { RemovedDownload("s", "i$it", "Video $it", if (it == 7) "Cooking" else "Chan", it.toLong()) }) }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsScreen(SettingsSection.ARCHIVE, {}, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onAllNodesWithText("Video 1").assertCountEquals(0)
        onNodeWithText("60 removed").performScrollTo().performClick()
        onNodeWithText("Video 50").performScrollTo().assertExists()
        onAllNodesWithText("Video 51").assertCountEquals(0)
        onNodeWithText("Show 10 more").performScrollTo().performClick()
        onNodeWithText("Video 60").performScrollTo().assertExists()
        onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("removed-filter"))).performTextInput("cooking")
        onNodeWithText("Video 7").assertExists()
        onAllNodesWithText("Video 8").assertCountEquals(0)
        onNode(hasText("Restore") and hasClickAction() and hasAnyAncestor(hasText("Video 7"))).performClick()
        waitUntil { runBlocking { graph.prefs.pref(RemovedDownloadsPref).first() }.none { it.itemId == "i7" } }
    }
}
