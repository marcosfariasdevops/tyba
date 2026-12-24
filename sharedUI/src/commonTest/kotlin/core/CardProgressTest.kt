package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** docs/ui.md: a card says how far something begun is in the line under its title, and nothing for what is not begun or finished. */
@OptIn(ExperimentalTestApi::class)
class CardProgressTest : UiTest() {
    private val item = PlayItem("s", "i1", ContentType.VIDEO, "Title", "u", durationSeconds = 1_440)

    @Test fun onlyWhatIsBegunAndUnfinishedHasABar() {
        assertEquals(0.5f, begunFraction(0.5f))
        for (fraction in listOf(null, 0f, 1f, 1.2f)) assertNull(begunFraction(fraction), "$fraction")
        assertNull(begunFraction(0.5f, watched = true))
    }

    @Test fun whatIsLeftNeedsATimedItemOfAKnownLength() {
        assertEquals(720_000L, remainingMillis(ContentType.VIDEO, 1_440, 0.5f))
        assertEquals(60_000L, remainingMillis(ContentType.VIDEO, 100, 0.99f))
        assertNull(remainingMillis(ContentType.VIDEO, null, 0.5f))
        assertNull(remainingMillis(ContentType.VIDEO, 1_440, null))
        assertNull(remainingMillis(ContentType.COMIC, 1_440, 0.5f))
    }

    @Test fun aBegunCardSaysWhatIsLeftBesideItsBar() = runComposeUiTest {
        setContent { TestHost(testGraph()) { MediaCard(MediaItemUi(item, ItemStatus(progress = 0.5f)), NoMenu, {}, meta = "Channel") } }
        onNode(hasContentDescription("Title, 12 min left · Channel", substring = true)).assertExists()
        onNodeWithTag("card-progress", useUnmergedTree = true).assertExists()
    }

    @Test fun aRowWithNoOtherWordsHasTheBarUnderItsTitle() = runComposeUiTest {
        setContent { TestHost(testGraph()) { MediaRow(MediaItemUi(item.copy(durationSeconds = null), ItemStatus(progress = 0.5f)), NoMenu, {}) } }
        onNodeWithTag("card-progress", useUnmergedTree = true).assertExists()
    }

    @Test fun aFinishedCardHasNoBar() = runComposeUiTest {
        setContent { TestHost(testGraph()) { MediaCard(MediaItemUi(item, ItemStatus(watched = true, progress = 1f)), NoMenu, {}, meta = "Channel") } }
        onNodeWithTag("card-progress", useUnmergedTree = true).assertDoesNotExist()
        onNode(hasContentDescription("min left", substring = true)).assertDoesNotExist()
    }

    @Test fun theBarIs40dpInANarrowLineAnd64dpInAWideOne() {
        for ((line, bar) in listOf(144 to 40, 216 to 64)) {
            runComposeUiTest {
                setContent { TestHost(testGraph()) { Box(Modifier.width(line.dp)) { ProgressLine(0.5f) } } }
                assertEquals(bar.dp, onNodeWithTag("card-progress", useUnmergedTree = true).getBoundsInRoot().width, "in $line dp")
            }
        }
    }

    @Test fun aTextWithNoRoomBesideTheBarGoesUnderIt() {
        for ((line, under) in listOf(83 to true, 144 to false)) {
            runComposeUiTest {
                setContent { TestHost(testGraph()) { Box(Modifier.width(line.dp)) { ProgressLine(0.5f) { Text("3 chapters", style = MaterialTheme.typography.bodySmall, maxLines = 1) } } } }
                val bar = onNodeWithTag("card-progress", useUnmergedTree = true).getBoundsInRoot()
                val text = onNodeWithText("3 chapters", useUnmergedTree = true).getBoundsInRoot()
                assertEquals(under, text.top >= bar.bottom, "in $line dp: $text by $bar")
                assertEquals(if (under) line.dp else 40.dp, bar.width, "in $line dp")
            }
        }
    }

    @Test fun aGroupsCountLineIsNeverCutByItsBar() {
        for ((cover, fontScale) in listOf(83 to 1f, 121 to 1f, 184 to 1f, 184 to 2f)) {
            assertEquals(countLineWidth(cover, fontScale, null), countLineWidth(cover, fontScale, 0.5f), "the count line without and with a bar on $cover dp at $fontScale")
        }
    }

    /** From 180 dp on a cover joins the numbers line to the count. */
    private fun countLineWidth(cover: Int, fontScale: Float, progress: Float?): Dp {
        var width = 0.dp
        runComposeUiTest {
            val primary = MediaItemUi(PlayItem("s", "c1", ContentType.COMIC, "Chapter 1", "u"))
            val group = WorkGroupUi("k", "Work", ContentType.COMIC, primary, "3 chapters", "Ch. 1–3", "Show entries", "Hide entries", progress = progress)
            val cell = JustifiedCell(cover.dp, 124.dp, 0.dp, 0f, 1f)
            setContent {
                TestHost(testGraph()) {
                    CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                        Box(Modifier.width(cell.width)) { WorkGroupCard(group, NoMenu, GridLayout(FeedDensity.AUTO, 200.dp), {}, expanded = false, onToggleExpanded = {}, cell = cell) }
                    }
                }
            }
            width = onNodeWithText("3 chapters", substring = true, useUnmergedTree = true).getBoundsInRoot().width
        }
        return width
    }
}
