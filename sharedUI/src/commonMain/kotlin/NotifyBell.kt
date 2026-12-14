package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_channel_mode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_mode_always
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_mode_default
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_mode_never
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal val NotifyMode.icon: ImageVector
    get() = when (this) {
        NotifyMode.DEFAULT -> Icons.Default.Notifications
        NotifyMode.ALWAYS -> Icons.Default.NotificationsActive
        NotifyMode.NEVER -> Icons.Default.NotificationsOff
    }

@Composable
internal fun NotifyMode.label(): String = stringResource(
    when (this) {
        NotifyMode.DEFAULT -> Res.string.notify_mode_default
        NotifyMode.ALWAYS -> Res.string.notify_mode_always
        NotifyMode.NEVER -> Res.string.notify_mode_never
    },
)

/** [NotifyMenuItems] that stores the pick in [library]; a screen on a ViewModel takes the form with `onPick`. */
@Composable
internal fun NotifyMenuItems(library: Library, sub: Subscription, dismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    NotifyMenuItems(sub.notify, { mode -> scope.launch { library.subscriptions.setNotify(sub, mode) } }, dismiss)
}

/** The three states of a channel's bell as menu rows, [current] checked; a row closes the menu with [dismiss] and hands its mode to [onPick]. */
@Composable
internal fun NotifyMenuItems(current: NotifyMode, onPick: (NotifyMode) -> Unit, dismiss: () -> Unit) {
    listOf(NotifyMode.DEFAULT, NotifyMode.ALWAYS, NotifyMode.NEVER).forEach { mode ->
        DropdownMenuItem(
            { Text(stringResource(Res.string.notify_channel_mode, mode.label())) },
            {
                dismiss()
                onPick(mode)
            },
            leadingIcon = { Icon(mode.icon, null) },
            trailingIcon = { if (current == mode) Icon(Icons.Default.Check, null) },
        )
    }
}

/** [NotifyBellAction] that stores the pick in [library]; a screen on a ViewModel takes the form with `onPick`. */
@Composable
internal fun NotifyBellAction(library: Library, sub: Subscription) {
    val scope = rememberCoroutineScope()
    NotifyBellAction(sub.notify) { mode -> scope.launch { library.subscriptions.setNotify(sub, mode) } }
}

/** The channel page's bell: shows [current] and opens the picker, whose pick goes to [onPick] (`SubscriptionRepository.setNotify` in the ViewModel). */
@Composable
internal fun NotifyBellAction(current: NotifyMode, onPick: (NotifyMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        BarAction(current.icon, stringResource(Res.string.notify_channel), { open = true })
        DropdownMenu(open, { open = false }) { NotifyMenuItems(current, onPick) { open = false } }
    }
}
