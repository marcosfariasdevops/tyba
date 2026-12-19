package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.FakeSessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.LoadFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Participant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.QueueSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionQueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionRepeat
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class WatchQueueSheetTest : UiTest() {
    @Test
    fun theHostSeesAddingProbingSuggestionsAndSendsQueueControls() = runComposeUiTest(900, 1200) {
        val session = FakeSessionControl("host") { 1_000 }
        val host = Participant("host", "Host", Readiness.Ready)
        val guest = Participant("guest", "Guest", Readiness.Ready)
        val first = WireItem("s", "first", ContentType.VIDEO, "First video", "https://example.org/first")
        val second = WireItem("s", "second", ContentType.COMIC, "Second chapter", "https://example.org/second")
        val suggested = WireItem("s", "suggested", ContentType.BOOK, "Suggested book", "https://example.org/book")
        session.state.value = SessionState(
            revision = 1,
            hostId = "host",
            item = first,
            participants = listOf(host, guest),
            queue = listOf(
                SessionQueueEntry(1, first, "host", mapOf("host" to null, "guest" to null)),
                SessionQueueEntry(2, second, "guest", mapOf("host" to null, "guest" to LoadFailure.NOT_FOUND)),
            ),
            currentQueueId = 1,
            suggestions = listOf(QueueSuggestion(3, suggested, "guest", mapOf("host" to null, "guest" to null))),
            nextQueueId = 4,
        )
        val commands = mutableListOf<Command>()
        setContent {
            MaterialTheme {
                WatchQueueSheet(session, {}, { commands += it })
            }
        }
        onNodeWithText("Session queue").assertExists()
        onNodeWithText("First video").assertExists()
        onNodeWithText("Playing now").assertExists()
        onNodeWithText("Added by Host").assertExists()
        onNodeWithText("Can’t load: Guest").assertExists()
        onNodeWithText("Suggested book").assertExists()
        onNodeWithText("Suggested by Guest").assertExists()

        onNodeWithText("Accept").performClick()
        runOnIdle { assertEquals(Command.ResolveSuggestion(3, accept = true), commands.last()) }
        onAllNodesWithText("Move down")[0].performClick()
        runOnIdle { assertEquals(Command.SetQueueOrder(listOf(2L, 1L)), commands.last()) }
        onNodeWithText("Item").performClick()
        runOnIdle { assertEquals(Command.SetRepeat(SessionRepeat.ITEM), commands.last()) }
        onNodeWithText("Play").performClick()
        runOnIdle { assertEquals(Command.PlayEntry(2, autoplay = true), commands.last()) }
    }
}
