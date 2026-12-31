package io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

// why: the layout and the gestures fit the device in hand, and backups skip device.* keys
public const val UI_LAYOUT_SETTING: String = "device.ui.layout"
public const val GESTURES_SETTING: String = "device.gestures"
public const val GESTURE_SETTING_PREFIX: String = "device.gestures."

public enum class UiLayout { AUTO, DESKTOP, TABLET, PHONE }

public enum class Gesture {
    SWIPE_UP_FULLSCREEN,
    SWIPE_DOWN_EXIT_FULLSCREEN,
    SWIPE_DOWN_MINIMIZE,
    DRAG_BRIGHTNESS,
    DRAG_VOLUME,
    DOUBLE_TAP_SEEK,
    HOLD_SPEED,
    PINCH_ZOOM,
}

// why: the master switch keeps each gesture's own choice, so turning it back on restores them
public data class GestureSettings(val enabled: Boolean = true, val off: Set<Gesture> = emptySet()) {
    public fun on(g: Gesture): Boolean = enabled && g !in off
}

public val UiLayoutPref: Pref<UiLayout> = Pref(UI_LAYOUT_SETTING, PrefScope.DEVICE, UiLayout.AUTO, { it.name }) { v ->
    // why: PHONE was stored as MOBILE before TABLET existed
    if (v == "MOBILE") UiLayout.PHONE else UiLayout.entries.firstOrNull { it.name == v }
}

// why: the default (on) stores nothing, like the theme settings
public val GesturesPref: Pref<Boolean> = boolPref(GESTURES_SETTING, PrefScope.DEVICE, true)

public fun gesturePref(g: Gesture): Pref<Boolean> = boolPref(GESTURE_SETTING_PREFIX + g.name, PrefScope.DEVICE, true)

/** On: the volume drag moves the system's media volume and the player stays at 100%. Off (the default): the player's own volume. */
public val SystemVolumePref: Pref<Boolean> = boolPref("device.player.systemVolume", PrefScope.DEVICE, false)

/** On: the brightness drag writes the system's brightness, where the app may. Off (the default): the player's window only. */
public val SystemBrightnessPref: Pref<Boolean> = boolPref("device.player.systemBrightness", PrefScope.DEVICE, false)

public fun PrefStore.gestures(): Flow<GestureSettings> = combine(listOf(pref(GesturesPref)) + Gesture.entries.map { pref(gesturePref(it)) }) { v ->
    GestureSettings(v[0], Gesture.entries.filterIndexed { i, _ -> !v[i + 1] }.toSet())
}
