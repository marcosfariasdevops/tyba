package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

// why: Kotlin/Native ends the process on a stack overflow, so only the JVM and Android have one to catch
class Fb2GuardTest {
    @Test fun aParserStackOverflowIsRejectedAsNestedTooDeep() {
        val rejected = assertFailsWith<BookRejected> {
            readFb2Protected { throw StackOverflowError() }
        }
        assertEquals(BookRejection.BROKEN, rejected.reason)
    }
}
