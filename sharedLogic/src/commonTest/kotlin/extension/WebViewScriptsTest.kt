package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import com.dokar.quickjs.QuickJs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebViewScriptsTest {
    @Test fun extractScriptAwaitsAsyncResultsWithinBudgetShape() {
        val script = webViewExtractPageScript("await Promise.resolve({a: 1})", "state-key")
        assertTrue("state-key" in script)
        assertTrue("async () =>" in script)
        assertTrue("await Promise.resolve({a: 1})" in script)
        assertTrue("run.then" in script)
        assertTrue(WEBVIEW_SCRIPT_PENDING in webViewExtractPageScript(null))
        assertTrue("delete globalThis" in script)
        assertTrue("navigator.userAgent" in script)
        assertTrue("__tybaTakeIntercepted" in script)
        assertTrue("document.documentElement" in script)
        assertTrue("JSON.stringify" in script)
    }

    @Test fun hookScriptEmbedsAllowlistPatternsCaptureAndBounds() {
        val hook = webViewInterceptHookScript(
            domains = listOf("example.org"),
            exactHosts = listOf("nas"),
            patterns = listOf(".m3u8", "/\\.mpd(\\?|$)/i"),
            captureResponseBody = true,
        )
        assertTrue("__tybaHooked" in hook)
        assertTrue("__tybaTakeIntercepted" in hook)
        assertTrue("example.org" in hook)
        assertTrue("nas" in hook)
        assertTrue(".m3u8" in hook)
        assertTrue("captureBodies = true" in hook)
        assertTrue("${MAX_WEBVIEW_INTERCEPT_BODY_CHARS}" in hook)
        assertTrue("${MAX_WEBVIEW_INTERCEPT_BODY_TOTAL_CHARS}" in hook)
        assertTrue("XMLHttpRequest" in hook)
        assertTrue("setRequestHeader" in hook)
        assertTrue("response.clone" in hook)
        assertTrue("headers" in hook)

        val off = webViewInterceptHookScript(listOf("example.org"), emptyList(), listOf(".m3u8"), captureResponseBody = false)
        assertTrue("captureBodies = false" in off)
        assertTrue("isHostAllowed" in off)
        assertTrue("matchesPattern" in off)
    }

    @Test fun extractScriptExecutesResolvedRejectedAndPendingScriptsInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(EXTRACT_PRELUDE, "prelude.js")
            val hello = js.extractPayload("await Promise.resolve('hello')", "key-string")
            assertEquals("hello", hello["scriptResult"]?.jsonPrimitive?.content)
            assertEquals("https://example.org/page", hello["url"]?.jsonPrimitive?.content)
            assertEquals("<html>ok</html>", hello["html"]?.jsonPrimitive?.content)
            assertEquals("UA/1", hello["userAgent"]?.jsonPrimitive?.content)

            val json = js.extractPayload("Promise.resolve({ ok: 1 })", "key-json")
            assertEquals("{\"ok\":1}", json["scriptResult"]?.jsonPrimitive?.content)
            val number = js.extractPayload("await Promise.resolve(42)", "key-number")
            assertEquals("42", number["scriptResult"]?.jsonPrimitive?.content)

            assertEquals(JsonNull, js.extractPayload("Promise.resolve(null)", "key-null")["scriptResult"])
            assertEquals(JsonNull, js.extractPayload("Promise.resolve(undefined)", "key-undefined")["scriptResult"])
            assertEquals(JsonNull, js.extractPayload("Promise.reject(new Error('boom'))", "key-reject")["scriptResult"])
            assertEquals(JsonNull, js.extractPayload("(() => { throw new Error('sync'); })()", "key-throw")["scriptResult"])

            val never = webViewExtractPageScript("new Promise(() => {})", "key-never")
            assertEquals(WEBVIEW_SCRIPT_PENDING, js.evalString(never))
            js.drain()
            assertEquals(WEBVIEW_SCRIPT_PENDING, js.evalString(never))
            assertEquals("object", js.evalString("typeof globalThis['key-never']"))
            assertEquals("true", js.evalString("Object.prototype.propertyIsEnumerable.call(globalThis, 'key-never') === false ? 'true' : 'false'"))
        } finally {
            js.close()
        }
    }

    @Test fun aScriptThatThrowsOrRejectsSaysWhyInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(EXTRACT_PRELUDE, "prelude.js")
            assertEquals("boom", js.extractPayload("Promise.reject(new Error('boom'))", "key-reject")["scriptError"]?.jsonPrimitive?.content)
            assertEquals("sync", js.extractPayload("(() => { throw new Error('sync'); })()", "key-throw")["scriptError"]?.jsonPrimitive?.content)
            assertEquals("plain", js.extractPayload("Promise.reject('plain')", "key-plain")["scriptError"]?.jsonPrimitive?.content)
            assertEquals(JsonNull, js.extractPayload("Promise.resolve(null)", "key-null")["scriptError"])
        } finally {
            js.close()
        }
    }

    @Test fun aPageIsReadyOnItsSelectorOrOnABrowserCheckThatStaysInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>("globalThis.__now = 0; Date.now = () => __now; globalThis.__found = null; globalThis.document = { querySelector: () => __found, getElementById: () => null };", "prelude.js")
            val ready = webViewPageReadyScript("#player", checkMillis = 10_000)
            assertEquals("false", js.evalString("String($ready)"))
            js.evaluate<Any?>("globalThis._cf_chl_opt = {};", "check.js")
            assertEquals("false", js.evalString("String($ready)"))
            js.evaluate<Any?>("__now = 10000;", "later.js")
            assertEquals("true", js.evalString("String($ready)"))
            js.evaluate<Any?>("delete globalThis._cf_chl_opt; __now = 20000;", "passed.js")
            assertEquals("false", js.evalString("String($ready)"))
            js.evaluate<Any?>("__found = {};", "found.js")
            assertEquals("true", js.evalString("String($ready)"))
        } finally {
            js.close()
        }
    }

    @Test fun anInitScriptRunsInTheTopFrameOnlyInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>("globalThis.window = globalThis; window.top = globalThis; globalThis.ran = 0;", "prelude.js")
            js.evaluate<Any?>(webViewInitScript("ran++ // a trailing comment"), "top.js")
            js.evaluate<Any?>("window.top = {};", "frame.js")
            js.evaluate<Any?>(webViewInitScript("ran++"), "inner.js")
            assertEquals("1", js.evalString("String(ran)"))
        } finally {
            js.close()
        }
    }

    @Test fun hookKeepsResponseHeadersOfFetchAndXhrInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(HOOK_PRELUDE, "prelude.js")
            js.evaluate<Any?>(webViewInterceptHookScript(listOf("example.org"), emptyList(), listOf(".json"), captureResponseBody = true), "hook.js")
            val result = lenientJson.parseToJsonElement(
                js.evalString(
                    """
                    XMLHttpRequest.prototype.getAllResponseHeaders = () => "content-type: text/plain\r\nx-next: 3\r\n";
                    __queue.push({ status: 200, body: "a", headers: { "x-next": "2" } });
                    await (async () => {
                      await fetch("https://example.org/a.json");
                      await __settle();
                      const xhr = new XMLHttpRequest();
                      xhr.open("GET", "https://example.org/b.json");
                      xhr.send();
                      await __settle();
                      return JSON.stringify(__tybaTakeIntercepted().map((e) => e.responseHeaders["x-next"]));
                    })()
                    """.trimIndent(),
                ),
            ).jsonArray
            assertEquals(listOf("2", "3"), result.map { it.jsonPrimitive.content })
        } finally {
            js.close()
        }
    }

    @Test fun hookCapturesFetchAndXhrWithAllowlistPatternAndBodyCapsInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(HOOK_PRELUDE, "prelude.js")
            js.evaluate<Any?>(
                webViewInterceptHookScript(
                    domains = listOf("example.org"),
                    exactHosts = listOf("nas"),
                    patterns = listOf(".m3u8"),
                    captureResponseBody = true,
                    maxEntries = 3,
                    maxBodyChars = 10,
                    maxTotalBodyChars = 15,
                ),
                "hook.js",
            )
            val result = lenientJson.parseToJsonElement(
                js.evalString(
                    """
                    globalThis.__xhrBody = "0123456789abcdef";
                    __queue.push({ status: 201, body: "abcdefghijklmnop" });
                    __queue.push({ status: 200, body: "unused" });
                    __queue.push({ status: 200, body: "unused" });
                    __queue.push({ status: 200, body: "bbbbbbbbbbbbbbbb" });
                    __queue.push({ status: 200, body: "unused" });
                    await (async () => {
                      await fetch("https://cdn.example.org/a.m3u8", { method: "POST", headers: new Headers({ "X-Token": "one" }) });
                      await __settle();
                      await fetch("https://cdn.example.org/app.js", { method: "GET" });
                      await fetch("https://evil.org/a.m3u8", { method: "GET" });
                      const xhr = new XMLHttpRequest();
                      xhr.open("PUT", "https://nas/x.m3u8");
                      xhr.setRequestHeader("X-Xhr", "two");
                      xhr.send();
                      await __settle();
                      await fetch("https://cdn.example.org/b.m3u8", { method: "GET" });
                      await __settle();
                      await fetch("https://cdn.example.org/c.m3u8", { method: "GET" });
                      await __settle();
                      const entries = __tybaTakeIntercepted();
                      return JSON.stringify({
                        entries: entries.map(function(e) {
                          return {
                            url: e.url,
                            method: e.method,
                            headers: e.headers,
                            status: e.responseStatus === undefined ? null : e.responseStatus,
                            bodyLength: e.responseBody === undefined || e.responseBody === null ? -1 : e.responseBody.length,
                            bodyText: e.responseBody === undefined || e.responseBody === null ? "" : e.responseBody,
                            truncated: e.responseBodyTruncated === true
                          };
                        }),
                        fetchCalls: __wv.fetchCalls.length,
                        xhrCalls: __wv.xhrCalls.length,
                        responses: __wv.responses.map(function(r) { return { cloneCalls: r.cloneCalls, textCalls: r.textCalls }; })
                      });
                    })()
                    """.trimIndent(),
                ),
            ).jsonObject
            val entries = result.getValue("entries").jsonArray
            assertEquals(3, entries.size)
            val first = entries[0].jsonObject
            assertEquals("https://cdn.example.org/a.m3u8", first.getValue("url").jsonPrimitive.content)
            assertEquals("POST", first.getValue("method").jsonPrimitive.content)
            assertEquals("one", first.getValue("headers").jsonObject.getValue("X-Token").jsonPrimitive.content)
            assertEquals(201, first.getValue("status").jsonPrimitive.int)
            assertEquals(10, first.getValue("bodyLength").jsonPrimitive.int)
            assertEquals("abcdefghij", first.getValue("bodyText").jsonPrimitive.content)
            assertTrue(first.getValue("truncated").jsonPrimitive.boolean)

            val second = entries[1].jsonObject
            assertEquals("https://nas/x.m3u8", second.getValue("url").jsonPrimitive.content)
            assertEquals("PUT", second.getValue("method").jsonPrimitive.content)
            assertEquals("two", second.getValue("headers").jsonObject.getValue("X-Xhr").jsonPrimitive.content)
            assertEquals(200, second.getValue("status").jsonPrimitive.int)
            assertEquals(5, second.getValue("bodyLength").jsonPrimitive.int)
            assertEquals("01234", second.getValue("bodyText").jsonPrimitive.content)
            assertTrue(second.getValue("truncated").jsonPrimitive.boolean)

            val third = entries[2].jsonObject
            assertEquals("https://cdn.example.org/b.m3u8", third.getValue("url").jsonPrimitive.content)
            assertEquals("GET", third.getValue("method").jsonPrimitive.content)
            assertEquals(200, third.getValue("status").jsonPrimitive.int)
            assertEquals(0, third.getValue("bodyLength").jsonPrimitive.int)
            assertTrue(third.getValue("truncated").jsonPrimitive.boolean)

            assertEquals(5, result.getValue("fetchCalls").jsonPrimitive.int)
            assertEquals(1, result.getValue("xhrCalls").jsonPrimitive.int)
            val responses = result.getValue("responses").jsonArray.map { it.jsonObject }
            assertEquals(listOf(1, 0, 0, 0, 0), responses.map { it.getValue("cloneCalls").jsonPrimitive.int })
            assertEquals(listOf(0, 0, 0, 0, 0), responses.map { it.getValue("textCalls").jsonPrimitive.int })
        } finally {
            js.close()
        }
    }

    @Test fun hookDoesNotReadBodiesWithoutOptInInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(HOOK_PRELUDE, "prelude.js")
            js.evaluate<Any?>(webViewInterceptHookScript(listOf("example.org"), emptyList(), listOf(".m3u8"), captureResponseBody = false), "hook.js")
            val result = lenientJson.parseToJsonElement(
                js.evalString(
                    """
                    __queue.push({ status: 204, body: "secret" });
                    await (async () => {
                      const r = await fetch("https://cdn.example.org/a.m3u8", { method: "PATCH", headers: { "X-Test": "1" } });
                      await __settle();
                      const entries = __tybaTakeIntercepted();
                      return JSON.stringify({
                        status: r.status,
                        entries: entries.map(function(e) { return { url: e.url, method: e.method, headers: e.headers, status: e.responseStatus === undefined ? null : e.responseStatus, body: e.responseBody === undefined ? null : e.responseBody, truncated: e.responseBodyTruncated === true }; }),
                        cloneCalls: __wv.responses[0].cloneCalls,
                        textCalls: __wv.responses[0].textCalls
                      });
                    })()
                    """.trimIndent(),
                ),
            ).jsonObject
            assertEquals(204, result.getValue("status").jsonPrimitive.int)
            val entry = result.getValue("entries").jsonArray.single().jsonObject
            assertEquals("https://cdn.example.org/a.m3u8", entry.getValue("url").jsonPrimitive.content)
            assertEquals("PATCH", entry.getValue("method").jsonPrimitive.content)
            assertEquals("1", entry.getValue("headers").jsonObject.getValue("X-Test").jsonPrimitive.content)
            assertEquals(JsonNull, entry.getValue("body"))
            assertFalse(entry.getValue("truncated").jsonPrimitive.boolean)
            assertEquals(0, result.getValue("cloneCalls").jsonPrimitive.int)
            assertEquals(0, result.getValue("textCalls").jsonPrimitive.int)
        } finally {
            js.close()
        }
    }

    @Test fun hookReservesTotalBodyBudgetForConcurrentFetchesInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(HOOK_PRELUDE, "prelude.js")
            js.evaluate<Any?>(
                webViewInterceptHookScript(
                    domains = listOf("example.org"),
                    exactHosts = emptyList(),
                    patterns = listOf(".m3u8"),
                    captureResponseBody = true,
                    maxEntries = 10,
                    maxBodyChars = 40,
                    maxTotalBodyChars = 100,
                ),
                "hook.js",
            )
            val result = lenientJson.parseToJsonElement(
                js.evalString(
                    """
                    for (let i = 1; i <= 5; i++) __queue.push({ status: 200, body: new Array(61).join("x") });
                    await (async () => {
                      await Promise.all([1, 2, 3, 4, 5].map(function(i) { return fetch("https://cdn.example.org/" + i + ".m3u8", { method: "GET" }); }));
                      await __settle();
                      const entries = __tybaTakeIntercepted();
                      return JSON.stringify({
                        lengths: entries.map(function(e) { return e.responseBody === undefined || e.responseBody === null ? -1 : e.responseBody.length; }),
                        truncated: entries.map(function(e) { return e.responseBodyTruncated === true; }),
                        totalStored: entries.reduce(function(n, e) { return n + (e.responseBody ? e.responseBody.length : 0); }, 0),
                        cloneCalls: __wv.responses.map(function(r) { return r.cloneCalls; }),
                        textCalls: __wv.responses.map(function(r) { return r.textCalls; })
                      });
                    })()
                    """.trimIndent(),
                ),
            ).jsonObject
            assertEquals(listOf(40, 40, 20, 0, 0), result.getValue("lengths").jsonArray.map { it.jsonPrimitive.int })
            assertTrue(result.getValue("truncated").jsonArray.all { it.jsonPrimitive.boolean })
            assertEquals(100, result.getValue("totalStored").jsonPrimitive.int)
            assertEquals(listOf(1, 1, 1, 0, 0), result.getValue("cloneCalls").jsonArray.map { it.jsonPrimitive.int })
            assertEquals(listOf(0, 0, 0, 0, 0), result.getValue("textCalls").jsonArray.map { it.jsonPrimitive.int })
        } finally {
            js.close()
        }
    }

    @Test fun hookCapsBodyAtDefaultLimitInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(HOOK_PRELUDE, "prelude.js")
            js.evaluate<Any?>(webViewInterceptHookScript(listOf("example.org"), emptyList(), listOf(".m3u8"), captureResponseBody = true), "hook.js")
            val bodyLength = MAX_WEBVIEW_INTERCEPT_BODY_CHARS + 5
            val result = lenientJson.parseToJsonElement(
                js.evalString(
                    """
                    __queue.push({ status: 200, body: new Array(${bodyLength + 1}).join("x") });
                    await (async () => {
                      await fetch("https://cdn.example.org/a.m3u8", { method: "GET" });
                      await __settle();
                      const entry = __tybaTakeIntercepted()[0];
                      return JSON.stringify({ length: entry.responseBody.length, truncated: entry.responseBodyTruncated === true });
                    })()
                    """.trimIndent(),
                ),
            ).jsonObject
            assertEquals(MAX_WEBVIEW_INTERCEPT_BODY_CHARS, result.getValue("length").jsonPrimitive.int)
            assertTrue(result.getValue("truncated").jsonPrimitive.boolean)
        } finally {
            js.close()
        }
    }

    @Test fun hookCaptureFailuresNeverBreakPageFetchOrXhrInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(HOOK_PRELUDE, "prelude.js")
            js.evaluate<Any?>(
                webViewInterceptHookScript(
                    domains = listOf("example.org"),
                    exactHosts = emptyList(),
                    patterns = listOf(".m3u8"),
                    captureResponseBody = true,
                    maxEntries = 10,
                    maxBodyChars = 10,
                    maxTotalBodyChars = 10,
                ),
                "hook.js",
            )
            val result = lenientJson.parseToJsonElement(
                js.evalString(
                    """
                    __queue.push({ status: 201, body: "unused", cloneThrows: true });
                    __queue.push({ status: 202, body: "unused", readThrows: true });
                    __queue.push({ status: 0, body: "", reject: "network" });
                    __queue.push({ status: 203, body: "still" });
                    await (async () => {
                      const r1 = await fetch("https://cdn.example.org/clone.m3u8", { method: "GET" });
                      const r2 = await fetch("https://cdn.example.org/text.m3u8", { method: "GET" });
                      let netError = "";
                      try { await fetch("https://cdn.example.org/network.m3u8", { method: "GET" }); } catch (e) { netError = String(e && e.message || e); }
                      const xhr = new XMLHttpRequest();
                      xhr.failListeners = true;
                      xhr.open("POST", "https://cdn.example.org/xhr.m3u8");
                      xhr.setRequestHeader("X-A", "1");
                      const sent = xhr.send();
                      await __settle();
                      const r4 = await fetch("https://cdn.example.org/later.m3u8", { method: "GET" });
                      await __settle();
                      const entries = __tybaTakeIntercepted();
                      return JSON.stringify({
                        r1: r1.status,
                        r2: r2.status,
                        r4: r4.status,
                        netError: netError,
                        sent: sent,
                        entries: entries.map(function(e) {
                          return {
                            url: e.url,
                            method: e.method,
                            headers: e.headers,
                            status: e.responseStatus === undefined ? null : e.responseStatus,
                            bodyLength: e.responseBody === undefined || e.responseBody === null ? -1 : e.responseBody.length,
                            bodyText: e.responseBody === undefined || e.responseBody === null ? "" : e.responseBody,
                            truncated: e.responseBodyTruncated === true
                          };
                        })
                      });
                    })()
                    """.trimIndent(),
                ),
            ).jsonObject
            assertEquals(201, result.getValue("r1").jsonPrimitive.int)
            assertEquals(202, result.getValue("r2").jsonPrimitive.int)
            assertEquals(203, result.getValue("r4").jsonPrimitive.int)
            assertEquals("network", result.getValue("netError").jsonPrimitive.content)
            assertEquals("sent", result.getValue("sent").jsonPrimitive.content)
            val entries = result.getValue("entries").jsonArray.map { it.jsonObject }
            assertEquals(5, entries.size)
            assertEquals(201, entries[0].getValue("status").jsonPrimitive.int)
            assertEquals(-1, entries[0].getValue("bodyLength").jsonPrimitive.int)
            assertEquals(202, entries[1].getValue("status").jsonPrimitive.int)
            assertEquals(-1, entries[1].getValue("bodyLength").jsonPrimitive.int)
            assertEquals("https://cdn.example.org/network.m3u8", entries[2].getValue("url").jsonPrimitive.content)
            assertEquals(JsonNull, entries[2].getValue("status"))
            assertEquals("https://cdn.example.org/xhr.m3u8", entries[3].getValue("url").jsonPrimitive.content)
            assertEquals("POST", entries[3].getValue("method").jsonPrimitive.content)
            assertEquals("1", entries[3].getValue("headers").jsonObject.getValue("X-A").jsonPrimitive.content)
            assertEquals(-1, entries[3].getValue("bodyLength").jsonPrimitive.int)
            assertEquals("https://cdn.example.org/later.m3u8", entries[4].getValue("url").jsonPrimitive.content)
            assertEquals(203, entries[4].getValue("status").jsonPrimitive.int)
            assertEquals("still", entries[4].getValue("bodyText").jsonPrimitive.content)
            assertFalse(entries[4].getValue("truncated").jsonPrimitive.boolean)
        } finally {
            js.close()
        }
    }

    @Test fun hookSkipsBodyCaptureWhenStreamingOrTextDecoderIsUnavailableInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(HOOK_PRELUDE, "prelude.js")
            js.evaluate<Any?>(webViewInterceptHookScript(listOf("example.org"), emptyList(), listOf(".m3u8"), captureResponseBody = true), "hook.js")
            val result = lenientJson.parseToJsonElement(
                js.evalString(
                    """
                    __queue.push({ status: 200, body: "secret", noStream: true });
                    __queue.push({ status: 206, body: "secret2" });
                    await (async () => {
                      const r1 = await fetch("https://cdn.example.org/nostream.m3u8", { method: "GET" });
                      await __settle();
                      const savedDecoder = globalThis.TextDecoder;
                      globalThis.TextDecoder = undefined;
                      const r2 = await fetch("https://cdn.example.org/nodecoder.m3u8", { method: "GET" });
                      await __settle();
                      globalThis.TextDecoder = savedDecoder;
                      const entries = __tybaTakeIntercepted();
                      return JSON.stringify({
                        r1: r1.status,
                        r2: r2.status,
                        entries: entries.map(function(e) {
                          return {
                            url: e.url,
                            status: e.responseStatus === undefined ? null : e.responseStatus,
                            body: e.responseBody === undefined || e.responseBody === null ? null : e.responseBody,
                            truncated: e.responseBodyTruncated === true
                          };
                        }),
                        responses: __wv.responses.map(function(r) {
                          return { cloneCalls: r.cloneCalls, textCalls: r.textCalls, readCalls: r.readCalls };
                        })
                      });
                    })()
                    """.trimIndent(),
                ),
            ).jsonObject
            assertEquals(200, result.getValue("r1").jsonPrimitive.int)
            assertEquals(206, result.getValue("r2").jsonPrimitive.int)
            val entries = result.getValue("entries").jsonArray.map { it.jsonObject }
            assertEquals(2, entries.size)
            assertEquals("https://cdn.example.org/nostream.m3u8", entries[0].getValue("url").jsonPrimitive.content)
            assertEquals(200, entries[0].getValue("status").jsonPrimitive.int)
            assertEquals(JsonNull, entries[0].getValue("body"))
            assertFalse(entries[0].getValue("truncated").jsonPrimitive.boolean)
            assertEquals("https://cdn.example.org/nodecoder.m3u8", entries[1].getValue("url").jsonPrimitive.content)
            assertEquals(206, entries[1].getValue("status").jsonPrimitive.int)
            assertEquals(JsonNull, entries[1].getValue("body"))
            assertFalse(entries[1].getValue("truncated").jsonPrimitive.boolean)
            val responses = result.getValue("responses").jsonArray.map { it.jsonObject }
            assertEquals(listOf(0, 0), responses.map { it.getValue("cloneCalls").jsonPrimitive.int })
            assertEquals(listOf(0, 0), responses.map { it.getValue("textCalls").jsonPrimitive.int })
            assertEquals(listOf(0, 0), responses.map { it.getValue("readCalls").jsonPrimitive.int })
        } finally {
            js.close()
        }
    }

    @Test fun hookXhrReuseCapturesEachSendResponseInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(HOOK_PRELUDE, "prelude.js")
            js.evaluate<Any?>(
                webViewInterceptHookScript(
                    domains = listOf("example.org"),
                    exactHosts = emptyList(),
                    patterns = listOf(".m3u8"),
                    captureResponseBody = true,
                    maxEntries = 10,
                    maxBodyChars = 10,
                    maxTotalBodyChars = 12,
                ),
                "hook.js",
            )
            val result = lenientJson.parseToJsonElement(
                js.evalString(
                    """
                    await (async () => {
                      const xhr = new XMLHttpRequest();
                      xhr.open("GET", "https://cdn.example.org/first.m3u8");
                      globalThis.__xhrBody = "first";
                      xhr.send();
                      await __settle();
                      xhr.open("POST", "https://cdn.example.org/second.m3u8");
                      xhr.setRequestHeader("X-Second", "yes");
                      globalThis.__xhrBody = "second";
                      xhr.send();
                      await __settle();
                      const entries = __tybaTakeIntercepted();
                      return JSON.stringify({
                        entries: entries.map(function(e) {
                          return {
                            url: e.url,
                            method: e.method,
                            headers: e.headers,
                            status: e.responseStatus === undefined ? null : e.responseStatus,
                            body: e.responseBody === undefined || e.responseBody === null ? null : e.responseBody,
                            truncated: e.responseBodyTruncated === true
                          };
                        })
                      });
                    })()
                    """.trimIndent(),
                ),
            ).jsonObject
            val entries = result.getValue("entries").jsonArray.map { it.jsonObject }
            assertEquals(2, entries.size)
            assertEquals("https://cdn.example.org/first.m3u8", entries[0].getValue("url").jsonPrimitive.content)
            assertEquals("GET", entries[0].getValue("method").jsonPrimitive.content)
            assertEquals(200, entries[0].getValue("status").jsonPrimitive.int)
            assertEquals("first", entries[0].getValue("body").jsonPrimitive.content)
            assertFalse(entries[0].getValue("truncated").jsonPrimitive.boolean)
            assertEquals("https://cdn.example.org/second.m3u8", entries[1].getValue("url").jsonPrimitive.content)
            assertEquals("POST", entries[1].getValue("method").jsonPrimitive.content)
            assertEquals("yes", entries[1].getValue("headers").jsonObject.getValue("X-Second").jsonPrimitive.content)
            assertEquals(200, entries[1].getValue("status").jsonPrimitive.int)
            assertEquals("second", entries[1].getValue("body").jsonPrimitive.content)
            assertFalse(entries[1].getValue("truncated").jsonPrimitive.boolean)
        } finally {
            js.close()
        }
    }

    @Test fun hookCapturesSynchronousXhrLoadendInsideSendInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(HOOK_PRELUDE, "prelude.js")
            js.evaluate<Any?>(
                webViewInterceptHookScript(
                    domains = listOf("example.org"),
                    exactHosts = emptyList(),
                    patterns = listOf(".m3u8"),
                    captureResponseBody = true,
                    maxEntries = 10,
                    maxBodyChars = 32,
                    maxTotalBodyChars = 32,
                ),
                "hook.js",
            )
            val result = lenientJson.parseToJsonElement(
                js.evalString(
                    """
                    await (async () => {
                      const xhr = new XMLHttpRequest();
                      xhr.syncLoadend = true;
                      let sent;
                      xhr.onreadystatechange = () => {
                        if (xhr.readyState !== 1) return;
                        xhr.setRequestHeader("X-Sync", "yes");
                        globalThis.__xhrBody = "sync-body";
                        sent = xhr.send();
                      };
                      xhr.open("POST", "https://cdn.example.org/sync.m3u8");
                      const entries = __tybaTakeIntercepted();
                      return JSON.stringify({
                        sent: sent,
                        entries: entries.map(function(e) {
                          return {
                            url: e.url,
                            method: e.method,
                            headers: e.headers,
                            status: e.responseStatus === undefined ? null : e.responseStatus,
                            body: e.responseBody === undefined || e.responseBody === null ? null : e.responseBody,
                            truncated: e.responseBodyTruncated === true
                          };
                        })
                      });
                    })()
                    """.trimIndent(),
                ),
            ).jsonObject
            assertEquals("sent", result.getValue("sent").jsonPrimitive.content)
            val entries = result.getValue("entries").jsonArray.map { it.jsonObject }
            assertEquals(1, entries.size)
            assertEquals("https://cdn.example.org/sync.m3u8", entries[0].getValue("url").jsonPrimitive.content)
            assertEquals("POST", entries[0].getValue("method").jsonPrimitive.content)
            assertEquals("yes", entries[0].getValue("headers").jsonObject.getValue("X-Sync").jsonPrimitive.content)
            assertEquals(200, entries[0].getValue("status").jsonPrimitive.int)
            assertEquals("sync-body", entries[0].getValue("body").jsonPrimitive.content)
            assertFalse(entries[0].getValue("truncated").jsonPrimitive.boolean)
        } finally {
            js.close()
        }
    }

    @Test fun hookDetachesXhrCaptureOnReopenBeforeCompletionInQuickJs() = runTest {
        val js = quickJs()
        try {
            js.evaluate<Any?>(HOOK_PRELUDE, "prelude.js")
            js.evaluate<Any?>(
                webViewInterceptHookScript(
                    domains = listOf("example.org"),
                    exactHosts = emptyList(),
                    patterns = listOf(".m3u8"),
                    captureResponseBody = true,
                    maxEntries = 10,
                    maxBodyChars = 32,
                    maxTotalBodyChars = 32,
                ),
                "hook.js",
            )
            val result = lenientJson.parseToJsonElement(
                js.evalString(
                    """
                    await (async () => {
                      const xhr = new XMLHttpRequest();
                      xhr.holdLoadend = true;
                      xhr.open("GET", "https://cdn.example.org/old.m3u8");
                      xhr.send();
                      xhr.open("POST", "https://cdn.example.org/new.m3u8");
                      xhr.setRequestHeader("X-New", "yes");
                      xhr.send();
                      // The previous loadend arrives after its onload handler opens and sends the new request.
                      xhr.__fireLoadend();
                      xhr.complete(202, "new-body");
                      await __settle();
                      const entries = __tybaTakeIntercepted();
                      return JSON.stringify({
                        entries: entries.map(function(e) {
                          return {
                            url: e.url,
                            method: e.method,
                            headers: e.headers,
                            status: e.responseStatus === undefined ? null : e.responseStatus,
                            body: e.responseBody === undefined || e.responseBody === null ? null : e.responseBody,
                            truncated: e.responseBodyTruncated === true
                          };
                        })
                      });
                    })()
                    """.trimIndent(),
                ),
            ).jsonObject
            val entries = result.getValue("entries").jsonArray.map { it.jsonObject }
            assertEquals(2, entries.size)
            assertEquals("https://cdn.example.org/old.m3u8", entries[0].getValue("url").jsonPrimitive.content)
            assertEquals("GET", entries[0].getValue("method").jsonPrimitive.content)
            assertEquals(JsonNull, entries[0].getValue("status"))
            assertEquals(JsonNull, entries[0].getValue("body"))
            assertFalse(entries[0].getValue("truncated").jsonPrimitive.boolean)
            assertEquals("https://cdn.example.org/new.m3u8", entries[1].getValue("url").jsonPrimitive.content)
            assertEquals("POST", entries[1].getValue("method").jsonPrimitive.content)
            assertEquals("yes", entries[1].getValue("headers").jsonObject.getValue("X-New").jsonPrimitive.content)
            assertEquals(202, entries[1].getValue("status").jsonPrimitive.int)
            assertEquals("new-body", entries[1].getValue("body").jsonPrimitive.content)
            assertFalse(entries[1].getValue("truncated").jsonPrimitive.boolean)
        } finally {
            js.close()
        }
    }
}

