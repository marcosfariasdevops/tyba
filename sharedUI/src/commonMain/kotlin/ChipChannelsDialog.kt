package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.key
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_done
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_no_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.subs_manage_groups
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.categoryLabelOrSourceName
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.sourceLabel
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.stringResource

/** Which filter chip the user inspected (long-press, right-click, or custom a11y action). */
internal sealed interface ChipInspect {
    data class UserGroup(val group: Group) : ChipInspect
    data class AutoCategory(val category: String) : ChipInspect
}

/**
 * Intercepts touch long-press and desktop secondary-click on [PointerEventPass.Initial] without triggering
 * the underlying chip's toggle click, and exposes an accessibility custom action with [label].
 */
@Composable
internal fun Modifier.chipInspectable(key: Any, label: String, onInspect: () -> Unit): Modifier {
    val inspect by rememberUpdatedState(onInspect)
    return semantics {
        customActions = listOf(
            CustomAccessibilityAction(label) {
                inspect()
                true
            },
        )
    }.pointerInput(key) {
        awaitEachGesture {
            val first = awaitPointerEvent(PointerEventPass.Initial)
            if (first.type == PointerEventType.Press && first.buttons.isSecondaryPressed) {
                inspect()
                consumeUntilReleased(first)
                return@awaitEachGesture
            }
            val down = first.changes.firstOrNull { it.pressed } ?: return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            val releasedEarly = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                    if (!change.pressed || change.changedToUpIgnoreConsumed()) return@withTimeoutOrNull true
                    if ((change.position - down.position).getDistance() > slop) return@withTimeoutOrNull true
                }
            }
            if (releasedEarly == null) {
                inspect()
                consumeUntilReleased()
            }
        }
    }
}

// why: awaitEachGesture cancels this coroutine when the gesture is cancelled, so the loop waits on events instead of spinning;
// consuming the release keeps the chip's own click handler from also seeing the long press or secondary click
private suspend fun AwaitPointerEventScope.consumeUntilReleased(first: PointerEvent? = null) {
    first?.changes?.forEach { it.consume() }
    if (first != null && first.changes.all { !it.pressed }) return
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        event.changes.forEach { it.consume() }
        if (event.changes.all { !it.pressed }) break
    }
}

/** [ChipChannelsDialog] that reads the groups from [library]; a screen on a ViewModel takes the form with the groups. */
@Composable
internal fun ChipChannelsDialog(
    library: Library,
    target: ChipInspect,
    onDismiss: () -> Unit,
    onManage: (GroupsFocus) -> Unit,
) {
    val grouped by remember(library) { library.groups.grouped() }.collectAsState(null)
    val categoriesOf by remember(library, target) {
        if (target is ChipInspect.AutoCategory) library.groups.channelCategories() else flowOf(emptyMap())
    }.collectAsState(emptyMap())
    ChipChannelsDialog(grouped, categoriesOf, target, onDismiss, onManage)
}

/**
 * Lists the subscribed channels currently included or matched in [target] (user group or auto-category),
 * letting the user jump straight to a channel or open [GroupsScreen] focused on it. [grouped] is `GroupRepository.grouped`, null while it
 * loads; [categoriesOf] is `GroupRepository.channelCategories`, read only for an auto-category.
 */
@Composable
internal fun ChipChannelsDialog(
    grouped: GroupedSubscriptions?,
    categoriesOf: Map<SubKey, Set<String>>,
    target: ChipInspect,
    onDismiss: () -> Unit,
    onManage: (GroupsFocus) -> Unit,
) {
    val shell = LocalShell.current
    val all = grouped
    val channels = remember(all, categoriesOf, target) {
        if (all == null) {
            emptyList()
        } else {
            when (target) {
                is ChipInspect.UserGroup -> all.membersOf(target.group.id)

                is ChipInspect.AutoCategory -> {
                    val catGroup = all.categories.firstOrNull { it.autoCategory == target.category }
                    if (catGroup != null) {
                        all.membersOf(catGroup.id)
                    } else {
                        all.subscriptions.filter { target.category in categoriesOf[it.key].orEmpty() }
                    }
                }
            }.sortedBy { it.name.lowercase() }
        }
    }
    val multiSource = remember(all) { all != null && all.subscriptions.map { it.source }.distinct().size > 1 }
    val installed = all?.extensions.orEmpty()
    val title = when (target) {
        is ChipInspect.UserGroup -> target.group.name
        is ChipInspect.AutoCategory -> categoryLabelOrSourceName(target.category)
    }
    val focus = when (target) {
        is ChipInspect.UserGroup -> GroupsFocus.UserGroup(target.group.id)
        is ChipInspect.AutoCategory -> GroupsFocus.AutoCategory(target.category)
    }
    val manageLabel = stringResource(if (target is ChipInspect.UserGroup) Res.string.groups_edit else Res.string.subs_manage_groups)
    val openLabel = stringResource(Res.string.channel_open)

    AdaptiveDialog(
        title = title,
        onDismiss = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_done)) } },
        dismissButton = {
            ConfirmButton(manageLabel, Icons.Default.Edit, {
                onDismiss()
                onManage(focus)
            })
        },
        tag = "chip-channels-dialog",
    ) {
        if (all != null && channels.isEmpty()) {
            Text(
                stringResource(Res.string.groups_no_channels),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn {
                items(channels, key = { "${it.source}/${it.creatorId}" }) { sub ->
                    ListItem(
                        headlineContent = { Text(sub.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = if (!multiSource) {
                            null
                        } else {
                            { Text(sourceLabel(sub.source, installed), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        },
                        leadingContent = { Avatar(sub.name, sub.avatar, Sizes.avatar) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClickLabel = openLabel, role = Role.Button) {
                            onDismiss()
                            shell.nav.openSubscription(sub)
                        },
                    )
                }
            }
        }
    }
}
