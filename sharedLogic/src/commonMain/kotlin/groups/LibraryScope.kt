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

    public fun selectGroup(id: Long?): FeedFilter = selection.copy(groupId = id)
    public fun toggleType(type: ContentType): FeedFilter = selection.copy(types = selection.types.toggle(type))
    public fun toggleSource(source: String): FeedFilter = selection.copy(sources = selection.sources.toggle(source))
    public fun toggleCategory(category: String): FeedFilter = selection.copy(categories = selection.categories.toggle(category))
    public fun toggleFrequency(frequency: UploadFrequency): FeedFilter = selection.copy(frequencies = selection.frequencies.toggle(frequency))

    /** [subscriptions] in the selected group (by [grouped]'s members) with one of the picked categories ([categoriesOf]). */
    public fun shown(subscriptions: List<Subscription>, grouped: GroupedSubscriptions?, categoriesOf: Map<SubKey, Set<String>>): List<Subscription> {
        val g = group
        val inGroup = if (g == null) {
            subscriptions
        } else {
            val keys = grouped?.membersOf(g.id).orEmpty().map { it.key }.toSet()
            subscriptions.filter { it.key in keys }
        }
        val picked = selection.categories
        return if (picked.isEmpty()) inGroup else inGroup.filter { s -> categoriesOf[s.key].orEmpty().any { it in picked } }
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
    val categories = when (choices.categoryMode) {
        CategoryMode.OFF -> emptySet()
        CategoryMode.CHANNEL -> categories intersect choices.categories.toSet()
        CategoryMode.VIDEO -> categories
    }
    return LibraryScope(copy(groupId = groupId, categories = categories), choices)
}

/** This selection as plain lists and strings, for a saved instance state; [feedFilterOf] reads it back. */
public fun FeedFilter.saved(): List<Any?> = listOf(groupId, types.map { it.name }, sources.toList(), categories.toList(), frequencies.map { it.name })

/** The selection [saved] wrote. */
public fun feedFilterOf(saved: List<Any?>): FeedFilter = FeedFilter(
    saved[0] as Long?,
    saved[1].strings().map(ContentType::valueOf).toSet(),
    saved[2].strings().toSet(),
    saved[3].strings().toSet(),
    saved[4].strings().map(UploadFrequency::valueOf).toSet(),
)

// why: a saved state holds plain lists, so each element is checked as it is read; a cast to List<String> would not be
private fun Any?.strings(): List<String> = (this as List<*>).map { it as String }

private fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v
