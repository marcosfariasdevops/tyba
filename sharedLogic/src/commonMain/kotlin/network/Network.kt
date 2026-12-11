package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.stringPref
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.engine.okhttp.OkHttpConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.io.readByteArray
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.IOException
import java.net.Authenticator
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.net.UnknownHostException

public enum class ProxyType(public val scheme: String) { HTTP("http"), SOCKS("socks5") }

/** A proxy every request goes through; [user] and [password] are stored apart from the address and only used for that proxy. */
public data class ProxySetting(val type: ProxyType, val host: String, val port: Int, val user: String = "", val password: String = "") {
    public val hasCredentials: Boolean get() = user.isNotEmpty()

    /** The address only, never the credentials, so it is safe to log or show. */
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
public fun parseDohUrl(text: String): String? = text.trim().toHttpUrlOrNull()?.takeIf { it.isHttps && it.host.isNotEmpty() }?.toString()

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
 * The one network every request of the app goes through, so a proxy or a resolver change applies everywhere at once.
 * Clients built from [client] read the current settings at each new connection; [apply] closes idle ones.
 */
public object AppNetwork {
    @Volatile public var settings: NetworkSettings = NetworkSettings()
        private set

    @Volatile private var resolver: Dns = Dns.SYSTEM
    private val plain = OkHttpClient()

    /** Set by the library that owns the tunnel; tests set and clear it themselves. */
    @Volatile internal var tunnelHooks: TunnelControl? = null

    private val selector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> = listOf(proxy() ?: Proxy.NO_PROXY)

        // why: no fallback to a direct connection, a proxy that fails must not leak the request around it
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {}
    }

    // why: the JDK asks one process-wide Authenticator for a SOCKS5 login; it answers only for the configured proxy's port, and with nothing for any other asker
    private val socksLogin = object : Authenticator() {
        override fun getPasswordAuthentication(): PasswordAuthentication? {
            val t = settings.tunnel
            if (t?.port != null && requestingProtocol.equals("SOCKS5", true) && requestingPort == t.port) return PasswordAuthentication(t.user, t.password.toCharArray())
            val p = settings.proxy ?: return null
            if (p.type != ProxyType.SOCKS || !requestingProtocol.equals("SOCKS5", true) || requestingPort != p.port) return null
            return PasswordAuthentication(p.user, p.password.toCharArray())
        }
    }

    init {
        Authenticator.setDefault(socksLogin)
    }

    private val outsideSelector = object : ProxySelector() {
        override fun select(uri: URI?): List<Proxy> = listOf(proxyOutsideTunnel() ?: Proxy.NO_PROXY)

        // why: no fallback to a direct connection, a proxy that fails must not leak the request around it
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {}
    }

    private val proxyAuthenticator = okhttp3.Authenticator { _, response ->
        val p = settings.proxy
        // why: a second 407 means the credentials were wrong, so stop instead of looping
        if (p == null || p.type != ProxyType.HTTP || !p.hasCredentials || response.request.header("Proxy-Authorization") != null) {
            null
        } else {
            response.request.newBuilder().header("Proxy-Authorization", Credentials.basic(p.user, p.password, Charsets.UTF_8)).build()
        }
    }

    private val proxyAuthGuard = Interceptor { chain ->
        // why: fail closed with a clear error, not a 407 page or a bare socket message
        val response = try {
            chain.proceed(chain.request())
        } catch (e: IOException) {
            if (settings.proxy != null && e.isProxyAuthFailure()) throw ProxyAuthException(authMessage(), e)
            throw e
        }
        if (response.code == 407 && settings.proxy?.type == ProxyType.HTTP) {
            response.close()
            throw ProxyAuthException(authMessage())
        }
        response
    }

    public val client: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(selector)
        .proxyAuthenticator(proxyAuthenticator)
        .addInterceptor { chain ->
            ensureTunnel()
            chain.proceed(chain.request())
        }
        .addInterceptor(
            BlockSwitch(
                canSwitch = { settings.tunnel?.port != null && tunnelHooks?.canSwitch == true },
                switch = {
                    tunnelHooks?.switchAfterBlock()
                    ensureTunnel()
                },
            ),
        )
        .addInterceptor(proxyAuthGuard)
        .dns { host -> lookup(host) }
        .build()

