package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.Keys
import io.gitlab.marcosfariasdev.tyba.core.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.core.extension.manifest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// why: an item id is "<channel>:<category the fake source reports>"; "none" has no category and "bad" fails
private const val BUNDLE = """globalThis.extension = {
  async detail(id) {
    const c = id.split(":")[1];
    if (c === "bad") throw new Error("down");
    return { item: { id, type: "video", title: id, url: "https://e/" + id }, category: c === "none" ? null : c };
  } };"""

class AutoCategoryTest {
    private suspend fun library(on: Boolean = true): Library {
        val keys = Keys()
        val l = testLibrary()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(manifest().copy(id = "test.ext"))
        l.db.extensions().upsertInstalled(
            InstalledExtension("test.ext", "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
        )
        if (on) l.db.settings().put(Setting(AUTO_CATEGORY_SETTING, "true"))
        return l
    }

    private suspend fun Library.subWithNewest(id: String, newestCategory: String?) {
        db.subscriptions().insertIgnore(listOf(Subscription("test.ext", id, id)))
        if (newestCategory == null) return
        db.feed().upsertAll(listOf(
            FeedItem("test.ext", "$id:Old", id, id, ContentType.VIDEO, "o", "u", publishedAtMillis = 1),
            FeedItem("test.ext", "$id:$newestCategory", id, id, ContentType.VIDEO, "n", "u", publishedAtMillis = 2),
        ))
    }

    private suspend fun Library.groupOf(id: String) =
        db.groups().listMembers().filter { it.creatorId == id }.map { m -> db.groups().get(m.groupId)!!.name }

    @Test fun offDoesNothing() = runBlocking<Unit> {
        val l = library(on = false)
        l.subWithNewest("a", "Gaming")
        assertEquals(0, l.categorizePending())
        assertEquals(emptyList(), l.db.groups().list())
        assertNull(l.db.subscriptions().get("test.ext", "a")!!.category)
    }

    @Test fun filesByNewestItemsCategoryIntoOneGroupEach() = runBlocking<Unit> {
        val l = library()
        l.subWithNewest("a", "Gaming"); l.subWithNewest("b", "Gaming"); l.subWithNewest("c", "Music")
        assertEquals(3, l.categorizePending())
        assertEquals(listOf("Gaming", "Music"), l.db.groups().list().map { it.name })
        assertEquals(listOf("Gaming"), l.groupOf("a"))
        assertEquals(listOf("Gaming"), l.groupOf("b"))
        assertEquals("Music", l.db.subscriptions().get("test.ext", "c")!!.category)
    }

    @Test fun noCategoryIsRememberedFailureAndNoItemsAreRetried() = runBlocking<Unit> {
        val l = library()
        l.subWithNewest("none", "none"); l.subWithNewest("bad", "bad"); l.subWithNewest("empty", null)
        assertEquals(0, l.categorizePending())
        assertEquals("", l.db.subscriptions().get("test.ext", "none")!!.category)
        assertNull(l.db.subscriptions().get("test.ext", "bad")!!.category)
        assertNull(l.db.subscriptions().get("test.ext", "empty")!!.category)
        assertEquals(emptyList(), l.db.groups().list())
    }

    @Test fun removalSticksAndRenamedGroupKeepsCollecting() = runBlocking<Unit> {
        val l = library()
        l.subWithNewest("a", "Gaming")
        l.categorizePending()
        val g = l.db.groups().byAutoCategory("Gaming")!!
        l.setGroupsOf(SubKey("test.ext", "a"), emptySet())
        l.renameGroup(g.id, "Jogos")
        l.subWithNewest("b", "Gaming")
        assertEquals(1, l.categorizePending())
        assertEquals(emptyList(), l.groupOf("a"))
        assertEquals(listOf("Jogos"), l.groupOf("b"))
    }

    @Test fun adoptsUsersGroupOfTheSameNameAndSkipsAllChannels() = runBlocking<Unit> {
        val l = library()
        val mine = l.createGroup("gaming")
        l.createGroup("Music", allChannels = true)
        l.subWithNewest("a", "Gaming"); l.subWithNewest("b", "Music")
        assertEquals(1, l.categorizePending())
        assertEquals(listOf(GroupMember(mine, "test.ext", "a")), l.db.groups().listMembers())
        assertEquals("Gaming", l.db.groups().get(mine)!!.autoCategory)
        assertEquals(2, l.db.groups().list().size)
    }
}
