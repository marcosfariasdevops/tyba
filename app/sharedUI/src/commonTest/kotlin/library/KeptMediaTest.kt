package io.gitlab.marcosfariasdev.tyba.sharedui.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What the user keeps of a type of media (docs/library.md): each item once, in the parts it belongs to, the last kept first. */
class KeptMediaTest {
    private fun list(id: Long, name: String, builtin: BuiltinPlaylist? = null, at: Long = id) = PlaylistSummary(Playlist(id, name, builtin, createdAtMillis = at), 0, emptyList())

    private fun entry(list: Long, id: String, at: Long, type: ContentType = ContentType.MUSIC, title: String = id, creator: String? = null, kind: ItemKind = ItemKind.MEDIA) = PlaylistEntry(list, "x", id, type, title, "https://x.test/$id", creatorName = creator, position = 0, addedAtMillis = at, kind = kind)

    private fun download(id: String, at: Long, status: DownloadStatus = DownloadStatus.DONE, type: ContentType = ContentType.MUSIC) = DownloadEntry("x", id, type, id, "https://x.test/$id", kind = DownloadKind.MANUAL, status = status, sizeBytes = 10, createdAtMillis = 0, completedAtMillis = at)

    private fun played(id: String, at: Long, type: ContentType = ContentType.MUSIC) = HistoryEntry("x", id, type, id, "https://x.test/$id", lastWatchedAtMillis = at)

    private val lists = listOf(list(1, "Liked", BuiltinPlaylist.LIKED), list(2, "Disliked", BuiltinPlaylist.DISLIKED), list(3, "Watch later", BuiltinPlaylist.WATCH_LATER), list(4, "Road trip"), list(5, "Mixed"))

    private fun kept(
        family: FeedKind = FeedKind.MUSIC,
        entries: List<PlaylistEntry> = emptyList(),
        downloads: List<DownloadEntry> = emptyList(),
        history: List<HistoryEntry> = emptyList(),
        subscriptions: List<Subscription> = emptyList(),
    ) = keptMedia(family, lists, entries, downloads, history, subscriptions)

    private fun KeptMedia.ids(part: MediaPart) = of(part).map { it.itemId }

    @Test fun anItemKeptInMoreThanOnePlaceIsListedOnceWhereItWasKeptLast() {
        val found = kept(entries = listOf(entry(1, "a", 1), entry(4, "a", 5), entry(4, "b", 3)), downloads = listOf(download("a", 2), download("c", 4)))
        assertEquals(listOf("a", "c", "b"), found.ids(MediaPart.ITEMS))
        assertEquals(listOf("a"), found.ids(MediaPart.LIKED))
        assertEquals(listOf("c", "a"), found.ids(MediaPart.DOWNLOADED))
        assertEquals(20, found.downloadedBytes)
    }

    @Test fun aDislikedItemIsNotKeptWhereverElseItIs() {
        val found = kept(entries = listOf(entry(2, "a", 1), entry(4, "a", 2), entry(4, "b", 3)), downloads = listOf(download("a", 4)))
        assertEquals(listOf("b"), found.ids(MediaPart.ITEMS))
        assertEquals(emptyList(), found.ids(MediaPart.DOWNLOADED))
    }

    @Test fun aVideoThatWasOnlyPlayedLeavesThePageEmpty() = assertTrue(kept(FeedKind.VIDEOS, history = listOf(played("clip", 1, ContentType.VIDEO))).isEmpty)

    @Test fun aDownloadThatIsNotDoneIsNotKept() = assertTrue(kept(downloads = listOf(download("a", 1, DownloadStatus.RUNNING), download("b", 1, DownloadStatus.MISSING))).isEmpty)

    @Test fun eachTypeHoldsOnlyItsOwnItemsAndNoSeriesCard() {
        val entries = listOf(entry(1, "song", 1), entry(1, "clip", 2, ContentType.VIDEO), entry(1, "album", 3, kind = ItemKind.SERIES), entry(3, "later", 4, ContentType.VIDEO))
        assertEquals(listOf("song"), kept(entries = entries).ids(MediaPart.ITEMS))
        val videos = kept(FeedKind.VIDEOS, entries)
        assertEquals(listOf("later", "clip"), videos.ids(MediaPart.ITEMS))
        assertEquals(listOf("later"), videos.ids(MediaPart.WATCH_LATER))
    }

