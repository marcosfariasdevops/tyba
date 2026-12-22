package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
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
    public data class Category(val name: String) : ScopeTag
    public data class Type(val type: ContentType) : ScopeTag

    /** The videos and lives of a series ([FeedFilter.series]). */
    public data object Series : ScopeTag
    public data class Frequency(val frequency: UploadFrequency) : ScopeTag
}

/**
 * A library scope: the [selection] that narrows the Feed or the Subscriptions list, with every pick the [ScopeChoices]
 * no longer offer already dropped, and the chips to show. The toggles return the next selection.
 */
public class LibraryScope internal constructor(public val selection: FeedFilter, private val choices: ScopeChoices?) {
    /** Null until the choices have loaded. */
    public val groups: List<Group>? get() = choices?.groups
    public val categories: List<String> get() = choices?.categories.orEmpty()
    public val group: Group? get() = groups?.firstOrNull { it.id == selection.groupId }
    public val narrowed: Boolean get() = selection != FeedFilter()

    public fun selectGroup(id: Long?): FeedFilter = selection.copy(groupId = id, excludedGroups = if (id == null) selection.excludedGroups else selection.excludedGroups - id)
    public fun toggleType(type: ContentType): FeedFilter = selection.copy(types = selection.types.toggle(type), excludedTypes = selection.excludedTypes - type)
    public fun toggleSource(source: String): FeedFilter = selection.copy(sources = selection.sources.toggle(source))
    public fun toggleCategory(category: String): FeedFilter = selection.copy(categories = selection.categories.toggle(category), excludedCategories = selection.excludedCategories - category)
    public fun toggleFrequency(frequency: UploadFrequency): FeedFilter = selection.copy(frequencies = selection.frequencies.toggle(frequency), excludedFrequencies = selection.excludedFrequencies - frequency)

    /** Where [tag] stands for this scope: excluded when in its excluded set, included when picked, else off. */
    public fun tagState(tag: ScopeTag): TagState = when (tag) {
        is ScopeTag.Group -> when {
            tag.id in selection.excludedGroups -> TagState.EXCLUDED
            tag.id == selection.groupId -> TagState.INCLUDED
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

    /** What tapping [tag]'s chip does: off includes it, an included or excluded tag clears to off. */
    public fun tapTag(tag: ScopeTag): FeedFilter = withTag(tag, if (tagState(tag) == TagState.OFF) TagState.INCLUDED else TagState.OFF)

    /** The selection with every group and category pick cleared (included and excluded); types, sources, frequencies and subscriptions stay. */
    public fun clearTags(): FeedFilter = selection.copy(
        groupId = null,
        excludedGroups = emptySet(),
        categories = emptySet(),
        excludedCategories = emptySet(),
    )

    /** [subscriptions] in the selected group (by [grouped]'s members) with one of the picked categories ([categoriesOf]), without excluded groups or categories. */
    public fun shown(subscriptions: List<Subscription>, grouped: GroupedSubscriptions?, categoriesOf: Map<SubKey, Set<String>>): List<Subscription> {
        val g = group
        val inGroup = if (g == null) {
            subscriptions
        } else {
            val keys = grouped?.membersOf(g.id).orEmpty().map { it.key }.toSet()
            subscriptions.filter { it.key in keys }
        }
        val picked = selection.categories
        val excludedKeys = selection.excludedGroups.flatMapTo(HashSet()) { id -> grouped?.membersOf(id).orEmpty().map { it.key } }
        val excluded = selection.excludedCategories
        return inGroup.filter { s ->
            s.key !in excludedKeys &&
                (picked.isEmpty() || categoriesOf[s.key].orEmpty().any { it in picked }) &&
                categoriesOf[s.key].orEmpty().none { it in excluded }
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

/** This selection as plain lists and strings, for a saved instance state; [feedFilterOf] reads it back. */
public fun FeedFilter.saved(): List<Any?> = listOf(
    groupId, types.map { it.name }, sources.toList(), categories.toList(), frequencies.map { it.name },
    excludedGroups.toList(), excludedTypes.map { it.name }, excludedCategories.toList(), excludedFrequencies.map { it.name },
    series, excludedSeries,
)

/** The selection [saved] wrote. */
public fun feedFilterOf(saved: List<Any?>): FeedFilter = FeedFilter(
    groupId = saved.getOrNull(0) as Long?,
    types = saved.strings(1).map(ContentType::valueOf).toSet(),
    sources = saved.strings(2).toSet(),
    categories = saved.strings(3).toSet(),
    frequencies = saved.strings(4).map(UploadFrequency::valueOf).toSet(),
    excludedGroups = saved.longs(5).toSet(),
    excludedTypes = saved.strings(6).map(ContentType::valueOf).toSet(),
    excludedCategories = saved.strings(7).toSet(),
    excludedFrequencies = saved.strings(8).map(UploadFrequency::valueOf).toSet(),
    series = saved.getOrNull(9) == true,
    excludedSeries = saved.getOrNull(10) == true,
)

// why: a saved state holds plain lists, so each element is checked as it is read; a cast to List<String> would not be
private fun List<Any?>.strings(index: Int): List<String> = (getOrNull(index) as? List<*>)?.map { it as String }.orEmpty()

private fun List<Any?>.longs(index: Int): List<Long> = (getOrNull(index) as? List<*>)?.map { it as Long }.orEmpty()

private fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v
