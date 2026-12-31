package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.movePin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Repo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowsePlace
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BrowseSourceRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyboardMode
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsRoute
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberShownEntries
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testBrowseViewModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Browse's list of sources (docs/ui.md): its rows and what they do, the pane beside the pages from an expanded window, and the chips that stand for it below. */
@OptIn(ExperimentalTestApi::class)
class BrowseSourcesTest : UiTest() {
    private val picked = mutableListOf<String?>()
    private val pins = mutableListOf<String>()
    private val moves = mutableListOf<Pair<String, Int>>()

    private val rows = SourceRows(
        listOf(SourceRow("p1", "Pinned one"), SourceRow("p2", "Pinned two"), SourceRow("p3", "Pinned three")),
        listOf(SourceRow("a", "Alpha"), SourceRow("s", "Setup", SourceTrouble.SETUP), SourceRow("f", "Failed", SourceTrouble.FAILED)),
    )

    // why: "gone" is a pin of a source that is not listed, which a move among the listed ones steps over
    private val stored = listOf("p1", "gone", "p2", "p3")

    private fun list(open: String? = null) = SourceList(rows, open, emptyMap(), stored, { picked += it }, { pins += it }, { key, by -> moves += key to by })

    private fun ComposeUiTest.show(open: String? = null) = setContent { TestHost(testGraph()) { SourceListRows(list(open), rememberLazyGridState(), PaddingValues(0.dp)) } }

    private fun SemanticsNodeInteraction.act(label: String) {
        val action = fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty().first { it.label == label }
        assertTrue(action.action())
    }

    private fun ComposeUiTest.row(key: String) = onNodeWithTag("browse-source-$key")

    @Test fun allSourcesHasTheirNumberAndARowOpensItsSource() = runComposeUiTest(400, 900) {
        show()
        onNode(hasText("All sources") and hasText("6")).assertIsSelected()
        onNodeWithText("Alpha").assertIsNotSelected()
        onNodeWithText("Alpha").performClick()
        onNodeWithText("All sources").performClick()
        assertEquals(listOf("a", null), picked)
    }

    @Test fun theOpenSourceIsTheSelectedRow() = runComposeUiTest(400, 900) {
        show(open = "a")
        row("a").assertIsSelected()
        onNodeWithText("All sources").assertIsNotSelected()
    }

    @Test fun theSourcesStandInTwoColumnsOfTiles() = runComposeUiTest(300, 900) {
        show()
        val first = row("p1").getBoundsInRoot()
        val second = row("p2").getBoundsInRoot()
        assertEquals(first.top, second.top)
        assertTrue(second.left > first.left)
        assertTrue(row("p3").getBoundsInRoot().top > first.top)
    }

