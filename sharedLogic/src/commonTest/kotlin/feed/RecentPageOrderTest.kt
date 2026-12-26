package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import androidx.room.useReaderConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.TextSearch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FEED_WHERE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedMatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MediaLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RECENT_CLAUSE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RECENT_FIRST
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.feedKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideMembersOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val NOW = 100 * DAY_MILLIS
private const val SINCE = NOW - 14 * DAY_MILLIS
private const val LAST_DATE = NOW + FUTURE_TOLERANCE
private const val BASELINE = NOW - 9 * DAY_MILLIS

private const val BY_CHANNEL =
    " AND (:anyCategory OR EXISTS (SELECT 1 FROM subscriptions s WHERE s.source = f.source AND s.creatorId = f.creatorId AND s.category IN (:categories)))" +
        " AND (:anyExcludedCategory OR NOT EXISTS (SELECT 1 FROM subscriptions s WHERE s.source = f.source AND s.creatorId = f.creatorId AND s.category IN (:excludedCategories)))"
private const val BY_ITEM =
    " AND (:anyCategory OR EXISTS (SELECT 1 FROM item_categories c WHERE c.source = f.source AND c.itemId = f.itemId AND c.category IN (:categories)))" +
        " AND (:anyExcludedCategory OR NOT EXISTS (SELECT 1 FROM item_categories c WHERE c.source = f.source AND c.itemId = f.itemId AND c.category IN (:excludedCategories)))"

private val follows = listOf("a", "b", "c").flatMap { source -> listOf("c1", "c2").map { SubKey(source, it) } }
private val categoryNames = listOf("News", "Music")

/** The Recent page reads its rows in index order (#1995); it must list what the plain statement of the rule does: every row of the window, sorted. */
class RecentPageOrderTest {
    /** The rule as one condition over every row and one sort, for the reference page. */
    private fun reference(category: String): String {
        val rules = " AND (:showShorts"
        return FEED_WHERE.replaceFirst(rules, RECENT_CLAUSE + category + rules).removeSuffix("))") + RECENT_CLAUSE + category + "))" + RECENT_FIRST
    }

    private fun Any.literal(): String = when (this) {
        is Boolean -> if (this) "1" else "0"
        is Collection<*> -> joinToString { "'$it'" }
        is String -> "'$this'"
        else -> toString()
    }

    private suspend fun TestGraph.reference(category: String, args: Map<String, Any>): List<String> {
        val sql = Regex(":(\\w+)").replace(reference(category)) { args.getValue(it.groupValues[1]).literal() }
        return db.useReaderConnection { c -> c.usePrepared(sql) { st -> buildList { while (st.step()) add(st.getText(0) + "/" + st.getText(1)) } } }
    }

    private fun json(values: Collection<String>) = values.joinToString(",", "[", "]") { "\"${it.replace(Char(31).toString(), "\\u001f")}\"" }

    // why: times sit on the edges of the window, the tolerance and the baseline, and on a few shared ones, so ties and off-by-ones show
    private fun Random.published(undated: Int): Long? = when {
        nextInt(100) < undated -> null
        nextInt(4) == 0 -> listOf(SINCE - 1, SINCE, LAST_DATE, LAST_DATE + 1, NOW + 30 * DAY_MILLIS).random(this)
        else -> NOW - nextInt(40) * DAY_MILLIS / 2
    }

    private fun Random.firstSeen(): Long = if (nextInt(3) == 0) listOf(SINCE - 1, SINCE, BASELINE, BASELINE + 1).random(this) else NOW - nextInt(40) * DAY_MILLIS / 2

    private fun Random.item(n: Int, undated: Int): FeedItem {
        val follow = follows.random(this)
        val type = listOf(ContentType.VIDEO, ContentType.VIDEO, ContentType.LIVE, ContentType.COMIC).random(this)
        return FeedItem(
            follow.source, "i$n", follow.creatorId, "Channel", type, if (nextBoolean()) "Moon $n" else "Sun $n", "https://x/$n",
            publishedAtMillis = published(undated), fetchedAtMillis = NOW, firstSeenAtMillis = firstSeen(),
            membersOnly = nextInt(8) == 0, short = nextInt(8) == 0, entry = if (nextInt(4) == 0) EntryRef("s", "Series", number = 1.0) else null,
        )
    }

