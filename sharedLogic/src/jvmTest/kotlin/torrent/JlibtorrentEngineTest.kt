package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.file.Files
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class JlibtorrentEngineTest {
    private val swarm = Swarm()
    private val folder = Files.createTempDirectory("tyba-jlibtorrent")
    private val link get() = swarm.link
    private val contents get() = swarm.contents

    @AfterTest fun leaveTheSwarm() {
        swarm.close()
        folder.toFile().deleteRecursively()
    }

    private fun session(route: TorrentRoute, block: suspend (TorrentEngine) -> Unit) = runBlocking {
        val engine = JlibtorrentEngine()
        try {
            engine.start(TorrentSetup(folder.toOkioPath() / "data", route))
            withTimeout(60.seconds) { block(engine) }
        } finally {
            engine.stop()
        }
    }

    @Test fun behindTheBridgeEveryConnectionIsDialedByTheApp(): Unit = runBlocking {
        val dialed = ConcurrentLinkedQueue<String>()
        val bridge = SocksBridge { host, port ->
            dialed += host
            Socket(host, port).let { Upstream(it, it.getInputStream()) }
        }
        session(bridge.open()) { engine ->
            val target = folder.toOkioPath() / "one.bin"
            engine.open(link).let { torrent -> torrent.download(torrent.files().first(), target) }
            assertContentEquals(contents.values.first(), target.toFile().readBytes())
        }
        // why: the tracker and the person both came through it
        assertTrue(dialed.size >= 2, "$dialed")
        bridge.close()
    }

    @Test fun aTorrentOpenedDirectlyGoesThroughTheBridgeOnceTheRouteChanges(): Unit = runBlocking {
        val dialed = ConcurrentLinkedQueue<Int>()
        val bridge = SocksBridge { host, port ->
            dialed += port
            Socket(host, port).let { Upstream(it, it.getInputStream()) }
        }
        session(TorrentRoute.Direct) { engine ->
            val torrent = engine.open(link)
            val (one, two) = torrent.files()
            torrent.download(two, folder.toOkioPath() / "two.bin")
            engine.changeRoute(bridge.open())
            torrent.download(one, folder.toOkioPath() / "one.bin")
            assertContentEquals(contents.getValue(one.path), folder.resolve("one.bin").toFile().readBytes())
        }
        assertTrue(dialed.isNotEmpty())
        assertTrue(swarm.webSocketTracker.localPort !in dialed)
        bridge.close()
    }

    @Test fun aReaderGoesOnThroughAChangeOfRoute(): Unit = runBlocking {
        val bridge = SocksBridge { host, port -> Socket(host, port).let { Upstream(it, it.getInputStream()) } }
        session(TorrentRoute.Direct) { engine ->
            val torrent = engine.open(link)
            val file = torrent.files().first()
            torrent.reader(file).use { reader ->
                val part = ByteArray(1000)
                for ((position, route) in listOf(0L to null, 1_000_000L to bridge.open(), 2_900_000L to TorrentRoute.Direct)) {
                    route?.let { engine.changeRoute(it) }
                    val read = reader.read(position, part)
                    assertContentEquals(contents.getValue(file.path).copyOfRange(position.toInt(), position.toInt() + read), part.copyOf(read))
                }
            }
        }
        bridge.close()
    }

    // why: with only the file list wanted both sides hang up, and the engine alone never went back
    @Test fun aFileChosenLongAfterTheListStillArrives() = session(TorrentRoute.Direct) { engine ->
        val torrent = engine.open(link)
        val file = torrent.files().last()
        delay(4.seconds)
        torrent.download(file, folder.toOkioPath() / "two.bin")
        assertContentEquals(contents.getValue(file.path), folder.resolve("two.bin").toFile().readBytes())
    }

    @Test fun nothingGoesAroundAProxyThatIsDown() {
        val closed = ServerSocket(0).use { it.localPort }
        session(TorrentRoute.Proxy("127.0.0.1", closed)) { engine ->
            val torrent = engine.open(link)
            delay(3.seconds)
            assertEquals(TorrentStatus(), torrent.status.value)
        }
    }

    @Test fun aWebSocketTrackerIsNeverAsked() = session(TorrentRoute.Direct) { engine ->
        val torrent = engine.open(swarm.file)
        torrent.reader(torrent.files().first()).use { it.read(0, ByteArray(1)) }
        swarm.webSocketTracker.soTimeout = 2000
        assertFailsWith<SocketTimeoutException> { swarm.webSocketTracker.accept() }
    }

    @Test fun theStatusCountsWhatArrived() = session(TorrentRoute.Direct) { engine ->
        val torrent = engine.open(link)
        val file = torrent.files().last()
        torrent.download(file, folder.toOkioPath() / "two.bin")
        while (torrent.status.value.downloaded < file.size) delay(50)
    }

    @Test fun afterSharingStoppedAnotherFileStillArrives() = session(TorrentRoute.Direct) { engine ->
        val torrent = engine.open(link)
        val (one, two) = torrent.files()
        torrent.download(two, folder.toOkioPath() / "two.bin")
        torrent.stopSharing()
        delay(2.seconds)
        torrent.download(one, folder.toOkioPath() / "one.bin")
        assertContentEquals(contents.getValue(one.path), folder.resolve("one.bin").toFile().readBytes())
    }
}
