package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.followRedirects
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.requestHeadersFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.stringPref
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okio.IOException
import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

public enum class ProxyType(public val scheme: String) { HTTP("http"), SOCKS("socks5") }

/** A proxy every request goes through; [user] and [password] are stored apart from the address and only used for that proxy. */
public data class ProxySetting(val type: ProxyType, val host: String, val port: Int, val user: String = "", val password: String = "") {
    public val hasCredentials: Boolean get() = user.isNotEmpty()

    /** The address only, never the credentials, so it is safe to log or show. */
    public fun encode(): String = "${type.scheme}://${if (':' in host) "[$host]" else host}:$port"
}

/** "http://host:port" or "socks5://host:port"; null when it is not one. */
public fun parseProxy(text: String): ProxySetting? {
    val uri = parseUri(text.trim()) ?: return null
    val type = ProxyType.entries.firstOrNull { it.scheme == uri.scheme?.lowercase() } ?: return null
    val host = uri.host?.removeSurrounding("[", "]")?.takeIf { it.isNotBlank() } ?: return null
    if (uri.port !in 1..65535 || !uri.rawPath.isNullOrEmpty() || uri.userInfo != null) return null
    return ProxySetting(type, host, uri.port)
}

/** Who runs a resolver; most run several, which differ in what they block. */
public enum class DohService(public val brand: String?) {
    OFF(null),
    CLOUDFLARE("Cloudflare"),
    GOOGLE("Google"),
    QUAD9("Quad9"),
    ADGUARD("AdGuard"),
    CLEANBROWSING("CleanBrowsing"),
    OPENDNS("OpenDNS"),
    CUSTOM(null),
    ;

    /** The presets of this service, its default first; one entry for services with no variants. */
    public val variants: List<DohProvider> get() = DohProvider.entries.filter { it.service == this }

    /** The preset picking this service selects. */
    public val default: DohProvider get() = variants.first()
}

/** What a resolver variant filters; the stable key a screen maps to its label. */
public enum class DohVariant { UNFILTERED, MALWARE, MALWARE_ECS, FAMILY, STRICT, ADS, ADS_ADULT, PHISHING, PHISHING_ADULT }

/**
 * A DNS-over-HTTPS resolver. The bootstrap addresses reach it without asking the system resolver first.
 * Entries are stored by name, so a name keeps its meaning; a service's first entry is the one picking the service selects.
 */
