package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ContinueWork
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pageProgress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_continue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_continue_after
import org.jetbrains.compose.resources.stringResource

/**
 * The saved works to carry on with, the one opened last first (docs/library.md); a tap goes to [onContinue]. The row stands in a grid padded by
 * [inset] on each side and reaches over it, so its cards scroll to the edges of the pane.
 */
@Composable
internal fun ContinueRow(works: List<ContinueWork>, covers: Covers, inset: Dp, onContinue: (ContinueWork) -> Unit) {
    val row = rememberLazyListState()
    Column(
        Modifier.testTag("continue-row").layout { measurable, constraints ->
            val over = inset.roundToPx()
            val width = constraints.maxWidth + 2 * over
            val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
            layout(constraints.maxWidth, placeable.height) { placeable.place(-over, 0) }
        },
    ) {
        SectionHeader(stringResource(Res.string.tracking_continue), inset + Spacing.xs)
        HorizontalScrollFrame(row) {
            LazyRow(state = row, contentPadding = PaddingValues(horizontal = inset + Spacing.xs, vertical = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                items(works, key = { "${it.work.source}/${it.work.seriesId}" }) { w -> ContinueCard(w, covers[w.work.source to w.work.seriesId]) { onContinue(w) } }
            }
        }
    }
}

/** One work: its poster, the entry left open with how far it is, or the entry finished last. */
@Composable
private fun ContinueCard(w: ContinueWork, custom: ByteArray?, onClick: () -> Unit) {
    val last = w.last
    val entry = entryLabel(Terms.of(w.work.type), last.entry?.section, last.entry?.number) ?: last.title
    val line = if (last.finished) stringResource(Res.string.tracking_continue_after, entry) else listOfNotNull(entry, pageProgress(last)).joinToString(" · ")
    Card(Modifier.width(264.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(Res.string.tracking_continue), role = Role.Button, onClick = onClick).testTag("continue-card").padding(Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WorkPoster(w.work, custom, Modifier.width(56.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(w.work.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                last.progress.fraction?.takeIf { !last.finished }?.let { f -> LinearProgressIndicator({ f }, Modifier.fillMaxWidth().height(4.dp), drawStopIndicator = {}) }
            }
        }
    }
}
