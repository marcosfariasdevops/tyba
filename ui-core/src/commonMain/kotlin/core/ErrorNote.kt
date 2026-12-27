package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_copy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_details
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_details_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import org.jetbrains.compose.resources.stringResource

private const val SUMMARY_LINES = 2

/** The first line of an error's [text], the part a person reads; the rest is for Details. */
fun errorSummary(text: String): String = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: text

/**
 * A failure in a settings list: [summary] in at most two lines, then Details, which opens the [full] text, selectable and with Copy, in the
 * adaptive dialog, and Try again when [onRetry] is given. Tagged [tag]; its Details and Try again are "[tag]-details" and "[tag]-retry".
 */
@Composable
fun ErrorNote(full: String, summary: String = errorSummary(full), onRetry: (() -> Unit)? = null, tag: String = "error-note") {
    var details by remember { mutableStateOf(false) }
    Column(Modifier.groupTile().testTag(tag).padding(start = TileInset, end = Spacing.sm, top = Spacing.md)) {
        Text(summary, Modifier.padding(end = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, maxLines = SUMMARY_LINES, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            TextButton({ details = true }, Modifier.testTag("$tag-details")) { Text(stringResource(CoreRes.string.error_details)) }
            if (onRetry != null) TextButton(onRetry, Modifier.testTag("$tag-retry")) { Text(stringResource(CoreRes.string.error_try_again)) }
        }
    }
    if (details) {
        ErrorDetailsDialog(full, tag) { details = false }
    }
}

/** Details for the [full] text of an error whose [errorSummary] alone is shown; nothing when that is all of it. Tagged "[tag]-details". */
@Composable
fun ErrorDetailsButton(full: String, tag: String) {
    if (errorSummary(full) == full.trim()) return
    var details by remember { mutableStateOf(false) }
    TextButton({ details = true }, Modifier.testTag("$tag-details")) { Text(stringResource(CoreRes.string.error_details)) }
    if (details) ErrorDetailsDialog(full, tag) { details = false }
}

/** Adaptive dialog displaying the full [full] error text with a Copy action, tagged `$tag-dialog` and `$tag-copy`. */
@Composable
fun ErrorDetailsDialog(full: String, tag: String, onDismiss: () -> Unit) {
    val copy = rememberTextCopier()
    AdaptiveDialog(
        stringResource(CoreRes.string.error_details_title),
        onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_close)) } },
        dismissButton = { TextButton({ copy(full) }, Modifier.testTag("$tag-copy")) { Text(stringResource(CoreRes.string.error_copy)) } },
        tag = "$tag-dialog",
    ) {
        SelectionContainer(Modifier.verticalScroll(rememberScrollState())) { Text(full, style = MaterialTheme.typography.bodyMedium) }
    }
}
