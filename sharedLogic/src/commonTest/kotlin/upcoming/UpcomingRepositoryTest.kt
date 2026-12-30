package io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val COMIC = "comic"
private const val CHANNEL = "yt"

class UpcomingRepositoryTest {
    // why: 2026-12-16 is a Wednesday
    private val today = LocalDate(2026, 12, 16)
    private var now = at(today)
    private val fake = FakeBuiltInSources("@fake", listOf("one"))
    private val lib = testGraph(clock = { now }, builtInSources = listOf(fake))
    private val db = lib.db
    private val upcoming: UpcomingRepository = lib.get()

    private fun at(date: LocalDate, hour: Int = 12): Long = LocalDateTime(date, LocalTime(hour, 0)).toInstant(systemTimeZone(), TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

    private fun ago(days: Int) = today.minus(days, DateTimeUnit.DAY)

    private fun entry(source: String, series: String, number: Int, date: LocalDate, rating: ContentRating? = null) = FeedItem(
        source, "$series$number", series, series, ContentType.COMIC, "Ch $number", "https://h/$series$number", publishedAtMillis = at(date), fetchedAtMillis = now, contentRating = rating,
        entry = EntryRef(series, series, "s", null, number.toDouble()),
    )

    private fun video(channel: String, id: String, date: LocalDate, hour: Int = 12) = FeedItem(CHANNEL, "$channel-$id", channel, channel, ContentType.VIDEO, "Video $id", "https://h/$channel$id", publishedAtMillis = at(date, hour), fetchedAtMillis = now)

    /** A comic with a chapter every 30 days, the last one 10 days ago. */
    private suspend fun comic(series: String = "monthly", source: String = COMIC, rating: ContentRating? = null, ongoing: Boolean? = null) {
        db.subscriptions().upsert(Subscription(source, series, series, kind = SubscriptionKind.SERIES, ongoing = ongoing))
        lib.feedWrites.store((1..4).map { entry(source, series, it, ago(10 + 30 * (4 - it)), rating) }, at = now)
    }

    /** A channel that posts every Friday at noon. */
    private suspend fun weekly(channel: String = "weekly") {
        db.subscriptions().upsert(Subscription(CHANNEL, channel, channel))
        lib.feedWrites.store((0..5).map { video(channel, "w$it", ago(5 + 7 * it)) }, at = now)
    }

    /** A channel that posted at 9 on each of the last 20 days. */
    private suspend fun daily(channel: String = "daily") {
        db.subscriptions().upsert(Subscription(CHANNEL, channel, channel))
        lib.feedWrites.store((1..20).map { video(channel, "d$it", ago(it), hour = 9) }, at = now)
    }

    private suspend fun calendar(filter: UpcomingFilter = UpcomingFilter(), from: LocalDate = ago(30), to: LocalDate = today.plus(31, DateTimeUnit.DAY)) = upcoming.calendar(from, to, filter).first()

    private fun Upcoming.expectedNames() = days.flatMap { it.expected }.map { it.follow.creatorId }.distinct().sorted()

    private fun Upcoming.releasedIds() = days.flatMap { it.released }.map { it.item.itemId }

    private fun play(item: FeedItem) = PlayItem(item.source, item.itemId, item.type, item.title, item.url, item.creatorId, item.creatorName, entry = item.entry)

    @Test fun theCalendarHasWhatCameOutAndWhatIsExpectedByDay() = runTest {
        comic()
        weekly()

        val shown = calendar()

        assertEquals(today, shown.today)
        assertEquals(shown.days.map { it.date }.sorted(), shown.days.map { it.date })
        assertEquals(listOf("monthly4"), shown.days.single { it.date == ago(10) }.released.map { it.item.itemId })
        val chapter = shown.days.flatMap { it.expected }.first { it.follow.creatorId == "monthly" }
        assertEquals(ago(10).plus(30, DateTimeUnit.DAY), chapter.occurrence.date)
        assertEquals(5.0, chapter.occurrence.number)
        assertEquals(setOf(FeedKind.COMICS), chapter.families)
        assertEquals(ContentType.COMIC, chapter.type)
        val friday = shown.days.single { it.date == LocalDate(2026, 12, 18) }.expected.single()
        assertEquals("weekly", friday.follow.creatorId)
        assertEquals(Confidence.USUAL_DAY, friday.occurrence.confidence)
        assertEquals(setOf(FeedKind.COMICS, FeedKind.VIDEOS), shown.families)
        assertEquals(setOf(COMIC, CHANNEL), shown.sources.toSet())
    }

    @Test fun onlyTheDaysAskedForAreGiven() = runTest {
        comic()
        weekly()

        val week = calendar(from = today, to = today.plus(6, DateTimeUnit.DAY))

        assertEquals(listOf(LocalDate(2026, 12, 18)), week.days.map { it.date })
        assertTrue(calendar(from = ago(10), to = ago(10)).days.single().expected.isEmpty())
    }

    @Test fun aReleaseSaysWhetherItWasOpenedOrFinished() = runTest {
        comic()
        val items = db.feed().list().associateBy { it.itemId }
        lib.history.markWatched(play(items.getValue("monthly3")))
        lib.history.recordPageProgress(play(items.getValue("monthly4")), 1, 20)

        val states = calendar(from = ago(120)).days.flatMap { it.released }.associate { it.item.itemId to it.state }

        assertEquals(mapOf("monthly1" to ReleaseState.NEW, "monthly2" to ReleaseState.NEW, "monthly3" to ReleaseState.FINISHED, "monthly4" to ReleaseState.STARTED), states)
    }

    @Test fun aDailyFollowIsMarkedSoAListCanCollapseIt() = runTest {
        daily()
        weekly()

        val tomorrow = calendar().days.first { it.date == LocalDate(2026, 12, 18) }.expected

        assertEquals(listOf("weekly" to false, "daily" to true), tomorrow.map { it.follow.creatorId to it.daily }, "the daily ones come last")
    }

    @Test fun anAnnouncedItemIsExpectedAndNotOut() = runTest {
        db.subscriptions().upsert(Subscription(CHANNEL, "c", "c"))
        lib.feedWrites.store(listOf(video("c", "premiere", today.plus(3, DateTimeUnit.DAY), hour = 21)), at = now)

        val day = calendar().days.single()

        assertTrue(day.released.isEmpty())
        val expected = day.expected.single()
        assertEquals(Confidence.SCHEDULED, expected.occurrence.confidence)
        assertEquals("Video premiere", expected.item?.title)
        now = at(today.plus(4, DateTimeUnit.DAY))
        assertEquals(listOf("c-premiere"), calendar().releasedIds())
    }

    @Test fun theFiltersNarrowByTypeSourceConfidenceAndText() = runTest {
        comic()
        weekly()

        val comics = calendar(UpcomingFilter(families = setOf(FeedKind.COMICS)))
        assertEquals(listOf("monthly"), comics.expectedNames())
        assertEquals(listOf("monthly4"), comics.releasedIds())
        assertEquals(setOf(FeedKind.COMICS, FeedKind.VIDEOS), comics.families, "the chips keep every choice")
        assertEquals(listOf("weekly"), calendar(UpcomingFilter(excludedFamilies = setOf(FeedKind.COMICS))).expectedNames())
        assertEquals(listOf("weekly"), calendar(UpcomingFilter(sources = setOf(CHANNEL))).expectedNames())
        assertEquals(listOf("monthly4"), calendar(UpcomingFilter(excludedSources = setOf(CHANNEL))).releasedIds())
        val estimates = calendar(UpcomingFilter(confidences = setOf(Confidence.ESTIMATE)))
        assertEquals(listOf("monthly"), estimates.expectedNames())
        assertTrue(estimates.releasedIds().size > 1, "what came out is sure")
        val found = calendar(UpcomingFilter(text = "MONTH"))
        assertEquals(listOf("monthly"), found.expectedNames())
        assertEquals(listOf("monthly4"), found.releasedIds())
    }

    @Test fun startedKeepsWhatThePersonWatchesOrReads() = runTest {
        comic("read")
        comic("dropped")
        comic("current")
        comic("untouched")
        weekly("watched")
        weekly("other")
        val items = db.feed().list().associateBy { it.itemId }
        for (id in listOf("read4", "dropped4", "watched-w0")) lib.history.markWatched(play(items.getValue(id)))
        // why: finishing a chapter tracks its series, and the status the user sets is what counts
        db.tracked().upsert(TrackedWork(COMIC, "dropped", ContentType.COMIC, "dropped", status = TrackStatus.DROPPED, addedAtMillis = 1, updatedAtMillis = 1))
        db.tracked().upsert(TrackedWork(COMIC, "current", ContentType.COMIC, "current", status = TrackStatus.CURRENT, addedAtMillis = 1, updatedAtMillis = 1))

        val shown = calendar(UpcomingFilter(started = true))

        assertEquals(listOf("current", "read", "watched"), shown.expectedNames())
        assertEquals(setOf("current", "read", "watched"), shown.days.flatMap { it.released }.mapTo(HashSet()) { it.follow.creatorId })
    }

    @Test fun aFollowHiddenFromUpcomingIsNowhereInItAndCanComeBack() = runTest {
        comic()
        weekly()
        val sub = assertNotNull(db.subscriptions().get(COMIC, "monthly"))

        lib.subscriptions.setShowInUpcoming(sub, false)

        val shown = calendar()
        assertEquals(listOf("weekly"), shown.expectedNames())
        assertFalse("monthly4" in shown.releasedIds())
        assertEquals(setOf(FeedKind.VIDEOS), shown.families)
        assertNull(upcoming.next(SubKey(COMIC, "monthly")).first())
        assertEquals(listOf("monthly"), upcoming.hidden().first().map { it.creatorId })
        lib.subscriptions.setShowInUpcoming(sub, true)
        assertEquals(listOf("monthly", "weekly"), calendar().expectedNames())
        assertTrue(upcoming.hidden().first().isEmpty())
    }

    @Test fun theContentGateHidesOrBlursAsInTheFeed() = runTest {
        comic("adult", rating = ContentRating.EROTICA)
        lib.prefs.set(MaxContentRatingPref, ContentRating.SAFE)
        assertTrue(calendar().days.isEmpty())
        assertNull(upcoming.next(SubKey(COMIC, "adult")).first())

        lib.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        lib.prefs.set(SfwStylePref, SfwStyle.BLUR)
        lib.prefs.set(SfwModePref, true)

        val shown = calendar()
        assertEquals(setOf(ContentVisibility.BLUR), shown.days.flatMap { it.released }.mapTo(HashSet()) { it.visibility })
        assertEquals(setOf(ContentVisibility.BLUR), shown.days.flatMap { it.expected }.mapTo(HashSet()) { it.visibility })
        lib.prefs.set(SfwModePref, false)
        assertEquals(setOf(ContentVisibility.SHOW), calendar().days.flatMap { it.expected }.mapTo(HashSet()) { it.visibility })
    }

    @Test fun aHiddenWordHidesAsInTheFeed() = runTest {
        comic()
        weekly()

        lib.prefs.set(HiddenWordsPref, listOf(HiddenWord("weekly", inChannel = true)))

        val shown = calendar()
        assertEquals(listOf("monthly"), shown.expectedNames())
        assertEquals(listOf("monthly4"), shown.releasedIds())
    }

    @Test fun aWorkOfTwoSourcesIsExpectedOnceAndNextAnswersForBoth() = runTest {
        comic("s", source = "a")
        comic("s", source = "b")
        val works: WorkSourceRepository = lib.get()
        fun info(source: String) = WorkSourceInfo(WorkKey(source, "s"), "s", "https://$source/s", null, ContentType.COMIC)
        works.join(info("a"), info("b"))

        val shown = calendar()

        assertEquals(1, shown.days.flatMap { it.expected }.size)
        assertEquals(listOf("s4"), shown.releasedIds())
        val next = assertNotNull(upcoming.next(SubKey("a", "s")).first())
        assertEquals(next, upcoming.next(SubKey("b", "s")).first())
        lib.subscriptions.setShowInUpcoming(assertNotNull(db.subscriptions().get("b", "s")), false)
        assertTrue(calendar().days.isEmpty(), "the choice is the work's, on every source of it")
    }

    @Test fun nextIsTheFirstReleaseExpectedAndNoneOfAFinishedSeries() = runTest {
        comic(ongoing = true)
        comic("ended", ongoing = false)

        val next = assertNotNull(upcoming.next(SubKey(COMIC, "monthly")).first())

        assertEquals(5.0, next.occurrence.number)
        assertEquals(4, next.reason.releases.size)
        assertEquals(true, next.reason.ongoing)
        assertNull(upcoming.next(SubKey(COMIC, "ended")).first())
        assertNull(upcoming.next(SubKey(COMIC, "unknown")).first())
    }

    // why: the gate counts a series as the strictest until the ratings of the follows are read, and each of these reads starts over
    @Test fun aSeriesIsNeverMissingWhileTheRatingsAreRead() = runTest {
        comic()

        val seen = (1..200).map { upcoming.next(SubKey(COMIC, "monthly")).first()?.follow?.creatorId }

        assertEquals(setOf<String?>("monthly"), seen.toSet())
    }

    private fun upload(id: String, date: LocalDate) = Item(id, ContentType.VIDEO, "Video $id", "https://fake.test/$id", creator = CreatorRef("one", "Channel one"), publishedAtMillis = at(date), contentRating = ContentRating.SAFE)

    /** A followed channel of [fake] that announced a video for tomorrow, refreshed once. */
    private suspend fun announced() {
        db.subscriptions().upsert(Subscription("@fake", "one", "Channel one"))
        fake.items = listOf(upload("premiere", today.plus(1, DateTimeUnit.DAY)), upload("new", ago(1)), upload("old", ago(9)))
        assertNull(lib.feed.refreshSubscription("@fake", "one"))
        assertEquals(listOf(Confidence.SCHEDULED), scheduled().map { it.occurrence.confidence })
    }

    private suspend fun scheduled() = calendar().days.flatMap { it.expected }

    @Test fun aReleaseThatItsSourceCalledOffLeavesTheCalendarForGood() = runTest {
        announced()
        fake.items = fake.items.drop(1)

        assertNull(lib.feed.refreshSubscription("@fake", "one"))

        assertTrue(scheduled().isEmpty())
        now += 2 * DAY_MILLIS
        lib.feedWrites.storeAllReleaseDates()
        assertEquals(listOf("old", "new"), calendar().releasedIds(), "its day passed, and it did not come out")
        assertEquals(setOf("old", "new"), db.releaseDates().list().mapTo(HashSet()) { it.itemId })
    }

    @Test fun theOnlyDatedReleaseCanBeCalledOffToo() = runTest {
        announced()
        fake.items = emptyList()

        assertNull(lib.feed.refreshSubscription("@fake", "one"))

        assertTrue(scheduled().isEmpty())
        assertEquals(setOf("old", "new"), db.releaseDates().list().mapTo(HashSet()) { it.itemId }, "what came out stays")
    }

    @Test fun aLongChannelsNewestUploadsTellThatOneWasCalledOff() = runTest {
        announced()
        fake.items = fake.items.drop(1)
        fake.nextUploads = "2"

        assertNull(lib.feed.refreshSubscription("@fake", "one"))

        assertTrue(scheduled().isEmpty(), "the page lists the newest first, so a later page has only older ones")
    }

    @Test fun aPageThatIsNotTheLastSaysNothingOfWhatItLacksWhenItsOrderDoesNotTell() = runTest {
        announced()
        fake.items = fake.items.drop(1).reversed()
        fake.nextUploads = "2"

        assertNull(lib.feed.refreshSubscription("@fake", "one"))

        assertEquals(listOf("premiere"), scheduled().map { it.occurrence.itemId })
    }

    @Test fun aRhythmOutlivesTheFeedItems() = runTest {
        comic()
        db.feed().deleteFetchedBefore(Long.MAX_VALUE)

        val shown = calendar()

        assertEquals(listOf("monthly"), shown.expectedNames())
        assertTrue(shown.releasedIds().isEmpty())
    }
}
