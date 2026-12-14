package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CropBordersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GrayscalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageDim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageDimPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackgroundPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SplitWidePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ReaderSettingsTest {
    private val inWork = PlayItem("s", "c1", ContentType.COMIC, "Chapter 1", "u", entry = EntryRef("w", "Work"))
    private val loose = PlayItem("s", "c2", ContentType.COMIC, "Chapter", "u")

    // why: the sheet as the reader shows it, its Use defaults over the reader's ViewModel
    @Composable
    private fun Sheet(library: Library, chapter: PlayItem, mode: ReadingMode, onShowZones: () -> Unit = {}) {
        val viewModel = remember { testReaderViewModel(library, chapter) }
        val state by viewModel.uiState.collectAsState()
        ReaderSettings(library.prefs, LocalPlayerUi.current.platform.levels, chapter, mode, state.overridden, viewModel::resetToDefaults, onShowZones) {}
    }

    @Test fun aChangeInTheSheetIsSavedForTheWorkAndUseDefaultsDropsIt() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.prefs.set(ReaderBackgroundPref, ReaderBackground.GRAY) }
        setContent { TestHost(library) { Sheet(library, inWork, ReadingMode.PAGED_LTR) } }
        onNodeWithTag("reader-use-defaults").assertIsNotEnabled()
        onNodeWithTag("reader-tab-DISPLAY").performClick()
        onNodeWithText("White").performClick()
        waitUntil { runBlocking { library.prefs.pref(workReaderPref(ReaderBackgroundPref, "s", "w")).first() } == ReaderBackground.WHITE }
        assertEquals(ReaderBackground.GRAY, runBlocking { library.prefs.pref(ReaderBackgroundPref).first() }, "the default is untouched")
        onNodeWithTag("reader-use-defaults").assertIsEnabled().performClick()
        waitUntil { runBlocking { library.prefs.pref(workReaderPref(ReaderBackgroundPref, "s", "w")).first() } == null }
    }

    @Test fun aChapterOutsideAWorkChangesTheDefault() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { Sheet(library, loose, ReadingMode.PAGED_LTR) } }
        onNodeWithTag("reader-tab-DISPLAY").performClick()
        onNodeWithText("White").performClick()
        waitUntil { runBlocking { library.prefs.pref(ReaderBackgroundPref).first() } == ReaderBackground.WHITE }
    }

    @Test fun theLayoutTabHoldsTheSplitAndCropSwitchesForPagedModes() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { Sheet(library, inWork, ReadingMode.PAGED_LTR) } }
        onNodeWithTag("reader-tab-LAYOUT").performClick()
        onNodeWithText("Split wide pages").performScrollTo().assertExists()
        onNodeWithText("Crop borders").performScrollTo().assertExists()
        onAllNodes(isToggleable())[1].performScrollTo().performClick()
        waitUntil { runBlocking { library.prefs.pref(workReaderPref(SplitWidePagesPref, "s", "w")).first() } == false }
        assertEquals(true, runBlocking { library.prefs.pref(SplitWidePagesPref).first() }, "the default is untouched")
    }

    @Test fun theVerticalModeOffersCropButNoSplit() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { Sheet(library, inWork, ReadingMode.VERTICAL) } }
        onNodeWithTag("reader-tab-LAYOUT").performClick()
        onNodeWithText("Crop borders").performScrollTo().assertExists()
        onNodeWithText("Split wide pages").assertDoesNotExist()
        onAllNodes(isToggleable())[0].performScrollTo().performClick()
        waitUntil { runBlocking { library.prefs.pref(workReaderPref(CropBordersPref, "s", "w")).first() } == true }
    }

    @Test fun theDisplayTabDimsAndTurnsPagesGray() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { Sheet(library, inWork, ReadingMode.PAGED_LTR) } }
        onNodeWithTag("reader-tab-DISPLAY").performClick()
        onNodeWithText("High").performScrollTo().performClick()
        waitUntil { runBlocking { library.prefs.pref(workReaderPref(PageDimPref, "s", "w")).first() } == PageDim.HIGH }
        onAllNodes(isToggleable())[1].performScrollTo().performClick()
        waitUntil { runBlocking { library.prefs.pref(workReaderPref(GrayscalePref, "s", "w")).first() } == true }
        onNodeWithText("Fullscreen").performScrollTo().assertExists()
    }

    @Test fun showTapZonesAsksTheReaderForTheOverlay() = runComposeUiTest {
        val library = testLibrary()
        var shown = 0
        setContent { TestHost(library) { Sheet(library, inWork, ReadingMode.PAGED_LTR, { shown++ }) } }
        onNodeWithText("Left and right").assertExists()
        onNodeWithText("Kindle-like").assertExists()
        onNodeWithText("L-shaped").assertExists()
        onNodeWithTag("reader-show-zones").performClick()
        assertEquals(1, shown)
    }
}
