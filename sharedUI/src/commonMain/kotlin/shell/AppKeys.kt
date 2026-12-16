package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.type
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AppShortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.appShortcutFor
import io.gitlab.marcosfariasdev.tyba.sharedui.player.keyName

/** The app-wide shortcut this key press asks for under [keymap]; [typing] when a text field may have focus. */
fun KeyEvent.appShortcut(typing: Boolean, keymap: Keymap = Keymap.Default): AppShortcut? {
    if (type != KeyEventType.KeyDown) return null
    return appShortcutFor(keyName(this) ?: return null, isShiftPressed, isCtrlPressed, isAltPressed, typing, keymap)
}
