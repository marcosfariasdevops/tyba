package io.gitlab.marcosfariasdev.tyba.desktop.webview

import com.sun.jna.Callback
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPTED
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_PENDING
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Drives [WebKitGtkDriver.run] through hand-written stand-ins for the GTK, GLib, WebKit and libsoup bindings. */
class WebKitGtkDriverTest {
    private val storage = createTempDirectory("tyba-wkgtk").toFile()

    @AfterTest fun cleanUp() {
        storage.deleteRecursively()
    }

    private fun command(
        mode: String = "headless",
        waitForSelector: String? = null,
        timeoutMillis: Long? = null,
        headers: Map<String, String> = emptyMap(),
        captureResponseBody: Boolean = false,
        script: String = "document.title",
    ) = HelperCommand(
        mode = mode,
        extensionId = "ext.one",
        url = "https://example.org/watch",
        title = "Ext",
        proxyHost = "127.0.0.1",
        proxyPort = 4321,
        proxyUser = "tyba",
        proxyPassword = "secret",
        domains = listOf("example.org"),
        headers = headers,
        waitForSelector = waitForSelector,
        script = script,
        intercept = listOf(".m3u8"),
        captureResponseBody = captureResponseBody,
        timeoutMillis = timeoutMillis,
        cookies = listOf(WebViewCookie("seed", "1", "example.org"), WebViewCookie("bad", "2", "evil.org")),
        storageDir = storage.absolutePath,
    )

    @Test fun headlessGtk4LoadFiltersNavigationInterceptsAndReadsTheCookieJar() {
        val fake = ScriptedGtk(isGtk4 = true)
        fake.onRun = {
            assertEquals(0, fake.decide("https://example.org/next"))
            assertEquals(1, fake.decide("https://evil.org/phish"))
            assertEquals(0, fake.decide("about:blank"))
            assertEquals(1, fake.decide("https://example.org/popup", newWindow = true))
            fake.resource("https://cdn.example.org/a.m3u8")
            fake.resource("https://cdn.example.org/app.js")
            fake.loadChanged(1)
            fake.loadChanged(LOAD_FINISHED)
        }
        val res = WebKitGtkDriver.run(command(headers = mapOf("Accept" to "text/html", "X-Test" to "1")), fake.libs)
        assertTrue(res.ok, res.error)
        assertEquals("https://example.org/page", res.url)
        assertEquals("<html/>", res.html)
        assertEquals("Title", res.scriptResult)
        assertEquals("UA/1", res.userAgent)
        assertEquals(listOf(InterceptedRequest("https://cdn.example.org/a.m3u8")), res.intercepted)
        assertEquals(listOf(WebViewCookie("sid", "v", "example.org", "/", null, secure = true, httpOnly = true)), res.cookies)
        assertEquals(listOf("seed=1"), fake.seeded.map { it.substringBefore(';') })
        assertEquals("http://127.0.0.1:4321", fake.proxyUri)
        assertEquals("https://example.org/watch", fake.loaded)
        assertEquals(mapOf("Accept" to "text/html", "X-Test" to "1"), fake.loadedHeaders)
        assertTrue(fake.injectedScripts.any { "__tybaHooked" in it && "example.org" in it && ".m3u8" in it && "captureBodies = false" in it })
    }

    // why: #2411, with the login in the proxy's address libsoup asks the proxy for the proxy itself after the 407, so an http page comes back empty
    @Test fun theProxyGetsItsLoginFromTheSignalAndNeverFromItsAddress() {
        for (isGtk4 in listOf(true, false)) {
            val fake = ScriptedGtk(isGtk4)
            fake.onRun = {
                assertEquals(1, fake.authenticate())
                assertEquals(listOf("tyba:secret"), fake.logins)
                assertEquals(0, fake.authenticate(forProxy = false), "the question of a site is WebKit's")
                assertEquals(0, fake.cancelledLogins)
                assertEquals(1, fake.authenticate(retry = true))
                assertEquals(1, fake.cancelledLogins, "a login that was refused is not sent again")
                assertEquals(listOf("tyba:secret"), fake.logins)
                assertEquals(0, fake.heldCredentials)
                fake.loadChanged(LOAD_FINISHED)
            }
            assertTrue(WebKitGtkDriver.run(command().copy(url = "http://example.org/watch"), fake.libs).ok)
            assertEquals("http://127.0.0.1:4321", fake.proxyUri)
        }
    }

