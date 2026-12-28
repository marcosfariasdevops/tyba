package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Animations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.AnimationsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Appearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionIntensityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionScopePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionIntensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CoverColoursPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.appearance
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
        lib.prefs.set(CoverColoursPref, false)
        assertEquals(
            Appearance(true, Animations.OFF, CorrectionType.DEUTERANOPIA, CorrectionIntensity.STRONG, CorrectionScope.WHOLE_APP, ThemePalette.TYBA, ThemeMode.DARK, UiLayout.TABLET, coverColours = false),
            lib.prefs.appearance().first(),
        )
        lib.prefs.set(ThemeModePref, ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, lib.prefs.appearance().first().mode)
    }
}