    /** A library of [size] rows, [undated] percent of them without a date, with copies of one video, finished items and categories. */
    private suspend fun Random.library(size: Int, undated: Int): TestGraph = testGraph(now = NOW).also { lib ->
        val db = lib.db
        db.subscriptions().insertIgnore(
            follows.mapIndexed { i, it ->
                Subscription(it.source, it.creatorId, "Channel", category = categoryNames.random(this), uploadGapMillis = listOf(null, DAY_MILLIS, 7 * DAY_MILLIS).random(this), kind = if (i == 0) SubscriptionKind.SERIES else SubscriptionKind.CHANNEL)
            },
        )
        // why: the last follow has no state and the one before no complete baseline, so their undated rows never count; a baseline from before the window
        // leaves its start alone to keep an old undated row out
        db.followStates().upsertAll(follows.dropLast(1).mapIndexed { i, it -> FollowState(it.source, it.creatorId, baselineComplete = i != follows.size - 2, baselineAtMillis = if (i % 2 == 0) BASELINE else SINCE - 5 * DAY_MILLIS) })
        val items = List(size) { item(it, undated) }
        db.feed().upsertAll(items)
        val link = db.mediaLinks().insert(MediaLink(name = "Link"))
        db.matches().insertAll(
            items.shuffled(this).take(size / 3).chunked(3).flatMapIndexed { group, copies ->
                val best = if (nextBoolean()) copies.random(this) else null
                copies.map { FeedMatch(it.source, it.itemId, link, "g$group", preferred = it == best, preferredSource = copies[0].source, preferredItemId = copies[0].itemId) }
            },
        )
        db.history().insertAll(items.shuffled(this).take(size / 5).map { HistoryEntry(it.source, it.itemId, it.type, it.title, it.url, lastWatchedAtMillis = NOW, finished = nextBoolean()) })
        db.itemCategories().putAll(items.shuffled(this).take(size / 2).map { ItemCategory(it.source, it.itemId, categoryNames.random(this)) })
    }

    private fun <T> Random.some(from: List<T>, chance: Int = 5): Set<T> = if (nextInt(chance) == 0) from.shuffled(this).take(1 + nextInt(2)).toSet() else emptySet()

    /** Compares some pages of a random filter with the reference. Returns how many rows the longest had. */
    private suspend fun Random.check(lib: TestGraph, groups: Map<Long, List<SubKey>>): Int {
        val mode = CategoryMode.entries.random(this)
        lib.groups.setCategoryMode(mode)
        val hidden = List(3) { nextInt(4) == 0 }
        lib.prefs.set(HideShortsPref, hidden[0])
        lib.prefs.set(HideLivesPref, hidden[1])
        lib.prefs.set(HideMembersOnlyPref, hidden[2])
        val categorised = mode != CategoryMode.OFF && nextBoolean()
        val picked = groups.keys.random(this).takeIf { nextInt(4) == 0 }
        val filter = FeedFilter(
            groupId = picked,
            types = some(ContentType.entries.take(5)),
            sources = some(listOf("a", "b", "c", "none")),
            categories = if (categorised) some(categoryNames, 2) else emptySet(),
            frequencies = some(UploadFrequency.entries),
            excludedGroups = some((groups.keys - setOfNotNull(picked)).toList()),
            excludedTypes = some(ContentType.entries.take(5)),
            excludedSources = some(listOf("a", "b")),
            excludedCategories = if (categorised) some(categoryNames.take(1), 3) else emptySet(),
            excludedFrequencies = some(UploadFrequency.entries),
            recentSinceMillis = SINCE,
            recentNowMillis = NOW,
            series = nextInt(6) == 0,
            excludedSeries = nextInt(6) == 0,
            channel = follows.random(this).takeIf { nextInt(6) == 0 },
            hideFinished = nextInt(3) == 0,
        )
        val text = if (nextInt(4) == 0) listOf("moon", "sun 1", "zzz").random(this) else ""
        val category = when {
            filter.categories.isEmpty() && filter.excludedCategories.isEmpty() -> ""
            mode == CategoryMode.CHANNEL -> BY_CHANNEL
            else -> BY_ITEM
        }
        var longest = 0
        for (limit in listOf(1, 7, 40, 5_000)) {
            val expected = lib.reference(category, args(filter, text, groups, hidden, limit))
            assertEquals(expected, lib.feed.items(filter, limit, text).first().map { it.source + "/" + it.itemId }, "$filter text=$text hidden=$hidden mode=$mode limit=$limit")
            longest = expected.size
        }
        return longest
    }

