package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WaitsForMediaTest {
    private val arriving = object : ArrivingMedia {
        override val server: FileServer get() = error("not used")
        override val arrival: StateFlow<Arrival> = MutableStateFlow(Arrival())
        override suspend fun subtitles(): List<Subtitle> = emptyList()
        override fun starving(now: Boolean) = Unit
        override fun close() = Unit
    }

    private fun np(loading: Boolean = false, arriving: ArrivingMedia? = null) = NowPlaying(PlayItem("s", "1", ContentType.VIDEO, "T", "https://x/1"), loading = loading, arriving = arriving)

    @Test fun anItemThatLoadsOrBuffersWaits() {
        assertTrue(waitsForMedia(np(loading = true), EngineState()))
        assertTrue(waitsForMedia(np(), EngineState(buffering = true, started = true)))
        assertFalse(waitsForMedia(np(), EngineState()))
    }

    @Test fun aFileStillArrivingWaitsUntilTheEngineHasIt() {
        assertTrue(waitsForMedia(np(arriving = arriving), EngineState()))
        assertFalse(waitsForMedia(np(arriving = arriving), EngineState(prepared = true)))
        assertFalse(waitsForMedia(np(arriving = arriving), EngineState(started = true)))
    }
}
