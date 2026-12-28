package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwSwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_apply
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_reset
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_view_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.filter_view_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The filter editor of a list below the expanded width class (docs/ui.md): Material's modal bottom sheet with the default drag handle and width around the
 * [EditorBody]. Edits are staged: Apply commits them; Cancel, the close button, Back, Escape and the scrim discard them. A dismissal finishes the hide before the
 * caller removes the sheet, so its slide-out is not cut off. [tap] is what a tap on a value does, set by [onTap], and [tag] names the list in the test tags.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterEditorSheet(
    tag: String,
    tap: Polarity,
    onTap: (Polarity) -> Unit,
    onApply: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    intro: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val coroutineScope = rememberCoroutineScope()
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
    ModalBottomSheet(
        onDismissRequest = { hide(onCancel) },
        modifier = modifier.testTag("$tag-filter-sheet"),
        sheetState = sheetState,
    ) {
        EditorBody(tag, tap, onTap, { hide(onApply) }, onReset, { hide(onCancel) }, Modifier.weight(1f, fill = false), bottom = Spacing.xl, intro = intro, content = content)
    }
}

/**
 * The filter editor of a list from the expanded width class (docs/ui.md), the supporting pane of the list's side-pane scaffold while open: the same
 * [EditorBody] as the sheet. [margin] and [shape] set the panel in its pane, [tap] is what a tap on a value does, set by [onTap], and [tag] names the list in the
 * test tags.
 */
@Composable
fun FilterEditorPane(
    tag: String,
    tap: Polarity,
    onTap: (Polarity) -> Unit,
    onApply: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    margin: PaddingValues = PaddingValues(end = LocalGridMargin.current, bottom = Spacing.lg),
    shape: Shape = MaterialTheme.shapes.extraLarge,
    intro: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BackHandler(onBack = onCancel)
    Surface(modifier.fillMaxSize().padding(margin), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        EditorBody(tag, tap, onTap, onApply, onReset, onCancel, Modifier.fillMaxSize().padding(top = Spacing.md), fill = true, intro = intro, content = content)
    }
}

/**
 * What both editors hold: the title with the close button, the SFW mode switch, the switch that says what a tap does, the scrolling [content] and the staged buttons over the
 * [bottom] margin. Only a window with little height scrolls the title and the switch away with the content. [fill] takes the whole height, with a scrollbar.
 * [intro] is what a list sets besides its filters: it comes first, the title names both, and the filters start under a heading of their own.
 */
@Composable
private fun EditorBody(
    tag: String,
    tap: Polarity,
    onTap: (Polarity) -> Unit,
    onApply: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    bottom: Dp = Spacing.lg,
    intro: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val focus = remember { FocusRequester() }
    val pinned = LocalShell.current.window.windowSizeClass.isHeightAtLeastBreakpoint(WindowSizeClass.HEIGHT_DP_MEDIUM_LOWER_BOUND)
    SideEffect(Unit) { focus.requestFocus() }
    Column(
        modifier.fillMaxWidth().focusRequester(focus).focusable().onPreviewKeyEvent { e ->
            val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
            if (escape) onCancel()
            escape
        },
    ) {
        val header: @Composable () -> Unit = {
            EditorTitle(tag, stringResource(if (intro == null) CoreRes.string.filter_title else CoreRes.string.filter_view_title), stringResource(if (intro == null) CoreRes.string.filter_close else CoreRes.string.filter_view_close), onCancel)
            SfwSwitchRow(Modifier.padding(start = EditorMargin, top = Spacing.sm, end = EditorMargin))
            if (intro == null) FilterTapSwitch(tap, tag, onTap, Modifier.padding(start = EditorMargin, top = Spacing.sm, end = EditorMargin))
        }
        if (pinned) header()
        Box(Modifier.fillMaxWidth().weight(1f, fill)) {
            Column(Modifier.fillMaxWidth().verticalScroll(scroll)) {
                if (!pinned) header()
                Column(Modifier.padding(start = EditorMargin, top = Spacing.sm, end = EditorMargin, bottom = Spacing.sm)) {
                    if (intro != null) {
                        intro()
                        EditorHeading(stringResource(CoreRes.string.filter_title))
                        FilterTapSwitch(tap, tag, onTap)
                    }
                    content()
                }
            }
            if (fill) ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
        EditorButtons(tag, onCancel, onReset, onApply, Modifier.padding(start = Spacing.md, top = Spacing.sm, end = EditorMargin, bottom = bottom))
    }
}

/** The heading of one part of an editor that sets more than filters. */
@Composable
fun EditorHeading(text: String) = Text(text, Modifier.padding(top = Spacing.md, bottom = Spacing.sm).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@Composable
private fun EditorTitle(tag: String, title: String, closeLabel: String, onCancel: () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = EditorMargin, end = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
    Text(
        title,
        Modifier.weight(1f).semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Tip(closeLabel) {
        IconButton(onClick = onCancel, modifier = Modifier.testTag("$tag-filter-close")) {
            Icon(Icons.Default.Close, closeLabel)
        }
    }
}

/** The editor's own actions: Cancel discards the draft, Reset empties it and Apply, the filled one that takes the width left, commits it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorButtons(tag: String, onCancel: () -> Unit, onReset: () -> Unit, onApply: () -> Unit, modifier: Modifier = Modifier) {
    // why: three labels at a large font are wider than a phone, so the last ones wrap under the first instead of being cut
    FlowRow(modifier.fillMaxWidth(), itemVerticalAlignment = Alignment.CenterVertically) {
        TextButton(onCancel, Modifier.testTag("$tag-filter-cancel")) { Text(stringResource(CoreRes.string.common_cancel)) }
        TextButton(onReset, Modifier.testTag("$tag-filter-reset")) { Text(stringResource(CoreRes.string.filter_reset)) }
        Button(onApply, Modifier.weight(1f).padding(start = Spacing.sm).heightIn(min = 48.dp).testTag("$tag-filter-apply")) { Text(stringResource(CoreRes.string.filter_apply)) }
    }
}

private val EditorMargin = 20.dp
