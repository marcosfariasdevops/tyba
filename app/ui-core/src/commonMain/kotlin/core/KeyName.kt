package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.utf16CodePoint

// why: listed key by key, since a Key's code is packed differently on each platform (Android keeps it in the upper 32 bits), so the distance between two codes is not the distance between two letters
private val CharacterKeys: Map<Key, String> = buildMap {
    listOf(Key.A, Key.B, Key.C, Key.D, Key.E, Key.F, Key.G, Key.H, Key.I, Key.J, Key.K, Key.L, Key.M, Key.N, Key.O, Key.P, Key.Q, Key.R, Key.S, Key.T, Key.U, Key.V, Key.W, Key.X, Key.Y, Key.Z).forEachIndexed { i, key -> put(key, ('a' + i).toString()) }
    listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine).forEachIndexed { i, key -> put(key, i.toString()) }
    listOf(Key.NumPad0, Key.NumPad1, Key.NumPad2, Key.NumPad3, Key.NumPad4, Key.NumPad5, Key.NumPad6, Key.NumPad7, Key.NumPad8, Key.NumPad9).forEachIndexed { i, key -> put(key, i.toString()) }
}

fun keyName(e: KeyEvent): String? = when (val k = e.key) {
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

    else -> CharacterKeys[k]
        // Layouts where "<" / ">" / "?" are their own keys.
        ?: e.utf16CodePoint.takeIf { k == Key.Unknown && (it == '<'.code || it == '>'.code || it == '?'.code) }?.let { it.toChar().toString() }
}
