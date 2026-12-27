package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KeymapTest {
    private fun ctrl(key: String) = KeyCombo(key, ctrl = true)
    private fun Keymap.bound(s: Shortcut, index: Int?, combo: KeyCombo) = assertIs<Bind.Bound>(bind(s, index, combo)).keymap

    @Test fun everyDefaultKeyIsOnItsOwnActionAndNoneIsShared() {
        val all = Shortcut.entries.flatMap { s -> s.defaults.map { it to s } }
        assertEquals(all.size, all.map { it.first }.toSet().size)
        for ((k, s) in all) {
            assertEquals(s, Keymap.Default.actionFor(k), k.encoded)
            assertTrue(k.allowedFor(s), k.encoded)
        }
    }

    @Test fun noDefaultSitsOnAFixedKey() {
        for (s in Shortcut.entries) for (k in s.defaults) assertNull(FixedShortcut.entries.firstOrNull { k in it.keys }, k.encoded)
    }

    @Test fun recordingOverAKeyMovesTheAction() {
        val map = Keymap.Default.bound(Shortcut.Quit, 0, ctrl("x"))
        assertEquals(listOf(ctrl("x")), map.keys(Shortcut.Quit))
        assertEquals(AppShortcut.Quit, appShortcutFor("x", shift = false, ctrl = true, keymap = map))
        assertNull(appShortcutFor("q", shift = false, ctrl = true, keymap = map))
        assertEquals(AppShortcut.Quit, appShortcutFor("q", shift = false, ctrl = true))
    }

    @Test fun anActionCanHaveSeveralKeysAndLoseOne() {
        val added = Keymap.Default.bound(Shortcut.ToggleMute, null, KeyCombo("n"))
        assertEquals(listOf(KeyCombo("m"), KeyCombo("n")), added.keys(Shortcut.ToggleMute))
        assertEquals(PlayerAction.ToggleMute, shortcutFor("n", false, false, keymap = added))
        val removed = added.remove(Shortcut.ToggleMute, 0)
        assertNull(shortcutFor("m", false, false, keymap = removed))
        assertEquals(PlayerAction.ToggleMute, shortcutFor("n", false, false, keymap = removed))
        assertEquals(emptyList(), removed.remove(Shortcut.ToggleMute, 0).keys(Shortcut.ToggleMute))
    }

    @Test fun anActionWithNoKeyStaysUnboundWhileOthersKeepTheirs() {
        val none = Keymap.Default.remove(Shortcut.Quit, 0)
        assertEquals(emptyList(), none.keys(Shortcut.Quit))
        assertEquals(AppShortcut.CloseWindow, appShortcutFor("w", shift = false, ctrl = true, keymap = none))
    }

    @Test fun aKeyAnotherActionHoldsNamesItsOwner() {
        val r = Keymap.Default.bind(Shortcut.GoFeed, null, ctrl("q"))
        assertEquals(Bind.Taken(KeyOwner.Action(Shortcut.Quit)), r)
    }

    @Test fun conflictingStoredCombosKeepTheFirstAction() {
        val map = Keymap.decode("""{"Quit":["ctrl+x"],"GoFeed":["ctrl+x"]}""")!!
        assertEquals(Shortcut.Quit, map.actionFor(ctrl("x")))
        assertEquals(KeyOwner.Action(Shortcut.Quit), map.owner(ctrl("x")))
        assertEquals(listOf(ctrl("x")), map.keys(Shortcut.Quit))
        assertEquals(listOf(ctrl("x")), map.keys(Shortcut.GoFeed))
    }

    @Test fun replaceMovesTheKeyFromItsOwner() {
        val map = Keymap.Default.replace(Shortcut.GoFeed, null, ctrl("q"))
        assertEquals(emptyList(), map.keys(Shortcut.Quit))
        assertEquals(listOf(ctrl("1"), ctrl("q")), map.keys(Shortcut.GoFeed))
        assertEquals(AppShortcut.GoFeed, appShortcutFor("q", shift = false, ctrl = true, keymap = map))
    }

    @Test fun fixedKeysCannotBeTaken() {
        for (k in listOf(ctrl("k"), ctrl("l"), KeyCombo("esc"), KeyCombo("5"))) {
            val r = assertIs<Bind.Taken>(Keymap.Default.bind(Shortcut.ToggleMute, null, k))
            assertIs<KeyOwner.Fixed>(r.owner)
        }
        assertEquals(Keymap.Default.keys(Shortcut.ToggleMute), Keymap.Default.replace(Shortcut.ToggleMute, null, ctrl("k")).keys(Shortcut.ToggleMute) - ctrl("k"))
    }

    @Test fun bareKeysAreForPlayerActionsOnly() {
        assertEquals(Bind.NeedsModifier, Keymap.Default.bind(Shortcut.Quit, 0, KeyCombo("x")))
        assertIs<Bind.Bound>(Keymap.Default.bind(Shortcut.Quit, 0, KeyCombo("f9")))
        assertIs<Bind.Bound>(Keymap.Default.bind(Shortcut.Quit, 0, KeyCombo("x", alt = true)))
        assertIs<Bind.Bound>(Keymap.Default.bind(Shortcut.ToggleMute, 0, KeyCombo("x")))
    }

    @Test fun resetPutsOneActionBackAndOthersGiveItsKeysUp() {
        val moved = Keymap.Default.replace(Shortcut.GoFeed, null, ctrl("q"))
        val back = moved.reset(Shortcut.Quit)
        assertEquals(listOf(ctrl("q")), back.keys(Shortcut.Quit))
        assertEquals(listOf(ctrl("1")), back.keys(Shortcut.GoFeed))
        assertEquals(Keymap.Default, back)
        assertTrue(moved.isDefault(Shortcut.CloseWindow) && !moved.isDefault(Shortcut.Quit))
    }

    @Test fun resetOneLeavesTheOthersChanged() {
        val map = Keymap.Default.bound(Shortcut.Quit, 0, ctrl("x")).bound(Shortcut.ToggleMute, 0, KeyCombo("n"))
        val back = map.reset(Shortcut.Quit)
        assertEquals(listOf(ctrl("q")), back.keys(Shortcut.Quit))
        assertEquals(listOf(KeyCombo("n")), back.keys(Shortcut.ToggleMute))
        assertTrue(Keymap.Default.isUnchanged && !back.isUnchanged)
    }

    @Test fun anActionPutBackOnItsDefaultsIsNotStored() {
        assertEquals(Keymap.Default, Keymap.Default.bound(Shortcut.Quit, 0, ctrl("x")).bound(Shortcut.Quit, 0, ctrl("q")))
    }

    @Test fun aNewDefaultStillReachesAnUntouchedAction() {
        val stored = Keymap.decode("""{"Quit":["ctrl+x"]}""")!!
        assertEquals(Shortcut.GoFeed.defaults, stored.keys(Shortcut.GoFeed))
        assertEquals(Keymap.Default, Keymap.decode("{}"))
    }

    @Test fun aKeyTheUserClaimedBeatsAnUntouchedDefault() {
        val stored = Keymap.decode("""{"GoFeed":["ctrl+q"]}""")!!
        assertEquals(AppShortcut.GoFeed, appShortcutFor("q", shift = false, ctrl = true, keymap = stored))
        assertEquals(emptyList(), stored.keys(Shortcut.Quit))
    }

    @Test fun storedFormRoundTripsAndSkipsWhatItDoesNotKnow() {
        val map = Keymap.Default.bound(Shortcut.Quit, null, KeyCombo("x", ctrl = true, shift = true)).remove(Shortcut.ToggleMute, 0)
        assertEquals(map, Keymap.decode(map.encode()))
        assertEquals(Keymap.Default.bound(Shortcut.Quit, 0, ctrl("x")), Keymap.decode("""{"Quit":["ctrl+x","+"],"Gone":["a"]}"""))
        assertNull(Keymap.decode("nope"))
    }

    @Test fun shiftedQuestionMarkIsOneKey() {
        assertEquals(KeyCombo("?"), KeyCombo.of("/", shift = true, ctrl = false))
        assertEquals(KeyCombo("?"), KeyCombo.of("?", shift = true, ctrl = false))
        assertEquals(KeyCombo("p", ctrl = true, shift = true), KeyCombo.parse("shift+ctrl+P"))
        assertNull(KeyCombo.parse("ctrl+"))
        assertNull(KeyCombo.parse("hyper+k"))
    }

    @Test fun playerRemapKeepsTheDigitJumps() {
        val map = Keymap.Default.bound(Shortcut.ToggleFullscreen, 0, KeyCombo("g"))
        assertEquals(PlayerAction.ToggleFullscreen, shortcutFor("g", false, false, keymap = map))
        assertNull(shortcutFor("f", false, false, keymap = map))
        assertEquals(PlayerAction.SeekToFraction(0.5f), shortcutFor("5", false, false, keymap = map))
    }
}
