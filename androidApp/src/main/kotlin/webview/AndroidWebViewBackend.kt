package io.gitlab.marcosfariasdev.tyba.webview

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.HttpAuthHandler
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_PENDING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewLoadOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPagePayload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.appendInterceptedRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.boundedInterceptedRequests
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.formatSetCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.mergeInterceptedRequests
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sanitizeWebViewRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sanitizedExtensionStorageName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewInitScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewPageReadyScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewScriptStateKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path
import java.io.ByteArrayInputStream
import java.net.URI
import java.util.Collections
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import kotlin.coroutines.resume

private const val SELECTOR_POLL_MILLIS = 150L
private const val SCRIPT_POLL_MILLIS = 50L
private const val HTTP_FORBIDDEN = 403

internal class InteractiveWebViewRequest(
    val id: String,
    val policy: WebViewPolicy,
    val proxy: WebViewProxy,
    val url: String,
    val title: String,
    val cookies: List<WebViewCookie>,
    val profileName: String?,
    val completion: CompletableDeferred<WebViewSessionSnapshot>,
)

internal object WebViewSessionRegistry {
    private val sessions = ConcurrentHashMap<String, InteractiveWebViewRequest>()

    fun put(req: InteractiveWebViewRequest): String {
        sessions[req.id] = req
        return req.id
    }

    fun get(id: String): InteractiveWebViewRequest? = sessions[id]

    fun remove(id: String): InteractiveWebViewRequest? = sessions.remove(id)
}

/**
 * Android WebView backend enforcing [WebViewPolicy] on every navigation/sub-resource and routing
 * all traffic through [WebViewProxy] via `androidx.webkit.ProxyController` (ADR 0003).
 */
