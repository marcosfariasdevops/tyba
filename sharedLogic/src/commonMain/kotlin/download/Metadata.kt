package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DownloadEntry
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

public fun downloadKey(source: String, itemId: String): String = "$source/$itemId"
public val DownloadEntry.key: String get() = downloadKey(source, itemId)

public fun encodeDetail(d: Detail?): String? = d?.let { json.encodeToString(Detail.serializer(), it) }
public fun decodeDetail(s: String?): Detail? = s?.let { runCatching { json.decodeFromString(Detail.serializer(), it) }.getOrNull() }
public fun encodeSubtitles(l: List<Subtitle>): String? = if (l.isEmpty()) null else json.encodeToString(ListSerializer(Subtitle.serializer()), l)
public fun decodeSubtitles(s: String?): List<Subtitle> =
    s?.let { runCatching { json.decodeFromString(ListSerializer(Subtitle.serializer()), it) }.getOrNull() }.orEmpty()
