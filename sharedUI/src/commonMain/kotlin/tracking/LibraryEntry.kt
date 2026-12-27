package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HeaderButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_finished
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_list
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_notes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_repeats
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_score
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_started
import org.jetbrains.compose.resources.stringResource

/** The library entry [work] in a work's About (docs/library.md): its list, score, dates and notes, each only when set, and the way to edit them. Its progress is the page's own. */
@Composable
internal fun LibraryEntry(work: TrackedWork, scale: ScoreScale, onEdit: () -> Unit) = Column(Modifier.testTag("library-entry")) {
    EntryFact(stringResource(Res.string.tracking_list), trackStatusLabel(work.status, work.type))
    work.score?.let { EntryFact(stringResource(Res.string.tracking_score), scoreText(it, scale) + scale.outOf.orEmpty()) }
    work.startedOn?.let { EntryFact(stringResource(Res.string.tracking_started), formatDate(it)) }
    work.finishedOn?.let { EntryFact(stringResource(Res.string.tracking_finished), formatDate(it)) }
    if (work.repeats > 0) EntryFact(stringResource(Res.string.tracking_repeats), work.repeats.toString())
    if (work.notes.isNotBlank()) EntryFact(stringResource(Res.string.tracking_notes), work.notes)
    HeaderButton(Icons.Outlined.EditNote, stringResource(Res.string.tracking_edit), onEdit)
}

@Composable
private fun EntryFact(label: String, value: String) = Row(
    // why: a label and its value are one stop for a screen reader, as the facts above them are
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = Spacing.xs),
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
) {
    Text(label, Modifier.weight(2f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, Modifier.weight(3f), style = MaterialTheme.typography.bodyMedium)
}
