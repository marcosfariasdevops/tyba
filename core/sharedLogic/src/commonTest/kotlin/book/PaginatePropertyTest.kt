package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.pair
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PaginatePropertyTest {
    private val measured: Arb<MeasuredBlock> = Arb.pair(Arb.list(Arb.int(1..60), 1..30), Arb.pair(Arb.int(0..20), Arb.boolean())).map { (heights, extra) ->
        var sum = 0f
        MeasuredBlock(
            heights.map {
                sum += it
                sum
            },
            heights.indices.map { it * 7 },
            extra.first.toFloat(),
            extra.second,
        )
    }
    private val chapter: Arb<List<MeasuredBlock>> = Arb.list(measured, 1..40)
    private val pageHeight: Arb<Float> = Arb.int(50..800).map { it.toFloat() }

    private fun lines(b: MeasuredBlock) = b.lineBottoms.size

    @Test fun slicesAreContiguousAndCoverEveryLineOnce() = runTest {
        checkAll(props(), chapter, pageHeight) { blocks, h ->
            val pages = paginate(blocks, h)
            assertEquals(PageMark(0, 0), pages.first().from)
            assertEquals(PageMark(blocks.size, 0), pages.last().to)
            val _ = pages.zipWithNext { a, b -> assertEquals(a.to, b.from) }
            var covered = 0
            for (p in pages) {
                var m = p.from
                while (m != p.to) {
                    covered++
                    m = if (m.line + 1 == lines(blocks[m.block])) PageMark(m.block + 1, 0) else PageMark(m.block, m.line + 1)
                }
            }
            assertEquals(blocks.sumOf { lines(it) }, covered)
        }
    }

    @Test fun noMultiLinePageExceedsItsHeight() = runTest {
        checkAll(props(), chapter, pageHeight) { blocks, h ->
            for (p in paginate(blocks, h)) {
                var used = 0f
                var m = p.from
                var count = 0
                while (m != p.to) {
                    val b = blocks[m.block]
                    if (m.line == 0 && m != p.from) used += b.spaceBefore
                    used += b.lineBottoms[m.line] - (if (m.line == 0) 0f else b.lineBottoms[m.line - 1])
                    count++
                    m = if (m.line + 1 == lines(b)) PageMark(m.block + 1, 0) else PageMark(m.block, m.line + 1)
                }
                assertTrue(count == 1 || used <= h + 0.5f)
            }
        }
    }

    @Test fun pageOfInvertsStart() = runTest {
        checkAll(props(), chapter, pageHeight) { blocks, h ->
            val pages = paginate(blocks, h)
            pages.forEachIndexed { i, p ->
                val (b, c) = p.start(blocks)
                assertEquals(i, pages.pageOf(blocks, b, c))
            }
        }
    }

    @Test fun aHeadingRunNeverEndsAPageUnlessItOpensIt() = runTest {
        checkAll(props(), chapter, pageHeight) { blocks, h ->
            for (p in paginate(blocks, h)) {
                if (p.to.block == 0 || p.to.line != 0 || p.to.block >= blocks.size) continue
                val last = p.to.block - 1
                if (!blocks[last].keepWithNext) continue
                val opens = (p.from.block..last).all { blocks[it].keepWithNext }
                assertTrue(opens)
            }
        }
    }
}
