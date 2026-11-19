package io.gitlab.marcosfariasdev.tyba.core.library

// why: no `device.` prefix, so a backup carries them to the next device
public const val HIGH_CONTRAST_SETTING: String = "accessibility.highContrast"
public const val ANIMATIONS_SETTING: String = "accessibility.animations"

/** SYSTEM follows the OS "remove animations" switch; ON and OFF override it. */
public enum class Animations { SYSTEM, ON, OFF }

public fun Animations.reduced(systemReduced: Boolean): Boolean = when (this) {
    Animations.SYSTEM -> systemReduced
    Animations.ON -> false
    Animations.OFF -> true
}

public val HighContrastPref: Pref<Boolean> = boolPref(HIGH_CONTRAST_SETTING, false)
public val AnimationsPref: Pref<Animations> = enumPref(ANIMATIONS_SETTING, Animations.SYSTEM)
