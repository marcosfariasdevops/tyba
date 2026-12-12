package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class WatchReaderTest {
    @Test fun pagedPositionUsesTheFirstPageInReadingOrder() {
        val layout = ReaderLayout(listOf(listOf(0), listOf(2, 1), listOf(3, 4)))
        val shared = ComicPosition(2, 750)

        assertEquals(1, layout.screenOf(shared.page))
        assertEquals(ComicPosition(1), layout.watchPosition(shared))
    }

    @Test fun splitHalvesShareOnePosition() {
        val layout = ReaderLayout(listOf(listOf(0), listOf(0), listOf(1)), listOf(1, 2, 0))

        assertEquals(layout.watchPosition(0), layout.watchPosition(1))
        assertEquals(ComicPosition(0), layout.watchPosition(1))
    }

    @Test fun verticalOffsetsAreIndependentOfLocalPageWidth() {
        val piece = ColumnItem(page = 3, slice = 0, count = 1)

        assertEquals(ComicPosition(3, 250), piece.watchPosition(scrolled = 150, height = 600))
        assertEquals(ComicPosition(3, 250), piece.watchPosition(scrolled = 225, height = 900))
        assertEquals(225, piece.watchScrollOffset(thousandths = 250, height = 900))
    }

    @Test fun verticalOffsetsMeasureTheWholeStripEvenWhenItIsSliced() {
        val piece = ColumnItem(page = 3, slice = 2, count = 4)
        val position = piece.watchPosition(scrolled = 200, height = 400)

        assertEquals(ComicPosition(3, 625), position)
        assertEquals(2, position.watchSlice(4))
        assertEquals(300, piece.watchScrollOffset(position.thousandths, height = 600))
        assertEquals(ComicPosition(3, 999), ColumnItem(3, 3, 4).watchPosition(scrolled = 450, height = 400))
    }

    @Test fun followingAStateOrReturningToItDoesNotSendAPage() = runTest {
        val shown = MutableStateFlow<ComicPosition?>(ComicPosition(0))
        val sent = mutableListOf<ComicPosition>()
        backgroundScope.launch { watchPageChanges(shown, ComicPosition(1), settleMillis = 300).collect { sent += it } }
        runCurrent()

        shown.value = ComicPosition(2)
        runCurrent()
        advanceTimeBy(200)
        shown.value = ComicPosition(1)
        runCurrent()
        advanceTimeBy(300)
        runCurrent()

        assertEquals(emptyList(), sent)
    }

    @Test fun verticalTurnsSendOnlyTheLastSettledPosition() = runTest {
        val shown = MutableStateFlow<ComicPosition?>(ComicPosition(1))
        val sent = mutableListOf<ComicPosition>()
        backgroundScope.launch { watchPageChanges(shown, ComicPosition(1), settleMillis = 300).collect { sent += it } }
        runCurrent()

        shown.value = ComicPosition(2, 100)
        runCurrent()
        advanceTimeBy(250)
        shown.value = null
        runCurrent()
        advanceTimeBy(300)
        runCurrent()
        assertEquals(emptyList(), sent)

        shown.value = ComicPosition(3, 450)
        runCurrent()
        advanceTimeBy(299)
        assertEquals(emptyList(), sent)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(ComicPosition(3, 450)), sent)
    }

    @Test fun aNewStateAndARejectionCancelUnsentScrolls() = runTest {
        val updates = MutableSharedFlow<ComicUpdate>()
        val shown = MutableStateFlow<ComicPosition?>(ComicPosition(0))
        val sent = mutableListOf<ComicPosition>()
        val jumps = mutableListOf<ComicPosition>()
        backgroundScope.launch {
            followComicPositions(
                updates,
                settled = shown,
                localPosition = { it },
                settleMillis = 300,
                jump = { position, _ ->
                    jumps += position
                    shown.value = position
                },
                send = { _, position -> sent += position },
            )
        }
        runCurrent()

        updates.emit(ComicUpdate(ComicPosition(0)))
        runCurrent()
        shown.value = ComicPosition(2, 100)
        runCurrent()
        advanceTimeBy(200)
        updates.emit(ComicUpdate(ComicPosition(3, 250)))
        runCurrent()
        advanceTimeBy(300)
        runCurrent()
        assertEquals(listOf(ComicPosition(3, 250)), jumps)
        assertEquals(emptyList(), sent)

        shown.value = ComicPosition(4, 100)
        runCurrent()
        advanceTimeBy(200)
        updates.emit(ComicUpdate(ComicPosition(3, 250), rejected = true))
        runCurrent()
        advanceTimeBy(300)
        runCurrent()
        assertEquals(ComicPosition(3, 250), shown.value)
        assertEquals(listOf(ComicPosition(3, 250), ComicPosition(3, 250)), jumps)
        assertEquals(emptyList(), sent)
    }
}
