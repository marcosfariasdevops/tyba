package io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref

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

public val HighContrastPref: Pref<Boolean> = boolPref(HIGH_CONTRAST_SETTING, PrefScope.SYNCED, false)
public val AnimationsPref: Pref<Animations> = enumPref(ANIMATIONS_SETTING, PrefScope.SYNCED, Animations.SYSTEM)

public const val COLOR_CORRECTION_SETTING: String = "accessibility.colorCorrection"
public const val COLOR_CORRECTION_INTENSITY_SETTING: String = "accessibility.colorCorrectionIntensity"
public const val COLOR_CORRECTION_SCOPE_SETTING: String = "accessibility.colorCorrectionScope"

/** The color-vision deficiency the app corrects for; OFF leaves colors as they are. */
public enum class CorrectionType { OFF, PROTANOPIA, DEUTERANOPIA, TRITANOPIA }

/** How strongly colors are shifted. */
public enum class CorrectionIntensity { LIGHT, MEDIUM, STRONG }

/** APP_COLORS corrects the theme, segment and live colors; WHOLE_APP also corrects images and video. */
public enum class CorrectionScope { APP_COLORS, WHOLE_APP }

public val ColorCorrectionPref: Pref<CorrectionType> = enumPref(COLOR_CORRECTION_SETTING, PrefScope.SYNCED, CorrectionType.OFF)
public val ColorCorrectionIntensityPref: Pref<CorrectionIntensity> = enumPref(COLOR_CORRECTION_INTENSITY_SETTING, PrefScope.SYNCED, CorrectionIntensity.MEDIUM)
public val ColorCorrectionScopePref: Pref<CorrectionScope> = enumPref(COLOR_CORRECTION_SCOPE_SETTING, PrefScope.SYNCED, CorrectionScope.APP_COLORS)
