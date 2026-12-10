package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ThumbnailVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import kotlin.test.Test

/** #581: the thumbnail viewer lists the source's own image and each variant. */
@OptIn(ExperimentalTestApi::class)
class ThumbnailVariantsDialogTest {
    @Test fun listsTheOwnImageAndEachVariant() = runDesktopComposeUiTest(1000, 800) {
        val item = PlayItem(
            "s",
            "v",
            ContentType.VIDEO,
            "T",
            "https://e/v",
            thumbnail = "https://e/primary.jpg",
            thumbnailVariants = listOf(
                ThumbnailVariant("a", listOf(SizedImage("https://e/a.jpg")), "A"),
                ThumbnailVariant("b", listOf(SizedImage("https://e/b.jpg")), "B"),
            ),
        )
        setContent { TestHost(testLibrary(), shell = testShell(expanded = true)) { ThumbnailVariantsDialog(item, onDismiss = {}) } }
        waitUntil { runCatching { onAllNodesWithText("Thumbnails").fetchSemanticsNodes().isNotEmpty() }.isSuccess }
        onNodeWithText("A").assertExists()
        onNodeWithText("B").assertExists()
    }
}
