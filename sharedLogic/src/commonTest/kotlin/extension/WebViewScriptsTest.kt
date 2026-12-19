package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import kotlin.test.Test
import kotlin.test.assertTrue

class WebViewScriptsTest {
    @Test fun extractScriptAwaitsAsyncResultsWithinBudgetShape() {
        val script = webViewExtractPageScript("await Promise.resolve({a: 1})", "state-key")
        assertTrue("state-key" in script)
        assertTrue("typeof result.then" in script)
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
}
