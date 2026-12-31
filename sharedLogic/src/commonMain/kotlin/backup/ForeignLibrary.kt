package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.UrlTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkClaim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ImportedWork

/**
 * The address of something in another app. [claim]: what it is here, when the file alone says so (a feed's address, a YouTube channel id);
 * null leaves it to the installed extension that knows the address ([LinkMapper]).
 */
internal data class ForeignLink(val url: String, val claim: LinkClaim? = null) {
    /** Equal for two links that surely name the same thing. */
    val identity: Any get() = claim?.let { SubKey(it.source, it.target.id) } ?: url
}

/** The link of [key], a channel that needs no extension to be told. */
internal fun channelLink(key: SubKey, url: String? = null): ForeignLink = ForeignLink(url ?: key.creatorId, LinkClaim(key.source, null, UrlTarget(UrlKind.CREATOR, key.creatorId)))

/** A channel or series the user followed there. [page]: its address for people, when that is not [link]. */
internal data class ForeignChannel(val link: ForeignLink, val name: String, val avatar: String? = null, val page: String? = link.url)

internal data class ForeignGroup(val name: String, val members: List<ForeignLink>)

internal data class ForeignItem(
    val link: ForeignLink,
    val title: String,
    val type: ContentType = ContentType.VIDEO,
    val creator: ForeignChannel? = null,
    val thumbnail: String? = null,
    val durationSeconds: Long? = null,
)

/** [addedAtMillis] null when the file does not say. */
internal data class ForeignListed(val item: ForeignItem, val addedAtMillis: Long? = null)

/** [builtin]: the list of the app it stands for, whatever its [name]. */
internal data class ForeignPlaylist(val name: String, val items: List<ForeignListed>, val builtin: BuiltinPlaylist? = null)

/** A playlist of someone else that the user kept there: only its [link], since its items stay with its source. */
internal data class ForeignBookmark(val link: ForeignLink, val name: String)

/** [item] was last opened at [atMillis]; null when the file only says in which order, the last opened first. */
internal data class ForeignWatch(val item: ForeignItem, val atMillis: Long?)

/**
 * How far [item] was watched. [finished] null: told by the position and the length. [atMillis] null: the file does not say when, and the
 * time of the item's [ForeignWatch] counts.
 */
internal data class ForeignProgress(val item: ForeignItem, val positionMillis: Long, val durationMillis: Long? = null, val finished: Boolean? = null, val atMillis: Long? = null)

/** A work of the user's lists there. [ref]: what the app calls it, the same in every file; a watched and a read work can share one. [link]: its page there. */
internal class ForeignWork(val ref: String, val work: ImportedWork, val link: String? = null)

/** One thing the user can have imported or left out, of any [ForeignKind]. [targets]: what [link] must name for it to come in. */
internal class ForeignEntry(val link: ForeignLink, val title: String, val targets: Set<UrlKind>)

internal val BOOKMARK_TARGETS: Set<UrlKind> = setOf(UrlKind.PLAYLIST)

/** The kinds that are works of the user's lists, which wait in Library › To link when no saved work is theirs. */
internal val WORK_KINDS: Set<ForeignKind> = setOf(ForeignKind.SERIES, ForeignKind.COMICS)

/**
 * What an [ImportFormat] read from a file, in the app's words and before anything is mapped or written. A repeated subscription counts once,
 * and an item opened several times once, by its last time. [unreadable]: rows of the file with no link to go by.
 */
internal class ForeignLibrary(
    subscriptions: List<ForeignChannel> = emptyList(),
    val groups: List<ForeignGroup> = emptyList(),
    val playlists: List<ForeignPlaylist> = emptyList(),
    history: List<ForeignWatch> = emptyList(),
    progress: List<ForeignProgress> = emptyList(),
    val bookmarks: List<ForeignBookmark> = emptyList(),
    val unreadable: Int = 0,
    /** What is to play next, in that order. */
    val queue: List<ForeignItem> = emptyList(),
    works: List<ForeignWork> = emptyList(),
) {
    private val works: List<ForeignWork> = works.distinctBy { it.work.type.readable to it.ref }

    val subscriptions: List<ForeignChannel> = subscriptions.distinctBy { it.link.identity }
    val history: List<ForeignWatch> = history.sortedByDescending { it.atMillis ?: Long.MIN_VALUE }.distinctBy { it.item.link.identity }
    val progress: List<ForeignProgress> = progress.sortedByDescending { it.atMillis ?: Long.MIN_VALUE }.distinctBy { it.item.link.identity }

    private fun items(kind: ForeignKind): List<ForeignItem> = when (kind) {
        ForeignKind.SUBSCRIPTIONS -> emptyList()
        ForeignKind.PLAYLISTS -> playlists.flatMap { list -> list.items.map { it.item } }
        ForeignKind.HISTORY -> history.map { it.item }
        ForeignKind.PROGRESS -> progress.map { it.item }
        ForeignKind.QUEUE -> queue
        ForeignKind.SERIES, ForeignKind.COMICS -> emptyList()
    }

    fun works(kind: ForeignKind): List<ForeignWork> = when (kind) {
        ForeignKind.SERIES -> works.filter { !it.work.type.readable }
        ForeignKind.COMICS -> works.filter { it.work.type.readable }
        else -> emptyList()
    }

    fun entries(kind: ForeignKind): List<ForeignEntry> = when (kind) {
        ForeignKind.SUBSCRIPTIONS -> subscriptions.map { ForeignEntry(it.link, it.name, kind.targets) }
        in WORK_KINDS -> works(kind).map { ForeignEntry(ForeignLink(it.link ?: it.ref), it.work.title, kind.targets) }
        else -> items(kind).map { ForeignEntry(it.link, it.title, kind.targets) } + if (kind == ForeignKind.PLAYLISTS) bookmarks.map { ForeignEntry(it.link, it.name, BOOKMARK_TARGETS) } else emptyList()
    }

    /** Every link that importing [kinds] uses: of the entries, of the members of groups and of the channels of items. A work has none: it goes by its ids. */
    fun links(kinds: Set<ForeignKind>): List<ForeignLink> = (kinds - WORK_KINDS).flatMap { kind ->
        entries(kind).map { it.link } + items(kind).mapNotNull { it.creator?.link } + if (kind == ForeignKind.SUBSCRIPTIONS) groups.flatMap { it.members } else emptyList()
    }
}
