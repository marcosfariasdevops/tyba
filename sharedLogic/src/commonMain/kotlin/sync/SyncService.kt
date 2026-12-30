package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copied
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DB_VERSION
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.Upstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import kotlin.concurrent.Volatile
import kotlin.concurrent.atomics.AtomicReference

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

/** Whether this member has sent what it had or cannot, so a catch-up has nothing more to wait for from it. */
private fun PeerStatus.answered(): Boolean = caughtUp || unreachable || problem == PeerProblem.UPDATE_THIS || problem == PeerProblem.UPDATE_PEER || problem == PeerProblem.NOT_PAIRED_THERE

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

private const val READ_TIMEOUT_MILLIS = 90_000

// why: until a peer is admitted it holds an unadmitted slot (per address and overall), so a silent stranger must lose it quickly
private const val GREETING_TIMEOUT_MILLIS = 15_000
private const val PAIRING_TIMEOUT_MILLIS = 180_000
private const val CONNECT_TIMEOUT_MILLIS = 4_000
private const val PRUNE_EVERY_MILLIS = 6 * 60 * 60 * 1000L

/** How many connections one remote address may hold before it is admitted; a new one beyond it evicts that address's oldest. */
internal const val MAX_UNADMITTED_PER_HOST = 4

/** How many connections all addresses together may hold before they are admitted; a new one beyond it evicts the oldest. */
internal const val MAX_UNADMITTED = 16

/** How long [SyncService.syncNow] and [SyncService.stop] let the restart Bye take before they close the connection anyway. */
private const val RESTART_BYE_MILLIS = 2_000L

/** How long after a start [SyncService.openTunnel] waits for its peer: a dial that times out (4 s) and the next one that answers. */
internal const val RELAY_RECONNECT_MILLIS = 8_000L

/** How long a rejected connection lets the peer read Bye and close first before closing the socket. */
private const val REJECT_DRAIN_MILLIS = 500
private const val REJECT_DRAIN_FRAMES = 8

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

/** [onClosed] runs at each [close]. [onAdmitted] runs once, when the peer is [admit]ted or the connection closes before. */
private class Connection(val socket: TlsSocket, val dialed: Boolean, ioDispatcher: CoroutineDispatcher, private val onClosed: () -> Unit, onAdmitted: () -> Unit = {}) {
    val channel = SocketChannel(socket, ioDispatcher)
    lateinit var peerCert: DeviceCertificate
    lateinit var peerId: String
    var peerName: String = ""
    var peerHello: Message.Hello? = null
    private val pending = AtomicReference<(() -> Unit)?>(onAdmitted)

    /** The peer is a group member: its frames may be as large as a sync page, and it may stay quiet as long as a session allows. */
    fun admit() {
        channel.maxFrameBytes = MAX_FRAME_BYTES
        if (!dialed) {
            val _ = runCatching { socket.soTimeout = READ_TIMEOUT_MILLIS }
        }
        pending.exchange(null)?.invoke()
    }

    fun close() {
        pending.exchange(null)?.invoke()
        channel.close()
        onClosed()
    }
}

/**
 * Device sync at run time (ADR 0007): listens for the group's devices, dials them (manual address, mDNS, last address that worked),
 * pairs new ones, streams changes both ways and carries what each device plays.
 */
