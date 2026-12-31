package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FakeFileServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

private const val HOUR = 3_600_000L
private const val SKIP = "lavfi=[silenceremove=stop_periods=-1:stop_duration=0.5:stop_threshold=-45dB]"
private const val NORMALIZE = "lavfi=[dynaudnorm=f=250:g=15]"

class RoutedMpvEngineTest {
    private val mpv = FakeMpv()
    private val time = TestTimeSource()
    private val master = """
        #EXTM3U
        #EXT-X-STREAM-INF:BANDWIDTH=839101,CODECS="vp09.00.50.08",RESOLUTION=2560x1440
        v1440.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=4000000,CODECS="avc1.640028",RESOLUTION=1920x1080
        v1080.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=1500000,CODECS="avc1.64001f",RESOLUTION=1280x720
        v720.m3u8
    """.trimIndent()
    private val live = "#EXTM3U\n" + "#EXTINF:5.0,\nseg.ts\n".repeat(720)
    private val hls = "https://h/master.m3u8"

    private fun engine(route: MpvRoute = FakeMpvRoute()) = RoutedMpvEngine(CoroutineScope(UnconfinedTestDispatcher()), mpv, route, pollOn = null, time = time)

    private fun file(url: String = "https://h/v.mp4", headers: Map<String, String> = emptyMap()) = MediaSource(url, StreamKind.PROGRESSIVE, headers = headers, title = "v")

    private fun openLive(route: FakeMpvRoute = FakeMpvRoute { live }) = engine(route).also {
        it.load(MediaSource("https://h/live.m3u8", StreamKind.HLS, live = true, title = "live"))
        mpv.playing(1.0)
        it.poll()
    }

    @Test fun aLoadGoesOutThroughTheProxyWithItsHeaders() {
        val e = engine()
        e.load(file(headers = mapOf("user-agent" to "UA", "Referer" to "https://r/")))
        val load = mpv.loads.single()
        assertEquals("http://h:443/v.mp4", load.path)
        assertEquals("http://tyba:one@127.0.0.1:1", load["http-proxy"])
        assertEquals("UA", load["user-agent"])
        assertEquals(listOf("change-list http-header-fields clr \"\"", "change-list http-header-fields append \"Referer: https://r/\""), mpv.commands.filter { "http-header" in it })
    }

    @Test fun nothingOpensWithoutAProxy() {
        for (route in listOf(
            FakeMpvRoute(proxy = null),
            FakeMpvRoute(proxy = " "),
            object : MpvRoute by FakeMpvRoute() {
                override fun proxy(source: MediaSource): String = error("no socket")
            },
        )) {
            val e = engine(route)
            e.load(file())
            assertNotNull(e.state.value.error)
            assertFalse(e.state.value.loaded)
        }
        assertEquals(0, mpv.loads.size)
    }

    @Test fun aRefusedSourceStopsTheLastOneAndSaysWhy() {
        val e = engine()
        e.load(file())
        e.load(file("http://h/v.mp4"))
        assertEquals(1, mpv.loads.size)
        assertNull(mpv.props["path"])
        assertTrue("https" in e.state.value.error.orEmpty())
        e.load(file())
        assertNull(e.state.value.error)
    }

    @Test fun aLostProxyReopensTheFileWhereItWas() {
        val route = FakeMpvRoute()
        val e = engine(route)
        e.load(file())
        mpv.playing(42.0)
        e.poll()
        route.proxy = "http://tyba:two@127.0.0.1:2"
        e.poll()
        assertEquals(route.proxy, mpv.loads.last()["http-proxy"])
        assertEquals("+42.0", mpv.loads.last()["start"])
        e.poll()
        assertEquals(2, mpv.loads.size)
    }

    @Test fun aProxyThatCannotBeHadLeavesWhatPlaysAlone() {
        val route = FakeMpvRoute()
        val e = engine(route)
        e.load(file())
        route.proxy = null
        mpv.playing(1.0)
        e.poll()
        assertEquals("http://tyba:one@127.0.0.1:1", mpv.props["http-proxy"])
        assertTrue(e.state.value.started)
    }

