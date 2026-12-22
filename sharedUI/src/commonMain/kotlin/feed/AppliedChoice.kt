package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency

/** One active filter choice that narrows the Feed now: the filter button's count, the panel and the removable chips all read this list. */
internal sealed interface AppliedChoice {
    data class Group(val id: Long, val excluded: Boolean) : AppliedChoice
    data class Source(val source: String) : AppliedChoice
    data class Category(val category: String, val excluded: Boolean) : AppliedChoice
    data class Type(val type: ContentType, val excluded: Boolean) : AppliedChoice

    /** The videos and lives of a series, listed with the media types. */
    data class Series(val excluded: Boolean) : AppliedChoice
    data class Frequency(val frequency: UploadFrequency, val excluded: Boolean) : AppliedChoice

    /** The highlight that opened the Inbox: a whole [kind], or its one [work]. */
    data class Highlight(val kind: HighlightKind, val work: SubKey? = null) : AppliedChoice

    data class Channel(val key: String) : AppliedChoice
    data object HideWatched : AppliedChoice

    /** Whether this choice narrows the Inbox too (docs/ui.md): the others belong to Recent's list alone. */
    val inInbox: Boolean get() = this is Group || this is Source || this is Type || this is Series
}

/**
 * The active choices that narrow the Feed now, in panel order: groups included and excluded, sources, categories, media types,
 * frequencies, channel, then Hide finished. Picks the effective type feed no longer offers are dormant and not listed.
 * A single quick media family pick is represented by the media chip and not repeated here; a custom multi-family selection is listed.
 */
internal fun appliedChoices(
    selection: FeedFilter,
    effective: FeedKind,
    offeredSources: List<String>,
    frequencies: List<UploadFrequency>,
    hideWatched: Boolean,
    channel: String? = null,
): List<AppliedChoice> = buildList {
    val groups = (listOfNotNull(selection.groupId) + selection.excludedGroups).distinct()
    groups.forEach { id -> add(AppliedChoice.Group(id, excluded = id in selection.excludedGroups)) }
    // why: one offered source leaves nothing to pick between, so a saved pick on it does not narrow the Feed
    if (offeredSources.size > 1) {
        offeredSources.filter { it in selection.sources }.forEach { add(AppliedChoice.Source(it)) }
    }
    val categories = (selection.categories + selection.excludedCategories).distinct().sorted()
    categories.forEach { category -> add(AppliedChoice.Category(category, excluded = category in selection.excludedCategories)) }
    // why: a type feed implies its own types, so user type picks are dormant there; a single quick family pick is shown on its chip
    val singleFamily = mediaChip(selection) is MediaChipState.Single
    if (!effective.isFamily && !singleFamily) {
        ContentType.entries.forEach { type ->
            val excluded = type in selection.excludedTypes
            if (excluded || type in selection.types) add(AppliedChoice.Type(type, excluded))
        }
        if (selection.series || selection.excludedSeries) add(AppliedChoice.Series(selection.excludedSeries))
    }
    UploadFrequency.entries.forEach { frequency ->
        if (frequency in frequencies) {
            val excluded = frequency in selection.excludedFrequencies
            if (excluded || frequency in selection.frequencies) add(AppliedChoice.Frequency(frequency, excluded))
        }
    }
    channel?.let { add(AppliedChoice.Channel(it)) }
    if (hideWatched) add(AppliedChoice.HideWatched)
}
