package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WATCH_PORT
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Device sync and watch together reach the network only through the [SyncSockets] the platform module binds (ADR 0002). */
class SyncSocketsTest {
    @Test fun deviceSyncListensAndProbesThroughTheGraphsSockets() = runBlocking {
        val sockets = FakeSyncSockets()
        val graph = testGraph(syncSockets = sockets)
        val sync = graph.deviceSync
        try {
            withTimeout(10_000) {
                sync.start()
                assertEquals(SYNC_PORT, sync.boundPort.first { it != null })
                assertEquals(listOf(SYNC_PORT), sockets.listened)
                assertEquals(Reach.NO_ROUTE, sync.probe("192.0.2.1:$SYNC_PORT").reach)
                assertEquals(listOf("192.0.2.1:$SYNC_PORT"), sockets.probed)
                val me = sync.identity().id
                assertTrue(sockets.identities.isNotEmpty() && sockets.identities.all { it == me }, "presented ${sockets.identities}, not $me")
            }
        } finally {
            sync.stop()
            graph.stop()
            graph.db.close()
        }
    }

    @Test fun aWatchHostListensThroughTheGraphsSockets() = runBlocking {
        val sockets = FakeSyncSockets()
        val graph = testGraph(syncSockets = sockets)
        val watch = graph.watchTogether
        try {
            withTimeout(10_000) {
                val host = watch.host()
                assertEquals(listOf(WATCH_PORT), sockets.listened)
                assertEquals(WATCH_PORT, host.port.value)
            }
        } finally {
            watch.end()
            graph.stop()
            graph.db.close()
        }
    }
}
