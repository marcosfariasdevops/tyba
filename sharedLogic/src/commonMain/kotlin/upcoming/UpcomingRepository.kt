package io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SharedRead
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelWatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ReleaseDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ReleasedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.WorkSourceLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.Surface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.candidate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.distractions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.OCCASIONAL_WINDOW_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.families
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.familyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isSeriesMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.settled
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.workFollows
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

/**
 * What a screen narrows Upcoming to; an empty set keeps everything. [families] and [excludedFamilies] are the Feed's media chips, [sources] and [excludedSources] its
 * sources, [text] a [TextSearch] over the follow, the title and the series. [confidences] narrows what is expected, and leaves what is out. [started]: only what the
 * user watches or reads.
 */
public data class UpcomingFilter(
    val families: Set<FeedKind> = emptySet(),
    val excludedFamilies: Set<FeedKind> = emptySet(),
    val sources: Set<String> = emptySet(),
    val excludedSources: Set<String> = emptySet(),
    val confidences: Set<Confidence> = emptySet(),
    val started: Boolean = false,
    val text: String = "",
)

/** What the user did with an item that came out: nothing, opened it, or finished it. */
public enum class ReleaseState { NEW, STARTED, FINISHED }

/** An [item] of [follow] that came out. [visibility] is [ContentVisibility.BLUR] when its title and artwork must be masked; a hidden one is not listed. */
public data class Released(val item: FeedItem, val follow: Subscription, val family: FeedKind, val state: ReleaseState, val visibility: ContentVisibility)

/**
 * A release expected of [follow], the first followed source of a work with several. [type] is what most of its items are, [item] the announced item when the feed has it, and
 * [families] its media families. [daily]: the follow posts about every day, so the list may show all of these of a day as one row. With [visibility]
 * [ContentVisibility.BLUR] the name and artwork of the follow must be masked too; a hidden one is not listed.
 */
public data class Expected(
    val follow: Subscription,
    val occurrence: Occurrence,
    val reason: ForecastReason,
    val daily: Boolean,
    val families: Set<FeedKind>,
    val type: ContentType?,
    val item: FeedItem?,
    val visibility: ContentVisibility,
)

/** One day of Upcoming with something in it: what came out, newest first, and what is expected, the late ones first. */
public data class UpcomingDay(val date: LocalDate, val released: List<Released>, val expected: List<Expected>)

/** The [days] in order; a day with nothing is left out. [today] is where the late ones are. [families] and [sources] are what the filters can offer, whatever is picked. */
public data class Upcoming(val today: LocalDate, val days: List<UpcomingDay>, val families: Set<FeedKind>, val sources: List<String>)

/**
 * The release calendar of what the user follows (docs/library.md): what came out, from the feed, and what is expected, from [forecast]. It asks no source for anything.
 * The content gate and the distraction rules apply as in the Feed, but for Hide finished, since a past day marks what is finished. A follow with "Show in Upcoming" off
 * ([Subscription.showInUpcoming], `SubscriptionRepository.setShowInUpcoming`) is nowhere in it.
 */
public interface UpcomingRepository {
    /** What came out and what is expected from [from] to [to], both included, under [filter], again as time passes. Nothing is expected more than [FORECAST_MONTHS] ahead. */
    public fun calendar(from: LocalDate, to: LocalDate, filter: UpcomingFilter = UpcomingFilter()): Flow<Upcoming>

    /** The next release expected of the followed channel or series [follow], or of the work it is a source of; null when none is, or Upcoming does not show it. */
    public fun next(follow: SubKey): Flow<Expected?>

    /** The follows that the user hid from Upcoming, by name, to show them again. */
    public fun hidden(): Flow<List<Subscription>>
}

// why: a late release, a new day and the forecast after it need no write to happen, and a delay stands still while the computer sleeps
private const val TICK_MILLIS: Long = 10L * 60 * 1000

