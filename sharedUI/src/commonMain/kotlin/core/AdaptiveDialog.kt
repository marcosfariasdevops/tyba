package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/** The tallest a dialog grows before its body scrolls inside it, the title and the actions pinned (docs/ui.md). */
internal val DialogMaxHeight = 560.dp

/** Material's widest basic dialog. */
internal val DialogMaxWidth = 560.dp

/** Whether a dialog opens as a basic dialog (from the medium window class) rather than a bottom sheet (compact) (docs/ui.md). */
@Composable
@ReadOnlyComposable
internal fun dialogFits(): Boolean = LocalShell.current.window.atLeastMedium

/**
 * A dialog with a [title], a pinned [header] (a hint, a search field) and a [body] that scrolls on its own (a LazyColumn, or a Column with
 * verticalScroll): a basic dialog no taller than [DialogMaxHeight] when [wide], else a bottom sheet with the same parts, opened whole (docs/ui.md). The buttons
 * sit at the trailing edge, [confirmButton] last. The dialog's surface is tagged [tag].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
// why: a dialog or a sheet, never both; a window class change moves the content to another window, which keeps no slot state anyway
@Suppress("ContentSlotReused")
internal fun AdaptiveDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    tag: String = "adaptive-dialog",
    wide: Boolean = dialogFits(),
    header: @Composable ColumnScope.() -> Unit = {},
    body: @Composable () -> Unit,
) {
    if (wide) {
        AlertDialog(
            onDismissRequest = onDismiss,
            confirmButton = confirmButton,
            dismissButton = dismissButton,
            modifier = Modifier.testTag(tag).heightIn(max = DialogMaxHeight),
            title = { Text(title, Modifier.semantics { heading() }) },
            text = {
                Column {
                    header()
                    Box(Modifier.weight(1f, fill = false)) { body() }
                }
            },
        )
    } else {
        // why: the buttons sit under the body, so the sheet opens whole, never half open with them below the screen
        ModalBottomSheet(onDismiss, Modifier.testTag(tag), sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
            Column(Modifier.weight(1f, fill = false).padding(horizontal = Spacing.gutter)) {
                Text(title, Modifier.padding(bottom = Spacing.sm).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                header()
                Box(Modifier.weight(1f, fill = false)) { body() }
                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}

/**
 * A dialog whose [content] draws its own title and actions (a full-bleed banner, a grid, steps): Material's custom-content dialog, [DialogMaxWidth]
 * wide and no taller than [DialogMaxHeight], when [wide], else a bottom sheet ([fullSheet] opens it expanded, with no half-open stop). [content]
 * gets the padding its parts take there; a part that scrolls takes `weight(1f, fill = false)` so the cap holds (docs/ui.md).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
// why: a dialog or a sheet, never both; a window class change moves the content to another window, which keeps no slot state anyway
@Suppress("ContentSlotReused")
internal fun AdaptiveDialog(
    onDismiss: () -> Unit,
    wide: Boolean = dialogFits(),
    fullSheet: Boolean = false,
    tag: String = "adaptive-dialog",
    content: @Composable ColumnScope.(padding: Modifier) -> Unit,
) {
    if (wide) {
        BasicAlertDialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(
                Modifier.testTag(tag).width(DialogMaxWidth).heightIn(max = DialogMaxHeight),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) { Column { content(Modifier.padding(Spacing.xl)) } }
        }
    } else {
        ModalBottomSheet(onDismiss, Modifier.testTag(tag), sheetState = rememberBottomSheetState(SheetValue.Hidden, if (fullSheet) setOf(SheetValue.Hidden, SheetValue.Expanded) else setOf(SheetValue.Hidden, SheetValue.PartiallyExpanded, SheetValue.Expanded))) {
            content(Modifier.padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl))
        }
    }
}
