package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.shortcutFor
import io.gitlab.marcosfariasdev.tyba.sharedui.core.keyName

/**
 * Turns hardware key presses into [PlayerAction]s, as [keymap] binds them. The caller must give the player a
 * `FocusRequester` plus `focusable()` so key events reach it.
 */
fun Modifier.playerShortcuts(keymap: Keymap, onAction: (PlayerAction) -> Unit): Modifier = onPreviewKeyEvent { e ->
    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
    val name = keyName(e) ?: return@onPreviewKeyEvent false
    val action = shortcutFor(name, e.isShiftPressed, e.isCtrlPressed, e.isAltPressed, keymap)
    action?.let(onAction)
    action != null
}
