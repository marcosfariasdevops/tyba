package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Accessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class BounceLoadingTest : UiTest() {
    @Test fun movesStraightInsideTheArea() {
        val s = stepBounce(Bounce(10f, 10f, 100f, 50f), 0.5f, 400f, 300f, 50f, 50f, 6)
        assertEquals(Bounce(60f, 35f, 100f, 50f, 0), s)
    }

    @Test fun reflectsAndStepsColourOnAnEdge() {
        val right = stepBounce(Bounce(340f, 10f, 100f, 50f), 1f, 400f, 300f, 50f, 50f, 6)
        assertEquals(Bounce(350f, 60f, -100f, 50f, 1), right)
        val top = stepBounce(Bounce(10f, 20f, 10f, -50f, 5), 1f, 400f, 300f, 50f, 50f, 6)
        assertEquals(Bounce(20f, 0f, 10f, 50f, 0), top)
    }

    @Test fun cornerHitStepsColourOnce() {
        val s = stepBounce(Bounce(340f, 240f, 100f, 100f), 1f, 400f, 300f, 50f, 50f, 6)
        assertEquals(Bounce(350f, 250f, -100f, -100f, 1), s)
    }

    @Test fun tinyAreaDoesNotCrash() {
        assertEquals(0f, stepBounce(Bounce(0f, 0f, 10f, 10f), 1f, 20f, 20f, 50f, 50f, 6).x)
    }

    private fun run(reduce: Boolean, check: androidx.compose.ui.test.ComposeUiTest.() -> Unit) = runComposeUiTest {
        setContent { TestHost(testGraph(), Accessibility(reduceMotion = reduce)) { PlayerLoading() } }
        mainClock.autoAdvance = false
        check()
    }

    @Test fun bounceAppearsOnlyAfterThreeSeconds() = run(false) {
        mainClock.advanceTimeBy(2_900)
        onNodeWithTag("player-spinner").assertExists()
        onNodeWithTag("player-bounce").assertDoesNotExist()
        mainClock.advanceTimeBy(300)
        onNodeWithTag("player-bounce").assertExists()
        onNodeWithTag("player-spinner").assertDoesNotExist()
    }

    @Test fun reduceMotionKeepsTheSpinner() = run(true) {
        mainClock.advanceTimeBy(10_000)
        onNodeWithTag("player-spinner").assertExists()
        onNodeWithTag("player-bounce").assertDoesNotExist()
    }
}
