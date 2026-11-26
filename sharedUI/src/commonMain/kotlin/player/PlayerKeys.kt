package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.shortcutFor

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

internal fun keyName(e: KeyEvent): String? = when (val k = e.key) {
    Key.Spacebar -> "Space"

    Key.DirectionLeft -> "Left"

    Key.DirectionRight -> "Right"

    Key.DirectionUp -> "Up"

    Key.DirectionDown -> "Down"

    Key.Comma -> ","

    Key.Period -> "."

    Key.Slash -> "/"

    Key.F1 -> "f1"

    Key.F2 -> "f2"

    Key.F3 -> "f3"

    Key.F4 -> "f4"

    Key.F5 -> "f5"

    Key.F6 -> "f6"

    Key.F7 -> "f7"

    Key.F8 -> "f8"

    Key.F9 -> "f9"

    Key.F10 -> "f10"

    Key.F11 -> "f11"

    Key.F12 -> "f12"

    Key.Enter -> "enter"

    Key.Tab -> "tab"

    Key.Delete -> "delete"

    Key.MoveHome -> "home"

    Key.MoveEnd -> "end"

    Key.PageUp -> "pageup"

    Key.PageDown -> "pagedown"

    Key.Minus -> "-"

    Key.Equals -> "="

    else -> when (k.keyCode) {
        in Key.A.keyCode..Key.Z.keyCode -> ('a' + (k.keyCode - Key.A.keyCode).toInt()).toString()

        in Key.Zero.keyCode..Key.Nine.keyCode -> ('0' + (k.keyCode - Key.Zero.keyCode).toInt()).toString()

        in Key.NumPad0.keyCode..Key.NumPad9.keyCode -> ('0' + (k.keyCode - Key.NumPad0.keyCode).toInt()).toString()

        // Layouts where "<" / ">" / "?" are their own keys.
        Key.Unknown.keyCode -> e.utf16CodePoint.takeIf { it == '<'.code || it == '>'.code || it == '?'.code }?.let { it.toChar().toString() }

        else -> null
    }
}
