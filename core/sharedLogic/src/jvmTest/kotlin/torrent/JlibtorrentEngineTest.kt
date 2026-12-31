package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackSocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okio.IOException
import okio.Path.Companion.toOkioPath
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Paths
import java.nio.file.StandardOpenOption
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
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

    private fun session(route: TorrentRoute, engine: TorrentEngine = JlibtorrentEngine { it.usableSpace }, block: suspend (TorrentEngine) -> Unit) = runBlocking {
        try {
            engine.start(TorrentSetup(folder.toOkioPath() / "data", route))
            withTimeout(60.seconds) { block(engine) }
        } finally {
            engine.stop()
        }
    }

    @Test fun behindTheBridgeEveryConnectionIsDialedByTheApp(): Unit = runBlocking {
        val dialed = ConcurrentLinkedQueue<String>()
        val bridge = SocketLoopbackSocks { host, port ->
            dialed += host
            Socket(host, port).let { Upstream(it, it.getInputStream()) }
        }
        session(bridge.open().route()) { engine ->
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
        val from = ConcurrentLinkedQueue<Int>()
        val bridge = SocketLoopbackSocks { host, port ->
            dialed += port
            Socket(host, port).let {
                from += it.localPort
                Upstream(it, it.getInputStream())
            }
        }
        session(TorrentRoute.Direct) { engine ->
            val torrent = engine.open(link)
            val (one, two) = torrent.files()
            torrent.download(two, folder.toOkioPath() / "two.bin")
            val direct = swarm.announces.size
            engine.changeRoute(bridge.open().route())
            torrent.download(one, folder.toOkioPath() / "one.bin")
            assertContentEquals(contents.getValue(one.path), folder.resolve("one.bin").toFile().readBytes())
            val after = swarm.announces.drop(direct)
            assertTrue(after.isNotEmpty() && after.all { it.second in from }, "$after went around $from")
        }
        assertTrue(dialed.isNotEmpty())
        // why: the goodbye would leave by the way that was just given up
        assertTrue(swarm.announces.none { "event=stopped" in it.first })
        assertTrue(swarm.webSocketTracker.localPort !in dialed)
        bridge.close()
    }

    @Test fun aReaderGoesOnThroughAChangeOfRoute(): Unit = runBlocking {
        val bridge = SocketLoopbackSocks { host, port -> Socket(host, port).let { Upstream(it, it.getInputStream()) } }
        session(TorrentRoute.Direct) { engine ->
            val torrent = engine.open(link)
            val file = torrent.files().first()
            torrent.reader(file).use { reader ->
                val part = ByteArray(1000)
                for ((position, route) in listOf(0L to null, 1_000_000L to bridge.open().route(), 2_900_000L to TorrentRoute.Direct)) {
                    route?.let { engine.changeRoute(it) }
                    val read = reader.read(position, part)
                    assertContentEquals(contents.getValue(file.path).copyOfRange(position.toInt(), position.toInt() + read), part.copyOf(read))
                }
            }
        }
        bridge.close()
    }

    // why: libtorrent can say that a piece is there before it is on the disk, and a reader then got zeros
    @Test fun whatIsReadAsItArrivesIsWhatWasSent() = Swarm(20_000_000).use { large ->
        session(TorrentRoute.Direct) { engine ->
            val torrent = engine.open(large.link)
            val file = torrent.files().first()
            val sent = large.contents.getValue(file.path)
            val part = ByteArray(1000)
            torrent.reader(file).use { reader ->
                for (position in (sent.indices step 50_000).shuffled(Random(3))) {
                    val read = reader.read(position.toLong(), part)
                    assertContentEquals(sent.copyOfRange(position, position + read), part.copyOf(read), "at $position")
                }
            }
        }
    }

    // why: a socket tied to 127.0.0.1 reaches a proxy on this machine and none on another
    @Test fun aProxyOnAnotherMachineIsReached(): Unit = runBlocking {
        val here = NetworkInterface.networkInterfaces().flatMap { it.inetAddresses() }.filter { it is Inet4Address && !it.isLoopbackAddress }.findFirst().orElse(null)
        assumeTrue(here != null)
        ServerSocket(0, 50, here).use { proxy ->
            val from = ConcurrentLinkedQueue<InetAddress>()
            thread(isDaemon = true) { val _ = runCatching { while (true) proxy.accept().use { from += it.inetAddress } } }
            session(TorrentRoute.Proxy(here.hostAddress, proxy.localPort)) { engine ->
                engine.open(link)
                while (from.isEmpty()) delay(50)
                delay(1.seconds)
            }
            assertTrue(from.none { it.isLoopbackAddress }, "$from")
        }
    }

    @Test fun aReaderTakesTheLeadBackOnceTheOtherCloses() = Swarm(20_000_000).use { large ->
        session(TorrentRoute.Direct) { engine ->
            large.slowDown(2_000_000)
            val torrent = engine.open(large.link)
            val file = torrent.files().first()
            torrent.reader(file).use { first ->
                first.read(0, ByteArray(1000))
                torrent.reader(file).use { it.read(file.size - 1000, ByteArray(1000)) }
                var position = 1000L
                val part = ByteArray(16_000)
                while (position < 1_000_000) position += first.read(position, part)
                // why: without the lead its pieces come in any order, and nearly all of the file is there before the last of them
                assertTrue(torrent.status.value.downloaded < file.size / 2, "${torrent.status.value}")
            }
        }
    }

    @Test fun aCancelledSwitchOfFilesLeavesTheTorrentUsable() = session(TorrentRoute.Direct) { engine ->
        val torrent = engine.open(link)
        val (one, two) = torrent.files()
        repeat(10) { round ->
            coroutineScope {
                val switching = launch { torrent.download(one, folder.toOkioPath() / "dropped.bin") }
                delay(round * 3L)
                switching.cancel()
            }
        }
        torrent.download(two, folder.toOkioPath() / "two.bin")
        assertContentEquals(contents.getValue(two.path), folder.resolve("two.bin").toFile().readBytes())
    }

    // why: the engine stops a torrent it cannot store, and a reader would wait for ever
    @Test fun aFileThatCannotBeStoredFailsWhoReadsIt() = session(TorrentRoute.Direct) { engine ->
        val torrent = engine.open(link)
        val file = torrent.files().first()
        folder.resolve("data/${torrent.id}/${file.path}/taken").toFile().mkdirs()
        torrent.reader(file).use { reader -> assertFailsWith<TorrentDiskException> { reader.read(0, ByteArray(10)) } }
        // why: once there is room, a retry must not need a restart of the app, not even while the torrent stays open to be shared
        folder.resolve("data/${torrent.id}/${file.path}").toFile().deleteRecursively()
        torrent.download(file, folder.toOkioPath() / "one.bin")
        assertContentEquals(contents.getValue(file.path), folder.resolve("one.bin").toFile().readBytes())
    }

    // why: libtorrent reports a full disk another way than other failures, and stays in that state by itself
    @Test fun aTorrentThatFilledTheDiskGoesOnOnceThereIsRoom() = goesOnAfterAFullDisk(swarm)

    // why: libtorrent does not say that the last few KB of a write found no room, and refuses who sent them as if they had sent them damaged
    @Test fun aSmallFileThatFilledTheDiskGoesOnOnceThereIsRoom() = Swarm(1_000).use(::goesOnAfterAFullDisk)

    // why: what a full disk lost without a word makes the file too short to check a piece that libtorrent takes for written, and it kept that piece at every new try
    @Test fun aTorrentWhosePiecesWereLostUnsaidGoesOnOnceThereIsRoom() = goesOnAfterAFullDisk(swarm, "/dev/null")

    private fun goesOnAfterAFullDisk(swarm: Swarm, disk: String = "/dev/full") {
        val full = Paths.get(disk)
        assumeTrue(Files.exists(full))
        val place = folder.resolve("data/${swarm.id}/${swarm.contents.keys.first()}")
        session(TorrentRoute.Direct, JlibtorrentEngine { if (Files.isSymbolicLink(place)) 0 else it.usableSpace }) { engine ->
            val torrent = engine.open(swarm.link)
            val (one, two) = torrent.files()
            Files.createDirectories(place.parent)
            Files.createSymbolicLink(place, full)
            val target = folder.toOkioPath() / "one.bin"
            assertFailsWith<TorrentDiskException> { torrent.download(one, target) }
            Files.delete(place)
            for (file in listOf(one, two)) {
                torrent.download(file, target)
                assertContentEquals(swarm.contents.getValue(file.path), target.toFile().readBytes())
            }
        }
    }

    @Test fun aLibraryThatDoesNotLoadIsAnEngineThatIsNotThere(): Unit = runBlocking {
        assertFailsWith<TorrentsUnavailableException> { JlibtorrentEngine { throw UnsatisfiedLinkError("no library") }.freeBytes(folder.toOkioPath()) }
    }

    // why: the system's own message would carry the path into a crash report (ADR 0028)
    @Test fun aFailureNeverNamesTheFile() = session(TorrentRoute.Direct) { engine ->
        val torrent = engine.open(link)
        val file = torrent.files().last()
        val taken = folder.resolve("two.bin").toFile().apply { mkdirs() }
        val failure = assertFailsWith<IOException> { torrent.download(file, taken.toOkioPath()) }
        assertFalse("two.bin" in failure.stackTraceToString())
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

    @Test fun whatWasDamagedWhileItWasClosedIsFetchedAgain() = session(TorrentRoute.Direct) { engine ->
        val target = folder.toOkioPath() / "one.bin"
        val before = engine.open(link)
        val file = before.files().first()
        before.download(file, target)
        before.remove(keepData = true)
        Files.newByteChannel(folder.resolve("data/${swarm.id}/${file.path}"), StandardOpenOption.WRITE).use { it.position(1_000_000).write(ByteBuffer.wrap(ByteArray(100))) }
        val torrent = engine.open(link)
        torrent.download(file, target)
        assertContentEquals(contents.getValue(file.path), target.toFile().readBytes())
        while (torrent.status.value.downloaded == 0L) delay(50)
        assertTrue(torrent.status.value.downloaded < file.size / 2)
    }

    // why: large, so the link is wanted while the library still looks through what was kept, which it gave up on at the first file chosen (#2227)
    @Test fun whatWasKeptIsNotFetchedAgainThroughALink() = Swarm(20_000_000, joined = true).use { large ->
        session(TorrentRoute.Direct) { engine ->
            val target = folder.toOkioPath() / "one.bin"
            val (path, bytes) = large.contents.entries.first()
            val one = TorrentFile(path, bytes.size.toLong())
            engine.open(large.file).let { torrent ->
                torrent.files()
                torrent.download(one, target)
                torrent.remove(keepData = true)
            }
            // why: more than once, since how far the library got when the file is chosen varies
            repeat(3) {
                val torrent = engine.open(large.link)
                torrent.files()
                torrent.download(one, target)
                // why: the engine counts what arrived some time later
                delay(2.seconds)
                assertEquals(0, torrent.status.value.downloaded)
                torrent.remove(keepData = true)
            }
        }
    }

    @Test fun aHalfFetchedFileGoesOnFromWhereItWas() = Swarm(20_000_000).use { large ->
        session(TorrentRoute.Direct) { engine ->
            large.slowDown(4_000_000)
            val target = folder.toOkioPath() / "one.bin"
            val before = engine.open(large.link)
            val file = before.files().first()
            coroutineScope {
                val half = CompletableDeferred<Unit>()
                val downloading = launch { before.download(file, target) { if (it > file.size / 2) half.complete(Unit) } }
                half.await()
                downloading.cancelAndJoin()
            }
            before.remove(keepData = true)
            assertFalse(target.toFile().exists())
            large.slowDown(0)
            val torrent = engine.open(large.link)
            torrent.download(file, target)
            assertContentEquals(large.contents.getValue(file.path), target.toFile().readBytes())
            delay(1.seconds)
            assertTrue(torrent.status.value.downloaded < file.size * 6 / 10, "${torrent.status.value}")
        }
    }

    // why: a film would take its room twice while it is shared
    @Test fun aFinishedFileIsOneWithTheDataAndOutlivesIt() = session(TorrentRoute.Direct) { engine ->
        val target = folder.toOkioPath() / "out" / "one.bin"
        val torrent = engine.open(link)
        val file = torrent.files().first()
        torrent.download(file, target)
        assertTrue(Files.isSameFile(target.toNioPath(), folder.resolve("data/${torrent.id}/${file.path}")))
        torrent.remove()
        assertContentEquals(contents.getValue(file.path), target.toFile().readBytes())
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

    // why: the library frees a torrent on a thread of its own, and a question about a freed one is an error there
    @Test fun aTorrentIsTakenUpAgainHoweverSoonTheLibraryLetsGoOfIt() = session(TorrentRoute.Direct) { engine ->
        val torrent = engine.open(swarm.file)
        torrent.download(torrent.files().last(), folder.toOkioPath() / "two.bin")
        repeat(100) { engine.changeRoute(TorrentRoute.Direct) }
        torrent.remove(keepData = true)
        repeat(100) { engine.open(swarm.file).remove(keepData = true) }
    }

    // why: libtorrent keeps what came of a neighbour nobody chose in a file of its own, and wrote it again after the data was deleted
    @Test fun aRemovedTorrentLeavesNothingEvenLater() = Swarm(joined = true).use { joined ->
        session(TorrentRoute.Direct) { engine ->
            repeat(30) {
                val torrent = engine.open(joined.file)
                val one = torrent.files().first()
                // The piece it shares with the next file is here, and the rest of it is not
                torrent.reader(one).use { reader -> reader.read(one.size - 1000, ByteArray(1000)) }
                torrent.remove()
                delay(50)
                assertEquals(emptyList(), folder.resolve("data").toFile().walk().filter { it.isFile }.toList(), "round $it")
            }
        }
    }

    // why: where the system gives no file a second name, as on Android, the finished file is a copy beside the shared data
    @Test fun aFileWithoutRoomForItsCopyIsNotFetched() {
        val engine = JlibtorrentEngine(link = { _, _ -> throw IOException("no links") }) { 4_000_000 }
        session(TorrentRoute.Direct, engine) {
            val torrent = engine.open(link)
            val (one, two) = torrent.files()
            assertFailsWith<TorrentDiskException> { torrent.download(one, folder.toOkioPath() / "out" / "one.bin") }
            delay(1.seconds)
            assertEquals(0, torrent.status.value.downloaded)
            val target = folder.toOkioPath() / "out" / "two.bin"
            torrent.download(two, target)
            assertContentEquals(contents.getValue(two.path), target.toFile().readBytes())
            assertEquals(listOf("two.bin"), folder.resolve("out").toFile().list()?.toList())
        }
    }

    @Test fun aFinishedDownloadThatWasEditedIsNotWrittenOver() = editedDownloadStays(swarm, swarm.link)

    // why: here the first bytes of one file are in the piece with the last bytes of the other
    @Test fun fetchingAFileDoesNotWriteIntoItsEditedNeighbour() = Swarm(joined = true).use { editedDownloadStays(it, it.file) }

    private fun editedDownloadStays(swarm: Swarm, source: TorrentSource) = session(TorrentRoute.Direct) { engine ->
        val before = engine.open(swarm.link)
        val (one, two) = before.files()
        val targets = listOf(one, two).associateWith { folder.toOkioPath() / it.path.substringAfterLast('/') }
        targets.forEach { (file, target) -> before.download(file, target) }
        before.remove(keepData = true)
        val edited = targets.getValue(two).toNioPath()
        Files.newByteChannel(edited, StandardOpenOption.WRITE).use { it.write(ByteBuffer.wrap(ByteArray(100))) }
        val mine = Files.readAllBytes(edited)
        val torrent = engine.open(source)
        val again = folder.toOkioPath() / "again.bin"
        for (file in listOf(one, two)) {
            torrent.download(file, again)
            assertContentEquals(swarm.contents.getValue(file.path), again.toFile().readBytes())
            assertContentEquals(mine, Files.readAllBytes(edited))
        }
    }
}
