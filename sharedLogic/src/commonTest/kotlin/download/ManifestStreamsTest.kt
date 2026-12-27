package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import kotlin.test.Test
import kotlin.test.assertEquals

class ManifestStreamsTest {
    private val streams = listOf(
        ManifestStream(0, "video", 1080, null),
        ManifestStream(1, "video", 720, null),
        ManifestStream(2, "audio", null, 128_000),
        ManifestStream(3, "audio", null, null),
        ManifestStream(4, "subtitle", null, null),
    )

    @Test fun theBestVideoUnderTheCapGoesWithTheBestAudio() {
        assertEquals(listOf(1, 2), pickManifestStreams(streams, 720, false))
        assertEquals(listOf(1, 2), pickManifestStreams(streams, 480, false))
        assertEquals(listOf(0, 2), pickManifestStreams(streams, null, false))
    }

    @Test fun oneOfTheTwoIsEnough() {
        assertEquals(listOf(2), pickManifestStreams(streams, null, true))
        assertEquals(listOf(0), pickManifestStreams(streams.filter { it.type == "video" }, null, false))
    }

    private fun video(index: Int, height: Int, vararg programs: Int) = ManifestStream(index, "video", height, null, programs.toSet())

    private fun audio(index: Int, bitrate: Long?, vararg programs: Int) = ManifestStream(index, "audio", null, bitrate, programs.toSet())

    // why: audio muxed into another variant is read from that variant's segments, all of which would be fetched for it
    @Test fun theAudioComesFromTheChosenVideosProgram() {
        val muxed = listOf(video(0, 360, 0), audio(1, null, 0), video(2, 480, 1), audio(3, null, 1), video(4, 720, 2), audio(5, null, 2))
        assertEquals(listOf(4, 5), pickManifestStreams(muxed, null, false))
        assertEquals(listOf(2, 3), pickManifestStreams(muxed, 480, false))
        val known = muxed.map { if (it.type == "audio") it.copy(bitrate = it.index * 1000L) else it }
        assertEquals(listOf(0, 1), pickManifestStreams(known, 360, false))
        assertEquals(listOf(5), pickManifestStreams(known, 360, true))
    }

    @Test fun aRenditionThatServesSeveralVariantsIsPickedAsBefore() {
        val shared = listOf(audio(0, 72_000, 0, 1), audio(1, 125_000, 0, 1), video(2, 360, 0), video(3, 720, 1))
        assertEquals(listOf(2, 1), pickManifestStreams(shared, 360, false))
        // why: each variant listed once for each group, so the first one at the height is in the program of one group alone
        val twice = listOf(audio(0, 72_000, 0, 2), audio(1, 125_000, 1, 3), video(2, 360, 0), video(3, 360, 1), video(4, 720, 2), video(5, 720, 3))
        assertEquals(listOf(5, 1), pickManifestStreams(twice, null, false))
        // why: one more language beside the audio muxed into each variant
        val dubbed = listOf(audio(0, 125_000, 0, 1), video(1, 360, 0), audio(2, null, 0), video(3, 720, 1), audio(4, null, 1))
        assertEquals(listOf(1, 0), pickManifestStreams(dubbed, 360, false))
    }

    // why: a commentary or another language that every variant names must not win over the main audio muxed into the chosen one
    @Test fun aRenditionThatIsNotTheBestOfAllGivesWayToTheChosenVariantsOwnAudio() {
        val streams = listOf(audio(0, 96_000, 0, 1), video(1, 360, 0), audio(2, 64_000, 0), video(3, 720, 1), audio(4, 128_000, 1))
        assertEquals(listOf(1, 2), pickManifestStreams(streams, 360, false))
        assertEquals(listOf(3, 4), pickManifestStreams(streams, 720, false))
        // why: with none of its own, the program's rendition
        assertEquals(listOf(1, 0), pickManifestStreams(streams.filter { it.index != 2 }, 360, false))
    }

    @Test fun amongVideosOfOneHeightTheOneWithTheBestAudioIsTaken() {
        val streams = listOf(video(0, 360, 0), audio(1, 64_000, 0), video(2, 360, 1), audio(3, 128_000, 1))
        assertEquals(listOf(2, 3), pickManifestStreams(streams, null, false))
        assertEquals(listOf(2, 3), pickManifestStreams(streams, 240, false))
        val unknown = streams.map { it.copy(bitrate = null) }
        assertEquals(listOf(0, 1), pickManifestStreams(unknown, null, false))
    }

    @Test fun aVideoWithoutAudioInItsProgramTakesTheBestOfAll() {
        val streams = listOf(video(0, 360, 0), audio(1, 64_000, 0), video(2, 720, 1))
        assertEquals(listOf(2, 1), pickManifestStreams(streams, null, false))
    }
}
