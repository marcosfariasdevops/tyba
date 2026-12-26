package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.LocalMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isBuiltInSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.TranscriptCue
import kotlinx.coroutines.Deferred

/**
 * What an item plays. [streams] subtitles are not prepared yet. Who asked for it closes [arriving], which is null unless the file is still arriving, and
 * cancels [later], which is null unless the source's detail is still to come: this one is then playable without it, and [later] gives the detail, or null when the source has none.
 */
public data class ResolvedMedia(
    val detail: Detail?,
    val streams: Streams,
    val partIndex: Int?,
    val local: LocalMedia?,
    val transcript: List<TranscriptCue> = emptyList(),
    val arriving: ArrivingMedia? = null,
    val later: Deferred<Detail?>? = null,
)

private val WEB_URL = Regex("^(?i)https?://[^/?#\\s]+")

/** Whether [url] is an http(s) address with a host: the only kind an extension, a peer or a backup may hand to a player or the system. */
public fun isWebUrl(url: String): Boolean = WEB_URL.containsMatchIn(url)

/** What [source] hands the players: a built-in source is the app's own code, so what it gives stands, an address on this device too; anything else goes through [fromExtension]. */
internal fun Streams.fromSource(source: String): Streams = if (isBuiltInSource(source)) this else fromExtension()

/** What an extension may hand the players (ADR 0004): only web addresses. A stream that is not one throws [ExtensionRejected]; a subtitle that is not one is dropped and a translate URL that is not one is cleared. */
internal fun Streams.fromExtension(): Streams {
    if (streams.any { !isWebUrl(it.url) }) throw ExtensionRejected("The source returned a stream that is not a web address")
    return copy(subtitles = subtitles.filter { isWebUrl(it.url) }.map { s -> if (s.translateUrl?.let { isWebUrl(it) } == false) s.copy(translateUrl = null) else s })
}
