package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

/** How long the player's controls stay up after the last interaction while playing. */
public const val CONTROLS_HIDE_AFTER_MS: Long = 3000

/**
 * When the player's controls auto-hide. Every transition takes the caller's clock reading [now] in ms; the caller waits until
 * [hideAt] and then calls [tick]. Controls hide only while playing, with no menu open and nothing in them focused.
 */
public data class ControlsAutoHide(
    /** Whether the controls are up; the player also draws them whenever playback is paused. */
    val shown: Boolean = true,
    val playing: Boolean = false,
    val menuOpen: Boolean = false,
    /** A screen reader or keyboard focus is inside the controls. */
    val focused: Boolean = false,
    /** When the controls were last shown or interacted with. */
    val since: Long = 0,
    val hideAfterMillis: Long = CONTROLS_HIDE_AFTER_MS,
) {
    /** The clock reading at which [tick] hides the controls; null while nothing will hide them. */
    val hideAt: Long? get() = if (shown && playing && !menuOpen && !focused) since + hideAfterMillis else null

    /** A key press or pointer move: shows the controls and restarts the timer. */
    public fun interact(now: Long): ControlsAutoHide = copy(shown = true, since = now)

    /** A touch landing on the video: keeps controls that are up alive and leaves hidden ones hidden, so the tap that follows decides. */
    public fun press(now: Long): ControlsAutoHide = if (shown) interact(now) else this

    /** Call when playback, the menu or focus changes: shows the controls and restarts the timer, as an interaction does. */
    public fun inputs(playing: Boolean, menuOpen: Boolean, focused: Boolean, now: Long): ControlsAutoHide =
        copy(playing = playing, menuOpen = menuOpen, focused = focused).interact(now)

    /** Hides the controls once [now] reaches [hideAt]. */
    public fun tick(now: Long): ControlsAutoHide = if (hideAt?.let { now >= it } == true) copy(shown = false) else this

    /** A touch tap on the video: hides the controls when they are up during playback ([playingNow]), else shows them. */
    public fun tap(playingNow: Boolean, now: Long): ControlsAutoHide = if (shown && playingNow) copy(shown = false) else interact(now)
}
