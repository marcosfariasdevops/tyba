package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import androidx.room.execSQL
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Copies across a media link (ADR 0006, docs/library.md): [copyGroups] and what the library does with the groups. */
class CopiesTest {
    private val day = 24L * 60 * 60 * 1000
    private val t0 = 1_700_000_000_000L

    private val yt = Subscription(YOUTUBE_SOURCE, "UCa", "Alice")
    private val pt = Subscription("peertube", "alice@pt", "Alice")
    private val od = Subscription("odysee", "@alice", "Alice")
    private val animeA = Subscription("anime.a", "sa", "Show", kind = SubscriptionKind.SERIES)
    private val animeB = Subscription("anime.b", "sb", "Show", kind = SubscriptionKind.SERIES)
    private val mangaA = Subscription("manga.a", "ma", "Show", kind = SubscriptionKind.SERIES)
    private val mangaB = Subscription("manga.b", "mb", "Show", kind = SubscriptionKind.SERIES)
    private val mangaB2 = Subscription("manga.b", "mb2", "Show again", kind = SubscriptionKind.SERIES)

    // why: testGraph's clock starts at 1_000_000, so stored rows get that first-seen time
    private fun video(sub: Subscription, id: String, title: String = "Rockets explained", at: Long = t0, duration: Long = 600) = FeedItem(sub.source, id, sub.creatorId, sub.name, ContentType.VIDEO, title, "https://x/$id", durationSeconds = duration, publishedAtMillis = at, firstSeenAtMillis = 1_000_000L)

    private fun entry(
        sub: Subscription,
        id: String,
        number: Double?,
        section: Int? = null,
        type: ContentType = ContentType.COMIC,
        at: Long = t0,
        duration: Long? = null,
    ) = FeedItem(
        sub.source, id, sub.creatorId, sub.name, type, "Chapter $number", "https://x/$id", durationSeconds = duration, publishedAtMillis = at, firstSeenAtMillis = 1_000_000L,
        entry = EntryRef(sub.creatorId, sub.name, section?.let { "v$it" }, section, number),
    )

    private fun members(vararg m: MemberItems) = copyGroups(m.toList())
    private fun List<List<FeedItem>>.ids() = map { g -> g.map { it.itemId }.toSet() }.toSet()

    private fun channel(sub: Subscription, vararg items: FeedItem) = MemberItems(sub.memberKey, ContentType.VIDEO, items.toList())
    private fun series(sub: Subscription, type: ContentType?, vararg items: FeedItem) = MemberItems(sub.memberKey, type, items.toList())

    private suspend fun TestGraph.feedKeys() = feed.items(FeedFilter()).first().map { it.itemId }.toSet()

    // ---- copyGroups, pure

    @Test fun seriesMatchByNumberInTheSameSection() {
        val a = series(mangaA, ContentType.COMIC, entry(mangaA, "a3", 3.0, section = 1), entry(mangaA, "a4", 4.0, section = 1), entry(mangaA, "a5", 5.0, section = 1))
        val b = series(mangaB, ContentType.COMIC, entry(mangaB, "b3", 3.0, section = 1), entry(mangaB, "b4", 4.0, section = 2))
        assertEquals(setOf(setOf("a3", "b3")), members(a, b).ids())
    }

    @Test fun anEpisodeNeverMatchesTheOneOfAnotherSeason() {
        val a = series(animeA, ContentType.VIDEO, entry(animeA, "a11", 1.0, section = 1, type = ContentType.VIDEO), entry(animeA, "a21", 1.0, section = 2, type = ContentType.VIDEO, at = t0 + day))
        val b = series(animeB, ContentType.VIDEO, entry(animeB, "b11", 1.0, section = 1, type = ContentType.VIDEO))
        assertEquals(setOf(setOf("a11", "b11")), members(a, b).ids())
    }

    @Test fun anEntryOfASourceWithoutSectionsMatchesTheOnlySectionWithItsNumber() {
        val a = series(mangaA, ContentType.COMIC, entry(mangaA, "a1", 1.0, section = 1), entry(mangaA, "a5", 5.0, section = 2), entry(mangaA, "a21", 1.0, section = 2))
        val b = series(mangaB, ContentType.COMIC, entry(mangaB, "b1", 1.0), entry(mangaB, "b5", 5.0))
        // why: number 1 is in two sections, and nothing says which of them b1 is
        assertEquals(setOf(setOf("a5", "b5")), members(a, b).ids())
    }

