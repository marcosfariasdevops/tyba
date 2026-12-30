package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentMap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionChallengeException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KtorFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.isBuiltInSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import okio.IOException
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** How a source's requests travel on this device (ADR 0007). */
public sealed interface RelayRoute {
    /** Always direct. */
    public data object Off : RelayRoute

    /** Direct, until a request looks blocked; then through a peer that relays, for the rest of the run. */
    public data object Auto : RelayRoute

    /** Always through [deviceId]; fails while it is not connected, never direct. */
    public data class Through(val deviceId: String) : RelayRoute

    public fun encode(): String = when (this) {
        Off -> "off"
        Auto -> "auto"
        is Through -> "through:$deviceId"
    }

    public companion object {
        public fun parse(s: String): RelayRoute? = when {
            s == "off" -> Off
            s == "auto" -> Auto
            s.startsWith("through:") && s.length > "through:".length -> Through(s.removePrefix("through:"))
            else -> null
        }
    }
}

// why: which device is blocked differs per device, so the route is a device.* key that backups and sync skip
public fun relayRoutePref(extensionId: String): Pref<RelayRoute> = Pref("device.relay.$extensionId", PrefScope.DEVICE, RelayRoute.Auto, RelayRoute::encode, RelayRoute::parse)

/** A route set to always go through [deviceName], which is not connected or does not relay now. */
public class RelayUnavailable(public val deviceName: String) : IOException("$deviceName is not connected")

/** True for a status a source answers a blocked address with. */
public fun isBlockStatus(status: Int): Boolean = status == 403 || status == 429

private val BLOCK_WORDS = listOf(
    "blocked", "forbidden", "http 403", "http 429", "status 403", "status 429", "too many requests", "region", "country",
    "geo", "not available in your", "sign in to confirm", "not a bot", "captcha", "unusual traffic",
)

/** True for an extension error that says the source refused this address: a typed challenge, a block, a region lock or a bot check; policy rejections are not blocks. */
public fun looksBlocked(e: Throwable): Boolean {
    val chain = generateSequence(e) { it.cause?.takeIf { c -> c !== it } }.take(16).toList()
    if (chain.any { it is ExtensionChallengeException }) return true
    if (chain.any { it is ExtensionRejected }) return false
    return e.errorText().lowercase().let { t -> BLOCK_WORDS.any { it in t } }
}

/** The peers a [SourceRelay] can send a source through; [SyncService] in the app. */
public interface RelayPeers {
    /** Connected peers that relay now and have [source] installed. */
    public fun relaying(source: String): List<String>

    /** Whether [deviceId] is connected and relays now. */
    public fun relays(deviceId: String): Boolean
    public suspend fun name(deviceId: String): String
    public suspend fun proxy(deviceId: String): RelayProxy

    /** What an extension's requests go through when routed through [deviceId]. */
    public suspend fun fetcher(deviceId: String): HttpFetcher
}

/** [RelayPeers] backed by device sync. */
public class SyncRelayPeers(private val sync: () -> SyncService) : RelayPeers {
    private val fetchers = concurrentMap<String, HttpFetcher>()

    override fun relaying(source: String): List<String> = sync().offers.value.filter { (_, o) -> o.relay && source in o.extensions }.keys.sorted()
    override fun relays(deviceId: String): Boolean = sync().offers.value[deviceId]?.relay == true
    override suspend fun name(deviceId: String): String = sync().devices().first().firstOrNull { it.id == deviceId }?.name ?: deviceId
    override suspend fun proxy(deviceId: String): RelayProxy = sync().relayProxy(deviceId)
    override suspend fun fetcher(deviceId: String): HttpFetcher {
        fetchers[deviceId]?.let { return it }
        val p = proxy(deviceId)
        return fetchers.getOrCreate(deviceId) {
            KtorFetcher(
                p.httpClient {
                    followRedirects = false
                    expectSuccess = false
                },
            )
        }
    }
}

/** One operation of a source, watched for a block so [SourceRelay.reroute] can retry it once through a peer. */
public class RelayWatch internal constructor(internal val source: String, internal val blocksAtStart: Long) {
    internal var peer: String? = null
}

/** The relay of this coroutine's work, for code that dials outside the app's clients (ffmpeg on the desktop). */
public class RelayContext(public val proxy: RelayProxy?) : AbstractCoroutineContextElement(Key) {
    public companion object Key : CoroutineContext.Key<RelayContext>
}

/**
 * Which sources go through a peer now, on this device (ADR 0007): the route of each source ([relayRoutePref]), the peers the
 * automatic route moved a source to this run, and the block detection that moves it.
 */
