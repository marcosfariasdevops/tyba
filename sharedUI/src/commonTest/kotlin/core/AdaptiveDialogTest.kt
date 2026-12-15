package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ChoiceRow
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AdaptiveDialogTest : UiTest() {
    private val rows = (1..80).map { "Row $it" }

    @Test fun aWideDialogStopsAtTheCapAndScrollsInsideWithTheButtonsPinned() = runComposeUiTest(1200, 1400) {
        setContent {
            TestHost(testGraph(), shell = testShell(expanded = true)) {
                AdaptiveDialog("Long list", {}, confirmButton = { TextButton({}) { Text("Done") } }) {
                    LazyColumn(Modifier.testTag("rows")) { items(rows) { Text(it) } }
                }
            }
        }
        waitForIdle()
        val height = onNodeWithTag("adaptive-dialog").getBoundsInRoot().let { it.bottom - it.top }
        assertTrue(height <= DialogMaxHeight, "dialog is $height tall")
        onNodeWithText("Done").assertIsDisplayed()
        onNodeWithTag("rows").performScrollToNode(hasText("Row 80"))
        onNodeWithText("Row 80").assertIsDisplayed()
        onNodeWithText("Done").assertIsDisplayed()
    }

    @Test fun aCompactWindowTakesASheetWithTheTitleAndTheButtons() = runComposeUiTest(400, 800) {
        setContent {
            TestHost(testGraph()) {
                AdaptiveDialog("Short list", {}, confirmButton = { TextButton({}) { Text("Done") } }, dismissButton = { TextButton({}) { Text("Cancel") } }) {
                    LazyColumn { items(rows.take(3)) { Text(it) } }
                }
            }
        }
        waitForIdle()
        onNodeWithText("Short list").assertIsDisplayed()
        onNodeWithText("Row 1").assertIsDisplayed()
        onNodeWithText("Done").assertIsDisplayed()
        onNodeWithText("Cancel").assertIsDisplayed()
    }

    @Test fun aCustomContentDialogStopsAtTheCap() = runComposeUiTest(1200, 1400) {
        setContent {
            TestHost(testGraph(), shell = testShell(expanded = true)) {
                AdaptiveDialog({}) { padding ->
                    Text("Custom", padding)
                    LazyColumn(Modifier.weight(1f, fill = false)) { items(rows) { Text(it) } }
                }
            }
        }
        waitForIdle()
        val height = onNodeWithTag("adaptive-dialog").getBoundsInRoot().let { it.bottom - it.top }
        assertTrue(height <= DialogMaxHeight, "dialog is $height tall")
        onNodeWithText("Custom").assertIsDisplayed()
    }

    @Test fun theLanguageChoiceOnDesktopIsNoTallerThanTheCap() = runComposeUiTest(1200, 1400) {
        val options = (1..60).map { it to "Option $it" }
        setContent {
            TestHost(testGraph(), shell = testShell(expanded = true), desktop = true) {
                ChoiceRow("Pick one", null, options, 30) {}
            }
        }
        waitForIdle()
        onNodeWithText("Pick one").performClick()
        waitForIdle()
        val height = onNodeWithTag("choice-dialog").getBoundsInRoot().let { it.bottom - it.top }
        assertTrue(height <= DialogMaxHeight && height > 200.dp, "dialog is $height tall")
    }
}
