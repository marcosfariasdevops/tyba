package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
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
}
