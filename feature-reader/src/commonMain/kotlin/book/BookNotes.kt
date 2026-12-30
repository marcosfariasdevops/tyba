package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.write
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_note_add
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_note_edit
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_note_remove
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_note_text
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_notes_empty
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_notes_export
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_notes_export_saved
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookAnnotationExportEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.annotationExportJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.annotationExportMarkdown
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BookHighlight
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.VoiceTextField
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import kotlinx.coroutines.launch
import okio.IOException
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

// why: Android and the JVM throw a platform-specific exception for a denied write, which common code cannot name
internal expect fun isSecurityFailure(error: Throwable): Boolean

enum class BookNotesFormat(val label: String, val extension: String) {
    MARKDOWN("Markdown", "md"),
    JSON("JSON", "json"),
}

@Composable
fun rememberBookNotesSaver(): (BookNotesFormat, List<BookAnnotationExportEntry>) -> Unit {
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    var pending by remember { mutableStateOf<Pair<BookNotesFormat, List<BookAnnotationExportEntry>>?>(null) }
    val saver = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { file ->
        val export = pending
        pending = null
        if (file != null && export != null) {
            scope.launch {
                val (format, entries) = export
                val content = when (format) {
                    BookNotesFormat.MARKDOWN -> annotationExportMarkdown(entries)
                    BookNotesFormat.JSON -> annotationExportJson(entries)
                }
                val written = runCatchingExceptions { file.write(content.encodeToByteArray()) }
                val error = written.exceptionOrNull()
                if (error == null) {
                    notices.show(getString(ReaderRes.string.book_notes_export_saved))
                } else {
                    if (error !is IOException && !isSecurityFailure(error)) throw error
                    notices.show(getString(CoreRes.string.common_failed, error.message.orEmpty()))
                }
            }
        }
    }
    return { format, entries ->
        if (pending == null) {
            pending = format to entries
            saver.launch("book-annotations", defaultExtension = format.extension)
        }
    }
}

@Composable
fun BookNotesList(
    highlights: List<BookHighlight>,
    onPick: (BookHighlight) -> Unit,
    onEdit: (BookHighlight) -> Unit,
    onExport: (BookNotesFormat) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier) {
        if (highlights.isEmpty()) {
            item {
                Text(
                    stringResource(ReaderRes.string.book_notes_empty),
                    Modifier.padding(Spacing.gutter),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            item { BookNotesExportMenu(onExport, Modifier.padding(horizontal = Spacing.gutter)) }
            items(highlights, key = { it.id }) { row ->
                ListItem(
                    headlineContent = { Text(row.note ?: row.quote, maxLines = 3, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.clickable { onPick(row) },
                    supportingContent = row.note?.let { { Text(row.quote, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
                    trailingContent = {
                        IconAction(
                            Icons.Default.Edit,
                            stringResource(if (row.note == null) ReaderRes.string.book_note_add else ReaderRes.string.book_note_edit),
                            { onEdit(row) },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun BookNotesExportMenu(onExport: (BookNotesFormat) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { expanded = true }) { Text(stringResource(ReaderRes.string.book_notes_export)) }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            BookNotesFormat.entries.forEach { format ->
                DropdownMenuItem(
                    text = { Text(format.label) },
                    onClick = {
                        expanded = false
                        onExport(format)
                    },
                )
            }
        }
    }
}

@Composable
fun BookNoteEditor(
    highlight: BookHighlight,
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by rememberSaveable(highlight.id) { mutableStateOf(highlight.note.orEmpty()) }
    val note = draft.trim().ifEmpty { null }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(stringResource(if (highlight.note == null) ReaderRes.string.book_note_add else ReaderRes.string.book_note_edit)) },
        text = {
            VoiceTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(ReaderRes.string.book_note_text)) },
                minLines = 3,
                maxLines = 8,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(note) }, enabled = note != highlight.note) {
                Text(stringResource(if (note == null && highlight.note != null) ReaderRes.string.book_note_remove else CoreRes.string.common_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}
