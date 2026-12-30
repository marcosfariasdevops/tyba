package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.NewMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.Refresh
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UploadWork
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val S = "s"
private const val START = 1_800_000_000_000L
private const val HOUR = 3_600_000L

/** What the Feed, the Inbox, the follows and the history make of a work of several sources, with no media link (ADR 0030). */
class WorkFeedTest {
    private var now = START
    private val lib = testGraph(clock = { now })
    private val db = lib.db
    private val works: WorkSourceRepository = lib.get()

    private fun source(name: String, type: ContentType = ContentType.COMIC) = WorkSourceInfo(WorkKey(name, S), "Name $name", "https://$name/s", "https://$name/p", type)

    private suspend fun join(vararg names: String, type: ContentType = ContentType.COMIC) = names.drop(1).forEach { works.join(source(names[0], type), source(it, type)) }

    private suspend fun follow(vararg names: String, notify: NotifyMode = NotifyMode.DEFAULT) = names.forEach {
        db.subscriptions().upsert(Subscription(it, S, "Name $it", kind = SubscriptionKind.SERIES, notify = notify, lastRefreshMillis = START - HOUR))
        db.followStates().upsert(FollowState(it, S, baselineComplete = true, baselineAtMillis = START - HOUR))
    }

    private fun entry(source: String, number: Int?, section: Int? = null, type: ContentType = ContentType.COMIC, id: String = "$source$number", at: Long = now) = FeedItem(
        source, id, S, "Name $source", type, "Ch $number", "https://$source/$id", publishedAtMillis = at, fetchedAtMillis = at,
        entry = EntryRef(S, "Name $source", section?.toString(), section, number?.toDouble()),
    )

    private suspend fun store(vararg items: FeedItem) = lib.feedWrites.store(items.toList(), at = now, checked = items.associate { SubKey(it.source, it.creatorId) to null })

    private fun FeedItem.play() = PlayItem(source, itemId, type, title, url, creatorId, creatorName, entry = entry)

    /** The ids of what the Feed lists. */
    private suspend fun shown() = lib.feed.items(FeedFilter()).first().map { it.itemId }.sorted()

    private suspend fun events(): List<InboxEvent> = listOf("a", "b", "c").flatMap { db.inbox().ofSeries(it, S) }

    private suspend fun pendingKeys() = events().filter { it.ackAtMillis == null }.map { it.entryKey }.distinct()

    @Test fun anEntryOfTwoSourcesIsShownOnceFromThePreferredOne() = runTest {
        follow("a", "b")
        store(entry("a", 1), entry("a", 2), entry("b", 2), entry("b", 3))
        assertEquals(listOf("a1", "a2", "b2", "b3"), shown())
        join("a", "b")
        assertEquals(listOf("a1", "a2", "b3"), shown())
        works.reorder(WorkKey("a", S), listOf(WorkKey("b", S), WorkKey("a", S)))
        assertEquals(listOf("a1", "b2", "b3"), shown())
        store(entry("a", 3))
        assertEquals(listOf("a1", "b2", "b3"), shown(), "what arrives later is matched too")
        works.removeSource(WorkKey("a", S), WorkKey("b", S))
        assertEquals(listOf("a1", "a2", "a3", "b2", "b3"), shown())
    }

    @Test fun aPlaceSetByHandDecidesWhatIsOneEntry() = runTest {
        follow("a", "b")
        store(entry("a", 1), entry("b", 10))
        join("a", "b")
        works.placeEntry(EntryKey("b", "b10"), S, EntryPlace(null, 1.0))
        assertEquals(listOf("a1"), shown())
        works.clearPlace(EntryKey("b", "b10"))
        assertEquals(listOf("a1", "b10"), shown())
    }

    @Test fun anEpisodeWithNoSeasonIsNotTakenForOneOfALaterSeason() = runTest {
        follow("a", "b")
        join("a", "b", type = ContentType.VIDEO)
        store(entry("a", 3, section = 2, type = ContentType.VIDEO), entry("b", 3, type = ContentType.VIDEO))
        assertEquals(listOf("a3", "b3"), shown())
        store(entry("a", 4, section = 1, type = ContentType.VIDEO), entry("b", 4, type = ContentType.VIDEO))
        assertEquals(listOf("a3", "a4", "b3"), shown(), "with no season it is of the first")
    }

    @Test fun aMediaLinkAndAWorkNeverHideEveryCopy() = runTest {
        follow("a", "b", "c")
        val all = arrayOf(entry("a", 1), entry("b", 1), entry("c", 1))
        store(*all)
        val (a, b, c) = listOf("a", "b", "c").map { NewMember(MemberKey(it, SubscriptionKind.SERIES, S), "Name $it", type = ContentType.COMIC) }
        val link = lib.mediaLinkRepository.newMediaLink(a, b)
        lib.mediaLinkRepository.addToMediaLink(link, c)
        lib.mediaLinkRepository.setPreferredSource(link, "b")
        join("a", "b")
        assertEquals(1, shown().size)
        lib.mediaLinkRepository.rematchAll()
        assertEquals(1, shown().size)
    }

