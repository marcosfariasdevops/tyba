package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppShortcutsTest {
    private fun ctrl(key: String, shift: Boolean = false) = appShortcutFor(key, shift, ctrl = true)

    @Test fun ctrlCombinationsMapToTheirActions() {
        assertEquals(AppShortcut.Quit, ctrl("q"))
        assertEquals(AppShortcut.CloseWindow, ctrl("w"))
        assertEquals(AppShortcut.OpenSettings, ctrl(","))
        assertEquals(AppShortcut.GoFeed, ctrl("1"))
        assertEquals(AppShortcut.GoLibrary, ctrl("2"))
        assertEquals(AppShortcut.GoBrowse, ctrl("3"))
        assertEquals(AppShortcut.RefreshFeed, ctrl("r"))
        assertEquals(AppShortcut.TogglePictureInPicture, ctrl("p", shift = true))
        assertEquals(AppShortcut.ToggleMiniPlayer, ctrl("m", shift = true))
        assertEquals(AppShortcut.ShowShortcuts, ctrl("/"))
    }

    @Test fun f5RefreshesAndHelpNeedsNoCtrlOutsideTextFields() {
        assertEquals(AppShortcut.RefreshFeed, appShortcutFor("F5", shift = false, ctrl = false))
        assertEquals(AppShortcut.ShowShortcuts, appShortcutFor("?", shift = true, ctrl = false))
        assertEquals(AppShortcut.ShowShortcuts, appShortcutFor("/", shift = true, ctrl = false))
        assertNull(appShortcutFor("/", shift = false, ctrl = false))
    }

    @Test fun typingKeepsPrintableKeysButNotCtrlOrF5() {
        assertNull(appShortcutFor("?", shift = true, ctrl = false, typing = true))
        assertEquals(AppShortcut.Quit, appShortcutFor("q", shift = false, ctrl = true, typing = true))
        assertEquals(AppShortcut.RefreshFeed, appShortcutFor("F5", shift = false, ctrl = false, typing = true))
    }

    @Test fun plainLettersAndDigitsAreLeftToThePlayer() {
        for (k in listOf("q", "w", "r", "m", "p", ",", "1", "2", "3")) assertNull(appShortcutFor(k, shift = false, ctrl = false), k)
        assertNull(appShortcutFor("p", shift = true, ctrl = false))
    }

    @Test fun shiftAndAltChangeTheCombination() {
        assertNull(ctrl("q", shift = true))
        assertNull(ctrl("p"))
        assertNull(ctrl("m"))
        assertNull(ctrl("1", shift = true))
        assertNull(appShortcutFor("q", shift = false, ctrl = true, alt = true))
        assertNull(appShortcutFor("F5", shift = false, ctrl = false, alt = true))
    }

    @Test fun ctrlKLAndPlayerScreenshotAreNotApp() {
        assertNull(ctrl("k"))
        assertNull(ctrl("l"))
        assertNull(ctrl("s"))
    }
}
