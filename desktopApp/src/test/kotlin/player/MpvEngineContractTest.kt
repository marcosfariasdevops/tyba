package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineContract
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** A libmpv stand-in: properties in a map; mute and volume persist across loads like the real one. */
private class TestMpv : MpvPort {
    val props = mutableMapOf("mute" to "no", "volume" to "100", "pause" to "yes", "speed" to "1")
    override fun get(name: String) = props[name]
    override fun set(name: String, value: String) {
        props[name] = value
    }
    override fun command(c: String) {}
    override fun load(path: String) {
        props["path"] = path
        props.remove("time-pos")
        props.remove("video-params/w")
        props["core-idle"] = "yes"
        props["eof-reached"] = "no"
    }
    override fun stop() {
        props.remove("path")
    }
    override fun close() {}
}

class MpvEngineContractTest : EngineContract() {
    private val mpv = TestMpv()
    override fun engine(): PlayerEngine = engineOn()

    private fun engineOn(dispatcher: CoroutineDispatcher = Dispatchers.Unconfined) = MpvEngine(CoroutineScope(dispatcher), mpv, autoPoll = false)
    override suspend fun startPlayback(e: PlayerEngine) {
        mpv.props["time-pos"] = "1.0"
        mpv.props["core-idle"] = "no"
        mpv.props["pause"] = "no"
        mpv.props["video-params/w"] = "1920"
        (e as MpvEngine).poll()
    }
    override suspend fun reachEnd(e: PlayerEngine) {
        mpv.props["eof-reached"] = "yes"
        (e as MpvEngine).poll()
    }
}