    // why: the feed holds only part of a series, so season 1 may be missing here
    @Test fun anEpisodeWithoutASeasonIsNoCopyOfALaterSeasonAlone() {
        val a = series(animeA, ContentType.VIDEO, entry(animeA, "a21", 1.0, section = 2, type = ContentType.VIDEO))
        val b = series(animeB, ContentType.VIDEO, entry(animeB, "b1", 1.0, type = ContentType.VIDEO))
        assertEquals(emptyList(), members(a, b))
    }

    @Test fun aPodcastEpisodeWithoutASeasonIsNoCopyOfALaterSeasonAlone() {
        val a = series(animeA, ContentType.PODCAST, entry(animeA, "a21", 1.0, section = 2, type = ContentType.PODCAST))
        val b = series(animeB, ContentType.PODCAST, entry(animeB, "b1", 1.0, type = ContentType.PODCAST))
        assertEquals(emptyList(), members(a, b))
    }

    @Test fun aNumberOnOneSideOnlyStaysAlone() {
        val a = series(mangaA, ContentType.COMIC, entry(mangaA, "a1", 1.0), entry(mangaA, "a2", 2.0))
        val b = series(mangaB, ContentType.COMIC, entry(mangaB, "b2", 2.0), entry(mangaB, "b9", 9.0))
        assertEquals(setOf(setOf("a2", "b2")), members(a, b).ids())
    }

    @Test fun aFractionalNumberMatchesItself() {
        val a = series(mangaA, ContentType.COMIC, entry(mangaA, "a105", 10.5), entry(mangaA, "a10", 10.0))
        val b = series(mangaB, ContentType.COMIC, entry(mangaB, "b105", 10.5))
        assertEquals(setOf(setOf("a105", "b105")), members(a, b).ids())
    }

    @Test fun anEntryWithoutANumberNeverMatches() {
        val a = series(mangaA, ContentType.COMIC, entry(mangaA, "a", null))
        val b = series(mangaB, ContentType.COMIC, entry(mangaB, "b", null))
        assertEquals(emptyList(), members(a, b))
    }

    @Test fun oneSourceTakesPartInAGroupOnceAndTheNewestWins() {
        val a = series(mangaA, ContentType.COMIC, entry(mangaA, "a3", 3.0))
        val b = series(
            mangaB,
            ContentType.COMIC,
            entry(mangaB, "b3old", 3.0, at = t0),
            entry(mangaB, "b3new", 3.0, at = t0 + day),
        )
        assertEquals(setOf(setOf("a3", "b3new")), members(a, b).ids())
    }

    @Test fun threeSourcesMakeOneGroupWithOneItemEach() {
        val a = series(mangaA, ContentType.COMIC, entry(mangaA, "a1", 1.0))
        val b = series(mangaB, ContentType.COMIC, entry(mangaB, "b1", 1.0))
        val c = series(Subscription("manga.c", "mc", "Show", kind = SubscriptionKind.SERIES), ContentType.COMIC, entry(Subscription("manga.c", "mc", "Show"), "c1", 1.0))
        assertEquals(setOf(setOf("a1", "b1", "c1")), members(a, b, c).ids())
    }

    @Test fun theMemberTypeFallsBackToTheItemsType() {
        val a = series(mangaA, null, entry(mangaA, "a1", 1.0, type = ContentType.COMIC))
        val b = series(mangaB, null, entry(mangaB, "b1", 1.0, type = ContentType.COMIC))
        assertEquals(setOf(setOf("a1", "b1")), members(a, b).ids())
        val anime = series(animeB, null, entry(animeB, "n1", 1.0, type = ContentType.VIDEO, duration = 1400))
        assertEquals(emptyList(), members(a, anime))
    }

    @Test fun seriesOfDifferentTypesNeverMatch() {
        val anime = series(animeA, ContentType.VIDEO, entry(animeA, "n1", 1.0, type = ContentType.VIDEO, duration = 1400))
        val manga = series(mangaA, ContentType.COMIC, entry(mangaA, "m1", 1.0))
        assertEquals(emptyList(), members(anime, manga))
    }

    @Test fun seriesOfTheSameVideoTypeMatchByNumber() {
        val a = series(animeA, ContentType.VIDEO, entry(animeA, "n1", 1.0, type = ContentType.VIDEO, duration = 1400))
        val b = series(animeB, ContentType.VIDEO, entry(animeB, "k1", 1.0, type = ContentType.VIDEO, duration = 900))
        assertEquals(setOf(setOf("n1", "k1")), members(a, b).ids())
    }

