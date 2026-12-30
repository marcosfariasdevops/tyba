package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * How a peer stands, for the Devices list, a device's page and the tray: one classification, the UI only picks wording.
 * [PAUSED] is never a peer's own state, see [SyncOverview.stateOf]; [LAST_SEEN]: not connected, but it has been seen before.
 */
public enum class PeerState { PAUSED, PROBLEM, SYNCING, CONNECTED, LAST_SEEN, UNREACHABLE, NEVER_SEEN }

/**
 * One peer in [SyncOverview]. [lastSeenAtMillis]: the latest sign of the peer, whether a connection to it started or ended, it answered
 * or a batch from it was applied; [lastSyncAtMillis]: when a batch from it was last applied. [toSend]: changes of this device it has not
 * been sent yet; null before it connected in this run.
 */
public data class PeerOverview(
    val device: SyncDevice,
    val status: PeerStatus,
    val lastSeenAtMillis: Long?,
    val lastSyncAtMillis: Long?,
    val toSend: Long?,
    /** Tunnels this peer has open through this device now (ADR 0007). */
    val tunnels: Int = 0,
    /** The peer lets this device stream through it now. */
    val relays: Boolean = false,
    /** What its connections told about it; [PeerDetails.sent] and [PeerDetails.received] count the connection open now, if one is. */
    val details: PeerDetails = PeerDetails(),
) {
    /** Never [PeerState.PAUSED]: pausing is this device's, not the peer's. */
    val state: PeerState
        get() = when {
            status.problem != null -> PeerState.PROBLEM
            status.connected && (status.toReceive > 0 || (toSend ?: 0) > 0) -> PeerState.SYNCING
            status.connected -> PeerState.CONNECTED
            lastSeenAtMillis != null -> PeerState.LAST_SEEN
            status.unreachable -> PeerState.UNREACHABLE
            else -> PeerState.NEVER_SEEN
        }
}

/**
 * Everything this device knows about each paired peer (ADR 0007 and docs/sync.md): what is stored ([io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer], [LastSeenPref],
 * [PeerDetailsPref]) and what lives only while a connection does (status, offers, counts, tunnels, what it plays). The service reports
 * what happens to a connection; this turns it into the peers' part of [SyncOverview] and forgets a peer in one call.
 */
