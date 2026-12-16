package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref

/**
 * What the Feed shows: everything ([AUTOMATIC]), the dynamic feed of #746 ([DYNAMIC]), or one media family ([VIDEOS] for videos and lives,
 * [COMICS], [MUSIC]). The other types (podcasts, books, audiobooks) have no family of their own and stay in every feed.
 */
public enum class FeedKind {
    AUTOMATIC,
    DYNAMIC,
    VIDEOS,
    COMICS,
    MUSIC,
    ;

    /** The content types this kind keeps; empty means every type, the way an empty `FeedFilter.types` does. */
    public val types: Set<ContentType>
        get() = when (this) {
            AUTOMATIC, DYNAMIC -> emptySet()
            VIDEOS -> setOf(ContentType.VIDEO, ContentType.LIVE)
            COMICS -> setOf(ContentType.COMIC)
            MUSIC -> setOf(ContentType.MUSIC)
        }
}

/** The family [this] belongs to; null for podcasts, books and audiobooks, which share one "other" family. */
public fun ContentType.feedKind(): FeedKind? = when (this) {
    ContentType.VIDEO, ContentType.LIVE -> FeedKind.VIDEOS
    ContentType.COMIC -> FeedKind.COMICS
    ContentType.MUSIC -> FeedKind.MUSIC
    ContentType.PODCAST, ContentType.BOOK, ContentType.AUDIOBOOK -> null
}

/**
 * The kinds the switcher offers for [followed]: Automatic and Dynamic, then each media family the feed holds, in a fixed order.
 * Nothing is offered while the feed holds fewer than two families, so the switcher hides with one type or with none.
 */
public fun offeredKinds(followed: Set<ContentType>): List<FeedKind> {
    val families = followed.map { it.feedKind() }.toSet()
    if (families.size < 2) return emptyList()
    return FeedKind.entries.filter { kind ->
        when (kind) {
            FeedKind.AUTOMATIC, FeedKind.DYNAMIC -> true
            else -> kind in families
        }
    }
}

/** The Feed's kind on this device; its own pick, independent of the type filter, Automatic by default. */
public val FeedKindPref: Pref<FeedKind> = enumPref("device.feed.kind", PrefScope.DEVICE, FeedKind.AUTOMATIC)