@OptIn(ExperimentalCoroutinesApi::class)
internal class RoomUpcomingRepository(
    private val db: TybaDatabase,
    private val feed: FeedRepository,
    private val gatekeeper: ContentGatekeeper,
    private val prefs: PrefStore,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    backgroundScope: CoroutineScope,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher], for the forecasts. */
    private val defaultDispatcher: CoroutineDispatcher,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
) : UpcomingRepository {
    /** What is stored of the follows: their rows, the works they are sources of, and when they released something. */
    private class Stored(val follows: List<Subscription>, val links: List<WorkSourceLink>, val releases: Map<SubKey, List<ReleaseDate>>, val inFeed: List<FeedItem>, val ratings: Map<SubKey, List<FeedRating>>)

    /** What is expected of every follow shown, unfiltered, with the follows shown and which one stands for each source of a work. */
    private data class Forecasts(val today: LocalDate, val follows: Map<SubKey, Subscription>, val leading: Map<SubKey, SubKey>, val held: Map<SubKey, Set<FeedKind>>, val expected: List<Expected>) {
        fun standsFor(key: SubKey): SubKey = leading[key] ?: key
    }

    // why: the forecasts read every follow, and the calendar, its filters and a series page all pick from them
    private val forecasts = SharedRead(
        backgroundScope,
        combine(stored(), feed.familiesByFollow(), ratedGate(), prefs.distractions(), ticks()) { stored, held, gate, rules, now -> forecastsOf(stored, held, gate, rules, now) }
            .distinctUntilChanged().flowOn(defaultDispatcher),
    )

    // why: until the ratings are read a series counts as the strictest, and a forecast made then would leave out ones that show a moment later
    private fun ratedGate(): Flow<ContentGate> = gatekeeper.followGate().filter { it.followRatings != null }

    private fun ticks(): Flow<Long> = flow {
        while (true) {
            emit(clock())
            delay(TICK_MILLIS)
        }
    }.flowOn(defaultDispatcher)

    private fun stored(): Flow<Stored> = db.invalidationTracker.createFlow("subscriptions", "feed_items", "release_dates", "work_sources").settled().conflate().map {
        val now = clock()
        // why: a device that gets its feed by sync has dates in it that no refresh here kept yet
        val dates = db.releaseDates().list().groupBy { it.follow }
        val inFeed = db.releaseDates().inFeed(now).groupBy { it.follow }
        val announced = db.feed().announced(now)
        val fromFeed = announced.mapNotNull { it.releaseDate() }.groupBy { it.follow }
        val releases = (dates.keys + inFeed.keys + fromFeed.keys).associateWith { key -> keptReleases(dates[key].orEmpty(), inFeed[key].orEmpty() + fromFeed[key].orEmpty(), now) }
        Stored(db.subscriptions().list(), db.workSources().links(), releases, announced, db.feed().ratings().groupBy { SubKey(it.source, it.creatorId) })
    }

    private fun forecastsOf(stored: Stored, held: Map<SubKey, Set<FeedKind>>, gate: ContentGate, rules: Distractions, now: Long): Forecasts {
        val zone = systemTimeZone()
        val leading = workFollows(stored.follows, stored.links).mapValues { it.value.key }
        val shown = stored.follows.filter { it.showInUpcoming && !rules.hides(it) }
        // why: the preferred source of a work may give no dates, and then the next one that does speaks for it
        val order = stored.links.associate { SubKey(it.source, it.seriesId) to it.position }
        val announced = stored.inFeed.associateBy { it.follow to it.itemId }
        val expected = shown.groupBy { leading[it.key] ?: it.key }.flatMap { (lead, sources) ->
            val follow = shown.firstOrNull { it.key == lead } ?: return@flatMap emptyList()
            val visibility = gate.visibilityOf(follow, stored.ratings[lead].orEmpty())
            if (visibility == ContentVisibility.HIDE) return@flatMap emptyList()
            sources.sortedBy { order[it.key] ?: 0 }.firstNotNullOfOrNull { source ->
                val forecast = forecast(stored.releases[source.key].orEmpty().map { Release(it.publishedAtMillis, it.number, it.section, it.itemId) }, now, source.ongoing, zone)
                forecast?.occurrences?.mapNotNull { expectedOf(follow, held[source.key], forecast, it, announced[source.key to it.itemId], visibility, gate, rules) }?.ifEmpty { null }
            }.orEmpty()
        }
        return Forecasts(localDate(now, zone), shown.associateBy { it.key }, leading, held, expected)
    }

    private fun expectedOf(follow: Subscription, held: Set<FeedKind>?, forecast: Forecast, occurrence: Occurrence, item: FeedItem?, visibility: ContentVisibility, gate: ContentGate, rules: Distractions): Expected? {
        if (item != null && rules.hides(Surface.FEED, item.candidate())) return null
        val own = item?.let { maxOf(gate.visibility(it), visibility) } ?: visibility
        if (own == ContentVisibility.HIDE) return null
        val families = item?.let { setOf(it.type.feedKind(it.isSeriesMedia(follow.kind))) } ?: follow.families(held)
        return Expected(follow, occurrence, forecast.reason, forecast.daily && occurrence.confidence != Confidence.SCHEDULED, families, item?.type ?: follow.familyType(), item, own)
    }

    override fun calendar(from: LocalDate, to: LocalDate, filter: UpcomingFilter): Flow<Upcoming> {
        val zone = systemTimeZone()
        val released = db.feed().observeReleased(from.startIn(zone), to.plus(1, DateTimeUnit.DAY).startIn(zone), filter.sources.isEmpty(), filter.sources.toList(), filter.excludedSources.toList()).settled()
        val started = if (filter.started) started() else flowOf(null)
        val search = TextSearch(filter.text)
        return combine(forecasts.flow, released, started, gatekeeper.contentGate(), prefs.distractions()) { all, items, picked, gate, rules ->
            val keys = picked?.mapTo(HashSet()) { all.standsFor(it) }
            val out = items.mapNotNull { releasedOf(it, all, gate, rules) }
                .filter { filter.keeps(it.follow, setOf(it.family), search, it.item) && (keys == null || all.standsFor(it.follow.key) in keys) }
                .groupBy { localDate(checkNotNull(it.item.publishedAtMillis), zone) }
            val expected = all.expected.filter { it.occurrence.date in from..to && filter.keeps(it.follow, it.families, search, it.item) }
                .filter { filter.confidences.isEmpty() || it.occurrence.confidence in filter.confidences }
                .filter { keys == null || it.follow.key in keys }
                .groupBy { it.occurrence.date }
            val days = (out.keys + expected.keys).sorted().map { UpcomingDay(it, out[it].orEmpty(), expected[it].orEmpty().sortedWith(dayOrder)) }
            Upcoming(all.today, days, all.follows.values.flatMapTo(HashSet()) { it.families(all.held[it.key]) }, all.follows.values.map { it.source }.distinct())
        }.distinctUntilChanged().flowOn(defaultDispatcher)
    }

    private fun releasedOf(row: ReleasedItem, all: Forecasts, gate: ContentGate, rules: Distractions): Released? {
        val follow = all.follows[row.item.follow] ?: return null
        val visibility = gate.visibility(row.item)
        if (visibility == ContentVisibility.HIDE || checkNotNull(row.item.publishedAtMillis) > clock() || rules.hides(Surface.FEED, row.item.candidate())) return null
        val state = if (row.finished) {
            ReleaseState.FINISHED
        } else if (row.opened) {
            ReleaseState.STARTED
        } else {
            ReleaseState.NEW
        }
        return Released(row.item, follow, row.item.type.feedKind(row.item.isSeriesMedia(follow.kind)), state, visibility)
    }

    override fun next(follow: SubKey): Flow<Expected?> = forecasts.flow.map { all -> all.standsFor(follow).let { key -> all.expected.firstOrNull { it.follow.key == key } } }.distinctUntilChanged()

    override fun hidden(): Flow<List<Subscription>> = combine(db.subscriptions().observe(), gatekeeper.followGate()) { subs, gate ->
        subs.filter { !it.showInUpcoming && gate.visibility(it) != ContentVisibility.HIDE }
    }.distinctUntilChanged()

    /** The follows the user watches or reads: opened within half a year, and not tracked as anything but being watched or read. */
    private fun started(): Flow<Set<SubKey>> = combine(db.history().observeChannelWatches(), db.history().observeSeriesWatches(), db.tracked().observe(), ::startedOf).settled().distinctUntilChanged()

    private fun startedOf(channels: List<ChannelWatch>, series: List<ChannelWatch>, tracked: List<TrackedWork>): Set<SubKey> {
        val since = clock() - OCCASIONAL_WINDOW_MILLIS
        val opened = (channels + series).filter { it.lastWatchedAtMillis >= since }.mapTo(HashSet()) { SubKey(it.source, it.creatorId) }
        val (going, set) = tracked.partition { it.status == TrackStatus.CURRENT || it.status == TrackStatus.REPEATING }
        return opened - set.mapTo(HashSet()) { SubKey(it.source, it.seriesId) } + going.map { SubKey(it.source, it.seriesId) }
    }
}

