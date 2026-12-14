package io.gitlab.marcosfariasdev.tyba.sharedui.remoteplaylist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedui.testRemotePlaylistViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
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
        made.forEach { it.viewModelScope.cancel() }
        Dispatchers.resetMain()
    }

    private val paged = """
globalThis.extension = {
  async playlist(id, cursor) { return cursor ? { items: [{ id: "v2", type: "comic", title: "Second", url: "https://t.test/v2", kind: "series" }] }
    : { items: [{ id: "v1", type: "comic", title: "First", url: "https://t.test/v1", kind: "series" }], nextCursor: "p2" }; } };"""

    private fun library(code: String): Library {
        val lib = testLibrary()
        val mb = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
        return lib
    }

    private val route = RemotePlaylistRoute("t.ext", "pl", "A playlist", creatorId = "c", creatorName = "Creator")

    private fun kotlinx.coroutines.test.TestScope.viewModel(lib: Library, r: RemotePlaylistRoute = route) = testRemotePlaylistViewModel(lib, r).also { vm ->
        made += vm
        backgroundScope.launch { vm.uiState.collect {} }
    }

    @Test fun loadsTheFirstPageThenTheNextAndIsNotSaved() = runTest {
        val vm = viewModel(library(paged))
        val first = vm.uiState.first { it.items != null && !it.busy }
        assertEquals(listOf("v1"), first.items?.map { it.ui.item.itemId })
        assertEquals("p2", first.cursor)
        assertNull(first.saved)
        vm.loadMore()
        val all = vm.uiState.first { it.items?.size == 2 && !it.busy }
        assertEquals(listOf("v1", "v2"), all.items?.map { it.ui.item.itemId })
        assertNull(all.cursor)
    }

    @Test fun theOriginChipsNameTheInstalledSource() = runTest {
        val vm = viewModel(library(paged))
        assertEquals(mapOf("t.ext" to "T"), vm.uiState.first { it.sources.installed != null }.sources.names)
    }

    @Test fun theViewButtonsPickIsStoredForThisPage() = runTest {
        val lib = testLibrary()
        val vm = viewModel(lib, RemotePlaylistRoute("gone.ext", "pl", "A playlist"))
        vm.setDensity(FeedDensity(list = true))
        assertTrue(vm.uiState.first { it.density.list }.density.list)
        assertEquals(FeedDensity(list = true), lib.prefs.pref(LayoutScreen.REMOTE_PLAYLIST.pref).first { it != null })
    }

    @Test fun aFailedFirstPageLeavesAnEmptyListAndTheError() = runTest {
        val failed = viewModel(testLibrary(), RemotePlaylistRoute("gone.ext", "pl", "A playlist")).uiState.first { it.items != null && !it.busy }
        assertEquals(emptyList(), failed.items)
        assertNotNull(failed.error)
    }
}
