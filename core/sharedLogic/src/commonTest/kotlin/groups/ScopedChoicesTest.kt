package io.gitlab.marcosfariasdev.tyba.sharedlogic.groups

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.key
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The chips a Feed kind offers (docs/ui.md): groups and categories follow the kind's types; Dynamic offers everything. */
class ScopedChoicesTest {
    private fun item(creator: String, id: String, type: ContentType, at: Long = 1) = FeedItem("s", id, creator, creator, type, id, "u$id", publishedAtMillis = at, fetchedAtMillis = at)

    @Test fun choicesFollowTheKindForGroupsAndVideoCategories() = runTest {
        val graph = testGraph()
        graph.prefs.set(VideoCategoriesPref, true)
        val video = Subscription("s", "v", "Video")
        val comic = Subscription("s", "c", "Comic")
        val empty = Subscription("s", "e", "Empty")
        graph.db.subscriptions().insertIgnore(listOf(video, comic, empty))
        graph.db.feed().upsertAll(
            listOf(
                item("v", "v1", ContentType.VIDEO, 1),
                item("v", "v2", ContentType.VIDEO, 2),
                item("v", "v3", ContentType.VIDEO, 3),
                item("c", "c1", ContentType.COMIC, 1),
                item("c", "c2", ContentType.COMIC, 2),
                item("c", "c3", ContentType.COMIC, 3),
            ),
        )
        graph.db.itemCategories().putAll(
            listOf(
                ItemCategory("s", "v1", "Gaming"),
                ItemCategory("s", "v2", "Gaming"),
                ItemCategory("s", "v3", "Music"),
                ItemCategory("s", "c1", "Story"),
            ),
        )
        graph.groups.create("Video group", members = listOf(video.key))
        graph.groups.create("Comic group", members = listOf(comic.key))
        graph.groups.create("Mixed group", members = listOf(video.key, comic.key))
        graph.groups.create("Empty group", members = listOf(empty.key))

        val videos = graph.groups.scopeChoices(FeedKind.VIDEOS).first()
        assertEquals(listOf("Video group", "Mixed group"), videos.groups.map { it.name })
        assertEquals(listOf("Gaming", "Music"), videos.categories)
        assertEquals(CategoryMode.VIDEO, videos.categoryMode)

        val comics = graph.groups.scopeChoices(FeedKind.COMICS).first()
        assertEquals(listOf("Comic group", "Mixed group"), comics.groups.map { it.name })
        assertEquals(listOf("Story"), comics.categories)

        val all = graph.groups.scopeChoices(FeedKind.DYNAMIC).first()
        assertEquals(listOf("Video group", "Comic group", "Mixed group", "Empty group"), all.groups.map { it.name })
        assertEquals(setOf("Gaming", "Music", "Story"), all.categories.toSet())
    }

    @Test fun byChannelCategoriesFollowTheKindAndStayHidden() = runTest {
        val graph = testGraph()
        graph.prefs.set(AutoCategoryPref, true)
        val video = Subscription("s", "v", "Video")
        val comic = Subscription("s", "c", "Comic")
        val mixed = Subscription("s", "m", "Mixed")
        graph.db.subscriptions().insertIgnore(listOf(video, comic, mixed))
        graph.db.feed().upsertAll(
            listOf(
                item("v", "v1", ContentType.VIDEO, 1),
                item("c", "c1", ContentType.COMIC, 1),
                item("m", "m1", ContentType.VIDEO, 1),
                item("m", "m2", ContentType.COMIC, 2),
                item("m", "m3", ContentType.VIDEO, 3),
            ),
        )
        graph.db.subscriptions().setCategory("s", "v", "Gaming")
        graph.db.subscriptions().setCategory("s", "c", "Story")
        graph.db.subscriptions().setCategory("s", "m", "Gaming")

        assertEquals(listOf("Gaming"), graph.groups.scopeChoices(FeedKind.VIDEOS).first().categories)
        assertEquals(listOf("Story"), graph.groups.scopeChoices(FeedKind.COMICS).first().categories)
        assertEquals(setOf("Gaming", "Story"), graph.groups.scopeChoices(FeedKind.DYNAMIC).first().categories.toSet())

        graph.groups.setCategoryHidden("Gaming", true)
        assertEquals(emptyList(), graph.groups.scopeChoices(FeedKind.VIDEOS).first().categories)
        assertEquals(listOf("Story"), graph.groups.scopeChoices(FeedKind.COMICS).first().categories)
    }

