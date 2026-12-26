package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.decomposeNfd
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every pick, rule and gate goes before the page limit, so a page under its limit is the end of the list (#1473). */
class FeedExactPageTest {
    private fun item(id: String, creator: String = "c1", source: String = "a", at: Long = 0, type: ContentType = ContentType.VIDEO, title: String = "Title $id") = FeedItem(source, id, creator, "Channel $creator", type, title, "https://x/$id", publishedAtMillis = at)

    private suspend fun graph(vararg items: FeedItem): TestGraph = testGraph().also { lib ->
        lib.db.subscriptions().insertIgnore(items.map { it.source to it.creatorId }.distinct().map { (source, creator) -> Subscription(source, creator, "Channel $creator") })
        lib.db.feed().upsertAll(items.toList())
    }

    private suspend fun TestGraph.ids(filter: FeedFilter = FeedFilter(), limit: Int = FEED_PAGE, text: String = "") = feed.items(filter, limit, text).first().map { it.itemId }

    /** [filter] in the order of the Recent view and in the plain one, which read the same rows. */
    private suspend fun TestGraph.found(text: String, filter: FeedFilter = FeedFilter()): Set<String> {
        val plain = ids(filter, text = text).toSet()
        assertEquals(plain, ids(filter.copy(recentSinceMillis = -DAY_MILLIS, recentNowMillis = DAY_MILLIS), text = text).toSet())
        return plain
    }

    @Test fun aPageTheGateThinsIsFilledFromOlderItems() = runTest {
        val hidden = (1..25).map { item("ero$it", at = 1_000L + it).copy(contentRating = ContentRating.EROTICA) }
        val shown = (1..12).map { item("safe$it", at = it.toLong()) }
        val lib = graph(*(hidden + shown).toTypedArray())
        lib.prefs.set(MaxContentRatingPref, ContentRating.SAFE)

        assertEquals((12 downTo 3).map { "safe$it" }, lib.ids(limit = 10))
        assertEquals(12, lib.ids(limit = 20).size)
    }

    @Test fun aPageIsFilledHoweverManyItemsAHiddenWordTakes() = runTest {
        val hidden = (1..150).map { item("spoiler$it", at = 1_000L + it, title = "Spoiler $it") }
        val lib = graph(*(hidden + item("one", at = 2) + item("two", at = 1)).toTypedArray())
        lib.prefs.set(HiddenWordsPref, listOf(HiddenWord("spoiler")))

        assertEquals(listOf("one", "two"), lib.ids(limit = 2))
    }

    @Test fun aChannelIsReadBeforeTheLimitAndWithinTheGroup() = runTest {
        val busy = (1..20).map { item("busy$it", at = 100L + it) }
        val lib = graph(*(busy + item("quiet", creator = "c2", at = 1)).toTypedArray())
        val quiet = SubKey("a", "c2")

        assertEquals(listOf("quiet"), lib.ids(FeedFilter(channel = quiet), limit = 5))
        val holds = lib.groups.create("Holds", members = listOf(quiet))
        val other = lib.groups.create("Other", members = listOf(SubKey("a", "c1")))
        assertEquals(listOf("quiet"), lib.ids(FeedFilter(groupId = holds, channel = quiet)))
        assertEquals(emptyList(), lib.ids(FeedFilter(groupId = other, channel = quiet)))
        assertEquals(emptyList(), lib.ids(FeedFilter(excludedGroups = setOf(holds), channel = quiet)))
        assertEquals(emptyList(), lib.ids(FeedFilter(types = setOf(ContentType.COMIC), channel = quiet)))
    }

    @Test fun excludingAGroupLeavesOutExactlyWhatIncludingItKeeps() = runTest {
        val lib = graph(item("video"), item("live", type = ContentType.LIVE), item("other", creator = "c2", type = ContentType.LIVE))
        val lives = lib.groups.create("Lives", types = setOf(ContentType.LIVE), members = listOf(SubKey("a", "c1")))

        assertEquals(setOf("live"), lib.ids(FeedFilter(groupId = lives)).toSet())
        assertEquals(setOf("video", "other"), lib.ids(FeedFilter(excludedGroups = setOf(lives))).toSet())
        assertEquals(emptyList(), lib.ids(FeedFilter(groupId = lives, excludedGroups = setOf(lives))))
    }

    @Test fun aCopyStepsAsideOnlyForAShownCopyThePicksKeep() = runTest {
        val lib = graph(item("best", title = "The match"), item("copy", creator = "c2", source = "b", title = "The match, mirrored"))
        val link = lib.db.mediaLinks().insert(MediaLink(name = "Both"))
        lib.db.matches().insertAll(
            listOf("a" to "best", "b" to "copy").map { (source, id) ->
                FeedMatch(source, id, link, "g", preferred = id == "best", preferredSource = "a", preferredItemId = "best")
            },
        )
        val mirrors = lib.groups.create("Mirrors", members = listOf(SubKey("b", "c2")))

        assertEquals(listOf("best"), lib.ids())
        assertEquals(listOf("copy"), lib.ids(FeedFilter(groupId = mirrors)))
        assertEquals(listOf("copy"), lib.ids(FeedFilter(channel = SubKey("b", "c2"))))
        assertEquals(listOf("copy"), lib.ids(text = "mirrored"))
        assertEquals(listOf("best"), lib.ids(text = "match"))

        lib.db.history().insertAll(listOf(HistoryEntry("a", "best", ContentType.VIDEO, "The match", "https://x/best", lastWatchedAtMillis = 1, finished = true)))
        assertEquals(emptyList(), lib.ids(FeedFilter(hideFinished = true)), "the copy of a finished video stays hidden with it")
    }

    @Test fun ofThreeCopiesTheBestOneThePicksKeepIsListedOnce() = runTest {
        val lib = graph(
            item("best", at = 9, title = "The match"),
            item("m1", creator = "c2", source = "b", at = 8, title = "The match, mirrored"),
            item("m2", creator = "c3", source = "c", at = 7, title = "The match, mirrored"),
            item("after", creator = "c3", source = "c", at = 1, title = "Another, mirrored"),
        )
        val link = lib.db.mediaLinks().insert(MediaLink(name = "All three"))
        lib.db.matches().insertAll(
            listOf("a" to "best", "b" to "m1", "c" to "m2").map { (source, id) ->
                FeedMatch(source, id, link, "g", preferred = id == "best", preferredSource = "a", preferredItemId = "best")
            },
        )
        val mirrors = lib.groups.create("Mirrors", members = listOf(SubKey("b", "c2"), SubKey("c", "c3")))
        val first = lib.groups.create("First", members = listOf(SubKey("a", "c1")))
        lib.db.itemCategories().putAll(listOf(ItemCategory("b", "m1", "News"), ItemCategory("c", "m2", "News"), ItemCategory("c", "after", "News")))
        lib.groups.setCategoryMode(CategoryMode.VIDEO)

        assertEquals(listOf("best", "after"), lib.ids())
        for (filter in listOf(FeedFilter(sources = setOf("b", "c")), FeedFilter(excludedSources = setOf("a")), FeedFilter(groupId = mirrors), FeedFilter(excludedGroups = setOf(first)), FeedFilter(categories = setOf("News")))) {
            assertEquals(listOf("m1", "after"), lib.ids(filter), "$filter")
            assertEquals(listOf("m1"), lib.ids(filter, limit = 1), "$filter")
        }
        assertEquals(setOf("m1", "after"), lib.found("mirrored"))
        assertEquals(listOf("m2", "after"), lib.ids(FeedFilter(sources = setOf("c"))))
        assertEquals(listOf("m2", "after"), lib.ids(FeedFilter(excludedSources = setOf("a", "b"))))
    }

    @Test fun aCopyFromBeforeTheRecentWindowDoesNotTakeANewerOneAlong() = runTest {
        val lib = graph(item("best", at = 30), item("old", creator = "c2", source = "b", at = 1), item("new", creator = "c3", source = "c", at = 20))
        val link = lib.db.mediaLinks().insert(MediaLink(name = "All three"))
        lib.db.matches().insertAll(
            listOf("a" to "best", "b" to "old", "c" to "new").map { (source, id) ->
                FeedMatch(source, id, link, "g", preferred = id == "best", preferredSource = "a", preferredItemId = "best")
            },
        )
        val mirrors = lib.groups.create("Mirrors", members = listOf(SubKey("b", "c2"), SubKey("c", "c3")))
        lib.db.itemCategories().putAll(listOf(ItemCategory("b", "old", "News"), ItemCategory("c", "new", "News")))
        lib.groups.setCategoryMode(CategoryMode.VIDEO)
        val recent = FeedFilter(recentSinceMillis = 10, recentNowMillis = 40)

        assertEquals(listOf("best"), lib.ids(recent))
        assertEquals(listOf("new"), lib.ids(recent.copy(groupId = mirrors)))
        assertEquals(listOf("new"), lib.ids(recent.copy(categories = setOf("News"))))
        assertEquals(listOf("old"), lib.ids(FeedFilter(groupId = mirrors)), "without a window the better copy stands")
        assertEquals(listOf("new"), lib.ids(recent.copy(sources = setOf("b", "c"))))
        assertEquals(listOf("new"), lib.ids(recent.copy(excludedSources = setOf("a"))))
    }

    @Test fun byChannelACopyIsFoundUnderTheCategoryOfItsOwnChannel() = runTest {
        val lib = graph(item("best", at = 30), item("old", creator = "c2", source = "b", at = 1), item("new", creator = "c3", source = "c", at = 20))
        val link = lib.db.mediaLinks().insert(MediaLink(name = "All three"))
        lib.db.matches().insertAll(
            listOf("a" to "best", "b" to "old", "c" to "new").map { (source, id) ->
                FeedMatch(source, id, link, "g", preferred = id == "best", preferredSource = "a", preferredItemId = "best")
            },
        )
        lib.db.subscriptions().setCategory("b", "c2", "News")
        lib.db.subscriptions().setCategory("c", "c3", "News")
        lib.groups.setCategoryMode(CategoryMode.CHANNEL)

        assertEquals(listOf("new"), lib.ids(FeedFilter(recentSinceMillis = 10, recentNowMillis = 40, categories = setOf("News"))))
    }

    // why: SQLite binds 32,766 variables at most in one query
    @Test fun aGroupOfThousandsOfFollowsIsLeftOutAndPicked() = runTest {
        val lib = graph(item("in"), item("out", creator = "other", type = ContentType.LIVE))
        val many = (1..9_000).map { Subscription("a", "x$it", "Channel $it") }
        lib.db.subscriptions().insertIgnore(many)
        val big = lib.groups.create("Big", types = setOf(ContentType.LIVE, ContentType.COMIC), members = many.map { it.key } + SubKey("a", "other"))

        assertEquals(listOf("in"), lib.ids(FeedFilter(excludedGroups = setOf(big))))
        assertEquals(listOf("out"), lib.ids(FeedFilter(groupId = big)))
    }

    @Test fun aLongPastedWordFindsNothingInsteadOfFailing() = runTest {
        assertEquals(emptySet(), graph(item("one")).found("a".repeat(5_000)))
    }

    @Test fun aSearchFindsEveryWordInTitleChannelOrSeriesWhateverTheAccents() = runTest {
        val lib = graph(
            item("pt", title = "Ação e Reação", at = 5),
            item("caps", title = "ÉPOCA DE OURO", at = 4),
            item("chapter", creator = "c2", title = "Ch. 12", type = ContentType.COMIC, at = 3).copy(entry = EntryRef("s", "Fullmetal Moon", number = 12.0)),
            item("wild", title = "50% off [new] what?", at = 2),
        )

        assertEquals(setOf("pt"), lib.found("reacao ACAO"))
        assertEquals(setOf("caps"), lib.found("época"))
        assertEquals(setOf("caps"), lib.found("epoca"))
        assertEquals(setOf("chapter"), lib.found("moon ch."))
        assertEquals(setOf("chapter"), lib.found("c2 fullmetal"))
        assertEquals(setOf("wild"), lib.found("%"))
        assertEquals(setOf("wild"), lib.found("[new]"))
        assertEquals(setOf("wild"), lib.found("what?"))
        assertEquals(emptySet(), lib.found("*"))
        assertEquals(emptySet(), lib.found("moon acao"))
        assertEquals(4, lib.found("  ").size)
        assertEquals(setOf("chapter"), lib.found("moon", FeedFilter(categories = emptySet(), types = setOf(ContentType.COMIC))))
    }

    /** Stores [items] as a fetch does, their follows first. */
    private suspend fun TestGraph.fetched(vararg items: FeedItem) {
        db.subscriptions().insertIgnore(items.map { Subscription(it.source, it.creatorId, it.creatorName) }.distinct())
        get<FeedWrites>().store(items.toList())
    }

    @Test fun aSearchFindsFetchedTextsWhoseAccentsAreSeparateMarks() = runTest {
        val lib = testGraph()
        lib.fetched(
            item("title", title = decomposeNfd("Ação e Reação")),
            item("stacked", title = decomposeNfd("Người Việt")),
            item("comma", title = decomposeNfd("Știință")),
            item("channel", creator = "c2").copy(creatorName = decomposeNfd("Época")),
            item("series", creator = "c3", type = ContentType.COMIC).copy(entry = EntryRef("s", decomposeNfd("Žižek"), number = 12.0)),
            item("kana", title = decomposeNfd("ガンダム")),
        )

        assertEquals(setOf("title"), lib.found("acao"))
        assertEquals(setOf("title"), lib.found("Ação"))
        assertEquals(setOf("title"), lib.found(decomposeNfd("ação")))
        assertEquals(setOf("stacked"), lib.found("nguoi viet"))
        assertEquals(setOf("comma"), lib.found("stiinta"))
        assertEquals(setOf("stacked"), lib.found("việt"))
        assertEquals(setOf("channel"), lib.found("epoca"))
        assertEquals(setOf("series"), lib.found("zizek"))
        assertEquals(setOf("kana"), lib.found("ガンダム"))
    }

    @Test fun theInboxRecordsAFetchedItemWithTheTextsTheFeedStores() = runTest {
        val lib = testGraph()
        lib.db.followStates().upsert(FollowState("a", "c1", baselineComplete = true, baselineAtMillis = 0))
        lib.fetched(item("new", at = 500_000, title = decomposeNfd("Ação")))

        assertEquals("Ação", lib.db.feed().get("a", "new")?.title)
        assertEquals(listOf("Ação"), lib.db.inbox().currentEventsByItemIds("a", listOf("new")).map { it.title })
    }

    @Test fun aViewsHideFinishedWinsOverTheDefaultWithoutWritingIt() = runTest {
        val lib = graph(item("done", at = 2), item("new", at = 1))
        lib.db.history().insertAll(listOf(HistoryEntry("a", "done", ContentType.VIDEO, "Title done", "https://x/done", lastWatchedAtMillis = 1, finished = true)))

        assertEquals(listOf("new"), lib.ids(FeedFilter(hideFinished = true)))
        lib.prefs.set(HideWatchedPref, true)
        assertEquals(listOf("new"), lib.ids())
        assertEquals(listOf("done", "new"), lib.ids(FeedFilter(hideFinished = false)))
        assertTrue(lib.prefs.pref(HideWatchedPref).first())
    }
}
