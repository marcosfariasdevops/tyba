package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineContract
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher

/** A libmpv stand-in: properties in a map; mute and volume persist across loads like the real one. */
private class TestMpv : MpvPort {
    val props = mutableMapOf("mute" to "no", "volume" to "100", "pause" to "yes", "speed" to "1")
    override fun get(name: String) = props[name]
    override fun set(name: String, value: String) {
        props[name] = value
    }
    override fun command(c: String) {
        // why: mpv shows the track that it reads again, whichever is in use
        if (c.startsWith("async sub-reload ")) props["sid"] = c.removePrefix("async sub-reload ")
        // why: mpv refuses this while it has no file, and the new track comes after the ones it has
        if (!c.startsWith("async sub-add ") || props["path"] == null) return
        val at = props["track-list/count"]?.toInt() ?: 0
        track(at, "sub")
        props["track-list/$at/external-filename"] = c.removePrefix("async sub-add ").substringBeforeLast(' ').removeSurrounding("\"")
    }
    fun track(at: Int, type: String) {
        props["track-list/$at/id"] = "${at + 1}"
        props["track-list/$at/type"] = type
        props["track-list/count"] = "${at + 1}"
    }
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

    private fun engineOn() = MpvEngine(CoroutineScope(UnconfinedTestDispatcher()), mpv, autoPoll = false)
    override suspend fun startPlayback(e: PlayerEngine) {
        mpv.props["time-pos"] = "1.0"
        mpv.props["core-idle"] = "no"
        mpv.props["pause"] = "no"
        mpv.props["video-params/w"] = "1920"
        mpv.track(0, "audio")
        (e as MpvEngine).poll()
    }

    // why: one poll hands mpv the captions and the next one reads the track
    override suspend fun publish(e: PlayerEngine) = repeat(2) { (e as MpvEngine).poll() }
    override suspend fun reachEnd(e: PlayerEngine) {
        mpv.props["eof-reached"] = "yes"
        (e as MpvEngine).poll()
    }
}
