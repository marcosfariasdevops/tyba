package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig

/** Which of [AppNetwork]'s routes a client takes. */
public enum class Route {
    /** The WireGuard tunnel while it is on (failing closed while it is down), else the proxy, with the chosen resolver (ADR 0009). */
    APP,

    /** The proxy and the resolver, never the tunnel: only for adding a provider and its first server list (ADR 0009). */
    OUTSIDE_TUNNEL,
}

/** The platform half of [AppNetwork]: its HTTP stack, resolver and sockets. Common code reaches it only through [AppNetwork]. */
internal interface NetworkEngine {
    /** Takes [settings]' resolver; [AppNetwork.apply] calls it before [AppNetwork.settings] holds [settings]. */
    fun reconfigure(settings: NetworkSettings)

    /** Drops idle connections, so the next request uses the settings just applied. */
    fun evictConnections()

    /** [host]'s addresses through the chosen resolver; local names and IP literals never reach a public resolver. */
    fun lookup(host: String): List<IpAddress>

    /**
     * Opens a connection to [host]:[port] the way the app dials: through the tunnel or proxy, or to the resolver's addresses; blocks while it
     * connects, and the caller has waited for the route first ([AppNetwork.ensureTunnel]).
     * With [publicOnly] and no proxy or tunnel, a public name that resolves only to local addresses is refused (ADR 0003).
     */
    fun dial(host: String, port: Int, publicOnly: Boolean): Upstream
}

internal expect fun networkEngine(): NetworkEngine

/** A Ktor client on [AppNetwork]'s [route]; with [publicOnlyDns] a public name keeps only its public addresses (ADR 0004). */
public expect fun appHttpClient(route: Route = Route.APP, publicOnlyDns: Boolean = false, block: HttpClientConfig<*>.() -> Unit = {}): HttpClient

/** [text] as a normalised https URL with a host; null when it is not one. */
internal expect fun httpsUrlOrNull(text: String): String?
