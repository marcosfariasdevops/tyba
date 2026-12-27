package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.PooledConnection
import androidx.room.execSQL
import androidx.room.immediateTransaction
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxAckOrigin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncLogEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.compareTo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.decodeKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.semver
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.verifyExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.forgetFeedCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.flattenWorks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Clock

/** One row's latest change as it travels to a peer. */
@Serializable
public data class Change(
    val table: String,
    val pk: String,
    val ts: Long,
    val device: String,
    val deleted: Boolean,
    val row: String? = null,
    /** The sender's log position of this change. A parent sent ahead of its rows has one past its page's `upTo`, which is what the receiver keeps as its cursor. */
    val seq: Long = 0,
)

/** What [SyncStore.apply] did with a batch. */
public data class Applied(
    val applied: Int,
    val skipped: Int,
    val rejected: Int,
    val orphansRemoved: Int,
    // why: the lowest seq among changes rejected for a timestamp over a day ahead of this clock, so the cursor can stop before it; null when none
    val clockAheadSeq: Long? = null,
    /**
     * Changes that wait on a page that is not the last: a row whose parent is not here, and the deletion of a group, playlist or folder.
     * Not written, to be applied again with the next page.
     */
    val held: List<Change> = emptyList(),
)

/** Last writer wins: the later timestamp, then the greater device id, so every device picks the same row. */
internal fun newer(ch: Change, local: SyncLogEntry): Boolean = ch.ts > local.ts || (ch.ts == local.ts && ch.device > local.device)

private const val FOLLOW_STATES = "follow_states"
private const val WORK_SOURCES = "work_sources"

/** The home that the series [seriesId] of [source] came to at [atMillis] (ADR 0030). */
private class LaterHome(val source: String, val seriesId: String, val homeSource: String, val homeSeriesId: String, val atMillis: Long)

// why: the times differ between devices that read the same feed, and the next full read keeps the ones stored
private val FEED_TIMES = setOf("fetchedAtMillis", "firstSeenAtMillis")

/** The RSS feed whose row a peer changed [from] (null: it was not here) [to] something else than other times, null for any other change. */
private fun changedFeed(from: String?, to: String): String? {
    if (from == to) return null
    val row = parseRow(to)?.takeIf { it.stringValue("source") == RSS_SOURCE } ?: return null
    return if (from?.let(::parseRow)?.minus(FEED_TIMES) == row.minus(FEED_TIMES)) null else row.stringValue("creatorId")
}

private fun JsonObject.flag(name: String): Boolean = this[name]?.jsonPrimitive?.contentOrNull.let { it == "1" || it == "true" }

