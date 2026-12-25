package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private fun playback(device: String, playing: Boolean, at: Long = 1_000) = RemotePlayback(device, device, WireItem("yt", "v-$device", ContentType.VIDEO, "V", "u"), 1_000, playing, at)

class HandoffCandidatesTest {
    @Test fun aStoredPlaybackCountsAsPaused() = runTest {
        handoffCandidates(MutableStateFlow(emptyMap()), MutableStateFlow(playback("tablet", playing = true)), MutableStateFlow(true)).test {
            assertEquals(listOf(playback("tablet", playing = false)), awaitItem())
        }
    }

    @Test fun aLiveEntryOfTheSameDeviceReplacesItsStoredOne() = runTest {
        val live = playback("tablet", playing = true, at = 2_000)
        handoffCandidates(MutableStateFlow(mapOf("tablet" to live)), MutableStateFlow(playback("tablet", playing = true)), MutableStateFlow(true)).test {
            assertEquals(listOf(live), awaitItem())
        }
        handoffCandidates(MutableStateFlow(mapOf("tablet" to live)), MutableStateFlow(playback("phone", playing = true)), MutableStateFlow(true)).test {
            assertEquals(listOf(live, playback("phone", playing = false)), awaitItem())
        }
    }

    // why: taking it up would fetch and share a torrent nobody picked on this device (ADR 0028)
    @Test fun aTorrentIsNotTakenUp() = runTest {
        val torrent = playback("tablet", playing = true).let { it.copy(item = it.item.copy(source = TORRENT_SOURCE)) }
        handoffCandidates(MutableStateFlow(mapOf("tablet" to torrent)), MutableStateFlow(torrent.copy(deviceId = "phone")), MutableStateFlow(true)).test {
            assertEquals(emptyList(), awaitItem())
        }
    }

    @Test fun handoffOffGivesNothing() = runTest {
        val on = MutableStateFlow(false)
        handoffCandidates(MutableStateFlow(emptyMap()), MutableStateFlow(playback("tablet", playing = false)), on).test {
            assertEquals(emptyList(), awaitItem())
            on.value = true
            assertEquals(listOf(playback("tablet", playing = false)), awaitItem())
        }
    }
}
