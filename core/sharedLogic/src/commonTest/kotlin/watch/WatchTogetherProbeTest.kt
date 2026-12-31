package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.testing.platformSyncSockets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchTogetherProbeTest {
    @Test
    fun theSessionProbesQueuedAndSuggestedItemsAutomatically() = runBlocking {
        val probed = MutableStateFlow<List<String>>(emptyList())
        val probe = object : WatchProbe {
            override suspend fun probe(item: ItemRow): LoadFailure? {
                probed.update { it + item.itemId }
                return LoadFailure.NOT_FOUND
            }
        }
        val watch = WatchTogether("Host", { 1_000L }, platformSyncSockets(), probe = probe)
        watch.host()
        try {
            val session = checkNotNull(watch.session.value)
            val queued = WireItem("s", "queued", ContentType.VIDEO, "Queued", "https://example.org/q")
            session.command(Command.AddToQueue(queued))
            withTimeout(5_000) {
                session.state.first { it?.queue?.singleOrNull()?.availability?.get(session.selfId) == LoadFailure.NOT_FOUND }
            }
            assertEquals(listOf("queued"), probed.value)

            val suggested = WireItem("s", "suggested", ContentType.COMIC, "Suggested", "https://example.org/s")
            session.command(Command.SuggestToQueue(suggested))
            val state = withTimeout(5_000) {
                session.state.first { it?.suggestions?.singleOrNull()?.availability?.get(session.selfId) == LoadFailure.NOT_FOUND }
            }
            assertEquals(LoadFailure.NOT_FOUND, state?.suggestions?.singleOrNull()?.availability?.get(session.selfId))
            assertEquals(listOf("queued", "suggested"), probed.value)
        } finally {
            watch.end()
        }
    }

    @Test
    fun closeCancelsTheInternalScopeAndItsProbeCollector() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val probe = object : WatchProbe {
            override suspend fun probe(item: ItemRow): LoadFailure? {
                entered.complete(Unit)
                try {
                    awaitCancellation()
                } finally {
                    cancelled.complete(Unit)
                }
            }
        }
        val watch = WatchTogether("Host", { 1_000L }, platformSyncSockets(), probe = probe)
        watch.host()
        try {
            val session = checkNotNull(watch.session.value)
            session.command(Command.AddToQueue(WireItem("s", "queued", ContentType.VIDEO, "Queued", "https://example.org/q")))
            withTimeout(5_000) { entered.await() }
            watch.close()
            withTimeout(5_000) { cancelled.await() }
        } finally {
            withContext(NonCancellable) { watch.end() }
        }
    }

    @Test
    fun closeEndsAnActiveHostSessionWithoutCallingEnd() = runBlocking {
        val watch = WatchTogether("Host", { 1_000L }, platformSyncSockets())
        val host = watch.host()
        val port = assertNotNull(host.port.value)
        assertTrue(port > 0)
        watch.close()
        assertNull(watch.active.value)
        assertNull(host.port.value)
    }
}