private val FeedItem.follow: SubKey get() = SubKey(source, creatorId)

private fun LocalDate.startIn(zone: TimeZone): Long = atStartOfDayIn(zone).toEpochMilliseconds()

private val dayOrder: Comparator<Expected> = compareBy({ !it.occurrence.late }, { it.daily }, { it.occurrence.atMillis ?: Long.MAX_VALUE }, { it.follow.name.lowercase() }, { it.follow.creatorId })

private fun UpcomingFilter.keeps(follow: Subscription, media: Set<FeedKind>, search: TextSearch, item: FeedItem?): Boolean = (families.isEmpty() || media.any { it in families }) && (media.isEmpty() || media.any { it !in excludedFamilies }) &&
    (sources.isEmpty() || follow.source in sources) && follow.source !in excludedSources &&
    search.matches(follow.name, item?.title, item?.entry?.seriesTitle)

/** Whether the rules hide every item of [follow] whatever it is: its name has a hidden word, or its items are lives and those are hidden. */
private fun Distractions.hides(follow: Subscription): Boolean = hides(Surface.FEED, Candidate(follow.source, follow.creatorId, follow.name, follow.name, follow.familyType() ?: ContentType.VIDEO, short = false))

/** What the gate does with the name of [follow]: as in a list of follows, and at least what it does with every item the feed has of it ([ratings]). */
private fun ContentGate.visibilityOf(follow: Subscription, ratings: List<FeedRating>): ContentVisibility = maxOf(visibility(follow), ratings.minOfOrNull { visibility(it.source, it.contentRating, it.creatorId, stored = true) } ?: ContentVisibility.SHOW)
