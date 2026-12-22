package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType

/**
 * Whether the row `f` of `feed_items` or `history` is a video or live of a series, the family Series: the rule of
 * [io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.isSeriesMedia] in SQL, so a filter or a count by family runs in the query.
 */
internal const val SERIES_ROW: String = "(f.type IN ('VIDEO', 'LIVE') AND (f.episode IS NOT NULL OR f.kind = 'SERIES' OR EXISTS (" +
    "SELECT 1 FROM subscriptions fs WHERE fs.source = f.source AND fs.creatorId = f.creatorId AND fs.kind = 'SERIES')))"

/** [SERIES_ROW] for the row `e` of `inbox_events`, whose follow is its own column pair. */
internal const val SERIES_EVENT: String = "(e.type IN ('VIDEO', 'LIVE') AND (e.episode IS NOT NULL OR e.kind = 'SERIES' OR EXISTS (" +
    "SELECT 1 FROM subscriptions es WHERE es.source = e.subSource AND es.creatorId = e.subCreatorId AND es.kind = 'SERIES')))"

/** A content type a subscription holds items of, with [series] telling the videos and lives of a series from the standalone ones. */
public data class HeldType(val type: ContentType, val series: Boolean)
