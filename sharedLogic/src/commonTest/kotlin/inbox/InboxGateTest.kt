package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The content gate over the Inbox (docs/library.md): an entry it hides counts nowhere, one it blurs stays and counts. */
class InboxGateTest {
    private val mixed = InboxGroupKey.Publisher("rss", "c1")
    private val adult = InboxGroupKey.Publisher("rss", "c2")

    private suspend fun seeded(): TestGraph {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("rss", "c1")
        lib.follow("rss", "c2")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("safe", publishedAtMillis = INBOX_START + INBOX_HOUR),
                inboxEvent("erotica", publishedAtMillis = INBOX_START + 3 * INBOX_HOUR, contentRating = ContentRating.EROTICA),
                inboxEvent("explicit", subCreatorId = "c2", creatorName = "C2", publishedAtMillis = INBOX_START + 2 * INBOX_HOUR, contentRating = ContentRating.PORNOGRAPHIC),
            ),
        )
        return lib
    }

    private suspend fun TestGraph.counts(): Map<InboxGroupKey, Int> = inbox.pendingGroups().first().associate { it.key to it.pendingCount }

    private suspend fun TestGraph.ids(key: InboxGroupKey): List<String> = inbox.entries(key).first().map { it.itemId }

    private suspend fun TestGraph.pendingIds(): Set<String> = db.inbox().list().filter { it.ackAtMillis == null }.map { it.itemId }.toSet()

    private suspend fun TestGraph.allowAll(sfw: Boolean = false, style: SfwStyle = SfwStyle.BLUR) {
        prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        prefs.set(SfwStylePref, style)
        prefs.set(SfwModePref, sfw)
    }

    @Test fun anEntryAboveTheAgeLimitCountsNowhere() = runTest {
        val lib = seeded()

        assertEquals(mapOf<InboxGroupKey, Int>(mixed to 1), lib.counts())
        assertEquals(1, lib.inbox.pendingGroupCount().first())
        assertEquals(mapOf(SubKey("rss", "c1") to FollowNews(1)), lib.inbox.pendingByFollow().first())
        assertEquals(listOf("safe"), lib.ids(mixed))
        assertTrue(lib.ids(adult).isEmpty())
        val group = lib.inbox.pendingGroups().first().single()
        assertEquals(INBOX_START + INBOX_HOUR, group.newestAtMillis)
        assertEquals(ContentVisibility.SHOW, group.visibility)
    }

    @Test fun theListTheCountsAndTheBadgeFollowTheSettings() = runTest {
        val lib = seeded()
        assertEquals(1, lib.inbox.pendingGroupCount().first())

        lib.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        assertEquals(mapOf<InboxGroupKey, Int>(mixed to 2), lib.counts())

        lib.allowAll()
        assertEquals(mapOf<InboxGroupKey, Int>(mixed to 2, adult to 1), lib.counts())
        assertEquals(2, lib.inbox.pendingGroupCount().first())
        assertEquals(listOf("erotica", "safe"), lib.ids(mixed))
        assertEquals(INBOX_START + 3 * INBOX_HOUR, lib.inbox.pendingGroups().first().first().newestAtMillis)

        lib.allowAll(sfw = true, style = SfwStyle.HIDE)
        assertEquals(mapOf<InboxGroupKey, Int>(mixed to 1), lib.counts())
        assertEquals(1, lib.inbox.pendingGroupCount().first())
        assertEquals(listOf("safe"), lib.ids(mixed))

        lib.prefs.set(SfwModePref, false)
        assertEquals(2, lib.inbox.pendingGroupCount().first())
    }

    @Test fun aBlurredEntryStaysAndOnlyAGroupOfBlurredEntriesIsBlurred() = runTest {
        val lib = seeded()
        lib.allowAll(sfw = true)

        assertEquals(mapOf<InboxGroupKey, Int>(mixed to 2, adult to 1), lib.counts())
        assertEquals(2, lib.inbox.pendingGroupCount().first())
        assertEquals(listOf("erotica", "safe"), lib.ids(mixed))
        val groups = lib.inbox.pendingGroups().first().associateBy { it.key }
        assertEquals(ContentVisibility.SHOW, groups.getValue(mixed).visibility)
        assertEquals(ContentVisibility.BLUR, groups.getValue(adult).visibility)

        lib.prefs.set(SfwModePref, false)
        assertTrue(lib.inbox.pendingGroups().first().all { it.visibility == ContentVisibility.SHOW })
    }

    @Test fun groupAcknowledgementsLeaveTheEntriesTheGateHides() = runTest {
        val lib = seeded()

        lib.inbox.acknowledgeGroup(mixed)
        assertEquals(setOf("erotica", "explicit"), lib.pendingIds())
        lib.inbox.acknowledgeAll(setOf(mixed, adult))
        assertEquals(setOf("erotica", "explicit"), lib.pendingIds())

        // why: a blurred entry is listed, so it is acknowledged with its group
        lib.allowAll(sfw = true)
        lib.inbox.acknowledgeAll(setOf(mixed, adult))
        assertTrue(lib.pendingIds().isEmpty())
    }

    @Test fun showInInboxAndTheGateBothApply() = runTest {
        val lib = seeded()
        lib.allowAll(sfw = true)

        lib.subscriptions.setShowInInbox(assertNotNull(lib.db.subscriptions().get("rss", "c1")), false)

        assertEquals(mapOf<InboxGroupKey, Int>(adult to 1), lib.counts())
        lib.prefs.set(SfwStylePref, SfwStyle.HIDE)
        assertEquals(0, lib.inbox.pendingGroupCount().first())
        lib.subscriptions.setShowInInbox(assertNotNull(lib.db.subscriptions().get("rss", "c1")), true)
        assertEquals(mapOf<InboxGroupKey, Int>(mixed to 1), lib.counts())
    }

    @Test fun theGateSaysWhatEmptiedTheInbox() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        suspend fun hiddenBy() = lib.gatekeeper.hiddenBy(StoredList.Inbox).first()
        assertNull(hiddenBy())
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(listOf(inboxEvent("erotica", contentRating = ContentRating.EROTICA)))

        assertEquals(HiddenBy.AGE_LIMIT, hiddenBy())
        lib.allowAll(sfw = true, style = SfwStyle.HIDE)
        assertEquals(HiddenBy.SFW_MODE, hiddenBy())
        lib.prefs.set(SfwStylePref, SfwStyle.BLUR)
        assertNull(hiddenBy())
    }

    @Test fun aGroupNamesTheFollowsAndTypesOfTheEntriesItLists() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("manga", "show", name = "Show")
        lib.follow("manga", "scans", name = "Scans")
        lib.follow("rss", "c1")
        val viaChannel: InboxEvent = chapterEvent(2.0, "ch2", INBOX_START + INBOX_HOUR).copy(creatorId = "scans", subCreatorId = "scans")
        lib.db.inbox().insertIgnore(
            listOf(
                chapterEvent(1.0, "ch1", INBOX_START),
                viaChannel,
                inboxEvent("video", publishedAtMillis = INBOX_START),
                inboxEvent("live", publishedAtMillis = INBOX_START).copy(type = ContentType.LIVE),
                inboxEvent("hidden", contentRating = ContentRating.EROTICA).copy(type = ContentType.COMIC),
            ),
        )

        val groups = lib.inbox.pendingGroups().first().associateBy { it.key }

        val series = groups.getValue(InboxGroupKey.Series(WorkKey("manga", "series-1")))
        assertEquals(setOf(SubKey("manga", "show"), SubKey("manga", "scans")), series.follows)
        assertEquals(setOf(ContentType.COMIC), series.contentTypes)
        assertEquals(2, series.pendingCount)
        val publisher = groups.getValue(mixed)
        assertEquals(setOf(SubKey("rss", "c1")), publisher.follows)
        assertEquals(setOf(ContentType.VIDEO, ContentType.LIVE), publisher.contentTypes)
        assertEquals(2, publisher.pendingCount)
    }
}