    @Test fun theInboxHoldsAnEntryOnce() = runTest {
        follow("a", "b")
        join("a", "b")
        store(entry("a", 1))
        now += HOUR
        store(entry("b", 1, at = now))
        assertEquals(1, pendingKeys().size)
    }

    @Test fun joiningAndTakingOutKeyWhatWaitsInTheInboxAgain() = runTest {
        follow("a", "b")
        store(entry("a", 1), entry("b", 1))
        assertEquals(2, pendingKeys().size)
        join("a", "b")
        assertEquals(1, pendingKeys().size)
        works.removeSource(WorkKey("a", S), WorkKey("b", S))
        assertEquals(2, pendingKeys().size)
    }

    @Test fun readingOnASourceThatIsNotFollowedSettlesTheEntry() = runTest {
        follow("b")
        join("a", "b")
        store(entry("b", 1))
        lib.history.markWatched(entry("a", 1).play())
        assertEquals(emptyList(), pendingKeys())
        lib.history.markWatched(entry("a", 2).play())
        now += HOUR
        store(entry("b", 2, at = now))
        assertEquals(emptyList(), pendingKeys(), "read before it came")
    }

    @Test fun joiningSettlesWhatWasReadOnTheOtherSource() = runTest {
        follow("b")
        lib.history.markWatched(entry("a", 1).play())
        store(entry("b", 1), entry("b", 2))
        join("a", "b")
        assertEquals(mapOf("b1" to InboxAckOrigin.CONSUMED, "b2" to null), events().associate { it.itemId to it.ackOrigin })
    }

    /** One refresh round over [items], and the works it posts a notification for. */
    private suspend fun round(vararg items: FeedItem): List<UploadWork> {
        val posted = mutableListOf<UploadWork>()
        lib.prefs.set(NewUploadsPref, true)
        lib.device.onNewUploads = { posted += it }
        val writes = RefreshWrites(lib.get<Refresh>())
        for ((key, list) in items.groupBy { SubKey(it.source, it.creatorId) }) writes.add(checkNotNull(db.subscriptions().get(key.source, key.creatorId)), list, null)
        writes.flush()
        return posted
    }

    @Test fun aWorkPostsOneNotificationForAnEntry() = runTest {
        follow("a", "b")
        join("a", "b")
        val first = round(entry("a", 1), entry("b", 1), entry("b", 2)).single()
        assertEquals(WorkKey("a", S), first.key)
        assertEquals(setOf(1.0, 2.0), first.entries.mapNotNull { it.entry?.number }.toSet())
        assertEquals(2, first.entries.size)
        now += HOUR
        assertEquals(emptyList(), round(entry("a", 2, at = now)), "the other source had it already")
        lib.history.markWatched(entry("b", 3).play())
        assertEquals(emptyList(), round(entry("a", 3, at = now)), "read on the other source")
    }

    @Test fun theBellOfAWorkIsOne() = runTest {
        follow("a", "b")
        join("a", "b")
        lib.subscriptions.setNotify(assertNotNull(db.subscriptions().get("a", S)), NotifyMode.NEVER)
        assertEquals(listOf(NotifyMode.NEVER, NotifyMode.NEVER), db.subscriptions().list().map { it.notify })
        assertEquals(emptyList(), round(entry("b", 1)))
        lib.subscriptions.setShowInInbox(assertNotNull(db.subscriptions().get("b", S)), false)
        assertTrue(db.subscriptions().list().none { it.showInInbox })
    }

    @Test fun aWorkIsFollowedOnce() = runTest {
        follow("b", "c")
        join("a", "b", "c")
        assertEquals("b", lib.subscriptions.of("a", S).first()?.source, "the work is followed from any of its sources")
        assertEquals(listOf("b"), lib.subscriptions.follows().first().map { it.source })
        assertEquals(2, lib.subscriptions.all().first().size)
        lib.subscriptions.remove("a", S)
        assertEquals(emptyList(), db.subscriptions().list())
        assertNull(lib.subscriptions.of("a", S).first())
    }

    @Test fun aSourceIsUnfollowedAloneWhereItIsAskedForAlone() = runTest {
        follow("a", "b", "c")
        join("a", "b", "c")
        store(entry("a", 1), entry("b", 1))
        lib.subscriptions.removeSource("b", S)
        assertEquals(listOf("a", "c"), db.subscriptions().list().map { it.source }.sorted())
        assertEquals(emptyList(), db.matches().list())

        val (a, c) = listOf("a", "c").map { NewMember(MemberKey(it, SubscriptionKind.SERIES, S), "Name $it", type = ContentType.COMIC) }
        lib.mediaLinkRepository.unfollowMember(lib.mediaLinkRepository.newMediaLink(a, c), MemberKey("a", SubscriptionKind.SERIES, S))
        assertEquals(listOf("c"), db.subscriptions().list().map { it.source })
    }

