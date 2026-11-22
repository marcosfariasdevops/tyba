package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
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
    PrimaryTabRow(tab.ordinal, containerColor = Color.Transparent) {
        FeedViewTab.entries.forEach { t -> Tab(t == tab, { tab = t }, Modifier.testTag("feed-view-tab-${t.name}"), text = { Text(t.label()) }) }
    }
    FeedViewBody(spec, tab)
}

/** The feed bar's one View button: opens or closes the View pane (ADR 0046), with a dot while the feed is narrowed. */
@Composable
internal fun FeedViewButton(spec: FeedViewSpec, onToggle: () -> Unit) {
    Box(Modifier.testTag("feed-view")) {
        BarAction(Icons.Default.Tune, stringResource(Res.string.feed_view), onToggle, active = spec.active)
        if (spec.active) Box(Modifier.align(Alignment.TopEnd).padding(Spacing.xs).size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape).testTag("feed-view-dot"))
    }
}

/**
 * The feed's supporting pane: filter, layout and actions under one heading. Beside the feed it is a rounded container of its own;
 * [levitated] over the feed on a one-pane window it is a bottom sheet, which the pane's own drag handle resizes.
 */
@Composable
internal fun FeedViewPane(spec: FeedViewSpec, levitated: Boolean, onClose: () -> Unit) {
    // why: a levitated pane draws its drag handle above this content, so the sheet's shape and colour are on the pane itself ([levitatedSheet])
    val color = if (levitated) Color.Transparent else MaterialTheme.colorScheme.surfaceContainer
    Surface(Modifier.fillMaxSize().testTag("feed-view-pane"), shape = if (levitated) RectangleShape else MaterialTheme.shapes.large, color = color) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.xs, top = if (levitated) 0.dp else Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.feed_view), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                IconAction(Icons.Default.Close, stringResource(Res.string.feed_view_close), onClose, Modifier.testTag("feed-view-close"))
            }
            FeedViewTabs(spec)
        }
    }
}

/** A pane lifted as a bottom sheet (the View pane, the player panel): the sheet's top-rounded shape and colour, under the pane's drag handle too. */
@Composable
internal fun Modifier.levitatedSheet(): Modifier = clip(MaterialTheme.shapes.extraLarge.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp)))
    .background(MaterialTheme.colorScheme.surfaceContainerLow)
