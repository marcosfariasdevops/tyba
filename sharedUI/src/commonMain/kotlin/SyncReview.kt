package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ReviewRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RowKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_done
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
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The rows of each type that await review after a long-off re-enable (ADR 0131), one notice per type, from this device's sync store. */
@Composable
internal fun SyncReviewNotices(library: Library) {
    val sync = library.deviceSync
    val rows by remember(sync) { sync.store.review() }.collectAsState(emptyList())
    if (rows.isEmpty()) return
    val devices by remember(sync) { sync.devices() }.collectAsState(emptyList())
    val me by produceState<String?>(null, sync) { value = sync.store.deviceId() }
    val thisDevice = stringResource(Res.string.sync_review_this_device)
    val unknown = stringResource(Res.string.sync_review_unknown_device)
    val names = devices.associate { it.id to it.name }
    val scope = rememberCoroutineScope()
    SyncReviewNotices(
        rows,
        deviceName = { id -> if (id == me) thisDevice else names[id] ?: unknown },
        onRestore = { keys -> scope.launch { sync.store.restore(keys) } },
        onDelete = { keys -> scope.launch { sync.store.discard(keys) } },
    )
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
    // why: the last row decided closes the list, as there is nothing left to review
    LaunchedEffect(byType.keys) { if (open !in byType.keys) open = null }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewNotice(type: SyncType, rows: List<ReviewRow>, deviceName: (String) -> String, onOpen: () -> Unit, onRestore: () -> Unit, onDelete: () -> Unit) {
    val name = type.name.lowercase()
    val title = stringResource(type.setting.title)
    val devices = rows.map { deviceName(it.device) }.distinct().joinToString()
    Column(Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.md).testTag("sync-review-$name")) {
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
    AdaptiveDialog(
        stringResource(Res.string.sync_review_dialog_title, stringResource(type.setting.title)),
        onDismiss,
        confirmButton = { TextButton(onDismiss, Modifier.testTag("sync-review-done")) { Text(stringResource(Res.string.common_done)) } },
        tag = "sync-review-dialog",
        header = { Text(stringResource(Res.string.sync_review_dialog_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
    ) {
        LazyColumn(Modifier.padding(top = Spacing.sm)) {
            items(rows, key = { it.key.table + it.key.pk }) { row ->
                val tag = row.key.table + row.key.pk
                ListItem(
                    headlineContent = { Text(row.label, maxLines = 2) },
                    supportingContent = { Text(stringResource(Res.string.sync_review_row_device, deviceName(row.device))) },
                    trailingContent = {
                        Row {
                            IconButton({ onRestore(listOf(row.key)) }, Modifier.testTag("sync-review-restore-$tag")) {
                                Icon(Icons.Default.Restore, stringResource(Res.string.sync_review_restore))
                            }
                            IconButton({ onDelete(listOf(row.key)) }, Modifier.testTag("sync-review-delete-$tag")) {
                                Icon(Icons.Default.Delete, stringResource(Res.string.sync_review_delete), tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
                HorizontalDivider()
            }
        }
    }
}
