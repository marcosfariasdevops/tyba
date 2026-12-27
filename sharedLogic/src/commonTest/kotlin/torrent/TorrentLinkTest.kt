package io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TorrentLinkTest {
    private val v1 = "5c1f0e9ab37d42c68f10a2b3c4d5e6f708192a3b"
    private val v2 = "ab".repeat(32)

    @Test fun aLinkNamesItsTorrentWhateverTheHashIsWrittenIn() {
        assertEquals(v1, torrentLink("magnet:?xt=urn:btih:$v1")?.id)
        assertEquals(v1, torrentLink("  MAGNET:?dn=x&xt=URN:BTIH:${v1.uppercase()}\n")?.id)
        // The base32 form of the 20 bytes 0x00 to 0x13
        assertEquals("000102030405060708090a0b0c0d0e0f10111213", torrentLink("magnet:?xt=urn:btih:AAAQEAYEAUDAOCAJBIFQYDIOB4IBCEQT")?.id)
    }

    @Test fun aHybridLinkIsKnownByItsFirstVersionAndANewOneByTheStartOfItsHash() {
        assertEquals(v2.take(40), torrentLink("magnet:?xt=urn:btmh:1220$v2")?.id)
        assertEquals(v1, torrentLink("magnet:?xt=urn:btmh:1220$v2&xt=urn:btih:$v1")?.id)
        assertEquals(v1, torrentLink("magnet:?xt.1=urn:btih:$v1&xt.2=urn:btmh:1220$v2")?.id)
    }

    @Test fun theNameIsDecodedAndCleaned() {
        assertEquals("Harbor Lights – S01", torrentLink("magnet:?xt=urn:btih:$v1&dn=Harbor+Lights%20%E2%80%93%20S01")?.name)
        assertEquals("a b", torrentLink("magnet:?xt=urn:btih:$v1&dn=a%0A%00%E2%80%AEb")?.name)
        assertNull(torrentLink("magnet:?xt=urn:btih:$v1&dn=%0A")?.name)
        assertEquals("50%", torrentLink("magnet:?xt=urn:btih:$v1&dn=50%")?.name)
        assertNull(torrentLink("magnet:?xt=urn:btih:$v1")?.name)
    }

    @Test fun whatIsNotAMagnetLinkIsRefused() {
        listOf(
            "", "https://h.example/a.torrent", "magnet:", "magnet:?dn=x", "magnet:?xt=urn:btih:xyz", "magnet:?xt=urn:btih:${v1}0", "magnet:?xt=urn:sha1:$v1",
            "magnet:?xt=urn:btmh:1114$v2", "magnet:?xt=urn:btih:$v1 and more", "magnet:?xt=urn:btih:$v1&dn=" + "a".repeat(70_000),
        ).forEach { assertNull(torrentLink(it), it.take(60)) }
    }

    @Test fun aShortLinkKeepsOnlyWhatFindsTheTorrent() {
        assertEquals("magnet:?xt=urn:btih:$v1&dn=x&tr=udp%3A%2F%2Ft.example", torrentLink("magnet:?xl=9&dn=x&x.pe=192.0.2.1:1&tr=udp%3A%2F%2Ft.example&xt=urn:btih:$v1&ws=https://w.example")?.short()?.magnet)
        val long = torrentLink("magnet:?xt=urn:btih:$v1" + (1..500).joinToString("") { "&tr=udp%3A%2F%2Ftracker$it.example" })
        val short = assertNotNull(long?.short())
        assertTrue(short.magnet.length <= 4096 && "tracker1.example" in short.magnet)
        assertEquals(v1, short.id)
        // Its name alone is too long
        assertEquals("magnet:?xt=urn:btih:$v1", torrentLink("magnet:?xt=urn:btih:$v1&dn=" + "a".repeat(5_000))?.short()?.magnet)
    }

    @Test fun aLinkNeverTellsWhatItIs() {
        assertEquals("TorrentLink", torrentLink("magnet:?xt=urn:btih:$v1&dn=x").toString())
    }
}
