@file:OptIn(ExperimentalNativeApi::class, NativeRuntimeApi::class)

package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.ios.webview.IosWebViewBackend
import io.gitlab.marcosfariasdev.tyba.ios.webview.WebPage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.concurrentSet
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewLoadOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.dialWebViewUpstream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackProxies
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okio.use
import platform.UIKit.UIDevice
import platform.UIKit.UINavigationController
import platform.WebKit.WKWebView
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.ref.WeakReference
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val SITE = "example.org"
private const val OTHER_SITE = "https://www.iana.org/"
private val POLL = 10.milliseconds
private val ARRIVING = 50.milliseconds
private val SHOWN = 2.seconds
private val WINDOW = 20.seconds

private val GONE = 20.seconds
private val COLLECTING = 250.milliseconds
private const val OWN_SOCKETS = """["RTCPeerConnection", "webkitRTCPeerConnection", "WebTransport"]"""

/**
 * Sets a cookie, then says of each of [addresses] whether a request for it left the page: a refused one fails at once, whatever is at the address.
 * It then looks for what opens sockets of its own in the page, in an empty frame and in a worker, and plays a sound that needs no network and a
 * playlist written in the page for each of [hosts]: the system's player would fetch what that one names by itself.
 */
private fun script(addresses: List<String>, hosts: List<String>) = """
    (async () => {
      const before = document.cookie;
      document.cookie = "proof=1; Secure; Path=/; Max-Age=600";
      const answers = [];
      for (const address of [${addresses.joinToString { "\"$it\"" }}]) {
        try { await fetch(address, { mode: "no-cors" }); answers.push("loaded " + address); } catch (_) { answers.push("refused"); }
      }
      const frame = document.body.appendChild(document.createElement("iframe"));
      for (const page of [window, frame.contentWindow]) {
        for (const name of $OWN_SOCKETS) if (page[name]) answers.push(name);
      }
      const code = 'postMessage($OWN_SOCKETS.filter((name) => self[name]).join())';
      answers.push(await new Promise((told) => {
        const worker = new Worker(URL.createObjectURL(new Blob([code])));
        worker.onmessage = (message) => told("worker:" + message.data);
        worker.onerror = () => told("no worker");
        setTimeout(() => told("no answer"), 5000);
      }));
      const number = (value, size) => String.fromCharCode(...Array.from({ length: size }, (_, i) => (value >> (8 * i)) & 255));
      const sound = "RIFF" + number(1036, 4) + "WAVEfmt " + number(16, 4) + number(1, 2) + number(1, 2) + number(8000, 4) + number(8000, 4) +
        number(1, 2) + number(8, 2) + "data" + number(1000, 4) + String.fromCharCode(128).repeat(1000);
      const playlist = (host) => ["#EXTM3U", "#EXT-X-TARGETDURATION:10", "#EXTINF:10,", host + "a.ts", "#EXT-X-ENDLIST", ""].join(String.fromCharCode(10));
      const media = ["data:audio/wav;base64," + btoa(sound)];
      for (const host of [${hosts.joinToString { "\"$it\"" }}]) media.push("data:application/vnd.apple.mpegurl;base64," + btoa(playlist(host)));
      for (const address of media) {
        for (const player of [new Audio(), document.body.appendChild(document.createElement("video"))]) {
          answers.push(await new Promise((played) => {
            player.onerror = () => played("silent");
            player.onloadedmetadata = () => played("played");
            setTimeout(() => played("waited"), 5000);
            player.src = address;
            player.load();
          }));
        }
      }
      // a simulator has no camera, so this only proves that nothing asks the person for one
      const camera = navigator.mediaDevices ? await Promise.race([
        navigator.mediaDevices.getUserMedia({ video: true }).then(() => "camera", () => "refused"),
        new Promise((asked) => setTimeout(() => asked("asked"), 5000)),
      ]) : "refused";
      answers.push(camera);
      return before + "|" + answers.join();
    })()
""".trimIndent()

/**
 * A page loads through the proxy, keeps its cookies for the next load only when the app hands them over, and asks for nothing but its extension's sites.
 * [refused] are addresses of names that lead to this machine; the script counts who connects to them, and to their port on this machine's own address.
 */
