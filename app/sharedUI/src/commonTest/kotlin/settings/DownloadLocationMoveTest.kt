package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.test.Test
import kotlin.test.assertTrue

/** docs/ui.md: moving the downloads runs on the library's scope, which can end while the move is under way. */
@OptIn(ExperimentalTestApi::class)
class DownloadLocationMoveTest : UiTest() {
    @Test
    fun aMoveThatIsCancelledResetsTheBusyStateAndShowsNoFailure() = runComposeUiTest {
        val graph = testGraph()
        val own = DownloadLocation("/own")
        val card = DownloadLocation("/card", "SD card")
        val background = CoroutineScope(SupervisorJob())
        val started = CompletableDeferred<Unit>()
        val model = object : SettingsModel by testSettingsModel(graph) {
            override fun downloadLocations() = listOf(own, card)

            override suspend fun downloadLocation() = own

            override fun launchInBackground(block: suspend () -> Unit) {
                background.launch { block() }
            }

            override suspend fun moveDownloads(to: DownloadLocation) {
                started.complete(Unit)
                awaitCancellation()
            }
        }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { DownloadLocationSection(model, SettingsSection.LOCATION) } }
        onNodeWithText("SD card").performClick()
        onNode(hasText("Move") and hasClickAction()).performClick()
        // why: the move runs on the test background scope, which waitForIdle does not cover
        waitUntil { started.isCompleted }
        onNodeWithText("Moving…").assertExists()
        background.cancel()
        // why: the cancelled move ends on the test background scope, which then clears the notice
        waitUntil { onAllNodesWithText("Moving…").fetchSemanticsNodes().isEmpty() }
        onAllNodesWithText("Move failed", substring = true).assertCountEquals(0)
        assertTrue(started.isCompleted)
    }
}
