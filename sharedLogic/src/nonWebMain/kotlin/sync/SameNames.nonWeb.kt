package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.PooledConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

private class NamedKind(val table: String, val rowsOfKind: (alias: String) -> String)

// why: categories, built-in and source playlists already take a derived id, so only rows with a random id can double (ADR 0007)
private val namedKinds = listOf(
    NamedKind("user_groups") { "$it.autoCategory IS NULL" },
    NamedKind("playlists") { "$it.builtin IS NULL AND $it.remoteSource IS NULL" },
    NamedKind("playlist_folders") { "1" },
)

private val kindOf = namedKinds.associateBy { it.table }

/** Whether same-named rows of [table] are merged ([mergeSameNamed]). */
internal fun mergesByName(table: String): Boolean = table in kindOf

private fun sameName(a: String, b: String) = "trim($a.name) = trim($b.name) COLLATE NOCASE"

/** The id of the row that [ch] deletes when its table is one that merges by name; null for any other change. */
internal fun mergeableDeletion(ch: Change): Long? = if (ch.deleted && ch.table in kindOf) runCatching { Json.parseToJsonElement(ch.pk).jsonArray.single().jsonPrimitive.long }.getOrNull() else null

/** Whether the row [id] of [table] is one that [mergeSameNamed] merges: not a source or built-in playlist, nor a category group. */
internal suspend fun mergesByName(c: PooledConnection, table: String, id: Long): Boolean {
    val kind = kindOf[table] ?: return false
    return c.usePrepared("SELECT 1 FROM ${quoted(table)} R WHERE R.id = ?1 AND ${kind.rowsOfKind("R")}") { st ->
        st.bindLong(1, id)
        st.step()
    }
}

/** Whether [mergeSameNamed] would move the children of the row [id] of [table] to another row and delete it. */
internal suspend fun mergesAway(c: PooledConnection, table: String, id: Long): Boolean {
    val kind = kindOf[table] ?: return false
    val t = quoted(table)
    return c.usePrepared("SELECT 1 FROM $t R JOIN $t K ON K.id < R.id AND ${sameName("K", "R")} WHERE R.id = ?1 AND ${kind.rowsOfKind("R")} AND ${kind.rowsOfKind("K")}") { st ->
        st.bindLong(1, id)
        st.step()
    }
}

/** Per table, the keys (a JSON array of them) of the rows that go with the row [id] of [table], as far as they were last changed before [ts]. */
internal suspend fun childrenOlderThan(c: PooledConnection, table: String, id: Long, ts: Long, columns: suspend (c: PooledConnection, table: String) -> Columns): Map<String, String> = Tables.all.associate { child ->
    val refs = child.refs.filter { it.table == table }.joinToString(" OR ") { "C.${quoted(it.column)} = ?1" }
    child.name to if (refs.isEmpty()) {
        null
    } else {
        c.usePrepared("SELECT json_group_array(L.pk) FROM ${quoted(child.name)} C JOIN sync_log L ON L.tbl = '${child.name}' AND L.pk = ${pkJson("C", columns(c, child.name))} WHERE ($refs) AND L.ts < ?2") { st ->
            st.bindLong(1, id)
            st.bindLong(2, ts)
            st.step()
            st.getText(0)
        }
    }
}.mapNotNull { (name, keys) -> keys?.let { name to it } }.toMap()

/** Dates the tombstones of [rows], as [childrenOlderThan] returns them, at the deletion of their parent. */
// why: the triggers date them now, on each device that hears of the deletion, and such a tombstone would beat what a merge elsewhere kept of the row (raiseToMerged)
internal suspend fun deletedAt(c: PooledConnection, rows: Map<String, String>, ts: Long) {
    for ((table, keys) in rows) {
        c.usePrepared("UPDATE sync_log SET ts = ?1 WHERE tbl = '$table' AND deleted = 1 AND pk IN (SELECT value FROM json_each(?2))") { st ->
            st.bindLong(1, ts)
            st.bindText(2, keys)
            st.step()
        }
    }
}