public class SourceRelay internal constructor(private val prefs: PrefStore, private val peers: RelayPeers) {
    private val active = concurrentMap<String, String>()
    private val lastWorked = concurrentMap<String, String>()
    private val blocks = concurrentMap<String, AtomicLong>()
    private val _moved = MutableStateFlow<Map<String, String>>(emptyMap())

    /** The sources the automatic route sent through a peer this run, with that peer's id. */
    public val moved: StateFlow<Map<String, String>> = _moved.asStateFlow()

    /** The peer [source] goes through now; null for direct, as a built-in source always is. Throws [RelayUnavailable] for a route through a device that does not relay now. */
    public suspend fun peerFor(source: String): String? = if (isBuiltInSource(source)) null else routedPeer(source)

    private suspend fun routedPeer(source: String): String? = when (val r = prefs.prefValue(relayRoutePref(source))) {
        RelayRoute.Off -> null

        is RelayRoute.Through -> r.deviceId.takeIf(peers::relays) ?: throw RelayUnavailable(peers.name(r.deviceId))

        RelayRoute.Auto -> active[source]?.let { d ->
            if (peers.relays(d) && !proxySet()) d else null.also { forget(source, d) }
        }
    }

    /** The proxy for [source]'s player and downloads; null for direct. Throws like [peerFor]. */
    public suspend fun proxyFor(source: String): RelayProxy? = peerFor(source)?.let { peers.proxy(it) }

    /** [direct] for [source]'s extension, routed as [peerFor] says at each request, and watched for block statuses. */
    public fun fetcher(source: String, direct: HttpFetcher): HttpFetcher = HttpFetcher { request: HttpRequest ->
        val peer = peerFor(source)
        val res: HttpResponse = (peer?.let { peers.fetcher(it) } ?: direct).fetchWithoutRedirects(request)
        if (isBlockStatus(res.status)) {
            val _ = blocks.getOrCreate(source) { AtomicLong(0) }.incrementAndFetch()
        }
        res
    }

    /** Starts watching one operation of [source]; throws [RelayUnavailable] first when its route cannot be followed now. */
    public suspend fun watch(source: String): RelayWatch {
        peerFor(source)
        return RelayWatch(source, blocks[source]?.load() ?: 0)
    }

    /** Whether the automatic route may send [source] through a peer, once one that relays and has it is connected: only an extension's source, and only with no proxy set on this device. */
    public suspend fun mayMove(source: String): Boolean = !isBuiltInSource(source) && source != RSS_SOURCE && prefs.prefValue(relayRoutePref(source)) == RelayRoute.Auto && !proxySet()

    /** Whether [source] has no device to wait for: one it may go through relays now, or its route takes none. */
    public suspend fun isReady(source: String): Boolean = when (val r = prefs.prefValue(relayRoutePref(source))) {
        RelayRoute.Off -> true
        is RelayRoute.Through -> peers.relays(r.deviceId)
        RelayRoute.Auto -> proxySet() || peers.relaying(source).isNotEmpty()
    }

    /**
     * After [w]'s operation failed with [e]: true when it should run again, now through a peer. Only on the automatic route, only
     * when it looked blocked (a 403 or 429, or a block message), only once, only with no proxy set on this device, and only with a connected peer
     * that relays and has the source.
     * A second failure puts the source back on direct.
     */
    public suspend fun reroute(w: RelayWatch, e: Throwable): Boolean {
        w.peer?.let {
            forget(w.source, it)
            return false
        }
        if (active.containsKey(w.source) || !mayMove(w.source)) return false
        if ((blocks[w.source]?.load() ?: 0) <= w.blocksAtStart && !looksBlocked(e)) return false
        val candidates = peers.relaying(w.source)
        val peer = lastWorked[w.source]?.takeIf { it in candidates } ?: candidates.firstOrNull() ?: return false
        active[w.source] = peer
        _moved.update { it + (w.source to peer) }
        w.peer = peer
        return true
    }

    /** [w]'s operation worked; a peer it moved to is the one tried first next time. */
    public fun succeeded(w: RelayWatch) {
        w.peer?.let { lastWorked[w.source] = it }
    }

    // why: a peer's requests leave from its own address, around the proxy or WireGuard tunnel set here (ADR 0009); only a route the user picked goes through one then
    private suspend fun proxySet(): Boolean = prefs.prefValue(ProxyPref) != null || prefs.prefValue(TunnelOnPref)

    private fun forget(source: String, peer: String) {
        if (active.removeIf(source, peer)) _moved.update { it - source }
    }
}
