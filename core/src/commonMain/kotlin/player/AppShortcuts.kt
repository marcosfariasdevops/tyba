package io.gitlab.marcosfariasdev.tyba.core.player

/** What an app-wide desktop shortcut asks for; the player's own keys are [PlayerAction]. */
public enum class AppShortcut {
    Quit, CloseWindow, OpenSettings, GoFeed, GoLibrary, GoBrowse, RefreshFeed, TogglePictureInPicture, ToggleMiniPlayer, ShowShortcuts,
}

/**
 * [key] is named as in [shortcutFor] ("q", ",", "1", "/", "?") plus "F5". With [typing] (a text field has focus) only Ctrl combinations
 * and F5 act, so printable keys stay text; Ctrl+K and Ctrl+L belong to the search field and the lock, and are not here.
 */
public fun appShortcutFor(key: String, shift: Boolean, ctrl: Boolean, alt: Boolean = false, typing: Boolean = false): AppShortcut? {
    if (alt) return null
    val k = key.lowercase()
    if (!ctrl) return when {
        k == "f5" -> AppShortcut.RefreshFeed
        !typing && (k == "?" || (k == "/" && shift)) -> AppShortcut.ShowShortcuts
        else -> null
    }
    if (k == "/") return AppShortcut.ShowShortcuts
    if (shift) return when (k) {
        "p" -> AppShortcut.TogglePictureInPicture
        "m" -> AppShortcut.ToggleMiniPlayer
        else -> null
    }
    return when (k) {
        "q" -> AppShortcut.Quit
        "w" -> AppShortcut.CloseWindow
        "," -> AppShortcut.OpenSettings
        "1" -> AppShortcut.GoFeed
        "2" -> AppShortcut.GoLibrary
        "3" -> AppShortcut.GoBrowse
        "r" -> AppShortcut.RefreshFeed
        else -> null
    }
}