/** Positive when the peer's follow state wins: higher generation, then complete baseline, then later completed baseline time; 0 when equal, negative when the local row wins. */
private fun followStateComparison(incoming: String, local: String): Int = run {
    val a = rowParser.parseToJsonElement(incoming).jsonObject
    val b = rowParser.parseToJsonElement(local).jsonObject
    val ag = a["generation"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
    val bg = b["generation"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
    if (ag != bg) return@run ag.compareTo(bg)
    val ac = a.flag("baselineComplete")
    val bc = b.flag("baselineComplete")
    if (ac != bc) return@run if (ac) 1 else -1
    if (!ac) return@run 0
    val at = a["baselineAtMillis"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: Long.MIN_VALUE
    val bt = b["baselineAtMillis"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: Long.MIN_VALUE
    at.compareTo(bt)
}

internal fun SyncLogEntry.toChange(): Change = Change(tbl, pk, ts, device, deleted, row, seq)

private val rowParser = Json { ignoreUnknownKeys = true }

/**
 * The change log of device sync (ADR 0007) over the app's database: triggers record every change of a synced table,
 * [after] reads what a peer has not seen, and [apply] merges a peer's changes, last writer wins per row except
 * `follow_states` (higher generation, then a completed baseline, then the later baseline) and `inbox_events` (an acknowledgement
 * over a pending row, then the earlier acknowledgement; an undo follows the later write).
 */
public class SyncStore(private val db: TybaDatabase, private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() }) {
    private val dao get() = db.sync()

    /**
     * The tables of the types turned back on, from before their entries get new numbers ([renumber], [distrust]) until the type is turned off again.
     * A session that leaves them out, begun before the switch was stored, sends no further change: a later number would take the peer's cursor past them.
     */
    internal val returning: MutableStateFlow<Set<String>> = MutableStateFlow(emptySet())

    public suspend fun enabled(): Boolean = dao.state() != null

    public suspend fun deviceId(): String? = dao.state()?.device

    /**
     * Turns sync on for [deviceId] (idempotent), makes sure every synced table has current triggers and every row a log entry,
     * and merges same-named groups, playlists and folders already in the database (ADR 0007) and works joined in a row ([flattenWorks]).
     */
    public suspend fun start(deviceId: String) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val s = dao.state()
                if (s == null) {
                    dao.putState(SyncState(device = deviceId, clock = clock()))
                } else {
                    check(s.device == deviceId) { "This database already syncs as ${s.device}" }
                }
                installSync(syncSql())
                mergeSameNamed(this)
                flattenWorks(db)
            }
        }
    }

    private suspend fun seqBase(c: PooledConnection): Long = c.usePrepared("SELECT $SEQ_BASE") { st ->
        st.step()
        st.getLong(0)
    }

    private suspend fun syncCounter(c: PooledConnection) {
        c.execSQL("UPDATE sync_state SET lastSeq = MAX(lastSeq, (SELECT COALESCE(MAX(seq), 0) FROM sync_log)) WHERE id = 0")
    }

    private val columnCache = concurrentMap<String, Columns>()

    private suspend fun columns(c: PooledConnection, table: String): Columns = columnCache[table] ?: c.usePrepared("PRAGMA table_info(${quoted(table)})") { st ->
        val all = mutableListOf<String>()
        val pk = mutableListOf<Pair<Int, String>>()
        while (st.step()) {
            val name = st.getText(1)
            all += name
            st.getLong(5).toInt().takeIf { it > 0 }?.let { pk += it to name }
        }
        check(all.isNotEmpty()) { "No table $table" }
        Columns(all, pk.sortedBy { it.first }.map { it.second }.ifEmpty { listOf("rowid") })
    }.also { columnCache[table] = it }

    public suspend fun lastSeq(): Long = dao.lastSeq()

    public fun observeLastSeq(): kotlinx.coroutines.flow.Flow<Long> = dao.observeLastSeq()

    /** Changes after [seq], oldest first, leaving out those [peer] wrote itself (it has them or newer); only of [tables] when given. */
    public suspend fun after(seq: Long, peer: String, limit: Int = 200, tables: Set<String>? = null): List<Change> = when {
        tables == null -> dao.after(seq, peer, limit)
        tables.isEmpty() -> emptyList()
        else -> dao.afterIn(seq, peer, tables.toList(), limit)
    }.map { it.toChange() }

    /**
     * The parents the rows of [page] point at whose own entry [after] returns only past [page]. Those in [seen] are left out, and every
     * parent looked up is added to it. A group, playlist or folder is never among them: stored with only some of its children, a merge by name
     * in the middle of the pull would delete it and lose the others.
     */
    internal suspend fun parentsLoggedLater(page: List<Change>, peer: String, tables: Set<String>, seen: MutableSet<RowKey>): List<Change> {
        val upTo = page.last().seq
        return parentsOf(page).flatten().filter { it.table in tables && !mergesByName(it.table) && seen.add(it) }
            .mapNotNull { dao.entry(it.table, it.pk) }
            .filter { it.seq > upTo && !it.deleted && it.ts > 0 && it.device != peer }
            .map { it.toChange() }
    }

    /** The keys of the rows that each of [changes] points at, in the order of [changes]. */
    internal suspend fun parentsOf(changes: List<Change>): List<List<RowKey>> {
        val parents = List(changes.size) { mutableListOf<RowKey>() }
        val tables = changes.withIndex().filter { it.value.row != null }.groupBy { it.value.table }
        if (tables.isEmpty()) return parents
        db.useReaderConnection { c ->
            for ((table, rows) in tables) {
                val keys = parentKeys(c, table)
                if (keys.isEmpty()) continue
                val list = rows.joinToString(",", "[", "]") { it.value.row.orEmpty() }
                for (key in keys) {
                    val from = columns(c, key.parent).pk.map { pk -> "json_extract(J.value, '$.${quoted(key.from[key.to.indexOf(pk)])}')" }
                    c.usePrepared("SELECT J.key, json_array(${from.joinToString()}) FROM json_each(?1) J WHERE ${from.joinToString(" AND ") { "$it IS NOT NULL" }}") { st ->
                        st.bindText(1, list)
                        while (st.step()) parents[rows[st.getLong(0).toInt()].index] += RowKey(key.parent, st.getText(1))
                    }
                }
            }
        }
        return parents
    }

    /** How many changes of [tables] [after] would still return past [seq]. */
    public suspend fun count(seq: Long, peer: String, tables: Set<String>): Long = if (tables.isEmpty()) 0 else dao.countAfter(seq, peer, tables.toList())

    /**
     * A page of the full pull of [table]: its changes after [seq], whoever wrote them, of which about [left] remain.
     */
    internal suspend fun fullAfter(seq: Long, table: String, left: Long, limit: Int): List<Change> {
        // why: a table that fits a page costs its own entries by the key's index and the whole log by seq; one of many pages costs every entry of it per page by the key's index
        val page = if (left <= limit) dao.ofTable(seq, table, limit) else dao.afterIn(seq, EVERY_DEVICE, listOf(table), limit)
        return page.map { it.toChange() }
    }

    /** How many changes of [tables] a full pull still sends past [seq], whoever wrote them. */
    internal suspend fun countFull(seq: Long, tables: Set<String>): Long = if (tables.isEmpty()) 0 else dao.countOfTables(seq, tables.toList())

    public fun observeSize(): kotlinx.coroutines.flow.Flow<Long> = dao.observeSize()

    /** The rows this device holds of [table] that sync, without the ones its keep rule leaves on the device. */
    public suspend fun rows(table: String): Long {
        val t = Tables.synced.firstOrNull { it.name == table } ?: return 0
        return db.useReaderConnection { c ->
            c.usePrepared("SELECT COUNT(*) FROM ${quoted(t.name)} R WHERE 1${t.keepFor("R")}") { st ->
                st.step()
                st.getLong(0)
            }
        }
    }

    /**
     * Gives the log entries of [tables] new `seq` numbers past the newest, keeping their timestamps, so every peer's cursor
     * reaches them again (ADR 0007: a type turned back on sends what changed here while it was off). Last writer wins still decides.
     */
    public suspend fun renumber(tables: Set<String>) {
        if (tables.isEmpty()) return
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val base = seqBase(this)
                usePrepared("UPDATE sync_log SET seq = seq + ?1 WHERE tbl IN (SELECT value FROM json_each(?2))") { st ->
                    st.bindLong(1, base)
                    st.bindText(2, jsonList(tables))
                    st.step()
                }
                syncCounter(this)
            }
        }
    }

    /**
     * For a type turned back on after the tombstone lifetime (ADR 0007): this device's live entries of [tables] lose to any peer's row and are
     * not sent (timestamp 0), and its tombstones of them get new numbers so they still go out.
     */
    public suspend fun distrust(tables: Set<String>) {
        if (tables.isEmpty()) return
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                usePrepared("UPDATE sync_log SET ts = 0 WHERE deleted = 0 AND tbl IN (SELECT value FROM json_each(?1))") { st ->
                    st.bindText(1, jsonList(tables))
                    st.step()
                }
                val base = seqBase(this)
                usePrepared("UPDATE sync_log SET seq = seq + ?1 WHERE deleted = 1 AND tbl IN (SELECT value FROM json_each(?2))") { st ->
                    st.bindLong(1, base)
                    st.bindText(2, jsonList(tables))
                    st.step()
                }
                syncCounter(this)
            }
        }
    }

    /**
     * Settles the rows of [tables] whose entry is still distrusted or awaits review, once [peer]'s full pull of them is in (ADR 0007 and docs/library.md).
     * The pull carries every row the peer has, this device's own included, so a row [peer] wrote last and did not send was deleted by its
     * author and goes, without a tombstone, children first. Every other distrusted row (written here or by a third device) has no proof it
     * was deleted either way: it awaits the user's review ([review]), kept here and not sent, until [restore] or [discard]. A later peer's
     * full pull still removes the rows it wrote and no longer has. Returns how many rows went.
     */
    internal suspend fun settleDistrusted(tables: Set<String>, peer: String): Int {
        if (tables.isEmpty()) return 0
        return db.useWriterConnection { tx ->
            tx.immediateTransaction {
                withoutSyncDeletes {
                    var removed = 0
                    val synced = Tables.synced.filter { it.name in tables }
                    for (t in synced.asReversed()) {
                        val cols = columns(this, t.name)
                        val table = quoted(t.name)
                        usePrepared("DELETE FROM $table WHERE rowid IN (SELECT R.rowid FROM $table R JOIN sync_log L ON L.tbl = '${t.name}' AND L.pk = ${pkJson("R", cols)} WHERE ${unsettled("L.")} AND L.device = ?1)") { st ->
                            st.bindText(1, peer)
                            st.step()
                        }
                        removed += usePrepared("SELECT changes()") { st ->
                            st.step()
                            st.getLong(0).toInt()
                        }
                    }
                    // why: entries whose row a cascade already took, or that never had one here
                    for (t in synced) {
                        val cols = columns(this, t.name)
                        execSQL("DELETE FROM sync_log WHERE tbl = '${t.name}' AND ${unsettled("")} AND pk NOT IN (SELECT ${pkJson("R", cols)} FROM ${quoted(t.name)} R)")
                    }
                    usePrepared("UPDATE sync_log SET ts = $REVIEW_TS WHERE ${distrusted("")} AND tbl IN (SELECT value FROM json_each(?1))") { st ->
                        st.bindText(1, jsonList(tables))
                        st.step()
                    }
                    removed
                }
            }
        }
    }

    /** The rows that await the user's review (docs/library.md), by type, oldest entry first; empty when none. */
    public fun review(): kotlinx.coroutines.flow.Flow<List<ReviewRow>> = dao.observeReview().map { entries ->
        entries.mapNotNull { e -> typeOfTable[e.tbl]?.let { ReviewRow(it, RowKey(e.tbl, e.pk), e.device, label(e.row) ?: e.pk) } }
    }

    /**
     * Trusts the rows of [keys] that await review again: each gets this device's next tick and a new number, as a local edit would, so it
     * goes out to every peer (docs/library.md). A key that no longer awaits review is left alone.
     */
    public suspend fun restore(keys: Collection<RowKey>) {
        if (keys.isEmpty()) return
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                execSQL(TICK)
                for (k in keys) {
                    execSQL(NEXT_SEQ)
                    usePrepared(
                        "UPDATE sync_log SET ts = (SELECT clock FROM sync_state WHERE id = 0), device = (SELECT device FROM sync_state WHERE id = 0), " +
                            "seq = (SELECT lastSeq FROM sync_state WHERE id = 0) WHERE tbl = ?1 AND pk = ?2 AND ${inReview("")}",
                    ) { st ->
                        st.bindText(1, k.table)
                        st.bindText(2, k.pk)
                        st.step()
                    }
                }
            }
        }
    }

    /**
     * Deletes the rows of [keys] that await review, as the user would here: the triggers log a tombstone for each (and for the children its
     * delete cascades to), so the delete travels to every peer (docs/library.md). A key that no longer awaits review is left alone.
     */
    public suspend fun discard(keys: Collection<RowKey>) {
        if (keys.isEmpty()) return
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                for (k in keys) {
                    val pending = usePrepared("SELECT 1 FROM sync_log WHERE tbl = ?1 AND pk = ?2 AND ${inReview("")}") { st ->
                        st.bindText(1, k.table)
                        st.bindText(2, k.pk)
                        st.step()
                    }
                    if (!pending || Tables.synced.none { it.name == k.table }) continue
                    val cols = columns(this, k.table)
                    usePrepared("DELETE FROM ${quoted(k.table)} WHERE ${pkMatch(cols, prefix = "")}") { st ->
                        st.bindText(1, k.pk)
                        st.step()
                    }
                }
            }
        }
    }

    /**
     * Merges a peer's [changes] in one transaction: a change wins when its (timestamp, device) is greater than the logged one. There
     * are two exceptions, while the local log entry is not distrusted (timestamp 0, which loses as for other tables). In
     * `follow_states` a peer row wins on higher generation, then a completed baseline, then a later baseline. In `inbox_events` an
     * acknowledgement wins over a pending row and the earlier acknowledgement over the later; an undo follows the later write.
     * In `work_sources` the row that wins still takes the later home of the two (ADR 0030), so a new order does not undo a removal.
     * Rows are applied parents first; then same-named groups, playlists and folders are merged (ADR 0007), works joined on both sides get one
     * home ([flattenWorks]), and rows left without their
     * parent (deleted meanwhile, or never held on this device) are removed without being logged, so they are not sent back as deletions.
     * On a page that is not [last], rows left without their parent are taken back out the same way and returned in [Applied.held] for the
     * next page, and nothing is merged, since a merge could delete a parent that a later page's children need. A deletion of a group,
     * playlist or folder waits there too: when a same-named row takes its place here, the merge moves the children the peer never had.
     */
    public suspend fun apply(changes: List<Change>, last: Boolean = true): Applied = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val self = checkNotNull(dao.state()) { "Sync is not started" }
            execSQL("PRAGMA defer_foreign_keys = ON")
            execSQL("UPDATE sync_state SET applying = 1 WHERE id = 0")
            var applied = 0
            var skipped = 0
            var rejected = 0
            var clockAhead: Long? = null
            var newest = self.clock
            val written = mutableMapOf<Pair<String, String>, Change>()
            val waiting = mutableListOf<Change>()
            val homes = mutableListOf<LaterHome>()
            val known = changes.filter { Tables.applyRank(it.table) != null }
            val ordered = known
                .groupBy { it.table to it.pk }.values.map { same -> same.maxWith(compareBy<Change>({ it.ts }, { it.device })) }
                // why: a deletion of a same-named row after the rows it may merge into, and the smallest id first, so a survivor that goes too is gone by then
                .sortedWith(compareBy<Change>({ Tables.applyRank(it.table) }, { mergeableDeletion(it) ?: Long.MIN_VALUE }, { it.seq }))
            rejected += changes.size - known.size
            for (ch in ordered) {
                if (ch.ts > clock() + MAX_FUTURE_MILLIS) {
                    rejected++
                    clockAhead = minOf(clockAhead ?: ch.seq, ch.seq)
                    continue
                }
                val cols = columns(this, ch.table)
                // why: a key a peer wrote that this build cannot read rejects the row; whatever the read throws on it is that row's failure, so it does not end the batch or the session before its cursor moves; a cancellation is not caught
                val pk = runCatchingContained { normalizedPk(this, cols, ch.pk) }.getOrNull()
                if (pk == null) {
                    rejected++
                    continue
                }
                val local = dao.entry(ch.table, pk)
                if (!ch.deleted && ch.table == "inbox_events" && olderInboxGeneration(this, ch.row)) {
                    skipped++
                    continue
                }
                val home = if (ch.table == WORK_SOURCES) laterHome(ch, local) else null
                val inbox = if (ch.table == "inbox_events" && local != null && local.ts > 0) inboxChangeDecision(ch, local) else null
                val follow = if (ch.table == FOLLOW_STATES && !ch.deleted && (local == null || local.ts > 0)) {
                    currentRow(this, ch.table, cols, pk)?.let { current ->
                        runCatchingContained { followStateComparison(ch.row ?: "{}", current) }.getOrNull()
                    }
                } else {
                    null
                }
                if (inbox == false || (follow != null && follow < 0)) {
                    skipped++
                    continue
                }
                if (local != null && !newer(ch, local) && inbox != true && (follow == null || follow <= 0)) {
                    skipped++
                    home?.let { homes += it }
                    // why: the peer deleted a row this device edited later; the cascade's child tombstones that follow would empty it, so its children are logged anew to win over them
                    if (ch.deleted && !local.deleted) relogChildren(this, ch.table, pk)
                    continue
                }
                if (!accepts(this, ch, pk)) {
                    rejected++
                    continue
                }
                // why: accepts() vets the claimed key, but the upsert writes the key columns from the row, so the two must agree
                if (!ch.deleted && rowKey(this, cols, ch.row ?: "{}") != pk) {
                    rejected++
                    continue
                }
                val mergeable = if (local?.deleted == false) mergeableDeletion(ch) else null
                if (mergeable != null) {
                    // why: a peer interrupted in the middle of a pull may have merged the row with only some of its children (#2068), and deleting it
                    // here would take the others; the merge below moves them instead. Only the last page tells whether the row it merges into is here
                    if (!last) {
                        waiting += ch
                        continue
                    }
                    if (mergesAway(this, ch.table, mergeable)) {
                        skipped++
                        continue
                    }
                }
                val row = if (ch.deleted) {
                    usePrepared("DELETE FROM ${quoted(ch.table)} WHERE ${pkMatch(cols, prefix = "")}") { st ->
                        st.bindText(1, pk)
                        st.step()
                    }
                    null
                } else {
                    val present = runCatching { rowParser.parseToJsonElement(ch.row ?: "{}").jsonObject.keys }.getOrNull()
                    if (present == null) {
                        rejected++
                        continue
                    }
                    // why: a row that breaks a unique index other than the key (or a NOT NULL) is skipped, not fatal to the batch
                    val wrote = runCatchingContained {
                        usePrepared(upsertSql(ch.table, cols, present)) { st ->
                            st.bindText(1, ch.row ?: "{}")
                            st.step()
                        }
                        if (ch.table == FEED_ITEMS) composeFeedTexts(cols, pk)
                    }.isSuccess
                    val stored = if (wrote) currentRow(this, ch.table, cols, pk) else null
                    if (stored == null) {
                        rejected++
                        continue
                    }
                    if (ch.table == FEED_ITEMS) changedFeed(local?.row, stored)?.let { forgetFeedCheck(db.textVariants(), it) }
                    stored
                }
                home?.let { homes += it }
                execSQL(NEXT_SEQ)
                usePrepared(
                    "INSERT INTO sync_log (tbl, pk, ts, device, deleted, seq, row) VALUES (?1, ?2, ?3, ?4, ?5, (SELECT lastSeq FROM sync_state WHERE id = 0), ?6) " +
                        "ON CONFLICT (tbl, pk) DO UPDATE SET ts = excluded.ts, device = excluded.device, deleted = excluded.deleted, seq = excluded.seq, row = excluded.row",
                ) { st ->
                    st.bindText(1, ch.table)
                    st.bindText(2, pk)
                    st.bindLong(3, ch.ts)
                    st.bindText(4, ch.device)
                    st.bindLong(5, if (ch.deleted) 1 else 0)
                    if (row == null) st.bindNull(6) else st.bindText(6, row)
                    st.step()
                }
                newest = maxOf(newest, ch.ts)
                written[ch.table to pk] = ch
                applied++
            }
            // why: with the triggers off, so an orphan is dropped quietly instead of logging a newer tombstone that would travel back to the peer
            val removed = removeOrphans(this, written.filterValues { !it.deleted }.keys)
            val orphansRemoved = if (last) removed.size else 0
            val orphans = if (last) emptyList() else removed.mapNotNull { written[it] }
            applied -= orphans.size
            usePrepared("UPDATE sync_state SET applying = 0, clock = MAX(clock, ?1) WHERE id = 0") { st ->
                st.bindLong(1, newest)
                st.step()
            }
            // why: with the triggers on, since a row that takes its home from one side and the rest from the other is new to both
            for (h in homes) db.workSources().setLaterHome(h.source, h.seriesId, h.homeSource, h.homeSeriesId, h.atMillis)
            // why: after the peer's rows and with the triggers on, so a same-named row it brought is merged here and the merge travels back
            if (last) {
                mergeSameNamed(this)
                flattenWorks(db)
            }
            Applied(applied, skipped, rejected, orphansRemoved, clockAhead, orphans + waiting)
        }
    }

    /** The later home of the two rows of a source, whichever row wins; null when one is deleted, the local one is distrusted or the homes are as old. */
    private fun laterHome(ch: Change, local: SyncLogEntry?): LaterHome? {
        if (ch.deleted || local == null || local.deleted || local.ts <= 0) return null
        val rows = listOfNotNull(ch.row, local.row).mapNotNull { row -> parseRow(row)?.let(::homeIn) }
        return if (rows.size == 2 && rows[0].atMillis != rows[1].atMillis) rows.maxBy { it.atMillis } else null
    }

    private fun homeIn(row: JsonObject): LaterHome? {
        return LaterHome(
            row.stringValue("source") ?: return null,
            row.stringValue("seriesId") ?: return null,
            row.stringValue("homeSource") ?: return null,
            row.stringValue("homeSeriesId") ?: return null,
            row.longValue("homeAtMillis") ?: return null,
        )
    }

    private suspend fun olderInboxGeneration(c: PooledConnection, row: String?): Boolean {
        val obj = row?.let(::parseRow) ?: return false
        val source = obj.stringValue("subSource") ?: return false
        val creatorId = obj.stringValue("subCreatorId") ?: return false
        val generation = obj.intValue("generation") ?: return false
        val local = c.usePrepared("SELECT generation FROM follow_states WHERE source = ?1 AND creatorId = ?2") { st ->
            st.bindText(1, source)
            st.bindText(2, creatorId)
            if (st.step()) st.getLong(0).toInt() else null
        } ?: return false
        return generation < local
    }

    private fun inboxChangeDecision(ch: Change, local: SyncLogEntry): Boolean? {
        if (local.deleted || ch.deleted) return null
        val incoming = ch.row?.let(::parseRow) ?: return null
        val have = local.row?.let(::parseRow) ?: return null
        val incomingAck = incoming.longValue("ackAtMillis")
        val localAck = have.longValue("ackAtMillis")
        val incomingOrigin = incoming.stringValue("ackOrigin")
        val localOrigin = have.stringValue("ackOrigin")
        val undone = InboxAckOrigin.UNDONE.name
        val incomingUndone = incomingAck == null && incomingOrigin == undone
        val localUndone = localAck == null && localOrigin == undone
        return when {
            incomingAck != null && (localAck == null || incomingAck < localAck) -> if (localUndone) null else true
            incomingAck == null && localAck != null -> if (incomingUndone) null else false
            incomingAck == null && localAck == null && localUndone && !incomingUndone -> false
            incomingAck != null && localAck != null && incomingAck > localAck -> false
            else -> null
        }
    }

    /** Logs the rows of every synced table that point at the row of [table] keyed [pk] anew, with this device's next tick and new numbers. */
    private suspend fun relogChildren(c: PooledConnection, table: String, pk: String) {
        val parent = columns(c, table)
        for (t in Tables.synced) {
            val keys = c.usePrepared("SELECT id, \"from\", \"to\" FROM pragma_foreign_key_list(?1) WHERE \"table\" = ?2") { st ->
                st.bindText(1, t.name)
                st.bindText(2, table)
                buildList { while (st.step()) add(Triple(st.getLong(0), st.getText(1), st.getText(2))) }
            }.groupBy({ it.first }, { it.second to it.third })
            if (keys.isEmpty()) continue
            val cols = columns(c, t.name)
            for (pairs in keys.values) {
                c.execSQL(TICK)
                val base = seqBase(c)
                val joins = pairs.joinToString("") { (from, to) -> " AND R.${quoted(to)} = C.${quoted(from)}" }
                c.usePrepared(
                    "INSERT INTO sync_log (tbl, pk, ts, device, deleted, seq, row) SELECT '${t.name}', ${pkJson("C", cols)}, " +
                        "(SELECT clock FROM sync_state WHERE id = 0), (SELECT device FROM sync_state WHERE id = 0), 0, ?2 + ROW_NUMBER() OVER (), ${rowJson("C", cols)} " +
                        "FROM ${quoted(t.name)} C WHERE EXISTS (SELECT 1 FROM ${quoted(table)} R WHERE ${pkMatch(parent)}$joins)${t.keepFor("C")} " +
                        "ON CONFLICT (tbl, pk) DO UPDATE SET ts = excluded.ts, device = excluded.device, deleted = 0, seq = excluded.seq, row = excluded.row",
                ) { st ->
                    st.bindText(1, pk)
                    st.bindLong(2, base)
                    st.step()
                }
                syncCounter(c)
            }
        }
    }

    private suspend fun currentRow(c: PooledConnection, table: String, cols: Columns, pk: String): String? = c.usePrepared("SELECT ${rowJson("R", cols)} FROM ${quoted(table)} R WHERE ${pkMatch(cols)}") { st ->
        st.bindText(1, pk)
        if (st.step()) st.getText(0) else null
    }

    private suspend fun normalizedPk(c: PooledConnection, cols: Columns, pk: String): String {
        val parts = Json.parseToJsonElement(pk).jsonArray
        require(parts.size == cols.pk.size) { "Key $pk does not fit ${cols.pk}" }
        return c.usePrepared("SELECT json_array(" + cols.pk.indices.joinToString { "json_extract(?1, '$[$it]')" } + ")") { st ->
            st.bindText(1, pk)
            st.step()
            st.getText(0)
        }
    }

    private suspend fun rowKey(c: PooledConnection, cols: Columns, row: String): String? = c.usePrepared("SELECT json_array(" + cols.pk.joinToString { "json_extract(?1, '$.${quoted(it)}')" } + ")") { st ->
        st.bindText(1, row)
        st.step()
        st.getText(0)
    }

    // why: every FK cascades, so a delete leaves no orphan and only a row the batch wrote can lack its parent; checking those rows by key costs a page, not a scan of each table
    private suspend fun removeOrphans(c: PooledConnection, written: Collection<Pair<String, String>>): List<Pair<String, String>> {
        val orphans = written.filter { (table, pk) -> orphaned(c, table, pk) }
        for ((table, pk) in orphans) {
            c.usePrepared("DELETE FROM ${quoted(table)} WHERE ${pkMatch(columns(c, table), prefix = "")}") { st ->
                st.bindText(1, pk)
                st.step()
            }
            c.usePrepared("DELETE FROM sync_log WHERE tbl = ?1 AND pk = ?2") { st ->
                st.bindText(1, table)
                st.bindText(2, pk)
                st.step()
            }
        }
        return orphans
    }

    /** Whether the row of [table] keyed [pk] points at a parent that is not there; a key with a null column points at nothing, as SQLite reads it. */
    private suspend fun orphaned(c: PooledConnection, table: String, pk: String): Boolean = parentKeys(c, table).any { key ->
        val notNull = key.from.joinToString("") { " AND C.${quoted(it)} IS NOT NULL" }
        val match = key.from.zip(key.to).joinToString(" AND ") { (from, to) -> "P.${quoted(to)} = C.${quoted(from)}" }
        c.usePrepared("SELECT 1 FROM ${quoted(table)} C WHERE ${pkMatch(columns(c, table), prefix = "C.")}$notNull AND NOT EXISTS (SELECT 1 FROM ${quoted(key.parent)} P WHERE $match)") { st ->
            st.bindText(1, pk)
            st.step()
        }
    }

    private val parentKeyCache = concurrentMap<String, List<ParentKey>>()

    private suspend fun parentKeys(c: PooledConnection, table: String): List<ParentKey> = parentKeyCache[table] ?: c.usePrepared(
        "SELECT id, \"table\", \"from\", \"to\" FROM pragma_foreign_key_list(?1) ORDER BY id, seq",
    ) { st ->
        st.bindText(1, table)
        buildList { while (st.step()) add(Triple(st.getLong(0), st.getText(1), st.getText(2) to st.getText(3))) }
    }.groupBy { it.first }.values.map { cols -> ParentKey(cols.first().second, cols.map { it.third.first }, cols.map { it.third.second }) }.also { parentKeyCache[table] = it }

    /** Rows a paired device may not decide for this one: device settings, a repo key other than the pinned one, an extension its pinned repo did not sign. */
    private suspend fun accepts(c: PooledConnection, ch: Change, pk: String): Boolean {
        val key = Json.parseToJsonElement(pk).jsonArray
        return when (ch.table) {
            "settings" -> !key[0].jsonPrimitive.content.startsWith(io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX)

            "repos" -> {
                val url = key[0].jsonPrimitive.content
                if (url == io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO) return false
                if (ch.deleted) return true
                val pinned = repoKey(c, url) ?: return true
                pinned == ch.row?.let { rowParser.parseToJsonElement(it).jsonObject["publicKey"]?.jsonPrimitive?.contentOrNull }
            }

            "extensions" -> {
                // why: a manual install stays on its device (ADR 0007), so a peer's row or deletion for its id is ignored
                val local = c.usePrepared("SELECT 1 FROM extensions WHERE id = ?1 AND repoUrl = ?2") { st ->
                    st.bindText(1, key[0].jsonPrimitive.content)
                    st.bindText(2, io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LOCAL_REPO)
                    st.step()
                }
                if (local) return false
                if (ch.deleted) return true
                val row = ch.row?.let { rowParser.parseToJsonElement(it).jsonObject } ?: return false
                signed(c, row) && followsInstallRules(c, row, key[0].jsonPrimitive.content)
            }

            // why: a removed device stays removed until it is paired again, so a rename or hello on a member that missed the removal cannot re-admit it
            "sync_devices" -> ch.deleted || !c.usePrepared("SELECT 1 FROM sync_removed WHERE id = ?1") { st ->
                st.bindText(1, key[0].jsonPrimitive.content)
                st.step()
            }

            else -> true
        }
    }

    // why: the same rules as checkInstall (extension/Trust.kt), minus domain approval, which a paired device already gave (ADR 0007); keep the two in step
    private suspend fun followsInstallRules(c: PooledConnection, row: JsonObject, id: String): Boolean {
        fun text(k: String) = row[k]?.jsonPrimitive?.contentOrNull
        val manifest = runCatching { lenientJson.decodeFromString<Manifest>(text("manifest").orEmpty()) }.getOrNull() ?: return false
        if (manifest.id != id || text("id") != id || text("version") != manifest.version) return false
        val installed = c.usePrepared("SELECT repoUrl, version FROM extensions WHERE id = ?1") { st ->
            st.bindText(1, id)
            if (st.step()) st.getText(0) to st.getText(1) else null
        } ?: return true
        return runCatching { installed.first == text("repoUrl") && semver(manifest.version) >= semver(installed.second) }.getOrDefault(false)
    }

    private suspend fun repoKey(c: PooledConnection, url: String): String? = c.usePrepared("SELECT publicKey FROM repos WHERE url = ?1") { st ->
        st.bindText(1, url)
        if (st.step()) st.getText(0) else null
    }

    private suspend fun signed(c: PooledConnection, row: JsonObject): Boolean {
        fun text(k: String) = row[k]?.jsonPrimitive?.contentOrNull
        val repo = text("repoUrl") ?: return false
        val key = repoKey(c, repo) ?: return false
        val manifest = text("manifest")
        val code = text("code")
        val signature = text("signature")
        return runCatching {
            verifyExtension(decodeKey(key), checkNotNull(manifest).encodeToByteArray(), checkNotNull(code).encodeToByteArray(), checkNotNull(signature))
        }.isSuccess
    }

    /** Drops tombstones older than [maxAgeMillis]; a device away longer can bring back a row deleted meanwhile. */
    public suspend fun prune(maxAgeMillis: Long = TOMBSTONE_MAX_AGE_MILLIS) {
        dao.dropTombstones(clock() - maxAgeMillis)
    }

    internal suspend fun logged(table: String, pk: String): SyncLogEntry? = dao.entry(table, pk)
}

