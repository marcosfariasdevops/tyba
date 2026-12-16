package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchSuggestions
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SearchScopeTest : UiTest() {
    @Test
    fun offersPastSearchesAndSuggestions() = runComposeUiTest {
        val picked = mutableListOf<String>()
        val forgot = mutableListOf<String>()
        setContent {
            TestHost(testGraph()) {
                SearchOffers(SearchSuggestions(listOf("cats"), listOf("cat videos")), onPick = { picked += it }, onForget = { forgot += it })
            }
        }
        onNodeWithText("cat videos").performClick()
        onNodeWithContentDescription("Remove cats from search history").performClick()
        assertEquals(listOf("cat videos"), picked)
        assertEquals(listOf("cats"), forgot)
    }
}
