package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_all_description
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_automatic_as
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_automatic_description
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_kind_label
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_automatic
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_videos
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** #1320: the Feed kind switcher is Material 3 primary tabs, with an icon and its label on every tab. */
@OptIn(ExperimentalTestApi::class)
class FeedKindTabsTest : UiTest() {
    private fun s(r: StringResource, vararg args: Any) = runBlocking { getString(r, *args) }

    private fun automaticAsComics() = s(Res.string.feed_kind_automatic_as, s(CoreRes.string.feed_kind_comics))

    private val automatic get() = s(CoreRes.string.feed_kind_automatic)
    private val all get() = s(CoreRes.string.feed_kind_all)
    private val videos get() = s(CoreRes.string.feed_kind_videos)
    private val comics get() = s(CoreRes.string.feed_kind_comics)
    private val music get() = s(CoreRes.string.feed_kind_music)

    @Test fun pickingATabCallsOnPickWithThatKind() = runComposeUiTest {
        var picked: FeedKind? = null
        setContent {
            TestHost(testGraph()) {
                FeedKindSwitcher(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS), FeedKind.AUTOMATIC, FeedKind.DYNAMIC, compact = false, onPick = { picked = it })
            }
        }
        onNodeWithContentDescription(s(Res.string.feed_kind_label)).assertExists()
        onNodeWithContentDescription(videos).assertIsNotSelected().performClick()
        waitForIdle()
        assertEquals(FeedKind.VIDEOS, picked)
        onNodeWithContentDescription(automatic).assertIsSelected()
    }

    @Test fun automaticTabNamesWhatItResolvedToAndPlainAutomaticForAll() = runComposeUiTest {
        var resolved by mutableStateOf(FeedKind.COMICS)
        setContent {
            TestHost(testGraph()) {
                FeedKindSwitcher(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.COMICS), FeedKind.AUTOMATIC, resolved, compact = false, onPick = {})
            }
        }
        val automaticDescription = s(Res.string.feed_kind_automatic_description)
        val resolvedTab = onNodeWithContentDescription(automaticAsComics())
        resolvedTab.assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, automaticDescription))
        onNodeWithText(automaticAsComics()).assertExists()

        resolved = FeedKind.DYNAMIC
        waitForIdle()
        onNodeWithContentDescription(automaticAsComics()).assertDoesNotExist()
        onNodeWithContentDescription(automatic).assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, automaticDescription))
        onNodeWithText(automatic).assertExists()
    }

    @Test fun allHasItsOwnTabAndDescription() = runComposeUiTest {
        setContent {
            TestHost(testGraph()) {
                FeedKindSwitcher(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS), FeedKind.DYNAMIC, FeedKind.DYNAMIC, compact = false, onPick = {})
            }
        }
        onNodeWithContentDescription(all).assertIsSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, s(Res.string.feed_kind_all_description)))
        onNodeWithText(all).assertExists()
    }

    @Test fun everyTabHasAnIconAndItsLabel() = runComposeUiTest {
        setContent {
            TestHost(testGraph()) {
                FeedKindSwitcher(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS, FeedKind.COMICS), FeedKind.AUTOMATIC, FeedKind.COMICS, compact = false, onPick = {})
            }
        }
        listOf(automaticAsComics(), all, videos, comics).forEach { label ->
            val tab = onNodeWithContentDescription(label)
            tab.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            onNodeWithText(label, useUnmergedTree = true).assertExists()
            val tabBounds = tab.getBoundsInRoot()
            val textBounds = onNodeWithText(label, useUnmergedTree = true).getBoundsInRoot()
            val labelShift = ((textBounds.left.value + textBounds.right.value) - (tabBounds.left.value + tabBounds.right.value)) / 2f
            assertTrue(labelShift > 8f, "$label has no leading icon: its label sits centred in the tab")
            assertTrue(tabBounds.bottom.value - tabBounds.top.value >= 48f, "$label is shorter than the 48 dp touch target")
        }
    }

    // why: M3 tabs guidelines, "When a set of tabs cannot fit on screen, use scrollable tabs" (#1420): a label never ellipsizes in a fixed row
    @Test fun fourKindsScrollWhenALabelDoesNotFitItsShare() = runComposeUiTest(300, 200) {
        setContent {
            TestHost(testGraph()) {
                FeedKindSwitcher(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS, FeedKind.COMICS), FeedKind.AUTOMATIC, FeedKind.COMICS, compact = false, onPick = {})
            }
        }
        waitForIdle()
        onNodeWithContentDescription(automaticAsComics()).assertIsSelected().assertIsDisplayed()
        val tab = onNodeWithContentDescription(automaticAsComics()).getBoundsInRoot()
        val text = onNodeWithText(automaticAsComics(), useUnmergedTree = true).getBoundsInRoot()
        assertTrue(text.right <= tab.right, "the Automatic label is cut by its tab")
        onNodeWithContentDescription(comics).assertIsNotDisplayed()
    }

    @Test fun fourKindsThatFitUseAFixedRowOfEqualTabs() = runComposeUiTest(1200, 200) {
        setContent {
            TestHost(testGraph()) {
                FeedKindSwitcher(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS, FeedKind.COMICS), FeedKind.AUTOMATIC, FeedKind.COMICS, compact = false, onPick = {})
            }
        }
        val widths = listOf(automaticAsComics(), all, videos, comics).map { label ->
            val bounds = onNodeWithContentDescription(label).assertIsDisplayed().getBoundsInRoot()
            (bounds.right - bounds.left).value
        }
        assertTrue(widths.max() - widths.min() < 1f, "fixed tabs share the row equally: $widths")
    }

    @Test fun fiveKindsScrollAndShowTheSelectedLastTab() = runComposeUiTest(240, 200) {
        setContent {
            TestHost(testGraph()) {
                FeedKindSwitcher(FeedKind.entries, FeedKind.MUSIC, FeedKind.COMICS, compact = false, onPick = {})
            }
        }
        waitForIdle()
        onNodeWithContentDescription(music).assertIsSelected().assertIsDisplayed()
        onNodeWithContentDescription(automaticAsComics()).assertIsNotDisplayed()
    }

    @Test fun compactScrollsFourKindsAndShowsTheSelectedLastTab() = runComposeUiTest(240, 200) {
        setContent {
            TestHost(testGraph()) {
                FeedKindSwitcher(listOf(FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS, FeedKind.COMICS), FeedKind.COMICS, FeedKind.COMICS, compact = true, onPick = {})
            }
        }
        waitForIdle()
        onNodeWithContentDescription(comics).assertIsSelected().assertIsDisplayed()
        onNodeWithContentDescription(automaticAsComics()).assertIsNotDisplayed()
    }
}
