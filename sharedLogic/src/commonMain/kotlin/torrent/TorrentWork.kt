package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Section
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.flow.first

/** The source of every torrent the person added: each is a work by its id, and each file that plays an entry of it. */
public const val TORRENT_SOURCE: String = "@torrent"

private const val WHOLE = "files"
private const val SEASON = "s"

private val TorrentEntry.sectionId get() = season?.let { SEASON + it } ?: WHOLE

private val TorrentEntry.type get() = if (kind == TorrentKind.VIDEO) ContentType.VIDEO else ContentType.MUSIC

private val AddedTorrent?.name get() = this?.title.orEmpty()

// why: the link travels as the address of the work and its entries, so it syncs, is backed up and is cleared with them
private val AddedTorrent?.address get() = this?.link.orEmpty()

/** The torrent [id] as a work, with a section for each season; one with no section while the list of its files is not known. */
internal suspend fun AddedTorrents.work(id: String): Series {
    val torrent = torrent(id).first()
    val entries = torrent?.content?.entries.orEmpty()
    return Series(
        id = id,
        // why: one that only the history or the library knows is saved and shown by what they say of it
        title = torrent.name.ifEmpty { keptTitle(id).orEmpty() },
        url = link(id).orEmpty(),
        type = entries.firstOrNull()?.type ?: keptType(id) ?: ContentType.VIDEO,
        sections = entries.groupBy { it.sectionId }.map { (section, files) ->
            // why: a season is named by its number in the app's language; files outside a season are named by the torrent
            val season = files.first().season
            Section(section, if (season == null) torrent.name else "", season, files.size)
        },
    )
}

/** The entries of section [sectionId] of the torrent [id]. */
internal suspend fun AddedTorrents.entries(id: String, sectionId: String): List<Item> {
    val torrent = torrent(id).first()
    return torrent?.content?.entries.orEmpty().filter { it.sectionId == sectionId }.map { entry ->
        Item(
            id = "$id/${entry.file.path}",
            type = entry.type,
            title = entry.title ?: torrent.name,
            url = torrent.address,
            entry = EntryRef(id, torrent.name, sectionId, entry.season, entry.number?.toDouble()),
        )
    }
}

/** The torrent this item is a file of; null for an item of another source. */
public val PlayItem.torrentId: String? get() = itemId.substringBefore('/').takeIf { source == TORRENT_SOURCE }

/** This item without the link of a torrent, which other people never get and never send (docs/watch-together.md). */
internal fun PlayItem.withoutTorrentLink(): PlayItem = if (source == TORRENT_SOURCE) copy(url = "") else this
