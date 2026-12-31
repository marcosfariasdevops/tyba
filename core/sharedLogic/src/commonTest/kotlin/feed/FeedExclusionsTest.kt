package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HeldType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** Feed filters: an excluded group, category, type or frequency wins over an inclusion. */
class FeedExclusionsTest {
    private val day = 24 * 60 * 60 * 1000L
    private val allIds = listOf("v1", "v2", "v3", "v4")

    private suspend fun seeded(): TestGraph {
        val l = testGraph()
        l.db.subscriptions().insertIgnore(
            listOf(
                Subscription("a", "c1", "C1", category = "Gaming", uploadGapMillis = day, family = "VIDEO"),
                Subscription("a", "c2", "C2", category = "Tech", uploadGapMillis = 7 * day, family = "PODCAST"),
                Subscription("b", "c3", "C3"),
                Subscription("b", "c4", "C4", category = "Gaming", uploadGapMillis = 30 * day, family = "COMIC"),
            ),
        )
        l.db.feed().upsertAll(
            listOf(
                FeedItem("a", "v1", "c1", "C1", ContentType.VIDEO, "One", "u1", publishedAtMillis = 4),
                FeedItem("a", "v2", "c2", "C2", ContentType.PODCAST, "Two", "u2", publishedAtMillis = 3),
                FeedItem("b", "v3", "c3", "C3", ContentType.VIDEO, "Three", "u3", publishedAtMillis = 2),
                FeedItem("b", "v4", "c4", "C4", ContentType.COMIC, "Four", "u4", publishedAtMillis = 1),
            ),
        )
        l.db.itemCategories().putAll(
            listOf(
                ItemCategory("a", "v1", "Gaming"),
                ItemCategory("a", "v2", "Tech"),
                ItemCategory("b", "v4", "Gaming"),
            ),
        )
        return l
    }

    private suspend fun TestGraph.feedIds(filter: FeedFilter = FeedFilter()): List<String> = feed.items(filter).first().map { it.itemId }.sorted()

    @Test fun excludedTypeDropsItemsAndWinsOverAnInclusion() = runBlocking<Unit> {
        val l = seeded()
        assertEquals(listOf("v1", "v3"), l.feedIds(FeedFilter(types = setOf(ContentType.VIDEO, ContentType.PODCAST), excludedTypes = setOf(ContentType.PODCAST))))
        assertEquals(listOf("v2", "v4"), l.feedIds(FeedFilter(excludedTypes = setOf(ContentType.VIDEO))))
        assertEquals(emptyList(), l.feedIds(FeedFilter(types = setOf(ContentType.VIDEO), excludedTypes = setOf(ContentType.VIDEO))))
    }

    @Test fun anExcludedSourceDropsItsItemsInEveryModeAndWinsOverAnInclusion() = runBlocking<Unit> {
        val l = seeded()
        for (mode in listOf(CategoryMode.CHANNEL, CategoryMode.VIDEO)) {
            l.groups.setCategoryMode(mode)
            for (recent in listOf(false, true)) {
                suspend fun ids(filter: FeedFilter) = l.feedIds(if (recent) filter.copy(recentSinceMillis = 0, recentNowMillis = day) else filter)
                assertEquals(listOf("v3", "v4"), ids(FeedFilter(excludedSources = setOf("a"))), "$mode $recent")
                assertEquals(allIds, ids(FeedFilter(excludedSources = setOf("gone"))), "$mode $recent")
                assertEquals(emptyList(), ids(FeedFilter(excludedSources = setOf("a", "b"))), "$mode $recent")
                assertEquals(emptyList(), ids(FeedFilter(sources = setOf("a"), excludedSources = setOf("a"))), "$mode $recent")
                assertEquals(listOf("v4"), ids(FeedFilter(categories = setOf("Gaming"), excludedSources = setOf("a"))), "$mode $recent")
                assertEquals(listOf("v3"), ids(FeedFilter(excludedCategories = setOf("Gaming"), excludedSources = setOf("a"))), "$mode $recent")
            }
        }
    }

    @Test fun aPageStaysFullWhileMoreItemsOutsideAnExcludedSourceMatch() = runBlocking<Unit> {
        val l = seeded()
        l.db.feed().upsertAll((10..60).map { FeedItem("a", "x$it", "c1", "C1", ContentType.VIDEO, "X$it", "x$it", publishedAtMillis = it.toLong()) })
        assertEquals(listOf("v3", "v4"), l.feed.items(FeedFilter(excludedSources = setOf("a")), limit = 2).first().map { it.itemId })
    }

