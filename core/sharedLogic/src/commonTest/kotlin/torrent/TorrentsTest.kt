package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingUnlessCancelled
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackSocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocksAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRoute
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import okio.ByteString
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.IOException
import okio.Path
import kotlin.random.Random
import kotlin.random.nextULong
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private const val TEN_KB = 10_000

class TorrentsTest {
    private class Bridge : LoopbackSocks {
        private val address = SocksAddress("127.0.0.1", 9, "user", "password")
        val way = address.route()
        var isOpen = false
        var starts = 0

        override suspend fun open(): SocksAddress = address.also {
            if (!isOpen) starts++
            isOpen = true
        }

        override suspend fun close() {
            isOpen = false
        }
    }

    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-torrents-${Random.nextULong()}"
    private val link = TorrentSource.Link("a")
    private val other = TorrentSource.Link("b")
    private val video = TorrentFile("video.mkv", TEN_KB.toLong())
    private val engine = FakeTorrentEngine(
        listOf(
            FakeTorrentContent("aa", setOf(link), mapOf(video.path to ByteArray(TEN_KB) { it.toByte() })),
            FakeTorrentContent("bb", setOf(other), mapOf("b.mkv" to ByteArray(1))),
        ),
    )
    private val graph = testGraph()
    private val prefs = graph.prefs
    private val network = AppNetwork { FakeNetworkEngine() }
    private val device = DeviceState()
    private val bridge = Bridge()

    private fun torrents(engine: TorrentEngine? = this.engine, files: FileSystem = systemFileSystem(), kept: suspend () -> Set<String> = { emptySet() }) = Torrents(prefs, network, device, graph.scope, folder, files, engine, bridge, kept)

    @AfterTest fun clean() = systemFileSystem().deleteRecursively(folder)

    private fun test(on: Boolean = true, block: suspend CoroutineScope.() -> Unit): Unit = runBlocking {
        prefs.set(TorrentsOnPref, on)
        withTimeout(30.seconds) { block() }
    }

    private suspend fun eventually(what: String, check: () -> Boolean) = runCatchingUnlessCancelled { withTimeout(10.seconds) { while (!check()) delay(5) } }
        .getOrElse { throw AssertionError("never: $what", it) }

    @Test fun offMeansNothingRuns() = test(on = false) {
        assertFailsWith<TorrentsOffException> { torrents().open(link) }
        assertEquals(0, engine.starts)
        assertFalse(TorrentsOnPref.default)
    }

    @Test fun aBuildWithNoEngineSaysSo() = test {
        assertFalse(torrents(null).available)
        assertFailsWith<TorrentsUnavailableException> { torrents(null).open(link) }
        assertFailsWith<TorrentsUnavailableException> { torrents(null).details(TorrentSource.File(ByteString.EMPTY)) }
    }

    @Test fun theFirstTorrentStartsTheEngineAndTheLastOneStopsIt() = test {
        val torrents = torrents()
        assertTrue(torrents.available)
        val first = torrents.open(link)
        val second = torrents.open(other)
        assertEquals(1, engine.starts)
        first.close()
        assertEquals(listOf("bb"), engine.openIds)
        second.close()
        assertFalse(engine.isRunning)
        torrents.open(link).close()
        assertEquals(2, engine.starts)
    }

    @Test fun twoHoldersShareATorrentAndClosingTwiceCountsOnce() = test {
        val torrents = torrents()
        val player = torrents.open(link)
        val download = torrents.open(link)
        player.close()
        player.close()
        assertEquals(listOf("aa"), engine.openIds)
        download.close()
        assertFalse(engine.isRunning)
    }

    @Test fun aLinkThatFailsLeavesNothingRunning() = test {
        val torrents = torrents()
        assertFailsWith<IOException> { torrents.open(TorrentSource.Link("nothing")) }
        assertFalse(engine.isRunning)
        val open = torrents.open(link)
        assertFailsWith<IOException> { torrents.open(TorrentSource.Link("nothing")) }
        assertTrue(engine.isRunning)
        open.close()
    }

    @Test fun anEngineThatDoesNotStartLeavesNothingAndCanBeTriedAgain() = test {
        engine.failure = IOException("no port")
        val torrents = torrents()
        assertFailsWith<IOException> { torrents.open(link) }
        torrents.open(link).close()
    }

    @Test fun whatACrashLeftBehindIsDeletedBeforeTheNextStart() = test {
        val left = folder / "aa" / "left.bin"
        systemFileSystem().createDirectories(folder / "aa")
        systemFileSystem().write(left) { writeUtf8("x") }
        val open = torrents().open(link)
        assertFalse(systemFileSystem().exists(left))
        open.close()
        assertFalse(systemFileSystem().exists(folder))
    }