public enum class DohProvider(public val service: DohService, public val variant: DohVariant, public val url: String, internal val bootstrap: List<String>) {
    OFF(DohService.OFF, DohVariant.UNFILTERED, "", emptyList()),
    CLOUDFLARE(DohService.CLOUDFLARE, DohVariant.UNFILTERED, "https://cloudflare-dns.com/dns-query", listOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001")),
    CLOUDFLARE_MALWARE(DohService.CLOUDFLARE, DohVariant.MALWARE, "https://security.cloudflare-dns.com/dns-query", listOf("1.1.1.2", "1.0.0.2", "2606:4700:4700::1112", "2606:4700:4700::1002")),
    CLOUDFLARE_FAMILY(DohService.CLOUDFLARE, DohVariant.FAMILY, "https://family.cloudflare-dns.com/dns-query", listOf("1.1.1.3", "1.0.0.3", "2606:4700:4700::1113", "2606:4700:4700::1003")),
    GOOGLE(DohService.GOOGLE, DohVariant.UNFILTERED, "https://dns.google/dns-query", listOf("8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844")),
    QUAD9(DohService.QUAD9, DohVariant.MALWARE, "https://dns.quad9.net/dns-query", listOf("9.9.9.9", "149.112.112.112", "2620:fe::fe", "2620:fe::9")),
    QUAD9_ECS(DohService.QUAD9, DohVariant.MALWARE_ECS, "https://dns11.quad9.net/dns-query", listOf("9.9.9.11", "149.112.112.11", "2620:fe::11", "2620:fe::fe:11")),
    QUAD9_UNFILTERED(DohService.QUAD9, DohVariant.UNFILTERED, "https://dns10.quad9.net/dns-query", listOf("9.9.9.10", "149.112.112.10", "2620:fe::10", "2620:fe::fe:10")),
    ADGUARD(DohService.ADGUARD, DohVariant.ADS, "https://dns.adguard-dns.com/dns-query", listOf("94.140.14.14", "94.140.15.15", "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff")),
    ADGUARD_FAMILY(DohService.ADGUARD, DohVariant.ADS_ADULT, "https://family.adguard-dns.com/dns-query", listOf("94.140.14.15", "94.140.15.16", "2a10:50c0::bad1:ff", "2a10:50c0::bad2:ff")),
    ADGUARD_UNFILTERED(DohService.ADGUARD, DohVariant.UNFILTERED, "https://unfiltered.adguard-dns.com/dns-query", listOf("94.140.14.140", "94.140.14.141", "2a10:50c0::1:ff", "2a10:50c0::2:ff")),

    // why: all three filters share one host, chosen by the path; only these addresses answer DoH on every path (checked 2026-11-20)
    CLEANBROWSING_SECURITY(DohService.CLEANBROWSING, DohVariant.MALWARE, "https://doh.cleanbrowsing.org/doh/security-filter/", listOf("185.228.168.168", "185.228.169.168")),
    CLEANBROWSING_ADULT(DohService.CLEANBROWSING, DohVariant.FAMILY, "https://doh.cleanbrowsing.org/doh/adult-filter/", listOf("185.228.168.168", "185.228.169.168", "2a0d:2a00:1::", "2a0d:2a00:2::")),
    CLEANBROWSING_FAMILY(DohService.CLEANBROWSING, DohVariant.STRICT, "https://doh.cleanbrowsing.org/doh/family-filter/", listOf("185.228.168.168", "185.228.169.168", "2a0d:2a00:1::", "2a0d:2a00:2::")),
    OPENDNS(DohService.OPENDNS, DohVariant.PHISHING, "https://doh.opendns.com/dns-query", listOf("208.67.222.222", "208.67.220.220", "2620:119:35::35", "2620:119:53::53")),
    OPENDNS_FAMILY(DohService.OPENDNS, DohVariant.PHISHING_ADULT, "https://doh.familyshield.opendns.com/dns-query", listOf("208.67.222.123", "208.67.220.123", "2620:119:35::123", "2620:119:53::123")),
    CUSTOM(DohService.CUSTOM, DohVariant.UNFILTERED, "", emptyList()),
}

// why: a proxy address belongs to this device's network (often 127.0.0.1), so backups skip it; the resolver choice travels
public val ProxyPref: Pref<ProxySetting?> = Pref("device.net.proxy", PrefScope.DEVICE, null, { it?.encode().orEmpty() }, ::parseProxy)

// why: credentials stay out of backups with the address; they sit in plain text in the device-only table, as there is no keystore shared by Android and the desktop
public val ProxyUserPref: Pref<String> = stringPref("device.net.proxy.user", PrefScope.DEVICE)
public val ProxyPasswordPref: Pref<String> = stringPref("device.net.proxy.password", PrefScope.DEVICE)
public val DohPref: Pref<DohProvider> = enumPref("net.doh", PrefScope.SYNCED, DohProvider.OFF)
public val DohUrlPref: Pref<String> = stringPref("net.doh.url", PrefScope.SYNCED)

/** The custom resolver this device uses or accepted: [url] is set only for [DohProvider.CUSTOM]. */
public data class DohChoice(val provider: DohProvider, val url: String = "") {
    /** The stored form: the preset's name, or `CUSTOM <url>`. */
    public fun encode(): String = if (provider == DohProvider.CUSTOM) "CUSTOM $url" else provider.name

