package io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance

import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

// why: the system accent and light/dark belong to the device, and backups skip device.* keys
public const val THEME_PALETTE_SETTING: String = "device.theme.palette"
public const val THEME_MODE_SETTING: String = "device.theme.mode"
public const val COVER_COLOURS_SETTING: String = "device.theme.coverColours"

/** DYNAMIC uses the system's colours where it has them (Android 12+, a Linux accent); TYBA is the app's purple. */
public enum class ThemePalette { DYNAMIC, TYBA }

/** SYSTEM follows the OS light/dark preference. */
public enum class ThemeMode { SYSTEM, LIGHT, DARK }

public val ThemePalettePref: Pref<ThemePalette> = enumPref(THEME_PALETTE_SETTING, PrefScope.DEVICE, ThemePalette.DYNAMIC)
public val ThemeModePref: Pref<ThemeMode> = enumPref(THEME_MODE_SETTING, PrefScope.DEVICE, ThemeMode.SYSTEM)

/** Whether a detail page shows its cover's colour behind its header. */
public val CoverColoursPref: Pref<Boolean> = boolPref(COVER_COLOURS_SETTING, PrefScope.DEVICE, true)

/** What the app root reads together to dress the window: theme, accessibility, color correction and layout. */
public data class Appearance(
    val highContrast: Boolean = HighContrastPref.default,
    val animations: Animations = AnimationsPref.default,
    val correction: CorrectionType = ColorCorrectionPref.default,
    val correctionIntensity: CorrectionIntensity = ColorCorrectionIntensityPref.default,
    val correctionScope: CorrectionScope = ColorCorrectionScopePref.default,
    val palette: ThemePalette = ThemePalettePref.default,
    val mode: ThemeMode = ThemeModePref.default,
    val layout: UiLayout = UiLayoutPref.default,
    val coverColours: Boolean = CoverColoursPref.default,
)

public fun PrefStore.appearance(): Flow<Appearance> {
    val access = combine(pref(HighContrastPref), pref(AnimationsPref), pref(ColorCorrectionPref), pref(ColorCorrectionIntensityPref), pref(ColorCorrectionScopePref)) { c, a, t, i, s ->
        Appearance(highContrast = c, animations = a, correction = t, correctionIntensity = i, correctionScope = s)
    }
    return combine(access, pref(ThemePalettePref), pref(ThemeModePref), pref(UiLayoutPref), pref(CoverColoursPref)) { a, p, m, l, c -> a.copy(palette = p, mode = m, layout = l, coverColours = c) }
}
