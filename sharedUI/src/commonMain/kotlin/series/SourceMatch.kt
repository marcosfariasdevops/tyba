package io.gitlab.marcosfariasdev.tyba.sharedui.series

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SectionPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SourcePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ShelfWords
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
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
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the matching of a source's entries is said with: whether the work is read ([comic]), its [terms] and the [name] of each source. */
internal class MatchWords(val comic: Boolean, val terms: Terms, val name: @Composable (WorkKey) -> String)

/**
 * How the entries of [source] match those a work has (ADR 0030), group by group, as [load] finds it: what matches, what only [source] has, and what could not
 * be placed, which opens on its titles. [confirmButton] gets whether that is known yet.
 */
@Composable
internal fun SourceMatchDialog(
    title: String,
    source: WorkKey,
    words: MatchWords,
    load: suspend () -> SourcePreview,
    onDismiss: () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    confirmButton: @Composable (known: Boolean) -> Unit,
) {
    var preview by remember(source) { mutableStateOf<SourcePreview?>(null) }
    val now by rememberUpdatedState(load)
    LaunchedEffect(source) { preview = now() }
    AdaptiveDialog(
        title,
        onDismiss,
        confirmButton = { confirmButton(preview != null) },
        dismissButton = dismissButton,
        tag = "source-match",
        header = { Text(stringResource(if (words.comic) Res.string.work_match_chapters_help else Res.string.work_match_episodes_help), Modifier.padding(bottom = Spacing.lg), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) },
    ) {
        val known = preview
        if (known == null) Box(Modifier.fillMaxWidth().padding(Spacing.xl), Alignment.Center) { CircularProgressIndicator(Modifier.testTag("source-match-loading")) } else MatchList(known, words)
    }
}

@Composable
private fun MatchList(preview: SourcePreview, words: MatchWords) = Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(Spacing.xs)) {
    val name = words.name(preview.source)
    preview.entries.listings.filter { it.error != null }.forEach { failed ->
        Text(stringResource(Res.string.work_match_failed, words.name(failed.source)), Modifier.padding(bottom = Spacing.sm), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
    if (preview.sections.isEmpty() && preview.entries.listings.none { it.error != null }) Text(stringResource(Res.string.work_match_empty, name), style = MaterialTheme.typography.bodyMedium)
    preview.sections.forEach { section ->
        val group = preview.nameOf(section, words)
        section.line(name)?.let { MatchRow(group, it, Icons.Default.Check) }
        if (section.unplaced > 0) UnplacedRow(group, section.unplaced, preview.unplaced.map { it.copies.first().item }.filter { it.entry?.section == section.section }.map { it.title })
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

/** What a source calls the group, else its number in the work's own term. */
@Composable
private fun SourcePreview.nameOf(section: SectionPreview, words: MatchWords): String {
    val number = section.section
    val named = entries.sections.values.flatten().firstOrNull { it.number == number && it.title.isNotBlank() && number != null }?.title
    return named ?: number?.let { sectionName(words.terms.section, it) } ?: stringResource(ShelfWords.of(words.comic, words.terms.section).other)
}

/** The entries of [group] that have no number to go by; a press lists their [titles]. */
@Composable
private fun UnplacedRow(group: String, count: Int, titles: List<String>) {
    var open by rememberSaveable(group) { mutableStateOf(false) }
    val icon = if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore
    MatchRow(group, pluralStringResource(Res.plurals.work_match_unplaced, count, count), icon, stringResource(if (open) Res.string.work_match_hide else Res.string.work_match_show), titles.takeIf { open }.orEmpty()) { open = !open }
}

/** One group: its [name] over how it matches; [onClick] marks one that could not be, whose [titles] it lists. */
@Composable
private fun MatchRow(name: String, line: String, icon: ImageVector, action: String? = null, titles: List<String> = emptyList(), onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        Row(Modifier.heightIn(min = 56.dp).padding(horizontal = Spacing.lg, vertical = Spacing.sm), Arrangement.spacedBy(Spacing.md), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text(line, style = MaterialTheme.typography.bodySmall, color = if (onClick == null) scheme.onSurfaceVariant else scheme.onErrorContainer)
                titles.forEach { Text(it, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.bodyMedium) }
            }
            Icon(icon, action, tint = if (onClick == null) scheme.primary else scheme.onErrorContainer)
        }
    }
    if (onClick == null) {
        Surface(Modifier.fillMaxWidth().testTag("match-row"), MaterialTheme.shapes.medium, color = scheme.surfaceContainer, content = content)
    } else {
        Surface(onClick, Modifier.fillMaxWidth().testTag("match-unplaced"), shape = MaterialTheme.shapes.medium, color = scheme.errorContainer, contentColor = scheme.onErrorContainer, content = content)
    }
}