internal suspend fun proveWebView(network: AppNetwork, proxies: LoopbackProxies, refused: List<String>) {
    val names = refused.map { it.substringAfter("://").substringBefore('/').substringBefore(':') }
    val local = refused.map { url -> "https://127.0.0.1:" + url.substringAfterLast(':') }
    val policy = WebViewPolicy("proof", listOf(SITE) + names, exactHosts = listOf("127.0.0.1"))
    val dialed = concurrentSet<String>()
    suspend fun load(url: String, cookies: List<WebViewCookie> = emptyList(), script: String? = null): WebViewLoadOutcome = WebViewProxy(policy, proxies) { host, port ->
        dialed += host
        network.dialWebViewUpstream(host, port)
    }.use { proxy -> IosWebViewBackend().loadHeadless(policy, proxy, WebViewRequest(url, script = script), cookies, dataDir() / "proof-webview") }

    val blocked = refused + local + OTHER_SITE
    val first = load("https://$SITE/", script = script(blocked, refused))
    println("proof: web view on iOS ${UIDevice.currentDevice.systemVersion} url=${first.result.url} script=${first.result.scriptResult} cookies=${first.cookies.map { it.name }} dialed=$dialed agent=${first.userAgent}")
    check("Example Domain" in first.result.html) { "the page did not load: ${first.result.html.take(200)}" }
    check(SITE in dialed) { "the page went around the proxy" }
    check(first.result.scriptResult == "|" + (blocked.map { "refused" } + "worker:" + List(2 * (1 + refused.size)) { "silent" } + "refused").joinToString(",")) { "the page reached an address it may not: ${first.result.scriptResult}" }
    val cookie = first.cookies.single { it.name == "proof" }
    check(cookie.domain == SITE && cookie.secure && cookie.expiresAtMillis != null) { "the cookie came back as $cookie" }

    // why: a value may hold what looks like the start of another cookie
    val hidden = cookie.copy(name = "hidden", value = "a,b=c", httpOnly = true)
    val second = load("https://$SITE/", listOf(cookie, hidden), "document.cookie")
    check(second.result.scriptResult == "proof=1") { "the page sees ${second.result.scriptResult}" }
    check(second.cookies.single { it.name == "hidden" }.let { it.value == hidden.value && it.httpOnly }) { "the cookies came back as ${second.cookies}" }
    val empty = load("https://$SITE/", script = "document.cookie").result.scriptResult
    check(empty == "") { "a cookie stayed from another load: $empty" }

    proveGone("a closed page", openAndClose(policy, proxies, network))
    proveWindowCloses(policy, proxies, network)
    for (url in refused + local + OTHER_SITE) checkNotNull(refusalOf { load(url) }) { "$url opened" }
}

/** Loads a page, closes it and returns what is left of it. */
private suspend fun openAndClose(policy: WebViewPolicy, proxies: LoopbackProxies, network: AppNetwork): WeakReference<WKWebView> = WebViewProxy(policy, proxies) { host, port -> network.dialWebViewUpstream(host, port) }.use { proxy ->
    val page = WebPage.open(policy, proxy, emptyList())
    try {
        page.start("https://$SITE/")
        page.loaded()
        WeakReference(page.view)
    } finally {
        page.close()
    }
}

/** A page that stays would keep its process and its cookies until the app ends. */
private suspend fun proveGone(what: String, page: WeakReference<WKWebView>) {
    val gone = withTimeoutOrNull(GONE) {
        while (!page.isEmpty()) {
            GC.collect()
            delay(COLLECTING)
        }
        true
    }
    check(gone == true) { "$what stayed in memory" }
}

// why: a look at the page holds it for as long as the function that looks, so one in the loop would keep it from every collection there
private fun WeakReference<WKWebView>.isEmpty(): Boolean = value == null

/** The page of the sign-in window on the screen. */
private fun shownPage(): WeakReference<WKWebView> = WeakReference(checkNotNull((topController() as? UINavigationController)?.topViewController?.view as? WKWebView) { "the window shows no page" })

/** A sign-in window goes away with whoever asked for it, also while it is still coming in. */
private suspend fun proveWindowCloses(policy: WebViewPolicy, proxies: LoopbackProxies, network: AppNetwork) {
    val under = checkNotNull(topController()) { "the app has no screen" }
    for (wait in listOf(ARRIVING, SHOWN)) {
        val page = coroutineScope {
            val window = launch {
                WebViewProxy(policy, proxies) { host, port -> network.dialWebViewUpstream(host, port) }.use { proxy ->
                    IosWebViewBackend().openInteractive(policy, proxy, "https://$SITE/", "Proof", emptyList(), dataDir() / "proof-webview")
                }
            }
            withTimeout(WINDOW) { while (topController() == under) delay(POLL) }
            delay(wait)
            shownPage().also { window.cancelAndJoin() }
        }
        check(topController() == under) { "the sign-in window stayed" }
        proveGone("the page of a closed window", page)
    }
}
