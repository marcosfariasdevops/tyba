package io.gitlab.marcosfariasdev.tyba.core.sync

import io.gitlab.marcosfariasdev.tyba.core.library.DB_VERSION
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.core.library.boolPref
import io.gitlab.marcosfariasdev.tyba.core.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.library.set
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.SocketException
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import kotlin.io.encoding.Base64

public const val SYNC_PORT: Int = 47110

/** Whether this device syncs: it listens, announces itself and dials its group. Turned on by pairing. */
public val SyncOnPref: io.gitlab.marcosfariasdev.tyba.core.library.Pref<Boolean> = boolPref("device.sync.on", PrefScope.DEVICE, false)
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

/** [caughtUp]: this connection has received everything the peer had when it connected. [unreachable]: every known address failed in the last dial round. */
public data class PeerStatus(
    val connected: Boolean,
    val address: String? = null,
    val problem: PeerProblem? = null,
    val caughtUp: Boolean = false,
    val unreachable: Boolean = false,
)

private const val PAGE = 200
private const val PING_EVERY_MILLIS = 30_000L
private const val READ_TIMEOUT_MILLIS = 90_000
private const val PAIRING_TIMEOUT_MILLIS = 180_000
private const val ANSWER_TIMEOUT_MILLIS = 120_000L
private const val CONNECT_TIMEOUT_MILLIS = 4_000
private const val PRUNE_EVERY_MILLIS = 6 * 60 * 60 * 1000L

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

private class Connection(val socket: SSLSocket, val dialed: Boolean) {
    val input = DataInputStream(BufferedInputStream(socket.inputStream))
    val output = DataOutputStream(BufferedOutputStream(socket.outputStream))
    private val writeLock = Mutex()
    lateinit var peerCert: X509Certificate
    lateinit var peerId: String
    var peerName: String = ""

