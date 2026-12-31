package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okio.IOException
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.decrementAndFetch

/** Whether a tunnel request is served; [Deny.reason] is the [Message.Bye] reason sent back. */
internal sealed interface RelayDecision {
    data object Allow : RelayDecision
    data class Deny(val reason: String) : RelayDecision
}

/**
 * The relay's admission rules (ADR 0007), in the order they are checked: only a group member, only with the relay on and allowed by the
 * platform, only with no proxy or WireGuard tunnel set, at most [MAX_TUNNELS] at once. That the target is public is checked when it is dialed ([relayTarget]).
 */
internal fun relayDecision(member: Boolean, relayOn: Boolean, relayAllowed: Boolean, proxySet: Boolean, open: Int): RelayDecision = when {
    !member -> RelayDecision.Deny(BYE_NOT_PAIRED)

    !relayOn || !relayAllowed -> RelayDecision.Deny(BYE_RELAY_OFF)

    // why: the relay resolves the target itself to check it is public, and that lookup would go around the proxy or tunnel (ADR 0009)
    proxySet -> RelayDecision.Deny(BYE_PROXY_SET)

    open >= MAX_TUNNELS -> RelayDecision.Deny(BYE_BUSY)

    else -> RelayDecision.Allow
}

/**
 * What runs for a peer once it is admitted: the sync session, tunnels it asks for under the relay rules, and the playback handoff
 * messages. It works on a [MessageChannel] that is already authenticated, so the service keeps the connection's lifecycle and this can run over a [Pipe].
 */
internal class AdmittedPeers(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val syncHost: SyncHost,
    private val clock: () -> Long,
    store: SyncStore,
    private val selection: SyncSelection,
    private val records: PeerRecords,
    port: Flow<Int?>,
    /** How a tunnel's target is dialed on this device. */
    private val tunnelDial: suspend (String, Int) -> Upstream,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Runs after a batch of a peer's changes is applied, with the tables it touched. */
    onApplied: suspend (Set<String>) -> Unit = {},
) {
    private val dao get() = db.sync()
    private val local = MutableStateFlow<RemotePlayback?>(null)
    private val paused = MutableStateFlow(0L)

    /** Bumped when a peer starts playing, so this device pauses what it plays or loads ([Handoff]); while this device tells nothing, only when the peer is sure to have started. */
    val pauseRequests: StateFlow<Long> = paused.asStateFlow()
    private val open = AtomicInt(0)
    private val offer: Flow<Message.Offer> =
        combine(prefs.pref(RelayOnPref), syncHost.relayAllowed, combine(prefs.pref(ProxyPref), prefs.pref(TunnelOnPref)) { proxy, tunnel -> proxy != null || tunnel }, db.extensions().observeInstalled(), port) { on, allowed, routed, exts, p ->
            Message.Offer(on && allowed && !routed, exts.map { it.id }.sorted(), p ?: 0)
        }.distinctUntilChanged()

    // why: off screen with nothing playing, the connection pings slowly and sends changes in batches (docs/sync.md)
    private val idle: Flow<Boolean> = combine(syncHost.onScreen, local) { on, p -> !on && p?.playing != true }
    private val session = SyncSession(store, dao, clock, local, offer, idle = idle, onApplied = onApplied)

    /** What this device plays now; null when nothing does. Sent to every admitted peer. */
    fun publish(p: RemotePlayback?) {
        local.value = p
    }

    /** Runs the sync session with [peerId] over [channel] until it ends and returns the peer's Bye reason, if it ended with one; [current]: this is still the connection registered for the peer. */
    suspend fun sync(channel: MessageChannel, peerId: String, hello: Message.Hello, current: () -> Boolean): String? {
        // why: an update, not a write of the row, so a device removed meanwhile is not brought back
        if (hello.name.isNotBlank() && dao.device(peerId)?.name != hello.name) dao.renameDevice(peerId, hello.name)
        val exchange = selection.exchange(peerId)
        var peerTakes = emptySet<String>()
        val bye = session.run(
            channel, peerId, exchange.selection,
            onCaughtUp = {
                exchange.caughtUp(peerTakes)
                records.caughtUp(peerId)
            },
            onRemote = { heard(peerId, it) },
            onIncoming = { received, remaining -> records.incoming(peerId, received, remaining) },
            onSent = { upTo, tables -> records.sentUpTo(peerId, upTo, tables) },
            onOffer = { o -> if (current()) records.offered(peerId, o) },
            onPull = { p ->
                peerTakes = p.tables.toSet()
                records.pulled(peerId, p)
            },
            onCount = { sent, received -> records.counted(peerId, sent, received) },
            onClockAhead = { records.clockAhead(peerId, it) },
            onFullPage = { table, seq -> exchange.progressed(table, seq) },
        )
        if (bye == BYE_NOT_PAIRED) records.notPaired(peerId)
        return bye
    }

    /**
     * Answers [request] from [peerId] over [channel] (ADR 0007). [admit] runs once the peer is known to be a member. When the rules allow it,
     * the target is dialed and [bridge] moves bytes between it and the peer until either ends.
     */
    suspend fun serveTunnel(peerId: String, request: Message.Tunnel, channel: MessageChannel, admit: () -> Unit, bridge: suspend (Upstream) -> Unit) {
        val member = dao.device(peerId) != null
        if (member) admit()
        val on = prefs.prefValue(RelayOnPref)
        val allowed = syncHost.relayAllowed.value
        val proxySet = prefs.prefValue(ProxyPref) != null || prefs.prefValue(TunnelOnPref)
        // why: the slot is taken only if the rules still allow it at that moment, so two requests cannot both take the last one
        while (true) {
            val n = open.load()
            when (val d = relayDecision(member, on, allowed, proxySet, n)) {
                is RelayDecision.Deny -> return channel.send(Message.Bye(d.reason))
                RelayDecision.Allow -> if (open.compareAndSet(n, n + 1)) break
            }
        }
        records.tunnelOpened(peerId)
        try {
            val up = withContext(ioDispatcher) {
                try {
                    tunnelDial(request.host, request.port)
                } catch (e: TunnelException) {
                    null.also { channel.send(Message.Bye(e.reason)) }
                } catch (ignored: IOException) {
                    null.also { channel.send(Message.Bye(BYE_UNREACHABLE)) }
                }
            } ?: return
            up.use {
                channel.send(Message.TunnelOpen)
                bridge(up)
            }
        } finally {
            val _ = open.decrementAndFetch()
            records.tunnelClosed(peerId)
        }
    }

    // why: a playing peer that reconnects did not start playing; [PeerRecords.heard] answers with what it told before the disconnect
    private fun heard(peer: String, received: RemotePlayback?) {
        val rested = records.rests(peer)
        val before = records.heard(peer, received)
        val starts = received != null && received.playing && before?.playing != true
        // why: this device tells nothing while it loads an item, and a peer that was already playing, or went on to its next item, must not pause that load
        if (starts && (rested || local.value?.playing == true)) paused.update { it + 1 }
    }
}
