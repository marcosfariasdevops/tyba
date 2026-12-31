package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** docs/ui.md, "Detail pages": the layout, the actions, the facts and the content gate every detail screen gets from [DetailPage]. */
@OptIn(ExperimentalTestApi::class)
class DetailPageTest : UiTest() {
    private val calls = DetailCalls()

    @Composable
    private fun Page(model: DetailModel, contents: DetailContents?) = DetailPage(model, "t", calls.on("sfw off"), { bar ->
        // why: as tall with actions as without, as an app bar is, since a page keeps its row under it across a resize
        Row(Modifier.height(48.dp)) {
            Text(bar.title, Modifier.testTag("bar"), maxLines = 1)
            bar.actions()
        }
    }, contents = contents)

    private fun ComposeUiTest.show(contents: DetailContents? = rows(), gate: ContentGate = ContentGate(), fontScale: Float = 1f, model: (LinkEvents) -> DetailModel) {
        val graph = testGraph()
        setContent {
            TestHost(graph) {
                val shown = remember { model(testLinkEvents(graph)) }
                CompositionLocalProvider(LocalContentGate provides gate, LocalDensity provides Density(1f, fontScale)) { Page(shown, contents) }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.count(text: String) = onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun actions(actions: DetailActions, progress: DetailProgress? = null) = DetailModel(sparseDetail().identity, actions, progress)

    @Test fun onACompactPageTheContentsShowFirstAndAboutIsATabAway() = runComposeUiTest(420, 1000) {
        show { richDetail(it, calls) }
        onNodeWithTag("detail-title").assertTextEquals(RICH_TITLE)
        onNodeWithTag("detail-tab-contents").assertIsSelected()
        onNodeWithText("Row 1").assertExists()
        onNodeWithTag("detail-synopsis").assertDoesNotExist()
        onNodeWithTag("detail-tab-about").performClick()
        waitForIdle()
        onNodeWithTag("detail-tab-about").assertIsSelected()
        onNodeWithTag("detail-synopsis").assertExists()
        onNodeWithText("Row 1").assertDoesNotExist()
    }

    @Test fun onAnExpandedPageHeaderAndAboutAreTheSupportingPaneWithNoTabs() = runComposeUiTest(1300, 900) {
        show { richDetail(it, calls) }
        onNodeWithTag("t-header-pane").assertExists()
        onNodeWithTag("t-main-pane").assertExists()
        onNodeWithTag("detail-tab-about").assertDoesNotExist()
        onNode(hasTestTag("detail-header") and hasAnyAncestor(hasTestTag("t-header-pane"))).assertExists()
        onNode(hasTestTag("detail-synopsis") and hasAnyAncestor(hasTestTag("t-header-pane"))).assertExists()
        onNode(hasText("Row 1") and hasAnyAncestor(hasTestTag("t-main-pane"))).assertExists()
        onAllNodesWithTag("detail-header").assertCountEquals(1)
    }

    @Test fun thePanesAboutFollowsTheWidthItIsDraggedTo() = runComposeUiTest(1300, 900) {
        show { richDetail(it, calls) }
        onNodeWithTag("t-pane-handle").performTouchInput {
            down(center)
            moveBy(Offset(-300f, 0f))
            up()
        }
        waitForIdle()
        val pane = onNodeWithTag("t-header-pane").getUnclippedBoundsInRoot()
        val about = onNodeWithTag("detail-about").getUnclippedBoundsInRoot()
        assertTrue(pane.right - pane.left > 600.dp, "the handle did not widen the pane")
        assertEquals((pane.right - pane.left - 16.dp).value, (about.right - about.left).value, 1f)
    }

    @Test fun withCoverColoursOffNoBackdropIsDrawn() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        var colours by mutableStateOf(true)
        setContent {
            TestHost(graph) {
                val model = remember { richDetail(testLinkEvents(graph), calls) }
                CompositionLocalProvider(LocalCoverColours provides colours) { Page(model, rows()) }
            }
        }
        waitForIdle()
        onAllNodesWithTag("detail-backdrop").assertCountEquals(1)
        colours = false
        waitForIdle()
        onAllNodesWithTag("detail-backdrop").assertCountEquals(0)
    }

    @Test fun theSupportingPaneIsCards() = runComposeUiTest(1300, 900) {
        show { richDetail(it, calls) }
        listOf("detail-header-card", "detail-about-card", "detail-facts-card").forEach {
            onNode(hasTestTag(it) and hasAnyAncestor(hasTestTag("t-header-pane"))).assertExists()
        }
    }

    @Test fun oneColumnHasNoCards() = runComposeUiTest(420, 2000) {
        show(contents = null) { richDetail(it, calls) }
        listOf("detail-header-card", "detail-about-card", "detail-facts-card").forEach { onNodeWithTag(it).assertDoesNotExist() }
    }

    @Test fun aLongSynopsisInThePaneIsCollapsedUntilAsked() = runComposeUiTest(1300, 900) {
        show {
            val synopsis = DetailSynopsis("A lamplighter walks the harbor at night. ".repeat(30), LinkContext("t.ext"), it, NoMenu) {}
            DetailModel(sparseDetail().identity, about = DetailAbout(synopsis = synopsis))
        }
        onNodeWithText("Show more").performClick()
        waitForIdle()
        onNodeWithText("Show less").assertExists()
    }

    @Test fun anExpandedSynopsisCanStillBeCollapsedAfterThePageIsRestored() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        var shown by mutableStateOf(true)
        setContent {
            TestHost(graph) {
                val kept = rememberSaveableStateHolder()
                val events = remember { testLinkEvents(graph) }
                if (shown) {
                    kept.SaveableStateProvider("page") {
                        val synopsis = DetailSynopsis("A lamplighter walks the harbor at night. ".repeat(30), LinkContext("t.ext"), events, NoMenu) {}
                        Page(DetailModel(sparseDetail().identity, about = DetailAbout(synopsis = synopsis)), rows())
                    }
                }
            }
        }
        waitForIdle()
        onNodeWithText("Show more").performClick()
        waitForIdle()
        shown = false
        waitForIdle()
        shown = true
        waitForIdle()
        onNodeWithText("Show less").assertExists()
    }

    @Test fun aMediumPageIsOneColumnWithTabs() = runComposeUiTest(700, 1000) {
        show { richDetail(it, calls) }
        onNodeWithTag("t-header-pane").assertDoesNotExist()
        onNodeWithTag("detail-tab-about").assertExists()
    }

    @Test fun anObjectWithNoContentsHasNoTabsAndOneColumnAtEveryWidth() = runComposeUiTest(1300, 2000) {
        show(contents = null) { richDetail(it, calls) }
        onNodeWithTag("detail-tab-about").assertDoesNotExist()
        onNodeWithTag("t-header-pane").assertDoesNotExist()
        onNodeWithTag("detail-synopsis").assertExists()
    }

    @Test fun anObjectWithNoAboutHasNoTabs() = runComposeUiTest(420, 1000) {
        show { sparseDetail() }
        onNodeWithTag("detail-tab-contents").assertDoesNotExist()
        onNodeWithText("Row 1").assertExists()
    }

    @Test fun whatIsNotKnownIsNotDrawn() = runComposeUiTest(420, 2000) {
        show(contents = null) { DetailModel(sparseDetail().identity, about = DetailAbout()) }
        listOf("detail-primary", "detail-actions", "detail-progress", "detail-banner", "detail-synopsis").forEach { onNodeWithTag(it).assertDoesNotExist() }
        listOf("Year", "Creator", "Status", "Source", "Content rating", "Details", "Genres", "My lists", "Your library entry", "Unavailable").forEach { assertEquals(0, count(it), it) }
    }

    /** Shows a page [from] wide and returns the way to give it another width. */
    private fun ComposeUiTest.resizable(from: Int, contents: DetailContents = rows(100)): (Int) -> Unit {
        val graph = testGraph()
        var width by mutableIntStateOf(from)
        setContent {
            TestHost(graph) {
                val model = remember { richDetail(testLinkEvents(graph), calls) }
                Box(Modifier.width(width.dp).fillMaxHeight()) { Page(model, contents) }
            }
        }
        waitForIdle()
        return {
            width = it
            waitForIdle()
        }
    }

    private fun ComposeUiTest.topOf(text: String) = onNodeWithText(text).getUnclippedBoundsInRoot().top.value

    private val contentsGrid = hasScrollToIndexAction()

    @Test fun thePickedTabComesBackAfterAResizeThroughExpanded() = runComposeUiTest(1300, 1000) {
        val resize = resizable(420)
        onNodeWithTag("detail-tab-about").performClick()
        resize(1300)
        onNodeWithText("Row 1").assertExists()
        onNodeWithTag("detail-synopsis").assertExists()
        resize(420)
        onNodeWithTag("detail-tab-about").assertIsSelected()
        onNodeWithTag("detail-synopsis").assertExists()
    }

    @Test fun aPageNarrowedFromTheStartOfItsContentsShowsItsHeader() = runComposeUiTest(1300, 1000) {
        val resize = resizable(1300)
        resize(420)
        onNodeWithTag("detail-title").assertIsDisplayed()
        onNodeWithTag("detail-primary").assertIsDisplayed()
        onNodeWithTag("detail-tab-contents").assertIsDisplayed()
        onNodeWithTag("bar").assertTextEquals("")
    }

    @Test fun aPageWidenedFromAHalfScrolledHeaderStartsItsContents() = runComposeUiTest(1300, 1000) {
        val resize = resizable(1300)
        val top = topOf("Row 1")
        resize(420)
        onNode(contentsGrid).performSemanticsAction(SemanticsActions.ScrollBy) { val _ = it(0f, 150f) }
        waitForIdle()
        resize(1300)
        assertEquals(top, topOf("Row 1"), 1f)
    }

    @Test fun aPageWidenedWithItsTabsAtTheTopStartsItsContents() = runComposeUiTest(1300, 1000) {
        val resize = resizable(1300)
        val top = topOf("Row 1")
        resize(420)
        onNode(contentsGrid).performScrollToIndex(1)
        waitForIdle()
        resize(1300)
        assertEquals(top, topOf("Row 1"), 1f)
    }

    @Test fun contentsScrolledPastTheirStartKeepTheirRowAcrossAResize() = runComposeUiTest(1300, 1000) {
        val resize = resizable(1300)
        val top = topOf("Row 1")
        onNode(contentsGrid).performScrollToIndex(40)
        waitForIdle()
        resize(420)
        assertEquals(top, topOf("Row 41"), 1f)
        resize(1300)
        assertEquals(top, topOf("Row 41"), 1f)
    }

    @Test fun contentsScrolledUnderAPickedAboutKeepTheirRowAcrossAResize() = runComposeUiTest(1300, 1000) {
        val resize = resizable(420)
        onNodeWithTag("detail-tab-about").performClick()
        resize(1300)
        onNode(contentsGrid).performScrollToIndex(40)
        waitForIdle()
        val top = topOf("Row 41")
        resize(420)
        onNodeWithTag("detail-tab-about").assertIsSelected()
        onNodeWithText("Row 41").assertDoesNotExist()
        resize(1300)
        assertEquals(top, topOf("Row 41"), 1f)
    }

    private fun sections(vararg all: DetailSection) = DetailSections(all.toList(), all.first().key) { calls.made += "section $it" }

    private fun twoSections() = sections(DetailSection("videos", "Videos"), DetailSection("live", "Live", description = "Live, on Fixture Comics"))

    @Test fun contentsWithTabsOfTheirOwnShareOneRowWithAbout() = runComposeUiTest(420, 1000) {
        show(rows(sections = twoSections())) { richDetail(it, calls) }
        onNodeWithTag("detail-tab-contents").assertDoesNotExist()
        onAllNodesWithTag("detail-section").assertCountEquals(2)
        onAllNodesWithTag("detail-section")[0].assertIsSelected()
        onNodeWithTag("detail-tab-about").performClick()
        waitForIdle()
        onNodeWithTag("detail-tab-about").assertIsSelected()
        onNodeWithTag("detail-synopsis").assertExists()
        onAllNodesWithTag("detail-section")[1].performClick()
        waitForIdle()
        assertEquals(listOf("section live"), calls.made)
        onNodeWithTag("detail-synopsis").assertDoesNotExist()
        onNodeWithText("Row 1").assertExists()
    }

    @Test fun fromExpandedTheContentsKeepTheirOwnTabsAndNoAboutTab() = runComposeUiTest(1300, 900) {
        show(rows(sections = twoSections())) { richDetail(it, calls) }
        onAllNodes(hasTestTag("detail-section") and hasAnyAncestor(hasTestTag("t-main-pane"))).assertCountEquals(2)
        onNodeWithTag("detail-tab-about").assertDoesNotExist()
        onNode(hasTestTag("detail-synopsis") and hasAnyAncestor(hasTestTag("t-header-pane"))).assertExists()
    }

    @Test fun aSectionWithADescriptionIsReadByItAlone() = runComposeUiTest(420, 1000) {
        show(rows(sections = twoSections())) { richDetail(it, calls) }
        onNodeWithContentDescription("Live, on Fixture Comics").assertExists()
        onNodeWithText("Live").assertDoesNotExist()
    }

    @Test fun aSingleSectionOnlyNamesTheContentsTab() = runComposeUiTest(420, 1000) {
        show(rows(sections = sections(DetailSection("videos", "Videos")))) { richDetail(it, calls) }
        onNodeWithTag("detail-section").assertDoesNotExist()
        onNodeWithTag("detail-tab-contents").assertTextEquals("Videos")
    }

    @Test fun aSingleSectionWithNoAboutNeedsNoTabs() = runComposeUiTest(420, 1000) {
        show(rows(sections = sections(DetailSection("videos", "Videos")))) { sparseDetail() }
        onNodeWithTag("detail-tab-contents").assertDoesNotExist()
        onNodeWithTag("detail-section").assertDoesNotExist()
        onNodeWithText("Row 1").assertExists()
    }

    @Test fun contentsWithTabsOfTheirOwnKeepTheirRowAcrossAResize() = runComposeUiTest(1300, 1000) {
        val resize = resizable(1300, rows(100, sections = twoSections()))
        onNode(contentsGrid).performScrollToIndex(40)
        waitForIdle()
        // why: the tabs hold still over the rows at both widths, so the row under them is the one that stays
        val top = topOf("Row 41")
        resize(420)
        assertEquals(top, topOf("Row 41"), 1f)
        resize(1300)
        assertEquals(top, topOf("Row 41"), 1f)
    }

    /** Leaves a page [from] wide with item [index] of its contents at the top, comes back to it [to] wide and expects the same row there. */
    // why: Compose's StateRestorationTester is not implemented on Skiko, so the test saves through a registry of its own (NavStateTest)
    // why: [whileLoading] scrolls the loading rows, which picks another place, so the row is not where the page goes back to
    private fun ComposeUiTest.leftAndRestored(from: Int, to: Int, index: Int, loading: Boolean = false, whileLoading: (() -> Unit)? = null) {
        val graph = testGraph()
        var saved: Map<String, List<Any?>> = emptyMap()
        var showing by mutableStateOf(true)
        var width by mutableIntStateOf(from)
        var contents by mutableStateOf(rows(100))
        lateinit var registry: SaveableStateRegistry
        setContent {
            TestHost(graph) {
                val model = remember { richDetail(testLinkEvents(graph), calls) }
                Box(Modifier.width(width.dp).fillMaxHeight()) {
                    if (showing) {
                        registry = remember { SaveableStateRegistry(saved) { true } }
                        CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { Page(model, contents) }
                    }
                }
            }
        }
        waitForIdle()
        onNode(contentsGrid).performScrollToIndex(index)
        waitForIdle()
        val top = topOf("Row 41")
        runOnIdle {
            saved = registry.performSave()
            showing = false
        }
        runOnIdle {
            width = to
            if (loading) contents = rows(if (whileLoading == null) 3 else 30, loading = true)
            showing = true
        }
        waitForIdle()
        if (loading) {
            onNodeWithText("Row 41").assertDoesNotExist()
            whileLoading?.invoke()
            waitForIdle()
            runOnIdle { contents = rows(100) }
            waitForIdle()
        }
        if (whileLoading != null) {
            onNodeWithText("Row 41").assertDoesNotExist()
            return
        }
        assertEquals(top, topOf("Row 41"), 1f)
    }

    @Test fun aPageSavedWideAndRestoredNarrowKeepsItsRow() = runComposeUiTest(1300, 1000) { leftAndRestored(from = 1300, to = 420, index = 40) }

    @Test fun aPageSavedNarrowAndRestoredWideKeepsItsRow() = runComposeUiTest(1300, 1000) { leftAndRestored(from = 420, to = 1300, index = 42) }

    @Test fun aPageRestoredWhileItsContentsLoadReturnsToItsRow() = runComposeUiTest(1300, 1000) { leftAndRestored(from = 420, to = 420, index = 42, loading = true) }

    @Test fun aPageScrolledWhileItsContentsLoadStaysWhereItWasScrolledTo() = runComposeUiTest(1300, 1000) {
        leftAndRestored(from = 420, to = 420, index = 42, loading = true) {
            onNode(contentsGrid).performSemanticsAction(SemanticsActions.ScrollBy) { val _ = it(0f, -300f) }
        }
    }

    @Test fun theBarTakesTheTitleOnceThePanesHeaderIsScrolledAway() = runComposeUiTest(1300, 500) {
        val resize = resizable(1300)
        onNode(contentsGrid).performScrollToIndex(20)
        waitForIdle()
        onNodeWithTag("bar").assertTextEquals("")
        onNodeWithText("Score 8 of 10").performScrollTo()
        waitForIdle()
        onNodeWithTag("bar").assertTextEquals(RICH_TITLE)
        resize(420)
        resize(1300)
        onNodeWithTag("bar").assertTextEquals(RICH_TITLE)
    }

    @Test fun theBarHasNoTitleWhileTheLastOfThePanesHeaderShows() = runComposeUiTest(1300, 500) {
        show { richDetail(it, calls) }
        val pane = onNodeWithTag("t-header-pane").getUnclippedBoundsInRoot()
        val left = (onNodeWithTag("detail-header").getUnclippedBoundsInRoot().bottom - pane.top).value
        val scroll = onNode(hasScrollAction() and (hasTestTag("t-header-pane") or hasAnyAncestor(hasTestTag("t-header-pane"))))
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { val _ = it(0f, left - 2f) }
        waitForIdle()
        onNodeWithTag("bar").assertTextEquals("")
        scroll.performSemanticsAction(SemanticsActions.ScrollBy) { val _ = it(0f, 20f) }
        waitForIdle()
        onNodeWithTag("bar").assertTextEquals(RICH_TITLE)
    }

    @Test fun aBarWithNoTitleLeavesNoUnnamedHeading() = runComposeUiTest(420, 1000) {
        val graph = testGraph()
        setContent {
            TestHost(graph) {
                val model = remember { richDetail(testLinkEvents(graph), calls) }
                DetailPage(model, "t", {}, { AppBar(it.title, onBack = {}, container = it.container) }, contents = rows())
            }
        }
        waitForIdle()
        onAllNodes(isHeading() and hasTextExactly(""), useUnmergedTree = true).assertCountEquals(0)
        onNode(contentsGrid).performScrollToIndex(20)
        waitForIdle()
        onNode(isHeading() and hasText(RICH_TITLE), useUnmergedTree = true).assertExists()
    }

    @Test fun theBarTakesTheTitleOnlyOnceTheHeaderIsScrolledAway() = runComposeUiTest(420, 900) {
        show { richDetail(it, calls) }
        onNodeWithTag("bar").assertTextEquals("")
        onNode(contentsGrid).performScrollToIndex(20)
        waitForIdle()
        onNodeWithTag("bar").assertTextEquals(RICH_TITLE)
    }

    @Test fun thePrimaryActionNamesItsEntryAndWhereItResumes() = runComposeUiTest(420, 1000) {
        show { richDetail(it, calls) }
        onNodeWithTag("detail-primary").assertTextEquals("Continue · Ch. 4, 12:30").performClick()
        assertEquals(listOf("primary"), calls.made)
    }

    @Test fun aPrimaryActionCanNameItselfForMixedContents() = runComposeUiTest(420, 1000) {
        show { actions(DetailActions(DetailPrimary.Ready(DetailStep.OPEN, type = null, label = "Play all", onClick = calls.on("primary")))) }
        onNodeWithTag("detail-primary").assertTextEquals("Play all").performClick()
        assertEquals(listOf("primary"), calls.made)
    }

    @Test fun aFailedPrimaryActionSaysWhyAndTriesAgain() = runComposeUiTest(420, 1000) {
        show { actions(DetailActions(DetailPrimary.Failed("The source did not answer.", calls.on("retry")))) }
        onNodeWithText("The source did not answer.").assertExists()
        onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), calls.made)
    }

    @Test fun anUnavailableObjectHasNoButtonToPlayIt() = runComposeUiTest(420, 1000) {
        show(contents = null) { actions(DetailActions(DetailPrimary.Unavailable("Private video"))) }
        onNodeWithText("Unavailable: Private video").assertExists()
        onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test fun aLoadingPrimaryActionCannotBePressed() = runComposeUiTest(420, 1000) {
        show { actions(DetailActions(DetailPrimary.Loading)) }
        onNodeWithTag("detail-primary").assertIsNotEnabled()
    }

    @Test fun saveFollowAndTheBellAreIndependent() = runComposeUiTest(420, 1000) {
        show { richDetail(it, calls) }
        onNodeWithTag("detail-save").performClick()
        assertEquals(listOf("save"), calls.made)
        onNodeWithTag("detail-follow").assertIsOn().performClick()
        assertEquals(listOf("save", "follow false"), calls.made)
        onNodeWithContentDescription("Notify about uploads").assertExists()
    }

    @Test fun aSaveThatCannotRunYetIsDisabled() = runComposeUiTest(420, 1000) {
        show { actions(DetailActions(save = DetailSave(null, enabled = false, onClick = calls.on("save")))) }
        onNodeWithTag("detail-save").assertIsNotEnabled()
    }

    @Test fun theBellShowsOnlyWhileFollowed() = runComposeUiTest(420, 1000) {
        show { richDetail(it, calls, followed = false) }
        onNodeWithTag("detail-follow").assertIsOff()
        onNodeWithContentDescription("Notify about uploads").assertDoesNotExist()
    }

    private val inHeader = hasAnyAncestor(hasTestTag("detail-header"))

    private fun ComposeUiTest.thirdActionIsATile() {
        show { richDetail(it, calls) }
        onNodeWithTag("detail-secondary").assert(inHeader)
        onNode(hasTestTag("detail-more") and inHeader).assertDoesNotExist()
        onNodeWithContentDescription("Download chapters").performClick()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        // why: the tile is the one place, so the menu does not repeat it
        onAllNodesWithText("Download chapters").assertCountEquals(1)
        onNodeWithText("Change cover").performClick()
        assertEquals(listOf("download", "change cover"), calls.made)
    }

    @Test fun inOneColumnTheActionsAreTilesAndTheBarHasTheOverflow() = runComposeUiTest(420, 1000) { thirdActionIsATile() }

    @Test fun aMediumPageHasTheSameTilesAsAPhone() = runComposeUiTest(700, 1000) { thirdActionIsATile() }

    @Test fun aSupportingPaneKeepsEveryActionInItsHeader() = runComposeUiTest(1300, 900) {
        show { richDetail(it, calls) }
        onNodeWithTag("detail-more").assert(hasAnyAncestor(hasTestTag("detail-header-card")))
        val tiles = listOf("Notify about uploads", "Download chapters").map { onNodeWithContentDescription(it).fetchSemanticsNode().boundsInRoot }
        assertEquals(1, tiles.map { it.center.y }.distinct().size)
        // why: the overflow is in the card's corner, over the tiles
        assertTrue(onNodeWithContentDescription("More options").fetchSemanticsNode().boundsInRoot.bottom <= tiles.first().top)
    }

    @Test fun theBarOfAMaskedPageKeepsItsActions() = runComposeUiTest(420, 1000) {
        show(gate = blurs()) { richDetail(it, calls, ContentRating.EROTICA) }
        onNodeWithTag("detail-more").assertExists()
    }

    @Test fun theBarOfAHiddenPageHasNoActions() = runComposeUiTest(420, 1000) {
        show(gate = blurs().copy(style = SfwStyle.HIDE)) { richDetail(it, calls, ContentRating.EROTICA) }
        onNodeWithTag("detail-more").assertDoesNotExist()
    }

    /** Every control of the header has a full touch target, and none lies over another. */
    private fun ComposeUiTest.targetsAreApart(fontScale: Float = 1f) {
        show(fontScale = fontScale) { richDetail(it, calls) }
        val targets = onAllNodes(hasClickAction() and (inHeader or hasAnyAncestor(hasTestTag("detail-more")))).fetchSemanticsNodes().map { it.touchBoundsInRoot }
        assertTrue(targets.size >= 7, "${targets.size} controls")
        targets.forEachIndexed { i, a ->
            assertTrue(a.width >= 48f && a.height >= 48f, "$a is small")
            targets.drop(i + 1).forEach { b -> assertFalse(a.overlaps(b), "$a is over $b") }
        }
    }

    @Test fun aPhonesTouchTargetsAreApart() = runComposeUiTest(360, 1000) { targetsAreApart() }

    @Test fun aPhonesTouchTargetsAreApartInLargeText() = runComposeUiTest(360, 2000) { targetsAreApart(fontScale = 2f) }

    @Test fun aPanesTouchTargetsAreApart() = runComposeUiTest(1300, 900) { targetsAreApart() }

    @Test fun aPanesTouchTargetsAreApartInLargeText() = runComposeUiTest(1300, 2000) { targetsAreApart(fontScale = 2f) }

    @Test fun aBriefHeaderLeavesTheYearAndTheSourceToAbout() = runComposeUiTest(420, 1000) {
        show { richDetail(it, calls) }
        onNodeWithText("Comic · Ongoing").assertExists()
    }

    @Test fun aHeaderWithNoAboutToLeaveThemToSaysTheYearAndTheSource() = runComposeUiTest(420, 1000) {
        show { DetailModel(richDetail(it, calls).identity) }
        onNodeWithText("Comic · 2019 · Ongoing · Fixture Comics").assertExists()
    }

    @Test fun aPanesHeaderSaysTheYearAndTheSource() = runComposeUiTest(1300, 900) {
        show { richDetail(it, calls) }
        onNodeWithText("Comic · 2019 · Ongoing · Fixture Comics").assertExists()
    }

    private fun secondary() = listOf(DetailAction("Shuffle", Icons.Default.Shuffle, onClick = calls.on("shuffle")), DetailAction("Hide", Icons.Default.VisibilityOff, onClick = calls.on("hide")))

    @Test fun labelledActionsFillTheRoomSaveAndFollowLeave() = runComposeUiTest(420, 1000) {
        show { actions(DetailActions(save = DetailSave(null, onClick = calls.on("save")), secondary = secondary())) }
        onNodeWithTag("detail-secondary").assertTextEquals("Shuffle").performClick()
        onNodeWithText("Hide").assertDoesNotExist()
        onNodeWithContentDescription("More options").assertDoesNotExist()
        onNodeWithContentDescription("Hide").performClick()
        assertEquals(listOf("shuffle", "hide"), calls.made)
    }

    private val bar = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    @Test fun progressOverAKnownTotalHasABar() = runComposeUiTest(420, 1000) {
        show { actions(DetailActions(), DetailProgress(3, 12, EntryTerm.CHAPTER)) }
        onNodeWithText("3 of 12 chapters").assertExists()
        onNode(bar and hasAnyAncestor(hasTestTag("detail-progress"))).assertExists()
    }

    @Test fun progressOverAnUnknownTotalCountsWithNoBar() = runComposeUiTest(420, 1000) {
        show { actions(DetailActions(), DetailProgress(3, null, EntryTerm.CHAPTER)) }
        onNodeWithText("Finished: 3 chapters").assertExists()
        onNode(bar and hasAnyAncestor(hasTestTag("detail-progress"))).assertDoesNotExist()
    }

    @Test fun aTagIsAControlOnlyWhenItOpensSomething() = runComposeUiTest(420, 2000) {
        show(contents = null) { richDetail(it, calls) }
        onNode(hasText("Mystery") and hasClickAction()).performScrollTo().performClick()
        assertEquals(listOf("tag"), calls.made)
        onNodeWithText("Full colour").assertExists()
        onNode(hasText("Full colour") and hasClickAction()).assertDoesNotExist()
    }

    @Test fun aboutKeepsTheSourcesTagsApartFromTheUsersOwn() = runComposeUiTest(420, 2000) {
        show(contents = null) { richDetail(it, calls) }
        listOf("Genres", "My lists", "rainy days", "Your library entry", "Score 8 of 10", "Original title", "Rua da Lanterna", "2019").forEach { onNodeWithText(it).assertExists() }
        onNodeWithContentDescription("Open in browser").performScrollTo().performClick()
        assertEquals(listOf("source"), calls.made)
    }

    @Test fun theFactsStartWithWhoMadeItWhereItIsAndItsGenres() = runComposeUiTest(420, 2000) {
        show(contents = null) { richDetail(it, calls) }
        val tops = listOf("Creator", "Languages", "Source", "Genres", "Year", "Status").map { topOf(it) }
        assertEquals(tops.sorted(), tops)
    }

    @Test fun aFactOpensOnlyWhatHasAPage() = runComposeUiTest(420, 2000) {
        show(contents = null) { richDetail(it, calls) }
        val inAbout = hasAnyAncestor(hasTestTag("detail-about"))
        onNode(hasText("Ada Inkwell") and hasClickAction() and inAbout).performScrollTo().performClick()
        assertEquals(listOf("creator"), calls.made)
        onNode(hasText("Bo Penciller") and inAbout).assertExists()
        onNode(hasText("Bo Penciller") and hasClickAction()).assertDoesNotExist()
    }

    @Test fun aFactKeepsTheOrderOfItsValuesWhicheverOpenSomething() = runComposeUiTest(420, 2000) {
        val creators = listOf(DetailCreator("Ada"), DetailCreator("Bo"), DetailCreator("Cy", calls.on("creator")), DetailCreator("Di"))
        show(contents = null) { DetailModel(DetailIdentity("Zine", "t.ext", creators = creators), about = DetailAbout()) }
        val inAbout = hasAnyAncestor(hasTestTag("detail-about"))
        val lefts = listOf("Ada, Bo", "Cy", "Di").map { onNode(hasText(it) and inAbout).getUnclippedBoundsInRoot().left }
        assertEquals(lefts.sorted(), lefts)
        assertEquals(3, lefts.distinct().size)
        onNode(hasText("Cy") and hasClickAction() and inAbout).assertExists()
    }

    @Test fun aFactOfSeveralValuesOpensEachOne() = runComposeUiTest(420, 2000) {
        show(contents = null) { DetailModel(sparseDetail().identity, about = DetailAbout(facts = listOf(DetailFact(DetailFactKind.GROUPS, listOf(DetailTag("Retro", calls.on("retro")), DetailTag("Repair", calls.on("repair"))))))) }
        onNodeWithText("Your groups").assertExists()
        onNodeWithText("Repair").performClick()
        assertEquals(listOf("repair"), calls.made)
    }

    @Test fun aScreensFactReplacesTheIdentitysOwn() = runComposeUiTest(420, 2000) {
        val identity = DetailIdentity("Zine", "t.ext", DetailArt.Cover(emptyList(), ContentType.COMIC, CardShape.PORTRAIT), year = 2019)
        show(contents = null) { DetailModel(identity, about = DetailAbout(facts = listOf(DetailFact(DetailFactKind.YEAR, "2019 to 2021")))) }
        onNodeWithText("2019 to 2021").assertExists()
        assertEquals(1, count("Year"))
    }

    @Test fun aTimestampInTheSynopsisSeeksWhereTheSurfaceCanSeek() = runComposeUiTest(420, 1000) {
        val current = PlayItem("t.ext", "v1", ContentType.VIDEO, "A video", "https://t.test/v1")
        show(contents = null) { links ->
            val synopsis = DetailSynopsis("1:05", LinkContext("t.ext"), links, NoMenu, current, { calls.made += "seek $it" }) {}
            DetailModel(sparseDetail().identity, about = DetailAbout(synopsis))
        }
        onNodeWithText("1:05").performClick()
        assertEquals(listOf("seek 65000"), calls.made)
    }

    @Test fun anObjectOfNoOneSourceAndNoArtDrawsNeither() = runComposeUiTest(420, 1000) {
        show(contents = null) { DetailModel(DetailIdentity("Both channels", source = null)) }
        onNodeWithTag("detail-title").assertTextEquals("Both channels")
        onNodeWithTag("detail-cover").assertDoesNotExist()
    }

    @Test fun aSummarySaysWhatTheOtherFieldsCannot() = runComposeUiTest(420, 1000) {
        show(contents = null) { DetailModel(DetailIdentity("Both channels", source = null, summary = "Media link")) }
        onNodeWithText("Media link").assertExists()
    }

    @Test fun aBlurredPageLeavesItsSummaryOut() = runComposeUiTest(420, 1000) {
        show(contents = null, gate = blurs()) { DetailModel(DetailIdentity("Both channels", source = null, rating = ContentRating.EROTICA, summary = "1.2K subscribers")) }
        onNodeWithTag("detail-title").assertExists()
        assertEquals(0, count("subscribers"))
    }

    @Test fun eachJoinedObjectSaysItsOwnDescriptionUnderItsName() = runComposeUiTest(420, 2000) {
        show(contents = null) { links ->
            fun part(title: String, text: String) = DetailPart(title, DetailSynopsis(text, LinkContext("t.ext"), links, NoMenu) {})
            DetailModel(DetailIdentity("Both channels", source = null), about = DetailAbout(parts = listOf(part("Alpha · RSS", "Films about lamps."), part("Beta · Fixture Comics", "Comics about lamps."), part("Gamma · RSS", " "))))
        }
        onAllNodesWithTag("detail-part").assertCountEquals(2)
        listOf("Alpha · RSS", "Films about lamps.", "Beta · Fixture Comics", "Comics about lamps.").forEach { onNodeWithText(it).assertExists() }
        onNodeWithText("Gamma · RSS").assertDoesNotExist()
    }

    // why: every word the model holds that says what the object is, by any semantics a screen reader or a test can read
    private val telling = listOf("Lantern", "Lanterna", "Inkwell", "Penciller", "Fixture Comics", "2019", "Ongoing", "Ch. 4", "12:30", "3 of 12", "lamplighter", "Mystery", "Full colour", "rainy days", "Score 8", "12 chapters")

    private fun ComposeUiTest.assertNothingTold() = telling.forEach {
        onAllNodes(hasText(it, substring = true) or hasContentDescription(it, substring = true), useUnmergedTree = true).assertCountEquals(0)
    }

    private fun blurs() = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)

    @Test fun aBlurredPageTellsNothingButStillWorks() = runComposeUiTest(420, 1000) {
        show(gate = blurs()) { richDetail(it, calls, ContentRating.EROTICA) }
        assertNothingTold()
        onNodeWithTag("detail-tab-about").assertDoesNotExist()
        onNodeWithTag("detail-primary").assertTextEquals("Continue").performClick()
        onNodeWithText("Turn off SFW mode").performClick()
        assertEquals(listOf("primary", "sfw off"), calls.made)
        onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        waitForIdle()
        assertNothingTold()
    }

    @Test fun aBlurredExpandedPageTellsNothingInItsPane() = runComposeUiTest(1300, 900) {
        show(gate = blurs()) { richDetail(it, calls, ContentRating.EROTICA) }
        onNodeWithTag("t-header-pane").assertExists()
        assertNothingTold()
    }

    @Test fun aHiddenPageShowsOnlyWhyAndTheWayOut() = runComposeUiTest(420, 1000) {
        show(gate = blurs().copy(style = SfwStyle.HIDE)) { richDetail(it, calls, ContentRating.EROTICA) }
        onNodeWithTag("gate-empty").assertExists()
        onNodeWithTag("detail-header").assertDoesNotExist()
        onNodeWithText("Row 1").assertDoesNotExist()
        onNodeWithTag("bar").assertTextEquals("")
        assertNothingTold()
        onNodeWithText("Turn off SFW mode").performClick()
        assertEquals(listOf("sfw off"), calls.made)
    }

    @Test fun anObjectOfNoOneSourceIsGatedByItsRating() = runComposeUiTest(420, 1000) {
        show(gate = blurs()) { DetailModel(DetailIdentity("Lantern channels", source = null, rating = ContentRating.EROTICA)) }
        onNodeWithTag("detail-title").assertExists()
        assertNothingTold()
    }

    private val handed = mutableListOf<ContentRating?>()

    private fun pending(known: ContentRating? = null) = DetailModel(DetailIdentity("Lantern Street", "t.ext", rating = known, ratingPending = true))

    @Test fun whileItsRatingLoadsAPageStaysMaskedInSfwModeAndItsRowsGetTheStrictestRating() = runComposeUiTest(420, 1000) {
        show(rows { handed += it }, blurs().copy(style = SfwStyle.HIDE)) { pending() }
        onNodeWithTag("detail-title").assertExists()
        onNodeWithTag("gate-empty").assertDoesNotExist()
        assertNothingTold()
        assertEquals(setOf<ContentRating?>(ContentRating.PORNOGRAPHIC), handed.toSet())
    }

    @Test fun aRatingKnownBeforeTheDetailLandsCounts() = runComposeUiTest(420, 1000) {
        show(rows { handed += it }, blurs()) { pending(ContentRating.SAFE) }
        onNodeWithTag("detail-title").assertTextEquals("Lantern Street")
        assertEquals(setOf<ContentRating?>(ContentRating.SAFE), handed.toSet())
    }

    // why: the host drops what a source lists above the age limit, so only SFW mode masks things the user does have
    @Test fun outsideSfwModeALoadingPageIsNotMasked() = runComposeUiTest(420, 1000) {
        show(rows { handed += it }, ContentGate(max = ContentRating.SUGGESTIVE)) { pending() }
        onNodeWithTag("detail-title").assertTextEquals("Lantern Street")
        assertEquals(setOf<ContentRating?>(null), handed.toSet())
    }

    @Test fun anAgeLimitThatLeavesSfwModeNothingToMaskNeedsNoGuess() = runComposeUiTest(420, 1000) {
        show(rows { handed += it }, blurs().copy(max = ContentRating.SUGGESTIVE)) { pending() }
        onNodeWithTag("detail-title").assertTextEquals("Lantern Street")
        assertEquals(setOf<ContentRating?>(null), handed.toSet())
    }

    @Test fun withLargeTextTheTitleStaysWholeAndTheActionInReach() = runComposeUiTest(420, 1400) {
        show(fontScale = 2f) { richDetail(it, calls) }
        onNodeWithTag("detail-title").assertTextEquals(RICH_TITLE).assertIsDisplayed()
        onNodeWithTag("detail-primary").assertIsDisplayed()
    }
}
