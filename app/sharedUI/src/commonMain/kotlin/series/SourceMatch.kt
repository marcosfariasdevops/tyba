package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.EntryPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SectionPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SourcePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ShelfWords
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryCountText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sectionName
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_chapters_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_episodes_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_show
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_some
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_match_unplaced
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_choose
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_placed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_placed_apart
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_placed_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_placed_chapter_alone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_placed_episode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_placed_episode_alone
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the matching of a source's entries is said with: whether the work is read ([comic]), its [terms] and the [name] of each source. */
internal class MatchWords(val comic: Boolean, val terms: Terms, val name: @Composable (WorkKey) -> String)

/**
 * How the entries of [source] match those a work has (ADR 0030), group by group, as [load] finds it: what matches, what only [source] has, what could not
 * be placed and what the user placed. The last two open on their entries, and one of them on the choice of its place, which [onPlace] gets with the entry's id, null
 * for where the source says. [confirmButton] gets whether that is known yet.
 */
@Composable
internal fun SourceMatchDialog(
    title: String,
    source: WorkKey,
    words: MatchWords,
    load: suspend () -> SourcePreview,
    onPlace: (itemId: String, place: EntryPlace?) -> Unit,
    onDismiss: () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    confirmButton: @Composable (known: Boolean) -> Unit,
) {
    var preview by remember(source) { mutableStateOf<SourcePreview?>(null) }
    var placing by remember(source) { mutableStateOf<Item?>(null) }
    // why: kept here, since the choice of a place takes the list's own dialog away
    val open = remember(source) { mutableStateListOf<String>() }
    val now by rememberUpdatedState(load)
    LaunchedEffect(source) { preview = now() }
    val known = preview
    val item = placing
    if (known != null && item != null) {
        return PlaceEntryDialog(known, item, words, {
            preview = known.withPlace(item.id, it)
            onPlace(item.id, it)
            // why: the answer shows where it went
            if (PLACED !in open) open += PLACED
        }) { placing = null }
    }
    AdaptiveDialog(
        title,
        onDismiss,
        confirmButton = { confirmButton(known != null) },
        dismissButton = dismissButton,
        tag = "source-match",
        header = { Text(stringResource(if (words.comic) Res.string.work_match_chapters_help else Res.string.work_match_episodes_help), Modifier.padding(bottom = Spacing.lg), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) },
    ) {
        if (known == null) Box(Modifier.fillMaxWidth().padding(Spacing.xl), Alignment.Center) { CircularProgressIndicator(Modifier.testTag("source-match-loading")) } else MatchList(known, words, open) { placing = it }
    }
}

/** The row of the entries the user placed, among the open ones; no group has this name, since theirs start with "group". */
private const val PLACED = "placed"

