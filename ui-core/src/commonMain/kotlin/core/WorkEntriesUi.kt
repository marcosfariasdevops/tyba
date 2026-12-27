package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SourceListing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkListing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_read_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_watch_in
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_read_in_help
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_loading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_missing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_sources_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_watch_in_help
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One source of a work on its page: its [name], how its list came ([listing]) and its picture ([mark]). */
class WorkSourceUi(val listing: SourceListing, val name: String, val mark: @Composable () -> Unit) {
    val key: WorkKey get() = listing.source
}

/**
 * The entries of a work of several [sources] (ADR 0030), the preferred one first: a [SeriesBody] with one lists what [listing] merged, of the source that is
 * [picked] alone when there is one, and asks where to open an entry with [onOpenIn].
 */
@Stable
class SeriesWorkUi(
    val listing: WorkListing,
    val sources: List<WorkSourceUi>,
    val picked: WorkKey?,
    val onPick: (WorkKey?) -> Unit,
    val onOpenIn: (EntryTranslations) -> Unit,
) {
    /** The same work with the entries of [listing]. */
    internal fun over(listing: WorkListing): SeriesWorkUi = if (listing == this.listing) this else SeriesWorkUi(listing, sources, picked, onPick, onOpenIn)

    /** What [item] of the listing is at its source. */
    internal fun play(item: Item): PlayItem = checkNotNull(listing.play(item.id))

    /** Those of [entries] that the picked source has, each opening its copy there. */
    internal fun of(entries: List<EntryTranslations>): List<EntryTranslations> = if (picked == null) {
        entries
    } else {
        entries.mapNotNull { e ->
            val (here, others) = e.translations.partition { listing.sourceOf(it.id) == picked }
            if (here.isEmpty()) null else EntryTranslations(e.key, here + others)
        }
    }

    /** "My server +1": the source a tap on [entry] opens, and how many others have it. */
    @Composable
    internal fun sourceLine(entry: EntryTranslations): String? {
        val keys = entry.itemIds.mapNotNull(listing::sourceOf).distinct()
        val name = sources.firstOrNull { it.key == keys.firstOrNull() }?.name ?: return null
        return if (keys.size == 1) name else stringResource(CoreRes.string.work_source_more, name, keys.size - 1)
    }
}

/** The sources to list the entries of, one at a time or all; [inset] is the page's margin. */
@Composable
internal fun SourceChips(work: SeriesWorkUi, inset: Dp) = Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = inset).selectableGroup().testTag("source-filter"),
    Arrangement.spacedBy(Spacing.sm),
) {
    (listOf(null) + work.sources).forEach { source ->
        val selected = source?.key == work.picked
        FilterChip(
            selected,
            { work.onPick(source?.key) },
            { Text(source?.name ?: stringResource(CoreRes.string.work_sources_all)) },
            Modifier.testTag("source-filter-${source?.key?.source ?: "all"}").semantics { role = Role.RadioButton },
            leadingIcon = if (selected) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
        )
    }
}

private val SeriesBody.openInLabel: StringResource get() = if (comic) CoreRes.string.item_menu_read_in else CoreRes.string.item_menu_watch_in

/** The item menu's "Watch in" (or "Read in") of an entry of a work with several sources: it opens [OpenInDialog]. */
@Composable
internal fun ColumnScope.OpenInItem(b: SeriesBody, onClick: () -> Unit) = MenuItem(stringResource(b.openInLabel), Icons.Default.Language, MenuDefaults.leadingItemShape, Modifier.testTag("entry-open-in"), onClick = onClick)

/** Every source of the work of [b] with its copies of [entry], the one a tap opens checked, and those that do not have it; one picked is opened with [open]. */
@Composable
fun OpenInDialog(b: SeriesBody, entry: EntryTranslations, open: (PlayItem) -> Unit, onDismiss: () -> Unit) {
    val work = b.work ?: return
    AdaptiveDialog(onDismiss, fullSheet = true, tag = "open-in") { padding ->
        Column(Modifier.verticalScroll(rememberScrollState()).then(padding), Arrangement.spacedBy(Spacing.sm)) {
            Text(stringResource(b.openInLabel), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(b.entryLine(entry), Modifier.padding(bottom = Spacing.sm).sfwBlur(b.blurred()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            work.sources.forEach { source ->
                val copies = entry.translations.filter { work.listing.sourceOf(it.id) == source.key }
                copies.forEach { copy ->
                    val detail = listOfNotNull(copy.language?.takeIf(String::isNotBlank)?.let(::languageName), copy.group, copy.unavailable).joinToString(" · ").ifEmpty { null }
                    SourceOption(source, detail, selected = copy.id == entry.shown.id, enabled = copy.unavailable == null) {
                        onDismiss()
                        open(work.play(copy))
                    }
                }
                if (copies.isEmpty()) SourceOption(source, stringResource(source.listing.absence), selected = false, enabled = false) {}
            }
            Text(stringResource(if (b.comic) CoreRes.string.work_read_in_help else CoreRes.string.work_watch_in_help), Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Why a source has no copy of an entry: only one that was read to its end does not have it. */
private val SourceListing.absence: StringResource get() = when {
    error != null -> CoreRes.string.work_source_failed
    entries == null -> CoreRes.string.work_source_loading
    else -> CoreRes.string.work_source_missing
}

/** "4. The harbor master · Season 2". */
@Composable
private fun SeriesBody.entryLine(entry: EntryTranslations): String {
    val shown = entry.shown
    val number = shown.entry?.number?.let(::entryNumberText)?.takeUnless { it in shown.title }
    val section = shelfState?.open?.takeIf { v -> shelfState.volumes.size > 1 && v.entries.any { it.key == entry.key } }?.let { volumeTitle(this, it) }
    return listOfNotNull(number?.let { "$it. ${shown.title}" } ?: shown.title, section).joinToString(" · ").let { if (blurred()) it.masked() else it }
}

@Composable
private fun SourceOption(source: WorkSourceUi, detail: String?, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val quiet = scheme.onSurface.copy(alpha = DISABLED)
    Surface(
        selected,
        onClick,
        Modifier.fillMaxWidth().testTag("open-in-${source.key.source}"),
        enabled,
        MaterialTheme.shapes.large,
        color = if (selected) scheme.secondaryContainer else scheme.surfaceContainer,
        contentColor = if (selected) {
            scheme.onSecondaryContainer
        } else if (enabled) {
            scheme.onSurface
        } else {
            quiet
        },
    ) {
        Row(Modifier.heightIn(min = 72.dp).padding(horizontal = Spacing.md, vertical = Spacing.sm), Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
            source.mark()
            Column(Modifier.weight(1f)) {
                Text(source.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = if (enabled) quietTone() else LocalContentColor.current)
            }
            if (selected) Icon(Icons.Default.Check, null, tint = litAccent())
        }
    }
}

/** Material's opacity of the content of what cannot be used. */
private const val DISABLED = 0.38f
