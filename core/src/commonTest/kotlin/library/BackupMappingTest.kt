package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

private val VALID_KEY = kotlin.io.encoding.Base64.encode(ByteArray(32) { it.toByte() })

class BackupMappingTest {
    /** table -> columns of the newest Room schema; the jvm test task runs in core/. */
    private fun schema(): Map<String, Set<String>> {
        val dir = File("schemas/io.gitlab.marcosfariasdev.tyba.core.library.TybaDatabase")
        if (!dir.isDirectory) fail("schema folder not found at ${dir.absolutePath} (working directory ${System.getProperty("user.dir")}, expected core/)")
        val newest = dir.listFiles()!!.maxBy { it.nameWithoutExtension.toInt() }
        val entities = Json.parseToJsonElement(newest.readText()).jsonObject["database"]!!.jsonObject["entities"]!!.jsonArray
        return entities.associate { e ->
            val o = e.jsonObject
            o["tableName"]!!.jsonPrimitive.content to o["fields"]!!.jsonArray.map { it.jsonObject["columnName"]!!.jsonPrimitive.content }.toSet()
        }
    }

    @Test fun everyColumnIsMappedOrExcluded() {
        val tables = schema()
        val backed = BACKED_UP.associateBy { it.table }
        for (t in tables.keys) {
            val n = (if (t in backed) 1 else 0) + (if (t in NOT_BACKED_UP) 1 else 0)
            assertEquals(1, n, "table $t must be in exactly one of BACKED_UP / NOT_BACKED_UP")
        }
        for (t in backed.keys + NOT_BACKED_UP.keys) assertTrue(t in tables, "table $t is listed in Backup.kt but not in the schema")
        for ((t, m) in backed) {
            val cols = tables.getValue(t)
            for (c in m.mapped intersect m.excluded.keys) fail("$t.$c is both mapped and excluded")
            for (c in cols - m.mapped - m.excluded.keys) fail("$t.$c is neither mapped nor excluded")
            for (c in m.mapped + m.excluded.keys - cols) fail("$t.$c is listed in Backup.kt but not in the schema")
        }
    }

