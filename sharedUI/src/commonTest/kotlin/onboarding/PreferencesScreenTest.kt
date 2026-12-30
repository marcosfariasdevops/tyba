package io.gitlab.marcosfariasdev.tyba.sharedui.onboarding

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ORIGINAL_TEXT
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.readingLanguagesFor
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** The introduction's preferences step (docs/ui.md). */
@OptIn(ExperimentalTestApi::class)
class PreferencesScreenTest : UiTest() {
    private fun ComposeUiTest.step(graph: TestGraph) = setContent { TestHost(graph) { PreferencesScreen(FirstRunPage(wide = false, onImported = {})) } }

    private fun ComposeUiTest.press(tag: String) {
        onNodeWithTag(tag).performScrollTo().performClick()
        waitForIdle()
    }

    private fun <T> ComposeUiTest.awaitStored(expected: T, read: suspend () -> T) = waitUntil(timeoutMillis = 20_000) {
        waitForIdle()
        runBlocking { read() } == expected
    }

    @Test fun theDefaultsArePickedAndNothingIsWritten() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        step(graph)
        onNodeWithTag("reading-en").assertIsSelected()
        onNodeWithTag("titles-app").assertIsSelected()
        onNodeWithTag("rating-SUGGESTIVE").performScrollTo().assertIsSelected()
        assertEquals("", runBlocking { graph.prefs.prefValue(ReadingLanguagesPref) })
        assertEquals("", runBlocking { graph.prefs.prefValue(OtherLanguagesPref) })
    }

    @Test fun aLanguagePickedIsWrittenForReadingAndForTitles() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        step(graph)
        press("reading-es")
        val expected = (readingLanguagesFor("", "en-US") + "es").joinToString(",")
        awaitStored(expected) { graph.prefs.prefValue(ReadingLanguagesPref) }
        awaitStored(expected) { graph.prefs.prefValue(KeptLanguagesPref) }
    }

    @Test fun theLastLanguageStays() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        step(graph)
        press("reading-en")
        onNodeWithTag("reading-en").assertIsSelected()
    }

    @Test fun titlesAndTheAgeLimitAreWritten() = runComposeUiTest(400, 800) {
        val graph = testGraph()
        step(graph)
        press("titles-original")
        awaitStored(ORIGINAL_TEXT) { graph.prefs.prefValue(OtherLanguagesPref) }
        press("rating-SAFE")
        awaitStored(ContentRating.SAFE) { graph.prefs.prefValue(MaxContentRatingPref) }
    }
}
