package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.testLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** FeedViewModel over the repositories of an in-memory library (docs/ui.md): what the Feed shows, and the state that survives process death in its SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class FeedViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private val db = testDatabase()
    private val library: Library = testLibrary(db)
    private val refreshed = mutableListOf<RefreshMode>()
    private val titled = mutableListOf<Int>()

    private val noOffer = object : ArchiveOffer {
        override fun shown(): Flow<Boolean> = flowOf(false)

        override suspend fun accept() = Unit

        override suspend fun decline() = Unit
    }

    private fun item(id: String, title: String, at: Long, type: ContentType = ContentType.VIDEO, creator: String = "c1") = FeedItem("rss", id, creator, "Channel $creator", type, title, "u$id", publishedAtMillis = at, fetchedAtMillis = at)

    private suspend fun seed(vararg items: FeedItem) {
        db.subscriptions().upsert(Subscription("rss", "c1", "Alpha"))
        db.feed().upsertAll(items.toList())
    }

    private fun TestScope.viewModel(handle: SavedStateHandle = SavedStateHandle()): FeedViewModel = FeedViewModel(library.feed, library.groups, library.subscriptions, library.prefs, noOffer, { refreshed += it }, { titled += it.size }, handle)
        .also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    // why: what Android does across process death: the handle's saved state, read back into a new handle
    private fun SavedStateHandle.restored(): SavedStateHandle = SavedStateHandle.createHandle(savedStateProvider().saveState(), null)

    private suspend fun FeedViewModel.titles() = uiState.first { it.items != null }.items.orEmpty().map { it.title }

    @Test fun itemsAreNullUntilTheFirstQueryAnswers() {
        assertNull(FeedViewModel(library.feed, library.groups, library.subscriptions, library.prefs, noOffer, { }, { }, SavedStateHandle()).uiState.value.items)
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

    @Test fun theStripsChannelClearsWhenThePicksChange() = runTest {
        seed(item("a", "A", 1))
        val handle = SavedStateHandle()
        val vm = viewModel(handle)
        vm.pick("rss/c1")
        assertEquals("rss/c1", vm.uiState.first { it.channel != null }.channel)
        assertEquals("rss/c1", viewModel(handle.restored()).uiState.first { it.channel != null }.channel)
        vm.select(FeedFilter(types = setOf(ContentType.VIDEO)))
        assertNull(vm.uiState.first { it.channel == null }.channel)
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
}
