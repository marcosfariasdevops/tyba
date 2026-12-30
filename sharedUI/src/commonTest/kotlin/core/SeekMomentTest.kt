package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Comment
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentMoment
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NearestMomentTest {
    private val a = CommentMoment(10_000, emptyList())
    private val b = CommentMoment(50_000, emptyList())
    private fun frac(ms: Long) = ms / 100_000f

    @Test fun picksTheClosestMomentWithinReach() {
        assertEquals(b, nearestMoment(listOf(a, b), 0.51f, 1000f, 12f, ::frac))
        assertEquals(a, nearestMoment(listOf(a, b), 0.105f, 1000f, 12f, ::frac))
    }

    @Test fun nothingBeyondReach() {
        assertNull(nearestMoment(listOf(a, b), 0.3f, 1000f, 12f, ::frac))
        assertNull(nearestMoment(emptyList(), 0.5f, 1000f, 12f, ::frac))
    }
}

@OptIn(ExperimentalTestApi::class)
class SeekMomentTest : UiTest() {
    private val comments = listOf(Comment("a", "best part 0:50", CreatorRef("UC1", "@alice"), likes = 3))

    @Test fun hoveringNearADotShowsItsComments() = runComposeUiTest {
        setContent { TestHost(testGraph()) { SeekBar(0, 100_000, 0, emptyList(), emptyList(), {}, Modifier.width(400.dp), comments = comments) } }
        onNodeWithContentDescription("Seek bar").performMouseInput { moveTo(center) }
        waitUntil { runCatching { onNodeWithTag("seek-moment").assertExists() }.isSuccess }
        onNodeWithText("0:50 · 1 comment").assertExists()
        onNodeWithText("@alice").assertExists()
        onNodeWithText("best part 0:50").assertExists()
    }

    @Test fun awayFromADotItKeepsTheTimeLabel() = runComposeUiTest {
        setContent { TestHost(testGraph()) { SeekBar(0, 100_000, 0, emptyList(), emptyList(), {}, Modifier.width(400.dp), comments = comments) } }
        onNodeWithContentDescription("Seek bar").performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(40f, 10f)) }
        waitForIdle()
        onNodeWithTag("seek-moment").assertDoesNotExist()
        onNodeWithText("0:10").assertExists()
    }

    @Test fun aCompactBarHasNoMoments() = runComposeUiTest {
        setContent { TestHost(testGraph()) { SeekBar(0, 100_000, 0, emptyList(), emptyList(), {}, Modifier.width(400.dp), compact = true, comments = comments) } }
        waitForIdle()
        onNodeWithTag("seek-moment").assertDoesNotExist()
    }
}
