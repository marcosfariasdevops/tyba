package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun sub(
    id: String,
    kind: SubscriptionKind = SubscriptionKind.CHANNEL,
    avatar: String? = null,
    gap: Long? = null,
    family: String? = null,
) = Subscription("s", id, id, avatar = avatar, uploadGapMillis = gap, family = family, kind = kind)

private fun work(
    id: String,
    type: ContentType,
    kind: SubscriptionKind = SubscriptionKind.CHANNEL,
    items: Int = 1,
    newest: Long = 1,
    cover: String? = null,
    avatar: String? = null,
    gap: Long? = null,
    family: String? = null,
) = DrownedWork(sub(id, kind, avatar, gap, family), type, items, newest, cover)

private fun item(creator: String, id: String, type: ContentType, at: Long, thumbnail: String? = null, rating: ContentRating? = null) = FeedItem("s", id, creator, creator, type, id, "https://x/$id", thumbnail = thumbnail, publishedAtMillis = at, fetchedAtMillis = at, contentRating = rating)

class HighlightsTest {
    @Test fun aSeriesIsClassifiedByItsContentType() {
        val expected = mapOf(
            ContentType.VIDEO to HighlightKind.SERIES,
            ContentType.LIVE to HighlightKind.SERIES,
            ContentType.COMIC to HighlightKind.COMICS,
            ContentType.BOOK to HighlightKind.BOOKS,
            ContentType.AUDIOBOOK to HighlightKind.BOOKS,
            ContentType.PODCAST to HighlightKind.PODCASTS,
            ContentType.MUSIC to HighlightKind.MUSIC,
        )
        assertEquals(ContentType.entries.toSet(), expected.keys)
        expected.forEach { (type, kind) -> assertEquals(kind, highlightKind(SubscriptionKind.SERIES, type), "series of $type") }
    }

    @Test fun aChannelIsClassifiedByItsContentType() {
        val expected = mapOf(
            ContentType.PODCAST to HighlightKind.PODCASTS,
            ContentType.MUSIC to HighlightKind.MUSIC,
            ContentType.COMIC to HighlightKind.COMICS,
            ContentType.BOOK to HighlightKind.BOOKS,
            ContentType.AUDIOBOOK to HighlightKind.BOOKS,
            ContentType.VIDEO to HighlightKind.VIDEOS,
            ContentType.LIVE to HighlightKind.VIDEOS,
        )
        assertEquals(ContentType.entries.toSet(), expected.keys)
        expected.forEach { (type, kind) -> assertEquals(kind, highlightKind(SubscriptionKind.CHANNEL, type), "channel of $type") }
    }

    @Test fun noDrownedSubscriptionsMakeNoGroups() {
        assertTrue(highlightGroups(emptyList(), nowMillis = 0).isEmpty())
    }

    @Test fun aKindWithoutEntriesHasNoGroup() {
        val groups = highlightGroups(listOf(work("a", ContentType.PODCAST), work("b", ContentType.COMIC, SubscriptionKind.SERIES)), nowMillis = 0)
        assertEquals(listOf(HighlightKind.COMICS, HighlightKind.PODCASTS), groups.map { it.kind })
    }

    @Test fun aSubscriptionWithNothingUnseenHasNoEntry() {
        assertTrue(highlightGroups(listOf(work("a", ContentType.PODCAST, items = 0)), nowMillis = 0).isEmpty())
    }

    @Test fun groupsComeInDisplayOrder() {
        val groups = highlightGroups(
            listOf(
                work("rare", ContentType.VIDEO),
                work("music", ContentType.MUSIC),
                work("books", ContentType.BOOK, SubscriptionKind.SERIES),
                work("series", ContentType.VIDEO, SubscriptionKind.SERIES),
                work("pod", ContentType.PODCAST),
                work("comics", ContentType.COMIC),
            ),
            nowMillis = 0,
        )
        assertEquals(listOf(HighlightKind.SERIES, HighlightKind.COMICS, HighlightKind.MUSIC, HighlightKind.PODCASTS, HighlightKind.BOOKS, HighlightKind.VIDEOS), groups.map { it.kind })
    }

