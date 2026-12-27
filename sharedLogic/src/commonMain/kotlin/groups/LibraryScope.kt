package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency

/** What a library scope bar offers: the user groups in their order and the [categoryMode]'s categories, most used first. */
public data class ScopeChoices(
    val groups: List<Group> = emptyList(),
    val categoryMode: CategoryMode = CategoryMode.OFF,
    val categories: List<String> = emptyList(),
)

/** Where a filter tag stands: left out of the filter (off), kept, or excluded; an exclusion wins when a tag is in both sets. */
public enum class TagState { OFF, INCLUDED, EXCLUDED }

/** A tag the Feed and the Subscriptions scope offer as a filter chip. */
public sealed interface ScopeTag {
    public data class Group(val id: Long) : ScopeTag
    public data class Source(val id: String) : ScopeTag
    public data class Category(val name: String) : ScopeTag
    public data class Type(val type: ContentType) : ScopeTag

    /** The videos and lives of a series ([FeedFilter.series]). */
    public data object Series : ScopeTag
    public data class Frequency(val frequency: UploadFrequency) : ScopeTag
}

/**
 * A library scope: the [selection] that narrows the Feed or the Subscriptions list, with every pick the [ScopeChoices]
 * no longer offer already dropped, and the chips to show. [withTag] returns the next selection.
 */
public class LibraryScope internal constructor(public val selection: FeedFilter, private val choices: ScopeChoices?) {
    /** Null until the choices have loaded. */
    public val groups: List<Group>? get() = choices?.groups
    public val categories: List<String> get() = choices?.categories.orEmpty()
    public val group: Group? get() = groups?.firstOrNull { it.id == selection.groupId }

    /** Where [tag] stands for this scope: excluded when in its excluded set, included when picked, else off. */
    public fun tagState(tag: ScopeTag): TagState = when (tag) {
        is ScopeTag.Group -> when {
            tag.id in selection.excludedGroups -> TagState.EXCLUDED
            tag.id == selection.groupId -> TagState.INCLUDED
            else -> TagState.OFF
        }

        is ScopeTag.Source -> when (tag.id) {
            in selection.excludedSources -> TagState.EXCLUDED
            in selection.sources -> TagState.INCLUDED
            else -> TagState.OFF
        }

        is ScopeTag.Category -> when {
            tag.name in selection.excludedCategories -> TagState.EXCLUDED
            tag.name in selection.categories -> TagState.INCLUDED
            else -> TagState.OFF
        }

        is ScopeTag.Type -> when {
            tag.type in selection.excludedTypes -> TagState.EXCLUDED
            tag.type in selection.types -> TagState.INCLUDED
            else -> TagState.OFF
        }

        ScopeTag.Series -> when {
            selection.excludedSeries -> TagState.EXCLUDED
            selection.series -> TagState.INCLUDED
            else -> TagState.OFF
        }

        is ScopeTag.Frequency -> when {
            tag.frequency in selection.excludedFrequencies -> TagState.EXCLUDED
            tag.frequency in selection.frequencies -> TagState.INCLUDED
            else -> TagState.OFF
        }
    }

    /** The selection with [tag] at [state]: moves it between the included and excluded sets, keeping a single included group. */
    public fun withTag(tag: ScopeTag, state: TagState): FeedFilter = when (tag) {
        is ScopeTag.Group -> when (state) {
            TagState.OFF -> selection.copy(groupId = selection.groupId.takeUnless { it == tag.id }, excludedGroups = selection.excludedGroups - tag.id)
            TagState.INCLUDED -> selection.copy(groupId = tag.id, excludedGroups = selection.excludedGroups - tag.id)
            TagState.EXCLUDED -> selection.copy(groupId = selection.groupId.takeUnless { it == tag.id }, excludedGroups = selection.excludedGroups + tag.id)
        }

        is ScopeTag.Source -> when (state) {
            TagState.OFF -> selection.copy(sources = selection.sources - tag.id, excludedSources = selection.excludedSources - tag.id)
            TagState.INCLUDED -> selection.copy(sources = selection.sources + tag.id, excludedSources = selection.excludedSources - tag.id)
            TagState.EXCLUDED -> selection.copy(sources = selection.sources - tag.id, excludedSources = selection.excludedSources + tag.id)
        }

        is ScopeTag.Category -> when (state) {
            TagState.OFF -> selection.copy(categories = selection.categories - tag.name, excludedCategories = selection.excludedCategories - tag.name)
            TagState.INCLUDED -> selection.copy(categories = selection.categories + tag.name, excludedCategories = selection.excludedCategories - tag.name)
            TagState.EXCLUDED -> selection.copy(categories = selection.categories - tag.name, excludedCategories = selection.excludedCategories + tag.name)
        }

        is ScopeTag.Type -> when (state) {
            TagState.OFF -> selection.copy(types = selection.types - tag.type, excludedTypes = selection.excludedTypes - tag.type)
            TagState.INCLUDED -> selection.copy(types = selection.types + tag.type, excludedTypes = selection.excludedTypes - tag.type)
            TagState.EXCLUDED -> selection.copy(types = selection.types - tag.type, excludedTypes = selection.excludedTypes + tag.type)
        }

        ScopeTag.Series -> selection.copy(series = state == TagState.INCLUDED, excludedSeries = state == TagState.EXCLUDED)

        is ScopeTag.Frequency -> when (state) {
            TagState.OFF -> selection.copy(frequencies = selection.frequencies - tag.frequency, excludedFrequencies = selection.excludedFrequencies - tag.frequency)
            TagState.INCLUDED -> selection.copy(frequencies = selection.frequencies + tag.frequency, excludedFrequencies = selection.excludedFrequencies - tag.frequency)
            TagState.EXCLUDED -> selection.copy(frequencies = selection.frequencies - tag.frequency, excludedFrequencies = selection.excludedFrequencies + tag.frequency)
        }
    }
}

/**
 * This selection as a [LibraryScope] of [choices]. Null choices (not loaded yet) keep every pick, so a restored selection
 * survives the first frame. Once loaded: a deleted group drops out; categories drop out with the mode off and, by
 * channel, when hidden, so no pick is left without a chip to undo it.
 */
public fun FeedFilter.within(choices: ScopeChoices?): LibraryScope {
    if (choices == null) return LibraryScope(this, null)
    val groupId = groupId?.takeIf { id -> choices.groups.any { it.id == id } }
    val keptGroups = choices.groups.map { it.id }.toSet()
    val excludedGroups = excludedGroups intersect keptGroups
    val categories = when (choices.categoryMode) {
        CategoryMode.OFF -> emptySet()
        CategoryMode.CHANNEL -> categories intersect choices.categories.toSet()
        CategoryMode.VIDEO -> categories
    }
    val excludedCategories = when (choices.categoryMode) {
        CategoryMode.OFF -> emptySet()
        CategoryMode.CHANNEL -> excludedCategories intersect choices.categories.toSet()
        CategoryMode.VIDEO -> excludedCategories
    }
    return LibraryScope(copy(groupId = groupId, excludedGroups = excludedGroups, categories = categories, excludedCategories = excludedCategories), choices)
}