    private val late = Subtitle(url = "/c/t.vtt", language = "und", label = "Transcript", format = "vtt")

    @Test fun lateCaptionsWaitForTheFileToOpenAndReloadNothing() {
        val e = engine()
        e.load(file().copy(startMillis = 60_000))
        e.addSubtitles(late, emptyList())
        e.poll()
        assertTrue("async sub-add \"/c/t.vtt\" auto" !in mpv.commands)
        mpv.playing(61.0)
        repeat(3) { e.poll() }
        assertEquals(1, mpv.commands.count { it == "async sub-add \"/c/t.vtt\" auto" })
        assertEquals(1, mpv.loads.size)
        assertEquals(61_000, e.state.value.positionMillis)
        assertEquals("Transcript", e.state.value.subtitleTracks.single().label)
        assertNull(e.state.value.selectedSubtitle)
    }

    @Test fun lateCaptionsAreAddedAgainWhenTheFileIsOpenedAgain() {
        val route = FakeMpvRoute()
        val e = engine(route)
        e.load(file())
        mpv.playing(1.0)
        e.poll()
        e.addSubtitles(late, emptyList())
        e.poll()
        mpv.commands.clear()
        listOf("two", "three").forEach { login ->
            route.proxy = "http://tyba:$login@127.0.0.1:2"
            e.poll()
            mpv.playing(1.0)
            e.poll()
        }
        assertEquals(3, mpv.loads.size)
        assertEquals(List(2) { "async sub-add \"/c/t.vtt\" auto" }, mpv.commands)
    }

    // why: mpv shows a subtitle that it reads again, so one that is not in use waits until it is picked
    @Test fun newLinesAreReadAtOnceForTheCaptionsInUseAndElseWhenTheyArePicked() {
        val route = FakeMpvRoute()
        val e = engine(route)
        e.load(file())
        e.addSubtitles(late, emptyList())
        // the file is read once mpv is told of it
        e.updateSubtitles(late, emptyList())
        mpv.playing(1.0)
        repeat(3) { e.poll() }
        e.updateSubtitles(late, emptyList())
        e.selectSubtitle(null)
        assertTrue(mpv.commands.none { it.startsWith("async sub-reload") })
        val id = e.state.value.subtitleTracks.single().id
        e.selectSubtitle(id)
        assertEquals(1, mpv.commands.count { it == "async sub-reload $id" })
        e.updateSubtitles(late, emptyList())
        assertEquals(2, mpv.commands.count { it == "async sub-reload $id" })
        // nothing new
        e.selectSubtitle(id)
        assertEquals(2, mpv.commands.count { it == "async sub-reload $id" })
        // a file opened again reads them anew
        e.selectSubtitle(null)
        e.updateSubtitles(late, emptyList())
        route.proxy = "http://tyba:two@127.0.0.1:2"
        e.poll()
        mpv.playing(1.0)
        repeat(2) { e.poll() }
        e.selectSubtitle(e.state.value.subtitleTracks.single().id)
        assertEquals(2, mpv.commands.count { it.startsWith("async sub-reload") })
    }

    // why: mpv loads every sub-files entry before it plays the file, so one server that never answers would hold the video
    @Test fun theSubtitlesOfASourceAreAddedOnceItsFileIsOpen() {
        val e = engine()
        e.load(file().copy(subtitles = listOf(Subtitle("/c/a.vtt", "en"), Subtitle("/c/b.vtt", "pt"))))
        e.poll()
        assertEquals(emptyList(), mpv.commands.filter { "sub-" in it })
        mpv.playing(1.0)
        repeat(3) { e.poll() }
        assertEquals(listOf("async sub-add \"/c/a.vtt\" auto", "async sub-add \"/c/b.vtt\" auto"), mpv.commands.filter { "sub-" in it })
    }

