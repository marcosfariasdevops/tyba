package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.SentimentDissatisfied
import androidx.compose.material.icons.outlined.SentimentNeutral
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_following
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_add_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_date_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_finished
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_follow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_follow_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_list
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_no_score
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_notes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_progress_of
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_repeats
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_repeats_less
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_repeats_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_score
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_started
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_add_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tag_remove
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tags
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_word_1
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_word_10
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_word_2
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_word_3
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_word_4
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_word_5
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_word_6
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_word_7
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_word_8
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_word_9
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** docs/library.md: the series page's one library button. Not tracked and not followed: Add to library; otherwise the state, as "Watching · 3/12 · Following". */
@Composable
internal fun LibraryButton(tracked: TrackedWork?, followed: Boolean, enabled: Boolean, onClick: () -> Unit) {
    if (tracked == null && !followed) {
        return FilledTonalButton(onClick, enabled = enabled) {
            Icon(Icons.Outlined.LibraryAdd, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.tracking_add))
        }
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
 * docs/library.md, #147: the library editor, a dialog on a wide window and a full-height sheet on a compact one. The work under a banner of its
 * poster, the list as a menu, the score as a slider in the scale's steps, then dates, times again and notes as list items, and Follow.
 * The fields scroll; the actions stay pinned under them. [onSave] gets the edited row and whether to follow. [tags]: every tag in use, offered when adding one (docs/backup.md).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryDialog(
    start: TrackedWork,
    isNew: Boolean,
    followed: Boolean,
    canFollow: Boolean = true,
    scale: ScoreScale,
    today: String,
    tags: List<String>,
    onSave: (TrackedWork, follow: Boolean) -> Unit,
    onRemove: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var row by remember { mutableStateOf(start) }
    var follow by remember { mutableStateOf(canFollow && (followed || isNew)) }
    var picking by remember { mutableStateOf<Boolean?>(null) }
    val body: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            EditorBanner(row)
            Column(Modifier.padding(horizontal = Spacing.xl).padding(top = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                StatusField(row) { row = row.withStatus(it, today) }
                Spacer(Modifier.height(Spacing.sm))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.tracking_score), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (row.score != null) TextButton({ row = row.copy(score = null) }) { Text(stringResource(CoreRes.string.common_clear)) }
                }
                ScoreReadout(row.score, scale)
                ScoreSlider(row.score, scale) { row = row.copy(score = it) }
                Spacer(Modifier.height(Spacing.sm))
                TagsField(row, tags) { row = it }
            }
            Spacer(Modifier.height(Spacing.sm))
            DetailItems(row, { picking = it }) { row = it }
            HorizontalDivider()
            if (canFollow) {
                ListItem(
                    { Text(stringResource(Res.string.tracking_follow)) },
                    Modifier.toggleable(follow, role = Role.Switch) { follow = it }.padding(horizontal = Spacing.sm),
                    supportingContent = { Text(stringResource(Res.string.tracking_follow_hint)) },
                    leadingContent = { Icon(Icons.Outlined.NotificationsActive, null) },
                    trailingContent = { Switch(follow, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            if (onRemove != null) TextButton(onRemove) { Text(stringResource(Res.string.tracking_remove), color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.weight(1f))
            TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) }
            TextButton({
                onSave(row, follow)
                onDismiss()
            }) { Text(stringResource(CoreRes.string.common_save)) }
        }
    }
    // why: the editor has a full-bleed banner and its own pinned actions, so it takes the custom-content dialog
    AdaptiveDialog(onDismiss, fullSheet = true, tag = "tracking-dialog") { body() }
    picking?.let { started ->
        DatePick((if (started) row.startedOn else row.finishedOn) ?: today, { picking = null }) { d ->
            row = if (started) row.copy(startedOn = d) else row.copy(finishedOn = d)
        }
    }
}

/** The poster blurred behind the work's poster, title and progress. */
@Composable
private fun EditorBanner(row: TrackedWork) {
    val context = LocalPlatformContext.current
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    Box(Modifier.fillMaxWidth().height(148.dp)) {
        row.poster?.let { AsyncImage(sourceImageModel(context, it, row.source), null, Modifier.fillMaxSize().blur(24.dp), contentScale = ContentScale.Crop) }
            ?: Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primaryContainer))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, surface))))
        Row(
            Modifier.align(Alignment.BottomStart).padding(horizontal = Spacing.xl, vertical = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(Modifier.width(72.dp).aspectRatio(CardShape.PORTRAIT.aspect).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                row.poster?.let { AsyncImage(sourceImageModel(context, it, row.source), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(row.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val total = row.total
                Text(
                    if (total != null) stringResource(Res.string.tracking_progress_of, row.progress, total) else row.progressText(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (total != null && total > 0) {
                    LinearProgressIndicator(
                        { (row.progress.toFloat() / total).coerceIn(0f, 1f) },
                        Modifier.fillMaxWidth().height(4.dp),
                        drawStopIndicator = {},
                    )
                }
            }
        }
    }
}

/** The list as an exposed dropdown: a read-only outlined field with the list's icon, its menu holding all six. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StatusField(row: TrackedWork, onPick: (TrackStatus) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(
            trackStatusLabel(row.status, row.type),
            {},
            Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            readOnly = true,
            singleLine = true,
            label = { Text(stringResource(Res.string.tracking_list)) },
            leadingIcon = { Icon(row.status.icon, null) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
        )
        ExposedDropdownMenu(open, { open = false }) {
            TrackStatus.entries.forEach { s ->
                DropdownMenuItem(
                    { Text(trackStatusLabel(s, row.type)) },
                    {
                        onPick(s)
                        open = false
                    },
                    leadingIcon = { Icon(s.icon, null) },
                    trailingIcon = { if (s == row.status) Icon(Icons.Default.Check, null) },
                )
            }
        }
    }
}

/**
 * docs/backup.md: the work's tags as input chips, each with a remove button, a field that adds a tag on Enter, and the tags in use that match it as suggestions.
 * A typed tag that differs from one in use only by case takes that one's spelling.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsField(row: TrackedWork, known: List<String>, onChange: (TrackedWork) -> Unit) {
    var text by remember { mutableStateOf("") }
    val mine = row.tagList
    fun add(name: String) {
        val t = name.trim()
        if (t.isEmpty()) return
        onChange(row.withTags(mine + (known.firstOrNull { it.equals(t, ignoreCase = true) } ?: t)))
        text = ""
    }
    Text(stringResource(Res.string.tracking_tags), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (mine.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            mine.forEach { t ->
                val remove = stringResource(Res.string.tracking_tag_remove, t)
                InputChip(
                    true,
                    { onChange(row.withTags(mine - t)) },
                    { Text(t) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.Label, null, Modifier.size(18.dp)) },
                    trailingIcon = { Icon(Icons.Default.Close, remove, Modifier.size(18.dp)) },
                )
            }
        }
    }
    OutlinedTextField(
        text, { text = it.replace("\n", "") }, Modifier.fillMaxWidth().testTag("tag-field"), singleLine = true,
        label = { Text(stringResource(Res.string.tracking_tag_add)) }, supportingText = { Text(stringResource(Res.string.tracking_tag_add_hint)) },
        trailingIcon = { if (text.isNotBlank()) Tip(stringResource(Res.string.tracking_tag_add)) { IconButton({ add(text) }) { Icon(Icons.Default.Add, stringResource(Res.string.tracking_tag_add)) } } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add(text) }),
    )
    val offered = known.filter { it !in mine && it.contains(text.trim(), ignoreCase = true) }.take(12)
    if (offered.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            offered.forEach { t -> SuggestionChip({ add(t) }, { Text(t) }) }
        }
    }
}

/** The score large, in the scale's terms, with its word; or "No score". */
@Composable
private fun ScoreReadout(score: Int?, scale: ScoreScale) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        if (score == null) return@Row Text(stringResource(Res.string.tracking_no_score), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(scoreText(score, scale), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        scale.outOf?.let { Text(it, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text(stringResource(scoreWord(score)), Modifier.padding(start = Spacing.sm, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
    }
}

private val ScoreScale.outOf: String? get() = when (this) {
    ScoreScale.POINT_10, ScoreScale.POINT_10_DECIMAL -> "/10"
    ScoreScale.POINT_100 -> "/100"
    ScoreScale.STARS_5, ScoreScale.FACES_3 -> null
}

// why: MyAnimeList's ten words, read from the score rounded to tens, so every scale gets one
private val scoreWords = listOf(
    Res.string.tracking_word_1, Res.string.tracking_word_2, Res.string.tracking_word_3, Res.string.tracking_word_4, Res.string.tracking_word_5,
    Res.string.tracking_word_6, Res.string.tracking_word_7, Res.string.tracking_word_8, Res.string.tracking_word_9, Res.string.tracking_word_10,
)

private fun scoreWord(score: Int) = scoreWords[((score + 5) / 10).coerceIn(1, 10) - 1]

/**
 * A slider in the scale's own steps, its left end "no score"; up to ten steps get their numbers under it.
 * Three faces are a segmented button instead, as three stops on a slider read as nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScoreSlider(score: Int?, scale: ScoreScale, onChange: (Int?) -> Unit) {
    if (scale == ScoreScale.FACES_3) {
        val faces = listOf(Icons.Outlined.SentimentDissatisfied, Icons.Outlined.SentimentNeutral, Icons.Outlined.SentimentSatisfied)
        return SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            scale.steps.forEachIndexed { i, step ->
                val on = score != null && scale.snap(score) == step
                SegmentedButton(on, { onChange(if (on) null else step) }, SegmentedButtonDefaults.itemShape(i, scale.steps.size), icon = {}) {
                    Icon(faces[i], scale.format(step))
                }
            }
        }
    }
    val unit = when (scale) {
        ScoreScale.POINT_10 -> 10
        ScoreScale.STARS_5 -> 20
        else -> 1
    }
    val max = 100 / unit
    val value = score?.let { scale.snap(it) / unit } ?: 0
    val label = stringResource(Res.string.tracking_score)
    Slider(
        value.toFloat(),
        { v -> onChange((v.roundToInt() * unit).takeIf { it > 0 }) },
        Modifier.fillMaxWidth().testTag("score-slider").semantics { contentDescription = label },
        valueRange = 0f..max.toFloat(),
        steps = max - 1,
    )
    if (max <= 10) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp).clearAndSetSemantics {}) {
            for (i in 0..max) {
                Text(
                    if (i == 0) "–" else i.toString(),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = if (score != null && i == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Started, finished, times again and notes as Material list items; a date opens the picker, notes open a field under their item. */
@Composable
private fun DetailItems(row: TrackedWork, onPickDate: (started: Boolean) -> Unit, onChange: (TrackedWork) -> Unit) {
    val none = stringResource(Res.string.tracking_date_none)
    val clear = stringResource(CoreRes.string.common_clear)
    val colors = ListItemDefaults.colors(containerColor = Color.Transparent)

    @Composable
    fun date(label: String, value: String?, icon: ImageVector, started: Boolean, wipe: () -> Unit) = ListItem(
        { Text(label) },
        Modifier.clickable { onPickDate(started) }.padding(horizontal = Spacing.sm),
        supportingContent = { Text(value?.let { formatDate(it) } ?: none) },
        leadingContent = { Icon(icon, null) },
        trailingContent = { if (value != null) Tip(clear) { IconButton(wipe) { Icon(Icons.Default.Close, clear) } } },
        colors = colors,
    )
    date(stringResource(Res.string.tracking_started), row.startedOn, Icons.Outlined.Event, true) { onChange(row.copy(startedOn = null)) }
    date(stringResource(Res.string.tracking_finished), row.finishedOn, Icons.Outlined.EventAvailable, false) { onChange(row.copy(finishedOn = null)) }
    ListItem(
        { Text(stringResource(Res.string.tracking_repeats)) },
        Modifier.padding(horizontal = Spacing.sm),
        leadingContent = { Icon(Icons.Outlined.Replay, null) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                FilledTonalIconButton({ onChange(row.copy(repeats = (row.repeats - 1).coerceAtLeast(0))) }, Modifier.size(IconButtonDefaults.extraSmallContainerSize()), enabled = row.repeats > 0) {
                    Icon(Icons.Default.Remove, stringResource(Res.string.tracking_repeats_less))
                }
                Text(row.repeats.toString(), Modifier.width(24.dp), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                FilledTonalIconButton({ onChange(row.copy(repeats = row.repeats + 1)) }, Modifier.size(IconButtonDefaults.extraSmallContainerSize())) {
                    Icon(Icons.Default.Add, stringResource(Res.string.tracking_repeats_more))
                }
            }
        },
        colors = colors,
    )
    var notes by remember { mutableStateOf(row.notes.isNotEmpty()) }
    ListItem(
        { Text(stringResource(Res.string.tracking_notes)) },
        Modifier.clickable { notes = !notes }.padding(horizontal = Spacing.sm),
        supportingContent = if (notes) {
            null
        } else {
            { Text(row.notes.ifEmpty { stringResource(Res.string.tracking_add_note) }, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        leadingContent = { Icon(Icons.Outlined.EditNote, null) },
        colors = colors,
    )
    AnimatedVisibility(notes) {
        OutlinedTextField(
            row.notes,
            { onChange(row.copy(notes = it)) },
            Modifier.fillMaxWidth().padding(horizontal = Spacing.xl).padding(bottom = Spacing.sm),
            label = { Text(stringResource(Res.string.tracking_notes)) },
            minLines = 3,
        )
    }
}

private fun formatDate(iso: String): String = runCatching { localizedDate(LocalDate.parse(iso), TextLength.MEDIUM) }.getOrDefault(iso)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePick(initial: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    // why: the picker works in UTC millis of the day's start, so the ISO date converts at UTC both ways
    val millis = runCatching { LocalDate.parse(initial).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }.getOrNull()
    val state = rememberDatePickerState(initialSelectedDateMillis = millis)
    DatePickerDialog(
        onDismiss,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onPick(localDateOf(it, TimeZone.UTC).toString()) }
                onDismiss()
            }) { Text(stringResource(CoreRes.string.common_done)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    ) { DatePicker(state) }
}
