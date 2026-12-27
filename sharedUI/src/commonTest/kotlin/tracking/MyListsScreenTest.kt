package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.lifecycle.SavedStateHandle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md: My lists in Library, the page of one list, and the dialog that picks the lists of a work. */
@OptIn(ExperimentalTestApi::class)
class MyListsScreenTest : UiTest() {
    private fun work(id: String, title: String, vararg lists: String) = TrackedWork("x", id, ContentType.VIDEO, title, addedAtMillis = 1, updatedAtMillis = 1).withTags(lists.toList())

    private fun library(): TestGraph = testGraph().also { graph ->
        runBlocking { listOf(work("a", "Alpha", "Cozy", "Films"), work("b", "Beta", "Cozy"), work("c", "Gamma")).forEach { graph.tracking.save(it) } }
    }

    private fun ComposeUiTest.open(graph: TestGraph, wide: Boolean = true) {
        setContent { TestHost(graph, shell = testShell(rail = wide, large = wide)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
    }

    private val entry = hasText("My lists") and hasAnyAncestor(hasTestTag("library-list-pane"))

    private fun card(name: String) = hasTestTag("list-card") and hasText(name)

    private fun work(title: String) = hasTestTag("tracked-card") and hasContentDescription(title)

    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)

    private fun ComposeUiTest.openLists() {
        waitFor(entry and hasText("2"))
        onNode(entry).performClick()
        waitFor(card("Cozy"))
    }

    @Test fun theListsAreOneEntryOfTheSideListAndAPageOfCards() = runComposeUiTest(1300, 1200) {
        open(library())
        waitFor(entry and hasText("2"))
        // why: the side list tells how many lists there are and names none of them
        onNode(hasText("Cozy") and hasAnyAncestor(hasTestTag("library-list-pane"))).assertDoesNotExist()
        openLists()
        onNode(card("Cozy") and hasText("2 works")).assertExists()
        onNode(card("Films") and hasText("1 work")).assertExists()
        onNode(card("Cozy")).performClick()
        waitFor(work("Beta"))
        onNode(work("Gamma")).assertDoesNotExist()
        onNode(hasContentDescription("Back")).performClick()
        waitFor(card("Films"))
    }

    @Test fun onAPhoneBackGoesFromAListToTheListsAndThenToTheTiles() = runComposeUiTest(400, 1400) {
        open(library(), wide = false)
        openLists()
        onNode(card("Films")).performClick()
        waitFor(work("Alpha"))
        onNode(hasContentDescription("Back")).performClick()
        waitFor(card("Films"))
        onNode(hasContentDescription("Back")).performClick()
        waitFor(hasTestTag("library-tile-WORKS"))
    }

    @Test fun aNewListOpensEmptyAndStaysAmongTheOthers() = runComposeUiTest(1300, 1200) {
        open(library())
        openLists()
        onNodeWithTag("create-fab").performClick()
        onNode(hasSetTextAction()).performTextInput("To watch with Ana")
        onNode(hasText("Create")).performClick()
        waitFor(hasText("Nothing in this list yet", substring = true))
        onNode(hasContentDescription("Back")).performClick()
        waitFor(card("To watch with Ana") and hasText("0 works"))
    }

    @Test fun aPinnedListStandsUnderAHeadingOfItsOwn() = runComposeUiTest(1300, 1200) {
        val graph = library()
        open(graph)
        openLists()
        onNode(hasText("Pinned")).assertDoesNotExist()
        onNode(card("Films")).performClick()
        waitFor(work("Alpha"))
        onNodeWithTag("collection-more").performClick()
        onNode(hasText("Pin list")).performClick()
        runBlocking { graph.tracking.listMarks().first { it["Films"]?.pinned == true } }
        onNode(hasContentDescription("Back")).performClick()
        waitFor(hasText("Pinned"))
        onNode(hasText("Others")).assertExists()
        onNode(card("Films") and hasContentDescription("Pinned")).assertExists()
    }

    @Test fun theSearchFindsAListByItsName() = runComposeUiTest(1300, 1200) {
        open(library())
        openLists()
        onNodeWithTag("bar-search").performClick()
        onNode(hasSetTextAction()).performTextInput("coz")
        waitUntilDoesNotExist(card("Films"), 10_000)
        onAllNodesWithTag("list-card").assertCountEquals(1)
    }

    @Test fun aWorksMenuPicksItsListsAndMakesANewOneWithTheWorkInIt() = runComposeUiTest(1300, 1200) {
        val graph = library()
        open(graph)
        waitFor(work("Beta"))
        onNode(hasContentDescription("More options") and hasAnyAncestor(work("Beta"))).performClick()
        onNode(hasText("Add to list")).performClick()
        waitFor(hasTestTag("add-to-list"))
        onNode(isToggleable() and hasText("Cozy")).assertIsOn()
        onNode(isToggleable() and hasText("Films")).assertIsOff().performClick()
        waitFor(isToggleable() and hasText("Films") and isOn())
        onNode(isToggleable() and hasText("Cozy")).performClick()
        onNodeWithTag("add-to-list-name").performTextInput("Short")
        onNode(hasContentDescription("Create")).performClick()
        waitFor(isToggleable() and hasText("Short") and isOn())
        onNode(hasText("Done")).performClick()
        waitUntilDoesNotExist(hasTestTag("add-to-list"), 10_000)
        assertEquals(setOf("Films", "Short"), runBlocking { graph.db.tracked().get("x", "b") }?.tagList?.toSet())
    }

    @Test fun theSearchAndTheOrderAreRestoredFromTheSavedState() {
        val handle = SavedStateHandle()
        val vm = MyListsViewModel(handle)
        vm.search("coz")
        vm.sortBy(ListSort.SIZE)
        vm.creating(true)
        val again = MyListsViewModel(SavedStateHandle.createHandle(handle.savedStateProvider().saveState(), null))
        assertEquals(MyListsUiState("coz", ListSort.SIZE, creating = true), again.uiState.value)
        assertEquals("coz", again.query)
    }
}
