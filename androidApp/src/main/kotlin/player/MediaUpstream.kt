package io.gitlab.marcosfariasdev.tyba.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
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