    @Test fun unfollowingShowsNothingInPlaceOfAnother() = runTest {
        follow("a", "b")
        store(entry("a", 1), entry("b", 1))
        join("a", "b")
        lib.subscriptions.remove("b", S)
        assertEquals(emptyList(), db.matches().list())
        assertEquals(emptyList(), pendingKeys())
    }

    @Test fun theWorkStaysFollowedWhenItsFollowedSourceLeaves() = runTest {
        follow("a", notify = NotifyMode.NEVER)
        lib.subscriptions.setAlwaysArchive(SubKey("a", S), true)
        now += HOUR
        join("a", "b")
        works.removeSource(WorkKey("a", S), WorkKey("a", S))
        assertEquals(setOf("a", "b"), db.subscriptions().list().map { it.source }.toSet())
        val moved = assertNotNull(db.subscriptions().get("b", S))
        assertEquals(now, moved.alwaysArchiveSinceMillis, "what came before it is not fetched again")
        assertEquals(listOf<Any?>("Name b", SubscriptionKind.SERIES, NotifyMode.NEVER), listOf(moved.name, moved.kind, moved.notify))
        assertFalse(assertNotNull(db.followStates().get("b", S)).baselineComplete, "its first round is no news")
    }

    @Test fun aSourceTakenOutOfAWorkThatIsNotFollowedFollowsNothing() = runTest {
        join("a", "b")
        works.removeSource(WorkKey("a", S), WorkKey("b", S))
        assertEquals(emptyList(), db.subscriptions().list())
    }

    @Test fun aFinishedEntryIsFinishedOnEverySource() = runTest {
        follow("b")
        store(entry("b", 1), entry("b", 2))
        join("a", "b")
        lib.history.markWatched(entry("a", 1).play())
        assertTrue(assertNotNull(lib.history.statuses().first { it.isNotEmpty() }["b/b1"]).watched)
        assertFalse(lib.history.statuses().first()["b/b2"]?.watched == true)
        works.removeSource(WorkKey("a", S), WorkKey("b", S))
        assertEquals(listOf("a1"), db.history().list().map { it.itemId }, "nothing was written for the other source")
    }

    @Test fun anEntryBegunOnOneSourceIsFinishedWithTheOther() = runTest {
        join("a", "b")
        lib.history.recordPageProgress(entry("b", 1).play(), 3, 20)
        now += HOUR
        lib.history.markWatched(entry("a", 1).play())
        val begun = assertNotNull(db.history().get("b", "b1"))
        assertEquals(listOf<Any?>(true, 3L, START), listOf(begun.finished, begun.positionMillis, begun.lastWatchedAtMillis))
        lib.history.markUnwatched("a", "a1")
        assertFalse(assertNotNull(db.history().get("b", "b1")).finished)
    }

    @Test fun anEpisodeGoesOnFromWhereItWasLeftOnAnySource() = runTest {
        join("a", "b", type = ContentType.VIDEO)
        val onA = entry("a", 1, section = 1, type = ContentType.VIDEO).play()
        val onB = entry("b", 1, section = 1, type = ContentType.VIDEO).play()
        lib.history.recordProgress(onA, 600_000, 3_600_000, live = false)
        assertEquals(600_000, lib.history.resumePosition(onB))
        now += HOUR
        lib.history.recordProgress(onB, 900_000, 3_600_000, live = false)
        assertEquals(900_000, lib.history.resumePosition(onA), "the one played last wins")
        assertEquals(0, lib.history.resumePosition(entry("a", 1, section = 2, type = ContentType.VIDEO, id = "a2-1").play()))
        lib.history.markUnwatched("b", "b1")
        assertEquals(0, lib.history.resumePosition(onA), "a resume point left behind would bring it back")
    }

    @Test fun thePlaceOfAComicStaysWithItsSource() = runTest {
        follow("a", "b")
        store(entry("a", 1), entry("b", 1))
        join("a", "b")
        lib.history.recordPageProgress(entry("a", 1).play(), 3, 20)
        assertNull(db.history().get("b", "b1"), "two sources split a chapter into other pages")
    }

    @Test fun theFeedOfAnotherDeviceIsMatchedOnceTheWorkComes() = runTest {
        follow("a", "b")
        store(entry("a", 1), entry("b", 1))
        db.workSources().upsertAll(listOf(worksRow("a", 0), worksRow("b", 1)))
        lib.copies.rematchAfterSync(setOf("work_sources"))
        assertEquals(listOf("a1"), shown())
        assertEquals(1, pendingKeys().size)
        assertEquals(setOf(ItemKey("a", "a1"), ItemKey("b", "b1")), db.matches().list().map { ItemKey(it.source, it.itemId) }.toSet())
    }

    private fun worksRow(source: String, position: Int) = WorkSource(source, S, "a", S, position, "Name $source", "", null, ContentType.COMIC, START)
}
