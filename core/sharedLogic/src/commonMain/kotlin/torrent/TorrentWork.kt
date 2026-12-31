package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem

/** The source of every torrent the person added: each is a work by its id, and each file that plays an entry of it. */
public const val TORRENT_SOURCE: String = "@torrent"

/** The torrent this item is a file of; null for an item of another source. */
public val PlayItem.torrentId: String? get() = itemId.substringBefore('/').takeIf { source == TORRENT_SOURCE }

/** This item without the link of a torrent, which other people never get and never send (docs/watch-together.md). */
internal fun PlayItem.withoutTorrentLink(): PlayItem = if (source == TORRENT_SOURCE) copy(url = "") else this
