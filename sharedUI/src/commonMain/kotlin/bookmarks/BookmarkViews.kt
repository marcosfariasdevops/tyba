package io.gitlab.marcosfariasdev.tyba.sharedui.bookmarks

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BOOKMARK_NOTE_MAX
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.bookPercent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Bookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.OpensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.opensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_no_note
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_note
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_row_percent
import io.gitlab.marcosfariasdev.tyba.uicore.resources.bookmarks_go
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_page_n
import org.jetbrains.compose.resources.stringResource

/** A small dialog for a bookmark's note; saving with the note empty is allowed, so a bookmark is one tap. */
@Composable
internal fun BookmarkNoteDialog(title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var note by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    val save = {
        onDismiss()
        onSave(note)
    }
    DisposableEffect(Unit) {
        focus.requestFocus()
        onDispose {}
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                note,
                { note = it.take(BOOKMARK_NOTE_MAX) },
                Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text(stringResource(Res.string.bookmarks_note)) },
                maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
        },
        confirmButton = { ConfirmButton(stringResource(CoreRes.string.common_save), Icons.Default.Check, save) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

/** One bookmark: its time, its note, and edit and delete; tapping the row goes there. */
@Composable
internal fun BookmarkRow(b: Bookmark, onGo: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val go = stringResource(CoreRes.string.bookmarks_go)
    ListItem(
        headlineContent = {
            Text(
                b.note ?: stringResource(Res.string.bookmarks_no_note),
                color = if (b.note == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier.fillMaxWidth().clickable(onClickLabel = go, role = Role.Button, onClick = onGo),
        leadingContent = {
            Text(
                bookmarkSpot(b),
                Modifier.clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.Default.Edit, stringResource(Res.string.bookmarks_edit), onEdit)
                IconAction(Icons.Default.Delete, stringResource(Res.string.bookmarks_delete), onDelete)
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

/** Where a bookmark is: its time in a video or song, the page it was made on in a comic chapter, how far into the book (docs/reader.md). */
@Composable
internal fun bookmarkSpot(b: Bookmark): String = when {
    b.type.opensIn == OpensIn.BOOK -> stringResource(CoreRes.string.book_row_percent, b.bookPercent)
    b.type.readable -> stringResource(CoreRes.string.reader_page_n, b.positionMillis.toInt() + 1)
    else -> formatTime(b.positionMillis)
}
