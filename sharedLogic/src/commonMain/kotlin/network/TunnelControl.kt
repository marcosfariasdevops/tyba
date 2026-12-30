package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.secretRefusal
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.keptUp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.read
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlin.random.Random

/** One imported server: the name shown, and the config text as imported. */
@Serializable
public data class TunnelServer(val name: String, val config: String)

// why: the tunnel's configs hold private keys and belong to this device's network, so they are device-only and no backup or sync carries them (ADR 0009)
public val TunnelOnPref: Pref<Boolean> = boolPref("device.net.tunnel", PrefScope.DEVICE, false)
public val TunnelServersPref: Pref<List<TunnelServer>> = Pref(
    "device.net.tunnel.servers",
    PrefScope.DEVICE,
    emptyList(),
    { lenientJson.encodeToString(it) },
) { runCatching { lenientJson.decodeFromString<List<TunnelServer>>(it) }.getOrNull() }
public val TunnelCurrentPref: Pref<Int> = Pref("device.net.tunnel.current", PrefScope.DEVICE, 0, Int::toString) { it.toIntOrNull() }

private const val SETTLE_MILLIS = 20_000L

/** Keeps the [Tunnel] on what the prefs say, and tells [AppNetwork] where to send traffic (ADR 0009). */
public class TunnelControl internal constructor(
    private val prefs: PrefStore,
    private val http: HttpClient,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    /** The WireGuard client; null where a build has none (ADR 0009). */
    private val tunnel: Tunnel?,
    /** The network whose traffic the tunnel carries. */
    private val network: AppNetwork,
) {
    private val idle: TunnelState get() = if (tunnel?.available == true) TunnelState.Off else TunnelState.Unavailable
    private val _state = MutableStateFlow(idle)
    private val _route = MutableStateFlow<TunnelRoute?>(null)
    private val switching = Mutex()
    private val playing = MutableStateFlow(false)
    private val restarts = MutableStateFlow(0)

    // why: a test sees the timed switch wait for playback to stop (1) and leave that wait for the switch lock (0) without sleeping
    internal val playbackWaiters: StateFlow<Int> get() = playing.subscriptionCount

    // why: a test sees that a pause asked for no new start
    internal val restartsAsked: Int get() = restarts.value

    internal var minuteMillis: Long = 60_000L
    internal var random: Random = Random.Default

    /** What a screen shows. */
    public val state: StateFlow<TunnelState> = _state.asStateFlow()

    /** Null while the tunnel is off; a route with no port while it is on but not up. */
    public val route: StateFlow<TunnelRoute?> = _route.asStateFlow()

    /** True while an item is open in the player and has not ended; a timed switch waits for false (ADR 0009). */
    public fun playbackActive(active: Boolean) {
        playing.value = active
    }

    /** Starts the chosen server again, for a platform that took the running tunnel's sockets; does nothing while the tunnel is off. */
    public fun restart() {
        restarts.update { it + 1 }
    }

    /**
     * For a platform that suspends the app: [resume] opens the sockets of a tunnel that is up again. One whose sockets stay closed starts anew, and
     * so does one that was still starting or had failed, since the time the app lost may have ended its start.
     */
    public fun goOn(resume: () -> Boolean) {
        val fine = when (_state.value) {
            is TunnelState.Up -> resume()
            is TunnelState.Connecting, is TunnelState.Failed -> false
            TunnelState.Off, TunnelState.Unavailable -> true
        }
        if (!fine) restart()
    }

    internal fun start() {
        scope.launch {
            if (prefs.prefValue(TunnelRotateStartPref) && prefs.prefValue(TunnelOnPref)) pickRandomAtStart()
            run()
        }
        scope.launch {
            combine(prefs.pref(TunnelOnPref), prefs.pref(TunnelRotateMinutesPref)) { on, m -> if (on) m else 0 }
                .keptUp()
                .distinctUntilChanged()
                .collectLatest { m ->
                    if (m <= 0) return@collectLatest
                    while (true) {
                        delay(m * minuteMillis)
                        // why: a timed switch never cuts playback, so it waits until no video is open; a playback that started while it waited for the switch lock sends it back to waiting
                        do playing.first { !it } while (!rotateUnlessPlaying())
                    }
                }
        }
    }

    private suspend fun pickRandomAtStart() {
        if (prefs.prefValue(TunnelSourcePref) == TunnelSource.PROVIDER) {
            val current = prefs.prefValue(TunnelProviderCurrentPref)
            providerCandidates().randomOther(current, random)?.let { prefs.set(TunnelProviderCurrentPref, it.hostname) }
        } else {
            val size = prefs.prefValue(TunnelServersPref).size
            if (size > 0) prefs.set(TunnelCurrentPref, random.nextInt(size))
        }
    }

    private sealed interface Target {
        data class File(val server: TunnelServer) : Target
        data class Provider(val account: ProviderAccount, val server: ProviderServer) : Target
        data object NoMatch : Target
    }

    private suspend fun run() {
        // why: one snapshot of the rows per emission, so a write to two prefs (relays, then current) is never seen half applied; separate per-pref flows could show the new relay order with the old current and restart the tunnel to another server and back
        prefs.prefRows.filterNotNull().map { rows ->
            if (!rows.read(TunnelOnPref)) {
                null
            } else if (rows.read(TunnelSourcePref) == TunnelSource.FILES) {
                val servers = rows.read(TunnelServersPref)
                // why: only the chosen server restarts the tunnel, so adding or removing another one leaves a running tunnel alone
                servers.getOrNull(rows.read(TunnelCurrentPref).coerceAtLeast(0) % servers.size.coerceAtLeast(1))?.let { Target.File(it) }
            } else {
                val account = rows.read(TunnelProviderPref)
                if (account == null) {
                    null
                } else {
                    // why: current is by hostname, so a reordered relay list leaves a running tunnel alone
                    rows.read(TunnelRelaysPref).candidates(account, rows.read(TunnelFilterPref), rows.read(TunnelFreeOnlyPref))
                        .current(rows.read(TunnelProviderCurrentPref))?.let { Target.Provider(account, it) } ?: Target.NoMatch
                }
            }
        }.distinctUntilChanged().collectLatest { target ->
            // why: read anew for each target, so a restart asked before it counts as done by its start; combined, news of that restart could come after the start and start it twice
            restarts.collectLatest { apply(target) }
        }
    }

    private suspend fun apply(target: Target?) {
        val t = tunnel
        if (target == null) {
            t?.stop()
            _state.value = idle
            _route.value = null
            return
        }
        if (target == Target.NoMatch) {
            t?.stop()
            _route.value = TunnelRoute(null)
            _state.value = TunnelState.Failed(null, "No server matches the chosen location")
            return
        }
        if (t?.available != true) {
            _state.value = TunnelState.Unavailable
            _route.value = TunnelRoute(null)
            return
        }
        val name = when (target) {
            is Target.File -> target.server.name
            is Target.Provider -> target.server.hostname
            Target.NoMatch -> return
        }
        _route.value = TunnelRoute(null)
        _state.value = TunnelState.Connecting(name)
        runCatchingExceptions {
            // why: the tunnel looks its server's address up as it starts, so that lookup goes through the stored resolver, never the system's
            network.awaitStored()
            val route = when (target) {
                is Target.File -> t.start(parseWireGuardConfig(name, target.server.config))
                is Target.Provider -> startProvider(t, target.account, target.server)
                Target.NoMatch -> return
            }
            // why: an empty current makes the first candidate current, so a reordered relay list could restart a tunnel that never switched; the target is unchanged, so nothing restarts. Written before Up, because rotate() waits for Up and a later write would put the old server back
            if (target is Target.Provider && prefs.prefValue(TunnelProviderCurrentPref).isEmpty()) prefs.set(TunnelProviderCurrentPref, name)
            _route.value = route
            _state.value = TunnelState.Up(name)
            // why: the first fetch left the tunnel and later ones go through it (ADR 0009); the call keeps the 24 h rule itself
            if (target is Target.Provider) {
                scope.launch { TunnelProviders(prefs, http, clock, network.outsideTunnelHttp).refreshRelays() }
            }
        }.onFailure { e ->
            _route.value = TunnelRoute(null)
            _state.value = TunnelState.Failed(name, e.message ?: "The tunnel did not start")
        }
    }

    /**
     * Starts [server] with [account]'s keys. Some networks drop WireGuard on Windscribe's 443 and 80 while the same server answers on
     * another of its ports, so a Windscribe server with no answer is tried on each port, the one that answered last first, and the
     * port that answers is kept for the account (#1177). A Mullvad relay has one port.
     */
    private suspend fun startProvider(t: Tunnel, account: ProviderAccount, server: ProviderServer): TunnelRoute {
        if (account !is WindscribeAccount) return t.start(account.config(server))
        val first = account.firstPort(prefs.prefValue(TunnelWindscribePortPref))
        val ports = windscribePorts(first)
        var noAnswer: TunnelNoAnswerException? = null
        for (port in ports) {
            try {
                val route = t.start(account.copy(port = port).config(server))
                // why: the first port is already the remembered one (or the config's), so only another port that answered is written;
                // an account replaced while this one started must not take its port
                if (port != first && prefs.prefValue(TunnelProviderPref) == account) prefs.set(TunnelWindscribePortPref, port)
                return route
            } catch (e: TunnelNoAnswerException) {
                noAnswer = e
            }
        }
        throw TunnelDownException("No answer from ${server.hostname} on ports ${ports.joinToString()}", noAnswer)
    }

    /** True when, within [timeoutMillis], the tunnel is up or the network needs none any more; false as soon as it is known to be down. */
    internal suspend fun awaitSettled(timeoutMillis: Long): Boolean = withTimeoutOrNull(timeoutMillis) {
        combine(_state, network.changes) { state, settings ->
            when {
                settings.tunnel == null || state is TunnelState.Up -> true

                state is TunnelState.Failed || state is TunnelState.Unavailable -> false

                // why: Off is also what a tunnel that is wanted says before its start, so only the settings tell that it was switched off
                else -> null
            }
        }.filterNotNull().first()
    } == true

    /** Why requests fail now. */
    internal fun downMessage(): String = when (val s = _state.value) {
        is TunnelState.Failed -> s.message
        TunnelState.Unavailable -> "WireGuard is not available in this build"
        else -> "The WireGuard tunnel is not up"
    }

    internal suspend fun providerCandidates(): List<ProviderServer> {
        if (prefs.prefValue(TunnelSourcePref) != TunnelSource.PROVIDER) return emptyList()
        val account = prefs.prefValue(TunnelProviderPref) ?: return emptyList()
        return prefs.prefValue(TunnelRelaysPref).candidates(account, prefs.prefValue(TunnelFilterPref), prefs.prefValue(TunnelFreeOnlyPref))
    }

    /** True when there is another server to move to and the tunnel is up. */
    internal suspend fun canSwitch(): Boolean {
        if (_state.value !is TunnelState.Up) return false
        return if (prefs.prefValue(TunnelSourcePref) == TunnelSource.PROVIDER) providerCandidates().size >= 2 else prefs.prefValue(TunnelServersPref).size >= 2
    }

    // why: shared by the block switch and rotation: set the pref through choose, then wait up to 20 s for the new name to settle
    private suspend fun moveTo(choose: suspend () -> String?): TunnelState? {
        val name = choose() ?: return null
        return withTimeoutOrNull(SETTLE_MILLIS) {
            _state.first { (it is TunnelState.Up && it.server == name) || (it is TunnelState.Failed && it.server == name) }
        } ?: TunnelState.Connecting(name)
    }

    /** Moves to the next server in round robin and waits up to 20 s for it to come up or fail. */
    internal suspend fun switchAfterBlock() {
        switching.withLock {
            moveTo {
                if (prefs.prefValue(TunnelSourcePref) == TunnelSource.PROVIDER) {
                    val next = providerCandidates().let { c -> c.next(c.current(prefs.prefValue(TunnelProviderCurrentPref))?.hostname.orEmpty()) }
                        ?: return@moveTo null
                    prefs.set(TunnelProviderCurrentPref, next.hostname)
                    next.hostname
                } else {
                    val servers = prefs.prefValue(TunnelServersPref)
                    if (servers.size < 2) return@moveTo null
                    val next = (prefs.prefValue(TunnelCurrentPref).coerceAtLeast(0) % servers.size + 1) % servers.size
                    prefs.set(TunnelCurrentPref, next)
                    servers[next].name
                }
            }
        }
    }

    internal suspend fun rotate(): Boolean = switching.withLock { rotateLocked() }

    /** False, without switching, when playback is active once the switch lock is held; true once a rotation was tried. */
    private suspend fun rotateUnlessPlaying(): Boolean = switching.withLock {
        // why: the switch for a new video can hold the lock while that video starts, so playback is checked again under it
        if (playing.value) return@withLock false
        rotateLocked()
        true
    }

    private suspend fun rotateLocked(): Boolean {
        if (_state.value !is TunnelState.Up) return false
        val settled = moveTo {
            if (prefs.prefValue(TunnelSourcePref) == TunnelSource.PROVIDER) {
                val candidates = providerCandidates()
                if (candidates.size < 2) return@moveTo null
                val next = candidates.randomOther(prefs.prefValue(TunnelProviderCurrentPref).ifEmpty { candidates.first().hostname }, random) ?: return@moveTo null
                prefs.set(TunnelProviderCurrentPref, next.hostname)
                next.hostname
            } else {
                val servers = prefs.prefValue(TunnelServersPref)
                if (servers.size < 2) return@moveTo null
                val current = prefs.prefValue(TunnelCurrentPref).coerceAtLeast(0) % servers.size
                val next = (0 until servers.size).filter { it != current }.random(random)
                prefs.set(TunnelCurrentPref, next)
                servers[next].name
            }
        }
        return settled is TunnelState.Up
    }

    /** Called by the player before a new item's stream is resolved; moves to a random other server when "rotate on each video" is on. */
    public suspend fun beforeNewVideo() {
        if (!prefs.prefValue(TunnelOnPref) || !prefs.prefValue(TunnelRotateVideoPref)) return
        rotate()
    }

    /** Parses [text] and appends it as a server named after [fileName]. */
    public suspend fun importServer(fileName: String, text: String): TunnelImport {
        val servers = prefs.prefValue(TunnelServersPref)
        val name = serverName(fileName, servers.map { it.name })
        try {
            parseWireGuardConfig(name, text)
        } catch (e: WireGuardConfigException) {
            return TunnelImport.Invalid(e.problem)
        }
        val refusal = secretRefusal { prefs.set(TunnelServersPref, servers + TunnelServer(name, text)) }
        return if (refusal == null) TunnelImport.Added(name) else TunnelImport.NotStored(refusal)
    }

    /** Removes the server named [name], keeping the current one selected, and turns the tunnel off when none is left and the source is files. */
    public suspend fun removeServer(name: String) {
        val servers = prefs.prefValue(TunnelServersPref)
        val index = servers.indexOfFirst { it.name == name }
        if (index < 0) return
        val current = prefs.prefValue(TunnelCurrentPref).coerceAtLeast(0) % servers.size
        val left = servers - servers[index]
        // why: the chosen server stays chosen when an earlier one goes; when the chosen one goes the first takes over
        val next = when {
            left.isEmpty() || index == current -> 0
            index < current -> current - 1
            else -> current
        }
        if (left.isEmpty() && prefs.prefValue(TunnelSourcePref) == TunnelSource.FILES) prefs.set(TunnelOnPref, false)
        prefs.set(TunnelCurrentPref, next)
        prefs.set(TunnelServersPref, left)
    }
}

/** What an import did. */
public sealed interface TunnelImport {
    /** The server is stored as [name]. */
    public data class Added(val name: String) : TunnelImport

    /** The file was refused and nothing was stored. */
    public data class Invalid(val problem: ConfigProblem) : TunnelImport

    /** The file is fine, but the secret store refused its keys, so nothing was stored. */
    public data class NotStored(val failure: SecretFailure) : TunnelImport
}
