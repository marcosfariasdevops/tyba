package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.PooledConnection

/**
 * A synced table (ADR 0007), as [io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables] lists it. [keep] is an SQL condition over the row alias `R`;
 * rows outside it stay on the device. [seedTime] is SQL over `R` giving the row's own time in ms, its timestamp when it is seeded; null seeds at 1.
 */
internal class SyncedTable(val name: String, val keep: String? = null, val seedTime: String? = null) {
    fun keepFor(alias: String): String = keep?.replace("R.", "$alias.")?.let { " AND ($it)" } ?: ""
}

/** A table's columns in declaration order and its primary key in key order. */
internal data class Columns(val all: List<String>, val pk: List<String>)

internal fun quoted(id: String): String = "\"" + id.replace("\"", "\"\"") + "\""

internal fun rowJson(alias: String, c: Columns): String = "json_object(" + c.all.joinToString { "'$it', $alias.${quoted(it)}" } + ")"

internal fun pkJson(alias: String, c: Columns): String = "json_array(" + c.pk.joinToString { "$alias.${quoted(it)}" } + ")"

/** Matches the row whose key is the JSON array bound to ?1; [prefix] is the table alias with its dot, or empty. */
internal fun pkMatch(c: Columns, prefix: String = "R."): String = c.pk.withIndex().joinToString(" AND ") { (i, k) -> "$prefix${quoted(k)} = json_extract(?1, '$[$i]')" }

/** Names carry a hash of the columns, so a schema change replaces the triggers instead of keeping ones that miss a column. */
internal fun triggerPrefix(table: String): String = "sync_${table}_"

// why: the tag hashes only the columns, so a change to the trigger bodies bumps this to make start() replace the installed triggers
private const val TRIGGER_FORMAT = 3

internal fun triggerTag(table: String, c: Columns): String = triggerPrefix(table) + (c.all.joinToString(",") + "|" + c.pk.joinToString(",") + "|" + TRIGGER_FORMAT).hashCode().toUInt().toString(16)

private const val ACTIVE = "(SELECT applying FROM sync_state WHERE id = 0) = 0"
private const val NOW_MILLIS = "CAST((julianday('now') - 2440587.5) * 86400000 AS INTEGER)"
internal const val TICK = "UPDATE sync_state SET clock = MAX(clock + 1, $NOW_MILLIS) WHERE id = 0;"

// why: the counter only grows, and the log's own maximum guards a database that predates it, so a pruned top entry's number is never given again
internal const val NEXT_SEQ = "UPDATE sync_state SET lastSeq = MAX(lastSeq, (SELECT COALESCE(MAX(seq), 0) FROM sync_log)) + 1 WHERE id = 0;"
internal const val COUNT_SEQ = "UPDATE sync_state SET lastSeq = MAX(lastSeq, (SELECT COALESCE(MAX(seq), 0) FROM sync_log)) WHERE id = 0;"
internal const val SEQ_BASE = "(SELECT MAX(lastSeq, (SELECT COALESCE(MAX(seq), 0) FROM sync_log)) FROM sync_state WHERE id = 0)"

/**
 * Runs [block], local deletes in the caller's write transaction, and drops the tombstones it logged, so the deletes stay on this
 * device and never delete rows on a peer (ADR 0007). Does only [block] when sync was never started.
 */
internal suspend fun <T> PooledConnection.withoutSyncDeletes(block: suspend () -> T): T {
    val mark = usePrepared("SELECT $SEQ_BASE") { st -> if (st.step() && !st.isNull(0)) st.getLong(0) else null }
    val result = block()
    // why: a row that had a live entry had it replaced by the tombstone, so after this it has no entry at all, as after removeOrphans
    if (mark != null) {
        usePrepared("DELETE FROM sync_log WHERE deleted = 1 AND seq > ?1") { st ->
            st.bindLong(1, mark)
            st.step()
        }
    }
    return result
}

private fun logRow(table: String, alias: String, c: Columns, deleted: Boolean): String = "INSERT INTO sync_log (tbl, pk, ts, device, deleted, seq, row) VALUES ('$table', ${pkJson(alias, c)}, " +
    "(SELECT clock FROM sync_state WHERE id = 0), (SELECT device FROM sync_state WHERE id = 0), ${if (deleted) 1 else 0}, " +
    "(SELECT lastSeq FROM sync_state WHERE id = 0), ${if (deleted) "NULL" else rowJson(alias, c)}) " +
    "ON CONFLICT (tbl, pk) DO UPDATE SET ts = excluded.ts, device = excluded.device, deleted = excluded.deleted, seq = excluded.seq, row = excluded.row;"