    @Test fun excludedCategoriesFollowTheModeAndKeepUnknownCategories() = runBlocking<Unit> {
        val l = seeded()
        l.groups.setCategoryMode(CategoryMode.CHANNEL)
        assertEquals(listOf("v2", "v3"), l.feedIds(FeedFilter(excludedCategories = setOf("Gaming"))))
        l.groups.setCategoryMode(CategoryMode.VIDEO)
        assertEquals(listOf("v2", "v3"), l.feedIds(FeedFilter(excludedCategories = setOf("Gaming"))))
        assertEquals(emptyList(), l.feedIds(FeedFilter(categories = setOf("Gaming"), excludedCategories = setOf("Gaming"))))
    }

    @Test fun excludedFrequenciesDropTheirBucketsAndWinOverAnInclusion() = runBlocking<Unit> {
        val l = seeded()
        assertEquals(listOf("v2", "v3", "v4"), l.feedIds(FeedFilter(excludedFrequencies = setOf(UploadFrequency.DAILY))))
        assertEquals(listOf("v1", "v2", "v4"), l.feedIds(FeedFilter(excludedFrequencies = setOf(UploadFrequency.RARELY))))
        assertEquals(emptyList(), l.feedIds(FeedFilter(frequencies = setOf(UploadFrequency.WEEKLY), excludedFrequencies = setOf(UploadFrequency.WEEKLY))))
    }

    @Test fun excludedGroupsDropTheirMembersAndWinOverAnIncludedGroup() = runBlocking<Unit> {
        val l = seeded()
        val first = l.groups.create("First", members = listOf(SubKey("a", "c1"), SubKey("a", "c2")))
        val second = l.groups.create("Second", members = listOf(SubKey("b", "c3")))
        assertEquals(listOf("v3", "v4"), l.feedIds(FeedFilter(excludedGroups = setOf(first))))
        assertEquals(listOf("v4"), l.feedIds(FeedFilter(excludedGroups = setOf(first, second))))
        assertEquals(listOf("v1", "v2"), l.feedIds(FeedFilter(groupId = first, excludedGroups = setOf(second))))
        assertEquals(emptyList(), l.feedIds(FeedFilter(groupId = first, excludedGroups = setOf(first))))
        assertEquals(allIds, l.feedIds(FeedFilter(excludedGroups = setOf(999))))
    }

    @Test fun excludedGroupMembershipChangesAndAnAllChannelsGroupExcludesEverything() = runBlocking<Unit> {
        val l = seeded()
        val group = l.groups.create("Dynamic")
        val filter = FeedFilter(excludedGroups = setOf(group))
        assertEquals(allIds, l.feedIds(filter))
        l.groups.setGroupsOf(SubKey("a", "c1"), setOf(group))
        assertEquals(listOf("v2", "v3", "v4"), l.feedIds(filter))
        val all = l.groups.create("All", allChannels = true)
        assertEquals(emptyList(), l.feedIds(FeedFilter(excludedGroups = setOf(all))))
    }

    @Test fun exclusionsCombineAcrossDimensions() = runBlocking<Unit> {
        val l = seeded()
        val group = l.groups.create("First", members = listOf(SubKey("a", "c1")))
        l.groups.setCategoryMode(CategoryMode.CHANNEL)
        assertEquals(
            listOf("v3"),
            l.feedIds(FeedFilter(excludedGroups = setOf(group), excludedCategories = setOf("Tech"), excludedTypes = setOf(ContentType.COMIC))),
        )
    }

    @Test fun channelListsForTypeAndFrequencyMenusReadTheStoredData() = runBlocking<Unit> {
        val l = seeded()
        assertEquals(setOf(HeldType(ContentType.VIDEO, series = false)), l.feed.subscriptionItemTypes().first()[SubKey("a", "c1")])
        assertEquals(setOf(HeldType(ContentType.PODCAST, series = false)), l.feed.subscriptionItemTypes().first()[SubKey("a", "c2")])
        val frequencies = l.feed.subscriptionFrequencies().first()
        assertEquals(UploadFrequency.DAILY, frequencies[SubKey("a", "c1")])
        assertEquals(UploadFrequency.WEEKLY, frequencies[SubKey("a", "c2")])
        assertEquals(UploadFrequency.RARELY, frequencies[SubKey("b", "c3")])
        assertEquals(UploadFrequency.MONTHLY, frequencies[SubKey("b", "c4")])
    }
}
