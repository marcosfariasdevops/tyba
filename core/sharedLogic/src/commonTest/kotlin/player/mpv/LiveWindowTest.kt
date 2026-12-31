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

    @Test fun readsEveryCachedRange() {
        assertEquals(listOf(-0.0..9.966666), cachedRangesOf("""{"cache-end":9.9,"seekable-ranges":[{"start":-0.000000,"end":9.966666}],"eof":false}"""))
        assertEquals(listOf(0.0..30.0, 100.0..120.0), cachedRangesOf("""{"seekable-ranges":[{"start":0.0,"end":30.0},{"start":100.0,"end":120.0}],"ts-per-stream":[{"start":1.0,"end":2.0}]}"""))
        assertEquals(emptyList(), cachedRangesOf("""{"seekable-ranges":[]}"""))
        assertEquals(emptyList(), cachedRangesOf(null))
    }
}
