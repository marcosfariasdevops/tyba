package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test

class EntryStatusTest : UiTest() {
    private fun chapter(stats: ItemStats? = null, unavailable: String? = null) = PlayItem("s", "c1", ContentType.COMIC, "Chapter 1", "u", stats = stats, unavailable = unavailable)

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun countsAndTheReasonShareTheEntryLine() = runComposeUiTest {
        val item = chapter(ItemStats(views = 1200, likes = 34, comments = 0), "Removed by the source")
        setContent { TestHost(testGraph()) { Text(entryStatus(item).orEmpty()) } }
        onNodeWithText("Unavailable: Removed by the source · 1.2K views · 34 likes · 0 comments").assertExists()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun anEmptyReasonStillSaysUnavailable() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Text(entryStatus(chapter(unavailable = "")).orEmpty()) } }
        onNodeWithText("Unavailable").assertExists()
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun anAvailableChapterWithNoCountsHasNoStatusLine() = runComposeUiTest {
        setContent { TestHost(testGraph()) { Text(entryStatus(chapter()).orEmpty()) } }
        onNodeWithText("Unavailable").assertDoesNotExist()
    }
}
