package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class WebViewRulesTest {
    private val rules = WebViewRules(
        WebViewPolicy("test.ext", listOf("example.org", "localhost", "0.0.1"), exactHosts = listOf("one.example.net", "127.0.0.1", "192.168.1.4", "nas.local", "::1", "2606:4700::1111")),
    )

    /** What WebKit does with an address: the last rule that matches decides, and one that ignores the ones before it lets it through. */
    private fun loads(url: String, resource: String = "document"): Boolean = Json.parseToJsonElement(rules.contentRules()).jsonArray.map { it.jsonObject }
        .filter { rule -> rule.getValue("trigger").jsonObject["resource-type"]?.jsonArray?.any { it.jsonPrimitive.content == resource } ?: true }
        .lastOrNull { Regex(it.text("trigger", "url-filter")).containsMatchIn(url) }?.text("action", "type") != "block"

    private fun Map<String, JsonElement>.text(part: String, key: String) = getValue(part).jsonObject.getValue(key).jsonPrimitive.content

    private fun assertRules(expected: Boolean, vararg urls: String) {
        for (url in urls) {
            assertEquals(expected, rules.allows(url), url)
            assertEquals(expected, loads(url), "the content rules for $url")
        }
    }

    @Test fun theAllowlistLoads() = assertRules(
        true,
        "https://example.org/",
        "http://example.org/a?b=https://evil.org/",
        "https://cdn.example.org:8443/a.js",
        "https://one.example.net/",
        "https://[2606:4700::1111]/",
    )

    @Test fun otherHostsDoNot() = assertRules(
        false,
        "https://evil.org/",
        "https://evil.org/example.org/",
        "https://notexample.org/",
        "https://example.org.evil.org/",
        "https://exampleXorg/",
        "https://example.org@evil.org/",
        "https://example.org:80@evil.org/",
        "https://two.one.example.net/",
        "ftp://example.org/",
    )

    @Test fun thisDevicesAddressesDoNotWhateverTheAllowlistSays() = assertRules(
        false,
        "http://127.0.0.1/",
        "http://127.0.0.1:8080/",
        "http://localhost/",
        "http://a.localhost:8080/",
        "http://192.168.1.4/",
        "http://nas.local/",
        "http://[::1]/",
    )

    @Test fun aPageLoadsNoVideoOrSound() {
        assertEquals(false, loads("https://example.org/a.m3u8", "media"))
        assertEquals(true, loads("https://example.org/a.png", "image"))
    }

    @Test fun aSocketFollowsTheAllowlistAndAPagesOwnDataLoads() {
        assertEquals(listOf(true, false, false), listOf("wss://live.example.org/", "wss://evil.org/", "ws://127.0.0.1/").map(::loads))
        assertEquals(listOf(true, true, true), listOf("about:blank", "data:text/html,a", "blob:https://example.org/1").map(::loads))
    }
}
