package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalette
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PortalAppearance
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaDark
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TybaLight
import io.gitlab.marcosfariasdev.tyba.sharedui.core.portalTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.themeColors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SystemThemeTest {
    private val blue = Color(0xFF3584E4)

    @Test fun colorSchemeMaps() {
        assertEquals(true, portalTheme(PortalAppearance(colorScheme = 1)).dark)
        assertEquals(false, portalTheme(PortalAppearance(colorScheme = 2)).dark)
        assertNull(portalTheme(PortalAppearance(colorScheme = 0)).dark)
    }

    @Test fun accentSeedsDynamic() {
        assertNull(portalTheme(PortalAppearance()).dynamic)
        val dynamic = assertNotNull(portalTheme(PortalAppearance(blue, 1)).dynamic)
        assertNotEquals(TybaDark.primary, dynamic(true).primary)
        assert(dynamic(false).background.luminance() > 0.8f)
    }

    @Test fun endToEnd() {
        assertEquals(TybaDark, themeColors(ThemePalette.DYNAMIC, ThemeMode.SYSTEM, portalTheme(PortalAppearance())))
        assertEquals(TybaLight, themeColors(ThemePalette.DYNAMIC, ThemeMode.SYSTEM, portalTheme(PortalAppearance(colorScheme = 2))))
        assertEquals(TybaLight, themeColors(ThemePalette.TYBA, ThemeMode.SYSTEM, portalTheme(PortalAppearance(blue, 2))))
    }
}
