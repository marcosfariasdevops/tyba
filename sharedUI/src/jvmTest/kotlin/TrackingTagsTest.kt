package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.saveTracked
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.withTags
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TrackingTagsTest {
    private fun work(id: String, title: String, status: TrackStatus, vararg tags: String) = TrackedWork("x", id, ContentType.VIDEO, title, status = status, addedAtMillis = 1, updatedAtMillis = 1).withTags(tags.toList())

    @Test fun aTagInTheListOpensItsWorksAndItsStatusChipsFilterThem() = runDesktopComposeUiTest(1300, 900) {
        val library = testLibrary()
        runBlocking {
            library.set(StartSectionPref, LibrarySection.TRACKING)
            listOf(work("a", "Alpha", TrackStatus.CURRENT, "Cozy"), work("b", "Beta", TrackStatus.COMPLETED, "Cozy"), work("c", "Gamma", TrackStatus.CURRENT))
                .forEach { library.saveTracked(it) }
        }
        setContent { TestHost(library, shell = testShell(rail = true, large = true)) { LibraryScreen(library, onPlay = {}) } }
        // why: the tracked works arrive from Room's IO dispatcher, which waitForIdle does not track
        waitUntilAtLeastOneExists(hasText("Cozy") and hasClickAction(), 15_000)
        onNode(hasText("Cozy") and hasClickAction()).performScrollTo().performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Alpha"), 15_000)
        onNode(hasContentDescription("Beta")).assertExists()
        onNode(hasContentDescription("Gamma")).assertDoesNotExist()
        onNode(hasText("Watched") and hasClickAction() and isNotNavItem()).performClick()
        waitUntil(timeoutMillis = 15_000) { onAllNodes(hasContentDescription("Alpha")).fetchSemanticsNodes().isEmpty() }
        onNode(hasContentDescription("Beta")).assertExists()
    }

    @Test fun theDialogAddsATagWithTheSpellingInUseAndRemovesOne() = runDesktopComposeUiTest(1300, 900) {
        var saved: TrackedWork? = null
        val start = work("a", "Alpha", TrackStatus.CURRENT, "Old")
        setContent {
            TestHost(testLibrary(), shell = testShell(rail = true, large = true)) {
                LibraryDialog(
                    start, isNew = false, followed = false, scale = ScoreScale.POINT_10, today = "2026-11-25", tags = listOf("Best adaptations", "Old"),
                    onSave = { r, _ -> saved = r }, onRemove = null, onDismiss = {},
                )
            }
        }
        waitForIdle()
        onNodeWithTag("tag-field").performScrollTo().performTextInput("best ADAPTATIONS")
        onNodeWithTag("tag-field").performImeAction()
        onNode(hasContentDescription("Remove tag Old")).performClick()
        onNode(hasText("Save")).performClick()
        waitForIdle()
        assertEquals(listOf("Best adaptations"), saved!!.tagList)
    }

    private fun hasClickAction() = androidx.compose.ui.test.hasClickAction()
    private fun isNotNavItem() = !androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.RadioButton)
}
