package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md, "Detail pages": the layout, the actions, the facts and the content gate every detail screen gets from [DetailPage]. */
@OptIn(ExperimentalTestApi::class)
class DetailPageTest : UiTest() {
    private val calls = DetailCalls()

    @Composable
    private fun Page(model: DetailModel, contents: DetailContents?) = DetailPage(model, "t", calls.on("sfw off"), { Text(it, Modifier.testTag("bar")) }, contents = contents)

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
        listOf("Year", "Creator", "Status", "Source", "Content rating", "Details", "Genres and tags", "My tags", "Your library entry", "Unavailable").forEach { assertEquals(0, count(it), it) }
    }

    @Test fun thePickedTabComesBackAfterAResizeThroughExpanded() = runComposeUiTest(1300, 1000) {
        val graph = testGraph()
        var width by mutableIntStateOf(420)
        setContent {
            TestHost(graph) {
                val model = remember { richDetail(testLinkEvents(graph), calls) }
                Box(Modifier.width(width.dp).fillMaxHeight()) { Page(model, rows()) }
            }
        }
        waitForIdle()
        onNodeWithTag("detail-tab-about").performClick()
        width = 1300
        waitForIdle()
        onNodeWithText("Row 1").assertExists()
        onNodeWithTag("detail-synopsis").assertExists()
        width = 420
        waitForIdle()
        onNodeWithTag("detail-tab-about").assertIsSelected()
        onNodeWithTag("detail-synopsis").assertExists()
    }

    @Test fun theBarTakesTheTitleOnlyOnceTheHeaderIsScrolledAway() = runComposeUiTest(420, 900) {
        show { richDetail(it, calls) }
        onNodeWithTag("bar").assertTextEquals("")
        onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        waitForIdle()
        onNodeWithTag("bar").assertTextEquals(RICH_TITLE)
    }

    @Test fun thePrimaryActionNamesItsEntryAndWhereItResumes() = runComposeUiTest(420, 1000) {
        show { richDetail(it, calls) }
        onNodeWithTag("detail-primary").assertTextEquals("Continue reading · Ch. 4").performClick()
        onNodeWithText("Page 7 of 24").assertExists()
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

    @Test fun theBellShowsOnlyWhileFollowed() = runComposeUiTest(420, 1000) {
        show { richDetail(it, calls, followed = false) }
        onNodeWithTag("detail-follow").assertIsOff()
        onNodeWithContentDescription("Notify about uploads").assertDoesNotExist()
    }

    @Test fun aNarrowHeaderMovesTheDownloadIntoTheOverflow() = runComposeUiTest(420, 1000) {
        show { richDetail(it, calls) }
        onNodeWithTag("detail-download").assertDoesNotExist()
        onNodeWithContentDescription("More options").performClick()
        waitForIdle()
        onNodeWithText("Change cover").assertExists()
        onNodeWithText("Download chapters").performClick()
        assertEquals(listOf("download"), calls.made)
    }

    @Test fun inASupportingPaneTheBellAndTheOverflowStayOnOneLine() = runComposeUiTest(1300, 900) {
        show { richDetail(it, calls) }
        val bell = onNodeWithContentDescription("Notify about uploads").fetchSemanticsNode().boundsInRoot
        val overflow = onNodeWithContentDescription("More options").fetchSemanticsNode().boundsInRoot
        assertEquals(bell.center.y, overflow.center.y)
    }

    @Test fun aMediumHeaderHasRoomForTheDownload() = runComposeUiTest(700, 1000) {
        show { richDetail(it, calls) }
        onNodeWithTag("detail-download").assertExists()
    }

    private val bar = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    @Test fun progressOverAKnownTotalHasABar() = runComposeUiTest(420, 1000) {
        show { actions(DetailActions(), DetailProgress(3, 12, EntryTerm.CHAPTER)) }
        onNodeWithText("Finished: 3 of 12 chapters").assertExists()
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
        listOf("Genres and tags", "My tags", "rainy days", "Your library entry", "Score 8 of 10", "Original title", "Rua da Lanterna", "2019").forEach { onNodeWithText(it).assertExists() }
        onNodeWithText("Open in browser").performScrollTo().performClick()
        assertEquals(listOf("source"), calls.made)
    }

    @Test fun aScreensFactReplacesTheIdentitysOwn() = runComposeUiTest(420, 2000) {
        val identity = DetailIdentity("Zine", "t.ext", DetailArt.Cover(emptyList(), ContentType.COMIC, CardShape.PORTRAIT), year = 2019)
        show(contents = null) { DetailModel(identity, about = DetailAbout(facts = listOf(DetailFact(DetailFactKind.YEAR, "2019 to 2021")))) }
        onNodeWithText("2019 to 2021").assertExists()
        assertEquals(1, count("Year"))
    }

    // why: every word the model holds that says what the object is, by any semantics a screen reader or a test can read
    private val telling = listOf("Lantern", "Lanterna", "Inkwell", "Penciller", "Fixture Comics", "2019", "Ongoing", "Ch. 4", "Page 7", "Finished", "lamplighter", "Mystery", "Full colour", "rainy days", "Score 8", "12 chapters")

    private fun ComposeUiTest.assertNothingTold() = telling.forEach {
        onAllNodes(hasText(it, substring = true) or hasContentDescription(it, substring = true), useUnmergedTree = true).assertCountEquals(0)
    }

    private fun blurs() = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)

    @Test fun aBlurredPageTellsNothingButStillWorks() = runComposeUiTest(420, 1000) {
        show(gate = blurs()) { richDetail(it, calls, ContentRating.EROTICA) }
        assertNothingTold()
        onNodeWithTag("detail-tab-about").assertDoesNotExist()
        onNodeWithTag("detail-primary").assertTextEquals("Continue reading").performClick()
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

    @Test fun withLargeTextTheTitleStaysWholeAndTheActionInReach() = runComposeUiTest(420, 1400) {
        show(fontScale = 2f) { richDetail(it, calls) }
        onNodeWithTag("detail-title").assertTextEquals(RICH_TITLE).assertIsDisplayed()
        onNodeWithTag("detail-primary").assertIsDisplayed()
    }
}
