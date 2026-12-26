package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.newLock
import io.ktor.http.Url
import kotlinx.serialization.Serializable
import okio.Path

/** Outcome of a headless WebView load, carrying the page result plus captured cookies and UA (ADR 0003). */
@Serializable
public data class WebViewLoadOutcome(
    val result: WebViewResult,
    val cookies: List<WebViewCookie> = emptyList(),
    val userAgent: String? = null,
)

/** Snapshot of an interactive WebView session's cookies and `User-Agent`, or cancellation state (ADR 0003). */
@Serializable
public data class WebViewSessionSnapshot(
    val cookies: List<WebViewCookie> = emptyList(),
    val userAgent: String? = null,
    val cancelled: Boolean = false,
)

/**
 * Platform WebView engine adapter (Android WebView, Linux WebKitGTK, Windows WebView2, macOS and iOS WKWebView).
 * Every call receives a per-extension [policy], a fail-closed [proxy], and an isolated [storageDir].
 */
public interface WebViewBackend {
    public val available: Boolean get() = true

    public suspend fun loadHeadless(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        request: WebViewRequest,
        cookies: List<WebViewCookie>,
        storageDir: Path,
    ): WebViewLoadOutcome

    public suspend fun openInteractive(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        url: String,
        title: String,
        cookies: List<WebViewCookie>,
        storageDir: Path,
    ): WebViewSessionSnapshot

    public suspend fun clearStorage(extensionId: String, storageDir: Path)
}

/** Isolated per-extension cookie jar and `User-Agent` store shared between `webview` calls and Ktor `http.fetch`. */
public interface WebViewSessionStore {
    public fun snapshot(): WebViewSessionSnapshot

    public fun replace(cookies: List<WebViewCookie>, userAgent: String?)

    public fun applySetCookies(requestUrl: Url, headers: List<String>, policy: WebViewPolicy, nowMillis: Long)

    public fun clear()
}

/** Thread-safe in-memory [WebViewSessionStore], used directly by tests and the extension harness. */
public class MemoryWebViewSessionStore(
    initialCookies: List<WebViewCookie> = emptyList(),
    initialUserAgent: String? = null,
) : WebViewSessionStore {
    private val lock = newLock()
    private var cookies: List<WebViewCookie> = initialCookies
    private var userAgent: String? = initialUserAgent

    override fun snapshot(): WebViewSessionSnapshot = lock.withLock {
        WebViewSessionSnapshot(cookies = cookies, userAgent = userAgent)
    }

    override fun replace(cookies: List<WebViewCookie>, userAgent: String?) {
        lock.withLock {
            this.cookies = cookies
            this.userAgent = userAgent
        }
    }

    override fun applySetCookies(requestUrl: Url, headers: List<String>, policy: WebViewPolicy, nowMillis: Long) {
        val parsed = headers.mapNotNull { parseSetCookie(it, requestUrl, nowMillis) }
            .filter { policy.isCookieAllowed(it.cookie) }
        if (parsed.isEmpty()) return
        lock.withLock {
            cookies = mergeCookies(cookies, parsed, nowMillis)
        }
    }

    override fun clear() {
        lock.withLock {
            cookies = emptyList()
            userAgent = null
        }
    }
}
