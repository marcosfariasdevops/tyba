package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.Hint
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md, one-time hints: at most one on screen, gone on tap or on use of its control, and each shown once. */
@OptIn(ExperimentalTestApi::class)
class HintTipTest : UiTest() {
    private val seen = mutableStateOf(emptySet<Hint>())
    private val host = HintHost(PrefState(seen) { seen.value = it })
    private var used = 0

    private fun ComposeUiTest.show(content: @Composable () -> Unit) = setContent {
        TestHost(testGraph()) { CompositionLocalProvider(LocalHints provides host) { Column(Modifier.padding(64.dp)) { content() } } }
    }

    @Composable
    private fun Anchor(hint: Hint) = HintTip(hint, "About $hint", "Body of $hint") { Button({ used++ }) { Text("Use $hint") } }

    private fun ComposeUiTest.count(hint: Hint) = onAllNodesWithTag("hint-${hint.name}").fetchSemanticsNodes().size

    @Test fun aHintShowsAndGotItEndsItForGood() = runComposeUiTest {
        show { Anchor(Hint.FEED_FILTERS) }
        waitForIdle()
        onNodeWithTag("hint-FEED_FILTERS").assertExists()
        assertEquals(setOf(Hint.FEED_FILTERS), seen.value)
        onNodeWithText("Got it").performClick()
        waitForIdle()
        assertEquals(0, count(Hint.FEED_FILTERS))
    }

    @Test fun aHintAlreadySeenDoesNotShow() = runComposeUiTest {
        seen.value = setOf(Hint.FEED_FILTERS)
        show { Anchor(Hint.FEED_FILTERS) }
        waitForIdle()
        assertEquals(0, count(Hint.FEED_FILTERS))
    }

    @Test fun usingTheControlEndsIt() = runComposeUiTest {
        show { Anchor(Hint.FEED_FILTERS) }
        waitForIdle()
        onNodeWithText("Use FEED_FILTERS").performClick()
        waitForIdle()
        assertEquals(1, used)
        assertEquals(0, count(Hint.FEED_FILTERS))
    }

    @Test fun onlyOneIsOnScreen() = runComposeUiTest {
        show {
            Anchor(Hint.FEED_FILTERS)
            Anchor(Hint.LIBRARY_CONTINUE)
        }
        waitForIdle()
        assertEquals(1, count(Hint.FEED_FILTERS) + count(Hint.LIBRARY_CONTINUE))
    }

    @Test fun aHintOfThePagesWaitsWhileSomethingCoversThem() = runComposeUiTest {
        host.layer = HintLayer.READER
        show {
            Anchor(Hint.FEED_FILTERS)
            Anchor(Hint.READER_PLAYER)
        }
        waitForIdle()
        assertEquals(0, count(Hint.FEED_FILTERS))
        assertEquals(1, count(Hint.READER_PLAYER))
    }

    @Test fun showingThemAgainBringsOneBack() = runComposeUiTest {
        show { Anchor(Hint.FEED_FILTERS) }
        waitForIdle()
        onNodeWithText("Got it").performClick()
        waitForIdle()
        host.again()
        waitForIdle()
        assertEquals(1, count(Hint.FEED_FILTERS))
    }
}
