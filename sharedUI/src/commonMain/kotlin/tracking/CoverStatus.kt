package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CardIndicator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_finished
import org.jetbrains.compose.resources.stringResource

/** The list a cover names for this work [progress] far: the one it is in, but Finished once the one entry of a work still in progress is done. */
internal fun TrackedWork.coverStatus(progress: WorkProgress): TrackStatus = if (status == TrackStatus.CURRENT && progress == WorkProgress.Finished) TrackStatus.COMPLETED else status

/** This progress on a card that counts [unread] entries: counts that lag behind those entries neither finish the work nor fill its bar. */
internal fun WorkProgress.unlessUnread(unread: Int): WorkProgress = if (unread > 0 && fraction == 1f) WorkProgress.None else this

/** How much of a cover's bar is filled, all of it on a finished work; null draws none. */
internal fun coverFraction(status: TrackStatus, progress: WorkProgress): Float? = if (status == TrackStatus.COMPLETED) 1f else progress.fraction?.takeIf { it > 0f }

/** The words of [status] on a cover of [type]. */
@Composable
internal fun coverStatusLabel(status: TrackStatus, type: ContentType): String = when (status) {
    TrackStatus.COMPLETED -> stringResource(Res.string.tracking_card_finished)
    TrackStatus.CURRENT, TrackStatus.REPEATING -> trackStatusLabel(status, type)
    TrackStatus.PLANNED, TrackStatus.PAUSED, TrackStatus.DROPPED -> trackStatusLabel(status, null)
}

/** Over the foot of a saved work's cover (docs/ui.md): a tag naming its list, and its progress bar. */
@Composable
internal fun BoxScope.CoverStatus(work: TrackedWork, progress: WorkProgress) {
    val status = work.coverStatus(progress)
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (status) {
        TrackStatus.CURRENT, TrackStatus.REPEATING -> scheme.primary to scheme.onPrimary
        TrackStatus.COMPLETED -> scheme.tertiaryContainer to scheme.onTertiaryContainer
        TrackStatus.PLANNED -> scheme.secondaryContainer to scheme.onSecondaryContainer
        TrackStatus.PAUSED -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        TrackStatus.DROPPED -> scheme.errorContainer to scheme.onErrorContainer
    }
    // why: the score has the top of the cover, and on a narrow card there is no room beside it
    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(shape = CircleShape, color = container, contentColor = content) {
            Row(Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs), Arrangement.spacedBy(Spacing.xs), Alignment.CenterVertically) {
                Icon(status.icon, null, Modifier.size(14.dp))
                Text(coverStatusLabel(status, work.type), Modifier.testTag("cover-status"), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        coverFraction(status, progress)?.let { CardIndicator(it, Modifier.fillMaxWidth()) }
    }
}