/** Leaves out no device's changes, since no device id is empty. */
private const val EVERY_DEVICE = ""

private fun jsonList(values: Set<String>): String = kotlinx.serialization.json.JsonArray(values.map { kotlinx.serialization.json.JsonPrimitive(it) }).toString()

private fun parseRow(row: String): JsonObject? = runCatching { rowParser.parseToJsonElement(row).jsonObject }.getOrNull()

private fun JsonObject.stringValue(name: String): String? = this[name]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }

private fun JsonObject.longValue(name: String): Long? = stringValue(name)?.toLongOrNull()

private fun JsonObject.intValue(name: String): Int? = stringValue(name)?.toIntOrNull()

/** A foreign key: [from] columns of the child that must match [to] columns of [parent]. */
private class ParentKey(val parent: String, val from: List<String>, val to: List<String>)

/** A distrusted live entry (ADR 0007); [prefix] is the log's alias with its dot, or empty. */
private fun distrusted(prefix: String): String = "${prefix}deleted = 0 AND ${prefix}ts = 0"

/** A live entry that awaits the user's review (docs/library.md). */
private fun inReview(prefix: String): String = "${prefix}deleted = 0 AND ${prefix}ts = $REVIEW_TS"

/** A live entry that is distrusted or awaits review: kept here and never sent. */
private fun unsettled(prefix: String): String = "${prefix}deleted = 0 AND ${prefix}ts IN (0, $REVIEW_TS)"