// why: a default parameter keeps detekt's InjectDispatcher from flagging Dispatchers.Unconfined used in a test body
private fun quickJs(dispatcher: CoroutineDispatcher = Dispatchers.Unconfined): QuickJs = QuickJs.create(dispatcher)

private suspend fun QuickJs.evalString(script: String): String {
    val value = evaluate<Any?>(script, "test.js")
    return checkNotNull(value) { "script returned null" }.toString()
}

private suspend fun QuickJs.drain() {
    evalString("await Promise.resolve('drain1')")
    evalString("await Promise.resolve('drain2')")
}

private suspend fun QuickJs.extractPayload(userScript: String, key: String): JsonObject {
    val script = webViewExtractPageScript(userScript, key)
    assertEquals(WEBVIEW_SCRIPT_PENDING, evalString(script))
    drain()
    val text = evalString(script)
    assertTrue(text != WEBVIEW_SCRIPT_PENDING, "expected payload, got pending")
    assertEquals("undefined", evalString("typeof globalThis['" + key + "']"))
    return lenientJson.parseToJsonElement(text).jsonObject
}

private val EXTRACT_PRELUDE = """
    globalThis.location = { href: "https://example.org/page" };
    globalThis.document = { documentElement: { outerHTML: "<html>ok</html>" }, cookie: "a=1" };
    globalThis.navigator = { userAgent: "UA/1" };
""".trimIndent()

