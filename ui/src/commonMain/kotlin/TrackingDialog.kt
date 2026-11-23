package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.ScoreScale
import io.gitlab.marcosfariasdev.tyba.core.library.TrackStatus
import io.gitlab.marcosfariasdev.tyba.core.library.TrackedWork
import io.gitlab.marcosfariasdev.tyba.core.library.withStatus
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

/** ADR 0070: the series page's one library button. Not tracked and not followed: Add to library; otherwise the state, as "Watching · 3/12 · Following". */
@Composable
internal fun LibraryButton(tracked: TrackedWork?, followed: Boolean, enabled: Boolean, onClick: () -> Unit) {
    if (tracked == null && !followed) return FilledTonalButton(onClick, enabled = enabled) {
        Icon(Icons.Outlined.LibraryAdd, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(Res.string.tracking_add))
    }
    OutlinedButton(onClick, enabled = enabled) {
        Icon(Icons.Default.LibraryAddCheck, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        val parts = listOfNotNull(
            tracked?.let { trackStatusLabel(it.status, it.type) },
            tracked?.takeIf { it.progress > 0 || it.total != null }?.progressText(),
            if (followed) stringResource(Res.string.series_following) else null,
        )
        Text(parts.joinToString(" · "), maxLines = 1)
    }
}

/**
 * ADR 0070: the library dialog: list, score in the chosen scale, started and finished dates, times again, notes, and Follow.
 * [onSave] gets the edited row and whether to follow; [onRemove] is shown when there is something to remove.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryDialog(
    start: TrackedWork, isNew: Boolean, followed: Boolean, scale: ScoreScale, today: String,
    onSave: (TrackedWork, follow: Boolean) -> Unit, onRemove: (() -> Unit)?, onDismiss: () -> Unit,
) {
    var row by remember { mutableStateOf(start) }
    var follow by remember { mutableStateOf(followed || isNew) }
    var picking by remember { mutableStateOf<Boolean?>(null) }
    AlertDialog(
        onDismiss,
        title = { Text(stringResource(Res.string.tracking_dialog_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Label(stringResource(Res.string.tracking_list))
                var lists by remember { mutableStateOf(false) }
                Column {
                    OutlinedButton({ lists = true }, Modifier.fillMaxWidth()) {
                        Icon(row.status.icon, null, Modifier.size(ButtonDefaults.IconSize))
                        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                        Text(trackStatusLabel(row.status, row.type), Modifier.weight(1f))
                        Icon(Icons.Default.ArrowDropDown, null)
                    }
                    DropdownMenu(lists, { lists = false }) {
                        TrackStatus.entries.forEach { s ->
                            DropdownMenuItem({ Text(trackStatusLabel(s, row.type)) }, { row = row.withStatus(s, today); lists = false }, leadingIcon = { Icon(s.icon, null) })
                        }
                    }
                }
                Label(stringResource(Res.string.tracking_score))
                ScoreInput(row.score, scale) { row = row.copy(score = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    DateField(stringResource(Res.string.tracking_started), row.startedOn, Modifier.weight(1f), { picking = true }) { row = row.copy(startedOn = null) }
                    DateField(stringResource(Res.string.tracking_finished), row.finishedOn, Modifier.weight(1f), { picking = false }) { row = row.copy(finishedOn = null) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.tracking_repeats), Modifier.weight(1f))
                    IconButton({ row = row.copy(repeats = (row.repeats - 1).coerceAtLeast(0)) }, enabled = row.repeats > 0) { Icon(Icons.Default.Remove, "-") }
                    Text(row.repeats.toString(), style = MaterialTheme.typography.titleMedium)
                    IconButton({ row = row.copy(repeats = row.repeats + 1) }) { Icon(Icons.Default.Add, "+") }
                }
                OutlinedTextField(row.notes, { row = row.copy(notes = it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(Res.string.tracking_notes)) }, minLines = 2)
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.tracking_follow))
                        Text(stringResource(Res.string.tracking_follow_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(follow, { follow = it })
                }
                Text(stringResource(Res.string.tracking_rules), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton({ onSave(row, follow); onDismiss() }) { Text(stringResource(Res.string.common_save)) } },
        dismissButton = {
            Row {
                if (onRemove != null) TextButton(onRemove) { Text(stringResource(Res.string.tracking_remove)) }
                TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) }
            }
        },
    )
    picking?.let { started ->
        DatePick((if (started) row.startedOn else row.finishedOn) ?: today, { picking = null }) { d ->
            row = if (started) row.copy(startedOn = d) else row.copy(finishedOn = d)
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)

/** Scales of up to ten steps are chips; the finer ones a slider. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScoreInput(score: Int?, scale: ScoreScale, onChange: (Int?) -> Unit) {
    if (scale.steps.size <= 10) return FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        FilterChip(score == null, { onChange(null) }, { Text(stringResource(Res.string.tracking_no_score)) })
        scale.steps.forEach { step ->
            val on = score != null && scale.snap(score) == step
            FilterChip(on, { onChange(if (on) null else step) }, { Text(scoreText(step, scale)) }, Modifier.semantics { contentDescription = "${scale.format(step)}" })
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            (score ?: 0).toFloat(), { v -> onChange(v.roundToInt().takeIf { it > 0 }) }, Modifier.weight(1f),
            valueRange = 0f..100f, steps = 99,
        )
        Text(score?.let { scale.format(it) } ?: stringResource(Res.string.tracking_no_score), Modifier.padding(start = Spacing.sm).width(72.dp))
    }
}

@Composable
private fun DateField(label: String, value: String?, modifier: Modifier, onPick: () -> Unit, onClear: () -> Unit) {
    Column(modifier) {
        Label(label)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onPick, Modifier.weight(1f)) { Text(value?.let { formatDate(it) } ?: stringResource(Res.string.tracking_date_none), maxLines = 1) }
            if (value != null) IconButton(onClear) { Icon(Icons.Default.Close, stringResource(Res.string.common_clear)) }
        }
    }
}

private fun formatDate(iso: String): String =
    runCatching { LocalDate.parse(iso).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }.getOrDefault(iso)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePick(initial: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    // why: the picker works in UTC millis of the day's start, so the ISO date converts at UTC both ways
    val millis = runCatching { LocalDate.parse(initial).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
    val state = rememberDatePickerState(initialSelectedDateMillis = millis)
    DatePickerDialog(
        onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                onDismiss()
            }) { Text(stringResource(Res.string.common_done)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_cancel)) } },
    ) { DatePicker(state) }
}
