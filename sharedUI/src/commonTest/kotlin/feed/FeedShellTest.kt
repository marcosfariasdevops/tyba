package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FollowState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxDiscovery
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InboxEvent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ItemCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideExploreFeedsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideMembersOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideUpNextPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FEED_PAGE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedHighlights
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedPager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RecentWindow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RecentWindowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.recentCutoff
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.VideoCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetCapabilities
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetSelection
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetValue
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.TestCore
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.publish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** Feed shell state for issue #1463: the Recent/Inbox mode, Recent cutoff, quick media chips, staged filter editor, applied choices and Inbox reads. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedShellTest : UiTest() {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val made = mutableListOf<FeedViewModel>()

    private val threads = TestThreads()

    @AfterTest fun reset() {
        threads.close()
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val db = testDatabase()
    private val graph: TestGraph = testGraph(db)
    private val refreshed = mutableListOf<RefreshMode>()
    private val titled = mutableListOf<Int>()

    private val noOffer = object : ArchiveOffer {
        override fun shown(): Flow<Boolean> = flowOf(false)

        override suspend fun accept() = Unit

        override suspend fun decline() = Unit
    }

    private var now = LocalDate(2026, 12, 14).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() + 12.hours.inWholeMilliseconds

    private val mediaCaps = FacetCapabilities(include = true, exclude = true)

    // why: HideWatched is the draft's exclusion of the watched status; the editor stages it like every other facet
    private val watched = FacetValue(FacetKind.STATUS, "watched")

    private val statusCaps = FacetCapabilities(include = true, exclude = true)

    private fun item(id: String, title: String, at: Long, type: ContentType = ContentType.VIDEO, creator: String = "c1") = FeedItem(
        "rss", id, creator, "Channel $creator", type, title, "u$id", publishedAtMillis = now - DAY + at, fetchedAtMillis = now,
    )

    private fun created(
        handle: SavedStateHandle = SavedStateHandle(),
        highlights: FeedHighlights = graph.get<FeedHighlights>(),
    ): FeedViewModel {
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

    private fun TestScope.viewModel(
        handle: SavedStateHandle = SavedStateHandle(),
        highlights: FeedHighlights = graph.get<FeedHighlights>(),
    ): FeedViewModel = created(handle, highlights).also { vm ->
        backgroundScope.launch { vm.uiState.collect {} }
    }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private suspend fun follow(source: String, creatorId: String, name: String = creatorId, family: String? = null, gap: Long? = null) {
        db.subscriptions().upsert(Subscription(source, creatorId, name, uploadGapMillis = gap, family = family))
    }

    private suspend fun seedFeed(vararg items: FeedItem) {
        follow("rss", "c1", "Alpha", family = "VIDEO", gap = HOUR)
        db.feed().upsertAll(items.toList())
    }

    private suspend fun seedTwoFamilies() {
        follow("rss", "c1", "Alpha", family = "VIDEO")
        follow("rss", "c2", "Beta", family = "COMIC")
        db.feed().upsertAll(
            listOf(
                item("v", "A video", 3, ContentType.VIDEO, "c1"),
                item("c", "A comic", 2, ContentType.COMIC, "c2"),
            ),
        )
    }

    @Test fun sourcePicksRoundTripThroughTheSharedFacetSelection() {
        val filter = FeedFilter(sources = setOf("src1", "src2"), types = setOf(ContentType.VIDEO), excludedTypes = setOf(ContentType.PODCAST))
        val facets = filter.toFacetSelection()

        assertEquals(setOf(FacetValue(FacetKind.SOURCE, "src1"), FacetValue(FacetKind.SOURCE, "src2")), facets.included[FacetKind.SOURCE])
        assertEquals(filter, FeedFilter().withFacets(facets))
    }

    @Test fun recentIsTheDefaultModeAndListFilterCarriesTheDefaultWindowCutoff() = runTest {
        seedFeed(item("a", "Recent", 1))
        val vm = viewModel()

        val state = vm.uiState.first { it.listFilter.recentSinceMillis != null }

        assertEquals(FeedMode.RECENT, state.mode)
        assertEquals(recentCutoff(now, RecentWindow.DAYS_14), state.listFilter.recentSinceMillis)
        assertEquals(now, state.listFilter.recentNowMillis)
    }

    @Test fun theModeIsSavedUnderModeAndRestored() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.uiState.first { it.mode == FeedMode.RECENT }

        vm.selectMode(FeedMode.INBOX)

        assertEquals(FeedMode.INBOX, vm.uiState.first { it.mode == FeedMode.INBOX }.mode)
        assertEquals("INBOX", handle.get<String>("mode"))
        assertEquals(FeedMode.INBOX, viewModel(handle.restored()).uiState.first { it.mode == FeedMode.INBOX }.mode)
    }

    @Test fun changingRecentWindowPrefChangesTheCutoff() = runTest {
        seedFeed(item("a", "Recent", 1))
        val vm = viewModel()
        vm.uiState.first { it.listFilter.recentSinceMillis == recentCutoff(now, RecentWindow.DAYS_14) }

        graph.prefs.set(RecentWindowPref, RecentWindow.DAYS_30)

        val state = vm.uiState.first { it.listFilter.recentSinceMillis == recentCutoff(now, RecentWindow.DAYS_30) }
        assertEquals(recentCutoff(now, RecentWindow.DAYS_30), state.listFilter.recentSinceMillis)
        assertEquals(now, state.listFilter.recentNowMillis)
    }

    @Test fun onResumeRecomputesTheCutoffAfterTheDateChanges() = runTest {
        seedFeed(item("a", "Recent", 1))
        val vm = viewModel()
        val before = vm.uiState.first { it.listFilter.recentSinceMillis != null }.listFilter
        assertEquals(recentCutoff(now, RecentWindow.DAYS_14), before.recentSinceMillis)

        now += 2 * DAY
        vm.onResume()

        val state = vm.uiState.first { it.listFilter.recentSinceMillis == recentCutoff(now, RecentWindow.DAYS_14) }
        assertEquals(now, state.listFilter.recentNowMillis)
        assertEquals(recentCutoff(now, RecentWindow.DAYS_14), state.listFilter.recentSinceMillis)
    }

    private suspend fun FeedViewModel.loadSecondPage(size: Int) {
        uiState.first { it.items?.size == FEED_PAGE && it.more }
        list.loadMore()
        uiState.first { it.items?.size == size }
    }

    @Test fun resumingOnTheSameDayKeepsTheLoadedPagesAndTheCutoff() = runTest {
        val size = FEED_PAGE + 20
        seedFeed(*Array(size) { item("i$it", "Video $it", it * 1_000L) })
        val vm = viewModel()
        vm.loadSecondPage(size)
        val before = vm.uiState.value

        now += 1_000
        vm.onResume()
        vm.pause()
        vm.onResume()

        assertEquals(2 * FEED_PAGE, (vm.list as FeedPager).limit)
        db.feed().upsertAll(listOf(item("new", "New video", DAY - 1)))
        val after = vm.uiState.first { state -> state.items.orEmpty().any { it.itemId == "new" } }
        assertEquals(size + 1, after.items?.size)
        assertEquals(before.listFilter, after.listFilter)
    }

    @Test fun recentKeepsItsPagesAndFilterAndRestsWhileTheInboxShows() = runTest {
        val size = FEED_PAGE + 20
        seedFeed(*Array(size) { item("i$it", "Video $it", it * 1_000L) })
        val vm = viewModel()
        vm.search("video")
        vm.loadSecondPage(size)
        val before = vm.uiState.value

        vm.selectMode(FeedMode.INBOX)
        vm.search("nothing like it")
        // why: the day changing calls onResume while the Inbox shows, which must not start Recent's query again
        vm.onResume()
        db.feed().upsertAll(listOf(item("new", "New video", DAY - 1)))
        // why: a query that still ran would answer on the real clock, which virtual time skips
        threads.run { delay(500) }

        val inbox = vm.uiState.first { it.mode == FeedMode.INBOX }
        assertEquals(before.items, inbox.items)
        assertEquals(before.listFilter, inbox.listFilter)

        vm.selectMode(FeedMode.RECENT)

        val back = vm.uiState.first { state -> state.items.orEmpty().any { it.itemId == "new" } }
        assertEquals(size + 1, back.items?.size)
        assertEquals("video", vm.query)
    }

    @Test fun pickingAMediaChipOnASavedTypeFeedRefiltersTheList() = runTest {
        repeat(4) { n -> follow("rss", "v$n", "Video $n", family = "VIDEO") }
        follow("rss", "c", "Comic", family = "COMIC")
        db.feed().upsertAll(List(4) { n -> item("v$n", "Video $n", 10L + n, ContentType.VIDEO, "v$n") } + item("c", "A comic", 1, ContentType.COMIC, "c"))
        graph.prefs.set(FeedKindPref, FeedKind.VIDEOS)
        val vm = viewModel()
        // why: the videos lead here, so Automatic resolves to the same kind the saved type feed shows
        vm.uiState.first { it.items?.size == 4 && it.resolved == FeedKind.VIDEOS }

        vm.pickMedia(null)

        assertEquals(5, vm.uiState.first { it.items?.size == 5 }.items?.size)

        vm.pickMedia(FeedKind.COMICS)

        assertEquals(listOf("c"), vm.uiState.first { it.items?.size == 1 }.items?.map { it.itemId })
    }

    @Test fun applyingADraftDropsAGroupDeletedWhileTheEditorWasOpen() = runTest {
        seedFeed(item("a", "A video", 1))
        val group = graph.groups.create("Soon gone", members = listOf(SubKey("rss", "c1")))
        val vm = viewModel()
        vm.uiState.first { state -> state.choices?.groups?.any { it.id == group } == true }
        vm.openEditor()
        vm.editDraft { it.include(FacetValue(FacetKind.GROUP, group.toString()), mediaCaps) }

        graph.groups.delete(group)
        vm.uiState.first { state -> state.choices?.groups?.none { it.id == group } == true }
        vm.applyDraft()

        val applied = vm.uiState.first { it.draft == null }
        assertNull(applied.selection.groupId)
        assertNull(applied.listFilter.groupId)
    }

    @Test fun anEditSavesANewDraftAndLeavesTheOneSavedBefore() = runTest {
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.openEditor()
        val saved = assertNotNull(handle.get<List<String>>("draft"))
        val copy = saved.toList()

        vm.editDraft { it.include(FacetValue(FacetKind.SOURCE, "rss"), mediaCaps) }

        assertEquals(copy, saved)
        assertNotEquals(copy, handle.get<List<String>>("draft"))
    }

    @Test fun selectModeKeepsTheSharedFacetsAndSeparateQueries() = runTest {
        seedFeed(item("a", "Alpha video", 2), item("b", "Beta video", 1))
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        val picks = FeedFilter(types = setOf(ContentType.VIDEO), sources = setOf("rss"), excludedTypes = setOf(ContentType.PODCAST))
        vm.select(picks)
        vm.uiState.first { it.selection == picks }
        vm.search("alpha")
        assertEquals("alpha", vm.query)
        assertEquals("alpha", handle.get<String>("query.recent"))

        vm.selectMode(FeedMode.INBOX)

        val inbox = vm.uiState.first { it.mode == FeedMode.INBOX }
        assertEquals(picks, inbox.selection)
        assertEquals("", vm.query)
        vm.search("beta")
        assertEquals("beta", vm.query)
        assertEquals("beta", handle.get<String>("query.inbox"))

        vm.selectMode(FeedMode.RECENT)

        val recent = vm.uiState.first { it.mode == FeedMode.RECENT }
        assertEquals(picks, recent.selection)
        assertEquals("alpha", vm.query)
        val back = viewModel(handle.restored())
        assertEquals(FeedMode.RECENT, back.uiState.first { it.mode == FeedMode.RECENT }.mode)
        assertEquals("alpha", back.query)
        back.selectMode(FeedMode.INBOX)
        back.uiState.first { it.mode == FeedMode.INBOX }
        assertEquals("beta", back.query)
    }

    @Test fun mediaChoicesAreAllAndTheFamiliesFollowed() = runTest {
        seedTwoFamilies()
        val vm = viewModel()

        val state = vm.uiState.first { it.mediaChoices.size == 3 }

        assertEquals(listOf(null, FeedKind.VIDEOS, FeedKind.COMICS), state.mediaChoices.map { it.family })
        assertEquals(MediaChipState.All, state.mediaChip)
    }

    @Test fun pickMediaReplacesTheMediaFacetImmediatelyAndIsNotRepeatedAsAnAppliedChoice() = runTest {
        seedTwoFamilies()
        val vm = viewModel()
        vm.uiState.first { it.mediaChoices.any { choice -> choice.family == FeedKind.COMICS } }

        vm.pickMedia(FeedKind.VIDEOS)

        val videos = vm.uiState.first { it.mediaChip == MediaChipState.Single(FeedKind.VIDEOS) }
        assertEquals(setOf(ContentType.VIDEO, ContentType.LIVE), videos.selection.types)
        assertTrue(videos.selection.excludedTypes.isEmpty())
        assertEquals(setOf(ContentType.VIDEO, ContentType.LIVE), videos.listFilter.types)
        assertNull(videos.draft)
        assertTrue(videos.applied.none { it is AppliedChoice.Type })

        vm.pickMedia(FeedKind.COMICS)

        val comics = vm.uiState.first { it.mediaChip == MediaChipState.Single(FeedKind.COMICS) }
        assertEquals(setOf(ContentType.COMIC), comics.selection.types)
        assertTrue(comics.applied.none { it is AppliedChoice.Type })

        vm.pickMedia(null)

        val all = vm.uiState.first { it.mediaChip == MediaChipState.All }
        assertTrue(all.selection.types.isEmpty())
        assertTrue(all.applied.isEmpty())
    }

    private suspend fun seedSeries() {
        follow("rss", "c1", "Alpha", family = "VIDEO")
        db.subscriptions().upsert(Subscription("rss", "show", "Show", family = "VIDEO", kind = SubscriptionKind.SERIES))
        follow("rss", "pod", "Pod", family = "PODCAST")
        graph.publish(
            listOf(
                item("v", "A video", 3, ContentType.VIDEO, "c1"),
                item("e", "An episode", 2, ContentType.VIDEO, "show"),
                item("p", "A podcast", 1, ContentType.PODCAST, "pod"),
            ),
        )
    }

    @Test fun theSeriesChipShowsOnlyTheSeriesInBothTabsAndIsRestored() = runTest {
        seedSeries()
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        val state = vm.uiState.first { it.mediaChoices.size == 4 && it.items?.size == 3 }
        assertEquals(listOf(null, FeedKind.VIDEOS, FeedKind.SERIES, FeedKind.PODCASTS), state.mediaChoices.map { it.family })
        assertEquals(FeedKind.DYNAMIC, state.presented)

        vm.pickMedia(FeedKind.SERIES)

        val series = vm.uiState.first { it.mediaChip == MediaChipState.Single(FeedKind.SERIES) && it.items?.size == 1 }
        assertEquals(listOf("e"), series.items?.map { it.itemId })
        assertEquals(FeedKind.SERIES, series.presented)
        assertTrue(series.selection.series)
        assertTrue(series.applied.isEmpty())
        vm.selectMode(FeedMode.INBOX)
        assertEquals(listOf(setOf(FeedKind.SERIES)), vm.inboxGroups.first { it.size == 1 }.map { it.families })
        assertEquals(3, vm.inboxBadge.first())
        assertEquals(MediaChipState.Single(FeedKind.SERIES), viewModel(handle.restored()).uiState.value.mediaChip)
    }

    @Test fun theInboxOffersOnlyTheFamiliesItListsAndRecentKeepsTheOnesItHolds() = runTest {
        seedSeries()
        graph.subscriptions.setShowInInbox(assertNotNull(db.subscriptions().get("rss", "pod")), false)
        val vm = viewModel()
        fun families(state: FeedUiState) = state.mediaChoices.map { it.family }
        vm.uiState.first { families(it) == listOf(null, FeedKind.VIDEOS, FeedKind.SERIES, FeedKind.PODCASTS) }

        vm.selectMode(FeedMode.INBOX)

        assertEquals(listOf(null, FeedKind.VIDEOS, FeedKind.SERIES), families(vm.uiState.first { it.mode == FeedMode.INBOX }))

        // why: the Inbox still holds what the feed let go, so Recent keeps the way to it
        db.feed().deleteFetchedBefore(now + DAY)
        vm.selectMode(FeedMode.RECENT)
        assertEquals(listOf(null, FeedKind.VIDEOS, FeedKind.SERIES), families(vm.uiState.first { it.mode == FeedMode.RECENT && it.mediaChoices.size == 3 }))
    }

    @Test fun theVideosChipLeavesTheSeriesOut() = runTest {
        seedSeries()
        val vm = viewModel()
        vm.uiState.first { it.items?.size == 3 }

        vm.pickMedia(FeedKind.VIDEOS)

        assertEquals(listOf("v"), vm.uiState.first { it.mediaChip == MediaChipState.Single(FeedKind.VIDEOS) && it.items?.size == 1 }.items?.map { it.itemId })
    }

    @Test fun anExcludedSeriesIsAnAppliedChoiceThatCanBeRemoved() = runTest {
        seedSeries()
        val vm = viewModel()
        vm.select(FeedFilter(excludedSeries = true))
        val state = vm.uiState.first { it.items?.size == 2 && it.mediaChip == MediaChipState.Custom }
        assertEquals(listOf<AppliedChoice>(AppliedChoice.Series(excluded = true)), state.applied)

        vm.removeApplied(AppliedChoice.Series(excluded = true))

        assertEquals(MediaChipState.All, vm.uiState.first { it.items?.size == 3 && it.applied.isEmpty() }.mediaChip)
    }

    @Test fun aSeriesFeedPickedInSettingsNarrowsBothTabsAndKeepsTheSavedPicks() = runTest {
        seedSeries()
        graph.prefs.set(FeedKindPref, FeedKind.SERIES)
        val vm = viewModel(SavedStateHandle(mapOf("types" to arrayListOf("PODCAST"))))

        val state = vm.uiState.first { it.kind == FeedKind.SERIES && it.items?.size == 1 }

        assertEquals(listOf("e"), state.items?.map { it.itemId })
        assertEquals(setOf(ContentType.PODCAST), state.selection.types)
        assertFalse(state.narrowed)
        assertEquals(1, vm.inboxGroups.first { it.size == 1 }.size)
    }

    @Test fun aMultiFamilyEditorSelectionReportsCustomAndAppearsInAppliedChoices() = runTest {
        seedTwoFamilies()
        val vm = viewModel()
        vm.uiState.first { it.mediaChoices.size == 3 }

        vm.openEditor()
        vm.editDraft {
            it.include(FacetValue(FacetKind.MEDIA, ContentType.VIDEO.name), mediaCaps)
                .include(FacetValue(FacetKind.MEDIA, ContentType.COMIC.name), mediaCaps)
        }
        vm.applyDraft()

        val custom = vm.uiState.first { it.mediaChip == MediaChipState.Custom && it.draft == null }
        assertEquals(MediaChipState.Custom, custom.mediaChip)
        assertEquals(setOf(ContentType.VIDEO, ContentType.COMIC), custom.selection.types)
        assertEquals(setOf(ContentType.VIDEO, ContentType.COMIC), custom.applied.filterIsInstance<AppliedChoice.Type>().map { it.type }.toSet())
        assertEquals(custom.applied.size, custom.applied.toSet().size)
    }

    @Test fun theAutomaticPreferenceDoesNotExcludeAFamilyInTheAllView() = runTest {
        repeat(9) { n ->
            follow("rss", "comic$n", "Comic $n", family = "COMIC")
            db.feed().upsertAll(listOf(item("c$n", "Comic $n", 100L + n, ContentType.COMIC, "comic$n")))
        }
        follow("rss", "video", "Video", family = "VIDEO")
        db.feed().upsertAll(listOf(item("v", "Video", 200, ContentType.VIDEO, "video")))
        graph.prefs.set(FeedKindPref, FeedKind.AUTOMATIC)
        val vm = viewModel()

        val state = vm.uiState.first { it.items?.size == 10 }

        assertEquals(MediaChipState.All, state.mediaChip)
        assertTrue(state.listFilter.types.isEmpty())
        assertEquals(setOf(ContentType.COMIC, ContentType.VIDEO), state.items.orEmpty().map { it.type }.toSet())
    }

    @Test fun editingTheDraftDoesNotChangeTheListFilterUntilApply() = runTest {
        seedFeed(item("a", "A video", 1))
        val vm = viewModel()
        val before = vm.uiState.first { it.listFilter.recentSinceMillis != null }.listFilter

        vm.openEditor()
        vm.editDraft { it.include(FacetValue(FacetKind.SOURCE, "rss"), mediaCaps) }

        val edited = vm.uiState.first { it.draft?.included?.get(FacetKind.SOURCE) == setOf(FacetValue(FacetKind.SOURCE, "rss")) }
        assertNotNull(edited.draft)
        assertEquals(before, edited.listFilter)
        assertEquals(FeedFilter(), edited.selection)

        vm.applyDraft()

        val applied = vm.uiState.first { it.draft == null && it.selection.sources == setOf("rss") }
        assertEquals(before.copy(sources = setOf("rss")), applied.listFilter)
    }

    /** On a wide window the editor is a pane beside the chips. */
    @Test fun aChipUsedWhileTheEditorIsOpenOutlivesItsApply() = runTest {
        seedTwoFamilies()
        val vm = viewModel()
        vm.uiState.first { it.mediaChoices.size == 3 }
        vm.select(FeedFilter(sources = setOf("rss")))
        vm.openEditor()
        vm.pickMedia(FeedKind.COMICS)
        vm.uiState.first { it.draft?.included?.get(FacetKind.MEDIA) == setOf(FacetValue(FacetKind.MEDIA, ContentType.COMIC.name)) }
        vm.removeApplied(AppliedChoice.Source("rss", excluded = false))
        vm.applyDraft()
        assertEquals(FeedFilter(types = setOf(ContentType.COMIC)), vm.uiState.first { it.draft == null && it.selection.types.isNotEmpty() && it.selection.sources.isEmpty() }.selection)

        vm.openEditor()
        vm.clearFilters()
        vm.applyDraft()
        assertEquals(FeedFilter(), vm.uiState.first { it.draft == null && it.selection.types.isEmpty() }.selection)
    }

    @Test fun showingFinishedItemsWhileTheEditorIsOpenOutlivesItsApply() = runTest {
        seedFeed(item("a", "A video", 1))
        val vm = viewModel()
        vm.hideWatched(true)
        vm.uiState.first { it.hideWatched }
        vm.openEditor()
        vm.hideWatched(false)
        assertFalse(watched in vm.uiState.first { it.draft != null && !it.hideWatched }.draft?.excluded?.get(FacetKind.STATUS).orEmpty())
        vm.applyDraft()
        assertFalse(vm.uiState.first { it.draft == null && !it.hideWatched }.hideWatched)
    }

    @Test fun cancelDraftDiscardsEditsAndKeepsTheCommittedSelection() = runTest {
        seedFeed(item("a", "A video", 1))
        val vm = viewModel()
        val committed = FeedFilter(sources = setOf("rss"))
        vm.select(committed)
        val before = vm.uiState.first { it.selection == committed && it.listFilter.recentSinceMillis != null }

        vm.openEditor()
        vm.editDraft { it.include(FacetValue(FacetKind.SOURCE_CATEGORY, "Story"), mediaCaps) }
        vm.uiState.first { it.draft?.included?.get(FacetKind.SOURCE_CATEGORY) == setOf(FacetValue(FacetKind.SOURCE_CATEGORY, "Story")) }
        vm.cancelDraft()

        val after = vm.uiState.first { it.draft == null }
        assertEquals(before.selection, after.selection)
        assertEquals(before.listFilter, after.listFilter)
    }

    @Test fun resetDraftClearsOnlyTheDraftAndKeepsTheEditorOpen() = runTest {
        seedFeed(item("a", "A video", 1))
        graph.prefs.set(HideWatchedPref, true)
        val vm = viewModel()
        val committed = FeedFilter(sources = setOf("rss"))
        vm.select(committed)
        val before = vm.uiState.first { it.selection == committed && it.hideWatched && it.listFilter.recentSinceMillis != null }

        vm.openEditor()
        val opened = assertNotNull(vm.uiState.first { it.draft != null }.draft)
        assertEquals(setOf(FacetValue(FacetKind.SOURCE, "rss")), opened.included[FacetKind.SOURCE])
        assertEquals(setOf(watched), opened.excluded[FacetKind.STATUS])
        vm.editDraft { it.include(FacetValue(FacetKind.SOURCE_CATEGORY, "Story"), mediaCaps) }
        vm.uiState.first { it.draft?.included?.get(FacetKind.SOURCE_CATEGORY) == setOf(FacetValue(FacetKind.SOURCE_CATEGORY, "Story")) }

        vm.resetDraft()

        // why: every view starts from what Settings says of Hide finished, so Reset goes back to it
        val reset = vm.uiState.first { it.draft == FacetSelection().withHideWatched(true) }
        assertEquals(committed, reset.selection)
        assertEquals(before.listFilter, reset.listFilter)
        assertTrue(graph.prefs.pref(HideWatchedPref).first())
    }

    @Test fun resetDraftDropsTheViewsOwnHideFinishedForWhatSettingsSays() = runTest {
        seedFeed(item("a", "A video", 1))
        val vm = viewModel()
        vm.uiState.first { it.items != null && !it.hideWatched }

        vm.hideWatched(true)
        vm.openEditor()
        vm.uiState.first { it.draft == FacetSelection().withHideWatched(true) }
        vm.resetDraft()
        vm.uiState.first { it.draft == FacetSelection() }
        vm.applyDraft()
        vm.uiState.first { it.draft == null && !it.hideWatched }
    }

    @Test fun applyingTheDraftHidesFinishedInThisViewAndWritesNoPref() = runTest {
        seedFeed(item("a", "A video", 1))
        val vm = viewModel()
        val before = vm.uiState.first { it.items != null && !it.hideWatched }.listFilter

        vm.openEditor()
        vm.editDraft { it.exclude(watched, statusCaps) }

        val draft = vm.uiState.first { watched in it.draft?.excluded?.get(FacetKind.STATUS).orEmpty() }
        assertFalse(draft.hideWatched)
        assertFalse(graph.prefs.pref(HideWatchedPref).first())
        assertEquals(before, draft.listFilter)

        vm.applyDraft()

        val applied = vm.uiState.first { it.draft == null && it.hideWatched }
        assertEquals(before.copy(hideFinished = true), applied.listFilter)
        assertFalse(graph.prefs.pref(HideWatchedPref).first())
    }

    @Test fun theStateHoldsWhatSettingsSaysBesideTheViewsOwnChoice() = runTest {
        seedFeed(item("a", "A video", 1))
        val vm = viewModel()
        vm.uiState.first { it.items != null && !it.hideWatched && !it.hideWatchedInSettings }

        vm.hideWatched(true)
        vm.uiState.first { it.hideWatched && !it.hideWatchedInSettings }
        assertFalse(graph.prefs.pref(HideWatchedPref).first())

        graph.prefs.set(HideWatchedPref, true)
        vm.uiState.first { it.hideWatched && it.hideWatchedInSettings }
        vm.hideWatched(false)
        vm.uiState.first { !it.hideWatched && it.hideWatchedInSettings }
        assertTrue(graph.prefs.pref(HideWatchedPref).first())

        graph.prefs.set(HideWatchedPref, false)
        vm.uiState.first { !it.hideWatched && !it.hideWatchedInSettings }
    }

    @Test fun theDraftSurvivesRecreationAndCancelDiscardsIt() = runTest {
        seedFeed(item("a", "A video", 1))
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.uiState.first { it.items != null }
        vm.openEditor()
        vm.editDraft { it.include(FacetValue(FacetKind.SOURCE, "rss"), mediaCaps) }
        val draft = vm.uiState.first { it.draft?.included?.get(FacetKind.SOURCE) == setOf(FacetValue(FacetKind.SOURCE, "rss")) }.draft

        val backHandle = handle.restored()
        val back = viewModel(backHandle)

        assertEquals(draft, back.uiState.first { it.draft != null }.draft)
        assertEquals(FeedFilter(), back.uiState.first { it.draft != null }.selection)
        back.cancelDraft()
        assertNull(back.uiState.first { it.draft == null }.draft)
        val again = viewModel(backHandle.restored())
        assertNull(again.uiState.first { it.items != null }.draft)
    }

    private suspend fun seedAllFacets(): Pair<Long, Long> {
        graph.prefs.set(VideoCategoriesPref, true)
        graph.prefs.set(HideWatchedPref, true)
        follow("src1", "hourly", "Hourly", family = "VIDEO", gap = HOUR)
        follow("src1", "weekly", "Weekly", family = "VIDEO", gap = 7 * DAY)
        follow("src1", "pod", "Pod", family = "PODCAST", gap = 30 * DAY)
        follow("src2", "rare", "Rare", family = "VIDEO")
        follow("src2", "comic", "Comic", family = "COMIC", gap = 30 * DAY)
        db.feed().upsertAll(
            listOf(
                item("h", "Hourly upload", 6, ContentType.VIDEO, "hourly").copy(source = "src1"),
                item("w", "Weekly upload", 5, ContentType.VIDEO, "weekly").copy(source = "src1"),
                item("p", "Pod episode", 4, ContentType.PODCAST, "pod").copy(source = "src1"),
                item("r", "Rare update", 3, ContentType.VIDEO, "rare").copy(source = "src2"),
                item("c", "Comic update", 2, ContentType.COMIC, "comic").copy(source = "src2"),
            ),
        )
        db.itemCategories().putAll(listOf(ItemCategory("src1", "h", "Story")))
        val included = graph.groups.create("Faves", members = listOf(SubKey("src1", "hourly")))
        val excluded = graph.groups.create("Muted", members = listOf(SubKey("src1", "weekly")))
        return included to excluded
    }

    @Test fun appliedChoicesListEveryNonDefaultFacetOnceAndEachIsRemovable() = runTest {
        val (includedGroup, excludedGroup) = seedAllFacets()
        val vm = viewModel()
        vm.uiState.first {
            it.choices?.groups?.map { g -> g.id }?.containsAll(listOf(includedGroup, excludedGroup)) == true &&
                it.choices.categories == listOf("Story") &&
                it.frequencies.contains(UploadFrequency.DAILY) &&
                it.offeredSources.toSet() == setOf("src1", "src2")
        }
        val picked = FeedFilter(
            groupId = includedGroup,
            excludedGroups = setOf(excludedGroup),
            types = setOf(ContentType.VIDEO, ContentType.COMIC),
            sources = setOf("src1"),
            categories = setOf("Story"),
            frequencies = setOf(UploadFrequency.DAILY),
            excludedFrequencies = setOf(UploadFrequency.WEEKLY),
        )
        vm.select(picked)
        vm.uiState.first { it.selection == picked }
        vm.openChannelView(graph.get(), "src1/hourly", picked)

        val state = vm.uiState.first { it.selection == picked && it.channel == "src1/hourly" && it.hideWatched }
        val applied = state.applied
        assertEquals(applied.size, applied.toSet().size)
        assertEquals(2, applied.count { it is AppliedChoice.Group })
        assertEquals(1, applied.count { it is AppliedChoice.Source })
        assertEquals(1, applied.count { it is AppliedChoice.Category })
        assertEquals(2, applied.count { it is AppliedChoice.Frequency })
        assertEquals(2, applied.count { it is AppliedChoice.Type })
        assertEquals(setOf(ContentType.VIDEO, ContentType.COMIC), applied.filterIsInstance<AppliedChoice.Type>().map { it.type }.toSet())
        assertEquals(1, applied.count { it is AppliedChoice.Channel })
        assertEquals(1, applied.count { it is AppliedChoice.HideWatched })

        for (choice in applied) {
            vm.removeApplied(choice)
            vm.uiState.first { state ->
                choice !in state.applied && (choice !is AppliedChoice.Type || (choice.type !in state.selection.types && choice.type !in state.selection.excludedTypes))
            }
        }

        val cleared = vm.uiState.first { it.applied.isEmpty() && it.selection == FeedFilter() }
        assertTrue(cleared.applied.isEmpty())
        assertEquals(FeedFilter(), cleared.selection)
        assertNull(cleared.channel)
        assertFalse(cleared.hideWatched)
        assertTrue(graph.prefs.pref(HideWatchedPref).first())
    }

    @Test fun theInboxSharesEveryPickButTheChannelAndHideFinished() = runTest {
        val (includedGroup, excludedGroup) = seedAllFacets()
        val vm = viewModel()
        vm.uiState.first {
            it.choices?.groups?.map { g -> g.id }?.containsAll(listOf(includedGroup, excludedGroup)) == true &&
                it.choices.categories == listOf("Story") &&
                it.frequencies.contains(UploadFrequency.DAILY) &&
                it.offeredSources.toSet() == setOf("src1", "src2")
        }
        val picked = FeedFilter(
            groupId = includedGroup,
            excludedGroups = setOf(excludedGroup),
            types = setOf(ContentType.VIDEO, ContentType.COMIC),
            sources = setOf("src1"),
            categories = setOf("Story"),
            frequencies = setOf(UploadFrequency.DAILY),
        )
        vm.select(picked)
        vm.openChannelView(graph.get(), "src1/hourly", picked)
        vm.uiState.first { it.selection == picked && it.channel == "src1/hourly" && it.hideWatched }

        vm.selectMode(FeedMode.INBOX)

        assertEquals(
            setOf(
                AppliedChoice.Group(includedGroup, excluded = false),
                AppliedChoice.Group(excludedGroup, excluded = true),
                AppliedChoice.Source("src1", excluded = false),
                AppliedChoice.Category("Story", excluded = false),
                AppliedChoice.Type(ContentType.VIDEO, excluded = false),
                AppliedChoice.Type(ContentType.COMIC, excluded = false),
                AppliedChoice.Frequency(UploadFrequency.DAILY, excluded = false),
            ),
            vm.uiState.first { it.mode == FeedMode.INBOX }.applied.toSet(),
        )

        vm.openEditor()
        vm.resetDraft()
        val draft = assertNotNull(vm.uiState.first { it.draft != null && FacetKind.GROUP !in it.draft.included }.draft)
        assertTrue(draft.included.isEmpty())
        assertEquals(setOf(FacetKind.STATUS), draft.excluded.keys)
        vm.cancelDraft()
        vm.clearFilters()

        val cleared = vm.uiState.first { it.draft == null && it.applied.isEmpty() }
        assertEquals(FeedFilter(), cleared.selection)
        assertEquals("src1/hourly", cleared.channel)
        assertTrue(cleared.hideWatched)

        vm.selectMode(FeedMode.RECENT)

        assertEquals(
            setOf(AppliedChoice.Channel("src1/hourly"), AppliedChoice.HideWatched),
            vm.uiState.first { it.mode == FeedMode.RECENT }.applied.toSet(),
        )
    }

    @Test fun clearFiltersClearsLocalFacetsAndKeepsGlobalPolicyQueryModeAndLayout() = runTest {
        seedFeed(item("a", "Alpha video", 1))
        val words = listOf(HiddenWord("spoiler"))
        val channels = listOf(HiddenChannel("rss", "hidden", "Hidden"))
        graph.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        graph.prefs.set(SfwModePref, true)
        graph.prefs.set(HiddenWordsPref, words)
        graph.prefs.set(HiddenChannelsPref, channels)
        graph.prefs.set(HideShortsPref, true)
        graph.prefs.set(HideLivesPref, true)
        graph.prefs.set(HideUpNextPref, true)
        graph.prefs.set(HideExploreFeedsPref, true)
        graph.prefs.set(HideMembersOnlyPref, true)
        val vm = viewModel()
        vm.uiState.first { it.items != null }
        vm.setDensity(FeedDensity.LIST)
        vm.uiState.first { it.density.list }
        vm.search("alpha")
        val picked = FeedFilter(
            types = setOf(ContentType.VIDEO),
            sources = setOf("rss"),
            frequencies = setOf(UploadFrequency.DAILY),
            excludedTypes = setOf(ContentType.PODCAST),
        )
        vm.select(picked)
        vm.openChannelView(graph.get(), "rss/c1", picked)
        vm.uiState.first { it.selection == picked && it.channel == "rss/c1" }

        vm.clearFilters()

        val cleared = vm.uiState.first { it.selection == FeedFilter() && it.channel == null }
        assertEquals(FeedMode.RECENT, cleared.mode)
        assertNull(cleared.channel)
        assertEquals("alpha", vm.query)
        assertTrue(cleared.density.list)
        assertEquals(FeedDensity.LIST, graph.prefs.prefValue(LayoutScreen.FEED.pref))
        assertEquals(ContentRating.PORNOGRAPHIC, graph.prefs.prefValue(MaxContentRatingPref))
        assertTrue(graph.prefs.prefValue(SfwModePref))
        assertEquals(words, graph.prefs.prefValue(HiddenWordsPref))
        assertEquals(channels, graph.prefs.prefValue(HiddenChannelsPref))
        assertTrue(graph.prefs.prefValue(HideShortsPref))
        assertTrue(graph.prefs.prefValue(HideLivesPref))
        assertTrue(graph.prefs.prefValue(HideUpNextPref))
        assertTrue(graph.prefs.prefValue(HideExploreFeedsPref))
        assertTrue(graph.prefs.prefValue(HideMembersOnlyPref))
    }

    private fun inboxEvent(id: String, source: String, creatorId: String, creatorName: String, type: ContentType, at: Long) = InboxEvent(
        source = source,
        itemId = id,
        creatorId = creatorId,
        creatorName = creatorName,
        type = type,
        title = "Title $id",
        url = "https://x/$id",
        publishedAtMillis = at,
        entryKey = "$source:$id",
        subSource = source,
        subCreatorId = creatorId,
        generation = 0,
        firstSeenAtMillis = at,
        discovery = InboxDiscovery.DATED,
    )

    private suspend fun seedInbox() {
        follow("rss", "c1", "Video Channel", family = "VIDEO", gap = HOUR)
        follow("yt", "c2", "Comic Channel", family = "COMIC", gap = HOUR)
        db.followStates().upsertAll(
            listOf(
                FollowState("rss", "c1", baselineComplete = true, baselineAtMillis = now - DAY),
                FollowState("yt", "c2", baselineComplete = true, baselineAtMillis = now - DAY),
            ),
        )
        db.inbox().insertIgnore(
            listOf(
                inboxEvent("ev1", "rss", "c1", "Video Channel", ContentType.VIDEO, now),
                inboxEvent("ev2", "yt", "c2", "Comic Channel", ContentType.COMIC, now),
            ),
        )
        db.feed().upsertAll(
            listOf(
                FeedItem("rss", "v", "c1", "Video Channel", ContentType.VIDEO, "A video", "uv", publishedAtMillis = now, fetchedAtMillis = now),
                FeedItem("yt", "c", "c2", "Comic Channel", ContentType.COMIC, "A comic", "uc", publishedAtMillis = now, fetchedAtMillis = now),
            ),
        )
    }

    @Test fun inboxGroupsMatchExactMediaContentTypesNotFamilies() = runTest {
        follow("rss", "v", "Video Channel", family = "VIDEO", gap = HOUR)
        follow("rss", "l", "Live Channel", family = "LIVE", gap = HOUR)
        follow("rss", "c", "Comic Channel", family = "COMIC", gap = HOUR)
        db.followStates().upsertAll(
            listOf(
                FollowState("rss", "v", baselineComplete = true, baselineAtMillis = now - DAY),
                FollowState("rss", "l", baselineComplete = true, baselineAtMillis = now - DAY),
                FollowState("rss", "c", baselineComplete = true, baselineAtMillis = now - DAY),
            ),
        )
        db.inbox().insertIgnore(
            listOf(
                inboxEvent("ev1", "rss", "v", "Video Channel", ContentType.VIDEO, now),
                inboxEvent("ev2", "rss", "l", "Live Channel", ContentType.LIVE, now - 1),
                inboxEvent("ev3", "rss", "c", "Comic Channel", ContentType.COMIC, now - 2),
            ),
        )
        db.feed().upsertAll(
            listOf(
                FeedItem("rss", "v1", "v", "Video Channel", ContentType.VIDEO, "A video", "uv", publishedAtMillis = now, fetchedAtMillis = now),
                FeedItem("rss", "l1", "l", "Live Channel", ContentType.LIVE, "A live", "ul", publishedAtMillis = now, fetchedAtMillis = now),
                FeedItem("rss", "c1", "c", "Comic Channel", ContentType.COMIC, "A comic", "uc", publishedAtMillis = now, fetchedAtMillis = now),
            ),
        )
        val vm = viewModel()
        vm.selectMode(FeedMode.INBOX)
        vm.uiState.first { it.mode == FeedMode.INBOX }
        vm.inboxGroups.first { it.size == 3 }

        vm.select(FeedFilter(types = setOf(ContentType.VIDEO)))

        assertEquals(listOf("Video Channel"), vm.inboxGroups.first { it.size == 1 }.map { it.title })

        vm.select(FeedFilter(excludedTypes = setOf(ContentType.VIDEO)))

        assertEquals(setOf("Live Channel", "Comic Channel"), vm.inboxGroups.first { it.size == 2 }.map { it.title }.toSet())
    }

    @Test fun inboxGroupsShareTheScopeAndTheBadgeIgnoresLocalFilters() = runTest {
        seedInbox()
        val groupId = graph.groups.create("Only video", members = listOf(SubKey("rss", "c1")))
        val vm = viewModel()
        vm.selectMode(FeedMode.INBOX)
        vm.uiState.first { it.mode == FeedMode.INBOX }
        val initial = vm.inboxGroups.first { it.size == 2 }
        assertEquals(2, initial.size)
        assertEquals(2, vm.inboxBadge.first())
        vm.uiState.first { it.choices?.groups?.any { g -> g.id == groupId } == true }

        vm.pickMedia(FeedKind.VIDEOS)

        assertEquals(listOf("Video Channel"), vm.inboxGroups.first { it.size == 1 }.map { it.title })
        assertEquals(2, vm.inboxBadge.first())

        vm.pickMedia(null)
        vm.uiState.first { it.mediaChip == MediaChipState.All }
        assertEquals(2, vm.inboxGroups.first { it.size == 2 }.size)
        vm.select(FeedFilter(groupId = groupId))
        assertEquals(listOf("Video Channel"), vm.inboxGroups.first { it.size == 1 }.map { it.title })
        assertEquals(2, vm.inboxBadge.first())

        vm.select(FeedFilter(sources = setOf("yt")))
        assertEquals(listOf("Comic Channel"), vm.inboxGroups.first { it.size == 1 }.map { it.title })
        vm.search("comic")
        assertEquals(2, vm.inboxBadge.first())
    }

    @Test fun theInboxSearchReadsTheEntriesUnderThePicks() = runTest {
        seedInbox()
        val vm = viewModel()
        vm.selectMode(FeedMode.INBOX)
        val all = vm.inboxGroups.first { it.size == 2 }

        vm.search(" COMIC channel ")

        assertEquals(listOf("Comic Channel"), vm.inboxGroups.first { it.size == 1 }.map { it.title })

        vm.pickMedia(FeedKind.VIDEOS)

        assertEquals(emptyList(), vm.inboxGroups.first { it.isEmpty() })

        vm.search("")
        vm.pickMedia(null)

        assertEquals(all, vm.inboxGroups.first { it.size == 2 })
    }

    @Test fun theInboxReadsTheFrequencyPick() = runTest {
        seedInbox()
        val vm = viewModel()
        vm.selectMode(FeedMode.INBOX)
        vm.inboxGroups.first { it.size == 2 }

        vm.select(FeedFilter(frequencies = setOf(UploadFrequency.MONTHLY)))

        assertEquals(emptyList(), vm.inboxGroups.first { it.isEmpty() })
        assertEquals(2, vm.inboxBadge.first())
    }

    @Test fun aTypeFeedNarrowsTheInboxToItsMedia() = runTest {
        seedInbox()
        val vm = viewModel()
        vm.selectMode(FeedMode.INBOX)
        vm.inboxGroups.first { it.size == 2 }

        vm.setKind(FeedKind.COMICS)

        assertEquals(listOf("Comic Channel"), vm.inboxGroups.first { it.size == 1 }.map { it.title })
        assertEquals(2, vm.inboxBadge.first())
    }

    @Test fun aSeriesFollowedThroughAChannelMatchesTheChannelsGroup() = runTest {
        seedInbox()
        follow("manga", "scans", "Scans", family = "COMIC", gap = HOUR)
        db.followStates().upsertAll(listOf(FollowState("manga", "scans", baselineComplete = true, baselineAtMillis = now - DAY)))
        db.inbox().insertIgnore(
            listOf(inboxEvent("ch1", "manga", "scans", "Scans", ContentType.COMIC, now).copy(entry = EntryRef("work", "The Work", sectionId = "s", section = 1, number = 1.0))),
        )
        val groupId = graph.groups.create("Scans only", members = listOf(SubKey("manga", "scans")))
        val vm = viewModel()
        vm.selectMode(FeedMode.INBOX)
        vm.inboxGroups.first { it.size == 3 }

        vm.select(FeedFilter(groupId = groupId))
        assertEquals(listOf("The Work"), vm.inboxGroups.first { it.size == 1 }.map { it.title })

        vm.select(FeedFilter(excludedGroups = setOf(groupId)))
        assertEquals(setOf("Video Channel", "Comic Channel"), vm.inboxGroups.first { it.size == 2 }.map { it.title }.toSet())
    }
}
