package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerStats
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class PlayerStatsTest {
    private fun item(published: Long? = null) = Item("i", ContentType.VIDEO, "t", "u", publishedAtMillis = published)

    @Test fun showsOnlyTheCellsTheItemHas() = runComposeUiTest {
        setContent { MaterialTheme { PlayerStats(Detail(item(), views = 1200, category = "Gaming")) } }
        onNodeWithText("1.2K").assertIsDisplayed()
        onNodeWithText("Views").assertIsDisplayed()
        onNodeWithText("Gaming").assertIsDisplayed()
        onNodeWithText("Likes").assertDoesNotExist()
        onNodeWithText("Chapters").assertDoesNotExist()
        onNodeWithText("Published").assertDoesNotExist()
    }

    @Test fun showsAllFiveWhenPresent() = runComposeUiTest {
        val full = Detail(item(System.currentTimeMillis() - 3 * 86_400_000L), views = 2_500_000, likes = 48_000, category = "Music", chapters = listOf(Chapter("a", 0.0), Chapter("b", 5.0)))
        setContent { MaterialTheme { PlayerStats(full, Modifier.padding(16.dp)) } }
        listOf("Category", "Views", "Chapters", "Likes", "Published", "2.5M", "48K", "2").forEach { onNodeWithText(it).assertIsDisplayed() }
        System.getenv("TYBA_STATS_SHOT")?.let { out ->
            File(out).also { it.parentFile.mkdirs() }.let { f -> ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", f) }
        }
    }

    @Test fun nothingWhenDetailEmpty() = runComposeUiTest {
        setContent { MaterialTheme { PlayerStats(Detail(item())) } }
        onNodeWithText("Views").assertDoesNotExist()
    }
}
