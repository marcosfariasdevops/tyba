package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MergeTest {
    @Test fun mergesAndGroups() = runTest {
        val lib = testLibrary()
        val a = Subscription(YOUTUBE_SOURCE, "UCa", "A")
        val b = Subscription(YOUTUBE_SOURCE, "UCb", "B")
        assertEquals(ImportResult(1, 0, 1), lib.subscriptions.importAll(listOf(a), listOf("Music" to listOf(a.key))))
        val r = lib.subscriptions.importAll(listOf(a, b, b), listOf("Music" to listOf(b.key), "Empty" to listOf(SubKey("x", "y"))))
        assertEquals(ImportResult(1, 1, 1), r)
        assertEquals(listOf("Music"), lib.db.groups().list().map { it.name })
        assertEquals(2, lib.db.groups().listMembers().size)
    }
}
