package io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming

import androidx.room.execSQL
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ReleaseDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.DAY_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val SOURCE = "test.ext"
private const val SERIES = "sr"

/** Day 20000 since the epoch, at noon UTC. */
private const val NOW = 20_000L * DAY_MILLIS + DAY_MILLIS / 2

// why: the last section has just begun and its second entry cannot be opened; the first section has the rhythm. Dates are days before NOW
private const val BUNDLE = """
const now = $NOW, day = 86400000;
const ep = (s, n, ago, extra = {}) => ({ id: "e" + s + "-" + n, type: "video", title: "S" + s + "E" + n, url: "https://example.org/" + s + n, publishedAtMillis: now - ago * day,
  entry: { seriesId: "sr", seriesTitle: "Show", sectionId: "s" + s, number: n }, ...extra });
globalThis.extension = {
  series: (id) => ({ id, title: "Show", url: "https://example.org/sr", ongoing: true, sections: [ { id: "s1", title: "Section 1", number: 1 }, { id: "s2", title: "Section 2", number: 2 } ] }),
  section: (seriesId, sectionId) => sectionId === "s1"
    ? { items: [ep(1, 1, 120), ep(1, 2, 90), ep(1, 3, 60)] }
    : { items: [ep(2, 1, 30), ep(2, 2, 0, { unavailable: "Members only" })] }
};"""

// why: one section, oldest entries first over two pages, whose last entry is announced
private const val PAGED = """
const now = $NOW, day = 86400000;
const ep = (n, ago) => ({ id: "p" + n, type: "video", title: "E" + n, url: "https://example.org/" + n, publishedAtMillis: now - ago * day, entry: { seriesId: "sr", seriesTitle: "Show", sectionId: "s1", number: n } });
globalThis.extension = {
  series: (id) => ({ id, title: "Show", url: "https://example.org/sr", sections: [ { id: "s1", title: "Section 1", number: 1 } ] }),
  section: (seriesId, sectionId, cursor) => cursor ? { items: [ep(3, 10), ep(4, -5)] } : { items: [ep(1, 30), ep(2, 20)], nextCursor: "2" }
};"""

// why: two sections whose entries leave their section's number out; the announced entry of the last one is listed while the site answers "announced"
private const val CALLED_OFF = """
const now = $NOW, day = 86400000;
const ep = (s, n, ago) => ({ id: "e" + s + "-" + n, type: "video", title: "S" + s + "E" + n, url: "https://example.org/" + s + n, publishedAtMillis: now - ago * day,
  entry: { seriesId: "sr", seriesTitle: "Show", sectionId: "s" + s, number: n } });
globalThis.extension = {
  series: (id) => ({ id, title: "Show", url: "https://example.org/sr", sections: [ { id: "s1", title: "Section 1", number: 1 }, { id: "s2", title: "Section 2", number: 2 } ] }),
  section: async () => ({ items: (await http.get("https://example.org/s2")).body === "announced" ? [ep(2, 1, 1), ep(2, 2, -5)] : [ep(2, 1, 1)] })
};"""

class ReleaseDatesTest {
    private var now = NOW
    private var site = "{}"
    private val lib = testGraph(clock = { now }, extensionHttp = HttpFetcher { HttpResponse(it.url, 200, emptyMap(), site) })
    private val sub = Subscription("rss", "c", "Channel")

    private fun item(id: String, at: Long?, fetchedAt: Long = now) = FeedItem("rss", id, "c", "Channel", ContentType.VIDEO, id, "https://h/$id", publishedAtMillis = at, fetchedAtMillis = fetchedAt)

    private suspend fun store(vararg items: FeedItem) = lib.feedWrites.store(items.toList(), at = now, checked = mapOf(sub.key to Listed()))

    private suspend fun kept(key: SubKey = sub.key) = lib.db.releaseDates().of(key.source, key.creatorId).sortedBy { it.publishedAtMillis }

    private suspend fun scheduled(): List<String?> {
        val today = Instant.fromEpochMilliseconds(now).toLocalDateTime(systemTimeZone()).date
        val shown = lib.get<UpcomingRepository>().calendar(today, today.plus(10, DateTimeUnit.DAY), UpcomingFilter()).first()
        return shown.days.flatMap { it.expected }.filter { it.occurrence.confidence == Confidence.SCHEDULED }.map { it.item?.itemId }
    }

    private fun release(day: Int, id: String = "r$day", number: Double? = null) = ReleaseDate("rss", "c", id, NOW + day * DAY_MILLIS, number)

