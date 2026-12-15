package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DismissedLinksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SuggestionEvidence
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.asMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.memberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.oneCopyEach
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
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

    private fun item(sub: Subscription, id: String, title: String, at: Long = t0, duration: Long = 600) = FeedItem(sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, title, "https://x/$id", durationSeconds = duration, publishedAtMillis = at)

    private val ytA = item(yt, "ya", "Rockets explained")
    private val ptA = item(pt, "pa", "Rockets Explained!", at = t0 + day, duration = 601)
    private val ytB = item(yt, "yb", "Boats", at = t0 + 2 * day)
    private val bobA = item(bob, "ba", "Rockets explained")

    private suspend fun linked(vararg extra: Subscription): Pair<TestGraph, Long> {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt, bob) + extra)
        val id = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.mediaLinkRepository.setSourceOrder(listOf(YOUTUBE_SOURCE, "peertube"))
        return lib to id
    }

    private suspend fun TestGraph.feedKeys(filter: FeedFilter = FeedFilter()) = feed.items(filter).first().map { it.itemId }.toSet()

    @Test fun feedShowsOneCopyFromThePreferredSource() = runTest {
        val (lib, id) = linked()
        lib.feedWrites.store(listOf(ytA, ptA, ytB, bobA))
        assertEquals(setOf("ya", "yb", "ba"), lib.feedKeys())
        assertEquals(setOf("pa", "ba"), lib.feedKeys(FeedFilter(sources = setOf("peertube"))))
        lib.mediaLinkRepository.setPreferredSource(id, "peertube")
        assertEquals(setOf("pa", "yb", "ba"), lib.feedKeys())
        lib.mediaLinkRepository.setPreferredSource(id, null)
        lib.mediaLinkRepository.setSourceOrder(listOf("peertube"))
        assertEquals(setOf("pa", "yb", "ba"), lib.feedKeys())
    }

    @Test fun indexListsTheOtherCopiesAndTheMediaLinkPageKeepsOne() = runTest {
        val (lib, id) = linked()
        lib.feedWrites.store(listOf(ytA, ptA, ytB))
        val index = lib.mediaLinkRepository.matchIndex().first()
        assertEquals(listOf(ptA), index.otherCopies(ItemKey(ytA.source, ytA.itemId)))
        assertEquals(listOf(ytA), index.otherCopies(ItemKey(ptA.source, ptA.itemId)))
        assertEquals(emptyList(), index.otherCopies(ItemKey(ytB.source, ytB.itemId)))
        val uploads = lib.mediaLinkRepository.mediaLinkUploads(id).first()
        assertEquals(listOf("yb", "ya"), oneCopyEach(uploads, index).map { it.itemId })
        assertEquals(listOf("pa"), oneCopyEach(uploads.filter { it.source == "peertube" }, index, setOf("peertube")).map { it.itemId })
    }

    @Test fun matchingStaysInsideOneMediaLink() = runTest {
        val (lib, _) = linked()
        lib.feedWrites.store(listOf(ytA, bobA))
        assertTrue(lib.db.matches().list().isEmpty())
    }

    @Test fun groupsFollowLinkingAndLeavingTheLink() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt))
        lib.feedWrites.store(listOf(ytA, ptA))
        assertTrue(lib.db.matches().list().isEmpty())
        val link = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        assertEquals(2, lib.db.matches().list().size)
        lib.mediaLinkRepository.removeFromMediaLink(link, pt.memberKey)
        assertTrue(lib.db.matches().list().isEmpty())
        assertEquals(setOf("ya", "pa"), lib.feedKeys())
    }

    @Test fun unsubscribingTheShownCopyShowsAnother() = runTest {
        val (lib, id) = linked(od)
        lib.mediaLinkRepository.addToMediaLink(id, od.asMember())
        val odA = item(od, "oa", "Rockets explained", at = t0 + day)
        lib.feedWrites.store(listOf(ytA, ptA, odA))
        assertEquals(setOf("ya"), lib.feedKeys())
        lib.subscriptions.remove(yt.source, yt.creatorId)
        assertEquals(1, lib.feedKeys().size)
        assertEquals(2, lib.db.matches().list().count { it.linkId == id })
    }

    @Test fun progressAndWatchedMarksApplyToEveryCopy() = runTest {
        val (lib, _) = linked()
        lib.feedWrites.store(listOf(ytA, ptA, ytB))
        lib.history.recordProgress(ytA.toPlayItem(), 120_000, 600_000, live = false)
        assertEquals(120_000, lib.db.history().get(pt.source, "pa")?.positionMillis)
        assertEquals(120_000, lib.history.resumePosition(ptA.toPlayItem()))
        assertNull(lib.db.history().get(yt.source, "yb"))
        lib.history.markWatched(ptA.toPlayItem())
        assertEquals(true, lib.db.history().get(yt.source, "ya")?.finished)
        lib.prefs.set(HideWatchedPref, true)
        assertEquals(setOf("yb"), lib.feedKeys())
        lib.prefs.set(HideWatchedPref, false)
        lib.history.markUnwatched(yt.source, "ya")
        assertNull(lib.db.history().get(pt.source, "pa"))
        assertNull(lib.db.history().get(yt.source, "ya"))
    }

    @Test fun aCopyOfAKnownItemIsNotNews() = runTest {
        val (lib, _) = linked()
        lib.feedWrites.store(listOf(ytA))
        val ptNew = item(pt, "pn", "Something else", at = t0 + day)
        assertEquals(listOf(ptNew), lib.copies.onlyFirstCopies(listOf(ptA, ptNew)))
        assertEquals(listOf(bobA), lib.copies.onlyFirstCopies(listOf(bobA)))
    }

    @Test fun suggestionsNeedSimilarNamesAndThreeMatchesAndStayDismissed() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt, bob))
        lib.feedWrites.store((1..3).flatMap { i -> listOf(item(yt, "y$i", "Talk number $i", at = t0 + i * day), item(pt, "p$i", "talk number $i", at = t0 + i * day + 60_000)) })
        val found = lib.mediaLinkRepository.linkSuggestions().first()
        assertEquals(1, found.size)
        val s = found.single()
        assertEquals(setOf(yt.key, pt.key), setOf(s.a.key, s.b.key))
        assertEquals(3, (s.evidence as SuggestionEvidence.SameVideos).matches.size)
        lib.mediaLinkRepository.dismissLinkSuggestion(s)
        assertEquals(emptyList(), lib.mediaLinkRepository.linkSuggestions().first())
        lib.prefs.set(DismissedLinksPref, emptySet())
        lib.mediaLinkRepository.newMediaLink(s.a.asMember(), s.b.asMember())
        assertEquals(emptyList(), lib.mediaLinkRepository.linkSuggestions().first())
    }

    @Test fun twoMatchesAreNotEnough() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt))
        lib.feedWrites.store((1..2).flatMap { i -> listOf(item(yt, "y$i", "Talk number $i", at = t0 + i * day), item(pt, "p$i", "talk number $i", at = t0 + i * day)) })
        assertEquals(emptyList(), lib.mediaLinkRepository.linkSuggestions().first())
    }

    @Test fun sourceOrderPutsTheStoredOrderFirst() = runTest {
        val lib = testGraph()
        assertEquals(listOf(RSS_SOURCE), lib.mediaLinkRepository.sourceOrder().first())
        lib.mediaLinkRepository.setSourceOrder(listOf("peertube", "peertube", RSS_SOURCE))
        assertEquals(listOf("peertube", RSS_SOURCE), lib.mediaLinkRepository.sourceOrder().first())
    }

    @Test fun backupKeepsThePreferredSource() = runTest {
        val (lib, id) = linked()
        lib.mediaLinkRepository.setPreferredSource(id, "peertube")
        val bytes = lib.backup.export()
        val other = testGraph()
        other.backup.restore(bytes)
        assertEquals("peertube", other.mediaLinkRepository.mediaLinks().first().links.single().link.preferredSource)
        assertEquals(listOf(YOUTUBE_SOURCE, "peertube"), other.prefs.prefValue(SourceOrderPref))
    }

    @Test fun membersOnTheSameSourceNeverMatch() = runTest {
        val lib = testGraph()
        val yt3 = Subscription(YOUTUBE_SOURCE, "UCc", "Alice clips")
        lib.db.subscriptions().insertIgnore(listOf(yt, yt3))
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), yt3.asMember())
        lib.feedWrites.store(listOf(ytA, item(yt3, "yc", "Rockets explained", at = t0 + day)))
        assertTrue(lib.db.matches().list().isEmpty())
    }

    @Test fun anUnfollowedMemberIsNotMatched() = runTest {
        val (lib, _) = linked()
        lib.feedWrites.store(listOf(ytA, ptA))
        assertEquals(2, lib.db.matches().list().size)
        lib.subscriptions.remove(pt.source, pt.creatorId)
        assertTrue(lib.db.matches().list().isEmpty())
    }

    @Test fun anItemInTwoLinksIsMatchedInEachAndHiddenWhenEitherPrefersAnotherCopy() = runTest {
        val (lib, a) = linked(od)
        val b = lib.mediaLinkRepository.newMediaLink(yt.asMember(), od.asMember())
        val odA = item(od, "oa", "Rockets explained", at = t0 + day)
        lib.feedWrites.store(listOf(ytA, ptA, odA))
        assertEquals(2, lib.db.matches().list().count { it.linkId == a })
        assertEquals(2, lib.db.matches().list().count { it.linkId == b })
        assertEquals(setOf("ya"), lib.feedKeys())
        lib.mediaLinkRepository.setPreferredSource(b, "odysee")
        assertEquals(setOf("oa"), lib.feedKeys())
    }

    @Test fun removingTheLinkRemovesItsMatches() = runTest {
        val (lib, id) = linked()
        lib.feedWrites.store(listOf(ytA, ptA))
        lib.mediaLinkRepository.removeFromMediaLink(id, pt.memberKey)
        assertTrue(lib.db.matches().list().isEmpty())
        assertEquals(setOf("ya", "pa"), lib.feedKeys())
    }

    @Test fun severalLinksAndMembersGroupTheSameCopiesAsBefore() = runTest {
        val (lib, a) = linked(od)
        val bobOd = Subscription("odysee", "@bob", "Bob")
        lib.db.subscriptions().insertIgnore(listOf(bobOd))
        val b = lib.mediaLinkRepository.newMediaLink(bob.asMember(), bobOd.asMember())
        val ptB = item(pt, "pb", "Boats", at = t0 + 3 * day)
        val odA = item(bobOd, "oa", "Rockets explained", at = t0 + day)
        val loneOd = item(od, "lone", "Rockets explained", at = t0 + day)
        lib.feedWrites.store(listOf(ytA, ptA, ytB, ptB, bobA, odA, loneOd))
        val groups = lib.db.matches().list().map { Triple(it.linkId, it.source, it.itemId) }.toSet()
        assertEquals(
            setOf(
                Triple(a, YOUTUBE_SOURCE, "ya"),
                Triple(a, "peertube", "pa"),
                Triple(a, YOUTUBE_SOURCE, "yb"),
                Triple(a, "peertube", "pb"),
                Triple(b, "peertube", "ba"),
                Triple(b, "odysee", "oa"),
            ),
            groups,
        )
    }
}
