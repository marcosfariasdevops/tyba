package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map


public data class FeedFilter(
    val groupId: Long? = null,
    val types: Set<ContentType> = emptySet(),
    val sources: Set<String> = emptySet(),
    /** Source categories (API 1.6.0) to keep, matched per item or per channel by the [CategoryMode]; an item whose category is not known yet is left out. */
    val categories: Set<String> = emptySet(),
    /** Upload frequencies to keep, by the channel's stored gap ([uploadFrequency]). */
    val frequencies: Set<UploadFrequency> = emptySet(),
)

public fun Group.includes(source: String, member: Boolean): Boolean =
    (allChannels || member) && (sources.isEmpty() || source in sources)

/** How many items the feed shows at first; the screen asks for this many more each time it scrolls near the end. */
public const val FEED_PAGE: Int = 200

/**
 * The newest [limit] feed items that pass [filter], newest first, updated on every write. A [FeedFilter.groupId]
 * that no longer exists acts as no group. Filtering and the limit run in SQL, so a write re-reads at most [limit] rows.
 */
@OptIn(ExperimentalCoroutinesApi::class)
public fun Library.feed(filter: FeedFilter, limit: Int = FEED_PAGE): Flow<List<FeedItem>> {
    val group = filter.groupId?.let { id -> db.groups().observe().map { gs -> gs.firstOrNull { it.id == id } } } ?: flowOf(null)
    val mode = if (filter.categories.isEmpty()) flowOf(CategoryMode.OFF) else categoryMode()
    return combine(group, mode, distractions(), pref(HideWatchedPref)) { g, m, d, w -> FeedInputs(g, m, d, w) }.distinctUntilChanged()
        .flatMapLatest { (g, m, d, w) -> feedQuery(filter, g, m, d, w, limit) }
}

/** Feed › Hide watched: leaves out items whose history says finished. */
public val HideWatchedPref: Pref<Boolean> = boolPref("feed.hideWatched", PrefScope.SYNCED, false)

private data class FeedInputs(val group: Group?, val mode: CategoryMode, val distractions: Distractions, val hideWatched: Boolean)

// why: the DAO takes a flag per set, because an empty set means "any" and not "none"; this maps the filter to them once
private class FeedArgs(filter: FeedFilter, group: Group?, d: Distractions, hideWatched: Boolean) {
    val noGroup = group == null
    val allChannels = group?.allChannels ?: true
    val groupId = group?.id ?: 0
    val groupSources = group?.sources.orEmpty().toList()
    val groupTypes = group?.types.orEmpty().map { it.name }
    val types = filter.types.map { it.name }
    val sources = filter.sources.toList()
    val showShorts = !d.hideShorts
    val showLives = !d.hideLives
    val showWatched = !hideWatched
    val frequencies = filter.frequencies.map { it.name }
    val categories = filter.categories.toList()
}

// why: by channel an item takes its subscription's category, by video (or a stale filter with the mode off) its own
private fun Library.feedQuery(filter: FeedFilter, group: Group?, mode: CategoryMode, d: Distractions, hideWatched: Boolean, limit: Int): Flow<List<FeedItem>> = with(FeedArgs(filter, group, d, hideWatched)) {
    val dao = db.feed()
    when {
        categories.isEmpty() -> dao.observeFiltered(
            noGroup, allChannels, groupId, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes,
            types.isEmpty(), types, sources.isEmpty(), sources, showShorts, showLives, showWatched, frequencies.isEmpty(), frequencies, limit,
        )
        mode == CategoryMode.CHANNEL -> dao.observeFilteredByChannelCategory(
            noGroup, allChannels, groupId, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes,
            types.isEmpty(), types, sources.isEmpty(), sources, showShorts, showLives, showWatched, frequencies.isEmpty(), frequencies, categories, limit,
        )
        else -> dao.observeFilteredByItemCategory(
            noGroup, allChannels, groupId, groupSources.isEmpty(), groupSources, groupTypes.isEmpty(), groupTypes,
            types.isEmpty(), types, sources.isEmpty(), sources, showShorts, showLives, showWatched, frequencies.isEmpty(), frequencies, categories, limit,
        )
    }
}
