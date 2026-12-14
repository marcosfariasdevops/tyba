package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Animations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AnimationsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Appearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ColorCorrectionIntensityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ColorCorrectionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ColorCorrectionScopePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CorrectionIntensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CorrectionScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.appearance
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AppearanceTest {
    @Test fun defaultsWhenNothingIsSet() = runTest {
        assertEquals(Appearance(), testGraph().prefs.appearance().first())
    }

    @Test fun reflectsEachPrefChange() = runTest {
        val lib = testGraph()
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
