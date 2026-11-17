package io.gitlab.marcosfariasdev.tyba.desktop.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MpvArgsTest {
    @Test fun edlKeepsSeparatorsInUrls() {
        val v = "https://h/v?a=1;b,2"
        assertEquals("edl://!new_stream;!no_clip;!no_chapters;%${v.length}%$v;!new_stream;!no_clip;!no_chapters;%9%https://a", edlOf(v, "https://a"))
    }

    @Test fun headersSplitUserAgent() {
        val (ua, rest) = headerArgs(mapOf("user-agent" to "UA", "Referer" to "r"))
        assertEquals("UA", ua)
        assertEquals(listOf("Referer: r"), rest)
        assertNull(headerArgs(mapOf("X" to "y")).first)
    }

    @Test fun parsesTracks() {
        val m = mapOf(
            "track-list/count" to "2",
            "track-list/0/id" to "1", "track-list/0/type" to "video", "track-list/0/demux-h" to "720",
            "track-list/1/id" to "2", "track-list/1/type" to "sub", "track-list/1/lang" to "en", "track-list/1/external-filename" to "u",
        )
        assertEquals(
            listOf(MpvTrack("1", "video", null, null, 720, null), MpvTrack("2", "sub", "en", null, null, "u")),
            parseTracks { m[it] },
        )
        assertEquals(emptyList(), parseTracks { null })
    }

    @Test fun picksVideoTrack() {
        val t = listOf(360, 720, 1080).map { MpvTrack("$it", "video", null, null, it, null) } + MpvTrack("a", "audio", null, null, null, null)
        assertEquals("720", pickVideoTrack(t, 720))
        assertEquals("360", pickVideoTrack(t, 240))
        assertEquals("1080", pickVideoTrack(t, null))
        assertNull(pickVideoTrack(t.takeLast(1), null))
    }

    @Test fun quotesEscape() {
        assertEquals("\"a\\\"b\\\\c\"", quoted("a\"b\\c"))
    }
}
