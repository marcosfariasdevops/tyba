package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val refetchJson = Json { ignoreUnknownKeys = true }
private val typesByPeer = MapSerializer(String.serializer(), SetSerializer(String.serializer()))

/** The types to pull in full from each peer, by its id: turned back on here, and not yet received from it since. */
internal val RefetchPref: Pref<Map<String, Set<SyncType>>> = Pref(
    "device.sync.refetch",
    PrefScope.DEVICE,
    emptyMap(),
    { m -> refetchJson.encodeToString(typesByPeer, m.mapValues { (_, types) -> types.map { it.name }.toSet() }) },
    { s -> runCatching { refetchJson.decodeFromString(typesByPeer, s) }.getOrNull()?.mapValues { (_, names) -> names.mapNotNull { n -> SyncType.entries.firstOrNull { it.name == n } }.toSet() } },
)

private val progressByPeer = MapSerializer(String.serializer(), MapSerializer(String.serializer(), Long.serializer()))

/** Per peer id and table, the last `seq` of the full pull from that peer already stored here, so an interrupted full pull resumes. */
internal val RefetchFromPref: Pref<Map<String, Map<String, Long>>> = Pref(
    "device.sync.refetch.from",
    PrefScope.DEVICE,
    emptyMap(),
    { m -> refetchJson.encodeToString(progressByPeer, m) },
    { s -> runCatching { refetchJson.decodeFromString(progressByPeer, s) }.getOrNull() },
)

private val timeByType = MapSerializer(String.serializer(), Long.serializer())

/** When each type was turned off on this device, by [SyncType.name]; read when it is turned back on (ADR 0007). */
internal val SyncOffSincePref: Pref<Map<String, Long>> = Pref(
    "device.sync.offSince",
    PrefScope.DEVICE,
    emptyMap(),
    { m -> refetchJson.encodeToString(timeByType, m) },
    { s -> runCatching { refetchJson.decodeFromString(timeByType, s) }.getOrNull() },
)

/**
 * What one session exchanges: the tables this device sends and takes, whether now-playing travels both ways,
 * and the tables to pull in full ([refetchTypes] is what they come from).
 */
internal data class Selection(
    val tables: Set<String>,
    val handoff: Boolean,
    val refetch: Set<String> = emptySet(),
    val refetchTypes: Set<SyncType> = emptySet(),
    /** Per table of [refetch], the last `seq` of its full pull already stored. */
    val fullFrom: Map<String, Long> = emptyMap(),
) {
    companion object {
        val ALL = Selection(Tables.synced.map { it.name }.toSet(), handoff = true)
        val PAUSED = Selection(emptySet(), handoff = false)
    }
}

/**
 * This device's sync switches (ADR 0007): which types it syncs, whether sync is paused, whether handoff runs, and which types
 * each peer still owes in full because they were turned back on here. [SyncService] asks it what a session exchanges.
 */
