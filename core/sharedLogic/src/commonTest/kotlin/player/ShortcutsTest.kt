package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.AddBookmark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.FrameStep
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.Next
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.Previous
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.Screenshot
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.SeekBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.SeekToFraction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.Speed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.ToggleFullscreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.ToggleMute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.TogglePlay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.ToggleStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.ToggleSubtitles
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.ToggleTheater
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction.Volume
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ShortcutsTest {
    private fun k(key: String, shift: Boolean = false, ctrl: Boolean = false) = shortcutFor(key, shift, ctrl)

    @Test fun table() {
        assertEquals(TogglePlay, k("Space"))
        assertEquals(TogglePlay, k("k"))
        assertEquals(SeekBy(-10_000), k("j"))
        assertEquals(SeekBy(10_000), k("l"))
        assertEquals(SeekBy(-5_000), k("Left"))
        assertEquals(SeekBy(5_000), k("Right"))
        assertEquals(Volume(0.05f), k("Up"))
        assertEquals(Volume(-0.05f), k("Down"))
        assertEquals(ToggleFullscreen, k("f"))
        assertEquals(ToggleTheater, k("t"))
        assertEquals(ToggleMute, k("m"))
        assertEquals(ToggleSubtitles, k("c"))
        assertEquals(FrameStep(false), k(","))
        assertEquals(FrameStep(true), k("."))
        assertEquals(Speed(false), k("<"))
        assertEquals(Speed(true), k(">"))
        assertEquals(Next, k("N", shift = true))
        assertEquals(Previous, k("P", shift = true))
        assertEquals(Screenshot, k("s", ctrl = true))
        assertEquals(ToggleStats, k("i"))
        assertEquals(AddBookmark, k("b"))
        for (n in 0..9) assertEquals(SeekToFraction(n / 10f), k("$n"))
    }

    @Test fun shiftedPunctuation() {
        assertEquals(k("<"), k(",", shift = true))
        assertEquals(k(">"), k(".", shift = true))
    }

    @Test fun leavesAppShortcutsAlone() {
        assertNull(k("k", ctrl = true))
        assertNull(shortcutFor("k", false, false, alt = true))
        assertNull(k("N"))
        assertNull(k("p"))
        assertNull(k("S"))
    }
}
