package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlainAddressesTest {
    @Test fun anAddressOverTlsNamesItsPort() {
        for ((url, plain) in mapOf(
            "https://h/a?b=https://x/#c" to "http://h:443/a?b=https://x/#c",
            "HTTPS://h" to "http://h:443",
            "https://h?q" to "http://h:443?q",
            "https://h:8443/a" to "http://h:8443/a",
            "https://h:/a" to "http://h:443/a",
            "https://u:p@h/a" to "http://u:p@h:443/a",
            "https://[2001:db8::1]/a" to "http://[2001:db8::1]:443/a",
            "https://[2001:db8::1]:1/a" to "http://[2001:db8::1]:1/a",
            "//cdn/a" to "http://cdn:443/a",
        )) {
            assertEquals(plain, withoutTls(url))
        }
    }

    @Test fun anyOtherAddressStays() {
        for (url in listOf("a/b.ts", "/a", "?a=https://h/", "http://h/a", "httpproxy://h/a", "httpsx://h", "")) assertEquals(url, withoutTls(url))
    }

    @Test fun onlyAPlaylistOrAnMpdIsAManifest() {
        for (start in listOf("#EXTM3U\n", "\u00EF\u00BB\u00BF#EXTM3U", "<?xml version=\"1.0\"?>\n<MPD ", "\n <MPD>")) assertTrue(isManifest(start), start)
        // why: an encrypted segment can begin with any byte
        for (start in listOf("<", "<\u0001\u00FF", "<tt xmlns=", "#EXT", "G@", "", " #EXTM3U", "x<MPD")) assertFalse(isManifest(start), start)
    }

    @Test fun aPlaylistKeepsAllButTheAddressesItNames() {
        val text = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://k/1?next=https://k/2",IV=0x0
            #EXT-X-MAP:URI=https://h/init.mp4,BYTERANGE="1@0"
            #EXT-X-MEDIA:TYPE=AUDIO,NAME="https://name/",URI="//cdn/a.m3u8"
            #EXT-X-SESSION-DATA:DATA-ID="x",VALUE="https://value/"
            #EXTINF:5,https://title/
            https://h/1.ts?uri=https://h/2
            2.ts?uri=https://h/2
            //cdn/3.ts
            httpproxy://h/4.ts
        """.trimIndent().replace("\n", "\r\n")
        val plain = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="http://k:443/1?next=https://k/2",IV=0x0
            #EXT-X-MAP:URI=http://h:443/init.mp4,BYTERANGE="1@0"
            #EXT-X-MEDIA:TYPE=AUDIO,NAME="https://name/",URI="http://cdn:443/a.m3u8"
            #EXT-X-SESSION-DATA:DATA-ID="x",VALUE="https://value/"
            #EXTINF:5,https://title/
            http://h:443/1.ts?uri=https://h/2
            2.ts?uri=https://h/2
            http://cdn:443/3.ts
            httpproxy://h/4.ts
        """.trimIndent().replace("\n", "\r\n")
        assertEquals(plain, manifestWithoutTls(text))
        assertEquals("\u00EF\u00BB\u00BF#EXTM3U\nhttp://h:443/1", manifestWithoutTls("\u00EF\u00BB\u00BF#EXTM3U\nhttps://h/1"))
    }

    @Test fun anMpdKeepsAllButTheAddressesItNames() {
        val text = """
            <MPD xmlns="https://ns/" xmlns:x="//ns/"><BaseURL>https://h/a/</BaseURL><mpd:BaseURL serviceLocation="b">
              //cdn/a?x=https://y/&amp;z</mpd:BaseURL><BaseURL><![CDATA[https://h/c]]></BaseURL><BaseURL>rel/</BaseURL>
            <EssentialProperty schemeIdUri="https://scheme/"/><Initialization sourceURL='https://h/i'/><SegmentURL media="https://h:1/1" index = "https://h/x"/>
            <SegmentTemplate initialization="https://h/${'$'}RepresentationID${'$'}?u=https://y/" media="1.m4s"/></MPD>
        """.trimIndent()
        val plain = """
            <MPD xmlns="https://ns/" xmlns:x="//ns/"><BaseURL>http://h:443/a/</BaseURL><mpd:BaseURL serviceLocation="b">
              http://cdn:443/a?x=https://y/&amp;z</mpd:BaseURL><BaseURL><![CDATA[http://h:443/c]]></BaseURL><BaseURL>rel/</BaseURL>
            <EssentialProperty schemeIdUri="https://scheme/"/><Initialization sourceURL='http://h:443/i'/><SegmentURL media="http://h:1/1" index = "http://h:443/x"/>
            <SegmentTemplate initialization="http://h:443/${'$'}RepresentationID${'$'}?u=https://y/" media="1.m4s"/></MPD>
        """.trimIndent()
        assertEquals(plain, manifestWithoutTls(text))
    }
}
