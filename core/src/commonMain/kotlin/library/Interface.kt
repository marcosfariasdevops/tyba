package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

// why: the layout and the gestures fit the device in hand, and backups skip device.* keys
public const val UI_LAYOUT_SETTING: String = "device.ui.layout"
public const val GESTURES_SETTING: String = "device.gestures"
public const val GESTURE_SETTING_PREFIX: String = "device.gestures."

/** AUTO picks from the window's size and orientation; DESKTOP keeps the side rail or top header; MOBILE keeps the bottom bar. */
public enum class UiLayout { AUTO, DESKTOP, MOBILE }

/** The player's touch gestures. */
public enum class Gesture {
    /** Swipe up on the video: enter fullscreen. */
    SWIPE_UP_FULLSCREEN,
    /** Swipe down on the fullscreen video: leave fullscreen. */
    SWIPE_DOWN_EXIT_FULLSCREEN,
    /** Vertical drag on the right half of the fullscreen video: volume. */
    DRAG_VOLUME,
}

/** [enabled] is the master switch; a gesture works only when it is on and the gesture is not in [off]. */
public data class GestureSettings(val enabled: Boolean = true, val off: Set<Gesture> = emptySet()) {
    public fun on(g: Gesture): Boolean = enabled && g !in off
}

/** Unset or unknown = AUTO. */
public fun Library.uiLayout(): Flow<UiLayout> =
    db.settings().observe(UI_LAYOUT_SETTING).map { v -> UiLayout.entries.firstOrNull { it.name == v } ?: UiLayout.AUTO }

/** AUTO deletes the key. */
public suspend fun Library.setUiLayout(l: UiLayout) {
    if (l == UiLayout.AUTO) db.settings().delete(UI_LAYOUT_SETTING) else db.settings().put(Setting(UI_LAYOUT_SETTING, l.name))
}

/** Everything defaults to on; only "false" turns a switch off. */
public fun Library.gestures(): Flow<GestureSettings> {
    val s = db.settings()
    return combine(listOf(s.observe(GESTURES_SETTING)) + Gesture.entries.map { s.observe(GESTURE_SETTING_PREFIX + it.name) }) { v ->
        GestureSettings(v[0] != "false", Gesture.entries.filterIndexed { i, _ -> v[i + 1] == "false" }.toSet())
    }
}

/** On deletes the key; off stores "false". */
public suspend fun Library.setGesturesEnabled(on: Boolean): Unit = putFlag(GESTURES_SETTING, on)

public suspend fun Library.setGestureEnabled(g: Gesture, on: Boolean): Unit = putFlag(GESTURE_SETTING_PREFIX + g.name, on)

private suspend fun Library.putFlag(key: String, on: Boolean) {
    if (on) db.settings().delete(key) else db.settings().put(Setting(key, "false"))
}
