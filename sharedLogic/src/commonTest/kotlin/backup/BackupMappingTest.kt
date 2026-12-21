package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Grant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupBan
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PartProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SmartExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WatchSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.RuleField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SmartChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.SmartRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.TitleCondition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.TitleOp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempFile
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val SIZES = listOf(SizedImage("http://t/320", 320, 180), SizedImage("http://t/1280", 1280))

private val VALID_KEY = kotlin.io.encoding.Base64.encode(ByteArray(32) { it.toByte() })

class BackupMappingTest {
    @Test fun roundTripEveryColumn() = runTest {
        val src = testGraph()
        val file = tempFile("tyba-dl", ".mp4")
        val a = Subscription("rss", "ca", "A", url = "http://a", avatar = "av", addedAtMillis = 11, lastRefreshMillis = 99, lastError = "err", alwaysArchiveSinceMillis = 12, category = "cat", uploadGapMillis = 5_000, family = "MUSIC", description = "about", tags = "x\ny", showInInbox = false)
        val b = Subscription("youtube", "cb", "B", addedAtMillis = 13)
        src.db.subscriptions().insertIgnore(listOf(a, b))
        val g = src.db.groups().insert(Group(name = "G", position = 3, types = setOf(ContentType.MUSIC, ContentType.VIDEO), sources = setOf("rss", "youtube"), allChannels = true, autoCategory = "ac", ruleFields = setOf(RuleField.NAME, RuleField.TAGS), ruleText = "lo-?fi", ruleRegex = true))
        src.db.groups().addMembers(listOf(GroupMember(g, a.source, a.creatorId), GroupMember(g, b.source, b.creatorId)))
        src.db.groups().addBans(listOf(GroupBan(g, b.source, b.creatorId)))
        val linked = src.mediaLinkRepository.newMediaLink(b.asMember(), a.asMember())
        src.mediaLinkRepository.addToMediaLink(linked, NewMember(MemberKey("manga.ext", SubscriptionKind.SERIES, "m"), "M", "mav", "http://m", ContentType.COMIC))
        src.mediaLinkRepository.renameMediaLink(linked, "AB")
        src.mediaLinkRepository.setPreferredSource(linked, "rss")
        src.db.extensions().insertRepos(listOf(Repo("https://repo/index.json", VALID_KEY, addedAtMillis = 77)))
        src.db.extensions().addGrants(listOf(Grant("ext", "example.com")))
        src.db.settings().put(Setting("theme", "dark"))
        src.db.settings().put(Setting("device.x", "1"))
        src.db.history().upsert(HistoryEntry("rss", "h", ContentType.MUSIC, "H", "http://h", "hc", "hn", "ht", 21, 22, 23, true, "p", 2, 3, "episodes", "dev", "Desk", thumbnails = SIZES))
        src.db.watchSessions().upsert(WatchSession("rss", "h", ContentType.MUSIC, "H", "hc", "hn", 24, 25, 26, "dev", "Desk"))
        src.db.partProgress().upsert(PartProgress("rss", "h", "p", 31, 32, true, 33))
        src.db.downloads().upsert(
            DownloadEntry(
                "rss", "d", ContentType.MUSIC, "D", "http://d", "dc", "dn", "dt", 41, DownloadKind.ARCHIVE, DownloadStatus.DONE, true, 720, true, file.toString(), 42,
                downloadedBytes = 43, totalBytes = 44, attempts = 3, retryAtMillis = 45, error = "e", detailJson = "{1}", subtitlesJson = "[2]", createdAtMillis = 46, completedAtMillis = 47, thumbnails = SIZES,
            ),
        )
        src.db.playlists().insert(Playlist(name = "Synced", createdAtMillis = 51, remoteSource = "youtube", remoteId = "PL", syncedAtMillis = 52, remoteCreatorId = "uc", remoteCreatorName = "own", remoteCreatorAvatar = "http://av"))
        src.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, PlayItem("rss", "pi", ContentType.MUSIC, "PI", "http://pi", "pc", "pn", "pt", 61, thumbnails = SIZES))
        src.bookmarkRepository.add(PlayItem("rss", "bk", ContentType.MUSIC, "B", "http://b", thumbnail = "bt", thumbnails = SIZES), 5, "n")
        src.queueRepository.enqueue(PlayItem("rss", "qu", ContentType.MUSIC, "Q", "http://q", thumbnail = "qt", thumbnails = SIZES))
        src.db.updates().insertIgnore(listOf(UpdateEntry("rss", "up", "uc", "un", ContentType.MUSIC, "U", "http://u", "ut", 7, 8, 9, thumbnails = SIZES)))
        src.playlistRepository.ensureBuiltins()
        val rules = SmartRules(setOf(SmartChannel("rss", "ca")), setOf(ContentType.VIDEO), listOf(TitleCondition(TitleOp.REGEX, "ep\\.? ?\\d+", negate = true)), 60, 3600)
        val smart = src.db.playlists().insert(Playlist(name = "Smart", createdAtMillis = 53, rules = rules))
        src.db.playlists().insertExclusions(listOf(SmartExclusion(smart, "rss", "gone")))
        src.db.playlists().insertFolder(PlaylistFolder(name = "Empty", createdAtMillis = 70))
        val folder = src.db.playlists().insertFolder(PlaylistFolder(name = "F", createdAtMillis = 71))
        src.playlistRepository.setInFolder(folder, smart, true)
        src.playlistRepository.setInFolder(folder, src.playlistRepository.builtinPlaylist(BuiltinPlaylist.LIKED).id, true)

