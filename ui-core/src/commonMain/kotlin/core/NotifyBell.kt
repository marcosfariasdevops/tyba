package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.inbox_show
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_channel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_channel_mode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_mode_always
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_mode_default
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_mode_never
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_unavailable
import org.jetbrains.compose.resources.stringResource

val NotifyMode.icon: ImageVector
    get() = when (this) {
        NotifyMode.DEFAULT -> Icons.Default.Notifications
        NotifyMode.ALWAYS -> Icons.Default.NotificationsActive
        NotifyMode.NEVER -> Icons.Default.NotificationsOff
    }

@Composable
fun NotifyMode.label(): String = stringResource(
    when (this) {
        NotifyMode.DEFAULT -> CoreRes.string.notify_mode_default
        NotifyMode.ALWAYS -> CoreRes.string.notify_mode_always
        NotifyMode.NEVER -> CoreRes.string.notify_mode_never
    },
)

/**
 * The three states of a channel's bell as menu rows, [current] checked; a row closes the menu with [dismiss] and hands its mode to [onPick].
 * Where nothing can notify ([LocalBackgroundChecks]), one disabled row says so in their place.
 */
@Composable
fun NotifyMenuItems(current: NotifyMode, onPick: (NotifyMode) -> Unit, dismiss: () -> Unit) {
    if (!LocalBackgroundChecks.current) {
        DropdownMenuItem({ Text(stringResource(CoreRes.string.notify_unavailable)) }, {}, leadingIcon = { Icon(Icons.Default.NotificationsOff, null) }, enabled = false)
        return
    }
    listOf(NotifyMode.DEFAULT, NotifyMode.ALWAYS, NotifyMode.NEVER).forEach { mode ->
        DropdownMenuItem(
            { Text(stringResource(CoreRes.string.notify_channel_mode, mode.label())) },
            {
                dismiss()
                onPick(mode)
            },
            leadingIcon = { Icon(mode.icon, null) },
            trailingIcon = { if (current == mode) Icon(Icons.Default.Check, null) },
        )
    }
}

/** Whether the Inbox shows a follow, [shown], as a checkbox row beside its bell's; it hands the new state to [onChange] and leaves the menu open, so the change is seen. */
@Composable
fun InboxMenuItem(shown: Boolean, onChange: (Boolean) -> Unit) {
    DropdownMenuItem(
        { Text(stringResource(CoreRes.string.inbox_show)) },
        { onChange(!shown) },
        Modifier.semantics {
            role = Role.Checkbox
            toggleableState = ToggleableState(shown)
        },
        leadingIcon = { Icon(Icons.Default.Inbox, null) },
        // why: the row is the one target (m3-compliance MENU-15), so the checkbox only draws the state
        trailingIcon = { Checkbox(shown, null) },
    )
}

/**
 * The page's bell of a followed channel or series: shows [current] and opens a menu with the picker, whose pick goes to [onPick], and the
 * "Show in Inbox" checkbox, [inInbox], whose change goes to [onInbox] (`SubscriptionRepository.setNotify` and `setShowInInbox` in the ViewModel).
 */
@Composable
fun NotifyBellAction(current: NotifyMode, onPick: (NotifyMode) -> Unit, inInbox: Boolean, onInbox: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundAction(current.icon, stringResource(CoreRes.string.notify_channel), { open = true })
        DropdownMenu(open, { open = false }) {
            NotifyMenuItems(current, onPick) { open = false }
            HorizontalDivider()
            InboxMenuItem(inInbox, onInbox)
        }
    }
}
