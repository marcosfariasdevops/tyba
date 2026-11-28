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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setNotify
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

/** The three states of a channel's bell as menu rows, the current one checked. */
@Composable
internal fun NotifyMenuItems(library: Library, sub: Subscription, dismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    listOf(NotifyMode.DEFAULT, NotifyMode.ALWAYS, NotifyMode.NEVER).forEach { mode ->
        DropdownMenuItem(
            { Text(stringResource(Res.string.notify_channel_mode, mode.label())) },
            {
                dismiss()
                scope.launch { library.setNotify(sub, mode) }
            },
            leadingIcon = { Icon(mode.icon, null) },
            trailingIcon = { if (sub.notify == mode) Icon(Icons.Default.Check, null) },
        )
    }
}

/** The channel page's bell: shows [sub]'s state and opens the picker. */
@Composable
internal fun NotifyBellAction(library: Library, sub: Subscription) {
    var open by remember { mutableStateOf(false) }
    Box {
        BarAction(sub.notify.icon, stringResource(Res.string.notify_channel), { open = true })
        DropdownMenu(open, { open = false }) { NotifyMenuItems(library, sub) { open = false } }
    }
}
