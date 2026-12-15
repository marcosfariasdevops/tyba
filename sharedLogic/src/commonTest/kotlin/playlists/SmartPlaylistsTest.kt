package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SmartChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SmartRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TitleCondition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TitleOp
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SmartPlaylistsTest {
    private fun feed(id: String, title: String, creator: String = "a", duration: Long? = 600, published: Long = id.hashCode().toLong(), type: ContentType = ContentType.VIDEO) = FeedItem("rss", id, creator, "C$creator", type, title, "http://$id", durationSeconds = duration, publishedAtMillis = published)

    private suspend fun TestGraph.subscribed(vararg creators: String) {
        for (c in creators) db.subscriptions().upsert(Subscription("rss", c, "C$c"))
    }

    private suspend fun TestGraph.titles(id: Long) = db.playlists().entries(id).map { it.title }

    @Test fun titleConditionsAreCaseInsensitiveAndAllMustHold() {
        val m = SmartRules(title = listOf(TitleCondition(TitleOp.STARTS_WITH, "hardcore"), TitleCondition(TitleOp.CONTAINS, "short", negate = true))).matcher()
        assertTrue(m.matches("rss", "a", ContentType.VIDEO, "Hardcore day 3", 10))
        assertFalse(m.matches("rss", "a", ContentType.VIDEO, "Hardcore day 3 #Short", 10))
        assertFalse(m.matches("rss", "a", ContentType.VIDEO, "Day 3 hardcore", 10))
        val r = SmartRules(title = listOf(TitleCondition(TitleOp.REGEX, "ep\\.? ?\\d+$"), TitleCondition(TitleOp.ENDS_WITH, "5"))).matcher()
        assertTrue(r.matches("rss", "a", ContentType.VIDEO, "Series EP 15", null))
        assertFalse(r.matches("rss", "a", ContentType.VIDEO, "Series EP 14", null))
    }

    @Test fun channelsTypesAndDuration() {
        val m = SmartRules(channels = setOf(SmartChannel("rss", "a")), types = setOf(ContentType.VIDEO), minDurationSeconds = 60, maxDurationSeconds = 600).matcher()
        assertTrue(m.matches("rss", "a", ContentType.VIDEO, "t", 60))
        assertFalse(m.matches("rss", "b", ContentType.VIDEO, "t", 60))
        assertFalse(m.matches("yt", "a", ContentType.VIDEO, "t", 60))
        assertFalse(m.matches("rss", "a", ContentType.LIVE, "t", 60))
        assertFalse(m.matches("rss", "a", ContentType.VIDEO, "t", 601))
        assertFalse(m.matches("rss", "a", ContentType.VIDEO, "t", null))
        assertTrue(SmartRules().matcher().matches("rss", null, ContentType.PODCAST, "t", null))
    }

    @Test fun invalidRulesAreRefused() = runTest {
        val lib = testGraph()
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.createSmartPlaylist("S", SmartRules(title = listOf(TitleCondition(TitleOp.REGEX, "(")))) }
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.createSmartPlaylist("S", SmartRules(title = listOf(TitleCondition(TitleOp.CONTAINS, " ")))) }
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.createSmartPlaylist("S", SmartRules(minDurationSeconds = 10, maxDurationSeconds = 5)) }
    }

    @Test fun aNegatedRegexKeepsWhatDoesNotMatch() {
        val m = SmartRules(title = listOf(TitleCondition(TitleOp.REGEX, "^ep", negate = true))).matcher()
        assertTrue(m.matches("rss", "a", ContentType.VIDEO, "Trailer", 1))
        assertFalse(m.matches("rss", "a", ContentType.VIDEO, "EP 3", 1))
    }

    @Test fun aStoredInvalidRegexMatchesNothingAndNeverBreaksAStore() = runTest {
        val lib = testGraph()
        lib.subscribed("a")
        val bad = lib.db.playlists().insert(Playlist(name = "Bad", createdAtMillis = 0, rules = SmartRules(title = listOf(TitleCondition(TitleOp.REGEX, "(")))))
        val good = lib.playlistRepository.createSmartPlaylist("Good", SmartRules(title = listOf(TitleCondition(TitleOp.CONTAINS, "a"))))
        lib.feedWrites.store(listOf(feed("1", "a")))
        assertEquals(listOf("a"), lib.titles(good))
        assertEquals(emptyList(), lib.titles(bad))
        assertFalse(SmartRules(title = listOf(TitleCondition(TitleOp.REGEX, "(", negate = true))).matcher().matches("rss", "a", ContentType.VIDEO, "a", 1))
    }

    @Test fun createCollectsTheFeedOldestFirstAndRefreshesAddMore() = runTest {
        val lib = testGraph()
        lib.subscribed("a", "b")
        lib.db.feed().upsertAll(listOf(feed("2", "Hardcore 2", published = 2), feed("1", "Hardcore 1", published = 1), feed("x", "Vlog", published = 3), feed("b1", "Hardcore b", creator = "b", published = 4)))
        val id = lib.playlistRepository.createSmartPlaylist("HC", SmartRules(channels = setOf(SmartChannel("rss", "a")), title = listOf(TitleCondition(TitleOp.STARTS_WITH, "hardcore"))))
        assertEquals(listOf("Hardcore 1", "Hardcore 2"), lib.titles(id))
        lib.feedWrites.store(listOf(feed("3", "Hardcore 3", published = 5), feed("2", "Hardcore 2", published = 2)))
        assertEquals(listOf("Hardcore 1", "Hardcore 2", "Hardcore 3"), lib.titles(id))
        assertEquals(listOf(0, 1, 2), lib.db.playlists().entries(id).map { it.position })
    }

    @Test fun anItemRemovedByHandIsNotCollectedAgain() = runTest {
        val lib = testGraph()
        lib.subscribed("a")
        lib.db.feed().upsertAll(listOf(feed("1", "Hardcore 1")))
        val id = lib.playlistRepository.createSmartPlaylist("HC", SmartRules(title = listOf(TitleCondition(TitleOp.CONTAINS, "hardcore"))))
        lib.playlistRepository.removeFromPlaylist(id, "rss", "1")
        lib.feedWrites.store(listOf(feed("1", "Hardcore 1")))
        assertEquals(emptyList(), lib.titles(id))
    }

    @Test fun changedRulesFlagOldItemsUntilRemoved() = runTest {
        val lib = testGraph()
        lib.subscribed("a")
        lib.db.feed().upsertAll(listOf(feed("1", "Hardcore 1", published = 1), feed("2", "Creative 1", published = 2)))
        val id = lib.playlistRepository.createSmartPlaylist("S", SmartRules(title = listOf(TitleCondition(TitleOp.CONTAINS, "hardcore"))))
        val rules = SmartRules(title = listOf(TitleCondition(TitleOp.CONTAINS, "creative")))
        lib.playlistRepository.setSmartRules(id, rules)
        assertEquals(listOf("Hardcore 1", "Creative 1"), lib.titles(id))
        assertEquals(listOf("Hardcore 1" to true, "Creative 1" to false), lib.playlistRepository.playlistItems(id).first().map { it.entry.title to it.unmatched })
        lib.playlistRepository.removeUnmatched(id)
        assertEquals(listOf("Creative 1"), lib.titles(id))
        assertEquals(listOf(false), lib.playlistRepository.playlistItems(id).first().map { it.unmatched })
    }

    @Test fun removeUnmatchedRemovesExactlyTheFlaggedAndRemembersManualRemovals() = runTest {
        val lib = testGraph()
        lib.subscribed("a")
        lib.db.feed().upsertAll(listOf(feed("1", "Hardcore 1", published = 1), feed("2", "Hardcore 2", published = 2), feed("3", "Creative 1", published = 3)))
        val id = lib.playlistRepository.createSmartPlaylist("S", SmartRules(title = listOf(TitleCondition(TitleOp.CONTAINS, "hardcore"))))
        lib.playlistRepository.removeFromPlaylist(id, "rss", "2")
        lib.playlistRepository.setSmartRules(id, SmartRules(title = listOf(TitleCondition(TitleOp.CONTAINS, "creative"))))
        val flagged = lib.playlistRepository.playlistItems(id).first().filter { it.unmatched }.map { it.entry.itemId }
        assertEquals(listOf("1"), flagged)
        lib.playlistRepository.removeUnmatched(id)
        assertEquals(listOf("3"), lib.playlistRepository.playlistItems(id).first().map { it.entry.itemId })
        lib.playlistRepository.setSmartRules(id, SmartRules())
        assertEquals(listOf("3", "1"), lib.playlistRepository.playlistItems(id).first().map { it.entry.itemId })
    }

    @Test fun collectingSkipsPresentAndExcludedItemsPerPlaylistAndSource() = runTest {
        val lib = testGraph()
        lib.subscribed("a")
        lib.db.subscriptions().upsert(Subscription("yt", "a", "Ca"))
        lib.db.feed().upsertAll(listOf(feed("1", "Hardcore 1", published = 1), feed("2", "Hardcore 2", published = 2)))
        val a = lib.playlistRepository.createSmartPlaylist("A", SmartRules(title = listOf(TitleCondition(TitleOp.CONTAINS, "hardcore"))))
        lib.playlistRepository.removeFromPlaylist(a, "rss", "2")
        val b = lib.playlistRepository.createSmartPlaylist("B", SmartRules(title = listOf(TitleCondition(TitleOp.ENDS_WITH, "2"))))
        lib.feedWrites.store(
            listOf(
                feed("4", "Hardcore 4", published = 4),
                feed("2", "Hardcore 2", published = 2),
                feed("1", "Hardcore 1", published = 1),
                feed("3", "Vlog 2", published = 3),
                feed("4", "Hardcore 4", published = 4),
                feed("1", "Hardcore 1", published = 0).copy(source = "yt"),
            ),
        )
        assertEquals(listOf("rss" to "1", "yt" to "1", "rss" to "4"), lib.db.playlists().entries(a).map { it.source to it.itemId })
        assertEquals(listOf(0, 1, 2), lib.db.playlists().entries(a).map { it.position })
        assertEquals(listOf("2", "3"), lib.db.playlists().entries(b).map { it.itemId })
    }

    @Test fun collectingAWholeLargeFeedKeepsEveryItemOnce() = runTest {
        val lib = testGraph()
        lib.subscribed("a")
        val n = 2_500
        lib.db.feed().upsertAll((0 until n).map { feed("$it", "Hardcore $it", published = it.toLong()) })
        val id = lib.playlistRepository.createSmartPlaylist("HC", SmartRules(title = listOf(TitleCondition(TitleOp.CONTAINS, "hardcore"))))
        lib.playlistRepository.removeFromPlaylist(id, "rss", "7")
        lib.feedWrites.store((0 until n).map { feed("$it", "Hardcore $it", published = it.toLong()) } + feed("new", "Hardcore new", published = n.toLong()))
        val ids = lib.db.playlists().entries(id).map { it.itemId }
        assertEquals((0 until n).map { "$it" }.filter { it != "7" } + "new", ids)
    }

    @Test fun plainPlaylistsNeverFlagEntries() = runTest {
        val lib = testGraph()
        val id = lib.playlistRepository.createPlaylist("Mix")
        lib.playlistRepository.addToPlaylist(id, PlayItem("rss", "i", ContentType.VIDEO, "t", "u"))
        assertEquals(listOf(false), lib.playlistRepository.playlistItems(id).first().map { it.unmatched })
    }

    @Test fun smartPlaylistsTakeNoManualAdds() = runTest {
        val lib = testGraph()
        val id = lib.playlistRepository.createSmartPlaylist("S", SmartRules())
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.addToPlaylist(id, PlayItem("rss", "i", ContentType.VIDEO, "t", "u")) }
    }

    @Test fun foldersTagPlaylistsAndKeepThemOnDelete() = runTest {
        var now = 1L
        val lib = testGraph(clock = { now++ })
        val p = lib.playlistRepository.createPlaylist("Mix")
        val f = lib.playlistRepository.createFolder(" Music ")
        val g = lib.playlistRepository.createFolder("Fav")
        lib.playlistRepository.setInFolder(f, p, true)
        lib.playlistRepository.setInFolder(g, p, true)
        assertEquals(listOf("Music" to setOf(p), "Fav" to setOf(p)), lib.playlistRepository.playlistFolders().first().map { it.folder.name to it.playlistIds })
        lib.playlistRepository.deleteFolder(f)
        assertEquals(listOf("Fav"), lib.playlistRepository.playlistFolders().first().map { it.folder.name })
        assertTrue(lib.db.playlists().get(p) != null)
        lib.playlistRepository.deletePlaylist(p)
        assertEquals(emptySet(), lib.playlistRepository.playlistFolders().first().single().playlistIds)
        assertFailsWith<IllegalArgumentException> { lib.playlistRepository.createFolder("  ") }
    }
}
