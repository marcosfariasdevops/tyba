package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.waitUntilAtLeastOneExists
import androidx.compose.ui.test.waitUntilDoesNotExist
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.sfw_style_hide
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.library.LibraryScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SectionContent
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_mark_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_thumbnail
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** docs/ui.md: the SFW eye in the top bar and its entry in the overflow menu, its rows in Settings > Content rating, and the blur over a rated item. */
@OptIn(ExperimentalTestApi::class)
class SfwModeTest : UiTest() {
    // why: the toggle over the library's settings, as a screen's ViewModel wires it from ContentGateUseCase
    @Composable
    private fun Sfw(graph: TestGraph) {
        val toggle by remember { sectionContentGate(graph).sfw() }.collectAsState(SfwToggle())
        SfwAction(toggle) { on -> runBlocking { graph.prefs.set(SfwModePref, on) } }
    }

    private fun adult(rating: ContentRating? = ContentRating.EROTICA) = PlayItem("a", "1", ContentType.VIDEO, "Secret title", "u", "c", "n", durationSeconds = 100, contentRating = rating)

    @Test
    fun theToggleIsHiddenWhileTheLimitIsSuggestive() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE) }
        setContent { TestHost(graph) { Row { Sfw(graph) } } }
        onAllNodesWithTag("sfw-toggle").assertCountEquals(0)
    }

    @Test
    fun theEyeIsInTheBarOnlyWhileSfwModeIsOnAndTurnsItOff() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA) }
        setContent { TestHost(graph) { Row { Sfw(graph) } } }
        waitForIdle()
        onAllNodesWithTag("sfw-toggle").assertCountEquals(0)
        runBlocking { graph.prefs.set(SfwModePref, true) }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("sfw-toggle").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Turn off SFW mode").performClick()
        waitUntil(timeoutMillis = 5_000) { !runBlocking { graph.prefs.prefValue(SfwModePref) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("sfw-toggle").fetchSemanticsNodes().isEmpty() }
    }

    /** The menu of Library's own bar, beside the section's. */
    private fun ComposeUiTest.openLibraryMenu() = onNode(hasContentDescription("More options") and hasAnyAncestor(hasTestTag("library-list-pane"))).performClick()

    @Test
    fun theOverflowTurnsSfwModeOnAndTheEyeComesIntoTheBar() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA) }
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        openLibraryMenu()
        waitUntilAtLeastOneExists(hasTestTag("sfw-item"), 5_000)
        onNodeWithTag("sfw-item").assertIsOff().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox)).performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { graph.prefs.prefValue(SfwModePref) } }
        waitUntilAtLeastOneExists(hasTestTag("sfw-toggle"), 5_000)
        waitUntilDoesNotExist(hasTestTag("sfw-item"), 5_000)
        openLibraryMenu()
        waitUntilAtLeastOneExists(hasTestTag("sfw-item"), 5_000)
        onNodeWithTag("sfw-item").assertIsOn()
    }

    @Test
    fun theOverflowOffersNoSfwModeWhileTheLimitIsSuggestive() = runComposeUiTest(1300, 900) {
        val graph = testGraph()
        runBlocking { graph.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE) }
        setContent { TestHost(graph, shell = testShell(rail = true, large = true)) { LibraryScreen(onPlay = {}, onPlayFrom = { _, _ -> }, onShowPlayer = {}) } }
        openLibraryMenu()
        waitUntilAtLeastOneExists(hasText("Open a book file"), 5_000)
        onNodeWithTag("sfw-item").assertDoesNotExist()
    }

    @Test
    fun theSettingsRowsAreHiddenWhileTheLimitIsSuggestive() = runComposeUiTest {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsPage { SectionContent(testSettingsModel(graph), SettingsSection.RATING, null, rememberSettingsSlots(lock = null, onJoinWatch = {})) } } }
        onNodeWithTag("age-rating").assertExists()
        onAllNodesWithTag("sfw-mode").assertCountEquals(0)
        onAllNodesWithTag("sfw-style").assertCountEquals(0)
    }

    @Test
    fun theStyleChoiceWritesSfwStyle() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA) }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsPage { SectionContent(testSettingsModel(graph), SettingsSection.RATING, null, rememberSettingsSlots(lock = null, onJoinWatch = {})) } } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("sfw-style").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(SfwStyle.BLUR, runBlocking { graph.prefs.prefValue(SfwStylePref) })
        onNodeWithTag("sfw-style").performScrollTo().performClick()
        onNodeWithText(runBlocking { getString(SettingsRes.string.sfw_style_hide) }).performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { graph.prefs.prefValue(SfwStylePref) } == SfwStyle.HIDE }
    }

    @Test
    fun theSwitchRowWritesSfwMode() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(MaxContentRatingPref, ContentRating.EROTICA) }
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SettingsPage { SectionContent(testSettingsModel(graph), SettingsSection.RATING, null, rememberSettingsSlots(lock = null, onJoinWatch = {})) } } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("sfw-mode").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("sfw-mode").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { graph.prefs.prefValue(SfwModePref) } }
    }

    @Test
    fun aBlurredItemShowsTheAdultBadge() = runComposeUiTest {
        val graph = testGraph()
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        setContent { TestHost(graph) { CompositionLocalProvider(LocalContentGate provides gate) { MediaCard(MediaItemUi(adult()), NoMenu, {}) } } }
        onNodeWithText("18+").assertExists()
    }

    @Test
    fun anItemShowsNoBadgeWhenSfwModeIsOffOrItIsRatedSuggestive() = runComposeUiTest {
        val graph = testGraph()
        val off = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = false)
        val on = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalContentGate provides off) { MediaCard(MediaItemUi(adult()), NoMenu, {}) }
                CompositionLocalProvider(LocalContentGate provides on) { MediaCard(MediaItemUi(adult(ContentRating.SUGGESTIVE)), NoMenu, {}) }
            }
        }
        onAllNodesWithText("18+").assertCountEquals(0)
    }

    @Test
    fun theMenuOfABlurredItemNamesNeitherItNorItsCreator() = runComposeUiTest {
        val graph = testGraph()
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        val item = PlayItem("a", "1", ContentType.VIDEO, "Secret title", "u", "c", "Secret creator", contentRating = ContentRating.EROTICA)
        setContent { TestHost(graph) { CompositionLocalProvider(LocalContentGate provides gate) { ItemMenu(true, {}, item, remember { testItemActions(graph).menuEvents() }) } } }
        val (blurred, thumbnails, watched) = runBlocking { Triple(getString(CoreRes.string.sfw_blurred), getString(CoreRes.string.item_menu_thumbnail), getString(CoreRes.string.history_mark_watched)) }
        onNodeWithContentDescription(blurred).assertExists()
        onNodeWithText(watched).assertExists()
        onAllNodesWithText("Secret", substring = true).assertCountEquals(0)
        onAllNodesWithText(thumbnails).assertCountEquals(0)
    }

    @Test
    fun aBlurredCardWithItsCoverBesideShowsNeitherItsCreatorNorItsChapter() = runComposeUiTest {
        val graph = testGraph()
        var name by mutableStateOf("")
        var sfw by mutableStateOf(true)
        setContent {
            TestHost(graph) {
                CompositionLocalProvider(LocalContentGate provides ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = sfw, style = SfwStyle.BLUR)) {
                    val item = PlayItem("a", "1", ContentType.COMIC, "Title", "u", "c", name, contentRating = ContentRating.EROTICA)
                    Box(Modifier.size(400.dp, 340.dp).testTag("card")) { MediaCard(MediaItemUi(item), NoMenu, {}, beside = listOf(CardFact(Icons.Default.Check, name))) }
                }
            }
        }

        fun drawn(shown: String): IntArray {
            name = shown
            waitForIdle()
            val image = onNodeWithTag("card").captureToImage()
            return IntArray(image.width * image.height).also { image.readPixels(it) }
        }

        // why: these lines have no semantics to look for, so a card must be drawn the same whatever they say. One card in one place: a blur is not drawn the same in two places. The arrays stay out of the message, which would be megabytes long
        assertTrue(drawn("iiii").contentEquals(drawn("WWWW")), "a blurred card shows its creator or its chapter")
        sfw = false
        assertFalse(drawn("iiii").contentEquals(drawn("WWWW")), "the pixels do not tell two names apart")
    }

    @Test
    fun aHiddenItemIsNotDrawn() = runComposeUiTest {
        val graph = testGraph()
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.HIDE)
        setContent { TestHost(graph) { CompositionLocalProvider(LocalContentGate provides gate) { MediaCard(MediaItemUi(adult()), NoMenu, {}) } } }
        onAllNodesWithTag("card-thumb").assertCountEquals(0)
    }

    @Test
    fun theSfwEmptyStateExplainsAndTurnsSfwModeOff() = runComposeUiTest {
        val graph = testGraph()
        runBlocking { graph.prefs.set(SfwModePref, true) }
        setContent { TestHost(graph) { GateEmptyState(HiddenBy.SFW_MODE, { runBlocking { graph.prefs.set(SfwModePref, false) } }, onOpenRating = {}) } }
        onNodeWithTag("gate-empty").assertExists()
        onNodeWithText("Everything here is hidden while SFW mode is on.").assertExists()
        onNodeWithText("Turn off SFW mode").performClick()
        waitUntil(timeoutMillis = 5_000) { !runBlocking { graph.prefs.prefValue(SfwModePref) } }
    }

    @Test
    fun theAgeLimitEmptyStateExplainsAndOpensTheRatingSettings() = runComposeUiTest {
        val graph = testGraph()
        var opened = 0
        setContent { TestHost(graph) { GateEmptyState(HiddenBy.AGE_LIMIT, {}, onOpenRating = { opened++ }) } }
        onNodeWithTag("gate-empty").assertExists()
        onNodeWithText("Everything here is above your age limit.").assertExists()
        onAllNodesWithText("Turn off SFW mode").assertCountEquals(0)
        onNodeWithText("Age rating settings").performClick()
        waitUntil(timeoutMillis = 5_000) { opened == 1 }
    }
}
