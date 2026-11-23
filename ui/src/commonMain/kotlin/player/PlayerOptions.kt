package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/** One row of the options sheet. */
internal sealed interface OptRow {
    class Choice(val label: String, val selected: Boolean, val pick: () -> Unit)
    class Sub(val icon: ImageVector, val label: String, val value: String, val choices: List<Choice>) : OptRow
    class Toggle(val icon: ImageVector, val label: String, val on: Boolean, val flip: () -> Unit) : OptRow
    class Act(val icon: ImageVector, val label: String, val run: () -> Unit) : OptRow
    data object Divider : OptRow
}

/** The control bar's one options surface: a bottom sheet on touch and compact windows, else a menu; a row with choices drills in. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerOptions(open: Boolean, onDismiss: () -> Unit, sheet: Boolean, rows: List<OptRow>) {
    if (!open) return
    var sub by remember { mutableStateOf<OptRow.Sub?>(null) }
    val body: @Composable ColumnScope.() -> Unit = {
        val s = sub
        if (s == null) rows.forEach { r ->
            when (r) {
                is OptRow.Sub -> ListItem(
                    headlineContent = { Text(r.label) }, leadingContent = { Icon(r.icon, null) },
                    trailingContent = { Row(verticalAlignment = Alignment.CenterVertically) { Text(r.value, style = MaterialTheme.typography.labelLarge); Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null) } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.clickable { sub = r },
                )
                is OptRow.Toggle -> ListItem(
                    headlineContent = { Text(r.label) }, leadingContent = { Icon(r.icon, null) },
                    trailingContent = { Switch(r.on, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.toggleable(r.on, role = Role.Switch) { r.flip() },
                )
                is OptRow.Act -> ListItem(
                    headlineContent = { Text(r.label) }, leadingContent = { Icon(r.icon, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.clickable { onDismiss(); r.run() },
                )
                OptRow.Divider -> HorizontalDivider(Modifier.padding(vertical = Spacing.xs))
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ sub = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.player_settings)) }
                Text(s.label, style = MaterialTheme.typography.titleMedium)
            }
            s.choices.forEach { c ->
                ListItem(
                    headlineContent = { Text(c.label) }, leadingContent = { RadioButton(c.selected, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent), modifier = Modifier.selectable(c.selected, role = Role.RadioButton) { c.pick(); onDismiss() },
                )
            }
        }
    }
    if (sheet) ModalBottomSheet(onDismiss) { Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = Spacing.xxl), content = body) }
    else DropdownMenu(true, onDismiss, shape = MaterialTheme.shapes.extraLarge) { Column(Modifier.width(320.dp), content = body) }
}

