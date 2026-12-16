package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.ThumbnailVariant
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.SaveThumbnailVariantsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.ManualDownloadsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** #581: the thumbnail viewer lists own/DeArrow/source/saved variants, pins/resets, and exposes the save-variants setting. */
@OptIn(ExperimentalTestApi::class)
class ThumbnailVariantsDialogTest : UiTest() {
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

    // why: the chooser's own ViewModel over the test library, with a fake fetcher instead of the network
    @Composable
    private fun Chooser(lib: TestGraph, item: PlayItem, deArrowThumbnail: String?, fetch: ThumbnailFetcher) {
        val vm = remember(item) { ThumbnailVariantsViewModel(item, lib.artwork, lib.prefs, fetch) }
        val state by vm.uiState.collectAsState()
        ThumbnailVariantsDialog(item, state, vm.events, deArrowThumbnail, onDismiss = {})
    }

    @Test fun listsTheOwnImageAndEachVariant() = runComposeUiTest(1000, 800) {
        val lib = testGraph()
        val item = sampleItem()
        setContent {
            TestHost(lib, shell = testShell(expanded = true)) {
                Chooser(lib, item, null, { null })
            }
        }
        waitUntil { runCatching { onAllNodesWithText("Thumbnails").fetchSemanticsNodes().isNotEmpty() }.isSuccess }
        onNodeWithText("A").assertExists()
        onNodeWithText("B").assertExists()
    }

    @Test fun includesDeArrowVariantWhenProvided() = runComposeUiTest(1000, 800) {
        val lib = testGraph()
        val item = sampleItem()
        setContent {
            TestHost(lib, shell = testShell(expanded = true)) {
                Chooser(lib, item, "https://da.test/thumb.jpg", { null })
            }
        }
        waitUntil { runCatching { onAllNodesWithText("DeArrow").fetchSemanticsNodes().isNotEmpty() }.isSuccess }
        onNodeWithText("DeArrow").assertExists()
    }

    @Test fun tappingAVariantPinsItAndResetClearsThePin() = runComposeUiTest(1000, 800) {
        val lib = testGraph()
        val item = sampleItem()
        val payload = byteArrayOf(1, 2, 3)
        setContent {
            TestHost(lib, shell = testShell(expanded = true)) {
                Chooser(lib, item, null, { payload })
            }
        }
        waitUntil { runCatching { onAllNodesWithText("A").fetchSemanticsNodes().isNotEmpty() }.isSuccess }
        onNodeWithText("A").performClick()
        waitUntil { runBlocking { lib.artwork.pinnedThumbnailRow("s", "v").first()?.variantId == "a" } }
        onNodeWithText("Pinned").assertExists()

        onNodeWithText("Use the source image").performClick()
        waitUntil { runBlocking { lib.artwork.pinnedThumbnailRow("s", "v").first() == null } }
        assertNull(runBlocking { lib.artwork.pinnedThumbnailRow("s", "v").first() })
    }

    @Test fun saveVariantsStoresAndShowsDroppedVariantsOffline() = runComposeUiTest(1000, 800) {
        val lib = testGraph()
        runBlocking { lib.prefs.set(SaveThumbnailVariantsPref, true) }
        val bytesByUrl = mapOf(
            "https://e/primary.jpg" to byteArrayOf(10),
            "https://e/a.jpg" to byteArrayOf(20),
            "https://e/b.jpg" to byteArrayOf(30),
        )
        var dropped by mutableStateOf(false)
        setContent {
            TestHost(lib, shell = testShell(expanded = true)) {
                if (!dropped) {
                    Chooser(lib, sampleItem(), null, { url -> bytesByUrl[url] })
                } else {
                    Chooser(lib, sampleItem(variants = emptyList()), null, { null })
                }
            }
        }
        waitUntil { runBlocking { setOf("a", "b").all { it in lib.artwork.storedThumbnails("s", "v").first() } } }

        dropped = true
        waitUntil { runCatching { onAllNodesWithText("Saved variant").fetchSemanticsNodes().size >= 2 }.isSuccess }
        onAllNodesWithText("Saved variant")[0].performClick()
        waitUntil { runBlocking { lib.artwork.pinnedThumbnailRow("s", "v").first() != null } }
        val pinned = runBlocking { lib.artwork.pinnedThumbnailRow("s", "v").first() }!!
        assertEquals("a", pinned.variantId)
        assertContentEquals(byteArrayOf(20), pinned.image)
    }

    @Test fun manualDownloadsSectionRendersAndTogglesSaveVariantsPref() = runComposeUiTest(1000, 800) {
        val lib = testGraph()
        setContent {
            TestHost(lib, shell = testShell(expanded = true)) {
                Column { ManualDownloadsSection(testSettingsModel(lib), SettingsSection.MANUAL) }
            }
        }
        waitUntil { runCatching { onAllNodesWithText("Keep every thumbnail variant").fetchSemanticsNodes().isNotEmpty() }.isSuccess }
        onNodeWithText("Keep every thumbnail variant").performClick()
        waitUntil { runBlocking { lib.prefs.prefValue(SaveThumbnailVariantsPref) } }
        assertTrue(runBlocking { lib.prefs.prefValue(SaveThumbnailVariantsPref) })
    }
}
