package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AppearanceTest {
    @Test fun defaultsWhenNothingIsSet() = runTest {
        assertEquals(Appearance(), testLibrary().appearance().first())
    }

    @Test fun reflectsEachPrefChange() = runTest {
        val lib = testLibrary()
        lib.set(HighContrastPref, true)
        lib.set(AnimationsPref, Animations.OFF)
        lib.set(ColorCorrectionPref, CorrectionType.DEUTERANOPIA)
        lib.set(ColorCorrectionIntensityPref, CorrectionIntensity.STRONG)
        lib.set(ColorCorrectionScopePref, CorrectionScope.WHOLE_APP)
        lib.set(ThemePalettePref, ThemePalette.TYBA)
        lib.set(ThemeModePref, ThemeMode.DARK)
        lib.set(UiLayoutPref, UiLayout.TABLET)
        assertEquals(
            Appearance(true, Animations.OFF, CorrectionType.DEUTERANOPIA, CorrectionIntensity.STRONG, CorrectionScope.WHOLE_APP, ThemePalette.TYBA, ThemeMode.DARK, UiLayout.TABLET),
            lib.appearance().first(),
        )
        lib.set(ThemeModePref, ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, lib.appearance().first().mode)
    }
}
