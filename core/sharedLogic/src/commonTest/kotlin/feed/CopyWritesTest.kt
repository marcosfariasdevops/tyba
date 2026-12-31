package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals

private const val NOW = 1_800_000_000_000L
private const val HOUR = 3_600_000L

// why: a dispatcher of its own, since Room does not dispatch to the one the caller already runs on
private class Queued(private val thread: CoroutineDispatcher) : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) = thread.dispatch(context, block)
}

/** Two refreshes that end at once, as the members of a media link do, still tell of one upload once (docs/library.md). */
class CopyWritesTest {
    private val yt = Subscription("youtube", "UCa", "Alice", lastRefreshMillis = NOW - HOUR)
    private val pt = Subscription("peertube", "alice@pt", "Alice", lastRefreshMillis = NOW - HOUR)

    private fun copy(sub: Subscription, id: String) = FeedItem(sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, "Rockets explained", "https://x/$id", durationSeconds = 600, publishedAtMillis = NOW - HOUR, fetchedAtMillis = NOW)

    @Test fun copiesWrittenAtOnceAreAnnouncedOnce() = runBlocking {
        // why: every query queues on this test's one thread, so the two writes take turns at each of them
        val db = testDatabase(Queued(currentCoroutineContext()[ContinuationInterceptor] as CoroutineDispatcher))
        val lib = testGraph(db = db, clock = { NOW })
        lib.db.subscriptions().insertIgnore(listOf(yt, pt))
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.prefs.set(NewUploadsPref, true)
        val announced = mutableListOf<String>()
        lib.device.onNewUploads = { groups -> announced += groups.flatMap { it.entries }.map { it.itemId } }
        val writes = listOf(yt to copy(yt, "y1"), pt to copy(pt, "p1")).map { (sub, item) ->
            RefreshWrites(lib.get<Refresh>()).also { it.add(sub, listOf(item), null) }
        }

        writes.map { async { it.flush() } }.awaitAll()

        assertEquals(1, announced.size, announced.toString())
        assertEquals(2, lib.db.feed().list().size)
    }
}