public class SyncService(
    private val db: TybaDatabase,
    private val prefs: PrefStore,
    /** The platform's facts for device sync. */
    private val syncHost: SyncHost,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    /** The platform's TLS sockets, probe and splice. */
    private val sockets: SyncSockets,
    /** The network a relayed tunnel's target is dialed through. */
    private val network: AppNetwork,
    /** Opens the loopback proxy into tunnels through a peer ([relayProxy]). */
    private val proxies: LoopbackProxies,
    private val discovery: Discovery = syncHost.discovery,
    private val platformName: String = syncHost.deviceName,
    private val port: Int = SYNC_PORT,
    private val dialEveryMillis: Long = 15_000,
    /** How long an accepted connection may take for the handshake and its first frame, before the peer is admitted. */
    private val greetingTimeoutMillis: Int = GREETING_TIMEOUT_MILLIS,
    /** How a tunnel's target is dialed on this device; tests point it at a local server. */
    private val tunnelDial: suspend (String, Int) -> Upstream = { host, port -> network.dialPublic(host, port) },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    /** Runs after a batch of a peer's changes is applied, with the tables it touched; the library decides what that means for what it derives. */
    onApplied: suspend (Set<String>) -> Unit = {},
) : AutoCloseable {
    public val store: SyncStore = SyncStore(db, clock)
    private val dao get() = db.sync()

    /** This device's switches: what it syncs, and what it pulls again in full. */
    public val selection: SyncSelection = SyncSelection(prefs, clock, store) {
        val me = deviceId()
        dao.devices().map { it.id }.filter { it != me }
    }
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val lifecycle = Mutex()

    @Volatile private var running: Job? = null

    /** When [running] started, on [clock]. */
    @Volatile private var startedAtMillis = 0L

    @Volatile private var runScope: CoroutineScope? = null

    @Volatile private var server: TlsListener? = null
    private val own = OwnIdentity(prefs, store)
    private val sessions = concurrentMap<String, Connection>()

    /** The socket of every connection, from before it is dialed or greeted until it closes or leaves as a tunnel's upstream; [sessions] has only those of admitted peers. */
    private val open = concurrentSet<TlsSocket>()
    private val dialing = concurrentSet<String>()
    private val kick = Channel<Unit>(Channel.CONFLATED)
    private val backoff = DialBackoff(clock)

    /** Peers whose connection [syncNow] closed; their end dials again at once. */
    private val restarting = concurrentSet<String>()
    private val records = PeerRecords(db, prefs, clock, store, ioDispatcher)
    private val unadmitted = UnadmittedSlots()

    /** Whether this platform can sync at all ([SyncSockets.available]). Without it [start] starts nothing, no address answers a [probe] and a pairing fails as [PairingFailure.UNAVAILABLE]. */
    public val available: Boolean get() = sockets.available

    private val _boundPort = MutableStateFlow<Int?>(null)

    /** The port this device listens on while it runs. */
    public val boundPort: StateFlow<Int?> = _boundPort.asStateFlow()
    public val status: StateFlow<Map<String, PeerStatus>> = records.status

    /** The last playback each peer told about this run, by device id. */
    public val remote: StateFlow<Map<String, RemotePlayback>> = records.remote
    private val peers = AdmittedPeers(db, prefs, syncHost, clock, store, selection, records, _boundPort, tunnelDial, ioDispatcher, onApplied)

    /** What each connected peer offers as a relay, by device id. */
    public val offers: StateFlow<Map<String, Message.Offer>> = records.offers

    /** Tunnels open through this device now, by the peer that asked for them. */
    public val tunnels: StateFlow<Map<String, Int>> = records.tunnels
    private val tunnelSockets = concurrentMap<String, MutableSet<TlsSocket>>()
    private val relayProxies = concurrentMap<String, RelayProxy>()
    private val pairingSession = PairingSession(db, prefs, clock, ::name)
    public val pairing: StateFlow<PairingState?> = pairingSession.state

    /** Bumped when a peer starts playing, so this device pauses (handoff). */
    public val pauseRequests: StateFlow<Long> get() = peers.pauseRequests

    public val isRunning: Boolean get() = running?.isActive == true

    public val found: StateFlow<List<Found>> get() = discovery.found

    /** Whether the person has not let the app use the local network ([Discovery.refused]). */
    public val localNetworkRefused: StateFlow<Boolean> get() = discovery.refused

    /** Looks for devices again where that ended or was refused ([Discovery.retry]). */
    public fun searchAgain(): Unit = discovery.retry()

    private val _discovering = MutableStateFlow(false)

    /** Whether mDNS started; false while sync is off or when it failed to start. */
    public val discovering: StateFlow<Boolean> = _discovering.asStateFlow()

    /** This device's identity, made on first use; one for this run only while the secret store fails ([temporaryIdentity]). */
    public suspend fun identity(): DeviceIdentity = own.current()

    /** Whether the secret store failed to give or keep this device's identity: [identity] lasts for this run, [start] starts nothing and a pairing fails as [PairingFailure.SECRET_STORE]. Each use asks the store again. */
    public val temporaryIdentity: StateFlow<Boolean> get() = own.temporary

    /** [identity] once it is in the database: until then [start] starts nothing. */
    internal val storedIdentity: StateFlow<DeviceIdentity?> get() = own.kept

    /** The id this device writes its rows under: [identity]'s, and the same one while the secret store withholds it. */
    public suspend fun deviceId(): String = own.id()

    public suspend fun name(): String = prefs.prefValue(DeviceNamePref)?.takeIf { it.isNotBlank() } ?: platformName

    /** Whether [id] may be dialed now; for tests. */
    internal fun backoffDue(id: String): Boolean = backoff.due(id)

    /** The other members of the group. */
    public fun devices(): Flow<List<SyncDevice>> = dao.observeDevices().map { l -> l.filter { it.id != own.knownId } }

    public fun peers(): Flow<List<SyncPeer>> = dao.observePeers()

    public suspend fun start() {
        if (!available) return
        // why: a peer keeps the key it paired with, so one that is gone after this run must never meet it
        val me = own.stored() ?: return
        // why: read before anything is bound, so a cancellation of this read leaves nothing to undo
        val deviceName = name()
        lifecycle.withLock {
            if (!scope.isActive || running?.isActive == true) return
            store.start(me.id)
            val tls = sockets.tls(me)
            val s = runCatching { tls.syncServerSocket(port) }.getOrNull() ?: tls.syncServerSocket(0)
            var launched = false
            try {
                server = s
                _boundPort.value = s.localPort
                // why: discovery is an extra, so whatever the platform's mDNS stack throws leaves sync running without it, an Error included; a cancellation is not caught
                _discovering.value = runCatchingContained { discovery.start(me.id, deviceName, s.localPort) }.isSuccess
                val job = scope.launch(start = CoroutineStart.LAZY) {
                    launch { watchRemovals(me.id) }
                    launch { acceptLoop(s) }
                    launch { dialLoop() }
                    launch {
                        while (isActive) {
                            store.prune()
                            delay(PRUNE_EVERY_MILLIS)
                        }
                    }
                    launch { closeTunnelsWhenRelayEnds() }
                    launch { selection.switches.distinctUntilChanged().drop(1).collect { syncNow() } }
                }
                startedAtMillis = clock()
                running = job
                // why: handlers run under the job stop() cancels, so none outlives it; set before the loops start so none sees it missing
                runScope = CoroutineScope(scope.coroutineContext + job)
                job.start()
                // why: close() may cancel the scope while start() binds; leave cleanup to finally instead of running a dead job with an open socket
                if (!scope.isActive) return
                launched = true
            } finally {
                // why: a start that leaves before its loops run (a cancellation from the discovery, the worker stopped) must not keep the socket or offer its port, since stop() has no job to stop
                if (!launched) {
                    val _ = runCatching { s.close() }
                    running?.cancel()
                    running = null
                    runScope = null
                    server = null
                    _boundPort.value = null
                    val _ = runCatching { discovery.stop() }
                    _discovering.value = false
                }
            }
        }
    }

    /** Says goodbye to the connected peers, closes every connection and returns once nothing runs any more; [start] runs it again. */
    public suspend fun stop() {
        lifecycle.withLock {
            val job = running ?: return
            // why: a caller cancelled half way would leave the rest undone, and the next stop finds nothing running to end
            withContext(NonCancellable + ioDispatcher) { end(job) }
        }
    }

    private suspend fun end(job: Job) {
        // why: from here on no connection opens or registers ([opened], [register]), so the ones closed below are all there are
        running = null
        runScope = null
        val _ = runCatching { server?.close() }
        server = null
        _boundPort.value = null
        val connected = sessions.values.copied()
        // why: a cancellation does not end a blocking read, and a peer that is dialed, greets or pairs may keep one waiting for minutes
        closeSockets(except = connected.map { it.socket })
        coroutineScope { connected.forEach { launch { byeThenClose(it) } } }
        job.cancelAndJoin()
        pairingSession.interrupted()
        val _ = runCatching { discovery.stop() }
        _discovering.value = false
        records.allDisconnected()
    }

    private fun closeSockets(except: List<TlsSocket> = emptyList()) {
        open.filter { it !in except }.forEach {
            it.closeNow()
            open -= it
        }
    }

    /** Counts [socket] among the connections [stop] closes; false when sync has stopped, and the caller closes it. */
    private fun opened(socket: TlsSocket): Boolean {
        open += socket
        // why: checked after the socket is added, so either the stop finds it there or this finds the stop
        return isRunning
    }

    /** Cancels the service's scope and background writes permanently; [stop] keeps it reusable across restarts. */
    public override fun close() {
        scope.cancel()
        val _ = runCatching { server?.close() }
        server = null
        // why: the scope is cancelled first, so a connection that opens now closes itself ([opened])
        closeSockets()
        relayProxies.values.forEach { val _ = runCatching { it.close() } }
        val _ = runCatching { discovery.stop() }
        running = null
        runScope = null
        _boundPort.value = null
        _discovering.value = false
        records.close()
    }

    /** Waits up to [timeoutMillis] until every member has sent what it had, could not be reached or cannot exchange with this device; false on timeout. */
    public suspend fun awaitCaughtUp(timeoutMillis: Long): Boolean = withTimeoutOrNull(timeoutMillis) {
        val me = deviceId()
        val members = dao.devices().map { it.id }.filter { it != me }
        if (members.isEmpty()) return@withTimeoutOrNull true
        status.first { s -> members.all { s[it]?.answered() == true } }
        true
    } ?: false

    /**
     * Dials every member not connected now and waits up to [timeoutMillis] until each has sent what it had or could not be reached;
     * false on timeout. A connected member already streams its changes, so only the others are waited for afresh.
     */
    public suspend fun catchUp(timeoutMillis: Long): Boolean {
        records.awaitAfresh()
        backoff.resetAll()
        kick.trySend(Unit)
        return awaitCaughtUp(timeoutMillis)
    }

    /** Lets another device pair with this one until [closePairing]; starts the service if it was off. */
    public suspend fun openPairing() {
        if (!available) return pairingSession.fail(PairingFailure.UNAVAILABLE)
        start()
        if (temporaryIdentity.value) return pairingSession.fail(PairingFailure.SECRET_STORE)
        pairingSession.open()
    }

    public fun closePairing() {
        pairingSession.close()
    }

    /** Pairs with what the user typed or scanned: a [PairLink] or one address. */
    public suspend fun pairTo(text: String) {
        val link = PairLink.parse(text)
        if (link != null) pair(link.addresses, link.deviceId) else pair(text)
    }

    /** What this device's pairing QR code carries; null while sync is off. */
    public suspend fun pairLink(): PairLink? {
        val p = _boundPort.value ?: return null
        val addresses = localNetwork().map { a -> if (':' in a.address) "[${a.address}]:$p" else "${a.address}:$p" }
        return PairLink(identity().id, name(), addresses).takeIf { addresses.isNotEmpty() }
    }

    /**
     * Dials [addresses] in turn, until one answers, to pair; the outcome arrives in [pairing].
     * With [expect], an address that leads to another device is skipped (a scanned [PairLink]). Does nothing while a pairing runs.
     */
    public suspend fun pair(vararg addresses: String, expect: String? = null) {
        pair(addresses.asList(), expect)
    }

    /** [pair] with the [addresses] already in a list, so a caller holding one does not copy it into a vararg. */
    public suspend fun pair(addresses: List<String>, expect: String? = null) {
        if (!available) return pairingSession.fail(PairingFailure.UNAVAILABLE)
        start()
        if (temporaryIdentity.value) return pairingSession.fail(PairingFailure.SECRET_STORE)
        if (!pairingSession.claim()) return
        val targets = addresses.mapNotNull { a -> parseAddress(a)?.let { a to it } }
        if (targets.isEmpty()) {
            pairingSession.release()
            return pairingSession.fail(PairingFailure.UNREACHABLE)
        }
        pairingSession.connecting(targets.first().first)
        val handlers = runScope
        if (handlers == null) {
            pairingSession.release()
            return pairingSession.fail(PairingFailure.UNREACHABLE)
        }
        handlers.launch {
            for ((address, target) in targets) {
                val c = connect(target) ?: continue
                if (expect != null && deviceIdOf(c.socket.peerCertificate()) != expect) {
                    c.close()
                    continue
                }
                handle(c, pairing = true, expect = expect, address = address)
                return@launch
            }
            if (isRunning) pairingSession.fail(PairingFailure.UNREACHABLE)
        }.invokeOnCompletion { cause ->
            // why: not in a finally, since a launch that a stop outran never runs, and the slot it kept would refuse every later pairing
            if (cause != null) pairingSession.interrupted()
            pairingSession.release()
        }
    }

    /** The user's answer to "do the codes match?" for [PairingState.Compare.peerId]; ignored when another peer's code is shown. */
    public fun answer(peerId: String, accepted: Boolean) {
        pairingSession.answer(peerId, accepted)
    }

    public suspend fun remove(deviceId: String) {
        dao.removeDevice(deviceId, clock())
        forgetDevice(deviceId)
    }

    /** Closes the tunnel sockets of the peers [peer] accepts. */
    private fun closeTunnels(peer: (String) -> Boolean) {
        tunnelSockets.forEach { (id, sockets) -> if (peer(id)) sockets.forEach { val _ = runCatching { it.close() } } }
    }

    // why: a tunnel opened while the relay was on must not outlive the switch or the platform's ban (Android leaves an unmetered network)
    private suspend fun closeTunnelsWhenRelayEnds() {
        combine(prefs.pref(RelayOnPref), syncHost.relayAllowed) { on, allowed -> on && allowed }
            .distinctUntilChanged()
            .filter { !it }
            .collect { closeTunnels { true } }
    }

    /** Drops everything this device holds of [id], which left the group here or on another member: its session, relay proxy, stored details and what it still owed. */
    private suspend fun forgetDevice(id: String) {
        sessions.remove(id)?.close()
        closeTunnels { it == id }
        relayProxies.remove(id)?.close()
        records.forget(id)
        backoff.reset(id)
        selection.forget(id)
    }

    /** Forgets members that leave the group through sync, and drops a device row that a removal outran. */
    private suspend fun watchRemovals(me: String) = coroutineScope {
        launch {
            var before: Set<String>? = null
            dao.observeDevices().map { l -> l.map { it.id }.toSet() }.distinctUntilChanged().collect { now ->
                before?.let { b -> (b - now).filter { it != me }.forEach { forgetDevice(it) } }
                before = now
            }
        }
        launch {
            dao.observeRemovals().collect { removals ->
                for (r in removals) {
                    if (r.id != me && dao.device(r.id) != null) {
                        dao.deleteDevice(r.id)
                        forgetDevice(r.id)
                    }
                }
            }
        }
    }

    /** A manual address (a VPN name or IP) for [deviceId]; null or blank clears it. */
    public suspend fun setAddress(deviceId: String, address: String?) {
        dao.setAddress(deviceId, address?.trim()?.takeIf { it.isNotEmpty() })
        // why: a new address can reach a member the old ones did not, so its failures say nothing about it
        backoff.reset(deviceId)
        kick.trySend(Unit)
    }

    public suspend fun rename(name: String) {
        prefs.set(DeviceNamePref, name.trim().takeIf { it.isNotEmpty() })
        dao.renameDevice(deviceId(), name())
    }

    /** Reconnects to every member now, so each exchange starts over with this device's current switches. */
    public fun syncNow() {
        val handlers = runScope
        sessions.forEach { (id, c) ->
            restarting += id
            // why: without the Bye the peer sees a session that broke soon after it began and backs off before it dials again (#541)
            if (handlers == null) {
                c.close()
            } else {
                handlers.launch { byeThenClose(c) }
            }
        }
        backoff.resetAll()
        kick.trySend(Unit)
    }

    private suspend fun byeThenClose(c: Connection) = coroutineScope {
        // why: whatever the send throws (the peer is gone already), the close ends the session, and a stop goes on
        val bye = launch { runCatchingContained { c.channel.send(Message.Bye(BYE_RESTART)) } }
        // why: a stalled peer whose buffer is full blocks the write; the close must not wait on it, and it ends the write too
        withTimeoutOrNull(RESTART_BYE_MILLIS) { bye.join() }
        c.close()
    }

    @Volatile private var manualOnly = false

    /** Over a VPN only (docs/sync.md): dial only members with a manual address, at that address. */
    public fun dialManualOnly(on: Boolean) {
        if (manualOnly != on) {
            manualOnly = on
            networkChanged()
        }
    }

    /** The platform's network changed (docs/sync.md): every member is dialed again now. */
    public fun networkChanged() {
        backoff.resetAll()
        discovery.retry()
        kick.trySend(Unit)
    }

    /** The status view's state, kept current. */
    public fun overview(): Flow<SyncOverview> = flow {
        val me = deviceId()
        val rows = store.observeLastSeq().conflate().map { SyncType.entries.associateWith { t -> t.tables.sumOf { store.rows(it) } } }
        emitAll(
            combine(records.overview(me), selection.switches, rows, store.observeSize()) { p, sw, r, size ->
                SyncOverview(sw[0], p, SyncType.entries.mapIndexed { i, t -> TypeOverview(t, sw[i + 1], r[t] ?: 0) }, size)
            },
        )
    }

    /** What this device plays now; null when nothing does. Sent to every connected peer. */
    public fun publish(p: RemotePlayback?) {
        peers.publish(p)
    }

    private suspend fun acceptLoop(s: TlsListener) {
        while (scope.isActive) {
            val socket = try {
                withContext(ioDispatcher) { s.accept() }
            } catch (ignored: IOException) {
                return
            }
            val handlers = runScope
            val held = AtomicReference<UnadmittedSlots.Slot?>(null)
            val c = Connection(socket, dialed = false, ioDispatcher, onClosed = { open -= socket }) { held.load()?.let(unadmitted::release) }
            held.store(unadmitted.hold(socket.remoteHost.orEmpty().substringBefore('%')) { c.close() })
            if (!opened(socket) || handlers == null) c.close() else handlers.launch { handle(c, pairing = false, expect = null, address = null) }
        }
    }

    private suspend fun dialLoop() {
        var previousFound: Set<String>? = null
        var previousAll: List<SyncDevice>? = null
        while (scope.isActive) {
            val me = deviceId()
            val all = dao.devices()
            val seenFound = discovery.found.value
            val peers = all.filter { it.id != me }
            // why: a member list change or a new mDNS find says the old failures no longer predict anything
            if (previousAll != null && previousAll != all) backoff.resetAll()
            val foundIds = seenFound.map { it.deviceId }.toSet()
            previousFound?.let { before -> (foundIds - before).forEach(backoff::reset) }
            previousAll = all
            previousFound = foundIds
            val handlers = runScope ?: return
            for (d in peers) {
                if (sessions.containsKey(d.id) || !backoff.due(d.id)) continue
                if (manualOnly && dao.peer(d.id)?.address == null) continue
                if (!dialing.add(d.id)) continue
                handlers.launch {
                    try {
                        dialPeer(d.id)
                    } finally {
                        dialing.remove(d.id)
                    }
                }
            }
            // why: compared with what this round saw, so a device added while the round ran is dialed at once, not a round later
            val notConnected = peers.map { it.id }.filter { !sessions.containsKey(it) }
            // why: a dial interval under a second (the tests use 100 ms) would leave coerceIn an empty range, which throws and ends this loop
            val wait = backoff.nextDueIn(notConnected)?.coerceIn(minOf(1_000, dialEveryMillis), dialEveryMillis) ?: dialEveryMillis
            withTimeoutOrNull(wait) { merge(discovery.found.filter { it != seenFound }, dao.observeDevices().filter { it != all }, kick.receiveAsFlow()).first() }
        }
    }

    /** The addresses this device dials [deviceId] at, in that order. */
    public suspend fun knownAddresses(deviceId: String): List<KnownAddress> {
        val p = dao.peer(deviceId)
        val mdns = discovery.found.value.firstOrNull { it.deviceId == deviceId }?.addresses.orEmpty()
        return (
            listOfNotNull(p?.address?.let { KnownAddress(it, AddressSource.MANUAL) }) +
                mdns.map { KnownAddress(it, AddressSource.FOUND) } +
                listOfNotNull(p?.lastAddress?.let { KnownAddress(it, AddressSource.LAST) })
            ).distinctBy { it.address }
    }

    /** A test connection to [address] (a TLS handshake, no data): says whether a tyba device answers there, and which. */
    public suspend fun probe(address: String): Probe = withContext(ioDispatcher) {
        val target = parseAddress(address) ?: return@withContext Probe(address, Reach.INVALID)
        if (!available) return@withContext Probe(address, Reach.NO_ROUTE)
        sockets.probe(address, target, identity(), CONNECT_TIMEOUT_MILLIS)
    }

    private suspend fun dialPeer(id: String) {
        var tried = false
        val known = knownAddresses(id).filter { !manualOnly || it.source == AddressSource.MANUAL }
        for (a in known.map { it.address }) {
            if (sessions.containsKey(id)) return
            val target = parseAddress(a) ?: continue
            tried = true
            val c = connect(target) ?: continue
            // why: a lost race with the peer's own dial leaves its connection in place, which is no failure
            if (!handle(c, pairing = false, expect = id, address = a) && isRunning && !sessions.containsKey(id)) backoff.failed(id)
            return
        }
        // why: a dial that stop() ended says nothing about the member, and a wait for it would hold up the next start
        if (!isRunning) return
        // why: with no address known nothing was dialed, so there is no cost to back off from
        if (tried) backoff.failed(id)
        records.unreachable(id)
    }

    // why: loop-bound (the dial loop tries the next address): one dial's failure, an Error out of the handshake included, is that address's and not the loop's; a cancellation is not caught
    private suspend fun connect(target: PeerAddress): Connection? = withContext(ioDispatcher) {
        runCatchingContained {
            val tls = sockets.tls(identity())
            val socket = tls.syncSocket()
            // why: the socket is closed unless it leaves in a Connection, whatever ended the dial
            var handedOver = false
            try {
                check(opened(socket)) { "sync stopped" }
                socket.connect(target, CONNECT_TIMEOUT_MILLIS)
                socket.soTimeout = READ_TIMEOUT_MILLIS
                socket.startHandshake()
                // why: an address can lead back to this device (a VPN that gives every client the same one); the next address may reach the peer
                if (deviceIdOf(socket.peerCertificate()) == identity().id) error("dialed itself")
                Connection(socket, dialed = true, ioDispatcher, onClosed = { open -= socket }).also { handedOver = true }
            } finally {
                if (!handedOver) {
                    open -= socket
                    socket.close()
                }
            }
        }.getOrNull()
    }

    /** True once the peer was admitted and its connection kept. */
    private suspend fun handle(c: Connection, pairing: Boolean, expect: String?, address: String?): Boolean {
        var admitted = false
        handleConnection(c, pairing, expect, address) { admitted = true }
        return admitted
    }

    private suspend fun handleConnection(c: Connection, pairing: Boolean, expect: String?, address: String?, onAdmitted: () -> Unit) {
        try {
            runCatchingContained {
                val me = identity()
                if (!c.dialed) {
                    withContext(ioDispatcher) {
                        c.socket.soTimeout = greetingTimeoutMillis
                        c.socket.startHandshake()
                    }
                }
                c.peerCert = c.socket.peerCertificate()
                c.peerId = deviceIdOf(c.peerCert)
                if (!greets(c.peerId, me.id, expect)) return
                // why: a peer that just paired dials as soon as it has stored this device, maybe before this side has stored it (#542)
                if (!c.dialed) pairingSession.awaitStored(c.peerId)
                val pairingOpen = pairingSession.acceptsRequest
                // why: ADR 0007, a device outside the group learns the name and nothing else; app and platform go to members only
                val knownMember = dao.device(c.peerId) != null
                val mine = Message.Hello(
                    name(),
                    DB_VERSION,
                    pairing = if (c.dialed) pairing else pairingOpen,
                    app = if (knownMember) syncHost.appVersion() else null,
                    platform = syncHost.description.takeIf { knownMember },
                )
                val greeting = greet(c.channel, mine) ?: return
                val hello = when (greeting) {
                    is Greeting.Tunnel -> null
                    is Greeting.Ready -> greeting.hello
                    is Greeting.Mismatch -> greeting.hello
                }
                if (hello != null) {
                    c.peerName = hello.name
                    c.peerHello = hello
                }
                val member = hello != null && dao.device(c.peerId) != null
                when (val a = admission(greeting, c.dialed, pairing, pairingOpen, member)) {
                    Admission.Drop -> return

                    Admission.Tunnel -> return relay(c, (greeting as Greeting.Tunnel).request)

                    is Admission.Mismatch -> {
                        if (a.pairingFailed) pairingSession.fail(PairingFailure.VERSION)
                        records.mismatched(c.peerId, checkNotNull(hello) { "a mismatch carries the greeting" }, a.problem, address)
                        return
                    }

                    Admission.PairingClosedThere -> {
                        pairingSession.fail(PairingFailure.CLOSED)
                        return
                    }

                    is Admission.Pair -> {
                        c.socket.soTimeout = PAIRING_TIMEOUT_MILLIS
                        val peer = PairingPeer(c.peerId, c.peerName, c.peerCert)
                        if (a.claim) pairingSession.answerRequest(c.channel, me, peer) else pairingSession.exchange(c.channel, me, peer, dialed = c.dialed, address = address)
                        return
                    }

                    is Admission.Reject -> {
                        c.channel.send(Message.Bye(a.reason))
                        // why: let the peer read Bye and close first so its startup frames do not hit a closed socket and trigger TCP RST (#566)
                        drainAfterBye(c.channel)
                        return
                    }

                    Admission.Admit -> {}
                }
                c.admit()
                if (!register(c, me.id)) return
                onAdmitted()
                val started = clock()
                var bye: String? = null
                var threw = false
                try {
                    runCatchingContained {
                        records.connected(c.peerId, c.dialed, address, c.socket.remoteHost?.substringBefore('%'), c.peerHello)
                        bye = peers.sync(c.channel, c.peerId, checkNotNull(hello) { "an admitted peer sent a hello" }) { sessions[c.peerId] === c }
                    }.onFailure { e ->
                        // why: a session that threw counts as failed below, a cancellation does not; the failure itself goes on to the handler of the whole connection
                        threw = true
                        throw e
                    }
                } finally {
                    // why: a session that ends in a Bye or an error at once is no success, or a peer that refuses us would be dialed every round (docs/sync.md)
                    // why: a session either side restarts on purpose (syncNow here, the peer's Bye) is no failed dial, and the next one starts at once
                    // why: a session that stop() ended is no failed dial either, and a wait for its peer would hold up the next start
                    val restart = bye == BYE_RESTART || c.peerId in restarting || !isRunning
                    if (c.dialed && !restart && sessionFailed(bye != null, threw, clock() - started)) backoff.failed(c.peerId) else backoff.succeeded(c.peerId)
                    val current = sessions.removeIf(c.peerId, c)
                    records.disconnected(c.peerId, current)
                    if (current && (restarting.remove(c.peerId) || restart)) kick.trySend(Unit)
                }
            }.onFailure { e ->
                // why: a connection that stop() closed did not fail
                if (!isRunning) return
                CrashReports.error("sync", e)
                if (pairing) pairingSession.fail(PairingFailure.PROTOCOL)
            }
        } finally {
            c.close()
        }
    }

    /** Hands a tunnel request to [peers]; the socket carries the bytes once the target is dialed. */
    private suspend fun relay(c: Connection, t: Message.Tunnel) {
        val mine = tunnelSockets.getOrCreate(c.peerId) { concurrentSet() }
        mine += c.socket
        try {
            peers.serveTunnel(c.peerId, t, c.channel, admit = c::admit) { up ->
                withContext(ioDispatcher) {
                    c.socket.soTimeout = 0
                    sockets.splice(c.socket.asUpstream(), up)
                }
            }
        } finally {
            mine -= c.socket
        }
    }

    /**
     * Opens a tunnel through [deviceId] to [host]:[port] (ADR 0007) on a new connection to the address the peer's session comes from.
     * The peer must be connected and offer the relay; just after a start this waits for it, up to [RELAY_RECONNECT_MILLIS]. Throws [TunnelException] with the peer's reason, or another IOException.
     */
    public suspend fun openTunnel(deviceId: String, host: String, port: Int): Upstream {
        awaitOffer(deviceId)
        val session = sessions[deviceId] ?: throw TunnelException(BYE_NOT_CONNECTED)
        val offered = offers.value[deviceId]?.takeIf { it.relay && it.port > 0 } ?: throw TunnelException(BYE_RELAY_OFF)
        val c = connect(PeerAddress(session.socket.remoteHost ?: throw TunnelException(BYE_UNREACHABLE), offered.port)) ?: throw TunnelException(BYE_UNREACHABLE)
        // why: the connection is closed unless its socket leaves as the tunnel's upstream, whatever ended the setup
        var handedOver = false
        try {
            if (deviceIdOf(c.socket.peerCertificate()) != deviceId) throw TunnelException(BYE_UNREACHABLE)
            c.channel.send(Message.Tunnel(host, port))
            val hello = c.channel.receive() as? Message.Hello ?: throw TunnelException(BYE_UNREACHABLE)
            if (hello.protocol < SYNC_PROTOCOL) throw TunnelException(BYE_VERSION)
            when (val m = c.channel.receive()) {
                Message.TunnelOpen -> {}
                is Message.Bye -> throw TunnelException(m.reason)
                else -> throw TunnelException(BYE_UNREACHABLE)
            }
            c.socket.soTimeout = 0
            return c.socket.asUpstream().also { handedOver = true }
        } finally {
            if (handedOver) open -= c.socket else c.close()
        }
    }

    // why: iOS closes sync off the screen, and a player opens its stream again as soon as the app is back, maybe before sync has started or reached the peer;
    // once sync has run for longer, a peer that is not there is away, and the request fails at once
    private suspend fun awaitOffer(deviceId: String) {
        val ranMillis = if (isRunning) (clock() - startedAtMillis).coerceAtLeast(0) else 0
        withTimeoutOrNull(RELAY_RECONNECT_MILLIS - ranMillis) { offers.first { deviceId in it } }
    }

    /** The loopback proxy into tunnels through [deviceId], made once per run. */
    public suspend fun relayProxy(deviceId: String): RelayProxy {
        val name = dao.device(deviceId)?.name ?: deviceId
        return relayProxies.getOrCreate(deviceId) { RelayProxy(deviceId, name, proxies) { h, p -> openTunnel(deviceId, h, p) } }
    }

    /** Keeps one connection per peer: the one dialed by the device with the smaller id, so both sides keep the same one. */
    private fun register(c: Connection, me: String): Boolean {
        // why: a dial that finishes after stop() must not register and sync while sync is off
        if (running?.isActive != true) return false
        fun dialer(x: Connection) = if (x.dialed) me else x.peerId
        while (true) {
            val existing = sessions.putIfMissing(c.peerId, c) ?: return true
            if (dialer(c) >= dialer(existing)) return false
            if (sessions.replaceIf(c.peerId, existing, c)) {
                existing.close()
                return true
            }
        }
    }

    private suspend fun drainAfterBye(channel: MessageChannel) {
        channel.readTimeout(REJECT_DRAIN_MILLIS)
        try {
            repeat(REJECT_DRAIN_FRAMES) { if (channel.receive() == null) return }
        } catch (ignored: IOException) {
            // peer closed or timed out after reading Bye; finally closes the socket next
        }
    }
}