    @Test fun entriesComeNewestFirst() {
        val group = highlightGroups(listOf(work("old", ContentType.PODCAST, newest = 10), work("new", ContentType.PODCAST, newest = 30), work("mid", ContentType.PODCAST, newest = 20)), nowMillis = 0).single()
        assertEquals(listOf("new", "mid", "old"), group.entries.map { it.key.creatorId })
    }

    @Test fun aGroupCountsItsWorksAndItems() {
        val group = highlightGroups(listOf(work("a", ContentType.MUSIC, items = 3), work("b", ContentType.MUSIC, items = 4)), nowMillis = 0).single()
        assertEquals(2, group.works)
        assertEquals(7, group.items)
    }

    @Test fun aGroupKeepsTheFirstThreeCovers() {
        val group = highlightGroups(
            listOf(
                work("a", ContentType.BOOK, newest = 5, cover = "a"),
                work("b", ContentType.BOOK, newest = 4),
                work("c", ContentType.BOOK, newest = 3, cover = "c"),
                work("d", ContentType.BOOK, newest = 2, cover = "d"),
                work("e", ContentType.BOOK, newest = 1, cover = "e"),
            ),
            nowMillis = 0,
        ).single()
        assertEquals(listOf("a", "c", "d"), group.covers)
        assertEquals(5, group.works)
    }

    @Test fun anEntryFallsBackToTheAvatarWithoutAThumbnail() {
        val entries = highlightGroups(
            listOf(
                work("thumb", ContentType.COMIC, newest = 3, cover = "t", avatar = "a1"),
                work("avatar", ContentType.COMIC, newest = 2, avatar = "a2"),
                work("none", ContentType.COMIC, newest = 1),
            ),
            nowMillis = 0,
        ).single().entries
        assertEquals(listOf("t", "a2", null), entries.map { it.cover })
    }

    @Test fun anEntryCarriesItsKeyNameAndNumbers() {
        val entry = highlightGroups(listOf(work("a", ContentType.PODCAST, items = 2, newest = 9)), nowMillis = 9).single().entries.single()
        assertEquals(HighlightEntry(SubKey("s", "a"), "a", null, 2, 9), entry)
    }

    @Test fun anEntryCarriesItsFrequencyPausedFlagAndAvatar() {
        val day = 24 * HOUR_MILLIS
        val newest = 1_000L
        val work = work("a", ContentType.VIDEO, items = 2, newest = newest, cover = "thumb.png", avatar = "avatar.png", gap = 7 * day, family = "VIDEO")
        val entry = highlightGroups(listOf(work), nowMillis = newest + 22 * day).single().entries.single()
        assertEquals("thumb.png", entry.cover)
        assertEquals("avatar.png", entry.avatar)
        assertEquals(UploadFrequency.WEEKLY, entry.frequency)
        assertTrue(entry.paused)
        assertFalse(highlightGroups(listOf(work), nowMillis = newest + 21 * day).single().entries.single().paused)
    }

    @Test fun theDominantTypeIsTheOneWithMostUnseenItems() {
        val rows = listOf(item("a", "1", ContentType.VIDEO, 50), item("a", "2", ContentType.PODCAST, 10), item("a", "3", ContentType.PODCAST, 20), item("a", "4", ContentType.PODCAST, 30))
        val summary = unseenOf(rows, ContentGate()).getValue(SubKey("s", "a"))
        assertEquals(ContentType.PODCAST, summary.dominantType)
        assertEquals(4, summary.newItems)
    }

    @Test fun aTieGoesToTheTypeWithTheNewestItem() {
        val summary = unseenOf(listOf(item("a", "1", ContentType.VIDEO, 50), item("a", "2", ContentType.PODCAST, 10)), ContentGate()).getValue(SubKey("s", "a"))
        assertEquals(ContentType.VIDEO, summary.dominantType)
    }