private val HOOK_PRELUDE = """
    globalThis.__wv = { fetchCalls: [], xhrCalls: [], responses: [] };
    globalThis.location = { href: "https://example.org/app" };
    globalThis.URL = function(raw) {
      const text = String(raw);
      const schemeEnd = text.indexOf("://");
      if (schemeEnd < 0) throw new Error("invalid url");
      const scheme = text.slice(0, schemeEnd).toLowerCase();
      if (scheme !== "http" && scheme !== "https") throw new Error("invalid scheme");
      let rest = text.slice(schemeEnd + 3);
      const hashAt = rest.indexOf("#");
      if (hashAt >= 0) rest = rest.slice(0, hashAt);
      const slash = rest.indexOf("/");
      const query = rest.indexOf("?");
      let cut = -1;
      if (slash >= 0) cut = slash;
      if (query >= 0 && (cut < 0 || query < cut)) cut = query;
      let authority = cut >= 0 ? rest.slice(0, cut) : rest;
      let username = "";
      let password = "";
      const at = authority.lastIndexOf("@");
      if (at >= 0) {
        const credentials = authority.slice(0, at);
        authority = authority.slice(at + 1);
        const colon = credentials.indexOf(":");
        username = colon >= 0 ? credentials.slice(0, colon) : credentials;
        password = colon >= 0 ? credentials.slice(colon + 1) : "";
      }
      let hostname = authority;
      const hostColon = authority.lastIndexOf(":");
      if (hostColon >= 0 && authority.indexOf("]") < hostColon) hostname = authority.slice(0, hostColon);
      if (hostname.startsWith("[")) hostname = hostname.slice(1);
      if (hostname.endsWith("]")) hostname = hostname.slice(0, -1);
      this.protocol = scheme + ":";
      this.username = username;
      this.password = password;
      this.hostname = hostname;
      this.href = text;
    };
    function MockHeaders(map) { this.map = map || {}; }
    MockHeaders.prototype.get = function(key) { return this.map[key] === undefined ? null : this.map[key]; };
    MockHeaders.prototype.forEach = function(cb) {
      const keys = Object.keys(this.map);
      for (let i = 0; i < keys.length; i++) cb(this.map[keys[i]], keys[i]);
    };
    globalThis.Headers = MockHeaders;
    function encodeBytes(text) {
      const bytes = new Uint8Array(text.length);
      for (let i = 0; i < text.length; i++) bytes[i] = text.charCodeAt(i) & 0xff;
      return bytes;
    }
    function FakeTextDecoder(encoding) {
      this.encoding = encoding;
      this.decode = function(bytes) {
        let out = "";
        for (let i = 0; i < bytes.length; i++) out += String.fromCharCode(bytes[i]);
        return out;
      };
    }
    globalThis.TextDecoder = FakeTextDecoder;
    globalThis.__queue = [];
    globalThis.fetch = function(input, init) {
      const url = typeof input === "string" ? input : (input && input.url ? input.url : String(input));
      const method = (init && init.method) || (input && input.method) || "GET";
      globalThis.__wv.fetchCalls.push({ url: url, method: String(method), headers: (init && init.headers) || null });
      const item = globalThis.__queue.shift();
      if (!item) return Promise.reject(new Error("no queued response"));
      const stats = { cloneCalls: 0, textCalls: 0, readCalls: 0, status: item.status || 0 };
      globalThis.__wv.responses.push(stats);
      if (item.reject) return Promise.reject(new Error(item.reject));
      const response = {
        status: item.status,
        headers: new MockHeaders(item.headers),
        clone: function() {
          stats.cloneCalls++;
          if (item.cloneThrows) throw new Error("clone failed");
          const cloned = {
            text: function() {
              stats.textCalls++;
              if (item.textThrows) return Promise.reject(new Error("text failed"));
              return Promise.resolve(item.body);
            }
          };
          if (!item.noStream) {
            const bytes = encodeBytes(item.body === undefined || item.body === null ? "" : String(item.body));
            let delivered = false;
            cloned.body = {
              getReader: function() {
                return {
                  read: function() {
                    stats.readCalls++;
                    if (item.readThrows) return Promise.reject(new Error("read failed"));
                    if (delivered) return Promise.resolve({ done: true });
                    delivered = true;
                    return Promise.resolve({ done: false, value: bytes });
                  },
                  cancel: function() { return Promise.resolve(); }
                };
              }
            };
          }
          return cloned;
        }
      };
      if (!item.noStream) {
        response.body = {
          getReader: function() {
            return {
              read: function() { return Promise.resolve({ done: true }); },
              cancel: function() { return Promise.resolve(); }
            };
          }
        };
      }
      return Promise.resolve(response);
    };
    function FakeXHR() {
      this.listeners = {};
      this.headers = {};
      this.openMethod = "";
      this.openUrl = "";
      this.status = 0;
      this.responseType = "";
      this.responseText = "";
      this.failListeners = false;
      this.syncLoadend = false;
      this.holdLoadend = false;
    }
    FakeXHR.prototype.open = function(method, url) {
      this.openMethod = method;
      this.openUrl = url;
      this.readyState = 1;
      if (this.onreadystatechange) this.onreadystatechange();
    };
    FakeXHR.prototype.setRequestHeader = function(name, value) {
      this.headers[name] = value;
    };
    FakeXHR.prototype.addEventListener = function(name, fn, options) {
      if (this.failListeners) throw new Error("listener failed");
      const once = Boolean(options && typeof options === "object" && options.once);
      (this.listeners[name] = this.listeners[name] || []).push({ fn: fn, once: once });
    };
    FakeXHR.prototype.removeEventListener = function(name, fn) {
      const list = this.listeners[name];
      if (!list) return;
      for (let i = list.length - 1; i >= 0; i--) {
        if (list[i].fn === fn) list.splice(i, 1);
      }
    };
    FakeXHR.prototype.__fireLoadend = function() {
      const list = (this.listeners.loadend || []).slice();
      for (let i = 0; i < list.length; i++) {
        if (list[i].once) this.removeEventListener("loadend", list[i].fn);
        list[i].fn.call(this, { type: "loadend" });
      }
    };
    FakeXHR.prototype.complete = function(status, body) {
      this.readyState = 4;
      this.status = status;
      this.responseText = body === undefined || body === null ? "" : String(body);
      this.__fireLoadend();
    };
    FakeXHR.prototype.send = function() {
      const self = this;
      globalThis.__wv.xhrCalls.push({ url: this.openUrl, method: this.openMethod, headers: this.headers });
      this.status = this.holdLoadend ? 0 : 200;
      this.responseText = this.holdLoadend ? "" : (globalThis.__xhrBody || "");
      if (!this.failListeners && !this.holdLoadend) {
        this.readyState = 4;
        if (this.syncLoadend) {
          this.__fireLoadend();
        } else {
          Promise.resolve().then(function() {
            self.__fireLoadend();
          });
        }
      }
      return "sent";
    };
    globalThis.XMLHttpRequest = FakeXHR;
    globalThis.__settle = async function() {
      for (let i = 0; i < 8; i++) await Promise.resolve();
    };
""".trimIndent()
