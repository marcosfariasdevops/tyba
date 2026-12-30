package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ReviewRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RowKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LeftOutNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_delete
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_delete_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_delete_all_confirm
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_delete_all_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_dialog_body
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_dialog_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_restore
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_restore_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_row_device
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_this_device
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_review_unknown_device
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The rows of each type that await review after a long-off re-enable (docs/library.md), one notice per type, from this device's sync store. */
@Composable
internal fun SyncReviewNotices(review: SyncReviewState, onRestore: (List<RowKey>) -> Unit, onDelete: (List<RowKey>) -> Unit) {
    if (review.rows.isEmpty()) return
    val thisDevice = stringResource(Res.string.sync_review_this_device)
    val unknown = stringResource(Res.string.sync_review_unknown_device)
    SyncReviewNotices(review.rows, deviceName = { id -> if (id == review.me) thisDevice else review.names[id] ?: unknown }, onRestore = onRestore, onDelete = onDelete)
}

/** One notice per type of [rows], each with Restore all, Delete all and a list to decide row by row; nothing when [rows] is empty. */
@Composable
internal fun SyncReviewNotices(rows: List<ReviewRow>, deviceName: (String) -> String, onRestore: (List<RowKey>) -> Unit, onDelete: (List<RowKey>) -> Unit) {
    var open by rememberSaveable { mutableStateOf<SyncType?>(null) }
    var deleting by rememberSaveable { mutableStateOf<SyncType?>(null) }
    val byType = rows.groupBy { it.type }
    for ((type, list) in byType) {
        ReviewNotice(type, list, deviceName, onOpen = { open = type }, onRestore = { onRestore(list.map { it.key }) }, onDelete = { deleting = type })
    }
    // why: the list shows only while its type has rows, so deciding the last one closes it
    open?.let { type -> byType[type]?.let { list -> ReviewDialog(type, list, deviceName, onRestore, onDelete) { open = null } } }
    deleting?.let { type ->
        val keys = byType[type].orEmpty().map { it.key }
        ConfirmDialog(
            stringResource(Res.string.sync_review_delete_all_confirm, stringResource(type.setting.title)),
            stringResource(Res.string.sync_review_delete_all),
            { onDelete(keys) },
            { deleting = null },
            text = stringResource(Res.string.sync_review_delete_all_hint),
            destructive = true,
        )
    }
}

/** What the gate does with [row] in the list; one that is not about something of a source, such as a group a person named, always shows. */
private fun ContentGate.visibility(row: ReviewRow): ContentVisibility {
    val source = row.source ?: return ContentVisibility.SHOW
    return visibility(source, row.rating ?: row.refId?.let { followRatings?.get(SubKey(source, it)) }, row.refId, stored = true)
}

// why: its buttons act on every row, the hidden ones too, so it counts them all; it names none
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewNotice(type: SyncType, rows: List<ReviewRow>, deviceName: (String) -> String, onOpen: () -> Unit, onRestore: () -> Unit, onDelete: () -> Unit) {
    val name = type.name.lowercase()
    val title = stringResource(type.setting.title)
    val devices = rows.map { deviceName(it.device) }.distinct().joinToString()
    Column(Modifier.groupTile().padding(horizontal = TileInset, vertical = Spacing.md).testTag("sync-review-$name")) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.SyncProblem, null, Modifier.padding(end = Spacing.md), tint = MaterialTheme.colorScheme.tertiary)
            Column(Modifier.weight(1f)) {
                Text(pluralStringResource(Res.plurals.sync_review_title, rows.size, rows.size, title), style = MaterialTheme.typography.bodyLarge)
                Text(stringResource(Res.string.sync_review_body, title, devices), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        FlowRow(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
            TextButton(onOpen, Modifier.testTag("sync-review-open-$name")) { Text(stringResource(Res.string.sync_review_open)) }
            TextButton(onDelete, Modifier.testTag("sync-review-delete-all-$name")) { Text(stringResource(Res.string.sync_review_delete_all)) }
            FilledTonalButton(onRestore, Modifier.testTag("sync-review-restore-all-$name")) { Text(stringResource(Res.string.sync_review_restore_all)) }
        }
    }
}

/** The rows of [type] under review, each to restore or delete on its own. */
@Composable
private fun ReviewDialog(type: SyncType, rows: List<ReviewRow>, deviceName: (String) -> String, onRestore: (List<RowKey>) -> Unit, onDelete: (List<RowKey>) -> Unit, onDismiss: () -> Unit) {
    val gate = LocalContentGate.current
    val shown = remember(rows, gate) { rows.filter { gate.visibility(it) != ContentVisibility.HIDE } }
    AdaptiveDialog(
        stringResource(Res.string.sync_review_dialog_title, stringResource(type.setting.title)),
        onDismiss,
        confirmButton = { TextButton(onDismiss, Modifier.testTag("sync-review-done")) { Text(stringResource(CoreRes.string.common_done)) } },
        tag = "sync-review-dialog",
        header = { Text(stringResource(Res.string.sync_review_dialog_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
    ) {
        LazyColumn(Modifier.padding(top = Spacing.sm)) {
            items(shown, key = { it.key.table + it.key.pk }) { row ->
                val tag = row.key.table + row.key.pk
                ListItem(
                    supportingContent = { Text(stringResource(Res.string.sync_review_row_device, deviceName(row.device))) },
                    trailingContent = {
                        ListItemActions {
                            IconAction(Icons.Default.Restore, stringResource(Res.string.sync_review_restore), { onRestore(listOf(row.key)) }, Modifier.testTag("sync-review-restore-$tag"))
                            IconAction(Icons.Default.Delete, stringResource(Res.string.sync_review_delete), { onDelete(listOf(row.key)) }, Modifier.testTag("sync-review-delete-$tag"), tint = MaterialTheme.colorScheme.error)
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                ) { Text(if (gate.visibility(row) == ContentVisibility.SHOW) row.label else row.label.masked(), maxLines = 2) }
                HorizontalDivider()
            }
            if (shown.size < rows.size) item(key = "left-out") { LeftOutNote(rows.size - shown.size, Modifier.padding(vertical = Spacing.sm)) }
        }
    }
}
