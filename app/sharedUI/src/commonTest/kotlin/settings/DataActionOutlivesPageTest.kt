package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test

/**
 * docs/backup.md: what the subscriptions, import and backup pages start goes on after the page is left, and its notice still comes.
 */
// why: clearing the categories stands for them all (the pages start every action the same way): it needs no file picker, which a test cannot answer
@OptIn(ExperimentalTestApi::class)
class DataActionOutlivesPageTest : UiTest() {
    @Test fun anActionFinishesAndTellsItsResultAfterThePageIsLeft() = leavingThePageHalfWay("Categories cleared") { it.complete(Unit) }

    @Test fun aFailureAfterThePageIsLeftIsStillTold() = leavingThePageHalfWay("Failed: disk full") { it.completeExceptionally(IllegalStateException("disk full")) }

    private fun leavingThePageHalfWay(notice: String, end: (CompletableDeferred<Unit>) -> Unit) = runComposeUiTest {
        val graph = testGraph()
        val started = CompletableDeferred<Unit>()
        val work = CompletableDeferred<Unit>()
        val model = object : SettingsModel by testSettingsModel(graph) {
            override suspend fun clearCategories() {
                started.complete(Unit)
                work.await()
            }
        }
        var open by mutableStateOf(true)
        var snackbars: SnackbarHostState? = null
        setContent {
            TestHost(graph) {
                snackbars = LocalNotices.current.host
                if (open) SubscriptionsSection(model, null, rememberSettingsSlots(lock = null, onJoinWatch = {}))
            }
        }
        onNode(hasText("Clear") and hasClickAction()).performClick()
        onNode(hasText("Clear") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()
        waitFor { started.isCompleted }

        open = false
        waitForIdle()
        end(work)

        waitFor { snackbars?.currentSnackbarData?.visuals?.message == notice }
    }
}