    private suspend fun TestGraph.install(bundle: String = BUNDLE) {
        val keys = Keys()
        val json = lenientJson.encodeToString(manifest())
        db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        db.extensions().upsertInstalled(InstalledExtension(SOURCE, "https://repo.test/index.json", "Test", "1.0.0", json, bundle, keys.sign(json.encodeToByteArray(), bundle.encodeToByteArray())))
    }

    @Test fun theNewestDaysAndTheNextAnnouncedDatesAreKept() {
        val stored = (-40..0).map { release(it) } + (1..20).map { release(it) }

        val kept = keptReleases(stored, emptyList(), NOW)

        assertEquals((-23..0).map { "r$it" }, kept.filter { it.publishedAtMillis <= NOW }.map { it.itemId }.sortedBy { it.drop(1).toInt() })
        assertEquals((1..12).map { "r$it" }, kept.filter { it.publishedAtMillis > NOW }.map { it.itemId })
    }

    @Test fun aDayKeepsItsFurthestEntry() {
        val day = listOf(release(-1, "a", 3.0), release(-1, "b", 5.0), release(-1, "c", 4.0))

        assertEquals(listOf("b"), keptReleases(day.take(1), day.drop(1), NOW).map { it.itemId })
    }

    @Test fun aNewDateReplacesTheOldOneAndKeepsTheNumber() {
        val kept = keptReleases(listOf(release(3, "a", 7.0)), listOf(release(5, "a")), NOW)

        assertEquals(listOf(release(5, "a", 7.0)), kept)
    }

    @Test fun anAnnouncedDateGoesOnlyWhenACompleteListLeavesItOut() {
        val stored = listOf(release(-2), release(3))

        assertEquals(setOf("r-2", "r3", "r-1"), keptReleases(stored, listOf(release(-1)), NOW).mapTo(HashSet()) { it.itemId })
        assertEquals(setOf("r-2", "r-1"), keptReleases(stored, listOf(release(-1)), NOW, Listed()).mapTo(HashSet()) { it.itemId })
    }

    @Test fun theOneWritePathStoresTheDatesOfTheFeed() = runTest {
        lib.db.subscriptions().upsert(sub)

        store(item("a", now - 2 * DAY_MILLIS), item("b", now - DAY_MILLIS), item("undated", null), item("soon", now + DAY_MILLIS))

        assertEquals(listOf("a", "b", "soon"), kept().map { it.itemId })
        store(item("b", now - DAY_MILLIS))
        assertEquals(listOf("a", "b"), kept().map { it.itemId }, "the source no longer lists the announced one")
    }

    @Test fun theDatesOutliveTheFeedItemsAndGoWithTheFollow() = runTest {
        lib.db.subscriptions().upsert(sub)
        store(item("a", now - 2 * DAY_MILLIS))
        lib.db.feed().deleteFetchedBefore(Long.MAX_VALUE)

        assertEquals(listOf("a"), kept().map { it.itemId })
        lib.subscriptions.remove("rss", "c")
        assertEquals(emptyList(), kept())
    }

    @Test fun theDatesOfARowThatSyncBroughtAreKeptBeforeThePrune() = runTest {
        lib.db.subscriptions().upsert(sub)
        lib.db.feed().upsertAll(listOf(item("synced", now - DAY_MILLIS)))
        assertEquals(emptyList(), kept())

        lib.feedWrites.storeAllReleaseDates()

        assertEquals(listOf("synced"), kept().map { it.itemId })
    }

    @Test fun aDateOfSomethingNotFollowedIsLeftOut() = runTest {
        lib.feedWrites.store(emptyList(), releases = listOf(release(-1)))

        assertEquals(emptyList(), lib.db.releaseDates().list())
    }

    @Test fun aFollowedSeriesKeepsTheDatesOfWhatCannotBeOpenedAndWhetherItGoesOn() = runTest {
        lib.install()

        lib.seriesRepository.followSeries(SOURCE, lib.seriesRepository.info(SOURCE, SERIES).series, emptySet())

        val key = SubKey(SOURCE, SERIES)
        assertEquals(listOf("e2-1" to 2, "e2-2" to 2), kept(key).map { it.itemId to it.section }, "the section gives the number the entries lack")
        assertEquals(listOf("e2-1"), lib.db.feed().list().map { it.itemId })
        assertEquals(true, assertNotNull(lib.db.subscriptions().get(SOURCE, SERIES)).ongoing)
    }

    @Test fun aSectionOpenedBeforeTheFollowAddsItsDates() = runTest {
        lib.install()
        lib.seriesRepository.sectionEntries(SOURCE, SERIES, "s1")

        lib.seriesRepository.followSeries(SOURCE, lib.seriesRepository.info(SOURCE, SERIES).series, emptySet())

        assertEquals(listOf("e1-1", "e1-2", "e1-3", "e2-1", "e2-2"), kept(SubKey(SOURCE, SERIES)).map { it.itemId })
    }