    @Test fun roundTripEveryColumn() = runTest {
        val src = testLibrary()
        val file = File.createTempFile("tyba-dl", ".mp4").apply { deleteOnExit() }
        val a = Subscription("rss", "ca", "A", url = "http://a", avatar = "av", addedAtMillis = 11, lastRefreshMillis = 99, lastError = "err", alwaysArchiveSinceMillis = 12, category = "cat")
        val b = Subscription("youtube", "cb", "B", addedAtMillis = 13)
        src.db.subscriptions().insertIgnore(listOf(a, b))
        val g = src.db.groups().insert(Group(name = "G", position = 3, types = setOf(ContentType.MUSIC, ContentType.VIDEO), sources = setOf("rss", "youtube"), allChannels = true, autoCategory = "ac"))
        src.db.groups().addMembers(listOf(GroupMember(g, a.source, a.creatorId), GroupMember(g, b.source, b.creatorId)))
        val linked = src.db.creators().insert(LinkedCreator(name = "AB", avatarSource = b.source, avatarCreatorId = b.creatorId, createdAtMillis = 14))
        src.db.creators().putMembers(listOf(LinkedMember(linked, b.source, b.creatorId, 0), LinkedMember(linked, a.source, a.creatorId, 1)))
        src.db.extensions().insertRepos(listOf(Repo("http://repo", VALID_KEY, addedAtMillis = 77)))
        src.db.extensions().addGrants(listOf(Grant("ext", "example.com")))
        src.db.settings().put(Setting("theme", "dark"))
        src.db.settings().put(Setting("device.x", "1"))
        src.db.history().upsert(HistoryEntry("rss", "h", ContentType.MUSIC, "H", "http://h", "hc", "hn", "ht", 21, 22, 23, true, "p", 2, 3, "episodes"))
        src.db.partProgress().upsert(PartProgress("rss", "h", "p", 31, 32, true, 33))
        src.db.downloads().upsert(DownloadEntry(
            "rss", "d", ContentType.MUSIC, "D", "http://d", "dc", "dn", "dt", 41, DownloadKind.ARCHIVE, DownloadStatus.DONE, true, 720, true, file.path, 42,
            downloadedBytes = 43, totalBytes = 44, attempts = 3, retryAtMillis = 45, error = "e", detailJson = "{1}", subtitlesJson = "[2]", createdAtMillis = 46, completedAtMillis = 47,
        ))
        src.db.playlists().insert(Playlist(name = "Synced", createdAtMillis = 51, remoteSource = "youtube", remoteId = "PL", syncedAtMillis = 52, remoteCreatorId = "uc", remoteCreatorName = "own", remoteCreatorAvatar = "http://av"))
        src.toggleBuiltin(BuiltinPlaylist.LIKED, PlayItem("rss", "pi", ContentType.MUSIC, "PI", "http://pi", "pc", "pn", "pt", 61))
        src.ensureBuiltins()
        val rules = SmartRules(setOf(SmartChannel("rss", "ca")), setOf(ContentType.VIDEO), listOf(TitleCondition(TitleOp.REGEX, "ep\\.? ?\\d+", negate = true)), 60, 3600)
        val smart = src.db.playlists().insert(Playlist(name = "Smart", createdAtMillis = 53, rules = rules))
        src.db.playlists().insertExclusions(listOf(SmartExclusion(smart, "rss", "gone")))
        src.db.playlists().insertFolder(PlaylistFolder(name = "Empty", createdAtMillis = 70))
        val folder = src.db.playlists().insertFolder(PlaylistFolder(name = "F", createdAtMillis = 71))
        src.setInFolder(folder, smart, true)
        src.setInFolder(folder, src.builtinPlaylist(BuiltinPlaylist.LIKED).id, true)

        val dst = testLibrary()
        val t0 = src.clock()
        dst.restoreBackup(src.exportBackup())

        assertEquals(src.db.subscriptions().list().map { it.copy(lastRefreshMillis = null, lastError = null) }, dst.db.subscriptions().list())
        assertEquals(src.db.groups().list().map { it.copy(id = 0) }, dst.db.groups().list().map { it.copy(id = 0) })
        suspend fun members(l: Library) = run {
        val gs = l.db.groups()
        val all = gs.listMembers()
        gs.list().flatMap { x -> all.filter { it.groupId == x.id }.map { Triple(x.name, it.source, it.creatorId) } }.toSet()
    }
        assertEquals(members(src), members(dst))
        assertEquals(setOf(Triple("G", "rss", "ca"), Triple("G", "youtube", "cb")), members(dst))
        assertEquals(src.db.creators().list().map { it.copy(id = 0) }, dst.db.creators().list().map { it.copy(id = 0) })
        assertEquals(src.db.creators().listMembers().map { it.copy(linkId = 0) }, dst.db.creators().listMembers().map { it.copy(linkId = 0) })
        assertEquals(src.db.extensions().listRepos().map { it.copy(addedAtMillis = t0) }, dst.db.extensions().listRepos().map { it.copy(addedAtMillis = t0) })
        assertEquals(t0, dst.db.extensions().listRepos().single { it.url == "http://repo" }.addedAtMillis)
        assertEquals(src.db.extensions().listGrants(), dst.db.extensions().listGrants())
        assertEquals(src.db.settings().list().filter { !it.key.startsWith("device.") }, dst.db.settings().list())
        assertNull(dst.db.settings().get("device.x"))
        assertEquals(src.db.history().list(), dst.db.history().list())
        assertEquals(src.db.partProgress().list(), dst.db.partProgress().list())
        assertEquals(src.db.downloads().list().map { it.copy(downloadedBytes = 0, totalBytes = null, attempts = 0, retryAtMillis = 0, error = null) }, dst.db.downloads().list())
        assertEquals(src.db.playlists().list().map { it.copy(id = 0) }, dst.db.playlists().list().map { it.copy(id = 0) })
        suspend fun entries(l: Library) = l.db.playlists().listEntries().map { e ->
        val p = l.db.playlists().get(e.playlistId)!!
        (p.builtin?.name ?: p.name) to e.copy(playlistId = 0)
    }.toSet()
        assertEquals(entries(src), entries(dst))
        assertTrue(entries(dst).isNotEmpty())
        assertEquals(src.db.playlists().listFolders().map { it.copy(id = 0) }, dst.db.playlists().listFolders().map { it.copy(id = 0) })
        suspend fun tagged(l: Library) = l.playlistFolders().first().flatMap { f -> f.playlistIds.map { f.folder.name to l.db.playlists().get(it)!!.name } }.toSet()
        assertEquals(setOf("F" to "Liked", "F" to "Smart"), tagged(dst))
        suspend fun excluded(l: Library) = l.db.playlists().listExclusions().map { l.db.playlists().get(it.playlistId)!!.name to it.itemId }
        assertEquals(excluded(src), excluded(dst))
    }
}
