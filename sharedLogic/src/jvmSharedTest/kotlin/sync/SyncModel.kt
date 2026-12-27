package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

/** The kinds of thing that merge by name (docs/sync.md). */
internal enum class Box { PLAYLIST, FOLDER, GROUP }

internal fun nameKey(name: String) = name.trim().lowercase()

/** What a device shows, as the model compares it; [boxes] and the links are by name, since a merge changes ids. */
internal data class Shown(
    val follows: Map<String, String>,
    val feed: Set<String>,
    val history: Map<String, Long>,
    val boxes: Map<Box, Set<String>>,
    /** Playlist name and item. */
    val entries: Set<Pair<String, String>>,
    /** Group name and channel. */
    val members: Set<Pair<String, String>>,
    /** Folder name and playlist name. */
    val filed: Set<Pair<String, String>>,
)

/**
 * Every playlist, folder or group of one name. [here] true: it must be there, false: it must not, null: two changes raced and either is right.
 * [contested]: two were made or renamed to the name since everything was last synced, so a merge is still to come. [deleted]: a delete
 * happened since then, so another device may not know of it yet. [renamed]: one was renamed since then, so another device may still
 * have it under the old name, where a merge looks like a plain delete (docs/sync.md: an edit racing a same-name merge).
 * [shaky]: it took a name another was renamed away from or deleted under since then, or left a name another then took, so a device
 * that has not heard may merge the two, either way round by their ids, and a delete or a newer name then takes both (#2128).
 */
internal class Family(val box: Box, var name: String, var here: Boolean?) {
    var contested = false
    var deleted = false
    var renamed = false
    var shaky = false

    /** Edited after a delete elsewhere, which brought it back. */
    var revived = false
}

/** [fresh]: put or taken out since everything was last synced, so not every device knows. */
private class ModelLink(var family: Family, val child: Any, var here: Boolean?) {
    var fresh = false

    /**
     * What to expect of it. A merge can bring back what was taken out on a device it has not reached yet, and with a rename it can
     * take what not every device has (docs/sync.md: an edit racing a same-name merge).
     */
    val expected: Boolean?
        get() = here.takeUnless { shaky || (fresh && (if (it == false) family.merging else family.lostName || (child as? Family)?.lostName == true)) }

    private val Family.merging get() = contested || (child as? Family)?.contested == true

    val shaky get() = family.shaky || (child as? Family)?.shaky == true

    private val Family.lostName get() = renamed && contested
}

private class ModelChannel(var here: Boolean, var name: String)

private class ModelRow(val channel: String, var here: Boolean?) {
    var fresh = true
}

/** A row of [table] that names [value], on which the devices may differ for good. */
internal data class Excused(val table: String, val value: String)

/**
 * What the devices must hold once synced, kept from what people did and saw. Actions are stamped in the order the history takes them,
 * so the later of two wins; where the app's own rules let a race go either way (a delete against an edit or a merge), it expects neither.
 */
internal class SyncModel {
    private val channels = mutableMapOf<String, ModelChannel>()

    /** Channels unfollowed since everything was last synced. */
    private val unfollowed = mutableSetOf<String>()
    private val feed = mutableMapOf<String, ModelRow>()

    /** Channels brought back since everything was last synced. */
    private val revivedChannels = mutableSetOf<String>()
    private val excused = mutableSetOf<Excused>()
    private val history = mutableMapOf<String, Long?>()
    private val families = mutableListOf<Family>()

    /** Names a rename left since everything was last synced. */
    private val vacated = mutableMapOf<Pair<Box, String>, MutableSet<Family>>()
    private val byId = mutableMapOf<Pair<Box, Long>, Family>()
    private val links = mutableMapOf<Box, MutableList<ModelLink>>()

    private fun linksOf(box: Box) = links.getOrPut(box) { mutableListOf() }

    private fun live(box: Box, name: String, but: Family? = null) = families.firstOrNull { it !== but && it.box == box && it.here != false && nameKey(it.name) == nameKey(name) }

    private fun deletedLately(box: Box, name: String) = families.filter { it.box == box && it.here == false && it.deleted && nameKey(it.name) == nameKey(name) }

    /**
     * [f] takes a name that was deleted since the last full sync. A device that has not heard of the delete yet may merge the two,
     * which carries what the deleted one held over to [f], as an edit that races a delete would.
     */
    private fun takes(f: Family, name: String) {
        val gone = deletedLately(f.box, name)
        f.contested = gone.isNotEmpty()
        val left = vacated[f.box to nameKey(name)].orEmpty() - f
        if (gone.isEmpty() && left.isEmpty()) return
        // why: a device that has not heard of the delete can still change the deleted one, after another merged it into this one
        gone.forEach { it.shaky = true }
        for (raced in left + f) {
            raced.shaky = true
            raced.here = null
        }
        for (link in gone.flatMap { holding(it) }) link.here = null
    }

