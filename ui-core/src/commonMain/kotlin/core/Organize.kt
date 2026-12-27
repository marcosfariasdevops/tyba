package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SourceGroups
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_automatic
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_count_each
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_default
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_each
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_only
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_other
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_own_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_same
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize_same_hint
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// why: ADR 0019, a work's own grouping overrides the global per-group setting; the first choice clears it, so the work follows its source or that setting again

/** How a work's entries are grouped: as its source does, else by the global size ([DEFAULT]), in blocks of one size the user picked, or in the user's own groups. */
private enum class GroupChoice { DEFAULT, SAME_SIZE, OWN }

/** What shows now: own groups win over everything, and a stored size over a source's groups only when it says so. */
private fun choiceOf(grouping: SeriesGrouping?, sourceGroups: SourceGroups?, ownVolumes: Boolean): GroupChoice = when {
    ownVolumes -> GroupChoice.OWN
    grouping != null && (sourceGroups == null || grouping.overSource) -> GroupChoice.SAME_SIZE
    else -> GroupChoice.DEFAULT
}

/** The size of a [GroupChoice.SAME_SIZE]: one of [presets], or another one the user types. */
@Stable
private class SizeChoice(private val presets: List<Int>, start: Int) {
    var preset by mutableStateOf(start.takeIf { it in presets })
    var text by mutableStateOf(if (start in presets) "" else start.toString())

    /** Null while what is typed is not a size. */
    val size: Int? get() = preset ?: groupSizeOf(text)
}

/**
 * The Organize dialog of a work: the groups of its source ([sourceGroups]) or, when it sets none, automatic ones of [globalSize]; groups of one size, picked
 * from [presets] or typed; or the user's own. [onSave] gets a null size for the first choice, and overSource where the size replaces the source's groups.
 * What is stored ([grouping]) and [sourceGroups] are taken as they are when it opens, and a save that changes nothing stores nothing.
 * The user's own with none yet leads to [onNewVolume]; with some it offers that and [onRestore] (docs/library.md). Sizes count in the work's [entry] term.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrganizeDialog(
    words: ShelfWords,
    entry: EntryTerm,
    presets: List<Int>,
    grouping: SeriesGrouping?,
    sourceGroups: SourceGroups?,
    globalSize: Int,
    ownVolumes: Boolean,
    onSave: (blockSize: Int?, overSource: Boolean) -> Unit,
    onNewVolume: () -> Unit,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    val names = words.organize
    // why: a refresh behind the dialog may forget the source's groups, and a save must mean what the dialog showed
    val source = remember { sourceGroups }
    val stored = remember { grouping }
    val first = remember { choiceOf(stored, source, ownVolumes) }
    var choice by remember { mutableStateOf(first) }
    val sizes = remember { SizeChoice(presets, stored?.blockSize ?: globalSize) }
    val starts = choice == GroupChoice.OWN && !ownVolumes
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(names.title), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(if (source == null) names.noneOfSource else CoreRes.string.series_organize_only))
                Column(Modifier.padding(top = Spacing.sm).selectableGroup()) {
                    GroupSizeOption(
                        stringResource(if (source == null) CoreRes.string.series_organize_automatic else names.ofSource),
                        choice == GroupChoice.DEFAULT,
                        Modifier.testTag("organize-default"),
                        stringResource(CoreRes.string.series_organize_default, defaultGroups(names, entry, source, globalSize)),
                    ) { choice = GroupChoice.DEFAULT }
                    GroupSizeOption(
                        stringResource(CoreRes.string.series_organize_same),
                        choice == GroupChoice.SAME_SIZE,
                        Modifier.testTag("organize-same"),
                        stringResource(if (source == null) CoreRes.string.series_organize_same_hint else names.ignoresSource),
                    ) { choice = GroupChoice.SAME_SIZE }
                    if (choice == GroupChoice.SAME_SIZE) SizeChips(sizes, presets, Modifier.padding(start = OPTION_TEXT))
                    GroupSizeOption(stringResource(names.own), choice == GroupChoice.OWN, Modifier.testTag("organize-own"), stringResource(CoreRes.string.series_organize_own_hint)) { choice = GroupChoice.OWN }
                }
                if (choice == GroupChoice.OWN && ownVolumes) {
                    // why: a text button's label, not its edge, is on the line of the option's text
                    FlowRow(Modifier.padding(start = OPTION_TEXT - Spacing.md)) {
                        TextButton(onNewVolume, Modifier.testTag("organize-new")) { Text(stringResource(words.new)) }
                        TextButton(onRestore, Modifier.testTag("organize-restore")) { Text(stringResource(words.restore)) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                {
                    val size = sizes.size.takeIf { choice == GroupChoice.SAME_SIZE }
                    when {
                        starts -> onNewVolume()

                        // why: own groups that a sync brings while the dialog is open are what was picked, not something to replace
                        choice == GroupChoice.OWN -> onDismiss()

                        choice == first && (size == null || size == stored?.blockSize) -> onDismiss()

                        // why: a size that was to replace the source's groups still is, also while the source sets none
                        else -> onSave(size, size != null && (source != null || stored?.overSource == true))
                    }
                },
                Modifier.testTag("organize-save"),
                enabled = choice != GroupChoice.SAME_SIZE || sizes.size != null,
            ) { Text(stringResource(if (starts) words.new else CoreRes.string.common_save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

/** Where the text of an option starts: the list item's margin, its radio button and the gap after it. */
private val OPTION_TEXT = 56.dp

/** What the first choice makes: "4 seasons, 8 episodes each", "4 seasons" when they differ or are not known, or "12 episodes each" for the app's own. */
@Composable
private fun defaultGroups(names: OrganizeWords, entry: EntryTerm, source: SourceGroups?, globalSize: Int): String {
    if (source == null) return stringResource(CoreRes.string.series_organize_each, entryCountText(entry, globalSize))
    val groups = pluralStringResource(names.count, source.count, source.count)
    val each = source.each?.takeIf { source.count > 1 } ?: return groups
    return stringResource(CoreRes.string.series_organize_count_each, groups, entryCountText(entry, each))
}

/** The sizes to pick from, one of them chosen, and the field of another one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SizeChips(sizes: SizeChoice, presets: List<Int>, modifier: Modifier) = Column(modifier) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        presets.forEach { n -> SizeChip(n.toString(), sizes.preset == n, "organize-size-$n") { sizes.preset = n } }
        SizeChip(stringResource(CoreRes.string.series_organize_other), sizes.preset == null, "organize-size-other") { sizes.preset = null }
    }
    if (sizes.preset == null) CustomGroupSizeField(sizes.text, { sizes.text = it }, Modifier.padding(vertical = Spacing.sm))
}

@Composable
private fun SizeChip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) = FilterChip(
    selected,
    onClick,
    { Text(label) },
    // why: exactly one size is chosen, and a filter chip calls itself a checkbox
    Modifier.semantics { role = Role.RadioButton }.testTag(tag),
    leadingIcon = if (selected) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
)
