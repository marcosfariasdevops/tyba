package io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.publish
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Feed's picks mean the same over the Inbox as over Recent, and its groups, counts, entries and acknowledgements agree under each (#1473). */
class InboxExactFilterTest {
    private fun item(id: String, creator: String, hour: Int, type: ContentType = ContentType.VIDEO, title: String = "Title $id") = FeedItem(
        "s", id, creator, "Channel $creator", type, title, "https://x/$id",
        publishedAtMillis = INBOX_START + hour * INBOX_HOUR, fetchedAtMillis = INBOX_START + hour * INBOX_HOUR,
    )

    /** A daily channel with a video, a live and an episode of a series, a weekly comic and a podcast with no measured gap. */
    private suspend fun seeded(): TestGraph {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.db.subscriptions().insertIgnore(
            listOf(
                Subscription("s", "daily", "Channel daily", category = "Tech", uploadGapMillis = INBOX_DAY, family = "VIDEO"),
                Subscription("s", "weekly", "Channel weekly", category = "Story", uploadGapMillis = 2 * INBOX_DAY, family = "COMIC"),
                Subscription("s", "pod", "Channel pod"),
            ),
        )
        lib.publish(
            listOf(
                item("video", "daily", hour = 5, title = "Edição de hoje"),
                item("live", "daily", hour = 4, type = ContentType.LIVE),
                item("episode", "daily", hour = 3).copy(entry = EntryRef("show", "The Show", section = 1, number = 2.0)),
                item("chapter", "weekly", hour = 2, type = ContentType.COMIC).copy(entry = EntryRef("work", "Moon Work", number = 1.0)),
                item("podcast", "pod", hour = 1, type = ContentType.PODCAST),
            ),
        )
        lib.db.itemCategories().putAll(listOf(ItemCategory("s", "video", "News"), ItemCategory("s", "podcast", "Talk")))
        return lib
    }

    private suspend fun TestGraph.inboxFilter(filter: FeedFilter, text: String = "") = filter.inInbox(groups.grouped().first(), groups.categoryMode().first(), text)

    /** The item ids the Inbox lists under [filter], after checking that groups, counts and entries agree. */
    private suspend fun TestGraph.pending(filter: InboxFilter): Set<String> {
        val groups = inbox.pendingGroups(filter).first()
        val listed = groups.associate { g -> g.key to inbox.entries(g.key, filter).first().map { it.itemId } }
        assertEquals(groups.associate { it.key to it.pendingCount }, listed.mapValues { (_, ids) -> ids.size })
        return listed.values.flatten().toSet()
    }

    @Test fun everyPickKeepsTheSameItemsInRecentAndTheInbox() = runTest {
        val lib = seeded()
        val daily = SubKey("s", "daily")
        val mixed = lib.groups.create("Mixed", members = listOf(daily, SubKey("s", "pod")))
        val lives = lib.groups.create("Lives", types = setOf(ContentType.LIVE), members = listOf(daily))
        val everything = lib.groups.create("Everything", allChannels = true)
        val picks = listOf(
            FeedFilter(),
            FeedFilter(types = setOf(ContentType.VIDEO)),
            FeedFilter(series = true, excludedTypes = setOf(ContentType.PODCAST)),
            FeedFilter(groupId = mixed),
            FeedFilter(groupId = lives),
            FeedFilter(groupId = everything, excludedGroups = setOf(lives)),
            FeedFilter(excludedGroups = setOf(mixed)),
            FeedFilter(groupId = mixed, excludedGroups = setOf(lives)),
            FeedFilter(sources = setOf("nowhere")),
            FeedFilter(excludedSources = setOf("s")),
            FeedFilter(excludedSources = setOf("nowhere"), excludedTypes = setOf(ContentType.LIVE)),
            FeedFilter(frequencies = setOf(UploadFrequency.DAILY)),
            FeedFilter(excludedFrequencies = setOf(UploadFrequency.DAILY, UploadFrequency.RARELY)),
            FeedFilter(channel = daily, excludedSeries = true),
            FeedFilter(groupId = lives, channel = SubKey("s", "pod")),
            FeedFilter(categories = setOf("Tech", "News")),
            FeedFilter(excludedCategories = setOf("Story", "News")),
            FeedFilter(groupId = mixed, frequencies = setOf(UploadFrequency.WEEKLY)),
        )
        for (mode in listOf(CategoryMode.CHANNEL, CategoryMode.VIDEO)) {
            lib.groups.setCategoryMode(mode)
            for (pick in picks) {
                assertEquals(lib.feed.items(pick).first().map { it.itemId }.toSet(), lib.pending(lib.inboxFilter(pick)), "$mode $pick")
            }
        }
    }

