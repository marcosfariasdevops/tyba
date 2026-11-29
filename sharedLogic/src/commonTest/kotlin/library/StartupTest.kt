package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

private class RecordingFolder(val written: MutableList<String>) : AutoBackupFolder {
    override suspend fun write(name: String, bytes: ByteArray) {
        written += name
    }
    override suspend fun list(): List<String> = emptyList()
    override suspend fun delete(name: String) {}
}

class StartupTest {
    private val threads = TestThreads()

    @AfterTest
    fun closeThreads() = threads.close()

    private fun startupTest(block: suspend (CoroutineScope) -> Unit) = runBlocking {
        val job = Job()
        try {
            block(CoroutineScope(threads.dispatcher + job))
        } finally {
            job.cancel()
        }
    }

    @Test fun migrationRunsBeforeTheFirstRefreshAndItsNotices() = startupTest { scope ->
        val l = testLibrary()
        l.db.subscriptions().insertIgnore(
            listOf(
                Subscription("youtube", "a", "A", category = "Gaming"),
                Subscription(RSS_SOURCE, "https://h/bad", "Bad"),
            ),
        )
        val edited = l.db.groups().insert(Group(name = "Mine", position = 0, autoCategory = "Gaming"))
        l.start(scope, backupFolder = MemoryBackupFolder())
        val notices = withTimeout(10_000) { l.startupNotices.take(3).toList() }
        assertEquals(listOf(StartupNotice.CategoriesSplit, StartupNotice.RefreshFailed(1), StartupNotice.NoExtension(1)), notices)
        assertEquals(null, l.db.groups().get(edited)!!.autoCategory)
    }

    @Test fun aRefreshReportedFromAScreenOutlivesTheScreen() = startupTest { screen ->
        val gate = CompletableDeferred<Unit>()
        val l = testLibrary(
            http = HttpClient(
                MockEngine {
                    gate.await()
                    respond("", HttpStatusCode.NotFound)
                },
            ) { expectSuccess = true },
        )
        l.db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "https://h/bad", "Bad")))
        val round = l.refreshAndReport(RefreshMode.ALL)
        withTimeout(10_000) { l.updates.first { it.running } }
        screen.cancel()
        gate.complete(Unit)
        withTimeout(10_000) { round.join() }
        assertEquals(StartupNotice.RefreshFailed(1), withTimeout(10_000) { l.startupNotices.first() })
        assertTrue(!l.updates.value.running)
        assertEquals(1_000_000L, l.db.subscriptions().list().single().lastRefreshMillis)
    }

    @Test fun startsOncePerLibrary() = startupTest { scope ->
        val now = AtomicLong(0)
        val l = testLibrary(clock = { now.addAndGet(AutoBackupInterval.HOURS_24.millis) })
        l.set(AutoBackupFolderPref, "f")
        val written = CopyOnWriteArrayList<String>()
        val folder = RecordingFolder(written)
        l.start(scope, backupFolder = folder)
        l.start(scope, backupFolder = folder)
        withTimeout(10_000) { while (written.isEmpty()) delay(10) }
        delay(300)
        assertEquals(1, written.size)
    }

    @Test fun autoBackupWaitsForAFolder() = startupTest { scope ->
        val l = testLibrary()
        val written = CopyOnWriteArrayList<String>()
        l.start(scope, 20.milliseconds, RecordingFolder(written))
        delay(300)
        assertTrue(written.isEmpty())
        l.set(AutoBackupFolderPref, "f")
        withTimeout(10_000) { while (written.isEmpty()) delay(10) }
    }
}