    @Test fun aWholeWorkIsKeptAsAnyVideoIs() {
        val film = listOf(entry(3, "film", 1, ContentType.VIDEO, kind = ItemKind.WORK))
        assertEquals(listOf("film"), kept(FeedKind.VIDEOS, film).ids(MediaPart.ITEMS))
        assertEquals(listOf("film"), keptFrom("x", lists, film, emptyList()).items.map { it.itemId })
    }

    @Test fun whatWasPlayedIsRecentAndNotKept() {
        val found = kept(history = listOf(played("b", 2), played("clip", 1, ContentType.VIDEO)))
        assertEquals(listOf("b"), found.ids(MediaPart.RECENT))
        assertEquals(emptyList(), found.ids(MediaPart.ITEMS))
        assertFalse(found.isEmpty)
    }

    @Test fun aPlaylistIsOnThePageOfWhatMostOfItIs() {
        val entries = listOf(entry(4, "a", 1), entry(4, "b", 2), entry(4, "clip", 3, ContentType.VIDEO), entry(5, "c", 1), entry(5, "clip", 2, ContentType.VIDEO))
        assertEquals(listOf("Road trip"), kept(entries = entries).playlists.map { it.playlist.name })
        assertEquals(emptyList(), kept(FeedKind.VIDEOS, entries).playlists)
    }

    @Test fun theFollowsOfATypeAreItsCreatorsNewestFirst() {
        val follows = listOf(
            Subscription("x", "old", "Old band", addedAtMillis = 1, family = ContentType.MUSIC.name),
            Subscription("x", "new", "New band", addedAtMillis = 2, family = ContentType.MUSIC.name),
            Subscription("x", "vid", "Channel", addedAtMillis = 3, family = ContentType.VIDEO.name),
        )
        assertEquals(listOf("new", "old"), kept(subscriptions = follows).creators.map { it.creatorId })
        assertEquals(listOf("vid"), kept(FeedKind.VIDEOS, subscriptions = follows).creators.map { it.creatorId })
    }

    @Test fun aSearchKeepsWhatHoldsEveryWordInItsTitleOrCreator() {
        val found = kept(entries = listOf(entry(4, "a", 1, title = "Night drive", creator = "Neon"), entry(4, "b", 2, title = "Night walk", creator = "Other"))).viewed(" neon  NIGHT ", MediaSort.RECENT)
        assertEquals(listOf("a"), found.ids(MediaPart.ITEMS))
        assertEquals(emptyList(), found.playlists)
    }

    @Test fun theOrderIsByTitleOrByCreatorThenTitle() {
        val found = kept(entries = listOf(entry(4, "1", 3, title = "b", creator = "Zed"), entry(4, "2", 2, title = "C", creator = "abe"), entry(4, "3", 1, title = "a", creator = "Zed")))
        assertEquals(listOf("1", "2", "3"), found.viewed("", MediaSort.RECENT).ids(MediaPart.ITEMS))
        assertEquals(listOf("3", "1", "2"), found.viewed("", MediaSort.TITLE).ids(MediaPart.ITEMS))
        assertEquals(listOf("2", "3", "1"), found.viewed("", MediaSort.CREATOR).ids(MediaPart.ITEMS))
    }

    @Test fun whatIsKeptFromASourceIsOfEveryTypeAndOfNoOther() {
        val entries = listOf(entry(1, "song", 1), entry(4, "clip", 5, ContentType.VIDEO), entry(4, "other", 6).copy(source = "y"), entry(1, "album", 7, kind = ItemKind.SERIES), entry(2, "bad", 8), entry(4, "bad", 9))
        val found = keptFrom("x", lists, entries, listOf(download("song", 3), download("late", 4, DownloadStatus.RUNNING)))
        assertEquals(listOf("clip", "song"), found.items.map { it.itemId })
        assertEquals(listOf("song"), found.downloaded.map { it.itemId })
        assertEquals(setOf("song"), found.liked)
    }

    @Test fun aSearchAndAnOrderHoldForBothListsOfASource() {
        val found = keptFrom("x", lists, listOf(entry(1, "b", 2, title = "Bread"), entry(1, "a", 1, title = "brew"), entry(1, "c", 3, title = "Cake")), listOf(download("c", 4)))
        assertEquals(listOf("b", "a"), found.viewed("br", MediaSort.RECENT).items.map { it.itemId })
        assertEquals(listOf("b", "a", "c"), found.viewed("", MediaSort.TITLE).items.map { it.itemId })
        assertEquals(emptyList(), found.viewed("br", MediaSort.TITLE).downloaded)
    }
}
