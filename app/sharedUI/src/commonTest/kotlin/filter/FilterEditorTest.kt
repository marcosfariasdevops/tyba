package io.gitlab.marcosfariasdev.tyba.sharedui.filter

import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Navigator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Overlays
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerSheet
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Shell
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.sharedui.windowInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The filter editor every list shares (docs/ui.md): one switch says what a tap does, and the chips say what they hold. */
@OptIn(ExperimentalTestApi::class)
class FilterEditorTest : UiTest() {
    private val filters = FacetFilters(SavedStateHandle())
    private val videos = familyFacet(FeedKind.VIDEOS)
    private val comics = familyFacet(FeedKind.COMICS)
    private val sources = ('a'..'l').map { FacetValue(FacetKind.SOURCE, "source-$it") }
    private val offers = mapOf(FacetKind.MEDIA to listOf(videos, comics), FacetKind.SOURCE to sources)
    private val videoChip = "list-filter-media-VIDEOS"
    private val comicChip = "list-filter-media-COMICS"
    private var expanded by mutableStateOf(false)

    private fun editor(width: Int = 390, height: Int = 844, test: ComposeUiTest.() -> Unit) = runComposeUiTest(width, height) {
        filters.toggleEditor()
        val lib = testGraph(testDatabase())
        val alone = Shell(Navigator(NavState(), Overlays(PlayerSheet())), NavigationSuiteType.ShortNavigationBarCompact, windowInfo(width, height))
        setContent {
            TestHost(lib, shell = if (expanded) testShell(rail = true) else alone) {
                val state by filters.state.collectAsStateWithLifecycle(filters.now)
                FacetFilteredList(filters, state.copy(offers = offers), if (expanded) 1200.dp else 390.dp, "list", name = { it.id }) { Text("The list") }
            }
        }
        waitUntilAtLeastOneExists(hasTestTag(videoChip), 10_000)
        test()
    }

    private fun held(side: Map<FacetKind, Set<FacetValue>>?) = side.orEmpty().values.flatten().toSet()

