package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SectionContent
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ScoreScaleUiTest : UiTest() {
    @Test fun theDialogSliderFollowsTheStarsScale() = runComposeUiTest(1300, 900) {
        val start = TrackedWork("x", "a", ContentType.COMIC, "Alpha", status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1)
        setContent {
            TestHost(testGraph(), shell = testShell(rail = true, large = true)) {
                LibraryDialog(start, isNew = false, followed = false, scale = ScoreScale.STARS_5, today = "2026-11-25", tags = emptyList(), onSave = { _, _ -> }, onRemove = null, onDismiss = {})
            }
        }
        waitForIdle()
        val info = onNodeWithTag("score-slider").fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(0f..5f, info.range)
        assertEquals(4, info.steps)
    }

    @Test fun trackingSettingsShowOneScaleRowPerType() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SectionContent(testSettingsModel(graph), SettingsSection.TRACKING, SettingsSection.TRACKING, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        waitForIdle()
        listOf("Series and videos", "Podcasts", "Music", "Comics", "Books").forEach { onNodeWithText(it).assertExists() }
        onAllNodesWithText("5 stars").assertCountEquals(2)
    }
}
