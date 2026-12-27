package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.AppliedFilters
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FilterEditorPane
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.Polarity
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test

/** docs/ui.md: the SFW mode switch at the top of a filter editor, and its chip among the applied filters. */
@OptIn(ExperimentalTestApi::class)
class SfwFilterSwitchTest : UiTest() {
    private fun graph(max: ContentRating) = testGraph().also { runBlocking { it.prefs.set(MaxContentRatingPref, max) } }

    @Test fun theSwitchTurnsSfwModeOnAndTheChipTurnsItOff() = runComposeUiTest {
        val graph = graph(ContentRating.EROTICA)
        setContent {
            TestHost(graph) {
                // why: one under the other, or the pane would cover the chip
                Column {
                    AppliedFilters<Unit>(emptyList(), "list", onRemove = {}, onClear = {})
                    FilterEditorPane("list", Polarity.INCLUDE, {}, {}, {}, {}) {}
                }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag("sfw-filter-switch"), 5_000)
        onNodeWithTag("list-active-sfw").assertDoesNotExist()
        onNodeWithTag("sfw-filter-switch").assertIsOff().performClick()
        waitUntilAtLeastOneExists(hasTestTag("list-active-sfw"), 5_000)
        onNodeWithTag("list-active-sfw").performClick()
        waitUntil(timeoutMillis = 5_000) { !runBlocking { graph.prefs.prefValue(SfwModePref) } }
        waitUntilDoesNotExist(hasTestTag("list-active-sfw"), 5_000)
    }

    @Test fun noSwitchWhileTheLimitIsSuggestive() = runComposeUiTest {
        val graph = graph(ContentRating.SUGGESTIVE)
        setContent { TestHost(graph) { FilterEditorPane("list", Polarity.INCLUDE, {}, {}, {}, {}) {} } }
        waitForIdle()
        onNodeWithTag("sfw-filter-switch").assertDoesNotExist()
    }
}
