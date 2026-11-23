package io.gitlab.marcosfariasdev.tyba.core.diagnostics

import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.core.player.FakeEngine
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackMarkersTest {
    private val dir = createTempDirectory("diagnostics").toFile()

    @AfterTest fun reset() { Diagnostics.memory = null }

    private fun markers() = currentSession(Diagnostics.memory!!.entries()).filterIsInstance<HistoryEntry.Event>().map { it.text }

    @Test fun aRunThatStartsWithNothingPlayingMarksNoCloseEvenAfterAnEarlierRunPlayed() = runTest {
        Diagnostics.open(dir) { emptyMap() }.mark("playback opened")
        Diagnostics.open(dir) { emptyMap() }
        val c = PlayerController(testLibrary(), FakeEngine(), backgroundScope)
        Diagnostics.watchPlayback(c, backgroundScope)
        runCurrent()
        assertEquals(listOf(APP_START), markers())
        c.play(PlayItem(RSS_SOURCE, "p", ContentType.PODCAST, "P", "https://x/p.mp3"))
        runCurrent()
        c.close()
        runCurrent()
        assertEquals(listOf(APP_START, "playback opened", "playback closed"), markers())
    }
}
