package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.copiesInWork

/** A numbered entry of a series on one source, whatever its section. */
internal data class EntryNumber(val source: String, val seriesId: String, val number: Double)

/** Every copy of one logical entry: its [items], the base keys and [numbers] of all of them, and the one [entryKey] an event of any of them gets. */
internal class LogicalEntry(val items: Set<ItemKey>, val baseKeys: Set<String>, val numbers: Set<EntryNumber>, val entryKey: String)

/** Reads the feed entries of one creator that may have the given number; [logicalEntry] keeps the ones with the same base key. */
internal typealias EntriesOfCreator = suspend (source: String, creatorId: String, number: Double) -> List<FeedEntry>

/**
 * The copies of an item (docs/library.md): the releases of its numbered entry in the feed of [creatorId], the match groups of all of
 * them, and the releases of each matched entry. A match group holds only the newest release of a number per source (copyGroups), so
 * the group of one release alone misses the others. The entries of a
 * work's sources ([copiesInWork]) are matched by the places set by hand too.
 */
internal suspend fun logicalEntry(
    db: TybaDatabase,
    source: String,
    itemId: String,
    creatorId: String?,
    entry: EntryRef?,
    entriesOf: EntriesOfCreator,
): LogicalEntry {
    val baseKeys = LinkedHashMap<ItemKey, String>()
    val numbers = LinkedHashSet<EntryNumber>()

    suspend fun add(key: ItemKey, creator: String?, ref: EntryRef?) {
        val base = inboxBaseKey(key.source, key.itemId, ref)
        baseKeys[key] = base
        val number = ref?.number ?: return
        numbers += EntryNumber(key.source, ref.seriesId, number)
        if (creator == null) return
        for (release in entriesOf(key.source, creator, number)) {
            if (inboxBaseKey(release.source, release.itemId, release.entry) == base) baseKeys[ItemKey(release.source, release.itemId)] = base
        }
    }

    add(ItemKey(source, itemId), creatorId, entry)
    if (entry != null) {
        for (copy in copiesInWork(db, source, itemId, entry, entriesOf)) add(ItemKey(copy.source, copy.itemId), copy.entry?.seriesId, copy.entry)
    }
    val matches = baseKeys.keys.toList().flatMap { db.matches().groupOf(it.source, it.itemId) }
    for (match in matches) {
        val key = ItemKey(match.source, match.itemId)
        if (key in baseKeys) continue
        val copy = db.feed().get(key.source, key.itemId) ?: continue
        // why: a group stored before copies matched by section holds two seasons until its link is matched again
        if (match.linkId != null && inDifferentSections(entry, copy.entry)) continue
        add(key, copy.creatorId, copy.entry)
    }
    // why: every copy must give the same key, so the group is picked by its own order and not by the copy the search began at
    // why: a media link before a work, since the shown copy of a work is the only one of it that its media links hold
    val group = matches.filter { ItemKey(it.preferredSource, it.preferredItemId) in baseKeys }.minWithOrNull(compareBy<FeedMatch>({ it.linkId ?: Long.MAX_VALUE }, { it.groupKey }))
    val shown = group?.let { baseKeys[ItemKey(it.preferredSource, it.preferredItemId)] }
    return LogicalEntry(baseKeys.keys, baseKeys.values.toSet(), numbers, shown ?: inboxBaseKey(source, itemId, entry))
}

/** Whether two entries name different sections, as episode 1 of two seasons does; an entry without a section can be in any. */
internal fun inDifferentSections(a: EntryRef?, b: EntryRef?): Boolean {
    val first = a?.section ?: return false
    val second = b?.section ?: return false
    return first != second
}

/** The base logical key of an item: its section-aware series entry when it has a numbered entry, else its source and item id. */
internal fun inboxBaseKey(source: String, itemId: String, entry: EntryRef?): String {
    val work = WorkKey.of(source, entry)
    val number = entry?.number
    if (work == null || number == null) return "$source:$itemId"
    val section = listOfNotNull(entry.sectionId, entry.section?.toString()).joinToString("/")
    return "${work.source}:${work.seriesId}:$section:$number"
}
