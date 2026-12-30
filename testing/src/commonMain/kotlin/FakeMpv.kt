package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

/** A libmpv stand-in: properties in a map that outlive a load as the real ones do, and every load with the properties it opened with. */
public class FakeMpv : MpvPort {
    public class Load(public val path: String, private val props: Map<String, String>) {
        public operator fun get(name: String): String? = props[name]
    }

    public val props: MutableMap<String, String> = mutableMapOf("mute" to "no", "volume" to "100", "pause" to "no", "speed" to "1")
    public val commands: MutableList<String> = mutableListOf()
    public val loads: MutableList<Load> = mutableListOf()

    /** False makes mpv stay idle, as after a file it cannot open. */
    public var opens: Boolean = true
    public var closed: Boolean = false

    override fun get(name: String): String? {
        check(!closed) { "read of $name after close" }
        return props[name]
    }

    override fun set(name: String, value: String) {
        check(!closed) { "write of $name after close" }
        // why: mpv 0.42 answers an error to this and keeps the old value
        if (name == "start" && value.isEmpty()) return
        props[name] = value
    }

    override fun command(line: String) {
        commands += line
        if (line.startsWith(RELOAD_SUBTITLE)) props["sid"] = line.removePrefix(RELOAD_SUBTITLE)
        // why: mpv refuses this while it has no file, and the new track comes after the ones it has
        if (!line.startsWith(ADD_SUBTITLE) || props["path"] == null) return
        val at = props["track-list/count"]?.toInt() ?: 0
        track(at, "${at + 1}", "sub", "external-filename" to line.removePrefix(ADD_SUBTITLE).substringBeforeLast(' ').removeSurrounding("\""))
    }

    override fun load(path: String) {
        loads += Load(path, props.toMap())
        listOf("path", "time-pos", "video-params/w", "eof-reached").forEach(props::remove)
        // why: a new file starts without the tracks added to the last one, and mpv picks anew among the ones it has then
        props.keys.removeAll { it.startsWith("track-list/") || it == "aid" || (it == "sid" && props[it] != "no") }
        props["core-idle"] = "yes"
        props["idle-active"] = if (opens) "no" else "yes"
        if (!opens) return
        props["path"] = path
        props["playlist/0/id"] = "${loads.size}"
    }

    override fun stop() {
        props.remove("path")
    }

    override fun close() {
        closed = true
    }

    /** Advances frames at [seconds], with a picture and the demuxer cache reaching [cachedUpTo]. */
    public fun playing(seconds: Double, height: Int = 1080, cachedUpTo: Double = seconds) {
        props["time-pos"] = "$seconds"
        props["core-idle"] = "no"
        props["video-params/w"] = "1920"
        props["demuxer-cache-state"] = """{"seekable-ranges":[{"start":0.0,"end":$cachedUpTo}]}"""
        track(0, "9", "video", "demux-h" to "$height")
        props["track-list/count"] = "1"
    }

    public fun track(at: Int, id: String, type: String, vararg more: Pair<String, String>) {
        (more.toList() + listOf("id" to id, "type" to type)).forEach { (name, value) -> props["track-list/$at/$name"] = value }
        props["track-list/count"] = "${at + 1}"
    }
}

private const val ADD_SUBTITLE = "async sub-add "

// why: mpv shows the track that it reads again, whichever is in use
private const val RELOAD_SUBTITLE = "async sub-reload "
