package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.deleteTree
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.optionalStringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.ktor.http.Url
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.builtins.ListSerializer
import okio.Path

/** Device-only preference storing an extension's isolated WebView cookies (never synced, never backed up). */
public fun webViewCookiesPref(extensionId: String): Pref<List<WebViewCookie>> = Pref(
    key = "${DEVICE_PREFIX}ext.$extensionId.webview.cookies",
    scope = PrefScope.DEVICE,
    default = emptyList(),
    encode = { if (it.isEmpty()) "" else lenientJson.encodeToString(ListSerializer(WebViewCookie.serializer()), it) },
    decode = { text ->
        if (text.isBlank()) {
            emptyList()
        } else {
            runCatching { lenientJson.decodeFromString(ListSerializer(WebViewCookie.serializer()), text) }.getOrDefault(emptyList())
        }
    },
)

/** Device-only preference storing an extension's captured WebView `User-Agent` (never synced, never backed up). */
public fun webViewUserAgentPref(extensionId: String): Pref<String?> = optionalStringPref("${DEVICE_PREFIX}ext.$extensionId.webview.userAgent", PrefScope.DEVICE)

/** Observable summary of an extension's stored WebView session on this device. */
public data class WebViewSessionSummary(
    val cookieCount: Int = 0,
    val hasUserAgent: Boolean = false,
) {
    public val hasData: Boolean get() = cookieCount > 0 || hasUserAgent
}

/** Per-extension isolated disk storage directory for native WebView engines. */
// why: under the cache dir on purpose; the saved cookie jar and User-Agent live in prefs, so the OS clearing it only drops engine caches
public fun Library.webViewStorageDir(extensionId: String): Path = cacheDir / "webview" / sanitizedExtensionStorageName(extensionId)

/** Observes how many cookies and whether a `User-Agent` are stored for [extensionId]. */
public fun Library.observeWebViewSession(extensionId: String): Flow<WebViewSessionSummary> = combine(
    pref(webViewCookiesPref(extensionId)),
    pref(webViewUserAgentPref(extensionId)),
) { cookies, ua ->
    WebViewSessionSummary(cookieCount = cookies.size, hasUserAgent = !ua.isNullOrBlank())
}

/** Opens an interactive browser session for [extensionId] at [url] (or its manifest/domain default) and persists synced cookies and UA. */
public suspend fun Library.openInteractiveWebView(extensionId: String, url: String? = null): WebViewSessionSnapshot {
    awaitStoreWrites()
    val dao = db.extensions()
    val ext = dao.installed(extensionId) ?: throw notInstalled(extensionId)
    val verified = verifyInstalledExtension(dao, ext)
    val manifest = verified.manifest
    if (Capability.WEBVIEW !in manifest.capabilities) {
        throw ExtensionRejected("$extensionId does not declare webview capability")
    }
    val backend = webView?.takeIf { it.available } ?: throw ExtensionRejected("No WebView engine is available on this device")
    val policy = buildWebViewPolicy(manifest, dao.grantsOf(extensionId), extensionSettings(manifest))
    val startUrl = resolveInteractiveStartUrl(manifest, policy, extensionSettings(manifest), url)
    val cookiesPref = webViewCookiesPref(extensionId)
    val uaPref = webViewUserAgentPref(extensionId)
    val existingCookies = prefValue(cookiesPref).filter(policy::isCookieAllowed)
    val snapshot = WebViewProxy(policy).use { proxy ->
        backend.openInteractive(policy, proxy, startUrl, manifest.name, existingCookies, webViewStorageDir(extensionId))
    }
    if (!snapshot.cancelled) {
        // why: replace the full cookie list so deletions or clears made inside the interactive WebView propagate to http.fetch
        val filtered = snapshot.cookies.filter(policy::isCookieAllowed)
        set(cookiesPref, filtered)
        set(uaPref, snapshot.userAgent?.takeIf { it.isNotBlank() })
    }
    return snapshot
}

