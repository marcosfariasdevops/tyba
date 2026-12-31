package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MalExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NotExported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NotExportedReason
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/backup.md: the MyAnimeList export rows of Tracking, and what an export says was left out. */
@OptIn(ExperimentalTestApi::class)
class TrackingExportTest : UiTest() {
    @Test fun trackingOffersBothListsAndKeepsItsSettings() = runComposeUiTest(900, 1600) {
        val graph = testGraph()
        setContent { TestHost(graph, shell = testShell(expanded = true)) { SectionContent(testSettingsModel(graph), SettingsSection.TRACKING, SettingsSection.TRACKING, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNode(hasText("Export anime list for MyAnimeList")).assertExists()
        onNode(hasText("Export manga list for MyAnimeList")).assertExists()
        onNode(hasText("Track series you watch")).assertExists()
    }

    @Test fun anExportSaysHowManyWentAndHowManyDidNot() = runBlocking {
        val left = NotExported("New", "Newcomer", NotExportedReason.NO_MAL_ID)
        assertEquals("2 anime exported", MalExport("", comics = false, works = 2, notExported = emptyList()).words())
        assertEquals("1 manga exported. 1 not exported", MalExport("", comics = true, works = 1, notExported = listOf(left)).words())
    }

    @Test fun theWorksLeftOutAreListedWithTheReason() = runComposeUiTest(900, 1200) {
        var open by mutableStateOf(true)
        val left = listOf(
            NotExported("New", "Newcomer", NotExportedReason.NO_MAL_ID),
            NotExported("Other", "Anime Site", NotExportedReason.ANILIST_ONLY),
            NotExported("Twice", "Other Site", NotExportedReason.SAME_MAL_ID),
        )
        setContent { TestHost(testGraph()) { if (open) MalNotExportedDialog(left) { open = false } } }
        onNode(hasText("linked to no MyAnimeList entry", substring = true)).assertExists()
        onNode(hasText("linked to AniList only", substring = true)).assertExists()
        onNode(hasText("same MyAnimeList id", substring = true)).assertExists()
        onNode(hasText("Close")).performClick()
        waitForIdle()
        onNodeWithTag("mal-export-list").assertDoesNotExist()
    }

    @Test fun aBlurredWorkIsListedWithoutItsTitle() = runComposeUiTest(900, 1200) {
        setContent { TestHost(testGraph()) { MalNotExportedDialog(listOf(NotExported("Night", "Newcomer", NotExportedReason.NO_MAL_ID, blurred = true))) {} } }
        onNode(hasText("Newcomer", substring = true)).assertExists()
        onNode(hasContentDescription("Adult content, blurred")).assertExists()
        onNode(hasText("Night", substring = true)).assertDoesNotExist()
    }
}