    @Test fun onlyASignInWindowReachesTheSystemKeyring() {
        for (isGtk4 in listOf(true, false)) {
            val headless = ScriptedGtk(isGtk4)
            headless.onRun = { headless.loadChanged(LOAD_FINISHED) }
            assertTrue(WebKitGtkDriver.run(command(), headless.libs).ok)
            assertFalse(headless.keyring)

            val interactive = ScriptedGtk(isGtk4)
            interactive.onRun = { interactive.click("Done") }
            assertTrue(WebKitGtkDriver.run(command(mode = "interactive"), interactive.libs).ok)
            assertTrue(interactive.keyring)
        }
    }

    @Test fun headlessGtk3WaitsForTheSelectorAndTimesOut() {
        val fake = ScriptedGtk(isGtk4 = false)
        fake.selectorFound = false
        fake.onRun = {
            fake.loadChanged(LOAD_FINISHED)
            assertEquals(1, fake.fireTimeout(0))
            fake.selectorFound = true
            assertEquals(0, fake.fireTimeout(0))
        }
        val found = WebKitGtkDriver.run(command(waitForSelector = "#ready"), fake.libs)
        assertTrue(found.ok, found.error)
        assertEquals("<html/>", found.html)

        val slow = ScriptedGtk(isGtk4 = false)
        slow.onRun = { slow.fireTimeout(0) }
        val timedOut = WebKitGtkDriver.run(command(timeoutMillis = 2_000L), slow.libs)
        assertFalse(timedOut.ok)
        assertTrue("timed out" in timedOut.error.orEmpty())
    }

    @Test fun headlessPollsAsyncScriptResultAndBoundsPendingScripts() {
        val async = ScriptedGtk(isGtk4 = true)
        async.extractResponses += WEBVIEW_SCRIPT_PENDING
        async.extractResponses += """{"url":"https://example.org/page","html":"<html/>","scriptResult":"async-ok","userAgent":"UA/1"}"""
        async.onRun = {
            async.loadChanged(LOAD_FINISHED)
            assertEquals(0, async.fireTimeout(0))
        }
        val resolved = WebKitGtkDriver.run(command(script = "await Promise.resolve('async-ok')"), async.libs)
        assertTrue(resolved.ok, resolved.error)
        assertEquals("async-ok", resolved.scriptResult)

        val never = ScriptedGtk(isGtk4 = true)
        never.extractResponses += WEBVIEW_SCRIPT_PENDING
        never.onRun = {
            never.loadChanged(LOAD_FINISHED)
            never.fireTimeout(0)
        }
        val timedOut = WebKitGtkDriver.run(command(script = "await new Promise(() => {})", timeoutMillis = 2_000L), never.libs)
        assertFalse(timedOut.ok)
        assertTrue("timed out" in timedOut.error.orEmpty())
    }

    @Test fun headlessCapturesRequestMethodHeadersAndMergesHookResponseBodies() {
        val fake = ScriptedGtk(isGtk4 = true)
        fake.extractResponses += """{"url":"https://example.org/page","html":"<html/>","scriptResult":"Title","userAgent":"UA/1","intercepted":[{"url":"https://cdn.example.org/a.m3u8","method":"GET","headers":{"X-Hook":"1"},"responseStatus":200,"responseBody":"body","responseBodyTruncated":false}]}"""
        fake.onRun = {
            fake.resource("https://cdn.example.org/a.m3u8", "GET", mapOf("Accept" to "*/*"))
            fake.resource("https://cdn.example.org/app.js", "GET", emptyMap())
            fake.resource("https://evil.org/a.m3u8", "GET", emptyMap())
            fake.loadChanged(LOAD_FINISHED)
        }
        val res = WebKitGtkDriver.run(command(captureResponseBody = true), fake.libs)
        assertTrue(res.ok, res.error)
        val entry = res.intercepted.single()
        assertEquals("https://cdn.example.org/a.m3u8", entry.url)
        assertEquals("GET", entry.method)
        assertEquals(mapOf("Accept" to "*/*", "X-Hook" to "1"), entry.headers)
        assertEquals(200, entry.responseStatus)
        assertEquals("body", entry.responseBody)
        assertFalse(entry.responseBodyTruncated)
        assertTrue(fake.injectedScripts.single().contains("captureBodies = true"))
    }

