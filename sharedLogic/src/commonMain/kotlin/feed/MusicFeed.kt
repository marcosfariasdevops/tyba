package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow

/** The shelves of the Music feed (docs/library.md), in the order the feed draws them. */
public enum class MusicShelf {
    QUICK_PICKS,
    NEW_RELEASES,
    CONTINUE_LISTENING,
    MORE_FROM_ARTISTS,
    ARTISTS,
}

/** One followed artist of the Music feed's Artists shelf: [items] are their unseen music items, newest first picked by [newestMillis]. */
public data class MusicArtist(
    val source: String,
    val creatorId: String,
    val name: String,
    val avatar: String?,
    val newestMillis: Long,
    val items: List<ItemRow>,
)

/** One shelf with its items, all of them; the feed's row shows the first [MUSIC_SHELF_ROW] and See all shows the rest. [artists] holds the Artists shelf. */
public data class MusicShelfContent(
    val shelf: MusicShelf,
    val items: List<ItemRow> = emptyList(),
    val artists: List<MusicArtist> = emptyList(),
)

/** How many cards a shelf's row shows before See all. */
public const val MUSIC_SHELF_ROW: Int = 20

/** The artists "More from artists you listen to" draws from: the ones with the most plays in the window. */
public const val MUSIC_TOP_ARTISTS: Int = 5

/** The plays "More from artists you listen to" counts: the last 90 days. */
public const val MUSIC_LISTEN_WINDOW_MILLIS: Long = 90L * 24 * 60 * 60 * 1000

/**
 * The Music feed's shelves for [feed] (the feed items the Feed shows, already past the content gate and its filters), [history] and the followed
 * [subscriptions], without the ones that hold nothing. A pick over local data only: nothing here leaves the device (docs/PRD.md).
 *
 * - [MusicShelf.QUICK_PICKS]: music tracks (items whose release kind is not album, EP or single), newest first, except items finished in history.
 * - [MusicShelf.NEW_RELEASES]: music releases (album, EP or single), newest first.
 * - [MusicShelf.CONTINUE_LISTENING]: music in history that is not finished, most recently heard first.
 * - [MusicShelf.MORE_FROM_ARTISTS]: music items with no history row of the [MUSIC_TOP_ARTISTS] artists most played in the last 90 days before [nowMillis]
 *   (ties go to the most recent play, then to the key), newest first.
 * - [MusicShelf.ARTISTS]: followed subscriptions with unseen music items, most recent first.
 */
public fun musicShelves(
    feed: List<FeedItem>,
    history: List<HistoryEntry>,
    nowMillis: Long,
    subscriptions: List<Subscription> = emptyList(),
): List<MusicShelfContent> {
    val music = feed.filter { it.type == ContentType.MUSIC }
    val heard = history.filter { it.type == ContentType.MUSIC }
    val finished = heard.filter { it.finished }.mapTo(HashSet()) { it.source to it.itemId }
    return listOf(
        MusicShelfContent(MusicShelf.QUICK_PICKS, music.filter { !it.releaseKind.isRelease && (it.source to it.itemId) !in finished }.sortedWith(newestMusicFirst)),
        MusicShelfContent(MusicShelf.NEW_RELEASES, music.filter { it.releaseKind.isRelease }.sortedWith(newestMusicFirst)),
        MusicShelfContent(MusicShelf.CONTINUE_LISTENING, heard.filter { !it.finished }.sortedByDescending { it.lastWatchedAtMillis }),
        MusicShelfContent(MusicShelf.MORE_FROM_ARTISTS, unplayedOfTopArtists(music, heard, nowMillis)),
        MusicShelfContent(MusicShelf.ARTISTS, artists = followedArtists(music, finished, subscriptions)),
    ).filter { it.items.isNotEmpty() || it.artists.isNotEmpty() }
}

private val FeedItem.newest: Long get() = publishedAtMillis ?: fetchedAtMillis

private val ReleaseKind?.isRelease: Boolean get() = this == ReleaseKind.ALBUM || this == ReleaseKind.EP || this == ReleaseKind.SINGLE

private val newestMusicFirst: Comparator<FeedItem> = compareByDescending<FeedItem> { it.newest }.thenBy { it.itemId }

private fun followedArtists(music: List<FeedItem>, finished: Set<Pair<String, String>>, subscriptions: List<Subscription>): List<MusicArtist> {
    if (subscriptions.isEmpty()) return emptyList()
    val unseen = music.filter { (it.source to it.itemId) !in finished }.groupBy { it.source to it.creatorId }
    return subscriptions.mapNotNull { sub ->
        val items = unseen[sub.source to sub.creatorId].orEmpty()
        if (items.isEmpty()) null else MusicArtist(sub.source, sub.creatorId, sub.name, sub.avatar, items.maxOf { it.newest }, items.sortedWith(newestMusicFirst))
    }.sortedWith(compareByDescending<MusicArtist> { it.newestMillis }.thenBy { it.source }.thenBy { it.creatorId })
}

private fun unplayedOfTopArtists(music: List<FeedItem>, heard: List<HistoryEntry>, nowMillis: Long): List<ItemRow> {
    val since = nowMillis - MUSIC_LISTEN_WINDOW_MILLIS
    val plays = heard.filter { it.lastWatchedAtMillis >= since }.mapNotNull { e -> e.creatorId?.let { ArtistPlay(e.source, it, e.lastWatchedAtMillis) } }.groupBy { it.source to it.creatorId }
    val top = plays.entries
        .sortedWith(compareByDescending<Map.Entry<Pair<String, String>, List<ArtistPlay>>> { it.value.size }.thenByDescending { e -> e.value.maxOf { it.at } }.thenBy { it.key.first }.thenBy { it.key.second })
        .take(MUSIC_TOP_ARTISTS).map { it.key }.toSet()
    if (top.isEmpty()) return emptyList()
    val played = heard.mapTo(HashSet()) { it.source to it.itemId }
    return music.filter { (it.source to it.creatorId) in top && (it.source to it.itemId) !in played }.sortedWith(newestMusicFirst)
}

private class ArtistPlay(val source: String, val creatorId: String, val at: Long)
