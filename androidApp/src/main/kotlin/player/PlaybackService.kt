package io.gitlab.marcosfariasdev.tyba.player

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.koin.android.ext.android.get

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        session = MediaSession.Builder(this, get<AndroidPlayerPlatform>().media3.sessionPlayer).build()
    }

    // why: any app could bind and read or drive playback; Media3 marks the system's own controllers as trusted
    @OptIn(UnstableApi::class)
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session.takeIf { controllerInfo.isTrusted || controllerInfo.packageName == packageName }

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.release() // not the player: the engine is process-wide
        session = null
        super.onDestroy()
    }
}
