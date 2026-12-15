package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BackupRole
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlightColor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.CustomVolume
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalIdOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupTables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEFAULT_BACKUP_SECTIONS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.backupSectionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.decode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.encodeBackup
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val REPO_KEY = kotlin.io.encoding.Base64.encode(ByteArray(32) { it.toByte() })

/** Fills every table a backup carries but the extensions and the secrets, with rows whose keys hold [tag], so two tags never collide. */
internal suspend fun TestGraph.seedEveryTable(tag: String) {
    val a = Subscription("rss", "c1$tag", "Sub1$tag", addedAtMillis = 1)
    val b = Subscription("youtube", "c2$tag", "Sub2$tag", addedAtMillis = 2)
    db.subscriptions().insertIgnore(listOf(a, b))
    val g = db.groups().insert(Group(name = "G$tag", position = 1))
    db.groups().addMembers(listOf(GroupMember(g, a.source, a.creatorId)))
    db.groups().addBans(listOf(GroupBan(g, b.source, b.creatorId)))
    mediaLinkRepository.renameMediaLink(mediaLinkRepository.newMediaLink(a.asMember(), b.asMember()), "L$tag")
    db.externalIds().putAll(listOf(ExternalId("rss:c1$tag", "anilist", "1", ExternalIdOrigin.USER, true, 9)))
    db.tracked().insertAll(listOf(TrackedWork("rss", "s$tag", ContentType.COMIC, "T$tag", addedAtMillis = 1, updatedAtMillis = 5)))
    db.customVolumes().upsertAll(listOf(CustomVolume("rss", "s$tag", "v$tag", "V$tag", 0, updatedAtMillis = 5)))
    db.seriesGrouping().upsertAll(listOf(SeriesGrouping("rss", "s$tag", 15, true, 5)))
    db.pendingProgress().insertAll(listOf(PendingProgress("rss", "s$tag", "/c/1", 1.5, "C1", true, 3, 81)))
    db.trackerRecords().upsertAll(listOf(TrackerRecord("rss", "s$tag", "anilist", "r$tag", 5, "T", "http://t", 2, 7.5, 12.0, 30, "2020-01-02", "2021-03-04", 82)))
    db.history().upsert(HistoryEntry("rss", "h$tag", ContentType.VIDEO, "H", "http://h", "hc", "hn", "ht", 21, 22, 23, true, "p", 2, 3, "episodes", "dev", "Desk"))
    db.partProgress().upsert(PartProgress("rss", "h$tag", "p", 31, 32, true, 33))
    db.watchSessions().upsert(WatchSession("rss", "h$tag", ContentType.VIDEO, "H", "hc", "hn", 24, 25, 26, "dev", "Desk"))
    db.updates().upsertAll(listOf(UpdateEntry("rss", "u$tag", "c", "C", ContentType.VIDEO, "U", "http://u", roundAtMillis = 5)))
    db.downloads().upsert(DownloadEntry("rss", "d$tag", ContentType.VIDEO, "D", "http://d", "dc", "dn", "dt", 41, DownloadKind.ARCHIVE, DownloadStatus.DONE, true, 720, true, null, 42, createdAtMillis = 46))
    val folder = db.playlists().insertFolder(PlaylistFolder(name = "F$tag", createdAtMillis = 71))
    val playlist = db.playlists().insert(Playlist(name = "P$tag", createdAtMillis = 5))
    db.playlists().insertEntries(listOf(PlaylistEntry(playlist, "rss", "pi$tag", ContentType.VIDEO, "PI", "http://pi", position = 0, addedAtMillis = 1)))
    playlistRepository.setInFolder(folder, playlist, true)
    db.bookmarks().insertAll(listOf(Bookmark(source = "rss", itemId = "b$tag", type = ContentType.VIDEO, title = "B", url = "http://b", positionMillis = 5, createdAtMillis = 1)))
    db.bookHighlights().insert(BookHighlight("highlight-$tag", "rss", "book$tag", 1, 6, "quote", BookHighlightColor.YELLOW))
    db.queue().insert(QueueEntry(position = 0, source = "rss", itemId = "q$tag", type = ContentType.VIDEO, title = "Q", url = "http://q"))
    db.extensions().insertRepos(listOf(Repo("https://repo-$tag/index.json", REPO_KEY, addedAtMillis = 77)))
    db.settings().put(Setting("s.$tag", "1"))
    db.settings().put(Setting("device.theme.k$tag", "1"))
    db.settings().put(Setting("device.relay.$tag", "1"))
}

