package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.readHead
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val SIZE = 3 * 1024 * 1024
private const val PATIENCE = 10_000

/** The server that plays a file while it arrives, over real sockets. */
class SocketFileServerTest {
    private val bytes = Random(1629).nextBytes(SIZE)
    private val file = FakeArrivingFile(bytes)
    private val server = SocketFileServer()
    private val served = server.serve(file)
    private val sockets = mutableListOf<Socket>()

    private class Reply(val head: String, val body: InputStream, val socket: Socket) {
        val status = head.substringBefore("\r\n").split(" ")[1].toInt()
        fun header(name: String) = head.lines().firstOrNull { it.startsWith("$name: ", ignoreCase = true) }?.substringAfter(": ")
    }

    @AfterTest fun close() {
        served.close()
        sockets.forEach { it.close() }
    }

    private fun ask(method: String = "GET", target: String = URI(served.url).path, vararg headers: String): Reply {
        val socket = Socket(InetAddress.getLoopbackAddress(), URI(served.url).port)
        sockets += socket
        socket.soTimeout = PATIENCE
        val lines = listOf("$method $target HTTP/1.1", "Host: 127.0.0.1") + headers
        socket.getOutputStream().write((lines.joinToString("\r\n") + "\r\n\r\n").toByteArray())
        return Reply(checkNotNull(readHead(socket.getInputStream())), socket.getInputStream(), socket)
    }

    private fun soon(condition: suspend () -> Unit) = runBlocking { withTimeout(PATIENCE.toLong()) { condition() } }

    @Test fun theWholeFileIsReadInOrderAsItArrives() {
        val reply = ask()
        assertEquals(200, reply.status)
        assertEquals("$SIZE", reply.header("Content-Length"))
        assertEquals("bytes", reply.header("Accept-Ranges"))
        val half = SIZE / 2
        file.arrive(0L until half)
        assertContentEquals(bytes.copyOf(half), reply.body.readNBytes(half))
        file.arrive(half.toLong() until SIZE)
        assertContentEquals(bytes.copyOfRange(half, SIZE), reply.body.readAllBytes())
        assertEquals(listOf(0L until SIZE), file.opened.value)
    }

    @Test fun aSeekAheadOfTheDataAsksForThatRangeAndWaitsForIt() {
        val from = SIZE - 5_000
        val reply = ask(headers = arrayOf("Range: bytes=$from-"))
        assertEquals(206, reply.status)
        assertEquals("bytes $from-${SIZE - 1}/$SIZE", reply.header("Content-Range"))
        assertEquals("5000", reply.header("Content-Length"))
        soon { file.opened.first { it == listOf(from.toLong() until SIZE) } }
        file.arrive(from.toLong() until SIZE)
        assertContentEquals(bytes.copyOfRange(from, SIZE), reply.body.readAllBytes())
    }

    @Test fun anIndexAtTheEndIsReadWhileTheStartIsStillOpen() {
        val start = ask()
        file.arrive(SIZE - 100L until SIZE)
        assertContentEquals(bytes.copyOfRange(SIZE - 100, SIZE), ask(headers = arrayOf("Range: bytes=-100")).body.readAllBytes())
        file.arrive()
        assertContentEquals(bytes, start.body.readAllBytes())
    }

    @Test fun aBoundedRangeStopsWhereItSays() {
        file.arrive()
        val reply = ask(headers = arrayOf("Range: bytes=10-19"))
        assertEquals("bytes 10-19/$SIZE", reply.header("Content-Range"))
        assertContentEquals(bytes.copyOfRange(10, 20), reply.body.readAllBytes())
        assertEquals("bytes 10-${SIZE - 1}/$SIZE", ask(headers = arrayOf("range: bytes=10-99999999999")).header("Content-Range"))
    }

    @Test fun aConnectionThatEndsStopsTheReadItWaitedFor() {
        val reply = ask()
        soon { file.reading.first { it == 1 } }
        reply.socket.close()
        soon { file.reading.first { it == 0 } }
    }

