package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_apply
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_reset
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The Feed's filter editor below the expanded width class (docs/ui.md): Material's modal bottom sheet with the default drag handle and
 * width, a title, the scrolling panel and the pinned Cancel, Reset and Apply buttons. Edits are staged: Apply commits them; Cancel, Back,
 * Escape and the scrim discard them. A dismissal finishes the hide before the caller removes the sheet, so its slide-out is not cut off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedFilterSheet(
    scope: LibraryScope,
    narrowing: FeedNarrowing,
    showTypes: Boolean,
    frequencies: List<UploadFrequency>,
    onInspect: (ChipInspect) -> Unit,
    onChange: (FeedFilter) -> Unit,
    onApply: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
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
        modifier = Modifier.testTag("feed-filter-sheet"),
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
                stringResource(Res.string.feed_filter),
                Modifier.fillMaxWidth().padding(bottom = Spacing.sm).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = Spacing.xs),
            ) {
                FeedFilterPanel(scope, narrowing, showTypes, frequencies, onInspect, onChange)
            }
            EditorButtons({ hide(onCancel) }, onReset, { hide(onApply) }, Modifier.padding(vertical = Spacing.md))
        }
    }
}

/**
 * The Feed's filter editor from the expanded width class (docs/ui.md), the supporting pane of the Feed's side-pane scaffold in place of
 * the highlights pane while open: a header title with the close action, the scrolling panel and the same staged buttons as the sheet.
 */
@Composable
internal fun FeedFilterPane(
    scope: LibraryScope,
    narrowing: FeedNarrowing,
    showTypes: Boolean,
    frequencies: List<UploadFrequency>,
    onInspect: (ChipInspect) -> Unit,
    onChange: (FeedFilter) -> Unit,
    onApply: () -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
) {
    val scroll = rememberScrollState()
    val focus = remember { FocusRequester() }
    val closeLabel = stringResource(Res.string.feed_filter_close)
    BackHandler(onBack = onCancel)
    SideEffect(Unit) { focus.requestFocus() }
    Surface(
        Modifier.fillMaxSize().padding(end = LocalGridMargin.current, bottom = Spacing.lg)
            .focusRequester(focus).focusable().onPreviewKeyEvent { e ->
                val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                if (escape) onCancel()
                escape
            },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = Spacing.md, end = Spacing.xs, top = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(Res.string.feed_filter),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Tip(closeLabel) {
                    IconButton(onClick = onCancel, modifier = Modifier.testTag("feed-filter-close")) {
                        Icon(Icons.Default.Close, closeLabel)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Spacing.md).padding(bottom = Spacing.sm),
                ) {
                    FeedFilterPanel(scope, narrowing, showTypes, frequencies, onInspect, onChange)
                }
                ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
            EditorButtons(onCancel, onReset, onApply, Modifier.padding(Spacing.md))
        }
    }
}

/** The editor's own actions: Cancel discards the draft, Reset empties it and Apply, the filled one, commits it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorButtons(onCancel: () -> Unit, onReset: () -> Unit, onApply: () -> Unit, modifier: Modifier = Modifier) {
    // why: three labels at a large font are wider than a phone, so the last ones wrap under the first instead of being cut
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
        TextButton(onCancel, Modifier.testTag("feed-filter-cancel")) { Text(stringResource(CoreRes.string.common_cancel)) }
        TextButton(onReset, Modifier.testTag("feed-filter-reset")) { Text(stringResource(Res.string.feed_filter_reset)) }
        Button(onApply, Modifier.testTag("feed-filter-apply")) { Text(stringResource(Res.string.feed_filter_apply)) }
    }
}
