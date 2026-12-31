package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.follow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.inboxEvent
import io.gitlab.marcosfariasdev.tyba.testing.pendingEvent
import io.gitlab.marcosfariasdev.tyba.testing.publish
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
) = HighlightedWork(sub(id, kind, avatar, gap, family), type, items, newest, cover)

private fun item(creator: String, id: String, type: ContentType, at: Long, thumbnail: String? = null, rating: ContentRating? = null) = FeedItem("s", id, creator, creator, type, id, "https://x/$id", thumbnail = thumbnail, publishedAtMillis = at, fetchedAtMillis = at, contentRating = rating)

private fun event(creator: String, id: String, type: ContentType, at: Long, thumbnail: String? = null, rating: ContentRating? = null) = item(creator, id, type, at, thumbnail, rating).pendingEvent()

class HighlightsTest {
    private fun episode(number: Int) = EntryRef("show", "Show", number = number.toDouble())

    /** The one summary of [creator], whose pending entries are all of a series or none is. */
    private fun Map<SubKey, List<PendingSummary>>.only(creator: String): PendingSummary = getValue(SubKey("s", creator)).single()

    @Test fun aSeriesIsClassifiedByItsContentType() {
        val expected = mapOf(
            ContentType.VIDEO to HighlightKind.SERIES,
            ContentType.LIVE to HighlightKind.SERIES,
            ContentType.COMIC to HighlightKind.COMICS,
            ContentType.BOOK to HighlightKind.BOOKS,
            ContentType.AUDIOBOOK to HighlightKind.AUDIOBOOKS,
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
            ContentType.AUDIOBOOK to HighlightKind.AUDIOBOOKS,
            ContentType.VIDEO to HighlightKind.VIDEOS,
            ContentType.LIVE to HighlightKind.VIDEOS,
        )
        assertEquals(ContentType.entries.toSet(), expected.keys)
        expected.forEach { (type, kind) -> assertEquals(kind, highlightKind(SubscriptionKind.CHANNEL, type), "channel of $type") }
    }

    @Test fun aChannelsEpisodesAreSeriesAndNoOtherTypeMoves() {
        for (type in ContentType.entries) {
            val expected = if (type == ContentType.VIDEO || type == ContentType.LIVE) HighlightKind.SERIES else highlightKind(SubscriptionKind.CHANNEL, type)
            assertEquals(expected, highlightKind(SubscriptionKind.CHANNEL, type, series = true), type.name)
        }
    }

    @Test fun aVideoSeriesIsDrawnWithItsPosterBeforeAnEpisodesStill() {
        val entries = highlightGroups(
            listOf(
                work("poster", ContentType.VIDEO, SubscriptionKind.SERIES, newest = 2, cover = "still", avatar = "poster.png"),
                work("still", ContentType.VIDEO, SubscriptionKind.SERIES, newest = 1, cover = "still"),
            ),
            nowMillis = 0,
        ).single().entries
        assertEquals(listOf("poster.png", "still"), entries.map { it.cover })
    }

    @Test fun aChannelInSeriesIsDrawnWithItsPictureBeforeAnEpisodesWideStill() {
        val episodes = work("channel", ContentType.VIDEO, newest = 2, cover = "still", avatar = "picture.png").copy(series = true)
        val videos = work("channel", ContentType.VIDEO, newest = 1, cover = "still", avatar = "picture.png")
        val groups = highlightGroups(listOf(episodes, videos), nowMillis = 0)
        assertEquals(listOf(HighlightKind.SERIES to "picture.png", HighlightKind.VIDEOS to "still"), groups.map { it.kind to it.entries.single().cover })
    }

