package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun chapter(work: String, id: String, at: Long, number: Double? = null, thumbnail: String? = null, source: String = "s") = FeedItem(
    source, id, work, "Creator of $work", ContentType.COMIC, "Chapter $id", "https://x/$id", thumbnail = thumbnail,
    publishedAtMillis = at, fetchedAtMillis = at, entry = number?.let { EntryRef(work, work, number = it) },
)

private fun series(id: String, name: String = id, avatar: String? = null, source: String = "s") = Subscription(source, id, name, avatar = avatar, kind = SubscriptionKind.SERIES)

private const val NOW = 1_000L

class ComicsFeedTest {
    private val none: (FeedItem) -> Boolean = { false }

    @Test fun oneCardPerWorkWithItsUnreadCount() {
        val items = listOf(chapter("a", "a3", 30), chapter("a", "a2", 20), chapter("a", "a1", 10), chapter("b", "b1", 15))
        val works = comicWorks(items, listOf(series("a", "Alpha"), series("b", "Beta")), NOW, none)
        assertEquals(listOf(SubKey("s", "a"), SubKey("s", "b")), works.map { it.key })
        assertEquals(listOf(3, 1), works.map { it.unread })
        assertEquals(listOf("Alpha", "Beta"), works.map { it.name })
    }

    @Test fun theNewestUpdateComesFirst() {
        val items = listOf(chapter("old", "o1", 10), chapter("new", "n1", 50), chapter("mid", "m1", 30))
        assertEquals(listOf("new", "mid", "old"), comicWorks(items, emptyList(), NOW, none).map { it.key.creatorId })
    }

    @Test fun aWorksPositionFollowsItsNewestChapterReadOrNot() {
        val items = listOf(chapter("a", "a1", 10), chapter("a", "a2", 90), chapter("b", "b1", 50))
        val works = comicWorks(items, emptyList(), NOW) { it.itemId == "a2" }
        assertEquals(listOf("a", "b"), works.map { it.key.creatorId }, "a read chapter is still a recent publication")
        assertEquals(90, works.first().newestMillis)
        assertEquals("a2", works.first().newest.itemId)
        assertEquals("a1", works.first().next?.itemId)
    }

    @Test fun aWorkReadToItsNewestChapterKeepsItsCardWithNothingToContinue() {
        val items = listOf(chapter("a", "a1", 10), chapter("a", "a2", 20), chapter("b", "b1", 30))
        val works = comicWorks(items, emptyList(), NOW) { it.creatorId == "a" }
        assertEquals(listOf("b", "a"), works.map { it.key.creatorId })
        assertEquals(listOf(1, 0), works.map { it.unread })
        assertNull(works.last().next)
        assertEquals("a2", works.last().newest.itemId)
    }

    @Test fun aChapterDatedFarAheadCountsFromWhenItWasFound() {
        val ahead = chapter("a", "a1", NOW + 30 * DAY_MILLIS).copy(fetchedAtMillis = 5, firstSeenAtMillis = 5)
        val works = comicWorks(listOf(ahead, chapter("b", "b1", 10)), emptyList(), NOW, none)
        assertEquals(listOf("b", "a"), works.map { it.key.creatorId })
        assertEquals(5, works.last().newestMillis)
    }

    @Test fun continuesFromTheFirstUnreadChapterByNumber() {
        val items = listOf(chapter("a", "a12", 30, 12.0), chapter("a", "a10", 10, 10.0), chapter("a", "a11", 20, 11.0), chapter("a", "a9", 5, 9.0))
        val read = setOf("a9", "a10")
        val work = comicWorks(items, emptyList(), NOW) { it.itemId in read }.single()
        assertEquals("a11", work.next?.itemId)
        assertEquals(2, work.unread)
    }

    @Test fun withoutNumbersTheFirstUnreadIsTheOldest() {
        val items = listOf(chapter("a", "late", 30), chapter("a", "early", 10), chapter("a", "mid", 20))
        assertEquals("early", comicWorks(items, emptyList(), NOW, none).single().next?.itemId)
    }

    @Test fun aHalfChapterSitsBetweenItsNeighbours() {
        val items = listOf(chapter("a", "a11", 30, 11.0), chapter("a", "a10-5", 20, 10.5), chapter("a", "a10", 10, 10.0))
        val read = setOf("a10")
        assertEquals("a10-5", comicWorks(items, emptyList(), NOW) { it.itemId in read }.single().next?.itemId)
    }

    @Test fun theCoverIsTheSeriesPosterElseTheNewestChapterThumbnail() {
        val items = listOf(chapter("a", "a1", 10, thumbnail = "t1"), chapter("a", "a2", 20, thumbnail = "t2"), chapter("b", "b1", 5, thumbnail = "tb"), chapter("c", "c1", 1))
        val works = comicWorks(items, listOf(series("a", avatar = "poster-a"), series("b"), series("c")), NOW) { false }.associateBy { it.key.creatorId }
        assertEquals("poster-a", works.getValue("a").cover)
        assertEquals("tb", works.getValue("b").cover)
        assertNull(works.getValue("c").cover)
    }

    @Test fun theNameIsTheSubscriptionsElseTheCreatorsName() {
        val works = comicWorks(listOf(chapter("a", "a1", 1), chapter("b", "b1", 2)), listOf(series("a", "Alpha")), NOW, none).associateBy { it.key.creatorId }
        assertEquals("Alpha", works.getValue("a").name)
        assertEquals("Creator of b", works.getValue("b").name)
    }

    @Test fun twoSourcesWithTheSameCreatorIdAreTwoWorks() {
        val items = listOf(chapter("a", "x1", 10, source = "one"), chapter("a", "y1", 20, source = "two"))
        assertEquals(listOf(SubKey("two", "a"), SubKey("one", "a")), comicWorks(items, emptyList(), NOW, none).map { it.key })
    }

    @Test fun aNonComicItemNeverMakesACard() {
        val video = chapter("v", "v1", 10).copy(type = ContentType.VIDEO)
        assertTrue(comicWorks(listOf(video), emptyList(), NOW, none).isEmpty())
    }

    @Test fun nothingNewIsNoCards() {
        assertTrue(comicWorks(emptyList(), emptyList(), NOW, none).isEmpty())
    }
}