    public companion object {
        /** Reads [text] written by [encode]; null when it is not one. */
        public fun decode(text: String): DohChoice? {
            if (text.startsWith("CUSTOM ")) return parseDohUrl(text.removePrefix("CUSTOM "))?.let { DohChoice(DohProvider.CUSTOM, it) }
            return DohProvider.entries.firstOrNull { it.name == text && it != DohProvider.CUSTOM }?.let(::DohChoice)
        }
    }
}

/** The custom URL this device accepted (typed here or confirmed); null until first seeded, "" for none. Device-only so a backup or a peer cannot set it. */
public val DohTrustedUrlPref: Pref<String?> = optionalStringPref("device.net.doh.trusted", PrefScope.DEVICE)

/** The resolver this device actually uses; null until first seeded. */
public val DohActivePref: Pref<DohChoice?> = Pref("device.net.doh.active", PrefScope.DEVICE, null, { it?.encode().orEmpty() }, DohChoice::decode)

/** What [resolveDoh] decided: the resolver to [use] and the custom URL waiting for the user, if any. */
public data class DohResolution(val use: DohChoice, val pending: String?)

/**
 * A preset or Off applies as wanted; a custom URL applies only when it is the [trusted] one, else the [active] resolver stays and the URL is pending.
 */
public fun resolveDoh(wanted: DohProvider, wantedUrl: String, trusted: String?, active: DohChoice?): DohResolution {
    if (wanted != DohProvider.CUSTOM) return DohResolution(DohChoice(wanted), null)
    val url = parseDohUrl(wantedUrl)
    return if (url != null && url == trusted) {
        DohResolution(DohChoice(wanted, url), null)
    } else {
        DohResolution(active ?: DohChoice(DohProvider.OFF), wantedUrl)
    }
}

/** A request or tunnel the proxy refused for its credentials: a 407, or a SOCKS5 login it rejected. */
public class ProxyAuthException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** True for what an HTTP or SOCKS5 proxy says when it does not accept the username and password. */
public fun IOException.isProxyAuthFailure(): Boolean = this is ProxyAuthException ||
    message?.let { (it.contains("SOCKS", true) && it.contains("authentication failed", true)) || it.contains("Failed to authenticate with proxy", true) || it.contains("No acceptable methods", true) } == true

/** An https URL a custom resolver may use; null when it is not one. */
public fun parseDohUrl(text: String): String? = httpsUrlOrNull(text.trim())

public data class NetworkSettings(
    val proxy: ProxySetting? = null,
    val doh: DohProvider = DohProvider.OFF,
    val dohUrl: String = "",
    /** Where the WireGuard tunnel's SOCKS5 port is; while set it replaces [proxy] (ADR 0009). */
    val tunnel: TunnelRoute? = null,
) {
    /** True when requests do not leave through the system as they are: a proxy, a resolver or a tunnel. */
    public val routed: Boolean get() = proxy != null || doh != DohProvider.OFF || tunnel != null

    /** True when a proxy is set, because it then resolves names and the DoH choice is not used. */
    val proxyOverridesDoh: Boolean get() = proxy != null && doh != DohProvider.OFF
}

/**
 * The one network every request of the app goes through, so a proxy or a resolver change applies everywhere at once: a single of the
 * graph (`networkModule`) over the engine [engineFactory] builds, which the platform module binds (ADR 0002).
 * Clients from [httpClient] read the current settings at each new connection; [apply] closes idle ones.
 */
public class AppNetwork(engineFactory: NetworkEngine.Factory) {
    private val applied = MutableStateFlow(NetworkSettings())
    public val settings: NetworkSettings get() = applied.value

    /** [settings], now and on every change: for what holds its own connections and has to move them. */
    internal val changes: StateFlow<NetworkSettings> = applied.asStateFlow()

    /** Set by [startAppNetwork]; tests set it themselves. */
    @Volatile internal var tunnelHooks: TunnelControl? = null

    /** The start-up coroutine of [startAppNetwork] that applies the stored settings; null where none runs, as in tests that set [settings] themselves. */
    @Volatile internal var startup: Job? = null

    // why: apart from startup, which says how the first read went and stays as it ended
    @Volatile private var lost = false

    /** True while a connection may not leave directly: the stored settings have not applied yet or cannot be read, or a proxy, resolver or tunnel is set. */
    public val routed: Boolean get() = storedPending || settings.routed

    /** True while a server may not learn the user's own address: a proxy or a tunnel is set, or the stored settings, which may hold one, have not applied yet or cannot be read. */
    internal val addressHidden: Boolean get() = storedPending || settings.proxy != null || settings.tunnel != null

    private val storedPending: Boolean get() = lost || startup.let { it != null && (!it.isCompleted || it.isCancelled) }

    /** Waits until the stored settings apply; throws [IOException] when they could not be read, so the connection fails closed. */
    internal suspend fun awaitStored() {
        val job = startup
        job?.join()
        if (lost || job?.isCancelled == true) throw IOException("The network settings could not be read")
    }

    // why: built after settings, so its clients and the process-wide SOCKS5 login read them from the first request
    internal val engine: NetworkEngine = engineFactory.create(this)

    /** The user-facing reason a proxy login failed, for the current proxy. */
    public fun authMessage(): String {
        val p = settings.proxy
        val kind = if (p?.type == ProxyType.SOCKS) "SOCKS5" else "HTTP"
        return if (p?.hasCredentials == true) "The $kind proxy rejected the username or password" else "The $kind proxy needs a username and password"
    }