class AndroidWebViewBackend(
    private val context: Context,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
) : WebViewBackend {
    // why: ProxyController is process-wide and pre-Multi-Profile CookieManager is global, so sessions serialize cleanly
    private val sessionMutex = Mutex()
    private val directExecutor = Executor { it.run() }

    override val available: Boolean
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)

    override suspend fun loadHeadless(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        request: WebViewRequest,
        cookies: List<WebViewCookie>,
        storageDir: Path,
    ): WebViewLoadOutcome = sessionMutex.withLock {
        if (!available) throw ExtensionRejected("Android WebView proxy override is not supported on this device")
        storageDir.toFile().mkdirs()
        val intercepted = Collections.synchronizedList(mutableListOf<InterceptedRequest>())
        val visitedHosts: MutableSet<String> = ConcurrentHashMap.newKeySet()
        runCatching { URI(request.url).host }.getOrNull()?.takeIf { it.isNotBlank() }?.let { visitedHosts += it }

        withContext(mainDispatcher) {
            var webView: WebView? = null
            val startHandlers = mutableListOf<ScriptHandler>()
            try {
                setProxyOverride(proxy)
                val created = WebView(context)
                webView = created
                val storage = attachProfileStorage(created, policy.extensionId)
                val cookieManager = storage.cookieManager
                if (storage.profile == null) {
                    clearFallbackStorage(cookieManager, storage.webStorage)
                } else {
                    clearCookiesOnly(cookieManager)
                }
                seedCookies(cookieManager, policy, cookies)
                configureSandboxedSettings(created.settings)
                val hookScript = if (request.intercept.isNotEmpty()) {
                    interceptHookScript(policy, request.intercept, request.captureResponseBody)
                } else {
                    null
                }
                val startScripts = listOfNotNull(hookScript, request.initScript?.takeIf { it.isNotBlank() }?.let(::webViewInitScript))
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    for (script in startScripts) startHandlers += WebViewCompat.addDocumentStartJavaScript(created, script, setOf("*"))
                }
                // why: a WebView without document-start scripts gets them as the page starts, which its own first scripts may beat
                val onPageStartedScript = startScripts.takeIf { startHandlers.isEmpty() && it.isNotEmpty() }?.joinToString(";\n")

                val pageFinished = CompletableDeferred<Unit>()
                created.webViewClient = createPolicyClient(
                    policy = policy,
                    proxy = proxy,
                    interceptPatterns = request.intercept,
                    intercepted = intercepted,
                    visitedHosts = visitedHosts,
                    onPageStartedScript = onPageStartedScript,
                    onPageFinishedCallback = { if (!pageFinished.isCompleted) pageFinished.complete(Unit) },
                    onRenderProcessGoneCallback = {
                        if (!pageFinished.isCompleted) {
                            pageFinished.completeExceptionally(ExtensionRejected("Android WebView render process exited"))
                        }
                    },
                )
                created.loadUrl(request.url, sanitizeWebViewRequestHeaders(request.headers))

                val timeout = request.timeoutMillis ?: 30_000L
                val selector = request.waitForSelector?.takeIf { it.isNotBlank() }
                var selectorMatched = selector == null
                val extractScript = pageExtractScript(request.script?.takeIf { it.isNotBlank() }, webViewScriptStateKey())
                var payload: WebViewPagePayload? = null
                val completed = withTimeoutOrNull(timeout) {
                    pageFinished.await()
                    if (selector != null) {
                        waitForSelector(created, selector)
                        selectorMatched = true
                    }
                    if (request.intercept.isNotEmpty() && intercepted.isEmpty()) {
                        waitForIntercept(created, intercepted)
                    }
                    payload = readPagePayload(created, extractScript)
                    true
                }
                if (!pageFinished.isCompleted || !selectorMatched || completed == null) {
                    throw ExtensionRejected("webview load timed out for ${request.url}")
                }
                val page = payload ?: WebViewPagePayload()
                val finalUrl = page.url.takeIf { policy.isUrlAllowed(it) }
                    ?: created.url?.takeIf { policy.isUrlAllowed(it) }
                    ?: request.url
                val userAgent = created.settings.userAgentString
                val updatedCookies = readCookies(cookieManager, policy, visitedHosts.toList(), cookies)
                val mergedIntercepted = mergeInterceptedRequests(intercepted.toList(), page.intercepted)
                WebViewLoadOutcome(
                    result = WebViewResult(
                        url = finalUrl,
                        html = page.html,
                        scriptResult = page.scriptResult,
                        intercepted = boundedInterceptedRequests(mergedIntercepted, policy, request.intercept, request.captureResponseBody),
                        userAgent = userAgent,
                    ),
                    cookies = updatedCookies,
                    userAgent = userAgent,
                )
            } finally {
                startHandlers.forEach { it.remove() }
                withContext(NonCancellable) {
                    webView?.stopLoading()
                    webView?.destroy()
                    clearProxyOverride()
                }
            }
        }
    }

    override suspend fun openInteractive(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        url: String,
        title: String,
        cookies: List<WebViewCookie>,
        storageDir: Path,
    ): WebViewSessionSnapshot = sessionMutex.withLock {
        if (!available) throw ExtensionRejected("Android WebView proxy override is not supported on this device")
        storageDir.toFile().mkdirs()
        val id = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<WebViewSessionSnapshot>()
        val profileName = if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            profileNameOf(policy.extensionId)
        } else {
            null
        }
        val req = InteractiveWebViewRequest(id, policy, proxy, url, title, cookies, profileName, deferred)
        WebViewSessionRegistry.put(req)
        try {
            withContext(mainDispatcher) {
                setProxyOverride(proxy)
                val intent = Intent(context, WebViewActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    putExtra(WebViewActivity.EXTRA_SESSION_ID, id)
                }
                context.startActivity(intent)
            }
            deferred.await()
        } finally {
            WebViewSessionRegistry.remove(id)
            withContext(NonCancellable + mainDispatcher) { clearProxyOverride() }
        }
    }

    override suspend fun clearStorage(extensionId: String, storageDir: Path) {
        sessionMutex.withLock {
            withContext(mainDispatcher) {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    runCatching { ProfileStore.getInstance().deleteProfile(profileNameOf(extensionId)) }
                } else {
                    clearFallbackStorage(CookieManager.getInstance(), WebStorage.getInstance())
                }
            }
            storageDir.toFile().deleteRecursively()
        }
    }

    private suspend fun setProxyOverride(proxy: WebViewProxy) {
        // why: lint's RequiresFeature check reads an enclosing if or an early return, not an early throw
        if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            val config = ProxyConfig.Builder()
                .addProxyRule("http://${proxy.hostPort()}")
                // why: ADR 0003, strip Chromium's implicit loopback/local bypass rules so all traffic flows through LoopbackProxy
                .removeImplicitRules()
                .build()
            suspendCancellableCoroutine { cont ->
                ProxyController.getInstance().setProxyOverride(config, directExecutor) {
                    if (cont.isActive) cont.resume(Unit)
                }
            }
            return
        }
        throw ExtensionRejected("Android WebView proxy override is not supported on this device")
    }

    private suspend fun clearProxyOverride() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
        suspendCancellableCoroutine { cont ->
            ProxyController.getInstance().clearProxyOverride(directExecutor) {
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }

    private suspend fun waitForSelector(webView: WebView, selector: String) {
        val checkScript = webViewPageReadyScript(selector)
        while (true) {
            val found = evalJs(webView, checkScript)
            if (found == "true") return
            delay(SELECTOR_POLL_MILLIS)
        }
    }

    private suspend fun waitForIntercept(webView: WebView, intercepted: List<InterceptedRequest>) {
        // why: a browser check asks for none of them, so waiting on would only time out without saying why
        val stuck = webViewPageReadyScript(selector = null)
        while (intercepted.isEmpty() && evalJs(webView, stuck) != "true") {
            delay(SELECTOR_POLL_MILLIS)
        }
    }

    private suspend fun evalJs(webView: WebView, script: String): String? = suspendCancellableCoroutine { cont ->
        webView.evaluateJavascript(script) { value ->
            if (cont.isActive) cont.resume(unquoteEvalResult(value))
        }
    }

    private suspend fun readPagePayload(webView: WebView, extractScript: String): WebViewPagePayload {
        while (true) {
            val raw = evalJs(webView, extractScript)
            if (raw == WEBVIEW_SCRIPT_PENDING) {
                delay(SCRIPT_POLL_MILLIS)
                continue
            }
            if (raw.isNullOrBlank()) return WebViewPagePayload()
            return parsePagePayload(raw) ?: WebViewPagePayload()
        }
    }
}

