package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.core.library.PrototypeVariant
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

// TODO(#103): prototype of the feed's View button, four overlay variants; delete this file and its call sites in FeedScreen once one is picked

internal enum class FeedViewTab { FILTER, LAYOUT, ACTIONS }

/** What the View overlay shows and does, handed over by the feed so each variant stays a pure view. */
internal class FeedViewSpec(
    val sources: List<String>,
    val installed: List<InstalledExtension>,
    val pickedSources: Set<String>,
    val onToggleSource: (String) -> Unit,
    val hideWatched: Boolean,
    val onHideWatched: (Boolean) -> Unit,
    val density: FeedDensity,
    val widthDp: Int,
    val onDensity: (FeedDensity) -> Unit,
    val refreshing: Boolean,
    val onRefreshAll: () -> Unit,
) {
    /** A dot on the button while the feed is narrowed by a source or by hide watched. */
    val active: Boolean get() = pickedSources.isNotEmpty() || hideWatched
}

@Composable
private fun FeedViewTab.label() = stringResource(
    when (this) {
        FeedViewTab.FILTER -> Res.string.feed_filter
        FeedViewTab.LAYOUT -> Res.string.layout_title
        FeedViewTab.ACTIONS -> Res.string.feed_view_actions
    },
)

@Composable
private fun FeedViewBody(spec: FeedViewSpec, tab: FeedViewTab) {
    Column(Modifier.fillMaxWidth().padding(Spacing.lg).testTag("feed-view-body-${tab.name}")) {
        when (tab) {
            FeedViewTab.FILTER -> {
                SourceChips(spec.sources, spec.installed, spec.pickedSources, spec.onToggleSource)
                Row(
                    Modifier.fillMaxWidth().padding(top = Spacing.md).clip(MaterialTheme.shapes.large)
                        .toggleable(spec.hideWatched, role = Role.Switch, onValueChange = spec.onHideWatched).padding(vertical = Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(Res.string.feed_hide_watched), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(spec.hideWatched, null)
                }
            }
            FeedViewTab.LAYOUT -> LayoutPanel(LayoutScreen.FEED, spec.density, spec.widthDp, spec.onDensity)
            FeedViewTab.ACTIONS -> TextButton(spec.onRefreshAll, Modifier.testTag("feed-view-refresh-all"), enabled = !spec.refreshing) {
                Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                Text(stringResource(Res.string.feed_refresh_all), Modifier.padding(start = Spacing.sm))
            }
        }
    }
}

/** The bar's one View button. A and B also host their popover here, anchored under the button. */
@Composable
internal fun FeedViewButton(variant: PrototypeVariant, spec: FeedViewSpec, open: Boolean, onOpen: (Boolean) -> Unit) {
    val shell = LocalShell.current
    val label = stringResource(Res.string.feed_view)
    Box(Modifier.testTag("feed-view")) {
        BarAction(Icons.Default.Tune, label, { onOpen(!open) }, active = spec.active)
        if (spec.active) Box(Modifier.align(Alignment.TopEnd).padding(Spacing.xs).size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape).testTag("feed-view-dot"))
        val popover = variant == PrototypeVariant.B || (variant == PrototypeVariant.A && (shell.rail || shell.topNav))
        if (popover && open) UnderPopover({ onOpen(false) }) {
            if (variant == PrototypeVariant.B) SegmentedTabs(spec) else TabRowTabs(spec)
        }
    }
}

// why: a DropdownMenu measures its content by intrinsic width, which a tab row does not support
@Composable
private fun UnderPopover(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val position = remember {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset((anchorBounds.right - popupContentSize.width).coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)), anchorBounds.bottom)
        }
    }
    Popup(position, onDismiss, PopupProperties(focusable = true)) {
        Surface(Modifier.width(Sizes.layoutDialog).testTag("feed-view-popover"), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 8.dp) {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) { content() }
        }
    }
}