    /**
     * Waits for the stored settings ([awaitStored]); then, while a tunnel is on, waits for it to be up and for [settings] to hold its live
     * route, and throws [TunnelDownException] when it is not. Returns without a tunnel, also when it is switched off meanwhile, or when the route in
     * use is the live one.
     */
    internal suspend fun ensureTunnel() {
        awaitStored()
        val t = settings.tunnel ?: return
        val hooks = tunnelHooks
        if (hooks == null) {
            if (t.port == null) throw TunnelDownException("The WireGuard tunnel is not up")
            return
        }
        if (t.port != null && t.port == hooks.route.value?.port) return
        if (!hooks.awaitSettled(TUNNEL_WAIT_MILLIS)) throw TunnelDownException(hooks.downMessage())
        val until = TimeSource.Monotonic.markNow() + TUNNEL_APPLY
        while (until.hasNotPassedNow()) {
            val now = settings.tunnel ?: return
            if (now.port != null && now.port == hooks.route.value?.port) return
            delay(TUNNEL_POLL)
        }
        throw TunnelDownException(hooks.downMessage())
    }

    /** [host]'s addresses through the chosen resolver. Local names always ask the system, a public resolver cannot know them. */
    public fun lookup(host: String): List<IpAddress> = engine.lookup(host)

    /** A Ktor client on [route]; with [publicOnlyDns] a public name keeps only its public addresses (ADR 0004). [block] configures it. */
    public fun httpClient(route: Route = Route.APP, publicOnlyDns: Boolean = false, block: HttpClientConfig<*>.() -> Unit = {}): HttpClient = engine.httpClient(route, publicOnlyDns, block)

    /**
     * Opens a connection to [host]:[port] the way the app dials: through its SOCKS or HTTP proxy, or to addresses from its resolver.
     * Waits for the stored settings and the tunnel ([ensureTunnel]), then connects on the caller's thread.
     */
    public suspend fun dialLikeApp(host: String, port: Int): Upstream {
        // why: fails closed while a tunnel is on but not up, like the shared client (ADR 0009)
        ensureTunnel()
        return engine.dial(host, port, publicOnly = false)
    }

    /** A Ktor client on the route outside the tunnel, with a 30 s request timeout; never through the tunnel (ADR 0009). */
    public val outsideTunnelHttp: HttpClient by lazy {
        httpClient(Route.OUTSIDE_TUNNEL) { install(HttpTimeout) { requestTimeoutMillis = 30_000 } }
    }

    public fun apply(next: NetworkSettings) {
        change(next)
        lost = false
    }

    /**
     * Closes the network while the stored settings cannot be read, since the user may have turned on a proxy or a tunnel meanwhile: every new
     * connection fails ([awaitStored]) until the next [apply] (ADR 0009).
     */
    internal fun loseStored() {
        lost = true
        // why: torrents and Telegram hold their own connections and follow [changes], where a tunnel that is not up blocks them
        change(settings.copy(tunnel = TunnelRoute(null)))
    }

    private fun change(next: NetworkSettings) {
        if (next == settings) return
        engine.reconfigure(next)
        applied.value = next
        engine.evictConnections()
    }
}

private const val TUNNEL_WAIT_MILLIS = 20_000L
private val TUNNEL_APPLY = 3.seconds
private val TUNNEL_POLL = 25.milliseconds

private val IPV4 = Regex("""(\d{1,3})(\.\d{1,3}){3}""")
private val IPV6 = Regex("""\[?[0-9a-fA-F:.]*:[0-9a-fA-F:.]*]?""")

// why: only a literal is parsed here, so `InetAddress.getByName` never falls back to a DNS query
internal fun isIpLiteral(host: String): Boolean = (IPV4.matches(host) && host.split('.').all { it.toInt() <= 255 }) || IPV6.matches(host)

private val LOCAL_SUFFIXES = listOf(".localhost", ".local", ".lan", ".internal", ".home.arpa")

internal fun isLocalName(host: String): Boolean {
    val h = host.lowercase().trimEnd('.')
    return '.' !in h || LOCAL_SUFFIXES.any { h.endsWith(it) }
}

// why: reads at most [max] bytes with [headers]; null when the body is larger, IllegalArgumentException on a status other than 2xx
internal suspend fun HttpClient.getCapped(url: String, max: Long, headers: Map<String, String> = emptyMap()): ByteArray? = followRedirects(
    url,
    headersFor = { hop -> requestHeadersFor(hop, headers) },
) { res ->
    require(res.status.isSuccess()) { "HTTP ${res.status.value} from $url" }
    if ((res.contentLength() ?: 0) > max) return@followRedirects null
    res.bodyAsChannel().readCapped(max)
}
