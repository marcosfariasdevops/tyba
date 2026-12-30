package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.protobuf.ProtoNumber

/** Mihon's `Backup` message: only the fields the import needs. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MBackup(
    @ProtoNumber(1) val manga: List<MManga> = emptyList(),
    @ProtoNumber(2) val categories: List<MCategory> = emptyList(),
    @ProtoNumber(100) val brokenSources: List<MSource> = emptyList(),
    @ProtoNumber(101) val sources: List<MSource> = emptyList(),
    @ProtoNumber(106) val repos: List<MRepo> = emptyList(),
)

/** Mihon's `BackupManga` message. [categories] holds the `order` of each category the manga is in. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MManga(
    @ProtoNumber(1) val source: Long = 0,
    @ProtoNumber(2) val url: String = "",
    @ProtoNumber(3) val title: String = "",
    @ProtoNumber(9) val thumbnailUrl: String? = null,
    @ProtoNumber(13) val dateAdded: Long = 0,
    @ProtoNumber(16) val chapters: List<MChapter> = emptyList(),
    @ProtoNumber(17) val categories: List<Long> = emptyList(),
    @ProtoNumber(18) val tracking: List<MTracking> = emptyList(),
    // why: Mihon leaves the field out when it is true
    @ProtoNumber(100) val favorite: Boolean = true,
)

/** Mihon's `BackupChapter` message. [lastPageRead] is 0-based; a negative [chapterNumber] means unknown. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MChapter(
    @ProtoNumber(1) val url: String = "",
    @ProtoNumber(2) val name: String = "",
    @ProtoNumber(4) val read: Boolean = false,
    @ProtoNumber(6) val lastPageRead: Long = 0,
    @ProtoNumber(9) val chapterNumber: Float = 0f,
)

/** Mihon's `BackupCategory` message. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MCategory(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val order: Long = 0,
)

/** Mihon's `BackupTracking` message. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MTracking(
    @ProtoNumber(1) val syncId: Int = 0,
    @ProtoNumber(2) val libraryId: Long = 0,
    @ProtoNumber(3) val mediaIdInt: Int = 0,
    @ProtoNumber(4) val trackingUrl: String = "",
    @ProtoNumber(5) val title: String = "",
    @ProtoNumber(6) val lastChapterRead: Float = 0f,
    @ProtoNumber(7) val totalChapters: Int = 0,
    @ProtoNumber(8) val score: Float = 0f,
    @ProtoNumber(9) val status: Int = 0,
    @ProtoNumber(10) val startedReadingDate: Long = 0,
    @ProtoNumber(11) val finishedReadingDate: Long = 0,
    @ProtoNumber(100) val mediaId: Long = 0,
) {
    val remoteId: String? get() = mediaId.takeIf { it > 0 }?.toString() ?: mediaIdInt.takeIf { it > 0 }?.toString()
}

/** Mihon's `BackupSource` message. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MSource(
    @ProtoNumber(1) val name: String = "",
    @ProtoNumber(2) val sourceId: Long = 0,
)

/** Mihon's `BackupExtensionRepos` message. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
internal class MRepo(
    @ProtoNumber(1) val baseUrl: String = "",
    @ProtoNumber(2) val name: String = "",
)

/** The normal form of a chapter link: path and query only, with a leading slash and no trailing one. */
internal fun chapterPath(url: String): String {
    if (url.isBlank()) return ""
    val s = url.trim().substringBefore('#')
    val noHost = if ("://" in s) s.substringAfter("://").let { r -> r.substring(r.indexOfFirst { it == '/' || it == '?' }.takeIf { it >= 0 } ?: r.length) } else s
    val path = noHost.substringBefore('?').let { if (it.startsWith("/")) it else "/$it" }.let { if (it.length > 1) it.trimEnd('/').ifEmpty { "/" } else it }
    val query = if ('?' in noHost) "?" + noHost.substringAfter('?') else ""
    return path + query
}
