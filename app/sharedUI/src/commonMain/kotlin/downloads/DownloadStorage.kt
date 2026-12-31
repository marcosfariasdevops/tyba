package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.archiveUsedBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.usedBytes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_free
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_storage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_used
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_section_archive
import org.jetbrains.compose.resources.stringResource

/** Under this width the card's button goes below its text and bar. */
private val STACKED = 320.dp

/**
 * What the downloads take and what is left for them, over the list (docs/ui.md): the bytes of [rows] and the [free] ones, null while they are not known, with the
 * part they fill, the archive's share of its [cap] once something is archived, the way to the storage settings, and one button that pauses or resumes all.
 */
@Composable
internal fun StorageCard(rows: List<DownloadEntry>, free: Long?, cap: Long, events: SeriesEvents, modifier: Modifier = Modifier) {
    val used = remember(rows) { usedBytes(rows) }
    val archived = remember(rows) { archiveUsedBytes(rows) }
    val type = MaterialTheme.typography
    val nav = LocalShell.current.nav
    val action = bulkRowAction(rows, events)
    val shape = MaterialTheme.shapes.large
    Surface(modifier.fillMaxWidth().contrastOutline(shape).testTag("downloads-storage"), shape, MaterialTheme.colorScheme.surfaceContainerHigh) {
        BoxWithConstraints(Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.md, bottom = Spacing.md)) {
            val room = maxWidth / LocalDensity.current.fontScale
            val quiet = MaterialTheme.colorScheme.onSurfaceVariant
            val words: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(stringResource(Res.string.downloads_used, bytes(used)), style = type.titleSmall)
                    if (free != null) Text(stringResource(Res.string.downloads_free, bytes(free)), style = type.bodySmall, color = quiet)
                }
            }
            val archive: @Composable () -> Unit = {
                if (archived > 0) {
                    val share = stringResource(Res.string.downloads_progress, bytes(archived), bytes(cap))
                    Text(stringResource(Res.string.downloads_section, stringResource(CoreRes.string.downloads_section_archive), share), style = type.bodySmall, color = quiet)
                }
            }
            val bar: @Composable (Modifier) -> Unit = { m ->
                // why: the two sizes beside it say the same in words
                if (free != null) StorageBar(if (used + free > 0) used.toFloat() / (used + free) else 0f, m.clearAndSetSemantics {})
            }
            val buttons: @Composable () -> Unit = {
                if (room > LABELLED) TextButton({ nav.openSettings(SettingsCategory.DOWNLOADS) }) { Text(stringResource(Res.string.downloads_storage)) }
                if (action != null) FilledTonalButton(action.onClick, Modifier.heightIn(min = Sizes.touchTarget)) { Text(action.label, maxLines = 1) }
            }
            if (room < STACKED) {
                Column(Modifier.fillMaxWidth().padding(end = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    words(Modifier)
                    bar(Modifier.fillMaxWidth())
                    archive()
                    buttons()
                }
            } else {
                // why: a line of its own, so its length never takes the bar's room
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Row(Modifier.fillMaxWidth().heightIn(min = Sizes.touchTarget), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        words(Modifier.padding(end = Spacing.md))
                        Box(Modifier.weight(1f)) { bar(Modifier.widthIn(max = BAR_MAX).fillMaxWidth()) }
                        buttons()
                    }
                    archive()
                }
            }
        }
    }
}

/** From this width the card has room for the way to the storage settings beside its button; the overflow menu has it at every width. */
private val LABELLED = 500.dp
private val BAR_MAX = 420.dp

@Composable
private fun StorageBar(fraction: Float, modifier: Modifier) = LinearProgressIndicator(
    { fraction },
    modifier.height(8.dp),
    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    gapSize = 0.dp,
    drawStopIndicator = {},
)
