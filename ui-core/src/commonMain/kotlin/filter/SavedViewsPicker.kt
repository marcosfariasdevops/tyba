package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewFacet
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ReorderableItems
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.moveKeys
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_active
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_blocked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_changed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_default
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_delete_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_delete_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_gone
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_incomplete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_manage
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_name
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_name_taken
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_newer
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_order_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_rename
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_save_as
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_save_changes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_save_search
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_show_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_start
import io.gitlab.marcosfariasdev.tyba.uicore.resources.views_title
import org.jetbrains.compose.resources.stringResource

/** The dialog of the saved views that is open, with the [view] it is about. */
internal enum class ViewsDialog { SAVE, MANAGE, RENAME, DELETE }

/**
 * The saved views of one list for its button, its chip and its dialogs (docs/ui.md): [views] as they are now and what they do ([events]). [tag] names the list in
 * the test tags. A list with no saved views makes none of them, and its filters look as they did.
 */
@Stable
class SavedViewsPicker internal constructor(val views: SavedViewsUi, val events: SavedViewsEvents, val tag: String, private val open: MutableState<String?>) {
    // why: one line of text, "RENAME/<id>", so the open dialog survives a restore without a saver
    internal val dialog: ViewsDialog? get() = open.value?.let { line -> ViewsDialog.entries.firstOrNull { it.name == line.substringBefore('/') } }

    /** The view the open dialog is about; null for one that is about none, or once the view is deleted. */
    internal val subject: SavedViewEntry? get() = open.value?.substringAfter('/', "")?.let { id -> views.entries.firstOrNull { it.id == id } }

    internal fun show(dialog: ViewsDialog?, id: String = "") {
        open.value = dialog?.let { "${it.name}/$id" }
    }
}

@Composable
fun rememberSavedViewsPicker(views: SavedViewsUi, events: SavedViewsEvents, tag: String): SavedViewsPicker {
    val open = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(views, events, tag, open) { SavedViewsPicker(views, events, tag, open) }
}

