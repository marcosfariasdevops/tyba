package io.gitlab.marcosfariasdev.tyba.sharedui.tag

import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TagRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** TagViewModel over a library with a tagged() extension (docs/library.md): the first page, the next page, a failed load, the layout and the SFW way out. */
@OptIn(ExperimentalCoroutinesApi::class)
class TagViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val tagged = """
globalThis.extension = {
  async tagged(tagId, cursor) { return cursor ? { items: [{ id: "w2", type: "comic", title: "Second work", url: "https://t.test/w2", kind: "series" }] }
    : { items: [{ id: "w1", type: "comic", title: "First work", url: "https://t.test/w1", kind: "series" }], nextCursor: "p2" }; } };"""

    private fun seededGraph(code: String): TestGraph {
        val lib = testGraph()
        val mb = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
        return lib
    }

    private fun TestScope.viewModel(lib: TestGraph, source: String = "t.ext") = testTagViewModel(lib, TagRoute(source, "t1", "Action")).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
    }

    @Test fun loadsTheFirstPageThenTheNext() = runTest {
        val vm = viewModel(seededGraph(tagged))
        val first = vm.uiState.first { it.items != null && !it.busy }
        assertEquals(listOf("w1"), first.items?.map { it.item.itemId })
        assertEquals("p2", first.cursor)
        vm.loadMore()
        val all = vm.uiState.first { it.items?.size == 2 && !it.busy }
        assertEquals(listOf("w1", "w2"), all.items?.map { it.item.itemId })
        assertNull(all.cursor)
    }

    // why: the end of the list can ask once more after the last page has landed
    @Test fun askingForMoreAfterTheLastPageReadsNothing() = runTest {
        val vm = viewModel(seededGraph(tagged))
        vm.uiState.first { it.items != null && !it.busy }
        vm.loadMore()
        vm.uiState.first { it.items?.size == 2 && !it.busy }
        vm.loadMore()
        assertNull(vm.uiState.first { !it.busy }.cursor)
    }

    @Test fun theItemsAreTheSourcesWithNothingKnownAboutThem() = runTest {
        val first = viewModel(seededGraph(tagged)).uiState.first { it.items != null && !it.busy }
        val work = checkNotNull(first.items).single()
        assertEquals("t.ext", work.item.source)
        assertFalse(work.status.watched)
        assertNull(work.pinnedThumbnail)
    }

    @Test fun aFailedFirstPageLeavesAnEmptyListAndTheError() = runTest {
        // why: no extension is installed for this source, so the call is rejected
        val failed = viewModel(testGraph(), source = "gone.ext").uiState.first { it.items != null && !it.busy }
        assertEquals(emptyList(), failed.items)
        assertNotNull(failed.error)
    }

    @Test fun theViewButtonsPickIsStoredAsBrowsesLayout() = runTest {
        val lib = testGraph()
        val vm = viewModel(lib, source = "gone.ext")
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.density.list }.density.list)
        assertEquals(FeedDensity(list = true), lib.prefs.pref(LayoutScreen.BROWSE.pref).first { it != null })
    }

    @Test fun turningSfwModeOffStoresIt() = runTest {
        val lib = testGraph()
        lib.prefs.set(SfwModePref, true)
        viewModel(lib, source = "gone.ext").sfwOff()
        assertFalse(lib.prefs.pref(SfwModePref).first { !it })
    }
}
