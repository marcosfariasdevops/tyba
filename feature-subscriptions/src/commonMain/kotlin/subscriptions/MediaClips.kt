package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPiece
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi

/** One picture or video that the viewer stops at: [piece] of [post], the [position]th of the [count] that the viewer shows of it; [masked] hides its text. */
internal class MediaStop(val post: MediaPost, val piece: MediaPiece, val position: Int, val count: Int, source: String, val blurred: Boolean, val masked: Boolean) {
    val key: String = "${post.id}/${piece.id}"

    /** What plays here; null for a picture, and for a video that is blurred. */
    val video: PlayItem? = piece.item?.toPlayItem(source)?.takeIf { !blurred }
}

/** Plays the videos of the viewer in place (docs/player.md), one at a time: each starts when the viewer stops at it and ends when it goes on. */
@Stable
internal class MediaClips(private val player: PlayerUi) {
    private val controller = player.controller

    /** The video here that was handed to the player, and so is no clip any more. */
    private var kept by mutableStateOf<PlayItem?>(null)

    fun stopAt(stop: MediaStop?) {
        val video = stop?.video
        val now = controller.nowPlaying.value
        if (video != null && plays(now, video)) return
        val own = now?.clip == true || kept?.let { plays(now, it) } == true
        kept = null
        when {
            // why: what was on before the viewer goes on until the person asks for this video
            !own && goesOn(now) -> Unit

            video != null && controller.playsClips -> controller.clip(video)

            now?.clip == true -> controller.closeClip()

            own -> controller.setPlaying(false)
        }
    }

    /** Whether [now] plays, or will once it has loaded enough. */
    private fun goesOn(now: NowPlaying?): Boolean {
        val s = controller.engine.state.value
        return now != null && now.error == null && (now.loading || (!s.ended && (s.playWhenReady ?: s.playing)))
    }

    /** Plays or pauses [video], in place of anything else that plays. */
    fun toggle(video: PlayItem) = when {
        plays(controller.nowPlaying.value, video) -> controller.togglePlay()
        controller.playsClips -> controller.clip(video)
        else -> player.open(video)
    }

    /** Hands [video] to the player, at the place it has reached; the viewer stays beneath. */
    fun toPlayer(video: PlayItem) {
        if (!plays(controller.nowPlaying.value, video)) return player.open(video)
        kept = video
        player.expand()
    }

    fun plays(now: NowPlaying?, video: PlayItem): Boolean = now?.item?.source == video.source && now.item.itemId == video.itemId
}
