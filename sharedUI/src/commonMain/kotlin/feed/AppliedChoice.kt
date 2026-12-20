package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency

/** One advanced filter choice that narrows the Feed now: the filter button's count, the panel and the removable chips all read this list. */
internal sealed interface AppliedChoice {
    data class Source(val source: String) : AppliedChoice
    data class Type(val type: ContentType, val excluded: Boolean) : AppliedChoice
    data class Frequency(val frequency: UploadFrequency, val excluded: Boolean) : AppliedChoice
    data object HideWatched : AppliedChoice
}

/**
 * The advanced choices that narrow the Feed now, in panel order: sources, types, frequencies, then Hide finished.
 * Picks the effective kind no longer offers are dormant and not listed; group, category, subscription, search query and channel picks never appear.
 */
internal fun appliedChoices(
    selection: FeedFilter,
    effective: FeedKind,
    offeredSources: List<String>,
    frequencies: List<UploadFrequency>,
    hideWatched: Boolean,
): List<AppliedChoice> = buildList {
    // why: one offered source leaves nothing to pick between, so a saved pick on it does not narrow the Feed
    if (offeredSources.size > 1) {
        offeredSources.filter { it in selection.sources }.forEach { add(AppliedChoice.Source(it)) }
    }
    // why: a type feed implies its own types, so user type picks are dormant there
    if (effective.types.isEmpty()) {
        ContentType.entries.forEach { type ->
            val excluded = type in selection.excludedTypes
            if (excluded || type in selection.types) add(AppliedChoice.Type(type, excluded))
        }
    }
    UploadFrequency.entries.forEach { frequency ->
        if (frequency in frequencies) {
            val excluded = frequency in selection.excludedFrequencies
            if (excluded || frequency in selection.frequencies) add(AppliedChoice.Frequency(frequency, excluded))
        }
    }
    if (hideWatched) add(AppliedChoice.HideWatched)
}