internal class PeerRecords(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val clock: () -> Long,
    private val store: SyncStore,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val dao get() = db.sync()
    private val lock = Mutex()

    // why: the writes that follow a message must not hold up reading the next one, so they run here; [idle] waits for them
    private val writesJob = SupervisorJob()
    private val writes = CoroutineScope(ioDispatcher + writesJob)

    private val _status = MutableStateFlow<Map<String, PeerStatus>>(emptyMap())
    val status: StateFlow<Map<String, PeerStatus>> = _status.asStateFlow()
    private val _offers = MutableStateFlow<Map<String, Message.Offer>>(emptyMap())
    val offers: StateFlow<Map<String, Message.Offer>> = _offers.asStateFlow()
    private val _tunnels = MutableStateFlow<Map<String, Int>>(emptyMap())
    val tunnels: StateFlow<Map<String, Int>> = _tunnels.asStateFlow()
    private val _remote = MutableStateFlow<Map<String, RemotePlayback>>(emptyMap())
    val remote: StateFlow<Map<String, RemotePlayback>> = _remote.asStateFlow()

    /** What each peer last told it plays, as told: a disconnect does not change it, so a reconnect is not taken for a start. */
    private val told = MutableStateFlow<Map<String, RemotePlayback>>(emptyMap())

    /** What [rests] answers, for the peers heard. */
    private val resting = MutableStateFlow<Map<String, Boolean>>(emptyMap())

    /** Changes sent to and received from each connected peer in its connection now. */
    private val counts = MutableStateFlow<Map<String, Pair<Long, Long>>>(emptyMap())
    private val sent = MutableStateFlow<Map<String, Pair<Long, Set<String>>>>(emptyMap())

    /** A mark of the last connection that began for each peer, so the cleanup of an older one leaves its state alone. It changes under [beginning]. */
    private val latest = concurrentMap<String, Any>()
    private val beginning = newLock()

    /** Cancels the background writes permanently. */
    fun close() {
        writesJob.cancel()
    }

    /** Waits until the writes started by [pulled] and [offered] are stored. */
    suspend fun idle() {
        writesJob.children.toList().joinAll()
    }

    /** A connection to [peer] is admitted. [dialed] with [address]: this side dialed it there; else [inboundHost] is where it came from. */
    suspend fun connected(peer: String, dialed: Boolean, address: String?, inboundHost: String?, hello: Message.Hello?) {
        // why: before anything of this connection is written, so whatever [disconnected] clears for an older one is cleared before it
        beginning.withLock { latest[peer] = Any() }
        dao.reached(peer, address.takeIf { dialed }, DB_VERSION)
        val reached = if (dialed) address ?: dao.peer(peer)?.lastAddress else dao.peer(peer)?.lastAddress
        touch(peer)
        // why: an inbound connection comes from an ephemeral port, so only its host says where the peer is; it is shown, not stored as an address to dial
        val shown = if (dialed) reached else inboundHost ?: reached
        _status.update { it + (peer to PeerStatus(true, shown)) }
        counts.update { it + (peer to (0L to 0L)) }
        change(peer) { d -> d.fromHello(hello).copy(connectedAtMillis = clock(), sent = 0, received = 0) }
    }

    /** [peer]'s hello says its versions differ from this device's. */
    suspend fun mismatched(peer: String, hello: Message.Hello, problem: PeerProblem, address: String?) {
        dao.setDbVersion(peer, hello.dbVersion)
        change(peer) { it.fromHello(hello) }
        touch(peer)
        _status.update { it + (peer to PeerStatus(false, address, problem)) }
    }

    /** [peer] closed the connection saying this device is not in its group. */
    fun notPaired(peer: String) {
        _status.update { it + (peer to PeerStatus(false, problem = PeerProblem.NOT_PAIRED_THERE)) }
    }

    /** A batch from [peer] did ([on]) or did not carry a change dated too far ahead of this clock. */
    fun clockAhead(peer: String, on: Boolean) {
        _status.update { s ->
            val cur = s[peer] ?: PeerStatus(false)
            when {
                on -> s + (peer to cur.copy(problem = PeerProblem.CLOCK_DIFFERS))
                cur.problem == PeerProblem.CLOCK_DIFFERS -> s + (peer to cur.copy(problem = null))
                else -> s
            }
        }
    }

    /** [peer] said what it takes. */
    fun pulled(peer: String, pull: Message.Pull) {
        writes.launch { change(peer) { d -> d.copy(takes = typesOf(pull.tables), handoff = pull.handoff) } }
    }

    /** [peer] offered to relay; ignored unless it comes from [peer]'s current connection. */
    fun offered(peer: String, offer: Message.Offer) {
        _offers.update { it + (peer to offer) }
        writes.launch { change(peer) { d -> d.copy(relays = offer.relay) } }
    }

    /** A page of a batch from [peer] arrived: [received] of it so far, [remaining] to come. */
    fun incoming(peer: String, received: Long, remaining: Long) {
        _status.update { s -> s[peer]?.let { s + (peer to it.copy(received = received, toReceive = remaining)) } ?: s }
    }

    /** A batch from [peer] is applied and stored. */
    fun caughtUp(peer: String) {
        _status.update { s -> s[peer]?.let { s + (peer to it.copy(caughtUp = true, received = 0, toReceive = 0)) } ?: s }
    }

    /** Everything of [tables] the peer takes is sent, up to that `seq`. */
    fun sentUpTo(peer: String, upTo: Long, tables: Set<String>) {
        sent.update { it + (peer to (upTo to tables)) }
    }

    /** Changes went to and came from [peer] in its connection now. */
    fun counted(peer: String, sent: Int, received: Int) {
        counts.update { m -> m[peer]?.let { (s, r) -> m + (peer to (s + sent to r + received)) } ?: m }
    }

    /** [peer] told what it plays (null: nothing); returns what it told before, also across a disconnect. */
    fun heard(peer: String, received: RemotePlayback?): RemotePlayback? {
        _remote.update { if (received == null) it - peer else it + (peer to received) }
        // why: a peer tells nothing while its next item loads, so after an item that played, or one at its end, nothing does not mean that it stopped
        resting.update { it + (peer to if (received == null) it[peer] ?: true else !received.playing && !received.atEnd) }
        return told.getAndUpdate { if (received == null) it - peer else it + (peer to received) }[peer]
    }

    /** [peer] is known to play nothing: it told a pause, or nothing at all since it was first heard. False for one that may only be between two items. */
    fun rests(peer: String): Boolean = resting.value[peer] == true

    fun tunnelOpened(peer: String) {
        _tunnels.update { it + (peer to (it[peer] ?: 0) + 1) }
    }

    fun tunnelClosed(peer: String) {
        _tunnels.update { m ->
            val n = (m[peer] ?: 1) - 1
            if (n <= 0) m - peer else m + (peer to n)
        }
    }

    /** The connection to [peer] ended. [leave] ends its registration; it answers, and this returns, whether it was still the one registered for [peer] and not one a newer connection replaced. */
    suspend fun disconnected(peer: String, leave: () -> Boolean): Boolean {
        // why: read while the connection is still registered, since the peer may be back as soon as it is not
        val ending = latest[peer]
        val last = counts.value[peer]
        // why: a replaced connection ends after the one that replaced it is up, which must keep showing as connected
        if (!leave()) return false
        unlessBack(peer, ending) { _offers.update { it - peer } }
        // why: the session reports its end from a finally, which stop() reaches by cancelling it, so the record is written under NonCancellable; a failed write leaves the rest of the cleanup running
        withContext(NonCancellable) {
            runCatchingContained { touch(peer) }
            runCatchingContained {
                change(peer) { d -> if (latest[peer] !== ending) d else d.copy(connectedAtMillis = clock(), sent = last?.first ?: d.sent, received = last?.second ?: d.received) }
            }
        }
        // why: the peer may have connected again, and told what it plays, during the writes (#2415)
        unlessBack(peer, ending) {
            counts.update { it - peer }
            _remote.update { m -> m[peer]?.let { m + (peer to it.copy(playing = false)) } ?: m }
            // why: a peer forgotten while its connection closes must not get a status again
            _status.update { m -> m[peer]?.let { m + (peer to it.copy(connected = false, received = 0, toReceive = 0)) } ?: m }
        }
        return true
    }

    /** Runs [clear] unless a connection to [peer] began after the one marked [ending]; none begins while it runs. */
    private fun unlessBack(peer: String, ending: Any?, clear: () -> Unit) {
        beginning.withLock { if (latest[peer] === ending) clear() }
    }

    /** No address of [peer] answered in the last dial round; ignored while [peer] is connected. */
    fun unreachable(peer: String) {
        _status.update { s ->
            val cur = s[peer] ?: PeerStatus(false)
            // why: the peer may dial this device while the round runs, and nothing would show that connection again before it ends (#2125)
            if (cur.connected) s else s + (peer to cur.copy(unreachable = true))
        }
    }

    /** Sync stopped: nobody is connected. */
    fun allDisconnected() {
        _status.update { m -> m.mapValues { it.value.copy(connected = false) } }
    }

    /** A catch-up starts: peers not connected must answer afresh. */
    fun awaitAfresh() {
        _status.update { s -> s.mapValues { (_, p) -> if (p.connected) p else p.copy(caughtUp = false, unreachable = false) } }
    }

    /** [peer] left the group: nothing of it stays, stored or live. */
    suspend fun forget(peer: String) {
        dao.deletePeer(peer)
        lock.withLock {
            prefs.set(LastSeenPref, prefs.prefValue(LastSeenPref) - peer)
            prefs.set(PeerDetailsPref, prefs.prefValue(PeerDetailsPref) - peer)
        }
        _status.update { it - peer }
        _remote.update { it - peer }
        told.update { it - peer }
        resting.update { it - peer }
        _offers.update { it - peer }
        _tunnels.update { it - peer }
        counts.update { it - peer }
        sent.update { it - peer }
        latest.remove(peer)
    }

    /** The members other than [me], with what is known of each, kept current. */
    fun overview(me: String): Flow<List<PeerOverview>> {
        val toSend = combine(sent, store.observeLastSeq().conflate()) { s, _ -> s }
            .map { s -> s.mapValues { (peer, v) -> store.count(v.first, peer, v.second) } }
        val live = combine(_status, _tunnels, _offers, counts, prefs.pref(PeerDetailsPref)) { status, tunnels, offers, counts, details -> Live(status, tunnels, offers, counts, details) }
        return combine(dao.observeDevices(), dao.observePeers(), live, prefs.pref(LastSeenPref), toSend) { devices, peers, l, seen, pending ->
            devices.filter { it.id != me }.map { d ->
                val details = l.details[d.id] ?: PeerDetails()
                val shown = l.counts[d.id]?.let { (sent, received) -> details.copy(sent = sent, received = received) } ?: details
                val row = peers.firstOrNull { it.deviceId == d.id }
                PeerOverview(
                    d,
                    l.status[d.id] ?: PeerStatus(false),
                    listOfNotNull(seen[d.id], details.connectedAtMillis, row?.lastSeenAtMillis).maxOrNull(),
                    row?.lastSeenAtMillis,
                    pending[d.id],
                    l.tunnels[d.id] ?: 0,
                    l.offers[d.id]?.relay == true,
                    shown,
                )
            }
        }
    }

    private class Live(val status: Map<String, PeerStatus>, val tunnels: Map<String, Int>, val offers: Map<String, Message.Offer>, val counts: Map<String, Pair<Long, Long>>, val details: Map<String, PeerDetails>)

    private fun PeerDetails.fromHello(h: Message.Hello?): PeerDetails = if (h == null) this else copy(app = h.app?.take(MAX_PEER_TEXT), platform = h.platform?.take(MAX_PEER_TEXT), protocol = h.protocol)

    /** Changes what is stored about [peer], a member of the group. */
    private suspend fun change(peer: String, change: (PeerDetails) -> PeerDetails) = lock.withLock {
        if (dao.device(peer) == null) return@withLock
        val all = prefs.prefValue(PeerDetailsPref)
        val before = all[peer] ?: PeerDetails()
        val after = change(before)
        if (after != before) prefs.set(PeerDetailsPref, all + (peer to after))
    }

    private suspend fun touch(peer: String) = lock.withLock {
        if (dao.device(peer) != null) prefs.set(LastSeenPref, prefs.prefValue(LastSeenPref) + (peer to clock()))
    }
}

/** Whether it is at the end of its item, as far as the item's length is known; the length a source tells can differ from the file's by a few seconds. */
private val RemotePlayback.atEnd: Boolean get() = item.durationSeconds?.let { positionMillis >= it * 1000 - END_SLACK_MILLIS } == true

private const val END_SLACK_MILLIS = 5_000L
