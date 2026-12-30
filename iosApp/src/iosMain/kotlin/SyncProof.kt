@file:OptIn(ExperimentalNativeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DatabaseFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.reportingScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.di.sharedLogicModules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DarwinNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.BonjourDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceIdentity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Found
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IosSyncSockets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PairingState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerAddress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.Reach
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.TlsSocket
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.deviceIdOf
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PairRequest
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import okio.Path
import okio.use
import org.koin.core.Koin
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import platform.UIKit.UIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlin.uuid.Uuid

private const val HOST = "127.0.0.1"
private const val TIMEOUT_MILLIS = 5_000
private const val SHORT_MILLIS = 300

/** What this device announces; the script announces the next one. Nothing listens there. */
private const val ANNOUNCED_PORT = 49_876

/** The grace, the closing and the script's own pace. */
private val AWAY = 90.seconds

/** What the first handshake of a Java that just started may take on a busy runner. */
private const val JAVA_START_MILLIS = 30_000

/** More than a TLS record and a socket buffer hold. */
private const val LARGE = 3_000_000

/** Any answer of it will do. */
private const val PUBLIC_URL = "https://raw.githubusercontent.com/"

/** The clients of `scripts/ios/sync-proof.sh` that must not get in. */
private const val REFUSED_CLIENTS = 4

private val WAIT = 60.seconds

/** The ports of this machine that `scripts/ios/sync-proof.sh` listens on: one that says nothing, and Java's own TLS (JSSE). */
internal class SyncProofPeers(val silent: Int, val java: Int)

/**
 * Proves that the app's links reach it, that Bonjour finds and announces a device, the TLS sockets of device sync (ADR 0007) between two identities in this process and against Java's, and that two device sync
 * services pair over them, pass a setting and carry each other's requests, and that sync closes off the screen, for the simulator job of `ios.yml`, which reads the lines it prints.
 */
internal fun syncProofScreen(koin: Koin, peers: SyncProofPeers): UIViewController {
    check(Platform.isDebugBinary) { "only a debug build proves device sync" }
    return ComposeUIViewController {
        LaunchedEffect(Unit) {
            withContext(koin.get<CoroutineDispatcher>(IoDispatcher)) {
                prove("links") { proveLinks() }
                prove("discovery") { proveDiscovery() }
                prove("sockets") { proveSockets() }
                prove("limits") { proveLimits() }
                prove("probe") { proveProbe(peers.silent) }
                prove("dial-java") { proveDialsJava(peers.java) }
                prove("pairing") { provePairing(koin) }
                // why: after the rest, since the script's clients take the listener it leaves open
                prove("java-dials") { proveTakesJava() }
                // why: last, since the script takes the app off the screen for it
                prove("off-screen") { proveOffScreen(koin.get()) }
            }
            println("proof: done")
        }
    }
}

/** The script opens each link as another app would. */
private suspend fun proveLinks() {
    println("proof: waiting for links")
    val pair = withTimeout(WAIT) { links.pair.first { it != null } }
    check(pair == PairRequest("tyba://pair?proof=1", scanned = false)) { "the pairing link arrived as $pair" }
    val watch = withTimeout(WAIT) { links.watch.first { it != null } }
    check(watch == "tyba://watch?proof=2") { "the watch link arrived as $watch" }
}

/** The script announces a device at an address of the documentation (RFC 5737), and reads what this one announces. */
private suspend fun proveDiscovery() {
    val discovery = BonjourDiscovery()
    discovery.start("proof-ios", "iOS proof", ANNOUNCED_PORT)
    try {
        val found = withTimeoutOrNull(WAIT) { discovery.found.first { l -> l.any { it.deviceId == "proof-mac" } } }.orEmpty()
        val mac = found.firstOrNull { it.deviceId == "proof-mac" } ?: error("nothing found, refused=${discovery.refused.value}")
        check(mac == Found("proof-mac", "Mac proof", listOf("192.0.2.7"), ANNOUNCED_PORT + 1)) { "found $mac" }
        check(found.none { it.deviceId == "proof-ios" }) { "this device found itself" }
        println("proof: found the announced device")
        withTimeout(WAIT) { discovery.found.first { l -> l.none { it.deviceId == "proof-mac" } } }
    } finally {
        discovery.stop()
    }
}

private suspend fun proveSockets(): Unit = coroutineScope {
    val here = DeviceIdentity.generate()
    val there = DeviceIdentity.generate()
    IosSyncSockets().tls(here).syncServerSocket(0).use { listener ->
        val taken = async { listener.accept().also(::shakeHands) }
        dial(there, listener.localPort).use { dialed ->
            taken.await().use { accepted ->
                check(deviceIdOf(dialed.peerCertificate()) == here.id && deviceIdOf(accepted.peerCertificate()) == there.id) { "the certificates are not the two devices'" }
                check(accepted.remoteHost == HOST) { "the peer's address reads ${accepted.remoteHost}" }
                val sent = async {
                    dialed.output.write(ByteArray(LARGE) { it.toByte() })
                    dialed.output.flush()
                }
                val received = accepted.input.readByteArray(LARGE.toLong())
                sent.await()
                check(received.indices.all { received[it] == it.toByte() }) { "the bytes changed on the way" }
                accepted.output.writeUtf8("last\n").flush()
                check(dialed.input.readUtf8Line() == "last") { "the answer did not arrive" }
            }
            check(dialed.input.exhausted()) { "the peer closed and the stream did not end" }
        }
    }
}

private suspend fun proveLimits() = coroutineScope {
    val sockets = IosSyncSockets().tls(DeviceIdentity.generate())
    val listener = sockets.syncServerSocket(0)
    val port = listener.localPort
    check(runCatching { sockets.syncServerSocket(port).close() }.exceptionOrNull() is IOException) { "two listeners took port $port" }
    sockets.watchListener(port).use { check(it.localPort != port) { "the second listener is on port $port too" } }
    val taken = async { listener.accept().also(::shakeHands) }
    val dialed = dial(DeviceIdentity.generate(), port)
    val accepted = taken.await()

    dialed.soTimeout = SHORT_MILLIS
    val asked = TimeSource.Monotonic.markNow()
    check(runCatching { dialed.input.readByte() }.exceptionOrNull() is IOException) { "a read with nothing to read returned" }
    check(asked.elapsedNow().inWholeMilliseconds in SHORT_MILLIS..TIMEOUT_MILLIS) { "the read ended after ${asked.elapsedNow()}" }
    // why: a read that ran out of time must not lose what comes after it
    accepted.output.writeUtf8("late\n").flush()
    dialed.soTimeout = TIMEOUT_MILLIS
    check(dialed.input.readUtf8Line() == "late") { "the bytes after a timeout were lost" }

    dialed.soTimeout = 0
    val blocked = async { runCatching { dialed.input.readByte() } }
    delay(1.seconds)
    dialed.close()
    check(withTimeout(WAIT) { blocked.await() }.exceptionOrNull() is IOException) { "closing did not end a read" }
    accepted.close()

    val waiting = async { runCatching { listener.accept() } }
    delay(1.seconds)
    listener.close()
    check(withTimeout(WAIT) { waiting.await() }.exceptionOrNull() is IOException) { "closing did not end an accept" }
    // why: device sync comes back on the port its peers know
    sockets.syncServerSocket(port).use { check(it.localPort == port) { "port $port is not free again" } }
}

private suspend fun proveProbe(silent: Int) = coroutineScope {
    val sockets = IosSyncSockets()
    val here = DeviceIdentity.generate()
    val listener = sockets.tls(here).syncServerSocket(0)
    val free = listener.localPort
    for ((identity, reach) in listOf(here to Reach.THIS_DEVICE, DeviceIdentity.generate() to Reach.REACHABLE)) {
        val taken = async { listener.accept().use { runCatching { shakeHands(it) } } }
        val found = sockets.probe("listener", PeerAddress(HOST, free), identity, TIMEOUT_MILLIS)
        taken.await()
        check(found.reach == reach && found.deviceId == here.id) { "the listener is $found, not $reach" }
    }
    listener.close()
    val expected = listOf(PeerAddress(HOST, free) to Reach.REFUSED, PeerAddress(HOST, silent) to Reach.NOT_TYBA, PeerAddress("nowhere.invalid", free) to Reach.UNKNOWN_HOST)
    for ((target, reach) in expected) {
        val found = sockets.probe("$target", target, here, TIMEOUT_MILLIS)
        check(found.reach == reach) { "$target is ${found.reach}, not $reach: ${runCatching { dial(here, target.port).close() }.exceptionOrNull()}" }
    }
}

private fun proveDialsJava(port: Int) {
    val asked = TimeSource.Monotonic.markNow()
    dial(DeviceIdentity.generate(), port, JAVA_START_MILLIS).use {
        println("proof: java shook hands in ${asked.elapsedNow()}")
        it.output.writeUtf8("from ios\n").flush()
        val answer = it.input.readUtf8Line()
        check(answer == "java took from ios over TLSv1.3") { "Java answered $answer" }
    }
}

/** Java comes first; the clients after it show no certificate, one that expired, one that another key signed, or offer only TLS 1.2, and must not get in. */
private fun proveTakesJava() = IosSyncSockets().tls(DeviceIdentity.generate()).syncServerSocket(0).use { listener ->
    println("proof: listening=${listener.localPort}")
    listener.accept().use {
        shakeHands(it)
        check(it.input.readUtf8Line() == "from java") { "Java sent something else" }
        it.output.writeUtf8("ios took it\n").flush()
        it.input.exhausted()
    }
    println("proof: java served")
    repeat(REFUSED_CLIENTS) { client ->
        listener.accept().use { check(runCatching { shakeHands(it) }.isFailure) { "the refused client ${client + 1} got in" } }
    }
}

/** The script opens another app and, once this one says that it closed, comes back to it. */
private suspend fun proveOffScreen(sync: SyncService) {
    sync.start()
    try {
        withTimeout(WAIT) { sync.boundPort.first { it != null } }
        println("proof: listening until it leaves")
        withTimeout(AWAY) { sync.boundPort.first { it == null } }
        println("proof: closed off the screen")
        withTimeout(AWAY) { sync.boundPort.first { it != null } }
    } finally {
        sync.stop()
    }
}

private fun dial(identity: DeviceIdentity, port: Int, timeoutMillis: Int = TIMEOUT_MILLIS): TlsSocket {
    val socket = IosSyncSockets().tls(identity).syncSocket()
    return runCatching {
        socket.connect(PeerAddress(HOST, port), timeoutMillis)
        shakeHands(socket)
        socket
    }.onFailure { socket.close() }.getOrThrow()
}

private fun shakeHands(socket: TlsSocket) {
    socket.soTimeout = TIMEOUT_MILLIS
    socket.startHandshake()
}

/** The app's own device sync pairs with that of a second graph over its own new library, and a setting travels each way. */
private suspend fun provePairing(koin: Koin) {
    val scope = reportingScope(Dispatchers.Main)
    val file = dataDir() / "proof-${Uuid.random()}.db"
    val other = secondDevice(scope, file)
    val here = koin.get<SyncService>()
    val there = other.get<SyncService>()
    try {
        for (sync in listOf(here, there)) sync.start()
        there.openPairing()
        here.pair("$HOST:${there.boundPort.mapNotNull { it }.first()}")
        val codes = listOf(here, there).associateWith { it.await<PairingState.Compare>() }
        check(codes.values.map { it.code }.distinct().size == 1) { "the codes differ" }
        for ((sync, compare) in codes) sync.answer(compare.peerId, true)
        for (sync in codes.keys) sync.await<PairingState.Paired>()
        for ((from, to) in listOf(koin to other, other to koin)) {
            val value = !from.get<PrefStore>().prefValue(HighContrastPref)
            from.get<PrefStore>().set(HighContrastPref, value)
            withTimeout(WAIT) { to.get<PrefStore>().pref(HighContrastPref).first { it == value } }
        }
        prove("relay") { proveRelay(here, codes.getValue(here).peerId, other.get()) }
    } finally {
        for (sync in listOf(here, there)) sync.stop()
    }
}

/** A request to an address of this machine is the peer's to refuse; one that left without the peer would reach the listener. */
private suspend fun provesNothingLeavesDirectly(http: HttpClient) = coroutineScope {
    IosSyncSockets().tls(DeviceIdentity.generate()).syncServerSocket(0).use { listener ->
        val arrived = async { runCatching { listener.accept().close() }.isSuccess }
        check(runCatchingExceptions { http.get("https://$HOST:${listener.localPort}/") }.exceptionOrNull() is IOException) { "the peer reached its own machine for another device" }
        listener.close()
        check(!arrived.await()) { "a request left without the peer" }
    }
}

/** [here] reaches a public server through the device [peer], whose settings are [theirs], and nothing once that one stops relaying. */
private suspend fun proveRelay(here: SyncService, peer: String, theirs: PrefStore) {
    val http = here.relayProxy(peer).http
    check(runCatchingExceptions { http.get(PUBLIC_URL) }.exceptionOrNull() is IOException) { "a request passed a device that does not relay" }
    theirs.set(RelayOnPref, true)
    withTimeout(WAIT) { here.offers.first { it[peer]?.relay == true } }
    println("proof: relayed status=${http.get(PUBLIC_URL).status.value}")
    provesNothingLeavesDirectly(http)
    theirs.set(RelayOnPref, false)
    withTimeout(WAIT) { here.offers.first { it[peer]?.relay == false } }
    check(runCatchingExceptions { http.get(PUBLIC_URL) }.exceptionOrNull() is IOException) { "a request passed after the relay ended" }
}

private suspend inline fun <reified T : PairingState> SyncService.await(): T = withTimeout(WAIT) {
    pairing.mapNotNull { state ->
        check(state !is PairingState.Failed) { "pairing failed: $state" }
        state as? T
    }.first()
}

private fun secondDevice(scope: CoroutineScope, file: Path): Koin = koinApplication {
    allowOverride(true)
    modules(listOf(iosModule(scope, DarwinNetworkEngine) { "proof" }, module { single<Path>(DatabaseFile) { file } }) + sharedLogicModules)
}.koin
