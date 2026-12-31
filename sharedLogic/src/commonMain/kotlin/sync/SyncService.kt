package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock

public const val SYNC_PORT: Int = 47110

/** Whether this device syncs: it listens, announces itself and dials its group. Turned on by pairing. */
public val SyncOnPref: io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref<Boolean> = boolPref("device.sync.on", PrefScope.DEVICE, false)

/** Android only (ADR 0007): keep sync running with the app off screen, in a foreground service. Off by default. */
public val SyncReachablePref: io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref<Boolean> = boolPref("device.sync.reachable", PrefScope.DEVICE, false)

/** Whether device sync should run: it is on, and either the platform allows it now (the app is on screen) or this device is kept reachable. */
public fun syncShouldRun(on: Boolean, allowed: Boolean, reachable: Boolean): Boolean = on && (allowed || reachable)

/** The name the other devices show for this one; unset reads as the platform's name. */
public val DeviceNamePref: io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref<String?> = optionalStringPref("device.sync.name", PrefScope.DEVICE)

public enum class PeerProblem {
    /** The peer runs a newer database: update this device. */
    UPDATE_THIS,
    UPDATE_PEER,

    /** The peer does not have this device in its group. */
    NOT_PAIRED_THERE,

    // why: the peer's clock is more than a day ahead; its newer changes wait until the clocks agree
    CLOCK_DIFFERS,
}

/**
 * [caughtUp]: this connection has received everything the peer had when it connected. [unreachable]: every known address failed in the last dial round.
 * [received] and [toReceive]: the changes of the batch arriving now so far and still to come; both 0 between batches.
 */
public data class PeerStatus(
    val connected: Boolean,
    val address: String? = null,
    val problem: PeerProblem? = null,
    val caughtUp: Boolean = false,
    val unreachable: Boolean = false,
    val received: Long = 0,
    val toReceive: Long = 0,
) {
    /** How far the batch arriving now is, 0 to 1; null when none is. */
    val progress: Float? get() = if (toReceive > 0) received.toFloat() / (received + toReceive) else null
}

/** A data type's switch on this device and how many rows of it this device holds. */
public data class TypeOverview(val type: SyncType, val on: Boolean, val rows: Long)

/** The sync status view (ADR 0007): the peers, this device's switches, and how many entries the sync log holds. */
public data class SyncOverview(
    val paused: Boolean,
    val peers: List<PeerOverview>,
    val types: List<TypeOverview>,
    val logSize: Long,
) {
    /** [peer]'s state as this device shows it: [PeerState.PAUSED] while sync is paused here. */
    public fun stateOf(peer: PeerOverview): PeerState = if (paused) PeerState.PAUSED else peer.state
}

/** How many connections one remote address may hold before it is admitted; a new one beyond it evicts that address's oldest. */
internal const val MAX_UNADMITTED_PER_HOST = 4

/** How many connections all addresses together may hold before they are admitted; a new one beyond it evicts the oldest. */
internal const val MAX_UNADMITTED = 16

/**
 * The connections that have not been admitted yet, oldest first. A new one takes a slot and, when its address or the whole device is
 * full, evicts the oldest holder (so a silent host cannot lock the user's own devices out). Safe from any thread.
 */
internal class UnadmittedSlots(private val perHost: Int = MAX_UNADMITTED_PER_HOST, private val overall: Int = MAX_UNADMITTED) {
    /** One held slot; [close] ends its connection. */
    class Slot(val host: String, val close: () -> Unit)

    private val held = ArrayList<Slot>()
    private val lock = newLock()

    /** Takes a slot for a connection from [host], closing the holders it evicts. */
    fun hold(host: String, close: () -> Unit): Slot {
        val slot = Slot(host, close)
        val evicted = lock.withLock {
            val out = ArrayList<Slot>()
            while (held.count { it.host == host } >= perHost) out += held.removeAt(held.indexOfFirst { it.host == host })
            while (held.size >= overall) out += held.removeAt(0)
            held += slot
            out
        }
        evicted.forEach { it.close() }
        return slot
    }

    fun release(slot: Slot) {
        lock.withLock { held.remove(slot) }
    }
}

/** "host", "host:port", "[v6]:port" or "[v6]"; null when it is not one. */
public fun parseAddress(text: String, defaultPort: Int = SYNC_PORT): PeerAddress? {
    val t = text.trim().removePrefix("tyba://").trimEnd('/')
    if (t.isEmpty() || t.any { it.isWhitespace() }) return null
    val (host, port) = when {
        t.startsWith("[") -> {
            val end = t.indexOf(']').takeIf { it > 0 } ?: return null
            t.substring(1, end) to t.substring(end + 1).removePrefix(":").ifEmpty { null }
        }

        t.count { it == ':' } == 1 -> t.substringBefore(':') to t.substringAfter(':')

        else -> t to null
    }
    val p = port?.toIntOrNull() ?: if (port == null) defaultPort else return null
    if (host.isEmpty() || p !in 1..65535) return null
    return PeerAddress(host, p)
}
