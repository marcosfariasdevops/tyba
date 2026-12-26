package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReleaseKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoredList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FEED_PAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStart
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.MusicShelf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RecentWindow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.recentCutoff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.VideoCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.inbox.InboxGroupKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkBucket
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipInspect
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.TestCore
import io.gitlab.marcosfariasdev.tyba.sharedui.testFixture
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.publish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import io.gitlab.marcosfariasdev.tyba.testing.testGraph as coreTestGraph

// why: the library's own constants are internal to sharedLogic
private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** FeedViewModel over the repositories of an in-memory library (docs/ui.md): what the Feed shows, and the state that survives process death in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest : UiTest() {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<FeedViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val db = testDatabase()

    // why: the highlights and Automatic read the clock, so the library shares the test's fixed day
    private val graph: TestGraph = testFixture(db) { d, _ -> coreTestGraph(db = d, clock = { now }) }.graph
    private val refreshed = mutableListOf<RefreshMode>()
    private val titled = mutableListOf<Int>()

    private val noOffer = object : ArchiveOffer {
        override fun shown(): Flow<Boolean> = flowOf(false)

        override suspend fun accept() = Unit

        override suspend fun decline() = Unit
    }

    private fun recentAt(at: Long): Long = now - DAY + at

    private fun recentFilter(selection: FeedFilter = FeedFilter()): FeedFilter = selection.copy(
        recentSinceMillis = recentCutoff(now, RecentWindow.DAYS_14),
        recentNowMillis = now,
    )

    private fun item(id: String, title: String, at: Long, type: ContentType = ContentType.VIDEO, creator: String = "c1") = FeedItem("rss", id, creator, "Channel $creator", type, title, "u$id", publishedAtMillis = recentAt(at), fetchedAtMillis = recentAt(at))

    private suspend fun seed(vararg items: FeedItem) {
        db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
        db.feed().upsertAll(items.toList())
    }

    private var now = LocalDate(2026, 12, 14).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() + 12.hours.inWholeMilliseconds

    private fun made(handle: SavedStateHandle = SavedStateHandle(), highlights: FeedHighlights = graph.get<FeedHighlights>()): FeedViewModel {
        val core = TestCore(graph)
        return FeedViewModel(
            feed = graph.feed,
            groups = graph.groups,
            subscriptions = graph.subscriptions,
            mediaLinks = graph.mediaLinkRepository,
            highlights = highlights,
            inbox = graph.inbox,
            prefs = graph.prefs,
            archive = noOffer,
            refresher = { refreshed += it },
            titles = { titled += it.size },
            status = core.status,
            itemActions = core.actions,
            gate = core.gate,
            layout = core.density,
            installedSources = core.sources,
            artwork = WorkArtUseCase(graph.subscriptions, graph.artwork),
            views = graph.get(),
            clock = { now },
            handle = handle,
        ).also { made += it }
    }

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle(), highlights: FeedHighlights = graph.get<FeedHighlights>()): FeedViewModel = made(handle, highlights).also { vm ->
        backgroundScope.launch { vm.uiState.collect {} }
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private suspend fun FeedViewModel.titles() = uiState.first { it.items != null }.items.orEmpty().map { it.title }

    @Test fun itemsAreNullUntilTheFirstQueryAnswers() {
        assertNull(made().uiState.value.items)
    }

    @Test fun listsNewestFirst() = runTest {
        seed(item("a", "Older", 1), item("b", "Newer", 2))
        assertEquals(listOf("Newer", "Older"), viewModel().titles())
    }

    @Test fun theQueryFiltersAndIsRestoredFromTheSavedState() = runTest {
        seed(item("a", "Gardening basics", 1), item("b", "Rust compiler tour", 2))
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.search("rust")
        assertEquals(listOf("Rust compiler tour"), vm.uiState.first { it.items?.size == 1 }.items.orEmpty().map { it.title })
        val back = viewModel(handle.restored())
        assertEquals("rust", back.query)
        assertEquals(listOf("Rust compiler tour"), back.uiState.first { it.items?.size == 1 }.items.orEmpty().map { it.title })
    }

    @Test fun thePicksNarrowTheListAndAreRestoredFromTheSavedState() = runTest {
        seed(item("a", "A video", 1), item("b", "A podcast", 2, ContentType.PODCAST))
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        val picks = FeedFilter(types = setOf(ContentType.PODCAST))
        vm.select(picks)
        assertEquals(listOf("A podcast"), vm.uiState.first { it.items?.size == 1 }.items.orEmpty().map { it.title })
        assertEquals(picks, viewModel(handle.restored()).uiState.value.selection)
    }

    @Test fun exclusionsNarrowTheListAreRestoredAndClearWithTheOtherFilters() = runTest {
        seed(item("a", "A video", 1), item("b", "A podcast", 2, ContentType.PODCAST))
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        val picks = FeedFilter(excludedTypes = setOf(ContentType.PODCAST))
        vm.select(picks)
        assertEquals(listOf("A video"), vm.uiState.first { it.items?.size == 1 }.items.orEmpty().map { it.title })
        assertTrue(vm.uiState.first { it.items?.size == 1 }.narrowed)
        assertEquals(picks, viewModel(handle.restored()).uiState.value.selection)
        val old = viewModel(SavedStateHandle(mapOf("types" to arrayListOf("VIDEO"))))
        assertEquals(FeedFilter(types = setOf(ContentType.VIDEO)), old.uiState.value.selection)
        vm.clearFilters()
        val reset = vm.uiState.first { it.selection == FeedFilter() && it.items?.size == 2 }
        assertEquals(2, reset.items?.size)
    }

    @Test fun aTypeFeedLeavesTheSavedTypeExclusionsAndKeepsAnUnofferedFrequencyExclusion() = runTest {
        db.subscriptions().upsert(Subscription("rss", "c1", "Alpha", uploadGapMillis = HOUR, family = "VIDEO"))
        db.subscriptions().upsert(Subscription("rss", "c2", "Beta", uploadGapMillis = 7 * DAY, family = "PODCAST"))
        db.feed().upsertAll(
            listOf(
                FeedItem("rss", "v", "c1", "Alpha", ContentType.VIDEO, "A video", "uv", publishedAtMillis = recentAt(2), fetchedAtMillis = recentAt(2)),
                FeedItem("rss", "p", "c2", "Beta", ContentType.PODCAST, "A podcast", "up", publishedAtMillis = recentAt(1), fetchedAtMillis = recentAt(1)),
            ),
        )
        graph.prefs.set(FeedKindPref, FeedKind.VIDEOS)
        val handle = SavedStateHandle(mapOf("excludedTypes" to arrayListOf("PODCAST"), "excludedFrequencies" to arrayListOf("MONTHLY")))
        val vm = viewModel(handle)
        vm.uiState.first { FeedKind.VIDEOS in it.kinds }
        val videos = vm.uiState.first { it.kind == FeedKind.VIDEOS && it.items?.singleOrNull()?.title == "A video" }
        assertEquals(setOf(ContentType.PODCAST), videos.selection.excludedTypes)
        assertTrue(videos.listFilter.excludedTypes.isEmpty())
        assertEquals(setOf(UploadFrequency.MONTHLY), videos.listFilter.excludedFrequencies)
        assertTrue(videos.narrowed)
        assertEquals(listOf<AppliedChoice>(AppliedChoice.Frequency(UploadFrequency.MONTHLY, excluded = true)), videos.applied)
    }

    @Test fun videosStoresTheKindAndShowsVideoAndLiveWhileKeepingTheSavedTypes() = runTest {
        seed(item("a", "A video", 1), item("b", "A live", 2, ContentType.LIVE), item("c", "A podcast", 3, ContentType.PODCAST))
        val handle = SavedStateHandle(mapOf("types" to arrayListOf("PODCAST")))
        val vm = viewModel(handle)
        vm.uiState.first { FeedKind.VIDEOS in it.kinds }

        vm.setKind(FeedKind.VIDEOS)

        val videos = vm.uiState.first { it.kind == FeedKind.VIDEOS && it.items?.size == 2 }
        assertEquals(listOf(ContentType.LIVE, ContentType.VIDEO), videos.items.orEmpty().map { it.type })
        assertEquals(FeedKind.VIDEOS, graph.prefs.pref(FeedKindPref).first())
        assertEquals(listOf("PODCAST"), handle.get<List<String>>("types"))
        assertEquals(setOf(ContentType.PODCAST), videos.selection.types)

        vm.setKind(FeedKind.AUTOMATIC)

        val automatic = vm.uiState.first { it.kind == FeedKind.AUTOMATIC && it.items?.singleOrNull()?.type == ContentType.PODCAST }
        assertEquals(setOf(ContentType.PODCAST), automatic.selection.types)
        assertEquals(FeedKind.AUTOMATIC, graph.prefs.pref(FeedKindPref).first())
    }

    @Test fun aTypeFeedDoesNotCountTheHiddenTypePicksAsNarrowing() = runTest {
        seed(item("a", "A video", 1), item("c", "A podcast", 3, ContentType.PODCAST))
        val vm = viewModel(SavedStateHandle(mapOf("types" to arrayListOf("PODCAST"))))
        vm.uiState.first { FeedKind.VIDEOS in it.kinds }
        assertTrue(vm.uiState.first { it.kind == FeedKind.AUTOMATIC }.narrowed)

        vm.setKind(FeedKind.VIDEOS)

        assertFalse(vm.uiState.first { it.kind == FeedKind.VIDEOS }.narrowed)
    }

    @Test fun aSourcePickATypeFeedHoldsNothingOfListsNothingAndShowsItsChip() = runTest {
        db.subscriptions().upsert(Subscription("vids", "v1", "Vids"))
        db.subscriptions().upsert(Subscription("comics", "c1", "Comics"))
        db.feed().upsertAll(
            listOf(
                FeedItem("vids", "v", "v1", "Vids", ContentType.VIDEO, "Video item", "uv", publishedAtMillis = recentAt(1), fetchedAtMillis = recentAt(1)),
                FeedItem("comics", "c", "c1", "Comics", ContentType.COMIC, "Comic item", "uc", publishedAtMillis = recentAt(2), fetchedAtMillis = recentAt(2)),
            ),
        )
        val vm = viewModel()
        vm.uiState.first { it.items?.size == 2 }
        vm.select(FeedFilter(sources = setOf("vids")))
        assertEquals(listOf("Video item"), vm.uiState.first { it.items?.size == 1 }.items.orEmpty().map { it.title })

        vm.setKind(FeedKind.COMICS)

        val comics = vm.uiState.first { it.kind == FeedKind.COMICS && it.items?.isEmpty() == true }
        assertTrue(comics.narrowed)
        assertEquals(setOf("vids"), comics.selection.sources)
        assertEquals(listOf<AppliedChoice>(AppliedChoice.Source("vids", excluded = false)), comics.applied)

        vm.setKind(FeedKind.VIDEOS)

        val videos = vm.uiState.first { it.kind == FeedKind.VIDEOS && it.items?.singleOrNull()?.title == "Video item" }
        assertTrue(videos.narrowed)
    }

    @Test fun anUnavailableSavedKindFallsBackWithoutChangingThePref() = runTest {
        seed(item("a", "A video", 1), item("b", "A comic", 2, ContentType.COMIC))
        graph.prefs.set(FeedKindPref, FeedKind.VIDEOS)
        val vm = viewModel()
        vm.uiState.first { it.kind == FeedKind.VIDEOS && it.items?.singleOrNull()?.type == ContentType.VIDEO }

        db.feed().deleteFetchedBefore(recentAt(2))

        val fallback = vm.uiState.first { it.kind == FeedKind.AUTOMATIC && it.items?.singleOrNull()?.type == ContentType.COMIC }
        assertTrue(fallback.kinds.isEmpty())
        assertEquals(FeedKind.VIDEOS, graph.prefs.pref(FeedKindPref).first())
    }

    // why: the hourly channel takes the Feed, so the weekly one (a video channel) and the monthly podcast are drowned and make two highlight groups
    private suspend fun seedDrowned() {
        db.subscriptions().upsert(Subscription("rss", "hourly", "Hourly", uploadGapMillis = HOUR))
        db.subscriptions().upsert(Subscription("rss", "weekly", "Weekly", uploadGapMillis = 7 * DAY))
        db.subscriptions().upsert(Subscription("rss", "pod", "Pod", uploadGapMillis = 30 * DAY))
        graph.publish(
            listOf(
                item("h", "Hourly upload", 3, creator = "hourly"),
                item("w", "Weekly upload", 2, creator = "weekly"),
                item("p", "Pod episode", 1, ContentType.PODCAST, creator = "pod"),
            ),
        )
    }

    @Test fun theHighlightGroupsAreInTheStateInTheirOrder() = runTest {
        seedDrowned()
        val shown = viewModel().uiState.first { it.highlights.size == 2 && it.items?.size == 3 }
        assertEquals(listOf(HighlightKind.PODCASTS, HighlightKind.VIDEOS), shown.highlights.map { it.kind })
        assertNull(shown.highlight)
        assertFalse(shown.narrowed)
    }

    private suspend fun FeedViewModel.inboxTitles(count: Int): List<String> = inboxGroups.first { it.size == count }.map { it.title }

    @Test fun aHighlightOpensTheInboxOnItsSubscriptionsAndLeavesRecentAsItWas() = runTest {
        seedDrowned()
        val vm = viewModel()
        vm.uiState.first { it.highlights.size == 2 && it.items?.size == 3 }
        vm.selectMode(FeedMode.INBOX)
        vm.search("an older search")
        vm.selectMode(FeedMode.RECENT)

        vm.openHighlight(HighlightKind.VIDEOS)

        val opened = vm.uiState.first { it.mode == FeedMode.INBOX && it.highlight != null }
        assertEquals(HighlightScope(HighlightKind.VIDEOS, setOf(SubKey("rss", "weekly"))), opened.highlight)
        assertEquals("", vm.query)
        assertFalse(opened.narrowed)
        assertEquals(recentFilter(), opened.listFilter)
        assertEquals(listOf("Channel weekly"), vm.inboxTitles(1))
        assertEquals(3, vm.inboxBadge.first())

        vm.selectMode(FeedMode.RECENT)

        assertNull(vm.uiState.first { it.mode == FeedMode.RECENT }.highlight)
        vm.selectMode(FeedMode.INBOX)
        assertEquals(3, vm.inboxTitles(3).size)
    }

    @Test fun aHighlightOfPartOfAFamilyReadsAsCustomAndBackRestoresThePicks() = runTest {
        seedDrowned()
        val vm = viewModel()
        vm.uiState.first { it.highlights.size == 2 && it.items?.size == 3 }
        vm.pickMedia(FeedKind.VIDEOS)
        val before = vm.uiState.first { it.mediaChip == MediaChipState.Single(FeedKind.VIDEOS) }

        // why: the hourly channel is a video channel the highlight leaves out
        vm.openHighlight(HighlightKind.VIDEOS)
        assertEquals(MediaChipState.Custom, vm.uiState.first { it.highlight != null && it.mode == FeedMode.INBOX }.mediaChip)
        vm.selectMode(FeedMode.RECENT)
        // why: the one podcast is all of Podcasts, so its chip stands for the highlight
        vm.openHighlight(HighlightKind.PODCASTS)
        assertEquals(MediaChipState.Single(FeedKind.PODCASTS), vm.uiState.first { it.highlight?.kind == HighlightKind.PODCASTS && it.mode == FeedMode.INBOX }.mediaChip)

        vm.selectMode(FeedMode.RECENT)

        val back = vm.uiState.first { it.mode == FeedMode.RECENT && it.highlight == null }
        assertEquals(before.mediaChip, back.mediaChip)
        assertEquals(before.selection, back.selection)
        assertEquals(before.applied, back.applied)
    }

    @Test fun aHighlightOfAWholeFamilySelectsItsChip() = runTest {
        seedDrowned()
        db.subscriptions().upsert(Subscription("rss", "comic", "Comic", uploadGapMillis = 30 * DAY, kind = SubscriptionKind.SERIES))
        graph.publish(listOf(item("c", "Chapter", 1, ContentType.COMIC, creator = "comic")))
        val vm = viewModel()
        vm.uiState.first { state -> state.highlights.any { it.kind == HighlightKind.COMICS } }

        vm.openHighlight(HighlightKind.COMICS)

        assertEquals(MediaChipState.Single(FeedKind.COMICS), vm.uiState.first { it.highlight != null && it.mode == FeedMode.INBOX }.mediaChip)
    }

    @Test fun aChannelOfEpisodesAndVideosOpensEachHighlightOnItsOwnEntries() = runTest {
        db.subscriptions().upsert(Subscription("rss", "hourly", "Hourly", uploadGapMillis = HOUR))
        db.subscriptions().upsert(Subscription("rss", "mixed", "Mixed", uploadGapMillis = 30 * DAY))
        graph.publish(
            listOf(
                item("h", "Hourly upload", 4, creator = "hourly"),
                item("v", "A standalone video", 3, creator = "mixed"),
                item("e1", "First episode", 1, creator = "mixed").copy(entry = EntryRef("saga", "The Saga", number = 1.0)),
                item("e2", "Second episode", 2, creator = "mixed").copy(entry = EntryRef("saga", "The Saga", number = 2.0)),
            ),
        )
        val vm = viewModel()
        val shown = vm.uiState.first { it.highlights.size == 2 && it.mediaChoices.size == 3 }
        assertEquals(listOf(HighlightKind.SERIES to 2, HighlightKind.VIDEOS to 1), shown.highlights.map { it.kind to it.entries.sumOf { work -> work.newItems } })

        vm.openHighlight(HighlightKind.SERIES)

        val series = vm.uiState.first { it.highlight?.kind == HighlightKind.SERIES && it.mode == FeedMode.INBOX }
        assertEquals(MediaChipState.Single(FeedKind.SERIES), series.mediaChip)
        assertEquals(listOf("The Saga" to 2), vm.inboxGroups.first { groups -> groups.sumOf { it.pendingCount } == 2 }.map { it.title to it.pendingCount })

        vm.selectMode(FeedMode.RECENT)
        vm.openHighlight(HighlightKind.VIDEOS)

        // why: the hourly channel is a video channel the highlight leaves out
        assertEquals(MediaChipState.Custom, vm.uiState.first { it.highlight?.kind == HighlightKind.VIDEOS && it.mode == FeedMode.INBOX }.mediaChip)
        assertEquals(listOf(setOf(FeedKind.VIDEOS)), vm.inboxGroups.first { groups -> groups.sumOf { it.pendingCount } == 1 }.map { it.families })
    }

    @Test fun oneWorkOfAHighlightOpensTheInboxOnItAlone() = runTest {
        seedDrowned()
        db.subscriptions().upsert(Subscription("rss", "monthly", "Monthly", uploadGapMillis = 30 * DAY))
        graph.publish(listOf(item("m", "Monthly upload", 1, creator = "monthly")))
        val vm = viewModel()
        vm.uiState.first { state -> state.highlights.any { it.kind == HighlightKind.VIDEOS && it.entries.size == 2 } }

        vm.openHighlight(HighlightKind.VIDEOS, SubKey("rss", "monthly"))

        assertEquals(HighlightScope(HighlightKind.VIDEOS, setOf(SubKey("rss", "monthly")), SubKey("rss", "monthly")), vm.uiState.first { it.highlight != null }.highlight)
        assertEquals(listOf("Channel monthly"), vm.inboxTitles(1))
    }

    @Test fun openingAnotherHighlightReplacesTheScope() = runTest {
        seedDrowned()
        val vm = viewModel()
        vm.uiState.first { it.highlights.size == 2 }
        vm.openHighlight(HighlightKind.VIDEOS)
        vm.uiState.first { it.highlight?.kind == HighlightKind.VIDEOS }
        vm.selectMode(FeedMode.RECENT)

        vm.openHighlight(HighlightKind.PODCASTS)

        vm.uiState.first { it.highlight?.kind == HighlightKind.PODCASTS }
        assertEquals(listOf("Channel pod"), vm.inboxTitles(1))
    }

    @Test fun aHighlightsScopeIsRestoredFromTheSavedState() = runTest {
        seedDrowned()
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.uiState.first { it.highlights.size == 2 }
        vm.openHighlight(HighlightKind.VIDEOS, SubKey("rss", "weekly"))
        val opened = vm.uiState.first { it.highlight != null }

        val back = viewModel(handle.restored())

        assertEquals(opened.highlight, back.uiState.first { it.mode == FeedMode.INBOX }.highlight)
        assertEquals(listOf("Channel weekly"), back.inboxTitles(1))
    }

    @Test fun aHighlightSavedWithoutItsSubscriptionsIsNoScope() = runTest {
        seedDrowned()
        val vm = viewModel(SavedStateHandle(mapOf("highlight" to "VIDEOS")))
        assertNull(vm.uiState.first { it.items?.size == 3 }.highlight)
    }

    @Test fun clearingTheFiltersOfAHighlightsScopeBringsThePicksBack() = runTest {
        seedDrowned()
        val vm = viewModel()
        vm.uiState.first { it.highlights.size == 2 && it.items?.size == 3 }
        vm.select(FeedFilter(types = setOf(ContentType.PODCAST)))
        val podcasts = MediaChipState.Single(FeedKind.PODCASTS)
        vm.uiState.first { it.mediaChip == podcasts }

        vm.openHighlight(HighlightKind.VIDEOS)

        // why: the media pick leaves the video channel out, and it rests while the highlight's scope stands
        assertEquals(listOf<AppliedChoice>(AppliedChoice.Highlight(HighlightKind.VIDEOS)), vm.uiState.first { it.highlight != null }.applied)
        assertEquals(listOf("Channel weekly"), vm.inboxTitles(1))

        vm.clearFilters()

        assertEquals(podcasts, vm.uiState.first { it.mode == FeedMode.INBOX && it.highlight == null }.mediaChip)
        assertEquals(listOf("Channel pod"), vm.inboxGroups.first { it.singleOrNull()?.title == "Channel pod" }.map { it.title })
    }

    @Test fun removingTheHighlightsChipEndsItsScope() = runTest {
        seedDrowned()
        val vm = viewModel()
        vm.uiState.first { it.highlights.size == 2 }
        vm.openHighlight(HighlightKind.VIDEOS)
        val choice = vm.uiState.first { it.highlight != null }.applied.single()

        vm.removeApplied(choice)

        assertTrue(vm.uiState.first { it.highlight == null }.applied.isEmpty())
        assertEquals(3, vm.inboxTitles(3).size)
    }

    @Test fun aHighlightsScopeHoldsOnceItsEntriesAreSeenAndItsGroupLeaves() = runTest {
        seedDrowned()
        val vm = viewModel()
        vm.uiState.first { it.highlights.size == 2 }
        vm.openHighlight(HighlightKind.VIDEOS)
        vm.inboxTitles(1)

        graph.inbox.acknowledgeGroup(InboxGroupKey.Publisher("rss", "weekly"))

        assertTrue(vm.inboxTitles(0).isEmpty())
        assertEquals(HighlightKind.VIDEOS, vm.uiState.value.highlight?.kind)
        vm.selectMode(FeedMode.RECENT)
        assertEquals(listOf(HighlightKind.PODCASTS), vm.uiState.first { it.highlights.size == 1 }.highlights.map { it.kind })
    }

    @Test fun theOlderCountHoldsTheGroupsWithAnEntryRecentLeavesOut() = runTest {
        seedDrowned()
        val old = now - 40 * DAY
        graph.publish(
            listOf(
                item("w0", "Weekly long ago", 0, creator = "weekly").copy(publishedAtMillis = old, fetchedAtMillis = old),
                item("p0", "Pod long ago", 0, ContentType.PODCAST, creator = "pod").copy(publishedAtMillis = old, fetchedAtMillis = old),
            ),
        )

        val vm = viewModel()
        assertEquals(2, vm.uiState.first { it.olderInbox > 0 }.olderInbox)

        // why: the line opens the Inbox under the same picks and with no search, so it counts what the Inbox then lists
        vm.pickMedia(FeedKind.VIDEOS)
        vm.uiState.first { it.olderInbox == 1 }
        vm.selectMode(FeedMode.INBOX)
        vm.search("an older search")
        vm.selectMode(FeedMode.RECENT)
        vm.openOlder()
        assertEquals("", vm.query)
        assertEquals(FeedMode.INBOX, vm.uiState.first { it.mode == FeedMode.INBOX }.mode)
    }

    @Test fun theHighlightsAreNotReadUnderATypeFeed() = runTest {
        var reads = 0
        val counting = object : FeedHighlights {
            override fun highlights(excludedSources: Set<String>): Flow<List<HighlightGroup>> = flow {
                reads++
                emit(emptyList())
                awaitCancellation()
            }

            override fun alsoNew(main: FeedKind, excludedSources: Set<String>): Flow<List<HighlightGroup>> = flowOf(emptyList())
        }
        follow("video", ContentType.VIDEO)
        follow("music", ContentType.MUSIC)
        graph.prefs.set(FeedKindPref, FeedKind.VIDEOS)
        val vm = viewModel(highlights = counting)
        vm.uiState.first { it.kind == FeedKind.VIDEOS && it.items != null }
        runCurrent()
        assertEquals(0, reads)

        vm.setKind(FeedKind.DYNAMIC)
        vm.uiState.first { it.kind == FeedKind.DYNAMIC }
        runCurrent()
        assertEquals(1, reads)
    }

    /** Follows two drowned podcasts on two sources, with a video channel that drowns them. */
    private suspend fun seedTwoSources() {
        seedDrowned()
        db.subscriptions().upsert(Subscription("other", "pod2", "Pod two", uploadGapMillis = 30 * DAY))
        graph.publish(listOf(item("p2", "Other episode", 0, ContentType.PODCAST, creator = "pod2").copy(source = "other")))
    }

    @Test fun aHiddenSourceLeavesRecentTheInboxAndTheHighlightsAndIsRestored() = runTest {
        seedTwoSources()
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.uiState.first { it.items?.size == 4 && it.highlights.size == 2 }

        vm.select(FeedFilter(excludedSources = setOf("rss")))

        val shown = vm.uiState.first { state -> state.items?.size == 1 && state.highlights.sumOf { it.entries.size } == 1 }
        assertEquals(listOf("Other episode"), shown.items.orEmpty().map { it.title })
        assertEquals(listOf("other"), shown.highlights.single().entries.map { it.key.source })
        assertEquals(listOf<AppliedChoice>(AppliedChoice.Source("rss", excluded = true)), shown.applied)
        assertTrue(shown.narrowed)
        assertEquals(listOf("Channel pod2"), vm.inboxTitles(1))
        assertEquals(FeedFilter(excludedSources = setOf("rss")), viewModel(handle.restored()).uiState.value.selection)

        vm.removeApplied(AppliedChoice.Source("rss", excluded = true))

        val back = vm.uiState.first { it.items?.size == 4 && it.highlights.size == 2 }
        assertEquals(FeedFilter(), back.selection)
        assertTrue(back.applied.isEmpty())
    }

    @Test fun hidingASourceNeverEmptiesTheHighlightsOnTheWay() = runTest {
        seedTwoSources()
        val vm = viewModel()
        vm.uiState.first { state -> state.highlights.sumOf { it.entries.size } == 3 }
        val counts = mutableListOf<Int>()
        backgroundScope.launch { vm.uiState.collect { state -> counts += state.highlights.sumOf { it.entries.size } } }

        vm.select(FeedFilter(excludedSources = setOf("rss")))
        vm.uiState.first { state -> state.highlights.sumOf { it.entries.size } == 1 }

        assertFalse(0 in counts, "$counts")
    }

    @Test fun aTypeFeedHasNoHighlightsAndKeepsEveryItemOfItsType() = runTest {
        seedDrowned()
        db.feed().upsertAll(listOf(item("c", "A comic", 4, ContentType.COMIC, creator = "hourly")))
        val vm = viewModel()
        vm.uiState.first { FeedKind.VIDEOS in it.kinds && it.highlights.isNotEmpty() }

        vm.setKind(FeedKind.VIDEOS)

        val videos = vm.uiState.first { it.kind == FeedKind.VIDEOS && it.items?.size == 2 }
        assertTrue(videos.highlights.isEmpty())
        assertEquals(listOf("Hourly upload", "Weekly upload"), videos.items.orEmpty().map { it.title })

        vm.setKind(FeedKind.DYNAMIC)

        assertEquals(2, vm.uiState.first { it.kind == FeedKind.DYNAMIC && it.highlights.isNotEmpty() }.highlights.size)
    }

    @Test fun aNewKindEndsAHighlightsScope() = runTest {
        seedDrowned()
        val vm = viewModel()
        vm.uiState.first { FeedKind.VIDEOS in it.kinds && it.highlights.isNotEmpty() }
        vm.openHighlight(HighlightKind.PODCASTS)
        vm.uiState.first { it.highlight != null }

        vm.setKind(FeedKind.VIDEOS)

        assertNull(vm.uiState.first { it.kind == FeedKind.VIDEOS }.highlight)
        assertEquals(setOf("Channel hourly", "Channel weekly"), vm.inboxTitles(2).toSet())
    }

    // why: a second family keeps Automatic on Dynamic, and it uploads as often as the hourly channel, so neither drowns the other
    private suspend fun followHourlySong() {
        db.subscriptions().upsert(Subscription("rss", "song", "Song", uploadGapMillis = HOUR))
        db.feed().upsertAll(listOf(item("s", "A song", 4, ContentType.MUSIC, creator = "song")))
    }

    @Test fun dynamicIsTheHighlightsLayoutWhileSubscriptionsAreDrownedWithSomethingNew() = runTest {
        seedDrowned()
        val state = viewModel().uiState.first { it.highlights.isNotEmpty() && it.items?.size == 3 }
        assertEquals(FeedKind.DYNAMIC, state.effective)
        assertEquals(FeedLayout.HIGHLIGHTS, state.layout)
    }

    @Test fun dynamicIsTheUnifiedLayoutWhenNothingIsDrowned() = runTest {
        db.subscriptions().upsert(Subscription("rss", "hourly", "Hourly", uploadGapMillis = HOUR))
        db.feed().upsertAll(listOf(item("h", "Hourly upload", 3, creator = "hourly")))
        followHourlySong()
        val state = viewModel().uiState.first { it.items?.size == 2 }
        assertEquals(FeedKind.DYNAMIC, state.effective)
        assertTrue(state.highlights.isEmpty())
        assertEquals(FeedLayout.UNIFIED, state.layout)
    }

    @Test fun theLayoutFollowsTheGroupsAsTheyComeAndGo() = runTest {
        db.subscriptions().upsert(Subscription("rss", "hourly", "Hourly", uploadGapMillis = HOUR))
        db.feed().upsertAll(listOf(item("h", "Hourly upload", 3, creator = "hourly")))
        followHourlySong()
        val vm = viewModel()
        assertEquals(FeedLayout.UNIFIED, vm.uiState.first { it.items?.size == 2 }.layout)

        db.subscriptions().upsert(Subscription("rss", "weekly", "Weekly", uploadGapMillis = 7 * DAY))
        graph.publish(listOf(item("w", "Weekly upload", 2, creator = "weekly")))

        assertEquals(FeedLayout.HIGHLIGHTS, vm.uiState.first { it.highlights.isNotEmpty() }.layout)
    }

    @Test fun hidingAlsoNewTakesItsGroupsOutAndIsKeptOnTheDevice() = runTest {
        seedDrowned()
        val vm = viewModel()
        assertTrue(vm.uiState.first { it.highlights.isNotEmpty() }.alsoNew)

        vm.showAlsoNew(false)

        assertEquals(FeedLayout.UNIFIED, vm.uiState.first { !it.alsoNew && it.highlights.isEmpty() }.layout)
        assertFalse(viewModel().uiState.first { it.items?.size == 3 }.alsoNew)

        vm.showAlsoNew(true)

        assertTrue(vm.uiState.first { it.highlights.isNotEmpty() }.alsoNew)
    }

    @Test fun aTypeFeedIsTheUnifiedLayoutEvenWithDrownedSubscriptions() = runTest {
        seedDrowned()
        val vm = viewModel()
        vm.uiState.first { it.highlights.isNotEmpty() }

        vm.setKind(FeedKind.VIDEOS)

        assertEquals(FeedLayout.UNIFIED, vm.uiState.first { it.kind == FeedKind.VIDEOS && it.highlights.isEmpty() }.layout)
    }

    @Test fun theMusicKindBuildsShelvesFromTheRecentMusicAlone() = runTest {
        seed(item("v", "A video", 1), item("new", "New song", 3, ContentType.MUSIC), item("heard", "Heard song", 2, ContentType.MUSIC), item("ep", "An EP", 1, ContentType.MUSIC).copy(releaseKind = ReleaseKind.EP))
        db.history().upsert(HistoryEntry("rss", "half", ContentType.MUSIC, "Half heard", "uhalf", creatorId = "c1", creatorName = "Channel c1", lastWatchedAtMillis = now - 100))
        db.history().upsert(HistoryEntry("rss", "heard", ContentType.MUSIC, "Heard song", "uheard", creatorId = "c1", creatorName = "Channel c1", lastWatchedAtMillis = now - 500, finished = true))
        graph.prefs.set(FeedKindPref, FeedKind.MUSIC)

        val state = viewModel().uiState.first { it.kind == FeedKind.MUSIC && it.shelves.size == 3 }

        assertEquals(listOf(MusicShelf.NEW_RELEASES, MusicShelf.NEW_TRACKS, MusicShelf.ARTISTS), state.shelves.map { it.shelf })
        assertEquals(listOf("ep"), state.shelves.first { it.shelf == MusicShelf.NEW_RELEASES }.items.map { it.itemId })
        assertEquals(listOf("new", "heard"), state.shelves.first { it.shelf == MusicShelf.NEW_TRACKS }.items.map { it.itemId })
        assertEquals(listOf("c1"), state.shelves.first { it.shelf == MusicShelf.ARTISTS }.artists.map { it.creatorId })
        assertEquals(state.items?.map { it.itemId }?.sorted(), state.shelves.flatMap { it.items }.map { it.itemId }.sorted(), "the shelves hold what the list holds")
    }

    @Test fun otherKindsHaveNoShelves() = runTest {
        follow("video", ContentType.VIDEO)
        follow("music", ContentType.MUSIC)
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val vm = viewModel()
        val state = vm.uiState.first { it.items?.size == 2 }
        assertEquals(FeedKind.DYNAMIC, state.effective)
        assertTrue(state.shelves.isEmpty())
    }

    @Test fun automaticShowsTheShelvesOnlyWhileMusicIsAllTheFeedHolds() = runTest {
        repeat(9) { follow("band$it", ContentType.MUSIC) }
        val vm = viewModel()

        val state = vm.uiState.first { it.shelves.isNotEmpty() }

        assertEquals(FeedKind.AUTOMATIC, state.kind)
        assertEquals(FeedKind.MUSIC, state.presented)
        assertEquals(listOf(MusicShelf.NEW_TRACKS, MusicShelf.ARTISTS), state.shelves.map { it.shelf })
        assertEquals(9, state.shelves.first { it.shelf == MusicShelf.NEW_TRACKS }.items.size)
        assertEquals(9, state.shelves.first { it.shelf == MusicShelf.ARTISTS }.artists.size)

        follow("video", ContentType.VIDEO)

        val mixed = vm.uiState.first { it.items?.size == 10 && it.shelves.isEmpty() }
        assertEquals(FeedKind.MUSIC, mixed.resolved)
        assertEquals(FeedKind.DYNAMIC, mixed.presented)

        vm.pickMedia(FeedKind.MUSIC)

        assertEquals(FeedKind.MUSIC, vm.uiState.first { it.shelves.isNotEmpty() }.presented)
    }

    @Test fun seeingAllOfAShelfIsKeptInTheSavedStateAndClearsWhenTheKindChanges() = runTest {
        seed(item("v", "A video", 1), item("m", "A song", 2, ContentType.MUSIC))
        graph.prefs.set(FeedKindPref, FeedKind.MUSIC)
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.uiState.first { it.kind == FeedKind.MUSIC && it.shelves.isNotEmpty() }

        vm.openShelf(MusicShelf.NEW_TRACKS)

        assertEquals(MusicShelf.NEW_TRACKS, vm.uiState.first { it.shelf != null }.shelf)
        assertEquals(MusicShelf.NEW_TRACKS, viewModel(handle.restored()).uiState.first { it.shelf != null }.shelf)

        vm.openShelf(null)
        assertNull(vm.uiState.first { it.shelf == null }.shelf)

        vm.openShelf(MusicShelf.NEW_TRACKS)
        vm.setKind(FeedKind.AUTOMATIC)
        assertNull(vm.uiState.first { it.kind == FeedKind.AUTOMATIC && it.shelf == null }.shelf)
    }

    private suspend fun followVideosAndComics() {
        follow("video", ContentType.VIDEO)
        follow("comic", ContentType.COMIC)
    }

    @Test fun aFixedStartWinsOverTheSavedKind() = runTest {
        followVideosAndComics()
        graph.prefs.set(FeedKindPref, FeedKind.COMICS)
        graph.prefs.set(FeedStartPref, FeedStart.VIDEOS)

        val state = viewModel().uiState.first { it.kind == FeedKind.VIDEOS && it.items?.singleOrNull()?.type == ContentType.VIDEO }

        assertEquals(FeedKind.VIDEOS, state.effective)
        assertEquals(FeedKind.COMICS, graph.prefs.pref(FeedKindPref).first())
    }

    @Test fun aSessionPickLastsOverAFixedStartUntilTheFeedIsLeftForGood() = runTest {
        followVideosAndComics()
        graph.prefs.set(FeedStartPref, FeedStart.VIDEOS)
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.uiState.first { FeedKind.COMICS in it.kinds && it.kind == FeedKind.VIDEOS }

        vm.setKind(FeedKind.COMICS)

        vm.uiState.first { it.kind == FeedKind.COMICS && it.items?.singleOrNull()?.type == ContentType.COMIC }
        assertEquals(FeedKind.COMICS, viewModel(handle.restored()).uiState.first { it.kind == FeedKind.COMICS }.kind)
        assertEquals(FeedKind.VIDEOS, viewModel().uiState.first { it.kind == FeedKind.VIDEOS }.kind)
    }

    @Test fun anAutomaticStartOpensOnAutomaticWhateverWasLeftOpen() = runTest {
        followVideosAndComics()
        graph.prefs.set(FeedKindPref, FeedKind.MUSIC)
        graph.prefs.set(FeedStartPref, FeedStart.AUTOMATIC)

        assertEquals(FeedKind.AUTOMATIC, viewModel().uiState.first { it.kind == FeedKind.AUTOMATIC && it.kinds.isNotEmpty() }.kind)
    }

    @Test fun lastUsedKeepsTheSavedKindAndStoresThePick() = runTest {
        followVideosAndComics()
        graph.prefs.set(FeedKindPref, FeedKind.VIDEOS)
        val vm = viewModel()
        vm.uiState.first { it.kind == FeedKind.VIDEOS && it.items?.singleOrNull()?.type == ContentType.VIDEO }

        vm.setKind(FeedKind.COMICS)

        vm.uiState.first { it.kind == FeedKind.COMICS }
        assertEquals(FeedKind.COMICS, graph.prefs.pref(FeedKindPref).first())
    }

    private suspend fun storedKind(kind: FeedKind) = graph.prefs.pref(FeedKindPref).first { it == kind }

    @Test fun theFeedOpensOnTheChipPickedLast() = runTest {
        followVideosAndComics()
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.uiState.first { FeedKind.COMICS in it.kinds && it.items?.size == 2 }

        vm.pickMedia(FeedKind.COMICS)

        storedKind(FeedKind.COMICS)
        val picked = vm.uiState.first { it.items?.singleOrNull()?.type == ContentType.COMIC }
        // why: a type feed leaves the types out of the editor, so the Feed on screen stays as it was until it opens again
        assertEquals(FeedKind.AUTOMATIC, picked.kind)
        assertEquals(MediaChipState.Single(FeedKind.COMICS), picked.mediaChip)
        assertEquals(FeedKind.AUTOMATIC, viewModel(handle.restored()).uiState.first { it.mediaChip == MediaChipState.Single(FeedKind.COMICS) && it.kinds.isNotEmpty() }.kind)

        val again = viewModel()
        assertEquals(ContentType.COMIC, again.uiState.first { it.kind == FeedKind.COMICS && it.items?.size == 1 }.items?.single()?.type)

        again.pickMedia(null)
        storedKind(FeedKind.AUTOMATIC)
        assertEquals(FeedKind.AUTOMATIC, viewModel().uiState.first { it.kinds.isNotEmpty() && it.items?.size == 2 }.kind)
    }

    @Test fun clearingTheFiltersClearsTheChipPickedLast() = runTest {
        followVideosAndComics()
        val vm = viewModel()
        vm.uiState.first { FeedKind.COMICS in it.kinds }
        vm.pickMedia(FeedKind.COMICS)
        storedKind(FeedKind.COMICS)
        vm.uiState.first { it.mediaChip == MediaChipState.Single(FeedKind.COMICS) }

        vm.clearFilters()

        storedKind(FeedKind.AUTOMATIC)
        assertEquals(MediaChipState.All, vm.uiState.first { it.mediaChip == MediaChipState.All }.mediaChip)
    }

    @Test fun clearingTheFiltersClearsTheChipTheFeedOpenedOn() = runTest {
        followVideosAndComics()
        graph.prefs.set(FeedKindPref, FeedKind.COMICS)
        val vm = viewModel()
        vm.uiState.first { it.kind == FeedKind.COMICS && it.items?.size == 1 }

        vm.clearFilters()

        assertEquals(FeedKind.AUTOMATIC, vm.uiState.first { it.items?.size == 2 }.kind)
        storedKind(FeedKind.AUTOMATIC)
    }

    @Test fun theEditorStoresNoLastUsedKind() = runTest {
        followVideosAndComics()
        val vm = viewModel()
        vm.uiState.first { FeedKind.COMICS in it.kinds }

        vm.openEditor()
        vm.editDraft { FeedFilter(types = setOf(ContentType.COMIC)).toFacetSelection() }
        vm.applyDraft()

        vm.uiState.first { it.mediaChip == MediaChipState.Single(FeedKind.COMICS) }
        assertEquals(FeedKind.AUTOMATIC, graph.prefs.pref(FeedKindPref).first())
    }

    @Test fun aFixedOrAutomaticStartStoresNoChip() = runTest {
        followVideosAndComics()
        for (start in listOf(FeedStart.VIDEOS, FeedStart.AUTOMATIC)) {
            graph.prefs.set(FeedStartPref, start)
            graph.prefs.set(FeedKindPref, FeedKind.MUSIC)
            val vm = viewModel()
            vm.uiState.first { FeedKind.COMICS in it.kinds && it.kind == start.kind }

            vm.pickMedia(FeedKind.COMICS)

            vm.uiState.first { it.kind == FeedKind.AUTOMATIC && it.mediaChip == MediaChipState.Single(FeedKind.COMICS) }
            assertEquals(FeedKind.MUSIC, graph.prefs.pref(FeedKindPref).first(), start.name)
        }
    }

    private suspend fun follow(creator: String, type: ContentType) {
        db.subscriptions().upsert(Subscription("rss", creator, "Channel $creator"))
        db.feed().upsertAll(listOf(item("$creator-1", "Item of $creator", 1, type, creator)))
    }

    @Test fun automaticResolvesToComicsWithoutNarrowingTheAllView() = runTest {
        repeat(9) { follow("comic$it", ContentType.COMIC) }
        follow("video", ContentType.VIDEO)
        val vm = viewModel()

        val state = vm.uiState.first { it.resolved == FeedKind.COMICS && it.items?.size == 10 }
        assertEquals(FeedKind.AUTOMATIC, state.kind)
        assertEquals(FeedKind.COMICS, state.effective)
        assertEquals(setOf(ContentType.COMIC, ContentType.VIDEO), state.items.orEmpty().map { it.type }.toSet())
        assertEquals(FeedKind.AUTOMATIC, graph.prefs.pref(FeedKindPref).first())
    }

    @Test fun automaticResolvesFromConsumptionThroughTheViewModelAndReadsAlsoNew() = runTest {
        repeat(3) { n ->
            db.subscriptions().upsert(Subscription("rss", "comic$n", "Comic $n", uploadGapMillis = 50 * DAY, family = "COMIC"))
        }
        db.subscriptions().upsert(Subscription("rss", "video", "Video", uploadGapMillis = HOUR, family = "VIDEO"))
        graph.publish(
            listOf(
                item("c1", "Comic one", 10, ContentType.COMIC, "comic0"),
                item("v", "Video", 11, ContentType.VIDEO, "video"),
            ),
        )
        repeat(2) { n ->
            db.history().upsert(
                HistoryEntry("rss", "h$n", ContentType.COMIC, "Comic $n", "u$n", creatorId = "comic0", creatorName = "Comic 0", lastWatchedAtMillis = now - 1000),
            )
        }
        val vm = viewModel()

        // why: Automatic resolves to Comics for its presentation while All still shows every family, the video in Also new
        val state = vm.uiState.first { it.resolved == FeedKind.COMICS && it.highlights.isNotEmpty() && it.items?.size == 2 }

        assertEquals(FeedKind.AUTOMATIC, state.kind)
        assertEquals(FeedKind.COMICS, state.effective)
        assertEquals(listOf(HighlightKind.COMICS, HighlightKind.VIDEOS), state.highlights.map { it.kind })
        assertEquals(listOf("v", "c1"), state.items?.map { it.itemId })
    }

    @Test fun automaticOverEightyPercentIsExactAtEightOfTen() = runTest {
        repeat(8) { follow("comic$it", ContentType.COMIC) }
        repeat(2) { follow("video$it", ContentType.VIDEO) }
        assertEquals(FeedKind.COMICS, viewModel().uiState.first { it.resolved == FeedKind.COMICS }.resolved)
    }

    @Test fun automaticResolvesToDynamicAndShowsEverythingWhenNoFamilyHoldsEightyPercent() = runTest {
        repeat(5) { follow("comic$it", ContentType.COMIC) }
        repeat(5) { follow("video$it", ContentType.VIDEO) }
        val state = viewModel().uiState.first { it.items?.size == 10 }
        assertEquals(FeedKind.DYNAMIC, state.resolved)
        assertEquals(FeedKind.DYNAMIC, state.effective)
    }

    @Test fun aFeedWithOnlyComicsHidesTheSwitcherAndShowsTheComicsFeed() = runTest {
        repeat(3) { follow("comic$it", ContentType.COMIC) }
        val state = viewModel().uiState.first { it.resolved == FeedKind.COMICS && it.items?.size == 3 }
        assertTrue(state.kinds.isEmpty())
        assertEquals(FeedKind.AUTOMATIC, state.kind)
    }

    @Test fun pickingDynamicOverridesWhatAutomaticResolvedTo() = runTest {
        repeat(9) { follow("comic$it", ContentType.COMIC) }
        follow("video", ContentType.VIDEO)
        val vm = viewModel()
        vm.uiState.first { it.resolved == FeedKind.COMICS && it.items?.size == 10 }

        vm.setKind(FeedKind.DYNAMIC)

        val state = vm.uiState.first { it.kind == FeedKind.DYNAMIC && it.items?.size == 10 }
        assertEquals(FeedKind.DYNAMIC, state.effective)
        assertEquals(FeedKind.COMICS, state.resolved)
    }

    @Test fun automaticFollowsTheSubscriptionsWhenTheyChange() = runTest {
        repeat(4) { follow("comic$it", ContentType.COMIC) }
        val vm = viewModel()
        vm.uiState.first { it.resolved == FeedKind.COMICS && it.items?.size == 4 }

        repeat(4) { follow("video$it", ContentType.VIDEO) }

        val state = vm.uiState.first { it.resolved == FeedKind.DYNAMIC && it.items?.size == 8 }
        assertEquals(FeedKind.DYNAMIC, state.effective)
    }

    @Test fun automaticResolvedToComicsExposesAlsoNewGroupsThatOpenTheInbox() = runTest {
        repeat(3) { n ->
            db.subscriptions().upsert(Subscription("rss", "comic$n", "Comic $n", uploadGapMillis = 2 * DAY, family = "COMIC"))
        }
        db.subscriptions().upsert(Subscription("rss", "comic-rare", "Comic rare", uploadGapMillis = 50 * DAY, family = "COMIC"))
        db.subscriptions().upsert(Subscription("rss", "video", "Video", uploadGapMillis = HOUR, family = "VIDEO"))
        graph.publish(
            listOf(
                item("c1", "Comic one", 10, ContentType.COMIC, "comic0"),
                item("c2", "Comic two", 11, ContentType.COMIC, "comic1"),
                item("c3", "Comic three", 12, ContentType.COMIC, "comic2"),
                item("c4", "Comic rare", 13, ContentType.COMIC, "comic-rare"),
                item("v", "Video", 14, ContentType.VIDEO, "video"),
            ),
        )
        val vm = viewModel()
        val state = vm.uiState.first { it.resolved == FeedKind.COMICS && it.highlights.isNotEmpty() && it.items?.size == 5 }

        assertEquals(FeedKind.AUTOMATIC, state.kind)
        assertEquals(FeedKind.COMICS, state.effective)
        assertEquals(FeedLayout.HIGHLIGHTS, state.layout)
        assertEquals(listOf(HighlightKind.COMICS, HighlightKind.VIDEOS), state.highlights.map { it.kind })
        assertEquals(listOf("comic-rare"), state.highlights.first { it.kind == HighlightKind.COMICS }.entries.map { it.key.creatorId })
        assertEquals(listOf("video"), state.highlights.first { it.kind == HighlightKind.VIDEOS }.entries.map { it.key.creatorId })

        vm.openHighlight(HighlightKind.VIDEOS)

        vm.uiState.first { it.highlight?.kind == HighlightKind.VIDEOS }
        assertEquals(listOf("Channel video"), vm.inboxTitles(1))
    }

    @Test fun dynamicStillExposesHighlights() = runTest {
        seedDrowned()
        val vm = viewModel()
        vm.uiState.first { FeedKind.VIDEOS in it.kinds }
        vm.setKind(FeedKind.DYNAMIC)

        val state = vm.uiState.first { it.kind == FeedKind.DYNAMIC && it.highlights.size == 2 && it.items?.size == 3 }

        assertEquals(FeedKind.DYNAMIC, state.effective)
        assertEquals(listOf(HighlightKind.PODCASTS, HighlightKind.VIDEOS), state.highlights.map { it.kind })
    }

    @Test fun aViewsChannelClearsWhenThePicksChange() = runTest {
        seed(item("a", "A", 1))
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.openChannelView(graph.get(), "rss/c1")
        assertEquals("rss/c1", vm.uiState.first { it.channel != null }.channel)
        assertEquals("rss/c1", viewModel(handle.restored()).uiState.first { it.channel != null }.channel)
        vm.select(FeedFilter(types = setOf(ContentType.VIDEO)))
        assertNull(vm.uiState.first { it.channel == null }.channel)
    }

    @Test fun aFrequencyPickNoSubscriptionHasListsNothingUntilItsChipIsRemoved() = runTest {
        db.subscriptions().upsert(Subscription("rss", "comic", "Comic", uploadGapMillis = 30 * DAY, family = "COMIC"))
        db.subscriptions().upsert(Subscription("rss", "video", "Video", uploadGapMillis = 30 * DAY, family = "VIDEO"))
        db.feed().upsertAll(
            listOf(
                item("c", "Comic update", 1, ContentType.COMIC, creator = "comic"),
                item("v", "Video update", 2, creator = "video"),
            ),
        )
        graph.prefs.set(FeedKindPref, FeedKind.COMICS)
        val handle = SavedStateHandle(mapOf("frequencies" to arrayListOf("DAILY")))
        val vm = viewModel(handle)
        val comics = vm.uiState.first { it.kind == FeedKind.COMICS && it.items != null && it.frequencies == listOf(UploadFrequency.MONTHLY) }
        assertEquals(emptyList(), comics.items)
        assertTrue(comics.narrowed)
        val chip = AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = false)
        assertEquals(listOf<AppliedChoice>(chip), comics.applied)

        vm.removeApplied(chip)

        val lifted = vm.uiState.first { it.items?.size == 1 }
        assertEquals(listOf("Comic update"), lifted.items.orEmpty().map { it.title })
        assertFalse(lifted.narrowed)
    }

    @Test fun automaticAndDynamicOfferOnlyTheBucketsPresentAmongTheSubscriptions() = runTest {
        db.subscriptions().upsert(Subscription("rss", "daily", "Daily", uploadGapMillis = DAY, family = "VIDEO"))
        db.subscriptions().upsert(Subscription("rss", "weekly", "Weekly", uploadGapMillis = 2 * DAY, family = "COMIC"))
        db.subscriptions().upsert(Subscription("rss", "monthly", "Monthly", uploadGapMillis = 30 * DAY, family = "MUSIC"))
        db.subscriptions().upsert(Subscription("rss", "rare", "Rare", family = "MUSIC"))
        db.feed().upsertAll(
            listOf(
                item("d", "Daily upload", 4, creator = "daily"),
                item("w", "Weekly update", 3, ContentType.COMIC, creator = "weekly"),
                item("m", "Monthly release", 2, ContentType.MUSIC, creator = "monthly"),
                item("r", "Rare release", 1, ContentType.MUSIC, creator = "rare"),
            ),
        )
        val vm = viewModel()
        val automatic = vm.uiState.first { it.resolved == FeedKind.DYNAMIC && it.items?.size == 4 }
        assertEquals(FeedKind.AUTOMATIC, automatic.kind)
        assertEquals(FeedKind.DYNAMIC, automatic.effective)
        assertEquals(listOf(UploadFrequency.DAILY, UploadFrequency.WEEKLY, UploadFrequency.MONTHLY, UploadFrequency.RARELY), automatic.frequencies)

        vm.setKind(FeedKind.VIDEOS)
        val videos = vm.uiState.first { it.kind == FeedKind.VIDEOS && it.items?.singleOrNull()?.title == "Daily upload" }
        assertEquals(listOf(UploadFrequency.DAILY), videos.frequencies)

        vm.setKind(FeedKind.DYNAMIC)
        val dynamic = vm.uiState.first { it.kind == FeedKind.DYNAMIC && it.items?.size == 4 }
        assertEquals(listOf(UploadFrequency.DAILY, UploadFrequency.WEEKLY, UploadFrequency.MONTHLY, UploadFrequency.RARELY), dynamic.frequencies)
    }

    @Test fun aTypeFeedAppliesTheFrequencyBucketsItOffers() = runTest {
        db.subscriptions().upsert(Subscription("rss", "comic", "Comic", uploadGapMillis = 30 * DAY, family = "COMIC"))
        db.subscriptions().upsert(Subscription("rss", "video", "Video", uploadGapMillis = 30 * DAY, family = "VIDEO"))
        db.feed().upsertAll(
            listOf(
                item("c", "Comic update", 1, ContentType.COMIC, creator = "comic"),
                item("v", "Video update", 2, creator = "video"),
            ),
        )
        graph.prefs.set(FeedKindPref, FeedKind.COMICS)
        val handle = SavedStateHandle(mapOf("frequencies" to arrayListOf("MONTHLY")))
        val state = viewModel(handle).uiState.first { it.kind == FeedKind.COMICS && it.items != null }
        assertEquals(listOf("Comic update"), state.items.orEmpty().map { it.title })
        assertTrue(state.narrowed)
    }

    @Test fun aSavedPickThatNoLongerExistsReadsAsNoPick() = runTest {
        val handle = SavedStateHandle(mapOf("types" to arrayListOf("VIDEO", "GONE"), "frequencies" to arrayListOf("GONE")))
        assertEquals(FeedFilter(types = setOf(ContentType.VIDEO)), viewModel(handle).uiState.value.selection)
    }

    @Test fun aRoundStartsOnRequest() = runTest {
        val vm = viewModel()
        vm.refresh(RefreshMode.ALL)
        assertEquals(listOf(RefreshMode.ALL), refreshed)
    }

    @Test fun titlesOfTheItemsOnScreenAreReported() = runTest {
        viewModel().onScreen(listOf())
        assertEquals(listOf(0), titled)
    }

    @Test fun theViewButtonsPickIsStoredAndShownAsTheLayout() = runTest {
        val vm = viewModel()
        assertEquals(LayoutScreen.FEED.default, vm.uiState.value.density)
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.density.list }.density.list)
        assertEquals(FeedDensity(list = true), graph.prefs.pref(LayoutScreen.FEED.pref).first())
    }

    private fun chapter(id: String, work: String, at: Long, number: Double, rating: ContentRating? = null) = FeedItem(
        "rss", id, work, "Creator of $work", ContentType.COMIC, "Chapter $number", "u$id", publishedAtMillis = recentAt(at), fetchedAtMillis = recentAt(at),
        entry = EntryRef(work, "Work $work", number = number), contentRating = rating,
    )

    // why: a video beside the comics, so the feed holds two families and the switcher offers the Comics kind
    private suspend fun seedComics(vararg chapters: FeedItem) {
        db.subscriptions().upsert(Subscription("rss", "w1", "Work one", avatar = "poster-1", kind = SubscriptionKind.SERIES))
        db.subscriptions().upsert(Subscription("rss", "w2", "Work two", kind = SubscriptionKind.SERIES))
        db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
        db.feed().upsertAll(chapters.toList() + item("v", "A video", 1))
        graph.prefs.set(FeedKindPref, FeedKind.COMICS)
    }

    @Test fun theComicsKindGroupsTheChaptersIntoOneCardPerWorkNewestUpdateFirst() = runTest {
        seedComics(chapter("a1", "w1", 10, 1.0), chapter("a2", "w1", 20, 2.0), chapter("a3", "w1", 30, 3.0), chapter("b1", "w2", 40, 7.0))
        val state = viewModel().uiState.first { it.kind == FeedKind.COMICS && it.works.size == 2 }
        assertEquals(listOf("Work two", "Work one"), state.works.map { it.name })
        assertEquals(listOf(1, 3), state.works.map { it.unread })
        assertEquals(listOf("b1", "a1"), state.works.map { it.next?.itemId })
        assertEquals(listOf(null, "poster-1"), state.works.map { it.cover })
    }

    @Test fun aReadChapterLeavesTheCountAndMovesContinueOn() = runTest {
        seedComics(chapter("a1", "w1", 10, 1.0), chapter("a2", "w1", 20, 2.0))
        val vm = viewModel()
        vm.uiState.first { it.works.singleOrNull()?.unread == 2 }
        graph.history.markWatched(chapter("a1", "w1", 10, 1.0).toPlayItem())
        val state = vm.uiState.first { it.works.singleOrNull()?.unread == 1 }
        assertEquals("a2", state.works.single().next?.itemId)
    }

    @Test fun aWorkReadToItsNewestChapterKeepsItsCard() = runTest {
        seedComics(chapter("a1", "w1", 10, 1.0), chapter("b1", "w2", 20, 1.0))
        val vm = viewModel()
        vm.uiState.first { it.works.size == 2 }

        graph.history.markWatched(chapter("b1", "w2", 20, 1.0).toPlayItem())

        val state = vm.uiState.first { state -> state.works.any { it.unread == 0 } }
        assertEquals(listOf("Work two", "Work one"), state.works.map { it.name })
        assertNull(state.works.first().next)
        assertEquals(2, state.items?.size, "the cards stand for the chapters the list holds")
    }

    @Test fun theComicsKindOffersNoVideoCategory() = runTest {
        seedComics(chapter("a1", "w1", 10, 1.0))
        graph.prefs.set(VideoCategoriesPref, true)
        db.itemCategories().putAll(listOf(ItemCategory("rss", "v", "Gaming"), ItemCategory("rss", "a1", "Story")))
        val vm = viewModel()

        val comics = vm.uiState.first { it.kind == FeedKind.COMICS && it.choices != null && it.items?.isNotEmpty() == true }

        assertEquals(listOf("Story"), comics.choices?.categories)
        assertFalse("Gaming" in comics.choices?.categories.orEmpty())

        vm.setKind(FeedKind.VIDEOS)

        val videos = vm.uiState.first { it.kind == FeedKind.VIDEOS && it.choices?.categories == listOf("Gaming") }
        assertFalse("Story" in videos.choices?.categories.orEmpty())
    }

    @Test fun theListFilterOfATypeFeedHoldsTheKindsTypesAndKeepsTheSavedPicksApart() = runTest {
        seedComics(chapter("a1", "w1", 10, 1.0))
        val vm = viewModel()
        vm.select(FeedFilter(types = setOf(ContentType.VIDEO)))
        val state = vm.uiState.first { it.kind == FeedKind.COMICS && it.selection.types == setOf(ContentType.VIDEO) && it.items?.size == 1 }
        assertEquals(setOf(ContentType.COMIC), state.listFilter.types)
        assertEquals(setOf(ContentType.VIDEO), state.selection.types)
    }

    @Test fun theListFilterLeavesTheAllViewUnnarrowedWhenAutomaticResolvesToComics() = runTest {
        (1..4).forEach { n -> db.subscriptions().upsert(Subscription("rss", "w$n", "Work $n", kind = SubscriptionKind.SERIES)) }
        db.feed().upsertAll(listOf(chapter("a1", "w1", 10, 1.0), chapter("b1", "w2", 30, 1.0), chapter("c1", "w3", 40, 1.0), chapter("d1", "w4", 50, 1.0)))
        graph.prefs.set(FeedKindPref, FeedKind.AUTOMATIC)
        val state = viewModel().uiState.first { it.resolved == FeedKind.COMICS && it.items?.size == 4 }
        assertEquals(FeedKind.COMICS, state.effective)
        assertTrue(state.listFilter.types.isEmpty())
    }

    @Test fun theGateKeepsAHiddenChapterOutOfTheCards() = runTest {
        seedComics(chapter("a1", "w1", 10, 1.0), chapter("b1", "w2", 20, 1.0, rating = ContentRating.EROTICA))
        val state = viewModel().uiState.first { it.kind == FeedKind.COMICS && it.items?.size == 1 }
        assertEquals(listOf("Work one"), state.works.map { it.name })
    }

    @Test fun automaticShowsTheCardsOnlyWhileComicsAreAllTheFeedHolds() = runTest {
        (1..4).forEach { n -> db.subscriptions().upsert(Subscription("rss", "w$n", "Work $n", kind = SubscriptionKind.SERIES)) }
        db.feed().upsertAll(listOf(chapter("a1", "w1", 10, 1.0), chapter("a2", "w1", 20, 2.0), chapter("b1", "w2", 30, 1.0), chapter("c1", "w3", 40, 1.0), chapter("d1", "w4", 50, 1.0)))
        val vm = viewModel()
        val state = vm.uiState.first { it.works.size == 4 }
        assertEquals(FeedKind.AUTOMATIC, state.kind)
        assertEquals(2, state.works.first { it.key.creatorId == "w1" }.unread)

        follow("video", ContentType.VIDEO)

        // why: comics still lead, but the video would be missing from the cards
        val mixed = vm.uiState.first { it.items?.size == 6 && it.works.isEmpty() }
        assertEquals(FeedKind.COMICS, mixed.resolved)
        assertEquals(FeedKind.DYNAMIC, mixed.presented)
    }

    @Test fun otherKindsHaveNoCards() = runTest {
        seedComics(chapter("a1", "w1", 10, 1.0))
        graph.prefs.set(FeedKindPref, FeedKind.AUTOMATIC)
        assertTrue(viewModel().uiState.first { it.kind == FeedKind.AUTOMATIC && it.items?.size == 2 }.works.isEmpty())
    }

    @Test fun theComicsViewButtonKeepsItsOwnLayoutApartFromTheFeeds() = runTest {
        val vm = viewModel()
        assertEquals(LayoutScreen.FEED_COMICS.default, vm.uiState.value.comicsDensity)
        vm.setComicsDensity(FeedDensity.LIST)
        assertTrue(vm.uiState.first { it.comicsDensity.list }.comicsDensity.list)
        assertEquals(FeedDensity.LIST, graph.prefs.pref(LayoutScreen.FEED_COMICS.pref).first())
        assertEquals(LayoutScreen.FEED.default, vm.uiState.value.density)
    }

    @Test fun theSfwSwitchTurnsSfwModeOnAndOffAboveSuggestive() = runTest {
        graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        val vm = viewModel()
        vm.setSfw(true)
        assertTrue(vm.uiState.first { it.sfw.on }.sfw.offered)
        vm.setSfw(false)
        assertFalse(vm.uiState.first { !it.sfw.on }.sfw.on)
        assertFalse(graph.prefs.pref(SfwModePref).first())
    }

    @Test fun anItemShowsItsWatchedMarkFromTheStatuses() = runTest {
        seed(item("a", "Seen", 1))
        val play = item("a", "Seen", 1).toPlayItem()
        graph.history.markWatched(play)
        assertTrue(viewModel().uiState.first { it.statuses.of(play).status.watched }.statuses.of(play).status.watched)
    }

    @Test fun theGateHidesNothingInAnEmptyFeed() = runTest {
        assertNull(viewModel().hiddenBy(StoredList.Feed(FeedFilter(), 0, "")).first())
    }

    @Test fun theOpenChipsGroupsAreInTheStateAndItClosesAgain() = runTest {
        val vm = viewModel()
        vm.inspect(ChipInspect.AutoCategory("gaming"))
        val open = vm.uiState.first { it.inspecting != null && it.grouped != null }
        assertEquals(ChipInspect.AutoCategory("gaming"), open.inspecting)
        assertNotNull(open.grouped)
        vm.inspect(null)
        assertNull(vm.uiState.first { it.inspecting == null }.inspecting)
    }

    @Test fun theDayTurnsAtMidnightInTheZone() = runTest {
        val vm = made()
        assertEquals(LocalDate(2026, 12, 14), vm.today(TimeZone.UTC))
        var next: LocalDate? = null
        val watching = launch { next = vm.todayChanges(TimeZone.UTC).first() }
        advanceTimeBy(12.hours.inWholeMilliseconds)
        now += 12.hours.inWholeMilliseconds
        runCurrent()
        assertEquals(LocalDate(2026, 12, 15), next)
        watching.cancel()
    }

    private fun entry(id: String, work: String, number: Double, title: String = "Entry $id", at: Long = number.toLong()) = FeedItem(
        "rss", id, "c1", "Work $work", ContentType.COMIC, title, "u$id", publishedAtMillis = recentAt(at), fetchedAtMillis = recentAt(at),
        entry = EntryRef(work, "Work $work", null, 1, number),
    )

    @Test fun entriesOfOneWorkInLowFlowAreOneGroup() = runTest {
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        seed(entry("a1", "x", 1.0), entry("a2", "x", 2.0), item("v", "Video", 0))
        val buckets = viewModel().uiState.first { it.items != null }.workGroups
        assertEquals(2, buckets.size)
        val group = assertIs<WorkBucket.Group<FeedItem>>(buckets[0])
        assertEquals(listOf("a2", "a1"), group.entries.map { it.itemId })
        assertIs<WorkBucket.Single<FeedItem>>(buckets[1])
    }

    @Test fun filtersApplyBeforeGrouping() = runTest {
        seed(entry("a1", "x", 1.0, title = "Alpha one"), entry("a2", "x", 2.0, title = "Beta two"))
        val vm = viewModel()
        vm.search("beta")
        val buckets = vm.uiState.first { it.items?.size == 1 }.workGroups
        assertIs<WorkBucket.Single<FeedItem>>(buckets.single())
    }

    @Test fun switchingKindKeepsTheSourcePickAndItsAppliedChoice() = runTest {
        db.subscriptions().upsert(Subscription("vid1", "v1", "Vids one", family = "VIDEO"))
        db.subscriptions().upsert(Subscription("vid2", "v2", "Vids two", family = "VIDEO"))
        db.subscriptions().upsert(Subscription("comic1", "c1", "Comics one", family = "COMIC"))
        db.subscriptions().upsert(Subscription("comic2", "c2", "Comics two", family = "COMIC"))
        db.feed().upsertAll(
            listOf(
                FeedItem("vid1", "v1i", "v1", "Vids one", ContentType.VIDEO, "Video one", "uv1", publishedAtMillis = recentAt(4), fetchedAtMillis = recentAt(4)),
                FeedItem("vid2", "v2i", "v2", "Vids two", ContentType.VIDEO, "Video two", "uv2", publishedAtMillis = recentAt(3), fetchedAtMillis = recentAt(3)),
                FeedItem("comic1", "c1i", "c1", "Comics one", ContentType.COMIC, "Comic one", "uc1", publishedAtMillis = recentAt(2), fetchedAtMillis = recentAt(2)),
                FeedItem("comic2", "c2i", "c2", "Comics two", ContentType.COMIC, "Comic two", "uc2", publishedAtMillis = recentAt(1), fetchedAtMillis = recentAt(1)),
            ),
        )
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val vm = viewModel()
        val offered = vm.uiState.first { it.items != null && it.offeredSources.size == 4 }
        assertEquals(FeedKind.DYNAMIC, offered.effective)
        vm.select(FeedFilter(sources = setOf("vid1")))
        val dynamic = vm.uiState.first { it.selection.sources == setOf("vid1") && it.items?.singleOrNull()?.title == "Video one" }
        assertEquals(listOf(AppliedChoice.Source("vid1", excluded = false)), dynamic.applied)

        vm.setKind(FeedKind.COMICS)

        val comics = vm.uiState.first { it.kind == FeedKind.COMICS && it.items?.isEmpty() == true }
        assertEquals(setOf("vid1"), comics.selection.sources)
        assertEquals(listOf<AppliedChoice>(AppliedChoice.Source("vid1", excluded = false)), comics.applied)

        vm.setKind(FeedKind.DYNAMIC)

        val restored = vm.uiState.first { it.kind == FeedKind.DYNAMIC && it.items?.singleOrNull()?.title == "Video one" }
        assertEquals(setOf("vid1"), restored.selection.sources)
        assertEquals(listOf(AppliedChoice.Source("vid1", excluded = false)), restored.applied)
    }

    @Test fun automaticResolvedToAFamilyKeepsTheCommittedTypeEntries() = runTest {
        repeat(9) { follow("comic$it", ContentType.COMIC) }
        follow("video", ContentType.VIDEO)
        val vm = viewModel()
        val automatic = vm.uiState.first { it.resolved == FeedKind.COMICS && it.kinds.isNotEmpty() }
        assertEquals(FeedKind.AUTOMATIC, automatic.kind)
        vm.select(FeedFilter(types = setOf(ContentType.PODCAST), excludedTypes = setOf(ContentType.MUSIC)))
        val state = vm.uiState.first { it.selection.types == setOf(ContentType.PODCAST) && it.selection.excludedTypes == setOf(ContentType.MUSIC) }
        assertEquals(FeedKind.COMICS, state.effective)
        assertEquals(
            listOf(
                AppliedChoice.Type(ContentType.PODCAST, excluded = false),
                AppliedChoice.Type(ContentType.MUSIC, excluded = true),
            ),
            state.applied,
        )
    }

    @Test fun anExcludedTypeShowsInAppliedChoicesAsExcluded() = runTest {
        seed(item("a", "A video", 1), item("b", "A podcast", 2, ContentType.PODCAST))
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val vm = viewModel()
        vm.uiState.first { it.items?.size == 2 }
        vm.select(FeedFilter(types = setOf(ContentType.VIDEO), excludedTypes = setOf(ContentType.PODCAST)))
        val state = vm.uiState.first { it.selection.types == setOf(ContentType.VIDEO) && it.selection.excludedTypes == setOf(ContentType.PODCAST) }
        assertEquals(
            listOf(
                AppliedChoice.Type(ContentType.VIDEO, excluded = false),
                AppliedChoice.Type(ContentType.PODCAST, excluded = true),
            ),
            state.applied,
        )
    }

    @Test fun hideWatchedAddsHideWatchedToAppliedChoices() = runTest {
        seed(item("a", "A video", 1))
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val vm = viewModel()
        val off = vm.uiState.first { it.items != null && !it.hideWatched }
        assertEquals(emptyList<AppliedChoice>(), off.applied)
        vm.hideWatched(true)
        val on = vm.uiState.first { it.hideWatched }
        assertEquals(listOf(AppliedChoice.HideWatched), on.applied)
        vm.hideWatched(false)
        val again = vm.uiState.first { !it.hideWatched }
        assertEquals(emptyList<AppliedChoice>(), again.applied)
    }

    @Test fun clearFiltersEmptiesAppliedChoices() = runTest {
        db.subscriptions().upsert(Subscription("src1", "c1", "One", uploadGapMillis = HOUR, family = "VIDEO"))
        db.subscriptions().upsert(Subscription("src2", "c2", "Two", uploadGapMillis = HOUR, family = "VIDEO"))
        db.feed().upsertAll(
            listOf(
                FeedItem("src1", "i1", "c1", "One", ContentType.VIDEO, "One item", "u1", publishedAtMillis = recentAt(2), fetchedAtMillis = recentAt(2)),
                FeedItem("src2", "i2", "c2", "Two", ContentType.VIDEO, "Two item", "u2", publishedAtMillis = recentAt(1), fetchedAtMillis = recentAt(1)),
                // why: a second media family keeps Dynamic on offer, so type picks are applied rather than dormant under a resolved family
                FeedItem("src1", "cm1", "c1", "One", ContentType.COMIC, "One comic", "u3", publishedAtMillis = recentAt(0), fetchedAtMillis = recentAt(0)),
            ),
        )
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val vm = viewModel()
        vm.uiState.first { it.offeredSources.size == 2 && it.frequencies == listOf(UploadFrequency.DAILY) }
        vm.select(
            FeedFilter(
                sources = setOf("src1"),
                types = setOf(ContentType.LIVE),
                frequencies = setOf(UploadFrequency.DAILY),
            ),
        )
        val picked = vm.uiState.first {
            it.selection.sources == setOf("src1") && it.selection.types == setOf(ContentType.LIVE) && it.selection.frequencies == setOf(UploadFrequency.DAILY)
        }
        assertEquals(
            listOf(
                AppliedChoice.Source("src1", excluded = false),
                AppliedChoice.Type(ContentType.LIVE, excluded = false),
                AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = false),
            ),
            picked.applied,
        )

        vm.clearFilters()

        val cleared = vm.uiState.first { it.selection == FeedFilter() }
        assertEquals(emptyList<AppliedChoice>(), cleared.applied)
    }

    @Test fun aSavedPodcastPickSurvivesAFeedWithoutPodcastsAndShowsOnItsChip() = runTest {
        db.subscriptions().upsert(Subscription("src1", "c1", "One", uploadGapMillis = HOUR, family = "VIDEO"))
        db.subscriptions().upsert(Subscription("src2", "c2", "Two", uploadGapMillis = HOUR, family = "COMIC"))
        db.feed().upsertAll(
            listOf(
                FeedItem("src1", "i1", "c1", "One", ContentType.VIDEO, "One item", "u1", publishedAtMillis = recentAt(1), fetchedAtMillis = recentAt(1)),
                FeedItem("src2", "cm1", "c2", "Two", ContentType.COMIC, "One comic", "u2", publishedAtMillis = recentAt(0), fetchedAtMillis = recentAt(0)),
            ),
        )
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val handle = SavedStateHandle(mapOf("types" to arrayListOf("PODCAST")))
        val vm = viewModel(handle)
        val podcasts = MediaChipState.Single(FeedKind.PODCASTS)

        // why: nothing is read from the database yet, so no family is offered
        assertEquals(setOf(ContentType.PODCAST), vm.uiState.value.selection.types)
        assertEquals(podcasts, vm.uiState.value.mediaChip)

        val loaded = vm.uiState.first { it.offeredSources.size == 2 && it.items?.isEmpty() == true }
        assertEquals(setOf(ContentType.PODCAST), loaded.selection.types)
        assertEquals(podcasts, loaded.mediaChip)
        assertEquals(listOf("PODCAST"), handle.get<List<String>>("types"))

        vm.clearFilters()

        assertEquals(MediaChipState.All, vm.uiState.first { it.items?.size == 2 }.mediaChip)
    }

    @Test fun aSavedSelectionRestoresAppliedChoices() = runTest {
        db.subscriptions().upsert(Subscription("src1", "c1", "One", uploadGapMillis = HOUR, family = "VIDEO"))
        db.subscriptions().upsert(Subscription("src2", "c2", "Two", uploadGapMillis = HOUR, family = "VIDEO"))
        db.feed().upsertAll(
            listOf(
                FeedItem("src1", "i1", "c1", "One", ContentType.VIDEO, "One item", "u1", publishedAtMillis = recentAt(2), fetchedAtMillis = recentAt(2)),
                FeedItem("src2", "i2", "c2", "Two", ContentType.VIDEO, "Two item", "u2", publishedAtMillis = recentAt(1), fetchedAtMillis = recentAt(1)),
                // why: a second media family keeps Dynamic on offer, so type picks are applied rather than dormant under a resolved family
                FeedItem("src1", "cm1", "c1", "One", ContentType.COMIC, "One comic", "u3", publishedAtMillis = recentAt(0), fetchedAtMillis = recentAt(0)),
            ),
        )
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val handle = SavedStateHandle(
            mapOf(
                "sources" to arrayListOf("src1"),
                "types" to arrayListOf("LIVE"),
                "frequencies" to arrayListOf("DAILY"),
            ),
        )

        val state = viewModel(handle).uiState.first {
            it.selection.sources == setOf("src1") && it.offeredSources.size == 2 && it.frequencies == listOf(UploadFrequency.DAILY)
        }

        assertEquals(
            listOf(
                AppliedChoice.Source("src1", excluded = false),
                AppliedChoice.Type(ContentType.LIVE, excluded = false),
                AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = false),
            ),
            state.applied,
        )
    }

    @Test fun removeAppliedSourceRemovesJustThatSource() = runTest {
        db.subscriptions().upsert(Subscription("src1", "c1", "One", uploadGapMillis = HOUR, family = "VIDEO"))
        db.subscriptions().upsert(Subscription("src2", "c2", "Two", uploadGapMillis = HOUR, family = "VIDEO"))
        db.feed().upsertAll(
            listOf(
                FeedItem("src1", "i1", "c1", "One", ContentType.VIDEO, "One item", "u1", publishedAtMillis = recentAt(2), fetchedAtMillis = recentAt(2)),
                FeedItem("src2", "i2", "c2", "Two", ContentType.VIDEO, "Two item", "u2", publishedAtMillis = recentAt(1), fetchedAtMillis = recentAt(1)),
                // why: a second media family keeps Dynamic on offer, so type picks are applied rather than dormant under a resolved family
                FeedItem("src1", "cm1", "c1", "One", ContentType.COMIC, "One comic", "u3", publishedAtMillis = recentAt(0), fetchedAtMillis = recentAt(0)),
            ),
        )
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val vm = viewModel()
        vm.uiState.first { it.offeredSources.size == 2 }
        vm.select(FeedFilter(sources = setOf("src1", "src2"), types = setOf(ContentType.VIDEO)))
        vm.uiState.first { it.selection.sources == setOf("src1", "src2") && it.selection.types == setOf(ContentType.VIDEO) }

        vm.removeApplied(AppliedChoice.Source("src1", excluded = false))

        val state = vm.uiState.first { it.selection.sources == setOf("src2") }
        assertEquals(setOf("src2"), state.selection.sources)
        assertEquals(setOf(ContentType.VIDEO), state.selection.types)
        assertEquals(
            listOf(AppliedChoice.Source("src2", excluded = false), AppliedChoice.Type(ContentType.VIDEO, excluded = false)),
            state.applied,
        )
    }

    @Test fun removeAppliedIncludedTypeTurnsThatTagOff() = runTest {
        seed(item("a", "A video", 1), item("b", "A podcast", 2, ContentType.PODCAST))
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val vm = viewModel()
        vm.uiState.first { it.items?.size == 2 }
        vm.select(FeedFilter(types = setOf(ContentType.VIDEO), excludedTypes = setOf(ContentType.PODCAST)))
        vm.uiState.first { it.selection.types == setOf(ContentType.VIDEO) && it.selection.excludedTypes == setOf(ContentType.PODCAST) }

        vm.removeApplied(AppliedChoice.Type(ContentType.VIDEO, excluded = false))

        val state = vm.uiState.first { it.selection.types.isEmpty() }
        assertTrue(state.selection.types.isEmpty())
        assertEquals(setOf(ContentType.PODCAST), state.selection.excludedTypes)
        assertEquals(listOf(AppliedChoice.Type(ContentType.PODCAST, excluded = true)), state.applied)
    }

    @Test fun removeAppliedExcludedTypeClearsTheExclusion() = runTest {
        seed(item("a", "A video", 1), item("b", "A podcast", 2, ContentType.PODCAST))
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val vm = viewModel()
        vm.uiState.first { it.items?.size == 2 }
        vm.select(FeedFilter(types = setOf(ContentType.VIDEO), excludedTypes = setOf(ContentType.PODCAST)))
        vm.uiState.first { it.selection.excludedTypes == setOf(ContentType.PODCAST) }

        vm.removeApplied(AppliedChoice.Type(ContentType.PODCAST, excluded = true))

        val state = vm.uiState.first { it.selection.excludedTypes.isEmpty() }
        assertEquals(setOf(ContentType.VIDEO), state.selection.types)
        assertTrue(state.selection.excludedTypes.isEmpty())
        assertEquals(listOf(AppliedChoice.Type(ContentType.VIDEO, excluded = false)), state.applied)
    }

    @Test fun removeAppliedFrequencyTurnsIncludedAndExcludedTagsOff() = runTest {
        seed(item("a", "A video", 1), item("b", "A podcast", 2, ContentType.PODCAST))
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val vm = viewModel()
        vm.uiState.first { it.items?.size == 2 && it.frequencies == listOf(UploadFrequency.RARELY) }
        vm.select(FeedFilter(frequencies = setOf(UploadFrequency.RARELY)))
        vm.uiState.first { it.selection.frequencies == setOf(UploadFrequency.RARELY) && AppliedChoice.Frequency(UploadFrequency.RARELY, excluded = false) in it.applied }

        vm.removeApplied(AppliedChoice.Frequency(UploadFrequency.RARELY, excluded = false))

        val afterIncluded = vm.uiState.first { it.selection.frequencies.isEmpty() }
        assertTrue(afterIncluded.selection.frequencies.isEmpty())
        assertEquals(emptyList<AppliedChoice>(), afterIncluded.applied)
        vm.select(FeedFilter(excludedFrequencies = setOf(UploadFrequency.RARELY)))
        vm.uiState.first { it.selection.excludedFrequencies == setOf(UploadFrequency.RARELY) && AppliedChoice.Frequency(UploadFrequency.RARELY, excluded = true) in it.applied }

        vm.removeApplied(AppliedChoice.Frequency(UploadFrequency.RARELY, excluded = true))

        val afterExcluded = vm.uiState.first { it.selection.excludedFrequencies.isEmpty() }
        assertTrue(afterExcluded.selection.excludedFrequencies.isEmpty())
        assertEquals(emptyList<AppliedChoice>(), afterExcluded.applied)
    }

    @Test fun removeAppliedHideWatchedShowsFinishedItemsInThisViewAlone() = runTest {
        seed(item("a", "A video", 1))
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        graph.prefs.set(HideWatchedPref, true)
        val vm = viewModel()
        vm.uiState.first { it.hideWatched && AppliedChoice.HideWatched in it.applied }
        assertTrue(graph.prefs.pref(HideWatchedPref).first())

        vm.removeApplied(AppliedChoice.HideWatched)

        val state = vm.uiState.first { !it.hideWatched }
        assertEquals(emptyList<AppliedChoice>(), state.applied)
        assertEquals(false, state.listFilter.hideFinished)
        assertTrue(graph.prefs.pref(HideWatchedPref).first())
    }

    @Test fun hideFinishedPickedHereSurvivesRecreationAndLeavesThePrefToOtherViews() = runTest {
        seed(item("a", "Finished", 1), item("b", "Fresh", 2))
        db.history().upsert(HistoryEntry("rss", "a", ContentType.VIDEO, "Finished", "ua", lastWatchedAtMillis = now, finished = true))
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.uiState.first { it.items?.size == 2 }

        vm.hideWatched(true)

        assertEquals(listOf("Fresh"), vm.uiState.first { it.items?.size == 1 }.items.orEmpty().map { it.title })
        assertFalse(graph.prefs.pref(HideWatchedPref).first())
        val restored = viewModel(handle.restored()).uiState.first { it.items != null }
        assertTrue(restored.hideWatched)
        assertEquals(listOf("Fresh"), restored.items.orEmpty().map { it.title })
        assertFalse(viewModel().uiState.first { it.items != null }.hideWatched)
    }

    @Test fun aViewsChannelReadsItsOwnPagesUntilItsChipIsRemoved() = runTest {
        db.subscriptions().upsert(Subscription("rss", "quiet", "Quiet"))
        db.subscriptions().upsert(Subscription("rss", "loud", "Loud"))
        // why: the quiet channel's entry is older than a whole page of the loud one's, so only the query can find it
        db.feed().upsertAll(List(FEED_PAGE + 5) { n -> item("l$n", "Loud $n", 1_000L + n, creator = "loud") } + item("q", "Quiet upload", 1, creator = "quiet") + item("q2", "Quiet again", DAY - 1, creator = "quiet"))
        val vm = viewModel()
        vm.uiState.first { it.items?.size == FEED_PAGE }

        vm.openChannelView(graph.get(), "rss/quiet")

        val picked = vm.uiState.first { it.items?.size == 2 }
        assertEquals(listOf("Quiet again", "Quiet upload"), picked.items.orEmpty().map { it.title })
        assertTrue(picked.narrowed)

        vm.removeApplied(AppliedChoice.Channel("rss/quiet"))

        assertNull(vm.uiState.first { it.items?.size == FEED_PAGE }.channel)
    }

    @Test fun aTypeFeedRestsOnlyTheMediaPicksOfTheAppliedList() = runTest {
        db.subscriptions().upsert(Subscription("vid1", "v1", "Vids one", uploadGapMillis = HOUR, family = "VIDEO"))
        db.subscriptions().upsert(Subscription("vid2", "v2", "Vids two", uploadGapMillis = HOUR, family = "VIDEO"))
        db.subscriptions().upsert(Subscription("comic1", "c1", "Comics one", uploadGapMillis = 2 * DAY, family = "COMIC"))
        db.subscriptions().upsert(Subscription("comic2", "c2", "Comics two", uploadGapMillis = 2 * DAY, family = "COMIC"))
        db.feed().upsertAll(
            listOf(
                FeedItem("vid1", "v1i", "v1", "Vids one", ContentType.VIDEO, "Video one", "uv1", publishedAtMillis = recentAt(4), fetchedAtMillis = recentAt(4)),
                FeedItem("vid2", "v2i", "v2", "Vids two", ContentType.VIDEO, "Video two", "uv2", publishedAtMillis = recentAt(3), fetchedAtMillis = recentAt(3)),
                FeedItem("comic1", "c1i", "c1", "Comics one", ContentType.COMIC, "Comic one", "uc1", publishedAtMillis = recentAt(2), fetchedAtMillis = recentAt(2)),
                FeedItem("comic2", "c2i", "c2", "Comics two", ContentType.COMIC, "Comic two", "uc2", publishedAtMillis = recentAt(1), fetchedAtMillis = recentAt(1)),
            ),
        )
        graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
        val vm = viewModel()
        vm.uiState.first { it.kind == FeedKind.DYNAMIC && it.offeredSources.size == 4 && it.frequencies == listOf(UploadFrequency.DAILY, UploadFrequency.WEEKLY) }
        vm.select(
            FeedFilter(
                sources = setOf("vid1"),
                types = setOf(ContentType.PODCAST),
                frequencies = setOf(UploadFrequency.DAILY),
                excludedTypes = setOf(ContentType.MUSIC),
            ),
        )
        val expected = listOf(
            AppliedChoice.Source("vid1", excluded = false),
            AppliedChoice.Type(ContentType.PODCAST, excluded = false),
            AppliedChoice.Type(ContentType.MUSIC, excluded = true),
            AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = false),
        )
        val before = vm.uiState.first { it.selection.sources == setOf("vid1") && it.selection.types == setOf(ContentType.PODCAST) }
        assertEquals(expected, before.applied)
        assertEquals(4, before.applied.size)

        vm.setKind(FeedKind.COMICS)

        val comics = vm.uiState.first { it.kind == FeedKind.COMICS && it.effective == FeedKind.COMICS && it.offeredSources.toSet() == setOf("comic1", "comic2") }
        assertEquals(listOf(AppliedChoice.Source("vid1", excluded = false), AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = false)), comics.applied)

        vm.setKind(FeedKind.DYNAMIC)

        val back = vm.uiState.first { it.kind == FeedKind.DYNAMIC && it.offeredSources.size == 4 }
        assertEquals(expected, back.applied)
        assertEquals(4, back.applied.size)
    }

    @Test fun clearAppliedEmptiesTheAppliedListAndKeepsQueryAndPresentation() = runTest {
        // why: this Main runs the ViewModel on the test's thread alone, as the app does on its main thread; the unconfined one runs it on whatever thread
        // a query ends on, where the choices that arrive could write the old picks back over the ones clearApplied had just lifted
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            db.subscriptions().upsert(Subscription("comicA", "ca0", "Comic A 0", uploadGapMillis = 2 * DAY, family = "COMIC"))
            db.subscriptions().upsert(Subscription("comicA", "ca1", "Comic A 1", uploadGapMillis = 2 * DAY, family = "COMIC"))
            db.subscriptions().upsert(Subscription("comicB", "cb0", "Comic B 0", uploadGapMillis = 2 * DAY, family = "COMIC"))
            db.subscriptions().upsert(Subscription("comicB", "cb1", "Comic B 1", uploadGapMillis = 2 * DAY, family = "COMIC"))
            db.subscriptions().upsert(Subscription("vid", "v1", "Video", uploadGapMillis = HOUR, family = "VIDEO"))
            db.feed().upsertAll(
                listOf(
                    FeedItem("comicA", "ca0item", "ca0", "Comic A 0", ContentType.COMIC, "Comic A zero", "ua0", publishedAtMillis = recentAt(5), fetchedAtMillis = recentAt(5)),
                    FeedItem("comicA", "ca1item", "ca1", "Comic A 1", ContentType.COMIC, "Comic A one", "ua1", publishedAtMillis = recentAt(4), fetchedAtMillis = recentAt(4)),
                    FeedItem("comicB", "cb0item", "cb0", "Comic B 0", ContentType.COMIC, "Comic B zero", "ub0", publishedAtMillis = recentAt(3), fetchedAtMillis = recentAt(3)),
                    FeedItem("comicB", "cb1item", "cb1", "Comic B 1", ContentType.COMIC, "Comic B one", "ub1", publishedAtMillis = recentAt(2), fetchedAtMillis = recentAt(2)),
                    FeedItem("vid", "v1item", "v1", "Video", ContentType.VIDEO, "Video upload", "uv1", publishedAtMillis = recentAt(6), fetchedAtMillis = recentAt(6)),
                ),
            )
            graph.prefs.set(FeedKindPref, FeedKind.DYNAMIC)
            graph.prefs.set(VideoCategoriesPref, true)
            db.itemCategories().putAll(listOf(ItemCategory("comicA", "ca0item", "Story")))
            val groupId = graph.groups.create("Faves", members = listOf(SubKey("comicA", "ca0")))
            val vm = viewModel()
            vm.uiState.first {
                it.kind == FeedKind.DYNAMIC && it.offeredSources.toSet() == setOf("comicA", "comicB", "vid") &&
                    it.frequencies == listOf(UploadFrequency.DAILY, UploadFrequency.WEEKLY) &&
                    it.choices?.groups?.any { g -> g.id == groupId } == true && it.choices.categories.contains("Story")
            }
            val picked = FeedFilter(
                groupId = groupId,
                types = setOf(ContentType.COMIC),
                sources = setOf("vid"),
                categories = setOf("Story"),
                frequencies = setOf(UploadFrequency.DAILY, UploadFrequency.WEEKLY),
                excludedTypes = setOf(ContentType.MUSIC),
            )
            vm.select(picked)
            vm.uiState.first { it.selection == picked && AppliedChoice.Source("vid", excluded = false) in it.applied }
            vm.hideWatched(true)
            vm.uiState.first { it.hideWatched && AppliedChoice.HideWatched in it.applied && it.selection == picked }

            vm.setKind(FeedKind.AUTOMATIC)

            vm.uiState.first {
                it.kind == FeedKind.AUTOMATIC && it.resolved == FeedKind.COMICS && it.effective == FeedKind.COMICS &&
                    it.offeredSources.toSet() == setOf("comicA", "comicB", "vid") && it.frequencies == listOf(UploadFrequency.DAILY, UploadFrequency.WEEKLY) && it.selection == picked
            }
            vm.search("comic")
            vm.openChannelView(graph.get(), "comicA/ca0", picked)
            val expectedApplied = setOf(
                AppliedChoice.Group(groupId, excluded = false),
                AppliedChoice.Source("vid", excluded = false),
                AppliedChoice.Category("Story", excluded = false),
                AppliedChoice.Type(ContentType.COMIC, excluded = false),
                AppliedChoice.Type(ContentType.MUSIC, excluded = true),
                AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = false),
                AppliedChoice.Frequency(UploadFrequency.WEEKLY, excluded = false),
                AppliedChoice.Channel("comicA/ca0"),
                AppliedChoice.HideWatched,
            )
            val ready = vm.uiState.first {
                it.channel == "comicA/ca0" && it.kind == FeedKind.AUTOMATIC && it.effective == FeedKind.COMICS &&
                    it.selection == picked && it.applied.toSet() == expectedApplied
            }
            assertEquals(expectedApplied, ready.applied.toSet())

            vm.clearApplied()

            val cleared = vm.uiState.first { it.selection == FeedFilter() && it.applied.isEmpty() && !it.hideWatched && it.channel == null }
            assertEquals(FeedFilter(), cleared.selection)
            assertEquals(emptyList<AppliedChoice>(), cleared.applied)
            assertFalse(cleared.hideWatched)
            assertFalse(graph.prefs.pref(HideWatchedPref).first())
            assertEquals("comic", vm.query)
            assertNull(cleared.channel)
            assertEquals(FeedKind.AUTOMATIC, cleared.kind)
            assertEquals(FeedKind.COMICS, cleared.effective)
        } finally {
            // why: this Main runs only while the test does, so the ViewModel's work has to end here and not in reset
            made.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() }
        }
    }
}
