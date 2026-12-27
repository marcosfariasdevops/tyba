package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideMembersOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.publish
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What narrows the Inbox entry by entry (#1464): the screen's filters, which leave the badge alone, and the Feed's distraction rules, which do not. */
class InboxFilterTest {
    private val busy = InboxGroupKey.Publisher("rss", "busy")
    private val quiet = InboxGroupKey.Publisher("yt", "quiet")

    private fun item(id: String, source: String, creator: String, hour: Int, type: ContentType = ContentType.VIDEO) = FeedItem(
        source, id, creator, creator.replaceFirstChar { it.uppercase() }, type, "Title $id", "https://x/$id",
        publishedAtMillis = INBOX_START + hour * INBOX_HOUR, fetchedAtMillis = INBOX_START + hour * INBOX_HOUR,
    )

    /** A channel with a video, a short, a live and a members-only video, and one with a video alone. */
    private suspend fun seeded(): TestGraph {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("rss", "busy")
        lib.follow("yt", "quiet")
        lib.publish(
            listOf(
                item("video", "rss", "busy", hour = 1),
                item("short", "rss", "busy", hour = 2).copy(short = true),
                item("live", "rss", "busy", hour = 3, type = ContentType.LIVE),
                item("members", "rss", "busy", hour = 4).copy(membersOnly = true),
                item("other", "yt", "quiet", hour = 5),
            ),
        )
        return lib
    }

    private suspend fun TestGraph.counts(filter: InboxFilter = InboxFilter()) = inbox.pendingGroups(filter).first().associate { it.key to it.pendingCount }

    private suspend fun TestGraph.ids(key: InboxGroupKey, filter: InboxFilter = InboxFilter()) = inbox.entries(key, filter).first().map { it.itemId }

    private suspend fun TestGraph.pendingIds() = db.inbox().list().filter { it.ackAtMillis == null }.map { it.itemId }.toSet()

    @Test fun anExcludedTypeLeavesTheGroupsEntriesAndCountsButNotTheBadge() = runTest {
        val lib = seeded()
        val noLives = InboxFilter(excludedTypes = setOf(ContentType.LIVE))

        assertEquals(mapOf<InboxGroupKey, Int>(busy to 3, quiet to 1), lib.counts(noLives))
        assertEquals(listOf("members", "short", "video"), lib.ids(busy, noLives))
        val group = lib.inbox.pendingGroups(noLives).first().single { it.key == busy }
        assertEquals(setOf(ContentType.VIDEO), group.contentTypes)

        val livesOnly = InboxFilter(types = setOf(ContentType.LIVE))
        assertEquals(mapOf<InboxGroupKey, Int>(busy to 1), lib.counts(livesOnly))
        assertEquals(INBOX_START + 3 * INBOX_HOUR, lib.inbox.pendingGroups(livesOnly).first().single().newestAtMillis)
        assertEquals(2, lib.inbox.pendingGroupCount().first())
    }

    @Test fun sourcesAndFollowsPickEntriesAndAnExclusionWins() = runTest {
        val lib = seeded()

        assertEquals(setOf<InboxGroupKey>(quiet), lib.counts(InboxFilter(sources = setOf("yt"))).keys)
        assertEquals(setOf<InboxGroupKey>(busy), lib.counts(InboxFilter(follows = setOf(SubKey("rss", "busy")))).keys)
        assertTrue(lib.counts(InboxFilter(follows = emptySet())).isEmpty())
        val both = setOf(SubKey("rss", "busy"), SubKey("yt", "quiet"))
        assertEquals(setOf<InboxGroupKey>(quiet), lib.counts(InboxFilter(follows = both, excludedFollows = setOf(SubKey("rss", "busy")))).keys)
        assertTrue(lib.ids(busy, InboxFilter(excludedFollows = both)).isEmpty())
    }

    @Test fun aFilteredAcknowledgementLeavesWhatTheFilterHides() = runTest {
        val lib = seeded()
        val keys = setOf<InboxGroupKey>(busy, quiet)

        val token = lib.inbox.acknowledgeAll(keys, filter = InboxFilter(excludedTypes = setOf(ContentType.LIVE)))

        assertEquals(4, token.entries)
        assertEquals(setOf("live"), lib.pendingIds())
        assertEquals(mapOf<InboxGroupKey, Int>(busy to 1), lib.counts())
        lib.inbox.undo(token)
        assertEquals(5, lib.pendingIds().size)
    }

    @Test fun anAgeLimitReachesEveryGivenGroupAndOneUndoBringsThemAllBack() = runTest {
        val lib = seeded()

        val token = lib.inbox.acknowledgeAll(setOf(busy, quiet), olderThanMillis = INBOX_START + 5 * INBOX_HOUR)
        assertEquals(setOf("other"), lib.pendingIds())
        assertEquals(4, token.entries)

        val none = lib.inbox.acknowledgeAll(setOf(busy, quiet), olderThanMillis = INBOX_START + 5 * INBOX_HOUR)
        assertEquals(0, none.entries)
        lib.inbox.undo(token)
        assertEquals(mapOf<InboxGroupKey, Int>(busy to 4, quiet to 1), lib.counts())
    }

    @Test fun theCopiesOfOneEntryCountOnceInTheToken() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(listOf(inboxEvent("one", entryKey = "rss:same"), inboxEvent("two", entryKey = "rss:same"), inboxEvent("three")))

        assertEquals(2, lib.inbox.acknowledgeGroup(InboxGroupKey.Publisher("rss", "c1")).entries)
    }

    @Test fun theShortsLivesAndMembersOnlySwitchesHideEntriesFromEveryRead() = runTest {
        val lib = seeded()

        lib.prefs.set(HideShortsPref, true)
        assertEquals(listOf("members", "live", "video"), lib.ids(busy))
        lib.prefs.set(HideLivesPref, true)
        assertEquals(listOf("members", "video"), lib.ids(busy))
        lib.prefs.set(HideMembersOnlyPref, true)
        assertEquals(listOf("video"), lib.ids(busy))
        assertEquals(mapOf<InboxGroupKey, Int>(busy to 1, quiet to 1), lib.counts())
    }

    @Test fun aHiddenShortOrMembersOnlyEntryStaysHiddenAfterTheFeedPrune() = runTest {
        val lib = seeded()
        lib.prefs.set(HideShortsPref, true)
        lib.prefs.set(HideMembersOnlyPref, true)
        val pruneAll = INBOX_START + INBOX_DAY

        lib.db.feed().deleteFetchedBefore(pruneAll)

        assertEquals(setOf("short", "members"), lib.db.feed().list().map { it.itemId }.toSet())
        assertEquals(listOf("live", "video"), lib.ids(busy))
        assertEquals(mapOf<InboxGroupKey, Int>(busy to 2, quiet to 1), lib.counts())

        lib.prefs.set(HideShortsPref, false)
        lib.prefs.set(HideMembersOnlyPref, false)
        lib.inbox.acknowledgeGroup(busy)
        lib.db.feed().deleteFetchedBefore(pruneAll)
        assertTrue(lib.db.feed().list().isEmpty(), "a row no pending entry needs goes")
    }

    @Test fun aBurstOfFeedWritesReadsTheGroupsOnceAndAnAcknowledgementAtOnce() = runBlocking {
        val lib = seeded()
        val reads = MutableStateFlow(0)
        val reader = launch { lib.db.pendingParts(lib.prefs).collect { reads.update { it + 1 } } }
        reads.first { it > 0 }
        delay(1_500)
        val before = reads.value

        repeat(5) { n ->
            lib.db.feed().upsertAll(listOf(item("new$n", "rss", "busy", hour = 6)))
            delay(100)
        }
        assertEquals(before, reads.value)
        withTimeout(10_000) { reads.first { it > before } }
        delay(500)
        assertEquals(before + 1, reads.value)

        lib.inbox.acknowledgeGroup(quiet)
        withTimeout(900) { reads.first { it > before + 1 } }
        reader.cancelAndJoin()
    }

    @Test fun aNewReaderReadsTheGroupsOnceAndAFollowHiddenFromTheInboxLeavesAtOnce() = runBlocking {
        val lib = seeded()
        val reads = MutableStateFlow(0)
        val reader = launch { lib.db.pendingParts(lib.prefs).collect { reads.update { it + 1 } } }
        reads.first { it > 0 }
        delay(1_500)
        assertEquals(1, reads.value)

        lib.db.subscriptions().setShowInInbox("yt", "quiet", shown = false)
        withTimeout(900) { reads.first { it > 1 } }
        assertEquals(mapOf<InboxGroupKey, Int>(busy to 4), lib.counts())
        reader.cancelAndJoin()
    }

    @Test fun aSeriesIsPickedAndLeftOutApartFromTheVideosOfTheSameFollow() = runTest {
        val lib = seeded()
        lib.publish(listOf(item("episode", "rss", "busy", hour = 6).copy(entry = EntryRef("show", "Show", number = 1.0))))

        assertEquals(1, lib.counts(InboxFilter(series = true)).values.sum())
        assertEquals(mapOf<InboxGroupKey, Int>(busy to 3, quiet to 1), lib.counts(InboxFilter(types = setOf(ContentType.VIDEO))))
        assertEquals(mapOf<InboxGroupKey, Int>(busy to 4, quiet to 1), lib.counts(InboxFilter(excludedSeries = true)))

        val token = lib.inbox.acknowledgeAll(lib.counts().keys, filter = InboxFilter(series = true))
        assertEquals(1, token.entries)
        assertEquals(setOf("video", "short", "live", "members", "other"), lib.pendingIds())
    }

    @Test fun aShortOfAnOlderFollowGenerationGoesWithTheFeedPrune() = runTest {
        val lib = seeded()
        lib.db.followStates().upsert(FollowState("rss", "busy", generation = 1, baselineComplete = true, baselineAtMillis = INBOX_START))

        lib.db.feed().deleteFetchedBefore(INBOX_START + INBOX_DAY)

        assertTrue(lib.db.feed().list().isEmpty(), "an entry no Inbox shows keeps no feed row")
    }

    @Test fun aHiddenWordHidesEntriesAndTheBadgeFollows() = runTest {
        val lib = seeded()
        assertEquals(2, lib.inbox.pendingGroupCount().first())

        lib.prefs.set(HiddenWordsPref, listOf(HiddenWord("other"), HiddenWord("short")))

        assertEquals(mapOf<InboxGroupKey, Int>(busy to 3), lib.counts())
        assertEquals(1, lib.inbox.pendingGroupCount().first())
        assertEquals(listOf("members", "live", "video"), lib.ids(busy))
        assertTrue(lib.ids(quiet).isEmpty())

        lib.prefs.set(HiddenWordsPref, listOf(HiddenWord("busy", inChannel = true)))
        assertEquals(mapOf<InboxGroupKey, Int>(quiet to 1), lib.counts())

        lib.prefs.set(HiddenWordsPref, emptyList())
        assertEquals(2, lib.inbox.pendingGroupCount().first())
        assertEquals(5, lib.pendingIds().size)
    }

    @Test fun groupAcknowledgementsLeaveWhatTheDistractionRulesHide() = runTest {
        val lib = seeded()
        lib.prefs.set(HideShortsPref, true)
        lib.prefs.set(HiddenWordsPref, listOf(HiddenWord("members")))

        lib.inbox.acknowledgeGroup(busy)
        assertEquals(setOf("short", "members", "other"), lib.pendingIds())

        lib.prefs.set(HideShortsPref, false)
        lib.prefs.set(HiddenWordsPref, emptyList())
        assertEquals(mapOf<InboxGroupKey, Int>(busy to 2, quiet to 1), lib.counts())
    }

    @Test fun anInboxTheDistractionRulesEmptiedIsNotTheGatesDoing() = runTest {
        val lib = seeded()
        lib.prefs.set(HiddenWordsPref, listOf(HiddenWord("title")))

        assertEquals(0, lib.inbox.pendingGroupCount().first())
        assertNull(lib.gatekeeper.hiddenBy(StoredList.Inbox).first())
    }
}