    @Test fun subtitlesKeepTheOrderOfTheSourceWhateverOrderTheyArriveIn() {
        val e = engine()
        e.load(file().copy(subtitles = listOf(Subtitle("/c/a.vtt", "en", "A"), Subtitle("/c/b.vtt", "pt", "B"))))
        mpv.playing(1.0)
        mpv.track(1, "1", "sub", "external-filename" to "/c/b.vtt")
        mpv.track(2, "2", "sub", "external-filename" to "/c/a.vtt")
        e.poll()
        assertEquals(listOf("A", "B"), e.state.value.subtitleTracks.map { it.label })
    }

    @Test fun theCaptionsAndAudioInUseSurviveAFileOpenedAgain() {
        val route = FakeMpvRoute()
        val e = engine(route)
        e.load(file().copy(subtitles = listOf(Subtitle("/c/a.vtt", "en", "A"), Subtitle("/c/b.vtt", "pt", "B"))))
        fun opened() {
            mpv.playing(1.0)
            mpv.track(1, "2", "audio")
        }
        opened()
        e.poll()
        e.poll()
        e.selectAudio("2")
        e.selectSubtitle(e.state.value.subtitleTracks.single { it.label == "B" }.id)
        e.poll()
        route.proxy = "http://tyba:two@127.0.0.1:2"
        e.poll()
        assertEquals("no", mpv.props["sid"])
        opened()
        repeat(3) { e.poll() }
        assertEquals("2", e.state.value.selectedAudio)
        assertEquals("B", e.state.value.subtitleTracks.single { it.id == e.state.value.selectedSubtitle }.label)
    }

    // why: mpv takes the language of an added file from its name, "WEB" in Show.S01E08.WEB.vtt
    @Test fun theSourcesLanguageWinsOverTheOneMpvReadsInAFileName() {
        val e = engine()
        e.load(file().copy(subtitles = listOf(Subtitle("/c/Show.WEB.vtt", "en", "English"))))
        mpv.playing(1.0)
        mpv.track(1, "1", "sub", "external-filename" to "/c/Show.WEB.vtt", "lang" to "WEB")
        e.poll()
        assertEquals("en", e.state.value.subtitleTracks.single().language)
    }

    @Test fun aFileOfTheAppsOwnServerKeepsMpvsLongerWait() {
        val e = engine()
        e.load(file())
        assertEquals("20", mpv.props["network-timeout"])
        e.load(file().copy(servedBy = FakeFileServer()))
        assertEquals("60", mpv.props["network-timeout"])
    }

    @Test fun mpvGivesUpOnAServerThatSendsNothing() {
        assertEquals("20", mpvOptions()["network-timeout"])
    }

    @Test fun captionsForNothingLoadedAreDropped() {
        val e = engine()
        e.addSubtitles(late, emptyList())
        e.load(file())
        mpv.playing(1.0)
        repeat(2) { e.poll() }
        assertEquals(emptyList(), e.state.value.subtitleTracks)
    }

    @Test fun aFileOfThisDeviceIsNotReopenedForAProxy() {
        val route = FakeMpvRoute()
        val e = engine(route)
        e.load(file("file:/d/a%20b.mp4"))
        assertEquals("/d/a b.mp4", mpv.loads.single().path)
        route.proxy = "http://tyba:two@127.0.0.1:2"
        mpv.playing(1.0)
        e.poll()
        assertEquals(1, mpv.loads.size)
        assertEquals(route.proxy, mpv.props["http-proxy"])
    }

    @Test fun separateAudioIsJoined() {
        val e = engine()
        e.load(file().copy(audioUrl = "https://h/a.webm", startMillis = 1_500))
        assertEquals(edlOf("http://h:443/v.mp4", "http://h:443/a.webm"), mpv.loads.single().path)
        assertEquals("+1.5", mpv.loads.single()["start"])
        mpv.playing(2.0)
        e.poll()
        assertEquals("video+audio", e.state.value.stats.streamKind)
    }

