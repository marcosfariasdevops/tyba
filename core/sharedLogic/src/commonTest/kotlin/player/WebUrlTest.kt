package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WebUrlTest {
    @Test fun acceptsHttpAndHttpsWithAHost() {
        assertTrue(isWebUrl("https://a.b/c"))
        assertTrue(isWebUrl("HTTP://x"))
    }

    @Test fun rejectsEverythingElse() {
        val bad = listOf("file:///etc/passwd", "\\\\host\\share", "intent://x#Intent;end", "javascript:alert(1)", "edl://!new_stream;x", "av://lavfi:sine", "https:///nohost", "")
        for (url in bad) assertFalse(isWebUrl(url), url)
    }
}