/** The overlays that sit over the whole feed: A's phone sheet and C's side sheet. */
@Composable
internal fun FeedViewOverlay(variant: PrototypeVariant, spec: FeedViewSpec, open: Boolean, onDismiss: () -> Unit) {
    val shell = LocalShell.current
    if (!open) return
    when {
        variant == PrototypeVariant.A && !shell.rail && !shell.topNav -> FeedViewSheet(spec, onDismiss)
        variant == PrototypeVariant.C -> FeedViewSideSheet(spec, onDismiss)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FeedViewSheet(spec: FeedViewSpec, onDismiss: () -> Unit) = ModalBottomSheet(onDismiss) {
    Column(Modifier.padding(bottom = Spacing.xxl)) { TabRowTabs(spec) }
}

@Composable
private fun TabRowTabs(spec: FeedViewSpec) {
    var tab by rememberSaveable { mutableStateOf(FeedViewTab.FILTER) }
    PrimaryTabRow(tab.ordinal) {
        FeedViewTab.entries.forEach { t -> Tab(t == tab, { tab = t }, Modifier.testTag("feed-view-tab-${t.name}"), text = { Text(t.label()) }) }
    }
    FeedViewBody(spec, tab)
}

@Composable
private fun SegmentedTabs(spec: FeedViewSpec) {
    var tab by rememberSaveable { mutableStateOf(FeedViewTab.FILTER) }
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
        FeedViewTab.entries.forEachIndexed { i, t ->
            SegmentedButton(t == tab, { tab = t }, SegmentedButtonDefaults.itemShape(i, FeedViewTab.entries.size), Modifier.testTag("feed-view-tab-${t.name}")) { Text(t.label(), maxLines = 1) }
        }
    }
    FeedViewBody(spec, tab)
}

@Composable
private fun FeedViewSideSheet(spec: FeedViewSpec, onDismiss: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(FeedViewTab.FILTER) }
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    // why: a Dialog is the one overlay that scrims the rail and bars too, which a side sheet should
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)).clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss)) {
            AnimatedVisibility(visible, Modifier.align(Alignment.CenterEnd), enter = slideInHorizontally { it }, exit = slideOutHorizontally { it }) {
                Surface(
                    Modifier.fillMaxHeight().widthIn(max = 480.dp).fillMaxWidth(0.9f).pointerInput(Unit) { detectTapGestures { } }.testTag("feed-view-side"),
                    shape = MaterialTheme.shapes.extraLarge.copy(topEnd = androidx.compose.foundation.shape.CornerSize(0.dp), bottomEnd = androidx.compose.foundation.shape.CornerSize(0.dp)),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Row {
                        Column(Modifier.width(120.dp).padding(vertical = Spacing.lg)) {
                            FeedViewTab.entries.forEach { t ->
                                Text(
                                    t.label(),
                                    Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = 2.dp).clip(MaterialTheme.shapes.large)
                                        .background(if (t == tab) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                        .clickable(role = Role.Tab) { tab = t }.testTag("feed-view-tab-${t.name}").padding(Spacing.md),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                        Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                        Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { FeedViewBody(spec, tab) }
                    }
                }
            }
        }
    }
}

/** D: no overlay, the button toggles a panel under the app bar that pushes the feed down. */
@Composable
internal fun FeedViewInline(variant: PrototypeVariant, spec: FeedViewSpec, open: Boolean) {
    if (variant != PrototypeVariant.D) return
    var tab by rememberSaveable { mutableStateOf(FeedViewTab.FILTER) }
    AnimatedVisibility(open, enter = expandVertically(), exit = shrinkVertically()) {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).testTag("feed-view-inline")) {
            Row(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(Spacing.sm)) {
                FeedViewTab.entries.forEach { t -> FilterChip(t == tab, { tab = t }, { Text(t.label()) }, Modifier.testTag("feed-view-tab-${t.name}")) }
            }
            FeedViewBody(spec, tab)
            HorizontalDivider()
        }
    }
}
