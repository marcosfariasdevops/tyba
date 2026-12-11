package io.gitlab.marcosfariasdev.tyba.desktop.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoScaleMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals

private class RecordingMpvPort : MpvPort {
    val props = mutableMapOf("mute" to "no", "volume" to "100", "pause" to "yes", "speed" to "1")
    override fun get(name: String): String? = props[name]
    override fun set(name: String, value: String) {
        props[name] = value
    }
    override fun command(c: String) {}
    override fun load(path: String) {
        props["path"] = path
    }
    override fun stop() {
        props.remove("path")
    }
    override fun close() {}
}

class MpvVideoControlsTest {
    private fun engineOn(port: RecordingMpvPort) = MpvEngine(CoroutineScope(UnconfinedTestDispatcher()), port, autoPoll = false)

    @Test
    fun videoScaleModesSetKeepaspectAndPanscan() {
        val port = RecordingMpvPort()
        val engine = engineOn(port)

        engine.setVideoScaleMode(VideoScaleMode.CROP)
        assertEquals("yes", port.props["keepaspect"])
        assertEquals("1.0", port.props["panscan"])
        assertEquals(VideoScaleMode.CROP, engine.state.value.videoScaleMode)

        engine.setVideoScaleMode(VideoScaleMode.STRETCH)
        assertEquals("no", port.props["keepaspect"])
        assertEquals("0.0", port.props["panscan"])
        assertEquals(VideoScaleMode.STRETCH, engine.state.value.videoScaleMode)

        engine.setVideoScaleMode(VideoScaleMode.FIT)
        assertEquals("yes", port.props["keepaspect"])
        assertEquals("0.0", port.props["panscan"])
    }

    @Test
    fun volumeBoostMultipliesVolumeUpTo200Percent() {
        val port = RecordingMpvPort()
        val engine = engineOn(port)

        engine.setVolume(0.8f)
        engine.setVolumeBoost(1.5f)
        assertEquals("120.0", port.props["volume"])
        assertEquals(1.5f, engine.state.value.volumeBoost)
        assertEquals(0.8f, engine.state.value.volume, 0.001f)

        engine.setVolume(1f)
        engine.setVolumeBoost(2f)
        assertEquals("200.0", port.props["volume"])
        assertEquals(2f, engine.state.value.volumeBoost)
    }

    @Test
    fun subtitleDelayAndAppearanceApplyToMpvProperties() {
        val port = RecordingMpvPort()
        val engine = engineOn(port)

        engine.setSubtitleDelay(-1_500L)
        assertEquals("-1.5", port.props["sub-delay"])
        assertEquals(-1_500L, engine.state.value.subtitleDelayMillis)

        engine.setSubtitleDelay(50_000L)
        assertEquals("10.0", port.props["sub-delay"])
        assertEquals(10_000L, engine.state.value.subtitleDelayMillis)

        engine.setSubtitleAppearance(SubtitleAppearance(scale = 1.5f, backgroundAlpha = 1f))
        assertEquals("1.5", port.props["sub-scale"])
        assertEquals("#FF000000", port.props["sub-back-color"])
    }
}