    @Test fun theNewestItemGivesTheTimeAndTheCover() {
        val rows = listOf(item("a", "1", ContentType.VIDEO, 50, "new"), item("a", "2", ContentType.VIDEO, 10, "old"))
        val summary = unseenOf(rows, ContentGate()).getValue(SubKey("s", "a"))
        assertEquals(50, summary.newestMillis)
        assertEquals("new", summary.cover)
        assertNull(unseenOf(listOf(item("a", "1", ContentType.VIDEO, 50)), ContentGate()).getValue(SubKey("s", "a")).cover)
    }

    @Test fun anItemWithoutAPublishTimeIsDatedByWhenItWasFetched() {
        val row = FeedItem("s", "1", "a", "a", ContentType.VIDEO, "1", "u", thumbnail = "t", publishedAtMillis = null, fetchedAtMillis = 70)
        assertEquals(70, unseenOf(listOf(row), ContentGate()).getValue(SubKey("s", "a")).newestMillis)
    }

    @Test fun aHiddenItemNeitherCountsNorGivesTheCover() {
        val gate = ContentGate(max = ContentRating.SUGGESTIVE)
        val rows = listOf(item("a", "hidden", ContentType.COMIC, 90, "leak", ContentRating.EROTICA), item("a", "shown", ContentType.COMIC, 10, "ok", ContentRating.SAFE))
        val summary = unseenOf(rows, gate).getValue(SubKey("s", "a"))
        assertEquals(1, summary.newItems)
        assertEquals(10, summary.newestMillis)
        assertEquals("ok", summary.cover)
        assertTrue(unseenOf(rows.take(1), gate).isEmpty())
    }

    @Test fun aBlurredItemCountsButGivesNoCover() {
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        val rows = listOf(item("a", "blurred", ContentType.COMIC, 90, "blur", ContentRating.EROTICA), item("a", "shown", ContentType.COMIC, 10, "ok", ContentRating.SAFE))
        val summary = unseenOf(rows, gate).getValue(SubKey("s", "a"))
        assertEquals(2, summary.newItems)
        assertEquals(90, summary.newestMillis)
        assertEquals("ok", summary.cover)
        assertNull(unseenOf(rows.take(1), gate).getValue(SubKey("s", "a")).cover)
    }

    @Test fun aWorkWhoseEveryUnseenItemIsBlurredIsMarkedBlurred() {
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        val blurredOnly = listOf(item("a", "1", ContentType.COMIC, 90, "blur", ContentRating.EROTICA), item("a", "2", ContentType.COMIC, 10, "blur2", ContentRating.EROTICA))
        val mixed = listOf(item("b", "1", ContentType.COMIC, 90, "blur", ContentRating.EROTICA), item("b", "2", ContentType.COMIC, 10, "ok", ContentRating.SAFE))
        val summaries = unseenOf(blurredOnly + mixed, gate)
        assertTrue(summaries.getValue(SubKey("s", "a")).blurred)
        assertFalse(summaries.getValue(SubKey("s", "b")).blurred)
        assertFalse(unseenOf(listOf(item("c", "1", ContentType.COMIC, 5)), ContentGate()).getValue(SubKey("s", "c")).blurred)
    }

    @Test fun aBlurredWorkGivesNoCoverNotEvenItsAvatarAndKeepsTheFlagForItsName() {
        val blurredWork = DrownedWork(sub("a", SubscriptionKind.SERIES, avatar = "avatar"), ContentType.COMIC, 2, 5, cover = null, blurred = true)
        val shownWork = DrownedWork(sub("b", SubscriptionKind.SERIES, avatar = "avatar-b"), ContentType.COMIC, 1, 4, cover = null)
        val group = highlightGroups(listOf(blurredWork, shownWork), nowMillis = 0).single()
        val byKey = group.entries.associateBy { it.key.creatorId }
        assertNull(byKey.getValue("a").cover)
        assertNull(byKey.getValue("a").avatar)
        assertTrue(byKey.getValue("a").blurred)
        assertEquals("avatar-b", byKey.getValue("b").cover)
        assertEquals("avatar-b", byKey.getValue("b").avatar)
        assertFalse(byKey.getValue("b").blurred)
        assertEquals(listOf("avatar-b"), group.covers)
    }

