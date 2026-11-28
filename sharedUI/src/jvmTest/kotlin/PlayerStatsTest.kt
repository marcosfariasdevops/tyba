package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerStatsRow
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PlayerStatsTest {
    private fun item(published: Long? = null) = Item("i", ContentType.VIDEO, "t", "u", publishedAtMillis = published)

    @Test fun showsOnlyTheCellsTheItemHas() = runComposeUiTest {
        setContent { MaterialTheme { PlayerStatsRow(Detail(item(), views = 1200, category = "Gaming"), null) } }
        onNodeWithText("1.2K").assertIsDisplayed()
        onNodeWithText("Views").assertIsDisplayed()
        onNodeWithText("Gaming").assertIsDisplayed()
        onNodeWithText("Likes").assertDoesNotExist()
        onNodeWithText("Chapters").assertDoesNotExist()
        onNodeWithText("Published").assertDoesNotExist()
    }

    private fun shot(widthDp: Int) = runComposeUiTest {
        val full = Detail(item(System.currentTimeMillis() - 3 * 86_400_000L), views = 2_500_000, category = "Music", chapters = listOf(Chapter("a", 0.0), Chapter("b", 5.0)))
        setContent { MaterialTheme { PlayerStatsRow(full, 48_000, Modifier.width(widthDp.dp).padding(16.dp)) } }
        listOf("Category", "Views", "Chapters", "Likes", "Published", "2.5M", "48K").forEach { onNodeWithText(it).assertExists() }
        System.getenv("TYBA_STATS_SHOT")?.let { out ->
            File(out.replace(".png", "-$widthDp.png")).also { it.parentFile.mkdirs() }.let { f -> ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", f) }
        }
    }

    @Test fun showsAllFiveWhenWide() = shot(1000)

    @Test fun showsAllFiveWhenNarrow() = shot(360)

    @Test fun nothingWhenDetailEmpty() = runComposeUiTest {
        setContent { MaterialTheme { PlayerStatsRow(Detail(item()), null) } }
        onNodeWithText("Views").assertDoesNotExist()
    }
}
