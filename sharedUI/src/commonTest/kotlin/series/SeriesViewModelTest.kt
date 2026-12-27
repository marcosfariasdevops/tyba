package io.gitlab.marcosfariasdev.tyba.sharedui.series

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.CreatorWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorkSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EntryTranslations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.EntryPlace
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.SourceListing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkCopy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkEntries
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceInfo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkSourceRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeriesRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.publish
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okio.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** SeriesViewModel over the test library's repositories (docs/ui.md): what the page shows, the open dialogs that survive process death in its SavedStateHandle, and the settings and items it reads. */
@OptIn(ExperimentalCoroutinesApi::class)
class SeriesViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val route = SeriesRoute("s.ext", "m", "Title")

    private fun TestScope.viewModel(
        handle: SavedStateHandle = SavedStateHandle(),
        graph: TestGraph = testGraph(),
        series: SeriesRepository = graph.seriesRepository,
        history: HistoryRepository = graph.history,
    ): SeriesViewModel = testSeriesViewModel(graph, route, handle, series, history).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    @Test fun startsWithNothingLoadedAndNoDialog() {
        val state = testSeriesViewModel(testGraph(), route).also { made += it }.uiState.value
        assertNull(state.info)
        assertTrue(state.dialogs.isEmpty())
        assertTrue(state.hasCopy)
    }

    @Test fun loadsTheSeriesAsNeitherFollowedNorTracked() = runTest {
        val state = viewModel().uiState.first { it.info != null }
        assertFalse(state.followed)
        assertNull(state.tracked)
    }

    @Test fun showsAndHidesADialog() = runTest {
        val vm = viewModel()
        vm.show(SeriesDialog.EDIT)
        assertTrue(vm.uiState.first { it.shows(SeriesDialog.EDIT) }.shows(SeriesDialog.EDIT))
        vm.hide(SeriesDialog.EDIT)
        assertFalse(vm.uiState.first { !it.shows(SeriesDialog.EDIT) }.shows(SeriesDialog.EDIT))
    }

    @Test fun theOpenDialogsAreRestoredFromTheSavedState() = runTest {
        val handle = SavedStateHandle()
        viewModel(handle).show(SeriesDialog.LINK)
        val vm = viewModel(handle.restored())
        assertEquals(setOf(SeriesDialog.LINK), vm.uiState.first { it.dialogs.isNotEmpty() }.dialogs)
    }

    @Test fun theFollowDialogsGroupsLoadOnlyWhileItIsOpen() = runTest {
        val vm = viewModel()
        assertNull(vm.uiState.first { it.info != null }.items.grouped)
        vm.show(SeriesDialog.FOLLOW)
        assertNotNull(vm.uiState.first { it.items.grouped != null }.items.grouped)
        vm.hide(SeriesDialog.FOLLOW)
        assertNull(vm.uiState.first { it.items.grouped == null }.items.grouped)
    }

    @Test fun onlyTheTrackersSignedInToAreOffered() = runTest {
        val graph = testGraph()
        val vm = viewModel(graph = graph)
        assertEquals(emptyList(), vm.uiState.first { it.info != null }.items.trackers)
        graph.prefs.set(trackerAccountPref(TrackerService.ANILIST), TrackerAccount("tok", null, Long.MAX_VALUE, "me", "cid"))
        assertEquals(listOf(TrackerService.ANILIST), vm.uiState.first { it.items.trackers.isNotEmpty() }.items.trackers)
    }

    @Test fun theViewButtonsPickIsStoredForSeriesPages() = runTest {
        val graph = testGraph()
        val vm = viewModel(graph = graph)
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.settings.density.list }.settings.density.list)
        assertEquals(FeedDensity(list = true), graph.prefs.pref(LayoutScreen.SERIES.pref).first { it != null })
    }

    @Test fun turningSfwModeOffStoresIt() = runTest {
        val graph = testGraph()
        graph.prefs.set(SfwModePref, true)
        viewModel(graph = graph).sfwOff()
        assertFalse(graph.prefs.pref(SfwModePref).first { !it })
    }

    @Test fun aLoadAsksTheSourceOnceAndARefreshOnceMore() = runTest {
        val graph = testGraph()
        var calls = 0
        val counted = object : SeriesRepository by graph.seriesRepository {
            override suspend fun info(source: String, seriesId: String): SeriesInfo = graph.seriesRepository.info(source, seriesId).also { calls++ }
        }
        val vm = viewModel(graph = graph, series = counted)
        vm.uiState.first { it.info != null }
        assertEquals(1, calls)
        vm.refresh()
        vm.uiState.first { it.reload == 1 && calls == 2 }
        assertEquals(2, calls)
    }

    @Test fun theBellSetsHowTheFollowedSeriesNotifies() = runTest {
        val db = testDatabase()
        db.subscriptions().insertIgnore(listOf(Subscription(route.source, route.seriesId, "Title", kind = SubscriptionKind.SERIES)))
        val vm = viewModel(graph = testGraph(db))
        vm.uiState.first { it.subscription != null }
        vm.setNotify(NotifyMode.ALWAYS)
        assertEquals(NotifyMode.ALWAYS, vm.uiState.first { it.subscription?.notify == NotifyMode.ALWAYS }.subscription?.notify)
    }

    @Test fun theBellMenuHidesTheFollowedSeriesFromTheInbox() = runTest {
        val db = testDatabase()
        db.subscriptions().insertIgnore(listOf(Subscription(route.source, route.seriesId, "Title", kind = SubscriptionKind.SERIES)))
        val vm = viewModel(graph = testGraph(db))
        assertEquals(true, vm.uiState.first { it.subscription != null }.subscription?.showInInbox)
        vm.setShowInInbox(false)
        assertEquals(false, vm.uiState.first { it.subscription?.showInInbox == false }.subscription?.showInInbox)
    }

    private val work = TrackedWork(route.source, route.seriesId, ContentType.COMIC, "Title", addedAtMillis = 1, updatedAtMillis = 1)
    private val follow = Subscription(route.source, route.seriesId, "Title", kind = SubscriptionKind.SERIES)

    @Test fun savingAWorkDoesNotFollowItOrAskTo() = runTest {
        val vm = viewModel()
        vm.save(work)
        val state = vm.uiState.first { it.tracked != null }
        assertFalse(state.followed)
        assertTrue(state.dialogs.isEmpty())
    }

    @Test fun followingAWorkDoesNotSaveIt() = runTest {
        val vm = viewModel()
        vm.follow(Series(route.seriesId, "Title", "https://s.test/m"), emptySet(), emptyList())
        assertNull(vm.uiState.first { it.followed }.tracked)
    }

    @Test fun savingRemovingAndUnfollowingEachLeaveTheOtherAlone() = runTest {
        val db = testDatabase()
        db.subscriptions().insertIgnore(listOf(follow))
        val vm = viewModel(graph = testGraph(db))
        // why: the follow is read by a flow of its own, so the first state with the saved work may not have it yet
        vm.uiState.first { it.followed }
        vm.save(work)
        assertTrue(vm.uiState.first { it.tracked != null }.followed)
        vm.removeTracking()
        assertTrue(vm.uiState.first { it.tracked == null }.followed)
        vm.save(work)
        vm.uiState.first { it.tracked != null }
        vm.unfollow()
        assertEquals(route.seriesId, vm.uiState.first { !it.followed }.tracked?.seriesId)
    }

    @Test fun readingLanguagesComeFromThePref() = runTest {
        val graph = testGraph()
        graph.prefs.set(KeptLanguagesPref, "en,ja")
        val vm = viewModel(graph = graph)
        assertEquals("en,ja", vm.keptLanguages.first { it == "en,ja" })
    }

    private fun chapter(id: String, language: String, unavailable: String? = null) = Item(id, ContentType.COMIC, "Chapter", "https://s.test/$id", entry = EntryRef(route.seriesId, "Title", "v1", 1, 1.0), language = language, unavailable = unavailable)

    private val twoReleases = EntryTranslations("1", listOf(chapter("c1-en", "en"), chapter("c1-pt", "pt")))

    private fun SeriesUiState.watched(id: String) = items.statuses.status(route.source, id).watched

    @Test fun entriesWaitingInTheInboxAreNew() = runTest {
        val graph = testGraph()
        graph.db.subscriptions().insertIgnore(listOf(follow))
        val vm = viewModel(graph = graph)
        assertEquals(emptySet(), vm.uiState.first { it.info != null }.items.pending)
        graph.publish(listOf(FeedItem(route.source, "c1-en", route.seriesId, "Title", ContentType.COMIC, "Chapter", "https://s.test/c1-en", publishedAtMillis = 1, fetchedAtMillis = 1, entry = EntryRef(route.seriesId, "Title", "v1", 1, 1.0))))
        assertEquals(setOf("c1-en"), vm.uiState.first { it.items.pending.isNotEmpty() }.items.pending)
    }

    @Test fun markingAnEntryReadReadsTheReleaseItShows() = runTest {
        val vm = viewModel()
        vm.mark(listOf(twoReleases), finished = true)
        assertFalse(vm.uiState.first { it.watched("c1-en") }.watched("c1-pt"))
    }

    @Test fun markingAnEntryUnreadForgetsEveryReleaseRead() = runTest {
        val graph = testGraph()
        twoReleases.translations.forEach { graph.history.markWatched(it.toPlayItem(route.source)) }
        val vm = viewModel(graph = graph)
        vm.uiState.first { it.watched("c1-en") && it.watched("c1-pt") }
        vm.mark(listOf(twoReleases), finished = false)
        assertFalse(vm.uiState.first { !it.watched("c1-en") && !it.watched("c1-pt") }.watched("c1-pt"))
    }

    @Test fun anEntryReadInAnotherReleaseIsNotMarkedAgain() = runTest {
        val graph = testGraph()
        graph.history.markWatched(chapter("c1-pt", "pt").toPlayItem(route.source))
        val vm = viewModel(graph = graph)
        vm.uiState.first { it.watched("c1-pt") }
        vm.mark(listOf(twoReleases, EntryTranslations("2", listOf(chapter("c2-en", "en")))), finished = true)
        assertFalse(vm.uiState.first { it.watched("c2-en") }.watched("c1-en"))
    }

    @Test fun markingGoesOnOnceThePageIsLeft() = runTest {
        val graph = testGraph()
        val held = CompletableDeferred<Unit>()
        val slow = object : HistoryRepository by graph.history {
            override suspend fun markWatched(items: List<PlayItem>) {
                held.await()
                graph.history.markWatched(items)
            }
        }
        val vm = viewModel(graph = graph, history = slow)
        vm.uiState.first { it.info != null }
        vm.mark(listOf(twoReleases, EntryTranslations("2", listOf(chapter("c2-en", "en")))), finished = true)
        vm.viewModelScope.cancel()
        held.complete(Unit)
        val rows = graph.db.history().observeOfSeries(route.source, route.seriesId).first { it.size == 2 }
        assertEquals(setOf("c1-en", "c2-en"), rows.filter { it.finished }.map { it.itemId }.toSet())
    }

    @Test fun downloadingPickedEntriesTakesTheReleaseEachShows() = runTest {
        val graph = testGraph()
        val gone = EntryTranslations("2", listOf(chapter("c2-en", "en", unavailable = "Removed")))
        assertEquals(1, viewModel(graph = graph).download(listOf(twoReleases, gone)))
        assertEquals(listOf("c1-en"), graph.db.downloads().list().map { it.itemId })
    }

    @Test fun theRatingKeptFromAnEarlierLoadIsKnownWhileThisOneRuns() = runTest {
        val graph = testGraph()
        // why: written long ago, so the page asks the source again, which never answers here
        graph.db.channelCache().put(ChannelCacheEntry(route.source, route.seriesId, "series", """{"id":"m","title":"Title","url":"https://s.test/m","type":"comic","contentRating":"erotica"}""", 0))
        val waiting = object : SeriesRepository by graph.seriesRepository {
            override suspend fun info(source: String, seriesId: String): SeriesInfo = awaitCancellation()
        }
        val state = viewModel(graph = graph, series = waiting).uiState.first { it.storedRating != null }
        assertEquals(ContentRating.EROTICA, state.storedRating)
        assertNull(state.info)
    }

    @Test fun theChannelsReadingIsStillThereOnReturnToThePage() = runTest {
        val asked = mutableListOf<String>()
        val channel = object : WorkSource {
            override fun works(creatorId: String): Flow<CreatorWorks?> = flowOf(CreatorWorks(readBackToMillis = 1)).also { asked += creatorId }
            override suspend fun read(creatorId: String, further: Boolean): Unit = throw IOException("no line")
        }
        val graph = testGraph(builtInSources = listOf(FakeBuiltInSources("@own").apply { works = channel }))
        val answers = MutableStateFlow(true)
        val published = object : SeriesRepository by graph.seriesRepository {
            override suspend fun info(source: String, seriesId: String): SeriesInfo {
                answers.first { it }
                return SeriesInfo(source, Series(seriesId, "Title", "https://s.test/m", creator = CreatorRef("harbor", "Harbor Clips")), followed = false)
            }
        }
        val vm = testSeriesViewModel(graph, SeriesRoute("@own", "m", "Title"), series = published).also { made += it }
        val visit = launch(start = CoroutineStart.UNDISPATCHED) { vm.works.collect {} }
        vm.works.first { it.works != null }
        vm.readOlder()
        val error = assertNotNull(vm.works.first { it.error != null }.error)

        visit.cancelAndJoin()
        answers.value = false
        // why: the page's flows feed each other, so each stops its own timeout after the one that reads it
        advanceTimeBy(60_000)
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { vm.works.collect {} }
        // why: the kept value shows until the series is asked for again; held here, so the state after it is the one the return made
        vm.works.first { it.works == null }
        answers.value = true
        assertEquals(error, vm.works.first { it.works != null }.error)
        assertEquals(listOf("harbor"), asked)
    }

    @Test fun theMergedEntriesAreStillKnownOnReturnToThePage() = runTest {
        val home = WorkSourceInfo(WorkKey("s.ext", "m"), "Title", "https://s.test/m", null, ContentType.VIDEO)
        val other = WorkSourceInfo(WorkKey("t.ext", "n"), "Title", "https://t.test/n", null, ContentType.VIDEO)
        val graph = testGraph()
        graph.get<WorkSourceRepository>().join(home, other)
        fun row(source: WorkKey, number: Double) = WorkRow(EntryPlace(1, number), listOf(WorkCopy(source, Item("e", ContentType.VIDEO, "Episode", "https://v.test/e", entry = EntryRef(source.seriesId, "Title", "s1", 1, number)))))
        val whole = WorkEntries(listOf(row(home.key, 1.0), row(other.key, 2.0)), listOf(SourceListing(home.key, 1), SourceListing(other.key, 1)))
        val part = WorkEntries(listOf(row(home.key, 1.0)), listOf(SourceListing(home.key, 1), SourceListing(other.key, null)))
        val answers = MutableStateFlow(true)
        val works = object : WorkRepository by graph.get() {
            override fun entries(key: WorkKey, retries: Flow<*>): Flow<WorkEntries> = answers.map { if (it) whole else part }
        }
        val published = object : SeriesRepository by graph.seriesRepository {
            override suspend fun info(source: String, seriesId: String): SeriesInfo {
                answers.first { it }
                return SeriesInfo(source, Series(seriesId, "Title", "https://s.test/m", type = ContentType.VIDEO), followed = false)
            }
        }
        val vm = testSeriesViewModel(graph, route, series = published, works = works).also { made += it }
        val visit = launch(start = CoroutineStart.UNDISPATCHED) { vm.uiState.collect {} }
        val listing = assertNotNull(vm.uiState.first { it.work.listing != null }.work.listing)
        val id = assertNotNull(listing.idOf("t.ext", "e"))

        visit.cancelAndJoin()
        answers.value = false
        // why: the page's flows feed each other, so each stops its own timeout after the one that reads it
        advanceTimeBy(60_000)
        val seen = mutableListOf<SeriesWork>()
        backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { vm.uiState.collect { seen += it.work } }
        vm.uiState.first { it.info == null && it.work.refreshing }
        assertEquals("t.ext" to "e", vm.work.play(Item(id, ContentType.VIDEO, "Episode", "https://v.test/e")).run { source to itemId })
        answers.value = true
        vm.uiState.first { it.info != null && !it.work.refreshing }
        assertEquals(setOf(listing), seen.map { it.listing }.toSet())
    }
}
