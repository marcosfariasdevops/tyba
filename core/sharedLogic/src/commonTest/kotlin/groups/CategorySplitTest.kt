package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CategorySplitTest {
    private suspend fun TestGraph.sub(id: String, category: String?) = db.subscriptions().insertIgnore(listOf(Subscription("s", id, id, category = category)))

    private suspend fun TestGraph.oldCategory(name: String, category: String, vararg members: String, types: Set<ContentType> = emptySet()): Long {
        val id = db.groups().insert(Group(name = name, position = db.groups().nextPosition(), types = types, autoCategory = category))
        db.groups().addMembers(members.map { GroupMember(id, "s", it) })
        return id
    }

    private suspend fun TestGraph.categoryMembers(category: String) = db.groups().membersOf(db.groups().byAutoCategory(category)!!.id).map { it.creatorId }.toSet()

    @Test fun untouchedCategoryStaysAndNoNotice() = runBlocking<Unit> {
        val l = testGraph()
        l.sub("a", "Gaming")
        l.sub("b", "Gaming")
        val id = l.oldCategory("Gaming", "Gaming", "a", "b")
        assertFalse(l.groups.splitCategoriesOnce())
        assertEquals(listOf(id), l.db.groups().list().map { it.id })
        assertEquals("Gaming", l.db.groups().get(id)!!.autoCategory)
    }

    @Test fun editedGroupsBecomeTheUsersAndTheCategoryIsRebuiltBeside() = runBlocking<Unit> {
        val l = testGraph()
        l.sub("a", "Gaming")
        l.sub("b", "Gaming")
        l.sub("c", "Music")
        l.sub("d", "News")
        l.sub("e", "Film")
        val pickedMore = l.oldCategory("Gaming", "Gaming", "a", "b", "c")
        val renamed = l.oldCategory("Tunes", "Music", "c")
        val narrowed = l.oldCategory("News", "News", "d", types = setOf(ContentType.VIDEO))
        assertTrue(l.groups.splitCategoriesOnce())
        for (id in listOf(pickedMore, renamed, narrowed)) assertNull(l.db.groups().get(id)!!.autoCategory)
        assertEquals(setOf("a", "b", "c"), l.db.groups().membersOf(pickedMore).map { it.creatorId }.toSet())
        assertEquals(setOf("a", "b"), l.categoryMembers("Gaming"))
        assertEquals(setOf("c"), l.categoryMembers("Music"))
        assertEquals(setOf("d"), l.categoryMembers("News"))
        assertEquals(setOf("e"), l.categoryMembers("Film"))
    }

    @Test fun runsOnce() = runBlocking<Unit> {
        val l = testGraph()
        l.sub("a", "Gaming")
        l.oldCategory("Mine", "Gaming", "a")
        assertTrue(l.groups.splitCategoriesOnce())
        l.oldCategory("Other", "Music", "a")
        assertFalse(l.groups.splitCategoriesOnce())
        assertEquals("Music", l.db.groups().list().first { it.name == "Other" }.autoCategory)
    }
}
