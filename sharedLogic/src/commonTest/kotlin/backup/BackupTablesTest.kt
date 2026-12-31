package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.room.execSQL
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.sqlite.execSQL
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLinkMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlacedEntry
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isLocal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.FilmFacts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmFactsPref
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val REPO_KEY = kotlin.io.encoding.Base64.encode(ByteArray(32) { it.toByte() })

private fun workSource(id: String, home: String, position: Int = 0, at: Long = 5) = WorkSource("rss", id, "rss", home, position, "N$id", "http://$id", "http://p", ContentType.COMIC, at, homeAtMillis = at + 1)

/** Fills every table a backup carries but the extensions and the secrets, with rows whose keys hold [tag], so two tags never collide. */
internal suspend fun TestGraph.seedEveryTable(tag: String) {
    val a = Subscription("rss", "c1$tag", "Sub1$tag", addedAtMillis = 1)
    val b = Subscription("youtube", "c2$tag", "Sub2$tag", addedAtMillis = 2)
    db.subscriptions().insertIgnore(listOf(a, b))
    val g = db.groups().insert(Group(name = "G$tag", position = 1))
    db.groups().addMembers(listOf(GroupMember(g, a.source, a.creatorId)))
    db.groups().addBans(listOf(GroupBan(g, b.source, b.creatorId)))
    mediaLinkRepository.renameMediaLink(mediaLinkRepository.newMediaLink(a.asMember(), b.asMember()), "L$tag")
    db.externalIds().insertIgnore(listOf(ExternalId("rss:c1$tag", "anilist", "1", ExternalIdOrigin.USER, true, 9)))
    db.tracked().insertAll(listOf(TrackedWork("rss", "s$tag", ContentType.COMIC, "T$tag", addedAtMillis = 1, updatedAtMillis = 5)))
    db.customVolumes().upsertAll(listOf(CustomVolume("rss", "s$tag", "v$tag", "V$tag", 0, updatedAtMillis = 5)))
    db.seriesGrouping().upsertAll(listOf(SeriesGrouping("rss", "s$tag", 15, true, 5)))
    db.workSources().upsertAll(listOf(workSource("s$tag", "s$tag"), workSource("t$tag", "s$tag", position = 1)))
    db.entryPlaces().upsertAll(listOf(PlacedEntry("rss", "e$tag", "s$tag", 1, 2.5, 5), PlacedEntry("rss", "apart$tag", "s$tag", null, null, 5)))
    db.pendingProgress().insertAll(listOf(PendingProgress("rss", "s$tag", "/c/1", 1.5, "C1", true, 3, 81)))
    db.pendingWorks().upsertAll(
        listOf(PendingWork("w$tag", "Mihon", ContentType.COMIC, "W$tag", "https://w", "wp", "mal:7", TrackStatus.PAUSED, 80, 4, 12, 1, "2020-01-02", "2021-03-04", "n", "t", "rss|s$tag", 83, 84)),
    )
    db.trackerRecords().upsertAll(listOf(TrackerRecord("rss", "s$tag", "anilist", "r$tag", 5, "T", "http://t", 2, 7.5, 12.0, 30, "2020-01-02", "2021-03-04", 82)))
    db.history().upsert(HistoryEntry("rss", "h$tag", ContentType.VIDEO, "H", "http://h", "hc", "hn", "ht", 21, 22, 23, true, "p", 2, 3, "episodes", "dev", "Desk"))
    db.partProgress().upsert(PartProgress("rss", "h$tag", "p", 31, 32, true, 33))
    db.watchSessions().upsert(WatchSession("rss", "h$tag", ContentType.VIDEO, "H", "hc", "hn", 24, 25, 26, "dev", "Desk"))
    db.useWriterConnection { tx ->
        tx.execSQL(
            "INSERT OR REPLACE INTO follow_states (source, creatorId, generation, baselineComplete, baselineAtMillis) " +
                "VALUES ('rss', 'c1$tag', 3, 1, 5)",
        )
        tx.execSQL(
            "INSERT INTO inbox_events (source, itemId, creatorId, creatorName, type, title, url, entryKey, subSource, subCreatorId, generation, firstSeenAtMillis, discovery, ackAtMillis, ackOrigin) " +
                "VALUES ('rss', 'i$tag', 'c1$tag', 'C1', 'VIDEO', 'I', 'http://i', 'rss:i$tag', 'rss', 'c1$tag', 2, 6, 'DATED', 7, 'MARK_SEEN')",
        )
    }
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
    prefs.set(filmFactsPref("rss", tag), FilmFacts(ContentRating.SAFE))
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
    "films" to { db.settings().list().filter { backupSectionOf(it.key) == BackupSection.TITLES }.toSet() },
    "customVolumes" to { db.customVolumes().listAll().toSet() },
    "seriesGrouping" to { db.seriesGrouping().listAll().toSet() },
    "workSources" to { db.workSources().listAll().map { it.copy(homeAtMillis = 0) }.toSet() },
    "entryPlaces" to { db.entryPlaces().listAll().toSet() },
    "pendingProgress" to { db.pendingProgress().list().toSet() },
    "pendingWorks" to { db.pendingWorks().listAll().toSet() },
    "trackerRecords" to { db.trackerRecords().list().toSet() },
    "history" to { db.history().list().toSet() },
    "partProgress" to { db.partProgress().list().toSet() },
    "watchSessions" to { db.watchSessions().list().toSet() },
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

/** Tables a replace empties when the file is from before them: a join left over would hide a title of the backup in another work (ADR 0030), and a work that waits would lose its marks. */
private val emptiedWhenAbsent = setOf("workSources", "entryPlaces", "pendingWorks")

private suspend fun TestGraph.rawRows(sql: String): Set<List<String?>> = db.useReaderConnection { c ->
    c.usePrepared(sql) { st ->
        buildSet {
            while (st.step()) add((0 until st.getColumnCount()).map { if (st.isNull(it)) null else st.getText(it) })
        }
    }
}

class BackupTablesTest {
    private fun gzip(text: String): ByteArray = gzipOf(text)

    private fun byName(name: String) = BackupTables.all.first { it.name == name }

    private fun cases(): Map<String, suspend TestGraph.() -> Set<Any>> {
        val result = rows.toMutableMap()
        val follow = BackupTables.all.firstOrNull { "follow_states" in it.roomTables }?.name
        if (follow != null && follow !in result) result[follow] = { db.followStates().list().map { Triple(it.source, it.creatorId, it.generation) }.toSet() }
        val inbox = BackupTables.all.firstOrNull { "inbox_events" in it.roomTables }?.name
        if (inbox != null && inbox !in result) result[inbox] = { rawRows("SELECT * FROM inbox_events ORDER BY source, itemId") }
        return result
    }

    private suspend fun both(check: suspend (name: String, mode: RestoreMode) -> Unit): List<String> = cases().keys.flatMap { name -> RestoreMode.entries.map { mode -> name to mode } }.mapNotNull { (name, mode) ->
        runCatchingContained { check(name, mode) }.exceptionOrNull()?.let { "$name $mode: ${it.message}" }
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
        assertEquals(BackupTables.all.map { it.name }.toSet(), cases().keys + coveredElsewhere.keys)
    }

    @Test fun theSeedFillsEveryCase() = runTest {
        val lib = testGraph().also { it.seedEveryTable("a") }
        val empty = cases().filter { (_, project) -> lib.project(project).isEmpty() }.keys
        assertTrue(empty.isEmpty(), "no rows seeded for $empty")
    }

    @Test fun aPresentTableIsReplacedOrMerged() = runTest {
        val failures = both { name, mode ->
            val (src, dst) = srcAndDst()
            val bLibrary = testGraph().also { it.seedEveryTable("b") }
            val table = byName(name)
            dst.restoreTrustingRepos(src.backup.export(), mode)
            val project = cases().getValue(name)
            val expected = if (mode == RestoreMode.MERGE || table.replaceKeepsLocal) src.project(project) + bLibrary.project(project) else src.project(project)
            assertEquals(expected, dst.project(project))
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test fun anAbsentTableKeepsTheLocalRows() = runTest {
        val failures = both { name, mode ->
            val (src, dst) = srcAndDst()
            val bLibrary = testGraph().also { it.seedEveryTable("b") }
            val decoded = releasedDecode(src.backup.export())
            val without = decoded.copy(tables = decoded.tables - name)
            dst.backup.restore(without.encode(), mode)
            val project = cases().getValue(name)
            val expected = if (mode == RestoreMode.REPLACE && name in emptiedWhenAbsent) emptySet() else bLibrary.project(project)
            assertEquals(expected, dst.project(project))
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test fun aSectionNotPickedLeavesItsTablesAlone() = runTest {
        val failures = both { name, mode ->
            val (src, dst) = srcAndDst()
            val bLibrary = testGraph().also { it.seedEveryTable("b") }
            val section = byName(name).section
            val bytes = src.backup.export(DEFAULT_BACKUP_SECTIONS - section)
            assertTrue(releasedDecode(bytes).tables.keys.none { it == name }, "$name is in the file")
            dst.backup.restore(bytes, mode)
            val project = cases().getValue(name)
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

    @Test fun workSourcesMergeByTheNewerUpdateAndEndFlat() = runTest {
        val src = testGraph()
        src.db.workSources().upsertAll(listOf(workSource("x", "x"), workSource("y", "x", 1, at = 5), workSource("w", "w"), workSource("z", "w", 1, at = 20)))
        val dst = testGraph()
        dst.db.workSources().upsertAll(listOf(workSource("y", "y", at = 10), workSource("x", "y", 1, at = 10), workSource("z", "z", at = 10), workSource("q", "z", 1)))
        val bytes = src.backup.export()
        dst.backup.restore(bytes, RestoreMode.MERGE)
        assertEquals(mapOf("x" to "y", "y" to "y", "z" to "w", "w" to "w", "q" to "w"), dst.db.workSources().listAll().associate { it.seriesId to it.homeSeriesId })
        assertEquals(21, dst.db.workSources().get("rss", "z")?.homeAtMillis, "a merge keeps the time of the backup")
        val latest = 5_000_000L
        dst.db.workSources().upsertAll(listOf(workSource("late", "late", at = latest - 1)))
        dst.backup.restore(bytes, RestoreMode.REPLACE)
        val replaced = dst.db.workSources().listAll()
        assertEquals(src.db.workSources().listAll().map { it.copy(homeAtMillis = 0) }.toSet(), replaced.map { it.copy(homeAtMillis = 0) }.toSet())
        assertEquals(1, replaced.map { it.homeAtMillis }.toSet().size, "a replace gives every home one time")
        assertTrue(replaced.first().homeAtMillis > latest, "later than the homes it replaces")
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

    private suspend fun TestGraph.putInbox(id: String, ackAtMillis: Long?, ackOrigin: String?) {
        val ack = ackAtMillis?.toString() ?: "NULL"
        val origin = ackOrigin?.let { "'$it'" } ?: "NULL"
        db.useWriterConnection { tx ->
            tx.execSQL(
                "INSERT INTO inbox_events (source, itemId, creatorId, creatorName, type, title, url, entryKey, subSource, subCreatorId, generation, firstSeenAtMillis, discovery, ackAtMillis, ackOrigin) " +
                    "VALUES ('rss', '$id', 'c', 'C', 'VIDEO', 'T', 'http://u', 'rss:$id', 'rss', 'c', 1, 10, 'DATED', $ack, $origin)",
            )
        }
    }

    private suspend fun TestGraph.ack(id: String): Pair<String?, String?> = db.useReaderConnection { c ->
        c.usePrepared("SELECT ackAtMillis, ackOrigin FROM inbox_events WHERE source = 'rss' AND itemId = ?") { st ->
            st.bindText(1, id)
            assertTrue(st.step(), "missing inbox event $id")
            (if (st.isNull(0)) null else st.getText(0)) to (if (st.isNull(1)) null else st.getText(1))
        }
    }

    @Test fun inboxMergeKeepsANonNullAckAndTheEarlierOfTwo() = runTest {
        val src = testGraph()
        val dst = testGraph()
        src.putInbox("null-in-src", null, null)
        dst.putInbox("null-in-src", 200, "MARK_SEEN")
        src.putInbox("two", 100, "OPEN")
        dst.putInbox("two", 300, "PEER")
        src.putInbox("null-in-dst", 150, "CONSUMED")
        dst.putInbox("null-in-dst", null, null)
        dst.backup.restore(src.backup.export(), RestoreMode.MERGE)
        assertEquals("200" to "MARK_SEEN", dst.ack("null-in-src"))
        assertEquals("100" to "OPEN", dst.ack("two"))
        assertEquals("150" to "CONSUMED", dst.ack("null-in-dst"))
    }

    @Test fun followStatesTravelWithABackup() = runTest {
        val src = testGraph()
        val dst = testGraph()
        src.db.subscriptions().insertIgnore(listOf(Subscription("rss", "c1a", "A")))
        src.db.useWriterConnection { it.execSQL("INSERT INTO follow_states (source, creatorId, generation, baselineComplete, baselineAtMillis) VALUES ('rss', 'c1a', 3, 1, 5)") }
        dst.db.subscriptions().insertIgnore(listOf(Subscription("rss", "c1b", "B")))
        dst.db.useWriterConnection { it.execSQL("INSERT INTO follow_states (source, creatorId, generation, baselineComplete, baselineAtMillis) VALUES ('rss', 'c1b', 7, 1, 9)") }
        dst.backup.restore(src.backup.export(), RestoreMode.MERGE)
        assertEquals(
            setOf(
                listOf<String?>("rss", "c1a", "3", "0", null),
                listOf<String?>("rss", "c1b", "7", "1", "9"),
            ),
            dst.rawRows("SELECT source, creatorId, generation, baselineComplete, baselineAtMillis FROM follow_states ORDER BY source, creatorId"),
        )
    }

    @Test fun followStateRestoreKeepsLocalCompletedBaselineOnlyAtItsGeneration() = runTest {
        val src = testGraph()
        val dst = testGraph()
        src.db.followStates().upsertAll(
            listOf(
                FollowState("rss", "new", generation = 5, baselineComplete = true, baselineAtMillis = 50),
                FollowState("rss", "same", generation = 4, baselineComplete = true, baselineAtMillis = 40),
                FollowState("rss", "src-higher", generation = 6, baselineComplete = true, baselineAtMillis = 60),
                FollowState("rss", "local-higher", generation = 3, baselineComplete = true, baselineAtMillis = 30),
                FollowState("rss", "src-complete", generation = 2, baselineComplete = true, baselineAtMillis = 20),
            ),
        )
        dst.db.followStates().upsertAll(
            listOf(
                FollowState("rss", "same", generation = 4, baselineComplete = true, baselineAtMillis = 44),
                FollowState("rss", "src-higher", generation = 5, baselineComplete = true, baselineAtMillis = 55),
                FollowState("rss", "local-higher", generation = 7, baselineComplete = true, baselineAtMillis = 70),
                FollowState("rss", "src-complete", generation = 2, baselineComplete = false),
            ),
        )
        dst.db.subscriptions().insertIgnore(
            listOf(
                Subscription("rss", "same", "Same"),
                Subscription("rss", "local-higher", "Local higher"),
            ),
        )
        dst.db.feed().upsertAll(
            listOf(
                FeedItem("rss", "same-item", "same", "Same", ContentType.VIDEO, "T", "http://t", fetchedAtMillis = 1, firstSeenAtMillis = 1),
                FeedItem("rss", "local-item", "local-higher", "Local higher", ContentType.VIDEO, "T", "http://t", fetchedAtMillis = 1, firstSeenAtMillis = 1),
            ),
        )
        dst.backup.restore(src.backup.export(), RestoreMode.MERGE)
        val expected = mapOf(
            "new" to FollowState("rss", "new", generation = 5, baselineComplete = false),
            "same" to FollowState("rss", "same", generation = 4, baselineComplete = true, baselineAtMillis = 44),
            "src-higher" to FollowState("rss", "src-higher", generation = 6, baselineComplete = false),
            "local-higher" to FollowState("rss", "local-higher", generation = 7, baselineComplete = true, baselineAtMillis = 70),
            "src-complete" to FollowState("rss", "src-complete", generation = 2, baselineComplete = false),
        )
        assertEquals(expected, dst.db.followStates().list().associateBy { it.creatorId })
    }

    @Test fun followStateBaselineIsDroppedWhenTheRestoredFollowHasNoFeedRows() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(Subscription("rss", "gone", "Gone")))
        lib.db.followStates().upsert(FollowState("rss", "gone", generation = 3, baselineComplete = true, baselineAtMillis = 50))
        lib.db.feed().upsertAll(
            listOf(FeedItem("rss", "gone-1", "gone", "Gone", ContentType.VIDEO, "T", "http://t", fetchedAtMillis = 1, firstSeenAtMillis = 1)),
        )
        val backup = lib.backup.export()
        lib.db.subscriptions().delete("rss", "gone")
        assertTrue(lib.db.feed().list().isEmpty(), "the subscription delete must cascade to its feed rows")
        assertEquals(FollowState("rss", "gone", generation = 3, baselineComplete = true, baselineAtMillis = 50), lib.db.followStates().get("rss", "gone"))

        lib.backup.restore(backup, RestoreMode.MERGE)
        assertEquals(
            FollowState("rss", "gone", generation = 3, baselineComplete = false, baselineAtMillis = null),
            lib.db.followStates().get("rss", "gone"),
        )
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
