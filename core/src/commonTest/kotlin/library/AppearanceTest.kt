package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppearanceTest {
    @Test fun defaults() = runTest {
        val lib = testLibrary()
        assertEquals(ThemePalette.DYNAMIC, lib.themePalette().first())
        assertEquals(ThemeMode.SYSTEM, lib.themeMode().first())
    }

    @Test fun roundTrip() = runTest {
        val lib = testLibrary()
        lib.setThemePalette(ThemePalette.TYBA)
        lib.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemePalette.TYBA, lib.themePalette().first())
        assertEquals(ThemeMode.LIGHT, lib.themeMode().first())
        lib.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, lib.themeMode().first())
    }

    @Test fun defaultRemovesTheKey() = runTest {
        val lib = testLibrary()
        lib.setThemePalette(ThemePalette.TYBA)
        lib.setThemeMode(ThemeMode.DARK)
        lib.setThemePalette(ThemePalette.DYNAMIC)
        lib.setThemeMode(ThemeMode.SYSTEM)
        assertNull(lib.db.settings().observe(THEME_PALETTE_SETTING).first())
        assertNull(lib.db.settings().observe(THEME_MODE_SETTING).first())
    }

    @Test fun garbageReadsAsDefault() = runTest {
        val lib = testLibrary()
        lib.db.settings().put(Setting(THEME_PALETTE_SETTING, "bogus"))
        lib.db.settings().put(Setting(THEME_MODE_SETTING, "bogus"))
        assertEquals(ThemePalette.DYNAMIC, lib.themePalette().first())
        assertEquals(ThemeMode.SYSTEM, lib.themeMode().first())
    }

    @Test fun keysAreDeviceLocal() {
        assertTrue(THEME_PALETTE_SETTING.startsWith("device."))
        assertTrue(THEME_MODE_SETTING.startsWith("device."))
    }
}
