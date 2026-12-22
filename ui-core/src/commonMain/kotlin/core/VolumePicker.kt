package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.ShelfState
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import org.jetbrains.compose.resources.stringResource

/** Every volume of a long shelf by name and progress, opened at the one listed now (docs/ui.md): a dialog where one fits, else a sheet. */
@Composable
internal fun VolumePicker(b: SeriesBody, st: ShelfState, onDismiss: () -> Unit) {
    val open = st.open?.id
    val blurred = b.blurred()
    AdaptiveDialog(
        title = stringResource(b.words.shelf),
        onDismiss = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
        tag = "volume-picker",
    ) {
        LazyColumn(Modifier.selectableGroup().testTag("volume-picker-list"), rememberLazyListState(st.volumes.indexOfFirst { it.id == open }.coerceAtLeast(0))) {
            items(st.volumes, key = { it.id }) { v ->
                ListItem(
                    { GroupName(b, v, blurred) },
                    Modifier.selectable(v.id == open, role = Role.RadioButton) {
                        b.shelf?.open(v.id)
                        onDismiss()
                    }.testTag("volume-pick-${v.id}"),
                    supportingContent = volumeState(b, v).label?.takeUnless { blurred }?.let { { Text(it) } },
                    leadingContent = { RadioButton(v.id == open, null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}
