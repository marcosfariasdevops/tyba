package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyMode
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val NAME = "Lantern Films"

// why: an app bar with the gap over it, which the banner reaches behind
private const val BAR = 76

/** docs/ui.md, "Detail pages": a creator's banner and the header over its edge, the contents' own tabs, and the search over them. */
@OptIn(ExperimentalTestApi::class)
class CreatorPageTest : UiTest() {
    private val calls = DetailCalls()
    private var width by mutableIntStateOf(420)
    private var section by mutableStateOf("videos")
    private var query by mutableStateOf<String?>(null)
    private var count by mutableIntStateOf(100)
    private var loading by mutableStateOf(false)

    private val contentsGrid = hasScrollToIndexAction()
    private val inHeader = hasAnyAncestor(hasTestTag("detail-header"))

    private fun tabs() = DetailSections(listOf(DetailSection("videos", "Videos"), DetailSection("live", "Live")), section) { section = it }

    private fun ComposeUiTest.show(
        wide: Int = 420,
        banner: DetailBanner? = DetailBanner(),
        follow: DetailFollow = DetailFollow(true, {}, DetailBell(NotifyMode.DEFAULT, {}, true) {}),
        gate: ContentGate = ContentGate(),
        fontScale: Float = 1f,
        rating: ContentRating = ContentRating.SAFE,
    ) {
        val graph = testGraph()
        width = wide
        setContent {
            TestHost(graph) {
                val links = remember { testLinkEvents(graph) }
                val model = DetailModel(
                    DetailIdentity(NAME, "t.ext", DetailArt.Portrait(banner = banner), rating = rating, sourceName = "Fake Tube", summary = "128K subscribers"),
                    DetailActions(follow = follow, overflow = listOf(DetailAction("Add to media link", Icons.Default.Link, onClick = calls.on("link")))),
                    about = DetailAbout(DetailSynopsis("Two people restore lamps.", LinkContext("t.ext"), links, NoMenu) {}),
                )
                val search = DetailSearch(query, DetailAction("Search this channel", Icons.Default.Search) { query = "" })
                val plain = rows(if (loading) 3 else count, sections = tabs(), loading = loading)
                val contents = DetailContents(plain.label, plain.layout, plain.items, plain.sections, plain.loading, search = search, overflow = listOf(DetailAction("View", Icons.Default.Search, onClick = calls.on("view"))))
                CompositionLocalProvider(LocalContentGate provides gate, LocalDensity provides Density(1f, fontScale)) {
                    Box(Modifier.width(width.dp).fillMaxHeight()) {
                        DetailPage(model, "t", {}, { bar ->
                            // why: as tall with actions as without, as an app bar is
                            Row(Modifier.height(BAR.dp).testTag("bar")) {
                                Text(bar.title, Modifier.testTag("bar-title"), maxLines = 1)
                                bar.search()
                                bar.actions()
                            }
                        }, contents = contents)
                    }
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.bounds(tag: String): DpRect = onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun ComposeUiTest.topOf(text: String) = onNodeWithText(text).getUnclippedBoundsInRoot().top.value

    private fun ComposeUiTest.pick(name: String) {
        onNodeWithText(name).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.scrollTo(index: Int) {
        onNode(contentsGrid).performScrollToIndex(index)
        waitForIdle()
    }

    @Test fun theBannerIsAcrossThePageBehindItsBarAndTheAvatarIsOverItsEdge() = runComposeUiTest(420, 1000) {
        show()
        val banner = bounds("detail-banner")
        val avatar = bounds("detail-avatar")
        assertEquals(0f, banner.top.value, 0.5f)
        assertEquals(0f, banner.left.value, 0.5f)
        assertEquals(420f, banner.width.value, 0.5f)
        assertTrue(avatar.top < banner.bottom && avatar.bottom > banner.bottom, "$avatar is not over the edge of $banner")
        assertTrue(bounds("detail-title").top >= banner.bottom, "the name is over the banner")
    }

    @Test fun fromExpandedTheBannerIsAcrossTheTopOfThePane() = runComposeUiTest(1300, 900) {
        show(1300)
        val pane = bounds("t-header-pane")
        val banner = bounds("detail-banner")
        assertEquals(pane.top.value, banner.top.value, 0.5f)
        assertEquals(pane.width.value, banner.width.value, 0.5f)
        assertEquals(128f, banner.height.value, 0.5f)
        val avatar = bounds("detail-avatar")
        assertEquals((pane.left + pane.right).value / 2, (avatar.left + avatar.right).value / 2, 1f)
        assertTrue(avatar.top < banner.bottom && avatar.bottom > banner.bottom)
        onNodeWithText("Two people restore lamps.").assertExists()
    }

    private fun ComposeUiTest.nothingMovesWithTheBanner(wide: Int) {
        var banner by mutableStateOf(DetailBanner())
        val graph = testGraph()
        setContent {
            TestHost(graph) {
                val model = DetailModel(DetailIdentity(NAME, "t.ext", DetailArt.Portrait(banner = banner)), DetailActions(follow = DetailFollow(false, {}, pending = banner.imageUrl == null)))
                Box(Modifier.width(wide.dp).fillMaxHeight()) { DetailPage(model, "t", {}, { Row(Modifier.height(BAR.dp)) {} }, contents = rows(sections = tabs())) }
            }
        }
        waitForIdle()
        val tags = listOf("detail-banner", "detail-avatar", "detail-title", "detail-actions", "detail-sections")
        val before = tags.map { bounds(it) }
        // why: no loader in a test reaches it, so the image never comes, as with a source whose banner is gone
        runOnIdle { banner = DetailBanner("file:///no/such/banner.png") }
        waitForIdle()
        tags.forEachIndexed { i, tag -> assertEquals(before[i], bounds(tag), tag) }
    }

    @Test fun aBannerThatIsLateOrMissingMovesNothing() = runComposeUiTest(420, 1000) { nothingMovesWithTheBanner(420) }

    @Test fun aBannerThatIsLateOrMissingMovesNothingInThePane() = runComposeUiTest(1300, 900) { nothingMovesWithTheBanner(1300) }

    @Test fun aCreatorWithNoBannerKeepsThePlainHeader() = runComposeUiTest(420, 1000) {
        show(banner = null)
        onNodeWithTag("detail-banner").assertDoesNotExist()
        onNodeWithTag("detail-title").assertIsDisplayed()
    }

    @Test fun theBannerGoesUpWithTheHeader() = runComposeUiTest(420, 1000) {
        show()
        onNode(contentsGrid).performSemanticsAction(SemanticsActions.ScrollBy) { val _ = it(0f, 30f) }
        waitForIdle()
        assertEquals(-30f, bounds("detail-banner").top.value, 1f)
        scrollTo(40)
        assertTrue(bounds("detail-banner").bottom.value <= 0f, "the banner is behind the rows")
    }

    @Test fun aFollowThatIsNotKnownYetHoldsItsPlaceAndCannotBePressed() = runComposeUiTest(420, 1000) {
        show(follow = DetailFollow(false, { calls.made += "follow" }, pending = true))
        onNodeWithTag("detail-follow-pending").assertIsNotEnabled()
        onNodeWithTag("detail-follow").assertDoesNotExist()
        onNodeWithContentDescription("Notify about uploads").assertDoesNotExist()
    }

    @Test fun inOneColumnTheSearchIsInTheHeaderAndThenInTheBar() = runComposeUiTest(420, 1000) {
        show()
        val search = hasContentDescription("Search this channel")
        onNode(search and inHeader).assertExists()
        onNode(search and hasAnyAncestor(hasTestTag("bar"))).assertDoesNotExist()
        scrollTo(40)
        onNode(search and hasAnyAncestor(hasTestTag("bar"))).assertIsDisplayed()
        onNodeWithTag("bar-title").assertIsDisplayed()
    }

    @Test fun fromExpandedTheSearchIsInTheBarOverTheContents() = runComposeUiTest(1300, 900) {
        show(1300)
        onNode(hasContentDescription("Search this channel") and hasAnyAncestor(hasTestTag("bar"))).assertIsDisplayed()
        onNode(hasContentDescription("Search this channel") and inHeader).assertDoesNotExist()
    }

    @Test fun inOneColumnTheOverflowStartsWithTheContentsView() = runComposeUiTest(420, 1000) {
        show()
        onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("bar"))).performClick()
        waitForIdle()
        assertTrue(topOf("View") < topOf("Add to media link"))
        onNodeWithText("View").performClick()
        assertEquals(listOf("view"), calls.made)
    }

    @Test fun aSearchInOneColumnPutsTheHeaderAwayAndItsEndBringsItBack() = runComposeUiTest(420, 1000) {
        show()
        onNodeWithContentDescription("Search this channel").performClick()
        waitForIdle()
        assertEquals("", query)
        onNodeWithTag("detail-header").assertDoesNotExist()
        onNodeWithTag("detail-banner").assertDoesNotExist()
        onNodeWithTag("detail-tab-about").assertDoesNotExist()
        onAllNodesWithTag("detail-section").assertCountEquals(2)
        onNodeWithText("Row 1").assertIsDisplayed()
        runOnIdle { query = null }
        waitForIdle()
        onNodeWithTag("detail-title").assertIsDisplayed()
        onNodeWithTag("detail-tab-about").assertIsDisplayed()
    }

    private fun ComposeUiTest.aSearchReturnsToTheRow(index: Int) {
        scrollTo(index)
        val top = topOf("Row 41")
        runOnIdle { query = "" }
        waitForIdle()
        assertEquals(top, topOf("Row 41"), 1f)
        runOnIdle {
            query = "row"
            count = 30
        }
        waitForIdle()
        onNodeWithText("Row 1").assertIsDisplayed()
        runOnIdle {
            query = null
            count = 100
        }
        waitForIdle()
        assertEquals(top, topOf("Row 41"), 1f)
    }

    @Test fun aSearchStartsAtItsFirstRowAndItsEndReturnsToTheRowBefore() = runComposeUiTest(420, 1000) {
        show()
        aSearchReturnsToTheRow(41)
    }

    @Test fun fromExpandedASearchReturnsToTheRowBeforeToo() = runComposeUiTest(1300, 900) {
        show(1300)
        aSearchReturnsToTheRow(39)
    }

    @Test fun theTabsHoldStillWhileTheRowsScroll() = runComposeUiTest(420, 1000) {
        show()
        scrollTo(40)
        onNodeWithTag("detail-sections").assertIsDisplayed()
        assertEquals(BAR.toFloat(), bounds("detail-sections").top.value, 1f)
        assertEquals(420f, bounds("detail-sections").width.value, 1f)
    }

    @Test fun fromExpandedTheTabsHoldStillToo() = runComposeUiTest(1300, 900) {
        show(1300)
        val before = bounds("detail-sections")
        scrollTo(60)
        assertEquals(before, bounds("detail-sections"))
    }

    @Test fun aClickOnATabThatHoldsStillMovesNoRow() = runComposeUiTest(420, 1000) {
        show()
        scrollTo(41)
        val top = topOf("Row 42")
        // why: a click takes the focus, which a list answers by scrolling what is under its stuck header into view
        pick("Videos")
        assertEquals(top, topOf("Row 42"), 1f)
    }

    private fun ComposeUiTest.eachTabKeepsItsRow() {
        scrollTo(41)
        val top = topOf("Row 42")
        pick("Live")
        onNodeWithText("Row 1").assertIsDisplayed()
        onNodeWithTag("detail-sections").assertIsDisplayed()
        scrollTo(20)
        val live = topOf("Row 21")
        pick("Videos")
        assertEquals(top, topOf("Row 42"), 1f)
        pick("Live")
        assertEquals(live, topOf("Row 21"), 1f)
    }

    @Test fun eachTabKeepsTheRowItWasLeftAt() = runComposeUiTest(420, 1000) {
        show()
        eachTabKeepsItsRow()
    }

    @Test fun fromExpandedEachTabKeepsTheRowItWasLeftAt() = runComposeUiTest(1300, 900) {
        show(1300)
        eachTabKeepsItsRow()
    }

    // why: a tab whose rows are asked for again each time it opens has loading rows first, fewer than its own
    private fun ComposeUiTest.pickLoading(name: String) {
        runOnIdle { loading = true }
        pick(name)
    }

    private fun ComposeUiTest.loaded() {
        runOnIdle { loading = false }
        waitForIdle()
    }

    private fun ComposeUiTest.aTabThatLoadsAgainReturnsToItsRow() {
        scrollTo(41)
        val top = topOf("Row 42")
        pick("Live")
        pickLoading("Videos")
        onNodeWithText("Row 42").assertDoesNotExist()
        onNodeWithText("Row 1").assertIsDisplayed()
        loaded()
        assertEquals(top, topOf("Row 42"), 1f)
    }

    @Test fun aTabThatLoadsAgainReturnsToItsRowOnceItsRowsAreIn() = runComposeUiTest(420, 1000) {
        show()
        aTabThatLoadsAgainReturnsToItsRow()
    }

    @Test fun fromExpandedATabThatLoadsAgainReturnsToItsRowToo() = runComposeUiTest(1300, 900) {
        show(1300)
        aTabThatLoadsAgainReturnsToItsRow()
    }

    @Test fun aTabScrolledWhileItLoadsStaysWhereItWasScrolledTo() = runComposeUiTest(420, 1000) {
        show()
        scrollTo(41)
        pick("Live")
        pickLoading("Videos")
        onNode(contentsGrid).performSemanticsAction(SemanticsActions.ScrollBy) { val _ = it(0f, -300f) }
        waitForIdle()
        loaded()
        onNodeWithText("Row 42").assertDoesNotExist()
        onNodeWithText("Row 1").assertIsDisplayed()
    }

    @Test fun aTabLeftBeforeItsRowsAreInKeepsItsRow() = runComposeUiTest(420, 1000) {
        show()
        scrollTo(41)
        val top = topOf("Row 42")
        pick("Live")
        pickLoading("Videos")
        pick("Live")
        loaded()
        pick("Videos")
        assertEquals(top, topOf("Row 42"), 1f)
    }

    @Test fun aSearchBegunWhileATabLoadsReturnsToTheTabsRow() = runComposeUiTest(420, 1000) {
        show()
        scrollTo(41)
        val top = topOf("Row 42")
        pick("Live")
        pickLoading("Videos")
        runOnIdle { query = "row" }
        waitForIdle()
        loaded()
        onNodeWithText("Row 1").assertIsDisplayed()
        runOnIdle { query = null }
        waitForIdle()
        assertEquals(top, topOf("Row 42"), 1f)
    }

    @Test fun aTabPickedUnderAHeaderThatShowsLeavesItWhereItIs() = runComposeUiTest(420, 1000) {
        show()
        val before = bounds("detail-title")
        pick("Live")
        assertEquals(before, bounds("detail-title"))
        onNodeWithText("Row 1").assertIsDisplayed()
    }

    private fun ComposeUiTest.targetsAreApart() {
        val targets = onAllNodes(hasClickAction() and (inHeader or hasAnyAncestor(hasTestTag("detail-more")))).fetchSemanticsNodes().map { it.touchBoundsInRoot }
        assertTrue(targets.size >= 3, "${targets.size} controls")
        targets.forEachIndexed { i, a ->
            assertTrue(a.width >= 48f && a.height >= 48f, "$a is small")
            targets.drop(i + 1).forEach { b -> assertFalse(a.overlaps(b), "$a is over $b") }
        }
    }

    @Test fun aPhonesTouchTargetsAreApart() = runComposeUiTest(360, 1000) {
        show(360)
        targetsAreApart()
    }

    @Test fun aPhonesTouchTargetsAreApartInLargeText() = runComposeUiTest(360, 1600) {
        show(360, fontScale = 2f)
        targetsAreApart()
    }

    @Test fun aPanesTouchTargetsAreApart() = runComposeUiTest(1300, 900) {
        show(1300)
        targetsAreApart()
    }

    @Test fun aBlurredCreatorKeepsThePlaceOfItsBannerAndTellsNoName() = runComposeUiTest(420, 1000) {
        show(banner = DetailBanner("file:///banner.png"), gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR), rating = ContentRating.EROTICA)
        onNodeWithTag("detail-banner").assertExists()
        onNodeWithTag("detail-banner-image", useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText(NAME).assertDoesNotExist()
    }
}