    @Test fun pendingEpisodesAndStandaloneVideosAreSummedApart() {
        val rows = listOf(event("a", "1", ContentType.VIDEO, 50, "standalone"), event("a", "2", ContentType.VIDEO, 10).copy(entry = episode(2)), event("a", "3", ContentType.VIDEO, 20, "episode").copy(entry = episode(3)))
        val bySeries = pendingOf(rows, ContentGate()).getValue(SubKey("s", "a")).associateBy { it.series }
        assertEquals(PendingSummary(ContentType.VIDEO, 2, 20, "episode", blurred = false, series = true), bySeries[true])
        assertEquals(PendingSummary(ContentType.VIDEO, 1, 50, "standalone", blurred = false, series = false), bySeries[false])
        assertEquals(listOf(true), pendingOf(rows.take(1), ContentGate()) { SubscriptionKind.SERIES }.getValue(SubKey("s", "a")).map { it.series })
    }

    @Test fun aChannelOfBothIsHighlightedInSeriesAndInVideosWithItsOwnCounts() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "mixed", "Mixed", uploadGapMillis = 30 * DAY_MILLIS))
        l.publish(listOf(item("mixed", "v1", ContentType.VIDEO, 100), item("mixed", "e1", ContentType.VIDEO, 200).copy(entry = episode(1)), item("mixed", "e2", ContentType.VIDEO, 300).copy(entry = episode(2))))

        val groups = l.get<FeedHighlights>().highlights().first()

        assertEquals(mapOf(HighlightKind.SERIES to 2, HighlightKind.VIDEOS to 1), groups.associate { it.kind to it.entries.single().newItems })
    }

    @Test fun alsoNewLeavesOutTheMainFamilysPartOfAChannelOfBoth() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().upsert(Subscription("s", "mixed", "Mixed", uploadGapMillis = DAY_MILLIS, family = "VIDEO"))
        l.db.subscriptions().upsert(Subscription("s", "videos", "Videos", uploadGapMillis = DAY_MILLIS, family = "VIDEO"))
        l.publish(listOf(item("mixed", "v1", ContentType.VIDEO, 100), item("mixed", "e1", ContentType.VIDEO, 200).copy(entry = episode(1)), item("videos", "v2", ContentType.VIDEO, 300)))
        val highlights = l.get<FeedHighlights>()

        suspend fun alsoNew(main: FeedKind) = highlights.alsoNew(main).first().associate { group -> group.kind to group.entries.map { it.key.creatorId } }
        assertEquals(mapOf(HighlightKind.SERIES to listOf("mixed")), alsoNew(FeedKind.VIDEOS))
        assertEquals(mapOf(HighlightKind.VIDEOS to listOf("videos", "mixed")), alsoNew(FeedKind.SERIES))
        assertEquals(mapOf(HighlightKind.SERIES to listOf("mixed"), HighlightKind.VIDEOS to listOf("videos", "mixed")), alsoNew(FeedKind.COMICS))
    }

    @Test fun anExcludedSourceLeavesBothTheHighlightsAndAlsoNew() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS, family = "VIDEO"))
        for (source in listOf("s", "t")) l.db.subscriptions().upsert(Subscription(source, "pod", "Pod $source", uploadGapMillis = 90 * DAY_MILLIS, family = "PODCAST"))
        l.publish(listOf(item("hourly", "h1", ContentType.VIDEO, 300), item("pod", "p1", ContentType.PODCAST, 200), item("pod", "p2", ContentType.PODCAST, 100).copy(source = "t")))
        val highlights = l.get<FeedHighlights>()

        suspend fun sources(excluded: Set<String>) = listOf(highlights.highlights(excluded), highlights.alsoNew(FeedKind.VIDEOS, excluded)).map { groups -> groups.first().flatMap { it.entries }.map { it.key.source } }
        assertEquals(listOf(listOf("s", "t"), listOf("s", "t")), sources(emptySet()))
        assertEquals(listOf(listOf("t"), listOf("t")), sources(setOf("s")))
        assertEquals(listOf(emptyList(), emptyList()), sources(setOf("s", "t")))
        assertEquals(listOf(listOf("s", "t"), listOf("s", "t")), sources(setOf("gone")))
    }

    /** As in Recent and the Inbox: an entry is not lost because the copy that stood for it is on the source left out. */
    @Test fun anEntryKeepsItsOtherCopyWhileTheSourceOfTheBestOneIsExcluded() = runBlocking<Unit> {
        val l = testGraph()
        l.follow("a", "best")
        l.follow("b", "mirror")
        l.db.subscriptions().upsert(Subscription("b", "mirror", "Mirror", uploadGapMillis = 30 * DAY_MILLIS, family = "PODCAST"))
        l.db.inbox().insertIgnore(
            listOf("a" to "best", "b" to "mirror").map { (source, creator) -> inboxEvent("e-$source", source = source, subCreatorId = creator, entryKey = "a:e-a").copy(type = ContentType.PODCAST, publishedAtMillis = 100) },
        )
        val highlights = l.get<FeedHighlights>()

        suspend fun entries(excluded: Set<String>) = highlights.alsoNew(FeedKind.VIDEOS, excluded).first().flatMap { it.entries }.filter { it.key.source == "b" }.sumOf { it.newItems }
        assertEquals(0, entries(emptySet()))
        assertEquals(1, entries(setOf("a")))
    }

    @Test fun noDrownedSubscriptionsMakeNoGroups() {
        assertTrue(highlightGroups(emptyList(), nowMillis = 0).isEmpty())
    }

    @Test fun aKindWithoutEntriesHasNoGroup() {
        val groups = highlightGroups(listOf(work("a", ContentType.PODCAST), work("b", ContentType.COMIC, SubscriptionKind.SERIES)), nowMillis = 0)
        assertEquals(listOf(HighlightKind.COMICS, HighlightKind.PODCASTS), groups.map { it.kind })
    }

    @Test fun aSubscriptionWithNothingPendingHasNoEntry() {
        assertTrue(highlightGroups(listOf(work("a", ContentType.PODCAST, items = 0)), nowMillis = 0).isEmpty())
    }

    @Test fun groupsComeInDisplayOrder() {
        val groups = highlightGroups(
            listOf(
                work("rare", ContentType.VIDEO),
                work("music", ContentType.MUSIC),
                work("audiobooks", ContentType.AUDIOBOOK),
                work("books", ContentType.BOOK, SubscriptionKind.SERIES),
                work("series", ContentType.VIDEO, SubscriptionKind.SERIES),
                work("pod", ContentType.PODCAST),
                work("comics", ContentType.COMIC),
            ),
            nowMillis = 0,
        )
        assertEquals(listOf(HighlightKind.SERIES, HighlightKind.COMICS, HighlightKind.MUSIC, HighlightKind.PODCASTS, HighlightKind.BOOKS, HighlightKind.AUDIOBOOKS, HighlightKind.VIDEOS), groups.map { it.kind })
    }

    @Test fun entriesComeNewestFirst() {
        val group = highlightGroups(listOf(work("old", ContentType.PODCAST, newest = 10), work("new", ContentType.PODCAST, newest = 30), work("mid", ContentType.PODCAST, newest = 20)), nowMillis = 0).single()
        assertEquals(listOf("new", "mid", "old"), group.entries.map { it.key.creatorId })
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

    @Test fun anEntryCarriesItsPausedFlagAndAvatar() {
        val day = 24 * HOUR_MILLIS
        val newest = 1_000L
        val work = work("a", ContentType.VIDEO, items = 2, newest = newest, cover = "thumb.png", avatar = "avatar.png", gap = 7 * day, family = "VIDEO")
        val entry = highlightGroups(listOf(work), nowMillis = newest + 22 * day).single().entries.single()
        assertEquals("thumb.png", entry.cover)
        assertEquals("avatar.png", entry.avatar)
        assertTrue(entry.paused)
        assertFalse(highlightGroups(listOf(work), nowMillis = newest + 21 * day).single().entries.single().paused)
    }

    @Test fun theDominantTypeIsTheOneWithMostPendingEntries() {
        val rows = listOf(event("a", "1", ContentType.VIDEO, 50), event("a", "2", ContentType.PODCAST, 10), event("a", "3", ContentType.PODCAST, 20), event("a", "4", ContentType.PODCAST, 30))
        val summary = pendingOf(rows, ContentGate()).only("a")
        assertEquals(ContentType.PODCAST, summary.dominantType)
        assertEquals(4, summary.newItems)
    }

    @Test fun aTieGoesToTheTypeWithTheNewestItem() {
        val summary = pendingOf(listOf(event("a", "1", ContentType.VIDEO, 50), event("a", "2", ContentType.PODCAST, 10)), ContentGate()).only("a")
        assertEquals(ContentType.VIDEO, summary.dominantType)
    }

    @Test fun theNewestItemGivesTheTimeAndTheCover() {
        val rows = listOf(event("a", "1", ContentType.VIDEO, 50, "new"), event("a", "2", ContentType.VIDEO, 10, "old"))
        val summary = pendingOf(rows, ContentGate()).only("a")
        assertEquals(50, summary.newestMillis)
        assertEquals("new", summary.cover)
        assertNull(pendingOf(listOf(event("a", "1", ContentType.VIDEO, 50)), ContentGate()).only("a").cover)
    }

    @Test fun anItemWithoutAPublishTimeIsDatedByWhenItWasFetched() {
        val undated = FeedItem("s", "1", "a", "a", ContentType.VIDEO, "1", "u", thumbnail = "t", publishedAtMillis = null, fetchedAtMillis = 70).pendingEvent()
        assertEquals(70, pendingOf(listOf(undated), ContentGate()).only("a").newestMillis)
    }

    @Test fun aHiddenItemNeitherCountsNorGivesTheCover() {
        val gate = ContentGate(max = ContentRating.SUGGESTIVE)
        val rows = listOf(event("a", "hidden", ContentType.COMIC, 90, "leak", ContentRating.EROTICA), event("a", "shown", ContentType.COMIC, 10, "ok", ContentRating.SAFE))
        val summary = pendingOf(rows, gate).only("a")
        assertEquals(1, summary.newItems)
        assertEquals(10, summary.newestMillis)
        assertEquals("ok", summary.cover)
        assertTrue(pendingOf(rows.take(1), gate).isEmpty())
    }

    @Test fun aBlurredItemCountsButGivesNoCover() {
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        val rows = listOf(event("a", "blurred", ContentType.COMIC, 90, "blur", ContentRating.EROTICA), event("a", "shown", ContentType.COMIC, 10, "ok", ContentRating.SAFE))
        val summary = pendingOf(rows, gate).only("a")
        assertEquals(2, summary.newItems)
        assertEquals(90, summary.newestMillis)
        assertEquals("ok", summary.cover)
        assertNull(pendingOf(rows.take(1), gate).only("a").cover)
    }

    @Test fun aWorkWhoseEveryPendingEntryIsBlurredIsMarkedBlurred() {
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        val blurredOnly = listOf(event("a", "1", ContentType.COMIC, 90, "blur", ContentRating.EROTICA), event("a", "2", ContentType.COMIC, 10, "blur2", ContentRating.EROTICA))
        val mixed = listOf(event("b", "1", ContentType.COMIC, 90, "blur", ContentRating.EROTICA), event("b", "2", ContentType.COMIC, 10, "ok", ContentRating.SAFE))
        val summaries = pendingOf(blurredOnly + mixed, gate)
        assertTrue(summaries.only("a").blurred)
        assertFalse(summaries.only("b").blurred)
        assertFalse(pendingOf(listOf(event("c", "1", ContentType.COMIC, 5)), ContentGate()).only("c").blurred)
    }

    // the card shows as soon as one of its entries does, so the lowest rating is the one it goes by
    @Test fun aWorkGoesByTheRatingOfItsMildestEntry() {
        val adult = listOf(event("a", "1", ContentType.COMIC, 90, rating = ContentRating.PORNOGRAPHIC), event("a", "2", ContentType.COMIC, 10, rating = ContentRating.EROTICA))
        assertEquals(ContentRating.EROTICA, pendingOf(adult, ContentGate()).only("a").rating)
        assertEquals(ContentRating.SAFE, pendingOf(adult + event("a", "3", ContentType.COMIC, 5, rating = ContentRating.SAFE), ContentGate()).only("a").rating)
        // no rating is the source's, which is an adult one here
        assertEquals(ContentRating.SUGGESTIVE, pendingOf(listOf(event("a", "1", ContentType.COMIC, 9), event("a", "2", ContentType.COMIC, 8, rating = ContentRating.SUGGESTIVE)), ContentGate(storedAdultSources = setOf("s"))).only("a").rating)
        val group = highlightGroups(listOf(work("a", ContentType.COMIC).copy(rating = ContentRating.EROTICA)), nowMillis = 0).single()
        assertEquals(ContentRating.EROTICA, group.entries.single().rating)
    }

    @Test fun aBlurredWorkGivesNoCoverNotEvenItsAvatarAndKeepsTheFlagForItsName() {
        val blurredWork = HighlightedWork(sub("a", SubscriptionKind.SERIES, avatar = "avatar"), ContentType.COMIC, 2, 5, cover = null, blurred = true)
        val shownWork = HighlightedWork(sub("b", SubscriptionKind.SERIES, avatar = "avatar-b"), ContentType.COMIC, 1, 4, cover = null)
        val group = highlightGroups(listOf(blurredWork, shownWork), nowMillis = 0).single()
        val byKey = group.entries.associateBy { it.key.creatorId }
        assertNull(byKey.getValue("a").cover)
        assertNull(byKey.getValue("a").avatar)
        assertTrue(byKey.getValue("a").blurred)
        assertEquals("avatar-b", byKey.getValue("b").cover)
        assertEquals("avatar-b", byKey.getValue("b").avatar)
        assertFalse(byKey.getValue("b").blurred)
    }

    @Test fun aWorkWithOnlyBlurredItemsLeaksNeitherItsThumbnailNorItsAvatarThroughTheFlow() = runBlocking<Unit> {
        val l = testGraph()
        l.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        l.prefs.set(SfwModePref, true)
        // why: the hourly channel takes the Feed, so the series is the drowned one
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "series", "series", avatar = "avatar", uploadGapMillis = 30 * DAY_MILLIS, kind = SubscriptionKind.SERIES))
        l.publish(listOf(item("hourly", "h1", ContentType.VIDEO, 400), item("series", "c1", ContentType.COMIC, 300, "leak.png", ContentRating.EROTICA)))
        val entry = l.get<FeedHighlights>().highlights().first().single().entries.single()
        assertNull(entry.cover)
        assertNull(entry.avatar)
        assertTrue(entry.blurred)
        assertEquals(1, entry.newItems)
    }

    @Test fun highlightsGroupTheDrownedSubscriptionsWithPendingEntries() = runBlocking<Unit> {
        val l = testGraph()
        val subs = l.db.subscriptions()
        subs.upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        subs.upsert(Subscription("s", "weekly", "weekly", avatar = "weekly-avatar", uploadGapMillis = 7 * DAY_MILLIS))
        subs.upsert(Subscription("s", "series", "series", uploadGapMillis = 30 * DAY_MILLIS, kind = SubscriptionKind.SERIES))
        subs.upsert(Subscription("s", "quiet", "quiet", uploadGapMillis = 30 * DAY_MILLIS))
        l.publish(
            listOf(
                item("hourly", "h1", ContentType.VIDEO, 400, "h1.png"),
                item("weekly", "w1", ContentType.VIDEO, 100, "w1.png"),
                item("weekly", "w2", ContentType.VIDEO, 200),
                item("series", "c1", ContentType.COMIC, 300, "c1.png"),
                item("series", "c2", ContentType.COMIC, 900, "leak.png", ContentRating.EROTICA),
            ),
        )
        l.inbox.acknowledge(setOf("s:w2"), InboxAckOrigin.OPEN)
        val groups = l.get<FeedHighlights>().highlights().first()
        assertEquals(listOf(HighlightKind.COMICS, HighlightKind.VIDEOS), groups.map { it.kind })
        assertEquals(
            // why: the test clock (1 000 000 ms) is well within three gaps of any upload here, so nothing is paused; c2 is newer but above the default age limit, so it is neither counted (1 item) nor the cover (c1.png)
            listOf(HighlightEntry(SubKey("s", "series"), "series", "c1.png", 1, 300, workType = ContentType.COMIC)),
            groups[0].entries,
        )
        // why: the newest pending entry is w1 once w2 is acknowledged, so the cover is its thumbnail and its avatar stays distinct
        assertEquals(
            listOf(HighlightEntry(SubKey("s", "weekly"), "weekly", "w1.png", 1, 100, avatar = "weekly-avatar")),
            groups[1].entries,
        )
    }

    @Test fun anAcknowledgedNewestUploadKeepsTheSubscriptionActive() = runBlocking<Unit> {
        val day = 24 * HOUR_MILLIS
        val now = 100 * day
        val l = testGraph(clock = { now })
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "weekly", "weekly", uploadGapMillis = 100 * HOUR_MILLIS))
        l.publish(
            listOf(
                item("hourly", "h1", ContentType.VIDEO, now),
                item("weekly", "seen", ContentType.VIDEO, now - day),
                // why: over three gaps old, so the channel would read as paused by this one alone
                item("weekly", "pending", ContentType.VIDEO, now - 13 * day),
            ),
        )
        l.inbox.acknowledge(setOf("s:seen"), InboxAckOrigin.OPEN)
        val entry = l.get<FeedHighlights>().highlights().first().single().entries.single()
        assertFalse(entry.paused)
        assertEquals(1, entry.newItems)
        assertEquals(now - 13 * day, entry.newestMillis)
    }

    @Test fun alsoNewGroupsOtherFamiliesAndRareMainFamilySubscriptionsWithPendingEntries() = runBlocking<Unit> {
        val l = testGraph()
        val subs = l.db.subscriptions()
        subs.upsert(Subscription("s", "comic-rare", "Comic rare", uploadGapMillis = 50 * DAY_MILLIS, family = "COMIC"))
        subs.upsert(Subscription("s", "comic-weekly", "Comic weekly", uploadGapMillis = 2 * DAY_MILLIS, family = "COMIC"))
        subs.upsert(Subscription("s", "video", "Video", uploadGapMillis = HOUR_MILLIS, family = "VIDEO"))
        subs.upsert(Subscription("s", "pod", "Pod", uploadGapMillis = 50 * DAY_MILLIS, family = "PODCAST"))
        // why: a main-family subscription with no known gap yet is not Rarely, so it stays in the main feed
        subs.upsert(Subscription("s", "comic-new", "Comic new", family = "COMIC"))
        l.publish(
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

    @Test fun theFeedsDistractionRulesApplyToThePendingEntries() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "weekly", "weekly", uploadGapMillis = 7 * DAY_MILLIS))
        l.publish(
            listOf(
                item("hourly", "h1", ContentType.VIDEO, 400),
                item("weekly", "w1", ContentType.VIDEO, 100),
                item("weekly", "short", ContentType.VIDEO, 200).copy(short = true),
                item("weekly", "live", ContentType.LIVE, 300),
            ),
        )
        assertEquals(3, l.get<FeedHighlights>().highlights().first().single().entries.sumOf { it.newItems })
        l.prefs.set(HideShortsPref, true)
        l.prefs.set(HideLivesPref, true)
        val entry = l.get<FeedHighlights>().highlights().first().single().entries.single()
        assertEquals(HighlightEntry(SubKey("s", "weekly"), "weekly", null, 1, 100), entry)
    }

    @Test fun aHiddenWordLeavesItsEntriesOutOfTheHighlights() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "weekly", "weekly", uploadGapMillis = 7 * DAY_MILLIS))
        l.publish(listOf(item("weekly", "spoiler", ContentType.VIDEO, 200), item("weekly", "calm", ContentType.VIDEO, 100)))
        l.prefs.set(HiddenWordsPref, listOf(HiddenWord("spoiler")))

        val entry = l.get<FeedHighlights>().highlights().first().single().entries.single()

        assertEquals(1, entry.newItems)
        assertEquals(100, entry.newestMillis)
    }

    @Test fun everyFamilyWithPendingEntriesIsHighlighted() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        val types = listOf(ContentType.PODCAST, ContentType.BOOK, ContentType.AUDIOBOOK, ContentType.COMIC, ContentType.MUSIC, ContentType.VIDEO)
        for (type in types) l.db.subscriptions().upsert(Subscription("s", type.name, type.name, uploadGapMillis = 30 * DAY_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "show", "Show", uploadGapMillis = 30 * DAY_MILLIS, kind = SubscriptionKind.SERIES))
        l.publish(types.map { item(it.name, "i-${it.name}", it, 100) } + item("show", "episode", ContentType.VIDEO, 100))

        val groups = l.get<FeedHighlights>().highlights().first()

        assertEquals(
            mapOf(
                HighlightKind.SERIES to 1,
                HighlightKind.COMICS to 1,
                HighlightKind.MUSIC to 1,
                HighlightKind.PODCASTS to 1,
                HighlightKind.BOOKS to 1,
                HighlightKind.AUDIOBOOKS to 1,
                HighlightKind.VIDEOS to 1,
            ),
            groups.associate { it.kind to it.entries.size },
        )
    }

    @Test fun acknowledgingTheLastEntryTakesTheSubscriptionOut() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "weekly", "weekly", uploadGapMillis = 7 * DAY_MILLIS))
        l.publish(listOf(item("weekly", "w1", ContentType.VIDEO, 100)))
        val token = l.inbox.acknowledge(setOf("s:w1"), InboxAckOrigin.MARK_SEEN)
        assertTrue(l.get<FeedHighlights>().highlights().first().isEmpty())

        l.inbox.undo(token)

        assertEquals(1, l.get<FeedHighlights>().highlights().first().single().entries.sumOf { it.newItems })
    }

    @Test fun anEntryOlderThanTheRecentWindowStaysInTheInboxAlone() = runBlocking<Unit> {
        val now = 100 * DAY_MILLIS
        val l = testGraph(clock = { now })
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "weekly", "weekly", uploadGapMillis = 7 * DAY_MILLIS))
        l.publish(listOf(item("weekly", "recent", ContentType.VIDEO, now - 13 * DAY_MILLIS), item("weekly", "old", ContentType.VIDEO, now - 15 * DAY_MILLIS)))

        assertEquals(1, l.get<FeedHighlights>().highlights().first().single().entries.sumOf { it.newItems })
        assertEquals(2, l.inbox.pendingGroups().first().single().pendingCount)

        l.prefs.set(RecentWindowPref, RecentWindow.DAYS_30)
        assertEquals(2, l.get<FeedHighlights>().highlights().first().single().entries.sumOf { it.newItems })
        l.prefs.set(RecentWindowPref, RecentWindow.DAYS_7)
        assertTrue(l.get<FeedHighlights>().highlights().first().isEmpty())
    }

    @Test fun aFollowHiddenFromTheInboxIsNotHighlighted() = runBlocking<Unit> {
        val l = testGraph()
        l.db.subscriptions().upsert(Subscription("s", "hourly", "hourly", uploadGapMillis = HOUR_MILLIS))
        l.db.subscriptions().upsert(Subscription("s", "weekly", "weekly", uploadGapMillis = 7 * DAY_MILLIS))
        l.publish(listOf(item("weekly", "w1", ContentType.VIDEO, 100)))

        l.subscriptions.setShowInInbox(assertNotNull(l.db.subscriptions().get("s", "weekly")), false)

        assertTrue(l.get<FeedHighlights>().highlights().first().isEmpty())
    }
}
