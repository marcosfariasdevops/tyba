package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

private class Child(val table: String, val column: String)

private class Renumbered(val table: String, val children: List<Child>, val idFor: (SQLiteConnection, Long) -> Long = { _, _ -> newRowId() })

/**
 * Gives every row with a numeric id an id that is unique across devices (ADR 0028), and moves child rows along.
 * Built-in playlists take ids 1..3 and synced playlists and categories ids derived from what they are, so two devices merge them.
 */
private val RENUMBERED = listOf(
    Renumbered("user_groups", listOf(Child("group_members", "groupId"))) { c, id ->
        textOf(c, "SELECT autoCategory FROM user_groups WHERE id = ?1", id)?.let(::categoryGroupId) ?: newRowId()
    },
    Renumbered("playlists", listOf(Child("playlist_items", "playlistId"), Child("playlist_folder_members", "playlistId"), Child("smart_exclusions", "playlistId"))) { c, id ->
        val builtin = textOf(c, "SELECT builtin FROM playlists WHERE id = ?1", id)?.let { b -> BuiltinPlaylist.entries.firstOrNull { it.name == b } }
        val source = textOf(c, "SELECT remoteSource FROM playlists WHERE id = ?1", id)
        val remote = textOf(c, "SELECT remoteId FROM playlists WHERE id = ?1", id)
        when {
            builtin != null -> builtinPlaylistId(builtin)
            source != null && remote != null -> remotePlaylistId(source, remote)
            else -> newRowId()
        }
    },
    Renumbered("playlist_folders", listOf(Child("playlist_folder_members", "folderId"))),
    Renumbered("linked_creators", listOf(Child("linked_members", "linkId"))),
    Renumbered("bookmarks", emptyList()),
    Renumbered("queue", emptyList()),
)

private fun textOf(c: SQLiteConnection, sql: String, id: Long): String? = c.prepare(sql).use { st ->
    st.bindLong(1, id)
    if (st.step() && !st.isNull(0)) st.getText(0) else null
}

private fun ids(c: SQLiteConnection, table: String): List<Long> = c.prepare("SELECT id FROM $table").use { st -> buildList { while (st.step()) add(st.getLong(0)) } }

internal fun renumberIds(c: SQLiteConnection) {
    c.execSQL("PRAGMA defer_foreign_keys = ON")
    for (r in RENUMBERED) {
        val taken = mutableSetOf<Long>()
        val map = ids(c, r.table).associateWith { old -> r.idFor(c, old).takeIf { taken.add(it) } ?: newRowId().also { taken.add(it) } }
        // why: through negative ids first, so a new id never meets an old one that has not moved yet
        map.keys.forEach { move(c, r, it, -it) }
        map.forEach { (old, new) -> move(c, r, -old, new) }
    }
}

private fun move(c: SQLiteConnection, r: Renumbered, from: Long, to: Long) {
    c.prepare("UPDATE ${r.table} SET id = ?1 WHERE id = ?2").use { it.bindLong(1, to); it.bindLong(2, from); it.step() }
    for (child in r.children) {
        c.prepare("UPDATE ${child.table} SET ${child.column} = ?1 WHERE ${child.column} = ?2").use { it.bindLong(1, to); it.bindLong(2, from); it.step() }
    }
}

/** Database 20: the sync tables (created by Room) and ids unique across devices. */
internal class RenumberForSync : AutoMigrationSpec {
    override fun onPostMigrate(connection: SQLiteConnection) {
        renumberIds(connection)
    }
}