    private fun family(box: Box, id: Long) = checkNotNull(byId[box to id]) { "The model knows no $box $id" }

    fun create(box: Box, id: Long, name: String) {
        val old = live(box, name)
        byId[box to id] = if (old != null) {
            old.contested = true
            old
        } else {
            Family(box, name, here = true).also {
                takes(it, name)
                families += it
            }
        }
    }

    /** Whether the history may rename it: a list renamed while a merge is still to come is a case #2069 does not cover. */
    fun mayRename(box: Box, id: Long) = !family(box, id).contested

    fun rename(box: Box, id: Long, name: String) {
        val f = family(box, id)
        val revived = f.here == false || f.deleted
        val other = live(box, name, but = f)
        f.here = true
        if (nameKey(f.name) != nameKey(name)) vacated.getOrPut(f.box to nameKey(f.name)) { mutableSetOf() } += f
        takes(f, name)
        if (revived) f.revived = true
        if (f.shaky) f.here = null
        f.name = name
        f.renamed = true
        if (revived) holding(f).forEach { it.here = null }
        if (other == null) return
        other.contested = true
        other.deleted = other.deleted || f.deleted
        other.renamed = true
        byId.entries.filter { it.value === f }.forEach { it.setValue(other) }
        linksOf(box).filter { it.family === f }.forEach { it.family = other }
        linksOf(Box.FOLDER).filter { it.child === f }.toList().forEach {
            linksOf(Box.FOLDER).remove(it)
            link(Box.FOLDER, it.family, other, it.here)
            linksOf(Box.FOLDER).first { new -> new.family === it.family && new.child === other }.fresh = it.fresh
        }
        families.remove(f)
    }

    private fun holding(f: Family) = linksOf(f.box).filter { it.family === f } + linksOf(Box.FOLDER).filter { it.child === f }

    /** A device deletes the one with [id], in which it saw [seen] (items or channels), and for a playlist in the folders [filedIn]. */
    fun delete(box: Box, id: Long, seen: Set<Any>, filedIn: Set<Family> = emptySet()) {
        val f = family(box, id)
        linksOf(box).filter { it.family === f }.forEach { it.here = if (it.child in seen && !f.contested) false else null }
        linksOf(Box.FOLDER).filter { it.child === f }.forEach { it.here = if (it.family in filedIn && !f.contested) false else null }
        holding(f).forEach { it.fresh = true }
        f.here = if (f.contested) null else false
        f.deleted = true
    }

    fun familyOf(box: Box, id: Long) = family(box, id)

    private fun link(box: Box, f: Family, child: Any, here: Boolean?) {
        val old = linksOf(box).firstOrNull { it.family === f && it.child == child }
        if (old == null) linksOf(box) += ModelLink(f, child, here) else old.here = if (old.here == true) true else here
    }

    fun put(box: Box, id: Long, child: Any) {
        val f = family(box, id)
        val raced = f.deleted || f.here != true || child in unfollowed || (child is Family && child.deleted)
        linksOf(box).removeAll { it.family === f && it.child == child }
        link(box, f, child, if (raced) null else true)
        linksOf(box).first { it.family === f && it.child == child }.fresh = true
    }

    fun take(box: Box, id: Long, child: Any) {
        val f = family(box, id)
        val raced = f.contested || f.deleted || (child is Family && (child.contested || child.deleted))
        linksOf(box).removeAll { it.family === f && it.child == child }
        link(box, f, child, if (raced) null else false)
        linksOf(box).first { it.family === f && it.child == child }.fresh = true
    }

    /** A channel followed or renamed. Whatever an unfollow elsewhere took may come back with it. */
    fun channel(id: String, name: String) {
        channels[id] = ModelChannel(true, name)
        if (id in unfollowed) {
            revivedChannels += id
            linksOf(Box.GROUP).filter { it.child == id }.forEach { it.here = null }
            feed.values.filter { it.channel == id }.forEach { it.here = null }
        }
    }

    fun unfollow(id: String, seenIn: Set<Family>, seenRows: Set<String>) {
        channels.getValue(id).here = false
        unfollowed += id
        linksOf(Box.GROUP).filter { it.child == id }.forEach {
            it.here = if (it.family in seenIn && !it.family.contested) false else null
            it.fresh = true
        }
        feed.filterValues { it.channel == id }.forEach { (item, row) -> row.here = if (item in seenRows) false else null }
    }

