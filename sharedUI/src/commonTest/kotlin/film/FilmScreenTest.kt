package io.gitlab.marcosfariasdev.tyba.sharedui.film

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmId
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.textDialogWidth
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** docs/library.md: a film has a page, which says what it is and how far the user is in it, plays it, saves it, and leads to the ones like it. */
@OptIn(ExperimentalTestApi::class)
class FilmScreenTest : UiTest() {
    private val played = mutableListOf<PlayItem>()
    private val opened = mutableListOf<PlayItem>()

    private fun ComposeUiTest.open(graph: TestGraph = filmGraph(), gate: ContentGate = ContentGate()): FilmViewModel {
        lateinit var viewModel: FilmViewModel
        setContent {
            viewModel = remember { testFilmViewModel(graph, harborRoute) }
            TestHost(graph, shell = testShell()) {
                CompositionLocalProvider(LocalContentGate provides gate) { FilmScreen(harborRoute, { played += it }, { opened += it }, onBack = {}, viewModel = viewModel) }
            }
        }
        waitForIdle()
        return viewModel
    }

    private fun ComposeUiTest.assertUnnamed(vararg words: String) = words.forEach { word ->
        onAllNodes(hasText(word, substring = true) or hasContentDescription(word, substring = true), useUnmergedTree = true).assertCountEquals(0)
    }

    private fun ComposeUiTest.waitFor(m: SemanticsMatcher) = waitUntilAtLeastOneExists(m, 10_000)

    private fun ComposeUiTest.click(text: String) = onAllNodes(hasText(text) and hasClickAction()).onLast().performClick()

    private fun TestGraph.row() = runBlocking { db.tracked().get(FILM_SOURCE, filmId("h")) }

    @Test fun thePageSaysWhatTheFilmIsAndPlaysIt() = runComposeUiTest(420, 2000) {
        open()
        waitFor(hasText("A mapmaker goes home."))
        onNode(hasText("Film · 2021 · 1 h 52 min")).assertExists()
        waitFor(hasText("My server", substring = true))
        click("Start watching")
        assertEquals(listOf("h" to ItemKind.WORK), played.map { it.itemId to it.kind })
        assertEquals(0, opened.size)
    }

    @Test fun aFilmBegunGoesOnWhereItStopped() = runComposeUiTest(420, 2000) {
        val graph = filmGraph()
        runBlocking { graph.history.recordProgress(harborRoute.item(), 2_480_000, 6_720_000, live = false) }
        open(graph)
        waitFor(hasText("Continue · 41:20") and hasClickAction())
        waitFor(hasText("1 h 10 min left", substring = true))
    }

    @Test fun aFinishedFilmIsWatchedAgain() = runComposeUiTest(420, 2000) {
        val graph = filmGraph()
        runBlocking { graph.history.markWatched(harborRoute.item()) }
        open(graph)
        waitFor(hasText("Watch again") and hasClickAction())
        onNode(hasText(" left", substring = true)).assertDoesNotExist()
    }

    @Test fun aSourceThatFailsLeavesThePageWithWhatItsCardKnew() = runComposeUiTest(420, 2000) {
        open(filmGraph("""globalThis.extension = { async detail() { throw new Error("down"); } };"""))
        waitFor(hasText("Could not load the film", substring = true))
        onNode(hasText("Harbor") and hasTestTag("detail-title")).assertExists()
        click("Start watching")
        assertEquals(listOf("h"), played.map { it.itemId })
    }

    @Test fun savingPutsItInTheLibraryAndRemovingTakesItOut() = runComposeUiTest(textDialogWidth, 2000) {
        val graph = filmGraph()
        open(graph)
        waitFor(hasText("Add to library") and hasClickAction() and isEnabled())
        click("Add to library")
        waitFor(hasTestTag("tracking-dialog"))
        assertNull(graph.row(), "opening the editor saves nothing")
        click("Save")
        waitUntilDoesNotExist(hasTestTag("tracking-dialog"), 10_000)
        waitFor(hasText("Plan to watch") and hasClickAction())
        assertEquals(TrackStatus.PLANNED, graph.row()?.status)
        click("Plan to watch")
        waitFor(hasText("Remove from library") and hasClickAction())
        click("Remove from library")
        waitFor(hasText("Remove Harbor from your library?"))
        click("Remove from library")
        waitFor(hasText("Add to library") and hasClickAction())
        waitUntilDoesNotExist(hasTestTag("tracking-dialog"), 10_000)
        assertNull(graph.row())
    }

    @Test fun theCardOfASimilarFilmOpensIt() = runComposeUiTest(420, 2000) {
        open()
        val card = hasContentDescription("Under Snow", substring = true) and hasAnyAncestor(hasTestTag("film-similar"))
        waitFor(card)
        onNode(card and hasContentDescription("2017 · 2 h 11 min", substring = true)).performClick()
        assertEquals(listOf("u" to ItemKind.WORK), opened.map { it.itemId to it.kind })
        assertEquals(0, played.size)
    }

    @Test fun aBlurredPageNamesNothing() = runComposeUiTest(420, 2000) {
        val viewModel = open(gate = ContentGate(sfwMode = true, style = SfwStyle.BLUR, adultSources = setOf(FILM_SOURCE)))
        waitUntil(timeoutMillis = 10_000) { viewModel.uiState.value.detail != null }
        waitForIdle()
        onNode(hasText("Add to library") and hasClickAction()).assertExists()
        assertUnnamed("Harbor", "mapmaker", "Under Snow", "Mystery")
    }

    @Test fun aFilmThatTurnsOutToBeHiddenTakesItsEditorWithIt() = runComposeUiTest(textDialogWidth, 2000) {
        val viewModel = open(filmGraph(ADULT_FILM), ContentGate(sfwMode = true, style = SfwStyle.HIDE))
        viewModel.show(FilmDialog.EDIT)
        waitUntil(timeoutMillis = 10_000) { viewModel.uiState.value.let { it.detail != null && it.editing != null } }
        waitForIdle()
        onNode(hasTestTag("tracking-dialog")).assertDoesNotExist()
        assertUnnamed("Harbor", "mapmaker")
    }
}
