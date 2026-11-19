package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.download.LocalMedia
import io.gitlab.marcosfariasdev.tyba.core.download.localMedia
import io.gitlab.marcosfariasdev.tyba.core.extension.openRuntime
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.core.library.resumePart
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams

/** What an item plays. [streams] subtitles are not prepared yet. */
public data class ResolvedMedia(val detail: Detail?, val streams: Streams, val partIndex: Int?, val local: LocalMedia?)

/**
 * The finished download when there is one (not [forDownload]), else the RSS enclosure, else the extension:
 * detail ([reuse] when given) and the streams of part [part] (else the resumed part, else the first) for a parts item.
 * [forDownload]: skips local media and parts and asks for the item's own streams, as the downloader always did.
 */
public suspend fun Library.resolveMedia(item: PlayItem, part: Int? = null, reuse: Detail? = null, forDownload: Boolean = false): ResolvedMedia {
    val local = if (forDownload) null else localMedia(item.source, item.itemId)
    if (local != null) return ResolvedMedia(local.detail, Streams(listOf(Stream(local.path, StreamKind.PROGRESSIVE)), local.subtitles), null, local)
    if (item.source == RSS_SOURCE) return ResolvedMedia(null, podcastStreams(item), null, null)
    val rt = openRuntime(item.source, item.sourceId) ?: throw IllegalStateException("No extension for ${item.source}")
    return rt.use {
        val d = reuse ?: runCatching { it.detail(item.itemId) }.getOrNull()
        val parts = d?.parts.orEmpty()
        if (forDownload || parts.isEmpty()) ResolvedMedia(d, it.streams(item.itemId), null, null)
        else {
            val i = part ?: parts.map { p -> p.id }.let { ids -> resumePart(item, ids)?.let(ids::indexOf) } ?: 0
            ResolvedMedia(d, it.streams(parts[i].id), i, null)
        }
    }
}
