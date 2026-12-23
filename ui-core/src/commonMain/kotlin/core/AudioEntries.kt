package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SectionPage
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entry_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_unavailable
import org.jetbrains.compose.resources.stringResource

/** Whether [entries] have pictures of their own: one cover repeated on every row, or the work's [poster], tells nothing apart. */
internal fun ownArt(entries: List<PlayItem>, poster: String?): Boolean = (entries.mapNotNull { it.thumbnail }.toSet() - setOfNotNull(poster)).size > 1

/** The loaded entries of [page] as rows, one column at every width: tracks, episodes or the parts of a book (docs/ui.md). */
internal fun LazyGridScope.audioEntries(b: SeriesBody, page: SectionPage, open: (PlayItem) -> Unit) {
    val published = page.walk.items.associate { it.id to it.publishedAtMillis }
    val art = ownArt(page.items, b.info?.series?.poster)
    items(b.shown(page.items), key = { it.itemId }, span = { GridItemSpan(maxLineSpan) }, contentType = { "entry" }) { AudioEntryRow(b, it, published[it.itemId], art, open) }
}

/** An entry to listen to, led by its number, or by its picture when the entries have their own ([art]), with its length at the end. */
@Composable
private fun AudioEntryRow(b: SeriesBody, play: PlayItem, publishedAtMillis: Long?, art: Boolean, open: (PlayItem) -> Unit) {
    val ui = b.ui(play)
    val seen = b.progress[play.itemId]
    val heard = ui.status.watched
    val new = play.itemId in b.pending
    // why: the header names who made the whole; a row names only someone else, as on a compilation
    val artist = play.creatorName?.takeIf { it != b.info?.series?.creator?.name }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    MediaRow(
        ui,
        b.items.menu,
        { open(play) },
        meta = listOfNotNull(artist, timeProgress(seen), publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ").ifEmpty { null },
        status = entryStatus(play),
        statusColor = if (play.unavailable != null) MaterialTheme.colorScheme.error else quiet,
        progress = seen?.takeIf { !it.finished }?.progress?.fraction,
        creatorLink = false,
        badge = if (play.unavailable != null) stringResource(CoreRes.string.series_unavailable) else null,
        leading = if (art) null else ({ EntryNumber(play.entry?.number, started = !heard && seen?.progress?.finished == false, finished = heard, icon = memberTypeIcon(SubscriptionKind.SERIES, play.type)) }),
        note = if (new) stringResource(CoreRes.string.series_entry_new) else null,
        trailing = {
            if (new) NewBadge(Modifier.padding(end = Spacing.sm))
            // why: the picture has the length and the downloaded mark on it; the row says the length to a screen reader itself
            if (!art) {
                if (ui.status.downloaded) Icon(Icons.Default.DownloadDone, stringResource(CoreRes.string.dlmenu_badge), Modifier.padding(end = Spacing.sm), tint = quiet)
                play.durationSeconds?.takeIf { it > 0 }?.let { Text(duration(it), Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelMedium, color = quiet) }
            }
        },
    )
}