    @Test fun aStartPositionEndsWithItsLoad() {
        val e = engine()
        e.load(file().copy(startMillis = 42_000))
        e.load(file())
        assertEquals(listOf<String?>("+42.0", "none"), mpv.loads.map { it["start"] })
    }

    @Test fun audioAloneOpensNoPicture() {
        engine().load(file().copy(audioOnly = true, audioLanguage = "pt"))
        assertEquals("no", mpv.loads.single()["vid"])
        assertEquals("pt", mpv.loads.single()["alang"])
    }

    @Test fun aLoadThatNeverOpensReportsAnErrorAfterTheGrace() {
        mpv.opens = false
        val e = engine()
        e.load(file())
        time += 1.seconds
        e.poll()
        assertNull(e.state.value.error)
        time += 2.seconds
        e.poll()
        assertNotNull(e.state.value.error)
        assertFalse(e.state.value.buffering)
    }

    @Test fun aSlowMasterDoesNotCountAgainstTheGrace() {
        mpv.opens = false
        val page = CompletableDeferred<String?>()
        val e = engine(FakeMpvRoute { page.await() })
        e.load(MediaSource(hls, StreamKind.HLS, title = "v"))
        time += 3.seconds
        e.poll()
        page.complete(master)
        time += 1.seconds
        e.poll()
        assertNull(e.state.value.error)
        time += 2.seconds
        e.poll()
        assertNotNull(e.state.value.error)
    }

    @Test fun aMasterThatArrivesAfterTheNextLoadOpensNothing() {
        val page = CompletableDeferred<String?>()
        val e = engine(FakeMpvRoute { page.await() })
        e.load(MediaSource(hls, StreamKind.HLS, title = "v"))
        e.load(file())
        page.complete(master)
        assertEquals(listOf("http://h:443/v.mp4"), mpv.loads.map { it.path })
    }

    @Test fun theLastFileIsGoneWhileAPlaylistIsFetched() {
        val e = engine(FakeMpvRoute { awaitCancellation() })
        e.load(file())
        assertNotNull(mpv.props["path"])
        e.load(MediaSource(hls, StreamKind.HLS, title = "v"))
        assertNull(mpv.props["path"])
        e.poll()
        assertNull(e.state.value.error)
    }

    @Test fun hlsOpensTheVariantUnderTheCapAndOffersEverySize() {
        val e = engine(FakeMpvRoute { master })
        e.load(MediaSource(hls, StreamKind.HLS, maxHeight = 1080, title = "v"))
        assertEquals("http://h:443/v1080.m3u8", mpv.loads.single().path)
        assertEquals("4000000", mpv.loads.single()["hls-bitrate"])
        mpv.playing(42.0)
        e.poll()
        assertEquals(listOf(1440, 1080, 720), e.state.value.videoHeights)
        e.setMaxHeight(720)
        assertEquals("http://h:443/v720.m3u8", mpv.loads.last().path)
        assertEquals("+42.0", mpv.loads.last()["start"])
        e.setMaxHeight(720)
        assertEquals(2, mpv.loads.size)
    }

    @Test fun aLiveStreamOpensItsMaster() {
        engine(FakeMpvRoute { master }).load(MediaSource(hls, StreamKind.HLS, live = true, maxHeight = 1080, title = "v"))
        assertEquals("http://h:443/master.m3u8", mpv.loads.single().path)
    }

    @Test fun anUnreadableMasterFallsBackToTheTracks() {
        val e = engine(FakeMpvRoute { error("no route") })
        e.load(MediaSource(hls, StreamKind.HLS, maxHeight = 720, title = "v"))
        assertEquals("max", mpv.loads.single()["hls-bitrate"])
        mpv.playing(1.0, height = 1440)
        mpv.track(1, "10", "video", "demux-h" to "720")
        e.poll()
        assertEquals("10", mpv.props["vid"])
        assertEquals(listOf(1440, 720), e.state.value.videoHeights)
        e.setMaxHeight(null)
        assertEquals("9", mpv.props["vid"])
    }

