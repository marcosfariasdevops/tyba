package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.Path.Companion.toOkioPath
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackMarkersTest {
    private val dir = createTempDirectory("diagnostics").toFile()

    @AfterTest fun reset() {
        Diagnostics.memory = null
    }

    private fun markers() = currentSession(Diagnostics.memory!!.entries()).filterIsInstance<HistoryEntry.Event>().map { it.text }

    @Test fun aRunThatStartsWithNothingPlayingMarksNoCloseEvenAfterAnEarlierRunPlayed() = runTest {
        Diagnostics.open(dir.toOkioPath()) { emptyMap() }.mark("playback opened")
        Diagnostics.open(dir.toOkioPath()) { emptyMap() }
        val c = PlayerController(testLibrary(), FakeEngine(), backgroundScope)
        Diagnostics.watchPlayback(c.nowPlaying, backgroundScope)
        runCurrent()
        assertEquals(listOf(APP_START), markers())
        c.play(PlayItem(RSS_SOURCE, "p", ContentType.PODCAST, "P", "https://x/p.mp3"))
        runCurrent()
        c.close()
        runCurrent()
        assertEquals(listOf(APP_START, "playback opened", "playback closed"), markers())
    }

    private val a = Playing("s", "a", false)
    private val b = Playing("s", "b", false)

    @Test fun transitions() {
        val o = PlaybackMarker.OPENED
        val oa = PlaybackMarker.OPENED_AUDIO_ONLY
        val c = PlaybackMarker.CLOSED
        assertEquals(emptyList(), playbackMarkers(null, null))
        assertEquals(listOf(o), playbackMarkers(null, a))
        assertEquals(listOf(oa), playbackMarkers(null, a.copy(audioOnly = true)))
        assertEquals(listOf(c), playbackMarkers(a, null))
        assertEquals(emptyList(), playbackMarkers(a, a))
        assertEquals(listOf(c, oa), playbackMarkers(a, a.copy(audioOnly = true)))
        assertEquals(listOf(c, o), playbackMarkers(a.copy(audioOnly = true), a))
        assertEquals(listOf(o), playbackMarkers(a, b))
        assertEquals(listOf(oa), playbackMarkers(a, b.copy(audioOnly = true)))
    }

    @Test fun textsAreTheReportsOwn() {
        assertEquals(listOf("playback opened", "playback opened (audio only)", "playback closed"), PlaybackMarker.entries.map { it.text })
    }

    private fun playing(loading: Boolean = true, audioOnly: Boolean = false) = NowPlaying(PlayItem(RSS_SOURCE, "p", ContentType.PODCAST, "P", "https://x/p.mp3"), loading = loading, audioOnly = audioOnly)

    @Test fun anAudioOnlyToggleClosesThenOpens() = runTest {
        Diagnostics.open(dir.toOkioPath()) { emptyMap() }
        val flow = MutableStateFlow<NowPlaying?>(null)
        Diagnostics.watchPlayback(flow, backgroundScope)
        runCurrent()
        for (v in listOf(playing(), playing(audioOnly = true), null)) {
            flow.value = v
            runCurrent()
        }
        assertEquals(listOf(APP_START, "playback opened", "playback closed", "playback opened (audio only)", "playback closed"), markers())
    }

    @Test fun loadingStatesOfOneItemMarkOnce() = runTest {
        Diagnostics.open(dir.toOkioPath()) { emptyMap() }
        val flow = MutableStateFlow<NowPlaying?>(null)
        Diagnostics.watchPlayback(flow, backgroundScope)
        runCurrent()
        for (v in listOf(playing(loading = true), playing(loading = false))) {
            flow.value = v
            runCurrent()
        }
        assertEquals(listOf(APP_START, "playback opened"), markers())
    }
}
