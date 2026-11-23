package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.reader.tapZone
import io.gitlab.marcosfariasdev.tyba.core.player.FakeEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderRoutingTest {
    private val chapter = PlayItem("s", "c1", ContentType.COMIC, "Chapter 1", "u")
    private val video = PlayItem("s", "v1", ContentType.VIDEO, "Video", "u")

    @Test fun aComicChapterOpensTheReaderNotThePlayer() {
        val ui = testPlayerUi(testLibrary())
        ui.expanded = true
        ui.open(chapter)
        assertEquals(chapter, ui.reading)
        assertFalse(ui.expanded, "the player steps back behind the reader")
        assertNull(ui.controller.nowPlaying.value, "nothing was handed to the player")
    }

    @Test fun openingAComicPausesWhatIsPlaying() {
        val ui = testPlayerUi(testLibrary())
        val engine = ui.controller.engine as FakeEngine
        engine.begin()
        assertTrue(engine.state.value.playing)
        ui.open(chapter)
        assertFalse(engine.state.value.playing, "a full-screen reader does not leave sound running under it")
    }

    @Test fun theReaderAndThePlayerAreOneOverlayAnswer() {
        val ui = testPlayerUi(testLibrary())
        val overlays = Overlays(ui)
        assertFalse(overlays.anyOpen)
        ui.open(video)
        assertTrue(overlays.open is PlayerOverlay)
        ui.open(chapter)
        assertTrue(overlays.open is ReaderOverlay)
        overlays.closeAll()
        assertNull(ui.reading)
        assertFalse(overlays.anyOpen)
    }

    @Test fun anythingElseStillOpensThePlayer() {
        val ui = testPlayerUi(testLibrary())
        ui.open(video)
        assertNull(ui.reading)
        assertTrue(ui.expanded)
    }

    @Test fun edgeTapsFollowTheReadingDirection() {
        assertEquals(listOf(-1, 0, 1), listOf(0.1f, 0.5f, 0.9f).map { tapZone(it, rtl = false) })
        assertEquals(listOf(1, 0, -1), listOf(0.1f, 0.5f, 0.9f).map { tapZone(it, rtl = true) }, "right to left: the left edge turns forward")
    }
}
