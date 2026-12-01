package io.gitlab.marcosfariasdev.tyba.sharedui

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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageDim
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageDimPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackgroundPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SplitWidePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ReaderSettingsTest {
    private val inWork = PlayItem("s", "c1", ContentType.COMIC, "Chapter 1", "u", entry = EntryRef("w", "Work"))
    private val loose = PlayItem("s", "c2", ContentType.COMIC, "Chapter", "u")

    @Test fun aChangeInTheSheetIsSavedForTheWorkAndUseDefaultsDropsIt() = runComposeUiTest {
        val library = testLibrary()
        runBlocking { library.set(ReaderBackgroundPref, ReaderBackground.GRAY) }
        setContent { TestHost(library) { ReaderSettings(library, inWork, ReadingMode.PAGED_LTR, {}) {} } }
        onNodeWithTag("reader-use-defaults").assertIsNotEnabled()
        onNodeWithTag("reader-tab-DISPLAY").performClick()
        onNodeWithText("White").performClick()
        waitUntil { runBlocking { library.pref(workReaderPref(ReaderBackgroundPref, "s", "w")).first() } == ReaderBackground.WHITE }
        assertEquals(ReaderBackground.GRAY, runBlocking { library.pref(ReaderBackgroundPref).first() }, "the default is untouched")
        onNodeWithTag("reader-use-defaults").assertIsEnabled().performClick()
        waitUntil { runBlocking { library.pref(workReaderPref(ReaderBackgroundPref, "s", "w")).first() } == null }
    }

    @Test fun aChapterOutsideAWorkChangesTheDefault() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { ReaderSettings(library, loose, ReadingMode.PAGED_LTR, {}) {} } }
        onNodeWithTag("reader-tab-DISPLAY").performClick()
        onNodeWithText("White").performClick()
        waitUntil { runBlocking { library.pref(ReaderBackgroundPref).first() } == ReaderBackground.WHITE }
    }

    @Test fun theLayoutTabHoldsTheSplitAndCropSwitchesForPagedModes() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { ReaderSettings(library, inWork, ReadingMode.PAGED_LTR, {}) {} } }
        onNodeWithTag("reader-tab-LAYOUT").performClick()
        onNodeWithText("Split wide pages").performScrollTo().assertExists()
        onNodeWithText("Crop borders").performScrollTo().assertExists()
        onAllNodes(isToggleable())[1].performScrollTo().performClick()
        waitUntil { runBlocking { library.pref(workReaderPref(SplitWidePagesPref, "s", "w")).first() } == false }
        assertEquals(true, runBlocking { library.pref(SplitWidePagesPref).first() }, "the default is untouched")
    }

    @Test fun theVerticalModeOffersCropButNoSplit() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { ReaderSettings(library, inWork, ReadingMode.VERTICAL, {}) {} } }
        onNodeWithTag("reader-tab-LAYOUT").performClick()
        onNodeWithText("Crop borders").performScrollTo().assertExists()
        onNodeWithText("Split wide pages").assertDoesNotExist()
        onAllNodes(isToggleable())[0].performScrollTo().performClick()
        waitUntil { runBlocking { library.pref(workReaderPref(CropBordersPref, "s", "w")).first() } == true }
    }

    @Test fun theDisplayTabDimsAndTurnsPagesGray() = runComposeUiTest {
        val library = testLibrary()
        setContent { TestHost(library) { ReaderSettings(library, inWork, ReadingMode.PAGED_LTR, {}) {} } }
        onNodeWithTag("reader-tab-DISPLAY").performClick()
        onNodeWithText("High").performScrollTo().performClick()
        waitUntil { runBlocking { library.pref(workReaderPref(PageDimPref, "s", "w")).first() } == PageDim.HIGH }
        onAllNodes(isToggleable())[1].performScrollTo().performClick()
        waitUntil { runBlocking { library.pref(workReaderPref(GrayscalePref, "s", "w")).first() } == true }
        onNodeWithText("Fullscreen").performScrollTo().assertExists()
    }

    @Test fun showTapZonesAsksTheReaderForTheOverlay() = runComposeUiTest {
        val library = testLibrary()
        var shown = 0
        setContent { TestHost(library) { ReaderSettings(library, inWork, ReadingMode.PAGED_LTR, { shown++ }) {} } }
        onNodeWithText("Left and right").assertExists()
        onNodeWithText("Kindle-like").assertExists()
        onNodeWithText("L-shaped").assertExists()
        onNodeWithTag("reader-show-zones").performClick()
        assertEquals(1, shown)
    }
}
