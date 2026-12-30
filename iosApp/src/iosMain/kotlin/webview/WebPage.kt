@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_PENDING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPagePayload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.formatSetCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewExtractPageScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewPageReadyScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewScriptStateKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.goOnlyThrough
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSDate
import platform.Foundation.NSHTTPCookie
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.setValue
import platform.Foundation.timeIntervalSince1970
import platform.WebKit.WKContentRuleList
import platform.WebKit.WKContentRuleListStore
import platform.WebKit.WKUserScript
import platform.WebKit.WKUserScriptInjectionTime
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import kotlin.coroutines.resume

private const val POLL_MILLIS = 50L
private const val MILLIS = 1000L

private val json = Json { ignoreUnknownKeys = true }

private const val RULES_PREFIX = "tyba-"

/**
 * One WKWebView of an extension, on a store of its own in memory, so nothing of it stays once it closes (ADR 0003). All its traffic goes through the
 * session's proxy: what would go past it (WebRTC, WebTransport, the system's video player, the check for known bad sites) is off. A page loads only
 * what [WebViewRules] lets through. For the main thread only.
 */
internal class WebPage private constructor(private val policy: WebViewPolicy, proxy: WebViewProxy, route: PageRoute, private val rules: WebViewRules, private val ruleList: String, private val defaultDispatcher: CoroutineDispatcher, configuration: WKWebViewConfiguration) {
    // why: WebKit keeps only a weak reference to it
    private val delegate = PageDelegate(proxy, route, rules)
    val view = WKWebView(CGRectZero.readValue(), configuration).apply {
        navigationDelegate = delegate
        UIDelegate = delegate
        // why: a preview can leave for the browser
        allowsLinkPreview = false
    }

    /** Follows the page: the address it was refused, null once another one shows, why one did not load, and that what it shows changed. */
    fun watch(onBlocked: (String?) -> Unit, onFailed: (String) -> Unit, onChange: () -> Unit) {
        delegate.opensLinks = true
        delegate.onFailed = onFailed
        delegate.onBlocked = onBlocked
        delegate.onChange = onChange
    }

    fun start(url: String, headers: Map<String, String> = emptyMap()) {
        if (!rules.allows(url)) throw ExtensionRejected("a web view on iOS does not open an address of this device or its network")
        val request = NSMutableURLRequest(NSURL.URLWithString(url) ?: throw ExtensionRejected("not an address: $url"))
        for ((name, value) in headers) request.setValue(value, forHTTPHeaderField = name)
        view.loadRequest(request)
    }

    /** Waits for the page that [start] opened; throws [ExtensionRejected] when it does not load. */
    suspend fun loaded(): Unit = delegate.loaded.await()

    suspend fun waitFor(selector: String) {
        val script = "String(${webViewPageReadyScript(selector)})"
        while (evaluate(script) != "true") delay(POLL_MILLIS)
    }

    /** What the page holds once [script], if any, has settled. */
    suspend fun read(script: String? = null): WebViewPagePayload {
        val extract = webViewExtractPageScript(script?.takeIf { it.isNotBlank() }, webViewScriptStateKey())
        var raw = evaluate(extract)
        while (raw == WEBVIEW_SCRIPT_PENDING) {
            delay(POLL_MILLIS)
            raw = evaluate(extract)
        }
        return withContext(defaultDispatcher) { raw?.let { runCatching { json.decodeFromString(WebViewPagePayload.serializer(), it) }.getOrNull() } } ?: WebViewPagePayload()
    }

    private suspend fun evaluate(script: String): String? = suspendCancellableCoroutine { answer ->
        view.evaluateJavaScript(script) { result, _ -> answer.resume(result as? String) }
    }

    /** The cookies the extension may have. */
    suspend fun cookies(): List<WebViewCookie> = suspendCancellableCoroutine { answer ->
        view.configuration.websiteDataStore.httpCookieStore.getAllCookies { all ->
            answer.resume(all.orEmpty().filterIsInstance<NSHTTPCookie>().map(::webViewCookie).filter(policy::isCookieAllowed))
        }
    }

    /** The final address when the extension may see it. */
    fun address(payload: WebViewPagePayload): String? = listOfNotNull(payload.url, view.URL?.absoluteString).firstOrNull(policy::isUrlAllowed)

    fun close() {
        delegate.forget()
        view.stopLoading()
        view.navigationDelegate = null
        view.UIDelegate = null
        view.removeFromSuperview()
        removeRules(ruleList)
    }

