package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.type
import io.gitlab.marcosfariasdev.tyba.core.player.AppShortcut
import io.gitlab.marcosfariasdev.tyba.core.player.appShortcutFor
import io.gitlab.marcosfariasdev.tyba.ui.player.keyName

/** The app-wide shortcut this key press asks for; [typing] when a text field may have focus. */
fun KeyEvent.appShortcut(typing: Boolean): AppShortcut? {
    if (type != KeyEventType.KeyDown) return null
    return appShortcutFor(keyName(this) ?: return null, isShiftPressed, isCtrlPressed, isAltPressed, typing)
}
