package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.TimeZone

/**
 * Tracking (docs/library.md): the works saved in the library with their statuses, scores and tags, the first-run seeding from history, and the links
 * of a work to the external trackers (AniList, MyAnimeList) with the search that finds them. Saving a work never follows it, and following never saves it.
 */
public interface TrackingRepository {
    /** Every tracked work, last updated first; one with several sources is there once, under its home (ADR 0030). */
    public fun works(): Flow<List<TrackedWork>>

    /** The collection: every saved work with what its source and history tell of it, and what to continue. */
    public fun savedWorks(): Flow<SavedWorks>

    /** The tracked work that [source]/[seriesId] is a source of, null while it is not tracked. */
    public fun work(source: String, seriesId: String): Flow<TrackedWork?>

    /** A new row for [series], not stored: the series page's dialog edits it before [save]. */
    public fun newWork(source: String, series: Series): TrackedWork

    /** Stores the user's edit, with the progress counted from history and the update time set; under the home of the work when [row] is of another source. */
    public suspend fun save(row: TrackedWork)

    /** A new row for the film [item] as history knows it, not stored: its page's dialog edits it before [saveFilm] and [save]. */
    public suspend fun newFilm(item: PlayItem): TrackedWork

    /**
     * Puts the film [item] in the library (docs/library.md), with the status, progress and dates history has of it. One that is there keeps what the user set on it.
     * Nothing else saves a film, since nothing tells one from any other video.
     */
    public suspend fun saveFilm(item: PlayItem)

    /** Keeps the rating [item] came with, when the film is in the library and the one kept with it is laxer or missing; it puts nothing in the library. */
    public suspend fun rateFilm(item: PlayItem)

    /** What plays the film [work], from history or from its own row; null for any other work. */
    public suspend fun filmItem(work: TrackedWork): PlayItem?

    /** Moves a tracked work to [status] from a list's menu, with the dates [withStatus] sets. */
    public suspend fun setStatus(source: String, seriesId: String, status: TrackStatus, zone: TimeZone = systemTimeZone())

    /** Drops the tracked row of the work of [source]/[seriesId] with its imported progress and tracker records, those kept of each of its sources included, and what is kept of a film. */
    public suspend fun untrack(source: String, seriesId: String)

    /** Renames tag [from], the list of that name, on every work that has it; a work that has [to] already keeps it once. Its mark moves with it. */
    public suspend fun renameTag(from: String, to: String)

    /** Takes tag [name], the list of that name, off every work, with its mark. */
    public suspend fun deleteTag(name: String)

    /** What is kept of the user's lists besides their works, by name (docs/library.md); the lists that are only names on works have none. */
    public fun listMarks(): Flow<Map<String, ListMark>>

    /** The names of the user's lists, those with no work in them too, each once and sorted ignoring case. */
    public fun listNames(): Flow<List<String>>

    /** Makes an empty list called [name] and returns the name it has: the spelling of the list that is there already when the two differ only by case. */
    public suspend fun createList(name: String): String

    /** Puts [work] in [list] or takes it out, on the row stored now, so an older copy of it changes nothing else. A work not saved yet is saved as it is given. */
    public suspend fun setInList(work: TrackedWork, list: String, inList: Boolean)

    /** Pins the list called [name] over the others, or lets it go. */
    public suspend fun pinList(name: String, pinned: Boolean)

    /** The ids of the saved views that are pinned as lists by rules (docs/library.md). */
    public fun pinnedRules(): Flow<Set<String>>

    /** Pins the list by rules that the saved view [viewId] is over the others, or lets it go. */
    public suspend fun pinRules(viewId: String, pinned: Boolean)

    /**
     * Once per device (docs/library.md): series with finished episodes become In progress (Completed when every entry of an ended series is finished),
     * started on their earliest watch. Rows already tracked stay as they are.
     */
    public suspend fun seedOnce(zone: TimeZone = systemTimeZone())

    /** At every start: copies a stored user-wide score scale from before #250 onto every type without its own, then deletes it. Does nothing without the old row. */
    public suspend fun seedScoreScales()

    /** Searches [service] for [query] (ADR 0006: only when the user asks, with the text they confirmed); [comic] picks manga over anime. */
    public suspend fun searchTracker(service: TrackerService, query: String, comic: Boolean): List<TrackerMatch>

    /** Links [work], a series, to [id] on [service], as the user's confirmed choice; the push (ADR 0005) sends it. */
    public suspend fun link(work: TrackedWork, service: TrackerService, id: String)

    /** Removes the link of [work] to [service]. */
    public suspend fun unlink(work: TrackedWork, service: TrackerService)

    /** The tracker ids [source]/[seriesId] is linked to, by service. */
    public fun links(source: String, seriesId: String): Flow<Map<TrackerService, String>>

    /** [localKey]'s external ids, by scheme. */
    public fun externalIds(localKey: String): Flow<List<ExternalId>>

    /** The user's id for [localKey] in [scheme]: confirmed, replacing any row of that scheme; never overwritten by an automatic one. */
    public suspend fun setExternalId(localKey: String, scheme: String, id: String)

    /** Removes [localKey]'s id in [scheme]. */
    public suspend fun removeExternalId(localKey: String, scheme: String)

    /**
     * Brings the one series [items] belong to in step after their history rows changed: progress recounted, status moved (docs/library.md). [finishedNow]: they
     * just became finished. A film does so for its own row where it is saved. No-op for anything else.
     */
    public suspend fun trackAfterHistory(items: List<PlayItem>, finishedNow: Boolean, zone: TimeZone = systemTimeZone())

    /** Recounts a tracked work's progress after an episode left history; its status stays. */
    public suspend fun recountTracked(source: String, seriesId: String)
}