    @Test fun aSectionOpenedOfAFollowedSeriesAddsItsDates() = runTest {
        lib.install()
        lib.db.subscriptions().upsert(Subscription(SOURCE, SERIES, "Show", kind = SubscriptionKind.SERIES))
        lib.feed.refresh()
        assertEquals(2, kept(SubKey(SOURCE, SERIES)).size)
        assertEquals(true, assertNotNull(lib.db.subscriptions().get(SOURCE, SERIES)).ongoing, "a refresh stores it too")

        lib.seriesRepository.info(SOURCE, SERIES)
        lib.seriesRepository.sectionEntries(SOURCE, SERIES, "s1")

        val dates = kept(SubKey(SOURCE, SERIES))
        assertEquals(listOf(1, 1, 1, 2, 2), dates.map { it.section })
        assertEquals(5, assertNotNull(forecast(dates.map { Release(it.publishedAtMillis, it.number, it.section, it.itemId) }, now)).reason.releases.size)
    }

    @Test fun anAnnouncedEntryOfALaterPageStaysAfterARefreshOfTheFirst() = runTest {
        lib.install(PAGED)
        lib.db.subscriptions().upsert(Subscription(SOURCE, SERIES, "Show", kind = SubscriptionKind.SERIES))
        lib.seriesRepository.info(SOURCE, SERIES)
        lib.seriesRepository.sectionEntries(SOURCE, SERIES, "s1", "2")

        lib.feed.refresh()

        assertEquals(listOf("p1", "p2", "p3", "p4"), kept(SubKey(SOURCE, SERIES)).map { it.itemId })
    }

    @Test fun aCalledOffEntryOfTheLastOfSeveralSectionsLeavesTheCalendar() = runTest {
        lib.install(CALLED_OFF)
        site = "announced"
        lib.db.subscriptions().upsert(Subscription(SOURCE, SERIES, "Show", kind = SubscriptionKind.SERIES))
        lib.feed.refreshSubscription(SOURCE, SERIES)
        val other = FeedItem(SOURCE, "e1-9", SERIES, "Show", ContentType.VIDEO, "S1E9", "https://example.org/19", publishedAtMillis = now + 6 * DAY_MILLIS, fetchedAtMillis = now, entry = EntryRef(SERIES, "Show", "s1", null, 9.0))
        lib.db.feed().upsertAll(listOf(other))
        assertEquals(listOf("e2-2", "e1-9"), scheduled())

        site = "called off"
        lib.feed.refreshSubscription(SOURCE, SERIES)

        assertEquals(listOf("e1-9"), scheduled(), "the answer says nothing of the other section")
    }

    @Test fun aCalledOffItemTakesItsPendingInboxEventWithIt() = runTest {
        lib.db.subscriptions().upsert(sub)
        store(item("a", now - DAY_MILLIS))
        now += 1
        store(item("a", now - DAY_MILLIS), item("out", now), item("soon", now + DAY_MILLIS))
        assertEquals(listOf("out", "soon"), lib.db.inbox().currentEventsByItemIds("rss", listOf("a", "out", "soon")).map { it.itemId }.sorted())

        store(item("a", now - DAY_MILLIS))

        assertEquals(listOf("out"), lib.db.inbox().currentEventsByItemIds("rss", listOf("a", "out", "soon")).map { it.itemId })
    }

    @Test fun aSectionOpensWhenItsDatesCannotBeKept() = runTest {
        lib.install()
        lib.db.subscriptions().upsert(Subscription(SOURCE, SERIES, "Show", kind = SubscriptionKind.SERIES))
        lib.db.useWriterConnection { it.execSQL("CREATE TRIGGER stop BEFORE INSERT ON release_dates BEGIN SELECT RAISE(ABORT, 'stopped'); END") }

        assertEquals(3, lib.seriesRepository.sectionEntries(SOURCE, SERIES, "s1").items.size)
    }

    @Test fun aSectionOpenedOfASeriesThatIsNotFollowedStoresNothing() = runTest {
        lib.install()

        lib.seriesRepository.sectionEntries(SOURCE, SERIES, "s1")

        assertTrue(lib.db.releaseDates().list().isEmpty())
        assertNull(lib.db.subscriptions().get(SOURCE, SERIES))
    }

    @Test fun aFeedItemGivesItsPlaceInItsSeries() {
        val entry = item("a", 5).copy(entry = EntryRef("s", "S", "x", 2, 3.0))

        assertEquals(ReleaseDate("rss", "c", "a", 5, 3.0, 2), entry.releaseDate())
        assertNull(item("b", null).releaseDate())
    }
}
