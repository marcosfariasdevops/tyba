package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.UpNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/player.md, "Audio page": what the panel and its peek show of an item whose source has related items, entries and comments. */
@OptIn(ExperimentalTestApi::class, ExperimentalMaterial3Api::class)
class AudioPanelTest : UiTest() {
    private val explicit = Item("x", ContentType.PODCAST, "Explicit talk", "https://h/x", contentRating = ContentRating.EROTICA)
    private val plain = Item("y", ContentType.PODCAST, "Plain talk", "https://h/y")
    private val playing = richPlaying(type = ContentType.PODCAST)
    private val modes = mutableListOf<CommentsMode>()

    private fun comments(mode: CommentsMode) = CommentsUi(true, false, mode, ChatState(), null)

    private fun ComposeUiTest.page(n: NowPlaying = playing, related: List<Item> = emptyList(), gate: ContentGate = ContentGate(), comments: CommentsUi = CommentsUi(false, false, CommentsMode.OFF, null, null), queue: PlayerQueue = emptyQueue()) {
        val graph = testGraph()
        val data = AudioPanelData(comments, PlayerBookmarks(emptyList(), {}, { _, _ -> }, {}), PartsDone(emptyMap(), emptyMap()) { _, _, _ -> }, PlayerChannel(emptyList()))
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                CompositionLocalProvider(LocalContentGate provides gate) {
                    PlayerActionsTestHost(graph, UpNext(related, false)) { AudioPlayer(player, n, EngineState(), queue, AudioPlayerEvents({}, onCommentsMode = { modes += it }), data = data) }
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.peek(text: String) = onNodeWithTag("audio-next").assert(hasText(text, substring = true))

    private val hidden = ContentGate(sfwMode = true, style = SfwStyle.HIDE)
    private val blurred = ContentGate(sfwMode = true, style = SfwStyle.BLUR)

    @Test fun thePeekNamesTheFirstRelatedItemThatShows() = runComposeUiTest(390, 844) {
        page(related = listOf(explicit, plain), gate = hidden)
        onNodeWithText("Explicit talk").assertDoesNotExist()
        peek("Plain talk")
    }

    @Test fun aRelatedItemOverTheAgeLimitIsNotNamed() = runComposeUiTest(390, 844) {
        page(related = listOf(explicit), gate = ContentGate(max = ContentRating.SUGGESTIVE))
        onNodeWithText("Explicit talk").assertDoesNotExist()
        peek("The queue is empty")
        onNodeWithTag("audio-next").performClick()
        waitForIdle()
        onNodeWithTag("audio-tab-up_next").assertDoesNotExist()
    }

    @Test fun aBlurredItemsTitleIsMaskedInThePeek() = runComposeUiTest(390, 844) {
        page(related = listOf(explicit), gate = blurred)
        onNodeWithText("Explicit talk").assertDoesNotExist()
        peek("•••••••• ••••")
    }

    @Test fun thePeekPassesOverAnEntryTheGateHides() = runComposeUiTest(390, 844) {
        page(playing.copy(entries = listOf(plain.copy(id = "v", title = "Now"), explicit, plain)), gate = hidden)
        onNodeWithText("Explicit talk", substring = true).assertDoesNotExist()
        peek("Plain talk")
    }

    private val queued = PlayerQueue(listOf(QueueEntry(1, 0, "t.ext", "x", ContentType.PODCAST, "Explicit talk", "https://h/x", creatorId = "c", creatorName = "Secret Caster", contentRating = ContentRating.EROTICA)), {}, {}, {}, { _, _ -> }, {}, { _, _ -> })

    private fun ComposeUiTest.assertNamed(text: String, named: Boolean) {
        val found = onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(named, found.isNotEmpty(), text)
    }

    @Test fun aBlurredQueueRowNamesNeitherItsTitleNorItsCreator() = runComposeUiTest(1280, 800) {
        page(gate = blurred, queue = queued)
        onNodeWithContentDescription("Adult content, blurred", substring = true).assertExists()
        assertNamed("Explicit talk", false)
        assertNamed("Secret Caster", false)
    }

    @Test fun aHiddenItemHasNoQueueRow() = runComposeUiTest(1280, 800) {
        page(gate = hidden, queue = queued)
        onNodeWithTag("queue-cover", useUnmergedTree = true).assertDoesNotExist()
        assertNamed("Explicit talk", false)
    }

    @Test fun aBlurredRelatedRowIsNotNamed() = runComposeUiTest(1280, 800) {
        page(related = listOf(explicit), gate = blurred)
        onNodeWithTag("audio-tab-up_next").assertIsSelected()
        assertNamed("Explicit talk", false)
    }

    @Test fun aHiddenRelatedItemHasNoRow() = runComposeUiTest(1280, 800) {
        page(related = listOf(explicit, plain), gate = hidden)
        assertNamed("Explicit talk", false)
        assertNamed("Plain talk", true)
    }

    @Test fun withSfwModeOffTheListsNameTheirItems() = runComposeUiTest(1280, 800) {
        page(related = listOf(explicit), queue = queued)
        assertNamed("Explicit talk", true)
        assertNamed("Secret Caster", true)
        onNodeWithTag("audio-tab-up_next").performClick()
        waitForIdle()
        assertNamed("Explicit talk", true)
    }

    @Test fun commentsOverTheVideoAreInThePanel() = runComposeUiTest(1280, 800) {
        page(comments = comments(CommentsMode.OVERLAY))
        onNodeWithTag("audio-tab-chat").performClick().assertIsSelected()
        assertEquals(emptyList(), modes, "the setting stays as it is")
    }

    @Test fun commentsTurnedOffAreNowhere() = runComposeUiTest(1280, 800) {
        page(comments = comments(CommentsMode.OFF))
        onNodeWithTag("audio-tab-chat").assertDoesNotExist()
    }

    @Test fun theOptionsHaveNoVideoToPutTheCommentsOver() = runComposeUiTest(1280, 800) {
        page(comments = comments(CommentsMode.OVERLAY))
        fun option(text: String) {
            onNode(hasText(text) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()
        }
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        option("Playback options")
        onNode(hasText("Side panel") and hasClickAction()).assertExists()
        option("Comments")
        onNodeWithText("Over the video").assertDoesNotExist()
        option("Off")
        assertEquals(listOf(CommentsMode.OFF), modes)
    }
}
