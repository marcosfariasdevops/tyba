package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import kotlin.test.Test
import kotlin.test.assertEquals

class ResolvedAddressTest {
    @Test fun aReferenceIsTakenAsFfmpegTakesIt() {
        val base = "http://h:443/a/b/m.m3u8?t=x/y"
        val expected = mapOf(
            "1.ts" to "http://h:443/a/b/1.ts",
            "1.ts?q=../z#f" to "http://h:443/a/b/1.ts?q=../z",
            "../c/./1.ts" to "http://h:443/a/c/1.ts",
            "../../../1.ts" to "http://h:443/1.ts",
            "d/.." to "http://h:443/a/b/",
            "/1.ts" to "http://h:443/1.ts",
            "?t=2" to "http://h:443/a/b/m.m3u8?t=2",
            "//g/1.ts" to "http://g:443/1.ts",
            "https://g/1.ts" to "http://g:443/1.ts",
            "https://g:8443/1.ts" to "http://g:8443/1.ts",
            "http://g/1.ts" to "http://g/1.ts",
            "data:text/plain,x" to null,
            "" to null,
        )
        assertEquals(expected, expected.mapValues { resolved(base, it.key) })
    }

    @Test fun aBaseWithNoPathIsItsRoot() = assertEquals("http://h:443/1.ts", resolved("http://h:443", "1.ts"))
}
