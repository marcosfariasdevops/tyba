package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AppearanceTest {
    @Test fun defaultsWhenNothingIsSet() = runTest {
        assertEquals(Appearance(), testLibrary().prefs.appearance().first())
    }

    @Test fun reflectsEachPrefChange() = runTest {
        val lib = testLibrary()
        lib.prefs.set(HighContrastPref, true)
        lib.prefs.set(AnimationsPref, Animations.OFF)
        lib.prefs.set(ColorCorrectionPref, CorrectionType.DEUTERANOPIA)
        lib.prefs.set(ColorCorrectionIntensityPref, CorrectionIntensity.STRONG)
        lib.prefs.set(ColorCorrectionScopePref, CorrectionScope.WHOLE_APP)
        lib.prefs.set(ThemePalettePref, ThemePalette.TYBA)
        lib.prefs.set(ThemeModePref, ThemeMode.DARK)
        lib.prefs.set(UiLayoutPref, UiLayout.TABLET)
        assertEquals(
            Appearance(true, Animations.OFF, CorrectionType.DEUTERANOPIA, CorrectionIntensity.STRONG, CorrectionScope.WHOLE_APP, ThemePalette.TYBA, ThemeMode.DARK, UiLayout.TABLET),
            lib.prefs.appearance().first(),
        )
        lib.prefs.set(ThemeModePref, ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, lib.prefs.appearance().first().mode)
    }
}
