package io.gitlab.marcosfariasdev.tyba.ios

import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewRequest
import io.gitlab.marcosfariasdev.tyba.ios.webview.IosWebViewBackend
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
import okio.use
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val SITE = "example.org"
private const val OTHER_SITE = "https://www.iana.org/"
private val POLL = 10.milliseconds
private val ARRIVING = 50.milliseconds
private val SHOWN = 2.seconds
private val WINDOW = 20.seconds

/** Sets a cookie, then says of each address whether a request for it left the page: a refused one fails at once, whatever is at the address. */
private fun script(addresses: List<String>) = """
    (async () => {
      const before = document.cookie;
      document.cookie = "proof=1; Secure; Path=/; Max-Age=600";
      const answers = [];
      for (const address of [${addresses.joinToString { "\"$it\"" }}]) {
        try { await fetch(address, { mode: "no-cors" }); answers.push("loaded " + address); } catch (_) { answers.push("refused"); }
      }
      const frame = document.body.appendChild(document.createElement("iframe"));
      for (const page of [window, frame.contentWindow]) {
        for (const name of ["RTCPeerConnection", "webkitRTCPeerConnection", "WebTransport"]) if (page[name]) answers.push(name);
      }
      const video = document.body.appendChild(document.createElement("video"));
      answers.push(await new Promise((played) => {
        video.onerror = () => played("silent");
        video.onloadedmetadata = () => played("played");
        setTimeout(() => played("waited"), 5000);
        video.src = "https://$SITE/a.m3u8";
        video.load();
      }));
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
    }.use { proxy -> IosWebViewBackend.loadHeadless(policy, proxy, WebViewRequest(url, script = script), cookies, dataDir() / "proof-webview") }

    val blocked = refused + local + OTHER_SITE
    val first = load("https://$SITE/", script = script(blocked))
    println("proof: web view url=${first.result.url} script=${first.result.scriptResult} cookies=${first.cookies.map { it.name }} dialed=$dialed agent=${first.userAgent}")
    check("Example Domain" in first.result.html) { "the page did not load: ${first.result.html.take(200)}" }
    check(SITE in dialed) { "the page went around the proxy" }
    check(first.result.scriptResult == "|" + (blocked.map { "refused" } + "silent" + "refused").joinToString(",")) { "the page reached an address it may not: ${first.result.scriptResult}" }
    val cookie = first.cookies.single { it.name == "proof" }
    check(cookie.domain == SITE && cookie.secure && cookie.expiresAtMillis != null) { "the cookie came back as $cookie" }

    // why: a value may hold what looks like the start of another cookie
    val hidden = cookie.copy(name = "hidden", value = "a,b=c", httpOnly = true)
    val second = load("https://$SITE/", listOf(cookie, hidden), "document.cookie")
    check(second.result.scriptResult == "proof=1") { "the page sees ${second.result.scriptResult}" }
    check(second.cookies.single { it.name == "hidden" }.let { it.value == hidden.value && it.httpOnly }) { "the cookies came back as ${second.cookies}" }
    val empty = load("https://$SITE/", script = "document.cookie").result.scriptResult
    check(empty == "") { "a cookie stayed from another load: $empty" }

    proveWindowCloses(policy, proxies, network)
    for (url in refused + local + OTHER_SITE) checkNotNull(refusalOf { load(url) }) { "$url opened" }
}

/** A sign-in window goes away with whoever asked for it, also while it is still coming in. */
private suspend fun proveWindowCloses(policy: WebViewPolicy, proxies: LoopbackProxies, network: AppNetwork) {
    val under = checkNotNull(topController()) { "the app has no screen" }
    for (wait in listOf(ARRIVING, SHOWN)) {
        coroutineScope {
            val window = launch {
                WebViewProxy(policy, proxies) { host, port -> network.dialWebViewUpstream(host, port) }.use { proxy ->
                    IosWebViewBackend.openInteractive(policy, proxy, "https://$SITE/", "Proof", emptyList(), dataDir() / "proof-webview")
                }
            }
            withTimeout(WINDOW) { while (topController() == under) delay(POLL) }
            delay(wait)
            window.cancelAndJoin()
        }
        check(topController() == under) { "the sign-in window stayed" }
    }
}
