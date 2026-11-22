package io.gitlab.marcosfariasdev.tyba.core.sync

import io.gitlab.marcosfariasdev.tyba.core.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.core.library.DB_VERSION
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.boolPref
import io.gitlab.marcosfariasdev.tyba.core.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.rematchAll
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.library.set
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import io.gitlab.marcosfariasdev.tyba.core.network.LoopbackProxy
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.core.network.Upstream
import io.gitlab.marcosfariasdev.tyba.core.network.splice
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.io.encoding.Base64

public const val SYNC_PORT: Int = 47110

/** Whether this device syncs: it listens, announces itself and dials its group. Turned on by pairing. */
public val SyncOnPref: io.gitlab.marcosfariasdev.tyba.core.library.Pref<Boolean> = boolPref("device.sync.on", PrefScope.DEVICE, false)
/** Android only (ADR 0038): keep sync running with the app off screen, in a foreground service. Off by default. */
public val SyncReachablePref: io.gitlab.marcosfariasdev.tyba.core.library.Pref<Boolean> = boolPref("device.sync.reachable", PrefScope.DEVICE, false)

/** Whether device sync should run: it is on, and either the platform allows it now (the app is on screen) or this device is kept reachable. */
public fun syncShouldRun(on: Boolean, allowed: Boolean, reachable: Boolean): Boolean = on && (allowed || reachable)

/** The name the other devices show for this one; unset reads as the platform's name. */
public val DeviceNamePref: io.gitlab.marcosfariasdev.tyba.core.library.Pref<String?> = optionalStringPref("device.sync.name", PrefScope.DEVICE)
internal val IdentityPref = optionalStringPref("device.sync.identity", PrefScope.DEVICE)

public enum class PeerProblem {
    /** The peer runs a newer database: update this device. */
    UPDATE_THIS,
    UPDATE_PEER,
    /** The peer does not have this device in its group. */
    NOT_PAIRED_THERE,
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

/** The sync status view (ADR 0031): the peers, this device's switches, and how many entries the sync log holds. */
public data class SyncOverview(
    val paused: Boolean,
    val peers: List<PeerOverview>,
    val types: List<TypeOverview>,
    val logSize: Long,
) {
    /** [peer]'s state as this device shows it: [PeerState.PAUSED] while sync is paused here. */
    fun stateOf(peer: PeerOverview): PeerState = if (paused) PeerState.PAUSED else peer.state
}

private const val READ_TIMEOUT_MILLIS = 90_000
private const val PAIRING_TIMEOUT_MILLIS = 180_000
private const val ANSWER_TIMEOUT_MILLIS = 120_000L
private const val CONNECT_TIMEOUT_MILLIS = 4_000
private const val PRUNE_EVERY_MILLIS = 6 * 60 * 60 * 1000L
private const val MAX_UNADMITTED = 4

/** "host", "host:port", "[v6]:port" or "[v6]"; null when it is not one. */
public fun parseAddress(text: String, defaultPort: Int = SYNC_PORT): InetSocketAddress? {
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
    return InetSocketAddress.createUnresolved(host, p)
}

/** [onAdmitted] runs once, when the peer is [admit]ted or the connection closes before. */
private class Connection(val socket: SSLSocket, val dialed: Boolean, onAdmitted: () -> Unit = {}) {
    val channel = SocketChannel(socket)
    lateinit var peerCert: X509Certificate
    lateinit var peerId: String
    var peerName: String = ""
    var peerHello: Message.Hello? = null
    private val pending = AtomicReference<(() -> Unit)?>(onAdmitted)

    /** The peer is a group member: its frames may be as large as a sync page. */
    fun admit() {
        channel.maxFrameBytes = MAX_FRAME_BYTES
        pending.getAndSet(null)?.invoke()
    }

