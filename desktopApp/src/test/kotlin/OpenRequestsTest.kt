package io.gitlab.marcosfariasdev.tyba.desktop

import io.gitlab.marcosfariasdev.tyba.sharedui.torrents.TorrentRequest
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.channels.ServerSocketChannel
import java.nio.file.Files
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpenRequestsTest {
    private val dir: File = Files.createTempDirectory("tyba-open").toFile()
    private val opened = LinkedBlockingQueue<List<String>>()

    @AfterTest fun clean() {
        dir.deleteRecursively()
    }

    @Test fun aLaterStartHandsWhatItWasGivenToTheOpenApp() {
        assertNotNull(OpenRequests.listen(dir) { opened.put(it) }).use {
            assertTrue(OpenRequests.handOver(dir, listOf("magnet:?xt=1", "/tmp/a b.torrent")))
            assertEquals(listOf("magnet:?xt=1", "/tmp/a b.torrent"), opened.poll(10, TimeUnit.SECONDS))
            assertTrue(OpenRequests.handOver(dir, listOf("magnet:?xt=2")))
            assertEquals(listOf("magnet:?xt=2"), opened.poll(10, TimeUnit.SECONDS))
        }
        assertFalse(OpenRequests.handOver(dir, listOf("magnet:?xt=1")))
    }

    @Test fun aStartWithNothingToOpenAsksForNothing() {
        assertNotNull(OpenRequests.listen(dir) { opened.put(it) }).use {
            assertNull(OpenRequests.listen(dir) { error("not the first") })
            assertTrue(OpenRequests.handOver(dir, listOf("magnet:?xt=1")))
            assertEquals(listOf("magnet:?xt=1"), opened.poll(10, TimeUnit.SECONDS))
            assertNull(opened.poll(200, TimeUnit.MILLISECONDS))
        }
    }

    @Test fun thePathOfAFileIsHandedOverWhole() {
        // Gradle runs the tests in the module's folder
        assertEquals(File("build.gradle.kts").absolutePath, wholePath("build.gradle.kts"))
        assertEquals("magnet:?xt=1", wholePath("magnet:?xt=1"))
    }

    @Test fun aSocketLeftByAKilledAppIsTakenOver() {
        ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(File(dir, "open.sock").path)).close()
        assertTrue(File(dir, "open.sock").exists())
        assertFalse(OpenRequests.handOver(dir, listOf("magnet:?xt=1")))
        assertNotNull(OpenRequests.listen(dir) { opened.put(it) }).use {
            assertTrue(OpenRequests.handOver(dir, listOf("magnet:?xt=1")))
            assertNotNull(opened.poll(10, TimeUnit.SECONDS))
        }
    }

    @Test fun aSecondAppKeepsItsTorrentsApart() {
        val cache = File(dir, "cache").apply { mkdirs() }
        assertFalse(OpenRequests.isOpen(dir))
        assertNotNull(OpenRequests.listen(dir) { opened.put(it) }).use {
            assertTrue(OpenRequests.isOpen(dir))
            assertEquals(cache, torrentDir(cache, beside = false))
            val apart = List(2) { torrentDir(cache, beside = true) }
            assertEquals(3, (apart + cache).toSet().size)
            apart.forEach { File(it, "torrents").mkdirs() }
        }
        assertFalse(OpenRequests.isOpen(dir))
        // The next start that is alone deletes what those left
        File(cache, "torrents").mkdirs()
        torrentDir(cache, beside = false)
        assertEquals(listOf("torrents"), cache.list().orEmpty().toList())
    }

    @Test fun aSecondAppDoesNotTakeTheFirstOnesPlace() {
        assertNotNull(OpenRequests.listen(dir) { opened.put(it) }).use {
            assertNull(OpenRequests.listen(dir) { error("not the first") })
            assertTrue(OpenRequests.handOver(dir, listOf("magnet:?xt=1")))
        }
    }

    @Test fun anArgumentIsALinkOrATorrentFile() {
        val file = File(dir, "a film.torrent").apply { writeText("d4:infoe") }
        assertEquals("magnet:?xt=1", assertIs<TorrentRequest.Link>(torrentRequest("magnet:?xt=1")).text)
        for (arg in listOf(file.path, file.toURI().toString())) {
            val request = assertIs<TorrentRequest.File>(torrentRequest(arg))
            assertEquals("a film.torrent", request.name)
            assertEquals("d4:infoe", request.bytes?.utf8())
        }
    }

    @Test fun anythingElseOpensNothing() {
        File(dir, "notes.txt").writeText("x")
        for (arg in listOf("", "--help", "https://example.com/a.torrent", "file:%%", "file://host/a.torrent", File(dir, "notes.txt").path, File(dir, "gone.torrent").path)) assertNull(torrentRequest(arg), arg)
    }

    @Test fun aFileTooLargeIsNotRead() {
        val file = File(dir, "big.torrent")
        java.io.RandomAccessFile(file, "rw").use { it.setLength(10_000_001) }
        assertNull(assertIs<TorrentRequest.File>(torrentRequest(file.path)).bytes)
    }
}
