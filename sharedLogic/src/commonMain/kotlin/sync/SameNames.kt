package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.PooledConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables

private class NamedKind(val table: String, val rowsOfKind: (alias: String) -> String)

// why: categories, built-in and source playlists already take a derived id, so only rows with a random id can double (ADR 0007)
private val namedKinds = listOf(
    NamedKind("user_groups") { "$it.autoCategory IS NULL" },
    NamedKind("playlists") { "$it.builtin IS NULL AND $it.remoteSource IS NULL" },
    NamedKind("playlist_folders") { "1" },
)

/** Whether same-named rows of [table] are merged ([mergeSameNamed]). */
internal fun mergesByName(table: String): Boolean = namedKinds.any { it.table == table }

// why: the smallest id survives, so every device that sees both rows picks the same one; the caller has the triggers on, so the merge travels (ADR 0007)
internal suspend fun mergeSameNamed(c: PooledConnection): Int {
    var merged = 0
    for (kind in namedKinds) {
        val t = quoted(kind.table)
        val pairs = c.usePrepared(
            "SELECT R.id, (SELECT MIN(K.id) FROM $t K WHERE ${kind.rowsOfKind("K")} AND trim(K.name) = trim(R.name) COLLATE NOCASE) FROM $t R WHERE ${kind.rowsOfKind("R")}",
        ) { st -> buildList { while (st.step()) add(st.getLong(0) to st.getLong(1)) } }.filter { (id, keep) -> keep < id }
        for ((drop, keep) in pairs) {
            if (kind.table == "playlists") appendMissingEntries(c, drop, keep)
            for (child in Tables.all) {
                val cols = child.refs.filter { it.table == kind.table }.map { it.column }
                cols.forEach { col -> moveRefs(c, child.name, col, drop, keep) }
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
