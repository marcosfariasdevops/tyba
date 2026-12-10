package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ThumbnailVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SaveThumbnailVariantsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pinnedThumbnailRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.storedThumbnails
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #581: the thumbnail viewer lists own/DeArrow/source/saved variants, pins/resets, and exposes the save-variants setting. */
@OptIn(ExperimentalTestApi::class)
class ThumbnailVariantsDialogTest {
    private fun sampleItem(
        variants: List<ThumbnailVariant> = listOf(
            ThumbnailVariant("a", listOf(SizedImage("https://e/a.jpg")), "A"),
            ThumbnailVariant("b", listOf(SizedImage("https://e/b.jpg")), "B"),
        ),
    ) = PlayItem(
        "s",
        "v",
        ContentType.VIDEO,
        "T",
        "https://e/v",
        thumbnail = "https://e/primary.jpg",
        thumbnailVariants = variants,
    )

    @Test fun listsTheOwnImageAndEachVariant() = runDesktopComposeUiTest(1000, 800) {
        val item = sampleItem()
        setContent {
            TestHost(testLibrary(), shell = testShell(expanded = true)) {
                ThumbnailVariantsDialog(item, onDismiss = {}, deArrowThumbnail = null, fetchImage = { null })
            }
        }
        waitUntil { runCatching { onAllNodesWithText("Thumbnails").fetchSemanticsNodes().isNotEmpty() }.isSuccess }
        onNodeWithText("A").assertExists()
        onNodeWithText("B").assertExists()
    }

    @Test fun includesDeArrowVariantWhenProvided() = runDesktopComposeUiTest(1000, 800) {
        val item = sampleItem()
        setContent {
            TestHost(testLibrary(), shell = testShell(expanded = true)) {
                ThumbnailVariantsDialog(item, onDismiss = {}, deArrowThumbnail = "https://da.test/thumb.jpg", fetchImage = { null })
            }
        }
        waitUntil { runCatching { onAllNodesWithText("DeArrow").fetchSemanticsNodes().isNotEmpty() }.isSuccess }
        onNodeWithText("DeArrow").assertExists()
    }

    @Test fun tappingAVariantPinsItAndResetClearsThePin() = runDesktopComposeUiTest(1000, 800) {
        val lib = testLibrary()
        val item = sampleItem()
        val payload = byteArrayOf(1, 2, 3)
        setContent {
            TestHost(lib, shell = testShell(expanded = true)) {
                ThumbnailVariantsDialog(item, onDismiss = {}, deArrowThumbnail = null, fetchImage = { payload })
            }
        }
        waitUntil { runCatching { onAllNodesWithText("A").fetchSemanticsNodes().isNotEmpty() }.isSuccess }
        onNodeWithText("A").performClick()
        waitUntil { runBlocking { lib.pinnedThumbnailRow("s", "v").first()?.variantId == "a" } }
        onNodeWithText("Pinned").assertExists()

        onNodeWithText("Use the source image").performClick()
        waitUntil { runBlocking { lib.pinnedThumbnailRow("s", "v").first() == null } }
        assertNull(runBlocking { lib.pinnedThumbnailRow("s", "v").first() })
    }

    @Test fun saveVariantsStoresAndShowsDroppedVariantsOffline() = runDesktopComposeUiTest(1000, 800) {
        val db = testDatabase()
        val lib = testLibrary(db)
        runBlocking { lib.set(SaveThumbnailVariantsPref, true) }
        val bytesByUrl = mapOf(
            "https://e/primary.jpg" to byteArrayOf(10),
            "https://e/a.jpg" to byteArrayOf(20),
            "https://e/b.jpg" to byteArrayOf(30),
        )
        var dropped by mutableStateOf(false)
        setContent {
            TestHost(lib, shell = testShell(expanded = true)) {
                if (!dropped) {
                    ThumbnailVariantsDialog(sampleItem(), onDismiss = {}, deArrowThumbnail = null, fetchImage = { url -> bytesByUrl[url] })
                } else {
                    ThumbnailVariantsDialog(sampleItem(variants = emptyList()), onDismiss = {}, deArrowThumbnail = null, fetchImage = { null })
                }
            }
        }
        waitUntil { runBlocking { setOf("a", "b").all { it in lib.storedThumbnails("s", "v").first() } } }

        dropped = true
        waitUntil { runCatching { onAllNodesWithText("Saved variant").fetchSemanticsNodes().size >= 2 }.isSuccess }
        onAllNodesWithText("Saved variant")[0].performClick()
        waitUntil { runBlocking { lib.pinnedThumbnailRow("s", "v").first() != null } }
        val pinned = runBlocking { lib.pinnedThumbnailRow("s", "v").first() }!!
        assertEquals("a", pinned.variantId)
        assertContentEquals(byteArrayOf(20), pinned.image)
    }

    @Test fun manualDownloadsSectionRendersAndTogglesSaveVariantsPref() = runDesktopComposeUiTest(1000, 800) {
        val lib = testLibrary()
        setContent {
            TestHost(lib, shell = testShell(expanded = true)) {
                Column { ManualDownloadsSection(lib, SettingsSection.MANUAL) }
            }
        }
        waitUntil { runCatching { onAllNodesWithText("Keep every thumbnail variant").fetchSemanticsNodes().isNotEmpty() }.isSuccess }
        onNodeWithText("Keep every thumbnail variant").performClick()
        waitUntil { runBlocking { lib.prefValue(SaveThumbnailVariantsPref) } }
        assertTrue(runBlocking { lib.prefValue(SaveThumbnailVariantsPref) })
    }
}
