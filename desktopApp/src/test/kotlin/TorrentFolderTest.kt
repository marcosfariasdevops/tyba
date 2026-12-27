package io.gitlab.marcosfariasdev.tyba.desktop

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** docs/torrents.md: each open app has the data of its torrents in a folder of its own. */
class TorrentFolderTest {
    private val cache = createTempDirectory("tyba-torrent-folder").toFile()

    @AfterTest fun clean() {
        cache.deleteRecursively()
    }

    private fun TorrentFolder.fill() = File(dir, "torrents/film.mkv").apply {
        parentFile.mkdirs()
        writeText("film")
    }

    @Test fun anAppAloneAlwaysHasTheSameFolder() {
        val data = TorrentFolder.take(cache).use {
            assertEquals(cache, it.dir)
            it.fill()
        }
        TorrentFolder.take(cache).use { assertEquals(cache, it.dir) }
        assertTrue(data.exists())
    }

    @Test fun oneThatStaysOpenKeepsItsFolderWhenTheFirstClosesAndAnotherStarts() {
        val first = TorrentFolder.take(cache)
        TorrentFolder.take(cache).use { second ->
            assertNotEquals(first.dir, second.dir)
            val playing = second.fill()
            first.close()
            TorrentFolder.take(cache).use { third ->
                assertEquals(cache, third.dir)
                assertTrue(playing.exists())
                TorrentFolder.take(cache).use { fourth -> assertEquals(3, setOf(second.dir, third.dir, fourth.dir).size) }
            }
        }
    }

    @Test fun theNextStartDeletesWhatAClosedOneLeft() {
        val left = TorrentFolder.take(cache).use { TorrentFolder.take(cache).use { second -> second.fill() } }
        assertTrue(left.exists())
        TorrentFolder.take(cache).use { assertFalse(left.exists()) }
    }
}
