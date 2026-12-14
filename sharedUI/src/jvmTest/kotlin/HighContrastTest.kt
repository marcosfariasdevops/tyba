package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Accessibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaHighContrast
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaLight
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastRatio
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class HighContrastTest {
    private val c = TybaHighContrast

    @Test fun whiteOnBlackIs21() = assertEquals(21.0, contrastRatio(Color.White, Color.Black), 0.01)

    @Test fun textPairsMeetAAA() {
        val pairs = mapOf(
            "onBackground/background" to (c.onBackground to c.background),
            "onSurface/surface" to (c.onSurface to c.surface),
            "onSurface/containerLowest" to (c.onSurface to c.surfaceContainerLowest),
            "onSurface/containerLow" to (c.onSurface to c.surfaceContainerLow),
            "onSurface/container" to (c.onSurface to c.surfaceContainer),
            "onSurface/containerHigh" to (c.onSurface to c.surfaceContainerHigh),
            "onSurface/containerHighest" to (c.onSurface to c.surfaceContainerHighest),
            "onSurfaceVariant/surface" to (c.onSurfaceVariant to c.surface),
            "onSurfaceVariant/surfaceVariant" to (c.onSurfaceVariant to c.surfaceVariant),
            "onSurfaceVariant/containerHigh" to (c.onSurfaceVariant to c.surfaceContainerHigh),
            "primary/background" to (c.primary to c.background),
            "primary/container" to (c.primary to c.surfaceContainer),
            "onPrimary/primary" to (c.onPrimary to c.primary),
            "onPrimaryContainer/primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
            "onSecondaryContainer/secondaryContainer" to (c.onSecondaryContainer to c.secondaryContainer),
            "onTertiary/tertiary" to (c.onTertiary to c.tertiary),
            "onError/error" to (c.onError to c.error),
            "error/background" to (c.error to c.background),
            "tertiary/background" to (c.tertiary to c.background),
        )
        pairs.forEach { (name, p) -> assertTrue(contrastRatio(p.first, p.second) >= 7.0, "$name ${contrastRatio(p.first, p.second)}") }
    }

    @Test fun nonTextMeets3() {
        assertTrue(contrastRatio(c.outline, c.background) >= 3.0)
        assertTrue(contrastRatio(c.secondaryContainer, c.background) >= 3.0)
    }

    @Test fun isYellow() = assertEquals(Color(0xFFFFE500), c.primary)

    @Test fun highContrastOverridesLight() = runComposeUiTest {
        var on: Color? = null
        var off: Color? = null
        setContent {
            TybaTheme(Accessibility(highContrast = true), TybaLight) { on = MaterialTheme.colorScheme.background }
            TybaTheme(Accessibility(), TybaLight) { off = MaterialTheme.colorScheme.background }
        }
        waitForIdle()
        assertEquals(Color.Black, on)
        assertEquals(TybaLight.background, off)
    }

    @Test fun themePicksScheme() = runComposeUiTest {
        var on: Pair<Color, Color>? = null
        var off: Color? = null
        setContent {
            TestHost(testGraph(), Accessibility(highContrast = true)) { on = MaterialTheme.colorScheme.background to MaterialTheme.colorScheme.onSurface }
            TestHost(testGraph()) { off = MaterialTheme.colorScheme.background }
        }
        waitForIdle()
        assertEquals(Color.Black to Color.White, on)
        assertEquals(Color(0xFF0B0A10), off)
    }
}
