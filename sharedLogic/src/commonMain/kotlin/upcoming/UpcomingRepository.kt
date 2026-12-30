package io.gitlab.marcosfariasdev.tyba.sharedlogic.upcoming

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.families
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.datetime.LocalDate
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