    /**
     * For the few requests that must not use the WireGuard tunnel: adding a provider and its first server list (ADR 0009).
     * The proxy and DoH still apply.
     */
    public val outsideTunnel: OkHttpClient = OkHttpClient.Builder()
        .proxySelector(outsideSelector)
        .proxyAuthenticator(proxyAuthenticator)
        .addInterceptor(proxyAuthGuard)
        .dns { host -> lookup(host) }
        .build()

    /** The configured proxy as a [Proxy], ignoring the tunnel; null for a direct connection. */
    public fun proxyOutsideTunnel(): Proxy? = settings.proxy?.let {
        Proxy(if (it.type == ProxyType.HTTP) Proxy.Type.HTTP else Proxy.Type.SOCKS, InetSocketAddress(it.host, it.port))
    }

    /** The user-facing reason a proxy login failed, for the current proxy. */
    public fun authMessage(): String {
        val p = settings.proxy
        val kind = if (p?.type == ProxyType.SOCKS) "SOCKS5" else "HTTP"
        return if (p?.hasCredentials == true) "The $kind proxy rejected the username or password" else "The $kind proxy needs a username and password"
    }

    /**
     * While a tunnel is on, waits for it to be up and for [settings] to hold its live route, and throws [TunnelDownException] when it is not.
     * Does nothing without a tunnel, or when the route in use is the live one.
     */
    internal fun ensureTunnel() {
        val t = settings.tunnel ?: return
        val hooks = tunnelHooks
        if (hooks == null) {
            if (t.port == null) throw TunnelDownException("The WireGuard tunnel is not up")
            return
        }
        if (t.port != null && t.port == hooks.route.value?.port) return
        if (!hooks.awaitSettled(TUNNEL_WAIT_MILLIS)) throw TunnelDownException(hooks.downMessage())
        val until = System.nanoTime() + TUNNEL_APPLY_NANOS
        while (System.nanoTime() < until) {
            val now = settings.tunnel ?: return
            if (now.port != null && now.port == hooks.route.value?.port) return
            Thread.sleep(25)
        }
        throw TunnelDownException(hooks.downMessage())
    }

    /** The proxy as a [Proxy], its address resolved by the system; null for a direct connection. */
    public fun proxy(): Proxy? = settings.tunnel?.let {
        // why: port 1 has no listener, so a caller that skips the interceptor still fails closed
        Proxy(Proxy.Type.SOCKS, InetSocketAddress(InetAddress.getLoopbackAddress(), it.port ?: 1))
    } ?: proxyOutsideTunnel()

    /** [host]'s addresses through the chosen resolver. Local names always ask the system, a public resolver cannot know them. */
    public fun lookup(host: String): List<InetAddress> = when {
        isIpLiteral(host) -> listOf(InetAddress.getByName(host.removeSurrounding("[", "]")))
        isLocalName(host) -> Dns.SYSTEM.lookup(host)
        else -> resolver.lookup(host)
    }

