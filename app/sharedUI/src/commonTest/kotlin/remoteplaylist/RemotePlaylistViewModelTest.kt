package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.WALK_TO_END_MAX_PAGES
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RemotePlaylistRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.joinViewModels
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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

/** RemotePlaylistViewModel over a library with a playlist() extension (docs/library.md): its pages, the failure, whether the playlist is already saved, its origin and its layout. */
@OptIn(ExperimentalCoroutinesApi::class)
class RemotePlaylistViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    // why: a ViewModel's flows outlive its test otherwise and reach for Main after resetMain, which fails a later test with uncaught exceptions
    private val made = mutableListOf<ViewModel>()

    @AfterTest fun reset() {
        joinViewModels(made)
        Dispatchers.resetMain()
    }

    private val paged = """
globalThis.extension = {
  async playlist(id, cursor) { return cursor ? { items: [{ id: "v2", type: "comic", title: "Second", url: "https://t.test/v2", kind: "series" }] }
    : { items: [{ id: "v1", type: "comic", title: "First", url: "https://t.test/v1", kind: "series" }], nextCursor: "p2" }; } };"""

    private fun seededGraph(code: String): TestGraph {
        val lib = testGraph()
        val mb = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
        return lib
    }

    private val route = RemotePlaylistRoute("t.ext", "pl", "A playlist", creatorId = "c", creatorName = "Creator")

    private fun kotlinx.coroutines.test.TestScope.viewModel(lib: TestGraph, r: RemotePlaylistRoute = route) = testRemotePlaylistViewModel(lib, r).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
    }

    @Test fun loadsTheFirstPageThenTheNextAndIsNotSaved() = runTest {
        val vm = viewModel(seededGraph(paged))
        val first = vm.uiState.first { it.items != null && !it.busy }
        assertEquals(listOf("v1"), first.items?.map { it.ui.item.itemId })
        assertEquals("p2", first.cursor)
        assertNull(first.saved)
        vm.loadMore()
        val all = vm.uiState.first { it.items?.size == 2 && !it.busy }
        assertEquals(listOf("v1", "v2"), all.items?.map { it.ui.item.itemId })
        assertNull(all.cursor)
    }

    private val threePages = """
const item = (id) => ({ id, type: "video", title: id, url: "https://t.test/" + id });
globalThis.extension = { async playlist(id, cursor) { const n = cursor ? Number(cursor) : 1; return { items: [item("v" + n)], nextCursor: n < 3 ? String(n + 1) : undefined }; } };"""

    @Test fun everyPageLeftLoadsInOneGo() = runTest {
        val vm = viewModel(seededGraph(threePages))
        vm.uiState.first { it.items != null && !it.busy }
        vm.loadAll()
        val all = vm.uiState.first { it.items?.size == 3 && !it.busy }
        assertNull(all.cursor)
        assertFalse(all.loadingAll)
    }

    @Test fun aSourceThatGivesTheSamePageAgainEndsTheLoading() = runTest {
        val vm = viewModel(seededGraph("""globalThis.extension = { async playlist(id, cursor) { const v = cursor ? "v2" : "v1"; return { items: [{ id: v, type: "video", title: v, url: "https://t.test/" + v }], nextCursor: "p2" }; } };"""))
        vm.uiState.first { it.items != null && !it.busy }
        vm.loadAll()
        assertFalse(vm.uiState.first { it.items?.size == 2 && !it.busy }.loadingAll)
    }

    /** Loads all of a playlist whose page at the numbered cursor `n` (0 the first) is [page]. */
    private suspend fun kotlinx.coroutines.test.TestScope.loadedAll(rows: Int, page: String): RemotePlaylistUiState {
        val vm = viewModel(
            seededGraph(
                """
const item = (id) => ({ id, type: "video", title: id, url: "https://t.test/" + id });
globalThis.extension = { async playlist(id, cursor) { const n = cursor ? Number(cursor) : 0; return $page; } };""",
            ),
        )
        vm.uiState.first { it.items != null && !it.busy }
        vm.loadAll()
        // why: the rows are worked out apart from the paging, so the last page can show a moment after the loading ends
        return vm.uiState.first { !it.loadingAll && !it.busy && it.items?.size == rows }
    }

    @Test fun cursorsThatGoRoundEndTheLoading() = runTest {
        val all = loadedAll(rows = 3, """{ items: [item("v" + n)], nextCursor: String(n === 2 ? 1 : n + 1) }""")
        assertEquals(listOf("v0", "v1", "v2"), all.items?.map { it.ui.item.itemId })
        assertNull(all.cursor)
    }

    @Test fun emptyPagesThatNeverEndStopAtTheCap() = runTest {
        val all = loadedAll(rows = 1, """{ items: n ? [] : [item("v0")], nextCursor: String(n + 1) }""")
        assertEquals("${1 + WALK_TO_END_MAX_PAGES}", all.cursor)
        assertFalse(all.loadFailed)
    }

    @Test fun anItemListedTwiceShowsOnce() = runTest {
        val vm = viewModel(seededGraph("""const v = { id: "v1", type: "video", title: "First", url: "https://t.test/v1" }; globalThis.extension = { async playlist() { return { items: [v, v] }; } };"""))
        assertEquals(1, vm.uiState.first { it.items != null && !it.busy }.items?.size)
    }

    @Test fun aFailureEndsTheLoadingOfEveryPage() = runTest {
        val vm = viewModel(seededGraph("""globalThis.extension = { async playlist(id, cursor) { if (cursor) throw new Error("down"); return { items: [{ id: "v1", type: "video", title: "First", url: "https://t.test/v1" }], nextCursor: "p2" }; } };"""))
        vm.uiState.first { it.items != null && !it.busy }
        vm.loadAll()
        val failed = vm.uiState.first { it.loadFailed && !it.busy }
        assertFalse(failed.loadingAll)
        assertEquals(1, failed.items?.size)
    }

    @Test fun thePageNamesTheInstalledSource() = runTest {
        val vm = viewModel(seededGraph(paged))
        assertEquals(mapOf("t.ext" to "T"), vm.uiState.first { it.sources.installed != null }.sources.names)
    }

    @Test fun theViewButtonsPickIsStoredForThisPage() = runTest {
        val lib = testGraph()
        val vm = viewModel(lib, RemotePlaylistRoute("gone.ext", "pl", "A playlist"))
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.density.list }.density.list)
        assertEquals(FeedDensity(list = true), lib.prefs.pref(LayoutScreen.REMOTE_PLAYLIST.pref).first { it != null })
    }

    @Test fun theLoadedItemsSayWhereThePlaylistGoesOn() = runTest {
        val lib = seededGraph(failsAfterTheFirstPage)
        lib.history.recordProgress(PlayItem("t.ext", "v1", ContentType.VIDEO, "First", "https://t.test/v1"), 60_000, 600_000, live = false)
        val resume = viewModel(lib).uiState.first { it.resume != null }.resume
        assertEquals(0, resume?.index)
        assertEquals(60_000, resume?.seen?.positionMillis)
    }

    private val rated = """
const item = (id, rating) => ({ id, type: "video", title: id, url: "https://t.test/" + id, thumbnail: "https://t.test/" + id + ".png", contentRating: rating });
globalThis.extension = { async playlist() { return { items: [item("v1", "erotica"), item("v2", "pornographic"), item("v3", "safe")] }; } };"""

    @Test fun theHeaderShowsNoCoverTheGateMasksAndCountsNothingItHides() = runTest {
        val lib = seededGraph(rated)
        lib.prefs.set(MaxContentRatingPref, ContentRating.PORNOGRAPHIC)
        lib.history.recordProgress(PlayItem("t.ext", "v3", ContentType.VIDEO, "v3", "https://t.test/v3"), 60_000, 600_000, live = false)
        val vm = viewModel(lib)
        val all = vm.uiState.first { it.items?.size == 3 && it.resume != null }
        assertFalse(all.partial)
        assertEquals(listOf("v1", "v2", "v3").map { "https://t.test/$it.png" }, all.covers)
        assertEquals(2, all.resume?.index)
        // why: the limit hides the second item and SFW mode blurs the first
        lib.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
        lib.prefs.set(SfwModePref, true)
        val gated = vm.uiState.first { it.covers.size == 1 }
        assertEquals(listOf("v1", "v3"), gated.items?.map { it.ui.item.itemId })
        assertEquals(listOf("https://t.test/v3.png"), gated.covers)
        assertTrue(gated.partial)
        assertEquals(1, vm.uiState.first { it.resume?.index != 2 }.resume?.index)
    }

    @Test fun aFailedFirstPageLeavesAnEmptyListAndTheError() = runTest {
        val failed = viewModel(testGraph(), RemotePlaylistRoute("gone.ext", "pl", "A playlist")).uiState.first { it.items != null && !it.busy }
        assertEquals(emptyList(), failed.items)
        assertNotNull(failed.error)
        assertTrue(failed.loadFailed)
    }

    private val failsAfterTheFirstPage = """
var calls = 0;
globalThis.extension = {
  async playlist(id, cursor) { if (calls++ > 0) throw new Error("down");
    return { items: [{ id: "v1", type: "video", title: "First", url: "https://t.test/v1" }], nextCursor: "p2" }; } };"""

    @Test fun aFailedSaveShowsItsErrorButKeepsPaging() = runTest {
        val vm = viewModel(seededGraph(failsAfterTheFirstPage))
        vm.uiState.first { it.items != null && !it.busy }
        vm.save()
        val failed = vm.uiState.first { it.error != null && !it.saving }
        assertFalse(failed.loadFailed)
        assertEquals("p2", failed.cursor)
    }

    @Test fun theFirstPageWritesTheLastShapePrefForThisSource() = runTest {
        val lib = seededGraph(paged)
        viewModel(lib)
        val pref = lastCardShapePref("remoteplaylist/t.ext")
        assertEquals("device.lastCardShape.remoteplaylist/t.ext", pref.key)
        assertEquals(CardShape.PORTRAIT, lib.prefs.pref(pref).first { it == CardShape.PORTRAIT })
    }
}
