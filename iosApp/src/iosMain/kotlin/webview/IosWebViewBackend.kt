package io.gitlab.marcosfariasdev.tyba.ios.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.ios.keyWindow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewLoadOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPagePayload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.boundedInterceptedRequests
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sanitizeWebViewRequestHeaders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewInitScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewInterceptHookScript
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.Path
import platform.CoreGraphics.CGRectMake
import platform.UIKit.accessibilityElementsHidden

private const val LOAD_MILLIS = 30_000L

// why: a page stuck in a script never answers
private const val READ_MILLIS = 5_000L
private const val WIDTH = 1024.0
private const val HEIGHT = 720.0

/** iOS's web view for extensions, WKWebView (ADR 0003). The app keeps the cookies itself, so a session leaves nothing in the folder it is given. */
internal class IosWebViewBackend(
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : WebViewBackend {
    override suspend fun loadHeadless(policy: WebViewPolicy, proxy: WebViewProxy, request: WebViewRequest, cookies: List<WebViewCookie>, storageDir: Path): WebViewLoadOutcome = withContext(mainDispatcher) {
        val hook = if (request.intercept.isEmpty()) null else webViewInterceptHookScript(policy.domains, policy.exactHosts, request.intercept, request.captureResponseBody)
        val initScript = request.initScript?.takeIf { it.isNotBlank() }?.let(::webViewInitScript)
        val page = WebPage.open(policy, proxy, cookies, listOfNotNull(hook, initScript), defaultDispatcher)
        try {
            page.hideUnderTheApp()
            page.start(request.url, sanitizeWebViewRequestHeaders(request.headers))
            val payload = withTimeoutOrNull(request.timeoutMillis ?: LOAD_MILLIS) { page.settle(request) } ?: throw ExtensionRejected("webview load timed out for ${request.url}")
            val seen = withContext(defaultDispatcher) { boundedInterceptedRequests(payload.intercepted, policy, request.intercept, request.captureResponseBody) }
            WebViewLoadOutcome(
                WebViewResult(
                    url = page.address(payload) ?: request.url,
                    html = payload.html,
                    scriptResult = payload.scriptResult,
                    scriptError = payload.scriptError,
                    intercepted = seen,
                    userAgent = payload.userAgent,
                ),
                cookies = page.cookies(),
                userAgent = payload.userAgent,
            )
        } finally {
            page.close()
        }
    }

    override suspend fun openInteractive(policy: WebViewPolicy, proxy: WebViewProxy, url: String, title: String, cookies: List<WebViewCookie>, storageDir: Path): WebViewSessionSnapshot = withContext(mainDispatcher) {
        val page = WebPage.open(policy, proxy, cookies, defaultDispatcher = defaultDispatcher)
        try {
            page.start(url)
            val done = BrowserScreen(page, title).show()
            if (done) WebViewSessionSnapshot(page.cookies(), withTimeoutOrNull(READ_MILLIS) { page.read().userAgent }) else WebViewSessionSnapshot(cancelled = true)
        } finally {
            page.close()
        }
    }

    override suspend fun clearStorage(extensionId: String, storageDir: Path): Unit = systemFileSystem().deleteRecursively(storageDir)
}

private suspend fun WebPage.settle(request: WebViewRequest): WebViewPagePayload {
    loaded()
    request.waitForSelector?.takeIf { it.isNotBlank() }?.let { waitFor(it) }
    return read(request.script)
}

/** Puts the page in the window behind everything: WebKit slows down one that is in no window. */
@OptIn(ExperimentalForeignApi::class)
private fun WebPage.hideUnderTheApp() {
    view.setFrame(CGRectMake(0.0, 0.0, WIDTH, HEIGHT))
    view.userInteractionEnabled = false
    view.accessibilityElementsHidden = true
    keyWindow()?.insertSubview(view, atIndex = 0)
}
