package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_add
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_add_feed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_add_find
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_add_import
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_sort
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.subs_transfer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BarAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ViewOptions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.viewIcon
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.failed_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_manage_groups
import org.jetbrains.compose.resources.stringResource

/**
 * The actions of Subscriptions' bar: Add and Sort, then the overflow with Manage groups, View over [width], the failed follows and the import and export. A
 * phone's search field needs the room of the first two, which are in the overflow there.
 */
@Composable
internal fun SubscriptionsActions(sort: SubscriptionSort, density: FeedDensity, width: Dp, onSort: (SubscriptionSort) -> Unit, onDensity: (FeedDensity) -> Unit, onManageGroups: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var sorting by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    var view by remember { mutableStateOf(false) }
    val nav = LocalShell.current.nav
    val beside = LocalShell.current.window.atLeastMedium
    val add = stringResource(SubscriptionsRes.string.subs_add)
    val sortLabel = stringResource(SubscriptionsRes.string.subs_sort)
    if (beside) {
        Box {
            BarAction(Icons.Default.Add, add, { adding = true })
            AddMenu(adding) { adding = false }
        }
        Box {
            BarAction(Icons.AutoMirrored.Filled.Sort, sortLabel, { sorting = true })
            SortMenu(sorting, sort, onSort) { sorting = false }
        }
    }
    Box {
        IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more_options), { more = true }, Modifier.testTag("subs-more"))
        DropdownMenu(more, { more = false }) {
            fun act(action: () -> Unit) {
                more = false
                action()
            }
            if (!beside) {
                OverflowItem(add, Icons.Default.Add) { act { adding = true } }
                OverflowItem(sortLabel, Icons.AutoMirrored.Filled.Sort) { act { sorting = true } }
            }
            OverflowItem(stringResource(CoreRes.string.subs_manage_groups), Icons.AutoMirrored.Outlined.Label) { act(onManageGroups) }
            OverflowItem(stringResource(CoreRes.string.feed_view), viewIcon(density)) { act { view = true } }
            OverflowItem(stringResource(CoreRes.string.failed_title), Icons.Default.Warning) { act { nav.openFailedSubscriptions() } }
            OverflowItem(stringResource(SubscriptionsRes.string.subs_transfer), Icons.Default.SwapVert) { act { nav.openSettings(SettingsSection.TRANSFER) } }
        }
        if (!beside) {
            AddMenu(adding) { adding = false }
            SortMenu(sorting, sort, onSort) { sorting = false }
        }
        if (view) ViewOptions(LayoutScreen.SUBSCRIPTIONS, density, width, onDensity, { view = false })
    }
}

/** The ways to follow something new: a search in Browse, the address of a feed, or a file from another app. */
@Composable
private fun AddMenu(open: Boolean, onDismiss: () -> Unit) {
    val nav = LocalShell.current.nav
    DropdownMenu(open, onDismiss) {
        OverflowItem(stringResource(SubscriptionsRes.string.subs_add_find), Icons.Default.Search) {
            onDismiss()
            nav.showSearch()
        }
        OverflowItem(stringResource(SubscriptionsRes.string.subs_add_feed), Icons.Default.RssFeed) {
            onDismiss()
            nav.openSettings(SettingsSection.SUBSCRIPTIONS)
        }
        OverflowItem(stringResource(SubscriptionsRes.string.subs_add_import), Icons.Default.SwapVert) {
            onDismiss()
            nav.openSettings(SettingsSection.TRANSFER)
        }
    }
}

@Composable
private fun SortMenu(open: Boolean, sort: SubscriptionSort, onSort: (SubscriptionSort) -> Unit, onDismiss: () -> Unit) = DropdownMenu(open, onDismiss) {
    SubscriptionSort.entries.forEach { s ->
        DropdownMenuItem(
            { Text(stringResource(s.label)) },
            {
                onDismiss()
                onSort(s)
            },
            Modifier.semantics { selected = s == sort },
            trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null) },
        )
    }
}
