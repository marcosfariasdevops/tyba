package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SeriesGrouping
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CustomGroupSizeField
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupSizeOption
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ShelfWords
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupSizeLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupSizeOf
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_organize_default
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_organize_over_source_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_group_custom
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_organize
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// why: ADR 0019, a work's own grouping overrides the global per-group setting; Default clears it, so the work follows the setting again

/**
 * The "Organize in…" dialog of a work: [presets] and Custom as the number of entries per block, or Default ([globalSize]) for none of its own; [overSource] makes the blocks
 * replace the source's volumes. [onSave] gets a null size for Default. The links ([onNewVolume], [onRestore]) lead to the own-volume actions (docs/library.md).
 */
@Composable
internal fun OrganizeDialog(
    words: ShelfWords,
    presets: List<Int>,
    grouping: SeriesGrouping?,
    globalSize: Int,
    ownVolumes: Boolean,
    onSave: (blockSize: Int?, overSource: Boolean) -> Unit,
    onNewVolume: () -> Unit,
    onRestore: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var picked by remember { mutableStateOf(grouping?.blockSize?.takeIf { it in presets }) }
    var custom by remember { mutableStateOf(grouping != null && grouping.blockSize !in presets) }
    var text by remember { mutableStateOf(grouping?.blockSize?.takeIf { it !in presets }?.toString().orEmpty()) }
    var over by remember { mutableStateOf(grouping?.overSource == true) }
    val isDefault = !custom && picked == null
    val size = if (custom) groupSizeOf(text) else picked
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreRes.string.series_organize), Modifier.semantics { heading() }) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Column(Modifier.selectableGroup()) {
                    GroupSizeOption(stringResource(Res.string.series_organize_default, groupSizeLabel(globalSize, presets)), isDefault, Modifier.testTag("organize-default")) {
                        picked = null
                        custom = false
                    }
                    presets.forEach { n ->
                        GroupSizeOption(pluralStringResource(words.entries, n, n), !custom && picked == n, Modifier.testTag("organize-$n")) {
                            picked = n
                            custom = false
                        }
                    }
                    GroupSizeOption(stringResource(CoreRes.string.series_group_custom), custom, Modifier.testTag("organize-custom")) {
                        picked = null
                        custom = true
                    }
                }
                if (custom) CustomGroupSizeField(text, { text = it }, Modifier.padding(top = Spacing.sm))
                Box(Modifier.testTag("organize-over-source")) {
                    SwitchRow(stringResource(words.overSource), stringResource(Res.string.series_organize_over_source_hint), over && !isDefault, enabled = !isDefault, onChange = { over = it })
                }
                // why: own volumes win over every group, so the choice shows nothing until they are gone
                if (ownVolumes) {
                    Text(stringResource(words.ownNote), Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.bodyMedium)
                    if (onRestore != null) TextButton(onRestore) { Text(stringResource(words.restore)) }
                }
                TextButton(onNewVolume, Modifier.testTag("organize-new")) { Text(stringResource(words.new)) }
            }
        },
        confirmButton = {
            TextButton({
                onSave(if (isDefault) null else size, over && !isDefault)
                onDismiss()
            }, Modifier.testTag("organize-save"), enabled = isDefault || size != null) { Text(stringResource(CoreRes.string.common_save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}