    @Test fun aSeriesOfVideosIsOfferedToTheSeriesFeedAlone() = runTest {
        val graph = testGraph()
        graph.prefs.set(VideoCategoriesPref, true)
        val video = Subscription("s", "v", "Video")
        val show = Subscription("s", "show", "Show", kind = SubscriptionKind.SERIES)
        graph.db.subscriptions().insertIgnore(listOf(video, show))
        graph.db.feed().upsertAll(listOf(item("v", "v1", ContentType.VIDEO, 1), item("show", "e1", ContentType.VIDEO, 2)))
        graph.db.itemCategories().putAll(listOf(ItemCategory("s", "v1", "Gaming"), ItemCategory("s", "e1", "Drama")))
        graph.groups.create("Channels", members = listOf(video.key))
        graph.groups.create("Shows", members = listOf(show.key))

        val series = graph.groups.scopeChoices(FeedKind.SERIES).first()
        assertEquals(listOf("Shows"), series.groups.map { it.name })
        assertEquals(listOf("Drama"), series.categories)
        val videos = graph.groups.scopeChoices(FeedKind.VIDEOS).first()
        assertEquals(listOf("Channels"), videos.groups.map { it.name })
        assertEquals(listOf("Gaming"), videos.categories)
    }

    @Test fun aChannelOfEpisodesIsOfferedToTheSeriesFeedAndOneOfBothToTheTwoFeeds() = runTest {
        val graph = testGraph()
        graph.prefs.set(AutoCategoryPref, true)
        val episodes = Subscription("s", "e", "Episodes")
        val both = Subscription("s", "b", "Both")
        graph.db.subscriptions().insertIgnore(listOf(episodes, both))
        fun episode(creator: String, id: String) = item(creator, id, ContentType.VIDEO).copy(entry = EntryRef("show-$creator", "Show", number = 1.0))
        graph.db.feed().upsertAll(listOf(episode("e", "e1"), episode("b", "b1"), item("b", "b2", ContentType.VIDEO), item("b", "b3", ContentType.VIDEO)))
        graph.db.subscriptions().setCategory("s", "e", "Drama")
        graph.db.subscriptions().setCategory("s", "b", "Gaming")
        graph.groups.create("Episodes group", members = listOf(episodes.key))
        graph.groups.create("Both group", members = listOf(both.key))

        val series = graph.groups.scopeChoices(FeedKind.SERIES).first()
        assertEquals(listOf("Episodes group", "Both group"), series.groups.map { it.name })
        assertEquals(setOf("Drama", "Gaming"), series.categories.toSet())
        val videos = graph.groups.scopeChoices(FeedKind.VIDEOS).first()
        assertEquals(listOf("Both group"), videos.groups.map { it.name })
        assertEquals(listOf("Gaming"), videos.categories)
    }

    @Test fun aGroupFollowsItsMembersDominantTypeWithTiesToTheNewestItem() = runTest {
        val graph = testGraph()
        val tie = Subscription("s", "t", "Tie")
        graph.db.subscriptions().insertIgnore(listOf(tie))
        graph.db.feed().upsertAll(
            listOf(
                item("t", "t1", ContentType.VIDEO, 10),
                item("t", "t2", ContentType.COMIC, 20),
            ),
        )
        graph.groups.create("Tie group", members = listOf(tie.key))

        assertEquals(emptyList(), graph.groups.scopeChoices(FeedKind.VIDEOS).first().groups.map { it.name })
        assertEquals(listOf("Tie group"), graph.groups.scopeChoices(FeedKind.COMICS).first().groups.map { it.name })
    }
}
