package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.library.ListEnd
import io.gitlab.marcosfariasdev.tyba.core.library.PagedList
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

private object NoPages : PagedList {
    override val end = MutableStateFlow(ListEnd.NONE)
    override val loaded = MutableStateFlow(0)
    override fun nearEnd() {}
    override fun loadMore() {}
}

@OptIn(ExperimentalTestApi::class)
class ExploreMenuTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }
    private val a = BrowseSource("a", null, "Alpha", null, emptySet())
    private val b = BrowseSource("b", null, "Beta", null, emptySet())
    private val secs = listOf(a to listOf(FeedSection("a1", "Gaming")), b to listOf(FeedSection("b1", "News"), FeedSection("b2", "Sports")))

    private fun view(source: String, section: FeedSection? = null, reset: () -> Unit = {}, pick: (String, String) -> Unit = { _, _ -> }) =
        ExploreView(listOf(a, b), source, secs, section, null, null, NoPages, reset, pick)

    @Test
    fun oneSourceShowsChipAndInlineSections() = runComposeUiTest {
        val calls = mutableListOf<String>()
        val v = view(a.key, reset = { calls += "reset" }, pick = { src, id -> calls += "$src/$id" })
        setContent { TestHost(testLibrary()) { ExploreBar(v, emptyMap(), onLeaveSearch = { calls += "leave" }) } }
        onNodeWithText("Alpha").assertExists()
        onNodeWithText("Gaming").performClick()
        assertEquals(listOf("leave", "${a.key}/a1"), calls)
        onNodeWithContentDescription(s(Res.string.explore_show_all_sources)).performClick()
        assertEquals("reset", calls.last())
    }

    @Test
    fun underAllSectionsPopupGroupsBySource() = runComposeUiTest {
        var picked: Pair<String, String>? = null
        var left = false
        val v = view(ALL_SOURCES, pick = { src, id -> picked = src to id })
        setContent { TestHost(testLibrary()) { ExploreBar(v, emptyMap(), onLeaveSearch = { left = true }) } }
        onNodeWithText("Gaming").assertDoesNotExist()
        onNodeWithText(s(Res.string.explore_sections)).performClick()
        listOf("Alpha", "Beta", "Gaming", "News", "Sports").forEach { onNodeWithText(it).assertExists() }
        onNodeWithText("News").performClick()
        assertEquals(b.key to "b1", picked)
        assertEquals(true, left)
    }

    @Test
    fun noSectionSelectedWhileSearching() = runComposeUiTest {
        val v = view(a.key, section = FeedSection("a1", "Gaming"))
        var searching by mutableStateOf(false)
        setContent { TestHost(testLibrary()) { ExploreBar(v, emptyMap(), searching = searching) } }
        onNodeWithText("Gaming").assertIsSelected()
        searching = true
        onNodeWithText("Gaming").assertIsNotSelected()
    }
}