    @Test fun theLiveWindowIsReadFromTheEdgeAndSlides() {
        val e = openLive()
        assertEquals(HOUR, e.state.value.durationMillis)
        assertEquals(HOUR - 15_000 + 1_000, e.state.value.positionMillis)
        assertEquals(10_000, e.state.value.seekableStartMillis)
        assertTrue(e.state.value.atLiveEdge)
        time += 60.seconds
        e.poll()
        assertEquals(HOUR + 60_000, e.state.value.durationMillis)
        assertEquals(70_000, e.state.value.seekableStartMillis)
    }

    @Test fun aLiveSeekOutsideTheCacheReopensThatFarBack() {
        val e = openLive()
        e.seekTo(600_000)
        assertEquals(demuxerOptions(600), mpv.loads.last()["demuxer-lavf-o"])
        assertEquals(600_000, e.state.value.positionMillis)
        mpv.playing(0.5)
        e.poll()
        assertEquals(600_500, e.state.value.positionMillis)
        assertFalse(e.state.value.atLiveEdge)
        e.seekToLiveEdge()
        assertEquals(demuxerOptions(3), mpv.loads.last()["demuxer-lavf-o"])
        e.seekTo(0)
        assertEquals(demuxerOptions(718), mpv.loads.last()["demuxer-lavf-o"])
    }

    @Test fun aLiveSeekInsideTheCacheStaysInTheFile() {
        val e = openLive()
        e.seekTo(600_000)
        mpv.playing(2.0, cachedUpTo = 30.0)
        e.poll()
        e.seekTo(610_000)
        assertEquals("seek 10.0 absolute", mpv.commands.last())
        assertEquals(2, mpv.loads.size)
    }

    @Test fun aLostProxyReopensALiveStreamWhereItWas() {
        val route = FakeMpvRoute { live }
        val e = openLive(route)
        e.seekTo(600_000)
        mpv.playing(0.0)
        e.poll()
        route.proxy = "http://tyba:two@127.0.0.1:2"
        e.poll()
        assertEquals(demuxerOptions(600), mpv.loads.last()["demuxer-lavf-o"])
        assertEquals(route.proxy, mpv.loads.last()["http-proxy"])
    }

    @Test fun aPollOfThePreviousOpenIsIgnored() {
        val e = openLive()
        e.seekTo(600_000)
        mpv.props["playlist/0/id"] = "1"
        mpv.playing(9.0)
        e.poll()
        assertEquals(600_000, e.state.value.positionMillis)
    }

    @Test fun aDroppedLiveStreamIsReopenedOnce() {
        val e = engine()
        e.load(file().copy(live = true))
        mpv.playing(5.0)
        mpv.props["eof-reached"] = "yes"
        e.poll()
        assertEquals(2, mpv.loads.size)
        mpv.playing(5.0)
        mpv.props["eof-reached"] = "yes"
        e.poll()
        assertEquals(2, mpv.loads.size)
        assertFalse(e.state.value.ended)
        e.seekToLiveEdge()
        assertEquals("seek 100 absolute-percent", mpv.commands.last())
    }

    @Test fun aSeekBackFromTheEndIsNoLongerTheEndAtOnce() {
        val e = engine()
        e.load(file())
        mpv.playing(60.0)
        mpv.props["eof-reached"] = "yes"
        e.poll()
        assertTrue(e.state.value.ended)
        e.seekTo(30_000)
        assertEquals("seek 30.0 absolute", mpv.commands.last())
        assertFalse(e.state.value.ended)
        assertEquals(30_000, e.state.value.positionMillis)
    }

