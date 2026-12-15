package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FlushRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WriteBatch
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val SRC = "src"

class WriteBatchTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private data class Row(val sub: SubKey?, val n: Int)

    private class Rig(lib: TestGraph, size: Int = 3) {
        val time = TestTimeSource()
        val written = ArrayList<List<Row>>()
        var failNext = false
        val batch = WriteBatch<Row>(lib.db, FlushRule(size = size, every = 1.seconds, time = time), subscriptionOf = { it.sub }) { rows ->
            if (failNext) {
                failNext = false
                throw IllegalStateException("down")
            }
            written += rows
        }
    }

    private suspend fun rig(vararg subs: String): Rig {
        val lib = testGraph()
        for (s in subs) lib.db.subscriptions().upsert(Subscription(SRC, s, s.uppercase()))
        return Rig(lib)
    }

    private fun row(n: Int, sub: String? = null) = Row(sub?.let { SubKey(SRC, it) }, n)

    @Test fun dueAtTheSize() = runBlocking<Unit> {
        val r = rig()
        r.batch.add(row(1))
        r.batch.add(row(2))
        assertEquals(0, r.written.size)
        r.batch.add(row(3))
        assertEquals(listOf(listOf(row(1), row(2), row(3))), r.written)
        r.batch.add(row(4))
        assertEquals(1, r.written.size)
    }

    @Test fun dueAfterTheTimeWithSomethingBuffered() = runBlocking<Unit> {
        val r = rig()
        r.batch.add(row(1))
        r.time += 999.milliseconds
        r.batch.add(row(2))
        assertEquals(0, r.written.size)
        r.time += 1.milliseconds
        r.batch.add(row(3))
        assertEquals(1, r.written.size)
        assertEquals(3, r.written[0].size)
        r.time += 5.seconds
        r.batch.flush()
        assertEquals(1, r.written.size)
    }

    @Test fun flushWritesWhatIsBuffered() = runBlocking<Unit> {
        val r = rig()
        r.batch.add(row(1))
        r.batch.add(row(2))
        r.batch.flush()
        assertEquals(listOf(listOf(row(1), row(2))), r.written)
        r.batch.flush()
        assertEquals(1, r.written.size)
    }

    @Test fun aFailedBatchIsDroppedNotRetried() = runBlocking<Unit> {
        val r = rig()
        r.failNext = true
        r.batch.add(row(1))
        r.batch.add(row(2))
        assertFailsWith<IllegalStateException> { r.batch.flush() }
        r.batch.add(row(3))
        r.batch.flush()
        assertEquals(listOf(listOf(row(3))), r.written)
    }

    @Test fun theTimerRestartsAfterAFailedWriteToo() = runBlocking<Unit> {
        val r = rig()
        r.failNext = true
        r.batch.add(row(1))
        assertFailsWith<IllegalStateException> { r.batch.flush() }
        r.time += 500.milliseconds
        r.batch.add(row(2))
        assertEquals(0, r.written.size)
    }

    @Test fun rowsOfRemovedSubscriptionsAreDropped() = runBlocking<Unit> {
        val lib = testGraph()
        lib.db.subscriptions().upsert(Subscription(SRC, "a", "A"))
        lib.db.subscriptions().upsert(Subscription(SRC, "b", "B"))
        val r = Rig(lib, size = 10)
        r.batch.add(row(1, "a"))
        r.batch.add(row(2, "b"))
        r.batch.add(row(3))
        lib.db.subscriptions().delete(SRC, "b")
        r.batch.flush()
        assertEquals(listOf(listOf(row(1, "a"), row(3))), r.written)
    }

    @Test fun lastPendingReadsTheNewestBufferedRow() = runBlocking<Unit> {
        val r = rig("a")
        r.batch.add(row(1, "a"))
        r.batch.add(row(2, "a"))
        assertEquals(2, r.batch.lastPending { it.sub?.creatorId == "a" }?.n)
        r.batch.flush()
        assertNull(r.batch.lastPending { it.sub?.creatorId == "a" })
    }

    @Test fun concurrentAddsAreAllWritten() = runBlocking<Unit> {
        val lib = testGraph()
        val written = java.util.Collections.synchronizedList(ArrayList<Int>())
        val batch = WriteBatch<Int>(lib.db, subscriptionOf = { null }) { rows -> written += rows }
        (1..100).map { n -> launch(threads.dispatcher) { batch.add(n) } }.joinAll()
        batch.flush()
        assertEquals((1..100).toList(), written.sorted())
    }
}
