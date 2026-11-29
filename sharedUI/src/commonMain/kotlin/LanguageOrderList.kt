package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.material3.Checkbox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_order_down
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_order_up
import org.jetbrains.compose.resources.stringResource

/**
 * The languages as an ordered pick (ADR 0116): the [picked] ones on top in their order, each with a grip and Move up and Move down, then the
 * rest of [all] by name. Checking one appends it, unchecking removes it, and the last one cannot be unchecked. [onChange] gets the new order.
 * A plain Column: the caller provides the scroll. Rows are tagged "[tagPrefix]-<tag>".
 */
@Composable
internal fun LanguageOrderRows(all: List<String>, picked: List<String>, tagPrefix: String, onChange: (List<String>) -> Unit) {
    ReorderableItems(picked, onCommit = onChange) { tag, reorder ->
        val name = languageName(tag)
        val up = stringResource(Res.string.lang_order_up, name)
        val down = stringResource(Res.string.lang_order_down, name)
        val removable = picked.size > 1
        SettingRow(
            name,
            leading = { LanguageFlag(tag, height = 16.dp) },
            modifier = Modifier.testTag("$tagPrefix-${tag.lowercase()}").semantics {
                role = Role.Checkbox
                toggleableState = ToggleableState.On
                // why: dragging is not possible with a screen reader or a keyboard, so the same move is an action of the row
                customActions = listOfNotNull(
                    if (reorder.index > 0) CustomAccessibilityAction(up) { reorder.move(-1).let { true } } else null,
                    if (reorder.index < reorder.last) CustomAccessibilityAction(down) { reorder.move(1).let { true } } else null,
                )
            },
            onClick = { onChange(picked - tag) },
            enabled = removable,
            trailing = {
                Checkbox(true, null, enabled = removable)
                ReorderButtons(reorder.index > 0, reorder.index < reorder.last, { reorder.move(-1) }, { reorder.move(1) })
                DragGrip(reorder)
            },
        )
    }
    all.filter { tag -> picked.none { it.equals(tag, ignoreCase = true) } }.sortedBy { languageName(it) }.forEach { tag ->
        SettingRow(
            languageName(tag),
            leading = { LanguageFlag(tag, height = 16.dp) },
            modifier = Modifier.testTag("$tagPrefix-${tag.lowercase()}").semantics {
                role = Role.Checkbox
                toggleableState = ToggleableState.Off
            },
            onClick = { onChange(picked + tag) },
            trailing = { Checkbox(false, null) },
        )
    }
}