    fun close() {
        pending.getAndSet(null)?.invoke()
        channel.close()
    }
}

/**
 * Device sync at run time (ADR 0028): listens for the group's devices, dials them (manual address, mDNS, last address that worked),
 * pairs new ones, streams changes both ways and carries what each device plays.
 */
public class SyncService(
    private val library: Library,
    private val discovery: Discovery = NoDiscovery,
    private val platformName: String = "tyba",
    private val port: Int = SYNC_PORT,
    private val dialEveryMillis: Long = 15_000,
    /** How a tunnel's target is dialed on this device; tests point it at a local server. */
    private val tunnelDial: (String, Int) -> Upstream = ::dialPublic,
) {
    public val store: SyncStore = SyncStore(library.db, library.clock)
    private val dao get() = library.db.sync()
    /** This device's switches: what it syncs, and what it pulls again in full. */
    public val selection: SyncSelection = SyncSelection(library, store) { val me = identity().id; dao.devices().map { it.id }.filter { it != me } }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycle = Mutex()
    private var running: Job? = null
    private var server: SSLServerSocket? = null
    private var identity: DeviceIdentity? = null
    private val sessions = ConcurrentHashMap<String, Connection>()
    private val dialing = ConcurrentHashMap.newKeySet<String>()
    private val kick = Channel<Unit>(Channel.CONFLATED)
    /** Peers whose connection [syncNow] closed; their end dials again at once. */
    private val restarting = ConcurrentHashMap.newKeySet<String>()
    private val records = PeerRecords(library, store)
    private val unadmitted = AtomicInteger()

    private val _port = MutableStateFlow<Int?>(null)
    /** The port this device listens on while it runs. */
    public val boundPort: StateFlow<Int?> = _port.asStateFlow()
    public val status: StateFlow<Map<String, PeerStatus>> = records.status
    /** The last playback each peer told about this run, by device id. */
    public val remote: StateFlow<Map<String, RemotePlayback>> = records.remote
    private val local = MutableStateFlow<RemotePlayback?>(null)
    private val relayAllowed get() = library.relayAllowed
    private val offer: Flow<Message.Offer> =
        combine(library.pref(RelayOnPref), relayAllowed, library.pref(ProxyPref), library.db.extensions().observeInstalled(), _port) { on, allowed, proxy, exts, p ->
            Message.Offer(on && allowed && proxy == null, exts.map { it.id }.sorted(), p ?: 0)
        }.distinctUntilChanged()
    // why: match groups are derived on each device (ADR 0040), so a batch that changes their inputs rebuilds them
    private val session = SyncSession(store, dao, library.clock, local, offer, onApplied = { tables ->
        if (tables.any { it in io.gitlab.marcosfariasdev.tyba.core.library.MATCH_INPUTS }) try {
            library.rematchAll()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // why: stale groups only show a copy twice until the next feed write rebuilds them
        }
    })
    /** What each connected peer offers as a relay, by device id. */
    public val offers: StateFlow<Map<String, Message.Offer>> = records.offers
    /** Tunnels open through this device now, by the peer that asked for them. */
    public val tunnels: StateFlow<Map<String, Int>> = records.tunnels
    private val tunnelCount = AtomicInteger()
    private val tunnelSockets = ConcurrentHashMap.newKeySet<SSLSocket>()
    private val relayProxies = ConcurrentHashMap<String, RelayProxy>()
    private val _pairing = MutableStateFlow<PairingState?>(null)
    public val pairing: StateFlow<PairingState?> = _pairing.asStateFlow()
    /** The peer whose code [pairing] shows, and where the user's answer goes. */
    private var answer: Pair<String, CompletableDeferred<Boolean>>? = null
    /** One pairing exchange at a time, dialed or answered. */
    private val pairingBusy = AtomicBoolean(false)
    private val _paused = MutableStateFlow(0L)
    /** Bumped when a peer starts playing, so this device pauses (handoff). */
    public val pauseRequests: StateFlow<Long> = _paused.asStateFlow()

    public val isRunning: Boolean get() = running?.isActive == true

    public val found: StateFlow<List<Found>> get() = discovery.found

    private val _discovering = MutableStateFlow(false)
    /** Whether mDNS started; false while sync is off or when it failed to start. */
    public val discovering: StateFlow<Boolean> = _discovering.asStateFlow()

    public suspend fun identity(): DeviceIdentity = identity ?: lifecycle.withLock { identity ?: loadIdentity().also { identity = it } }

    private suspend fun loadIdentity(): DeviceIdentity =
        library.prefValue(IdentityPref)?.let(DeviceIdentity::decode) ?: DeviceIdentity.generate().also { library.set(IdentityPref, it.encode()) }

    public suspend fun name(): String = library.prefValue(DeviceNamePref)?.takeIf { it.isNotBlank() } ?: platformName

    /** The other members of the group. */
    public fun devices(): Flow<List<SyncDevice>> = dao.observeDevices().map { l -> l.filter { it.id != identity?.id } }

    public fun peers(): Flow<List<SyncPeer>> = dao.observePeers()

    public suspend fun start() {
        val me = identity()
        lifecycle.withLock {
            if (running?.isActive == true) return
            store.start(me.id)
            val tls = syncTls(me)
            val s = (runCatching { tls.serverSocketFactory.createServerSocket(port) }.getOrNull() ?: tls.serverSocketFactory.createServerSocket(0)) as SSLServerSocket
            s.needClientAuth = true
            server = s
            _port.value = s.localPort
            _discovering.value = runCatching { discovery.start(me.id, name(), s.localPort) }.isSuccess
            running = scope.launch {
                launch { acceptLoop(s) }
                launch { dialLoop() }
                launch { while (isActive) { store.prune(); delay(PRUNE_EVERY_MILLIS) } }
                launch { selection.switches.distinctUntilChanged().drop(1).collect { syncNow() } }
            }
        }
    }

    public suspend fun stop() {
        lifecycle.withLock {
            val job = running ?: return
            running = null
            runCatching { server?.close() }
            server = null
            _port.value = null
            sessions.values.forEach { it.close() }
            tunnelSockets.forEach { runCatching { it.close() } }
            job.cancelAndJoin()
            runCatching { discovery.stop() }
            _discovering.value = false
            records.allDisconnected()
        }
    }

    /** Waits up to [timeoutMillis] until every member has sent what it had or could not be reached; false on timeout. */
    public suspend fun awaitCaughtUp(timeoutMillis: Long): Boolean = withTimeoutOrNull(timeoutMillis) {
        val me = identity().id
        val members = dao.devices().map { it.id }.filter { it != me }
        if (members.isEmpty()) return@withTimeoutOrNull true
        status.first { s -> members.all { s[it]?.caughtUp == true || s[it]?.unreachable == true } }
        true
    } ?: false

    /**
     * Dials every member not connected now and waits up to [timeoutMillis] until each has sent what it had or could not be reached;
     * false on timeout. A connected member already streams its changes, so only the others are waited for afresh.
     */
    public suspend fun catchUp(timeoutMillis: Long): Boolean {
        records.awaitAfresh()
        kick.trySend(Unit)
        return awaitCaughtUp(timeoutMillis)
    }

    /** Lets another device pair with this one until [closePairing]; starts the service if it was off. */
    public suspend fun openPairing() {
        start()
        _pairing.value = PairingState.Open
    }

    public fun closePairing() {
        answer?.second?.complete(false)
        _pairing.value = null
    }

    /** Pairs with what the user typed or scanned: a [PairLink] or one address. */
    public suspend fun pairTo(text: String) {
        val link = PairLink.parse(text)
        if (link != null) pair(*link.addresses.toTypedArray(), expect = link.deviceId) else pair(text)
    }

    /** What this device's pairing QR code carries; null while sync is off. */
    public suspend fun pairLink(): PairLink? {
        val p = _port.value ?: return null
        val addresses = localNetwork().map { a -> if (':' in a.address) "[${a.address}]:$p" else "${a.address}:$p" }
        return PairLink(identity().id, name(), addresses).takeIf { addresses.isNotEmpty() }
    }

    /**
     * Dials [addresses] in turn, until one answers, to pair; the outcome arrives in [pairing].
     * With [expect], an address that leads to another device is skipped (a scanned [PairLink]). Does nothing while a pairing runs.
     */
    public suspend fun pair(vararg addresses: String, expect: String? = null) {
        start()
        if (!pairingBusy.compareAndSet(false, true)) return
        val targets = addresses.mapNotNull { a -> parseAddress(a)?.let { a to it } }
        if (targets.isEmpty()) {
            pairingBusy.set(false)
            return run { _pairing.value = PairingState.Failed(PairingFailure.UNREACHABLE) }
        }
        _pairing.value = PairingState.Connecting(targets.first().first)
        scope.launch {
            try {
                for ((address, target) in targets) {
                    val c = connect(target) ?: continue
                    if (expect != null && deviceIdOf(c.socket.session.peerCertificates.single() as X509Certificate) != expect) { c.close(); continue }
                    handle(c, pairing = true, expect = expect, address = address)
                    return@launch
                }
                _pairing.value = PairingState.Failed(PairingFailure.UNREACHABLE)
            } finally {
                pairingBusy.set(false)
            }
        }
    }

    /** The user's answer to "do the codes match?" for [PairingState.Compare.peerId]; ignored when another peer's code is shown. */
    public fun answer(peerId: String, accepted: Boolean) { answer?.takeIf { it.first == peerId }?.second?.complete(accepted) }

    public suspend fun remove(deviceId: String) {
        dao.deleteDevice(deviceId)
        sessions.remove(deviceId)?.close()
        relayProxies.remove(deviceId)?.close()
        records.forget(deviceId)
        selection.forget(deviceId)
    }

    /** A manual address (a VPN name or IP) for [deviceId]; null or blank clears it. */
    public suspend fun setAddress(deviceId: String, address: String?) {
        val p = dao.peer(deviceId) ?: SyncPeer(deviceId)
        dao.putPeer(p.copy(address = address?.trim()?.takeIf { it.isNotEmpty() }))
    }

    public suspend fun rename(name: String) {
        library.set(DeviceNamePref, name.trim().takeIf { it.isNotEmpty() })
        val me = identity()
        dao.device(me.id)?.let { dao.putDevice(it.copy(name = name())) }
    }

    /** Reconnects to every member now, so each exchange starts over with this device's current switches. */
    public fun syncNow() {
        sessions.forEach { (id, c) -> restarting += id; c.close() }
        kick.trySend(Unit)
    }

    /** The status view's state, kept current. */
    public fun overview(): Flow<SyncOverview> = flow {
        val me = identity().id
        val rows = store.observeLastSeq().conflate().map { SyncType.entries.associateWith { t -> t.tables.sumOf { store.rows(it) } } }
        emitAll(combine(records.overview(me), selection.switches, rows, store.observeSize()) { p, sw, r, size ->
            SyncOverview(sw[0], p, SyncType.entries.mapIndexed { i, t -> TypeOverview(t, sw[i + 1], r[t] ?: 0) }, size)
        })
    }

    /** What this device plays now; null when nothing does. Sent to every connected peer. */
    public fun publish(p: RemotePlayback?) { local.value = p }

    private suspend fun acceptLoop(s: SSLServerSocket) {
        while (scope.isActive) {
            val socket = try { withContext(Dispatchers.IO) { s.accept() as SSLSocket } } catch (e: SocketException) { return }
            if (unadmitted.incrementAndGet() > MAX_UNADMITTED) {
                unadmitted.decrementAndGet()
                runCatching { socket.close() }
                continue
            }
            scope.launch { handle(Connection(socket, dialed = false) { unadmitted.decrementAndGet() }, pairing = false, expect = null, address = null) }
        }
    }

    private suspend fun dialLoop() {
        while (scope.isActive) {
            val me = identity().id
            val all = dao.devices()
            val seenFound = discovery.found.value
            val peers = all.filter { it.id != me }
            for (d in peers) {
                if (sessions.containsKey(d.id) || !dialing.add(d.id)) continue
                scope.launch {
                    try { dialPeer(d.id) } finally { dialing.remove(d.id) }
                }
            }
            // why: compared with what this round saw, so a device added while the round ran is dialed at once, not a round later
            withTimeoutOrNull(dialEveryMillis) { merge(discovery.found.filter { it != seenFound }, dao.observeDevices().filter { it != all }, kick.receiveAsFlow()).first() }
        }
    }

    /** The addresses this device dials [deviceId] at, in that order. */
    public suspend fun knownAddresses(deviceId: String): List<KnownAddress> {
        val p = dao.peer(deviceId)
        val mdns = discovery.found.value.firstOrNull { it.deviceId == deviceId }?.addresses.orEmpty()
        return (listOfNotNull(p?.address?.let { KnownAddress(it, AddressSource.MANUAL) }) +
            mdns.map { KnownAddress(it, AddressSource.FOUND) } +
            listOfNotNull(p?.lastAddress?.let { KnownAddress(it, AddressSource.LAST) })).distinctBy { it.address }
    }

    /** A test connection to [address] (a TLS handshake, no data): says whether a tyba device answers there, and which. */
    public suspend fun probe(address: String): Probe = withContext(Dispatchers.IO) {
        val target = parseAddress(address) ?: return@withContext Probe(address, Reach.INVALID)
        val resolved = InetSocketAddress(target.hostString, target.port)
        if (resolved.isUnresolved) return@withContext Probe(address, Reach.UNKNOWN_HOST)
        val socket = syncTls(identity()).socketFactory.createSocket() as SSLSocket
        try {
            val started = System.nanoTime()
            try {
                socket.connect(resolved, CONNECT_TIMEOUT_MILLIS)
            } catch (e: NoRouteToHostException) {
                return@withContext Probe(address, Reach.NO_ROUTE)
            } catch (e: ConnectException) {
                return@withContext Probe(address, if ("unreachable" in e.message.orEmpty().lowercase()) Reach.NO_ROUTE else Reach.REFUSED)
            } catch (e: SocketTimeoutException) {
                return@withContext Probe(address, Reach.TIMED_OUT)
            } catch (e: UnknownHostException) {
                return@withContext Probe(address, Reach.UNKNOWN_HOST)
            } catch (e: SocketException) {
                return@withContext Probe(address, Reach.NO_ROUTE)
            }
            val millis = (System.nanoTime() - started) / 1_000_000
            val id = runCatching {
                socket.soTimeout = CONNECT_TIMEOUT_MILLIS
                socket.startHandshake()
                deviceIdOf(socket.session.peerCertificates.single() as X509Certificate)
            }.getOrNull() ?: return@withContext Probe(address, Reach.NOT_TYBA, millis)
            Probe(address, if (id == identity().id) Reach.THIS_DEVICE else Reach.REACHABLE, millis, id)
        } finally {
            runCatching { socket.close() }
        }
    }

    private suspend fun dialPeer(id: String) {
        for (a in knownAddresses(id).map { it.address }) {
            if (sessions.containsKey(id)) return
            val target = parseAddress(a) ?: continue
            val c = connect(target) ?: continue
            handle(c, pairing = false, expect = id, address = a)
            return
        }
        records.unreachable(id)
    }

    private suspend fun connect(target: InetSocketAddress): Connection? = withContext(Dispatchers.IO) {
        runCatching {
            val tls = syncTls(identity())
            val socket = tls.socketFactory.createSocket() as SSLSocket
            try {
                socket.connect(InetSocketAddress(target.hostString, target.port), CONNECT_TIMEOUT_MILLIS)
                socket.soTimeout = READ_TIMEOUT_MILLIS
                socket.startHandshake()
                // why: an address can lead back to this device (a VPN that gives every client the same one); the next address may reach the peer
                if (deviceIdOf(socket.session.peerCertificates.single() as X509Certificate) == identity().id) error("dialed itself")
                Connection(socket, dialed = true)
            } catch (e: Exception) {
                socket.close()
                throw e
            }
        }.getOrNull()
    }

    private suspend fun handle(c: Connection, pairing: Boolean, expect: String?, address: String?) {
        try {
            val me = identity()
            if (!c.dialed) withContext(Dispatchers.IO) {
                c.socket.soTimeout = READ_TIMEOUT_MILLIS
                c.socket.startHandshake()
            }
            c.peerCert = c.socket.session.peerCertificates.single() as X509Certificate
            c.peerId = deviceIdOf(c.peerCert)
            if (c.peerId == me.id || (expect != null && c.peerId != expect)) return
            val pairingOpen = _pairing.value == PairingState.Open && !pairingBusy.get()
            val mine = Message.Hello(name(), DB_VERSION, pairing = if (c.dialed) pairing else pairingOpen, app = library.appVersion, platform = library.platformDescription)
            val greeting = greet(c.channel, mine) ?: return
            val hello = when (greeting) {
                is Greeting.Tunnel -> return run { if (!c.dialed) serveTunnel(c, greeting.request) }
                is Greeting.Ready -> greeting.hello
                is Greeting.Mismatch -> greeting.hello
            }
            c.peerName = hello.name
            c.peerHello = hello
            val wantsPairing = if (c.dialed) pairing else hello.pairing
            if (greeting is Greeting.Mismatch) {
                if (wantsPairing) _pairing.value = PairingState.Failed(PairingFailure.VERSION)
                records.mismatched(c.peerId, hello, greeting.problem, address)
                return
            }
            if (wantsPairing) {
                when {
                    c.dialed && !hello.pairing -> _pairing.value = PairingState.Failed(PairingFailure.CLOSED)
                    c.dialed -> runPairing(c, me, address)
                    !pairingOpen || !pairingBusy.compareAndSet(false, true) -> c.channel.send(Message.Bye(BYE_PAIRING_CLOSED))
                    else -> try { runPairing(c, me, address) } finally { pairingBusy.set(false) }
                }
                return
            }
            if (dao.device(c.peerId) == null) {
                c.channel.send(Message.Bye(BYE_NOT_PAIRED))
                return
            }
            c.admit()
            if (!register(c, me.id)) return
            try {
                records.connected(c.peerId, c.dialed, address, c.socket.inetAddress?.hostAddress?.substringBefore('%'), c.peerHello)
                dao.device(c.peerId)?.takeIf { it.name != c.peerName && c.peerName.isNotBlank() }?.let { dao.putDevice(it.copy(name = c.peerName)) }
                val exchange = selection.exchange(c.peerId)
                val bye = session.run(
                    c.channel, c.peerId, exchange.selection,
                    onCaughtUp = {
                        records.caughtUp(c.peerId)
                        exchange.caughtUp()
                    },
                    onRemote = { onRemote(c.peerId, it) },
                    onIncoming = { received, remaining -> records.incoming(c.peerId, received, remaining) },
                    onSent = { upTo, tables -> records.sentUpTo(c.peerId, upTo, tables) },
                    onOffer = { o -> if (sessions[c.peerId] === c) records.offered(c.peerId, o) },
                    onPull = { p -> records.pulled(c.peerId, p) },
                    onCount = { sent, received -> records.counted(c.peerId, sent, received) },
                )
                if (bye == BYE_NOT_PAIRED) records.notPaired(c.peerId)
            } finally {
                val current = sessions.remove(c.peerId, c)
                records.disconnected(c.peerId, current)
                if (current && restarting.remove(c.peerId)) kick.trySend(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CrashReports.error("sync", e)
            if (pairing) _pairing.value = PairingState.Failed(PairingFailure.PROTOCOL)
        } finally {
            c.close()
        }
    }

    /** Answers a tunnel request (ADR 0037): only from a member, only with the relay on and no proxy set, at most [MAX_TUNNELS], only to a public target. */
    private suspend fun serveTunnel(c: Connection, t: Message.Tunnel) {
        if (dao.device(c.peerId) == null) return c.channel.send(Message.Bye(BYE_NOT_PAIRED))
        c.admit()
        if (!library.prefValue(RelayOnPref) || !relayAllowed.value) return c.channel.send(Message.Bye(BYE_RELAY_OFF))
        // why: the relay resolves the target itself to check it is public, and that lookup would go around the proxy (ADR 0024)
        if (library.prefValue(ProxyPref) != null) return c.channel.send(Message.Bye(BYE_PROXY_SET))
        if (tunnelCount.incrementAndGet() > MAX_TUNNELS) {
            tunnelCount.decrementAndGet()
            return c.channel.send(Message.Bye(BYE_BUSY))
        }
        records.tunnelOpened(c.peerId)
        tunnelSockets += c.socket
        try {
            val up = withContext(Dispatchers.IO) {
                try {
                    tunnelDial(t.host, t.port)
                } catch (e: TunnelException) {
                    null.also { c.channel.send(Message.Bye(e.reason)) }
                } catch (e: java.io.IOException) {
                    null.also { c.channel.send(Message.Bye(BYE_UNREACHABLE)) }
                }
            } ?: return
            up.socket.use {
                c.channel.send(Message.TunnelOpen)
                withContext(Dispatchers.IO) {
                    c.socket.soTimeout = 0
                    splice(c.socket, c.channel.input, up.socket, up.input)
                }
            }
        } finally {
            tunnelSockets -= c.socket
            tunnelCount.decrementAndGet()
            records.tunnelClosed(c.peerId)
        }
    }

    /**
     * Opens a tunnel through [deviceId] to [host]:[port] (ADR 0037) on a new connection to the address the peer's session comes from.
     * The peer must be connected and offer the relay. Throws [TunnelException] with the peer's reason, or another IOException.
     */
    public suspend fun openTunnel(deviceId: String, host: String, port: Int): Upstream {
        val session = sessions[deviceId] ?: throw TunnelException(BYE_NOT_CONNECTED)
        val offered = offers.value[deviceId]?.takeIf { it.relay && it.port > 0 } ?: throw TunnelException(BYE_RELAY_OFF)
        val c = connect(InetSocketAddress(session.socket.inetAddress, offered.port)) ?: throw TunnelException(BYE_UNREACHABLE)
        try {
            if (deviceIdOf(c.socket.session.peerCertificates.single() as X509Certificate) != deviceId) throw TunnelException(BYE_UNREACHABLE)
            c.channel.send(Message.Tunnel(host, port))
            val hello = c.channel.receive() as? Message.Hello ?: throw TunnelException(BYE_UNREACHABLE)
            if (hello.protocol < SYNC_PROTOCOL) throw TunnelException(BYE_VERSION)
            when (val m = c.channel.receive()) {
                Message.TunnelOpen -> {}
                is Message.Bye -> throw TunnelException(m.reason)
                else -> throw TunnelException(BYE_UNREACHABLE)
            }
            c.socket.soTimeout = 0
            return Upstream(c.socket, c.channel.input)
        } catch (e: Exception) {
            c.close()
            throw e
        }
    }

    /** The loopback proxy into tunnels through [deviceId], made once per run. */
    public suspend fun relayProxy(deviceId: String): RelayProxy {
        val name = dao.device(deviceId)?.name ?: deviceId
        return relayProxies.getOrPut(deviceId) { RelayProxy(deviceId, name, LoopbackProxy { h, p -> runBlocking { openTunnel(deviceId, h, p) } }) }
    }

    /** Keeps one connection per peer: the one dialed by the device with the smaller id, so both sides keep the same one. */
    private fun register(c: Connection, me: String): Boolean {
        fun dialer(x: Connection) = if (x.dialed) me else x.peerId
        while (true) {
            val existing = sessions.putIfAbsent(c.peerId, c) ?: return true
            if (dialer(c) >= dialer(existing)) return false
            if (sessions.replace(c.peerId, existing, c)) { existing.close(); return true }
        }
    }

    // why: [RemotePlayback.atMillis] is read on the sender's clock; on arrival it becomes this device's, so a position can be carried forward here
    private fun onRemote(peer: String, received: RemotePlayback?) {
        val before = records.heard(peer, received)
        if (received != null && received.playing && before?.playing != true && local.value?.playing == true) _paused.update { it + 1 }
    }

    private suspend fun runPairing(c: Connection, me: DeviceIdentity, address: String?) {
        c.socket.soTimeout = PAIRING_TIMEOUT_MILLIS
        val failure = exchangePairing(
            c.channel, c.dialed, me.certificate, c.peerCert,
            ask = { code ->
                val asked = CompletableDeferred<Boolean>()
                answer = c.peerId to asked
                _pairing.value = PairingState.Compare(code, c.peerId, c.peerName)
                withTimeoutOrNull(ANSWER_TIMEOUT_MILLIS) { asked.await() }
            },
            onAccepted = { _pairing.value = PairingState.Waiting(c.peerName) },
        )
        if (failure != null) return fail(failure)
        val now = library.clock()
        if (dao.device(me.id) == null) dao.putDevice(SyncDevice(me.id, name(), me.certificateText, now))
        dao.putDevice(SyncDevice(c.peerId, c.peerName, Base64.encode(c.peerCert.encoded), now))
        dao.putPeer((dao.peer(c.peerId) ?: SyncPeer(c.peerId)).let { if (c.dialed) it.copy(lastAddress = address) else it })
        library.set(SyncOnPref, true)
        _pairing.value = PairingState.Paired(c.peerName)
    }

    private fun fail(reason: PairingFailure) { _pairing.value = PairingState.Failed(reason) }
}
