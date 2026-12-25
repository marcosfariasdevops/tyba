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
}