    @Test fun tracksCarryTheLabelsOfTheirSource() {
        val e = engine()
        e.load(file().copy(subtitles = listOf(Subtitle(url = "file:/s/a%20b.vtt", language = "pt", label = "Português")), maxAudioBitsPerSecond = 100_000))
        mpv.playing(1.0)
        mpv.track(1, "1", "audio", "lang" to "en", "title" to "Main", "demux-bitrate" to "160000")
        mpv.track(2, "2", "audio", "lang" to "en", "demux-bitrate" to "64000")
        mpv.track(3, "3", "sub", "external-filename" to "/s/a b.vtt", "title" to "a b.vtt")
        mpv.track(4, "4", "sub", "title" to "Inside", "lang" to "en")
        e.poll()
        assertEquals("2", mpv.props["aid"])
        assertEquals("2", e.state.value.selectedAudio)
        assertEquals(listOf(Track("1", "Main", "en"), Track("2", null, "en")), e.state.value.audioTracks)
        assertEquals(listOf(Track("3", "Português", "pt"), Track("4", "Inside", "en")), e.state.value.subtitleTracks)
        assertNull(e.state.value.selectedSubtitle)
        e.selectSubtitle("3")
        e.selectAudio("1")
        e.poll()
        assertEquals("3", e.state.value.selectedSubtitle)
        assertEquals("1", e.state.value.selectedAudio)
        e.selectSubtitle(null)
        assertEquals("no", mpv.props["sid"])
    }

    @Test fun theControlsReachMpvAndOutliveALoad() {
        val e = engine()
        e.setVolume(0.8f)
        e.setVolumeBoost(1.5f)
        e.setVideoScaleMode(VideoScaleMode.CROP)
        e.setSubtitleDelay(50_000)
        e.setSubtitleAppearance(SubtitleAppearance(scale = 1.5f, backgroundAlpha = 1f))
        e.setSpeed(1.25f)
        e.load(file())
        with(mpv.loads.single()) {
            assertEquals("120.0", get("volume"))
            assertEquals("yes" to "1.0", get("keepaspect") to get("panscan"))
            assertEquals("10.0", get("sub-delay"))
            assertEquals("1.5" to "#FF000000", get("sub-scale") to get("sub-back-color"))
        }
        mpv.playing(1.0)
        e.poll()
        with(e.state.value) {
            assertEquals(1.5f to 0.8f, volumeBoost to volume)
            assertEquals(VideoScaleMode.CROP, videoScaleMode)
            assertEquals(10_000, subtitleDelayMillis)
            assertEquals(1.25f, speed)
        }
        e.setVideoScaleMode(VideoScaleMode.STRETCH)
        assertEquals("no" to "0.0", mpv.props["keepaspect"] to mpv.props["panscan"])
        e.pause()
        e.frameStep(forward = true)
        e.frameStep(forward = false)
        assertEquals("yes", mpv.props["pause"])
        assertEquals(listOf("frame-step", "frame-back-step"), mpv.commands.takeLast(2))
        e.play()
        assertEquals("no", mpv.props["pause"])
    }

    @Test fun silenceIsSkippedOnceTheTracksShowNoPicture() {
        val e = engine()
        assertTrue(e.audioFilters)
        e.setSkipSilence(true)
        e.load(file())
        assertEquals("", mpv.loads.single()["af"])
        mpv.track(0, "1", "audio")
        e.poll()
        assertEquals(SKIP, mpv.props["af"])
        e.load(file("https://h/video.mp4"))
        assertEquals("", mpv.loads.last()["af"])
    }

    @Test fun silenceIsNotSkippedUnderAPictureThatIsOff() {
        val e = engine()
        e.load(file())
        mpv.playing(1.0)
        e.poll()
        // why: the app left the screen (BackgroundVideo), and the picture comes back in time with the sound
        mpv.props["vid"] = "no"
        e.setSkipSilence(true)
        e.poll()
        assertEquals("", mpv.props["af"])
    }

