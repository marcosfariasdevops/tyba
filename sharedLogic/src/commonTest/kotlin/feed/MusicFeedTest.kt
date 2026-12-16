package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Music feed's shelves (docs/library.md): what each one holds, in order, from the feed's items, the history and the subscriptions. */
class MusicFeedTest {
    private val now = 200L * DAY

    private fun track(id: String, at: Long, artist: String = "a1", kind: ReleaseKind? = null, type: ContentType = ContentType.MUSIC) = FeedItem("src", id, artist, "Artist $artist", type, "Title $id", "u$id", publishedAtMillis = at, fetchedAtMillis = at, releaseKind = kind)

    private fun played(id: String, at: Long, artist: String? = "a1", finished: Boolean = false, type: ContentType = ContentType.MUSIC) = HistoryEntry("src", id, type, "Title $id", "u$id", creatorId = artist, creatorName = artist?.let { "Artist $it" }, lastWatchedAtMillis = at, finished = finished)

    private fun sub(id: String, name: String = "Artist $id", avatar: String? = null) = Subscription("src", id, name, avatar = avatar)

    private fun shelf(shelves: List<MusicShelfContent>, kind: MusicShelf) = shelves.firstOrNull { it.shelf == kind }?.items?.map { it.itemId }

    @Test fun quickPicksHoldTracksNewestFirstAndLeaveFinishedOnesOut() {
        val feed = listOf(
            track("t-old", 10, kind = ReleaseKind.TRACK),
            track("unknown-mid", 30),
            track("t-new", 50, kind = ReleaseKind.TRACK),
            track("album", 60, kind = ReleaseKind.ALBUM),
            track("single", 70, kind = ReleaseKind.SINGLE),
            track("ep", 80, kind = ReleaseKind.EP),
        )
        val history = listOf(played("t-old", 90, finished = true), played("t-new", 95))
        assertEquals(listOf("t-new", "unknown-mid"), shelf(musicShelves(feed, history, now), MusicShelf.QUICK_PICKS))
    }

    @Test fun newReleasesHoldOnlyReleasesNewestFirst() {
        val feed = listOf(
            track("t-new", 50, kind = ReleaseKind.TRACK),
            track("album-old", 10, kind = ReleaseKind.ALBUM),
            track("single-mid", 30, kind = ReleaseKind.SINGLE),
            track("ep-new", 40, kind = ReleaseKind.EP),
            track("unknown-newest", 60),
        )
        assertEquals(listOf("ep-new", "single-mid", "album-old"), shelf(musicShelves(feed, emptyList(), now), MusicShelf.NEW_RELEASES))
    }

    @Test fun shelvesHoldMusicOnly() {
        val feed = listOf(track("m", 1), track("v", 2, type = ContentType.VIDEO))
        val shelves = musicShelves(feed, emptyList(), now)
        assertEquals(listOf("m"), shelf(shelves, MusicShelf.QUICK_PICKS))
        assertEquals(null, shelf(shelves, MusicShelf.NEW_RELEASES))
    }

    @Test fun continueListeningHoldsUnfinishedMusicMostRecentFirst() {
        val history = listOf(
            played("old", 100),
            played("done", 300, finished = true),
            played("recent", 200),
            played("video", 400, type = ContentType.VIDEO),
        )
        assertEquals(listOf("recent", "old"), shelf(musicShelves(emptyList(), history, now), MusicShelf.CONTINUE_LISTENING))
    }

    @Test fun moreFromArtistsPicksUnplayedItemsOfTheMostPlayedArtistsInTheLastNinetyDays() {
        val recent = now - 10 * DAY
        val history = listOf(
            played("p1", recent, "loved"),
            played("p2", recent + 1, "loved"),
            played("p3", recent + 2, "loved"),
            played("q1", recent, "liked"),
        )
        val feed = listOf(
            track("p1", 5, "loved"),
            track("loved-new", 90, "loved"),
            track("liked-new", 80, "liked"),
            track("stranger-new", 70, "stranger"),
        )
        assertEquals(listOf("loved-new", "liked-new"), shelf(musicShelves(feed, history, now), MusicShelf.MORE_FROM_ARTISTS))
    }

