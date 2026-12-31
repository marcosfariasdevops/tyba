package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ThumbnailVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlin.test.Test
import kotlin.test.assertEquals

/** Cards take their artwork's shape from the item through CardShape (#1424). */
@OptIn(ExperimentalTestApi::class)
class CardShapeTest : UiTest() {
    private fun item(type: ContentType, kind: ItemKind = ItemKind.MEDIA) = PlayItem("test", "i", type, "Title", "https://x/i", kind = kind)

    private fun ComposeUiTest.cardRatio(item: PlayItem): Float {
        setContent { TestHost(testGraph()) { Box(Modifier.width(200.dp)) { MediaCard(MediaItemUi(item), NoMenu, {}) } } }
        val b = onNodeWithTag("card-thumb", useUnmergedTree = true).getBoundsInRoot()
        return b.height.value / b.width.value
    }

    @Test fun aVideoSeriesIsPortrait() = runComposeUiTest {
        assertEquals(1.5f, cardRatio(item(ContentType.VIDEO, ItemKind.SERIES)), 0.01f)
    }

    @Test fun aFilmIsPortrait() = runComposeUiTest {
        assertEquals(1.5f, cardRatio(item(ContentType.VIDEO, ItemKind.WORK)), 0.01f)
    }

    @Test fun aPodcastIsSquare() = runComposeUiTest {
        assertEquals(1f, cardRatio(item(ContentType.PODCAST)), 0.01f)
    }

    @Test fun aSquarePodcastCardFillsTheFrameWithoutTheWaveformRow() = runComposeUiTest {
        val podcast = PlayItem("test", "i", ContentType.PODCAST, "Podcast", "https://x/i", thumbnail = "https://x/p.jpg")
        setContent { TestHost(testGraph()) { Box(Modifier.width(200.dp)) { MediaCard(MediaItemUi(podcast), NoMenu, {}) } } }
        waitForIdle()
        onNodeWithTag("cover-beside-waveform", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun aLandscapePodcastFrameShowsTheCoverBesideTheWaveform() = runComposeUiTest {
        val podcast = PlayItem("test", "i", ContentType.PODCAST, "Podcast", "https://x/i", thumbnail = "https://x/p.jpg")
        setContent { TestHost(testGraph()) { Box(Modifier.width(200.dp)) { MediaCard(MediaItemUi(podcast), NoMenu, {}, shape = CardShape.LANDSCAPE) } } }
        waitForIdle()
        onNodeWithTag("cover-beside-waveform", useUnmergedTree = true).assertExists()
    }

    @Test fun aVideoIsLandscape() = runComposeUiTest {
        assertEquals(9f / 16f, cardRatio(item(ContentType.VIDEO)), 0.01f)
    }

    @Test fun aComicRowThumbnailIsPortrait() = runComposeUiTest {
        val comic = item(ContentType.COMIC)
        setContent { TestHost(testGraph()) { MediaRow(MediaItemUi(comic), NoMenu, {}) } }
        val b = onNodeWithTag("row-thumb", useUnmergedTree = true).getBoundsInRoot()
        assertEquals(1.5f, b.height.value / b.width.value, 0.01f)
    }

    @Test fun aPortraitCardPicksAPortraitVariantBeforeCropping() = runComposeUiTest {
        val comic = item(ContentType.COMIC).copy(
            thumbnail = "https://x/landscape.jpg",
            thumbnailVariants = listOf(
                ThumbnailVariant("wide", listOf(SizedImage("https://x/wide.jpg", 1280, 720))),
                ThumbnailVariant("tall", listOf(SizedImage("https://x/tall.jpg", 400, 600))),
            ),
        )
        setContent {
            TestHost(testGraph()) {
                val candidates = rememberThumbnailCandidates(comic, CardShape.PORTRAIT)
                Text(candidates.joinToString("|"), Modifier.testTag("candidates"))
            }
        }
        onNodeWithText("https://x/tall.jpg|https://x/landscape.jpg").assertExists()
    }
}