    @Test fun turningTorrentsOffEndsTheOpenOnes() = test {
        engine.arrived.value = 0
        val torrents = torrents()
        val open = torrents.open(link)
        val reading = async { runCatchingExceptions { open.reader(video).read(0, ByteArray(1)) } }
        yield()
        prefs.set(TorrentsOnPref, false)
        assertTrue(reading.await().exceptionOrNull() is IOException)
        eventually("stopped") { !engine.isRunning }
        prefs.set(TorrentsOnPref, true)
        val again = torrents.open(link)
        // why: the lease of the run that ended must not close what a later run opened
        open.close()
        assertEquals(listOf("aa"), engine.openIds)
        again.close()
    }

    @Test fun theFirstConnectionAlreadyTakesTheRoute() = test {
        network.apply(NetworkSettings(tunnel = TunnelRoute(4000, "tyba", "secret")))
        torrents().open(link).close()
        assertEquals(listOf<TorrentRoute>(TorrentRoute.Proxy("127.0.0.1", 4000, "tyba", "secret", carriesUdp = true)), engine.routes)
    }

    @Test fun aChangeOfRouteWhilePlayingKeepsTheTorrentOpen() = test {
        val open = torrents().open(link)
        val reader = open.reader(video)
        network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        eventually("blocked") { engine.routes.last() == TorrentRoute.Blocked }
        val read = async { ByteArray(TEN_KB).also { reader.read(0, it) } }
        yield()
        assertFalse(read.isCompleted)
        network.apply(NetworkSettings(tunnel = TunnelRoute(4001)))
        assertContentEquals(ByteArray(TEN_KB) { it.toByte() }, read.await())
        assertEquals(TorrentRoute.Proxy("127.0.0.1", 4001, carriesUdp = true), engine.routes.last())
        open.close()
    }

    @Test fun leavingWifiBlocksUntilItIsBackOrMobileDataIsAllowed() = test {
        val open = torrents().open(link)
        device.metered.value = true
        eventually("blocked") { engine.routes.last() == TorrentRoute.Blocked }
        prefs.set(TorrentsWifiOnlyPref, false)
        eventually("allowed") { engine.routes.last() == TorrentRoute.Direct }
        open.close()
    }

