package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.stringResource

/** How far the app's snackbar and a screen's FAB rise to clear the floating mini-player; `App` provides the player's, 0 while it is docked. */
val LocalFloatingLift = compositionLocalOf { 0.dp }

/** The space a list leaves at its end so its last row can scroll clear of a screen's FAB. */
val FabClearance = 96.dp

/** One action of a [CreateFabMenu]. */
class FabItem(val label: String, val icon: ImageVector, val onClick: () -> Unit)

/** Where a screen's FAB sits (docs/ui.md): the bottom end on the window margin, lifted over the floating mini-player when it is below. */
@Composable
private fun Modifier.fabPlacement(scope: BoxScope): Modifier {
    val margin = LocalShell.current.window.windowMargin
    val lift: Dp = LocalFloatingLift.current
    return with(scope) { this@fabPlacement.align(Alignment.BottomEnd) }.padding(end = margin, bottom = margin + lift)
}

/** A screen's one create action as Material's FAB (docs/ui.md). */
@Composable
fun BoxScope.CreateFab(label: String, onClick: () -> Unit, icon: ImageVector = Icons.Default.Add) = Box(Modifier.fabPlacement(this)) {
    Tip(label) { FloatingActionButton(onClick, Modifier.testTag("create-fab")) { Icon(icon, label) } }
}

/** A screen's one create action with its [label] beside the icon, for a screen where the icon alone would not say what is made. */
@Composable
fun BoxScope.CreateExtendedFab(label: String, onClick: () -> Unit, icon: ImageVector = Icons.Default.Add) = Box(Modifier.fabPlacement(this)) {
    ExtendedFloatingActionButton({ Text(label) }, { Icon(icon, null) }, onClick, Modifier.testTag("create-fab"))
}

/** A screen's create actions as Material's FAB menu (docs/ui.md): the FAB turns into a close button over [items]; Back closes it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun BoxScope.CreateFabMenu(label: String, items: List<FabItem>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = expanded) { expanded = false }
    val close = stringResource(CoreRes.string.common_close)
    FloatingActionButtonMenu(
        expanded = expanded,
        button = {
            ToggleFloatingActionButton(
                checked = expanded,
                onCheckedChange = { expanded = it },
                modifier = Modifier.testTag("create-fab").semantics { contentDescription = if (expanded) close else label },
            ) {
                Icon(if (checkedProgress > 0.5f) Icons.Default.Close else Icons.Default.Add, null, Modifier.animateIcon({ checkedProgress }))
            }
        },
        modifier = Modifier.fabPlacement(this),
    ) {
        items.forEach { item ->
            FloatingActionButtonMenuItem(
                onClick = {
                    expanded = false
                    item.onClick()
                },
                text = { Text(item.label) },
                icon = { Icon(item.icon, null) },
            )
        }
    }
}
