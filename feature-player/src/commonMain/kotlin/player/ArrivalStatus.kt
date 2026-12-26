package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_arrival_looking
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_arrival_people
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_arrival_people_speed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_arrival_starting
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_arrival_waiting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Arrival
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ArrivalHold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_wait_route
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_wait_tunnel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_wait_wifi
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A speed in the unit people read it in: "640 KB/s", "3.1 MB/s". */
internal fun speedText(bytesPerSecond: Long): String = if (bytesPerSecond >= 1_000_000) localized("%.1f MB/s", bytesPerSecond / 1e6) else localized("%.0f KB/s", bytesPerSecond / 1e3)

/** Why the player waits for a file that is still arriving, on the ground of what floats over the picture: whom it waits for, and how fast it comes; [started] once it has played. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ArrivalStatus(arrival: Arrival, started: Boolean, modifier: Modifier = Modifier) {
    val people = arrival.people
    val title = when (arrival.hold) {
        ArrivalHold.WIFI -> CoreRes.string.torrents_wait_wifi
        ArrivalHold.ROUTE -> CoreRes.string.torrents_wait_route
        ArrivalHold.TUNNEL -> CoreRes.string.torrents_wait_tunnel
        null if people == 0 -> PlayerRes.string.player_arrival_looking
        null -> if (started) PlayerRes.string.player_arrival_waiting else PlayerRes.string.player_arrival_starting
    }
    Surface(modifier.testTag("player-arrival"), MaterialTheme.shapes.large, hudGround(), MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.padding(Spacing.md), Arrangement.spacedBy(Spacing.sm), Alignment.CenterHorizontally) {
            ContainedLoadingIndicator(Modifier.testTag("player-spinner"))
            // why: only what it waits for is read out; the speed changes every second
            Text(stringResource(title), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            val count = people?.takeIf { it > 0 }?.let { pluralStringResource(PlayerRes.plurals.player_arrival_people, it, it) }
            val speed = arrival.speed.takeIf { it > 0 }?.let(::speedText)
            val coming = if (count != null && speed != null) stringResource(PlayerRes.string.player_arrival_people_speed, count, speed) else count ?: speed
            if (coming != null && arrival.hold == null && people != 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    if (count != null) Icon(Icons.Outlined.People, null, Modifier.size(20.dp))
                    Text(coming, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