    @Test fun picksThatHaveNothingInCommonListNothing() = runTest {
        val lib = seeded()
        val comics = lib.groups.create("Comics", members = listOf(SubKey("s", "weekly")))
        val filter = lib.inboxFilter(FeedFilter(groupId = comics, frequencies = setOf(UploadFrequency.DAILY)))

        assertEquals(emptySet(), filter.follows)
        assertTrue(lib.inbox.pendingGroups(filter).first().isEmpty())
        assertEquals(0, lib.inbox.acknowledgeAll(lib.inbox.pendingGroups().first().mapTo(HashSet()) { it.key }, filter = filter).entries)
    }

    @Test fun aSearchFindsTheEntriesRecentFinds() = runTest {
        val lib = seeded()
        for (text in listOf("edicao", "HOJE channel", "moon", "show title", "title", "nothing", " ")) {
            assertEquals(lib.feed.items(FeedFilter(), text = text).first().map { it.itemId }.toSet(), lib.pending(lib.inboxFilter(FeedFilter(), text)), text)
        }
    }

    @Test fun aFilterThatLeavesOutTheListedCopyListsAnother() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("a", "c1")
        lib.follow("b", "c2")
        lib.db.inbox().insertIgnore(listOf(inboxEvent("best", source = "a", entryKey = "a:best"), inboxEvent("copy", source = "b", subCreatorId = "c2", entryKey = "a:best", title = "Mirror")))
        val mirrored = InboxGroupKey.Publisher("b", "c2")

        assertEquals(setOf("best"), lib.pending(InboxFilter()))
        assertEquals(setOf("copy"), lib.pending(InboxFilter(sources = setOf("b"))))
        assertEquals(setOf("copy"), lib.pending(InboxFilter(excludedSources = setOf("a"))))
        assertTrue(lib.pending(InboxFilter(excludedSources = setOf("a", "b"))).isEmpty())
        assertTrue(lib.pending(InboxFilter(sources = setOf("a"), excludedSources = setOf("a"))).isEmpty(), "an exclusion wins")
        assertEquals(setOf("copy"), lib.pending(InboxFilter(excludedFollows = setOf(SubKey("a", "c1")))))
        assertEquals(setOf("copy"), lib.pending(InboxFilter(text = "mirror")))
        assertEquals(1, lib.inbox.acknowledgeAll(setOf(mirrored), filter = InboxFilter(sources = setOf("b"))).entries)
        assertTrue(lib.inbox.pendingGroups().first().isEmpty(), "the entry is seen on both sources")
    }

    @Test fun ofThreeCopiesTheBestOneTheFilterKeepsIsListedOnce() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("a", "c1")
        lib.follow("b", "c2")
        lib.follow("c", "c3")
        lib.db.inbox().insertIgnore(
            listOf(
                inboxEvent("best", source = "a", entryKey = "a:best"),
                inboxEvent("m1", source = "b", subCreatorId = "c2", entryKey = "a:best", title = "Mirror"),
                inboxEvent("m2", source = "c", subCreatorId = "c3", entryKey = "a:best", title = "Mirror"),
            ),
        )

        assertEquals(setOf("best"), lib.pending(InboxFilter()))
        for (filter in listOf(InboxFilter(sources = setOf("b", "c")), InboxFilter(excludedFollows = setOf(SubKey("a", "c1"))), InboxFilter(text = "mirror"))) {
            assertEquals(setOf("m1"), lib.pending(filter), "$filter")
        }
        assertEquals(setOf("m2"), lib.pending(InboxFilter(sources = setOf("c"))))
        assertEquals(setOf("m2"), lib.pending(InboxFilter(excludedSources = setOf("a", "b"))))
    }

    @Test fun hiddenWordsAndTheGateStayInForceUnderAFilter() = runTest {
        val lib = seeded()
        lib.prefs.set(HiddenWordsPref, listOf(HiddenWord("podcast")))
        lib.prefs.set(MaxContentRatingPref, ContentRating.SAFE)
        lib.publish(listOf(item("adult", "daily", hour = 6).copy(contentRating = ContentRating.EROTICA)))
        val filter = InboxFilter(excludedTypes = setOf(ContentType.LIVE))

        assertEquals(setOf("video", "episode", "chapter"), lib.pending(filter))
        val token = lib.inbox.acknowledgeAll(lib.inbox.pendingGroups(filter).first().mapTo(HashSet()) { it.key }, filter = filter)
        assertEquals(3, token.entries)
    }

    @Test fun aFilteredGroupKeepsTheOrderOfItsList() = runTest {
        val lib = testGraph(now = INBOX_START + INBOX_DAY)
        lib.follow("manga", "show")
        lib.follow("rss", "c1")
        lib.db.inbox().insertIgnore(listOf(3.0, 1.0, 2.0).map { chapterEvent(it, "ch$it", INBOX_START + it.toLong()) })
        lib.db.inbox().insertIgnore((1..3).map { inboxEvent("v$it", publishedAtMillis = INBOX_START + it) })

        for (group in lib.inbox.pendingGroups().first()) {
            val all = lib.inbox.entries(group.key).first()
            assertEquals(all, lib.inbox.entries(group.key, InboxFilter(excludedTypes = setOf(ContentType.BOOK))).first())
            assertEquals(3, all.size)
        }
    }
}
