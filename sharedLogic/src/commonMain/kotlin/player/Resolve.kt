package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.sha1Of
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.LocalMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.localAudiobookMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.localMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TRANSCRIPTS_DIR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TranscriptCue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.podcastExtras
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pullProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.resumePart
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What an item plays. [streams] subtitles are not prepared yet. */
public data class ResolvedMedia(val detail: Detail?, val streams: Streams, val partIndex: Int?, val local: LocalMedia?, val transcript: List<TranscriptCue> = emptyList())

/**
 * The finished download when there is one (not [forDownload]; a downloaded audiobook plays its chapter's file), else the RSS enclosure, else the extension:
 * detail ([reuse] when given) and the streams of part [part] (else the resumed part, else the first) for a parts item.
 * [forDownload]: skips local media and parts and asks for the item's own streams, as the downloader always did.
 */
public suspend fun Library.resolveMedia(item: PlayItem, part: Int? = null, reuse: Detail? = null, forDownload: Boolean = false): ResolvedMedia {
    if (!forDownload) localAudiobookMedia(item, part)?.let { return it }
    val local = if (forDownload) null else localMedia(item.source, item.itemId)
    if (local != null) return ResolvedMedia(local.detail, Streams(listOf(Stream(local.path, StreamKind.PROGRESSIVE)), local.subtitles), null, local)
    if (item.source == RSS_SOURCE) return podcastMedia(item)
    // why: only extension output is gated; finished downloads and transcripts are the app's own files and come from the branches above
    return callSource(item.source, item.sourceId) {
        val d = reuse ?: runCatching { it.detail(item.itemId) }.getOrNull()
        val parts = d?.parts.orEmpty()
        if (forDownload || parts.isEmpty()) {
            ResolvedMedia(d, it.streams(item.itemId).fromExtension(), null, null)
        } else {
            // why: docs/library.md, an audiobook opened without a chapter picked resumes from the source's place when that is newer than this device's
            if (part == null) pullProgress(it, item, parts)
            val i = part ?: parts.map { p -> p.id }.let { ids -> resumePart(item, ids)?.let(ids::indexOf) } ?: 0
            ResolvedMedia(d, it.streams(parts[i].id).fromExtension(), i, null)
        }
    }
}

private val WEB_URL = Regex("^(?i)https?://[^/?#\\s]+")

/** Whether [url] is an http(s) address with a host: the only kind an extension, a peer or a backup may hand to a player or the system. */
public fun isWebUrl(url: String): Boolean = WEB_URL.containsMatchIn(url)

/** What an extension may hand the players (ADR 0004): only web addresses. A stream that is not one throws [ExtensionRejected]; a subtitle that is not one is dropped and a translate URL that is not one is cleared. */
internal fun Streams.fromExtension(): Streams {
    if (streams.any { !isWebUrl(it.url) }) throw ExtensionRejected("The source returned a stream that is not a web address")
    return copy(subtitles = subtitles.filter { isWebUrl(it.url) }.map { s -> if (s.translateUrl?.let { isWebUrl(it) } == false) s.copy(translateUrl = null) else s })
}

private const val EXTRAS_TIMEOUT_MILLIS = 8_000L

/** The enclosure, with the feed's chapters as a Detail and its timed transcript as a subtitle track and as cues; a slow or failing fetch leaves them out. */
private suspend fun Library.podcastMedia(item: PlayItem): ResolvedMedia {
    val extras = withTimeoutOrNull(EXTRAS_TIMEOUT_MILLIS) { podcastExtras(item.source, item.itemId) }
    val base = podcastStreams(item)
    val vtt = extras?.transcriptVtt
    val track = vtt?.let {
        val f = withContext(ioDispatcher) {
            val fs = systemFileSystem()
            val dir = cacheDir / TRANSCRIPTS_DIR
            fs.createDirectories(dir)
            val name = sha1Of(item.itemId.encodeToByteArray()).toHexString()
            (dir / "$name.vtt").also { f -> fs.write(f) { writeUtf8(it) } }
        }
        Subtitle(f.toString(), "und", "Transcript", format = "vtt")
    }
    val detail = extras?.chapters?.takeIf { it.isNotEmpty() }?.let { Detail(Item(item.itemId, item.type, item.title, item.url), chapters = it) }
    return ResolvedMedia(detail, if (track == null) base else base.copy(subtitles = base.subtitles + track), null, null, extras?.cues.orEmpty())
}
