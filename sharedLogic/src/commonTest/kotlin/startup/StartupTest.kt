package io.gitlab.marcosfariasdev.tyba.sharedlogic.startup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupInterval
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MemoryBackupFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsageRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OfficialRepoRemovedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRunPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.decomposeNfd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingSeededPref
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlin.concurrent.atomics.AtomicLong
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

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
        val l = testGraph()
        l.db.subscriptions().insertIgnore(
            listOf(
                Subscription("youtube", "a", "A", category = "Gaming"),
                Subscription(RSS_SOURCE, "https://h/bad", "Bad"),
            ),
        )
        val edited = l.db.groups().insert(Group(name = "Mine", position = 0, autoCategory = "Gaming"))
        l.startup.start(scope, backupFolder = MemoryBackupFolder())
        val notices = withTimeout(10_000) { l.startup.notices.take(3).toList() }
        assertEquals(listOf(StartupNotice.CategoriesSplit, StartupNotice.RefreshFailed(1), StartupNotice.NoExtension(1)), notices)
        assertEquals(null, l.db.groups().get(edited)!!.autoCategory)
    }

    @Test fun storedFeedTextsAreComposedAtStartWithoutANewChangeForPeers() = startupTest { scope ->
        val l = testGraph()
        SyncStore(l.db).start("a")
        l.db.subscriptions().insertIgnore(listOf(Subscription("yt", "c", "C")))
        val entry = EntryRef("s", decomposeNfd("Época"), number = 12.0)
        l.db.feed().upsertAll(
            listOf(
                FeedItem("yt", "old", "c", decomposeNfd("Vovó"), ContentType.VIDEO, decomposeNfd("Ação"), "u", entry = entry),
                FeedItem("yt", "plain", "c", "C", ContentType.VIDEO, "Plain", "u"),
            ),
        )
        val before = SyncStore(l.db).after(0, "b").filter { it.table == "feed_items" }

        l.startup.start(scope, backupFolder = MemoryBackupFolder())
        val stored = withTimeout(10_000) { l.db.feed().observe().first { rows -> rows.any { it.title == "Ação" } } }.first { it.itemId == "old" }

        assertEquals("Vovó", stored.creatorName)
        assertEquals(entry.copy(seriesTitle = "Época"), stored.entry)
        val after = SyncStore(l.db).after(0, "b").filter { it.table == "feed_items" }
        assertEquals(before.map { it.copy(row = null) }, after.map { it.copy(row = null) })
        assertTrue(after.any { "Ação" in it.row.orEmpty() }, "the log holds the row as it is stored")
    }

    @Test fun theOfficialRepoIsPreAddedAtStart() = startupTest { scope ->
        val l = testGraph()
        l.startup.start(scope, backupFolder = MemoryBackupFolder())
        val repos = withTimeout(10_000) { l.db.extensions().observeRepos().first { it.isNotEmpty() } }
        assertEquals(listOf(OFFICIAL_REPO_URL), repos.map { it.url })
    }

    @Test fun theUsageOfExtensionsIsCountedFromTheFirstStart() = startupTest { scope ->
        val l = testGraph()
        l.startup.start(scope, backupFolder = MemoryBackupFolder())
        val usage = withTimeout(10_000) { l.get<ExtensionUsageRepository>().usage("e").first { it.sinceMillis != null } }
        assertEquals(l.clock(), usage.sinceMillis)
    }

    @Test fun aRemovedOfficialRepoIsNotAddedAtStart() = startupTest { scope ->
        val l = testGraph()
        l.prefs.set(OfficialRepoRemovedPref, true)
        l.startup.start(scope, backupFolder = MemoryBackupFolder())
        // the seed is the first step of the start-up job: once the tracking seed after it has run, the official seed has run too
        withTimeout(10_000) { l.prefs.pref(TrackingSeededPref).first { it } }
        assertEquals(emptyList(), l.db.extensions().listRepos())
    }

    @Test fun aNewLibraryIsDueTheIntroductionUntilItIsSeen() = startupTest { scope ->
        val db = testDatabase()
        val first = testGraph(db = db)
        first.startup.start(scope, backupFolder = MemoryBackupFolder())
        withTimeout(10_000) { first.prefs.pref(TrackingSeededPref).first { it } }
        assertEquals(FirstRun.DUE, first.prefs.prefValue(FirstRunPref))

        // why: the app was closed in the middle of it, and the first start has left its marks since
        val second = testGraph(db = db)
        second.prefs.set(TrackingSeededPref, false)
        second.startup.start(scope, backupFolder = MemoryBackupFolder())
        withTimeout(10_000) { second.prefs.pref(TrackingSeededPref).first { it } }
        assertEquals(FirstRun.DUE, second.prefs.prefValue(FirstRunPref))
    }

    @Test fun aLibraryFromAnEarlierVersionSkipsTheIntroduction() = startupTest { scope ->
        val l = testGraph()
        l.extensions.seedOfficialRepo()
        l.startup.start(scope, backupFolder = MemoryBackupFolder())
        assertEquals(FirstRun.SEEN, withTimeout(10_000) { l.prefs.pref(FirstRunPref).first { it != FirstRun.UNDECIDED } })
    }

    @Test fun aRefreshReportedFromAScreenOutlivesTheScreen() = startupTest { screen ->
        val gate = CompletableDeferred<Unit>()
        val l = testGraph(
            http = HttpClient(
                MockEngine {
                    gate.await()
                    respond("", HttpStatusCode.NotFound)
                },
            ) { expectSuccess = true },
        )
        l.db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "https://h/bad", "Bad")))
        val round = l.startup.refreshAndReport(RefreshMode.ALL)
        withTimeout(10_000) { l.feed.updates.first { it.running } }
        screen.cancel()
        gate.complete(Unit)
        withTimeout(10_000) { round.join() }
        assertEquals(StartupNotice.RefreshFailed(1), withTimeout(10_000) { l.startup.notices.first() })
        assertTrue(!l.feed.updates.value.running)
        assertEquals(1_000_000L, l.db.subscriptions().list().single().lastRefreshMillis)
    }

    @Test fun aSkippedStartUpNeverRuns() = runTest {
        val l = testGraph()
        l.prefs.set(AutoBackupFolderPref, "f")
        val written = mutableListOf<String>()
        l.startup.skip()
        l.startup.start(backgroundScope, backupFolder = RecordingFolder(written))
        runCurrent()
        assertTrue(written.isEmpty())
        assertEquals(emptyList(), l.db.extensions().listRepos())
        assertEquals(FirstRun.UNDECIDED, l.prefs.prefValue(FirstRunPref))
    }

    @Test fun anAutoBackupThatIsDueIsWrittenAtStart() = startupTest { scope ->
        val l = testGraph()
        l.prefs.set(AutoBackupFolderPref, "f")
        val file = CompletableDeferred<ByteArray>()
        val folder = object : AutoBackupFolder {
            override suspend fun write(name: String, bytes: ByteArray) {
                file.complete(bytes)
            }
            override suspend fun list(): List<String> = emptyList()
            override suspend fun delete(name: String) {}
        }
        l.startup.start(scope, backupFolder = folder)
        l.backup.previewRestore(withTimeout(10_000) { file.await() })
    }

    // why: an export leaves the caller for the default dispatcher, so a test of virtual time runs that one on it too
    @Test fun startsOncePerLibrary() = runTest {
        val now = AtomicLong(0)
        val l = testGraph(clock = { now.addAndFetch(AutoBackupInterval.HOURS_24.millis) }, defaultDispatcher = StandardTestDispatcher(testScheduler))
        l.prefs.set(AutoBackupFolderPref, "f")
        val written = mutableListOf<String>()
        val folder = RecordingFolder(written)
        l.startup.start(backgroundScope, backupFolder = folder)
        l.startup.start(backgroundScope, backupFolder = folder)
        runCurrent()
        assertEquals(1, written.size)
        advanceTimeBy(30.minutes)
        assertEquals(1, written.size)
    }

    @Test fun autoBackupWaitsForAFolder() = runTest {
        val l = testGraph(defaultDispatcher = StandardTestDispatcher(testScheduler))
        val written = mutableListOf<String>()
        l.startup.start(backgroundScope, 20.milliseconds, RecordingFolder(written))
        runCurrent()
        advanceTimeBy(300)
        assertTrue(written.isEmpty())
        l.prefs.set(AutoBackupFolderPref, "f")
        advanceTimeBy(20)
        runCurrent()
        assertEquals(1, written.size)
    }
}
