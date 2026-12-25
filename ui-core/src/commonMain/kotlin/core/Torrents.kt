package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentAccess
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_needs_route
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_needs_wifi
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_route_down
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_through_doh
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_through_proxy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_through_tunnel
import org.jetbrains.compose.resources.StringResource

/** What the network does to torrents, in words; null when it leaves them alone. */
val TorrentAccess.note: StringResource? get() = when (this) {
    TorrentAccess.THROUGH_TUNNEL -> CoreRes.string.torrents_through_tunnel
    TorrentAccess.THROUGH_PROXY -> CoreRes.string.torrents_through_proxy
    TorrentAccess.THROUGH_RESOLVER -> CoreRes.string.torrents_through_doh
    TorrentAccess.NEEDS_WIFI -> CoreRes.string.torrents_needs_wifi
    TorrentAccess.NEEDS_ROUTE -> CoreRes.string.torrents_needs_route
    TorrentAccess.ROUTE_DOWN -> CoreRes.string.torrents_route_down
    TorrentAccess.OPEN -> null
}

/** The magnet that stands for torrents; Material has none. */
val MagnetIcon: ImageVector = ImageVector.Builder("Magnet", 24.dp, 24.dp, 24f, 24f).apply {
    // A horseshoe 2 dp thick with a line across each arm
    path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f) {
        moveTo(5f, 4f)
        verticalLineToRelative(8f)
        arcToRelative(7f, 7f, 0f, isMoreThanHalf = false, isPositiveArc = false, 14f, 0f)
        verticalLineTo(4f)
        horizontalLineToRelative(-4f)
        verticalLineToRelative(8f)
        arcToRelative(3f, 3f, 0f, isMoreThanHalf = false, isPositiveArc = true, -6f, 0f)
        verticalLineTo(4f)
        close()
        moveTo(5f, 8f)
        horizontalLineToRelative(4f)
        moveTo(15f, 8f)
        horizontalLineToRelative(4f)
    }
}.build()
