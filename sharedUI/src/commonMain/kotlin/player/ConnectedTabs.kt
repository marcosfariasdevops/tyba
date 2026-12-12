package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextOverflow

/** One choice of [ConnectedTabs]; [labelModifier] decorates its label (the queue's bounce). */
internal class ConnectedTab(
    val label: String,
    val icon: ImageVector,
    val labelModifier: Modifier = Modifier,
    val modifier: Modifier = Modifier,
)

/**
 * The player page's menus (docs/ui.md): a connected button group read as a tab list, one tab selected. Up to three share the width; more keep their
 * own width and scroll sideways.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ConnectedTabs(tabs: List<ConnectedTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val fill = tabs.size <= 3
    Row(
        modifier.fillMaxWidth().then(if (fill) Modifier else Modifier.horizontalScroll(rememberScrollState())).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        tabs.forEachIndexed { i, tab ->
            val on = i == selected
            // why: a toggle reads as on/off; clearAndSetSemantics makes each button one tab of the group, selected or not
            ToggleButton(
                on,
                { onSelect(i) },
                tab.modifier.then(if (fill) Modifier.weight(1f) else Modifier).clearAndSetSemantics {
                    role = Role.Tab
                    this.selected = on
                    contentDescription = tab.label
                    onClick {
                        onSelect(i)
                        true
                    }
                },
                shapes = when {
                    tabs.size == 1 -> ToggleButtonDefaults.shapes()
                    i == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    i == tabs.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                Icon(tab.icon, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(tab.label, tab.labelModifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
