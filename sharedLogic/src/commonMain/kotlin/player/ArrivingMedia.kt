package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import kotlinx.coroutines.flow.StateFlow
import okio.IOException

/** What a file that is still arriving waits for before anyone can send it. */
public enum class ArrivalHold {
    /** The connection is mobile data or metered. */
    WIFI,

    /** Neither a proxy nor the tunnel is on. */
    ROUTE,

    /** The tunnel is on but not up. */
    TUNNEL,
}

/** How a file arrives: the [people] who send it (null when it does not come from people), at [speed] bytes per second, what [hold]s it up, and the [failure] that ended it. */
public data class Arrival(val people: Int? = 0, val speed: Long = 0, val hold: ArrivalHold? = null, val failure: IOException? = null)

/** What an item plays while its file is still arriving, from [server]. Closing it lets go of the file, whose temporary data goes. */
public interface ArrivingMedia : AutoCloseable {
    public val server: FileServer
    public val arrival: StateFlow<Arrival>

    /** The subtitles that come with the file, once they are on this device; those that take too long, or fail, are left out. */
    public suspend fun subtitles(): List<Subtitle>

    /** Whether the player is out of data and meant to play. Only then does a wait for the file end in a failure: it also reads ahead while it plays or is paused. */
    public fun starving(now: Boolean)

    override fun close()
}

/** Whether the player shows that it waits for [np]: it loads or buffers, or its file still arrives and the engine, which says nothing until then, has not opened it. */
public fun waitsForMedia(np: NowPlaying, es: EngineState): Boolean = np.loading || es.buffering || (np.arriving != null && !es.started && !es.prepared)
