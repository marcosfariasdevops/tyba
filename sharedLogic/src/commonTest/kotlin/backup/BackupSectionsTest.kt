package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.QueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RestoreMode
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BackupSectionsTest {
    private fun gzip(text: String): ByteArray = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.encodeToByteArray()) } }.toByteArray()

    private val sub = Subscription(RSS_SOURCE, "http://a", "A", url = "http://a")
    private fun hist(id: String, at: Long, pos: Long = 0) = HistoryEntry("rss", id, ContentType.VIDEO, id, "http://$id", positionMillis = pos, lastWatchedAtMillis = at)
    private fun work(id: String, at: Long, notes: String = "") = TrackedWork("rss", id, ContentType.VIDEO, id, notes = notes, addedAtMillis = 1, updatedAtMillis = at)
    private fun update(id: String, read: Long?) = UpdateEntry("rss", id, "c", "C", ContentType.VIDEO, id, "http://$id", roundAtMillis = 5, readAtMillis = read)
    private fun queued(id: String, position: Int, current: Boolean = false) = QueueEntry(position = position, source = "rss", itemId = id, type = ContentType.VIDEO, title = id, url = "http://$id", current = current)

    @Test fun anExportHoldsOnlyThePickedSectionsAndARestoreTouchesNothingElse() = runTest {
        val src = testGraph()
        src.db.subscriptions().insertIgnore(listOf(sub))
        src.playlistRepository.addToPlaylist(src.playlistRepository.createPlaylist("Mix"), PlayItem("rss", "p1", ContentType.VIDEO, "P1", "http://p1"))
        val bytes = src.backup.export(setOf(BackupSection.PLAYLISTS))
        val dst = testGraph()
        dst.db.subscriptions().insertIgnore(listOf(Subscription(RSS_SOURCE, "http://b", "B")))
        val preview = dst.backup.previewRestore(bytes)
        assertEquals(setOf(BackupSection.PLAYLISTS), preview.sections)
        dst.backup.restore(preview, mode = RestoreMode.REPLACE)
        assertEquals(listOf("B"), dst.db.subscriptions().list().map { it.name })
        assertEquals(setOf("p1"), dst.db.playlists().listEntries().map { it.itemId }.toSet())
    }

    @Test fun anUntickedSectionIsNotRestored() = runTest {
        val src = testGraph()
        src.db.subscriptions().insertIgnore(listOf(sub))
        src.db.history().upsert(hist("h", 9))
        val dst = testGraph()
        dst.backup.restore(dst.backup.previewRestore(src.backup.export()), sections = setOf(BackupSection.HISTORY))
        assertEquals(emptyList(), dst.db.subscriptions().list())
        assertEquals(listOf("h"), dst.db.history().list().map { it.itemId })
    }

    @Test fun mergeKeepsTheNewerHistoryProgressAndTrackedRow() = runTest {
        val src = testGraph()
        src.db.history().insertAll(listOf(hist("old", 5, pos = 1), hist("new", 20, pos = 2), hist("only", 3)))
        src.db.tracked().insertAll(listOf(work("w1", 5, "backup"), work("w2", 50, "backup")))
        val dst = testGraph()
        dst.db.history().insertAll(listOf(hist("old", 10, pos = 9), hist("new", 10, pos = 9)))
        dst.db.tracked().insertAll(listOf(work("w1", 10, "local"), work("w2", 10, "local")))
        dst.backup.restore(src.backup.export())
        val h = dst.db.history().list().associateBy { it.itemId }
        assertEquals(9, h.getValue("old").positionMillis)
        assertEquals(2, h.getValue("new").positionMillis)
        assertEquals(setOf("old", "new", "only"), h.keys)
        val t = dst.db.tracked().list().associateBy { it.seriesId }
        assertEquals("local", t.getValue("w1").notes)
        assertEquals("backup", t.getValue("w2").notes)
    }

    @Test fun mergeJoinsGroupsAndPlaylistsOfTheSameNameAndASecondMergeChangesNothing() = runTest {
        val b = Subscription(RSS_SOURCE, "http://b", "B")
        val src = testGraph()
        src.db.subscriptions().insertIgnore(listOf(sub, b))
        val g = src.db.groups().insert(Group(name = "News", position = 0))
        src.db.groups().addMembers(listOf(GroupMember(g, sub.source, sub.creatorId)))
        src.playlistRepository.addToPlaylist(src.playlistRepository.createPlaylist("Mix"), PlayItem("rss", "p2", ContentType.VIDEO, "P2", "http://p2"))
        val bytes = src.backup.export()
        val dst = testGraph()
        dst.db.subscriptions().insertIgnore(listOf(b))
        val local = dst.db.groups().insert(Group(name = "news", position = 0, allChannels = false))
        dst.db.groups().addMembers(listOf(GroupMember(local, b.source, b.creatorId)))
        val mix = dst.playlistRepository.createPlaylist("MIX")
        dst.playlistRepository.addToPlaylist(mix, PlayItem("rss", "p1", ContentType.VIDEO, "P1", "http://p1"))
        dst.backup.restore(bytes)
        dst.backup.restore(bytes)
        assertEquals(listOf("news"), dst.db.groups().list().map { it.name })
        assertEquals(setOf("http://a", "http://b"), dst.db.groups().membersOf(local).map { it.creatorId }.toSet())
        assertEquals(listOf("p1", "p2"), dst.db.playlists().entries(mix).map { it.itemId })
        assertEquals(1, dst.db.playlists().list().count { it.builtin == null })
    }

    @Test fun mergeKeepsReadMarksAndAddsTheBackupsQueueAfterTheLocalOne() = runTest {
        val src = testGraph()
        src.db.updates().insertIgnore(listOf(update("u1", read = 7), update("u2", read = null), update("u3", read = 8)))
        src.db.queue().insert(queued("q1", 0, current = true))
        src.db.queue().insert(queued("q2", 1))
        val dst = testGraph()
        dst.db.updates().insertIgnore(listOf(update("u1", read = null), update("u2", read = 3)))
        dst.db.queue().insert(queued("q0", 0, current = true))
        dst.db.queue().insert(queued("q2", 1))
        dst.backup.restore(src.backup.export())
        val u = dst.db.updates().list().associateBy { it.itemId }
        assertEquals(mapOf("u1" to 7L, "u2" to 3L, "u3" to 8L), u.mapValues { it.value.readAtMillis })
        val q = dst.db.queue().list()
        assertEquals(listOf("q0", "q2", "q1"), q.map { it.itemId })
        assertEquals(listOf("q0"), q.filter { it.current }.map { it.itemId })
    }

    @Test fun replaceSwapsTheQueueAndUpdates() = runTest {
        val src = testGraph()
        src.db.queue().insert(queued("q1", 0))
        val dst = testGraph()
        dst.db.queue().insert(queued("q0", 0))
        dst.db.updates().insertIgnore(listOf(update("u0", null)))
        dst.backup.restore(src.backup.export(), RestoreMode.REPLACE)
        assertEquals(listOf("q1"), dst.db.queue().list().map { it.itemId })
        assertEquals(emptyList(), dst.db.updates().list())
    }

    @Test fun personalizationAndNetworkTravelButSecretsAndDeviceStateNever() = runTest {
        val src = testGraph()
        src.db.settings().put(Setting("device.theme.palette", "\"OCEAN\""))
        src.db.settings().put(Setting("device.feed.density", "1"))
        src.db.settings().put(Setting("device.net.proxy", "p"))
        src.db.settings().put(Setting("device.net.proxy.password", "secret"))
        src.db.settings().put(Setting("device.lock.secret", "s"))
        src.db.settings().put(Setting("device.sync.identity", "i"))
        val dst = testGraph()
        dst.backup.restore(src.backup.export())
        val keys = dst.db.settings().list().map { it.key }.toSet()
        assertEquals(setOf("device.theme.palette", "device.feed.density", "device.net.proxy"), keys.filter { it.startsWith("device.") }.toSet())
    }

    @Test fun aCraftedBackupCannotWriteDeviceStateThroughPersonalization() = runTest {
        val lib = testGraph()
        lib.backup.restore(
            gzip(
                """{"version":5,"createdAtMillis":1,"sections":["PERSONALIZATION","NETWORK"],"tables":{"personalization":{"device.lock.secret":"x","device.theme.mode":"\"DARK\""},"network":{"device.net.proxy.user":"u"}}}""",
            ),
        )
        assertNull(lib.db.settings().get("device.lock.secret"))
        assertNull(lib.db.settings().get("device.net.proxy.user"))
        assertEquals("\"DARK\"", lib.db.settings().get("device.theme.mode"))
    }

    @Test fun mergeSettingsLetTheBackupWinForItsKeysAndKeepTheRest() = runTest {
        val src = testGraph()
        src.db.settings().put(Setting("theme", "dark"))
        val dst = testGraph()
        dst.db.settings().put(Setting("theme", "light"))
        dst.db.settings().put(Setting("other", "1"))
        dst.backup.restore(src.backup.export())
        assertEquals("dark", dst.db.settings().get("theme"))
        assertEquals("1", dst.db.settings().get("other"))
    }
}
