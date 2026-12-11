package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.pointerInput
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BOOK_TEXT_SIZE_STEP

private const val BOOK_WHEEL_GAP_MS = 250L

/** Reader-local keyboard actions in the ebook reader (docs/reader.md). */
internal enum class BookKeyAction {
    NEXT_PAGE,
    PREV_PAGE,
    FIRST_PAGE,
    LAST_PAGE,
    NEXT_CHAPTER,
    PREV_CHAPTER,
    FONT_INCREASE,
    FONT_DECREASE,
    FONT_RESET,
    TOGGLE_FULLSCREEN,
    FIND,
    TOGGLE_TOC,
    TOGGLE_SETTINGS,
    TOGGLE_BOOKMARK,
    CYCLE_SPREAD,
    TOGGLE_CHROME,
    JUMP_BACK,
    ESCAPE,
}

/** Maps a key press and modifier flags to a [BookKeyAction], mirroring horizontal keys when [rtl]. */
internal fun bookKeyAction(key: Key, ctrl: Boolean, shift: Boolean, alt: Boolean, rtl: Boolean): BookKeyAction? {
    if (alt) return null
    val visualNext = if (rtl) Key.DirectionLeft else Key.DirectionRight
    val visualBack = if (rtl) Key.DirectionRight else Key.DirectionLeft
    if (ctrl) {
        return when (key) {
            visualNext -> BookKeyAction.NEXT_CHAPTER
            visualBack -> BookKeyAction.PREV_CHAPTER
            Key.Equals, Key.Plus, Key.NumPadAdd -> BookKeyAction.FONT_INCREASE
            Key.Minus, Key.NumPadSubtract -> BookKeyAction.FONT_DECREASE
            Key.F -> if (shift) null else BookKeyAction.FIND
            Key.Zero, Key.NumPad0 -> BookKeyAction.FONT_RESET
            else -> null
        }
    }
    return when (key) {
        Key.PageDown, Key.DirectionDown, visualNext, Key.J -> BookKeyAction.NEXT_PAGE
        Key.PageUp, Key.DirectionUp, visualBack, Key.K -> BookKeyAction.PREV_PAGE
        Key.Spacebar -> if (shift) BookKeyAction.PREV_PAGE else BookKeyAction.NEXT_PAGE
        Key.MoveHome -> BookKeyAction.FIRST_PAGE
        Key.MoveEnd -> BookKeyAction.LAST_PAGE
        Key.RightBracket -> BookKeyAction.NEXT_CHAPTER
        Key.LeftBracket -> BookKeyAction.PREV_CHAPTER
        Key.F11, Key.F -> BookKeyAction.TOGGLE_FULLSCREEN
        Key.T -> BookKeyAction.TOGGLE_TOC
        Key.S -> BookKeyAction.TOGGLE_SETTINGS
        Key.B -> BookKeyAction.TOGGLE_BOOKMARK
        Key.D -> BookKeyAction.CYCLE_SPREAD
        Key.M, Key.Enter, Key.NumPadEnter -> BookKeyAction.TOGGLE_CHROME
        Key.Backspace -> BookKeyAction.JUMP_BACK
        Key.Escape -> BookKeyAction.ESCAPE
        else -> null
    }
}

/** Mouse wheel turns pages in paged flow (250 ms burst debounce); Ctrl+wheel adjusts text size. */
internal fun Modifier.bookWheelTurns(key: Any, onTurn: (Int) -> Unit, onZoom: (Int) -> Unit): Modifier = pointerInput(key) {
    var last = 0L
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type != PointerEventType.Scroll) continue
            val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: 0f
            e.changes.forEach { it.consume() }
            if (dy == 0f) continue
            if (e.keyboardModifiers.isCtrlPressed) {
                onZoom(if (dy < 0f) BOOK_TEXT_SIZE_STEP else -BOOK_TEXT_SIZE_STEP)
            } else {
                val now = e.changes.firstOrNull()?.uptimeMillis ?: 0L
                if (now - last > BOOK_WHEEL_GAP_MS) {
                    last = now
                    onTurn(if (dy > 0f) 1 else -1)
                }
            }
        }
    }
}
