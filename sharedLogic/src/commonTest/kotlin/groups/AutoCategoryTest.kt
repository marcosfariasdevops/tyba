package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Keys
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.lenientJson
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AUTO_CATEGORY_SETTING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoCategoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CHANNEL_SAMPLE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CategoryWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HiddenCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VIDEO_CATEGORY_SETTING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VideoCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.WRITE_BATCH
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.newestFirst
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// why: an item id is "<channel>:<category the fake source reports>"; "none" has no category and "bad" fails
private const val BUNDLE = """globalThis.extension = {
  async detail(id) {
    const c = id.split(":")[1];
    if (c === "bad") throw new Error("down");
    return { item: { id, type: "video", title: id, url: "https://e/" + id }, category: c === "none" ? null : c };
  } };"""

class AutoCategoryTest {
    private suspend fun graph(on: Boolean = true, videos: Boolean = false): TestGraph {
        val keys = Keys()
        val l = testGraph()
        l.db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", Base64.encode(keys.public))))
        val mb = lenientJson.encodeToString(manifest().copy(id = "test.ext"))
        l.db.extensions().upsertInstalled(
            InstalledExtension("test.ext", "https://repo.test/index.json", "Test", "1.0.0", mb, BUNDLE, keys.sign(mb.encodeToByteArray(), BUNDLE.encodeToByteArray())),
        )
        if (on) l.db.settings().put(Setting(AUTO_CATEGORY_SETTING, "true"))
        if (videos) l.db.settings().put(Setting(VIDEO_CATEGORY_SETTING, "true"))
        return l
    }

    private suspend fun TestGraph.subWith(id: String, vararg newestFirst: String) {
        db.subscriptions().insertIgnore(listOf(Subscription("test.ext", id, id)))
        db.feed().upsertAll(
            newestFirst.mapIndexed { i, c ->
                FeedItem("test.ext", "$id:$c:$i", id, id, ContentType.VIDEO, c, "u", publishedAtMillis = (newestFirst.size - i).toLong())
            },
        )
    }

    private suspend fun TestGraph.groupOf(id: String) = db.groups().listMembers().filter { it.creatorId == id }.map { m -> db.groups().get(m.groupId)!!.name }

    @Test fun aSubscriptionRemovedBeforeTheFlushIsNotFiled() = runBlocking<Unit> {
        val l = graph()
        val a = Subscription("test.ext", "a", "a")
        val b = Subscription("test.ext", "b", "b")
        l.db.subscriptions().insertIgnore(listOf(a, b))
        val w = CategoryWrites(l.db)
        w.file(a, "Music")
        w.file(b, "Music")
        l.db.subscriptions().delete(b.source, b.creatorId)
        w.flush()
        assertEquals(1, w.filed)
        assertEquals(listOf("Music"), l.groupOf("a"))
        assertEquals(emptyList(), l.groupOf("b"))
        w.flush()
        assertEquals(1, w.filed)
    }

    @Test fun offDoesNothing() = runBlocking<Unit> {
        val l = graph(on = false)
        l.subWith("a", "Gaming")
        assertEquals(0, l.groups.categorizePending())
        assertEquals(emptyList(), l.db.groups().list())
        assertNull(l.db.subscriptions().get("test.ext", "a")!!.category)
    }

    @Test fun filesByNewestItemsCategoryIntoOneGroupEach() = runBlocking<Unit> {
        val l = graph()
        l.subWith("a", "Gaming")
        l.subWith("b", "Gaming")
        l.subWith("c", "Music")
        assertEquals(3, l.groups.categorizePending())
        assertEquals(listOf("Gaming", "Music"), l.db.groups().list().map { it.name })
        assertEquals(listOf("Gaming"), l.groupOf("a"))
        assertEquals(listOf("Gaming"), l.groupOf("b"))
        assertEquals("Music", l.db.subscriptions().get("test.ext", "c")!!.category)
    }