@Composable
private fun MatchList(preview: SourcePreview, words: MatchWords, open: SnapshotStateList<String>, onPlace: (Item) -> Unit) = Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.xs)) {
    val name = words.name(preview.source)
    preview.entries.listings.filter { it.error != null }.forEach { failed ->
        Text(stringResource(Res.string.work_match_failed, words.name(failed.source)), Modifier.padding(bottom = Spacing.sm), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
    if (preview.sections.isEmpty() && preview.byHand.isEmpty() && preview.entries.listings.none { it.error != null }) Text(stringResource(Res.string.work_match_empty, name), style = MaterialTheme.typography.bodyMedium)
    fun toggle(row: String) {
        if (!open.remove(row)) open += row
    }
    val choose = stringResource(Res.string.work_place_choose)
    preview.sections.forEach { section ->
        val group = section.section?.let { preview.sectionName(it, words) } ?: stringResource(ShelfWords.of(words.comic, words.terms.section).other)
        section.line(name)?.let { MatchedRow(group, it) }
        if (section.unplaced > 0) {
            val row = "group ${section.section}"
            val entries = preview.unplaced.map { it.copies.first().item }.filter { it.entry?.section == section.section }.map { it to choose }
            EntriesRow(group, pluralStringResource(Res.plurals.work_match_unplaced, section.unplaced, section.unplaced), "match-unplaced", entries, row in open, { toggle(row) }, onPlace, warn = true)
        }
    }
    if (preview.byHand.isNotEmpty()) {
        val entries = preview.byHand.map { it.item to preview.placeLine(it.place, words) }
        EntriesRow(stringResource(Res.string.work_placed), entryCountText(words.terms.entry, entries.size), "match-placed", entries, PLACED in open, { toggle(PLACED) }, onPlace)
    }
}

/** What of the section matches and what only [source] has; null for one that has neither. */
@Composable
private fun SectionPreview.line(source: String): String? = when {
    matched == 0 && added == 0 -> null
    added == 0 -> stringResource(Res.string.work_match_all, matched, matched)
    matched == 0 -> stringResource(Res.string.work_match_none, source)
    else -> stringResource(Res.string.work_match_some, matched, added, source)
}

/** What a source calls section [number], else the number in the work's own term. */
@Composable
internal fun SourcePreview.sectionName(number: Int, words: MatchWords): String = entries.sections.values.flatten().firstOrNull { it.number == number && it.title.isNotBlank() }?.title ?: sectionName(words.terms.section, number)

/** "Season 1, episode 5", or that the entry is kept apart. */
@Composable
internal fun SourcePreview.placeLine(place: EntryPlace, words: MatchWords): String {
    val number = place.number?.let(::entryNumberText) ?: return stringResource(Res.string.work_placed_apart)
    val section = place.section ?: return stringResource(if (words.comic) Res.string.work_placed_chapter_alone else Res.string.work_placed_episode_alone, number)
    return stringResource(if (words.comic) Res.string.work_placed_chapter else Res.string.work_placed_episode, sectionName(section, words), number)
}

/** One group whose entries match, or are the source's alone: its [name] over how it matches. */
@Composable
private fun MatchedRow(name: String, line: String) = Surface(Modifier.fillMaxWidth().testTag("match-row"), MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
    TwoLines(name, line, MaterialTheme.colorScheme.onSurfaceVariant) { Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary) }
}

/** The [entries] the user is asked about ([warn]) or has placed, each with a line of its own, under a row that a press opens and closes; a press on an entry goes to [onPlace]. */
@Composable
private fun EntriesRow(name: String, line: String, tag: String, entries: List<Pair<Item, String>>, open: Boolean, onToggle: () -> Unit, onPlace: (Item) -> Unit, warn: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val quiet = if (warn) scheme.onErrorContainer else scheme.onSurfaceVariant
    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.medium, color = if (warn) scheme.errorContainer else scheme.surfaceContainer, contentColor = if (warn) scheme.onErrorContainer else scheme.onSurface) {
        Column {
            TwoLines(name, line, quiet, Modifier.clickable(role = Role.Button, onClick = onToggle).testTag(tag)) {
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, stringResource(if (open) Res.string.work_match_hide else Res.string.work_match_show), tint = if (warn) quiet else scheme.primary)
            }
            if (open) {
                entries.forEach { (item, at) ->
                    HorizontalDivider(Modifier.padding(horizontal = Spacing.lg), color = if (warn) quiet.copy(alpha = DIVIDER) else scheme.outlineVariant)
                    TwoLines(item.title, at, quiet, Modifier.clickable(role = Role.Button) { onPlace(item) }.testTag("match-entry-${item.id}")) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = quiet) }
                }
            }
        }
    }
}

/** How much of the text's colour a divider on a coloured row has. */
private const val DIVIDER = 0.2f

@Composable
private fun TwoLines(title: String, line: String, quiet: Color, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) = Row(
    modifier.heightIn(min = 56.dp).padding(horizontal = Spacing.lg, vertical = Spacing.sm),
    Arrangement.spacedBy(Spacing.md),
    Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(line, style = MaterialTheme.typography.bodySmall, color = quiet)
    }
    trailing()
}
