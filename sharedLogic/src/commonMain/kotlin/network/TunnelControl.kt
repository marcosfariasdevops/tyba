package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

/** One imported server: the name shown, and the config text as imported. */
@Serializable
public data class TunnelServer(val name: String, val config: String)

// why: the tunnel's configs hold private keys and belong to this device's network, so they are device-only and no backup or sync carries them (ADR 0092)
public val TunnelOnPref: Pref<Boolean> = boolPref("device.net.tunnel", PrefScope.DEVICE, false)
public val TunnelServersPref: Pref<List<TunnelServer>> = Pref(
    "device.net.tunnel.servers",
    PrefScope.DEVICE,
    emptyList(),
    { lenientJson.encodeToString(it) },
) { runCatching { lenientJson.decodeFromString<List<TunnelServer>>(it) }.getOrNull() }
public val TunnelCurrentPref: Pref<Int> = Pref("device.net.tunnel.current", PrefScope.DEVICE, 0, Int::toString) { it.toIntOrNull() }

private const val SETTLE_MILLIS = 20_000L

/** Keeps the [Tunnel] on what the prefs say, and tells [AppNetwork] where to send traffic (ADR 0092). */
public class TunnelControl internal constructor(private val library: Library, private val tunnel: Tunnel?) {
    private val idle: TunnelState get() = if (tunnel?.available == true) TunnelState.Off else TunnelState.Unavailable
    private val _state = MutableStateFlow(idle)
    private val _route = MutableStateFlow<TunnelRoute?>(null)
    private val switching = Mutex()

    /** What a screen shows. */
    public val state: StateFlow<TunnelState> = _state.asStateFlow()

    /** Null while the tunnel is off; a route with no port while it is on but not up. */
    public val route: StateFlow<TunnelRoute?> = _route.asStateFlow()

    internal fun start() {
        library.scope.launch { run() }
    }

    private suspend fun run() {
        combine(library.pref(TunnelOnPref), library.pref(TunnelServersPref), library.pref(TunnelCurrentPref)) { on, servers, current ->
            // why: only the chosen server restarts the tunnel, so adding or removing another one leaves a running tunnel alone
            if (on) servers.getOrNull(current.coerceAtLeast(0) % servers.size.coerceAtLeast(1)) else null
        }.distinctUntilChanged().collectLatest { server -> apply(server) }
    }

    private suspend fun apply(server: TunnelServer?) {
        val t = tunnel
        if (server == null) {
            t?.stop()
            _state.value = idle
            _route.value = null
            return
        }
        if (t?.available != true) {
            _state.value = TunnelState.Unavailable
            _route.value = TunnelRoute(null)
            return
        }
        _route.value = TunnelRoute(null)
        _state.value = TunnelState.Connecting(server.name)
        try {
            val route = t.start(parseWireGuardConfig(server.name, server.config))
            _route.value = route
            _state.value = TunnelState.Up(server.name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _route.value = TunnelRoute(null)
            _state.value = TunnelState.Failed(server.name, e.message ?: "The tunnel did not start")
        }
    }

    /** True when the tunnel is up within [timeoutMillis]; false as soon as it is known to be down. Blocks. */
    internal fun awaitSettled(timeoutMillis: Long): Boolean = runBlocking {
        withTimeoutOrNull(timeoutMillis) { _state.first { it is TunnelState.Up || it is TunnelState.Failed || it is TunnelState.Unavailable } } is TunnelState.Up
    }

    /** Why requests fail now. */
    internal fun downMessage(): String = when (val s = _state.value) {
        is TunnelState.Failed -> s.message
        TunnelState.Unavailable -> "WireGuard is not available in this build"
        else -> "The WireGuard tunnel is not up"
    }

    /** True when there is another server to move to and the tunnel is up. */
    internal val canSwitch: Boolean
        get() = _state.value is TunnelState.Up && runBlocking { library.prefValue(TunnelServersPref).size >= 2 }

    /** Moves to the next server in round robin and waits up to 20 s for it to come up or fail. Blocks. */
    internal fun switchAfterBlock() = runBlocking {
        switching.withLock {
            val servers = library.prefValue(TunnelServersPref)
            if (servers.size < 2) return@withLock
            val next = (library.prefValue(TunnelCurrentPref).coerceAtLeast(0) % servers.size + 1) % servers.size
            library.set(TunnelCurrentPref, next)
            val name = servers[next].name
            withTimeoutOrNull(SETTLE_MILLIS) {
                _state.first { (it is TunnelState.Up && it.server == name) || (it is TunnelState.Failed && it.server == name) }
            }
        }
    }
}

/** What an import did. */
public sealed interface TunnelImport {
    /** The server is stored as [name]. */
    public data class Added(val name: String) : TunnelImport

    /** The file was refused and nothing was stored. */
    public data class Invalid(val problem: ConfigProblem) : TunnelImport
}

/** Parses [text] and appends it as a server named after [fileName]. */
public suspend fun Library.importTunnelServer(fileName: String, text: String): TunnelImport {
    val servers = prefValue(TunnelServersPref)
    val name = serverName(fileName, servers.map { it.name })
    try {
        parseWireGuardConfig(name, text)
    } catch (e: WireGuardConfigException) {
        return TunnelImport.Invalid(e.problem)
    }
    set(TunnelServersPref, servers + TunnelServer(name, text))
    return TunnelImport.Added(name)
}

/** Removes the server named [name], keeping the current one selected, and turns the tunnel off when none is left. */
public suspend fun Library.removeTunnelServer(name: String) {
    val servers = prefValue(TunnelServersPref)
    val index = servers.indexOfFirst { it.name == name }
    if (index < 0) return
    val current = prefValue(TunnelCurrentPref).coerceAtLeast(0) % servers.size
    val left = servers - servers[index]
    // why: the chosen server stays chosen when an earlier one goes; when the chosen one goes the first takes over
    val next = when {
        left.isEmpty() || index == current -> 0
        index < current -> current - 1
        else -> current
    }
    if (left.isEmpty()) set(TunnelOnPref, false)
    set(TunnelCurrentPref, next)
    set(TunnelServersPref, left)
}