/** A table's rows without the ids and the fields a restore derives again. */
private val rows: Map<String, suspend TestGraph.() -> Set<Any>> = mapOf(
    "subscriptions" to { db.subscriptions().list().map { it.copy(lastRefreshMillis = null, lastError = null) }.toSet() },
    "mediaLinks" to {
        val members = db.mediaLinks().listMembers()
        db.mediaLinks().list().map { l -> l.name to members.filter { it.linkId == l.id }.map { it.source to it.refId }.toSet() }.toSet()
    },
    "groups" to { db.groups().list().map { it.copy(id = 0, position = 0) }.toSet() },
    "externalIds" to { db.externalIds().list().map { it.copy(updatedAtMillis = 0) }.toSet() },
    "tracked" to { db.tracked().list().toSet() },
    "customVolumes" to { db.customVolumes().listAll().toSet() },
    "seriesGrouping" to { db.seriesGrouping().listAll().toSet() },
    "pendingProgress" to { db.pendingProgress().list().toSet() },
    "trackerRecords" to { db.trackerRecords().list().toSet() },
    "history" to { db.history().list().toSet() },
    "partProgress" to { db.partProgress().list().toSet() },
    "watchSessions" to { db.watchSessions().list().toSet() },
    "updates" to { db.updates().list().toSet() },
    "downloads" to { db.downloads().list().map { it.copy(status = DownloadStatus.DONE, downloadedBytes = 0, totalBytes = null, attempts = 0, retryAtMillis = 0, error = null) }.toSet() },
    "folders" to { db.playlists().listFolders().map { it.copy(id = 0) }.toSet() },
    "playlists" to { db.playlists().list().filter { it.builtin == null }.map { p -> p.name to db.playlists().entries(p.id).map { it.itemId }.toSet() }.toSet() },
    "bookmarks" to { db.bookmarks().list().map { it.copy(id = 0) }.toSet() },
    "bookHighlights" to { db.bookHighlights().list().toSet() },
    "queue" to { db.queue().list().map { it.source to it.itemId }.toSet() },
    "trust" to { db.extensions().listRepos().filter { !it.isLocal }.map { it.copy(addedAtMillis = 0) }.toSet() },
    "settings" to { db.settings().list().filter { backupSectionOf(it.key) == BackupSection.SETTINGS }.toSet() },
    "personalization" to { db.settings().list().filter { backupSectionOf(it.key) == BackupSection.PERSONALIZATION }.toSet() },
    "network" to { db.settings().list().filter { backupSectionOf(it.key) == BackupSection.NETWORK }.toSet() },
)

private val coveredElsewhere = mapOf(
    "extensions" to "reinstalling needs a repo on the network: RestoreTrustTest",
    "secrets" to "needs a password: EncryptedBackupTest",
)

