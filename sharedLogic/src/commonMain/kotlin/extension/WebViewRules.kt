package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.isRelayableHost
import io.ktor.http.Url
import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * What a page of [policy] may ask for on an engine that goes past its proxy to this device's own addresses, as WKWebView does on iOS: the allowlist
 * without any host that names a local address. A public name that leads to one is still the proxy's to refuse.
 */
public class WebViewRules(private val policy: WebViewPolicy) {
    /** True when the page may go to [url]. */
    public fun allows(url: String): Boolean = policy.isUrlAllowed(url) && isRelayableHost(Url(url.trim()).host.lowercase())

    /** The same for everything a page loads, as a content rule list of WebKit: it blocks every address with a host, then lets the allowed ones through, but no video or sound. */
    // why: WebKit's filters know no alternatives, so http and ws take a rule each; the host ends at the port or the path, since what comes before an @
    // is a user name
    public fun contentRules(): String = buildJsonArray {
        rule("^[^:]+://", "block")
        for (scheme in listOf("https?", "wss?")) {
            for (domain in policy.domains.mapNotNull(::publicHost)) rule("^$scheme://([^/:@?#]+\\.)?${literal(domain)}$HOST_END", "ignore-previous-rules")
            for (host in policy.exactHosts.mapNotNull(::publicHost)) rule("^$scheme://${literal(host)}$HOST_END", "ignore-previous-rules")
        }
        // why: the system's player fetches what a playlist names by itself, past the proxy and these rules
        rule(".*", "block", "media")
    }.toString()

    private fun publicHost(raw: String): String? = raw.trim().lowercase().trim('.').takeIf { it.isNotEmpty() && isRelayableHost(it) }
}

private const val HOST_END = "\\.?(:[0-9]+)?/"

private fun JsonArrayBuilder.rule(filter: String, action: String, resource: String? = null) = addJsonObject {
    putJsonObject("trigger") {
        put("url-filter", filter)
        resource?.let { putJsonArray("resource-type") { add(it) } }
    }
    putJsonObject("action") { put("type", action) }
}

private fun literal(host: String): String = (if (':' in host) "[$host]" else host).map { if (it in 'a'..'z' || it in '0'..'9') "$it" else "\\$it" }.joinToString("")
