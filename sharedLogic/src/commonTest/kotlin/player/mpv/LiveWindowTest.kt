package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LiveWindowTest {
    private val media = "#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXTINF:5.0,\nseg1.ts\n#EXTINF:5.0,\nseg2.ts\n#EXTINF:5.0,\nseg3.ts\n"

    @Test fun readsTheMediaPlaylistBehindAMaster() = runTest {
        val master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nvariant/index.m3u8\n#EXT-X-STREAM-INF:BANDWIDTH=2\nother.m3u8\n"
        val pages = mapOf("https://h/live/master.m3u8" to master, "https://h/live/variant/index.m3u8" to media)
        assertEquals(HlsWindow(3, 5000), hlsWindowOf("https://h/live/master.m3u8") { pages[it] })
    }

    @Test fun onDemandAndUnreadablePlaylistsHaveNoWindow() = runTest {
        assertNull(hlsWindowOf("https://h/v.m3u8") { media + "#EXT-X-ENDLIST\n" })
        assertNull(hlsWindowOf("https://h/v.m3u8") { null })
    }

    @Test fun readsTheCachedRange() {
        assertEquals(-0.0..9.966666, cachedRangeOf("""{"cache-end":9.9,"seekable-ranges":[{"start":-0.000000,"end":9.966666}],"eof":false}"""))
        assertNull(cachedRangeOf("""{"seekable-ranges":[]}"""))
    }
}
