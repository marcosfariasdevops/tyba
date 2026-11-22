package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.gitlab.marcosfariasdev.tyba.core.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.core.library.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.core.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

internal enum class FeedViewTab { FILTER, LAYOUT, ACTIONS }

/** What the View overlay shows and does, handed over by the feed so the overlay stays a pure view. */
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
                        .toggleable(spec.hideWatched, role = Role.Switch, onValueChange = spec.onHideWatched).padding(vertical = Spacing.sm)
                        .testTag("feed-hide-watched"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(Res.string.feed_hide_watched), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(spec.hideWatched, null)
                }
            }
            FeedViewTab.LAYOUT -> LayoutPanel(LayoutScreen.FEED, spec.density, spec.widthDp, spec.onDensity)
            FeedViewTab.ACTIONS -> TextButton(spec.onRefreshAll, Modifier.testTag("feed-refresh-all"), enabled = !spec.refreshing) {
                Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                Text(stringResource(Res.string.feed_refresh_all), Modifier.padding(start = Spacing.sm))
            }
        }
    }
}

@Composable
private fun FeedViewTabs(spec: FeedViewSpec) {
    var tab by rememberSaveable { mutableStateOf(FeedViewTab.FILTER) }
    PrimaryTabRow(tab.ordinal) {
        FeedViewTab.entries.forEach { t -> Tab(t == tab, { tab = t }, Modifier.testTag("feed-view-tab-${t.name}"), text = { Text(t.label()) }) }
    }
    FeedViewBody(spec, tab)
}

/** The feed bar's one View button: filter, layout and actions behind it. On rail and desktop layouts the popover is anchored under the button. */
@Composable
internal fun FeedViewButton(spec: FeedViewSpec, open: Boolean, onOpen: (Boolean) -> Unit) {
    val shell = LocalShell.current
    Box(Modifier.testTag("feed-view")) {
        BarAction(Icons.Default.Tune, stringResource(Res.string.feed_view), { onOpen(!open) }, active = spec.active)
        if (spec.active) Box(Modifier.align(Alignment.TopEnd).padding(Spacing.xs).size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape).testTag("feed-view-dot"))
        if (open && (shell.rail || shell.topNav)) UnderPopover({ onOpen(false) }) { FeedViewTabs(spec) }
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

/** The phone's bottom sheet; on rail and desktop layouts [FeedViewButton] hosts the popover instead. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedViewSheet(spec: FeedViewSpec, open: Boolean, onDismiss: () -> Unit) {
    val shell = LocalShell.current
    if (!open || shell.rail || shell.topNav) return
    ModalBottomSheet(onDismiss) { Column(Modifier.padding(bottom = Spacing.xxl)) { FeedViewTabs(spec) } }
}
