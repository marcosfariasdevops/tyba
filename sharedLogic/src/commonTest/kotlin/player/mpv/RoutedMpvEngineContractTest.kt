package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineContract
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

class RoutedMpvEngineContractTest : EngineContract() {
    private val mpv = FakeMpv()
    override fun engine(): PlayerEngine = RoutedMpvEngine(CoroutineScope(UnconfinedTestDispatcher()), mpv, FakeMpvRoute(), pollOn = null)

    override suspend fun startPlayback(e: PlayerEngine) {
        mpv.playing(1.0)
        (e as RoutedMpvEngine).poll()
    }

    // why: one poll hands mpv the captions and the next one reads the track
    override suspend fun publish(e: PlayerEngine) = repeat(2) { (e as RoutedMpvEngine).poll() }

    override suspend fun reachEnd(e: PlayerEngine) {
        mpv.props["eof-reached"] = "yes"
        (e as RoutedMpvEngine).poll()
    }
}
