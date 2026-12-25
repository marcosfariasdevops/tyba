package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

/** A preview player that answers a load with the events of [onLoad], then with nothing; [seen] lists what it was asked, in order. */
public class FakePreviewMpv(private val shot: RawPicture?) : PreviewMpv {
    public val seen: MutableList<String> = mutableListOf()

    /** False is a libmpv that does not start. */
    public var starts: Boolean = true
    public var onLoad: List<PreviewEvent> = listOf(PreviewEvent.OTHER, PreviewEvent.PICTURE)

    /** What waits to be read, as the events of an earlier clip do. */
    public val events: ArrayDeque<PreviewEvent> = ArrayDeque()

    /** Runs whenever there was no event to give. */
    public var onWait: () -> Unit = {}

    override fun start(): Boolean = starts.also { seen += "start" }

    override fun load(path: String) {
        seen += "load $path"
        events += onLoad
    }

    override fun next(): PreviewEvent = events.removeFirstOrNull() ?: PreviewEvent.NONE.also { onWait() }

    override fun picture(): RawPicture? = shot.also { seen += "picture" }

    override fun stop() {
        seen += "stop"
    }
}
