package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.extensionapi.FeedSection
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ExploreMenuTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }
    private val a = BrowseSource("a", null, "Alpha", null, emptySet())
    private val b = BrowseSource("b", null, "Beta", null, emptySet())

    @Test
    fun underAllOneSourceOpensAtATime() = runComposeUiTest {
        var picked: Pair<String, String>? = null
        val view = ExploreView(
            listOf(a, b), ALL_SOURCES, listOf(a to listOf(FeedSection("a1", "Gaming")), b to listOf(FeedSection("b1", "News"), FeedSection("b2", "Sports"))),
            null, null, null, null, {}, { src, id -> picked = src to id },
        )
        setContent { TestHost(testLibrary()) { ExploreBar(view, emptyMap()) } }
        onNodeWithContentDescription(s(Res.string.explore_section)).performClick()
        onNodeWithText("Beta (2)").assertExists()
        onNodeWithText("News").assertDoesNotExist()
        onNodeWithText("Beta (2)").performClick()
        onNodeWithText("News").assertExists()
        onNodeWithText("Alpha (1)").performClick()
        onNodeWithText("News").assertDoesNotExist()
        onNodeWithText("Gaming").performClick()
        assertEquals(a.key to "a1", picked)
    }
}