    @Test fun noCategoryIsRememberedFailureAndNoItemsAreRetried() = runBlocking<Unit> {
        val l = graph()
        l.subWith("none", "none")
        l.subWith("bad", "bad")
        l.subWith("empty")
        assertEquals(0, l.groups.categorizePending())
        assertEquals("", l.db.subscriptions().get("test.ext", "none")!!.category)
        assertNull(l.db.subscriptions().get("test.ext", "bad")!!.category)
        assertNull(l.db.subscriptions().get("test.ext", "empty")!!.category)
        assertEquals(emptyList(), l.db.groups().list())
    }

    @Test fun removalFromACategorySticks() = runBlocking<Unit> {
        val l = graph()
        l.subWith("a", "Gaming")
        l.groups.categorizePending()
        val g = l.db.groups().byAutoCategory("Gaming")!!
        l.groups.removeFromCategory(g.id, SubKey("test.ext", "a"))
        l.subWith("b", "Gaming")
        assertEquals(1, l.groups.categorizePending())
        assertEquals(emptyList(), l.groupOf("a"))
        assertEquals("", l.db.subscriptions().get("test.ext", "a")!!.category)
        assertEquals(listOf("Gaming"), l.groupOf("b"))
    }

    @Test fun neverAdoptsAUserGroupOfTheSameName() = runBlocking<Unit> {
        val l = graph()
        val mine = l.groups.create("gaming")
        l.groups.create("Music", allChannels = true)
        l.subWith("a", "Gaming")
        l.subWith("b", "Music")
        assertEquals(2, l.groups.categorizePending())
        assertNull(l.db.groups().get(mine)!!.autoCategory)
        assertEquals(emptyList(), l.db.groups().membersOf(mine))
        assertEquals(setOf("Gaming", "Music"), l.db.groups().list().mapNotNull { it.autoCategory }.toSet())
        assertEquals(4, l.db.groups().list().size)
    }

    @Test fun settingAChannelsGroupsKeepsItsCategory() = runBlocking<Unit> {
        val l = graph()
        l.subWith("a", "Gaming")
        l.groups.categorizePending()
        val mine = l.groups.create("Mine")
        l.groups.setGroupsOf(SubKey("test.ext", "a"), setOf(mine))
        assertEquals(setOf("Gaming", "Mine"), l.groupOf("a").toSet())
    }

    @Test fun hiddenCategoriesLeaveTheChipsByChannelOnly() = runBlocking<Unit> {
        val l = graph()
        l.subWith("a", "Gaming")
        l.subWith("b", "Music")
        l.subWith("c", "Music")
        l.groups.categorizePending()
        l.groups.setCategoryHidden("Music", true)
        assertEquals(CategoryMode.CHANNEL to listOf("Gaming"), l.groups.filterCategoriesMostUsedFirst().first())
        l.groups.setCategoryHidden("Music", false)
        assertEquals(listOf("Music", "Gaming"), l.groups.filterCategoriesMostUsedFirst().first().second)
    }

    @Test fun offKeepsCategoriesAndClearDeletesThem() = runBlocking<Unit> {
        val l = graph()
        l.subWith("a", "Gaming")
        l.groups.categorizePending()
        l.groups.setCategoryHidden("Gaming", true)
        l.groups.setCategoryMode(CategoryMode.OFF)
        assertEquals(CategoryMode.OFF to emptyList(), l.groups.filterCategoriesMostUsedFirst().first())
        assertEquals(listOf("Gaming"), l.groupOf("a"))
        l.groups.clearCategories()
        assertEquals(emptyList(), l.db.groups().list())
        assertNull(l.db.subscriptions().get("test.ext", "a")!!.category)
        assertEquals(emptySet(), l.prefs.pref(HiddenCategoriesPref).first())
    }

    @Test fun copyMakesAnIndependentUserGroupWithAFreeName() = runBlocking<Unit> {
        val l = graph()
        l.subWith("a", "Gaming")
        l.subWith("b", "Gaming")
        l.groups.categorizePending()
        l.groups.create("Gaming")
        val category = l.db.groups().byAutoCategory("Gaming")!!
        val copy = l.groups.copyCategoryToGroup(category.id).id
        assertEquals("Gaming 2", l.db.groups().get(copy)!!.name)
        assertNull(l.db.groups().get(copy)!!.autoCategory)
        l.groups.removeFromCategory(category.id, SubKey("test.ext", "a"))
        assertEquals(setOf("a", "b"), l.db.groups().membersOf(copy).map { it.creatorId }.toSet())
    }