    @Test fun interactiveSessionsReturnCookiesOnDoneAndCancelOnClose() {
        for (isGtk4 in listOf(true, false)) {
            val done = ScriptedGtk(isGtk4)
            done.onRun = { done.click("Done") }
            val doneRes = WebKitGtkDriver.run(command(mode = "interactive"), done.libs)
            assertFalse(doneRes.cancelled)
            assertEquals("UA/1", doneRes.userAgent)
            assertEquals(listOf("sid"), doneRes.cookies.map { it.name })
        }

        val closed = ScriptedGtk(isGtk4 = true)
        closed.onRun = { closed.signal<WebKitGtkDriver.CloseRequestCallback>("close-request").invoke(null, null) }
        assertTrue(WebKitGtkDriver.run(command(mode = "interactive"), closed.libs).cancelled)

        val gtk3 = ScriptedGtk(isGtk4 = false)
        gtk3.onRun = { gtk3.signal<WebKitGtkDriver.DeleteEventCallback>("delete-event").invoke(null, null) }
        val gtk3Res = WebKitGtkDriver.run(command(mode = "interactive"), gtk3.libs)
        assertTrue(gtk3Res.cancelled)
    }

    @Test fun interactiveControlsDriveBackReloadClearDoneAndBlockedFeedback() {
        for (isGtk4 in listOf(true, false)) {
            val fake = ScriptedGtk(isGtk4)
            var reloadsBeforeClearFinished = -1
            fake.onRun = {
                assertEquals(1, fake.decide("https://evil.org/phish"))
                fake.click("Back")
                fake.click("Reload")
                fake.click("Clear cookies")
                reloadsBeforeClearFinished = fake.reloadCalls
                fake.finishClear()
                assertEquals(2, fake.reloadCalls)
                fake.click("Done")
            }
            val res = WebKitGtkDriver.run(command(mode = "interactive"), fake.libs)
            assertTrue(res.ok)
            assertFalse(res.cancelled)
            assertEquals("UA/1", res.userAgent)
            assertEquals(listOf("sid"), res.cookies.map { it.name })
            assertEquals(listOf("Back", "Reload", "Clear cookies", "Done"), fake.buttonLabels)
            assertEquals(1, fake.goBackCalls)
            assertEquals(2, fake.reloadCalls)
            assertEquals(1, reloadsBeforeClearFinished)
            assertEquals(listOf(if (isGtk4) 4095 else 16383), fake.clearTypes)
            assertTrue(fake.labelTexts.any { "Blocked" in it && "evil.org" in it }, fake.labelTexts.toString())
        }
    }

    @Test fun reuseRemovesSignalsAndTimersAndDrainsAnOutstandingInteractiveClear() {
        for (isGtk4 in listOf(true, false)) {
            val fake = ScriptedGtk(isGtk4)
            fake.onRun = {
                fake.click("Clear cookies")
                fake.click("Done")
            }
            val done = WebKitGtkDriver.run(command(mode = "interactive"), fake.libs)
            assertTrue(done.ok)
            assertEquals(0, fake.reloadCalls)
            assertEquals(0, fake.connectedSignals)
            assertEquals(1, fake.destroyedWindows)

            fake.onRun = {
                assertEquals(1, fake.authenticate())
                fake.loadChanged(LOAD_FINISHED)
            }
            val next = WebKitGtkDriver.run(command(timeoutMillis = 2_000L).copy(proxyPassword = "fresh"), fake.libs)
            assertTrue(next.ok)
            assertEquals(listOf("tyba:fresh"), fake.logins)
            assertEquals(0, fake.connectedSignals)
            assertEquals(0, fake.scheduledTimers)
        }
    }