    @Test fun anHttpProxyGoesThroughTheBridgeOnlyWhileItIsNeeded() = test {
        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "proxy.test", 8080)))
        val open = torrents().open(link)
        assertEquals(listOf<TorrentRoute>(bridge.way), engine.routes)
        assertTrue(bridge.isOpen)
        network.apply(NetworkSettings())
        eventually("closed") { !bridge.isOpen }
        assertEquals(TorrentRoute.Direct, engine.routes.last())
        network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, "proxy.test", 8080)))
        eventually("open") { bridge.isOpen }
        open.close()
        assertFalse(bridge.isOpen)
    }

    // why: what the bridge already dialed would stay on the old proxy or resolver (ADR 0009)
    @Test fun anotherProxyOrResolverClosesWhatTheBridgeCarries() = test {
        network.apply(NetworkSettings(doh = DohProvider.CLOUDFLARE))
        val open = torrents().open(link)
        for ((count, next) in listOf("one.test", "two.test").withIndex()) {
            network.apply(NetworkSettings(ProxySetting(ProxyType.HTTP, next, 8080), DohProvider.CLOUDFLARE))
            eventually("opened again for $next") { bridge.starts == count + 2 }
            eventually("back on the bridge") { engine.routes.takeLast(2) == listOf(TorrentRoute.Blocked, bridge.way) }
        }
        open.close()
    }

    @Test fun aCallerCancelledWhileATorrentOpensLeavesNothingBehind() = test {
        val reached = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val slow = object : TorrentEngine by engine {
            override suspend fun open(source: TorrentSource) = engine.open(source).also {
                if (source == other) {
                    reached.complete(Unit)
                    gate.await()
                }
            }
        }
        val torrents = torrents(slow)
        val open = torrents.open(link)
        val cancelled = launch { torrents.open(other) }
        reached.await()
        cancelled.cancel()
        gate.complete(Unit)
        cancelled.join()
        assertEquals(listOf("aa"), engine.openIds)
        open.close()
        assertFalse(engine.isRunning)
    }

    // why: Windows refuses to delete a file that a reader still has open
    @Test fun aFileThatCannotBeDeletedStopsNothing() = test {
        val stuck = object : ForwardingFileSystem(systemFileSystem()) {
            override fun delete(path: Path, mustExist: Boolean) = if (path.name == "stuck") throw IOException("$path") else super.delete(path, mustExist)
        }
        val torrents = torrents(files = stuck)
        val open = torrents.open(link)
        systemFileSystem().createDirectories(folder / "aa")
        systemFileSystem().write(folder / "aa" / "stuck") { writeUtf8("x") }
        prefs.set(TorrentsOnPref, false)
        eventually("stopped") { !engine.isRunning }
        prefs.set(TorrentsOnPref, true)
        torrents.open(other).close()
        assertFalse(engine.isRunning)
        open.close()
    }

    @Test fun onlyTheDataOfAnUnfinishedDownloadOutlivesItsTorrent() = test {
        val kept = mutableSetOf("aa/part")
        val torrents = torrents(kept = { kept })
        val (one, two) = listOf(link, other).map { torrents.open(it) }
        for (id in listOf("aa", "bb")) systemFileSystem().write(folder / id / "part") { writeUtf8("x") }
        two.close()
        one.close()
        fun left() = systemFileSystem().listOrNull(folder).orEmpty().map { it.name }
        assertEquals(listOf("aa"), left())
        // Watched beside the download before a crash
        systemFileSystem().write(folder / "aa" / "watched") { writeUtf8("x") }
        torrents.tidy()
        assertEquals(listOf("part"), systemFileSystem().list(folder / "aa").map { it.name })
        val again = torrents.open(other)
        kept.clear()
        torrents.tidy()
        assertEquals(listOf("bb"), left())
        again.close()
        assertEquals(emptyList(), left())
    }

    @Test fun aFileGoesWithTheLastOneThatHoldsIt() = test {
        val torrents = torrents(kept = { setOf("aa/wanted") })
        val (one, two) = List(2) { torrents.open(link) }
        val data = folder / "aa" / video.path
        one.download(video, folder / "one")
        two.reader(video).use { it.read(0, ByteArray(1)) }
        one.letGo(setOf(video.path))
        assertTrue(systemFileSystem().exists(data))
        two.close()
        assertFalse(systemFileSystem().exists(data))
        assertEquals(listOf("aa"), engine.openIds)
        one.close()
    }

    @Test fun nothingEndsTheSharingWhileItsSizeIsNotKnown() = test {
        val open = torrents().open(link)
        val size = MutableStateFlow<Long?>(null)
        val sharing = launch { open.share(size) }
        engine.report("aa", TorrentStatus(uploaded = video.size * 9))
        yield()
        assertTrue(sharing.isActive)
        size.value = video.size
        sharing.join()
        open.close()
    }

    @Test fun sharingFailsOnceTheTorrentIsGone() = test {
        val torrents = torrents()
        val open = torrents.open(link)
        val kept = torrents.open(link)
        val closed = async { runCatchingExceptions { open.share(flowOf(video.size)) } }
        val ended = async { runCatchingExceptions { kept.share(flowOf(video.size)) } }
        yield()
        open.close()
        assertTrue(closed.await().exceptionOrNull() is IOException)
        assertFalse(ended.isCompleted)
        prefs.set(TorrentsOnPref, false)
        assertTrue(ended.await().exceptionOrNull() is IOException)
    }

    @Test fun anEngineThatCannotChangeItsRouteStops() = test {
        torrents().open(link)
        engine.failure = IOException("no")
        network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        eventually("stopped") { !engine.isRunning }
    }

    @Test fun accessFollowsTheNetworkWithNoTorrentOpen() = test {
        torrents().access.test {
            assertEquals(TorrentAccess.OPEN, awaitItem())
            prefs.set(TorrentsRoutedOnlyPref, true)
            assertEquals(TorrentAccess.NEEDS_ROUTE, awaitItem())
            network.apply(NetworkSettings(tunnel = TunnelRoute(4000)))
            assertEquals(TorrentAccess.THROUGH_TUNNEL, awaitItem())
        }
        assertEquals(0, engine.starts)
    }

    @Test fun aFileLargerThanTheSpaceDoesNotStart() = test {
        prefs.set(TorrentSpacePref, video.size - 1)
        val open = torrents().open(link)
        val failure = assertFailsWith<TorrentSpaceException> { open.reader(video) }
        assertEquals(video.size to video.size - 1, failure.size to failure.allowed)
        prefs.set(TorrentSpacePref, video.size)
        open.reader(video).close()
        open.close()
    }

    @Test fun sharingEndsAtTheRatioAndFollowsItsChange() = test {
        val open = torrents().open(link)
        open.download(video, folder / "out.mkv")
        val sharing = launch { open.share(flowOf(video.size)) }
        engine.report("aa", TorrentStatus(uploaded = video.size - 1))
        yield()
        assertTrue(engine.shares("aa"))
        prefs.set(TorrentRatioPref, 2.0)
        engine.report("aa", TorrentStatus(uploaded = video.size * 2 - 1))
        yield()
        assertTrue(engine.shares("aa"))
        prefs.set(TorrentRatioPref, 0.5)
        sharing.join()
        assertFalse(engine.shares("aa"))
        open.close()
    }

    @Test fun aStoredRatioOrSpaceThatMakesNoSenseReadsAsTheDefault() {
        for (text in listOf("-1", "NaN", "Infinity", "x")) assertEquals(null, TorrentRatioPref.decode(text))
        assertEquals(0.0, TorrentRatioPref.decode("0"))
        for (text in listOf("0", "-5", "x")) assertEquals(null, TorrentSpacePref.decode(text))
    }
}
