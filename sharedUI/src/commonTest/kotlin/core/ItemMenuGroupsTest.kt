package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.AddToLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.Builtin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.Download
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.HideChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.OpenInBrowser
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.PlayNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.Queue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.SaveToPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.WatchQueue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.Watched
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

/** docs/ui.md, the item menu: which groups an item's actions fall in, and in what order, by its type of media. */
class ItemMenuGroupsTest {
    private val like = Builtin(BuiltinPlaylist.LIKED, false)
    private val dislike = Builtin(BuiltinPlaylist.DISLIKED, false)
    private val later = Builtin(BuiltinPlaylist.WATCH_LATER, false)
    private val watched = Watched(false)
    private val queue = Queue(false)
    private val download = Download(DownloadOffer.AVAILABLE)
    private val sound = Download(DownloadOffer.AVAILABLE, audioOnly = true)

    private val read = listOf(SaveToPlaylist, watched, download, OpenInBrowser)
    private val played = listOf(like, dislike, later, SaveToPlaylist, watched, PlayNext, queue, download, sound, OpenInBrowser)

    private fun offers(vararg actions: ItemOffer): List<MenuLine> = actions.map { MenuLine.Offer(it) }

    @Test fun aChapterIsReadThenKept() = assertEquals(
        listOf(listOf(MenuLine.Versions) + offers(download, watched), offers(SaveToPlaylist, OpenInBrowser)),
        itemMenuGroups(ContentType.COMIC, read, MenuExtras(versions = true)),
    )

    @Test fun aBookHasItsAuthorByTheBrowser() = assertEquals(
        listOf(offers(download, watched), offers(SaveToPlaylist) + MenuLine.Creator + offers(OpenInBrowser)),
        itemMenuGroups(ContentType.BOOK, read, MenuExtras(creator = true)),
    )

    @Test fun aVideoIsQueuedKeptAndOpened() = assertEquals(
        listOf(
            offers(PlayNext, queue, later),
            listOf(MenuLine.Downloads(download, sound)) + offers(watched, SaveToPlaylist) + MenuLine.Rate(listOf(like, dislike)),
            listOf(MenuLine.Thumbnail) + offers(OpenInBrowser),
        ),
        itemMenuGroups(ContentType.VIDEO, played, MenuExtras(thumbnail = true)),
    )

    @Test fun aFilmIsAddedToTheLibraryBesideThePlaylists() = assertEquals(
        listOf(MenuLine.Downloads(download, sound)) + offers(watched, SaveToPlaylist, AddToLibrary) + MenuLine.Rate(listOf(like, dislike)),
        itemMenuGroups(ContentType.VIDEO, played + AddToLibrary, MenuExtras())[1],
    )

    @Test fun musicIsLikedInOneStep() = assertEquals(
        listOf(
            offers(PlayNext, queue, later),
            offers(like, dislike, SaveToPlaylist) + MenuLine.Downloads(download, sound) + offers(watched),
            listOf(MenuLine.Creator) + offers(OpenInBrowser),
        ),
        itemMenuGroups(ContentType.MUSIC, played, MenuExtras(thumbnail = true, creator = true)),
    )

    @Test fun aPodcastKeepsItsRatingBehindASubmenu() = assertEquals(
        listOf(
            offers(PlayNext, queue, later),
            listOf(MenuLine.Downloads(download, sound)) + offers(watched, SaveToPlaylist) + MenuLine.Rate(listOf(like, dislike)),
            offers(OpenInBrowser),
        ),
        itemMenuGroups(ContentType.PODCAST, played, MenuExtras()),
    )

    @Test fun onlyAVideoHasAThumbnailToView() = ContentType.entries.forEach { type ->
        val shown = itemMenuGroups(type, read, MenuExtras(thumbnail = true)).flatten().contains(MenuLine.Thumbnail)
        assertEquals(type == ContentType.VIDEO || type == ContentType.LIVE, shown, "$type")
    }

    @Test fun aVideoWhoseThumbnailIsCoveredHasNone() = assertFalse(MenuLine.Thumbnail in itemMenuGroups(ContentType.VIDEO, played, MenuExtras()).flatten())

    @Test fun whatTheListAddsComesFirst() = assertEquals(
        listOf(listOf(MenuLine.Own(0), MenuLine.Own(1)), offers(OpenInBrowser)),
        itemMenuGroups(ContentType.VIDEO, listOf(OpenInBrowser), MenuExtras(own = 2)),
    )

    @Test fun oneFormatOrOneVoteNeedsNoSubmenu() = assertEquals(
        listOf(offers(sound, like)),
        itemMenuGroups(ContentType.VIDEO, listOf(like, sound), MenuExtras()),
    )

    @Test fun titlesTheCreatorAndTheBrowserEndTheMenu() = assertEquals(
        listOf(MenuLine.ShowOriginal, MenuLine.ShowTranslation, MenuLine.AboutTranslation, MenuLine.Thumbnail, MenuLine.Creator) + offers(HideChannel, OpenInBrowser),
        itemMenuGroups(ContentType.VIDEO, played + HideChannel, MenuExtras(original = true, translation = true, thumbnail = true, creator = true, about = true)).last(),
    )

    /** An action the menu is offered is never left out, whatever the type. */
    @Test fun everyOfferHasOnePlaceInEveryType() {
        val all = played + AddToLibrary + HideChannel + WatchQueue(direct = true)
        for (type in ContentType.entries) {
            val groups = itemMenuGroups(type, all, MenuExtras(own = 1, versions = true, original = true, translation = true, thumbnail = true, creator = true))
            val placed = groups.flatten().flatMap { line ->
                when (line) {
                    is MenuLine.Offer -> listOf(line.action)
                    is MenuLine.Downloads -> listOf(line.video, line.audio)
                    is MenuLine.Rate -> line.votes
                    else -> emptyList()
                }
            }
            assertEquals(all.size, placed.size, "$type")
            assertEquals(all.toSet(), placed.toSet(), "$type")
            assertTrue(groups.none { it.isEmpty() }, "$type has an empty group")
            assertTrue(groups.flatten().containsAll(listOf(MenuLine.Own(0), MenuLine.Versions, MenuLine.ShowOriginal, MenuLine.ShowTranslation, MenuLine.Creator)), "$type")
        }
    }

    @Test fun nothingOfferedIsNoGroup() = assertEquals(emptyList(), itemMenuGroups(ContentType.VIDEO, emptyList(), MenuExtras()))
}
