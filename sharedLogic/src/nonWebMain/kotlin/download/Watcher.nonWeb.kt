package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** The 30 s archive rule (grill §4): accumulated playing time of the current item, once per item, at the height being played. */
public fun DownloadManager.watchPlayback(controller: PlayerController, scope: CoroutineScope, clock: () -> Long) {
    val trigger = ArchiveTrigger()
    var current: PlayItem? = null
    scope.launch {
        combine(controller.nowPlaying, controller.engine.state, ::Pair).collect { (np, s) ->
            if (np?.item != current) {
                current = np?.item
                trigger.reset()
            }
            if (np == null || np.loading || np.error != null || np.live || np.offline || np.passes(s.durationMillis)) return@collect
            // with "Auto", stats.height is the height being played; audio-only mode archives audio only
            if (trigger.onState(s.playing && !s.buffering, clock())) {
                launch { archiveWatched(np.item, s.stats.height ?: (np.quality as? Quality.Max)?.height, np.audioOnly) }
            }
        }
    }
}
