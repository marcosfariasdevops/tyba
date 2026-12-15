package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.core.parseAccent
import io.gitlab.marcosfariasdev.tyba.sharedui.core.parseColorScheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.parseSettingChanged
import io.gitlab.marcosfariasdev.tyba.sharedui.core.readPortalAppearance
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PortalTest {
    @Test fun colorScheme() {
        assertEquals(1, parseColorScheme("(<uint32 1>,)"))
        assertEquals(2, parseColorScheme("(<<uint32 2>>,)"))
        assertEquals(0, parseColorScheme("(<uint32 0>,)"))
        assertEquals(1, parseColorScheme("<uint32 1>"))
        assertNull(parseColorScheme(""))
        assertNull(parseColorScheme("Error: GDBus.Error:org.freedesktop.portal.Error.NotFound: no such key"))
    }

    private fun near(a: Float, b: Double) = assertTrue(kotlin.math.abs(a - b) < 0.01, "$a vs $b")

    @Test fun accent() {
        val c = assertNotNull(parseAccent("(<(0.2078, 0.5176, 0.8941)>,)"))
        near(c.red, 0.2078)
        near(c.green, 0.5176)
        near(c.blue, 0.8941)
        val d = assertNotNull(parseAccent("(<<(1.0, 0.0, 0.5)>>,)"))
        near(d.red, 1.0)
        near(d.green, 0.0)
        near(d.blue, 0.5)
        assertNull(parseAccent("(<(-1.0, -1.0, -1.0)>,)"))
        assertNull(parseAccent("garbage"))
    }

    @Test fun settingChanged() {
        val p = "/org/freedesktop/portal/desktop: org.freedesktop.portal.Settings.SettingChanged"
        assertEquals("color-scheme" to "<uint32 2>", parseSettingChanged("$p ('org.freedesktop.appearance', 'color-scheme', <uint32 2>)"))
        assertEquals("accent-color" to "<(0.1, 0.2, 0.3)>", parseSettingChanged("$p ('org.freedesktop.appearance', 'accent-color', <(0.1, 0.2, 0.3)>)"))
        assertNull(parseSettingChanged("$p ('org.gnome.desktop.interface', 'color-scheme', <'x'>)"))
    }

    @Test fun readNeverThrows() {
        runBlocking { withTimeout(5000) { readPortalAppearance() } }
    }
}
