package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewBackend
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewLoadOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewSessionSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit

internal fun interface DesktopWebViewRunner {
    suspend fun run(command: HelperCommand, timeoutMillis: Long?): HelperResult
}

internal class ProcessDesktopWebViewRunner(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val commandLine: () -> List<String> = { helperProcessCommand() },
) : DesktopWebViewRunner {
    override suspend fun run(command: HelperCommand, timeoutMillis: Long?): HelperResult = withContext(ioDispatcher) {
        val process = ProcessBuilder(commandLine())
            .redirectErrorStream(false)
            .start()
        try {
            runInterruptible {
                process.outputStream.bufferedWriter().use { w ->
                    w.write(helperJson.encodeToString(HelperCommand.serializer(), command))
                    w.flush()
                }
                if (timeoutMillis != null) {
                    val done = process.waitFor(timeoutMillis + PROCESS_GRACE_MILLIS, TimeUnit.MILLISECONDS)
                    if (!done) {
                        process.destroyForcibly()
                        throw ExtensionRejected("WebView timed out after ${timeoutMillis}ms")
                    }
                } else {
                    process.waitFor()
                }
                val stdout = process.inputStream.bufferedReader().readText().trim()
                val stderr = process.errorStream.bufferedReader().readText().trim()
                if (stdout.isEmpty()) {
                    throw ExtensionRejected(stderr.ifEmpty { "WebView helper exited with code ${process.exitValue()}" })
                }
                helperJson.decodeFromString(HelperResult.serializer(), stdout)
            }
        } catch (e: CancellationException) {
            process.destroyForcibly()
            throw e
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    private companion object {
        const val PROCESS_GRACE_MILLIS = 3_000L
    }
}

/**
 * Multi-OS desktop [WebViewBackend] driving WebKitGTK (Linux), Edge WebView2 (Windows), and WKWebView (macOS)
 * inside a short-lived helper JVM process behind [WebViewProxy] (ADR 0158).
 */
internal class DesktopWebViewBackend(
    private val cacheDir: File,
    private val osProvider: () -> DesktopOs = DesktopOs::current,
    private val engineAvailable: (DesktopOs) -> Boolean = ::isNativeEngineAvailable,
    private val runner: DesktopWebViewRunner = ProcessDesktopWebViewRunner(),
) : WebViewBackend {
    override val available: Boolean
        get() = engineAvailable(osProvider())

    override suspend fun loadHeadless(
        policy: WebViewPolicy,
        proxy: WebViewProxy,
        request: WebViewRequest,
        cookies: List<WebViewCookie>,
        storageDir: File,
    ): WebViewLoadOutcome {
        if (!available) throw ExtensionRejected("No native WebView engine is available on this system")
        storageDir.mkdirs()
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
            headers = request.headers,
            waitForSelector = request.waitForSelector,
            script = request.script,
            intercept = request.intercept,
            timeoutMillis = request.timeoutMillis,
            cookies = cookies.filter(policy::isCookieAllowed),
            storageDir = storageDir.absolutePath,
        )
        val res = runner.run(command, request.timeoutMillis)
        if (!res.ok) throw ExtensionRejected(res.error ?: "WebView load failed")
        val finalUrl = res.url.takeIf { policy.isUrlAllowed(it) } ?: request.url
        val intercepted = res.intercepted.filter { policy.matchesIntercept(it.url, request.intercept) }
        val filteredCookies = helperCookies(res, finalUrl, policy)
        return WebViewLoadOutcome(
            result = WebViewResult(
                url = finalUrl,
                html = res.html,
                scriptResult = res.scriptResult,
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
        storageDir: File,
    ): WebViewSessionSnapshot {
        if (!available) throw ExtensionRejected("No native WebView engine is available on this system")
        storageDir.mkdirs()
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
            storageDir = storageDir.absolutePath,
        )
        val res = runner.run(command, timeoutMillis = null)
        if (!res.ok) throw ExtensionRejected(res.error ?: "WebView session failed")
        if (res.cancelled) return WebViewSessionSnapshot(cancelled = true)
        return WebViewSessionSnapshot(
            cookies = helperCookies(res, res.url.takeIf { policy.isUrlAllowed(it) } ?: url, policy),
            userAgent = res.userAgent,
            cancelled = false,
        )
    }

    override suspend fun clearStorage(extensionId: String, storageDir: File) {
        storageDir.deleteRecursively()
        // why: remove any legacy cache dir left under the top-level cacheDir/webview as well
        cacheDir.resolve("webview").takeIf { it.isDirectory && it.list().isNullOrEmpty() }?.delete()
    }
}

/** The engine's cookie jar when the driver read it, else the page's `document.cookie` under [pageUrl]'s host; only allowed domains. */
internal fun helperCookies(res: HelperResult, pageUrl: String, policy: WebViewPolicy): List<WebViewCookie> {
    val cookies = res.cookies.ifEmpty {
        val host = runCatching { URI(pageUrl).host }.getOrNull().orEmpty()
        parseCookieHeaderPairs(res.pageCookie, host)
    }
    return cookies.filter(policy::isCookieAllowed)
}

internal fun isNativeEngineAvailable(os: DesktopOs): Boolean = when (os) {
    DesktopOs.LINUX -> WebKitGtkDriver.isAvailable()
    DesktopOs.WINDOWS -> WebView2Driver.isAvailable()
    DesktopOs.MACOS -> WkWebViewDriver.isAvailable()
    DesktopOs.OTHER -> false
}
