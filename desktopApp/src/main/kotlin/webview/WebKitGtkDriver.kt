package io.gitlab.marcosfariasdev.tyba.desktop.webview

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import io.gitlab.marcosfariasdev.tyba.extensionapi.InterceptedRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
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
import java.net.URI
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

internal fun blockedNavigationText(rawUri: String): String {
    val host = runCatching { URI(rawUri).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: rawUri
    return "Blocked navigation outside extension domains: $host"
}

internal object WebKitGtkDriver {
    private const val WEBKIT_PROXY_MODE_CUSTOM = 2
    private const val WEBKIT_POLICY_NEW_WINDOW = 1
    private const val WEBKIT_LOAD_FINISHED = 3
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

    internal fun webKitProxyUri(command: HelperCommand): String = "http://${command.proxyUser}:${command.proxyPassword}@${command.proxyHost}:${command.proxyPort}"

    fun isAvailable(): Boolean = webKitLibraryCandidates().any { c -> canLoad(c.webkit) && canLoad(c.gtk) }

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
        val soup: SoupLib?,
        val isGtk4: Boolean,
    )

    fun run(command: HelperCommand): HelperResult {
        val stack = webKitLibraryCandidates().firstOrNull { canLoad(it.webkit) && canLoad(it.gtk) }
            ?: return HelperResult(ok = false, error = "WebKitGTK (webkitgtk-6.0 or webkit2gtk-4.1) is not installed")
        val libs = GtkLibs(
            gtk = Native.load(stack.gtk, GtkLib::class.java),
            wk = Native.load(stack.webkit, WebKitLib::class.java),
            glib = Native.load("glib-2.0", GLib::class.java),
            gobj = Native.load("gobject-2.0", GObjectLib::class.java),
            soup = runCatching { Native.load(stack.soup, SoupLib::class.java) }.getOrNull(),
            isGtk4 = stack.isGtk4,
        )
        return run(command, libs)
    }

    internal fun run(command: HelperCommand, libs: GtkLibs): HelperResult {
        val policy = command.toPolicy()
        val gtk = libs.gtk
        val wk = libs.wk
        val glib = libs.glib
        val gobj = libs.gobj
        val soup = libs.soup
        val isGtk4 = libs.isGtk4

        if (isGtk4) gtk.gtk_init() else gtk.gtk_init_check(0, Pointer.NULL)

        val storage = File(command.storageDir).apply { mkdirs() }
        val dataDir = File(storage, "data").apply { mkdirs() }.absolutePath
        val cacheDir = File(storage, "cache").apply { mkdirs() }.absolutePath

        val proxySettings = wk.webkit_network_proxy_settings_new(webKitProxyUri(command), null)
            ?: return HelperResult(ok = false, error = "Failed to create WebKitGTK proxy settings")
        val cookieManager: Pointer?
        val webView: Pointer
        val dataManager: Pointer
        if (isGtk4) {
            val session = wk.webkit_network_session_new(dataDir, cacheDir)
            wk.webkit_network_session_set_proxy_settings(session, WEBKIT_PROXY_MODE_CUSTOM, proxySettings)
            cookieManager = wk.webkit_network_session_get_cookie_manager(session)
            dataManager = wk.webkit_network_session_get_website_data_manager(session)
            webView = wk.webkit_web_view_new_with_network_session(session)
        } else {
            val context = wk.webkit_web_context_new()
            val dataMgr = wk.webkit_web_context_get_website_data_manager(context)
            wk.webkit_website_data_manager_set_network_proxy_settings(dataMgr, WEBKIT_PROXY_MODE_CUSTOM, proxySettings)
            cookieManager = wk.webkit_web_context_get_cookie_manager(context)
            dataManager = dataMgr
            webView = wk.webkit_web_view_new_with_context(context)
        }
        wk.webkit_network_proxy_settings_free(proxySettings)
        if (cookieManager != null) {
            wk.webkit_cookie_manager_set_persistent_storage(cookieManager, File(storage, "cookies.sqlite").absolutePath, COOKIE_PERSISTENT_SQLITE)
            seedSoupCookies(wk, soup, cookieManager, policy, command.cookies)
        }
        if (command.intercept.isNotEmpty()) {
            val contentManager = wk.webkit_web_view_get_user_content_manager(webView)
            val userScript = wk.webkit_user_script_new(
                interceptHookScript(command),
                WEBKIT_USER_CONTENT_INJECT_TOP_FRAME,
                WEBKIT_USER_SCRIPT_INJECT_AT_DOCUMENT_START,
                Pointer.NULL,
                Pointer.NULL,
            )
            if (contentManager != null && userScript != null) {
                wk.webkit_user_content_manager_add_script(contentManager, userScript)
            }
        }

        val loop = glib.g_main_loop_new(Pointer.NULL, 0)
        val resultRef = AtomicReference<HelperResult?>(null)
        val intercepted = Collections.synchronizedList(mutableListOf<InterceptedRequest>())
        val visitedHosts = Collections.synchronizedSet(mutableSetOf<String>())
        runCatching { URI(command.url).host }.getOrNull()?.takeIf { it.isNotBlank() }?.let { visitedHosts += it }

        val finishWith: (HelperResult) -> Unit = { res ->
            if (resultRef.compareAndSet(null, res)) {
                glib.g_main_loop_quit(loop)
            }
        }

        // Keep strong references to JNA callbacks so GC never collects them while GTK holds pointers
        val callbacks = mutableListOf<Callback>()
        val blockedLabelRef = AtomicReference<Pointer?>(null)
        val reportBlocked: (String) -> Unit = { raw ->
            blockedLabelRef.get()?.let { label -> gtk.gtk_label_set_text(label, blockedNavigationText(raw)) }
        }
        val policyCb = PolicyCallback { _, decision, decisionType ->
            if (decisionType == WEBKIT_POLICY_NEW_WINDOW) {
                wk.webkit_policy_decision_ignore(decision)
                return@PolicyCallback 1
            }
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
        }.also { callbacks += it }
        gobj.g_signal_connect_data(webView, "decide-policy", policyCb, Pointer.NULL, Pointer.NULL, 0)

        val resourceCb = ResourceLoadCallback { _, _, request ->
            val uri = wk.webkit_uri_request_get_uri(request) ?: return@ResourceLoadCallback
            val method = runCatching { wk.webkit_uri_request_get_http_method(request) }.getOrNull()
            appendInterceptedRequest(intercepted, policy, command.intercept, uri, method) {
                readRequestHeaders(wk, soup, request)
            }
        }.also { callbacks += it }
        gobj.g_signal_connect_data(webView, "resource-load-started", resourceCb, Pointer.NULL, Pointer.NULL, 0)

        val extracted = AtomicBoolean(false)
        val extractScript = extractPageScript(command.script, webViewScriptStateKey())
        val finishExtraction: () -> Unit = {
            if (extracted.compareAndSet(false, true)) {
                fun evaluateExtraction() {
                    if (resultRef.get() != null) return
                    evalJs(wk, webView, extractScript, callbacks) { jsonStr ->
                        if (resultRef.get() != null) return@evalJs
                        if (jsonStr == WEBVIEW_SCRIPT_PENDING) {
                            val pollCb = TimeoutCallback { _ ->
                                if (resultRef.get() == null) evaluateExtraction()
                                if (resultRef.get() == null) 1 else 0
                            }.also { callbacks += it }
                            glib.g_timeout_add(SCRIPT_POLL_MILLIS, pollCb, Pointer.NULL)
                            return@evalJs
                        }
                        val parsed = runCatching { helperJson.decodeFromString(WebViewPagePayload.serializer(), jsonStr.orEmpty()) }.getOrNull()
                        val cookies = readSoupCookies(wk, soup, glib, cookieManager, policy, visitedHosts)
                        val merged = mergeInterceptedRequests(intercepted.toList(), parsed?.intercepted.orEmpty())
                        finishWith(
                            HelperResult(
                                ok = true,
                                url = parsed?.url?.takeIf { policy.isUrlAllowed(it) } ?: command.url,
                                html = parsed?.html.orEmpty(),
                                scriptResult = parsed?.scriptResult,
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
                } else {
                    val pollCb = TimeoutCallback { _ ->
                        evalJs(wk, webView, selectorPollScript(selector), callbacks) { res ->
                            if (res == "true") finishExtraction()
                        }
                        if (resultRef.get() == null) 1 else 0
                    }.also { callbacks += it }
                    glib.g_timeout_add(150, pollCb, Pointer.NULL)
                }
            }
        }.also { callbacks += it }
        gobj.g_signal_connect_data(webView, "load-changed", loadChangedCb, Pointer.NULL, Pointer.NULL, 0)

        if (command.mode == "interactive") {
            val window = gtk.gtk_window_new(0)
            gtk.gtk_window_set_title(window, command.title)
            gtk.gtk_window_set_default_size(window, 1024, 720)
            val box = gtk.gtk_box_new(1, 0)
            val bar = gtk.gtk_box_new(0, 6)
            val statusLabel = gtk.gtk_label_new("")
            blockedLabelRef.set(statusLabel)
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
                val button = gtk.gtk_button_new_with_label(label)
                val cb = ClickedCallback { _, _ -> action() }.also { callbacks += it }
                gobj.g_signal_connect_data(button, "clicked", cb, Pointer.NULL, Pointer.NULL, 0)
                addChild(bar, button, hExpand = false, vExpand = false)
            }
            val finishInteractive: () -> Unit = {
                evalJs(wk, webView, "navigator.userAgent || ''", callbacks) { ua ->
                    val cookies = readSoupCookies(wk, soup, glib, cookieManager, policy, visitedHosts)
                    finishWith(HelperResult(ok = true, url = command.url, cookies = cookies, userAgent = ua, cancelled = false))
                }
            }
            val clearFinishedCb = AsyncReadyCallback { _, _, _ ->
                if (resultRef.get() == null) wk.webkit_web_view_reload(webView)
            }.also { callbacks += it }
            addChild(bar, statusLabel, hExpand = true, vExpand = false)
            addButton("Back") { wk.webkit_web_view_go_back(webView) }
            addButton("Reload") { wk.webkit_web_view_reload(webView) }
            addButton("Clear cookies") {
                val allTypes = if (isGtk4) WEBKIT_WEBSITE_DATA_ALL_GTK4 else WEBKIT_WEBSITE_DATA_ALL_GTK3
                wk.webkit_website_data_manager_clear(dataManager, allTypes, 0L, Pointer.NULL, clearFinishedCb, Pointer.NULL)
            }
            addButton("Done") { finishInteractive() }
            addChild(box, bar, hExpand = false, vExpand = false)
            addChild(box, webView, hExpand = true, vExpand = true)
            if (isGtk4) {
                gtk.gtk_window_set_child(window, box)
                val closeCb = CloseRequestCallback { _, _ ->
                    finishWith(HelperResult(ok = true, cancelled = true))
                    0
                }.also { callbacks += it }
                gobj.g_signal_connect_data(window, "close-request", closeCb, Pointer.NULL, Pointer.NULL, 0)
                gtk.gtk_window_present(window)
            } else {
                gtk.gtk_container_add(window, box)
                val deleteCb = DeleteEventCallback { _, _ ->
                    finishWith(HelperResult(ok = true, cancelled = true))
                    0
                }.also { callbacks += it }
                gobj.g_signal_connect_data(window, "delete-event", deleteCb, Pointer.NULL, Pointer.NULL, 0)
                gtk.gtk_widget_show_all(window)
            }
        }

        val timeoutMs = command.timeoutMillis
        if (timeoutMs != null && command.mode == "headless") {
            val timeoutCb = TimeoutCallback { _ ->
                finishWith(HelperResult(ok = false, error = "WebKitGTK load timed out after ${timeoutMs}ms"))
                0
            }.also { callbacks += it }
            glib.g_timeout_add(timeoutMs.toInt().coerceAtLeast(1), timeoutCb, Pointer.NULL)
        }

        val request = wk.webkit_uri_request_new(command.url)
        if (request == null) return HelperResult(ok = false, error = "WebKitGTK failed to create the request")
        if (command.headers.isNotEmpty()) {
            val headers = wk.webkit_uri_request_get_http_headers(request)
            if (soup == null || headers == null) {
                return HelperResult(ok = false, error = "WebKitGTK cannot apply request headers without libsoup")
            }
            for ((name, value) in command.headers) soup.soup_message_headers_replace(headers, name, value)
        }
        wk.webkit_web_view_load_request(webView, request)
        glib.g_main_loop_run(loop)
        glib.g_main_loop_unref(loop)
        return resultRef.get() ?: HelperResult(ok = false, error = "WebKitGTK exited without a result")
    }

    private fun evalJs(wk: WebKitLib, webView: Pointer, script: String, callbacks: MutableList<Callback>, onResult: (String?) -> Unit) {
        val cb = AsyncReadyCallback { _, res, _ ->
            val value = runCatching { wk.webkit_web_view_evaluate_javascript_finish(webView, res, Pointer.NULL) }.getOrNull()
            val text = if (value != null && value != Pointer.NULL) wk.jsc_value_to_string(value) else null
            onResult(text)
        }.also { callbacks += it }
        wk.webkit_web_view_evaluate_javascript(webView, script, -1, Pointer.NULL, Pointer.NULL, Pointer.NULL, cb, Pointer.NULL)
    }

    private fun seedSoupCookies(wk: WebKitLib, soup: SoupLib?, cookieManager: Pointer, policy: WebViewPolicy, cookies: List<WebViewCookie>) {
        if (soup == null) return
        for (c in cookies) {
            if (!policy.isCookieAllowed(c)) continue
            val parsed = soup.soup_cookie_parse(formatSetCookie(c), Pointer.NULL) ?: continue
            wk.webkit_cookie_manager_add_cookie(cookieManager, parsed, Pointer.NULL, Pointer.NULL, Pointer.NULL)
            soup.soup_cookie_free(parsed)
        }
    }

    private fun readSoupCookies(
        wk: WebKitLib,
        soup: SoupLib?,
        glib: GLib,
        cookieManager: Pointer?,
        policy: WebViewPolicy,
        visitedHosts: Collection<String>,
    ): List<WebViewCookie> {
        if (soup == null || cookieManager == null) return emptyList()
        val origins = (policy.domains + visitedHosts).distinct().filter { policy.isHostAllowed(it) }.map { "https://$it" }
        val result = LinkedHashMap<Triple<String, String, String>, WebViewCookie>()
        for (uri in origins) {
            val done = AtomicBoolean(false)
            val listPtr = AtomicReference<Pointer?>(null)
            val cb = AsyncReadyCallback { _, res, _ ->
                listPtr.set(runCatching { wk.webkit_cookie_manager_get_cookies_finish(cookieManager, res, Pointer.NULL) }.getOrNull())
                done.set(true)
            }
            wk.webkit_cookie_manager_get_cookies(cookieManager, uri, Pointer.NULL, cb, Pointer.NULL)
            val deadline = System.currentTimeMillis() + 1_000L
            while (!done.get() && System.currentTimeMillis() < deadline) {
                glib.g_main_context_iteration(Pointer.NULL, 0)
            }
            var node = listPtr.get()
            while (node != null && node != Pointer.NULL) {
                val sc = node.getPointer(0)
                if (sc != null && sc != Pointer.NULL) {
                    val name = soup.soup_cookie_get_name(sc).orEmpty()
                    val value = soup.soup_cookie_get_value(sc).orEmpty()
                    val dom = soup.soup_cookie_get_domain(sc).orEmpty().trimStart('.')
                    val path = soup.soup_cookie_get_path(sc).orEmpty().ifEmpty { "/" }
                    val secure = soup.soup_cookie_get_secure(sc) != 0
                    val httpOnly = soup.soup_cookie_get_http_only(sc) != 0
                    val c = WebViewCookie(name, value, dom, path, null, secure, httpOnly)
                    if (policy.isCookieAllowed(c)) result[Triple(name, dom, path)] = c
                    soup.soup_cookie_free(sc)
                }
                node = node.getPointer(Native.POINTER_SIZE.toLong())
            }
            listPtr.get()?.let { glib.g_list_free(it) }
        }
        return result.values.toList()
    }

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
        runCatching { soup.soup_message_headers_foreach(headers, callback, Pointer.NULL) }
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

    internal fun interface ClickedCallback : Callback {
        fun invoke(button: Pointer?, userData: Pointer?)
    }

    internal fun interface CloseRequestCallback : Callback {
        fun invoke(window: Pointer?, userData: Pointer?): Int
    }

    internal fun interface DeleteEventCallback : Callback {
        fun invoke(window: Pointer?, event: Pointer?): Int
    }

    @Suppress("FunctionName")
    internal interface GtkLib : Library {
        fun gtk_init()
        fun gtk_init_check(argc: Int, argv: Pointer?): Int
        fun gtk_window_new(type: Int): Pointer
        fun gtk_window_set_title(window: Pointer, title: String)
        fun gtk_window_set_default_size(window: Pointer, width: Int, height: Int)
        fun gtk_window_set_child(window: Pointer, child: Pointer)
        fun gtk_window_present(window: Pointer)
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

    @Suppress("FunctionName")
    internal interface GLib : Library {
        fun g_main_loop_new(context: Pointer?, isRunning: Int): Pointer
        fun g_main_loop_run(loop: Pointer)
        fun g_main_loop_quit(loop: Pointer)
        fun g_main_loop_unref(loop: Pointer)
        fun g_main_context_iteration(context: Pointer?, mayBlock: Int): Int
        fun g_timeout_add(interval: Int, function: TimeoutCallback, data: Pointer?): Int
        fun g_list_free(list: Pointer)
    }

    @Suppress("FunctionName")
    internal interface GObjectLib : Library {
        fun g_signal_connect_data(instance: Pointer, detailedSignal: String, handler: Callback, data: Pointer?, destroyData: Pointer?, connectFlags: Int): Long
    }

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

    @Suppress("FunctionName", "LongParameterList")
    internal interface WebKitLib : Library {
        fun webkit_network_proxy_settings_new(defaultProxyUri: String, ignoreHosts: Array<String>?): Pointer?
        fun webkit_network_proxy_settings_free(settings: Pointer)
        fun webkit_network_session_new(dataDir: String, cacheDir: String): Pointer
        fun webkit_network_session_set_proxy_settings(session: Pointer, mode: Int, settings: Pointer)
        fun webkit_network_session_get_cookie_manager(session: Pointer): Pointer?
        fun webkit_network_session_get_website_data_manager(session: Pointer): Pointer
        fun webkit_website_data_manager_clear(manager: Pointer, types: Int, timespan: Long, cancellable: Pointer?, callback: AsyncReadyCallback?, userData: Pointer?)
        fun webkit_web_view_new_with_network_session(session: Pointer): Pointer
        fun webkit_web_context_new(): Pointer
        fun webkit_web_context_get_website_data_manager(context: Pointer): Pointer
        fun webkit_website_data_manager_set_network_proxy_settings(manager: Pointer, mode: Int, settings: Pointer)
        fun webkit_web_context_get_cookie_manager(context: Pointer): Pointer?
        fun webkit_web_view_new_with_context(context: Pointer): Pointer
        fun webkit_web_view_load_uri(webView: Pointer, uri: String)
        fun webkit_web_view_load_request(webView: Pointer, request: Pointer)
        fun webkit_uri_request_new(uri: String): Pointer?
        fun webkit_web_view_get_user_content_manager(webView: Pointer): Pointer?
        fun webkit_user_script_new(source: String, injectedFrames: Int, injectionTime: Int, allowList: Pointer?, blockList: Pointer?): Pointer?
        fun webkit_user_content_manager_add_script(manager: Pointer, script: Pointer)
        fun webkit_policy_decision_ignore(decision: Pointer?)
        fun webkit_navigation_policy_decision_get_navigation_action(decision: Pointer?): Pointer?
        fun webkit_navigation_action_get_request(action: Pointer?): Pointer?
        fun webkit_uri_request_get_uri(request: Pointer?): String?
        fun webkit_uri_request_get_http_method(request: Pointer?): String?
        fun webkit_uri_request_get_http_headers(request: Pointer?): Pointer?
        fun webkit_cookie_manager_set_persistent_storage(manager: Pointer, filename: String, storage: Int)
        fun webkit_cookie_manager_add_cookie(manager: Pointer, cookie: Pointer, cancellable: Pointer?, callback: Pointer?, userData: Pointer?)
        fun webkit_cookie_manager_get_cookies(manager: Pointer, uri: String, cancellable: Pointer?, callback: AsyncReadyCallback, userData: Pointer?)
        fun webkit_cookie_manager_get_cookies_finish(manager: Pointer, result: Pointer?, error: Pointer?): Pointer?
        fun webkit_web_view_go_back(webView: Pointer)
        fun webkit_web_view_reload(webView: Pointer)
        fun webkit_web_view_evaluate_javascript(webView: Pointer, script: String, length: Long, worldName: Pointer?, sourceUri: Pointer?, cancellable: Pointer?, callback: AsyncReadyCallback, userData: Pointer?)
        fun webkit_web_view_evaluate_javascript_finish(webView: Pointer, result: Pointer?, error: Pointer?): Pointer?
        fun jsc_value_to_string(value: Pointer): String?
    }
}
