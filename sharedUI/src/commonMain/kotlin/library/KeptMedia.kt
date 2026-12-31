package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadsRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.families
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isSeriesMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistSummary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

/** A part of a type of media's page in Library (docs/library.md): [ALL] is the page it opens on, and each of the others a chip, a shelf or a quick card there. */
internal enum class MediaPart { ALL, ITEMS, WATCH_LATER, LIKED, ALBUMS, CREATORS, PLAYLISTS, DOWNLOADED, RECENT }

/** The order of a page's lists: what was kept last first, or by name, or by who made it. */
internal enum class MediaSort { RECENT, TITLE, CREATOR }

/** The types of media whose page shows what the user keeps of them, not only the saved works (docs/library.md). */
internal val KeptFamilies: List<FeedKind> = listOf(FeedKind.VIDEOS, FeedKind.MUSIC)

/** The parts of this type's page that have a chip, in their order. */
internal val FeedKind.chipParts: List<MediaPart>
    get() = if (this == FeedKind.MUSIC) {
        listOf(MediaPart.ALL, MediaPart.ITEMS, MediaPart.ALBUMS, MediaPart.CREATORS, MediaPart.PLAYLISTS, MediaPart.DOWNLOADED)
    } else {
        listOf(MediaPart.ALL, MediaPart.WATCH_LATER, MediaPart.LIKED, MediaPart.CREATORS, MediaPart.PLAYLISTS, MediaPart.DOWNLOADED)
    }

/** The parts of this type's page that have a quick card, the first ones where there is no room for all. */
internal val FeedKind.quickParts: List<MediaPart>
    get() = if (this == FeedKind.MUSIC) listOf(MediaPart.LIKED, MediaPart.DOWNLOADED, MediaPart.RECENT) else listOf(MediaPart.WATCH_LATER, MediaPart.LIKED, MediaPart.DOWNLOADED)

/**
 * What the user keeps of one type of media (docs/library.md), each list with what was kept last first: its items by part (every one of them once under
 * [MediaPart.ITEMS]), the [creators] followed, the [playlists] made mostly of it, and how much the downloaded ones take ([downloadedBytes]).
 */
@Immutable
internal data class KeptMedia(
    val items: Map<MediaPart, List<PlayItem>> = emptyMap(),
    val creators: List<Subscription> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val downloadedBytes: Long = 0,
) {
    fun of(part: MediaPart): List<PlayItem> = items[part].orEmpty()

    /** Everything kept that plays, once each. */
    val all: List<PlayItem> get() = of(MediaPart.ITEMS)

    val isEmpty: Boolean get() = items.values.all { it.isEmpty() } && creators.isEmpty() && playlists.isEmpty()

    /** These with only what holds every word of [query], in the order of [sort]. */
    fun viewed(query: String, sort: MediaSort): KeptMedia {
        val words = query.words()
        return copy(
            items = items.mapValues { (_, rows) -> rows.filter { words.allIn(it.title, it.creatorName) }.sorted(sort, { it.title }, { it.creatorName }) },
            creators = creators.filter { words.allIn(it.name) }.sorted(sort, { it.name }, { it.name }),
            playlists = playlists.filter { words.allIn(it.playlist.name) }.sorted(sort, { it.playlist.name }, { it.playlist.remoteCreatorName }),
        )
    }
}

private val Blanks = Regex("\\s+")

/** The words a search looks for. */
internal fun String.words(): List<String> = trim().split(Blanks).filter { it.isNotEmpty() }

/** Whether each of these words is in one of [texts]. */
internal fun List<String>.allIn(vararg texts: String?): Boolean = all { word -> texts.any { it?.contains(word, ignoreCase = true) == true } }

private fun <T> List<T>.sorted(sort: MediaSort, title: (T) -> String, creator: (T) -> String?): List<T> = when (sort) {
    MediaSort.RECENT -> this
    MediaSort.TITLE -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { title(it) })
    MediaSort.CREATOR -> sortedWith(compareBy<T, String>(String.CASE_INSENSITIVE_ORDER) { creator(it).orEmpty() }.thenBy(String.CASE_INSENSITIVE_ORDER) { title(it) })
}

/** Whether this row is an item of [family]: a series standing for its entries is not one, nor is the episode of one a video. */
private fun ItemRow.isOf(family: FeedKind): Boolean = itemKind != ItemKind.SERIES && type.feedKind(isSeriesMedia(follow = null)) == family

// why: the page offers what was played last, not a second History
private const val RECENT_MAX = 50

/** What of the user's [playlists] with their [entries] and of the finished [downloads] [holds] takes, the last kept first. */
private class KeptRows(playlists: List<PlaylistSummary>, entries: List<PlaylistEntry>, downloads: List<DownloadEntry>, holds: (ItemRow) -> Boolean) {
    private val dislikes = playlists.filter { it.playlist.builtin == BuiltinPlaylist.DISLIKED }.mapTo(HashSet()) { it.playlist.id }

    // why: a disliked item is kept in a list so that it stays out of the way, not to be found again
    private val disliked = entries.filter { it.playlistId in dislikes }.mapTo(HashSet()) { it.source to it.itemId }
    val listed: List<PlaylistEntry> = entries.filter { holds(it) && (it.source to it.itemId) !in disliked }.sortedByDescending { it.addedAtMillis }
    val downloaded: List<DownloadEntry> = downloads.filter { it.status == DownloadStatus.DONE && holds(it) && (it.source to it.itemId) !in disliked }.sortedByDescending { it.keptAt }