    @Test fun playsOlderThanNinetyDaysDoNotCount() {
        val old = now - 91 * DAY
        val history = listOf(played("p1", old, "a1"), played("p2", old, "a1"))
        val feed = listOf(track("new", 5, "a1"))
        assertEquals(null, shelf(musicShelves(feed, history, now), MusicShelf.MORE_FROM_ARTISTS))
    }

    @Test fun aPlayExactlyAtTheEdgeOfTheWindowCounts() {
        val history = listOf(played("p1", now - 90 * DAY, "a1"))
        assertEquals(listOf("new"), shelf(musicShelves(listOf(track("new", 5, "a1")), history, now), MusicShelf.MORE_FROM_ARTISTS))
    }

    @Test fun onlyTheFiveMostPlayedArtistsAreKeptTiesGoingToTheMostRecentListen() {
        val recent = now - DAY
        val artists = listOf("a1", "a2", "a3", "a4", "a5", "a6")
        // a1 has 3 plays, a2 to a6 one each; a6 was played last, a2 first
        val history = listOf(played("x1", recent, "a1"), played("x2", recent, "a1"), played("x3", recent, "a1")) +
            artists.drop(1).mapIndexed { i, a -> played("y$a", recent - (5 - i) * 1000L, a) }
        val feed = artists.map { track("new-$it", 10, it) }
        val picked = shelf(musicShelves(feed, history, now), MusicShelf.MORE_FROM_ARTISTS).orEmpty()
        assertEquals(5, picked.size)
        assertTrue("new-a1" in picked)
        assertTrue("new-a2" !in picked, "the least recently played of the tied artists drops out")
    }

    @Test fun anItemWithAnyHistoryRowIsNotUnplayed() {
        val history = listOf(played("heard", now - DAY, "a1", finished = true), played("p2", now - DAY, "a1"))
        val feed = listOf(track("heard", 9, "a1"), track("fresh", 8, "a1"))
        assertEquals(listOf("fresh"), shelf(musicShelves(feed, history, now), MusicShelf.MORE_FROM_ARTISTS))
    }

    @Test fun playsWithoutAnArtistPickNobody() {
        val history = listOf(played("p1", now - DAY, artist = null))
        assertEquals(null, shelf(musicShelves(listOf(track("new", 5)), history, now), MusicShelf.MORE_FROM_ARTISTS))
    }

    @Test fun artistsAreFollowedSubscriptionsWithUnseenMusicMostRecentFirst() {
        val feed = listOf(
            track("old", 10, "old"),
            track("new", 30, "new"),
            track("middle", 20, "middle"),
            track("finished", 40, "done"),
            track("stranger", 50, "stranger"),
        )
        val history = listOf(played("finished", 60, "done", finished = true))
        val subs = listOf(sub("old", avatar = "a-old"), sub("new", avatar = "a-new"), sub("middle"), sub("done"))
        val artists = musicShelves(feed, history, now, subs).first { it.shelf == MusicShelf.ARTISTS }.artists
        assertEquals(listOf("new", "middle", "old"), artists.map { it.creatorId })
        assertEquals("a-new", artists.first().avatar)
        assertEquals(listOf("new"), artists.first().items.map { it.itemId })
    }

    @Test fun aShelfWithNothingIsLeftOutAndAllEmptyIsAnEmptyList() {
        assertTrue(musicShelves(emptyList(), emptyList(), now).isEmpty())
        val only = musicShelves(listOf(track("a", 1)), emptyList(), now)
        assertEquals(listOf(MusicShelf.QUICK_PICKS), only.map { it.shelf })
    }

    @Test fun shelvesComeInTheDocumentedOrder() {
        val history = listOf(played("p1", now - DAY, "a1"))
        val shelves = musicShelves(listOf(track("n", 1, "a1")), history, now, listOf(sub("a1")))
        assertEquals(
            listOf(MusicShelf.QUICK_PICKS, MusicShelf.CONTINUE_LISTENING, MusicShelf.MORE_FROM_ARTISTS, MusicShelf.ARTISTS),
            shelves.map { it.shelf },
        )
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
    }
}
