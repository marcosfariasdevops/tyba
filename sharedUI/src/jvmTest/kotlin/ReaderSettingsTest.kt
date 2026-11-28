package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackground
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackgroundPref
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
        setContent { TestHost(library) { ReaderSettings(library, inWork, ReadingMode.PAGED_LTR) {} } }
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
        setContent { TestHost(library) { ReaderSettings(library, loose, ReadingMode.PAGED_LTR) {} } }
        onNodeWithTag("reader-tab-DISPLAY").performClick()
        onNodeWithText("White").performClick()
        waitUntil { runBlocking { library.pref(ReaderBackgroundPref).first() } == ReaderBackground.WHITE }
    }
}
