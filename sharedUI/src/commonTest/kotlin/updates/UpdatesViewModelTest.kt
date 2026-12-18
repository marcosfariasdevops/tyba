package io.gitlab.marcosfariasdev.tyba.sharedui.updates

import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WorkArtUseCase
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionDensity
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import kotlin.test.assertIs
import kotlin.test.assertNull

/** UpdatesViewModel over the repositories of an in-memory library (docs/ui.md): the rounds, their read state and the refresh round. */
@OptIn(ExperimentalCoroutinesApi::class)
class UpdatesViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val graph: TestGraph = testGraph(testDatabase())

    private fun item(id: String) = FeedItem("rss", id, "c1", "Alpha", ContentType.VIDEO, "Title $id", "u$id", publishedAtMillis = 1, fetchedAtMillis = 1)

    private fun entry(id: String, work: String, number: Double, published: Long = 1) = FeedItem(
        "rss", id, work, "Work $work", ContentType.COMIC, "Entry $id", "u$id", publishedAtMillis = published, fetchedAtMillis = published,
        entry = EntryRef(work, "Work $work", null, 1, number),
    )

    private fun updatesViewModel() = UpdatesViewModel(graph.updates, graph.feed, graph.subscriptions, WorkArtUseCase(graph.subscriptions, graph.artwork), graph.prefs, sectionItemStatus(graph), sectionDensity(graph), sectionContentGate(graph), sectionItemActions(graph)).also { made += it }

    private fun TestScope.viewModel(): UpdatesViewModel = updatesViewModel().also { vm -> backgroundScope.launch { vm.uiState.collect {} } }

    @Test fun roundsAreNullUntilTheFirstQueryAnswers() {
        assertNull(updatesViewModel().uiState.value.rounds)
    }

    @Test fun roundsListWhatARoundFoundAndMarkReadClearsTheirBadge() = runTest {
        graph.updates.record(listOf(item("a"), item("b")), 10)
        val vm = viewModel()
        assertEquals(2, vm.uiState.first { it.rounds?.isNotEmpty() == true }.unread)
        vm.markRead("rss", "a")
        assertEquals(1, vm.uiState.first { it.unread == 1 }.unread)
        vm.markAllRead()
        assertEquals(0, vm.uiState.first { it.unread == 0 }.unread)
    }

    @Test fun eachUploadCarriesItsItemAndTheLayoutIsHistorys() = runTest {
        graph.updates.record(listOf(item("a")), 10)
        val state = viewModel().uiState.first { it.rounds?.isNotEmpty() == true }
        assertEquals("a", state.rounds.orEmpty().single().rows.single().ui.item.itemId)
        assertEquals(LayoutScreen.HISTORY.default, state.density)
    }

    @Test fun unreadEntriesOfOneWorkAreOneGroupAtTheirNewestRound() = runTest {
        val now = System.currentTimeMillis()
        graph.updates.record(listOf(entry("a1", "x", 1.0, published = 1), entry("a2", "x", 2.0, published = 2), item("c")), now - 1_000)
        graph.updates.record(listOf(entry("a3", "x", 3.0, published = 3)), now)
        val state = viewModel().uiState.first { it.rounds?.size == 2 }
        val rounds = state.rounds.orEmpty()
        assertEquals(now, rounds[0].atMillis)
        val group = assertIs<UpdateCardUi.Group>(rounds[0].cards.single())
        assertEquals(listOf("a3", "a2", "a1"), group.rows.map { it.entry.itemId })
        assertEquals("a1", group.firstUnseen.entry.itemId)
        assertEquals(now - 1_000, rounds[1].atMillis)
        assertEquals("c", assertIs<UpdateCardUi.Single>(rounds[1].cards.single()).row.entry.itemId)
    }

    @Test fun readEntriesStaySingleAndOpeningAGroupReadsEveryRow() = runTest {
        val now = System.currentTimeMillis()
        graph.updates.record(listOf(entry("a1", "x", 1.0, published = 1), entry("a2", "x", 2.0, published = 2), item("c")), now - 1_000)
        graph.updates.record(listOf(entry("a3", "x", 3.0, published = 3)), now)
        val vm = viewModel()
        vm.markRead("rss", "a2")
        val state = vm.uiState.first { it.rounds?.size == 2 && it.unread == 3 }
        val older = state.rounds.orEmpty().first { it.atMillis == now - 1_000 }
        assertEquals(setOf("c", "a2"), older.cards.filterIsInstance<UpdateCardUi.Single>().map { it.row.entry.itemId }.toSet())
        val group = assertIs<UpdateCardUi.Group>(state.rounds.orEmpty().first { it.atMillis == now }.cards.single())
        assertEquals(listOf("a3", "a1"), group.rows.map { it.entry.itemId })
        vm.markRead(group.rows)
        assertEquals(1, vm.uiState.first { it.unread == 1 }.unread)
    }
}
