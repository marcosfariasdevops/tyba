package io.gitlab.marcosfariasdev.tyba.core.network

import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.Pref
import io.gitlab.marcosfariasdev.tyba.core.library.enumPref
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.library.prefValue
import io.gitlab.marcosfariasdev.tyba.core.library.stringPref
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.engine.okhttp.OkHttpConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.net.UnknownHostException

public enum class ProxyType(public val scheme: String) { HTTP("http"), SOCKS("socks5") }

/** A proxy every request goes through. */
public data class ProxySetting(val type: ProxyType, val host: String, val port: Int) {
    public fun encode(): String = "${type.scheme}://${if (':' in host) "[$host]" else host}:$port"
}

/** "http://host:port" or "socks5://host:port"; null when it is not one. */
public fun parseProxy(text: String): ProxySetting? {
    val uri = runCatching { URI(text.trim()) }.getOrNull() ?: return null
    val type = ProxyType.entries.firstOrNull { it.scheme == uri.scheme?.lowercase() } ?: return null
    val host = uri.host?.removeSurrounding("[", "]")?.takeIf { it.isNotBlank() } ?: return null
    if (uri.port !in 1..65535 || !uri.path.isNullOrEmpty() || uri.userInfo != null) return null
    return ProxySetting(type, host, uri.port)
}

/**
 * A DNS-over-HTTPS resolver. The bootstrap addresses reach it without asking the system resolver first.
 * Entries are stored by name, so a name keeps its meaning: QUAD9 is Quad9's malware-blocking service.
 */
public enum class DohProvider(public val url: String, internal val bootstrap: List<String>) {
    OFF("", emptyList()),
    CLOUDFLARE("https://cloudflare-dns.com/dns-query", listOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001")),
    CLOUDFLARE_MALWARE("https://security.cloudflare-dns.com/dns-query", listOf("1.1.1.2", "1.0.0.2", "2606:4700:4700::1112", "2606:4700:4700::1002")),
    CLOUDFLARE_FAMILY("https://family.cloudflare-dns.com/dns-query", listOf("1.1.1.3", "1.0.0.3", "2606:4700:4700::1113", "2606:4700:4700::1003")),
    GOOGLE("https://dns.google/dns-query", listOf("8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844")),
    QUAD9("https://dns.quad9.net/dns-query", listOf("9.9.9.9", "149.112.112.112", "2620:fe::fe", "2620:fe::9")),
    QUAD9_ECS("https://dns11.quad9.net/dns-query", listOf("9.9.9.11", "149.112.112.11", "2620:fe::11", "2620:fe::fe:11")),
    QUAD9_UNFILTERED("https://dns10.quad9.net/dns-query", listOf("9.9.9.10", "149.112.112.10", "2620:fe::10", "2620:fe::fe:10")),
    CUSTOM("", emptyList()),
}

// why: a proxy address belongs to this device's network (often 127.0.0.1), so backups skip it; the resolver choice travels
public val ProxyPref: Pref<ProxySetting?> = Pref("device.net.proxy", null, { it?.encode().orEmpty() }, ::parseProxy)
public val DohPref: Pref<DohProvider> = enumPref("net.doh", DohProvider.OFF)
public val DohUrlPref: Pref<String> = stringPref("net.doh.url")

/** An https URL a custom resolver may use; null when it is not one. */
public fun parseDohUrl(text: String): String? =
    text.trim().toHttpUrlOrNull()?.takeIf { it.isHttps && it.host.isNotEmpty() }?.toString()

public data class NetworkSettings(
    val proxy: ProxySetting? = null,
    val doh: DohProvider = DohProvider.OFF,
    val dohUrl: String = "",
)

/**
 * The one network every request of the app goes through, so a proxy or a resolver change applies everywhere at once.
 * Clients built from [client] read the current settings at each new connection; [apply] closes idle ones.
 */
public object AppNetwork {
    @Volatile public var settings: NetworkSettings = NetworkSettings()
        private set
    @Volatile private var resolver: Dns = Dns.SYSTEM
    private val plain = OkHttpClient()

    private val selector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> = listOf(proxy() ?: Proxy.NO_PROXY)
        // why: no fallback to a direct connection, a proxy that fails must not leak the request around it
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {}
    }

    public val client: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(selector)
        .dns { host -> lookup(host) }
        .build()

    /** The proxy as a [Proxy], its address resolved by the system; null for a direct connection. */
    public fun proxy(): Proxy? = settings.proxy?.let {
        Proxy(if (it.type == ProxyType.HTTP) Proxy.Type.HTTP else Proxy.Type.SOCKS, InetSocketAddress(it.host, it.port))
    }

    /** [host]'s addresses through the chosen resolver. Local names always ask the system, a public resolver cannot know them. */
    public fun lookup(host: String): List<InetAddress> = if (isLocalName(host)) Dns.SYSTEM.lookup(host) else resolver.lookup(host)

    public fun apply(next: NetworkSettings) {
        if (next == settings) return
        resolver = resolverFor(next)
        settings = next
        client.connectionPool.evictAll()
    }

    private fun resolverFor(s: NetworkSettings): Dns {
        if (s.doh == DohProvider.OFF) return Dns.SYSTEM
        val url = (if (s.doh == DohProvider.CUSTOM) parseDohUrl(s.dohUrl) else s.doh.url)?.toHttpUrlOrNull()
        // why: a resolver that cannot be built fails every lookup instead of quietly asking the system
            ?: return Dns { throw UnknownHostException("no DNS-over-HTTPS URL") }
        return DnsOverHttps.Builder().client(plain).url(url)
            .apply { if (s.doh.bootstrap.isNotEmpty()) bootstrapDnsHosts(s.doh.bootstrap.map(InetAddress::getByName)) }
            .build()
    }
}

private val LOCAL_SUFFIXES = listOf(".localhost", ".local", ".lan", ".internal", ".home.arpa")

internal fun isLocalName(host: String): Boolean {
    val h = host.lowercase().trimEnd('.')
    return '.' !in h || LOCAL_SUFFIXES.any { h.endsWith(it) }
}

/** A Ktor client on [AppNetwork]. */
public fun appHttpClient(block: HttpClientConfig<OkHttpConfig>.() -> Unit = {}): HttpClient = HttpClient(OkHttp) {
    engine { preconfigured = AppNetwork.client }
    block()
}

/** Reads the stored settings into [AppNetwork] once; call before the first request. */
public suspend fun Library.applyNetwork() {
    AppNetwork.apply(NetworkSettings(prefValue(ProxyPref), prefValue(DohPref), prefValue(DohUrlPref)))
}

/** Keeps [AppNetwork] on the stored settings as they change. */
public fun Library.watchNetwork(): Job = scope.launch {
    combine(pref(ProxyPref), pref(DohPref), pref(DohUrlPref), ::NetworkSettings).collect(AppNetwork::apply)
}
