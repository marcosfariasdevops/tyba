package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Part
import io.gitlab.marcosfariasdev.tyba.extensionapi.PartsKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.UpNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AutoplayPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.FakeSessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Participant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedui.ExpandedPlayer
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val SWITCH = "panel-autoplay"

/** docs/player.md, "Autoplay": the switch over the lists whose next item it starts, beside a video and on the audio page. */
@OptIn(ExperimentalTestApi::class)
class AutoplaySwitchTest : UiTest() {
    private lateinit var ui: PlayerUi
    private lateinit var graph: TestGraph
    private var together by mutableStateOf(WatchControls.None)

    private fun item(id: String, type: ContentType) = PlayItem(RSS_SOURCE, id, type, "Title $id", "https://x/$id")

    /** The player open on the first of two queued items of [type]: a podcast has the audio page, a video its own. */
    private fun ComposeUiTest.player(type: ContentType, autoplay: Boolean = true) {
        graph = testGraph()
        runBlocking {
            graph.prefs.set(AutoplayPref, autoplay)
            listOf("a", "b").forEach { graph.queueRepository.enqueue(item(it, type)) }
            graph.queueRepository.advanceQueue()
        }
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                ui = player
                DisposableEffect(Unit) {
                    ui.controller.open(item("a", type))
                    ui.expanded = true
                    onDispose {}
                }
                ExpandedPlayer(ui, titleBar = false, together = together)
            }
        }
        waitForIdle()
    }

    private fun stored() = runBlocking { graph.prefs.pref(AutoplayPref).first() }

    private fun ComposeUiTest.endItem() {
        val engine = ui.platform.engine as FakeEngine
        runOnIdle {
            engine.state.update { it.copy(positionMillis = 600_000, durationMillis = 600_000) }
            engine.finish()
        }
        waitForIdle()
    }

    private fun ComposeUiTest.switchStopsTheQueue(type: ContentType) {
        player(type)
        onNodeWithTag(SWITCH).assertIsOn().assertTextEquals("Autoplay").assertHeightIsAtLeast(48.dp)
        assertEquals(Role.Switch, onNodeWithTag(SWITCH).fetchSemanticsNode().config[SemanticsProperties.Role])
        val row = onNodeWithTag(SWITCH).getUnclippedBoundsInRoot()
        assertTrue(row.bottom <= onNodeWithContentDescription("Title b", substring = true).getUnclippedBoundsInRoot().top, "the switch is over the list")
        onNodeWithTag(SWITCH).performClick()
        waitForIdle()
        onNodeWithTag(SWITCH).assertIsOff()
        assertFalse(stored())
        endItem()
        assertEquals("a", ui.controller.nowPlaying.value?.item?.itemId)
        assertFalse(ui.controller.engine.state.value.playing)
        onNodeWithTag(SWITCH).performClick()
        waitForIdle()
        assertTrue(stored())
    }

    @Test fun besideAVideoItStopsTheQueueAtTheEndOfTheItem() = runComposeUiTest(1280, 800) { switchStopsTheQueue(ContentType.VIDEO) }

    @Test fun besideTheAudioPageItStopsTheQueueAtTheEndOfTheItem() = runComposeUiTest(1280, 800) { switchStopsTheQueue(ContentType.PODCAST) }

    @Test fun onAPhoneItIsInTheAudioPagesSheet() = runComposeUiTest(390, 844) {
        player(ContentType.PODCAST, autoplay = false)
        onNodeWithTag(SWITCH).assertDoesNotExist()
        onNodeWithTag("audio-next").performClick()
        waitForIdle()
        onNodeWithTag(SWITCH).assertIsOff()
    }

    @Test fun duringASessionItIsAwayAsTheSessionHasItsOwn() = runComposeUiTest(1280, 800) {
        player(ContentType.VIDEO)
        onNodeWithTag(SWITCH).assertExists()
        val session = FakeSessionControl("host") { 1_000L }
        session.state.value = SessionState(revision = 1, hostId = "host", item = item("a", ContentType.VIDEO).toWire(), participants = listOf(Participant("host", "Host", Readiness.Ready)))
        runOnIdle { together = WatchControls(session, {}, null) }
        waitForIdle()
        onNodeWithTag(SWITCH).assertDoesNotExist()
        runOnIdle { together = WatchControls.None }
        waitForIdle()
        onNodeWithTag(SWITCH).assertExists()
    }

    /** The video's panel for [n], whose queue is empty, with [related] in Up next. */
    private fun ComposeUiTest.panel(n: NowPlaying, tab: PanelTab, related: List<Item> = emptyList()) {
        val set = mutableListOf<Boolean>()
        val queue = PlayerQueue(emptyList(), {}, {}, {}, { _, _ -> }, {}, { _, _ -> }, autoplay = AutoplaySwitch(true, set::add))
        graph = testGraph()
        setContent {
            PlayerTestHost(graph, desktop = true) { player ->
                PlayerActionsTestHost(graph, UpNext(related, false)) {
                    SidePanel(
                        player, n, CommentsUi(false, false, CommentsMode.OFF, null, null), 0, null, {}, PlayerBookmarks(emptyList(), {}, { _, _ -> }, {}), queue,
                        PartsDone(emptyMap(), emptyMap()) { _, _, _ -> }, requestedTab = tab,
                    )
                }
            }
        }
        waitForIdle()
    }

    private fun parts(kind: PartsKind, type: ContentType = ContentType.VIDEO) = NowPlaying(
        item("w", type),
        loading = false,
        partIndex = 0,
        detail = Detail(Item("w", type, "Work", "https://x/w"), parts = listOf(Part("p1", "One"), Part("p2", "Two")), partsKind = kind),
    )

    @Test fun itIsOverTheEpisodesOfAWork() = runComposeUiTest(400, 800) {
        panel(parts(PartsKind.EPISODES), PanelTab.PARTS)
        onNodeWithTag(SWITCH).assertExists()
    }

    @Test fun itIsOverTheEntriesOfASection() = runComposeUiTest(400, 800) {
        val entries = listOf("w", "x").map { Item(it, ContentType.VIDEO, "Entry $it", "https://x/$it") }
        panel(NowPlaying(item("w", ContentType.VIDEO), loading = false, entryRef = EntryRef("s", "Show", "s1", 1, 1.0), entries = entries), PanelTab.PARTS)
        onNodeWithTag(SWITCH).assertExists()
    }

    @Test fun thePartsOfOneItemAndAnAudiobooksChaptersDoNotHaveIt() {
        listOf(parts(PartsKind.PARTS), parts(PartsKind.EPISODES, ContentType.AUDIOBOOK)).forEach { n ->
            runComposeUiTest(400, 800) {
                panel(n, PanelTab.PARTS)
                onNodeWithText("Two", substring = true).assertExists()
                onNodeWithTag(SWITCH).assertDoesNotExist()
            }
        }
    }

    @Test fun suggestionsDoNotHaveItAsNoneStartsByItself() = runComposeUiTest(400, 800) {
        panel(NowPlaying(item("w", ContentType.VIDEO), loading = false), PanelTab.UP_NEXT, listOf(Item("r", ContentType.VIDEO, "Related", "https://x/r")))
        onNodeWithContentDescription("Related", substring = true).assertExists()
        onNodeWithTag(SWITCH).assertDoesNotExist()
    }
}