    public fun apply(next: NetworkSettings) {
        if (next == settings) return
        resolver = resolverFor(next)
        settings = next
        client.connectionPool.evictAll()
        outsideTunnel.connectionPool.evictAll()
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

private const val TUNNEL_WAIT_MILLIS = 20_000L
private const val TUNNEL_APPLY_NANOS = 3_000_000_000L

private val IPV4 = Regex("""(\d{1,3})(\.\d{1,3}){3}""")
private val IPV6 = Regex("""\[?[0-9a-fA-F:.]*:[0-9a-fA-F:.]*]?""")

// why: only a literal is parsed here, so `InetAddress.getByName` never falls back to a DNS query
internal fun isIpLiteral(host: String): Boolean = (IPV4.matches(host) && host.split('.').all { it.toInt() <= 255 }) || IPV6.matches(host)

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

/** A Ktor client on [AppNetwork.outsideTunnel], with a 30 s request timeout; never through the tunnel (ADR 0009). */
public val outsideTunnelHttp: HttpClient by lazy {
    HttpClient(OkHttp) {
        engine { preconfigured = AppNetwork.outsideTunnel }
        install(HttpTimeout) { requestTimeoutMillis = 30_000 }
    }
}

// why: reads at most [max] bytes with [headers]; null when the body is larger, IllegalArgumentException on a status other than 2xx
internal suspend fun HttpClient.getCapped(url: String, max: Long, headers: Map<String, String> = emptyMap()): ByteArray? = prepareGet(url) { headers.forEach { (k, v) -> header(k, v) } }.execute { res ->
    require(res.status.isSuccess()) { "HTTP ${res.status.value} from $url" }
    if ((res.contentLength() ?: 0) > max) return@execute null
    res.bodyAsChannel().readBuffer(max + 1).readByteArray().takeIf { it.size <= max }
}

/** Reads the stored settings into [AppNetwork] once; call before the first request. */
public suspend fun Library.applyNetwork() {
    // why: a tunnel that is on starts as "not up", so the first request cannot leave directly while it connects
    val tunnel = if (tunnelWanted(prefValue(TunnelOnPref), prefValue(TunnelSourcePref), prefValue(TunnelServersPref), prefValue(TunnelProviderPref))) TunnelRoute(null) else null
    seedDoh()
    val doh = resolveDoh(prefValue(DohPref), prefValue(DohUrlPref), prefValue(DohTrustedUrlPref), prefValue(DohActivePref)).use
    AppNetwork.apply(NetworkSettings(prefValue(ProxyPref)?.withLogin(prefValue(ProxyUserPref), prefValue(ProxyPasswordPref)), doh.provider, doh.url, tunnel))
}

// why: an install that already had a custom resolver keeps it; only what arrives later is held
private suspend fun Library.seedDoh() {
    val wanted = prefValue(DohPref)
    val url = prefValue(DohUrlPref)
    if (prefValue(DohTrustedUrlPref) == null) set(DohTrustedUrlPref, if (wanted == DohProvider.CUSTOM) parseDohUrl(url).orEmpty() else "")
    if (prefValue(DohActivePref) == null) set(DohActivePref, resolveDoh(wanted, url, prefValue(DohTrustedUrlPref), null).use)
}

private fun ProxySetting.withLogin(user: String, password: String) = copy(user = user, password = password)

/** Stores [proxy] with its login, or clears all three for null; the login is dropped with the proxy so it cannot meet a later one. */
public suspend fun Library.setProxy(proxy: ProxySetting?) {
    set(ProxyPref, proxy)
    set(ProxyUserPref, proxy?.user.orEmpty())
    set(ProxyPasswordPref, proxy?.password.orEmpty())
}

/** The stored proxy with its login. */
public suspend fun Library.storedProxy(): ProxySetting? = prefValue(ProxyPref)?.withLogin(prefValue(ProxyUserPref), prefValue(ProxyPasswordPref))

/** Keeps [AppNetwork] on the stored settings as they change. */
public fun Library.watchNetwork(): Job = scope.launch {
    // why: the resolver in use is remembered, so a custom URL that arrives later has one to fall back to
    launch { dohResolution().collect { if (it.pending == null && prefValue(DohActivePref) != it.use) set(DohActivePref, it.use) } }
    // why: the control's route starts empty, so a tunnel that is on counts as "not up" until it has a route and never as off
    val wanted = combine(pref(TunnelOnPref), pref(TunnelSourcePref), pref(TunnelServersPref), pref(TunnelProviderPref), ::tunnelWanted).distinctUntilChanged()
    val tunnel = combine(wanted, tunnelControl.route) { on, route -> if (on) route ?: TunnelRoute(null) else null }
    combine(
        combine(pref(ProxyPref), pref(ProxyUserPref), pref(ProxyPasswordPref), dohResolution()) { proxy, user, password, doh ->
            NetworkSettings(proxy?.withLogin(user, password), doh.use.provider, doh.use.url)
        },
        tunnel,
    ) { settings, route -> settings.copy(tunnel = route) }.collect(AppNetwork::apply)
}
