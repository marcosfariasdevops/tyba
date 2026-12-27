package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.PooledConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

/** A foreign key: [from] columns of the child that must match [to] columns of [parent]. */
internal class ParentKey(val parent: String, val from: List<String>, val to: List<String>)

/**
 * The rows of a peer whose parent is not here (docs/sync.md). One whose parent was deleted here is set aside in the log, since the peer may
 * bring the parent back with an edit made before it heard of the deletion, and never sends the row again (#2152).
 */
internal class Orphans(private val columns: suspend (c: PooledConnection, table: String) -> Columns) {
    private val parentKeyCache = concurrentMap<String, List<ParentKey>>()

    suspend fun parentKeys(c: PooledConnection, table: String): List<ParentKey> = parentKeyCache[table] ?: c.usePrepared(
        "SELECT id, \"table\", \"from\", \"to\" FROM pragma_foreign_key_list(?1) ORDER BY id, seq",
    ) { st ->
        st.bindText(1, table)
        buildList { while (st.step()) add(Triple(st.getLong(0), st.getText(1), st.getText(2) to st.getText(3))) }
    }.groupBy { it.first }.values.map { cols -> ParentKey(cols.first().second, cols.map { it.third.first }, cols.map { it.third.second }) }.also { parentKeyCache[table] = it }

    /**
     * Takes the rows of [written] that lack a parent out again, and their log entries, and returns them. With [setAside] the entry of a row
     * whose missing parents were all deleted here stays, where nothing but [restore] and the pruning of tombstones sees it.
     */
    // why: every FK cascades, so a delete leaves no orphan and only a row the batch wrote can lack its parent; checking those rows by key costs a page, not a scan of each table
    suspend fun remove(c: PooledConnection, written: Collection<Pair<String, String>>, setAside: Boolean): List<Pair<String, String>> {
        val orphans = written.filter { (table, pk) -> lacksParent(c, table, pk) }
        for ((table, pk) in orphans) {
            if (setAside && !lacksParent(c, table, pk, unlessDeleted = true)) setAside(c, table, pk)
            c.execute("DELETE FROM ${quoted(table)} WHERE ${pkMatch(columns(c, table), prefix = "")}", pk)
            c.execute("DELETE FROM sync_log WHERE tbl = '$table' AND pk = ?1", pk)
        }
        return orphans
    }

    /** Whether the row of [table] keyed [pk] points at a parent that is not there, and with [unlessDeleted] has no tombstone either; a key with a null column points at nothing, as SQLite reads it. */
    private suspend fun lacksParent(c: PooledConnection, table: String, pk: String, unlessDeleted: Boolean = false): Boolean = parentKeys(c, table).any { key ->
        val notNull = key.from.joinToString("") { " AND C.${quoted(it)} IS NOT NULL" }
        val match = key.from.zip(key.to).joinToString(" AND ") { (from, to) -> "P.${quoted(to)} = C.${quoted(from)}" }
        val tombstone = if (unlessDeleted) {
            val parentPk = columns(c, key.parent).pk.joinToString { "C.${quoted(key.from[key.to.indexOf(it)])}" }
            " AND NOT EXISTS (SELECT 1 FROM sync_log L WHERE L.tbl = '${key.parent}' AND L.pk = json_array($parentPk) AND L.deleted = 1)"
        } else {
            ""
        }
        c.usePrepared("SELECT 1 FROM ${quoted(table)} C WHERE ${pkMatch(columns(c, table), prefix = "C.")}$notNull AND NOT EXISTS (SELECT 1 FROM ${quoted(key.parent)} P WHERE $match)$tombstone") { st ->
            st.bindText(1, pk)
            st.step()
        }
    }

    // why: marked deleted, so that pruning drops it with the tombstones of its time
    private suspend fun setAside(c: PooledConnection, table: String, pk: String) {
        c.execute("DELETE FROM sync_log WHERE tbl = '$ASIDE$table' AND pk = ?1 AND (ts, device) <= (SELECT L.ts, L.device FROM sync_log L WHERE L.tbl = '$table' AND L.pk = ?1)", pk)
        c.execute("UPDATE OR IGNORE sync_log SET tbl = '$ASIDE$table', deleted = 1 WHERE tbl = '$table' AND pk = ?1", pk)
    }

    /**
     * Puts the rows set aside whose parents are here again back in their tables, unless the log has something later of them by now. They keep their
     * timestamp and get a new number, so a peer that dropped them too gets them after the parent. The caller keeps the triggers off. Returns the rows by table.
     */
    suspend fun restore(c: PooledConnection): List<Pair<String, String>> = Tables.synced.flatMap { t ->
        val keys = parentKeys(c, t.name)
        if (keys.isEmpty()) return@flatMap emptyList()
        val aside = "$ASIDE${t.name}"
        c.usePrepared("DELETE FROM sync_log WHERE tbl = '$aside' AND EXISTS (SELECT 1 FROM sync_log L WHERE L.tbl = '${t.name}' AND L.pk = sync_log.pk AND (L.ts, L.device) >= (sync_log.ts, sync_log.device))") { it.step() }
        val parentsHere = keys.joinToString(" AND ") { key ->
            val from = key.from.map { "json_extract(L.row, '$.${quoted(it)}')" }
            val match = from.zip(key.to).joinToString(" AND ") { (value, to) -> "P.${quoted(to)} = $value" }
            "(${from.joinToString(" OR ") { "$it IS NULL" }} OR EXISTS (SELECT 1 FROM ${quoted(key.parent)} P WHERE $match))"
        }
        val back = c.usePrepared("SELECT L.pk, L.row FROM sync_log L WHERE L.tbl = '$aside' AND $parentsHere ORDER BY L.seq") { st ->
            buildList { while (st.step()) add(st.getText(0) to st.getText(1)) }
        }
        val cols = columns(c, t.name)
        back.filter { (pk, row) -> putBack(c, t.name, cols, pk, row) }.map { (_, row) -> t.name to row }
    }

    private suspend fun putBack(c: PooledConnection, table: String, cols: Columns, pk: String, row: String): Boolean {
        val present = Json.parseToJsonElement(row).jsonObject.keys
        // why: a row that now breaks a unique index other than its key is dropped, as when it arrives (SyncStore.apply)
        val wrote = runCatchingContained { c.execute(upsertSql(table, cols, present), row) }.isSuccess
        if (wrote) {
            c.execute("DELETE FROM sync_log WHERE tbl = '$table' AND pk = ?1", pk)
            c.usePrepared(NEXT_SEQ) { it.step() }
            c.execute("UPDATE sync_log SET tbl = '$table', deleted = 0, seq = (SELECT lastSeq FROM sync_state WHERE id = 0) WHERE tbl = '$ASIDE$table' AND pk = ?1", pk)
        } else {
            c.execute("DELETE FROM sync_log WHERE tbl = '$ASIDE$table' AND pk = ?1", pk)
        }
        return wrote
    }

    private suspend fun PooledConnection.execute(sql: String, arg: String) = usePrepared(sql) { st ->
        st.bindText(1, arg)
        st.step()
    }

    private companion object {
        // why: no synced table has such a name, so an entry set aside is neither sent, counted, reconciled nor taken for a row that is here
        const val ASIDE = "aside:"
    }
}