    suspend fun send(m: Message) = writeLock.withLock { withContext(Dispatchers.IO) { output.writeMessage(m) } }
    suspend fun receive(): Message? = withContext(Dispatchers.IO) { input.readMessage() }
    fun close() { runCatching { socket.close() } }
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
) {
    public val store: SyncStore = SyncStore(library.db, library.clock)
    private val dao get() = library.db.sync()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lifecycle = Mutex()
    private var running: Job? = null
    private var server: SSLServerSocket? = null
    private var identity: DeviceIdentity? = null
    private val sessions = ConcurrentHashMap<String, Connection>()
    private val dialing = ConcurrentHashMap.newKeySet<String>()

    private val _port = MutableStateFlow<Int?>(null)
    /** The port this device listens on while it runs. */
    public val boundPort: StateFlow<Int?> = _port.asStateFlow()
    private val _status = MutableStateFlow<Map<String, PeerStatus>>(emptyMap())
    public val status: StateFlow<Map<String, PeerStatus>> = _status.asStateFlow()
    private val _remote = MutableStateFlow<Map<String, RemotePlayback>>(emptyMap())
    /** The last playback each peer told about this run, by device id. */
    public val remote: StateFlow<Map<String, RemotePlayback>> = _remote.asStateFlow()
    private val local = MutableStateFlow<RemotePlayback?>(null)
    private val _pairing = MutableStateFlow<PairingState?>(null)
    public val pairing: StateFlow<PairingState?> = _pairing.asStateFlow()
    private var answer: CompletableDeferred<Boolean>? = null
    private val _paused = MutableStateFlow(0L)
    /** Bumped when a peer starts playing, so this device pauses (handoff). */
    public val pauseRequests: StateFlow<Long> = _paused.asStateFlow()

    public val isRunning: Boolean get() = running?.isActive == true

    public val found: StateFlow<List<Found>> get() = discovery.found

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
            runCatching { discovery.start(me.id, name(), s.localPort) }
            running = scope.launch {
                launch { acceptLoop(s) }
                launch { dialLoop() }
                launch { while (isActive) { store.prune(); delay(PRUNE_EVERY_MILLIS) } }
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
            job.cancelAndJoin()
            runCatching { discovery.stop() }
            _status.update { m -> m.mapValues { it.value.copy(connected = false) } }
        }
    }

    /** Waits up to [timeoutMillis] until every member has sent what it had or could not be reached; false on timeout. */
    public suspend fun awaitCaughtUp(timeoutMillis: Long): Boolean = withTimeoutOrNull(timeoutMillis) {
        val me = identity().id
        val members = dao.devices().map { it.id }.filter { it != me }
        if (members.isEmpty()) return@withTimeoutOrNull true
        _status.first { s -> members.all { s[it]?.caughtUp == true || s[it]?.unreachable == true } }
        true
    } ?: false

    /** Lets another device pair with this one until [closePairing]; starts the service if it was off. */
    public suspend fun openPairing() {
        start()
        _pairing.value = PairingState.Open
    }

    public fun closePairing() {
        answer?.complete(false)
        _pairing.value = null
    }

    /** Dials [address] to pair; the outcome arrives in [pairing]. */
    public suspend fun pair(address: String) {
        start()
        val target = parseAddress(address) ?: return run { _pairing.value = PairingState.Failed(PairingFailure.UNREACHABLE) }
        _pairing.value = PairingState.Connecting(address)
        scope.launch {
            val c = connect(target) ?: return@launch run { _pairing.value = PairingState.Failed(PairingFailure.UNREACHABLE) }
            handle(c, pairing = true, expect = null, address = address)
        }
    }

    /** The user's answer to "do the codes match?". */
    public fun answer(accepted: Boolean) { answer?.complete(accepted) }

    public suspend fun remove(deviceId: String) {
        dao.deleteDevice(deviceId)
        dao.deletePeer(deviceId)
        sessions.remove(deviceId)?.close()
        _status.update { it - deviceId }
        _remote.update { it - deviceId }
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

    /** What this device plays now; null when nothing does. Sent to every connected peer. */
    public fun publish(p: RemotePlayback?) { local.value = p }

    private suspend fun acceptLoop(s: SSLServerSocket) {
        while (scope.isActive) {
            val socket = try { withContext(Dispatchers.IO) { s.accept() as SSLSocket } } catch (e: SocketException) { return }
            scope.launch { handle(Connection(socket, dialed = false), pairing = false, expect = null, address = null) }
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
            withTimeoutOrNull(dialEveryMillis) { merge(discovery.found.filter { it != seenFound }, dao.observeDevices().filter { it != all }).first() }
        }
    }

    private suspend fun dialPeer(id: String) {
        val p = dao.peer(id)
        val mdns = discovery.found.value.firstOrNull { it.deviceId == id }?.let { "${if (':' in it.host) "[${it.host}]" else it.host}:${it.port}" }
        for (a in listOfNotNull(p?.address, mdns, p?.lastAddress).distinct()) {
            if (sessions.containsKey(id)) return
            val target = parseAddress(a) ?: continue
            val c = connect(target) ?: continue
            handle(c, pairing = false, expect = id, address = a)
            return
        }
        _status.update { it + (id to (it[id] ?: PeerStatus(false)).copy(connected = false, unreachable = true)) }
    }

    private suspend fun connect(target: InetSocketAddress): Connection? = withContext(Dispatchers.IO) {
        runCatching {
            val tls = syncTls(identity())
            val socket = tls.socketFactory.createSocket() as SSLSocket
            try {
                socket.connect(InetSocketAddress(target.hostString, target.port), CONNECT_TIMEOUT_MILLIS)
                socket.soTimeout = READ_TIMEOUT_MILLIS
                socket.startHandshake()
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
            val pairingOpen = _pairing.value == PairingState.Open
            c.send(Message.Hello(name(), DB_VERSION, pairing = if (c.dialed) pairing else pairingOpen))
            val hello = c.receive() as? Message.Hello ?: return
            c.peerName = hello.name
            val wantsPairing = if (c.dialed) pairing else hello.pairing
            if (hello.protocol != SYNC_PROTOCOL || hello.dbVersion != DB_VERSION) {
                if (wantsPairing) _pairing.value = PairingState.Failed(PairingFailure.VERSION)
                recordVersion(c.peerId, hello.dbVersion, address)
                c.send(Message.Bye("version"))
                return
            }
            if (wantsPairing) {
                when {
                    c.dialed && !hello.pairing -> _pairing.value = PairingState.Failed(PairingFailure.CLOSED)
                    !c.dialed && !pairingOpen -> c.send(Message.Bye("pairing closed"))
                    else -> runPairing(c, me, address)
                }
                return
            }
            if (dao.device(c.peerId) == null) {
                c.send(Message.Bye("not paired"))
                return
            }
            if (!register(c, me.id)) return
            try {
                connected(c, address)
                runSync(c)
            } finally {
                sessions.remove(c.peerId, c)
                _remote.update { m -> m[c.peerId]?.let { m + (c.peerId to it.copy(playing = false)) } ?: m }
                _status.update { it + (c.peerId to (it[c.peerId] ?: PeerStatus(false)).copy(connected = false)) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (pairing) _pairing.value = PairingState.Failed(PairingFailure.PROTOCOL)
        } finally {
            c.close()
        }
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

    private suspend fun connected(c: Connection, address: String?) {
        val p = dao.peer(c.peerId) ?: SyncPeer(c.peerId)
        val reached = if (c.dialed) address ?: p.lastAddress else p.lastAddress
        dao.putPeer(p.copy(lastSeenAtMillis = library.clock(), lastAddress = reached, dbVersion = DB_VERSION))
        _status.update { it + (c.peerId to PeerStatus(true, reached)) }
        dao.device(c.peerId)?.takeIf { it.name != c.peerName && c.peerName.isNotBlank() }?.let { dao.putDevice(it.copy(name = c.peerName)) }
    }

    private suspend fun recordVersion(peer: String, version: Int, address: String?) {
        dao.peer(peer)?.let { dao.putPeer(it.copy(dbVersion = version, lastSeenAtMillis = library.clock())) }
        val problem = if (version > DB_VERSION) PeerProblem.UPDATE_THIS else PeerProblem.UPDATE_PEER
        _status.update { it + (peer to PeerStatus(false, address, problem)) }
    }

    private suspend fun runSync(c: Connection) = coroutineScope {
        val pullAfter = CompletableDeferred<Long>()
        val sender = launch {
            var after = pullAfter.await()
            store.observeLastSeq().conflate().collect {
                var open = false
                while (true) {
                    val page = store.after(after, c.peerId, PAGE)
                    if (page.isEmpty()) {
                        if (open) c.send(Message.Changes(emptyList(), more = false, upTo = after))
                        break
                    }
                    after = page.last().seq
                    open = page.size == PAGE
                    c.send(Message.Changes(page, more = open, upTo = after))
                    if (!open) break
                }
            }
        }
        val pinger = launch { while (isActive) { delay(PING_EVERY_MILLIS); c.send(Message.Ping) } }
        val playback = launch { local.collect { c.send(Message.Now(it)) } }
        c.send(Message.Pull(dao.peer(c.peerId)?.cursor ?: 0))
        val pending = mutableListOf<Change>()
        try {
            loop@ while (true) {
                when (val m = c.receive() ?: break) {
                    is Message.Pull -> pullAfter.complete(m.after)
                    is Message.Changes -> {
                        pending += m.changes
                        if (!m.more) {
                            if (pending.isNotEmpty()) store.apply(pending)
                            pending.clear()
                            dao.peer(c.peerId)?.let { dao.putPeer(it.copy(cursor = m.upTo, lastSeenAtMillis = library.clock())) }
                            _status.update { s -> s[c.peerId]?.let { s + (c.peerId to it.copy(caughtUp = true)) } ?: s }
                        }
                    }
                    is Message.Now -> onRemote(c.peerId, m.state)
                    is Message.Bye -> {
                        if (m.reason == "not paired") _status.update { it + (c.peerId to PeerStatus(false, problem = PeerProblem.NOT_PAIRED_THERE)) }
                        break@loop
                    }
                    else -> {}
                }
            }
        } finally {
            sender.cancel(); pinger.cancel(); playback.cancel()
        }
    }

    // why: [RemotePlayback.atMillis] is read on the sender's clock; on arrival it becomes this device's, so a position can be carried forward here
    private fun onRemote(peer: String, received: RemotePlayback?) {
        val state = received?.copy(atMillis = library.clock())
        val before = _remote.value[peer]
        _remote.update { if (state == null) it - peer else it + (peer to state) }
        val mine = local.value
        if (state != null && state.playing && before?.playing != true && mine?.playing == true) _paused.update { it + 1 }
    }

    private suspend fun runPairing(c: Connection, me: DeviceIdentity, address: String?) {
        c.socket.soTimeout = PAIRING_TIMEOUT_MILLIS
        val code = if (c.dialed) {
            val mine = newNonce()
            c.send(Message.Commit(commitment(mine)))
            val theirs = (c.receive() as? Message.Nonce)?.nonce?.let { Base64.decode(it) } ?: return fail(PairingFailure.PROTOCOL)
            c.send(Message.Reveal(Base64.encode(mine)))
            pairingCode(me.certificate, c.peerCert, mine, theirs)
        } else {
            val commit = (c.receive() as? Message.Commit)?.hash ?: return fail(PairingFailure.PROTOCOL)
            val mine = newNonce()
            c.send(Message.Nonce(Base64.encode(mine)))
            val theirs = (c.receive() as? Message.Reveal)?.nonce?.let { Base64.decode(it) } ?: return fail(PairingFailure.PROTOCOL)
            if (commitment(theirs) != commit) return fail(PairingFailure.MISMATCH)
            pairingCode(c.peerCert, me.certificate, theirs, mine)
        }
        val asked = CompletableDeferred<Boolean>()
        answer = asked
        _pairing.value = PairingState.Compare(code, c.peerId, c.peerName)
        val yes = withTimeoutOrNull(ANSWER_TIMEOUT_MILLIS) { asked.await() }
        if (yes == null) { c.send(Message.Confirm(false)); return fail(PairingFailure.TIMEOUT) }
        c.send(Message.Confirm(yes))
        if (yes) _pairing.value = PairingState.Waiting(c.peerName)
        val theirs = (c.receive() as? Message.Confirm)?.accepted ?: return fail(PairingFailure.PROTOCOL)
        if (!yes || !theirs) return fail(PairingFailure.DECLINED)
        val now = library.clock()
        if (dao.device(me.id) == null) dao.putDevice(SyncDevice(me.id, name(), me.certificateText, now))
        dao.putDevice(SyncDevice(c.peerId, c.peerName, Base64.encode(c.peerCert.encoded), now))
        dao.putPeer((dao.peer(c.peerId) ?: SyncPeer(c.peerId)).let { if (c.dialed) it.copy(lastAddress = address) else it })
        library.set(SyncOnPref, true)
        _pairing.value = PairingState.Paired(c.peerName)
    }

    private fun fail(reason: PairingFailure) { _pairing.value = PairingState.Failed(reason) }
}
