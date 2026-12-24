package io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaylistThumbnailCacheTest {
    @Test fun keepsTheNewestFiveHundredPlaylists() {
        val cache = PlaylistThumbnailCache()
        repeat(500) { cache.put("s", "$it", listOf("t$it")) }
        assertEquals(listOf<String?>("t0"), cache.peek("s", "0"))
        cache.put("s", "500", listOf("t500"))
        assertNull(cache.peek("s", "0"))
        assertEquals(listOf<String?>("t1"), cache.peek("s", "1"))
        assertEquals(listOf<String?>("t500"), cache.peek("s", "500"))
    }
}
