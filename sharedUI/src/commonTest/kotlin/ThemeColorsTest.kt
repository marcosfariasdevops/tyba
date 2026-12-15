package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SystemTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaHighContrast
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaLight
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastRatio
import io.gitlab.marcosfariasdev.tyba.sharedui.core.seedScheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.themeColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ThemeColorsTest {
    private val c = TybaLight

    @Test fun lightPairsMeetAA() {
        val text = mapOf(
            "onSurface/surface" to (c.onSurface to c.surface),
            "onSurface/background" to (c.onSurface to c.background),
            "onSurface/lowest" to (c.onSurface to c.surfaceContainerLowest),
            "onSurface/low" to (c.onSurface to c.surfaceContainerLow),
            "onSurface/container" to (c.onSurface to c.surfaceContainer),
            "onSurface/high" to (c.onSurface to c.surfaceContainerHigh),
            "onSurface/highest" to (c.onSurface to c.surfaceContainerHighest),
            "onSurfaceVariant/surface" to (c.onSurfaceVariant to c.surface),
            "onSurfaceVariant/surfaceVariant" to (c.onSurfaceVariant to c.surfaceVariant),
            "onSurfaceVariant/high" to (c.onSurfaceVariant to c.surfaceContainerHigh),
            "onSurfaceVariant/highest" to (c.onSurfaceVariant to c.surfaceContainerHighest),
            "primary/surface" to (c.primary to c.surface),
            "primary/container" to (c.primary to c.surfaceContainer),
            "onPrimary/primary" to (c.onPrimary to c.primary),
            "onPrimaryContainer/primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
            "onSecondaryContainer/secondaryContainer" to (c.onSecondaryContainer to c.secondaryContainer),
            "onTertiary/tertiary" to (c.onTertiary to c.tertiary),
            "onError/error" to (c.onError to c.error),
            "error/surface" to (c.error to c.surface),
        )
        text.forEach { (n, p) -> assertTrue(contrastRatio(p.first, p.second) >= 4.5, "$n ${contrastRatio(p.first, p.second)}") }
        assertTrue(contrastRatio(c.outline, c.surface) >= 3.0)
    }

    private val dyn = SystemTheme(dynamic = { d -> if (d) TybaHighContrast else TybaLight })

    @Test fun picksScheme() {
        assertEquals(TybaDark, themeColors(ThemePalette.TYBA, ThemeMode.DARK, SystemTheme(dark = false)))
        assertEquals(TybaLight, themeColors(ThemePalette.TYBA, ThemeMode.LIGHT, SystemTheme.NONE))
        assertEquals(TybaLight, themeColors(ThemePalette.TYBA, ThemeMode.SYSTEM, SystemTheme(dark = false)))
        assertEquals(TybaDark, themeColors(ThemePalette.TYBA, ThemeMode.SYSTEM, SystemTheme.NONE))
        assertEquals(TybaDark, themeColors(ThemePalette.DYNAMIC, ThemeMode.SYSTEM, SystemTheme.NONE))
        assertEquals(TybaLight, themeColors(ThemePalette.DYNAMIC, ThemeMode.LIGHT, dyn))
        assertEquals(TybaHighContrast, themeColors(ThemePalette.DYNAMIC, ThemeMode.DARK, dyn))
        assertEquals(TybaDark, themeColors(ThemePalette.TYBA, ThemeMode.DARK, dyn))
    }

    @Test fun seedSchemeFollowsDarkness() {
        val seed = Color(0xFF3584E4)
        val d = seedScheme(seed, dark = true)
        assertNotEquals(TybaDark.primary, d.primary)
        assertTrue(d.background.luminance() < 0.1f)
        assertTrue(seedScheme(seed, dark = false).background.luminance() > 0.8f)
    }
}
