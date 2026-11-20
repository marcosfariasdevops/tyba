package io.gitlab.marcosfariasdev.tyba.core.player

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

/** [key] is a single printed character ("k", ",", "<", "5") or one of "Space", "Left", "Right", "Up", "Down". */
public fun shortcutFor(key: String, shift: Boolean, ctrl: Boolean, alt: Boolean = false): PlayerAction? {
    val k = key.lowercase()
    if (ctrl || alt) return if (ctrl && !alt && k == "s") PlayerAction.Screenshot else null
    return when (k) {
        "space", "k" -> PlayerAction.TogglePlay
        "j" -> PlayerAction.SeekBy(-10_000)
        "l" -> PlayerAction.SeekBy(10_000)
        "left" -> PlayerAction.SeekBy(-5_000)
        "right" -> PlayerAction.SeekBy(5_000)
        "up" -> PlayerAction.Volume(0.05f)
        "down" -> PlayerAction.Volume(-0.05f)
        "f" -> PlayerAction.ToggleFullscreen
        "t" -> PlayerAction.ToggleTheater
        "m" -> PlayerAction.ToggleMute
        "c" -> PlayerAction.ToggleSubtitles
        "," -> if (shift) PlayerAction.Speed(false) else PlayerAction.FrameStep(false)
        "." -> if (shift) PlayerAction.Speed(true) else PlayerAction.FrameStep(true)
        "<" -> PlayerAction.Speed(false)
        ">" -> PlayerAction.Speed(true)
        "n" -> if (shift) PlayerAction.Next else null
        "p" -> if (shift) PlayerAction.Previous else null
        "i" -> PlayerAction.ToggleStats
        "b" -> PlayerAction.AddBookmark
        else -> k.singleOrNull()?.takeIf { it in '0'..'9' }?.let { PlayerAction.SeekToFraction((it - '0') / 10f) }
    }
}
