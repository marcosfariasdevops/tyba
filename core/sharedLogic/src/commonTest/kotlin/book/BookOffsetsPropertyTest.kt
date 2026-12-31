package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.pair
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BookOffsetsPropertyTest {
    private val block: Arb<Block> = Arb.pair(Arb.int(0..3), Arb.string(0..12)).map { (kind, text) ->
        when (kind) {
            0 -> Block.Image(text)
            1 -> Block.Rule
            2 -> Block.Heading(1, listOf(Run(text)))
            else -> Block.Paragraph(listOf(Run(text), Run(text, setOf(TextMark.BOLD))))
        }
    }
    private val chapter: Arb<BookChapter> = Arb.list(block, 0..20).map { BookChapter("c", null, it) }
    private val document: Arb<BookDocument> = Arb.list(chapter, 1..5).map { BookDocument("T", chapters = it) }

    @Test fun anOffsetSurvivesAPositionRoundTrip() = runTest {
        checkAll(props(), document) { doc ->
            for (o in 0 until doc.length) assertEquals(o, doc.offsetOf(doc.positionOf(o)))
        }
    }

    @Test fun positionsNeverMoveBackwardsAsOffsetsGrow() = runTest {
        checkAll(props(), document) { doc ->
            var last = -1
            for (o in 0 until doc.length) {
                val at = doc.offsetOf(doc.positionOf(o))
                assertTrue(at > last)
                last = at
            }
        }
    }

    @Test fun anyStringConvertsWithoutThrowing() = runTest {
        checkAll(props(), Arb.string()) { htmlBlocks(it) }
        checkAll(props(), Arb.string()) { htmlBlocks("<p>$it</p><ul><li>$it<table><td>$it") }
    }
}
