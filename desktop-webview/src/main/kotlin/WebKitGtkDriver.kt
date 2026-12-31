package io.gitlab.marcosfariasdev.tyba.desktop.webview

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPT_HEADERS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPT_HEADER_NAME_CHARS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MAX_WEBVIEW_INTERCEPT_HEADER_VALUE_CHARS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WEBVIEW_SCRIPT_PENDING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPagePayload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.appendInterceptedRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.boundedInterceptedRequests
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.formatSetCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.mergeInterceptedRequests
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewScriptStateKey
import java.io.File
import java.lang.ref.Reference
import java.net.URI
import java.util.Collections
import java.util.concurrent.TimeUnit

internal fun blockedNavigationText(rawUri: String): String {
    val host = runCatching { URI(rawUri).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: rawUri
    return "Blocked navigation outside extension domains: $host"
}

internal object WebKitGtkDriver {
    private const val WEBKIT_PROXY_MODE_CUSTOM = 2
    private const val WEBKIT_POLICY_NAVIGATION_ACTION = 0
    private const val WEBKIT_POLICY_NEW_WINDOW = 1
    private const val WEBKIT_LOAD_FINISHED = 3
    private const val WEBKIT_CREDENTIAL_PERSISTENCE_FOR_SESSION = 1
    private const val COOKIE_PERSISTENT_SQLITE = 1
    private const val WEBKIT_WEBSITE_DATA_ALL_GTK4 = 4095
    private const val WEBKIT_WEBSITE_DATA_ALL_GTK3 = 16383
    private const val SCRIPT_POLL_MILLIS = 50
    private const val WEBKIT_USER_CONTENT_INJECT_TOP_FRAME = 1
    private const val WEBKIT_USER_SCRIPT_INJECT_AT_DOCUMENT_START = 0

    internal data class GtkStack(val webkit: String, val gtk: String, val soup: String, val isGtk4: Boolean)

    internal fun webKitLibraryCandidates(): List<GtkStack> = listOf(
        GtkStack("webkitgtk-6.0", "gtk-4", "soup-3.0", isGtk4 = true),
        GtkStack("webkit2gtk-4.1", "gtk-3", "soup-3.0", isGtk4 = false),
    )

    // why: with the login in this address libsoup sends the first plain http request again for the proxy's own address instead of the
    // page's (authenticate_auth in its soup-auth-manager.c), so the "authenticate" signal gives the login
    internal fun webKitProxyUri(command: HelperCommand): String = "http://${command.proxyHost}:${command.proxyPort}"

    /** What this system lacks to run the driver, or null when nothing. */
    fun missing(canLoad: (String) -> Boolean = ::canLoad): String? = if (webKitLibraryCandidates().any { c -> canLoad(c.webkit) && canLoad(c.gtk) }) null else "WebKitGTK (webkitgtk-6.0 or webkit2gtk-4.1) is not installed"

    private fun canLoad(name: String): Boolean = runCatching {
        NativeLibrary.getInstance(name)
        true
    }.getOrDefault(false)

    /** The native libraries one run drives; tests pass fakes, the helper the loaded GTK stack. */
    internal class GtkLibs(
        val gtk: GtkLib,
        val wk: WebKitLib,
        val glib: GLib,
        val gobj: GObjectLib,
        val gio: Gio,
        val soup: SoupLib?,
        val isGtk4: Boolean,
    )

    fun run(command: HelperCommand): HelperResult {
        val stack = webKitLibraryCandidates().firstOrNull { canLoad(it.webkit) && canLoad(it.gtk) }
            ?: return HelperResult(ok = false, error = missing())
        val libs = GtkLibs(
            gtk = Native.load(stack.gtk, GtkLib::class.java),
            wk = Native.load(stack.webkit, WebKitLib::class.java),
            glib = Native.load("glib-2.0", GLib::class.java),
            gobj = Native.load("gobject-2.0", GObjectLib::class.java),
            gio = Native.load("gio-2.0", Gio::class.java),
            soup = runCatching { Native.load(stack.soup, SoupLib::class.java) }.getOrNull(),
            isGtk4 = stack.isGtk4,
        )
        return run(command, libs)
    }

    internal fun run(command: HelperCommand, libs: GtkLibs): HelperResult = GtkRequest(libs).use { request -> run(command, libs, request) }

    private fun run(command: HelperCommand, libs: GtkLibs, lifetime: GtkRequest): HelperResult {
        val policy = command.toPolicy()
        val gtk = libs.gtk
        val wk = libs.wk
        val glib = libs.glib
        val gobj = libs.gobj
        val soup = libs.soup
        val isGtk4 = libs.isGtk4

        if (isGtk4) {
            gtk.gtk_init()
        } else if (gtk.gtk_init_check(0, Pointer.NULL) == 0) {
            return HelperResult(ok = false, error = "WebKitGTK could not open the display")
        }

        val storage = File(command.storageDir).apply { mkdirs() }
        val dataDir = File(storage, "data").apply { mkdirs() }.absolutePath
        val cacheDir = File(storage, "cache").apply { mkdirs() }.absolutePath

        val proxySettings = wk.webkit_network_proxy_settings_new(webKitProxyUri(command), null)
            ?: return HelperResult(ok = false, error = "Failed to create WebKitGTK proxy settings")
        lifetime.release { wk.webkit_network_proxy_settings_free(proxySettings) }
        // why: WebKit looks each login it is asked for up in the system's keyring first, the proxy's included, and a load nobody watches cannot unlock it
        val headless = command.mode == "headless"
        val cookieManager: Pointer?
        val webView: Pointer
        val dataManager: Pointer
        if (isGtk4) {
            val session = lifetime.own(wk.webkit_network_session_new(dataDir, cacheDir))
            wk.webkit_network_session_set_proxy_settings(session, WEBKIT_PROXY_MODE_CUSTOM, proxySettings)
            if (headless) wk.webkit_network_session_set_persistent_credential_storage_enabled(session, 0)
            cookieManager = wk.webkit_network_session_get_cookie_manager(session)
            dataManager = wk.webkit_network_session_get_website_data_manager(session)
            webView = gobj.g_object_new(wk.webkit_web_view_get_type(), "network-session", session, null)
        } else {
            val dataMgr = lifetime.own(wk.webkit_website_data_manager_new("base-data-directory", dataDir, "base-cache-directory", cacheDir, null))
            val context = lifetime.own(wk.webkit_web_context_new_with_website_data_manager(dataMgr))
            wk.webkit_website_data_manager_set_network_proxy_settings(dataMgr, WEBKIT_PROXY_MODE_CUSTOM, proxySettings)
            if (headless) wk.webkit_website_data_manager_set_persistent_credential_storage_enabled(dataMgr, 0)
            cookieManager = wk.webkit_web_context_get_cookie_manager(context)
            dataManager = dataMgr
            webView = wk.webkit_web_view_new_with_context(context)
        }
        lifetime.ownWidget(webView)
        lifetime.webView = webView
        if (cookieManager != null) {
            wk.webkit_cookie_manager_set_persistent_storage(cookieManager, File(storage, "cookies.sqlite").absolutePath, COOKIE_PERSISTENT_SQLITE)
            seedSoupCookies(wk, soup, lifetime, cookieManager, policy, command.cookies)
        }
        val startScripts = listOfNotNull(command.intercept.takeIf { it.isNotEmpty() }?.let { interceptHookScript(command) }, initScriptOf(command))
        for (script in startScripts) {
            val contentManager = wk.webkit_web_view_get_user_content_manager(webView)
            val userScript = wk.webkit_user_script_new(
                script,
                WEBKIT_USER_CONTENT_INJECT_TOP_FRAME,
                WEBKIT_USER_SCRIPT_INJECT_AT_DOCUMENT_START,
                Pointer.NULL,
                Pointer.NULL,
            )
            if (userScript != null) {
                try {
                    if (contentManager != null) wk.webkit_user_content_manager_add_script(contentManager, userScript)
                } finally {
                    wk.webkit_user_script_unref(userScript)
                }
            }
        }

        val loop = glib.g_main_loop_new(Pointer.NULL, 0)
        lifetime.release { glib.g_main_loop_unref(loop) }
        var result: HelperResult? = null
        val intercepted = Collections.synchronizedList(mutableListOf<InterceptedRequest>())
        val visitedHosts = Collections.synchronizedSet(mutableSetOf<String>())
        runCatching { URI(command.url).host }.getOrNull()?.takeIf { it.isNotBlank() }?.let { visitedHosts += it }

        fun finishWith(value: HelperResult) {
            if (result == null) {
                result = value
                glib.g_main_loop_quit(loop)
            }
        }

        var blockedLabel: Pointer? = null
        fun reportBlocked(raw: String) {
            blockedLabel?.let { gtk.gtk_label_set_text(it, blockedNavigationText(raw)) }
        }
        val policyCb = PolicyCallback { _, decision, decisionType ->
            if (decisionType == WEBKIT_POLICY_NEW_WINDOW) {
                wk.webkit_policy_decision_ignore(decision)
                return@PolicyCallback 1
            }
            if (decisionType != WEBKIT_POLICY_NAVIGATION_ACTION) return@PolicyCallback 0
            val action = wk.webkit_navigation_policy_decision_get_navigation_action(decision)
            val req = if (action != null) wk.webkit_navigation_action_get_request(action) else null
            val uri = if (req != null) wk.webkit_uri_request_get_uri(req) else null
            if (uri != null && !policy.isBlankUrl(uri) && !policy.isUrlAllowed(uri)) {
                wk.webkit_policy_decision_ignore(decision)
                reportBlocked(uri)
                return@PolicyCallback 1
            }
            if (uri != null) runCatching { URI(uri).host }.getOrNull()?.takeIf { it.isNotBlank() }?.let { visitedHosts += it }
            0
        }
        lifetime.connect(webView, "decide-policy", policyCb)

        val resourceCb = ResourceLoadCallback { _, _, request ->
            val uri = wk.webkit_uri_request_get_uri(request) ?: return@ResourceLoadCallback
            val method = runCatching { wk.webkit_uri_request_get_http_method(request) }.getOrNull()
            appendInterceptedRequest(intercepted, policy, command.intercept, uri, method) {
                readRequestHeaders(wk, soup, request)
            }
        }
        lifetime.connect(webView, "resource-load-started", resourceCb)
        lifetime.connect(webView, "authenticate", proxyLoginCallback(wk, command))

        var extracted = false
        var waitingForSelector = false
        var selectorPending = false
        val extractScript = extractPageScript(command.script, webViewScriptStateKey())
        fun finishExtraction() {
            if (!extracted) {
                extracted = true
                fun evaluateExtraction() {
                    if (result != null) return
                    lifetime.evalJs(webView, extractScript) { jsonStr ->
                        if (result != null) return@evalJs
                        if (jsonStr == WEBVIEW_SCRIPT_PENDING) {
                            lifetime.timeout(SCRIPT_POLL_MILLIS) {
                                evaluateExtraction()
                                false
                            }
                            return@evalJs
                        }
                        val parsed = runCatching { helperJson.decodeFromString(WebViewPagePayload.serializer(), jsonStr.orEmpty()) }.getOrNull()
                        val cookies = readSoupCookies(wk, soup, lifetime, cookieManager, policy, visitedHosts) { result != null }
                        val merged = mergeInterceptedRequests(intercepted.toList(), parsed?.intercepted.orEmpty())
                        finishWith(
                            HelperResult(
                                ok = true,
                                url = parsed?.url?.takeIf { policy.isUrlAllowed(it) } ?: command.url,
                                html = parsed?.html.orEmpty(),
                                scriptResult = parsed?.scriptResult,
                                scriptError = parsed?.scriptError,
                                intercepted = boundedInterceptedRequests(merged, policy, command.intercept, command.captureResponseBody),
                                cookies = cookies,
                                userAgent = parsed?.userAgent,
                            ),
                        )
                    }
                }
                evaluateExtraction()
            }
        }

        val loadChangedCb = LoadChangedCallback { _, loadEvent ->
            if (loadEvent == WEBKIT_LOAD_FINISHED && command.mode == "headless") {
                val selector = command.waitForSelector
                if (selector.isNullOrBlank()) {
                    finishExtraction()
                } else if (!waitingForSelector) {
                    waitingForSelector = true
                    val pollScript = selectorPollScript(selector)
                    lifetime.timeout(150) {
                        if (result == null && !extracted && !selectorPending) {
                            selectorPending = true
                            lifetime.evalJs(webView, pollScript) { value ->
                                selectorPending = false
                                if (result == null && value == "true") finishExtraction()
                            }
                        }
                        result == null && !extracted
                    }
                }
            }
        }
        lifetime.connect(webView, "load-changed", loadChangedCb)

        if (command.mode == "interactive") {
            val window = if (isGtk4) gtk.gtk_window_new() else gtk.gtk_window_new(0)
            lifetime.ownWidget(window)
            var destroyed = false
            lifetime.release {
                if (!destroyed) {
                    if (isGtk4) gtk.gtk_window_destroy(window) else gtk.gtk_widget_destroy(window)
                }
            }
            lifetime.connect(
                window,
                "destroy",
                ClickedCallback { _, _ ->
                    destroyed = true
                    lifetime.webView = null
                    blockedLabel = null
                    finishWith(HelperResult(ok = true, cancelled = true))
                },
            )
            gtk.gtk_window_set_title(window, command.title)
            gtk.gtk_window_set_default_size(window, 1024, 720)
            val box = lifetime.ownWidget(gtk.gtk_box_new(1, 0))
            val bar = lifetime.ownWidget(gtk.gtk_box_new(0, 6))
            val statusLabel = lifetime.ownWidget(gtk.gtk_label_new(""))
            blockedLabel = statusLabel
            fun addChild(parent: Pointer, child: Pointer, hExpand: Boolean, vExpand: Boolean) {
                if (isGtk4) {
                    if (hExpand) gtk.gtk_widget_set_hexpand(child, 1)
                    if (vExpand) gtk.gtk_widget_set_vexpand(child, 1)
                    gtk.gtk_box_append(parent, child)
                } else {
                    val expand = if (hExpand || vExpand) 1 else 0
                    gtk.gtk_box_pack_start(parent, child, expand, expand, 0)
                }
            }
            fun addButton(label: String, action: () -> Unit) {
                val button = lifetime.ownWidget(gtk.gtk_button_new_with_label(label))
                val cb = ClickedCallback { _, _ -> action() }
                lifetime.connect(button, "clicked", cb)
                addChild(bar, button, hExpand = false, vExpand = false)
            }
            var finishing = false
            fun finishInteractive() {
                if (finishing || result != null) return
                finishing = true
                lifetime.evalJs(webView, "navigator.userAgent || ''") { ua ->
                    if (result == null) {
                        val cookies = readSoupCookies(wk, soup, lifetime, cookieManager, policy, visitedHosts) { result != null }
                        finishWith(HelperResult(ok = true, url = command.url, cookies = cookies, userAgent = ua))
                    }
                }
            }
            addChild(bar, statusLabel, hExpand = true, vExpand = false)
            addButton("Back") { wk.webkit_web_view_go_back(webView) }
            addButton("Reload") { wk.webkit_web_view_reload(webView) }
            addButton("Clear cookies") {
                val allTypes = if (isGtk4) WEBKIT_WEBSITE_DATA_ALL_GTK4 else WEBKIT_WEBSITE_DATA_ALL_GTK3
                lifetime.async(
                    { cancellable, callback -> wk.webkit_website_data_manager_clear(dataManager, allTypes, 0L, cancellable, callback, Pointer.NULL) },
                    { completed, active ->
                        val cleared = wk.webkit_website_data_manager_clear_finish(dataManager, completed, Pointer.NULL)
                        if (active && result == null && cleared != 0) wk.webkit_web_view_reload(webView)
                    },
                )
            }
            addButton("Done") { finishInteractive() }
            addChild(box, bar, hExpand = false, vExpand = false)
            addChild(box, webView, hExpand = true, vExpand = true)
            if (isGtk4) {
                gtk.gtk_window_set_child(window, box)
                val closeCb = CloseRequestCallback { _, _ ->
                    finishWith(HelperResult(ok = true, cancelled = true))
                    1
                }
                lifetime.connect(window, "close-request", closeCb)
                gtk.gtk_window_present(window)
            } else {
                gtk.gtk_container_add(window, box)
                val deleteCb = DeleteEventCallback { _, _ ->
                    finishWith(HelperResult(ok = true, cancelled = true))
                    1
                }
                lifetime.connect(window, "delete-event", deleteCb)
                gtk.gtk_widget_show_all(window)
            }
        }

        val timeoutMs = command.timeoutMillis
        if (timeoutMs != null && command.mode == "headless") {
            lifetime.timeout(timeoutMs.coerceIn(1, Int.MAX_VALUE.toLong()).toInt()) {
                finishWith(HelperResult(ok = false, error = "WebKitGTK load timed out after ${timeoutMs}ms"))
                false
            }
        }

        val request = wk.webkit_uri_request_new(command.url)
        if (request == null) return HelperResult(ok = false, error = "WebKitGTK failed to create the request")
        lifetime.own(request)
        if (command.headers.isNotEmpty()) {
            val headers = wk.webkit_uri_request_get_http_headers(request)
            if (soup == null || headers == null) {
                return HelperResult(ok = false, error = "WebKitGTK cannot apply request headers without libsoup")
            }
            for ((name, value) in command.headers) soup.soup_message_headers_replace(headers, name, value)
        }
        wk.webkit_web_view_load_request(webView, request)
        if (result == null) glib.g_main_loop_run(loop)
        return result ?: HelperResult(ok = false, error = "WebKitGTK exited without a result")
    }

    /** Gives the loopback proxy its login, and leaves the question of a site to WebKit. */
    private fun proxyLoginCallback(wk: WebKitLib, command: HelperCommand) = AuthenticateCallback { _, request, _ ->
        if (request == null || wk.webkit_authentication_request_is_for_proxy(request) == 0) return@AuthenticateCallback 0
        // why: the proxy takes its login the first time, so a second question comes from the site and has no better answer
        val credential = if (wk.webkit_authentication_request_is_retry(request) != 0) {
            null
        } else {
            wk.webkit_credential_new(command.proxyUser, command.proxyPassword, WEBKIT_CREDENTIAL_PERSISTENCE_FOR_SESSION)
        }
        if (credential == null) {
            wk.webkit_authentication_request_cancel(request)
        } else {
            wk.webkit_authentication_request_authenticate(request, credential)
            wk.webkit_credential_free(credential)
        }
        1
    }

    private class GtkRequest(private val libs: GtkLibs) : AutoCloseable {
        private val cleanup = ArrayDeque<() -> Unit>()
        private val signals = mutableListOf<Signal>()
        private val timeouts = mutableMapOf<Int, TimeoutCallback>()
        private val pending = mutableSetOf<AsyncReadyCallback>()
        private val cancellable by lazy { own(libs.gio.g_cancellable_new()) }
        private var closing = false
        var webView: Pointer? = null

        fun release(action: () -> Unit) {
            cleanup.addFirst(action)
        }

        fun own(pointer: Pointer): Pointer = pointer.also { release { libs.gobj.g_object_unref(it) } }

        fun ownWidget(pointer: Pointer): Pointer = own(libs.gobj.g_object_ref_sink(pointer))

        fun connect(instance: Pointer, name: String, callback: Callback) {
            val id = libs.gobj.g_signal_connect_data(instance, name, callback, Pointer.NULL, Pointer.NULL, 0)
            signals += Signal(instance, id, callback)
        }

        fun timeout(interval: Int, action: () -> Boolean) {
            var id = 0
            val callback = TimeoutCallback {
                if (action()) {
                    1
                } else {
                    timeouts.remove(id)
                    0
                }
            }
            id = libs.glib.g_timeout_add(interval, callback, Pointer.NULL)
            timeouts[id] = callback
        }

        fun async(start: (Pointer, AsyncReadyCallback) -> Unit, finish: (Pointer?, Boolean) -> Unit) {
            lateinit var callback: AsyncReadyCallback
            callback = AsyncReadyCallback { _, result, _ ->
                try {
                    finish(result, !closing)
                } finally {
                    pending.remove(callback)
                }
            }
            val token = cancellable
            pending += callback
            start(token, callback)
        }

        fun evalJs(webView: Pointer, script: String, onResult: (String?) -> Unit) = async(
            { cancellable, callback ->
                libs.wk.webkit_web_view_evaluate_javascript(webView, script, -1, Pointer.NULL, Pointer.NULL, cancellable, callback, Pointer.NULL)
            },
            { result, active ->
                val value = libs.wk.webkit_web_view_evaluate_javascript_finish(webView, result, Pointer.NULL)
                val text = value?.let {
                    try {
                        if (active) {
                            libs.wk.jsc_value_to_string(it)?.let { string ->
                                try {
                                    string.getString(0, "UTF-8")
                                } finally {
                                    libs.glib.g_free(string)
                                }
                            }
                        } else {
                            null
                        }
                    } finally {
                        libs.gobj.g_object_unref(it)
                    }
                }
                if (active) onResult(text)
            },
        )

        fun iterate() = libs.glib.g_main_context_iteration(Pointer.NULL, 0)

        fun freeList(list: Pointer) = libs.glib.g_list_free(list)

        override fun close() {
            closing = true
            try {
                timeouts.keys.forEach { libs.glib.g_source_remove(it) }
                signals.forEach {
                    if (libs.gobj.g_signal_handler_is_connected(it.instance, it.id) != 0) {
                        libs.gobj.g_signal_handler_disconnect(it.instance, it.id)
                    }
                }
                webView?.let { libs.wk.webkit_web_view_stop_loading(it) }
                if (pending.isNotEmpty()) {
                    libs.gio.g_cancellable_cancel(cancellable)
                    val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(250)
                    while (pending.isNotEmpty() && System.nanoTime() < deadline) {
                        if (iterate() == 0) Thread.sleep(1)
                    }
                    // A worker with unfinished callbacks must exit before it can enter a new GLib loop.
                    if (pending.isNotEmpty()) throw ExtensionRejected("WebKitGTK callbacks did not finish during cleanup")
                }
            } finally {
                cleanup.forEach { action -> runCatchingContained { action() } }
                Reference.reachabilityFence(this)
            }
        }

        private data class Signal(val instance: Pointer, val id: Long, val callback: Callback)
    }

    private fun seedSoupCookies(
        wk: WebKitLib,
        soup: SoupLib?,
        lifetime: GtkRequest,
        cookieManager: Pointer,
        policy: WebViewPolicy,
        cookies: List<WebViewCookie>,
    ) {
        if (soup == null) return
        for (c in cookies) {
            if (!policy.isCookieAllowed(c)) continue
            val parsed = soup.soup_cookie_parse(formatSetCookie(c), Pointer.NULL) ?: continue
            try {
                lifetime.async(
                    { cancellable, callback -> wk.webkit_cookie_manager_add_cookie(cookieManager, parsed, cancellable, callback, Pointer.NULL) },
                    { result, _ -> wk.webkit_cookie_manager_add_cookie_finish(cookieManager, result, Pointer.NULL) },
                )
            } finally {
                soup.soup_cookie_free(parsed)
            }
        }
    }

    private fun readSoupCookies(
        wk: WebKitLib,
        soup: SoupLib?,
        lifetime: GtkRequest,
        cookieManager: Pointer?,
        policy: WebViewPolicy,
        visitedHosts: Collection<String>,
        finished: () -> Boolean,
    ): List<WebViewCookie> {
        if (soup == null || cookieManager == null) return emptyList()
        val origins = (policy.domains + visitedHosts).distinct().filter { policy.isHostAllowed(it) }.map { "https://$it" }
        val cookies = LinkedHashMap<Triple<String, String, String>, WebViewCookie>()
        for (uri in origins) {
            if (finished()) break
            var done = false
            var accept = true
            lifetime.async(
                { cancellable, callback -> wk.webkit_cookie_manager_get_cookies(cookieManager, uri, cancellable, callback, Pointer.NULL) },
                { result, active ->
                    val list = wk.webkit_cookie_manager_get_cookies_finish(cookieManager, result, Pointer.NULL)
                    var node = list
                    try {
                        while (node != null) {
                            val nativeCookie = node.getPointer(0)
                            if (nativeCookie != null) {
                                try {
                                    if (active && accept) {
                                        val cookie = readCookie(soup, nativeCookie)
                                        if (policy.isCookieAllowed(cookie)) cookies[Triple(cookie.name, cookie.domain, cookie.path)] = cookie
                                    }
                                } finally {
                                    soup.soup_cookie_free(nativeCookie)
                                }
                            }
                            node = node.getPointer(Native.POINTER_SIZE.toLong())
                        }
                    } finally {
                        list?.let { lifetime.freeList(it) }
                        done = true
                    }
                },
            )
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1)
            while (!done && !finished() && System.nanoTime() < deadline) {
                if (lifetime.iterate() == 0) Thread.sleep(1)
            }
            accept = false
        }
        return cookies.values.toList()
    }

    private fun readCookie(soup: SoupLib, cookie: Pointer): WebViewCookie = WebViewCookie(
        soup.soup_cookie_get_name(cookie).orEmpty(),
        soup.soup_cookie_get_value(cookie).orEmpty(),
        soup.soup_cookie_get_domain(cookie).orEmpty().trimStart('.'),
        soup.soup_cookie_get_path(cookie).orEmpty().ifEmpty { "/" },
        null,
        soup.soup_cookie_get_secure(cookie) != 0,
        soup.soup_cookie_get_http_only(cookie) != 0,
    )

    private fun readRequestHeaders(wk: WebKitLib, soup: SoupLib?, request: Pointer?): Map<String, String> {
        if (soup == null || request == null) return emptyMap()
        val headers = runCatching { wk.webkit_uri_request_get_http_headers(request) }.getOrNull() ?: return emptyMap()
        val result = LinkedHashMap<String, String>()
        val callback = SoupHeaderCallback { name, value, _ ->
            if (result.size >= MAX_WEBVIEW_INTERCEPT_HEADERS) return@SoupHeaderCallback
            val headerName = name?.takeIf { it != Pointer.NULL }?.getString(0)?.trim()
            if (headerName.isNullOrEmpty() || headerName.length > MAX_WEBVIEW_INTERCEPT_HEADER_NAME_CHARS) return@SoupHeaderCallback
            val headerValue = value?.takeIf { it != Pointer.NULL }?.getString(0).orEmpty()
            if (headerValue.length > MAX_WEBVIEW_INTERCEPT_HEADER_VALUE_CHARS) return@SoupHeaderCallback
            result[headerName] = headerValue
        }
        val _ = runCatching { soup.soup_message_headers_foreach(headers, callback, Pointer.NULL) }
        return result
    }

    internal fun interface SoupHeaderCallback : Callback {
        fun invoke(name: Pointer?, value: Pointer?, userData: Pointer?)
    }

    internal fun interface PolicyCallback : Callback {
        fun invoke(webView: Pointer?, decision: Pointer?, decisionType: Int): Int
    }

    internal fun interface ResourceLoadCallback : Callback {
        fun invoke(webView: Pointer?, resource: Pointer?, request: Pointer?)
    }

    internal fun interface LoadChangedCallback : Callback {
        fun invoke(webView: Pointer?, loadEvent: Int)
    }

    internal fun interface AsyncReadyCallback : Callback {
        fun invoke(source: Pointer?, res: Pointer?, userData: Pointer?)
    }

    internal fun interface TimeoutCallback : Callback {
        fun invoke(userData: Pointer?): Int
    }

    internal fun interface AuthenticateCallback : Callback {
        fun invoke(webView: Pointer?, request: Pointer?, userData: Pointer?): Int
    }

    internal fun interface ClickedCallback : Callback {
        fun invoke(button: Pointer?, userData: Pointer?)
    }

    internal fun interface CloseRequestCallback : Callback {
        fun invoke(window: Pointer?, userData: Pointer?): Int
    }

    internal fun interface DeleteEventCallback : Callback {
        fun invoke(window: Pointer?, event: Pointer?): Int
    }

    // why: JNA binds by name, so these are GTK's C symbols
    @Suppress("FunctionName")
    internal interface GtkLib : Library {
        fun gtk_init()
        fun gtk_init_check(argc: Int, argv: Pointer?): Int
        fun gtk_window_new(): Pointer
        fun gtk_window_new(type: Int): Pointer
        fun gtk_window_set_title(window: Pointer, title: String)
        fun gtk_window_set_default_size(window: Pointer, width: Int, height: Int)
        fun gtk_window_set_child(window: Pointer, child: Pointer)
        fun gtk_window_present(window: Pointer)
        fun gtk_window_destroy(window: Pointer)
        fun gtk_widget_destroy(widget: Pointer)
        fun gtk_box_new(orientation: Int, spacing: Int): Pointer
        fun gtk_box_append(box: Pointer, child: Pointer)
        fun gtk_box_pack_start(box: Pointer, child: Pointer, expand: Int, fill: Int, padding: Int)
        fun gtk_button_new_with_label(label: String): Pointer
        fun gtk_label_new(text: String): Pointer
        fun gtk_label_set_text(label: Pointer, text: String)
        fun gtk_widget_set_vexpand(widget: Pointer, expand: Int)
        fun gtk_widget_set_hexpand(widget: Pointer, expand: Int)
        fun gtk_container_add(container: Pointer, widget: Pointer)
        fun gtk_widget_show_all(widget: Pointer)
    }

    // why: JNA binds by name, so these are GLib's C symbols
    @Suppress("FunctionName")
    internal interface GLib : Library {
        fun g_main_loop_new(context: Pointer?, isRunning: Int): Pointer
        fun g_main_loop_run(loop: Pointer)
        fun g_main_loop_quit(loop: Pointer)
        fun g_main_loop_unref(loop: Pointer)
        fun g_main_context_iteration(context: Pointer?, mayBlock: Int): Int
        fun g_timeout_add(interval: Int, function: TimeoutCallback, data: Pointer?): Int
        fun g_source_remove(id: Int): Int
        fun g_list_free(list: Pointer)
        fun g_free(pointer: Pointer)
    }

    // why: JNA binds by name, so these are GObject's C symbols
    @Suppress("FunctionName")
    internal interface GObjectLib : Library {
        fun g_object_new(type: NativeLong, firstProperty: String, vararg properties: Any?): Pointer
        fun g_object_ref_sink(instance: Pointer): Pointer
        fun g_object_unref(instance: Pointer)
        fun g_signal_handler_is_connected(instance: Pointer, id: Long): Int
        fun g_signal_handler_disconnect(instance: Pointer, id: Long)
        fun g_signal_connect_data(instance: Pointer, detailedSignal: String, handler: Callback, data: Pointer?, destroyData: Pointer?, connectFlags: Int): Long
    }

    // why: JNA binds by name, so these are GIO's C symbols
    @Suppress("FunctionName")
    internal interface Gio : Library {
        fun g_cancellable_new(): Pointer
        fun g_cancellable_cancel(cancellable: Pointer)
    }

    // why: JNA binds by name, so these are libsoup's C symbols
    @Suppress("FunctionName")
    internal interface SoupLib : Library {
        fun soup_cookie_parse(header: String, origin: Pointer?): Pointer?
        fun soup_cookie_free(cookie: Pointer)
        fun soup_cookie_get_name(cookie: Pointer): String?
        fun soup_cookie_get_value(cookie: Pointer): String?
        fun soup_cookie_get_domain(cookie: Pointer): String?
        fun soup_cookie_get_path(cookie: Pointer): String?
        fun soup_cookie_get_secure(cookie: Pointer): Int
        fun soup_cookie_get_http_only(cookie: Pointer): Int
        fun soup_message_headers_replace(headers: Pointer, name: String, value: String)
        fun soup_message_headers_foreach(headers: Pointer, callback: SoupHeaderCallback, userData: Pointer?)
    }

    // why: JNA binds by name, so these are WebKitGTK's C symbols with their C parameter lists
    @Suppress("FunctionName", "LongParameterList")
    internal interface WebKitLib : Library {
        fun webkit_network_proxy_settings_new(defaultProxyUri: String, ignoreHosts: Array<String>?): Pointer?
        fun webkit_network_proxy_settings_free(settings: Pointer)
        fun webkit_network_session_new(dataDir: String, cacheDir: String): Pointer
        fun webkit_network_session_set_proxy_settings(session: Pointer, mode: Int, settings: Pointer)
        fun webkit_network_session_set_persistent_credential_storage_enabled(session: Pointer, enabled: Int)
        fun webkit_network_session_get_cookie_manager(session: Pointer): Pointer?
        fun webkit_network_session_get_website_data_manager(session: Pointer): Pointer
        fun webkit_website_data_manager_clear(manager: Pointer, types: Int, timespan: Long, cancellable: Pointer?, callback: AsyncReadyCallback?, userData: Pointer?)
        fun webkit_website_data_manager_clear_finish(manager: Pointer, result: Pointer?, error: Pointer?): Int
        fun webkit_web_view_get_type(): NativeLong
        fun webkit_website_data_manager_new(firstOption: String, vararg options: Any?): Pointer
        fun webkit_web_context_new_with_website_data_manager(manager: Pointer): Pointer
        fun webkit_website_data_manager_set_network_proxy_settings(manager: Pointer, mode: Int, settings: Pointer)
        fun webkit_website_data_manager_set_persistent_credential_storage_enabled(manager: Pointer, enabled: Int)
        fun webkit_web_context_get_cookie_manager(context: Pointer): Pointer?
        fun webkit_web_view_new_with_context(context: Pointer): Pointer
        fun webkit_web_view_stop_loading(webView: Pointer)
        fun webkit_web_view_load_request(webView: Pointer, request: Pointer)
        fun webkit_uri_request_new(uri: String): Pointer?
        fun webkit_web_view_get_user_content_manager(webView: Pointer): Pointer?
        fun webkit_user_script_new(source: String, injectedFrames: Int, injectionTime: Int, allowList: Pointer?, blockList: Pointer?): Pointer?
        fun webkit_user_content_manager_add_script(manager: Pointer, script: Pointer)
        fun webkit_user_script_unref(script: Pointer)
        fun webkit_authentication_request_is_for_proxy(request: Pointer): Int
        fun webkit_authentication_request_is_retry(request: Pointer): Int
        fun webkit_authentication_request_authenticate(request: Pointer, credential: Pointer)
        fun webkit_authentication_request_cancel(request: Pointer)
        fun webkit_credential_new(username: String, password: String, persistence: Int): Pointer?
        fun webkit_credential_free(credential: Pointer)
        fun webkit_policy_decision_ignore(decision: Pointer?)
        fun webkit_navigation_policy_decision_get_navigation_action(decision: Pointer?): Pointer?
        fun webkit_navigation_action_get_request(action: Pointer?): Pointer?
        fun webkit_uri_request_get_uri(request: Pointer?): String?
        fun webkit_uri_request_get_http_method(request: Pointer?): String?
        fun webkit_uri_request_get_http_headers(request: Pointer?): Pointer?
        fun webkit_cookie_manager_set_persistent_storage(manager: Pointer, filename: String, storage: Int)
        fun webkit_cookie_manager_add_cookie(manager: Pointer, cookie: Pointer, cancellable: Pointer?, callback: AsyncReadyCallback, userData: Pointer?)
        fun webkit_cookie_manager_add_cookie_finish(manager: Pointer, result: Pointer?, error: Pointer?): Int
        fun webkit_cookie_manager_get_cookies(manager: Pointer, uri: String, cancellable: Pointer?, callback: AsyncReadyCallback, userData: Pointer?)
        fun webkit_cookie_manager_get_cookies_finish(manager: Pointer, result: Pointer?, error: Pointer?): Pointer?
        fun webkit_web_view_go_back(webView: Pointer)
        fun webkit_web_view_reload(webView: Pointer)
        fun webkit_web_view_evaluate_javascript(webView: Pointer, script: String, length: Long, worldName: Pointer?, sourceUri: Pointer?, cancellable: Pointer?, callback: AsyncReadyCallback, userData: Pointer?)
        fun webkit_web_view_evaluate_javascript_finish(webView: Pointer, result: Pointer?, error: Pointer?): Pointer?
        fun jsc_value_to_string(value: Pointer): Pointer?
    }
}
