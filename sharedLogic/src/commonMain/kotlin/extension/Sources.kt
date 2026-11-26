package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension

/**
 * One Browse entry: a whole extension (sourceId null) or one of its declared sources. [name] is English; the UI translates it with the extension's strings. [icon]: the source's data URI, else the manifest's.
 * [adult]: the source is flagged nsfw (API 1.28.0), so the UI lists it only when the age rating allows it ([adultSourcesShown]).
 * [types]: the content types the source declares (API 1.31.0); empty when it does not say.
 */
public data class BrowseSource(val extensionId: String, val sourceId: String?, val name: String, val icon: String?, val capabilities: Set<Capability>, val adult: Boolean = false, val types: Set<ContentType> = emptySet()) {
    val key: String get() = sourceKey(extensionId, sourceId)
}

public fun sourceKey(extensionId: String, sourceId: String?): String = if (sourceId == null) extensionId else "$extensionId#$sourceId"

/** Inverse of [sourceKey]; no '#' means a whole extension. */
public fun parseSourceKey(key: String): Pair<String, String?> =
    key.substringBefore('#') to key.substringAfter('#', "").ifEmpty { null }

/** One entry per declared source (manifest order), or one for the whole extension without `sources`. Empty when the manifest does not parse. Never throws. */
public fun InstalledExtension.browseSources(): List<BrowseSource> {
    val m = runCatching { parsedManifest() }.getOrNull() ?: return emptyList()
    if (m.sources.isEmpty()) return listOf(BrowseSource(id, null, name, m.icon, m.capabilities, m.nsfw, m.types.toSet()))
    return m.sources.map { s ->
        BrowseSource(id, s.id, s.name, s.icon.takeIf { pngDataUriBytes(it) != null } ?: m.icon, m.capabilitiesOf(s.id), m.isAdult(s.id), (s.types ?: m.types).toSet())
    }
}