    @Test fun membersOnTheSameSourceNeverMatch() {
        val main = channel(yt, video(yt, "y1"))
        val clips = channel(Subscription(YOUTUBE_SOURCE, "UCc", "Clips"), video(Subscription(YOUTUBE_SOURCE, "UCc", "Clips"), "y2"))
        assertEquals(emptyList(), members(main, clips))
        val a = series(mangaB, ContentType.COMIC, entry(mangaB, "b1", 1.0))
        val a2 = series(mangaB2, ContentType.COMIC, entry(mangaB2, "c1", 1.0))
        assertEquals(emptyList(), members(a, a2))
    }

    @Test fun aChannelNeverMatchesASeries() {
        val c = channel(yt, video(yt, "y1"))
        val s = series(animeA, ContentType.VIDEO, entry(animeA, "n1", 1.0, type = ContentType.VIDEO, duration = 600))
        assertEquals(emptyList(), members(c, s))
    }

    @Test fun channelsOnDifferentSourcesFollowTheVideoRule() {
        val ytA = video(yt, "ya")
        val ptA = video(pt, "pa", title = "Rockets Explained!", at = t0 + day, duration = 601)
        val ptFar = video(pt, "pf", title = "Rockets explained", at = t0 + 5 * day)
        val other = video(pt, "po", title = "Something else", at = t0)
        assertEquals(setOf(setOf("ya", "pa")), members(channel(yt, ytA), channel(pt, ptA, ptFar, other)).ids())
        assertEquals(emptyList(), members(channel(yt, ytA), channel(pt, ptFar, other)))
    }

    @Test fun noMembersAndOneMemberHaveNoCopies() {
        assertEquals(emptyList(), copyGroups(emptyList()))
        assertEquals(emptyList(), members(channel(yt, video(yt, "y1"), video(yt, "y2", at = t0 + 1))))
    }

    // ---- the library

