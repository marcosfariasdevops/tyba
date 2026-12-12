package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.ui.input.key.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BookKeysTest {
    @Test fun plainKeysTurnPagesAndMirrorInRtl() {
        assertEquals(BookKeyAction.NEXT_PAGE, bookKeyAction(Key.DirectionRight, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.PREV_PAGE, bookKeyAction(Key.DirectionLeft, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.PREV_PAGE, bookKeyAction(Key.DirectionRight, ctrl = false, shift = false, alt = false, rtl = true))
        assertEquals(BookKeyAction.NEXT_PAGE, bookKeyAction(Key.DirectionLeft, ctrl = false, shift = false, alt = false, rtl = true))

        assertEquals(BookKeyAction.NEXT_PAGE, bookKeyAction(Key.Spacebar, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.PREV_PAGE, bookKeyAction(Key.Spacebar, ctrl = false, shift = true, alt = false, rtl = false))
        assertEquals(BookKeyAction.NEXT_PAGE, bookKeyAction(Key.J, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.PREV_PAGE, bookKeyAction(Key.K, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.FIRST_PAGE, bookKeyAction(Key.MoveHome, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.LAST_PAGE, bookKeyAction(Key.MoveEnd, ctrl = false, shift = false, alt = false, rtl = false))
    }

    @Test fun findShortcutIsDistinctFromFullscreen() {
        assertEquals(BookKeyAction.FIND, bookKeyAction(Key.F, ctrl = true, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.FIND, bookKeyAction(Key.F, ctrl = true, shift = false, alt = false, rtl = true))
        assertNull(bookKeyAction(Key.F, ctrl = true, shift = true, alt = false, rtl = false))
        assertEquals(BookKeyAction.TOGGLE_FULLSCREEN, bookKeyAction(Key.F, ctrl = false, shift = false, alt = false, rtl = false))
    }

    @Test fun readerControlsAndChapterKeys() {
        assertEquals(BookKeyAction.NEXT_CHAPTER, bookKeyAction(Key.RightBracket, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.PREV_CHAPTER, bookKeyAction(Key.LeftBracket, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.NEXT_CHAPTER, bookKeyAction(Key.DirectionRight, ctrl = true, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.PREV_CHAPTER, bookKeyAction(Key.DirectionLeft, ctrl = true, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.PREV_CHAPTER, bookKeyAction(Key.DirectionRight, ctrl = true, shift = false, alt = false, rtl = true))
        assertEquals(BookKeyAction.NEXT_CHAPTER, bookKeyAction(Key.DirectionLeft, ctrl = true, shift = false, alt = false, rtl = true))

        assertEquals(BookKeyAction.FONT_INCREASE, bookKeyAction(Key.Equals, ctrl = true, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.FONT_DECREASE, bookKeyAction(Key.Minus, ctrl = true, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.FONT_RESET, bookKeyAction(Key.Zero, ctrl = true, shift = false, alt = false, rtl = false))

        assertEquals(BookKeyAction.TOGGLE_FULLSCREEN, bookKeyAction(Key.F11, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.TOGGLE_FULLSCREEN, bookKeyAction(Key.F, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.TOGGLE_TOC, bookKeyAction(Key.T, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.TOGGLE_SETTINGS, bookKeyAction(Key.S, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.CYCLE_SPREAD, bookKeyAction(Key.D, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.TOGGLE_CHROME, bookKeyAction(Key.M, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.TOGGLE_BOOKMARK, bookKeyAction(Key.B, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.JUMP_BACK, bookKeyAction(Key.Backspace, ctrl = false, shift = false, alt = false, rtl = false))
        assertEquals(BookKeyAction.ESCAPE, bookKeyAction(Key.Escape, ctrl = false, shift = false, alt = false, rtl = false))
        assertNull(bookKeyAction(Key.F, ctrl = false, shift = false, alt = true, rtl = false))
    }
}