    @Test fun nativeCaptureStopsAt500EntriesAndBoundsCapturedHeaders() {
        val fake = ScriptedGtk(isGtk4 = true)
        val hugeHeaders = (0 until 80).associate { "X-H$it" to "v$it" } + ("X-Long" to "x".repeat(5_000))
        fake.onRun = {
            fake.resource("https://cdn.example.org/first.m3u8", "post", hugeHeaders)
            repeat(600) { i -> fake.resource("https://cdn.example.org/v$i.m3u8", "GET", mapOf("X-Test" to "$i")) }
            fake.loadChanged(LOAD_FINISHED)
        }
        val res = WebKitGtkDriver.run(command(), fake.libs)
        assertTrue(res.ok, res.error)
        assertEquals(MAX_WEBVIEW_INTERCEPTED, res.intercepted.size)
        val first = res.intercepted.first()
        assertEquals("https://cdn.example.org/first.m3u8", first.url)
        assertEquals("POST", first.method)
        assertEquals(64, first.headers.size)
        assertFalse("X-Long" in first.headers)
        assertEquals("https://cdn.example.org/v498.m3u8", res.intercepted.last().url)
        assertEquals(MAX_WEBVIEW_INTERCEPTED, fake.requestHeaderReads)
    }

    @Test fun missingProxySupportOrSoupOrResultFailsClosed() {
        val noProxy = ScriptedGtk(isGtk4 = true, proxySupported = false)
        assertFalse(WebKitGtkDriver.run(command(), noProxy.libs).ok)

        val noSoup = ScriptedGtk(isGtk4 = true, withSoup = false)
        noSoup.onRun = { noSoup.loadChanged(LOAD_FINISHED) }
        val res = WebKitGtkDriver.run(command(), noSoup.libs)
        assertTrue(res.ok)
        assertTrue(res.cookies.isEmpty())

        val noSoupHeaders = ScriptedGtk(isGtk4 = true, withSoup = false)
        val noHeaders = WebKitGtkDriver.run(command(headers = mapOf("X-Test" to "1")), noSoupHeaders.libs)
        assertFalse(noHeaders.ok)

        val silent = ScriptedGtk(isGtk4 = true)
        val none = WebKitGtkDriver.run(command(), silent.libs)
        assertFalse(none.ok)
        assertTrue("without a result" in none.error.orEmpty())
    }

    private companion object {
        const val LOAD_FINISHED = 3
    }
}

