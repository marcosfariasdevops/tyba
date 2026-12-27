package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import kotlinx.serialization.Serializable

/**
 * What is kept of a list the user made besides its works (docs/library.md): whether it is [pinned], and when the mark was made. The works of a list
 * carry its name as a tag, so a list with a work in it needs no mark, and one with none is there while its mark is.
 */
@Serializable
public data class ListMark(val pinned: Boolean = false, val madeAtMillis: Long = 0)

// why: tag: says which kind of list the rest of the key names, so a list of another kind can be marked beside it
private const val TAG_MARK_PREFIX = "lists.mark.tag:"

private const val VIEW_MARK_PREFIX = "lists.mark.view:"

/** The mark of the list called [name], one synced row for each list, so two devices that mark two lists keep both (ADR 0025); null while it has none. */
internal fun listMarkPref(name: String): Pref<ListMark?> = Pref(TAG_MARK_PREFIX + name, PrefScope.SYNCED, null, ::markText, ::markOf)

/** The mark of the list by rules that the saved view [id] is; null while it is not pinned. */
internal fun viewMarkPref(id: String): Pref<ListMark?> = Pref(VIEW_MARK_PREFIX + id, PrefScope.SYNCED, null, ::markText, ::markOf)

private fun markText(mark: ListMark?): String = lenientJson.encodeToString(ListMark.serializer(), mark ?: ListMark())

// why: a value this version cannot read still marks a list, which would be gone with nothing in it otherwise
private fun markOf(text: String): ListMark = runCatching { lenientJson.decodeFromString(ListMark.serializer(), text) }.getOrDefault(ListMark())

/** The marks among these settings rows, by the name of their list. */
internal fun Map<String, String>.listMarks(): Map<String, ListMark> = keys.filter { it.startsWith(TAG_MARK_PREFIX) }
    .map { it.removePrefix(TAG_MARK_PREFIX) }
    .associateWith { name -> listMarkPref(name).decode(getValue(TAG_MARK_PREFIX + name)) ?: ListMark() }

/** The saved views these settings rows pin, by id. */
internal fun Map<String, String>.pinnedViews(): Set<String> = keys.filter { it.startsWith(VIEW_MARK_PREFIX) }
    .map { it.removePrefix(VIEW_MARK_PREFIX) }
    .filterTo(LinkedHashSet()) { id -> viewMarkPref(id).decode(getValue(VIEW_MARK_PREFIX + id))?.pinned == true }
