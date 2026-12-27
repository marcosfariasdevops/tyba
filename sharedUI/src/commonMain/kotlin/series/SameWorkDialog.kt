package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.Work
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSources
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_same_adding
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_same_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_same_join
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_same_keep
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_same_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_same_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_more
import org.jetbrains.compose.resources.stringResource

/**
 * Asks whether what was just saved or followed is the work the library has already (ADR 0030), the two beside each other: [onAnswer] gets true to join them and
 * false to keep them apart, and [onDismiss] leaves it open, for Library's suggestions. A saved work that the content gate hides is not asked about.
 */
@Composable
internal fun SameWorkDialog(same: SameWork, installed: InstalledSources, onAnswer: (join: Boolean) -> Unit, onDismiss: () -> Unit) {
    val gate = LocalContentGate.current
    val visibility = same.saved.sources.maxOf { (key) -> gate.visibility(key.source, same.rating ?: gate.creatorRating(key.source, key.seriesId), key.seriesId, stored = true) }
    if (visibility == ContentVisibility.HIDE) return
    AlertDialog(
        onDismiss,
        confirmButton = { Button({ onAnswer(true) }, Modifier.testTag("same-work-join")) { Text(stringResource(Res.string.work_same_join)) } },
        modifier = Modifier.widthIn(max = WIDTH).testTag("same-work"),
        dismissButton = { TextButton({ onAnswer(false) }, Modifier.testTag("same-work-keep")) { Text(stringResource(Res.string.work_same_keep)) } },
        title = { Text(stringResource(Res.string.work_same_title), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.lg)) {
                Text(stringResource(Res.string.work_same_help))
                Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(Spacing.sm)) {
                    Side(stringResource(Res.string.work_same_saved), same.saved, installed, blurred = visibility != ContentVisibility.SHOW, Modifier.weight(1f))
                    Side(stringResource(Res.string.work_same_adding), same.adding, installed, blurred = false, Modifier.weight(1f))
                }
            }
        },
    )
}

/** One of the two works: its cover over where it is ([label]), its title and the source it is on. */
@Composable
private fun Side(label: String, work: Work, installed: InstalledSources, blurred: Boolean, modifier: Modifier) {
    val first = work.sources.first()
    val type = work.type ?: ContentType.VIDEO
    val aspect = cardShape(type, ItemKind.SERIES).aspect
    val title = if (blurred) work.title.masked() else work.title
    val name = installed.nameOf(first.key.source)
    val from = if (work.sources.size > 1) stringResource(CoreRes.string.work_source_more, name, work.sources.size - 1) else name
    Surface(modifier.fillMaxHeight().clearAndSetSemantics { contentDescription = "$label, $title, $from" }, MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.md), Arrangement.spacedBy(Spacing.xs), Alignment.CenterHorizontally) {
            // why: with its height given too, since the row asks how tall the cover is at the card's width, not at its own
            Thumbnail(listOfNotNull(work.saved?.poster ?: first.poster), type, Modifier.size(COVER, COVER / aspect), shape = MaterialTheme.shapes.small, aspect = aspect, itemSource = first.key.source, decorative = true, blurred = blurred, typeBadge = false)
            Text(label, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(from, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val COVER = 88.dp
private val WIDTH = 440.dp