/** Clears saved cookies, `User-Agent`, and native WebView storage for [extensionId]. */
public suspend fun Library.clearWebViewSession(extensionId: String) {
    awaitStoreWrites()
    set(webViewCookiesPref(extensionId), emptyList())
    set(webViewUserAgentPref(extensionId), null)
    val storageDir = webViewStorageDir(extensionId)
    webView?.clearStorage(extensionId, storageDir)
    storageDir.deleteTree()
}

internal fun Library.buildWebViewPolicy(
    manifest: Manifest,
    grantedDomains: List<String>,
    settings: Map<String, String>,
): WebViewPolicy {
    val grants = usableGrants(manifest, grantedDomains)
    val picked = normalizedSettings(manifest, settings)
    val server = serverGrants(manifest, picked)
    return WebViewPolicy(manifest.id, manifest.domains + grants + server.domains, server.exact)
}

internal fun resolveInteractiveStartUrl(
    manifest: Manifest,
    policy: WebViewPolicy,
    settings: Map<String, String>,
    explicitUrl: String?,
): String {
    val picked = normalizedSettings(manifest, settings)
    val serverUrl = manifest.settings.firstOrNull { it.key in picked && it.type == io.gitlab.marcosfariasdev.tyba.extensionapi.SETTING_SERVER }
        ?.let { picked[it.key] }
    val candidate = explicitUrl ?: manifest.webViewUrl ?: serverUrl ?: policy.domains.firstOrNull()?.let { "https://$it" }
        ?: throw ExtensionRejected("${manifest.id} has no allowed domain to open in WebView")
    return policy.canonicalAllowedUrl(candidate)
}

internal suspend fun verifyInstalledExtension(dao: io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExtensionDao, ext: io.gitlab.marcosfariasdev.tyba.sharedlogic.library.InstalledExtension): VerifiedExtension = try {
    if (ext.isLocal) {
        parseUnsignedExtension(ext.manifest.encodeToByteArray(), ext.code.encodeToByteArray()).let { VerifiedExtension(it.manifest, ext.code) }
    } else {
        val repo = dao.repo(ext.repoUrl) ?: throw notInstalled(ext.id)
        verifyExtension(decodeKey(repo.publicKey), ext.manifest.encodeToByteArray(), ext.code.encodeToByteArray(), ext.signature)
    }
} catch (e: ExtensionRejected) {
    throw ExtensionUnloadable(ext.id, e.errorText(), e)
}

internal class DbWebViewSessionStore(
    private val extensionId: String,
    initialCookies: List<WebViewCookie>,
    initialUserAgent: String?,
    private val library: Library,
) : WebViewSessionStore {
    private val memory = MemoryWebViewSessionStore(initialCookies, initialUserAgent)
    private val lock = Any()
    private val cookiesPref = webViewCookiesPref(extensionId)
    private val uaPref = webViewUserAgentPref(extensionId)

    override fun snapshot(): WebViewSessionSnapshot = synchronized(lock) { memory.snapshot() }

    override fun replace(cookies: List<WebViewCookie>, userAgent: String?) {
        synchronized(lock) {
            memory.replace(cookies, userAgent)
            persist(cookies, userAgent)
        }
    }

    override fun applySetCookies(requestUrl: Url, headers: List<String>, policy: WebViewPolicy, nowMillis: Long) {
        synchronized(lock) {
            val snap = memory.snapshot()
            val before = snap.cookies
            memory.applySetCookies(requestUrl, headers, policy, nowMillis)
            val after = memory.snapshot().cookies
            if (before != after) persist(after, snap.userAgent)
        }
    }

    override fun clear() {
        synchronized(lock) {
            memory.clear()
            persist(emptyList(), null)
        }
    }

    private fun persist(cookies: List<WebViewCookie>, userAgent: String?) {
        val settings = library.db.settings()
        val encoded = cookiesPref.encode(cookies)
        val ua = userAgent?.takeIf { it.isNotBlank() }
        library.storeWrites.trySend {
            if (encoded.isEmpty()) settings.delete(cookiesPref.key) else settings.put(Setting(cookiesPref.key, encoded))
            if (ua == null) settings.delete(uaPref.key) else settings.put(Setting(uaPref.key, ua))
        }
    }
}
