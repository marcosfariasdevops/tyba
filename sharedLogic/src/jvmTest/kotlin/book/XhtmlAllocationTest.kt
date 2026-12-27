package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertTrue

class XhtmlAllocationTest {
    private val threads = ManagementFactory.getThreadMXBean() as ThreadMXBean

    // why: bytes allocated count the copying a parse does, and unlike its time do not depend on the machine
    private fun allocated(lines: Int): Long {
        val html = "<body>" + "a line of a book that keeps every line apart with a break<br/>\n".repeat(lines) + "</body>"
        val before = threads.currentThreadAllocatedBytes
        htmlBlocks(html)
        return threads.currentThreadAllocatedBytes - before
    }

    @Test fun aChapterOfBrokenLinesCostsInProportionToItsLength() {
        allocated(1_000)
        val small = allocated(1_000)
        val large = allocated(4_000)
        assertTrue(large < 8 * small, "4 times the lines allocated $large bytes, after $small")
    }
}