    private suspend fun seriesLink(): Pair<TestGraph, Long> {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(mangaA, mangaB, animeA, animeB))
        val id = lib.mediaLinkRepository.newMediaLink(mangaA.asMember(ContentType.COMIC), mangaB.asMember(ContentType.COMIC))
        lib.mediaLinkRepository.setSourceOrder(listOf("manga.a", "manga.b"))
        return lib to id
    }

    @Test fun seriesCopiesAreStoredAsFeedMatchesAndTheFeedKeepsOne() = runTest {
        val (lib, id) = seriesLink()
        lib.feedWrites.store(listOf(entry(mangaA, "a3", 3.0, section = 1), entry(mangaB, "b3", 3.0, section = 1), entry(mangaB, "b4", 4.0)))
        val rows = lib.db.matches().list().filter { it.linkId == id }
        assertEquals(setOf("a3", "b3"), rows.map { it.itemId }.toSet())
        assertEquals(1, rows.map { it.groupKey }.toSet().size)
        assertEquals(setOf("a3", "b4"), lib.feedKeys())
        lib.mediaLinkRepository.setPreferredSource(id, "manga.b")
        assertEquals(setOf("b3", "b4"), lib.feedKeys())
    }

    @Test fun unfollowedMembersTakeNoPartInFeedMatches() = runTest {
        val (lib, id) = seriesLink()
        lib.feedWrites.store(listOf(entry(mangaA, "a3", 3.0), entry(mangaB, "b3", 3.0)))
        assertEquals(2, lib.db.matches().list().size)
        lib.subscriptions.remove(mangaB.source, mangaB.creatorId)
        assertTrue(lib.db.matches().list().none { it.linkId == id })
    }

    @Test fun anItemInTwoLinksHasARowInEachAndEitherCanHideIt() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt, od))
        val a = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val b = lib.mediaLinkRepository.newMediaLink(yt.asMember(), od.asMember())
        lib.mediaLinkRepository.setSourceOrder(listOf(YOUTUBE_SOURCE, "peertube", "odysee"))
        lib.feedWrites.store(listOf(video(yt, "ya"), video(pt, "pa", at = t0 + day), video(od, "oa", at = t0 + day)))
        assertEquals(setOf(a, b), lib.db.matches().list().filter { it.itemId == "ya" }.map { it.linkId }.toSet())
        assertEquals(setOf("ya"), lib.feedKeys())
        lib.mediaLinkRepository.setPreferredSource(a, "peertube")
        assertEquals(setOf("pa"), lib.feedKeys().intersect(setOf("ya", "pa")))
        assertTrue("ya" !in lib.feedKeys())
        lib.mediaLinkRepository.setPreferredSource(a, YOUTUBE_SOURCE)
        lib.mediaLinkRepository.setPreferredSource(b, "odysee")
        assertTrue("ya" !in lib.feedKeys())
        assertTrue("oa" in lib.feedKeys())
    }

    @Test fun aRowThisBuildCannotReadDoesNotStopTheSyncThatAppliedIt() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt))
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        // why: a peer on a newer app can sync a content type this build does not know; Room's reader of the column throws for it
        lib.db.useWriterConnection { it.execSQL("UPDATE media_link_members SET type = 'FROM_A_NEWER_APP'") }
        lib.copies.rematchAfterSync(setOf("media_link_members"))
    }

    @Test fun theFirstSyncedBatchOfARunRebuildsTheGroupsWhateverItTouched() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt))
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.feedWrites.store(listOf(video(yt, "ya"), video(pt, "pa", at = t0 + day)))
        // why: as a run left them that ended after it stored a page of feed rows and before the batch was over
        lib.db.matches().deleteAll()
        lib.copies.rematchAfterSync(setOf("history"))
        assertEquals(setOf("ya", "pa"), lib.db.matches().list().map { it.itemId }.toSet())

        lib.db.matches().deleteAll()
        lib.copies.rematchAfterSync(setOf("history"))
        assertTrue(lib.db.matches().list().isEmpty())
        lib.copies.rematchAfterSync(setOf("history", "feed_items"))
        assertEquals(2, lib.db.matches().list().size)
    }

    @Test fun theMediaLinkPageIndexUsesOnlyItsOwnLink() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt, od))
        val a = lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val b = lib.mediaLinkRepository.newMediaLink(yt.asMember(), od.asMember())
        lib.mediaLinkRepository.setSourceOrder(listOf(YOUTUBE_SOURCE, "peertube", "odysee"))
        lib.mediaLinkRepository.setPreferredSource(b, "odysee")
        val ya = video(yt, "ya")
        val pa = video(pt, "pa", at = t0 + day)
        val oa = video(od, "oa", at = t0 + day)
        lib.feedWrites.store(listOf(ya, pa, oa))
        val yaKey = ItemKey(ya.source, ya.itemId)
        val union = lib.mediaLinkRepository.matchIndex().first()
        val onA = lib.mediaLinkRepository.matchIndex(a).first()
        val onB = lib.mediaLinkRepository.matchIndex(b).first()
        assertEquals(setOf(pa, oa), union.otherCopies(yaKey).toSet())
        assertEquals(listOf(pa), onA.otherCopies(yaKey))
        assertEquals(listOf(oa), onB.otherCopies(yaKey))
        assertEquals(false, onA.yields(yaKey))
        assertEquals(true, onB.yields(yaKey))
        assertEquals(true, union.yields(yaKey))
        assertEquals(emptyList(), onB.otherCopies(ItemKey(pa.source, pa.itemId)))
    }

    @Test fun copiesOfListsTheDistinctCopiesOverAllLinks() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt, od))
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), od.asMember())
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.feedWrites.store(listOf(video(yt, "ya"), video(pt, "pa", at = t0 + day), video(od, "oa", at = t0 + day)))
        val copies = lib.db.matches().copiesOf(YOUTUBE_SOURCE, "ya")
        assertEquals(listOf("oa", "pa"), copies.map { it.itemId }.sorted())
    }

    @Test fun aFinishedMarkIsSharedAcrossSeriesCopiesButPositionIsNot() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(animeA, animeB))
        lib.mediaLinkRepository.newMediaLink(animeA.asMember(ContentType.VIDEO), animeB.asMember(ContentType.VIDEO))
        val n1 = entry(animeA, "n1", 1.0, type = ContentType.VIDEO, duration = 1400)
        val k1 = entry(animeB, "k1", 1.0, type = ContentType.VIDEO, duration = 900)
        val n2 = entry(animeA, "n2", 2.0, type = ContentType.VIDEO, duration = 1400)
        lib.feedWrites.store(listOf(n1, k1, n2))
        lib.history.recordProgress(n1.toPlayItem(), 120_000, 1_400_000, live = false)
        assertEquals(0, lib.db.history().get(animeB.source, "k1")?.positionMillis ?: 0)
        assertTrue(lib.db.history().get(animeB.source, "k1")?.finished != true)
        lib.history.markWatched(n1.toPlayItem())
        val copy = lib.db.history().get(animeB.source, "k1")!!
        assertEquals(true, copy.finished)
        assertEquals(0, copy.positionMillis)
        assertNull(lib.db.history().get(animeA.source, "n2"))
        lib.history.markUnwatched(animeB.source, "k1")
        // why: a series copy shares only the mark, so unmarking keeps the other copy's own position
        assertEquals(false, lib.db.history().get(animeA.source, "n1")?.finished)
        assertNull(lib.db.history().get(animeB.source, "k1"))
    }

    @Test fun markingAComicCopyFinishedGivesTheOtherAHistoryRowAtPositionZero() = runTest {
        val (lib, _) = seriesLink()
        val a3 = entry(mangaA, "a3", 3.0, section = 1)
        val b3 = entry(mangaB, "b3", 3.0, section = 1)
        lib.feedWrites.store(listOf(a3, b3))
        lib.history.markWatched(b3.toPlayItem())
        val copy = lib.db.history().get(mangaA.source, "a3")!!
        assertEquals(true, copy.finished)
        assertEquals(0, copy.positionMillis)
    }

    @Test fun comicsMarkedTogetherFinishTheirCopiesAndCountThemOnTheOtherWork() = runTest {
        val (lib, _) = seriesLink()
        val read = listOf(entry(mangaB, "b3", 3.0), entry(mangaB, "b4", 4.0))
        lib.feedWrites.store(read + listOf(entry(mangaA, "a3", 3.0), entry(mangaA, "a4", 4.0)))
        lib.tracking.save(TrackedWork(mangaA.source, mangaA.creatorId, ContentType.COMIC, "Show", addedAtMillis = 1, updatedAtMillis = 1))
        lib.history.markWatched(read.map { it.toPlayItem() })
        assertEquals(listOf(true, true), listOf("a3", "a4").map { lib.db.history().get(mangaA.source, it)?.finished })
        assertEquals(2, lib.db.tracked().get(mangaA.source, mangaA.creatorId)?.progress)
        lib.history.markUnwatched(mangaB.source, listOf("b3", "b4"))
        assertEquals(listOf(false, false), listOf("a3", "a4").map { lib.db.history().get(mangaA.source, it)?.finished })
        assertEquals(0, lib.db.tracked().get(mangaA.source, mangaA.creatorId)?.progress)
    }

    @Test fun videoCopiesStillShareThePositionAndTheMark() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt))
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        val ya = video(yt, "ya")
        val pa = video(pt, "pa", at = t0 + day, duration = 601)
        lib.feedWrites.store(listOf(ya, pa))
        lib.history.recordProgress(ya.toPlayItem(), 120_000, 600_000, live = false)
        assertEquals(120_000, lib.db.history().get(pt.source, "pa")?.positionMillis)
        lib.history.markWatched(pa.toPlayItem())
        assertEquals(true, lib.db.history().get(yt.source, "ya")?.finished)
    }

    @Test fun aFreshEntryThatCopiesAKnownOneIsNotNews() = runTest {
        val (lib, _) = seriesLink()
        lib.feedWrites.store(listOf(entry(mangaA, "a3", 3.0, section = 1)))
        val b3 = entry(mangaB, "b3", 3.0, section = 1)
        val b4 = entry(mangaB, "b4", 4.0)
        assertEquals(listOf(b4), lib.copies.onlyFirstCopies(listOf(b3, b4)))
    }

    @Test fun aFreshEpisodeOfALaterSeasonIsNewsBesideOneWithoutASeason() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(animeA, animeB))
        lib.mediaLinkRepository.newMediaLink(animeA.asMember(), animeB.asMember())
        lib.feedWrites.store(listOf(entry(animeB, "b1", 1.0, type = ContentType.VIDEO)))
        val a21 = entry(animeA, "a21", 1.0, section = 2, type = ContentType.VIDEO)
        assertEquals(listOf(a21), lib.copies.onlyFirstCopies(listOf(a21)))
    }

    @Test fun aFreshVideoCopiedInAnotherLinkOfItsChannelIsNotNews() = runTest {
        val lib = testGraph()
        lib.db.subscriptions().insertIgnore(listOf(yt, pt, od))
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), pt.asMember())
        lib.mediaLinkRepository.newMediaLink(yt.asMember(), od.asMember())
        lib.feedWrites.store(listOf(video(yt, "ya")))
        val oa = video(od, "oa", at = t0 + day)
        assertEquals(emptyList(), lib.copies.onlyFirstCopies(listOf(oa)))
        val pa = video(pt, "pa", at = t0 + day)
        assertEquals(emptyList(), lib.copies.onlyFirstCopies(listOf(pa)))
    }

    @Test fun aFreshEntryOfAnUnlinkedSeriesIsStillNews() = runTest {
        val (lib, _) = seriesLink()
        lib.feedWrites.store(listOf(entry(mangaA, "a3", 3.0)))
        val other = entry(animeA, "n3", 3.0, type = ContentType.VIDEO, duration = 1400)
        assertEquals(listOf(other), lib.copies.onlyFirstCopies(listOf(other)))
    }
}
