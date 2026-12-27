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

/** The mark of the list called [name], one synced row for each list, so two devices that mark two lists keep both (ADR 0025); null while it has none. */
internal fun listMarkPref(name: String): Pref<ListMark?> = Pref(
    TAG_MARK_PREFIX + name,
    PrefScope.SYNCED,
    null,
    { lenientJson.encodeToString(ListMark.serializer(), it ?: ListMark()) },
    // why: a value this version cannot read still marks a list, which would be gone with nothing in it otherwise
    { runCatching { lenientJson.decodeFromString(ListMark.serializer(), it) }.getOrDefault(ListMark()) },
)

/** The marks among these settings rows, by the name of their list. */
internal fun Map<String, String>.listMarks(): Map<String, ListMark> = keys.filter { it.startsWith(TAG_MARK_PREFIX) }
    .map { it.removePrefix(TAG_MARK_PREFIX) }
    .associateWith { name -> listMarkPref(name).decode(getValue(TAG_MARK_PREFIX + name)) ?: ListMark() }
