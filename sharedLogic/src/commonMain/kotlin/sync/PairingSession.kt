package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.io.encoding.Base64

private const val ANSWER_TIMEOUT_MILLIS = 120_000L

/** The other device of a pairing exchange, as its connection names it. */
internal data class PairingPeer(val id: String, val name: String, val certificate: DeviceCertificate)

/**
 * Pairing as the pairing screen sees it (docs/sync.md): whether this device is open for it, the one exchange that may run, the code shown and the
 * user's answer, and what a successful pairing stores. [SyncService] hands it connections; it never dials or reads a socket.
 */
internal class PairingSession(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    private val clock: () -> Long,
    /** This device's name for its own row. */
    private val name: suspend () -> String,
    private val answerTimeoutMillis: Long = ANSWER_TIMEOUT_MILLIS,
) {
    private val _state = MutableStateFlow<PairingState?>(null)
    val state: StateFlow<PairingState?> = _state.asStateFlow()

    /** The peer whose code [state] shows, and where the user's answer goes. */
    @Volatile private var pending: Pair<String, CompletableDeferred<Boolean>>? = null

    /** One exchange at a time, dialed or answered. */
    private val busy = AtomicBoolean(false)

    /** The peer whose code the user accepted here, until the exchange with it has ended and stored what it stores. */
    private val accepted = MutableStateFlow<String?>(null)

    /** A peer may pair with this device now: it shows Open and no exchange runs. */
    val acceptsRequest: Boolean get() = _state.value == PairingState.Open && !busy.load()

    fun open() {
        _state.value = PairingState.Open
    }

    fun close() {
        pending?.second?.complete(false)
        _state.value = null
    }

    /** Takes the one exchange slot; false when it is taken. */
    fun claim(): Boolean = busy.compareAndSet(false, true)

    fun release() {
        busy.store(false)
    }

    fun connecting(address: String) {
        _state.value = PairingState.Connecting(address)
    }

    fun fail(reason: PairingFailure) {
        _state.value = PairingState.Failed(reason)
    }

    /** Sync stopped: a pairing under way failed with its connection, while one that is still [open] goes on at the next start. */
    fun interrupted() {
        _state.update { if (it is PairingState.Connecting || it is PairingState.Compare || it is PairingState.Waiting) PairingState.Failed(PairingFailure.PROTOCOL) else it }
    }

    /** The user's answer for [peerId]'s code; ignored when another peer's code is shown. */
    fun answer(peerId: String, accepted: Boolean) {
        pending?.takeIf { it.first == peerId }?.second?.complete(accepted)
    }

    /** Answers a peer's request on [channel]: takes the slot, else replies Bye(BYE_PAIRING_CLOSED); then [exchange]; frees the slot. */
    suspend fun answerRequest(channel: MessageChannel, me: DeviceIdentity, peer: PairingPeer) {
        if (!claim()) {
            channel.send(Message.Bye(BYE_PAIRING_CLOSED))
        } else {
            try {
                exchange(channel, me, peer, dialed = false, address = null)
            } finally {
                release()
            }
        }
    }

    /**
     * Returns once no exchange with [peerId] is about to store it as a member. The peer stores this device as soon as it has both answers and
     * dials at once, which can be before this side has stored it; a connection from it waits here, so it is not refused as a stranger.
     */
    suspend fun awaitStored(peerId: String) {
        accepted.first { it != peerId }
    }

    /** Runs the exchange on [channel] under a slot already taken; [address]: the one dialed, when this device dialed. Shows and stores the outcome. */
    suspend fun exchange(channel: MessageChannel, me: DeviceIdentity, peer: PairingPeer, dialed: Boolean, address: String?) {
        try {
            val failure = exchangePairing(
                channel,
                dialed,
                me.certificate,
                peer.certificate,
                ask = { code ->
                    val asked = CompletableDeferred<Boolean>()
                    pending = peer.id to asked
                    _state.value = PairingState.Compare(code, peer.id, peer.name)
                    val answer = withTimeoutOrNull(answerTimeoutMillis) { asked.await() }
                    // why: set before the yes is sent, so the peer cannot have both answers and dial while this side still looks unpaired
                    if (answer == true) accepted.value = peer.id
                    answer
                },
                onAccepted = { _state.value = PairingState.Waiting(peer.name) },
            )
            if (failure != null) return fail(failure)
            store(me, peer, dialed, address)
            prefs.set(SyncOnPref, true)
            _state.value = PairingState.Paired(peer.name)
        } finally {
            accepted.compareAndSet(peer.id, null)
        }
    }

    // why: one transaction, so the dial loop that wakes on the new member row already finds the address to dial it at (#542)
    private suspend fun store(me: DeviceIdentity, peer: PairingPeer, dialed: Boolean, address: String?) {
        val dao = db.sync()
        val now = clock()
        val myName = name()
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                if (dao.device(me.id) == null) dao.putDevice(SyncDevice(me.id, myName, me.certificateText, now))
                // why: pairing again with a removed device clears the removal, and the deletion travels to the group
                dao.deleteRemoval(peer.id)
                dao.putPeer((dao.peer(peer.id) ?: SyncPeer(peer.id)).let { if (dialed) it.copy(lastAddress = address) else it })
                dao.putDevice(SyncDevice(peer.id, peer.name, Base64.encode(peer.certificate.der), now))
            }
        }
    }
}
