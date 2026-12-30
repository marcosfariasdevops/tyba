package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.createSymbolicLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteQuietly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.gzipOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.independentGunzipSize
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import okio.Buffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// why: an Error (out of memory while the backup is built) is not an Exception, so a test throws one of its own
private class WriteError : Error("write")

private val VALID_KEY = kotlin.io.encoding.Base64.encode(ByteArray(32) { it.toByte() })

/** Restores [bytes] with every repo it holds ticked, as a user would who accepts them all (a new repo is unticked by default). */
internal suspend fun TestGraph.restoreTrustingRepos(bytes: ByteArray, mode: RestoreMode = RestoreMode.MERGE): RestoreResult = backup.previewRestore(bytes).let { backup.restore(it, trusted = it.repos.map { r -> r.url }.toSet(), mode = mode) }

class BackupTest {
    private val a = Subscription(YOUTUBE_SOURCE, "UCa", "A", addedAtMillis = 5, alwaysArchiveSinceMillis = 7)
    private val b = Subscription(RSS_SOURCE, "http://b", "B", url = "http://b", avatar = "av")

    private suspend fun fill(lib: TestGraph) {
        lib.db.subscriptions().insertIgnore(listOf(a, b))
        val g1 = lib.db.groups().insert(Group(name = "One", position = 0, types = setOf(ContentType.VIDEO), sources = setOf("rss")))
        val g2 = lib.db.groups().insert(Group(name = "Two", position = 1))
        lib.db.groups().insert(Group(name = "All", position = 2, allChannels = true))
        lib.db.groups().addMembers(listOf(GroupMember(g1, a.source, a.creatorId), GroupMember(g2, a.source, a.creatorId), GroupMember(g2, b.source, b.creatorId)))
        lib.db.extensions().insertRepos(listOf(Repo("https://repo/index.json", VALID_KEY)))
        lib.db.extensions().addGrants(listOf(Grant("ext", "example.com")))
        lib.db.settings().put(Setting("theme", "dark"))
        lib.db.settings().put(Setting("device.x", "1"))
        lib.channels.addHiddenWord(HiddenWord("spoiler", inChannel = true))
        lib.channels.addHiddenWord(HiddenWord("^\\d+ ", regex = true))
        lib.channels.hide(HiddenChannel("youtube", "UCx", "Noisy"))
        lib.db.history().upsert(HistoryEntry("rss", "h1", ContentType.VIDEO, "Hist", "http://h", positionMillis = 20_000, durationMillis = 60_000, lastWatchedAtMillis = 9, finished = false, partId = "p2", partIndex = 2, partCount = 3, partsKind = "parts"))
        lib.db.partProgress().upsert(PartProgress("rss", "h1", "p2", 20_000, 60_000, false, 9))
        lib.bookmarkRepository.add(PlayItem("rss", "h1", ContentType.VIDEO, "Hist", "http://h", "c1", "Chan", "http://t", 60), 12_000, "the good part")
        lib.bookmarkRepository.add(PlayItem("rss", "h1", ContentType.VIDEO, "Hist", "http://h", "c1", "Chan", "http://t", 60), 40_000)
        lib.db.downloads().upsert(download("d1", tempFile("tyba-dl", ".mp4").toString()))
        val mix = lib.playlistRepository.createPlaylist("Mix")
        lib.playlistRepository.addToPlaylist(mix, PlayItem("rss", "p1", ContentType.VIDEO, "P1", "http://p1", thumbnail = "t"))
        lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, PlayItem("youtube", "v1", ContentType.VIDEO, "V1", "http://v1"))
        lib.db.playlists().insert(Playlist(name = "Synced", createdAtMillis = 5, remoteSource = "youtube", remoteId = "PL1", syncedAtMillis = 6, remoteCreatorId = "UC1", remoteCreatorName = "Owner", remoteCreatorAvatar = "http://av"))
    }

    private fun gzip(text: String): ByteArray = gzipOf(text)

    private fun download(id: String, path: String?, status: DownloadStatus = DownloadStatus.DONE) = DownloadEntry(
        "rss", id, ContentType.VIDEO, "T", "http://d", kind = DownloadKind.ARCHIVE, status = status, pinned = true, path = path,
        sizeBytes = 3, detailJson = "{}", createdAtMillis = 1, completedAtMillis = 2,
    )

    private suspend fun snapshot(lib: TestGraph) = listOf(
        lib.db.subscriptions().list().map { it.copy(lastRefreshMillis = null) },
        lib.db.groups().list().map { it.copy(id = 0) },
        lib.db.groups().list().flatMap { g -> lib.db.groups().listMembers().filter { it.groupId == g.id }.map { g.name to it.source + it.creatorId } }.toSet(),
        lib.db.extensions().listRepos().map { it.url to it.publicKey },
        lib.db.extensions().listGrants(),
        lib.db.settings().list().filter { !it.key.startsWith("device.") },
        lib.db.history().list(),
        lib.db.partProgress().list(),
        lib.db.bookmarks().list().map { it.copy(id = 0) }.sortedBy { it.positionMillis },
        lib.db.downloads().list(),
        lib.db.playlists().list().map { it.copy(id = 0) },
        lib.db.playlists().listEntries().map { e ->
            val p = lib.db.playlists().get(e.playlistId)!!
            Triple(p.builtin?.name ?: p.name, e.itemId, e.position)
        }.toSet(),
    )

    @Test fun roundTrip() = runTest {
        val src = testGraph()
        fill(src)
        val dst = testGraph()
        dst.restoreTrustingRepos(src.backup.export())
        assertEquals(snapshot(src), snapshot(dst))
        assertNull(dst.db.settings().get("device.x"))
        assertEquals("dark", dst.db.settings().get("theme"))
    }

    @Test fun mediaLinksTravelWithFollowedAndUnfollowedMembers() = runTest {
        val src = testGraph()
        fill(src)
        val gone = NewMember(MemberKey("manga.ext", SubscriptionKind.SERIES, "m1"), "The manga", avatar = "manga-av", url = "http://m", type = ContentType.COMIC)
        val id = src.mediaLinkRepository.newMediaLink(b.asMember(), a.asMember())
        src.mediaLinkRepository.addToMediaLink(id, gone)
        src.mediaLinkRepository.renameMediaLink(id, "Both")
        src.mediaLinkRepository.setMediaLinkAvatar(id, gone.key)
        src.mediaLinkRepository.setPreferredSource(id, RSS_SOURCE)
        val bytes = src.backup.export()
        val dst = testGraph()
        dst.backup.restore(bytes)
        val v = dst.mediaLinkRepository.mediaLinks().first().links.single()
        assertEquals("Both", v.name)
        assertEquals(listOf(b.memberKey, a.memberKey, gone.key), v.keys)
        assertEquals(gone.key, v.avatarMember)
        assertEquals(RSS_SOURCE, v.link.preferredSource)
        assertEquals(listOf(true, true, false), v.members.map { it.followed })
        val m = v.members[2].member
        assertEquals(listOf("The manga", "manga-av", "http://m", ContentType.COMIC), listOf(m.name, m.avatar, m.url, m.type))
        assertEquals(src.mediaLinkRepository.mediaLinks().first().links.single().link.createdAtMillis, v.link.createdAtMillis)
    }

    @Test fun backupFormatIsFive() = runTest {
        assertEquals(5, BACKUP_VERSION)
    }

    @Test fun aLinkWithAMemberWhoseSubscriptionIsNotInTheBackupStillRestoresWhole() = runTest {
        val dst = testGraph()
        dst.backup.restore(
            gzip(
                """{"version":5,"createdAtMillis":1,"sections":["TITLES"],"tables":{"subscriptions":[{"source":"youtube","creatorId":"UCa","name":"A"}],
            "mediaLinks":[{"name":"X","createdAtMillis":4,"members":[{"source":"youtube","kind":"CHANNEL","refId":"UCa","name":"A"},{"source":"rss","kind":"CHANNEL","refId":"gone","name":"Gone"}]}]}}""",
            ),
        )
        val v = dst.mediaLinkRepository.mediaLinks().first().links.single()
        assertEquals(listOf(true, false), v.members.map { it.followed })
        assertEquals(2, v.members.size)
    }

    @Test fun restoreOverALibraryKeepsUploadGapDescriptionAndTags() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(a.copy(uploadGapMillis = 86_400_000, family = "MUSIC", description = "about", tags = "music\nlive", lastRefreshMillis = 3)))
        lib.backup.restore(lib.backup.export())
        val sub = lib.db.subscriptions().get(a.source, a.creatorId)!!
        assertEquals(86_400_000, sub.uploadGapMillis)
        assertEquals("MUSIC", sub.family)
        assertEquals("about", sub.description)
        assertEquals("music\nlive", sub.tags)
        assertEquals(3, sub.lastRefreshMillis)
    }

    @Test fun aBackupRestoresUploadGapDescriptionAndTagsOnAnEmptyLibrary() = runTest {
        val src = testGraph()
        src.db.subscriptions().insertIgnore(listOf(a.copy(uploadGapMillis = 86_400_000, family = "MUSIC", description = "about", tags = "music\nlive")))
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        val sub = dst.db.subscriptions().get(a.source, a.creatorId)!!
        assertEquals(86_400_000, sub.uploadGapMillis)
        assertEquals("MUSIC", sub.family)
        assertEquals("about", sub.description)
        assertEquals("music\nlive", sub.tags)
    }

    @Test fun aBackupWithoutUploadGapDescriptionAndTagsKeepsTheLocalOnes() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(a.copy(uploadGapMillis = 86_400_000, family = "MUSIC", description = "about", tags = "music")))
        lib.backup.restore(gzip("""{"version":5,"createdAtMillis":1,"sections":["TITLES"],"tables":{"subscriptions":[{"source":"youtube","creatorId":"UCa","name":"A2"}]}}"""), RestoreMode.REPLACE)
        val sub = lib.db.subscriptions().get(a.source, a.creatorId)!!
        assertEquals("A2", sub.name)
        assertEquals(86_400_000, sub.uploadGapMillis)
        assertEquals("MUSIC", sub.family)
        assertEquals("about", sub.description)
        assertEquals("music", sub.tags)
    }

    @Test fun aBackupWithoutWhereAFollowShowsCountsAsOn() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(a.copy(showInInbox = false, showInUpcoming = false)))
        val old = gzip("""{"version":5,"createdAtMillis":1,"sections":["TITLES"],"tables":{"subscriptions":[{"source":"youtube","creatorId":"UCa","name":"A2","notifyMode":"NEVER"}]}}""")
        lib.backup.restore(old, RestoreMode.REPLACE)
        val sub = lib.db.subscriptions().get(a.source, a.creatorId)!!
        assertEquals("A2", sub.name)
        assertTrue(sub.showInInbox)
        assertTrue(sub.showInUpcoming)
    }

    @Test fun restoreReplacesBookmarks() = runTest {
        val src = testGraph()
        src.bookmarkRepository.add(PlayItem("rss", "x", ContentType.VIDEO, "X", "http://x"), 1_000, "n")
        val dst = testGraph()
        fill(dst)
        dst.backup.restore(src.backup.export(), RestoreMode.REPLACE)
        assertEquals(listOf("x"), dst.db.bookmarks().list().map { it.itemId })
    }

    @Test fun backupKeepsTheEntryOfABookmark() = runTest {
        val src = testGraph()
        val ref = EntryRef("sr", "Show", "s1", 1, 3.0)
        src.bookmarkRepository.add(PlayItem("rss", "x", ContentType.VIDEO, "X", "http://x", entry = ref), 1_000)
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        assertEquals(ref, dst.db.bookmarks().list().single().entry)
    }

    @Test fun restoreMarksMissingFiles() = runTest {
        val src = testGraph()
        src.db.downloads().upsert(download("gone", "/nonexistent/x.mp4"))
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        val d = dst.db.downloads().get("rss", "gone")!!
        assertEquals(DownloadStatus.MISSING, d.status)
        assertTrue(d.pinned)
        assertEquals(DownloadKind.ARCHIVE, d.kind)
    }

    @Test fun restoreKeepsLocalDownloads() = runTest {
        val src = testGraph()
        fill(src)
        val dst = testGraph()
        dst.db.downloads().upsert(download("X", null, DownloadStatus.QUEUED))
        dst.backup.restore(src.backup.export())
        assertEquals(setOf("X", "d1"), dst.db.downloads().list().map { it.itemId }.toSet())
    }

    @Test fun restoreReplaces() = runTest {
        val src = testGraph()
        fill(src)
        val dst = testGraph()
        dst.db.subscriptions().insertIgnore(listOf(Subscription("rss", "old", "Old")))
        dst.db.groups().insert(Group(name = "Old", position = 0))
        dst.db.settings().put(Setting("stale", "1"))
        dst.backup.restore(src.backup.export(), RestoreMode.REPLACE)
        assertEquals(setOf("A", "B"), dst.db.subscriptions().list().map { it.name }.toSet())
        assertEquals(listOf("One", "Two", "All"), dst.db.groups().list().map { it.name })
        assertNull(dst.db.settings().get("stale"))
    }

    @Test fun restoreKeepsFeedItemsOfKeptSubscriptions() = runTest {
        val src = testGraph()
        src.db.subscriptions().insertIgnore(listOf(a.copy(name = "Renamed")))
        val dst = testGraph()
        dst.db.subscriptions().insertIgnore(listOf(a, b))
        dst.db.feed().upsertAll(
            listOf(
                FeedItem(a.source, "ia", a.creatorId, "A", ContentType.VIDEO, "ia", "http://ia", fetchedAtMillis = 1),
                FeedItem(b.source, "ib", b.creatorId, "B", ContentType.VIDEO, "ib", "http://ib", fetchedAtMillis = 1),
            ),
        )
        dst.backup.restore(src.backup.export(), RestoreMode.REPLACE)
        assertEquals(listOf("ia"), dst.db.feed().observe().first().map { it.itemId })
        assertEquals("Renamed", dst.db.subscriptions().get(a.source, a.creatorId)?.name)
    }

    @Test fun anExportRefusesWhatARestoreWouldRefuse() = runTest {
        assertEquals(512 * 1024 * 1024, MAX_BACKUP_BYTES)
        val settings = BackupTables.all.filter { it.name == "settings" }
        suspend fun written(maxBytes: Int) = writeBackup(0, setOf(BackupSection.SETTINGS), settings, maxBytes) { _, out ->
            out.whole(MapSerializer(String.serializer(), String.serializer()), mapOf("k" to "a".repeat(20_000)))
        }
        assertFailsWith<BackupRejected> { written(maxBytes = 20_000) }
        assertEquals(BACKUP_VERSION, releasedDecode(written(maxBytes = 21_000)).version)
    }

    @Test fun aBackupOverTheOldCapIsWritten() = runTest {
        val text = "a".repeat(1024 * 1024)
        val bytes = writeBackup(0, setOf(BackupSection.SETTINGS), BackupTables.all.filter { it.name == "settings" }) { _, out ->
            out.rows(String.serializer(), flow { repeat(65) { emit(listOf(text)) } })
        }
        assertTrue(independentGunzipSize(bytes) > 64L * 1024 * 1024)
    }

    @Test fun decodeRefusesAboveItsCap() = runTest {
        val bytes = gzipOf("""{"version":5,"createdAtMillis":0,"sections":["SETTINGS"],"tables":{"settings":{"k":"${"a".repeat(2 * 1024 * 1024)}"}}}""")
        assertFailsWith<BackupRejected> { openBackup(bytes, maxBytes = 1 shl 20) }
        assertEquals(listOf("settings"), openBackup(bytes).tables.map { it.name })
    }

    @Test fun decodeStreamsAndFailsAtTheBadTokenNotTheCap() = runTest {
        val payload = Buffer().writeUtf8("""{"version": """ + BACKUP_VERSION + ", ]")
        val spaces = ByteArray(1 shl 20) { ' '.code.toByte() }
        repeat(8) { _ -> payload.write(spaces) }
        val e = assertFailsWith<BackupRejected> { openBackup(gzipBytes(payload.readByteArray()), maxBytes = 1 shl 20) }
        assertTrue(e.message!!.startsWith("Unreadable backup"), e.message)
    }

    @Test fun decodeRefusesAHeaderCrcOverAnEmptyExtraField() = runTest {
        // ID1 ID2 CM, FLG = FHCRC | FEXTRA, MTIME, XFL, OS, then XLEN 0 and nothing else: the nightly fuzz finding of #1222
        val header = byteArrayOf(0x1f, 0x8b.toByte(), 0x08, 0x06, 0, 0, 0, 0, 0, 0xff.toByte(), 0, 0)
        val e = assertFailsWith<BackupRejected> { openBackup(header) }
        assertEquals("Not a gzip backup file", e.message)
    }

    @Test fun decodeRefusesDeepNesting() = runTest {
        assertFailsWith<BackupRejected> { openBackup(gzipBytes(ByteArray(100_000) { '['.code.toByte() })) }
    }

    @Test fun rejectsBadInput() = runTest {
        val lib = testGraph()
        fill(lib)
        val before = snapshot(lib)
        val out = gzipOf("""{"version":99,"createdAtMillis":0,"sections":[],"tables":{}}""")
        assertFailsWith<BackupRejected> { lib.backup.restore(out) }
        assertFailsWith<BackupRejected> { lib.backup.restore("not gzip".encodeToByteArray()) }
        assertEquals(before, snapshot(lib))
    }

    @Test fun aRejectedBackupKeepsItsCause() = runTest {
        val lib = testGraph()
        val notGzip = assertFailsWith<BackupRejected> { lib.backup.restore("not gzip".encodeToByteArray()) }
        assertTrue(notGzip.cause != null)
        val out = gzipOf("{")
        val notJson = assertFailsWith<BackupRejected> { lib.backup.restore(out) }
        assertTrue(notJson.cause != null)
    }

    @Test fun deviceKeysNeverTravel() = runTest {
        val src = testGraph()
        src.db.settings().put(Setting("device.a", "1"))
        src.db.settings().put(Setting("a", "1"))
        val out = gzipOf("""{"version":5,"createdAtMillis":0,"sections":["SETTINGS"],"tables":{"settings":{"device.b":"1","b":"1"}}}""")
        assertTrue(src.backup.export().let { b -> testGraph().also { it.backup.restore(b) }.db.settings().list().none { PrefScope.of(it.key) == PrefScope.DEVICE } })
        src.backup.restore(out)
        assertNull(src.db.settings().get("device.b"))
        assertEquals("1", src.db.settings().get("b"))
    }

    private fun autoLib(clock: () -> Long) = TestGraph(
        Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(),
        scope = CoroutineScope(UnconfinedTestDispatcher()),
        clock = clock,
    )

    private fun oldCopies(n: Int = 12) = (1..n).associate { ("tyba-backup-2026-01-" + it.toString().padStart(2, '0') + "-1200.json.gz") to byteArrayOf(1) }

    @Test fun autoBackupFollowsTheInterval() = runTest {
        var now = 1_000_000L
        val lib = autoLib { now }
        val folder = MemoryBackupFolder()
        assertFalse(lib.backup.autoBackupIfDue(folder))
        lib.prefs.set(AutoBackupFolderPref, "f")
        assertTrue(lib.backup.autoBackupIfDue(folder))
        now += AutoBackupInterval.HOURS_24.millis - 1
        assertFalse(lib.backup.autoBackupIfDue(folder))
        now += 1
        assertTrue(lib.backup.autoBackupIfDue(folder))
        assertTrue(folder.files.keys.all { it.matches(Regex("tyba-backup-\\d{4}-\\d\\d-\\d\\d-\\d{4}Z\\.json\\.gz")) })
        lib.prefs.set(AutoBackupIntervalPref, AutoBackupInterval.HOURS_6)
        now += AutoBackupInterval.HOURS_6.millis
        assertTrue(lib.backup.autoBackupIfDue(folder))
        now += AutoBackupInterval.WEEK.millis
        val last = lib.prefs.prefValue(AutoBackupLastPref)
        folder.failWrite = true
        assertFailsWith<IllegalStateException> { lib.backup.autoBackupIfDue(folder) }
        assertEquals(last, lib.prefs.prefValue(AutoBackupLastPref))
    }

    @Test fun autoBackupKeepsTheNewestCopies() = runTest {
        val lib = autoLib { 1_800_000_000_000L }
        lib.prefs.set(AutoBackupFolderPref, "f")
        val others = listOf("notes.txt", "tyba-backup-old.json.gz", "my-tyba-backup-2026-01-01-0000.json.gz")
        val folder = MemoryBackupFolder((oldCopies() + others.associateWith { byteArrayOf(2) }).toMutableMap())
        assertTrue(lib.backup.autoBackupIfDue(folder))
        val kept = folder.files.keys.filter { it.matches(Regex("tyba-backup-\\d{4}-.*")) && it != "tyba-backup-old.json.gz" }
        assertEquals(10, kept.size)
        assertTrue(kept.contains(backupFileName(1_800_000_000_000L)))
        assertTrue("tyba-backup-2026-01-12-1200.json.gz" in kept)
        assertFalse("tyba-backup-2026-01-03-1200.json.gz" in kept)
        assertTrue(others.all { it in folder.files })
    }

    @Test fun aFailedAutoBackupWaitsOneInterval() = runTest {
        var now = 1_000_000L
        val lib = autoLib { now }
        lib.prefs.set(AutoBackupFolderPref, "f")
        val folder = MemoryBackupFolder(failWrite = true)
        assertFailsWith<IllegalStateException> { lib.backup.autoBackupIfDue(folder) }
        assertNull(lib.prefs.prefValue(AutoBackupLastPref))
        folder.failWrite = false
        now += AutoBackupInterval.HOURS_24.millis - 1
        assertFalse(lib.backup.autoBackupIfDue(folder))
        assertTrue(folder.files.isEmpty())
        now += 1
        assertTrue(lib.backup.autoBackupIfDue(folder))
    }

    @Test fun anErrorWhileWritingAnAutoBackupIsRecordedAsATryToo() = runTest {
        val lib = autoLib { 1_000_000L }
        lib.prefs.set(AutoBackupFolderPref, "f")
        val folder = object : AutoBackupFolder {
            override suspend fun write(name: String, bytes: ByteArray): Unit = throw WriteError()

            override suspend fun list(): List<String> = emptyList()

            override suspend fun delete(name: String) = Unit
        }
        assertFailsWith<WriteError> { lib.backup.autoBackupIfDue(folder) }
        assertEquals("1000000", lib.prefs.prefValue(AutoBackupTriedPref), "the try is recorded, or a backup that always fails with an Error would end every launch")
        assertNull(lib.prefs.prefValue(AutoBackupLastPref))
        assertFalse(lib.backup.autoBackupIfDue(folder))
    }

    @Test fun aFailedWritePrunesNothing() = runTest {
        val lib = autoLib { 1_000_000L }
        lib.prefs.set(AutoBackupFolderPref, "f")
        val folder = MemoryBackupFolder(oldCopies().toMutableMap(), failWrite = true)
        assertFailsWith<IllegalStateException> { lib.backup.autoBackupIfDue(folder) }
        assertEquals(12, folder.files.size)
    }

    @Test fun aFailedPruneStillCountsAsABackup() = runTest {
        for (mode in listOf("delete", "list")) {
            val lib = autoLib { 1_000_000L }
            lib.prefs.set(AutoBackupFolderPref, "f")
            val folder = MemoryBackupFolder(oldCopies().toMutableMap(), failDelete = mode == "delete", failList = mode == "list")
            assertTrue(lib.backup.autoBackupIfDue(folder))
            assertTrue(backupFileName(1_000_000L) in folder.files)
            assertEquals("1000000", lib.prefs.prefValue(AutoBackupLastPref))
        }
    }

    @Test fun autoBackupUsesItsOwnSections() = runTest {
        val lib = autoLib { 1_000_000L }
        lib.prefs.set(AutoBackupFolderPref, "f")
        lib.prefs.set(AutoBackupSectionsPref, setOf(BackupSection.PLAYLISTS))
        val folder = MemoryBackupFolder()
        assertTrue(lib.backup.autoBackupIfDue(folder))
        assertEquals(setOf(BackupSection.PLAYLISTS), lib.backup.previewRestore(folder.files.values.single()).sections)
    }

    @Test fun theSectionsPrefNeverHoldsSecrets() {
        assertEquals(setOf(BackupSection.TITLES), AutoBackupSectionsPref.decode("SECRETS,TITLES"))
        assertNull(AutoBackupSectionsPref.decode(""))
        assertNull(AutoBackupSectionsPref.decode("NOPE"))
        assertEquals(DEFAULT_BACKUP_SECTIONS, AutoBackupSectionsPref.default)
    }

    @Test fun backupsToPruneKeepsTheNewestMatchingNames() {
        val names = listOf("tyba-backup-2026-01-02-1200.json.gz", "x.txt", "tyba-backup-2026-01-03-1200.json.gz", "tyba-backup-2026-01-01-1200.json.gz")
        assertEquals(listOf("tyba-backup-2026-01-02-1200.json.gz", "tyba-backup-2026-01-01-1200.json.gz"), backupsToPrune(names, 1))
        assertEquals(emptyList(), backupsToPrune(names, 30))
    }

    @Test fun backupFileNamesAreUtc() {
        assertEquals("tyba-backup-1970-01-01-0000Z.json.gz", backupFileName(0))
    }

    @Test fun pruningReadsOldNamesInTheDeviceZoneAndNewOnesAsUtc() {
        val berlin = kotlinx.datetime.TimeZoneContext.System.get("Europe/Berlin")
        val old = "tyba-backup-2026-07-01-1400.json.gz"
        val new = "tyba-backup-2026-07-01-1300Z.json.gz"
        assertEquals(listOf(old), backupsToPrune(listOf(old, new), 1, berlin))
        val ny = kotlinx.datetime.TimeZoneContext.System.get("America/New_York")
        val early = "tyba-backup-2026-11-01-0530Z.json.gz"
        val late = "tyba-backup-2026-11-01-0645Z.json.gz"
        assertEquals(listOf(early), backupsToPrune(listOf(early, late), 1, ny))
        assertEquals(emptyList(), backupsToPrune(listOf("notes.txt", "tyba-backup-old.json.gz"), 0, ny))
    }

    private fun chapter(id: String, path: String?, done: Int = 4, count: Int? = 4) = DownloadEntry(
        "rss", id, ContentType.COMIC, "Ch", "http://c", kind = DownloadKind.MANUAL, status = DownloadStatus.DONE, path = path,
        sizeBytes = 8, pagesDone = done, pageCount = count, createdAtMillis = 1, completedAtMillis = 2,
    )

    @Test fun aChapterBackupCarriesItsPageCountsAndIsDoneWhileItsFolderExists() = runTest {
        val folder = tempDirectory("tyba-ch")
        val src = testGraph()
        src.db.downloads().upsert(chapter("here", folder.toString()))
        src.db.downloads().upsert(chapter("empty", ""))
        src.db.downloads().upsert(chapter("gone", "/nonexistent/chapter", done = 3, count = 7))
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        val here = dst.db.downloads().get("rss", "here")!!
        assertEquals(DownloadStatus.DONE, here.status)
        assertEquals(4 to 4, here.pagesDone to here.pageCount)
        assertEquals(DownloadStatus.MISSING, dst.db.downloads().get("rss", "empty")!!.status)
        val gone = dst.db.downloads().get("rss", "gone")!!
        assertEquals(DownloadStatus.MISSING, gone.status)
        assertEquals(3 to 7, gone.pagesDone to gone.pageCount)
    }

    @Test fun aMalformedDownloadPathRestoresAsMissingWithoutAbortingTheRestore() = runTest {
        val src = testGraph()
        src.db.downloads().upsert(download("bad", "/tmp/tyba\u0000bad.mp4"))
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        assertEquals(DownloadStatus.MISSING, dst.db.downloads().get("rss", "bad")!!.status)
    }

    @Test fun aDownloadPathThatIsADanglingSymlinkRestoresAsMissing() = runTest {
        val dir = tempDirectory("tyba-link")
        val link = dir / "video.mp4"
        createSymbolicLink(link, dir / "gone.mp4")
        try {
            val src = testGraph()
            src.db.downloads().upsert(download("dangling", link.toString()))
            val dst = testGraph()
            dst.backup.restore(src.backup.export())
            assertEquals(DownloadStatus.MISSING, dst.db.downloads().get("rss", "dangling")!!.status)
        } finally {
            link.deleteQuietly()
            dir.deleteQuietly()
        }
    }
}
