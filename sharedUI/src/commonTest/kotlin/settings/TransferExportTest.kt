package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NotExported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NotExportedReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SubscriptionsExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testSettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.waitFor
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** docs/backup.md: the export rows of Import and export, and what an export says was left out. */
@OptIn(ExperimentalTestApi::class)
class TransferExportTest : UiTest() {
    @Test fun oneGroupCanBePickedForTheSubscriptionExports() = runComposeUiTest(900, 1200) {
        val graph = testGraph()
        runBlocking { graph.groups.create("Tech") }
        setContent { TestHost(graph) { TransferSection(testSettingsModel(graph), null, rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        onNode(hasText("All subscriptions")).performClick()
        waitFor { onAllNodes(hasText("Tech")).fetchSemanticsNodes().size == 1 }
        onNode(hasText("Tech")).performClick()
        waitForIdle()
        onNodeWithTag("choice-dialog").assertDoesNotExist()
        onNode(hasText("Tech")).assertExists()
    }

    @Test fun anExportSaysHowManyWereLeftOutAndWhy() = runBlocking {
        assertEquals("2 channels exported", SubscriptionsExport("", 2, 0).words())
        assertEquals("1 channel exported. 3 left out: only YouTube channels fit this file", SubscriptionsExport("", 1, 3).words())
        val left = NotExported("New", "Newcomer", NotExportedReason.NO_SOURCE)
        assertEquals("2 comics exported", MihonExport(byteArrayOf(), 2, emptyList()).words())
        assertEquals("1 comic exported. 1 not exported", MihonExport(byteArrayOf(), 1, listOf(left)).words())
    }

    @Test fun theComicsLeftOutAreListedWithTheReason() = runComposeUiTest(900, 1200) {
        var open by mutableStateOf(true)
        val left = listOf(NotExported("New", "Newcomer", NotExportedReason.NO_SOURCE), NotExported("Lost", "Manga Site", NotExportedReason.NO_LINK))
        setContent { TestHost(testGraph()) { if (open) MihonNotExportedDialog(left) { open = false } } }
        onNode(hasText("New")).assertExists()
        onNode(hasText("Newcomer", substring = true)).assertExists()
        onNode(hasText("it has no link", substring = true, ignoreCase = true)).assertExists()
        onNode(hasText("Close")).performClick()
        waitForIdle()
        onNodeWithTag("mihon-export-list").assertDoesNotExist()
    }

    @Test fun aBlurredComicIsListedWithoutItsTitle() = runComposeUiTest(900, 1200) {
        setContent { TestHost(testGraph()) { MihonNotExportedDialog(listOf(NotExported("Night", "Newcomer", NotExportedReason.NO_SOURCE, blurred = true))) {} } }
        onNode(hasText("Newcomer", substring = true)).assertExists()
        onNode(hasContentDescription("Adult content, blurred")).assertExists()
        onNode(hasText("Night", substring = true)).assertDoesNotExist()
    }

    @Test fun theListsOfMihonHaveTheNamesTheyHaveHere() = runComposeUiTest {
        var slots: SettingsSlots? = null
        setContent { TestHost(testGraph()) { slots = rememberSettingsSlots(lock = null, onJoinWatch = {}) } }
        waitForIdle()
        val name = checkNotNull(slots).comicListName
        val names = runBlocking { TrackStatus.entries.map { name(it) } }
        assertEquals(TrackStatus.entries.size, names.distinct().size)
        assertEquals("Reading", names[TrackStatus.CURRENT.ordinal])
    }
}
