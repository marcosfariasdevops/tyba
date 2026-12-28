package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.FakeBuiltInSources
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TORRENT_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.WorkRepository
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.InstalledSourcesUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Library › Suggestions (#2144): what it lists and counts, and what is done with one or many at once. */
@OptIn(ExperimentalCoroutinesApi::class)
class SuggestionsViewModelTest : UiTest() {
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val graph = testGraph()

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle(), graph: TestGraph = this.graph) = SuggestionsViewModel(
        handle,
        graph.get(),
        graph.get(),
        graph.get(),
        sectionContentGate(graph),
        InstalledSourcesUseCase(graph.get(), graph.prefs, graph.get()),
    ).also { made += it }

    private suspend fun save(source: String, title: String, type: ContentType = ContentType.COMIC) = graph.db.tracked().upsert(TrackedWork(source, "s", type, title, addedAtMillis = 1, updatedAtMillis = 1))

    private suspend fun two() {
        save("a", "Harbor Lights")
        save("b", "Harbor Lights")
        save("c", "Paper Moon", ContentType.VIDEO)
        save("d", "Paper Moon", ContentType.VIDEO)
    }

    private fun SuggestionsUiState.titles() = rows.orEmpty().map { it.suggestion.into.title }

    private suspend fun SuggestionsViewModel.listing(count: Int) = uiState.first { it.rows?.size == count }

    @Test fun listsEverySuggestionAndNarrowsThemByTheChips() = runTest {
        two()
        val vm = viewModel()
        assertEquals(2, vm.listing(2).total)
        vm.setFilter(SuggestionFilter.SERIES)
        assertEquals(listOf("Paper Moon"), vm.listing(1).titles())
        vm.setFilter(SuggestionFilter.COMICS)
        assertEquals(listOf("Harbor Lights"), vm.uiState.first { it.filter == SuggestionFilter.COMICS }.titles())
        vm.setFilter(SuggestionFilter.LINKS)
        assertEquals(2, vm.listing(0).total)
    }

    @Test fun joinsEveryPickedSuggestionAtOnce() = runTest {
        two()
        val vm = viewModel()
        vm.listing(2)
        vm.selectAll()
        val picked = vm.uiState.first { it.selected.size == 2 }.selected
        vm.join(picked)
        assertEquals(emptySet(), vm.listing(0).selected)
        assertEquals(listOf(2, 2), listOf("a", "c").map { graph.get<WorkRepository>().work(WorkKey(it, "s")).first()?.sources?.size })
    }

    @Test fun keepsPickedOnesSeparateAndSuggestsThemAgain() = runTest {
        two()
        val vm = viewModel()
        val first = vm.listing(2).rows.orEmpty().first()
        vm.toggle(first.id)
        val kept = vm.keepSeparate(vm.uiState.first { it.selected.size == 1 }.selected)
        assertEquals(1, vm.listing(1).total)
        vm.setFilter(SuggestionFilter.KEPT)
        assertEquals(listOf(first.id), vm.uiState.first { it.filter == SuggestionFilter.KEPT && it.rows?.size == 1 }.rows.orEmpty().map { it.id })
        vm.suggestAgain(kept)
        assertEquals(2, vm.uiState.first { it.total == 2 }.total)
    }

    @Test fun undoingSuggestAgainKeepsThePairSeparateThoughItsRowHasLeft() = runTest {
        two()
        val vm = viewModel()
        vm.keepSeparate(setOf(vm.listing(2).rows.orEmpty().first().id))
        vm.setFilter(SuggestionFilter.KEPT)
        val row = vm.uiState.first { it.filter == SuggestionFilter.KEPT && it.rows?.size == 1 }.rows.orEmpty().single()
        vm.suggestAgain(listOf(row.suggestion))
        vm.listing(0)
        vm.keepSeparate(row.suggestion)
        assertEquals(listOf(row.id), vm.listing(1).rows.orEmpty().map { it.id })
    }

    @Test fun whatIsPickedAndTheChipSurviveProcessDeath() = runTest {
        two()
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.listing(2)
        vm.setFilter(SuggestionFilter.COMICS)
        vm.toggle(vm.listing(1).rows.orEmpty().single().id)
        val again = viewModel(handle).uiState.first { it.rows != null }
        assertEquals(SuggestionFilter.COMICS, again.filter)
        assertNotNull(again.selected.singleOrNull())
    }

    @Test fun whatTheAgeLimitHidesIsNeitherListedNorCounted() = runTest {
        save(TORRENT_SOURCE, "Harbor Lights")
        save("b", "Harbor Lights")
        val vm = viewModel()
        assertEquals(1, vm.listing(1).total)
        graph.prefs.set(MaxContentRatingPref, ContentRating.SAFE)
        assertEquals(0, vm.listing(0).total)
    }

    @Test fun aFollowedSeriesThatIsNotSavedCountsByItsCachedRating() = runTest {
        graph.db.subscriptions().upsert(Subscription("a", "s", "Harbor Lights", kind = SubscriptionKind.SERIES))
        graph.db.channelCache().put(ChannelCacheEntry("a", "s", "series", """{"id":"s","title":"Harbor Lights","url":"https://a.test/s","type":"comic","contentRating":"erotica"}""", 0))
        // why: a follow's type is told by its entries
        graph.db.feed().upsertAll(listOf(FeedItem("a", "a1", "s", "Harbor Lights", ContentType.COMIC, "Chapter", "https://a.test/1")))
        save("b", "Harbor Lights")
        graph.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        val vm = viewModel()
        assertEquals(1, vm.listing(1).total)
        graph.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE)
        assertEquals(0, vm.listing(0).total)
    }

    @Test fun anUnratedWorkOfABuiltInSourceCountsAsItsOwnChannelDoes() = runTest {
        val own = FakeBuiltInSources("@own").apply { sources.value = listOf(listed("calm"), listed("night", Audience.ADULT)) }
        val graph = testGraph(builtInSources = listOf(own))
        suspend fun pair(seriesId: String, title: String) {
            graph.db.tracked().upsert(TrackedWork("@own", seriesId, ContentType.COMIC, title, addedAtMillis = 1, updatedAtMillis = 1))
            graph.db.tracked().upsert(TrackedWork("b", title, ContentType.COMIC, title, addedAtMillis = 1, updatedAtMillis = 1))
        }
        pair("calm:1", "Harbor Lights")
        pair("night:1", "Paper Moon")
        // why: a followed series that is not saved goes by its cached header, though its channel is general
        graph.db.subscriptions().upsert(Subscription("@own", "calm:2", "Glass Orchard", kind = SubscriptionKind.SERIES))
        graph.db.channelCache().put(ChannelCacheEntry("@own", "calm:2", "series", """{"id":"calm:2","title":"Glass Orchard","url":"https://own.test/2","type":"comic","contentRating":"erotica"}""", 0))
        graph.db.feed().upsertAll(listOf(FeedItem("@own", "o1", "calm:2", "Glass Orchard", ContentType.COMIC, "Chapter", "https://own.test/o1")))
        graph.db.tracked().upsert(TrackedWork("b", "g", ContentType.COMIC, "Glass Orchard", addedAtMillis = 1, updatedAtMillis = 1))
        val vm = viewModel(graph = graph)
        assertEquals(listOf("Harbor Lights"), vm.listing(1).titles())
    }
}
