package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.StartSectionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.pickFilter
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TrackingTagsTest : UiTest() {
    private fun work(id: String, title: String, status: TrackStatus, vararg tags: String) = TrackedWork("x", id, ContentType.VIDEO, title, status = status, addedAtMillis = 1, updatedAtMillis = 1).withTags(tags.toList())

    @Test fun aListInMyListsOpensItsWorksAndItsStatusFilterNarrowsThem() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(StartSectionPref, LibrarySection.LISTS)
            listOf(work("a", "Alpha", TrackStatus.CURRENT, "Cozy"), work("b", "Beta", TrackStatus.COMPLETED, "Cozy"), work("c", "Gamma", TrackStatus.CURRENT))
                .forEach { graph.tracking.save(it) }
        }
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        waitUntilAtLeastOneExists(hasText("Cozy") and hasClickAction(), 10_000)
        onNode(hasText("Cozy") and hasClickAction()).performClick()
        waitUntilAtLeastOneExists(hasContentDescription("Beta"), 10_000)
        onNode(hasContentDescription("Beta")).assertExists()
        onNode(hasContentDescription("Gamma")).assertDoesNotExist()
        onNodeWithTag("collection-filter-action").performClick()
        waitUntilAtLeastOneExists(hasTestTag("collection-filter-status-COMPLETED"), 10_000)
        // why: a list is a tag, which it sets itself, so its editor does not offer another
        onNodeWithTag("collection-filter-tag-Cozy").assertDoesNotExist()
        pickFilter("collection-filter-status-COMPLETED")
        onNodeWithTag("collection-filter-apply").performClick()
        waitUntilDoesNotExist(hasContentDescription("Alpha"), 10_000)
        onNode(hasContentDescription("Beta")).assertExists()
    }

    @Test fun theEditorAddsAListWithTheSpellingInUseAndRemovesOne() = runComposeUiTest(1300, 900) {
        var saved: TrackedWork? = null
        val start = work("a", "Alpha", TrackStatus.CURRENT, "Old")
        setContent {
            TestHost(testGraph(), shell = testShell(rail = true, large = true)) {
                LibraryDialog(
                    start,
                    scale = ScoreScale.POINT_10,
                    today = "2026-11-25",
                    tags = listOf("Best adaptations", "Old"),
                    onSave = { saved = it },
                    onRemove = null,
                    onDismiss = {},
                )
            }
        }
        waitForIdle()
        onNodeWithTag("tag-field").performScrollTo().performTextInput("best ADAPTATIONS")
        onNodeWithTag("tag-field").performImeAction()
        onNode(hasContentDescription("Remove from the list Old")).performClick()
        onNode(hasText("Save")).performClick()
        waitForIdle()
        assertEquals(listOf("Best adaptations"), saved!!.tagList)
    }

    private fun hasClickAction() = androidx.compose.ui.test.hasClickAction()
}