/** The timestamp of a row that awaits review (docs/library.md): below every real one, so any peer's row wins, and never sent (only ts > 0 is). */
internal const val REVIEW_TS: Long = -1

/** A synced row: its table and its primary key as a JSON array. */
public data class RowKey(val table: String, val pk: String)

/**
 * A row this device could not tell was deleted elsewhere after its [type] was off past the tombstone lifetime (docs/library.md): kept here and not
 * sent until the user restores or deletes it. [device] wrote it last (this device's id, or a third device's); [label] names it for the list.
 */
public data class ReviewRow(val type: SyncType, val key: RowKey, val device: String, val label: String)

private val typeOfTable: Map<String, SyncType> = Tables.byType.flatMap { (type, tables) -> tables.map { it to type } }.toMap()

private val labelKeys = listOf("title", "name", "creatorName", "url", "key", "itemId", "id")

/** A readable name for a logged row: its first non-blank title-like column; null when it has none. */
private fun label(row: String?): String? {
    val o = row?.let { runCatching { rowParser.parseToJsonElement(it).jsonObject }.getOrNull() } ?: return null
    return labelKeys.firstNotNullOfOrNull { k -> (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } }
}

// why: a peer's timestamp raises this device's clock for good, so one far in the future would make every later local edit lose
internal const val MAX_FUTURE_MILLIS: Long = 24L * 60 * 60 * 1000

public const val TOMBSTONE_MAX_AGE_MILLIS: Long = 90L * 24 * 60 * 60 * 1000
