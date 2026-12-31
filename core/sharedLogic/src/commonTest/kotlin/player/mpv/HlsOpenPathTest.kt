package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HlsOpenPathTest {
    // why: the shape of a YouTube master with auto-dubs: audio groups per variant, the original as DEFAULT, every dub as another rendition
    private val master = """
        #EXTM3U
        #EXT-X-INDEPENDENT-SEGMENTS
        #EXT-X-MEDIA:URI="https://m/a233-ar.m3u8",TYPE=AUDIO,GROUP-ID="233",LANGUAGE="ar",NAME="ar - dubbed-auto",DEFAULT=NO,AUTOSELECT=YES
        #EXT-X-MEDIA:URI="https://m/a233-en.m3u8",TYPE=AUDIO,GROUP-ID="233",LANGUAGE="en",NAME="English",DEFAULT=YES,AUTOSELECT=YES
        #EXT-X-MEDIA:URI="https://m/a234-ar.m3u8",TYPE=AUDIO,GROUP-ID="234",LANGUAGE="ar",NAME="ar - dubbed-auto",DEFAULT=NO,AUTOSELECT=YES
        #EXT-X-MEDIA:URI="https://m/a234-en.m3u8",TYPE=AUDIO,GROUP-ID="234",LANGUAGE="en",NAME="English",DEFAULT=YES,AUTOSELECT=YES
        #EXT-X-MEDIA:URI="https://m/a234-pt.m3u8",TYPE=AUDIO,GROUP-ID="234",LANGUAGE="pt-BR",NAME="pt - dubbed-auto",DEFAULT=NO,AUTOSELECT=YES
        #EXT-X-MEDIA:URI="https://m/sub-en.m3u8",TYPE=SUBTITLES,GROUP-ID="vtt",LANGUAGE="en",NAME="English",DEFAULT=NO
        #EXT-X-STREAM-INF:BANDWIDTH=168130,CODECS="avc1.4D400C,mp4a.40.5",RESOLUTION=256x144,AUDIO="233",SUBTITLES="vtt"
        https://m/v144.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=1248435,CODECS="avc1.4D401F,mp4a.40.2",RESOLUTION=1280x720,AUDIO="234",SUBTITLES="vtt"
        https://m/v720.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=4688074,CODECS="avc1.640028,mp4a.40.2",RESOLUTION=1920x1080,AUDIO="234",SUBTITLES="vtt"
        https://m/v1080.m3u8
    """.trimIndent()
    private val url = "https://m/master.m3u8"

    @Test fun opensTheVariantAtTheRateWithTheDefaultAudioOfItsGroup() {
        assertEquals(edlOf("https://m/v720.m3u8", "https://m/a234-en.m3u8"), hlsOpenPath(master, url, "1248435", null, audioOnly = false))
    }

    @Test fun theWantedLanguagePicksItsDub() {
        assertEquals(edlOf("https://m/v720.m3u8", "https://m/a234-pt.m3u8"), hlsOpenPath(master, url, "1248435", "pt", audioOnly = false))
    }

    @Test fun aLanguageTheGroupLacksFallsBackToTheDefault() {
        assertEquals(edlOf("https://m/v144.m3u8", "https://m/a233-en.m3u8"), hlsOpenPath(master, url, "168130", "pt-BR", audioOnly = false))
    }

    @Test fun followsMpvsRateRule() {
        assertEquals(edlOf("https://m/v1080.m3u8", "https://m/a234-en.m3u8"), hlsOpenPath(master, url, "max", null, audioOnly = false))
        assertEquals(edlOf("https://m/v720.m3u8", "https://m/a234-en.m3u8"), hlsOpenPath(master, url, "2000000", null, audioOnly = false))
        assertEquals(edlOf("https://m/v144.m3u8", "https://m/a233-en.m3u8"), hlsOpenPath(master, url, "1", null, audioOnly = false))
    }

    @Test fun audioOnlyOpensTheRenditionAlone() {
        assertEquals("https://m/a234-en.m3u8", hlsOpenPath(master, url, "max", null, audioOnly = true))
    }

    @Test fun aVariantWithItsAudioInsideOpensAloneWithRelativeUrisResolved() {
        val muxed = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=100,RESOLUTION=640x360\nlow/index.m3u8\n"
        assertEquals("https://m/low/index.m3u8", hlsOpenPath(muxed, url, "max", null, audioOnly = false))
    }

    @Test fun aMediaPlaylistHasNoPath() {
        assertNull(hlsOpenPath("#EXTM3U\n#EXTINF:6.0,\nseg1.ts\n", url, "max", null, audioOnly = false))
    }

    @Test fun aVariantThatIsNotAWebAddressGivesNull() {
        assertNull(hlsOpenPath("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000\nfile:///etc/passwd", url, "max", null, audioOnly = false))
    }

    @Test fun anAudioRenditionThatIsNotAWebAddressGivesNull() {
        val m = "#EXTM3U\n#EXT-X-MEDIA:URI=\"av://lavfi:sine\",TYPE=AUDIO,GROUP-ID=\"a\",DEFAULT=YES\n#EXT-X-STREAM-INF:BANDWIDTH=1000,AUDIO=\"a\"\nhttps://m/v.m3u8"
        assertNull(hlsOpenPath(m, url, "max", null, audioOnly = false))
    }
}
