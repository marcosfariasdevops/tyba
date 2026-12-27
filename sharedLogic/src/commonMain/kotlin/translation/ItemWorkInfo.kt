package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemRow

/** What history keeps of this item. */
public fun ItemRow.workInfo(): WorkInfo = WorkInfo(type, thumbnail, url, contentRating, entry, creatorId, creatorName)

/** What history keeps of the series this item is an entry of, by whoever made the entry; the series' own cover and address are not known here. */
public fun ItemRow.seriesInfo(poster: String? = null): WorkInfo = WorkInfo(type, poster, rating = contentRating, creatorId = creatorId, creatorName = creatorName)
