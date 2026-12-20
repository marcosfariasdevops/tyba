package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.LibraryScope
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_clear_filters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_filter_show_results
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The Feed's filter panel below the expanded width class (docs/ui.md): Material's modal bottom sheet with the default drag handle
 * and width, a title, the scrolling panel and a pinned Show results button that hides it. A dismissal finishes the hide before
 * the caller removes the sheet, so its slide-out is not cut off.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedFilterSheet(
    scope: LibraryScope,
    narrowing: FeedNarrowing,
    kind: FeedKind,
    frequencies: List<UploadFrequency>,
    appliedCount: Int,
    onInspect: (ChipInspect) -> Unit,
    onChange: (FeedFilter) -> Unit,
    onClearApplied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val coroutineScope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var closing by remember { mutableStateOf(false) }
    val hide: () -> Unit = {
        if (!closing) {
            closing = true
            coroutineScope.launch {
                // why: the source stays composed while the sheet animates out, then the owner closes it
                sheetState.hide()
                onDismiss()
            }
        }
    }
    BackHandler(onBack = hide)
    LaunchedEffect(Unit) { focus.requestFocus() }
    ModalBottomSheet(
        onDismissRequest = hide,
        modifier = Modifier.testTag("feed-filter-sheet"),
        sheetState = sheetState,
    ) {
        Column(
            Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = Spacing.gutter)
                .focusRequester(focus).focusable().onPreviewKeyEvent { e ->
                    val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                    if (escape) hide()
                    escape
                },
        ) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = Spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    filterPanelTitle(appliedCount),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (appliedCount > 0) {
                    TextButton(onClick = onClearApplied, modifier = Modifier.testTag("feed-filter-clear")) {
                        Text(stringResource(Res.string.feed_clear_filters), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = Spacing.xs),
            ) {
                FeedFilterPanel(scope, narrowing, kind, frequencies, onInspect, onChange)
            }
            Row(
                Modifier.fillMaxWidth().padding(vertical = Spacing.md),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(onClick = hide, modifier = Modifier.testTag("feed-filter-show-results")) {
                    Text(stringResource(Res.string.feed_filter_show_results), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/**
 * The Feed's filter panel from the expanded width class (docs/ui.md), the supporting pane of the Feed's side-pane scaffold
 * in place of the highlights pane while open: a header title with the close action over the scrolling panel body.
 */
@Composable
internal fun FeedFilterPane(
    scope: LibraryScope,
    narrowing: FeedNarrowing,
    kind: FeedKind,
    frequencies: List<UploadFrequency>,
    appliedCount: Int,
    onInspect: (ChipInspect) -> Unit,
    onChange: (FeedFilter) -> Unit,
    onClearApplied: () -> Unit,
    onClose: () -> Unit,
) {
    val scroll = rememberScrollState()
    val focus = remember { FocusRequester() }
    val title = filterPanelTitle(appliedCount)
    val closeLabel = stringResource(Res.string.feed_filter_close)
    BackHandler(onBack = onClose)
    LaunchedEffect(Unit) { focus.requestFocus() }
    Surface(
        Modifier.fillMaxSize().padding(end = LocalGridMargin.current, bottom = Spacing.lg)
            .focusRequester(focus).focusable().onPreviewKeyEvent { e ->
                val escape = e.type == KeyEventType.KeyDown && e.key == Key.Escape
                if (escape) onClose()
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
                    title,
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (appliedCount > 0) {
                    TextButton(onClick = onClearApplied, modifier = Modifier.testTag("feed-filter-clear")) {
                        Text(stringResource(Res.string.feed_clear_filters), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.testTag("feed-filter-close")) {
                    Icon(Icons.Default.Close, closeLabel)
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Spacing.md).padding(bottom = Spacing.sm),
                ) {
                    FeedFilterPanel(scope, narrowing, kind, frequencies, onInspect, onChange)
                }
                ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun filterPanelTitle(appliedCount: Int): String = if (appliedCount > 0) stringResource(Res.string.feed_filter_count, appliedCount) else stringResource(Res.string.feed_filter)
