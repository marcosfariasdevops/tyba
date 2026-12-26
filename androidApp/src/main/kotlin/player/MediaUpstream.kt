package io.gitlab.marcosfariasdev.tyba.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.util.SntpClient
import java.io.IOException

// why: DefaultDataSource opens these with sockets of its own, past the proxy, the DNS-over-HTTPS and the tunnel of the app (#1663)
private val OWN_SOCKETS = setOf("udp", "rtmp")

/** Media3's sources for files and inline data, and [http] for the web; a playlist that names another kind of network address is refused. */
@OptIn(UnstableApi::class)
internal fun mediaUpstream(context: Context, http: DataSource.Factory): DataSource.Factory = ResolvingDataSource.Factory(DefaultDataSource.Factory(context, http)) { spec ->
    val scheme = spec.uri.scheme?.lowercase()
    if (scheme in OWN_SOCKETS) throw IOException("$scheme does not go through the app's network")
    spec
}

/**
 * Makes live DASH streams run on the device's clock when their manifest names no clock or an NTP server; call it before the first load.
 *
 * Media3 then asks its one time server (time.android.com, never the manifest's) with a UDP socket of its own, past the proxy, the
 * DNS-over-HTTPS and the tunnel of the app (#1669). Here the question stays on the device, where nothing answers, and Media3 goes on with
 * the device's clock.
 */
// why: a manifest parser that supplies a clock does not fit: DefaultMediaSourceFactory takes none, and without that factory a subtitle file
// loads before playback starts even when it is not chosen
@OptIn(UnstableApi::class)
internal fun askNoTimeServer() {
    SntpClient.setNtpHost("127.0.0.1")
    // why: the wait for an answer that never comes delays the start of the stream
    SntpClient.setTimeoutMs(1)
}
