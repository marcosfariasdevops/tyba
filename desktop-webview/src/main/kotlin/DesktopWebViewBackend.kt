package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewLoadOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.boundedInterceptedRequests
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sanitizeWebViewRequestHeaders
import okio.Path
import java.io.File
import java.net.URI

/**
 * Multi-OS desktop [WebViewBackend] driving WebKitGTK (Linux), Edge WebView2 (Windows), and WKWebView (macOS)
 * inside a reusable helper JVM per extension behind [WebViewProxy] (ADR 0003).
 */
class DesktopWebViewBackend internal constructor(
    private val cacheDir: File,
    private val osProvider: () -> DesktopOs,
    private val engineAvailable: (DesktopOs) -> Boolean,
    private val runner: DesktopWebViewRunner,
) : WebViewBackend {
    constructor(cacheDir: File) : this(cacheDir, DesktopOs::current, ::isNativeEngineAvailable, ProcessDesktopWebViewRunner())

    override val available: Boolean
        get() = engineAvailable(osProvider())

    override suspend fun loadHeadless(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        request: WebViewRequest,
        cookies: List<WebViewCookie>,
        storageDir: Path,
    ): WebViewLoadOutcome {
        if (!available) throw ExtensionRejected("No native WebView engine is available on this system")
        val command = HelperCommand(
            mode = "headless",
            extensionId = policy.extensionId,
            url = request.url,
            title = policy.extensionId,
            proxyHost = "127.0.0.1",
            proxyPort = proxy.port,
            proxyUser = proxy.user,
            proxyPassword = proxy.password,
            domains = policy.domains,
            exactHosts = policy.exactHosts,
            headers = sanitizeWebViewRequestHeaders(request.headers),
            waitForSelector = request.waitForSelector,
            script = request.script,
            intercept = request.intercept,
            captureResponseBody = request.captureResponseBody,
            initScript = request.initScript,
            timeoutMillis = request.timeoutMillis,
            cookies = cookies.filter(policy::isCookieAllowed),
            storageDir = storageDir.toFile().absolutePath,
        )
        val res = runner.run(command, request.timeoutMillis)
        if (!res.ok) throw ExtensionRejected(res.error ?: "WebView load failed")
        val finalUrl = res.url.takeIf { policy.isUrlAllowed(it) } ?: request.url
        val intercepted = boundedInterceptedRequests(res.intercepted, policy, request.intercept, request.captureResponseBody)
        val filteredCookies = helperCookies(res, finalUrl, policy, command.cookies)
        return WebViewLoadOutcome(
            result = WebViewResult(
                url = finalUrl,
                html = res.html,
                scriptResult = res.scriptResult,
                scriptError = res.scriptError,
                intercepted = intercepted,
                userAgent = res.userAgent,
            ),
            cookies = filteredCookies,
            userAgent = res.userAgent,
        )
    }

    override suspend fun openInteractive(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        url: String,
        title: String,
        cookies: List<WebViewCookie>,
        storageDir: Path,
    ): WebViewSessionSnapshot {
        if (!available) throw ExtensionRejected("No native WebView engine is available on this system")
        val command = HelperCommand(
            mode = "interactive",
            extensionId = policy.extensionId,
            url = url,
            title = title,
            proxyHost = "127.0.0.1",
            proxyPort = proxy.port,
            proxyUser = proxy.user,
            proxyPassword = proxy.password,
            domains = policy.domains,
            exactHosts = policy.exactHosts,
            cookies = cookies.filter(policy::isCookieAllowed),
            storageDir = storageDir.toFile().absolutePath,
        )
        val res = runner.run(command, timeoutMillis = null)
        if (!res.ok) throw ExtensionRejected(res.error ?: "WebView session failed")
        if (res.cancelled) return WebViewSessionSnapshot(cancelled = true)
        return WebViewSessionSnapshot(
            cookies = helperCookies(res, res.url.takeIf { policy.isUrlAllowed(it) } ?: url, policy, command.cookies),
            userAgent = res.userAgent,
            cancelled = false,
        )
    }

    override suspend fun clearStorage(extensionId: String, storageDir: Path): Unit = runner.clear(extensionId) {
        storageDir.toFile().deleteRecursively()
        // why: remove any legacy cache dir left under the top-level cacheDir/webview as well
        cacheDir.resolve("webview").takeIf { it.isDirectory && it.list().isNullOrEmpty() }?.delete()
    }
}

/**
 * The engine's cookie jar when the driver read it. Otherwise [seeded] updated with the page's `document.cookie` under
 * [pageUrl]'s host: that view has no HttpOnly cookies, so replacing the jar with it would sign the user out.
 */
internal fun helperCookies(res: HelperResult, pageUrl: String, policy: WebViewPolicy, seeded: List<WebViewCookie>): List<WebViewCookie> {
    val cookies = if (res.cookieJarRead) {
        res.cookies
    } else {
        val host = runCatching { URI(pageUrl).host }.getOrNull().orEmpty().lowercase()
        val page = parseCookieHeaderPairs(res.pageCookie, host)
        seeded.filterNot { old ->
            val domain = old.domain.trim().lowercase().trimStart('.')
            page.any { it.name == old.name } && (host == domain || host.endsWith(".$domain"))
        } + page
    }
    return cookies.filter(policy::isCookieAllowed)
}

internal fun isNativeEngineAvailable(os: DesktopOs): Boolean = when (os) {
    DesktopOs.LINUX -> WebKitGtkDriver.isAvailable()
    DesktopOs.WINDOWS -> WebView2Driver.isAvailable()
    DesktopOs.MACOS -> WkWebViewDriver.isAvailable()
    DesktopOs.OTHER -> false
}
