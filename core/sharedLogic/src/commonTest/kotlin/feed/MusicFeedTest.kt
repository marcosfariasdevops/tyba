package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Music feed's shelves (docs/library.md): what each one holds, in order, from the items Recent lists and the subscriptions. */
class MusicFeedTest {
    private val now = 200L * DAY_MILLIS

    private fun track(id: String, at: Long, artist: String = "a1", kind: ReleaseKind? = null, type: ContentType = ContentType.MUSIC) = FeedItem("src", id, artist, "Artist $artist", type, "Title $id", "u$id", publishedAtMillis = at, fetchedAtMillis = at, releaseKind = kind)

    private fun sub(id: String, name: String = "Artist $id", avatar: String? = null) = Subscription("src", id, name, avatar = avatar)

    private fun shelf(shelves: List<MusicShelfContent>, kind: MusicShelf) = shelves.firstOrNull { it.shelf == kind }?.items?.map { it.itemId }

    private val mixed = listOf(
        track("t-old", 10, kind = ReleaseKind.TRACK),
        track("unknown-mid", 30),
        track("album-old", 20, kind = ReleaseKind.ALBUM),
        track("single-mid", 40, kind = ReleaseKind.SINGLE),
        track("t-new", 50, kind = ReleaseKind.TRACK),
        track("ep-new", 60, kind = ReleaseKind.EP),
    )

    @Test fun newTracksHoldTracksAndUnknownKindsNewestFirst() {
        assertEquals(listOf("t-new", "unknown-mid", "t-old"), shelf(musicShelves(mixed, emptyList(), now), MusicShelf.NEW_TRACKS))
    }

    @Test fun newReleasesHoldOnlyReleasesNewestFirst() {
        assertEquals(listOf("ep-new", "single-mid", "album-old"), shelf(musicShelves(mixed, emptyList(), now), MusicShelf.NEW_RELEASES))
    }

    @Test fun everyMusicItemIsOnExactlyOneOfTheTwoItemShelves() {
        val shelves = musicShelves(mixed + track("video", 70, type = ContentType.VIDEO), listOf(sub("a1")), now)
        assertEquals(mixed.map { it.itemId }.sorted(), shelves.flatMap { it.items }.map { it.itemId }.sorted())
    }

    @Test fun shelvesHoldMusicOnly() {
        val shelves = musicShelves(listOf(track("m", 1), track("v", 2, type = ContentType.VIDEO)), listOf(sub("a1")), now)
        assertEquals(listOf("m"), shelf(shelves, MusicShelf.NEW_TRACKS))
        assertEquals(null, shelf(shelves, MusicShelf.NEW_RELEASES))
        assertEquals(listOf("m"), shelves.single { it.shelf == MusicShelf.ARTISTS }.artists.single().items.map { it.itemId })
    }

    @Test fun anItemDatedFarAheadCountsFromWhenItWasFound() {
        val ahead = track("ahead", now + 30 * DAY_MILLIS).copy(fetchedAtMillis = 5, firstSeenAtMillis = 5)
        val shelves = musicShelves(listOf(ahead, track("dated", 10)), listOf(sub("a1")), now)
        assertEquals(listOf("dated", "ahead"), shelf(shelves, MusicShelf.NEW_TRACKS))
        assertEquals(10, shelves.single { it.shelf == MusicShelf.ARTISTS }.artists.single().newestMillis)
    }

    @Test fun artistsAreFollowedSubscriptionsWithMusicMostRecentFirst() {
        val feed = listOf(track("old", 10, "old"), track("new", 30, "new"), track("middle", 20, "middle"), track("stranger", 50, "stranger"))
        val subs = listOf(sub("old", avatar = "a-old"), sub("new", avatar = "a-new"), sub("middle"), sub("silent"))
        val artists = musicShelves(feed, subs, now).first { it.shelf == MusicShelf.ARTISTS }.artists
        assertEquals(listOf("new", "middle", "old"), artists.map { it.creatorId })
        assertEquals("a-new", artists.first().avatar)
        assertEquals(listOf("new"), artists.first().items.map { it.itemId })
    }

    @Test fun aShelfWithNothingIsLeftOutAndAllEmptyIsAnEmptyList() {
        assertTrue(musicShelves(emptyList(), listOf(sub("a1")), now).isEmpty())
        assertEquals(listOf(MusicShelf.NEW_TRACKS), musicShelves(listOf(track("a", 1)), emptyList(), now).map { it.shelf })
    }

    @Test fun shelvesComeInTheDocumentedOrder() {
        assertEquals(listOf(MusicShelf.NEW_RELEASES, MusicShelf.NEW_TRACKS, MusicShelf.ARTISTS), musicShelves(mixed, listOf(sub("a1")), now).map { it.shelf })
    }
}
