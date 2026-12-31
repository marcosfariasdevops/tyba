package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import okio.FileSystem
import okio.Path

/** Recorded headless call seen by [FakeWebViewBackend]. */
public data class FakeHeadlessCall(
    val policy: WebViewPolicy,
    val proxyPort: Int,
    val proxyAddress: String,
    val request: WebViewRequest,
    val cookies: List<WebViewCookie>,
    val storageDir: Path,
)

/** Recorded interactive call seen by [FakeWebViewBackend]. */
public data class FakeInteractiveCall(
    val policy: WebViewPolicy,
    val proxyPort: Int,
    val proxyAddress: String,
    val url: String,
    val title: String,
    val cookies: List<WebViewCookie>,
    val storageDir: Path,
)

/** In-memory fake [WebViewBackend] for `:core:sharedLogic`, `:app:sharedUI`, and `:harness` tests. */
public class FakeWebViewBackend(
    override var available: Boolean = true,
    public var onLoadHeadless: suspend (policy: WebViewPolicy, proxy: WebViewProxy, request: WebViewRequest, cookies: List<WebViewCookie>, storageDir: Path) -> WebViewLoadOutcome =
        { _, _, req, cookies, _ ->
            WebViewLoadOutcome(
                result = WebViewResult(url = req.url, html = "<html><body>ok</body></html>", userAgent = "FakeWebView/1.0"),
                cookies = cookies,
                userAgent = "FakeWebView/1.0",
            )
        },
    public var onOpenInteractive: suspend (policy: WebViewPolicy, proxy: WebViewProxy, url: String, title: String, cookies: List<WebViewCookie>, storageDir: Path) -> WebViewSessionSnapshot =
        { _, _, _, _, cookies, _ ->
            WebViewSessionSnapshot(cookies = cookies, userAgent = "FakeWebView/1.0", cancelled = false)
        },
) : WebViewBackend {
    public val headlessCalls: MutableList<FakeHeadlessCall> = mutableListOf()
    public val interactiveCalls: MutableList<FakeInteractiveCall> = mutableListOf()
    public val clearedIds: MutableList<String> = mutableListOf()

    override suspend fun loadHeadless(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        request: WebViewRequest,
        cookies: List<WebViewCookie>,
        storageDir: Path,
    ): WebViewLoadOutcome {
        headlessCalls += FakeHeadlessCall(policy, proxy.port, proxy.address(), request, cookies, storageDir)
        return onLoadHeadless(policy, proxy, request, cookies, storageDir)
    }

    override suspend fun openInteractive(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        url: String,
        title: String,
        cookies: List<WebViewCookie>,
        storageDir: Path,
    ): WebViewSessionSnapshot {
        interactiveCalls += FakeInteractiveCall(policy, proxy.port, proxy.address(), url, title, cookies, storageDir)
        return onOpenInteractive(policy, proxy, url, title, cookies, storageDir)
    }

    override suspend fun clearStorage(extensionId: String, storageDir: Path) {
        clearedIds += extensionId
        FileSystem.SYSTEM.deleteRecursively(storageDir)
    }
}