// why: the smallest id survives, so every device that sees both rows picks the same one; the caller has the triggers on, so the merge travels (ADR 0007)
internal suspend fun mergeSameNamed(c: PooledConnection, columns: suspend (c: PooledConnection, table: String) -> Columns): Int {
    var merged = 0
    for (kind in namedKinds) {
        val t = quoted(kind.table)
        val pairs = c.usePrepared(
            "SELECT R.id, (SELECT MIN(K.id) FROM $t K WHERE ${kind.rowsOfKind("K")} AND ${sameName("K", "R")}) FROM $t R WHERE ${kind.rowsOfKind("R")}",
        ) { st -> buildList { while (st.step()) add(st.getLong(0) to st.getLong(1)) } }.filter { (id, keep) -> keep < id }
        for ((drop, keep) in pairs) {
            // why: before the children move, so the survivor comes first in the log and a peer that had deleted it has it back when they arrive
            raiseToMerged(c, kind.table, "id", columns(c, kind.table), drop, keep)
            if (kind.table == "playlists") appendMissingEntries(c, drop, keep)
            for (child in Tables.all) {
                val cols = child.refs.filter { it.table == kind.table }.map { it.column }
                cols.forEach { col ->
                    raiseToMerged(c, child.name, col, columns(c, child.name), drop, keep)
                    moveRefs(c, child.name, col, drop, keep)
                }
                // why: a row that pointed from one of the pair to the other would now point at itself, like a group leaving itself out
                if (cols.size == 2) c.usePrepared("DELETE FROM ${quoted(child.name)} WHERE ${quoted(cols[0])} = ${quoted(cols[1])}") { it.step() }
            }
            c.usePrepared("DELETE FROM $t WHERE id = ?1") { st ->
                st.bindLong(1, drop)
                st.step()
            }
            merged++
        }
    }
    return merged
}

/**
 * Gives the rows of [table] that stand for [keep] in [column] the timestamp of the same row of [drop] where that one is later. A deletion older than
 * the merged row then loses to the survivor on every device as it would have lost to the merged row, which the person who deleted never saw (#2128).
 */
// why: not the time of the merge, since a deletion made after the merged row's last change has to win still, on every device alike; and this device
// as the writer, since the log is never sent to the writer of an entry, and the merged row's own writer does not have this one
private suspend fun raiseToMerged(c: PooledConnection, table: String, column: String, cols: Columns, drop: Long, keep: Long) {
    val same = (cols.pk - column).joinToString("") { " AND D.${quoted(it)} = K.${quoted(it)}" }
    c.usePrepared(
        "INSERT INTO sync_log (tbl, pk, ts, device, deleted, seq, row) " +
            "SELECT KL.tbl, KL.pk, DL.ts, (SELECT device FROM sync_state WHERE id = 0), 0, $SEQ_BASE + ROW_NUMBER() OVER (), KL.row " +
            "FROM ${quoted(table)} D JOIN ${quoted(table)} K ON K.${quoted(column)} = ?2$same " +
            "JOIN sync_log DL ON DL.tbl = '$table' AND DL.pk = ${pkJson("D", cols)} JOIN sync_log KL ON KL.tbl = '$table' AND KL.pk = ${pkJson("K", cols)} " +
            "WHERE D.${quoted(column)} = ?1 AND DL.ts > MAX(KL.ts, 0) " +
            "ON CONFLICT (tbl, pk) DO UPDATE SET ts = excluded.ts, device = excluded.device, deleted = 0, seq = excluded.seq",
    ) { st ->
        st.bindLong(1, drop)
        st.bindLong(2, keep)
        st.step()
    }
    c.usePrepared(COUNT_SEQ) { it.step() }
}

// why: a child the survivor already has stays behind and goes with the deleted row, so the union is what is left
private suspend fun moveRefs(c: PooledConnection, table: String, column: String, drop: Long, keep: Long) {
    c.usePrepared("UPDATE OR IGNORE ${quoted(table)} SET ${quoted(column)} = ?2 WHERE ${quoted(column)} = ?1") { st ->
        st.bindLong(1, drop)
        st.bindLong(2, keep)
        st.step()
    }
}

private suspend fun appendMissingEntries(c: PooledConnection, drop: Long, keep: Long) {
    val last = c.usePrepared("SELECT COALESCE(MAX(position), -1) FROM playlist_items WHERE playlistId = ?1") { st ->
        st.bindLong(1, keep)
        st.step()
        st.getLong(0)
    }
    val missing = c.usePrepared(
        "SELECT source, itemId FROM playlist_items L WHERE playlistId = ?1 AND NOT EXISTS " +
            "(SELECT 1 FROM playlist_items K WHERE K.playlistId = ?2 AND K.source = L.source AND K.itemId = L.itemId) ORDER BY position, source, itemId",
    ) { st ->
        st.bindLong(1, drop)
        st.bindLong(2, keep)
        buildList { while (st.step()) add(st.getText(0) to st.getText(1)) }
    }
    missing.forEachIndexed { i, (source, itemId) ->
        c.usePrepared("UPDATE playlist_items SET playlistId = ?2, position = ?3 WHERE playlistId = ?1 AND source = ?4 AND itemId = ?5") { st ->
            st.bindLong(1, drop)
            st.bindLong(2, keep)
            st.bindLong(3, last + 1 + i)
            st.bindText(4, source)
            st.bindText(5, itemId)
            st.step()
        }
    }
}
