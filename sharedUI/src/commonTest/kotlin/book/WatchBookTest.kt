package io.gitlab.marcosfariasdev.tyba.sharedui.book

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MeasuredBlock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.bookSpreadScreens
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.offsetOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.paginate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.RejectReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.host
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class WatchBookTest {
    private val document = BookDocument(
        "Book",
        chapters = listOf(
            BookChapter("first", null, listOf(Block.Preformatted("First chapter"))),
            BookChapter("second", null, listOf(Block.Rule, Block.Preformatted("0123456789"))),
            BookChapter("empty", null, emptyList()),
        ),
    )

    @Test fun theWireOffsetIsRelativeToTheSpineChapter() {
        val spot = BookPosition(1, 1, 5)
        val wire = ReaderPosition(1, 7)

        assertEquals(wire, document.watchPosition(spot))
        assertEquals(spot, document.bookPosition(wire))
        assertEquals(BookPosition(2, 0), document.bookPosition(ReaderPosition(2, 0)))
        assertEquals(BookPosition(1, 1, 10), document.bookPosition(ReaderPosition(1, Long.MAX_VALUE)))
        assertNull(document.bookPosition(ReaderPosition(3, 0)))
    }

    @Test fun leavingAChapterLandsOnTheNearEdgeOfItsNeighbour() {
        assertEquals(BookPosition(1, 0), document.chapters[1].edgePosition(1, forward = true))
        assertEquals(BookPosition(1, 1, 10), document.chapters[1].edgePosition(1, forward = false))
        assertEquals(BookPosition(2, 0, 0), document.chapters[2].edgePosition(2, forward = false))
    }

    @Test fun theSessionFollowsAnAbsoluteBookmarkUntilTheFirstChapterRelativeTurn() {
        val bookmark = BookPosition(1, 1, 5)
        val opened = SessionState(1, "host", positionMillis = document.offsetOf(bookmark).toLong())
        assertEquals(bookmark, document.sessionBookPosition(opened))
        assertEquals(BookPosition(0, 0, 4), document.sessionBookPosition(opened.copy(reader = ReaderPosition(0, 4))))
    }

    @Test fun differentlyPaginatedReadersFindThePageContainingTheSameOffset() {
        val measured = listOf(MeasuredBlock(listOf(10f, 20f, 30f, 40f), listOf(0, 3, 6, 9)))
        val target = BookPosition(0, 0, 7)

        assertEquals(2, watchScreenOf(target, measured, paginate(measured, 10f), bookSpreadScreens(4, false, false)))
        assertEquals(1, watchScreenOf(target, measured, paginate(measured, 20f), bookSpreadScreens(2, false, false)))
        assertEquals(1, watchScreenOf(target, measured, paginate(measured, 10f), bookSpreadScreens(4, true, true)))
    }

    @Test fun anOffsetOnEitherPageOfTheShownSpreadNeedsNoTurn() {
        val measured = listOf(MeasuredBlock(listOf(10f, 20f, 30f, 40f), listOf(0, 3, 6, 9)))
        val pages = paginate(measured, 10f)
        val screens = bookSpreadScreens(4, true, true)

        assertNull(watchScreenChange(BookPosition(0, 0, 5), measured, pages, screens, shown = 0))
        assertEquals(1, watchScreenChange(BookPosition(0, 0, 6), measured, pages, screens, shown = 0))
    }

    @Test fun onlyTheLatestExplicitNavigationIsSentAfterTheDebounce() = runTest {
        val control = TestBookSession()
        val watch = WatchBook(control, control.item.source, control.item.itemId, backgroundScope)
        watch.request { Command.Page(ReaderPosition(0, 3)) }
        advanceTimeBy(200)
        watch.request { Command.Page(ReaderPosition(1, 0)) }
        advanceTimeBy(299)
        assertTrue(control.commands.isEmpty())
        advanceTimeBy(1)
        runCurrent()
        assertEquals<List<Command>>(listOf(Command.Page(ReaderPosition(1, 0))), control.commands)

        control.state.value = control.state.value.copy(revision = 1, reader = ReaderPosition(1, 0))
        advanceTimeBy(500)
        assertEquals(1, control.commands.size)
    }

    @Test fun aNewHostPositionSupersedesAnUnsentTurn() = runTest {
        val control = TestBookSession()
        val watch = WatchBook(control, control.item.source, control.item.itemId, backgroundScope)
        watch.request { Command.Page(ReaderPosition(0, 3)) }
        advanceTimeBy(200)
        control.state.value = control.state.value.copy(revision = 1, reader = ReaderPosition(1, 0))
        advanceTimeBy(200)
        assertTrue(control.commands.isEmpty())
    }

    @Test fun switchingTheSessionToAnotherBookDiscardsAnUnsentTurn() = runTest {
        val control = TestBookSession()
        val watch = WatchBook(control, control.item.source, control.item.itemId, backgroundScope)
        watch.request { Command.Page(ReaderPosition(0, 3)) }
        advanceTimeBy(200)
        control.state.value = control.state.value.copy(revision = 1, item = control.item.copy(source = "another source"))
        advanceTimeBy(200)
        assertTrue(control.commands.isEmpty())
    }

    @Test fun aRejectionCancelsAnUnsentTurnAndRequestsReconciliation() = runTest {
        val control = TestBookSession()
        val watch = WatchBook(control, control.item.source, control.item.itemId, backgroundScope)
        watch.request { Command.Page(ReaderPosition(0, 3)) }
        advanceTimeBy(200)
        watch.reject()
        advanceTimeBy(200)
        assertTrue(control.commands.isEmpty())
        assertEquals(1, watch.correction)
    }

    private class TestBookSession : SessionControl {
        val item = WireItem(source = "source", itemId = "book", type = ContentType.BOOK, title = "Book", url = "")
        val commands = mutableListOf<Command>()
        override val selfId = "host"
        override val state = MutableStateFlow(SessionState(revision = 0, hostId = selfId, item = item))
        override val rejections = MutableSharedFlow<RejectReason>()

        override fun sessionNow(): Long? = null

        override suspend fun command(c: Command) {
            commands += c
        }

        override suspend fun ready(r: Readiness) = Unit
    }
}