/** A GTK/WebKit stand-in, like the libmpv ones in player/: hands out fake pointers, records signal handlers and answers scripts. */
private class ScriptedGtk(isGtk4: Boolean, private val proxySupported: Boolean = true, withSoup: Boolean = true) {
    private var next = 100L
    private fun ptr() = Pointer(next++)
    private val handlers = mutableMapOf<Pair<Pointer, String>, Callback>()
    private var nextSignal = 1L
    private val signals = mutableMapOf<Long, Pair<Pointer, String>>()
    private var nextTimeout = 0
    private val timeouts = mutableMapOf<Int, WebKitGtkDriver.TimeoutCallback>()
    val connectedSignals: Int get() = handlers.size
    val scheduledTimers: Int get() = timeouts.size
    var destroyedWindows = 0
    private val uris = mutableMapOf<Pointer, String>()
    private val methods = mutableMapOf<Pointer, String>()
    private val requestHeaders = mutableMapOf<Pointer, MutableMap<String, String>>()
    private val headerPointers = mutableMapOf<Pointer, MutableMap<String, String>>()
    private val scriptSources = mutableMapOf<Pointer, String>()
    private val buttons = mutableMapOf<String, Pointer>()
    private val labels = mutableMapOf<Pointer, String>()
    private val jsResults = mutableMapOf<Pointer, String?>()
    private val cookie = ptr()
    var onRun: () -> Unit = {}
    var selectorFound = true
    var proxyUri: String? = null
    var keyring = true
    private val proxyChallenges = mutableSetOf<Pointer>()
    private val retriedChallenges = mutableSetOf<Pointer>()
    private val credentials = mutableMapOf<Pointer, String>()
    val heldCredentials: Int get() = credentials.size
    val logins = mutableListOf<String>()
    var cancelledLogins = 0
    var loaded: String? = null
    var loadedHeaders: Map<String, String> = emptyMap()
    var goBackCalls = 0
    var reloadCalls = 0
    var requestHeaderReads = 0
    val clearTypes = mutableListOf<Int>()
    private val clearCallbacks = mutableListOf<WebKitGtkDriver.AsyncReadyCallback?>()
    private var deliverCancelledClear = false
    val seeded = mutableListOf<String>()
    val injectedScripts = mutableListOf<String>()
    val buttonLabels = mutableListOf<String>()
    val labelTexts: List<String> get() = labels.values.toList()
    val extractResponses = ArrayDeque<String>()

