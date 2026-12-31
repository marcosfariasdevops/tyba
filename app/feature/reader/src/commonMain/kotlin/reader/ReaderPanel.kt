package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navEnter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.navExit
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import kotlinx.coroutines.launch

/** What a side panel takes from the window's trailing edge, the margin beside it included. */
private val PANEL_SPACE = Sizes.sidePanel + Spacing.lg

/** The room an open [ReaderPanel] takes from the reader's bars, which stand beside it: none where it is a bottom sheet, which covers them. */
@Composable
@ReadOnlyComposable
internal fun panelSpace(open: Boolean): Dp = if (open && panelIsBeside()) PANEL_SPACE else 0.dp

// why: beside the panel the bars keep a medium window's width, under which their pills would not hold their actions
@Composable
@ReadOnlyComposable
private fun panelIsBeside(): Boolean = paneSizeClass(readerWidth() - PANEL_SPACE).atLeastMedium

/**
 * A reader's settings, contents or chapters under a [title]: a side panel over the page's trailing edge where the window has room for it, which leaves the page
 * in sight and in use, else a bottom sheet, either of them tagged [tag]. [content] gets a function that closes the panel, calls [onDismiss], and then what it is given.
 */
@Composable
internal fun ReaderPanel(
    title: String,
    closeLabel: String,
    onDismiss: () -> Unit,
    tag: String,
    content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit,
) = if (panelIsBeside()) SidePanel(title, closeLabel, onDismiss, tag, content) else SheetPanel(title, closeLabel, onDismiss, tag, content)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetPanel(title: String, closeLabel: String, onDismiss: () -> Unit, tag: String, content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit) {
    // why: half open, the sheet hides most of what it holds
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val close: (() -> Unit) -> Unit = { then ->
        scope.launch { sheet.hide() }.invokeOnCompletion {
            onDismiss()
            then()
        }
    }
    ModalBottomSheet(onDismiss, Modifier.testTag(tag), sheetState = sheet) {
        // why: a desktop sheet has no back gesture and grows past the middle of the window, so it gets its own close button
        PanelTitle(title, closeLabel, Modifier.padding(horizontal = Spacing.gutter)) { close {} }
        content(close)
    }
}

@Composable
private fun SidePanel(title: String, closeLabel: String, onDismiss: () -> Unit, tag: String, content: @Composable ColumnScope.(close: (then: () -> Unit) -> Unit) -> Unit) {
    val shown = remember { MutableTransitionState(false).apply { targetState = true } }
    var closed by remember { mutableStateOf<(() -> Unit)?>(null) }
    val close: (() -> Unit) -> Unit = { then ->
        closed = then
        shown.targetState = false
    }
    val focus = remember { FocusRequester() }
    var takesFocus by remember { mutableStateOf(false) }
    val reduce = reduceMotion()
    val then = closed
    if (then != null && shown.isIdle && !shown.currentState) {
        SideEffect(then) {
            onDismiss()
            then()
        }
    }
    BackHandler { close {} }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(Spacing.lg), contentAlignment = Alignment.CenterEnd) {
        AnimatedVisibility(
            shown,
            enter = if (reduce) navEnter(true) else navEnter(false) + slideInHorizontally { it / 2 },
            exit = if (reduce) navExit(true) else navExit(false) + slideOutHorizontally { it / 2 },
        ) {
            // why: the keys work the panel once it is open, as they do in a sheet; the page takes them back when it closes or is tapped. The panel takes them a frame after it is placed
            LaunchedEffect(focus) {
                withFrameNanos {}
                // why: after a touch on Android a button or tab takes no focus, and with none in the panel the page would keep the keys, its Esc included; so the panel takes it itself
                if (!focus.requestFocus()) {
                    takesFocus = true
                    focus.requestFocus()
                }
            }
            Surface(
                Modifier.testTag(tag).width(Sizes.sidePanel).fillMaxHeight().semantics {
                    paneTitle = title
                    isTraversalGroup = true
                }.onKeyEvent { e ->
                    // why: the page, which has the reader's own Esc, is beside the panel and does not get the keys pressed in it
                    (e.type == KeyEventType.KeyDown && e.key == Key.Escape).also { if (it) close {} }
                }.focusRequester(focus).focusProperties { if (takesFocus) canFocus = true }.focusGroup(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = BAR_SHADOW,
            ) {
                Column {
                    PanelTitle(title, closeLabel, Modifier.padding(start = Spacing.gutter, end = Spacing.sm, top = Spacing.sm)) { close {} }
                    content(close)
                }
            }
        }
    }
}

/** The scrolling settings of a [ReaderPanel], with a scrollbar for the mouse. */
@Composable
internal fun ColumnScope.PanelSettings(content: @Composable ColumnScope.() -> Unit) = Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl), content = content)
    ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd))
}

@Composable
private fun PanelTitle(title: String, closeLabel: String, modifier: Modifier = Modifier, onClose: () -> Unit) = Row(modifier.fillMaxWidth().padding(bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    IconAction(Icons.Default.Close, closeLabel, onClose)
}