    companion object {
        /** Opens a page with [cookies] in it and [startScripts] before any script of its own; nothing is asked for until [start]. */
        suspend fun open(policy: WebViewPolicy, proxy: WebViewProxy, cookies: List<WebViewCookie>, startScripts: List<String> = emptyList(), defaultDispatcher: CoroutineDispatcher = Dispatchers.Default): WebPage {
            val rules = WebViewRules(policy)
            val store = WKWebsiteDataStore.nonPersistentDataStore()
            val route = PageRoute(store, proxy)
            route.renew()
            val configuration = WKWebViewConfiguration()
            configuration.websiteDataStore = store
            configuration.preferences.javaScriptCanOpenWindowsAutomatically = false
            configuration.preferences.fraudulentWebsiteWarningEnabled = false
            configuration.preferences.leaveOutWhatPassesTheProxy()
            for (script in startScripts) {
                configuration.userContentController.addUserScript(WKUserScript(script, WKUserScriptInjectionTime.WKUserScriptInjectionTimeAtDocumentStart, forMainFrameOnly = false))
            }
            for (cookie in cookies.filter(policy::isCookieAllowed).mapNotNull(::httpCookie)) {
                suspendCancellableCoroutine { answer -> store.httpCookieStore.setCookie(cookie) { answer.resume(Unit) } }
            }
            removeLeftoverRules()
            val name = "$RULES_PREFIX${NSUUID().UUIDString}"
            configuration.userContentController.addContentRuleList(compileRules(name, rules.contentRules()))
            return WebPage(policy, proxy, route, rules, name, defaultDispatcher, configuration)
        }
    }
}

/** Hands a page's [store] the loopback [proxy], which changes: iOS takes its socket from a suspended app, and the one in its place has another port and password. */
internal class PageRoute(private val store: WKWebsiteDataStore, private val proxy: WebViewProxy) {
    private var given: Pair<Int, String>? = null

    /** Gives the store the proxy as it is now, unless it has it; throws when there is none. */
    fun renew() {
        val now = proxy.port to proxy.password
        if (now == given) return
        store.goOnlyThrough(now.first, proxy.user, now.second)
        given = now
    }
}

private var sweptRules = false

/** Drops the lists of an app that ended with a page open: WebKit keeps them on disk, and they name the extension's sites. */
private suspend fun removeLeftoverRules() {
    if (sweptRules) return
    sweptRules = true
    val names = suspendCancellableCoroutine { answer ->
        WKContentRuleListStore.defaultStore()?.getAvailableContentRuleListIdentifiers { answer.resume(it.orEmpty()) } ?: answer.resume(emptyList<Any?>())
    }
    for (name in names) if (name is String && name.startsWith(RULES_PREFIX)) removeRules(name)
}

private suspend fun compileRules(name: String, rules: String): WKContentRuleList = suspendCancellableCoroutine { answer ->
    val store = WKContentRuleListStore.defaultStore()
    if (store == null) {
        answer.resume(null to "no store")
    } else {
        store.compileContentRuleListForIdentifier(name, rules) { list, error -> answer.resume(list to error?.localizedDescription) }
    }
}.let { (list, error) -> list ?: throw ExtensionRejected("the web view did not take its allowlist: $error") }

private fun removeRules(name: String) {
    WKContentRuleListStore.defaultStore()?.removeContentRuleListForIdentifier(name) {}
}

/** Null for one that ran out. */
private fun httpCookie(cookie: WebViewCookie): NSHTTPCookie? {
    val left = cookie.expiresAtMillis?.let { it / MILLIS - NSDate().timeIntervalSince1970.toLong() }
    if (left != null && left <= 0) return null
    val header = formatSetCookie(cookie) + (left?.let { "; Max-Age=$it" } ?: "")
    val origin = NSURL.URLWithString("https://${cookie.domain.trim().trimStart('.')}/") ?: return null
    return NSHTTPCookie.cookiesWithResponseHeaderFields(mapOf<Any?, Any>("Set-Cookie" to header), origin).firstOrNull() as? NSHTTPCookie
}

private fun webViewCookie(cookie: NSHTTPCookie) = WebViewCookie(
    name = cookie.name,
    value = cookie.value,
    domain = cookie.domain.trimStart('.'),
    path = cookie.path,
    expiresAtMillis = cookie.expiresDate?.let { (it.timeIntervalSince1970 * MILLIS).toLong() },
    secure = cookie.isSecure(),
    httpOnly = cookie.isHTTPOnly(),
)