        src.db.pendingProgress().insertAll(listOf(PendingProgress("rss", "sr", "/c/1?x=1", 1.5, "C1", true, 3, 81)))
        src.db.trackerRecords().upsertAll(listOf(TrackerRecord("rss", "sr", "anilist", "r1", 5, "T", "http://t", 2, 7.5, 12.0, 30, "2020-01-02", "2021-03-04", 82)))
        val dst = testGraph()
        val t0 = src.clock()
        dst.restoreTrustingRepos(src.backup.export())

        assertEquals(src.db.subscriptions().list().map { it.copy(lastRefreshMillis = null, lastError = null) }, dst.db.subscriptions().list())
        assertEquals(src.db.groups().list().map { it.copy(id = 0) }, dst.db.groups().list().map { it.copy(id = 0) })
        suspend fun members(l: TestGraph) = run {
            val gs = l.db.groups()
            val all = gs.listMembers()
            gs.list().flatMap { x -> all.filter { it.groupId == x.id }.map { Triple(x.name, it.source, it.creatorId) } }.toSet()
        }
        assertEquals(members(src), members(dst))
        assertEquals(setOf(Triple("G", "rss", "ca"), Triple("G", "youtube", "cb")), members(dst))
        assertEquals(listOf(b.source to b.creatorId), dst.db.groups().listBans().map { it.source to it.creatorId })
        assertEquals(src.mediaLinkRepository.mediaLinks().first().links.map { it.link.copy(id = 0) }, dst.mediaLinkRepository.mediaLinks().first().links.map { it.link.copy(id = 0) })
        assertEquals(src.mediaLinkRepository.mediaLinks().first().links.flatMap { v -> v.members.map { it.member.copy(linkId = 0) } }, dst.mediaLinkRepository.mediaLinks().first().links.flatMap { v -> v.members.map { it.member.copy(linkId = 0) } })
        assertEquals(src.db.extensions().listRepos().map { it.copy(addedAtMillis = t0) }, dst.db.extensions().listRepos().map { it.copy(addedAtMillis = t0) })
        assertEquals(t0, dst.db.extensions().listRepos().single { it.url == "https://repo/index.json" }.addedAtMillis)
        assertEquals(src.db.extensions().listGrants(), dst.db.extensions().listGrants())
        assertEquals(src.db.settings().list().filter { !it.key.startsWith("device.") }, dst.db.settings().list())
        assertNull(dst.db.settings().get("device.x"))
        assertEquals(src.db.history().list(), dst.db.history().list())
        assertEquals(listOf(SIZES), dst.db.history().list().map { it.thumbnails })
        assertEquals(listOf(SIZES), dst.db.downloads().list().map { it.thumbnails })
        assertEquals(listOf(SIZES), dst.db.bookmarks().list().map { it.thumbnails })
        assertEquals(listOf(SIZES), dst.db.queue().list().map { it.thumbnails })
        assertEquals(listOf(SIZES), dst.db.updates().list().map { it.thumbnails })
        assertEquals(src.db.pendingProgress().list(), dst.db.pendingProgress().list())
        assertEquals(src.db.trackerRecords().list(), dst.db.trackerRecords().list())
        assertEquals(src.db.partProgress().list(), dst.db.partProgress().list())
        assertEquals(src.db.watchSessions().list(), dst.db.watchSessions().list())
        assertEquals(src.db.downloads().list().map { it.copy(downloadedBytes = 0, totalBytes = null, attempts = 0, retryAtMillis = 0, error = null) }, dst.db.downloads().list())
        assertEquals(src.db.playlists().list().map { it.copy(id = 0) }, dst.db.playlists().list().map { it.copy(id = 0) })
        suspend fun entries(l: TestGraph) = l.db.playlists().listEntries().map { e ->
            val p = l.db.playlists().get(e.playlistId)!!
            (p.builtin?.name ?: p.name) to e.copy(playlistId = 0)
        }.toSet()
        assertEquals(entries(src), entries(dst))
        assertTrue(entries(dst).isNotEmpty())
        assertEquals(listOf(SIZES), dst.db.playlists().listEntries().map { it.thumbnails })
        assertEquals(src.db.playlists().listFolders().map { it.copy(id = 0) }, dst.db.playlists().listFolders().map { it.copy(id = 0) })
        suspend fun tagged(l: TestGraph) = l.playlistRepository.playlistFolders().first().flatMap { f -> f.playlistIds.map { f.folder.name to l.db.playlists().get(it)!!.name } }.toSet()
        assertEquals(setOf("F" to "Liked", "F" to "Smart"), tagged(dst))
        suspend fun excluded(l: TestGraph) = l.db.playlists().listExclusions().map { l.db.playlists().get(it.playlistId)!!.name to it.itemId }
        assertEquals(excluded(src), excluded(dst))
    }
}
