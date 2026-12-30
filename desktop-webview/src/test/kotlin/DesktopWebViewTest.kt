package io.gitlab.marcosfariasdev.tyba.desktop.webview

import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPT_BODY_CHARS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_PENDING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.OkHttpNetworkEngine
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.SocketLoopbackProxies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okio.Path.Companion.toOkioPath
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class DesktopWebViewTest {
    private val proxies = AppNetwork(OkHttpNetworkEngine).let { WebViewProxies(it, SocketLoopbackProxies(it)) }

    @Test fun detectDesktopOsHandlesLinuxWindowsMacAndOther() {
        assertEquals(DesktopOs.LINUX, detectDesktopOs("Linux"))
        assertEquals(DesktopOs.WINDOWS, detectDesktopOs("Windows 11"))
        assertEquals(DesktopOs.MACOS, detectDesktopOs("Mac OS X"))
        assertEquals(DesktopOs.MACOS, detectDesktopOs("Darwin"))
        assertEquals(DesktopOs.OTHER, detectDesktopOs("FreeBSD"))
    }

    @Test fun windowsWorkerCacheNameTracksExtensionAndScriptVersion() {
        val initial = webView2WorkerCacheName("ext.one", "script v1")
        assertEquals(initial, webView2WorkerCacheName("ext.one", "script v1"))
        assertNotEquals(initial, webView2WorkerCacheName("ext.one", "script v2"))
        assertNotEquals(initial, webView2WorkerCacheName("ext.two", "script v1"))
        assertTrue(initial.startsWith("TybaWebView2-"))
        assertFalse("ext.one" in initial)
    }

    @Test fun protocolRoundTripAndScriptHelpers() {
        val cmd = HelperCommand(
            mode = "headless",
            extensionId = "ext.one",
            url = "https://example.org/watch",
            title = "Ext",
            proxyHost = "127.0.0.1",
            proxyPort = 8080,
            proxyUser = "tyba",
            proxyPassword = "secret",
            domains = listOf("example.org"),
            exactHosts = listOf("nas"),
            headers = mapOf("Accept" to "text/html"),
            waitForSelector = "#player",
            script = "document.title",
            intercept = listOf(".m3u8"),
            captureResponseBody = true,
            timeoutMillis = 5_000L,
            cookies = listOf(WebViewCookie("sid", "123", "example.org")),
            storageDir = "/tmp/wv",
        )
        val encoded = helperJson.encodeToString(HelperCommand.serializer(), cmd)
        val decoded = helperJson.decodeFromString(HelperCommand.serializer(), encoded)
        assertEquals(cmd, decoded)
        assertTrue(decoded.captureResponseBody)
        val policy = decoded.toPolicy()
        assertTrue(policy.isUrlAllowed("https://sub.example.org/a"))
        assertTrue(policy.isHostAllowed("nas"))
        assertFalse(policy.isUrlAllowed("https://evil.org/"))

        assertTrue("navigator.userAgent" in extractPageScript("document.title"))
        assertTrue("document.title" in extractPageScript("document.title"))
        assertTrue("async () =>" in extractPageScript("Promise.resolve(1)"))
        assertTrue("navigator.userAgent" in extractPageScript(null))
        assertTrue("__tybaTakeIntercepted" in extractPageScript(null))
        assertTrue("document.cookie" in extractPageScript(null))
        assertTrue("delete globalThis" in extractPageScript("Promise.resolve(1)"))
        assertTrue(WEBVIEW_SCRIPT_PENDING in extractPageScript("Promise.resolve(1)"))
        assertTrue("__tybaHooked" in interceptHookScript())
        val configured = interceptHookScript(
            domains = listOf("example.org"),
            exactHosts = listOf("nas"),
            patterns = listOf(".m3u8"),
            captureResponseBody = true,
        )
        assertTrue("example.org" in configured && "nas" in configured && ".m3u8" in configured)
        assertTrue("captureBodies = true" in configured && "XMLHttpRequest" in configured && "response.clone" in configured)
        assertTrue("-Dtyba.webview2=C:\\Tyba\\WebView2Loader.dll" in helperProcessCommand("/bin/java", "app.jar", "C:\\Tyba\\WebView2Loader.dll"))
        assertTrue(helperProcessCommand("/bin/java", "app.jar", null).none { "tyba.webview2" in it })
        assertTrue(helperProcessCommand("/bin/java", "app.jar").contains("io.gitlab.marcosfariasdev.tyba.desktop.webview.DesktopWebViewHelperKt"))
        assertEquals(
            listOf(WebViewCookie("a", "1", "example.org"), WebViewCookie("b", "2=3", "example.org")),
            parseCookieHeaderPairs("a=1; b=2=3; bad", "Example.org"),
        )
        assertEquals(emptyList(), parseCookieHeaderPairs(null, "example.org"))
        assertEquals(emptyList(), parseCookieHeaderPairs("a=1", ""))
    }

    @Test fun helperDoesNotTakeTheJvmOptionsOfTheAppLauncher() {
        val environment = mutableMapOf("JAVA_TOOL_OPTIONS" to "-XX:AOTMode=record -XX:AOTConfiguration=/cache/conf", "HOME" to "/home/me")
        dropLauncherOptions(environment)
        assertEquals(mapOf("HOME" to "/home/me"), environment.toMap())
    }

    @Test fun wkWebViewAvailabilityRequiresMacOS14OrLater() {
        assertFalse(WkWebViewDriver.isMacOS14OrLater("13.6.9"))
        assertFalse(WkWebViewDriver.isMacOS14OrLater("10.15"))
        assertFalse(WkWebViewDriver.isMacOS14OrLater("14.x"))
        assertFalse(WkWebViewDriver.isMacOS14OrLater(""))
        assertFalse(WkWebViewDriver.isMacOS14OrLater("Darwin"))
        assertTrue(WkWebViewDriver.isMacOS14OrLater("14.0"))
        assertTrue(WkWebViewDriver.isMacOS14OrLater("14.6.1"))
        assertTrue(WkWebViewDriver.isMacOS14OrLater("15.1"))
    }

    @Test fun executeHelperCommandHandlesSuccessAndBadJsonOrUnsupportedOs() {
        val cmd = HelperCommand("headless", "ext", "https://example.org", "Ext", "127.0.0.1", 1234, "tyba", "pw", storageDir = "/tmp")
        val json = helperJson.encodeToString(HelperCommand.serializer(), cmd)
        val ok = executeHelperCommand(json, DesktopOs.LINUX) { os, c ->
            assertEquals(DesktopOs.LINUX, os)
            HelperResult(ok = true, url = c.url, html = "<html/>")
        }
        assertTrue(ok.ok)
        assertEquals("<html/>", ok.html)

        val badJson = executeHelperCommand("{not json", DesktopOs.LINUX)
        assertFalse(badJson.ok)
        assertTrue(!badJson.error.isNullOrBlank())

        val unsupported = executeHelperCommand(json, DesktopOs.OTHER)
        assertFalse(unsupported.ok)
        assertTrue("Unsupported" in unsupported.error.orEmpty())
    }

    @Test fun driverHelpersBuildFailClosedProxyConfigsAndValidateLoopbackAuth() {
        val cmd = HelperCommand("headless", "ext.id", "https://example.org", "Ext", "127.0.0.1", 9999, "tyba", "proxy-secret", storageDir = "/tmp")
        assertEquals("http://tyba:proxy-secret@127.0.0.1:9999", WebKitGtkDriver.webKitProxyUri(cmd))
        assertEquals(listOf("webkitgtk-6.0", "webkit2gtk-4.1"), WebKitGtkDriver.webKitLibraryCandidates().map { it.webkit })

        val windowsArgs = "--proxy-server=http://127.0.0.1:9999 --proxy-bypass-list=<-loopback> " +
            "--force-webrtc-ip-handling-policy=disable_non_proxied_udp --webrtc-ip-handling-policy=disable_non_proxied_udp"
        assertEquals(windowsArgs, WebView2Driver.webView2BrowserArgs("127.0.0.1", 9999))
        assertTrue(WebView2Driver.isWindowsLoopbackAuth("http://127.0.0.1:9999", "127.0.0.1", 9999))
        assertFalse(WebView2Driver.isWindowsLoopbackAuth("https://example.org:9999", "127.0.0.1", 9999))
        assertFalse(WebView2Driver.isWindowsLoopbackAuth(null, "127.0.0.1", 9999))
        val winScript = WebView2Driver.buildWebView2Script()
        val windowsCommand = cmd.copy(
            domains = listOf("example.org"),
            headers = mapOf("X-Test" to "1"),
            waitForSelector = "#ready",
            script = "1+1",
            initScript = "window.__init = 1",
            intercept = listOf(".m3u8"),
            captureResponseBody = true,
        )
        val winData = WebView2Driver.requestData(windowsCommand, "C:\\Tyba\\WebView2Loader.dll")
        assertTrue("CreateCoreWebView2EnvironmentWithOptions" in winScript)
        assertTrue("new Options(arguments)" in winScript, "the proxy goes in the environment's options")
        assertFalse("env:WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS =" in winScript)
        assertTrue("[Console]::ReadLine()" in winScript)
        assertTrue("-OutputAssembly" in winScript)
        assertTrue("Add-Type -Path \$assembly" in winScript)
        assertTrue("Test-Path -LiteralPath \$assembly" in winScript)
        assertFalse("Add-Type -LiteralPath" in winScript)
        assertTrue("NavigateWithWebResourceRequest" in winScript)
        assertTrue("CreateWebResourceRequest" in winScript)
        assertTrue("'headers'" in winScript)
        assertTrue("BasicAuthenticationRequested" in winScript)
        assertTrue("__tybaScriptPending" in winScript)
        assertFalse("?? 'WebView2" in winScript)
        for (requestValue in listOf("proxy-secret", "X-Test", "#ready", "1+1", "example.org", ".m3u8")) {
            assertFalse(requestValue in winScript, requestValue)
        }
        assertEquals(windowsCommand, winData.command)
        assertEquals("C:\\Tyba\\WebView2Loader.dll", winData.loader)
        assertEquals(windowsArgs, winData.browserArgs)
        assertTrue("#ready" in winData.pollScript)
        assertTrue("1+1" in winData.extractScript)
        assertTrue("window.__init = 1" in winData.initScript)
        val macInit = cmd.copy(initScript = "window.__init = 1")
        assertTrue("window.__init = 1" in WkWebViewDriver.buildWkWebViewScript(macInit))
        assertFalse("window.__init = 1" in WkWebViewDriver.buildWkWebViewScript(macInit.copy(mode = "interactive")))
        assertTrue("XMLHttpRequest" in winData.hookScript && "setRequestHeader" in winData.hookScript && "response.clone" in winData.hookScript)
        assertTrue("captureBodies = true" in winData.hookScript && "example.org" in winData.hookScript && ".m3u8" in winData.hookScript)

        assertEquals(WkWebViewDriver.macDataStoreUuid("ext.id"), WkWebViewDriver.macDataStoreUuid("ext.id"))
        assertEquals("127.0.0.1:9999", WkWebViewDriver.macProxyEndpoint(cmd))
        val macScript = WkWebViewDriver.buildWkWebViewScript(
            cmd.copy(
                mode = "interactive",
                domains = listOf("example.org"),
                headers = mapOf("X-Test" to "1"),
                waitForSelector = "#ready",
                intercept = listOf(".m3u8"),
                captureResponseBody = true,
            ),
        )
        assertTrue("nw_proxy_config_create_http_connect" in macScript)
        assertTrue("WKWebsiteDataStore" in macScript)
        assertTrue("ObjC.bindFunction('nw_proxy_config_create_http_connect'" in macScript)
        assertFalse(Regex("(decisionHandler|completionHandler):'").containsMatchIn(macScript), "JXA refuses a delegate method that takes a block")
        assertTrue("addContentRuleList" in macScript && "ignore-previous-rules" in macScript)
        assertEquals(listOf("/usr/bin/sandbox-exec", "-p", "(version 1)(allow default)(deny lsopen)", "/usr/bin/osascript"), WkWebViewDriver.hostCommand().take(4))
        assertTrue("PeerConnectionEnabled" in macScript && "AVFoundationEnabled" in macScript)
        assertTrue("allHTTPHeaderFields" in macScript)
        assertTrue("cmd.headers" in macScript)
        assertTrue("__tybaScriptPending" in macScript)
        assertTrue("XMLHttpRequest" in macScript && "setRequestHeader" in macScript && "response.clone" in macScript)
        assertTrue("captureBodies = true" in macScript && "example.org" in macScript && ".m3u8" in macScript)
        assertFalse("proxy-secret" in macScript)
        assertFalse("X-Test" in macScript)
        assertFalse(WebView2Driver.isAvailable() && DesktopOs.current() == DesktopOs.LINUX)
        assertFalse(WkWebViewDriver.isAvailable() && DesktopOs.current() == DesktopOs.LINUX)
    }

    @Test fun processRunnerExchangesJsonLinesAndKeepsStderrForTheDiagnostics() = runTest(timeout = 10.seconds) {
        val cmd = helperLoad()
        val okRunner = ProcessDesktopWebViewRunner(
            commandLine = { listOf("sh", "-c", "IFS= read -r line || exit 1; printf '%s\\n' '{\"ok\":true,\"url\":\"https://example.org\",\"html\":\"<b>ok</b>\"}'") },
        )
        val ok = okRunner.run(cmd, 5_000L)
        assertTrue(ok.ok)
        assertEquals("<b>ok</b>", ok.html)

        val noted = mutableListOf<String>()
        val errRunner = ProcessDesktopWebViewRunner(
            commandLine = { listOf("sh", "-c", "IFS= read -r line || exit 1; head -c 300000 /dev/zero | tr '\\0' x >&2; printf '\\nboom at https://example.org/a?k=1 pw\\n' >&2; exit 2") },
            onFailure = noted::add,
        )
        val err = assertFailsWith<ExtensionRejected> { errRunner.run(cmd, 5_000L) }
        assertEquals("WebView helper exited before replying", err.message)
        val note = noted.single()
        assertEquals("WebView helper exited before replying: boom at <address> <login>", note)

        val failedRunner = ProcessDesktopWebViewRunner(
            commandLine = { listOf("sh", "-c", "IFS= read -r line || exit 1; printf '%s\\n' '{\"ok\":false,\"error\":\"no page\",\"detail\":\"engine said\"}'") },
            onFailure = noted::add,
        )
        assertFalse(failedRunner.run(cmd, 5_000L).ok)
        assertEquals("no page: engine said", noted.last())

        // A page larger than the pipe buffer still comes back instead of stalling the helper
        val bigRunner = ProcessDesktopWebViewRunner(
            commandLine = {
                listOf(
                    "sh",
                    "-c",
                    """
                    IFS= read -r line || exit 1
                    printf '{"ok":true,"html":"'
                    head -c 300000 /dev/zero | tr '\0' a
                    printf '"}\n'
                    """.trimIndent(),
                )
            },
        )
        assertEquals(300_000, bigRunner.run(cmd, 5_000L).html.length)
    }

    // The reply pipe ends before the process does, so the error output is not all there yet
    @Test fun processRunnerKeepsStderrWrittenAfterTheHelperClosedItsReplyPipe() = runTest(timeout = 10.seconds) {
        val noted = mutableListOf<String>()
        val runner = ProcessDesktopWebViewRunner(
            commandLine = { listOf("sh", "-c", "IFS= read -r line || exit 1; exec >&-; sleep 0.2; printf 'boom\\n' >&2; exit 2") },
            onFailure = noted::add,
        )
        assertFailsWith<ExtensionRejected> { runner.run(helperLoad(), 5_000L) }
        assertEquals("WebView helper exited before replying: boom", noted.single())
    }

    @Test fun webViewFailureTakesPrivatePartsOutBeforeItCuts() {
        val cmd = helperLoad().copy(proxyPassword = "proxy-secret")
        val home = "C:\\Users\\Ana Lima"
        assertEquals(
            "no page: <home>\\AppData\\W.ps1 | <home>/x <home>/y <home>\\z <login>",
            webViewFailure(cmd, "no page", "c:\\users\\ana lima\\AppData\\W.ps1\r\n/Users/ana/x /home/ana/y C:\\Users\\ANALIM~1\\z proxy-secret\n", home),
        )
        for (secret in listOf("proxy-secret", "https://example.org/a?k=1", home)) {
            for (kept in 1_970..2_000) {
                val note = webViewFailure(cmd, null, secret + " " + "x".repeat(kept), home)
                assertTrue(note.length <= 2_000, "${note.length}")
                assertTrue(listOf("secret", "example", "k=1", "Ana", "Lima").none { it in note }, note.take(60))
            }
        }
    }

    @Test fun processRunnerReusesWorkerWithFreshRequestFields() = withHelperWorker { runner ->
        val first = helperLoad().copy(
            headers = mapOf("X-Request" to "first"),
            cookies = listOf(WebViewCookie("sid", "first", "example.org")),
            script = "document.title\n",
        )
        val second = first.copy(
            url = "https://example.org/next",
            proxyPort = 8081,
            proxyUser = "next-user",
            proxyPassword = "next-password",
            headers = mapOf("X-Request" to "second"),
            cookies = emptyList(),
            script = null,
        )

        val worker = runner.echo(first)
        assertEquals(worker, runner.echo(second))
    }

    @Test fun processRunnerIsolatesConcurrentExtensions() = withHelperWorker { runner ->
        // Each worker waits for the other request to arrive before replying.
        val left = helperLoad().copy(url = "https://example.org/overlap-left")
        val right = helperLoad("ext.two").copy(url = "https://example.org/overlap-right", proxyPassword = "right-password")
        coroutineScope {
            val leftLoad = async { runner.echo(left) }
            val rightLoad = async { runner.echo(right) }
            val leftWorker = leftLoad.await()
            val rightWorker = rightLoad.await()
            assertNotEquals(leftWorker, rightWorker)
            assertEquals(leftWorker, runner.echo(helperLoad()))
            assertEquals(rightWorker, runner.echo(helperLoad("ext.two")))
        }
    }

    @Test fun processRunnerRestartsAfterWorkerCrash() = withHelperWorker { runner ->
        val command = helperLoad()
        val worker = runner.echo(command)
        assertFailsWith<ExtensionRejected> {
            runner.run(command.copy(url = "https://example.org/crash-worker"), 5_000L)
        }
        awaitWorkerExit(worker)
        assertNotEquals(worker, runner.echo(command))
    }

    @Test fun processRunnerStopsIdleWorkerAndRestartsOnDemand() = withHelperWorker(idleMillis = 1_000L) { runner ->
        val command = helperLoad()
        val worker = runner.echo(command)
        awaitWorkerExit(worker)
        assertNotEquals(worker, runner.echo(command))
    }

    @Test fun processRunnerClearStopsOnlyTheRequestedExtension() = withHelperWorker { runner ->
        val first = helperLoad()
        val second = helperLoad("ext.two")
        val firstWorker = runner.echo(first)
        val secondWorker = runner.echo(second)

        runner.clear(first.extensionId)

        awaitWorkerExit(firstWorker)
        assertEquals(secondWorker, runner.echo(second))
        assertNotEquals(firstWorker, runner.echo(first))
    }

    @Test fun processRunnerEvictsInvalidFramesAndUnsuccessfulResults() = withHelperWorker { runner ->
        val command = helperLoad()
        val initial = runner.echo(command)
        assertFailsWith<ExtensionRejected> {
            runner.run(command.copy(url = "https://example.org/invalid-frame"), 5_000L)
        }
        awaitWorkerExit(initial)
        val replacement = runner.echo(command)
        assertNotEquals(initial, replacement)
        assertFalse(runner.run(command.copy(url = "https://example.org/failed-result"), 5_000L).ok)
        awaitWorkerExit(replacement)
        assertNotEquals(replacement, runner.echo(command))
    }

    @Test fun processRunnerTimeoutUnblocksWhileWorkerKeepsItsPipesOpen() = withHelperWorker { runner ->
        val command = helperLoad()
        val initial = runner.echo(command)
        val error = assertFailsWith<ExtensionRejected> {
            runner.run(command.copy(url = "https://example.org/stall-worker"), 50L)
        }
        assertEquals("WebView timed out after 50ms", error.message)
        awaitWorkerExit(initial)
        assertNotEquals(initial, runner.echo(command))
    }

    @Test fun processRunnerTimeoutKillsStalledWorkerChildren() = withHelperWorker { runner, stateDir ->
        val command = helperLoad()
        assertFailsWith<ExtensionRejected> {
            runner.run(command.copy(url = "https://example.org/stall-worker"), 1_000L)
        }
        val child = withTimeout(5_000L) {
            while (!stateDir.resolve("child").isFile) delay(20L)
            stateDir.resolve("child").readText().trim().toLong()
        }
        awaitWorkerExit(child)
    }

    @Test fun processRunnerClearUnblocksAnInteractiveRequestAndDeletesStorageBeforeRecreation() = withHelperWorker { runner, stateDir ->
        val storageDir = stateDir.resolve("storage")
        val command = helperLoad().copy(storageDir = storageDir.absolutePath)
        val initial = runner.echo(command)
        coroutineScope {
            val active = async {
                assertFailsWith<ExtensionRejected> {
                    runner.run(command.copy(url = "https://example.org/stall-worker"), null)
                }
            }
            awaitStalledWorker(stateDir)
            runner.clear(command.extensionId) {
                assertFalse(ProcessHandle.of(initial).orElse(null)?.isAlive == true)
                assertTrue(storageDir.deleteRecursively())
            }
            active.await()
        }
        assertFalse(storageDir.exists())
        assertNotEquals(initial, runner.echo(command))
        assertTrue(storageDir.isDirectory)
    }

    @Test fun processRunnerCancellationEvictsWhileIdleTimeoutLeavesInFlightWorkAlone() = withHelperWorker(idleMillis = 1_000L) { runner, stateDir ->
        val command = helperLoad()
        val initial = runner.echo(command)
        coroutineScope {
            val active = async {
                assertFailsWith<CancellationException> {
                    runner.run(command.copy(url = "https://example.org/stall-worker"), null)
                }
            }
            awaitStalledWorker(stateDir)
            delay(1_100L)
            assertTrue(ProcessHandle.of(initial).orElse(null)?.isAlive == true)
            active.cancelAndJoin()
        }
        awaitWorkerExit(initial)
        assertNotEquals(initial, runner.echo(command))
    }

    private suspend fun awaitStalledWorker(stateDir: File) = withTimeout(5_000L) {
        while (!stateDir.resolve("stalled").isFile) delay(20L)
    }

    private fun helperLoad(extensionId: String = "ext.one") = HelperCommand(
        "headless", extensionId, "https://example.org", "Ext", "127.0.0.1", 8080, "tyba", "pw", storageDir = "/tmp",
    )

    private suspend fun DesktopWebViewRunner.echo(command: HelperCommand): Long {
        val result = run(command, 5_000L)
        assertTrue(result.ok, result.error)
        assertEquals(command, helperJson.decodeFromString(HelperCommand.serializer(), result.html))
        return assertNotNull(result.userAgent).toLong()
    }

    private suspend fun awaitWorkerExit(pid: Long) = withTimeout(5_000L) {
        val worker = ProcessHandle.of(pid).orElse(null)
        while (worker?.isAlive == true) delay(20L)
    }

    private fun withHelperWorker(
        idleMillis: Long = 60_000L,
        verify: suspend (ProcessDesktopWebViewRunner) -> Unit,
    ): Unit = withHelperWorker(idleMillis) { runner, _ -> verify(runner) }

    private fun withHelperWorker(
        idleMillis: Long = 60_000L,
        verify: suspend (ProcessDesktopWebViewRunner, File) -> Unit,
    ): Unit = runBlocking {
        val stateDir = createTempDirectory("tyba-webview-worker").toFile()
        try {
            val runner = ProcessDesktopWebViewRunner(
                commandLine = { listOf("sh", "-c", workerScript, "fake-webview", stateDir.path) },
                idleMillis = idleMillis,
            )
            try {
                withTimeout(10_000L) { verify(runner, stateDir) }
            } finally {
                runner.clear("ext.one")
                runner.clear("ext.two")
            }
        } finally {
            stateDir.listFiles().orEmpty().mapNotNull { it.name.toLongOrNull() }.forEach { pid ->
                ProcessHandle.of(pid).ifPresent { it.destroyForcibly() }
            }
            stateDir.deleteRecursively()
        }
    }

    private val workerScript = """
        : > "${'$'}1/${'$'}${'$'}"
        while IFS= read -r line; do
            case "${'$'}line" in
                *https://example.org/crash-worker*) exit 23 ;;
                *https://example.org/invalid-frame*) printf '%s\n' '{bad json'; continue ;;
                *https://example.org/failed-result*) printf '%s\n' '{"ok":false}'; continue ;;
                *https://example.org/stall-worker*)
                    : > "${'$'}1/stalled"
                    sleep 30 &
                    child=${'$'}!
                    printf '%s\n' "${'$'}child" > "${'$'}1/child"
                    wait "${'$'}child"
                    exit 25 ;;
                *https://example.org/overlap-left*) own=left; peer=right ;;
                *https://example.org/overlap-right*) own=right; peer=left ;;
                *) own= ;;
            esac
            if [ -n "${'$'}own" ]; then
                : > "${'$'}1/${'$'}own"
                attempts=0
                while [ ! -f "${'$'}1/${'$'}peer" ]; do
                    [ "${'$'}attempts" -lt 250 ] || exit 24
                    attempts=${'$'}((attempts + 1))
                    sleep 0.02
                done
            fi
            escaped=${'$'}(printf '%s' "${'$'}line" | sed 's/[\\"]/\\&/g')
            printf '{"ok":true,"userAgent":"%s","html":"%s"}\n' "${'$'}${'$'}" "${'$'}escaped"
        done
    """.trimIndent()

    @Test fun desktopBackendFiltersAllowlistAndPropagatesCookiesAndCancellations() = runTest {
        val root = createTempDirectory("tyba-desktop-wv").toFile()
        try {
            val policy = WebViewPolicy("ext.one", listOf("example.org"))
            var seenCmd: HelperCommand? = null
            val backend = DesktopWebViewBackend(
                cacheDir = root,
                osProvider = { DesktopOs.LINUX },
                missingEngine = { null },
                runner = DesktopWebViewRunner { cmd, _ ->
                    seenCmd = cmd
                    HelperResult(
                        ok = true,
                        url = "https://evil.org/phish",
                        html = "<video/>",
                        scriptResult = "42",
                        intercepted = listOf(
                            InterceptedRequest("https://cdn.example.org/stream.m3u8"),
                            InterceptedRequest("https://evil.org/tracker.m3u8"),
                        ),
                        cookies = listOf(
                            WebViewCookie("sid", "ok", "example.org"),
                            WebViewCookie("leak", "no", "evil.org"),
                        ),
                        userAgent = "WebKitGTK/1.0",
                    )
                },
            )
            assertTrue(backend.available)
            val storageDir = File(root, "ext-one").toOkioPath()
            val outcome = proxies.open(policy).use { proxy ->
                backend.loadHeadless(
                    policy = policy,
                    proxy = proxy,
                    request = WebViewRequest("https://example.org/watch", intercept = listOf(".m3u8"), timeoutMillis = 4_000L),
                    cookies = listOf(WebViewCookie("old", "1", "example.org"), WebViewCookie("bad", "2", "evil.org")),
                    storageDir = storageDir,
                )
            }
            assertEquals("headless", seenCmd?.mode)
            assertEquals(listOf(WebViewCookie("old", "1", "example.org")), seenCmd?.cookies)
            // Disallowed redirect URL falls back to request.url, and disallowed intercepted/cookies are stripped
            assertEquals("https://example.org/watch", outcome.result.url)
            assertEquals(listOf(InterceptedRequest("https://cdn.example.org/stream.m3u8")), outcome.result.intercepted)
            assertEquals(listOf(WebViewCookie("sid", "ok", "example.org")), outcome.cookies)
            assertEquals("WebKitGTK/1.0", outcome.userAgent)

            // Interactive flow & cancellation
            val interactive = proxies.open(policy).use { proxy ->
                backend.openInteractive(policy, proxy, "https://example.org/login", "Ext", emptyList(), storageDir)
            }
            assertFalse(interactive.cancelled)
            assertEquals(listOf(WebViewCookie("sid", "ok", "example.org")), interactive.cookies)

            val cancelledBackend = DesktopWebViewBackend(
                cacheDir = root,
                osProvider = { DesktopOs.LINUX },
                missingEngine = { null },
                runner = DesktopWebViewRunner { _, _ -> HelperResult(ok = true, cancelled = true) },
            )
            val cancelled = proxies.open(policy).use { proxy ->
                cancelledBackend.openInteractive(policy, proxy, "https://example.org/login", "Ext", emptyList(), storageDir)
            }
            assertTrue(cancelled.cancelled)
            assertTrue(cancelled.cookies.isEmpty())
            assertNull(cancelled.userAgent)

            // clearStorage removes directory
            assertTrue(storageDir.toFile().mkdirs())
            backend.clearStorage("ext.one", storageDir)
            assertFalse(storageDir.toFile().exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun desktopBackendFallsBackToPageCookiesAndKeepsOnlyRequestedIntercepts() = runTest {
        val root = createTempDirectory("tyba-desktop-wv-page").toFile()
        try {
            val policy = WebViewPolicy("ext.one", listOf("example.org"))
            val backend = DesktopWebViewBackend(root, { DesktopOs.WINDOWS }, { null }) { _, _ ->
                HelperResult(
                    ok = true,
                    url = "https://www.example.org/watch",
                    intercepted = listOf(
                        InterceptedRequest("https://cdn.example.org/a.m3u8"),
                        InterceptedRequest("https://cdn.example.org/app.js"),
                    ),
                    pageCookie = "sid=1; theme=dark",
                    cookieJarRead = false,
                )
            }
            val seeded = listOf(
                WebViewCookie("auth", "secret", "example.org", httpOnly = true),
                WebViewCookie("sid", "old", ".example.org"),
            )
            val outcome = proxies.open(policy).use { proxy ->
                backend.loadHeadless(policy, proxy, WebViewRequest("https://example.org/watch", intercept = listOf(".m3u8")), seeded, root.toOkioPath())
            }
            assertEquals(listOf(InterceptedRequest("https://cdn.example.org/a.m3u8")), outcome.result.intercepted)
            // HttpOnly cookies the page cannot see survive; the page's values replace same-named ones
            assertEquals(listOf("auth" to "secret", "sid" to "1", "theme" to "dark"), outcome.cookies.map { it.name to it.value })

            val interactive = proxies.open(policy).use { proxy ->
                backend.openInteractive(policy, proxy, "https://example.org/login", "Ext", seeded, root.toOkioPath())
            }
            assertEquals(listOf("auth", "sid", "theme"), interactive.cookies.map { it.name })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun desktopBackendFailsClosedWhenEngineMissingOrHelperErrors() = runTest {
        val root = createTempDirectory("tyba-desktop-wv-fail").toFile()
        try {
            val policy = WebViewPolicy("ext.one", listOf("example.org"))
            val unavailable = DesktopWebViewBackend(root, { DesktopOs.OTHER }, ::missingNativeEngine) { _, _ -> error("unused") }
            assertFalse(unavailable.available)
            proxies.open(policy).use { proxy ->
                val missing = assertFailsWith<ExtensionRejected> {
                    unavailable.loadHeadless(policy, proxy, WebViewRequest("https://example.org"), emptyList(), root.toOkioPath())
                }
                assertEquals("No WebView engine: Tyba drives none on this system", missing.message)
                assertFailsWith<ExtensionRejected> {
                    unavailable.openInteractive(policy, proxy, "https://example.org", "Ext", emptyList(), root.toOkioPath())
                }
            }

            val failing = DesktopWebViewBackend(root, { DesktopOs.LINUX }, { null }) { _, _ -> HelperResult(ok = false, error = "boom") }
            proxies.open(policy).use { proxy ->
                val e = assertFailsWith<ExtensionRejected> {
                    failing.loadHeadless(policy, proxy, WebViewRequest("https://example.org"), emptyList(), root.toOkioPath())
                }
                assertTrue("boom" in e.message.orEmpty())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun eachSystemNamesTheEngineItMisses() {
        assertEquals("WebKitGTK (webkitgtk-6.0 or webkit2gtk-4.1) is not installed", WebKitGtkDriver.missing { false })
        assertEquals("WebKitGTK (webkitgtk-6.0 or webkit2gtk-4.1) is not installed", WebKitGtkDriver.missing { it == "webkitgtk-6.0" })
        assertNull(WebKitGtkDriver.missing { it == "webkit2gtk-4.1" || it == "gtk-3" })
        assertEquals("WebView2Loader.dll is missing: -Dtyba.webview2 names its full path", WebView2Driver.missing(loader = false, runtime = true))
        assertEquals("the Microsoft Edge WebView2 Runtime is not installed", WebView2Driver.missing(loader = true, runtime = false))
        assertNull(WebView2Driver.missing(loader = true, runtime = true))
        assertEquals("WKWebView needs macOS 14 or later, this is 13.6.9", WkWebViewDriver.missing("13.6.9") { true })
        assertTrue("sandbox-exec" in WkWebViewDriver.missing("15.1") { false }.orEmpty())
        assertNull(WkWebViewDriver.missing("15.1") { true })
    }

    // The harness records on the machine of a person who may use the app: on macOS a store by name outlives the load and is the app's own
    @Test fun aBackendThatKeepsNoSessionsAsksForAStoreInMemory() = runTest {
        val root = createTempDirectory("tyba-desktop-wv-memory").toFile()
        try {
            val policy = WebViewPolicy("ext.one", listOf("example.org"))
            val seen = mutableListOf<HelperCommand>()
            for (keeps in listOf(true, false)) {
                val backend = DesktopWebViewBackend(root, { DesktopOs.MACOS }, { null }, keepsSessions = keeps) { cmd, _ ->
                    seen += cmd
                    HelperResult(ok = true, url = cmd.url)
                }
                proxies.open(policy).use { proxy -> backend.loadHeadless(policy, proxy, WebViewRequest("https://example.org"), emptyList(), root.toOkioPath()) }
            }
            val (kept, inMemory) = seen.map(WkWebViewDriver::buildWkWebViewScript)
            assertTrue("dataStoreForIdentifier(uuid)" in kept && "nonPersistentDataStore" !in kept)
            assertTrue("WKWebsiteDataStore.nonPersistentDataStore" in inMemory && "dataStoreForIdentifier" !in inMemory)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun desktopBackendForwardsHeadersAndCapsOptInResponseBodies() = runTest {
        val root = createTempDirectory("tyba-desktop-wv-bodies").toFile()
        try {
            val policy = WebViewPolicy("ext.one", listOf("example.org"))
            var seen: HelperCommand? = null
            val huge = "x".repeat(MAX_WEBVIEW_INTERCEPT_BODY_CHARS + 20)
            val backend = DesktopWebViewBackend(root, { DesktopOs.LINUX }, { null }) { cmd, _ ->
                seen = cmd
                HelperResult(
                    ok = true,
                    url = "https://example.org/watch",
                    intercepted = listOf(
                        InterceptedRequest("https://cdn.example.org/a.m3u8", "POST", mapOf("X-Test" to "1"), 200, huge, false),
                        InterceptedRequest("https://cdn.example.org/other.js", "GET", emptyMap(), 200, "drop", false),
                        InterceptedRequest("https://evil.org/a.m3u8", "GET", emptyMap(), 200, "leak", false),
                    ),
                )
            }
            val outcome = proxies.open(policy).use { proxy ->
                backend.loadHeadless(
                    policy = policy,
                    proxy = proxy,
                    request = WebViewRequest(
                        "https://example.org/watch",
                        headers = mapOf("X-Test" to "1"),
                        intercept = listOf(".m3u8"),
                        captureResponseBody = true,
                    ),
                    cookies = emptyList(),
                    storageDir = root.toOkioPath(),
                )
            }
            assertEquals(mapOf("X-Test" to "1"), seen?.headers)
            assertTrue(seen?.captureResponseBody == true)
            val entry = outcome.result.intercepted.single()
            assertEquals("https://cdn.example.org/a.m3u8", entry.url)
            assertEquals("POST", entry.method)
            assertEquals(mapOf("X-Test" to "1"), entry.headers)
            assertEquals(MAX_WEBVIEW_INTERCEPT_BODY_CHARS, entry.responseBody?.length)
            assertTrue(entry.responseBodyTruncated)

            val offBackend = DesktopWebViewBackend(root, { DesktopOs.LINUX }, { null }) { _, _ ->
                HelperResult(
                    ok = true,
                    url = "https://example.org/watch",
                    intercepted = listOf(InterceptedRequest("https://cdn.example.org/a.m3u8", "GET", emptyMap(), 200, "secret", false)),
                )
            }
            val off = proxies.open(policy).use { proxy ->
                offBackend.loadHeadless(
                    policy = policy,
                    proxy = proxy,
                    request = WebViewRequest("https://example.org/watch", intercept = listOf(".m3u8")),
                    cookies = emptyList(),
                    storageDir = root.toOkioPath(),
                )
            }
            assertNull(off.result.intercepted.single().responseBody)
            assertFalse(off.result.intercepted.single().responseBodyTruncated)
        } finally {
            root.deleteRecursively()
        }
    }
}
