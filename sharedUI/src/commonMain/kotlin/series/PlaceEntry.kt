package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.EntryPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SourcePreview
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.duration
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_apart
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_apart_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_apart_episode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_by_season
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_by_volume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_episode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_no_season
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_no_volume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_number
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_same_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_same_episode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_season
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_source_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.work_place_volume
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import org.jetbrains.compose.resources.stringResource

/** What the user says of an entry: its number in a section, that it matches no other, or that its source is right. */
private enum class PlaceChoice { NUMBER, APART, SOURCE }

/** The sections an entry can be put in: those of the work, in order, and none (null) where there are none or some entries have none. */
internal fun SourcePreview.placeSections(): List<Int?> {
    val used = entries.rows.mapNotNull { it.place }.filter { it.number != null }.map { it.section }
    val known = (used + entries.sections.values.flatten().map { it.number }).filterNotNull().distinct().sorted()
    return if (known.isEmpty() || null in used) known + null else known
}

/** The number typed as [text], with a point or a comma; null for one an entry cannot have. */
internal fun entryNumberOf(text: String): Double? = text.trim().replace(',', '.').takeIf { t -> t.isNotEmpty() && t.all { it.isDigit() || it == '.' } }?.toDoubleOrNull()

/** Asks where [item] of the source of [preview] goes in the work; [onSave] gets its place, or null for where the source says, which is offered for one already placed. */
@Composable
internal fun PlaceEntryDialog(preview: SourcePreview, item: Item, words: MatchWords, onSave: (EntryPlace?) -> Unit, onDismiss: () -> Unit) {
    val before = remember(item.id) { preview.byHand.firstOrNull { it.item.id == item.id }?.place }
    val sections = remember(preview) { preview.placeSections() }
    var choice by remember(item.id) { mutableStateOf(if (before != null && before.number == null) PlaceChoice.APART else PlaceChoice.NUMBER) }
    var section by remember(item.id) {
        val said = before?.takeIf { it.number != null } ?: item.entry?.section?.let { EntryPlace(it, null) }
        mutableStateOf(if (said != null && said.section in sections) said.section else sections.firstOrNull { it != null && it > 0 } ?: sections.first())
    }
    var number by remember(item.id) { mutableStateOf(before?.number?.let(::entryNumberText).orEmpty()) }
    val typed = entryNumberOf(number)
    AdaptiveDialog(
        stringResource(if (words.comic) Res.string.work_place_chapter else Res.string.work_place_episode),
        onDismiss,
        confirmButton = {
            ConfirmButton(
                stringResource(CoreRes.string.common_save),
                Icons.Default.Check,
                {
                    onSave(
                        when (choice) {
                            PlaceChoice.NUMBER -> EntryPlace(section, typed)
                            PlaceChoice.APART -> EntryPlace(null, null)
                            PlaceChoice.SOURCE -> null
                        },
                    )
                    onDismiss()
                },
                Modifier.testTag("place-save"),
                enabled = choice != PlaceChoice.NUMBER || typed != null,
            )
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
        tag = "place-entry",
        header = {
            Text(item.title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
            Text(listOfNotNull(words.name(preview.source), item.durationSeconds?.let(::duration)).joinToString(" · "), Modifier.padding(bottom = Spacing.md), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            val byNumber = when {
                sections == listOf(null) -> Res.string.work_place_number
                words.comic -> Res.string.work_place_by_volume
                else -> Res.string.work_place_by_season
            }
            Choice(stringResource(byNumber), null, "place-by-number", choice == PlaceChoice.NUMBER) { choice = PlaceChoice.NUMBER }
            if (choice == PlaceChoice.NUMBER) {
                Column(Modifier.padding(start = FieldsInset, top = Spacing.xs, bottom = Spacing.md), Arrangement.spacedBy(Spacing.sm)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.sm)) {
                        if (sections != listOf(null)) SectionField(preview, sections, section, words, Modifier.weight(1f)) { section = it }
                        NumberField(number, Modifier.width(NumberWidth)) { number = it }
                    }
                    val same = remember(preview, section, typed) { typed?.let { preview.withPlace(item.id, EntryPlace(section, it)).sameAs(item.id) } }
                    if (same != null) {
                        val at = same.item.entry?.number?.let(::entryNumberText)?.takeUnless { it in same.item.title }
                        val title = if (at == null) same.item.title else "$at. ${same.item.title}"
                        Row(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(Spacing.sm)) {
                            Icon(Icons.Default.Link, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                stringResource(if (words.comic) Res.string.work_place_same_chapter else Res.string.work_place_same_episode, title, words.name(same.source)),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            Choice(stringResource(Res.string.work_place_apart), stringResource(if (words.comic) Res.string.work_place_apart_chapter else Res.string.work_place_apart_episode), "place-apart", choice == PlaceChoice.APART) { choice = PlaceChoice.APART }
            if (before != null) {
                val said = item.entry?.takeIf { it.number != null }?.let { preview.placeLine(EntryPlace(it.section, it.number), words) }
                Choice(stringResource(Res.string.work_place_source), said ?: stringResource(Res.string.work_place_source_none), "place-source", choice == PlaceChoice.SOURCE) { choice = PlaceChoice.SOURCE }
            }
        }
    }
}

// why: the fields stand under the title of their choice, past its radio button
private val FieldsInset = 40.dp
private val NumberWidth = 104.dp

@Composable
private fun Choice(title: String, line: String?, tag: String, selected: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).testTag(tag).heightIn(min = if (line == null) 48.dp else 64.dp).padding(vertical = Spacing.xs),
    Arrangement.spacedBy(Spacing.lg),
    Alignment.CenterVertically,
) {
    RadioButton(selected, null, Modifier.padding(start = Spacing.xs))
    Column {
        Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
        if (line != null) Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** The section as an exposed dropdown of the [sections] of the work. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionField(preview: SourcePreview, sections: List<Int?>, picked: Int?, words: MatchWords, modifier: Modifier, onPick: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val none = stringResource(if (words.comic) Res.string.work_place_no_volume else Res.string.work_place_no_season)
    val names = sections.associateWith { if (it == null) none else preview.sectionName(it, words) }
    ExposedDropdownMenuBox(open, { open = it }, modifier) {
        OutlinedTextField(
            names.getValue(picked),
            {},
            Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).testTag("place-section"),
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(if (words.comic) Res.string.work_place_volume else Res.string.work_place_season)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
        )
        ExposedDropdownMenu(open, { open = false }) {
            sections.forEach { section ->
                DropdownMenuItem({ Text(names.getValue(section)) }, {
                    onPick(section)
                    open = false
                }, Modifier.testTag("place-section-$section"), trailingIcon = { if (section == picked) Icon(Icons.Default.Check, null) })
            }
        }
    }
}

@Composable
private fun NumberField(number: String, modifier: Modifier, onNumber: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    SideEffect(focus) { focus.requestFocus() }
    OutlinedTextField(
        number,
        onNumber,
        modifier.focusRequester(focus).testTag("place-number"),
        label = { Text(stringResource(Res.string.work_place_number)) },
        isError = number.isNotBlank() && entryNumberOf(number) == null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}