    private fun args(filter: FeedFilter, text: String, groups: Map<Long, List<SubKey>>, hidden: List<Boolean>, limit: Int): Map<String, Any> {
        val inGroup = filter.groupId?.let(groups::getValue)
        val members = filter.channel?.let { c -> listOf(c).filter { inGroup == null || it in inGroup } } ?: inGroup.orEmpty()
        val leftOut = filter.excludedGroups.flatMap(groups::getValue).map { it.feedKey() }
        return mapOf(
            "noGroup" to (inGroup == null && filter.channel == null), "allChannels" to false, "members" to json(members.map { it.feedKey() }), "memberSources" to members.map { it.source },
            "memberCreators" to json(members.map { it.creatorId }), "anyGroupSource" to true, "groupSources" to emptyList<String>(), "anyGroupType" to true, "groupTypes" to emptyList<String>(),
            "anyExcludedGroup" to leftOut.isEmpty(), "excludedGroupMembers" to json(leftOut),
            "anyType" to (filter.types.isEmpty() && !filter.series), "types" to filter.types, "series" to filter.series,
            "anyExcludedType" to (filter.excludedTypes.isEmpty() && !filter.excludedSeries), "excludedTypes" to filter.excludedTypes, "excludedSeries" to filter.excludedSeries,
            "anySource" to filter.sources.isEmpty(), "sources" to filter.sources, "anyExcludedSource" to filter.excludedSources.isEmpty(), "excludedSources" to filter.excludedSources,
            "anyFrequency" to filter.frequencies.isEmpty(), "frequencies" to filter.frequencies, "anyExcludedFrequency" to filter.excludedFrequencies.isEmpty(), "excludedFrequencies" to filter.excludedFrequencies,
            "anyCategory" to filter.categories.isEmpty(), "categories" to filter.categories, "anyExcludedCategory" to filter.excludedCategories.isEmpty(), "excludedCategories" to filter.excludedCategories,
            "showShorts" to !hidden[0], "showLives" to !hidden[1], "showMembersOnly" to !hidden[2], "showWatched" to (filter.hideFinished != true),
            "anyText" to text.isEmpty(), "text" to TextSearch(text).globs(), "recentSinceMillis" to SINCE, "recentNowMillis" to NOW, "limit" to limit,
        )
    }

    private suspend fun Random.compare(size: Int, undated: Int, filters: Int): Int {
        val lib = library(size, undated)
        val groups = listOf(listOf(follows[0], follows[3]), follows.drop(2)).mapIndexed { i, members -> lib.groups.create("Group $i", members = members) to members }.toMap()
        return (1..filters).maxOf { check(lib, groups) }
    }

    @Test fun everyPageIsTheOneAFullSortOfTheWindowGives() = runTest {
        val random = Random(1995)
        val longest = listOf(0, 10, 50, 100).maxOf { undated -> (1..2).maxOf { random.compare(size = 150, undated = undated, filters = 20) } }
        assertTrue(longest > 40, "the libraries must fill more than a page: $longest")
    }

    // why: a library with thousands of undated rows reads them another way than one with a few
    @Test fun thousandsOfUndatedRowsAreListedTheSameWay() = runTest {
        val longest = Random(5).compare(size = 8_000, undated = 80, filters = 25)
        assertTrue(longest > 1_000, "most filters must list many rows: $longest")
    }

    // why: the page cuts between rows of one time, so a branch that broke the tie another way would list the wrong one; an old undated row more makes the
    // undated rows outnumber the ones seen in the window, which is when they are read the other way
    @Test fun aPageThatEndsInATieKeepsTheFirstSourceHoweverUndatedRowsAreRead() = runTest {
        for (old in 0..1) {
            val lib = testGraph(now = NOW)
            fun undated(source: String, id: String, seen: Long) = FeedItem(source, id, "c1", "Channel", ContentType.VIDEO, id, "https://x/$id", fetchedAtMillis = seen, firstSeenAtMillis = seen)
            lib.db.subscriptions().insertIgnore(listOf("a", "b").map { Subscription(it, "c1", "Channel") })
            lib.db.followStates().upsertAll(listOf("a", "b").map { FollowState(it, "c1", baselineComplete = true, baselineAtMillis = SINCE - 5 * DAY_MILLIS) })
            lib.db.feed().upsertAll(listOf(undated("b", "a", NOW - DAY_MILLIS), undated("a", "z", NOW - DAY_MILLIS)) + List(old) { undated("a", "old$it", SINCE - 1) })
            val filter = FeedFilter(recentSinceMillis = SINCE, recentNowMillis = NOW)

            assertEquals(listOf("z"), lib.feed.items(filter, 1).first().map { it.itemId })
            assertEquals(listOf("z", "a"), lib.feed.items(filter, 5).first().map { it.itemId })
        }
    }
}
