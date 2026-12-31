package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.Hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.HintsSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestApp
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testPlayerUi
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hint_got_it
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_about
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md, one-time hints, in the whole app: the Feed's filters, and Settings showing them again. */
@OptIn(ExperimentalTestApi::class)
class HintsFlowTest : UiTest() {
    private fun s(r: StringResource) = runBlocking { getString(r) }

    private fun ComposeUiTest.awaitText(r: StringResource) = waitUntil(timeoutMillis = 15_000) { onAllNodesWithText(s(r)).fetchSemanticsNodes().isNotEmpty() }

    private fun ComposeUiTest.awaitHint() = waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("hint-FEED_FILTERS").fetchSemanticsNodes().isNotEmpty() }

    @Test fun theFeedsFiltersAreTaughtOnceAndAgainFromSettings() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.db.subscriptions().insertIgnore(listOf(Subscription("yt", "a", "A"))) }
        setContent { TestApp(graph, testPlayerUi(graph), hints = true) }
        awaitHint()
        onNodeWithText(s(CoreRes.string.hint_got_it)).performClick()
        waitForIdle()
        onNodeWithTag("hint-FEED_FILTERS").assertDoesNotExist()
        assertEquals(setOf(Hint.FEED_FILTERS), runBlocking { graph.prefs.prefValue(HintsSeenPref) })

        onAllNodes(hasText(s(CoreRes.string.nav_settings)) and hasClickAction()).onFirst().performClick()
        awaitText(CoreRes.string.settings_cat_about)
        // why: the semantics action, as the notice of the seeded follow lies over the last row
        onAllNodes(hasText(s(CoreRes.string.settings_cat_about)) and hasClickAction()).onFirst().performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        awaitText(Setting.firstStepsHints.title)
        onNodeWithTag("first-steps-hints").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals(emptySet(), runBlocking { graph.prefs.prefValue(HintsSeenPref) })
    }
}
