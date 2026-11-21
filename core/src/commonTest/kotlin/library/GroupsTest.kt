package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GroupsTest {
    private val a = Subscription(YOUTUBE_SOURCE, "UCa", "A")
    private val b = Subscription(YOUTUBE_SOURCE, "UCb", "B")

    private suspend fun Library.seed() = db.subscriptions().insertIgnore(listOf(a, b))

    @Test fun createAndRenameRejectDuplicates() = runTest {
        val lib = testLibrary()
        val id = lib.createGroup("  Music ")
        assertEquals("Music", lib.db.groups().get(id)!!.name)
        assertFailsWith<IllegalArgumentException> { lib.createGroup("music") }
        assertFailsWith<IllegalArgumentException> { lib.createGroup("  ") }
        val other = lib.createGroup("News")
        assertFailsWith<IllegalArgumentException> { lib.renameGroup(other, "MUSIC") }
        lib.renameGroup(id, "MUSIC")
        assertEquals("MUSIC", lib.db.groups().get(id)!!.name)
    }

    @Test fun moveRenumbers() = runTest {
        val lib = testLibrary()
        val x = lib.createGroup("X"); val y = lib.createGroup("Y"); val z = lib.createGroup("Z")
        lib.moveGroup(z, 0)
        assertEquals(listOf(z, x, y), lib.db.groups().list().map { it.id })
        lib.moveGroup(z, 99)
        assertEquals(listOf(x, y, z), lib.db.groups().list().map { it.id })
        assertEquals(listOf(0, 1, 2), lib.db.groups().list().map { it.position })
    }

    @Test fun deleteCascadesMembers() = runTest {
        val lib = testLibrary(); lib.seed()
        val id = lib.createGroup("X", members = listOf(a.key))
        assertEquals(1, lib.db.groups().membersOf(id).size)
        lib.deleteGroup(id)
        assertTrue(lib.db.groups().listMembers().isEmpty())
    }

    @Test fun channelInTwoGroupsAndAlsoIn() = runTest {
        val lib = testLibrary(); lib.seed()
        val x = lib.createGroup("X"); val y = lib.createGroup("Y")
        lib.setGroupsOf(a.key, setOf(x, y))
        assertEquals(2, lib.db.groups().listMembers().size)
        val grouped = lib.groupedSubscriptions().first()
        assertEquals(listOf("Y"), grouped.alsoIn(a.key, x))
        assertEquals(listOf("X", "Y"), grouped.alsoIn(a.key, null))
        lib.setGroupsOf(a.key, setOf(y))
        assertEquals(1, lib.db.groups().listMembers().size)
    }

    @Test fun nameMatchGroupStoresTermsAndNoMembers() = runTest {
        val lib = testLibrary(); lib.seed()
        val id = lib.createGroup("Lo-fi", members = listOf(a.key), nameTerms = setOf(" lofi ", "LOFI", "", "chill"))
        assertEquals(setOf("lofi", "chill"), lib.db.groups().get(id)!!.nameTerms)
        assertTrue(lib.db.groups().membersOf(id).isEmpty())
        lib.setGroupsOf(b.key, setOf(id))
        lib.setGroupsOfAll(listOf(a.key), setOf(id))
        assertTrue(lib.db.groups().membersOf(id).isEmpty())
        assertFailsWith<IllegalArgumentException> { lib.createGroup("Both", allChannels = true, nameTerms = setOf("x")) }
        lib.updateGroup(lib.db.groups().get(id)!!.copy(nameTerms = emptySet()), listOf(b.key))
        assertEquals(listOf(b.key), lib.db.groups().membersOf(id).map { SubKey(it.source, it.creatorId) })
    }

    @Test fun nameTermsSplitOnCommas() {
        assertEquals(setOf("a b", "Café"), nameTermsOf(" a b , Café,, café ,"))
        assertTrue(nameTermsOf(" , ").isEmpty())
    }

    @Test fun allChannelsStoresNoMembers() = runTest {
        val lib = testLibrary(); lib.seed()
        val id = lib.createGroup("Pods", types = setOf(ContentType.PODCAST), allChannels = true, members = listOf(a.key))
        assertTrue(lib.db.groups().membersOf(id).isEmpty())
        val g = lib.db.groups().get(id)!!
        lib.updateGroup(g.copy(allChannels = false), listOf(b.key))
        assertEquals(listOf(b.key), lib.db.groups().membersOf(id).map { SubKey(it.source, it.creatorId) })
    }
}
