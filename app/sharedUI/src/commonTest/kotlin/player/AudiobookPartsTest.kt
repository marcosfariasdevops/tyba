package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AudiobookPartsTest : UiTest() {
    private fun np(type: ContentType) = NowPlaying(
        PlayItem("s", "b", type, "Book", "u"),
        loading = false,
        detail = Detail(Item("b", type, "Book", "u"), parts = listOf(Part("c1", "One", 600), Part("c2", "Two", 1_200), Part("c3", "Three", 300))),
        partIndex = 1,
    )

    @Test fun anAudiobookShowsTheTimeLeftInTheWholeBookAndMarksChaptersHeard() = runComposeUiTest(1300, 900) {
        val heard = mutableListOf<Pair<Int, Boolean>>()
        val progress = mapOf("c1" to PartProgress("s", "b", "c1", 600_000, 600_000, true, 1))
        setContent { TestHost(testGraph()) { PartsList(np(ContentType.AUDIOBOOK), progress, {}, positionMillis = 300_000, onHeard = { i, h -> heard += i to h }) } }
        waitForIdle()
        onNodeWithTag("book-progress").assertExists()
        onNodeWithText("20:00 left in the book").assertExists()
        val toggles = onAllNodesWithTag("chapter-heard")
        toggles[0].assertIsOn()
        toggles[1].assertIsOff()
        toggles[1].performClick()
        toggles[0].performClick()
        assertEquals(listOf(1 to true, 0 to false), heard)
    }

    @Test fun otherPartsKeepTheirPlainList() = runComposeUiTest(1300, 900) {
        setContent { TestHost(testGraph()) { PartsList(np(ContentType.VIDEO), emptyMap(), {}) } }
        waitForIdle()
        onNodeWithTag("book-progress").assertDoesNotExist()
        onAllNodesWithTag("chapter-heard").fetchSemanticsNodes().let { assertEquals(0, it.size) }
    }
}
