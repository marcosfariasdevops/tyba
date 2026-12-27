package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_note_open
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_note_title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookNoteSheet(text: String, onOpen: () -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismiss, sheetState = sheet, modifier = Modifier.testTag("book-note-sheet")) {
        LazyColumn(
            Modifier.fillMaxWidth().padding(horizontal = Spacing.gutter),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item {
                Text(stringResource(ReaderRes.string.book_note_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
            item { Text(text, style = MaterialTheme.typography.bodyLarge) }
            item { TextButton(onOpen) { Text(stringResource(ReaderRes.string.book_note_open)) } }
        }
    }
}
