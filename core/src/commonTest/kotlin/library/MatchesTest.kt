package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MatchesTest {
    private val day = 24L * 60 * 60 * 1000
    private val t0 = 1_700_000_000_000L
    private val yt = Subscription(YOUTUBE_SOURCE, "UCa", "Alice")
    private val pt = Subscription("peertube", "alice@pt", "Alice")
    private val od = Subscription("odysee", "@alice", "Alice")
    private val bob = Subscription("peertube", "bob@pt", "Bob")

    private fun item(sub: Subscription, id: String, title: String, at: Long = t0, duration: Long = 600) =
        FeedItem(sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, title, "https://x/$id", durationSeconds = duration, publishedAtMillis = at)

    private val ytA = item(yt, "ya", "Rockets explained")
    private val ptA = item(pt, "pa", "Rockets Explained!", at = t0 + day, duration = 601)
    private val ytB = item(yt, "yb", "Boats", at = t0 + 2 * day)
    private val bobA = item(bob, "ba", "Rockets explained")

    private suspend fun linked(vararg extra: Subscription): Pair<Library, Long> {
        val lib = testLibrary()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt, bob) + extra)
        val id = lib.linkCreators(yt.key, pt.key)
        lib.setSourceOrder(listOf(YOUTUBE_SOURCE, "peertube"))
        return lib to id
    }

    private suspend fun Library.feedKeys(filter: FeedFilter = FeedFilter()) = feed(filter).first().map { it.itemId }.toSet()

    @Test fun feedShowsOneCopyFromThePreferredSource() = runTest {
        val (lib, id) = linked()
        lib.storeFeed(listOf(ytA, ptA, ytB, bobA))
        assertEquals(setOf("ya", "yb", "ba"), lib.feedKeys())
        assertEquals(setOf("pa", "ba"), lib.feedKeys(FeedFilter(sources = setOf("peertube"))))
        lib.setCreatorPreference(id, "peertube")
        assertEquals(setOf("pa", "yb", "ba"), lib.feedKeys())
        lib.setCreatorPreference(id, null)
        lib.setSourceOrder(listOf("peertube"))
        assertEquals(setOf("pa", "yb", "ba"), lib.feedKeys())
    }

    @Test fun indexListsTheOtherCopiesAndTheCreatorPageKeepsOne() = runTest {
        val (lib, id) = linked()
        lib.storeFeed(listOf(ytA, ptA, ytB))
        val index = lib.matchIndex().first()
        assertEquals(listOf(ptA), index.otherCopies(ItemKey(ytA.source, ytA.itemId)))
        assertEquals(listOf(ytA), index.otherCopies(ItemKey(ptA.source, ptA.itemId)))
        assertEquals(emptyList(), index.otherCopies(ItemKey(ytB.source, ytB.itemId)))
        val uploads = lib.creatorUploads(id).first()
        assertEquals(listOf("yb", "ya"), oneCopyEach(uploads, index).map { it.itemId })
        assertEquals(listOf("pa"), oneCopyEach(uploads.filter { it.source == "peertube" }, index, setOf("peertube")).map { it.itemId })
    }

    @Test fun matchingStaysInsideOneCreator() = runTest {
        val (lib, _) = linked()
        lib.storeFeed(listOf(ytA, bobA))
        assertTrue(lib.db.matches().list().isEmpty())
    }

    @Test fun groupsFollowLinkingAndUnlinking() = runTest {
        val lib = testLibrary()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt))
        lib.storeFeed(listOf(ytA, ptA))
        assertTrue(lib.db.matches().list().isEmpty())
        lib.linkCreators(yt.key, pt.key)
        assertEquals(2, lib.db.matches().list().size)
        lib.unlinkCreator(pt.key)
        assertTrue(lib.db.matches().list().isEmpty())
        assertEquals(setOf("ya", "pa"), lib.feedKeys())
    }

    @Test fun unsubscribingTheShownCopyShowsAnother() = runTest {
        val (lib, id) = linked(od)
        lib.linkCreators(yt.key, od.key)
        val odA = item(od, "oa", "Rockets explained", at = t0 + day)
        lib.storeFeed(listOf(ytA, ptA, odA))
        assertEquals(setOf("ya"), lib.feedKeys())
        lib.subscriptions.remove(yt.source, yt.creatorId)
        assertEquals(1, lib.feedKeys().size)
        assertEquals(2, lib.db.matches().list().count { it.linkId == id })
    }

    @Test fun progressAndWatchedMarksApplyToEveryCopy() = runTest {
        val (lib, _) = linked()
        lib.storeFeed(listOf(ytA, ptA, ytB))
        lib.recordProgress(ytA.toPlayItem(), 120_000, 600_000, live = false)
        assertEquals(120_000, lib.db.history().get(pt.source, "pa")?.positionMillis)
        assertEquals(120_000, lib.resumePosition(ptA.toPlayItem()))
        assertNull(lib.db.history().get(yt.source, "yb"))
        lib.markWatched(ptA.toPlayItem())
        assertEquals(true, lib.db.history().get(yt.source, "ya")?.finished)
        lib.set(HideWatchedPref, true)
        assertEquals(setOf("yb"), lib.feedKeys())
        lib.set(HideWatchedPref, false)
        lib.markUnwatched(yt.source, "ya")
        assertNull(lib.db.history().get(pt.source, "pa"))
        assertNull(lib.db.history().get(yt.source, "ya"))
    }

    @Test fun aCopyOfAKnownItemIsNotNews() = runTest {
        val (lib, _) = linked()
        lib.storeFeed(listOf(ytA))
        val ptNew = item(pt, "pn", "Something else", at = t0 + day)
        assertEquals(listOf(ptNew), lib.onlyFirstCopies(listOf(ptA, ptNew)))
        assertEquals(listOf(bobA), lib.onlyFirstCopies(listOf(bobA)))
    }

    @Test fun suggestionsNeedSimilarNamesAndThreeMatchesAndStayDismissed() = runTest {
        val lib = testLibrary()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt, bob))
        lib.storeFeed((1..3).flatMap { i -> listOf(item(yt, "y$i", "Talk number $i", at = t0 + i * day), item(pt, "p$i", "talk number $i", at = t0 + i * day + 60_000)) })
        val found = lib.linkSuggestions().first()
        assertEquals(1, found.size)
        val s = found.single()
        assertEquals(setOf(yt.key, pt.key), setOf(s.a.key, s.b.key))
        assertEquals(3, s.matches.size)
        lib.dismissLinkSuggestion(s)
        assertEquals(emptyList(), lib.linkSuggestions().first())
        lib.set(DismissedLinksPref, emptySet())
        lib.linkCreators(s.a.key, s.b.key)
        assertEquals(emptyList(), lib.linkSuggestions().first())
    }

    @Test fun twoMatchesAreNotEnough() = runTest {
        val lib = testLibrary()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt))
        lib.storeFeed((1..2).flatMap { i -> listOf(item(yt, "y$i", "Talk number $i", at = t0 + i * day), item(pt, "p$i", "talk number $i", at = t0 + i * day)) })
        assertEquals(emptyList(), lib.linkSuggestions().first())
    }

    @Test fun sourceOrderPutsTheStoredOrderFirst() = runTest {
        val lib = testLibrary()
        assertEquals(listOf(RSS_SOURCE), lib.sourceOrder().first())
        lib.setSourceOrder(listOf("peertube", "peertube", RSS_SOURCE))
        assertEquals(listOf("peertube", RSS_SOURCE), lib.sourceOrder().first())
    }

    @Test fun backupKeepsTheCreatorPreference() = runTest {
        val (lib, id) = linked()
        lib.setCreatorPreference(id, "peertube")
        val bytes = lib.exportBackup()
        val other = testLibrary()
        other.restoreBackup(bytes)
        assertEquals("peertube", other.db.creators().list().single().preferredSource)
        assertEquals(listOf(YOUTUBE_SOURCE, "peertube"), other.prefValue(SourceOrderPref))
    }
}
