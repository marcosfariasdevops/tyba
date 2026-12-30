package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.Manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SettingsDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.DEVICE_PREFIX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.optionalStringPref
import io.ktor.http.Url
import kotlinx.serialization.builtins.ListSerializer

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

/** Observable summary of an extension's stored WebView session on this device; [cookieCount] leaves out the cookies that have expired. */
public data class WebViewSessionSummary(
    val cookieCount: Int = 0,
    val hasUserAgent: Boolean = false,
) {
    public val hasData: Boolean get() = cookieCount > 0 || hasUserAgent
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

internal suspend fun verifyInstalledExtension(dao: io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionDao, ext: io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension): VerifiedExtension = try {
    if (ext.isLocal) {
        parseUnsignedExtension(ext.manifest.encodeToByteArray(), ext.code.encodeToByteArray()).let { VerifiedExtension(it.manifest, ext.code) }
    } else {
        val repo = dao.repo(ext.repoUrl) ?: throw notInstalled(ext.id)
        verifyExtension(decodeKey(repo.publicKey), ext.manifest.encodeToByteArray(), ext.code.encodeToByteArray(), ext.signature)
    }
} catch (e: ExtensionRejected) {
    throw ExtensionUnloadable(ext.id, e.errorText(), e)
}

/**
 * The session of one runtime. [clears] counts how often the extension's session was removed: at each one this forgets what it held, and it saves
 * nothing once the count is past [openedAt], the one from when the stored session was read.
 */
internal class DbWebViewSessionStore(
    private val extensionId: String,
    initialCookies: List<WebViewCookie>,
    initialUserAgent: String?,
    private val settings: SettingsDao,
    private val prefs: PrefStore,
    private val writes: StoreWrites,
    private val openedAt: Int = 0,
    private val clears: () -> Int = { 0 },
) : WebViewSessionStore {
    private val memory = MemoryWebViewSessionStore(initialCookies, initialUserAgent)
    private val lock = newLock()
    private val cookiesPref = webViewCookiesPref(extensionId)
    private val uaPref = webViewUserAgentPref(extensionId)

    private var forgottenAt = openedAt

    /** Forgets the session when it was removed since the last look; true when it was. */
    private fun forgetIfCleared(): Boolean {
        val now = clears()
        if (now == forgottenAt) return false
        forgottenAt = now
        memory.clear()
        return true
    }

    override fun snapshot(): WebViewSessionSnapshot = lock.withLock {
        forgetIfCleared()
        memory.snapshot()
    }

    override fun replace(cookies: List<WebViewCookie>, userAgent: String?) {
        lock.withLock {
            // why: a load that ran through the clear started with the cookies from before it
            if (forgetIfCleared()) return@withLock
            memory.replace(cookies, userAgent)
            persist(cookies, userAgent)
        }
    }

    override fun applySetCookies(requestUrl: Url, headers: List<String>, policy: WebViewPolicy, nowMillis: Long) {
        lock.withLock {
            forgetIfCleared()
            val snap = memory.snapshot()
            val before = snap.cookies
            memory.applySetCookies(requestUrl, headers, policy, nowMillis)
            val after = memory.snapshot().cookies
            if (before != after) persist(after, snap.userAgent)
        }
    }

    override fun clear() {
        lock.withLock {
            memory.clear()
            persist(emptyList(), null)
        }
    }

    private fun persist(cookies: List<WebViewCookie>, userAgent: String?) {
        val encoded = cookiesPref.encode(cookies)
        val ua = userAgent?.takeIf { it.isNotBlank() }
        writes.trySend {
            // why: asked in the write's turn, since the clear waits in the same queue and this one may be behind it
            if (clears() != openedAt) return@trySend
            try {
                if (encoded.isEmpty()) settings.delete(cookiesPref.key) else prefs.secrets.put(cookiesPref.key, encoded)
            } finally {
                // why: the User-Agent is not secret, so a seal that fails must not lose it
                if (ua == null) settings.delete(uaPref.key) else settings.put(Setting(uaPref.key, ua))
            }
        }
    }
}

/** The production WebView session snapshot for [extensionId]: the same device-only prefs DbWebViewSessionStore persists, after queued writes. */
internal suspend fun storedWebViewSessionSnapshot(extensionId: String, prefs: PrefStore, writes: StoreWrites): WebViewSessionSnapshot {
    writes.await()
    return WebViewSessionSnapshot(
        cookies = prefs.prefValue(webViewCookiesPref(extensionId)),
        userAgent = prefs.prefValue(webViewUserAgentPref(extensionId)),
    )
}