/** The button of the quick row that opens the saved views; filled while the list shows one. */
@Composable
fun SavedViewsButton(picker: SavedViewsPicker, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val on = picker.views.active != null
    Box(modifier) {
        IconAction(
            picker.icon,
            stringResource(CoreRes.string.views_title),
            { open = true },
            Modifier.testTag("${picker.tag}-views-action"),
            tint = if (on) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
        SavedViewsMenu(picker, open) { open = false }
    }
}

/** The view the list shows, as the first chip of what narrows it: its name, whether the list has moved on from it, and the same menu as the button. */
@Composable
fun ActiveViewChip(picker: SavedViewsPicker, modifier: Modifier = Modifier) {
    val active = picker.views.active ?: return
    var open by remember { mutableStateOf(false) }
    val label = if (picker.views.changed) stringResource(CoreRes.string.views_changed, active.name) else active.name
    val description = stringResource(CoreRes.string.views_active, label)
    Box(modifier) {
        FilterChip(
            selected = true,
            onClick = { open = true },
            label = { Text(label, Modifier.widthIn(max = 240.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.testTag("${picker.tag}-views-active").semantics {
                role = Role.DropdownList
                contentDescription = description
            },
            leadingIcon = { Icon(if (active.whole) Icons.Default.Bookmarks else Icons.Default.Warning, null, Modifier.size(FilterChipDefaults.IconSize)) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(FilterChipDefaults.IconSize)) },
        )
        SavedViewsMenu(picker, open) { open = false }
    }
}

/** The saved views as an entry of a bar's overflow menu, in place of [SavedViewsButton] where the quick row has no room for it; [onClick] opens [SavedViewsMenu]. */
@Composable
fun SavedViewsItem(picker: SavedViewsPicker, onClick: () -> Unit) = OverflowItem(stringResource(CoreRes.string.views_title), picker.icon, onClick = onClick)

private val SavedViewsPicker.icon: ImageVector get() = if (views.active != null) Icons.Default.Bookmarks else Icons.Outlined.Bookmarks

/** Default, the views of [picker] and what saves and manages them. */
@Composable
fun SavedViewsMenu(picker: SavedViewsPicker, open: Boolean, onClose: () -> Unit) {
    val views = picker.views
    val active = views.active
    fun act(action: () -> Unit) {
        onClose()
        action()
    }
    DropdownMenu(open, onClose) {
        ViewItem(stringResource(CoreRes.string.views_default), on = active == null && !views.changed, whole = true, "${picker.tag}-view-default") { act { picker.events.open(null) } }
        views.entries.forEach { view ->
            ViewItem(view.name, on = view.id == active?.id, view.whole, "${picker.tag}-view-${view.id}") { act { picker.events.open(view.id) } }
        }
        HorizontalDivider()
        if (active != null && active.readable && views.changed) {
            OverflowItem(stringResource(CoreRes.string.views_save_changes, active.name), Icons.Default.Save, enabled = views.canSave) { act { picker.events.saveChanges(active.id) } }
        }
        OverflowItem(stringResource(CoreRes.string.views_save_as), Icons.Default.Add, enabled = views.canSave) { act { picker.show(ViewsDialog.SAVE) } }
        if (views.entries.isNotEmpty()) OverflowItem(stringResource(CoreRes.string.views_manage), Icons.Outlined.Edit) { act { picker.show(ViewsDialog.MANAGE) } }
    }
}

@Composable
private fun ViewItem(name: String, on: Boolean, whole: Boolean, tag: String, onClick: () -> Unit) = DropdownMenuItem(
    { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    onClick,
    Modifier.testTag(tag).semantics { selected = on },
    leadingIcon = { if (on) Icon(Icons.Default.Check, null) },
    trailingIcon = if (whole) null else ({ Icon(Icons.Default.Warning, stringResource(CoreRes.string.views_incomplete)) }),
)

/** What of the view the list shows is not on this device any more, while the rest of it still narrows the list. */
@Composable
fun SavedViewNotice(views: SavedViewsUi, modifier: Modifier = Modifier) {
    val gone = views.active?.gone.orEmpty()
    if (gone.isEmpty() || views.blocked) return
    Row(modifier.fillMaxWidth().padding(horizontal = LocalGridMargin.current, vertical = Spacing.xs), Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
        Icon(Icons.Default.Warning, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(CoreRes.string.views_gone, names(gone)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** What a list shows in place of its items under a view it cannot show as it was saved ([SavedViewsUi.blocked]): never every item, but what is gone and the way out. */
@Composable
fun BlockedViewState(picker: SavedViewsPicker, modifier: Modifier = Modifier) {
    val active = picker.views.active ?: return
    EmptyState(
        Icons.Default.Warning,
        if (active.readable) stringResource(CoreRes.string.views_blocked, names(active.gone)) else stringResource(CoreRes.string.views_newer),
        modifier.testTag("${picker.tag}-views-blocked"),
        actionLabel = stringResource(CoreRes.string.views_show_all),
        onAction = { picker.events.open(null) },
    )
}

@Composable
private fun names(gone: List<ViewFacet>): String = gone.map { it.label() }.distinct().joinToString(", ")

@Composable
private fun ViewFacet.label(): String = when (kind) {
    FacetKind.SOURCE.name -> sourceLabel(id, emptyList(), missing = name ?: id)
    FacetKind.SOURCE_CATEGORY.name -> categoryLabelOrSourceName(id)
    else -> name ?: id
}

/** The dialogs of the saved views: name a new one, manage them, rename and delete one. */
@Composable
fun SavedViewsDialogs(picker: SavedViewsPicker) {
    val names = picker.views.entries.map { it.name }
    val view = picker.subject
    val manage = { picker.show(ViewsDialog.MANAGE) }
    when (picker.dialog) {
        null -> Unit

        ViewsDialog.SAVE -> ViewNameDialog(
            stringResource(CoreRes.string.views_save_as),
            initial = "",
            taken = names,
            search = picker.views.search,
            picker.tag,
            onConfirm = picker.events::save,
            onDismiss = { picker.show(null) },
        )

        ViewsDialog.MANAGE -> ManageViewsDialog(picker)

        ViewsDialog.RENAME -> if (view != null) {
            ViewNameDialog(
                stringResource(CoreRes.string.views_rename),
                initial = view.name,
                taken = names - view.name,
                search = "",
                picker.tag,
                onConfirm = { name, _ -> picker.events.rename(view.id, name) },
                onDismiss = manage,
            )
        }

        ViewsDialog.DELETE -> if (view != null) {
            ConfirmDialog(
                title = stringResource(CoreRes.string.views_delete_title, view.name),
                text = stringResource(CoreRes.string.views_delete_body),
                confirmLabel = stringResource(CoreRes.string.common_delete),
                destructive = true,
                onConfirm = {
                    // why: there is nothing left to manage after the last one
                    if (names.size == 1) picker.show(null)
                    picker.events.delete(view.id)
                },
                onDismiss = manage,
            )
        }
    }
}

/** How long a view's name can be. */
private const val VIEW_NAME_MAX = 60

/** Asks for the name of a view, which no other view has, and, when the list has a [search] typed, whether the view keeps it. */
@Composable
private fun ViewNameDialog(title: String, initial: String, taken: List<String>, search: String, tag: String, onConfirm: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    var withSearch by rememberSaveable { mutableStateOf(false) }
    val used = taken.any { it.equals(name.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    name,
                    // why: menus and dialogs show the name whole
                    { name = it.take(VIEW_NAME_MAX) },
                    Modifier.fillMaxWidth().testTag("$tag-view-name"),
                    label = { Text(stringResource(CoreRes.string.views_name)) },
                    supportingText = if (used) ({ Text(stringResource(CoreRes.string.views_name_taken)) }) else null,
                    isError = used,
                    singleLine = true,
                )
                // why: a search is what the user typed for now, so a view holds one only when asked
                if (search.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(withSearch, role = Role.Checkbox) { withSearch = it }.testTag("$tag-view-search"),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(withSearch, null)
                        Text(stringResource(CoreRes.string.views_save_search, search), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            ConfirmButton(
                stringResource(CoreRes.string.common_save),
                Icons.Default.Check,
                {
                    onDismiss()
                    onConfirm(name.trim(), withSearch)
                },
                Modifier.testTag("$tag-view-confirm"),
                enabled = name.isNotBlank() && !used,
            )
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

/** The saved views in their order, to move, pin, rename and delete. */
@Composable
private fun ManageViewsDialog(picker: SavedViewsPicker) = AdaptiveDialog(
    stringResource(CoreRes.string.views_manage),
    onDismiss = { picker.show(null) },
    confirmButton = { TextButton({ picker.show(null) }, Modifier.testTag("${picker.tag}-views-done")) { Text(stringResource(CoreRes.string.common_done)) } },
    tag = "${picker.tag}-views-dialog",
    header = { Text(stringResource(CoreRes.string.views_order_hint), Modifier.padding(bottom = Spacing.sm), style = MaterialTheme.typography.bodyMedium) },
) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        ReorderableItems(picker.views.entries, onCommit = { order -> picker.events.reorder(order.map { it.id }) }) { view, reorder -> ManagedView(picker, view, reorder) }
    }
}

@Composable
private fun ManagedView(picker: SavedViewsPicker, view: SavedViewEntry, reorder: RowReorder) {
    val first = view.id == picker.views.start
    val canUp = reorder.index > 0
    val canDown = reorder.index < reorder.last
    val moves = moveActions(canUp, canDown, reorder.move)
    ListItem(
        headlineContent = { Text(view.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        // why: dragging is not possible with a screen reader or a keyboard, so the same move is an action of the row
        modifier = Modifier.testTag("${picker.tag}-view-row-${view.id}").moveKeys(canUp, canDown, reorder.move).semantics { customActions = moves },
        supportingContent = when {
            !view.readable -> ({ Text(stringResource(CoreRes.string.views_newer)) })
            view.gone.isNotEmpty() -> ({ Text(stringResource(CoreRes.string.views_gone, names(view.gone))) })
            else -> null
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconAction(
                    if (first) Icons.Default.PushPin else Icons.Outlined.PushPin,
                    stringResource(CoreRes.string.views_start, view.name),
                    { picker.events.openFirst(view.id.takeUnless { first }) },
                    Modifier.testTag("${picker.tag}-view-start-${view.id}").semantics { selected = first },
                    tint = if (first) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ManagedViewMenu(picker, view)
                DragGrip(reorder)
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
private fun ManagedViewMenu(picker: SavedViewsPicker, view: SavedViewEntry) = Box {
    var open by remember { mutableStateOf(false) }
    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more_options), { open = true }, Modifier.testTag("${picker.tag}-view-more-${view.id}"))
    DropdownMenu(open, { open = false }) {
        val pick: @Composable (String, ImageVector, ViewsDialog) -> Unit = { label, icon, dialog ->
            OverflowItem(label, icon) {
                open = false
                picker.show(dialog, view.id)
            }
        }
        pick(stringResource(CoreRes.string.views_rename), Icons.Outlined.Edit, ViewsDialog.RENAME)
        pick(stringResource(CoreRes.string.common_delete), Icons.Outlined.Delete, ViewsDialog.DELETE)
    }
}