class BackupTablesTest {
    private fun gzip(text: String): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.encodeToByteArray()) } }.toByteArray()

    private fun byName(name: String) = BackupTables.all.first { it.name == name }

    private suspend fun both(check: suspend (name: String, mode: RestoreMode) -> Unit): List<String> = rows.keys.flatMap { name -> RestoreMode.entries.map { mode -> name to mode } }.mapNotNull { (name, mode) ->
        runCatching { check(name, mode) }.exceptionOrNull()?.let { "$name $mode: ${it.message}" }
    }

    private suspend fun srcAndDst(): Pair<TestGraph, TestGraph> = testGraph().also { it.seedEveryTable("a") } to testGraph().also { it.seedEveryTable("b") }

    @Test fun everyMappedRoomTableIsCarriedByExactlyOneBackupTable() {
        val carried = BackupTables.all.flatMap { it.roomTables }.filter { it != "settings" }
        assertEquals(carried.toSet().size, carried.size, "a Room table is in two backup tables")
        val mapped = Tables.all.filter { it.backup is BackupRole.Mapped }.map { it.name } - "settings"
        assertEquals(mapped.toSet(), carried.toSet())
        assertEquals(BackupTables.all.size, BackupTables.all.map { it.name }.toSet().size)
    }

    @Test fun everyTableHasACase() {
        assertEquals(BackupTables.all.map { it.name }.toSet(), rows.keys + coveredElsewhere.keys)
    }

    @Test fun theSeedFillsEveryCase() = runTest {
        val lib = testGraph().also { it.seedEveryTable("a") }
        val empty = rows.filter { (_, project) -> lib.project(project).isEmpty() }.keys
        assertTrue(empty.isEmpty(), "no rows seeded for $empty")
    }

    @Test fun aPresentTableIsReplacedOrMerged() = runTest {
        val failures = both { name, mode ->
            val (src, dst) = srcAndDst()
            val bLibrary = testGraph().also { it.seedEveryTable("b") }
            val table = byName(name)
            dst.restoreTrustingRepos(src.backup.export(), mode)
            val project = rows.getValue(name)
            val expected = if (mode == RestoreMode.MERGE || table.replaceKeepsLocal) src.project(project) + bLibrary.project(project) else src.project(project)
            assertEquals(expected, dst.project(project))
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test fun anAbsentTableKeepsTheLocalRows() = runTest {
        val failures = both { name, mode ->
            val (src, dst) = srcAndDst()
            val bLibrary = testGraph().also { it.seedEveryTable("b") }
            val decoded = decode(src.backup.export()).backup
            val without = decoded.copy(tables = decoded.tables - name)
            dst.backup.restore(encodeBackup(without, Int.MAX_VALUE), mode)
            val project = rows.getValue(name)
            assertEquals(bLibrary.project(project), dst.project(project))
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test fun aSectionNotPickedLeavesItsTablesAlone() = runTest {
        val failures = both { name, mode ->
            val (src, dst) = srcAndDst()
            val bLibrary = testGraph().also { it.seedEveryTable("b") }
            val section = byName(name).section
            val bytes = src.backup.export(DEFAULT_BACKUP_SECTIONS - section)
            assertTrue(decode(bytes).backup.tables.keys.none { it == name }, "$name is in the file")
            dst.backup.restore(bytes, mode)
            val project = rows.getValue(name)
            assertEquals(bLibrary.project(project), dst.project(project))
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    private suspend fun TestGraph.project(f: suspend TestGraph.() -> Set<Any>): Set<Any> = f()

    @Test fun aFileBeforeFormat5IsRejected() = runTest {
        val e = assertFailsWith<BackupRejected> { testGraph().backup.previewRestore(gzip("""{"version":4,"createdAtMillis":1,"sections":["TITLES"]}""")) }
        assertTrue("Unsupported backup version 4" in e.message.orEmpty())
    }

    @Test fun anUnknownTableIsIgnored() = runTest {
        val lib = testGraph()
        lib.backup.restore(gzip("""{"version":5,"createdAtMillis":1,"sections":["TITLES"],"tables":{"fromTheFuture":[1,2],"subscriptions":[{"source":"rss","creatorId":"a","name":"A"}]}}"""))
        assertEquals(listOf("A"), lib.db.subscriptions().list().map { it.name })
    }

    @Test fun aKnownTableThatDoesNotDecodeRejectsTheFileBeforeAnyWrite() = runTest {
        val lib = testGraph()
        assertFailsWith<BackupRejected> {
            lib.backup.restore(gzip("""{"version":5,"createdAtMillis":1,"sections":["TITLES","HISTORY"],"tables":{"subscriptions":[{"source":"rss","creatorId":"a","name":"A"}],"history":"nope"}}"""))
        }
        assertTrue(lib.db.subscriptions().list().isEmpty())
    }

    @Test fun ownVolumesMergeByTheNewerUpdate() = runTest {
        fun volume(id: String, title: String, at: Long) = CustomVolume("rss", "s", id, title, 0, updatedAtMillis = at)
        val src = testGraph()
        src.db.customVolumes().upsertAll(listOf(volume("v", "Old", 5), volume("w", "New", 20)))
        val dst = testGraph()
        dst.db.customVolumes().upsertAll(listOf(volume("v", "Local", 10)))
        val bytes = src.backup.export()
        dst.backup.restore(bytes, RestoreMode.MERGE)
        assertEquals(mapOf("v" to "Local", "w" to "New"), dst.db.customVolumes().listAll().associate { it.id to it.title })
        dst.backup.restore(bytes, RestoreMode.REPLACE)
        assertEquals(mapOf("v" to "Old", "w" to "New"), dst.db.customVolumes().listAll().associate { it.id to it.title })
    }

    @Test fun seriesGroupingMergesByTheNewerUpdate() = runTest {
        fun grouping(id: String, size: Int, at: Long) = SeriesGrouping("rss", id, size, false, at)
        val src = testGraph()
        src.db.seriesGrouping().upsertAll(listOf(grouping("a", 10, 5), grouping("b", 20, 20)))
        val dst = testGraph()
        dst.db.seriesGrouping().upsertAll(listOf(grouping("a", 15, 10)))
        val bytes = src.backup.export()
        dst.backup.restore(bytes, RestoreMode.MERGE)
        assertEquals(mapOf("a" to 15, "b" to 20), dst.db.seriesGrouping().listAll().associate { it.seriesId to it.blockSize })
        dst.backup.restore(bytes, RestoreMode.REPLACE)
        assertEquals(mapOf("a" to 10, "b" to 20), dst.db.seriesGrouping().listAll().associate { it.seriesId to it.blockSize })
    }

    private suspend fun TestGraph.link(name: String, vararg refs: String, at: Long = 0): Long {
        val id = db.mediaLinks().insert(MediaLink(name = name, createdAtMillis = at))
        db.mediaLinks().addMembers(refs.mapIndexed { i, r -> MediaLinkMember(id, "rss", SubscriptionKind.SERIES, r, r, position = i) })
        return id
    }

    private suspend fun TestGraph.linkShape(): List<Pair<String, Set<String>>> {
        val members = db.mediaLinks().listMembers()
        return db.mediaLinks().list().map { l -> l.name to members.filter { it.linkId == l.id }.map { it.refId }.toSet() }
    }

    @Test fun aMergeMatchesALinkByNameAndASharedMember() = runTest {
        val src = testGraph()
        src.link("foo", "p", "q", at = 1)
        src.link("Foo", "x", "z", at = 2)
        val dst = testGraph()
        dst.link("Foo", "x", "y")
        dst.backup.restore(src.backup.export(), RestoreMode.MERGE)
        val shape = dst.linkShape()
        assertEquals(2, shape.size)
        assertTrue(shape.all { it.first.equals("Foo", ignoreCase = true) })
        assertEquals(setOf(setOf("x", "y", "z"), setOf("p", "q")), shape.map { it.second }.toSet())
    }

    @Test fun aReplaceKeepsTwoLinksOfOneNameApart() = runTest {
        val src = testGraph()
        val first = src.link("Foo", "a", "b", at = 1)
        val second = src.link("Foo", "c", "d", at = 2)
        val g = src.db.groups().insert(Group(name = "G", position = 0))
        src.db.groups().addMediaLinks(listOf(GroupMediaLink(g, second)))
        val dst = testGraph()
        dst.backup.restore(src.backup.export(), RestoreMode.REPLACE)
        assertEquals(setOf(setOf("a", "b"), setOf("c", "d")), dst.linkShape().map { it.second }.toSet())
        val grouped = dst.db.groups().listMediaLinks().single().linkId
        val members = dst.db.mediaLinks().members(grouped).map { it.refId }.toSet()
        assertEquals(setOf("c", "d"), members)
        assertTrue(first != second)
    }

    @Test fun cancellingTheRestoreWhileAnExtensionReinstallsEndsItWithoutFailingTheRest() = runBlocking<Unit> {
        val requested = mutableListOf<String>()
        val second = CompletableDeferred<Unit>()
        val http = HttpClient(
            MockEngine { req ->
                requested += req.url.host
                if (req.url.host == "r2.test") {
                    second.complete(Unit)
                    awaitCancellation()
                }
                respond("", HttpStatusCode.InternalServerError)
            },
        ) { expectSuccess = true }
        val lib = testGraph(http)
        val repos = (1..3).map { "https://r$it.test/index.json" }
        lib.db.extensions().insertRepos(repos.map { Repo(it, REPO_KEY) })
        val list = repos.mapIndexed { i, r -> """{"id":"e$i","repoUrl":"$r","name":"E$i","version":"1.0.0"}""" }.joinToString(",")
        val bytes = gzip("""{"version":5,"createdAtMillis":1,"sections":["EXTENSIONS"],"tables":{"extensions":[$list]}}""")
        var result: RestoreResult? = null
        val restore = launch(start = CoroutineStart.UNDISPATCHED) { result = lib.backup.restore(bytes) }
        withTimeout(10_000) { second.await() }
        restore.cancel()
        withTimeout(10_000) { restore.join() }
        assertTrue(restore.isCancelled)
        assertNull(result, "a cancelled restore must not return outcomes")
        assertEquals(listOf("r1.test", "r2.test"), requested)
    }
}
