package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_apply
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_reset
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The filter editor of a list below the expanded width class (docs/ui.md): Material's modal bottom sheet with the default drag handle and width, a title, the
 * scrolling [content] and the pinned Cancel, Reset and Apply buttons. Edits are staged: Apply commits them; Cancel, Back, Escape and the scrim discard them. A
 * dismissal finishes the hide before the caller removes the sheet, so its slide-out is not cut off. [tag] names the list in the test tags.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterEditorSheet(
    tag: String,
    onApply: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val coroutineScope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var closing by remember { mutableStateOf(false) }
    val hide: (() -> Unit) -> Unit = { then ->
        if (!closing) {
            closing = true
            coroutineScope.launch {
                // why: the source stays composed while the sheet animates out, then the owner closes it
                sheetState.hide()
                then()
            }
        }
    }
    BackHandler { hide(onCancel) }
    SideEffect(Unit) { focus.requestFocus() }
    ModalBottomSheet(
        onDismissRequest = { hide(onCancel) },
        modifier = modifier.testTag("$tag-filter-sheet"),
        sheetState = sheetState,
    ) {
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = Spacing.gutter)
                .focusRequester(focus).focusable().onPreviewKeyEvent { e ->
                    val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                    if (escape) hide(onCancel)
                    escape
                },
        ) {
            Text(
                stringResource(CoreRes.string.filter_title),
                Modifier.fillMaxWidth().padding(bottom = Spacing.sm).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = Spacing.xs),
            ) {
                content()
            }
            EditorButtons(tag, { hide(onCancel) }, onReset, { hide(onApply) }, Modifier.padding(vertical = Spacing.md))
        }
    }
}

/**
 * The filter editor of a list from the expanded width class (docs/ui.md), the supporting pane of the list's side-pane scaffold while open: a header title with
 * the close action, the scrolling [content] and the same staged buttons as the sheet. [margin] and [shape] set the panel in its pane. [tag] names the list in the test tags.
 */
@Composable
fun FilterEditorPane(
    tag: String,
    onApply: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    margin: PaddingValues = PaddingValues(end = LocalGridMargin.current, bottom = Spacing.lg),
    shape: Shape = MaterialTheme.shapes.extraLarge,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val focus = remember { FocusRequester() }
    val closeLabel = stringResource(CoreRes.string.filter_close)
    BackHandler(onBack = onCancel)
    SideEffect(Unit) { focus.requestFocus() }
    Surface(
        modifier.fillMaxSize().padding(margin)
            .focusRequester(focus).focusable().onPreviewKeyEvent { e ->
                val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                if (escape) onCancel()
                escape
            },
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = Spacing.md, end = Spacing.xs, top = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(CoreRes.string.filter_title),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Tip(closeLabel) {
                    IconButton(onClick = onCancel, modifier = Modifier.testTag("$tag-filter-close")) {
                        Icon(Icons.Default.Close, closeLabel)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Spacing.md).padding(bottom = Spacing.sm),
                ) {
                    content()
                }
                ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
            EditorButtons(tag, onCancel, onReset, onApply, Modifier.padding(Spacing.md))
        }
    }
}

/** The editor's own actions: Cancel discards the draft, Reset empties it and Apply, the filled one, commits it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorButtons(tag: String, onCancel: () -> Unit, onReset: () -> Unit, onApply: () -> Unit, modifier: Modifier = Modifier) {
    // why: three labels at a large font are wider than a phone, so the last ones wrap under the first instead of being cut
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
        TextButton(onCancel, Modifier.testTag("$tag-filter-cancel")) { Text(stringResource(CoreRes.string.common_cancel)) }
        TextButton(onReset, Modifier.testTag("$tag-filter-reset")) { Text(stringResource(CoreRes.string.filter_reset)) }
        Button(onApply, Modifier.testTag("$tag-filter-apply")) { Text(stringResource(CoreRes.string.filter_apply)) }
    }
}
