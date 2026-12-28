package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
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
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md, "SFW toggle": the session queue's controls, and what it names of a rated item. */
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
                WatchQueueSheet(session, null, {}, { commands += it })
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

    private fun wire(id: String, title: String, rating: ContentRating? = null) = WireItem("s", id, ContentType.VIDEO, title, "https://example.org/$id", contentRating = rating)

    private val explicit = wire("x", "Explicit cut", ContentRating.EROTICA)
    private val blurred = ContentGate(sfwMode = true, style = SfwStyle.BLUR)
    private val hidden = ContentGate(sfwMode = true, style = SfwStyle.HIDE)

    /** The host's sheet over [queued] and [suggested] under [gate]; the returned list takes the commands it sends. */
    private fun ComposeUiTest.sheet(gate: ContentGate, queued: List<WireItem>, suggested: WireItem? = null): List<Command> {
        val session = FakeSessionControl("host") { 1_000 }
        session.state.value = SessionState(
            revision = 1,
            hostId = "host",
            item = queued.first(),
            participants = listOf(Participant("host", "Host", Readiness.Ready)),
            queue = queued.mapIndexed { i, item -> SessionQueueEntry(i + 1L, item, "host", mapOf("host" to null)) },
            suggestions = listOfNotNull(suggested?.let { QueueSuggestion(9, it, "host", mapOf("host" to null)) }),
            nextQueueId = 10,
        )
        val commands = mutableListOf<Command>()
        setContent { MaterialTheme { CompositionLocalProvider(LocalContentGate provides gate, LocalShell provides testShell()) { WatchQueueSheet(session, null, {}, { commands += it }) } } }
        waitForIdle()
        return commands
    }

    private fun ComposeUiTest.assertNamed(text: String, times: Int) = onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true), useUnmergedTree = true).assertCountEquals(times)

    @Test
    fun aBlurredEntryAndSuggestionAreNotNamed() = runComposeUiTest(900, 1200) {
        sheet(blurred, listOf(explicit), suggested = explicit)
        assertNamed("Explicit cut", 0)
        onAllNodesWithContentDescription("Adult content, blurred", useUnmergedTree = true).assertCountEquals(2)
        onNodeWithText("Accept").assertExists()
    }

    @Test
    fun aHiddenEntryAndSuggestionHaveNoRow() = runComposeUiTest(900, 1200) {
        sheet(hidden, listOf(explicit), suggested = explicit)
        assertNamed("Explicit cut", 0)
        onAllNodesWithText("Added by Host").assertCountEquals(0)
        onNodeWithText("Accept").assertDoesNotExist()
        onNodeWithText("Suggestions").assertDoesNotExist()
        onNodeWithTag("gate-empty").assertExists()
        onNodeWithText("Everything here is hidden while SFW mode is on.").assertExists()
        onNodeWithText("The shared queue is empty.").assertDoesNotExist()
        onNodeWithText("Shuffle").assertIsNotEnabled()
    }

    @Test
    fun aQueueOverTheAgeLimitSaysSo() = runComposeUiTest(900, 1200) {
        sheet(ContentGate(max = ContentRating.SUGGESTIVE), listOf(explicit, explicit.copy(itemId = "y")))
        onNodeWithText("Everything here is above your age limit.").assertExists()
        onNodeWithText("Shuffle").assertIsNotEnabled()
    }

    @Test
    fun withSfwModeOffEveryEntryAndSuggestionShows() = runComposeUiTest(900, 1200) {
        sheet(ContentGate(), listOf(explicit), suggested = explicit)
        assertNamed("Explicit cut", 2)
    }

    @Test
    fun movingPastAHiddenEntryKeepsItInTheSessionsQueue() = runComposeUiTest(900, 1200) {
        val commands = sheet(hidden, listOf(wire("a", "Alpha"), explicit, wire("b", "Beta")))
        onAllNodesWithText("Move up")[0].assertIsNotEnabled()
        onAllNodesWithText("Move down")[1].assertIsNotEnabled()
        onAllNodesWithText("Move down")[0].performClick()
        runOnIdle { assertEquals(Command.SetQueueOrder(listOf(2L, 3L, 1L)), commands.last()) }
        onAllNodesWithText("Move up")[1].performClick()
        runOnIdle { assertEquals(Command.SetQueueOrder(listOf(3L, 1L, 2L)), commands.last()) }
    }
}
