package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

public sealed interface PlayerAction {
    public data object TogglePlay : PlayerAction
    public data class SeekBy(val millis: Long) : PlayerAction
    public data class SeekToFraction(val fraction: Float) : PlayerAction
    public data class Volume(val delta: Float) : PlayerAction
    public data object ToggleMute : PlayerAction
    public data object ToggleFullscreen : PlayerAction
    public data object ToggleTheater : PlayerAction
    public data object ToggleSubtitles : PlayerAction
    public data class FrameStep(val forward: Boolean) : PlayerAction
    public data class Speed(val up: Boolean) : PlayerAction
    public data object Next : PlayerAction
    public data object Previous : PlayerAction
    public data object Screenshot : PlayerAction
    public data object ToggleStats : PlayerAction
    public data object AddBookmark : PlayerAction
}

/**
 * [key] is a single printed character ("k", ",", "<", "5") or one of "Space", "Left", "Right", "Up", "Down"; the action it has in [keymap], if it is a player one.
 * 0-9 always jump to that tenth of the item.
 */
public fun shortcutFor(key: String, shift: Boolean, ctrl: Boolean, alt: Boolean = false, keymap: Keymap = Keymap.Default): PlayerAction? {
    val combo = KeyCombo.of(key, shift, ctrl, alt)
    keymap.actionFor(combo)?.player?.let { return it }
    if (ctrl || alt) return null
    return combo.key.singleOrNull()?.takeIf { it in '0'..'9' }?.let { PlayerAction.SeekToFraction((it - '0') / 10f) }
}
