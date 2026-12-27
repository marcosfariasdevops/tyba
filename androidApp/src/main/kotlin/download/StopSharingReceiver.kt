package io.gitlab.marcosfariasdev.tyba.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentDownloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/** The "Stop sharing" of the downloads notification: what was downloaded stays, and it is sent to nobody else (docs/torrents.md). */
class StopSharingReceiver :
    BroadcastReceiver(),
    KoinComponent {
    override fun onReceive(context: Context, intent: Intent) {
        get<CoroutineScope>(BackgroundScope).launch { get<TorrentDownloads>().stopSharing() }
    }
}