    private fun ComposeUiTest.decoration(chip: String, text: String): TextDecoration? {
        val results = mutableListOf<TextLayoutResult>()
        val _ = onNode(hasText(text) and hasAnyAncestor(hasTestTag(chip)), useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single().layoutInput.style.textDecoration
    }

    @Test fun aTapShowsOnlyTheValueAndTheNextOneLiftsIt() = editor {
        onNodeWithTag(videoChip).performClick()
        waitUntil { filterHolds(videoChip, Polarity.INCLUDE) }
        assertEquals(setOf(videos), held(filters.now.draft?.included))
        onNodeWithTag(videoChip).performClick()
        waitUntil { filterHolds(videoChip, null) }
        assertEquals(FacetSelection(), filters.now.draft)
    }

    @Test fun theSwitchSaysWhatATapDoesAndDropsNothing() = editor {
        onNodeWithTag("list-filter-tap-show").assertIsOn()
        onNodeWithTag("list-filter-tap-hide").assertIsOff()
        pickFilter(videoChip)
        pickFilter(comicChip, Polarity.EXCLUDE)
        waitUntil { filterHolds(comicChip, Polarity.EXCLUDE) }
        onNodeWithTag("list-filter-tap-show").assertIsOff()
        onNodeWithTag("list-filter-tap-hide").assertIsOn()
        assertTrue(filterHolds(videoChip, Polarity.INCLUDE))
        tapsSet("list", Polarity.INCLUDE)
        waitForIdle()
        assertEquals(setOf(videos), held(filters.now.draft?.included))
        assertEquals(setOf(comics), held(filters.now.draft?.excluded))
    }

    @Test fun aTapMovesAValueFromOneSideToTheOther() = editor {
        pickFilter(videoChip)
        pickFilter(videoChip, Polarity.EXCLUDE)
        waitUntil { filterHolds(videoChip, Polarity.EXCLUDE) }
        assertEquals(emptySet(), held(filters.now.draft?.included))
        assertEquals(setOf(videos), held(filters.now.draft?.excluded))
        pickFilter(videoChip)
        waitUntil { filterHolds(videoChip, Polarity.INCLUDE) }
        assertEquals(emptySet(), held(filters.now.draft?.excluded))
    }

    @Test fun aHiddenValueIsToldApartWithoutColour() = editor {
        pickFilter(videoChip)
        pickFilter(comicChip, Polarity.EXCLUDE)
        waitUntil { filterHolds(comicChip, Polarity.EXCLUDE) }
        assertEquals(TextDecoration.LineThrough, decoration(comicChip, "COMICS"))
        assertTrue(decoration(videoChip, "VIDEOS").let { it == null || it == TextDecoration.None })
    }

    @Test fun aChipSaysWhatItsClickWillDo() = editor {
        fun click() = onNodeWithTag(videoChip).fetchSemanticsNode().config[SemanticsActions.OnClick].label
        assertEquals("Show only", click())
        tapsSet("list", Polarity.EXCLUDE)
        waitUntil { click() == "Hide" }
        onNodeWithTag(videoChip).performClick()
        waitUntil { click() == "Clear" }
    }

    @Test fun theSwitchKeepsItsSideWhenTheSheetBecomesThePane() = editor(1280, 844) {
        pickFilter(videoChip, Polarity.EXCLUDE)
        expanded = true
        waitUntilAtLeastOneExists(hasTestTag("list-filter-pane"), 10_000)
        waitUntilDoesNotExist(hasTestTag("list-filter-sheet"), 10_000)
        onNodeWithTag("list-filter-tap-hide").assertIsOn()
        assertTrue(filterHolds(videoChip, Polarity.EXCLUDE))
    }

    @Test fun everyOpeningStartsOnShowOnly() = editor {
        tapsSet("list", Polarity.EXCLUDE)
        onNodeWithTag("list-filter-cancel").performClick()
        waitUntilDoesNotExist(hasTestTag("list-filter-sheet"), 10_000)
        runOnIdle { filters.toggleEditor() }
        waitUntilAtLeastOneExists(hasTestTag("list-filter-tap-show"), 10_000)
        onNodeWithTag("list-filter-tap-show").assertIsOn()
    }

    @Test fun resetEmptiesBothSidesAndTheCloseButtonDiscards() = editor {
        pickFilter(videoChip)
        pickFilter(comicChip, Polarity.EXCLUDE)
        onNodeWithTag("list-filter-reset").performClick()
        waitUntil { filterHolds(videoChip, null) && filterHolds(comicChip, null) }
        assertEquals(FacetSelection(), filters.now.draft)
        pickFilter(videoChip)
        onNodeWithTag("list-filter-close").performClick()
        waitUntilDoesNotExist(hasTestTag("list-filter-sheet"), 10_000)
        assertNull(filters.now.draft)
        assertEquals(FacetSelection(), filters.now.picks)
    }

    @Test fun theChipsStandUnderTheirGroupsAndTheirTargetsDoNotOverlap() = editor {
        onNode(hasText("Type") and isHeading()).assertExists()
        onNode(hasText("Source") and isHeading()).assertExists()
        val targets = sources.map { onNodeWithTag("list-filter-${it.slug}").fetchSemanticsNode().touchBoundsInRoot }
        assertTrue(targets.map { it.top }.distinct().size > 1, "the sources take more than one row")
        targets.forEach { assertTrue(it.height >= 48f && it.width >= 48f, "$it is smaller than a finger") }
        targets.forEachIndexed { i, a -> targets.drop(i + 1).forEach { b -> assertTrue(!a.deflate(0.5f).overlaps(b.deflate(0.5f)), "$a covers $b") } }
    }

    @Test fun aShortWindowScrollsTheSwitchAwayWithTheChips() = editor(844, 360) {
        val last = "list-filter-${sources.last().slug}"
        onNodeWithTag(last).performScrollTo().assertIsDisplayed()
        onNodeWithTag("list-filter-apply").assertIsDisplayed()
        onNodeWithTag("list-filter-tap-hide").performScrollTo().assertIsDisplayed()
    }

    @Test fun aTallWindowKeepsTheSwitchOverTheScrollingChips() = editor(390, 600) {
        val top = onNodeWithTag("list-filter-tap-hide").getBoundsInRoot().top
        onNodeWithTag("list-filter-${sources.last().slug}").performScrollTo().assertIsDisplayed()
        assertEquals(top, onNodeWithTag("list-filter-tap-hide").getBoundsInRoot().top)
    }
}