    fun row(item: String, channel: String) {
        feed[item] = ModelRow(channel, if (channel in unfollowed) null else true)
    }

    fun watched(item: String, position: Long) {
        history[item] = position
    }

    fun unwatched(item: String) {
        history[item] = null
    }

    /**
     * What may differ between the devices: what was put in something deleted on one and edited on another before the delete reached
     * it. The device that deleted drops it for want of the parent and may never be sent it again (#2152). Its rows are no longer expected.
     */
    fun excuse(): Set<Excused> {
        for (f in families.filter { it.revived }) {
            for (link in holding(f).filter { it.fresh }) {
                val box = link.family.box
                val child = link.child
                when {
                    child !is Family -> excused += Excused(if (box == Box.PLAYLIST) "playlist_items" else "group_members", "\"$child\"")
                    else -> byId.filterValues { it === child }.keys.forEach { excused += Excused("playlist_folder_members", it.second.toString()) }
                }
                linksOf(box).remove(link)
            }
        }
        val rows = feed.filterValues { it.fresh && it.channel in revivedChannels }.keys.toList()
        rows.forEach {
            excused += Excused("feed_items", "\"$it\"")
            feed.remove(it)
        }
        for (link in linksOf(Box.GROUP).filter { it.fresh && it.child in revivedChannels }) {
            excused += Excused("group_members", "\"${link.child}\"")
            linksOf(Box.GROUP).remove(link)
        }
        return excused
    }

    /** Checks synced devices against the model and settles every race with what they hold; returns what is wrong. */
    fun check(shown: Shown): List<String> {
        val wrong = mutableListOf<String>()
        fun verify(what: String, expected: Boolean?, actual: Boolean): Boolean {
            if (expected == true && !actual) wrong += "lost: $what"
            if (expected == false && actual) wrong += "back: $what"
            return expected ?: actual
        }
        for ((id, c) in channels) {
            verify("channel $id", c.here, id in shown.follows)
            if (c.here && id in shown.follows && shown.follows[id] != c.name) wrong += "stale: channel $id is ${shown.follows[id]}, not ${c.name}"
        }
        for ((item, row) in feed) row.here = verify("feed row $item", row.here, item in shown.feed)
        for ((item, position) in history) {
            if (shown.history[item] != position) wrong += "history $item is ${shown.history[item]}, not $position"
        }
        for (f in families) {
            val there = nameKey(f.name) in shown.boxes.getValue(f.box)
            // why: a new one of the same name may stand where a deleted one was
            if (f.here != false || live(f.box, f.name) == null) f.here = verify("${f.box} ${f.name}", f.here, there)
        }
        val shaky = links.values.flatten().filter { it.shaky }.toSet()
        links.values.flatten().forEach { it.here = it.expected }
        checkLinks(Box.PLAYLIST, shown.entries, ::verify) { it as String }
        checkLinks(Box.GROUP, shown.members, ::verify) { it as String }
        checkLinks(Box.FOLDER, shown.filed, ::verify) { nameKey((it as Family).name) }
        // why: what went into another box by a stale name is not looked for again
        links.values.forEach { all -> all.removeAll { it in shaky && it.here == false } }
        unfollowed.clear()
        // why: what a merge carried out of a deleted one now stands in the one that took its name
        for (gone in families.filter { it.here == false }) {
            val heir = live(gone.box, gone.name) ?: continue
            linksOf(gone.box).filter { it.family === gone }.forEach { it.family = heir }
        }
        families.removeAll { it.here == false }
        families.forEach {
            it.contested = false
            it.deleted = false
            it.renamed = false
            it.shaky = false
        }
        vacated.clear()
        links.values.flatten().forEach { it.fresh = false }
        feed.values.forEach { it.fresh = false }
        families.forEach { it.revived = false }
        revivedChannels.clear()
        return wrong
    }

    private fun checkLinks(box: Box, shown: Set<Pair<String, String>>, verify: (String, Boolean?, Boolean) -> Boolean, childKey: (Any) -> String) {
        val kept = linksOf(box).filter { it.here == true }.map { nameKey(it.family.name) to childKey(it.child) }.toSet()
        for (link in linksOf(box)) {
            val key = nameKey(link.family.name) to childKey(link.child)
            // why: an item is added once ever, so a removed one must be in no playlist at all
            val there = if (box == Box.PLAYLIST && link.here == false) shown.any { it.second == key.second } else key in shown
            if (link.here != false || key !in kept) link.here = verify("$box ${link.family.name} holds ${key.second}", link.here, there)
        }
    }
}
