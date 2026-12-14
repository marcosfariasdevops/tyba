package io.gitlab.marcosfariasdev.tyba.sharedui.tag

import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseUnsignedExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** TagViewModel over a library with a tagged() extension (docs/library.md): the first page, the next page, a failed load. */
@OptIn(ExperimentalCoroutinesApi::class)
class TagViewModelTest {
    // why: viewModelScope runs on Main, which the JVM test classpath has none of
    @BeforeTest fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun reset() = Dispatchers.resetMain()

    private val tagged = """
globalThis.extension = {
  async tagged(tagId, cursor) { return cursor ? { items: [{ id: "w2", type: "comic", title: "Second work", url: "https://t.test/w2", kind: "series" }] }
    : { items: [{ id: "w1", type: "comic", title: "First work", url: "https://t.test/w1", kind: "series" }], nextCursor: "p2" }; } };"""

    private fun library(code: String): Library {
        val lib = testLibrary()
        val mb = """{"id":"t.ext","name":"T","version":"1.0.0","minApi":"2.0.0","audience":"general","domains":["t.test"],"capabilities":["detail"]}"""
        runBlocking { lib.extensions.installUnsigned(parseUnsignedExtension(mb.encodeToByteArray(), code.encodeToByteArray()), approved = setOf("t.test")) }
        return lib
    }

    private fun viewModel(lib: Library, source: String = "t.ext") = TagViewModel(lib.seriesRepository, SavedStateHandle(mapOf("source" to source, "tagId" to "t1", "name" to "Action")))

    @Test fun loadsTheFirstPageThenTheNext() = runTest {
        val vm = viewModel(library(tagged))
        val first = vm.uiState.first { it.items != null && !it.busy }
        assertEquals(listOf("w1"), first.items?.map { it.id })
        assertEquals("p2", first.cursor)
        vm.loadMore()
        val all = vm.uiState.first { it.items?.size == 2 && !it.busy }
        assertEquals(listOf("w1", "w2"), all.items?.map { it.id })
        assertNull(all.cursor)
    }

    @Test fun aFailedFirstPageLeavesAnEmptyListAndTheError() = runTest {
        // why: no extension is installed for this source, so the call is rejected
        val failed = viewModel(testLibrary(), source = "gone.ext").uiState.first { it.items != null && !it.busy }
        assertEquals(emptyList(), failed.items)
        assertNotNull(failed.error)
    }
}
