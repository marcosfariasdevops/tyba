package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceKey

public data class SourcedItem(val source: String, val item: Item, val sourceId: String? = null) {
    val key: String get() = sourceKey(source, sourceId)
}

public fun Item.toPlayItem(source: String, sourceId: String? = null): PlayItem = PlayItem(
    source, id, type, title, url, creator?.id, creator?.name, thumbnail, durationSeconds, membersOnly = membersOnly,
    sourceId = sourceId, entry = entry, kind = kind, stats = stats, unavailable = unavailable, thumbnails = thumbnails, creators = creators, thumbnailVariants = thumbnailVariants, contentRating = contentRating,
)
