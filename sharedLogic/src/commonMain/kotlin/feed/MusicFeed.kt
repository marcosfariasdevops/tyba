package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow

/** The shelves of the Music feed (docs/library.md), in the order the feed draws them. */
public enum class MusicShelf {
    NEW_RELEASES,
    CONTINUE_LISTENING,
    MORE_FROM_ARTISTS,
}

/** One shelf with its items, all of them; the feed's row shows the first [MUSIC_SHELF_ROW] and See all shows the rest. */
public data class MusicShelfContent(val shelf: MusicShelf, val items: List<ItemRow>)

/** How many cards a shelf's row shows before See all. */
public const val MUSIC_SHELF_ROW: Int = 20

/** The artists "More from artists you listen to" draws from: the ones with the most plays in the window. */
public const val MUSIC_TOP_ARTISTS: Int = 5

/** The plays "More from artists you listen to" counts: the last 90 days. */
public const val MUSIC_LISTEN_WINDOW_MILLIS: Long = 90L * 24 * 60 * 60 * 1000

/**
 * The Music feed's shelves for [feed] (the feed items the Feed shows, already past the content gate and its filters) and [history], without the ones
 * that hold nothing. A pick over local data only: nothing here leaves the device (docs/PRD.md).
 *
 * - [MusicShelf.NEW_RELEASES]: every music item, releases (album, EP, single) before tracks and items whose source gave no kind, newest first within each.
 * - [MusicShelf.CONTINUE_LISTENING]: music in history that is not finished, most recently heard first.
 * - [MusicShelf.MORE_FROM_ARTISTS]: music items with no history row of the [MUSIC_TOP_ARTISTS] artists most played in the last 90 days before [nowMillis]
 *   (ties go to the most recent play, then to the key), newest first.
 */
public fun musicShelves(feed: List<FeedItem>, history: List<HistoryEntry>, nowMillis: Long): List<MusicShelfContent> {
    val music = feed.filter { it.type == ContentType.MUSIC }
    val heard = history.filter { it.type == ContentType.MUSIC }
    return listOf(
        MusicShelfContent(MusicShelf.NEW_RELEASES, music.sortedWith(releasesFirst)),
        MusicShelfContent(MusicShelf.CONTINUE_LISTENING, heard.filter { !it.finished }.sortedByDescending { it.lastWatchedAtMillis }),
        MusicShelfContent(MusicShelf.MORE_FROM_ARTISTS, unplayedOfTopArtists(music, heard, nowMillis)),
    ).filter { it.items.isNotEmpty() }
}

private val FeedItem.newest: Long get() = publishedAtMillis ?: fetchedAtMillis

private val ReleaseKind?.isRelease: Boolean get() = this == ReleaseKind.ALBUM || this == ReleaseKind.EP || this == ReleaseKind.SINGLE

private val releasesFirst: Comparator<FeedItem> = compareBy<FeedItem> { if (it.releaseKind.isRelease) 0 else 1 }.thenByDescending { it.newest }.thenBy { it.itemId }

private val newestMusicFirst: Comparator<FeedItem> = compareByDescending<FeedItem> { it.newest }.thenBy { it.itemId }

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
