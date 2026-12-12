package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

/** What an app-wide desktop shortcut asks for; the player's own keys are [PlayerAction]. */
public enum class AppShortcut {
    Quit,
    CloseWindow,
    OpenSettings,
    GoFeed,
    GoLibrary,
    GoBrowse,
    RefreshFeed,
    TogglePictureInPicture,
    ToggleMiniPlayer,
    ShowShortcuts,
    ToggleSfw,
}

/**
 * [key] is named as in [shortcutFor] ("q", ",", "1", "/", "?") plus "F5". With [typing] (a text field has focus) only Ctrl combinations
 * and function keys act, so printable keys stay text; Ctrl+K and Ctrl+L belong to the search field and the lock, and are not here.
 */
public fun appShortcutFor(key: String, shift: Boolean, ctrl: Boolean, alt: Boolean = false, typing: Boolean = false, keymap: Keymap = Keymap.Default): AppShortcut? {
    val combo = KeyCombo.of(key, shift, ctrl, alt)
    if (typing && !combo.ctrl && !combo.isFunctionKey) return null
    return keymap.actionFor(combo)?.app
}