    @Test fun channelCategoryIsTheMostCommonAndATieGoesToTheNewer() {
        assertEquals("Gaming", channelCategory(listOf("Music", "Gaming", "", "Gaming")))
        assertEquals("Music", channelCategory(listOf("", "Music", "Gaming")))
        assertEquals("", channelCategory(listOf("", "")))
    }

    @Test fun channelGoesByItsRecentItemsNotOnlyTheNewest() = runBlocking<Unit> {
        val l = graph()
        l.subWith("a", "Music", "Gaming", "Gaming", "Gaming", "Music", "Gaming")
        assertEquals(1, l.groups.categorizePending())
        assertEquals(listOf("Gaming"), l.groupOf("a"))
        assertEquals(CHANNEL_SAMPLE, l.db.itemCategories().observe().first().size)
    }

    @Test fun videoCategoriesFilterTheFeedPerItem() = runBlocking<Unit> {
        val l = graph(on = false, videos = true)
        l.subWith("a", "Music", "Gaming")
        l.subWith("b", "Gaming", "none")
        assertEquals(0, l.groups.categorizePending())
        assertEquals(emptyList(), l.db.groups().list())
        assertEquals(listOf("Gaming", "Music"), l.groups.feedCategories().first())
        assertEquals(listOf("a:Gaming:1", "b:Gaming:0"), l.feed.items(FeedFilter(categories = setOf("Gaming"))).first().map { it.itemId }.sorted())
        assertEquals(4, l.feed.items(FeedFilter()).first().size)
    }

    @Test fun categoriesAreWrittenInBatchesNotPerItem() = runBlocking<Unit> {
        val l = graph(on = false, videos = true)
        val n = 120
        l.subWith("a", *Array(n) { if (it % 3 == 0) "Music" else "Gaming" })
        l.feed.items(FeedFilter(categories = setOf("Gaming")), limit = n).test {
            l.groups.categorizePending()
            assertEquals(n, l.db.itemCategories().observe().first().size)
            var emissions = 1
            while (awaitItem().size != n * 2 / 3) emissions++
            expectNoEvents()
            assertTrue(emissions <= 2 + n / WRITE_BATCH + 2, "feed emitted $emissions times for $n items")
        }
        assertEquals(listOf("Gaming", "Music"), l.groups.feedCategories().first())
    }

    @Test fun byVideoAChannelIsInEveryCategoryOfItsItems() = runBlocking<Unit> {
        val l = graph(on = false, videos = true)
        l.subWith("a", "Music", "Gaming")
        l.subWith("b", "none")
        l.groups.categorizePending()
        assertEquals(CategoryMode.VIDEO, l.groups.categoryMode().first())
        assertEquals(mapOf(SubKey("test.ext", "a") to setOf("Music", "Gaming")), l.groups.subscriptionCategories(CategoryMode.VIDEO).first())
    }

    @Test fun byChannelTheFeedFiltersByTheChannelsCategory() = runBlocking<Unit> {
        val l = graph()
        l.subWith("a", "Music", "Gaming", "Gaming")
        l.subWith("b", "Music")
        l.groups.categorizePending()
        assertEquals(CategoryMode.CHANNEL to listOf("Gaming", "Music"), l.groups.filterCategoriesMostUsedFirst().first())
        assertEquals(mapOf(SubKey("test.ext", "a") to setOf("Gaming"), SubKey("test.ext", "b") to setOf("Music")), l.groups.subscriptionCategories(CategoryMode.CHANNEL).first())
        assertEquals(3, l.feed.items(FeedFilter(categories = setOf("Gaming"))).first().size)
    }

    @Test fun choosingAModeSetsExactlyOneSwitch() = runBlocking<Unit> {
        val l = graph(on = false)
        l.groups.setCategoryMode(CategoryMode.VIDEO)
        assertEquals(false, l.prefs.pref(AutoCategoryPref).first())
        assertEquals(true, l.prefs.pref(VideoCategoriesPref).first())
        l.groups.setCategoryMode(CategoryMode.OFF)
        assertEquals(CategoryMode.OFF, l.groups.categoryMode().first())
    }
}