/**
 * Insert and update log the row only when its content differs from the logged one, so a refresh that rewrites the same rows sends nothing.
 * Delete logs before the row goes, so a parent's tombstone comes before its cascaded children's and a peer sees the parent first (ADR 0007);
 * it logs even while a peer's rows are applied: a delete there cascades to children the peer may never have had.
 */
internal fun triggerSql(t: SyncedTable, c: Columns): List<String> {
    val tag = triggerTag(t.name, c)
    val on = quoted(t.name)
    val changed = "NOT EXISTS (SELECT 1 FROM sync_log WHERE tbl = '${t.name}' AND pk = ${pkJson("NEW", c)} AND deleted = 0 AND row = ${rowJson("NEW", c)})"
    val started = "(SELECT applying FROM sync_state WHERE id = 0) IS NOT NULL"
    return listOf(
        "CREATE TRIGGER IF NOT EXISTS ${tag}_i AFTER INSERT ON $on WHEN $ACTIVE AND $changed${t.keepFor("NEW")} BEGIN $TICK $NEXT_SEQ ${logRow(t.name, "NEW", c, false)} END",
        "CREATE TRIGGER IF NOT EXISTS ${tag}_m AFTER UPDATE ON $on WHEN $ACTIVE AND ${pkJson("OLD", c)} != ${pkJson("NEW", c)}${t.keepFor("OLD")} BEGIN $TICK $NEXT_SEQ ${logRow(t.name, "OLD", c, true)} END",
        "CREATE TRIGGER IF NOT EXISTS ${tag}_u AFTER UPDATE ON $on WHEN $ACTIVE AND $changed${t.keepFor("NEW")} BEGIN $TICK $NEXT_SEQ ${logRow(t.name, "NEW", c, false)} END",
        "CREATE TRIGGER IF NOT EXISTS ${tag}_d BEFORE DELETE ON $on WHEN $started${t.keepFor("OLD")} BEGIN $TICK $NEXT_SEQ ${logRow(t.name, "OLD", c, true)} END",
    )
}

/**
 * Logs rows that have no entry yet (the first start of sync, or rows a table rebuild copied without triggers) at timestamp 1, so any real
 * edit wins over them; a table with a [SyncedTable.seedTime] is seeded at each row's own time, capped at now, so the later of two devices' rows wins.
 */
internal fun seedSql(t: SyncedTable, c: Columns): String = "INSERT INTO sync_log (tbl, pk, ts, device, deleted, seq, row) " +
    "SELECT '${t.name}', ${pkJson("R", c)}, ${t.seedTime?.let { "MAX(1, MIN(COALESCE($it, 1), $NOW_MILLIS))" } ?: "1"}, (SELECT device FROM sync_state WHERE id = 0), 0, ?1 + ROW_NUMBER() OVER (), ${rowJson("R", c)} " +
    "FROM ${quoted(t.name)} R WHERE NOT EXISTS (SELECT 1 FROM sync_log L WHERE L.tbl = '${t.name}' AND L.pk = ${pkJson("R", c)})${t.keepFor("R")}"

/**
 * The upsert of a peer's row JSON (bound to ?1) into [table]. Only the columns in [present] are written: a column the row lacks (an entry
 * the peer logged before the column existed) takes its default on insert and keeps the local value on update (#395).
 */
internal fun upsertSql(table: String, c: Columns, present: Set<String>): String {
    val written = c.all.filter { it in present }
    val cols = written.joinToString { quoted(it) }
    val values = written.joinToString { "json_extract(?1, '$.${quoted(it)}')" }
    val rest = written - c.pk.toSet()
    val onConflict = if (rest.isEmpty()) "DO NOTHING" else "DO UPDATE SET " + rest.joinToString { "${quoted(it)} = excluded.${quoted(it)}" }
    return "INSERT INTO ${quoted(table)} ($cols) VALUES ($values) ON CONFLICT (${c.pk.joinToString { quoted(it) }}) $onConflict"
}
