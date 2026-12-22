package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey

/**
 * What a screen narrows the Inbox to. It picks entries, not whole groups: a group lists and counts only the entries that pass, and an
 * acknowledgement under the filter leaves the others pending. The badge's count never takes one.
 */
public data class InboxFilter(
    /** Only these content types, the videos and lives of a series aside ([series]); empty without [series] keeps every type. */
    val types: Set<ContentType> = emptySet(),
    /** Content types to leave out, the videos and lives of a series aside; an exclusion wins over an included type. */
    val excludedTypes: Set<ContentType> = emptySet(),
    /** Only the entries of follows on these sources; empty keeps every source. */
    val sources: Set<String> = emptySet(),
    /** Only the entries of these follows; null keeps every follow, and an empty set none. */
    val follows: Set<SubKey>? = null,
    /** Follows whose entries are left out; an exclusion wins over an included follow. */
    val excludedFollows: Set<SubKey> = emptySet(),
    /** Whether to keep the videos and lives of a series, a media pick beside [types]. */
    val series: Boolean = false,
    /** Whether to leave the videos and lives of a series out; an exclusion wins over [series]. */
    val excludedSeries: Boolean = false,
) {
    // why: the same rule as FEED_WHERE's, so the Inbox and Recent agree on what a media pick keeps
    internal fun accepts(follow: SubKey, type: ContentType, videoSeries: Boolean): Boolean = ((types.isEmpty() && !series) || (if (videoSeries) series else type in types)) &&
        !(if (videoSeries) excludedSeries else type in excludedTypes) &&
        (sources.isEmpty() || follow.source in sources) &&
        (follows == null || follow in follows) &&
        follow !in excludedFollows
}