    @Test fun aProviderThatFailsEndsTheConnectionBeforeItsLength() {
        val reply = ask()
        file.arrive(0L until 100)
        assertContentEquals(bytes.copyOf(100), reply.body.readNBytes(100))
        file.fail()
        assertEquals(-1, reply.body.read())
        soon { file.reading.first { it == 0 } }
        assertEquals(502, ask().status)
    }

    @Test fun onlyTheFilesOwnPathAnswers() {
        file.arrive()
        assertEquals(404, ask(target = "/").status)
        assertEquals(404, ask(target = "/other").status)
        assertEquals(404, ask(target = "${URI(served.url).path}/more").status)
        assertEquals(emptyList(), file.opened.value)
        val other = SocketFileServer().serve(file)
        assertNotEquals(URI(served.url).path, URI(other.url).path)
        other.close()
    }

    // why: a player has this server as its only proxy, so what a file inside a torrent names must end here (ADR 0009)
    @Test fun asAProxyItServesItsOwnFilesAndNothingElse() {
        file.arrive()
        assertContentEquals(bytes, ask(target = served.url).body.readAllBytes())
        assertEquals(404, ask(target = "http://h.example${URI(served.url).path}").status)
        assertEquals(405, ask("CONNECT", "h.example:443").status)
        assertTrue(served.url.startsWith("${server.origin}/"))
    }

    @Test fun headTellsTheSizeWithoutReading() {
        val reply = ask("HEAD")
        assertEquals(200, reply.status)
        assertEquals("$SIZE", reply.header("Content-Length"))
        assertEquals(-1, reply.body.read())
        assertEquals(emptyList(), file.opened.value)
    }

    @Test fun aRangePastTheEndIsRefusedAndOneThatIsNotUnderstoodIsIgnored() {
        listOf("bytes=$SIZE-", "bytes=-0").forEach {
            val reply = ask(headers = arrayOf("Range: $it"))
            assertEquals(416, reply.status, it)
            assertEquals("bytes */$SIZE", reply.header("Content-Range"))
        }
        listOf("bytes=9-3", "bytes=1-2,5-6", "bytes=-", "lines=1-2").forEach { assertEquals(200, ask(headers = arrayOf("Range: $it")).status, it) }
        assertEquals(200, ask(headers = arrayOf("Range: bytes=1-2", "If-Range: \"a\"")).status)
        assertEquals(405, ask("POST").status)
    }

    @Test fun closingTheFileEndsItsConnectionsAndItsAddress() {
        val server = SocketFileServer()
        assertNull(server.origin)
        val one = server.serve(file)
        val two = server.serve(FakeArrivingFile(byteArrayOf(7)).apply { arrive() })
        listOf(one, two).forEach { assertTrue(it.url.startsWith("${server.origin}/")) }
        val open = Socket(InetAddress.getLoopbackAddress(), URI(one.url).port)
        open.soTimeout = PATIENCE
        open.getOutputStream().write("GET ${URI(one.url).path} HTTP/1.1\r\n\r\n".toByteArray())
        readHead(open.getInputStream())
        one.close()
        assertTrue(runCatching { open.getInputStream().read() }.getOrDefault(-1) == -1)
        soon { file.reading.first { it == 0 } }
        assertEquals(7, URI(two.url).toURL().openStream().use { it.read() })
        assertFailsWith<IOException> { URI(one.url).toURL().openStream() }
        two.close()
        assertNull(server.origin)
        // why: the system takes connections for the instant that the thread waiting for one needs to notice the end
        soon { while (runCatching { Socket(InetAddress.getLoopbackAddress(), URI(two.url).port).close() }.isSuccess) delay(5) }
    }

    @Test fun anEmptyFileHasNoBody() {
        val empty = SocketFileServer().serve(FakeArrivingFile(ByteArray(0)))
        assertEquals(0, URI(empty.url).toURL().openStream().use { it.readAllBytes() }.size)
        empty.close()
    }
}
