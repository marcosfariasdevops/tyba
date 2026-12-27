package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import kotlin.time.Duration

/** A preview player that answers a load with the events of [onLoad], then with nothing; [seen] lists what it was asked, in order. */
public class FakePreviewMpv(private val shot: RawPicture?) : PreviewMpv {
    public val seen: MutableList<String> = mutableListOf()

    /** False is a libmpv that does not start. */
    public var starts: Boolean = true
    public var onLoad: List<PreviewEvent> = listOf(PreviewEvent.OTHER, PreviewEvent.PICTURE)

    /** What waits to be read, as the events of an earlier clip do. */
    public val events: ArrayDeque<PreviewEvent> = ArrayDeque()

    /** Runs whenever there was no event to give, with how long it was asked to wait for one. */
    public var onWait: (Duration) -> Unit = {}

    override fun start(): Boolean = starts.also { seen += "start" }

    override fun load(path: String) {
        seen += "load $path"
        events += onLoad
    }

    override fun next(wait: Duration): PreviewEvent = events.removeFirstOrNull() ?: PreviewEvent.NONE.also { onWait(wait) }

    override fun picture(): RawPicture? = shot.also { seen += "picture" }

    override fun stop() {
        seen += "stop"
    }
}