    @Test fun aTileGrowsWithLargeText() = runComposeUiTest(300, 900) {
        setContent {
            TestHost(testGraph()) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    SourceListRows(list(), rememberLazyGridState(), PaddingValues(0.dp))
                }
            }
        }
        assertTrue(row("s").getBoundsInRoot().height > 100.dp)
    }

    private fun ComposeUiTest.focusedByKeyboard(): BrowseViewModel {
        val graph = testGraph()
        runBlocking { graph.install("one", "two") }
        val session = testBrowseViewModel(graph)
        val keyboard = KeyboardMode()
        setContent {
            TestHost(graph) {
                keyboard.Capture()
                BrowseScreen(session, onView = {}) {}
            }
        }
        await("browse-sources-chip")
        runOnIdle { keyboard.use() }
        onNode(hasSetTextAction()).requestFocus()
        waitForIdle()
        onAllNodes(hasSetTextAction()).assertCountEquals(1)
        return session
    }

    @Test fun typingInTheFocusedFieldOpensTheSearchAndKeepsTheOrder() = runComposeUiTest(400, 900) {
        val session = focusedByKeyboard()
        onNode(hasSetTextAction()).performTextInput("c")
        waitForIdle()
        onAllNodes(hasSetTextAction()).assertCountEquals(2)
        onAllNodes(hasSetTextAction()).onLast().performTextInput("ats")
        waitForIdle()
        assertEquals("cats", session.field.query)
    }

    @Test fun whatTheAppMakesOfTheTypedTextShowsInTheField() = runComposeUiTest(400, 900) {
        val session = focusedByKeyboard()
        onNode(hasSetTextAction()).performKeyInput { pressKey(Key.DirectionDown) }
        waitForIdle()
        onAllNodes(hasSetTextAction()).onLast().performTextInput(" ")
        waitForIdle()
        onAllNodes(hasSetTextAction()).onLast().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
        onAllNodes(hasSetTextAction()).onLast().performTextInput("cats")
        waitForIdle()
        assertEquals("cats", session.field.query)
    }

    @Test fun downInTheFocusedFieldOpensTheSearch() = runComposeUiTest(400, 900) {
        focusedByKeyboard()
        onNode(hasSetTextAction()).performKeyInput { pressKey(Key.DirectionDown) }
        waitForIdle()
        onAllNodes(hasSetTextAction()).assertCountEquals(2)
    }

    @Test fun focusAloneDoesNotOpenTheSearch() = runComposeUiTest(400, 900) {
        val graph = testGraph()
        runBlocking { graph.install("one", "two") }
        val session = testBrowseViewModel(graph)
        setContent { TestHost(graph) { BrowseScreen(session, onView = {}) {} } }
        await("browse-sources-chip")
        onNode(hasSetTextAction()).requestFocus()
        waitForIdle()
        onAllNodes(hasSetTextAction()).assertCountEquals(1)
    }

    @Test fun aTapOpensTheSearch() = runComposeUiTest(400, 900) {
        val graph = testGraph()
        runBlocking { graph.install("one", "two") }
        val session = testBrowseViewModel(graph)
        setContent { TestHost(graph) { BrowseScreen(session, onView = {}) {} } }
        await("browse-sources-chip")
        onNode(hasSetTextAction()).performTouchInput { click() }
        waitForIdle()
        onAllNodes(hasSetTextAction()).assertCountEquals(2)
    }

    @Test fun aRowSaysWhyItsSourceShowsNothing() = runComposeUiTest(400, 900) {
        show()
        onNode(hasText("Setup") and hasText("Needs setup")).assertExists()
        onNode(hasText("Failed") and hasText("Could not load")).assertExists()
    }

    @Test fun everyRowIsATargetOfItsOwn() = runComposeUiTest(400, 900) {
        show()
        for (key in listOf("p1", "a", "s", "f")) assertTrue(row(key).getBoundsInRoot().height >= 48.dp, key)
    }

    @Test fun aRowPinsUnpinsAndMovesFromItsActionsAndTheKeyboard() = runComposeUiTest(400, 900) {
        val keyboard = KeyboardMode()
        setContent {
            TestHost(testGraph()) {
                keyboard.Capture()
                SourceListRows(list(), rememberLazyGridState(), PaddingValues(0.dp))
            }
        }
        row("a").act("Pin source")
        row("p1").act("Unpin source")
        assertEquals(listOf("a", "p1"), pins)
        row("p1").act("Move down")
        runOnIdle { keyboard.use() }
        row("p3").requestFocus()
        row("p3").performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionUp) } }
        // why: of two neighbours, either one's move is the same swap
        assertEquals(listOf(listOf("gone", "p2", "p1", "p3"), listOf("p1", "gone", "p3", "p2")), moves.map { (key, by) -> stored.movePin(key, by) })
    }

    @Test fun aLongPressDragsAPinnedRowOntoAnother() = runComposeUiTest(400, 900) {
        show()
        val step = with(density) { (row("p2").getBoundsInRoot().left - row("p1").getBoundsInRoot().left).toPx() }
        row("p1").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(step, 0f))
            up()
        }
        waitForIdle()
        assertEquals(listOf("p1" to 2), moves)
        assertEquals(emptyList(), picked)
    }

    @Test fun belowExpandedAChipOpensTheListInASheet() = runComposeUiTest(400, 900) {
        setContent { TestHost(testGraph()) { SourcesChip(list(), "All sources") } }
        onNodeWithTag("browse-sources").assertDoesNotExist()
        onNodeWithTag("browse-sources-chip").performClick()
        waitForIdle()
        onNodeWithText("Alpha").performClick()
        waitForIdle()
        assertEquals(listOf<String?>("a"), picked)
        onNodeWithTag("browse-sources").assertDoesNotExist()
    }

    @Test fun belowExpandedAnotherChipPicksTheType() = runComposeUiTest(400, 900) {
        val types = mutableListOf<ContentType>()
        setContent { TestHost(testGraph()) { BrowseTypeChip(listOf(ContentType.VIDEO, ContentType.COMIC), ContentType.COMIC) { types += it } } }
        onNodeWithText("Comics").performClick()
        onNodeWithText("Videos").performClick()
        assertEquals(listOf(ContentType.VIDEO), types)
        onNodeWithText("Videos").assertDoesNotExist()
    }

    private suspend fun TestGraph.install(vararg ids: String, type: String = "comic", audience: String = "general") {
        db.extensions().insertRepos(listOf(Repo("https://repo.test/index.json", "")))
        for (id in ids) {
            val manifest = """{"id":"$id","name":"Source $id","version":"1.0.0","minApi":"2.0.0","audience":"$audience","domains":[],"capabilities":["search","feed"],"types":["$type"]}"""
            db.extensions().upsertInstalled(InstalledExtension(id, "https://repo.test/index.json", "Source $id", "1.0.0", manifest, "", ""))
        }
    }

    private fun ComposeUiTest.await(tag: String) = waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }

    @Test fun belowExpandedBrowseHasNoPane() = runComposeUiTest(400, 900) {
        val graph = testGraph()
        runBlocking { graph.install("one", "two") }
        val session = testBrowseViewModel(graph)
        setContent { TestHost(graph) { BrowseScreen(session, onView = {}) {} } }
        await("browse-sources-chip")
        onNodeWithTag("browse-sources").assertDoesNotExist()
    }

    @Test fun searchingInAllSourcesAsksTheOnesOfOtherTypesToo() = runComposeUiTest(1000, 800) {
        val graph = testGraph()
        runBlocking {
            graph.install("one")
            graph.install("two", type = "video")
        }
        val session = testBrowseViewModel(graph)
        setContent { TestHost(graph, shell = testShell(rail = true)) { BrowseScreen(session, onView = {}) {} } }
        await("browse-sources-chip")
        onNodeWithContentDescription("Search").performClick()
        waitForIdle()
        onAllNodes(hasSetTextAction()).onLast().performTextInput("cats")
        waitForIdle()
        // why: the sources of the test do not run, so each round names the ones it asked in its failures
        val rounds = mutableListOf<Set<String>>()
        val listening = CoroutineScope(UnconfinedTestDispatcher()).launch { session.field.search.state.collect { s -> if (!s.loading && s.failedCauses.isNotEmpty()) rounds += s.failedCauses.keys } }
        onAllNodesWithText("All sources").onLast().performClick()
        waitForIdle()
        listening.cancel()
        assertEquals("cats", session.field.submitted)
        assertTrue(session.field.widened)
        assertEquals(listOf(setOf("one", "two")), rounds.toList(), "each source is asked once, in one round")
    }

    @Test fun thePaneStaysWhileTheSourcesPageOpensBesideIt() = runComposeUiTest(1000, 800) {
        val graph = testGraph()
        runBlocking { graph.install("one", "two") }
        val session = testBrowseViewModel(graph)
        val state = NavState().apply { switchTo(BrowseRoute) }
        setContent {
            TestHost(graph, shell = testShell(rail = true, stack = state)) {
                val scene = remember { BrowseSceneStrategy(twoPanes = true, session, reduceMotion = true) }
                val pages = rememberShownEntries(state) { key ->
                    NavEntry(key, metadata = if (key is BrowseSourceRoute) browsePage(key.source) else BrowseHomePage.takeIf { key == BrowseRoute }.orEmpty()) { Text("Page of $it") }
                }
                NavDisplay(entries = pages, onBack = state::pop, sceneStrategies = listOf(scene))
            }
        }
        await("browse-source-two")
        onNodeWithText("Page of $BrowseRoute").assertExists()
        row("two").performClick()
        waitForIdle()
        assertEquals<NavKey>(BrowseSourceRoute("two"), state.top)
        row("two").assertIsSelected()
        onNodeWithText("Page of ${BrowseSourceRoute("two")}").assertExists()
        onNodeWithText("Page of $BrowseRoute").assertDoesNotExist()
        onNodeWithText("All sources").performClick()
        waitForIdle()
        onNodeWithText("Page of $BrowseRoute").assertExists()
        onNodeWithText("All sources").assertIsSelected()
    }

    @Test fun thePlusOpensWhereAnExtensionIsAdded() = runComposeUiTest(1000, 800) {
        val state = NavState()
        val graph = testGraph()
        val session = testBrowseViewModel(graph)
        setContent { TestHost(graph, shell = testShell(rail = true, stack = state)) { BrowsePanes(session, null) { Text("Page") } } }
        onNode(hasContentDescription("Add extension") and hasClickAction()).performClick()
        assertEquals<NavKey>(SettingsRoute, state.top)
    }

    @Test fun aSourcesPageIsPinnedFromItsBarAndLeavesTheWayBackToThePane() = runComposeUiTest(1000, 800) {
        val graph = testGraph()
        runBlocking { graph.install("one", "two") }
        val session = testBrowseViewModel(graph)
        var beside by mutableStateOf(true)
        setContent {
            TestHost(graph, shell = testShell(rail = true)) {
                if (beside) BrowsePanes(session, "one") { BrowseSourceScreen(session, BrowseSourceRoute("one"), {}, {}) } else BrowseSourceScreen(session, BrowseSourceRoute("one"), {}, {})
            }
        }
        await("browse-source-one")
        onNode(hasContentDescription("Back")).assertDoesNotExist()
        onNode(hasText("Source one") and !hasAnyAncestor(hasTestTag("browse-sources"))).assertExists()
        onNode(hasContentDescription("Pin source") and hasClickAction()).performClick()
        waitUntil(timeoutMillis = 5_000) { session.uiState.value.sourcePins == listOf("one") }
        waitForIdle()
        row("one").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Pinned"))
        beside = false
        waitForIdle()
        onNode(hasContentDescription("Back") and hasClickAction()).assertExists()
        onNodeWithTag("browse-sources-chip").assertExists()
    }

    private fun ComposeUiTest.sourcePage(graph: TestGraph, key: String): BrowseViewModel {
        val session = testBrowseViewModel(graph)
        setContent { TestHost(graph) { BrowseSourceScreen(session, BrowseSourceRoute(key), {}, {}) } }
        await("browse-sources-chip")
        return session
    }

    private fun TestGraph.sfw(): Boolean = runBlocking { prefs.pref(SfwModePref).first() }

    @Test fun aSourcesPageTurnsSfwModeOnFromItsMenuAndOffFromTheEye() = runComposeUiTest(400, 900) {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
            graph.install("one")
        }
        sourcePage(graph, "one")
        onNodeWithTag("sfw-toggle").assertDoesNotExist()
        onNodeWithContentDescription("More options").performClick()
        await("sfw-item")
        onNodeWithTag("sfw-item").performClick()
        await("sfw-toggle")
        assertTrue(graph.sfw())
        onNodeWithTag("sfw-toggle").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("sfw-toggle").fetchSemanticsNodes().isEmpty() }
        assertFalse(graph.sfw())
    }

    @Test fun anAdultSourcesPageSaysThatSfwModeHidesItAndTurnsItOff() = runComposeUiTest(400, 900) {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
            graph.prefs.set(SfwModePref, true)
            graph.install("one", audience = "adult")
        }
        sourcePage(graph, "one")
        await("gate-empty")
        onNodeWithTag("sfw-toggle").assertExists()
        // why: SFW mode is on so that nobody beside the reader sees the name
        onAllNodesWithText("one", substring = true).assertCountEquals(0)
        onNodeWithText("Turn off SFW mode").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Source one").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("gate-empty").assertDoesNotExist()
        assertFalse(graph.sfw())
    }

    @Test fun turningSfwModeOnFromAnAdultSourcesPageHidesItsSearchToo() = runComposeUiTest(400, 900) {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA)
            graph.install("one", audience = "adult")
        }
        val session = sourcePage(graph, "one")
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Source one").fetchSemanticsNodes().isNotEmpty() }
        runOnIdle { session.field.submit("cats", BrowsePlace.Source("one")) }
        waitUntil(timeoutMillis = 5_000) { session.field.search.state.value.failedCauses.isNotEmpty() }
        onNodeWithContentDescription("More options").performClick()
        await("sfw-item")
        onNodeWithTag("sfw-item").performClick()
        await("gate-empty")
        onAllNodesWithText("one", substring = true).assertCountEquals(0)
    }

    @Test fun theAgeLimitIsNamedWhenItHidesTheSource() = runComposeUiTest(400, 900) {
        val graph = testGraph()
        runBlocking {
            graph.prefs.set(MaxContentRatingPref, ContentRating.SAFE)
            graph.prefs.set(SfwModePref, true)
            graph.install("one", audience = "adult")
        }
        sourcePage(graph, "one")
        await("gate-empty")
        onNodeWithText("Age rating settings").assertExists()
        onNodeWithText("Turn off SFW mode").assertDoesNotExist()
    }

    @Test fun aSourceThatIsNotInstalledShowsNothingInsteadOfLoading() = runComposeUiTest(400, 900) {
        val graph = testGraph()
        runBlocking { graph.install("one") }
        sourcePage(graph, "gone")
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Nothing here right now").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun aSectionPickedFromTheMoreMenuShowsAndClosesTheMenu() = runComposeUiTest(400, 900) {
        val sections = (1..7).map { CatalogSection("$it", "Section $it", null) }
        var shown by mutableStateOf(sections.first())
        setContent { TestHost(testGraph()) { SectionChips(sections, shown, { it.title }) { shown = it } } }
        onNodeWithText("Section 7").assertDoesNotExist()
        onNode(hasContentDescription("More sections") and hasTestTag("chips-more")).performClick()
        waitForIdle()
        onNodeWithText("Section 7").performClick()
        waitForIdle()
        assertEquals("7", shown.id)
        // why: the picked one comes into the row, and the ones still waiting show only while the menu is open
        onNodeWithText("Section 7").assertIsSelected()
        onNodeWithText("Section 6").assertDoesNotExist()
    }
}
