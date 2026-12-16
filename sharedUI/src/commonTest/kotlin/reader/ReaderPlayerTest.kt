package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuckPref
import io.gitlab.marcosfariasdev.tyba.sharedui.PlayerTestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ReaderPlayerTest : UiTest() {
    private val song = PlayItem("s", "m1", ContentType.VIDEO, "A song", "u")
    private val chapter = PlayItem("s", "c1", ContentType.COMIC, "Chapter 1", "u")

    @Test fun nothingPlayingShowsNoToolbar() = runComposeUiTest {
        val graph = testGraph()
        setContent { PlayerTestHost(graph) { ui -> Box(Modifier.fillMaxSize()) { ReaderPlayer(ui, rememberPref(graph.prefs, ReaderPlayerTuckPref), chrome = false) } } }
        assertEquals(0, onAllNodesWithTagCount("reader-player"))
    }

    @Test fun theToolbarPausesAndOpensThePlayer() = runComposeUiTest {
        val graph = testGraph()
        lateinit var ui: PlayerUi
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                Box(Modifier.fillMaxSize()) { ReaderPlayer(ui, rememberPref(graph.prefs, ReaderPlayerTuckPref), chrome = true) }
            }
        }
        runBlocking { ui.controller.play(song) }
        val engine = ui.controller.engine as FakeEngine
        engine.begin()
        onNodeWithContentDescription("Pause").performClick()
        waitForIdle()
        assertFalse(engine.state.value.playing)
        onNodeWithContentDescription("Now playing: A song", substring = true).performClick()
        assertTrue(ui.expanded, "a tap on the cover opens the full player")
    }

    @Test fun tuckingKeepsAHandleThatBringsTheToolbarBack() = runComposeUiTest {
        val graph = testGraph()
        lateinit var ui: PlayerUi
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                Box(Modifier.fillMaxSize()) { ReaderPlayer(ui, rememberPref(graph.prefs, ReaderPlayerTuckPref), chrome = false) }
            }
        }
        runBlocking { ui.controller.play(song) }
        onNodeWithTag("reader-player").performCustomAccessibilityActionWithLabel("Tuck the player away")
        waitForIdle()
        assertEquals(ReaderPlayerTuck.END, runBlocking { graph.prefs.pref(ReaderPlayerTuckPref).first() })
        assertEquals(0, onAllNodesWithTagCount("reader-player"))
        onNodeWithContentDescription("Show the player").performClick()
        waitForIdle()
        assertEquals(ReaderPlayerTuck.SHOWN, runBlocking { graph.prefs.pref(ReaderPlayerTuckPref).first() })
        onNodeWithTag("reader-player").assertExists()
    }

    @Test fun aVideoPlaysAsAudioOnlyWhileAReaderCoversIt() = runComposeUiTest {
        val graph = testGraph()
        lateinit var ui: PlayerUi
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                ReaderAudio(ui)
            }
        }
        runBlocking { ui.controller.play(song) }
        ui.expanded = false
        waitForIdle()
        assertFalse(ui.controller.nowPlaying.value!!.audioOnly)
        ui.open(chapter)
        waitForIdle()
        assertTrue(ui.controller.nowPlaying.value!!.audioOnly, "the reader hides the picture, so only the sound plays")
        ui.expanded = true
        waitForIdle()
        assertFalse(ui.controller.nowPlaying.value!!.audioOnly, "the full player over the reader shows the picture")
        ui.expanded = false
        waitForIdle()
        ui.reading = null
        waitForIdle()
        assertFalse(ui.controller.nowPlaying.value!!.audioOnly, "closing the reader gives the picture back")
    }

    @Test fun theNextVideoWhileReadingAlsoPlaysAsAudioOnly() = runComposeUiTest {
        val graph = testGraph()
        lateinit var ui: PlayerUi
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                ReaderAudio(ui)
            }
        }
        runBlocking { ui.controller.play(song) }
        ui.expanded = false
        ui.open(chapter)
        waitForIdle()
        runBlocking { ui.controller.play(song.copy(itemId = "m2", title = "Another song")) }
        ui.expanded = false
        waitForIdle()
        assertTrue(ui.controller.nowPlaying.value!!.audioOnly, "the next item under the reader loses its picture too")
        ui.reading = null
        waitForIdle()
        assertFalse(ui.controller.nowPlaying.value!!.audioOnly, "and gets it back when the reader closes")
    }

    @Test fun anItemAlreadyAudioOnlyStaysSoAfterTheReader() = runComposeUiTest {
        val graph = testGraph()
        lateinit var ui: PlayerUi
        setContent {
            PlayerTestHost(graph) { player ->
                ui = player
                ReaderAudio(ui)
            }
        }
        runBlocking { ui.controller.play(song) }
        ui.controller.setAudioOnly(true)
        ui.open(chapter)
        waitForIdle()
        ui.reading = null
        waitForIdle()
        assertTrue(ui.controller.nowPlaying.value!!.audioOnly)
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteractionsProvider.onAllNodesWithTagCount(tag: String): Int = onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().size
