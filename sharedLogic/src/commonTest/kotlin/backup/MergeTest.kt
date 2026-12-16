package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.YOUTUBE_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.ImportResult
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MergeTest {
    @Test fun mergesAndGroups() = runTest {
        val lib = testGraph()
        val a = Subscription(YOUTUBE_SOURCE, "UCa", "A")
        val b = Subscription(YOUTUBE_SOURCE, "UCb", "B")
        assertEquals(ImportResult(1, 0, 1), lib.subscriptions.importAll(listOf(a), listOf("Music" to listOf(a.key))))
        val r = lib.subscriptions.importAll(listOf(a, b, b), listOf("Music" to listOf(b.key), "Empty" to listOf(SubKey("x", "y"))))
        assertEquals(ImportResult(1, 1, 1), r)
        assertEquals(listOf("Music"), lib.db.groups().list().map { it.name })
        assertEquals(2, lib.db.groups().listMembers().size)
    }

    @Test fun importedGroupsGetCleanNamesAndReuseExistingOnes() = runTest {
        val lib = testGraph()
        val a = Subscription(YOUTUBE_SOURCE, "UCa", "A")
        val b = Subscription(YOUTUBE_SOURCE, "UCb", "B")
        val mine = lib.groups.create("Music")
        lib.subscriptions.importAll(listOf(a, b), listOf("  music " to listOf(a.key), " Jazz " to listOf(b.key), "   " to listOf(a.key)))
        assertEquals(listOf("Music", "Jazz"), lib.db.groups().list().map { it.name })
        assertEquals(listOf(a.key), lib.db.groups().membersOf(mine).map { SubKey(it.source, it.creatorId) })
        assertEquals(1, lib.db.groups().listMembers().count { it.groupId != mine })
    }
}
