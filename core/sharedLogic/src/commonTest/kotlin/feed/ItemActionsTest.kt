package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import app.cash.turbine.test
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Stream
import io.gitlab.marcosfariasdev.tyba.extensionapi.StreamKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.Streams
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.UNAVAILABLE_ERROR
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.fakeHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.Builtin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction.Download
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemFeedback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.QueueChange
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.downloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.itemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.watchQueueAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.GuestPermissions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Participant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.QueueSuggestion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Readiness
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionQueueEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionState
import io.gitlab.marcosfariasdev.tyba.testing.FakeDownloadHost
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ItemActionsTest {
    private fun item(type: ContentType = ContentType.VIDEO, creator: String? = "c") = PlayItem("s", "i", type, "T", "u", creator, "Chan")

    private fun row(status: DownloadStatus, error: String? = null) = DownloadEntry(
        "s", "i", ContentType.VIDEO, "T", "u", kind = DownloadKind.MANUAL, status = status, error = error, createdAtMillis = 1,
    )

    private val menu = ItemContext.Menu()
    private fun player(live: Boolean = false) = ItemContext.Player(live, offline = false, audioOnly = false, choice = null)

    private fun off() = BuiltinPlaylist.entries.map { Builtin(it, false) }

    private fun actions(lib: TestGraph) = ItemActions(lib, DownloadManager(lib, fakeHost(tempDirectory("ia"))))

    @Test fun downloadOfferTable() {
        val single = DownloadChoice.Single(Stream("u", StreamKind.PROGRESSIVE))
        val cases = listOf(
            downloadOffer(null, live = false, offline = false, choice = null) to DownloadOffer.AVAILABLE,
            downloadOffer(null, live = true, offline = false, choice = null) to null,
            downloadOffer(row(DownloadStatus.DONE), false, false, null) to DownloadOffer.DONE,
            downloadOffer(null, false, offline = true, choice = null) to DownloadOffer.DONE,
            downloadOffer(row(DownloadStatus.QUEUED), false, false, null) to DownloadOffer.QUEUED,
            downloadOffer(row(DownloadStatus.RUNNING), false, false, null) to DownloadOffer.QUEUED,
            downloadOffer(row(DownloadStatus.PAUSED), false, false, null) to DownloadOffer.QUEUED,
            downloadOffer(row(DownloadStatus.FAILED), false, false, null) to DownloadOffer.RETRY,
            downloadOffer(row(DownloadStatus.MISSING), false, false, null) to DownloadOffer.RETRY,
            downloadOffer(row(DownloadStatus.FAILED, UNAVAILABLE_ERROR), false, false, null) to DownloadOffer.UNAVAILABLE,
            downloadOffer(null, false, false, DownloadChoice.Unavailable) to DownloadOffer.UNAVAILABLE,
            downloadOffer(null, false, false, single) to DownloadOffer.AVAILABLE,
        )
        cases.forEachIndexed { i, (got, want) -> assertEquals(want, got, "case $i") }
    }

    @Test fun menuOffersEverythingInOrder() {
        assertEquals(
            listOf(ItemAction.HideChannel) + off() + listOf(
                ItemAction.SaveToPlaylist,
                ItemAction.Watched(false),
                ItemAction.PlayNext,
                ItemAction.Queue(false),
                Download(DownloadOffer.AVAILABLE),
                Download(DownloadOffer.AVAILABLE, audioOnly = true),
                ItemAction.OpenInBrowser,
            ),
            itemActions(item(), menu, ItemState(canHide = true)),
        )
    }

    @Test fun aWatchQueueActionOffersAddOrSuggestAndHidesQueuedOrUnsupportedItems() {
        val video = item(ContentType.VIDEO)
        val host = Participant("host", "Host", Readiness.Ready)
        val guest = Participant("guest", "Guest", Readiness.Ready)
        val current = item(ContentType.COMIC).copy(itemId = "current")
        val state = SessionState(1, "host", item = current.toWire(), participants = listOf(host, guest))
        assertEquals(ItemAction.WatchQueue(true), watchQueueAction(video, state, "host"))
        assertEquals(ItemAction.WatchQueue(false), watchQueueAction(video, state, "guest"))
        val granted = state.copy(participants = listOf(host, guest.copy(guestPermissions = GuestPermissions(addToQueue = true))))
        assertEquals(ItemAction.WatchQueue(true), watchQueueAction(video, granted, "guest"))
        assertNull(watchQueueAction(video, state, null))
        assertNull(watchQueueAction(video, null, "host"))
        assertNull(watchQueueAction(current, state, "host"))
        assertNull(watchQueueAction(video, state.copy(queue = listOf(SessionQueueEntry(1, video.toWire(), "host"))), "host"))
        assertNull(watchQueueAction(video, state.copy(suggestions = listOf(QueueSuggestion(1, video.toWire(), "guest"))), "host"))
        assertNull(watchQueueAction(item(ContentType.PODCAST), state, "host"))
        assertNull(watchQueueAction(item().copy(kind = ItemKind.SERIES), state, "host"))
    }

    @Test fun performingWatchQueueSendsAddOrSuggestAndReturnsFeedback() = runTest {
        val lib = testGraph()
        val host = lib.watchTogether.host()
        try {
            val actions = actions(lib)
            val video = item(ContentType.VIDEO).copy(itemId = "vid")
            assertEquals(ItemFeedback.WatchQueued(direct = true), actions.perform(video, ItemAction.WatchQueue(direct = true)))
            val afterAdd = assertNotNull(lib.watchTogether.session.value?.state?.value)
            assertEquals(listOf("vid"), afterAdd.queue.map { it.item.itemId })

            val suggested = video.copy(itemId = "suggested")
            assertEquals(ItemFeedback.WatchQueued(direct = false), actions.perform(suggested, ItemAction.WatchQueue(direct = false)))
            val afterSuggest = assertNotNull(lib.watchTogether.session.value?.state?.value)
            assertTrue(afterSuggest.suggestions.any { it.item.itemId == "suggested" })
        } finally {
            lib.watchTogether.end()
        }
    }

    @Test fun aSeriesCardOffersOnlyOpenInBrowser() {
        assertEquals(listOf(ItemAction.OpenInBrowser), itemActions(item().copy(kind = ItemKind.SERIES), menu, ItemState(canHide = true)))
    }

    @Test fun aWholeWorkOffersWhatAVideoDoes() {
        val state = ItemState(downloadKnown = true, inLibrary = false)
        assertEquals(itemActions(item(), menu, state), itemActions(item().copy(kind = ItemKind.WORK), menu, state))
    }

    @Test fun liveOffersNoMarkWatchedNorDownload() {
        assertTrue(itemActions(item(ContentType.LIVE), menu, ItemState()).none { it is ItemAction.Watched || it is Download })
        assertTrue(itemActions(item(), player(live = true), ItemState()).none { it is Download })
    }

    @Test fun aComicChapterOffersOneDownloadWithoutAudioOnly() {
        assertEquals(
            listOf(Download(DownloadOffer.AVAILABLE)),
            itemActions(item(ContentType.COMIC), menu, ItemState(downloadKnown = true)).filterIsInstance<Download>(),
        )
    }

    @Test fun anAudiobookOffersOneDownloadForTheWholeBook() {
        assertEquals(
            listOf(Download(DownloadOffer.AVAILABLE)),
            itemActions(item(ContentType.AUDIOBOOK), menu, ItemState(downloadKnown = true)).filterIsInstance<Download>(),
        )
        val inPlayer = ItemContext.Player(live = false, offline = false, audioOnly = false, choice = null)
        assertEquals(listOf(Download(DownloadOffer.AVAILABLE, audioOnly = true)), itemActions(item(ContentType.AUDIOBOOK), inPlayer, ItemState(downloadKnown = true)).filterIsInstance<Download>())
    }

    @Test fun aFileOfATorrentOffersOneDownloadAsItIs() {
        val file = PlayItem(TORRENT_SOURCE, "a/f.mkv", ContentType.VIDEO, "T", "magnet:")
        assertEquals(listOf(Download(DownloadOffer.AVAILABLE)), itemActions(file, menu, ItemState(downloadKnown = true)).filterIsInstance<Download>())
        // why: in the player this flag means there is no audio alone to pick
        assertEquals(listOf(Download(DownloadOffer.AVAILABLE, audioOnly = true)), itemActions(file, player(), ItemState(downloadKnown = true)).filterIsInstance<Download>())
    }

    @Test fun aComicChapterOffersReadingActionsOnly() {
        assertEquals(
            listOf(ItemAction.HideChannel, ItemAction.SaveToPlaylist, ItemAction.Watched(false), Download(DownloadOffer.AVAILABLE), ItemAction.OpenInBrowser),
            itemActions(item(ContentType.COMIC), menu, ItemState(canHide = true, downloadKnown = true)),
        )
    }

    @Test fun aComicChapterHasNoQueueEvenWhenTheMenuAllowsIt() {
        val actions = itemActions(item(ContentType.COMIC), ItemContext.Menu(queue = true), ItemState(downloadKnown = true))
        assertTrue(actions.none { it is ItemAction.PlayNext || it is ItemAction.Queue || it is Builtin })
    }

    @Test fun aBookOffersTheReadingMenuOfAComic() {
        val actions = itemActions(item(ContentType.BOOK), ItemContext.Menu(queue = true), ItemState(canHide = true, downloadKnown = true))
        assertEquals(
            listOf(ItemAction.HideChannel, ItemAction.SaveToPlaylist, ItemAction.Watched(false), Download(DownloadOffer.AVAILABLE), ItemAction.OpenInBrowser),
            actions,
        )
        assertTrue(actions.none { it is ItemAction.PlayNext || it is ItemAction.Queue || it is Builtin })
    }

    @Test fun anUnavailableChapterOffersOnlyWhatWorksOnItsPage() {
        val unavailable = item(ContentType.COMIC).copy(unavailable = "Removed")
        assertEquals(
            listOf(ItemAction.HideChannel, ItemAction.SaveToPlaylist, ItemAction.OpenInBrowser),
            itemActions(unavailable, menu, ItemState(canHide = true)),
        )
    }

    @Test fun downloadedItemOffersNoDownloadInTheMenu() {
        for (s in listOf(DownloadStatus.DONE, DownloadStatus.QUEUED, DownloadStatus.FAILED)) {
            assertTrue(itemActions(item(), menu, ItemState(download = row(s))).none { it is Download }, "$s")
        }
        assertEquals(
            listOf(Download(DownloadOffer.DONE)),
            itemActions(item(), player(), ItemState(download = row(DownloadStatus.DONE))).filterIsInstance<Download>(),
        )
        assertFalse(Download(DownloadOffer.DONE).enabled)
    }

    @Test fun hideOnlyOnAHideableLinkedChannel() {
        assertTrue(ItemAction.HideChannel !in itemActions(item(), menu, ItemState(canHide = false)))
        assertTrue(ItemAction.HideChannel !in itemActions(item(creator = null), menu, ItemState(canHide = true)))
        assertTrue(ItemAction.HideChannel !in itemActions(item(), ItemContext.Menu(channel = false), ItemState(canHide = true)))
        assertTrue(ItemAction.HideChannel !in itemActions(item(), player(), ItemState(canHide = true)))
    }

    @Test fun stateFlowsIntoToggles() {
        val got = itemActions(item(), menu, ItemState(builtins = setOf(BuiltinPlaylist.LIKED), queued = true, watched = true))
        assertTrue(Builtin(BuiltinPlaylist.LIKED, true) in got && Builtin(BuiltinPlaylist.DISLIKED, false) in got)
        assertTrue(ItemAction.Queue(true) in got && ItemAction.Watched(true) in got)
        assertTrue(itemActions(item(), ItemContext.Menu(queue = false), ItemState()).none { it is ItemAction.Queue || it == ItemAction.PlayNext })
    }

    @Test fun playerDownloadUsesTheChosenStreams() = runTest {
        val a = actions(testGraph())
        val manifestOnly = a.player(NowPlaying(item(), streams = Streams(listOf(Stream("m", StreamKind.HLS)))))
        assertEquals(DownloadChoice.Unavailable, manifestOnly.choice)
        assertEquals(off() + listOf(ItemAction.SaveToPlaylist, Download(DownloadOffer.UNAVAILABLE)), itemActions(item(), manifestOnly, ItemState()))
        val audio = a.player(NowPlaying(item(), audioOnly = true, streams = Streams(listOf(Stream("p", StreamKind.PROGRESSIVE)))))
        assertEquals(listOf(Download(DownloadOffer.AVAILABLE, audioOnly = true)), itemActions(item(), audio, ItemState()).filterIsInstance<Download>())
    }

    @Test fun theOfferedDownloadFollowsTheRowOfItsOwnItem() = runTest {
        val lib = testGraph()
        val dao = lib.db.downloads()
        dao.upsert(row(DownloadStatus.DONE).copy(source = "other"))
        dao.upsert(row(DownloadStatus.DONE).copy(itemId = "other"))
        actions(lib).offered(item(), player()).test {
            assertEquals(listOf(Download(DownloadOffer.AVAILABLE)), awaitItem().filterIsInstance<Download>())
            dao.upsert(row(DownloadStatus.RUNNING))
            assertEquals(listOf(Download(DownloadOffer.QUEUED)), awaitItem().filterIsInstance<Download>())
            // why: its progress does not change what is offered, so the failure is what comes next
            dao.setProgress("s", "i", 1, 2)
            dao.failIfRunning("s", "i", 1, "e")
            assertEquals(listOf(Download(DownloadOffer.RETRY)), awaitItem().filterIsInstance<Download>())
            dao.delete("s", "i")
            assertEquals(listOf(Download(DownloadOffer.AVAILABLE)), awaitItem().filterIsInstance<Download>())
        }
    }

    @Test fun performDownloadsAndReports() = runTest {
        val lib = testGraph()
        val a = actions(lib)
        assertEquals(ItemFeedback.DownloadAdded, a.perform(item(), Download(DownloadOffer.AVAILABLE, audioOnly = true)))
        assertEquals(true, lib.db.downloads().get("s", "i")?.audioOnly)
        assertNull(a.perform(item(), Download(DownloadOffer.QUEUED)))
    }

    @Test fun aPlainRetryInThePlayerKeepsTheFormatOfTheDownload() {
        for (rowAudio in listOf(true, false)) {
            for (playerAudio in listOf(true, false)) {
                val context = ItemContext.Player(live = false, offline = false, audioOnly = playerAudio, choice = null)
                val state = ItemState(download = row(DownloadStatus.FAILED).copy(audioOnly = rowAudio))
                assertEquals(listOf(Download(DownloadOffer.RETRY, audioOnly = rowAudio)), itemActions(item(), context, state).filterIsInstance<Download>())
            }
        }
    }

    @Test fun performingARetryFetchesTheFormatItNames() = runTest {
        val lib = testGraph()
        val a = actions(lib)
        val failed = row(DownloadStatus.FAILED)
        lib.db.downloads().upsert(failed)
        a.perform(item(), Download(DownloadOffer.RETRY, audioOnly = true))
        assertEquals(true, lib.db.downloads().get("s", "i")?.audioOnly)
        lib.db.downloads().upsert(failed.copy(audioOnly = true))
        a.perform(item(), Download(DownloadOffer.RETRY, audioOnly = false))
        assertEquals(false, lib.db.downloads().get("s", "i")?.audioOnly)
    }

    @Test fun aDownloadThatKeepsTheFormatPicksOneOnlyForAnItemWithoutARow() = runTest {
        val lib = testGraph()
        val a = actions(lib)
        val picked = Download(DownloadOffer.AVAILABLE, audioOnly = false, keepsFormat = true)
        lib.db.downloads().upsert(row(DownloadStatus.FAILED).copy(audioOnly = true))
        assertEquals(ItemFeedback.DownloadAdded, a.perform(item(), picked))
        val resumed = lib.db.downloads().get("s", "i")
        assertEquals(DownloadStatus.QUEUED to true, resumed?.status to resumed?.audioOnly)
        lib.db.downloads().delete("s", "i")
        a.perform(item(), picked.copy(audioOnly = true))
        assertEquals(true, lib.db.downloads().get("s", "i")?.audioOnly)
    }

    @Test fun likeTogglesAndReports() = runTest {
        val lib = testGraph()
        val a = actions(lib)
        assertEquals(ItemFeedback.Saved(BuiltinPlaylist.LIKED), a.perform(item(), Builtin(BuiltinPlaylist.LIKED, false)))
        assertTrue(Builtin(BuiltinPlaylist.LIKED, true) in a.offered(item(), menu).first())
        assertNull(a.perform(item(), Builtin(BuiltinPlaylist.LIKED, true)))
        assertTrue(Builtin(BuiltinPlaylist.LIKED, false) in a.offered(item(), menu).first())
    }

    @Test fun queueTogglesToRemoveAndUndoes() = runTest {
        val lib = testGraph()
        val a = actions(lib)
        val added = assertIs<ItemFeedback.Queued>(a.perform(item(), ItemAction.Queue(false)))
        assertEquals(QueueChange.ADDED, added.change)
        assertTrue(ItemAction.Queue(true) in a.offered(item(), menu).first())
        val again = assertIs<ItemFeedback.Queued>(a.perform(item(), ItemAction.Queue(false)))
        assertEquals(QueueChange.ALREADY_QUEUED, again.change)
        assertNull(again.undo)
        assertNotNull(added.undo).invoke()
        assertTrue(ItemAction.Queue(false) in a.offered(item(), menu).first())
        a.perform(item(), ItemAction.Queue(false))
        assertNull(a.perform(item(), ItemAction.Queue(true)))
        assertTrue(lib.queueRepository.queue().first().isEmpty())
    }

    @Test fun hideReportsTheChannel() = runTest {
        val a = actions(testGraph())
        assertTrue(ItemAction.HideChannel in a.offered(item(), menu).first())
        assertEquals(ItemFeedback.ChannelHidden("Chan"), a.perform(item(), ItemAction.HideChannel))
        assertTrue(ItemAction.HideChannel !in a.offered(item(), menu).first())
    }

    @Test fun watchedToggles() = runTest {
        val lib = testGraph()
        val a = actions(lib)
        assertNull(a.perform(item(), ItemAction.Watched(false)))
        assertTrue(ItemAction.Watched(true) in a.offered(item(), menu).first { ItemAction.Watched(true) in it })
        a.perform(item(), ItemAction.Watched(true))
        assertTrue(ItemAction.Watched(false) in a.offered(item(), menu).first { ItemAction.Watched(false) in it })
    }

    @Test fun nowOffersNoDownloadUntilTheRowIsRead() {
        val a = actions(testGraph())
        assertTrue(a.offeredNow(item(), menu).none { it is Download || it == ItemAction.HideChannel })
        assertEquals(off() + ItemAction.SaveToPlaylist, a.offeredNow(item(), player()))
    }

    @Test fun onlyTheMenuOfAFilmNotInTheLibraryOffersToAddIt() {
        val out = ItemState(inLibrary = false)
        assertTrue(ItemAction.AddToLibrary in itemActions(item(), menu, out))
        assertFalse(ItemAction.AddToLibrary in itemActions(item(), menu, ItemState(inLibrary = true)))
        assertFalse(ItemAction.AddToLibrary in itemActions(item(), menu, ItemState()), "not known yet")
        assertFalse(ItemAction.AddToLibrary in itemActions(item(), player(), out))
        val episode = item().copy(entry = EntryRef("s", "Show"))
        for (other in listOf(episode, item(ContentType.LIVE), item(ContentType.MUSIC), item(ContentType.COMIC), item().copy(source = TORRENT_SOURCE), item().copy(kind = ItemKind.SERIES))) {
            assertFalse(ItemAction.AddToLibrary in itemActions(other, menu, out), "$other")
        }
    }

    @Test fun addingAFilmSavesItAndEndsTheOffer() = runTest {
        val lib = testGraph()
        val a = actions(lib)
        assertTrue(ItemAction.AddToLibrary in a.offered(item(), menu).first())
        assertEquals(ItemFeedback.AddedToLibrary, a.perform(item(), ItemAction.AddToLibrary))
        assertNotNull(lib.db.tracked().get("s", filmId("i")))
        assertFalse(ItemAction.AddToLibrary in a.offered(item(), menu).first())
        assertFalse(ItemAction.AddToLibrary in a.offeredNow(item(), menu))
    }

    @Test fun stateFollowsLibrary() = runTest {
        val lib = testGraph()
        actions(lib).state(item(), ItemContext.Menu(channel = false)).test {
            assertEquals(ItemState(inLibrary = false), awaitItem())
            lib.playlistRepository.toggleBuiltin(BuiltinPlaylist.LIKED, item())
            assertEquals(ItemState(setOf(BuiltinPlaylist.LIKED), inLibrary = false), awaitItem())
            lib.db.downloads().upsert(row(DownloadStatus.QUEUED))
            assertEquals(ItemState(setOf(BuiltinPlaylist.LIKED), row(DownloadStatus.QUEUED), inLibrary = false), awaitItem())
            ensureAllEventsConsumed()
        }
    }
}