    private fun request(uri: String, method: String = "GET", headers: Map<String, String> = emptyMap()): Pointer {
        val pointer = ptr()
        uris[pointer] = uri
        methods[pointer] = method
        requestHeaders[pointer] = headers.toMutableMap()
        return pointer
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Callback> signal(name: String): T = handlers.entries.first { it.key.second == name }.value as T

    fun decide(uri: String, newWindow: Boolean = false): Int {
        val decision = query(uri)
        return signal<WebKitGtkDriver.PolicyCallback>("decide-policy").invoke(null, decision, if (newWindow) 1 else 0)
    }

    private fun query(uri: String): Pointer {
        val decision = ptr()
        uris[decision] = uri
        methods[decision] = "GET"
        requestHeaders[decision] = mutableMapOf()
        return decision
    }

    fun resource(uri: String, method: String = "GET", headers: Map<String, String> = emptyMap()) {
        val request = request(uri, method, headers)
        signal<WebKitGtkDriver.ResourceLoadCallback>("resource-load-started").invoke(null, null, request)
    }

    fun authenticate(forProxy: Boolean = true, retry: Boolean = false): Int {
        val challenge = ptr()
        if (forProxy) proxyChallenges += challenge
        if (retry) retriedChallenges += challenge
        return signal<WebKitGtkDriver.AuthenticateCallback>("authenticate").invoke(null, challenge, null)
    }

    fun loadChanged(event: Int) = signal<WebKitGtkDriver.LoadChangedCallback>("load-changed").invoke(null, event)

    fun fireTimeout(index: Int): Int = timeouts.getValue(index).invoke(null).also {
        if (it == 0) timeouts.remove(index)
    }

    fun finishClear() {
        val callback = clearCallbacks.removeFirstOrNull() ?: return
        callback.invoke(null, null, null)
    }

    fun click(label: String) {
        val button = buttons.getValue(label)
        signal<WebKitGtkDriver.ClickedCallback>(button, "clicked").invoke(button, null)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : Callback> signal(instance: Pointer, name: String): T = handlers.getValue(instance to name) as T

    private fun answer(script: String): String? = when {
        "document.querySelector" in script -> selectorFound.toString()

        "__tybaTakeIntercepted" in script || "scriptResult" in script || "pageCookie" in script -> {
            extractResponses.removeFirstOrNull() ?: """{"url":"https://example.org/page","html":"<html/>","scriptResult":"Title","userAgent":"UA/1"}"""
        }

        else -> "UA/1"
    }

    val gtk = object : WebKitGtkDriver.GtkLib {
        override fun gtk_init() = Unit
        override fun gtk_init_check(argc: Int, argv: Pointer?): Int = 1
        override fun gtk_window_new(): Pointer = ptr()
        override fun gtk_window_new(type: Int): Pointer = ptr()
        override fun gtk_window_destroy(window: Pointer) {
            destroyedWindows++
        }
        override fun gtk_widget_destroy(widget: Pointer) {
            destroyedWindows++
        }
        override fun gtk_window_set_title(window: Pointer, title: String) = Unit
        override fun gtk_window_set_default_size(window: Pointer, width: Int, height: Int) = Unit
        override fun gtk_window_set_child(window: Pointer, child: Pointer) = Unit
        override fun gtk_window_present(window: Pointer) = Unit
        override fun gtk_box_new(orientation: Int, spacing: Int): Pointer = ptr()
        override fun gtk_box_append(box: Pointer, child: Pointer) = Unit
        override fun gtk_box_pack_start(box: Pointer, child: Pointer, expand: Int, fill: Int, padding: Int) = Unit
        override fun gtk_button_new_with_label(label: String): Pointer = ptr().also {
            buttons[label] = it
            buttonLabels += label
        }
        override fun gtk_label_new(text: String): Pointer = ptr().also { labels[it] = text }
        override fun gtk_label_set_text(label: Pointer, text: String) {
            labels[label] = text
        }
        override fun gtk_widget_set_vexpand(widget: Pointer, expand: Int) = Unit
        override fun gtk_widget_set_hexpand(widget: Pointer, expand: Int) = Unit
        override fun gtk_container_add(container: Pointer, widget: Pointer) = Unit
        override fun gtk_widget_show_all(widget: Pointer) = Unit
    }

    val glib = object : WebKitGtkDriver.GLib {
        private var quit = false
        override fun g_main_loop_new(context: Pointer?, isRunning: Int): Pointer {
            quit = false
            return ptr()
        }
        override fun g_main_loop_run(loop: Pointer) {
            if (!quit) onRun()
        }
        override fun g_main_loop_quit(loop: Pointer) {
            quit = true
        }
        override fun g_main_loop_unref(loop: Pointer) = Unit
        override fun g_main_context_iteration(context: Pointer?, mayBlock: Int): Int {
            if (!deliverCancelledClear) return 0
            finishClear()
            deliverCancelledClear = clearCallbacks.isNotEmpty()
            return 1
        }
        override fun g_timeout_add(interval: Int, function: WebKitGtkDriver.TimeoutCallback, data: Pointer?): Int {
            val id = nextTimeout++
            timeouts[id] = function
            return id
        }
        override fun g_source_remove(id: Int): Int = if (timeouts.remove(id) != null) 1 else 0
        override fun g_list_free(list: Pointer) = Unit
        override fun g_free(pointer: Pointer) = Unit
    }

    val gobj = object : WebKitGtkDriver.GObjectLib {
        override fun g_object_new(type: NativeLong, firstProperty: String, vararg properties: Any?): Pointer = ptr()
        override fun g_object_ref_sink(instance: Pointer): Pointer = instance
        override fun g_object_unref(instance: Pointer) = Unit
        override fun g_signal_handler_is_connected(instance: Pointer, id: Long): Int = if (id in signals) 1 else 0
        override fun g_signal_handler_disconnect(instance: Pointer, id: Long) {
            handlers.remove(signals.getValue(id))
            signals.remove(id)
        }
        override fun g_signal_connect_data(instance: Pointer, detailedSignal: String, handler: Callback, data: Pointer?, destroyData: Pointer?, connectFlags: Int): Long {
            handlers[instance to detailedSignal] = handler
            val id = nextSignal++
            signals[id] = instance to detailedSignal
            return id
        }
    }

    val gio = object : WebKitGtkDriver.Gio {
        override fun g_cancellable_new(): Pointer = ptr()
        override fun g_cancellable_cancel(cancellable: Pointer) {
            deliverCancelledClear = clearCallbacks.isNotEmpty()
        }
    }

    val soup = object : WebKitGtkDriver.SoupLib {
        override fun soup_cookie_parse(header: String, origin: Pointer?): Pointer? {
            seeded += header
            return ptr()
        }
        override fun soup_cookie_free(cookie: Pointer) = Unit
        override fun soup_cookie_get_name(cookie: Pointer): String = "sid"
        override fun soup_cookie_get_value(cookie: Pointer): String = "v"
        override fun soup_cookie_get_domain(cookie: Pointer): String = ".example.org"
        override fun soup_cookie_get_path(cookie: Pointer): String = ""
        override fun soup_cookie_get_secure(cookie: Pointer): Int = 1
        override fun soup_cookie_get_http_only(cookie: Pointer): Int = 1
        override fun soup_message_headers_replace(headers: Pointer, name: String, value: String) {
            headerPointers[headers]?.set(name, value)
        }
        override fun soup_message_headers_foreach(headers: Pointer, callback: WebKitGtkDriver.SoupHeaderCallback, userData: Pointer?) {
            for ((name, value) in headerPointers[headers].orEmpty()) {
                val nameMemory = Memory(name.toByteArray(Charsets.UTF_8).size + 1L).also { it.setString(0, name) }
                val valueMemory = Memory(value.toByteArray(Charsets.UTF_8).size + 1L).also { it.setString(0, value) }
                callback.invoke(nameMemory, valueMemory, userData)
            }
        }
    }

    val wk = object : WebKitGtkDriver.WebKitLib {
        override fun webkit_network_proxy_settings_new(defaultProxyUri: String, ignoreHosts: Array<String>?): Pointer? {
            proxyUri = defaultProxyUri
            return if (proxySupported) ptr() else null
        }
        override fun webkit_network_proxy_settings_free(settings: Pointer) = Unit
        override fun webkit_network_session_new(dataDir: String, cacheDir: String): Pointer = ptr()
        override fun webkit_network_session_set_proxy_settings(session: Pointer, mode: Int, settings: Pointer) = Unit
        override fun webkit_network_session_set_persistent_credential_storage_enabled(session: Pointer, enabled: Int) {
            keyring = enabled != 0
        }
        override fun webkit_network_session_get_cookie_manager(session: Pointer): Pointer = ptr()
        override fun webkit_network_session_get_website_data_manager(session: Pointer): Pointer = ptr()
        override fun webkit_website_data_manager_clear(manager: Pointer, types: Int, timespan: Long, cancellable: Pointer?, callback: WebKitGtkDriver.AsyncReadyCallback?, userData: Pointer?) {
            clearTypes += types
            clearCallbacks += callback
        }
        override fun webkit_website_data_manager_clear_finish(manager: Pointer, result: Pointer?, error: Pointer?): Int = 1
        override fun webkit_web_view_get_type(): NativeLong = NativeLong(1)
        override fun webkit_website_data_manager_new(firstOption: String, vararg options: Any?): Pointer = ptr()
        override fun webkit_web_context_new_with_website_data_manager(manager: Pointer): Pointer = ptr()
        override fun webkit_website_data_manager_set_network_proxy_settings(manager: Pointer, mode: Int, settings: Pointer) = Unit
        override fun webkit_website_data_manager_set_persistent_credential_storage_enabled(manager: Pointer, enabled: Int) {
            keyring = enabled != 0
        }
        override fun webkit_web_context_get_cookie_manager(context: Pointer): Pointer = ptr()
        override fun webkit_web_view_new_with_context(context: Pointer): Pointer = ptr()
        override fun webkit_web_view_stop_loading(webView: Pointer) = Unit
        override fun webkit_web_view_load_request(webView: Pointer, request: Pointer) {
            loaded = uris[request]
            loadedHeaders = requestHeaders[request]?.toMap().orEmpty()
        }
        override fun webkit_uri_request_new(uri: String): Pointer = request(uri, "GET", emptyMap())
        override fun webkit_uri_request_get_uri(request: Pointer?): String? = uris[request]
        override fun webkit_uri_request_get_http_method(request: Pointer?): String? = methods[request]
        override fun webkit_uri_request_get_http_headers(request: Pointer?): Pointer? {
            val source = request ?: return null
            requestHeaderReads++
            val headers = requestHeaders.getOrPut(source) { mutableMapOf() }
            return headerPointers.entries.firstOrNull { it.value === headers }?.key ?: ptr().also { headerPointers[it] = headers }
        }
        override fun webkit_web_view_get_user_content_manager(webView: Pointer): Pointer = ptr()
        override fun webkit_user_script_new(source: String, injectedFrames: Int, injectionTime: Int, allowList: Pointer?, blockList: Pointer?): Pointer = ptr().also { scriptSources[it] = source }
        override fun webkit_user_content_manager_add_script(manager: Pointer, script: Pointer) {
            injectedScripts += scriptSources[script].orEmpty()
        }
        override fun webkit_user_script_unref(script: Pointer) = Unit
        override fun webkit_authentication_request_is_for_proxy(request: Pointer): Int = if (request in proxyChallenges) 1 else 0
        override fun webkit_authentication_request_is_retry(request: Pointer): Int = if (request in retriedChallenges) 1 else 0
        override fun webkit_authentication_request_authenticate(request: Pointer, credential: Pointer) {
            logins += credentials.getValue(credential)
        }
        override fun webkit_authentication_request_cancel(request: Pointer) {
            cancelledLogins++
        }
        override fun webkit_credential_new(username: String, password: String, persistence: Int): Pointer = ptr().also { credentials[it] = "$username:$password" }
        override fun webkit_credential_free(credential: Pointer) {
            credentials.remove(credential)
        }
        override fun webkit_policy_decision_ignore(decision: Pointer?) = Unit
        override fun webkit_navigation_policy_decision_get_navigation_action(decision: Pointer?): Pointer? = decision
        override fun webkit_navigation_action_get_request(action: Pointer?): Pointer? = action
        override fun webkit_cookie_manager_set_persistent_storage(manager: Pointer, filename: String, storage: Int) = Unit
        override fun webkit_cookie_manager_add_cookie(manager: Pointer, cookie: Pointer, cancellable: Pointer?, callback: WebKitGtkDriver.AsyncReadyCallback, userData: Pointer?) {
            callback.invoke(manager, ptr(), null)
        }
        override fun webkit_cookie_manager_add_cookie_finish(manager: Pointer, result: Pointer?, error: Pointer?): Int = 1
        override fun webkit_cookie_manager_get_cookies(manager: Pointer, uri: String, cancellable: Pointer?, callback: WebKitGtkDriver.AsyncReadyCallback, userData: Pointer?) {
            callback.invoke(manager, ptr(), null)
        }
        override fun webkit_cookie_manager_get_cookies_finish(manager: Pointer, result: Pointer?, error: Pointer?): Pointer {
            // a one-node GList: data, next = null
            return Memory(2L * Native.POINTER_SIZE).apply {
                clear()
                setPointer(0, cookie)
            }
        }
        override fun webkit_web_view_evaluate_javascript(webView: Pointer, script: String, length: Long, worldName: Pointer?, sourceUri: Pointer?, cancellable: Pointer?, callback: WebKitGtkDriver.AsyncReadyCallback, userData: Pointer?) {
            val result = ptr().also { jsResults[it] = answer(script) }
            callback.invoke(webView, result, null)
        }
        override fun webkit_web_view_evaluate_javascript_finish(webView: Pointer, result: Pointer?, error: Pointer?): Pointer? = result
        override fun jsc_value_to_string(value: Pointer): Pointer? = jsResults[value]?.let {
            Memory(it.toByteArray(Charsets.UTF_8).size + 1L).apply { setString(0, it, "UTF-8") }
        }
        override fun webkit_web_view_go_back(webView: Pointer) {
            goBackCalls++
        }
        override fun webkit_web_view_reload(webView: Pointer) {
            reloadCalls++
        }
    }

    val libs = WebKitGtkDriver.GtkLibs(gtk, wk, glib, gobj, gio, if (withSoup) soup else null, isGtk4)
}