internal data class ProfileStorage(
    val profile: Profile?,
    val cookieManager: CookieManager,
    val webStorage: WebStorage,
)

internal fun profileNameOf(extensionId: String): String = "ext_${sanitizedExtensionStorageName(extensionId)}"

internal fun attachProfileStorage(webView: WebView, extensionId: String): ProfileStorage {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        return ProfileStorage(null, CookieManager.getInstance(), WebStorage.getInstance())
    }
    val name = profileNameOf(extensionId)
    val profile = ProfileStore.getInstance().getOrCreateProfile(name)
    WebViewCompat.setProfile(webView, name)
    return ProfileStorage(profile, profile.cookieManager, profile.webStorage)
}

@SuppressLint("SetJavaScriptEnabled")
internal fun configureSandboxedSettings(settings: WebSettings) {
    // why: ADR 0003, extensions use WebView specifically for JS-rendered pages and interactive login flows
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.javaScriptCanOpenWindowsAutomatically = false
    settings.setSupportMultipleWindows(false)
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
}

internal suspend fun clearCookiesOnly(cookieManager: CookieManager) {
    suspendCancellableCoroutine { cont ->
        cookieManager.removeAllCookies {
            cookieManager.flush()
            if (cont.isActive) cont.resume(Unit)
        }
    }
}

