package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key

/** The shelves of the Music feed (docs/library.md), in the order the feed draws them. */
public enum class MusicShelf {
    NEW_RELEASES,
    NEW_TRACKS,
    ARTISTS,
}

/** One followed artist of the Music feed's Artists shelf: [items] are their music items the Feed lists, newest first, the first from [newestMillis]. */
public data class MusicArtist(
    val source: String,
    val creatorId: String,
    val name: String,
    val avatar: String?,
    val newestMillis: Long,
    val items: List<FeedItem>,
)

/** One shelf with its items, all of them; the feed's row shows the first [MUSIC_SHELF_ROW] and See all shows the rest. [artists] holds the Artists shelf. */
public data class MusicShelfContent(
    val shelf: MusicShelf,
    val items: List<FeedItem> = emptyList(),
    val artists: List<MusicArtist> = emptyList(),
)

/** How many cards a shelf's row shows before See all. */
public const val MUSIC_SHELF_ROW: Int = 20

/**
 * The Music feed's shelves for [feed] (the feed items the Feed lists, already past the content gate and its filters) and the followed [subscriptions],
 * newest first by when Recent counts an item from at [nowMillis], without the shelves that hold nothing. Every music item is on exactly one of
 * the first two, so the shelves show what the grid would, no more and no less.
 *
 * - [MusicShelf.NEW_RELEASES]: music releases (album, EP or single).
 * - [MusicShelf.NEW_TRACKS]: the other music items, those whose release kind is a track or unknown.
 * - [MusicShelf.ARTISTS]: the followed subscriptions with music items.
 */
public fun musicShelves(feed: List<FeedItem>, subscriptions: List<Subscription>, nowMillis: Long): List<MusicShelfContent> {
    val music = feed.filter { it.type == ContentType.MUSIC }.sortedWith(recentFirst(nowMillis))
    val (releases, tracks) = music.partition { it.releaseKind.isRelease }
    return listOf(
        MusicShelfContent(MusicShelf.NEW_RELEASES, releases),
        MusicShelfContent(MusicShelf.NEW_TRACKS, tracks),
        MusicShelfContent(MusicShelf.ARTISTS, artists = followedArtists(music, subscriptions, nowMillis)),
    ).filter { it.items.isNotEmpty() || it.artists.isNotEmpty() }
}

private val ReleaseKind?.isRelease: Boolean get() = this == ReleaseKind.ALBUM || this == ReleaseKind.EP || this == ReleaseKind.SINGLE

private fun followedArtists(music: List<FeedItem>, subscriptions: List<Subscription>, nowMillis: Long): List<MusicArtist> {
    val byArtist = music.groupBy { SubKey(it.source, it.creatorId) }
    return subscriptions.mapNotNull { sub ->
        byArtist[sub.key]?.let { items -> MusicArtist(sub.source, sub.creatorId, sub.name, sub.avatar, items.first().recentAtMillis(nowMillis), items) }
    }.sortedWith(compareByDescending<MusicArtist> { it.newestMillis }.thenBy { it.source }.thenBy { it.creatorId })
}
