package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Skeletons take the real card's shape for every [CardShape], and [DelayedSkeleton] waits before it shows (#1425). */
@OptIn(ExperimentalTestApi::class)
class SkeletonShapeTest : UiTest() {
    private fun item(type: ContentType) = PlayItem("test", "i", type, "Title", "https://x/i")

    private fun ComposeUiTest.assertSkeletonCardMatchesMediaCard(shape: CardShape, type: ContentType) {
        setContent {
            TestHost(testGraph()) {
                Column(Modifier.width(200.dp)) {
                    SkeletonCard(shape = shape)
                    MediaCard(MediaItemUi(item(type)), NoMenu, {})
                }
            }
        }
        waitForIdle()
        val skeleton = onNodeWithTag("skeleton-thumb", useUnmergedTree = true).getBoundsInRoot()
        val card = onNodeWithTag("card-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(card.width.value, skeleton.width.value, 0.5f)
        assertEquals(card.height.value, skeleton.height.value, 0.5f)
        assertEquals(card.height.value / card.width.value, skeleton.height.value / skeleton.width.value, 0.01f)
    }

    private fun ComposeUiTest.assertSkeletonRowMatchesMediaRow(shape: CardShape, type: ContentType) {
        setContent {
            TestHost(testGraph()) {
                Column(Modifier.width(400.dp)) {
                    SkeletonRow(shape = shape)
                    MediaRow(MediaItemUi(item(type)), NoMenu, {})
                }
            }
        }
        waitForIdle()
        val skeleton = onNodeWithTag("skeleton-thumb", useUnmergedTree = true).getBoundsInRoot()
        val row = onNodeWithTag("row-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(row.width.value, skeleton.width.value, 0.5f)
        assertEquals(row.height.value, skeleton.height.value, 0.5f)
        assertEquals(row.height.value / row.width.value, skeleton.height.value / skeleton.width.value, 0.01f)
    }

    @Test fun aLandscapeSkeletonCardMatchesAMediaCard() = runComposeUiTest {
        assertSkeletonCardMatchesMediaCard(CardShape.LANDSCAPE, ContentType.VIDEO)
    }

    @Test fun aPortraitSkeletonCardMatchesAMediaCard() = runComposeUiTest {
        assertSkeletonCardMatchesMediaCard(CardShape.PORTRAIT, ContentType.COMIC)
    }

    @Test fun aSquareSkeletonCardMatchesAMediaCard() = runComposeUiTest {
        assertSkeletonCardMatchesMediaCard(CardShape.SQUARE, ContentType.MUSIC)
    }

    @Test fun aLandscapeSkeletonRowMatchesAMediaRow() = runComposeUiTest {
        assertSkeletonRowMatchesMediaRow(CardShape.LANDSCAPE, ContentType.VIDEO)
    }

    @Test fun aPortraitSkeletonRowMatchesAMediaRow() = runComposeUiTest {
        assertSkeletonRowMatchesMediaRow(CardShape.PORTRAIT, ContentType.COMIC)
    }

    @Test fun aSquareSkeletonRowMatchesAMediaRow() = runComposeUiTest {
        assertSkeletonRowMatchesMediaRow(CardShape.SQUARE, ContentType.MUSIC)
    }

    @Test fun delayedSkeletonComposesNothingUntilTheDelayPasses() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            TestHost(testGraph()) {
                DelayedSkeleton(delayMillis = 200) { Text("Ready", Modifier.testTag("delayed")) }
            }
        }
        onNodeWithTag("delayed").assertDoesNotExist()
        mainClock.advanceTimeBy(150)
        onNodeWithTag("delayed").assertDoesNotExist()
        mainClock.advanceTimeBy(100)
        onNodeWithTag("delayed").assertExists()
    }

    @Test fun theLastCardShapePrefIsDeviceLocalAndReadsUnknownAsLandscape() {
        val pref = lastCardShapePref("browse/source")
        assertEquals("device.lastCardShape.browse/source", pref.key)
        assertEquals(PrefScope.DEVICE, pref.scope)
        assertEquals(CardShape.LANDSCAPE, pref.default)
        assertEquals("PORTRAIT", pref.encode(CardShape.PORTRAIT))
        assertEquals(CardShape.PORTRAIT, pref.decode("PORTRAIT"))
        assertNull(pref.decode("DIAGONAL"))
    }

    @Test fun lastShapeStartsAsLandscape() = runComposeUiTest {
        var shape: CardShape? = null
        val graph = testGraph()
        setContent { TestHost(graph) { shape = rememberPref(graph.prefs, lastCardShapePref("browse/source")).value } }
        waitForIdle()
        assertEquals(CardShape.LANDSCAPE, shape)
    }
}