internal suspend fun clearFallbackStorage(cookieManager: CookieManager, webStorage: WebStorage) {
    webStorage.deleteAllData()
    clearCookiesOnly(cookieManager)
}

internal fun seedCookies(cookieManager: CookieManager, policy: WebViewPolicy, cookies: List<WebViewCookie>) {
    cookieManager.setAcceptCookie(true)
    for (c in cookies) {
        if (!policy.isCookieAllowed(c)) continue
        val domain = c.domain.trim().trimStart('.')
        val scheme = if (c.secure) "https" else "http"
        cookieManager.setCookie("$scheme://$domain", formatSetCookie(c))
    }
    cookieManager.flush()
}

internal fun readCookies(
    cookieManager: CookieManager,
    policy: WebViewPolicy,
    extraHosts: Collection<String> = emptyList(),
    seeded: List<WebViewCookie> = emptyList(),
): List<WebViewCookie> {
    cookieManager.flush()
    val byKey = LinkedHashMap<Triple<String, String, String>, WebViewCookie>()
    for (origin in allowedCookieOrigins(policy, extraHosts)) {
        val host = runCatching { URI(origin).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: continue
        val header = cookieManager.getCookie(origin)
        for (c in parseCookieHeader(header, host)) {
            // why: getCookie gives only name=value, so a cookie we seeded keeps its domain, path, expiry and flags; the match is by name
            // and host only, so same-named seeded cookies on other paths fold into the first, which a jar of a few cookies per site tolerates
            val known = seeded.firstOrNull { s ->
                val d = s.domain.trim().lowercase().trimStart('.')
                s.name == c.name && (host.lowercase() == d || host.lowercase().endsWith(".$d"))
            }
            val merged = known?.copy(value = c.value) ?: c
            if (policy.isCookieAllowed(merged)) {
                byKey[Triple(merged.name, merged.domain, merged.path)] = merged
            }
        }
    }
    return byKey.values.toList()
}

internal fun createPolicyClient(
    policy: WebViewPolicy,
    proxy: WebViewProxy,
    interceptPatterns: List<String> = emptyList(),
    intercepted: MutableList<InterceptedRequest>? = null,
    visitedHosts: MutableSet<String>? = null,
    onPageStartedScript: String? = null,
    onBlockedNavigation: ((String) -> Unit)? = null,
    onPageFinishedCallback: ((String?) -> Unit)? = null,
    onRenderProcessGoneCallback: (() -> Unit)? = null,
): WebViewClient = object : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val target = request.url.toString()
        if (!policy.isUrlAllowed(target)) {
            onBlockedNavigation?.invoke(target)
            return true
        }
        runCatching { URI(target).host }.getOrNull()?.takeIf { it.isNotBlank() }?.let { visitedHosts?.add(it) }
        return false
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        if (onPageStartedScript != null) view?.evaluateJavascript(onPageStartedScript, null)
    }

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val target = request.url.toString()
        if (policy.isBlankUrl(target)) return null
        if (!policy.isUrlAllowed(target)) {
            return WebResourceResponse("text/plain", "utf-8", HTTP_FORBIDDEN, "Forbidden", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        }
        runCatching { URI(target).host }.getOrNull()?.takeIf { it.isNotBlank() }?.let { visitedHosts?.add(it) }
        if (intercepted != null) {
            appendInterceptedRequest(intercepted, policy, interceptPatterns, target, request.method) {
                request.requestHeaders.orEmpty()
            }
        }
        return null
    }

    override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String?, realm: String?) {
        // why: only authenticate to our own loopback proxy, never auto-fill credentials for external sites
        if (isLoopbackProxyChallenge(host, realm)) {
            handler.proceed(proxy.user, proxy.password)
        } else {
            handler.cancel()
        }
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
        handler.cancel()
    }

    override fun onPageFinished(view: WebView, url: String?) {
        onPageFinishedCallback?.invoke(url)
    }

    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        onRenderProcessGoneCallback?.invoke()
        return true
    }
}
