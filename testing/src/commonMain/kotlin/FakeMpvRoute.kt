package io.gitlab.marcosfariasdev.tyba.sharedlogic.player.mpv

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MediaSource

/** A route over one [proxy], whose playlists are [pages]. */
public class FakeMpvRoute(public var proxy: String? = "http://tyba:one@127.0.0.1:1", private val pages: suspend (String) -> String? = { null }) : MpvRoute {
    override fun refusal(source: MediaSource): String? = routedRefusal(source)

    override fun proxy(source: MediaSource): String? = proxy

    override suspend fun playlist(url: String, source: MediaSource): String? = pages(url)
}
