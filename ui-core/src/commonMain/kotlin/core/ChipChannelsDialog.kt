package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HeldType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupedSubscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_exclude_from_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_include
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_edit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.groups_no_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.subs_manage_groups
import org.jetbrains.compose.resources.stringResource

/** Which filter chip the user inspected (long-press, right-click, or custom a11y action). */
sealed interface ChipInspect {
    data class UserGroup(val group: Group) : ChipInspect
    data class AutoCategory(val category: String) : ChipInspect
    data class Type(val type: ContentType) : ChipInspect

    /** The videos and lives of a series, the media family beside the types. */
    data object Series : ChipInspect
    data class Frequency(val frequency: UploadFrequency) : ChipInspect
}

/**
 * Intercepts touch long-press and desktop secondary-click on [PointerEventPass.Initial] without triggering
 * the underlying chip's toggle click, and exposes an accessibility custom action with [label].
 */
@Composable
fun Modifier.chipInspectable(key: Any, label: String, onInspect: () -> Unit): Modifier {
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

/**
 * Lists the subscribed channels currently included or matched in [target] (user group or auto-category),
 * letting the user jump straight to a channel or open [GroupsScreen] focused on it. [grouped] is `GroupRepository.grouped`, null while it
 * loads; [categoriesOf] is `GroupRepository.channelCategories`, read only for an auto-category; [typesOf] and [frequenciesOf] list the
 * channels of a type, series or frequency chip. With [onSetExcluded], the dialog also offers to exclude the tag from the Feed or include it back.
 */
@Composable
fun ChipChannelsDialog(
    grouped: GroupedSubscriptions?,
    categoriesOf: Map<SubKey, Set<String>>,
    target: ChipInspect,
    onDismiss: () -> Unit,
    onManage: (GroupsFocus) -> Unit,
    excluded: Boolean = false,
    onSetExcluded: ((Boolean) -> Unit)? = null,
    typesOf: Map<SubKey, Set<HeldType>> = emptyMap(),
    frequenciesOf: Map<SubKey, UploadFrequency> = emptyMap(),
    titleOverride: String? = null,
) {
    val shell = LocalShell.current
    val all = grouped
    val channels = remember(all, categoriesOf, target, typesOf, frequenciesOf) {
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

                is ChipInspect.Type -> all.subscriptions.filter { HeldType(target.type, series = false) in typesOf[it.key].orEmpty() }

                ChipInspect.Series -> all.subscriptions.filter { sub -> typesOf[sub.key].orEmpty().any { it.series } }

                is ChipInspect.Frequency -> all.subscriptions.filter { frequenciesOf[it.key] == target.frequency }
            }.sortedBy { it.name.lowercase() }
        }
    }
    val gate = LocalContentGate.current
    val left = remember(channels, gate) { channels.filter { gate.visibility(it) != ContentVisibility.HIDE } }
    val multiSource = remember(all) { all != null && all.subscriptions.map { it.source }.distinct().size > 1 }
    val installed = all?.extensions.orEmpty()
    val title = titleOverride ?: when (target) {
        is ChipInspect.UserGroup -> target.group.name
        is ChipInspect.AutoCategory -> categoryLabelOrSourceName(target.category)
        is ChipInspect.Type -> stringResource(typeLabel(target.type))
        ChipInspect.Series -> stringResource(FeedKind.SERIES.itemLabel)
        is ChipInspect.Frequency -> target.frequency.name
    }
    val focus = when (target) {
        is ChipInspect.UserGroup -> GroupsFocus.UserGroup(target.group.id)
        is ChipInspect.AutoCategory -> GroupsFocus.AutoCategory(target.category)
        is ChipInspect.Type, ChipInspect.Series, is ChipInspect.Frequency -> null
    }
    val manageLabel = stringResource(if (target is ChipInspect.UserGroup) CoreRes.string.groups_edit else CoreRes.string.subs_manage_groups)
    val openLabel = stringResource(CoreRes.string.channel_open)
    val manageAction: (@Composable () -> Unit)? = if (focus == null) {
        null
    } else {
        val targetFocus = focus
        {
            ConfirmButton(manageLabel, Icons.Default.Edit, {
                onDismiss()
                onManage(targetFocus)
            })
        }
    }
    val tagAction = onSetExcluded

    AdaptiveDialog(
        title = title,
        onDismiss = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_done)) } },
        dismissButton = manageAction,
        tag = "chip-channels-dialog",
        header = {
            if (tagAction != null) {
                FilledTonalButton(
                    onClick = {
                        tagAction(!excluded)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.sm).testTag("chip-tag-action"),
                ) {
                    Icon(if (excluded) Icons.Default.Check else Icons.Default.Block, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(if (excluded) CoreRes.string.common_include else CoreRes.string.common_exclude_from_feed))
                }
            }
        },
    ) {
        if (all != null && channels.isEmpty()) {
            Text(
                stringResource(CoreRes.string.groups_no_channels),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn {
                items(left, key = { "${it.source}/${it.creatorId}" }) { sub ->
                    val shown = gate.drawn(sub)
                    ListItem(
                        headlineContent = { Text(shown.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = if (!multiSource) {
                            null
                        } else {
                            { Text(sourceLabel(sub.source, installed), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        },
                        leadingContent = { Avatar(shown.name, shown.avatar, size = Sizes.avatar, source = sub.source) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clip(MaterialTheme.shapes.medium).clickable(onClickLabel = openLabel, role = Role.Button) {
                            onDismiss()
                            shell.nav.openSubscription(sub)
                        },
                    )
                }
                if (left.size < channels.size) item(key = "left-out") { LeftOutNote(channels.size - left.size, Modifier.padding(vertical = Spacing.sm)) }
            }
        }
    }
}