    @Test fun aWorkWithOnlyBlurredItemsLeaksNeitherItsThumbnailNorItsAvatarThroughTheFlow() = runBlocking<Unit> {
        val l = testGraph()
        l.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        l.prefs.set(SfwModePref, true)
        // why: the hourly channel takes the Feed, so the series is the drowned one
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "series", "series", avatar = "avatar", uploadGapMillis = 30 * DAY_MILLIS, kind = SubscriptionKind.SERIES))
        l.db.feed().upsertAll(listOf(item("hourly", "h1", ContentType.VIDEO, 400), item("series", "c1", ContentType.COMIC, 300, "leak.png", ContentRating.EROTICA)))
        val entry = l.get<FeedHighlights>().highlights().first().single().entries.single()
        assertNull(entry.cover)
        assertNull(entry.avatar)
        assertTrue(entry.blurred)
        assertEquals(1, entry.newItems)
    }

    @Test fun highlightsGroupTheDrownedSubscriptionsWithUnseenItems() = runBlocking<Unit> {
        val l = testGraph()
        val subs = l.db.subscriptions()
        subs.upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        subs.upsert(Subscription("s", "weekly", "weekly", avatar = "weekly-avatar", uploadGapMillis = 7 * DAY_MILLIS))
        subs.upsert(Subscription("s", "series", "series", uploadGapMillis = 30 * DAY_MILLIS, kind = SubscriptionKind.SERIES))
        subs.upsert(Subscription("s", "quiet", "quiet", uploadGapMillis = 30 * DAY_MILLIS))
        l.db.feed().upsertAll(
            listOf(
                item("hourly", "h1", ContentType.VIDEO, 400, "h1.png"),
                item("weekly", "w1", ContentType.VIDEO, 100, "w1.png"),
                item("weekly", "w2", ContentType.VIDEO, 200),
                item("series", "c1", ContentType.COMIC, 300, "c1.png"),
                item("series", "c2", ContentType.COMIC, 900, "leak.png", ContentRating.EROTICA),
            ),
        )
        l.db.history().upsert(HistoryEntry("s", "w2", ContentType.VIDEO, "w2", "https://x/w2", creatorId = "weekly", lastWatchedAtMillis = 1, finished = true))
        val groups = l.get<FeedHighlights>().highlights().first()
        assertEquals(listOf(HighlightKind.COMICS, HighlightKind.VIDEOS), groups.map { it.kind })
        assertEquals(
            // why: the test clock (1 000 000 ms) is well within three gaps of any upload here, so nothing is paused
            listOf(HighlightEntry(SubKey("s", "series"), "series", "c1.png", 1, 300, frequency = UploadFrequency.RARELY)),
            groups[0].entries,
        )
        // why: the newest unseen item is w1 once w2 is watched, so the cover is its thumbnail and its avatar stays distinct
        assertEquals(
            listOf(HighlightEntry(SubKey("s", "weekly"), "weekly", "w1.png", 1, 100, frequency = UploadFrequency.WEEKLY, avatar = "weekly-avatar")),
            groups[1].entries,
        )
        // why: c2 is newer but above the default age limit, so it is neither counted (1 item) nor the cover (c1.png)
        assertEquals(listOf("c1.png"), groups[0].covers)
    }

    @Test fun aWatchedNewestUploadKeepsTheSubscriptionActiveWithItsCadence() = runBlocking<Unit> {
        val day = 24 * HOUR_MILLIS
        val now = 100 * day
        val l = testGraph(clock = { now })
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "weekly", "weekly", uploadGapMillis = 7 * day))
        l.db.feed().upsertAll(
            listOf(
                item("hourly", "h1", ContentType.VIDEO, now),
                item("weekly", "seen", ContentType.VIDEO, now - day),
                item("weekly", "unseen", ContentType.VIDEO, now - 30 * day),
            ),
        )
        l.db.history().upsert(HistoryEntry("s", "seen", ContentType.VIDEO, "seen", "https://x/seen", creatorId = "weekly", lastWatchedAtMillis = now - day, finished = true))
        val entry = l.get<FeedHighlights>().highlights().first().single().entries.single()
        assertFalse(entry.paused)
        assertEquals(UploadFrequency.WEEKLY, entry.frequency)
        assertEquals(1, entry.newItems)
        assertEquals(now - 30 * day, entry.newestMillis)
    }

    @Test fun alsoNewGroupsOtherFamiliesAndRareMainFamilySubscriptionsWithUnseenItems() = runBlocking<Unit> {
        val l = testGraph()
        val subs = l.db.subscriptions()
        subs.upsert(Subscription("s", "comic-rare", "Comic rare", uploadGapMillis = 50 * DAY_MILLIS, family = "COMIC"))
        subs.upsert(Subscription("s", "comic-weekly", "Comic weekly", uploadGapMillis = 2 * DAY_MILLIS, family = "COMIC"))
        subs.upsert(Subscription("s", "video", "Video", uploadGapMillis = HOUR_MILLIS, family = "VIDEO"))
        subs.upsert(Subscription("s", "pod", "Pod", uploadGapMillis = 50 * DAY_MILLIS, family = "PODCAST"))
        // why: a main-family subscription with no known gap yet is not Rarely, so it stays in the main feed
        subs.upsert(Subscription("s", "comic-new", "Comic new", family = "COMIC"))
        l.db.feed().upsertAll(
            listOf(
                item("comic-rare", "c1", ContentType.COMIC, 10),
                item("comic-weekly", "c2", ContentType.COMIC, 20),
                item("video", "v1", ContentType.VIDEO, 30),
                item("pod", "p1", ContentType.PODCAST, 40),
                item("comic-new", "c3", ContentType.COMIC, 50),
            ),
        )
        val groups = l.get<FeedHighlights>().alsoNew(FeedKind.COMICS).first()
        assertEquals(listOf(HighlightKind.COMICS, HighlightKind.PODCASTS, HighlightKind.VIDEOS), groups.map { it.kind })
        assertEquals(listOf("comic-rare"), groups.first { it.kind == HighlightKind.COMICS }.entries.map { it.key.creatorId })
        assertEquals(listOf("pod"), groups.first { it.kind == HighlightKind.PODCASTS }.entries.map { it.key.creatorId })
        assertEquals(listOf("video"), groups.first { it.kind == HighlightKind.VIDEOS }.entries.map { it.key.creatorId })
    }

    @Test fun theFeedsDistractionRulesApplyToTheUnseenItems() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "weekly", "weekly", uploadGapMillis = 7 * DAY_MILLIS))
        l.db.feed().upsertAll(
            listOf(
                item("hourly", "h1", ContentType.VIDEO, 400),
                item("weekly", "w1", ContentType.VIDEO, 100),
                item("weekly", "short", ContentType.VIDEO, 200).copy(short = true),
                item("weekly", "live", ContentType.LIVE, 300),
            ),
        )
        assertEquals(3, l.get<FeedHighlights>().highlights().first().single().items)
        l.prefs.set(HideShortsPref, true)
        l.prefs.set(HideLivesPref, true)
        val entry = l.get<FeedHighlights>().highlights().first().single().entries.single()
        assertEquals(HighlightEntry(SubKey("s", "weekly"), "weekly", null, 1, 100, frequency = UploadFrequency.WEEKLY), entry)
    }
}
