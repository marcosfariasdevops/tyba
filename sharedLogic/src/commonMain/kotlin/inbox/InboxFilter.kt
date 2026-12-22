package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey

/**
 * What a screen narrows the Inbox to. It picks entries, not whole groups: a group lists and counts only the entries that pass, and an
 * acknowledgement under the filter leaves the others pending. The badge's count never takes one.
 */
public data class InboxFilter(
    /** Only these content types; empty keeps every type. */
    val types: Set<ContentType> = emptySet(),
    /** Content types to leave out; an exclusion wins over an included type. */
    val excludedTypes: Set<ContentType> = emptySet(),
    /** Only the entries of follows on these sources; empty keeps every source. */
    val sources: Set<String> = emptySet(),
    /** Only the entries of these follows; null keeps every follow, and an empty set none. */
    val follows: Set<SubKey>? = null,
    /** Follows whose entries are left out; an exclusion wins over an included follow. */
    val excludedFollows: Set<SubKey> = emptySet(),
) {
    internal fun accepts(follow: SubKey, type: ContentType): Boolean = (types.isEmpty() || type in types) &&
        type !in excludedTypes &&
        (sources.isEmpty() || follow.source in sources) &&
        (follows == null || follow in follows) &&
        follow !in excludedFollows
}