    /** Each item once, where it was kept last. */
    val all: List<PlayItem> get() = (listed.map { it.addedAtMillis to it.toPlayItem() } + downloaded.map { it.keptAt to it.toPlayItem() }).sortedByDescending { it.first }.map { it.second }.distinctBy { it.source to it.itemId }

    private val DownloadEntry.keptAt: Long get() = completedAtMillis ?: createdAtMillis
}

/** What the user keeps from one source, whatever its type (docs/library.md): [items] once each, the last kept first, those of them [downloaded], and the ids of those [liked]. */
@Immutable
internal data class KeptFrom(val items: List<PlayItem> = emptyList(), val downloaded: List<PlayItem> = emptyList(), val liked: Set<String> = emptySet()) {
    /** These with only what [keeps] takes. */
    fun filter(keeps: (PlayItem) -> Boolean): KeptFrom = copy(items = items.filter(keeps), downloaded = downloaded.filter(keeps))

    /** These with only what holds every word of [query], in the order of [sort]. */
    fun viewed(query: String, sort: MediaSort): KeptFrom {
        val words = query.words()
        fun List<PlayItem>.view() = filter { words.allIn(it.title, it.creatorName) }.sorted(sort, { it.title }, { it.creatorName })
        return copy(items = items.view(), downloaded = downloaded.view())
    }
}

/** What is kept from [source] among the user's [playlists] with their [entries] and the [downloads]; a card of a series is no item. */
internal fun keptFrom(source: String, playlists: List<PlaylistSummary>, entries: List<PlaylistEntry>, downloads: List<DownloadEntry>): KeptFrom {
    val rows = KeptRows(playlists, entries, downloads) { it.source == source && it.itemKind != ItemKind.SERIES }
    val likes = playlists.filter { it.playlist.builtin == BuiltinPlaylist.LIKED }.mapTo(HashSet()) { it.playlist.id }
    return KeptFrom(rows.all, rows.downloaded.map { it.toPlayItem() }, rows.listed.filter { it.playlistId in likes }.mapTo(HashSet()) { it.itemId })
}

/** What [family] has among the user's [playlists] with their [entries], the [downloads], the [history] (newest first) and the [subscriptions]. */
internal fun keptMedia(
    family: FeedKind,
    playlists: List<PlaylistSummary>,
    entries: List<PlaylistEntry>,
    downloads: List<DownloadEntry>,
    history: List<HistoryEntry>,
    subscriptions: List<Subscription>,
): KeptMedia {
    val builtin = playlists.associate { it.playlist.id to it.playlist.builtin }
    val rows = KeptRows(playlists, entries, downloads) { it.isOf(family) }
    val kept = rows.listed
    val done = rows.downloaded
    val sizes = entries.groupingBy { it.playlistId }.eachCount()
    val ofFamily = entries.filter { it.isOf(family) }.groupingBy { it.playlistId }.eachCount()
    return KeptMedia(
        items = mapOf(
            MediaPart.ITEMS to rows.all,
            MediaPart.WATCH_LATER to kept.filter { builtin[it.playlistId] == BuiltinPlaylist.WATCH_LATER }.map { it.toPlayItem() },
            MediaPart.LIKED to kept.filter { builtin[it.playlistId] == BuiltinPlaylist.LIKED }.map { it.toPlayItem() },
            MediaPart.DOWNLOADED to done.map { it.toPlayItem() },
            // why: only a page that shows it holds it, else a page with nothing to draw would not read as empty
            MediaPart.RECENT to history.filter { MediaPart.RECENT in family.quickParts && it.isOf(family) }.take(RECENT_MAX).map { it.toPlayItem() },
        ),
        creators = subscriptions.filter { family in it.families(held = null) }.sortedByDescending { it.addedAtMillis },
        // why: a mixed playlist is on the page of what most of it is, and a built-in one is a part of its own
        playlists = playlists.filter { it.playlist.builtin == null && (ofFamily[it.playlist.id] ?: 0) * 2 > (sizes[it.playlist.id] ?: 0) }
            .sortedWith(compareByDescending<PlaylistSummary> { it.playlist.createdAtMillis }.thenBy { it.playlist.name }),
        downloadedBytes = done.sumOf { it.sizeBytes },
    )
}

/** What the user keeps of a type of media, kept current: Library's counts and the pages of videos and music read it (docs/library.md). */
internal class KeptMediaUseCase(
    private val playlists: PlaylistRepository,
    private val downloads: DownloadsRepository,
    private val history: HistoryRepository,
    private val subscriptions: SubscriptionRepository,
    /** [DefaultDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher], for sorting through the lists in memory. */
    private val defaultDispatcher: CoroutineDispatcher,
) {
    /** What is kept of [family]. */
    fun of(family: FeedKind): Flow<KeptMedia> = combine(playlists.playlists(), playlists.entries(), downloads.downloads(), history.entries(), subscriptions.all()) { p, e, d, h, s -> keptMedia(family, p, e, d, h, s) }.distinctUntilChanged().flowOn(defaultDispatcher)

    /** What is kept from [source]. */
    fun from(source: String): Flow<KeptFrom> = combine(playlists.playlists(), playlists.entries(), downloads.downloads()) { p, e, d -> keptFrom(source, p, e, d) }.distinctUntilChanged().flowOn(defaultDispatcher)

    /** How many items are kept of each of [KeptFamilies]. */
    // why: a count needs neither the history nor the follows, which change with every second played
    fun counts(): Flow<Map<FeedKind, Int>> = combine(playlists.playlists(), playlists.entries(), downloads.downloads()) { p, e, d ->
        KeptFamilies.associateWith { keptMedia(it, p, e, d, emptyList(), emptyList()).all.size }
    }.distinctUntilChanged().flowOn(defaultDispatcher)
}
