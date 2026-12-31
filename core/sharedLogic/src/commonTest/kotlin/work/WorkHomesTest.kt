package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import kotlin.test.Test
import kotlin.test.assertEquals

private val a = WorkKey("a", "1")
private val b = WorkKey("b", "1")
private val c = WorkKey("c", "1")

class WorkHomesTest {
    @Test
    fun `a source that points at another is in that work`() {
        assertEquals(mapOf(a to a, b to a), workHomes(mapOf(a to a, b to a)))
    }

    @Test
    fun `a chain ends at the last source it points at`() {
        assertEquals(mapOf(c to a, b to a, a to a), workHomes(mapOf(c to b, b to a)))
    }

    @Test
    fun `two joins in opposite directions meet at the smallest key on every device`() {
        val expected = mapOf(a to a, b to a, c to a)

        assertEquals(expected, workHomes(mapOf(c to b, b to a, a to b)))
        assertEquals(expected, workHomes(mapOf(a to b, b to a, c to b)))
    }
}
