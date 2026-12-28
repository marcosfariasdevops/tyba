package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A libmpv stand-in that records each load with the `hls-bitrate` and `start` it was opened with. */
private class OpensMpv : MpvPort {
    val props = mutableMapOf("mute" to "no", "volume" to "100", "pause" to "no")
    val loads = mutableListOf<Triple<String, String?, String?>>()
    private var entry = 0
    override fun get(name: String) = props[name]

    // why: mpv refuses an empty time and keeps the one it had
    override fun set(name: String, value: String) {
        if (name != "start" || value.isNotEmpty()) props[name] = value
    }
    val commands = mutableListOf<String>()
    override fun command(c: String) {
        commands += c
    }
    override fun load(path: String) {
        loads += Triple(path, props["hls-bitrate"], props["start"])
        props["path"] = path
        props["playlist/0/id"] = "${++entry}"
        props.remove("time-pos")
        // why: a new file starts without the tracks added to the last one, and mpv picks anew among the ones it has then
        props.keys.removeAll { it.startsWith("track-list/") || it == "aid" || (it == "sid" && props[it] != "no") }
    }
    override fun stop() {}
    override fun close() {}

    fun playing(seconds: Double, height: Int) {
        props["time-pos"] = "$seconds"
        props["core-idle"] = "no"
        props["track-list/count"] = "1"
        props["track-list/0/id"] = "9"
        props["track-list/0/type"] = "video"
        props["track-list/0/demux-h"] = "$height"
    }
}

class MpvHlsQualityTest {
    private val master = """
        #EXTM3U
        #EXT-X-STREAM-INF:BANDWIDTH=839101,CODECS="vp09.00.50.08",RESOLUTION=2560x1440
        v1440.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=4000000,CODECS="avc1.640028",RESOLUTION=1920x1080
        v1080.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=1500000,CODECS="avc1.64001f",RESOLUTION=1280x720
        v720.m3u8
    """.trimIndent()
    private val mpv = OpensMpv()
    private val engine = inlineEngine(mpv) { master }

    private fun inlineEngine(port: MpvPort, playlist: () -> String?): MpvEngine {
        val dispatcher = UnconfinedTestDispatcher()
        return MpvEngine(CoroutineScope(dispatcher), port, autoPoll = false, fetch = { _, _, _ -> playlist() }, io = dispatcher)
    }
    private val url = "https://h/master.m3u8"

    @Test fun opensTheVariantUnderTheCapAndOffersEverySize() {
        engine.load(MediaSource(url, StreamKind.HLS, maxHeight = 1080, title = "v"))
        assertEquals(Triple("https://h/v1080.m3u8", "4000000", "none"), mpv.loads.single())
        mpv.playing(1.0, 1080)
        engine.poll()
        assertEquals(listOf(1440, 1080, 720), engine.state.value.videoHeights)
    }

    @Test fun aLoadWithNoPositionForgetsTheOneBefore() {
        engine.load(MediaSource("https://h/a.mp4", StreamKind.PROGRESSIVE, title = "a", startMillis = 90_000))
        engine.load(MediaSource("https://h/b.mp4", StreamKind.PROGRESSIVE, title = "b"))
        engine.load(MediaSource("https://h/c.mp4", StreamKind.PROGRESSIVE, title = "c", startMillis = 90_000, live = true))
        assertEquals(listOf("+90.0", "none", "none"), mpv.loads.map { it.third })
    }

    @Test fun aNewCapReopensAtThePlayhead() {
        engine.load(MediaSource(url, StreamKind.HLS, maxHeight = 1080, title = "v"))
        mpv.playing(42.0, 1080)
        engine.poll()
        engine.setMaxHeight(720)
        assertEquals(Triple("https://h/v720.m3u8", "1500000", "+42.0"), mpv.loads.last())
        assertEquals(42_000, engine.state.value.positionMillis)
        engine.setMaxHeight(720)
        assertEquals(2, mpv.loads.size)
    }

    @Test fun captionsAddedLateWaitForTheFileAndAreAddedAgainAfterANewCap() {
        val add = "async sub-add \"/c/t.vtt\" auto"
        engine.load(MediaSource(url, StreamKind.HLS, maxHeight = 1080, title = "v"))
        engine.addSubtitles(Subtitle("/c/t.vtt", "und", "Transcript", format = "vtt"), emptyList())
        engine.poll()
        assertTrue(add !in mpv.commands)
        mpv.playing(42.0, 1080)
        repeat(3) { engine.poll() }
        assertEquals(1, mpv.commands.count { it == add })
        assertEquals(1, mpv.loads.size)
        mpv.commands.clear()
        engine.setMaxHeight(720)
        mpv.playing(42.0, 720)
        engine.poll()
        assertEquals(listOf(add), mpv.commands.filter { "sub-" in it })
    }

    @Test fun theCaptionsAndAudioInUseSurviveANewCap() {
        engine.load(MediaSource(url, StreamKind.HLS, maxHeight = 1080, subtitles = listOf(Subtitle("/c/a.vtt", "en", "A")), title = "v"))
        fun showsSubtitle(id: String) {
            mpv.props["track-list/count"] = "3"
            mpv.props["track-list/2/id"] = "2"
            mpv.props["track-list/2/type"] = "audio"
            mpv.props["track-list/1/id"] = id
            mpv.props["track-list/1/type"] = "sub"
            mpv.props["track-list/1/external-filename"] = "/c/a.vtt"
        }
        mpv.playing(42.0, 1080)
        engine.poll()
        showsSubtitle("1")
        engine.selectAudio("2")
        engine.selectSubtitle("1")
        engine.poll()
        engine.setMaxHeight(720)
        assertEquals("no", mpv.props["sid"])
        mpv.playing(42.0, 720)
        engine.poll()
        showsSubtitle("1")
        engine.poll()
        assertEquals("1", engine.state.value.selectedSubtitle)
        assertEquals("2", engine.state.value.selectedAudio)
    }

    @Test fun aStreamThatIsNotHlsKeepsTheDefault() {
        engine.load(MediaSource("https://h/v.mp4", StreamKind.PROGRESSIVE, maxHeight = 720, title = "v"))
        assertEquals("max", mpv.loads.single().second)
    }

    @Test fun anUnreadableMasterFallsBackToTheTracks() {
        val e = inlineEngine(mpv) { null }
        e.load(MediaSource(url, StreamKind.HLS, maxHeight = 720, title = "v"))
        assertEquals("max", mpv.loads.single().second)
        mpv.playing(1.0, 1440)
        e.poll()
        assertEquals(listOf(1440), e.state.value.videoHeights)
    }

    @Test fun aLiveStreamOpensTheMaster() {
        engine.load(MediaSource(url, StreamKind.HLS, live = true, maxHeight = 1080, title = "v"))
        assertEquals(url, mpv.loads.single().first)
    }
}
