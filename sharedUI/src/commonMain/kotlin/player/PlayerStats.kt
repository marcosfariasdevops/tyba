package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.relativeTime
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_stat_category
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_stat_likes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_stat_published
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_stat_views
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.categoryIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.compactCount
import org.jetbrains.compose.resources.stringResource

private class Stat(val icon: ImageVector, val value: String, val label: String)

/** [PlayerStatsRow] for [n], with the same like count as the actions bar. */
@Composable
internal fun PlayerStats(n: NowPlaying, modifier: Modifier = Modifier) = PlayerStatsRow(n.detail, playerLikes(n, playerVotes()), modifier)

/** A bordered row under the player title: category, views, chapters, likes and publish date, one cell for each the item has. The cells share the width evenly, and scroll sideways only when they would be narrower than [MIN_CELL]. */
@Composable
internal fun PlayerStatsRow(detail: Detail?, likes: Long?, modifier: Modifier = Modifier) {
    val d = detail ?: return
    val stats = listOfNotNull(
        d.category?.let { Stat(categoryIcon(it), categoryLabelOrSourceName(it), stringResource(Res.string.player_stat_category)) },
        d.views?.let { Stat(Icons.Outlined.Visibility, compactCount(it), stringResource(Res.string.player_stat_views)) },
        d.chapters.takeIf { it.isNotEmpty() }?.let { Stat(Icons.Outlined.VideoLibrary, it.size.toString(), stringResource(Res.string.player_chapters)) },
        likes?.let { Stat(Icons.Outlined.ThumbUp, compactCount(it), stringResource(Res.string.player_stat_likes)) },
        d.item.publishedAtMillis?.let { Stat(Icons.Outlined.CalendarToday, relativeTime(it), stringResource(Res.string.player_stat_published)) },
    )
    if (stats.isEmpty()) return
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), color = MaterialTheme.colorScheme.surface) {
        BoxWithConstraints {
            val fits = MIN_CELL * stats.size <= maxWidth
            Row(Modifier.then(if (fits) Modifier else Modifier.horizontalScroll(rememberScrollState())).height(IntrinsicSize.Min).padding(vertical = Spacing.sm)) {
                stats.forEachIndexed { i, s ->
                    if (i > 0) VerticalDivider(Modifier.padding(vertical = 2.dp))
                    Column(
                        (if (fits) Modifier.weight(1f) else Modifier.widthIn(min = MIN_CELL, max = 160.dp)).padding(horizontal = Spacing.sm),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(s.icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(s.value, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

private val MIN_CELL = 88.dp
