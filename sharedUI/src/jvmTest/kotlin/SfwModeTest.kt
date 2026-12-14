package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.library.sectionContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sfw_style_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SectionContent
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsPage
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/ui.md: the SFW toggle in the top bar, its rows in Settings > Content rating, and the blur over a rated item. */
@OptIn(ExperimentalTestApi::class)
class SfwModeTest {
    // why: the toggle over the library's settings, as a screen's ViewModel wires it from ContentGateUseCase
    @Composable
    private fun Sfw(library: Library) {
        val toggle by remember { sectionContentGate(library).sfw() }.collectAsState(SfwToggle())
        SfwAction(toggle) { on -> runBlocking { library.prefs.set(SfwModePref, on) } }
    }

    private fun adult(rating: ContentRating? = ContentRating.EROTICA) = PlayItem("a", "1", ContentType.VIDEO, "Secret title", "u", "c", "n", durationSeconds = 100, contentRating = rating)

    @Test
    fun theToggleIsHiddenWhileTheLimitIsSuggestive() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.prefs.set(MaxContentRatingPref, ContentRating.SUGGESTIVE) }
        setContent { TestHost(library) { Row { Sfw(library) } } }
        onAllNodesWithTag("sfw-toggle").assertCountEquals(0)
    }

    @Test
    fun theToggleShowsAboveSuggestiveAndWritesSfwMode() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.prefs.set(MaxContentRatingPref, ContentRating.EROTICA) }
        setContent { TestHost(library) { Row { Sfw(library) } } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("sfw-toggle").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("sfw-toggle").performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefs.prefValue(SfwModePref) } }
        onNodeWithTag("sfw-toggle").performClick()
        waitUntil(timeoutMillis = 5_000) { !runBlocking { library.prefs.prefValue(SfwModePref) } }
    }

    @Test
    fun theSettingsRowsAreHiddenWhileTheLimitIsSuggestive() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsPage { SectionContent(testSettingsModel(library), SettingsSection.RATING, null) } } }
        onNodeWithTag("age-rating").assertExists()
        onAllNodesWithTag("sfw-mode").assertCountEquals(0)
        onAllNodesWithTag("sfw-style").assertCountEquals(0)
    }

    @Test
    fun theStyleChoiceWritesSfwStyle() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.prefs.set(MaxContentRatingPref, ContentRating.EROTICA) }
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsPage { SectionContent(testSettingsModel(library), SettingsSection.RATING, null) } } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("sfw-style").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(SfwStyle.BLUR, runBlocking { library.prefs.prefValue(SfwStylePref) })
        onNodeWithTag("sfw-style").performScrollTo().performClick()
        onNodeWithText(runBlocking { getString(Res.string.sfw_style_hide) }).performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefs.prefValue(SfwStylePref) } == SfwStyle.HIDE }
    }

    @Test
    fun theSwitchRowWritesSfwMode() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.prefs.set(MaxContentRatingPref, ContentRating.EROTICA) }
        setContent { TestHost(library, shell = testShell(expanded = true)) { SettingsPage { SectionContent(testSettingsModel(library), SettingsSection.RATING, null) } } }
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithTag("sfw-mode").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("sfw-mode").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { library.prefs.prefValue(SfwModePref) } }
    }

    @Test
    fun aBlurredItemShowsTheAdultBadge() = runComposeUiTest {
        val library = testLibrary()
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        setContent { TestHost(library) { CompositionLocalProvider(LocalContentGate provides gate) { MediaCard(MediaItemUi(adult()), NoMenu, {}) } } }
        onNodeWithText("18+").assertExists()
    }

    @Test
    fun anItemShowsNoBadgeWhenSfwModeIsOffOrItIsRatedSuggestive() = runComposeUiTest {
        val library = testLibrary()
        val off = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = false)
        val on = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.BLUR)
        setContent {
            TestHost(library) {
                CompositionLocalProvider(LocalContentGate provides off) { MediaCard(MediaItemUi(adult()), NoMenu, {}) }
                CompositionLocalProvider(LocalContentGate provides on) { MediaCard(MediaItemUi(adult(ContentRating.SUGGESTIVE)), NoMenu, {}) }
            }
        }
        onAllNodesWithText("18+").assertCountEquals(0)
    }

    @Test
    fun aHiddenItemIsNotDrawn() = runComposeUiTest {
        val library = testLibrary()
        val gate = ContentGate(max = ContentRating.PORNOGRAPHIC, sfwMode = true, style = SfwStyle.HIDE)
        setContent { TestHost(library) { CompositionLocalProvider(LocalContentGate provides gate) { MediaCard(MediaItemUi(adult()), NoMenu, {}) } } }
        onAllNodesWithTag("card-thumb").assertCountEquals(0)
    }

    @Test
    fun theSfwEmptyStateExplainsAndTurnsSfwModeOff() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.prefs.set(SfwModePref, true) }
        setContent { TestHost(library) { GateEmptyState(HiddenBy.SFW_MODE, { runBlocking { library.prefs.set(SfwModePref, false) } }, onOpenRating = {}) } }
        onNodeWithTag("gate-empty").assertExists()
        onNodeWithText("Everything here is hidden while SFW mode is on.").assertExists()
        onNodeWithText("Turn off SFW mode").performClick()
        waitUntil(timeoutMillis = 5_000) { !runBlocking { library.prefs.prefValue(SfwModePref) } }
    }

    @Test
    fun theAgeLimitEmptyStateExplainsAndOpensTheRatingSettings() = runComposeUiTest {
        val library = testLibrary()
        var opened = 0
        setContent { TestHost(library) { GateEmptyState(HiddenBy.AGE_LIMIT, {}, onOpenRating = { opened++ }) } }
        onNodeWithTag("gate-empty").assertExists()
        onNodeWithText("Everything here is above your age limit.").assertExists()
        onAllNodesWithText("Turn off SFW mode").assertCountEquals(0)
        onNodeWithText("Age rating settings").performClick()
        waitUntil(timeoutMillis = 5_000) { opened == 1 }
    }
}
