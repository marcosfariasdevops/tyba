package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

private class Row(val id: Long, val values: List<String?>)

private fun rows(c: SQLiteConnection, r: Renumbered): List<Row> = c.prepare("SELECT " + (listOf("id") + r.columns).joinToString() + " FROM ${r.table}").use { st ->
    buildList { while (st.step()) add(Row(st.getLong(0), r.columns.indices.map { i -> if (st.isNull(i + 1)) null else st.getText(i + 1) })) }
}

/**
 * Gives every row with a numeric id an id that is unique across devices (ADR 0007), and moves child rows along.
 * [Tables] says which tables and how: random ids, or ids derived from what a row is, so two devices merge it.
 */
internal fun renumberIds(c: SQLiteConnection, only: Set<String>) {
    c.execSQL("PRAGMA defer_foreign_keys = ON")
    for (r in Tables.renumbered.filter { it.table in only }.map { r -> Renumbered(r.table, r.children.filter { it.table in only }, r.columns, r.derive) }) {
        val taken = mutableSetOf<Long>()
        val map = rows(c, r).associate { row -> row.id to ((r.derive(row.values) ?: newRowId()).takeIf { taken.add(it) } ?: newRowId().also { taken.add(it) }) }
        // why: through negative ids first, so a new id never meets an old one that has not moved yet
        map.keys.forEach { move(c, r, it, -it) }
        map.forEach { (old, new) -> move(c, r, -old, new) }
    }
}

private fun move(c: SQLiteConnection, r: Renumbered, from: Long, to: Long) {
    c.prepare("UPDATE ${r.table} SET id = ?1 WHERE id = ?2").use {
        it.bindLong(1, to)
        it.bindLong(2, from)
        it.step()
    }
    for (child in r.children) {
        c.prepare("UPDATE ${child.table} SET ${child.column} = ?1 WHERE ${child.column} = ?2").use {
            it.bindLong(1, to)
            it.bindLong(2, from)
            it.step()
        }
    }
}

/**
 * The tables of database 20. [RenumberForSync] runs on a database at version 20, so it renumbers only these: a table added to [Tables]
 * later does not exist yet when it runs. `TableRegistryTest` holds this against schema 20.
 */
internal val TABLES_AT_20: Set<String> = setOf(
    "bookmarks", "channel_cache", "downloads", "extension_store", "extensions", "feed_items", "grants", "group_members", "history",
    "item_categories", "linked_creators", "linked_members", "part_progress", "playlist_folder_members", "playlist_folders", "playlist_items",
    "playlists", "queue", "repos", "settings", "smart_exclusions", "subscriptions", "sync_devices", "sync_log", "sync_peers", "sync_state",
    "user_groups", "watch_sessions",
)

/** Database 20: the sync tables (created by Room) and ids unique across devices. */
internal class RenumberForSync : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        renumberIds(connection, TABLES_AT_20)
    }
}
