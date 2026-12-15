package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class ContentRatingRowsTest {
    private val sub = Subscription(RSS_SOURCE, "c", "Chan")

    private fun feedItem(id: String, rating: ContentRating?) = FeedItem(RSS_SOURCE, id, "c", "Chan", ContentType.COMIC, id, "u", contentRating = rating)

    private fun historyEntry(id: String, rating: ContentRating?) = HistoryEntry(RSS_SOURCE, id, ContentType.COMIC, id, "u", lastWatchedAtMillis = 1, contentRating = rating)

    private suspend fun graph(vararg ratings: Pair<String, ContentRating?>): TestGraph = testGraph().also { l ->
        l.db.subscriptions().insertIgnore(listOf(sub))
        l.db.feed().upsertAll(ratings.map { feedItem(it.first, it.second) })
        l.db.history().insertAll(ratings.map { historyEntry(it.first, it.second) })
    }

    private suspend fun TestGraph.feedIds() = feed.items(FeedFilter(), limit = 50).first().map { it.itemId }.sorted()

    private suspend fun TestGraph.historyIds() = history.entries().first().map { it.itemId }.sorted()

    private val mixed = arrayOf("safe" to ContentRating.SAFE, "ero" to ContentRating.EROTICA)

    @Test fun anItemKeepsItsRatingWhenMadePlayable() {
        assertEquals(ContentRating.EROTICA, Item("i", ContentType.COMIC, "t", "u", contentRating = ContentRating.EROTICA).toPlayItem("s").contentRating)
        assertEquals(null, Item("i", ContentType.COMIC, "t", "u").toPlayItem("s").contentRating)
    }

    @Test fun everyStoredRowKeepsItsRatingWhenMadePlayable() {
        val rows = listOf<ItemRow>(
            feedItem("i", ContentRating.EROTICA),
            historyEntry("i", ContentRating.EROTICA),
            UpdateEntry(RSS_SOURCE, "i", "c", "Chan", ContentType.COMIC, "i", "u", roundAtMillis = 1, contentRating = ContentRating.EROTICA),
            PlayItem(RSS_SOURCE, "i", ContentType.COMIC, "i", "u", contentRating = ContentRating.EROTICA),
        )
        for (r in rows) assertEquals(ContentRating.EROTICA, r.toPlayItem().contentRating, r::class.simpleName)
    }

    @Test fun aRowWithoutARatingReportsNone() {
        assertEquals(null, feedItem("i", null).contentRating)
    }

    @Test fun ratingsSurviveTheDatabase() = runBlocking {
        val l = graph("a" to ContentRating.PORNOGRAPHIC)
        l.db.updates().insertAll(listOf(UpdateEntry(RSS_SOURCE, "a", "c", "Chan", ContentType.COMIC, "a", "u", roundAtMillis = 1, contentRating = ContentRating.SUGGESTIVE)))
        assertEquals(ContentRating.PORNOGRAPHIC, l.db.feed().observe().first().single().contentRating)
        assertEquals(ContentRating.PORNOGRAPHIC, l.db.history().get(RSS_SOURCE, "a")!!.contentRating)
        assertEquals(ContentRating.SUGGESTIVE, l.db.updates().list().single().contentRating)
    }

    @Test fun theFeedAndHistoryShowEverythingUnderTheTopLimit() = runBlocking {
        val l = graph(*mixed)
        l.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        assertEquals(listOf("ero", "safe"), l.feedIds())
        assertEquals(listOf("ero", "safe"), l.historyIds())
    }

    @Test fun theLimitLeavesOutStoredRowsAboveItFromFeedAndHistory() = runBlocking {
        val l = graph(*mixed)
        l.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE)
        assertEquals(listOf("safe"), l.feedIds())
        assertEquals(listOf("safe"), l.historyIds())
    }

    @Test fun sfwModeInTheHideStyleLeavesOutStoredRows() = runBlocking {
        val l = graph(*mixed)
        l.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        l.prefs.set(SfwModePref, true)
        l.prefs.set(SfwStylePref, SfwStyle.HIDE)
        assertEquals(listOf("safe"), l.feedIds())
        assertEquals(listOf("safe"), l.historyIds())
    }

    @Test fun sfwModeInTheBlurStyleKeepsStoredRows() = runBlocking {
        val l = graph(*mixed)
        l.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        l.prefs.set(SfwModePref, true)
        l.prefs.set(SfwStylePref, SfwStyle.BLUR)
        assertEquals(listOf("ero", "safe"), l.feedIds())
        assertEquals(listOf("ero", "safe"), l.historyIds())
    }

    @Test fun turningSfwModeOffBringsHiddenRowsBack() = runBlocking {
        val l = graph(*mixed)
        l.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        l.prefs.set(SfwStylePref, SfwStyle.HIDE)
        l.prefs.set(SfwModePref, true)
        assertEquals(listOf("safe"), l.feedIds())
        l.prefs.set(SfwModePref, false)
        assertEquals(listOf("ero", "safe"), l.feedIds())
    }

    @Test fun theLibraryGateFollowsThePrefs() = runBlocking {
        val l = testGraph()
        l.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        assertEquals(ContentVisibility.SHOW, l.gatekeeper.contentGate().first().visibility("s", ContentRating.PORNOGRAPHIC))
        l.prefs.set(SfwModePref, true)
        assertEquals(ContentVisibility.BLUR, l.gatekeeper.contentGate().first().visibility("s", ContentRating.EROTICA))
        l.prefs.set(SfwStylePref, SfwStyle.HIDE)
        assertEquals(ContentVisibility.HIDE, l.gatekeeper.contentGate().first().visibility("s", ContentRating.EROTICA))
        l.prefs.set(SfwModePref, false)
        l.prefs.set(MaxContentRatingPref, ContentRating.SAFE)
        assertEquals(ContentVisibility.HIDE, l.gatekeeper.contentGate().first().visibility("s", ContentRating.SUGGESTIVE))
    }

    private fun playItem(id: String, rating: ContentRating?) = PlayItem(RSS_SOURCE, id, ContentType.COMIC, id, "u", contentRating = rating)

    private suspend fun TestGraph.hideEroticaForSfw() {
        prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        prefs.set(SfwStylePref, SfwStyle.HIDE)
        prefs.set(SfwModePref, true)
    }

    @Test fun historyReportsSfwModeWhenItOnlyHasHiddenRows() = runBlocking {
        val l = graph("ero" to ContentRating.EROTICA)
        l.hideEroticaForSfw()
        assertEquals(HiddenBy.SFW_MODE, l.gatekeeper.hiddenBy(StoredList.History).first())
    }

    @Test fun historyReportsNothingWhenARowShows() = runBlocking {
        val l = graph(*mixed)
        l.hideEroticaForSfw()
        assertEquals(null, l.gatekeeper.hiddenBy(StoredList.History).first())
    }

    @Test fun historyReportsNothingWhenNothingIsStored() = runBlocking {
        val l = testGraph()
        l.hideEroticaForSfw()
        assertEquals(null, l.gatekeeper.hiddenBy(StoredList.History).first())
    }

    @Test fun historyReportsTheAgeLimitWhenEveryRowIsAboveIt() = runBlocking {
        val l = graph("ero" to ContentRating.EROTICA)
        l.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE)
        assertEquals(HiddenBy.AGE_LIMIT, l.gatekeeper.hiddenBy(StoredList.History).first())
    }

    @Test fun turningSfwModeOffClearsTheHiddenByReason() = runBlocking {
        val l = graph("ero" to ContentRating.EROTICA)
        l.hideEroticaForSfw()
        assertEquals(HiddenBy.SFW_MODE, l.gatekeeper.hiddenBy(StoredList.History).first())
        l.prefs.set(SfwModePref, false)
        assertEquals(null, l.gatekeeper.hiddenBy(StoredList.History).first())
    }

    @Test fun theQueueReportsSfwModeWhenItOnlyHasHiddenRows() = runBlocking {
        val l = testGraph()
        l.queueRepository.enqueue(playItem("ero", ContentRating.EROTICA))
        l.hideEroticaForSfw()
        assertEquals(HiddenBy.SFW_MODE, l.gatekeeper.hiddenBy(StoredList.Queue).first())
    }

    @Test fun aPlaylistReportsTheAgeLimitWhenEveryRowIsAboveIt() = runBlocking {
        val l = testGraph()
        val id = l.playlistRepository.createPlaylist("Mix")
        l.playlistRepository.addToPlaylist(id, playItem("ero", ContentRating.EROTICA))
        l.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE)
        assertEquals(HiddenBy.AGE_LIMIT, l.gatekeeper.hiddenBy(StoredList.Playlist(id)).first())
    }

    @Test fun theFeedReportsSfwModeWhenItOnlyHasHiddenRows() = runBlocking {
        val l = graph("ero" to ContentRating.EROTICA)
        l.hideEroticaForSfw()
        assertEquals(HiddenBy.SFW_MODE, l.gatekeeper.hiddenBy(StoredList.Feed(FeedFilter())).first())
    }

    @Test fun theFeedReportsNothingWhenARowShows() = runBlocking {
        val l = graph(*mixed)
        l.hideEroticaForSfw()
        assertEquals(null, l.gatekeeper.hiddenBy(StoredList.Feed(FeedFilter())).first())
    }
}