    @Test fun theSoundOfAVideoAloneSkipsSilence() {
        val e = engine()
        e.setSkipSilence(true)
        e.load(MediaSource("https://h/v.mp4", StreamKind.PROGRESSIVE, audioOnly = true, title = "v"))
        assertEquals(SKIP, mpv.loads.single()["af"])
        mpv.playing(1.0)
        e.poll()
        assertEquals(SKIP, mpv.props["af"])
    }

    @Test fun volumeIsNormalizedWithAndWithoutAPicture() {
        val e = engine()
        e.setNormalizeVolume(true)
        e.load(file())
        assertEquals(NORMALIZE, mpv.loads.single()["af"])
        mpv.playing(1.0)
        e.poll()
        assertEquals(NORMALIZE, mpv.props["af"])
        e.setNormalizeVolume(false)
        assertEquals("", mpv.props["af"])
        e.setNormalizeVolume(true)
        assertEquals(NORMALIZE, mpv.props["af"])
    }

    // why: the settings reach the engine as the app starts, and touching a property would start libmpv there
    @Test fun aFilterChosenWithNothingLoadedWaitsForTheLoad() {
        val e = engine()
        e.setSkipSilence(true)
        e.setNormalizeVolume(true)
        assertNull(mpv.props["af"])
        e.load(file())
        e.stop()
        mpv.props.remove("af")
        e.setNormalizeVolume(false)
        assertNull(mpv.props["af"])
    }

    @Test fun stoppingUnloads() {
        val e = engine()
        e.load(file())
        e.stop()
        assertEquals(EngineState(), e.state.value)
        e.poll()
        assertEquals(EngineState(), e.state.value)
    }

    @Test fun itFollowsMpvUntilItsRelease() = runTest {
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val e = RoutedMpvEngine(scope, mpv, FakeMpvRoute(), pollOn = StandardTestDispatcher(testScheduler), time = time)
        val got = mutableListOf<EngineEvent>()
        e.load(file())
        mpv.playing(1.0)
        advanceTimeBy(300)
        assertEquals(1_000, e.state.value.positionMillis)
        e.release()
        assertTrue(mpv.closed)
        advanceTimeBy(1_000)
        assertEquals(emptyList(), got)
        scope.cancel()
    }

    @Test fun aCachedTimeIsWrittenFromTheCache() {
        val e = playing(file())
        mpv.props["demuxer-cache-state"] = """{"seekable-ranges":[{"start":0.0,"end":30.0},{"start":100.0,"end":120.0}]}"""

        assertTrue(e.dumpCache(110_000, "/tmp/a clip.mkv"))
        assertEquals("dump-cache 110.0 110.1 \"/tmp/a clip.mkv\"", mpv.commands.last())
        assertFalse(e.dumpCache(60_000, "/tmp/clip.mkv"))
        assertEquals(1, mpv.commands.count { it.startsWith("dump-cache") })
    }

    @Test fun nothingIsWrittenWithoutThePictureOfTheLoadedFile() {
        val e = playing(file().copy(audioOnly = true))
        assertFalse(e.dumpCache(0, "/tmp/clip.mkv"))

        // why: right after a load mpv still holds the previous file
        e.load(file())
        mpv.props["path"] = "http://h:443/previous.mp4"
        assertFalse(e.dumpCache(0, "/tmp/clip.mkv"))

        e.release()
        assertFalse(e.dumpCache(0, "/tmp/clip.mkv"))
        assertTrue(mpv.commands.none { it.startsWith("dump-cache") })
    }

    @Test fun aLiveTimeIsWrittenAsTheTimeInsideTheOpenedPart() {
        val e = openLive()
        val at = e.state.value.positionMillis

        assertTrue(e.dumpCache(at, "/tmp/clip.mkv"))
        assertEquals("dump-cache 1.0 1.1 \"/tmp/clip.mkv\"", mpv.commands.last())
    }

    private fun playing(source: MediaSource) = engine().also {
        it.load(source)
        mpv.playing(1.0)
        it.poll()
    }
}
