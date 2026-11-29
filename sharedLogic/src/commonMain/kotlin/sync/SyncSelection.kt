package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

/**
 * What one session exchanges: the tables this device sends and takes, whether now-playing travels both ways,
 * and the tables to pull in full ([refetchTypes] is what they come from).
 */
internal data class Selection(
    val tables: Set<String>,
    val handoff: Boolean,
    val refetch: Set<String> = emptySet(),
    val refetchTypes: Set<SyncType> = emptySet(),
) {
    companion object {
        val ALL = Selection(Tables.synced.map { it.name }.toSet(), handoff = true)
        val PAUSED = Selection(emptySet(), handoff = false)
    }
}

/**
 * This device's sync switches (ADR 0031): which types it syncs, whether sync is paused, whether handoff runs, and which types
 * each peer still owes in full because they were turned back on here. [SyncService] asks it what a session exchanges.
 */
public class SyncSelection internal constructor(
    private val library: Library,
    private val store: SyncStore,
    /** The other members of the group, to re-pull a type from when it is turned back on. */
    private val members: suspend () -> List<String>,
) {
    private val lock = Mutex()

    /**
     * Turns [type] on or off on this device. Turning it back on re-pulls its tables in full from every member at the next connection
     * and gives this device's log entries of them new numbers, so what changed here while it was off goes out too.
     */
    public suspend fun setSyncs(type: SyncType, on: Boolean) {
        if (on && !library.prefValue(type.onPref)) {
            val peers = members()
            lock.withLock {
                val m = library.prefValue(RefetchPref)
                library.set(RefetchPref, m + peers.associateWith { m[it].orEmpty() + type })
            }
            if (store.enabled()) store.renumber(type.tables.toSet())
        }
        library.set(type.onPref, on)
    }

    /** Whether handoff runs: sync on and not paused, with the Handoff type on. Off, it neither takes up a peer's playback nor stores this one's. */
    internal val handoff: Flow<Boolean> =
        combine(library.pref(SyncOnPref), library.pref(SyncType.HANDOFF.onPref), library.pref(SyncPausedPref)) { on, handoff, paused -> on && handoff && !paused }

    /** Pause, then each [SyncType]'s switch in order; a change means every session should start over. */
    internal val switches: Flow<List<Boolean>> =
        combine(listOf(library.pref(SyncPausedPref)) + SyncType.entries.map { library.pref(it.onPref) }) { it.toList() }

    /** What a session with [peer] exchanges now; its [Exchange.caughtUp] clears the types it re-pulled. */
    internal suspend fun exchange(peer: String): Exchange = Exchange(peer, current(peer))

    private suspend fun current(peer: String): Selection {
        if (library.prefValue(SyncPausedPref)) return Selection.PAUSED
        val on = SyncType.entries.filter { library.prefValue(it.onPref) }.toSet()
        val refetch = library.prefValue(RefetchPref)[peer].orEmpty() intersect on
        return Selection(on.flatMap { it.tables }.toSet() + Tables.alwaysSynced, SyncType.HANDOFF in on, refetch.flatMap { it.tables }.toSet(), refetch)
    }

    /** Drops what [peer] still owed, when it leaves the group. */
    internal suspend fun forget(peer: String) {
        lock.withLock { library.set(RefetchPref, library.prefValue(RefetchPref) - peer) }
    }

    internal inner class Exchange(private val peer: String, val selection: Selection) {
        private var cleared = selection.refetchTypes.isEmpty()

        /**
         * The peer sent everything it had: the types this exchange pulled in full are done with it, when [peerTables] (what the peer takes)
         * covered all of a type's tables. A peer with sync paused takes none, so it sent nothing of them.
         */
        suspend fun caughtUp(peerTables: Set<String>) {
            if (cleared) return
            val done = selection.refetchTypes.filter { peerTables.containsAll(it.tables) }.toSet()
            if (done.isEmpty()) return
            cleared = done.size == selection.refetchTypes.size
            lock.withLock {
                val left = library.prefValue(RefetchPref).let { m -> m + (peer to (m[peer].orEmpty() - done)) }
                library.set(RefetchPref, left.filterValues { it.isNotEmpty() })
            }
        }
    }
}
