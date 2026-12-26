package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxCopyRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxGroupRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.frequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions

/**
 * What a screen narrows the Inbox to. It picks entries, not whole groups: a group lists and counts only the entries that pass, and an
 * acknowledgement under the filter leaves the others pending. The badge's count never takes one. [FeedFilter.inInbox] makes one of the Feed's picks.
 */
public data class InboxFilter(
    /** Only these content types, the videos and lives of a series aside ([series]); empty without [series] keeps every type. */
    val types: Set<ContentType> = emptySet(),
    /** Content types to leave out, the videos and lives of a series aside; an exclusion wins over an included type. */
    val excludedTypes: Set<ContentType> = emptySet(),
    /** Only the entries of follows on these sources; empty keeps every source. */
    val sources: Set<String> = emptySet(),
    /** Sources whose follows' entries are left out; an exclusion wins over an included source. */
    val excludedSources: Set<String> = emptySet(),
    /** Only the entries of these follows; null keeps every follow, and an empty set none. */
    val follows: Set<SubKey>? = null,
    /** Follows whose entries are left out; an exclusion wins over an included follow. */
    val excludedFollows: Set<SubKey> = emptySet(),
    /** Whether to keep the videos and lives of a series, a media pick beside [types]. */
    val series: Boolean = false,
    /** Whether to leave the videos and lives of a series out; an exclusion wins over [series]. */
    val excludedSeries: Boolean = false,
    /** The content types of the picked group, beside the media picks; empty keeps every type. */
    val groupTypes: Set<ContentType> = emptySet(),
    /** Follows whose entries of these types are left out: the members of an excluded group that holds only some types. */
    val excludedFollowTypes: Map<SubKey, Set<ContentType>> = emptyMap(),
    /** Only the entries whose item has one of these categories; empty keeps every entry, one without a known category too. */
    val categories: Set<String> = emptySet(),
    /** Item categories to leave out; an exclusion wins over an included category. */
    val excludedCategories: Set<String> = emptySet(),
    /** A [TextSearch] over the title, the channel and the series; blank keeps every entry. */
    val text: String = "",
) {
    private val search: TextSearch by lazy { TextSearch(text) }

    /** Whether this can leave an entry out. */
    internal val narrows: Boolean get() = copy(text = text.trim()) != InboxFilter()

    // why: the same rules as the picks of FeedDao, so the Inbox and Recent agree on what a pick keeps
    internal fun accepts(copy: InboxCopyRow): Boolean = acceptsMedia(copy.part.type, copy.part.videoSeries) &&
        acceptsFollow(SubKey(copy.part.subSource, copy.part.subCreatorId), copy.part.type) &&
        (categories.isEmpty() || copy.category in categories) &&
        copy.category !in excludedCategories &&
        finds(copy.part)

    private fun acceptsMedia(type: ContentType, videoSeries: Boolean): Boolean = ((types.isEmpty() && !series) || (if (videoSeries) series else type in types)) &&
        !(if (videoSeries) excludedSeries else type in excludedTypes) &&
        (groupTypes.isEmpty() || type in groupTypes)

    private fun acceptsFollow(follow: SubKey, type: ContentType): Boolean = (sources.isEmpty() || follow.source in sources) &&
        follow.source !in excludedSources &&
        (follows == null || follow in follows) &&
        follow !in excludedFollows &&
        type !in excludedFollowTypes[follow].orEmpty()

    // why: the title of a group is its series' or its channel's
    private fun finds(part: InboxGroupRow): Boolean = search.matches(part.entryTitle, part.entryCreator, part.title)
}

/**
 * These picks of the Feed as the Inbox's: the group, the channel, the frequencies and, by channel ([mode]), the categories become the follows of
 * [grouped] they keep and leave out, so an intersection that holds none lists nothing. [text] is what the Inbox is searched for. The window of
 * Recent and [FeedFilter.hideFinished] are not the Inbox's: it holds what is pending, however old.
 */
public fun FeedFilter.inInbox(grouped: GroupedSubscriptions, mode: CategoryMode, text: String = ""): InboxFilter {
    val group = groupId?.let { id -> grouped.groups.firstOrNull { it.id == id } }
    val byChannel = mode == CategoryMode.CHANNEL
    val kept = listOfNotNull(
        channel?.let { setOf(it) },
        // why: a group of all channels on every source also holds a follow whose subscription is gone, as it does in Recent
        group?.takeUnless { it.allChannels && it.sources.isEmpty() }?.let { g -> grouped.membersOf(g.id).mapTo(HashSet()) { it.key } },
        grouped.followsWith(frequencies) { it.frequency() }.takeIf { frequencies.isNotEmpty() },
        grouped.followsWith(categories) { it.category }.takeIf { byChannel && categories.isNotEmpty() },
    )
    val (whole, typed) = grouped.groups.filter { it.id in excludedGroups }.partition { it.types.isEmpty() }
    return InboxFilter(
        types = types,
        excludedTypes = excludedTypes,
        sources = sources,
        excludedSources = excludedSources,
        follows = kept.reduceOrNull { a, b -> a intersect b },
        excludedFollows = whole.flatMapTo(HashSet()) { g -> grouped.membersOf(g.id).map { it.key } } +
            grouped.followsWith(excludedFrequencies) { it.frequency() } +
            (if (byChannel) grouped.followsWith(excludedCategories) { it.category } else emptySet()),
        series = series,
        excludedSeries = excludedSeries,
        groupTypes = group?.types.orEmpty(),
        excludedFollowTypes = typed.flatMap { g -> grouped.membersOf(g.id).map { it.key to g.types } }
            .groupBy({ it.first }, { it.second }).mapValues { (_, types) -> types.flatten().toSet() },
        categories = if (byChannel) emptySet() else categories,
        excludedCategories = if (byChannel) emptySet() else excludedCategories,
        text = text,
    )
}

/** The follows whose [value] is one of [picked]. */
private fun <T> GroupedSubscriptions.followsWith(picked: Set<T>, value: (Subscription) -> T?): Set<SubKey> = if (picked.isEmpty()) {
    emptySet()
} else {
    subscriptions.filter { value(it) in picked }.mapTo(HashSet()) { it.key }
}
