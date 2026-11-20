package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntRect
import io.gitlab.marcosfariasdev.tyba.core.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.core.library.SearchSuggestions
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SearchScopeTest {
    private val all = listOf("a", "b", "c")

    @Test
    fun toggleAndEffective() {
        val s = SearchScope()
        s.toggle("a", all)
        assertEquals(setOf("a"), s.picked)
        s.toggle("b", all)
        assertEquals(setOf("a", "b"), s.picked)
        s.toggle("c", all)
        assertEquals(emptySet(), s.picked)
        s.toggle("a", all)
        s.toggle("a", all)
        assertEquals(emptySet(), s.picked)
        assertEquals(all, s.effective(all))
        s.picked = setOf("zzz")
        assertEquals(all, s.effective(all))
        s.picked = setOf("b")
        assertEquals(listOf("b"), s.effective(all))
    }

    @Test
    fun panelPicksASourceAndShowsKeys() = runComposeUiTest {
        val a = BrowseSource("a", null, "Alpha", null, setOf(Capability.SEARCH))
        val b = BrowseSource("b", null, "Beta", null, setOf(Capability.SEARCH))
        val scope = SearchScope().apply { panelOpen = true }
        var query by androidx.compose.runtime.mutableStateOf("")
        setContent {
            TestHost(testLibrary()) {
                SearchScopePanel(scope, listOf(a, b), emptyMap(), mapOf("a" to "Alpha", "b" to "Beta"), IntRect(0, 0, 400, 48), query, "!", mapOf("a" to "al", "b" to "be"))
            }
        }
        onNodeWithText("All").assertExists()
        onNodeWithText("Alpha").assertExists()
        onNodeWithText("Beta").performClick()
        assertEquals(setOf("b"), scope.picked)
        query = "!"
        onNodeWithText("Beta · !be").assertExists()
    }

    @Test
    fun panelOffersPastSearchesAndSuggestions() = runComposeUiTest {
        val scope = SearchScope().apply { panelOpen = true }
        val picked = mutableListOf<String>()
        val forgot = mutableListOf<String>()
        setContent {
            TestHost(testLibrary()) {
                SearchScopePanel(
                    scope, emptyList(), emptyMap(), emptyMap(), IntRect(0, 0, 400, 48), "ca", "!", emptyMap(),
                    SearchSuggestions(listOf("cats"), listOf("cat videos")), onPick = { picked += it }, onForget = { forgot += it },
                )
            }
        }
        onNodeWithText("cat videos").performClick()
        onNodeWithContentDescription("Remove cats from search history").performClick()
        assertEquals(listOf("cat videos"), picked)
        assertEquals(listOf("cats"), forgot)
    }
}
