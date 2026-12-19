package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LOCAL_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE

/** The extension id that owns [source] (`extensionId` or `extensionId#sourceId`), or null for blank, on-device and RSS sources. */
public fun extensionIdOfSource(source: String?): String? {
    val raw = source?.trim().orEmpty()
    if (raw.isEmpty() || raw == LOCAL_SOURCE || raw == RSS_SOURCE) return null
    return parseSourceKey(raw).first.takeIf { it.isNotBlank() }
}

/**
 * [headers] plus the missing allowlisted WebView session `Cookie` and `User-Agent` for [source]'s requests to [urls]. Explicit values win
 * case-insensitively; non-extension sources, uninstalled extensions and disallowed URLs get no session values.
 */
public suspend fun ExtensionRepository.mergeWebViewSessionHeaders(
    source: String?,
    headers: Map<String, String>,
    urls: Collection<String>,
): Map<String, String> {
    val extensionId = extensionIdOfSource(source) ?: return headers
    val added = webViewSessionHeaders(extensionId, urls, headers.keys)
    return if (added.isEmpty()) headers else headers + added
}

/** [streams] with `playerHeaders` merged for [source]'s stream, subtitle and translate URLs; explicit headers win. */
internal suspend fun ExtensionRepository.streamsWithWebViewSessionHeaders(source: String?, streams: Streams): Streams {
    val urls = buildList {
        streams.streams.forEach { add(it.url) }
        streams.subtitles.forEach {
            add(it.url)
            it.translateUrl?.let(::add)
        }
    }
    val merged = mergeWebViewSessionHeaders(source, streams.playerHeaders, urls)
    return if (merged == streams.playerHeaders) streams else streams.copy(playerHeaders = merged)
}