public class SyncSelection internal constructor(
    private val prefs: PrefStore,
    private val clock: () -> Long,
    private val store: SyncStore,
    /** The other members of the group, to re-pull a type from when it is turned back on. */
    private val members: suspend () -> List<String>,
) {
    private val lock = Mutex()

    /** One switch at a time: each reads what the one before it stored. */
    private val switching = Mutex()

    /**
     * Turns [type] on or off on this device. Turning it back on re-pulls its tables in full from every member at the next connection.
     * After a short time off, this device's log entries of them get new numbers, so what changed here while it was off goes out too.
     * After longer than the tombstone lifetime, or with no recorded off time, its copy is distrusted instead (ADR 0007): its rows lose
     * to any peer's and are not sent; the first full pull removes those its peer wrote and no longer has, and the rest await the user's
     * review, still unsent (docs/library.md). Its own deletions still go out.
     */
    public suspend fun setSyncs(type: SyncType, on: Boolean): Unit = switching.withLock {
        // why: a switch left half way would leave the type on with an old session free to pass its rows over, or lose since when it was off
        withContext(NonCancellable) {
            val wasOn = prefs.prefValue(type.onPref)
            when {
                on && !wasOn -> turnOn(type)
                !on -> turnOff(type, wasOn)
            }
        }
    }

    private suspend fun turnOn(type: SyncType) {
        val tables = type.tables.toSet()
        store.returning.update { it + tables }
        var turnedOn = false
        try {
            val peers = members()
            val since = lock.withLock {
                val m = prefs.prefValue(RefetchPref)
                val from = prefs.prefValue(RefetchFromPref)
                prefs.set(RefetchFromPref, from.mapValues { (_, t) -> t - tables }.filterValues { it.isNotEmpty() })
                prefs.set(RefetchPref, m + peers.associateWith { m[it].orEmpty() + type })
                val off = prefs.prefValue(SyncOffSincePref)
                prefs.set(SyncOffSincePref, off - type.name)
                off[type.name]
            }
            val long = since == null || clock() - since > TOMBSTONE_MAX_AGE_MILLIS
            if (store.enabled()) {
                if (long) store.distrust(tables) else store.renumber(tables)
            }
            prefs.set(type.onPref, true)
            turnedOn = true
        } finally {
            // why: a switch that failed leaves the type off, and the sessions as they are go on
            if (!turnedOn) store.returning.update { it - tables }
        }
    }

    private suspend fun turnOff(type: SyncType, wasOn: Boolean) {
        if (wasOn) {
            lock.withLock {
                val off = prefs.prefValue(SyncOffSincePref)
                if (type.name !in off) prefs.set(SyncOffSincePref, off + (type.name to clock()))
            }
        }
        // why: before the switch is stored, or a session that begins without the type could wait for good
        store.returning.update { it - type.tables.toSet() }
        prefs.set(type.onPref, false)
    }

    /** Whether handoff runs: sync on and not paused, with the Handoff type on. Off, it neither takes up a peer's playback nor stores this one's. */
    internal val handoff: Flow<Boolean> =
        combine(prefs.pref(SyncOnPref), prefs.pref(SyncType.HANDOFF.onPref), prefs.pref(SyncPausedPref)) { on, handoff, paused -> on && handoff && !paused }

    /** Pause, then each [SyncType]'s switch in order; a change means every session should start over. */
    internal val switches: Flow<List<Boolean>> =
        combine(listOf(prefs.pref(SyncPausedPref)) + SyncType.entries.map { prefs.pref(it.onPref) }) { it.toList() }

    /** What a session with [peer] exchanges now; its [Exchange.caughtUp] clears the types it re-pulled. */
    internal suspend fun exchange(peer: String): Exchange = Exchange(peer, current(peer))

    private suspend fun current(peer: String): Selection {
        if (prefs.prefValue(SyncPausedPref)) return Selection.PAUSED
        val on = SyncType.entries.filter { prefs.prefValue(it.onPref) }.toSet()
        val refetch = prefs.prefValue(RefetchPref)[peer].orEmpty() intersect on
        val tables = refetch.flatMap { it.tables }.toSet()
        val from = prefs.prefValue(RefetchFromPref)[peer].orEmpty().filterKeys { it in tables }
        return Selection(on.flatMap { it.tables }.toSet() + Tables.alwaysSynced, SyncType.HANDOFF in on, tables, refetch, from)
    }

    /** Drops what [peer] still owed, when it leaves the group. */
    internal suspend fun forget(peer: String) {
        lock.withLock {
            prefs.set(RefetchPref, prefs.prefValue(RefetchPref) - peer)
            prefs.set(RefetchFromPref, prefs.prefValue(RefetchFromPref) - peer)
        }
    }

    internal inner class Exchange(private val peer: String, val selection: Selection) {
        private var cleared = selection.refetchTypes.isEmpty()

        /** Stores that the full pull of [table] from the peer reached [seq], so the next session starts after it. */
        suspend fun progressed(table: String, seq: Long) {
            lock.withLock {
                val all = prefs.prefValue(RefetchFromPref)
                val mine = all[peer].orEmpty()
                prefs.set(RefetchFromPref, all + (peer to (mine + (table to maxOf(mine[table] ?: 0L, seq)))))
            }
        }

        /**
         * The peer sent everything it had: the types this exchange pulled in full are done with it, when [peerTables] (what the peer takes)
         * covered all of a type's tables. A peer with sync paused takes none, so it sent nothing of them. Rows of those types still
         * distrusted after the pull go when the peer wrote them, and await the user's review otherwise (ADR 0007 and docs/library.md). A later peer's
         * catch-up removes the rows under review that it wrote and no longer has.
         */
        suspend fun caughtUp(peerTables: Set<String>) {
            if (cleared) return
            val done = selection.refetchTypes.filter { peerTables.containsAll(it.tables) }.toSet()
            if (done.isEmpty()) return
            cleared = done.size == selection.refetchTypes.size
            lock.withLock {
                val left = prefs.prefValue(RefetchPref).let { m -> m + (peer to (m[peer].orEmpty() - done)) }
                prefs.set(RefetchPref, left.filterValues { it.isNotEmpty() })
                val all = prefs.prefValue(RefetchFromPref)
                val kept = all[peer].orEmpty() - done.flatMap { it.tables }.toSet()
                prefs.set(RefetchFromPref, (all + (peer to kept)).filterValues { it.isNotEmpty() })
            }
            store.settleDistrusted(done.flatMap { it.tables }.toSet(), peer)
        }
    }
}
