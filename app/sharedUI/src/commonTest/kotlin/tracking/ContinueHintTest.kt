package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.Hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HintHost
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalHints
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PrefState
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test

/** docs/ui.md, one-time hints: the Continue row teaches on its first card, and the others leave that hint alone. */
@OptIn(ExperimentalTestApi::class)
class ContinueHintTest : UiTest() {
    @Test fun theHintStaysWithMoreThanOneCard() = runComposeUiTest {
        val seen = mutableStateOf(emptySet<Hint>())
        val host = HintHost(PrefState(seen) { seen.value = it })
        val items = listOf("a", "b").map { ContinueItem(HistoryEntry("s", it, ContentType.PODCAST, "Item $it", "u", lastWatchedAtMillis = 1)) }
        setContent {
            TestHost(testGraph()) {
                CompositionLocalProvider(LocalHints provides host) {
                    ContinueRow(items, emptyMap(), { false }, { WorkInfo(ContentType.PODCAST) }, null, 0.dp) {}
                }
            }
        }
        waitForIdle()
        onNodeWithTag("hint-LIBRARY_CONTINUE").assertExists()
    }
}
