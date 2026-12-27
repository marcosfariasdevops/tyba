package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CardIndicator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing

/** The list a cover names for this work [progress] far: the one it is in, but Completed once the one entry of a work still in progress is done. */
internal fun TrackedWork.coverStatus(progress: WorkProgress): TrackStatus = if (status == TrackStatus.CURRENT && progress == WorkProgress.Finished) TrackStatus.COMPLETED else status

/** This progress on a card that counts [unread] entries: counts that lag behind those entries neither finish the work nor fill its bar. */
internal fun WorkProgress.unlessUnread(unread: Int): WorkProgress = if (unread > 0 && fraction == 1f) WorkProgress.None else this

/** How much of a cover's bar is filled: only a work being gone through draws one; null leaves the cover to the status icon. */
internal fun coverFraction(status: TrackStatus, progress: WorkProgress): Float? = if (status == TrackStatus.CURRENT || status == TrackStatus.REPEATING) progress.fraction?.takeIf { it > 0f } else null

/**
 * The one signal on a saved work's cover (docs/ui.md): the bar of a work begun, else the icon of its list, the same the status chips show.
 * Either is named for a screen reader in the words of a list of [listType], null being a mixed one.
 */
@Composable
internal fun BoxScope.CoverStatus(work: TrackedWork, progress: WorkProgress, listType: ContentType?) {
    val status = work.coverStatus(progress)
    val label = trackStatusLabel(status, listType)
    val named = Modifier.testTag("cover-status").semantics { contentDescription = label }
    val fraction = coverFraction(status, progress)
    if (fraction != null) {
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(6.dp).then(named)) { CardIndicator(fraction, Modifier.fillMaxWidth()) }
        return
    }
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (status) {
        TrackStatus.CURRENT, TrackStatus.REPEATING, TrackStatus.COMPLETED -> scheme.primary to scheme.onPrimary
        TrackStatus.PLANNED -> scheme.secondaryContainer to scheme.onSecondaryContainer
        TrackStatus.PAUSED -> scheme.surfaceContainerHighest to scheme.onSurfaceVariant
        TrackStatus.DROPPED -> scheme.errorContainer to scheme.onErrorContainer
    }
    // why: the top end holds the score or the unread count
    Surface(Modifier.align(Alignment.TopStart).padding(6.dp).then(named), CircleShape, container, content) {
        Icon(status.icon, null, Modifier.padding(Spacing.xs).size(16.dp))
    }
}
