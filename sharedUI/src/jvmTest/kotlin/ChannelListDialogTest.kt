package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testDatabase
import kotlin.test.Test
import kotlin.test.assertEquals

/** #577: the channel list dialog lists every channel and opens the tapped one. */
@OptIn(ExperimentalTestApi::class)
class ChannelListDialogTest {
    @Test fun listsEachChannelAndOpensTheTappedOne() = runDesktopComposeUiTest(1000, 800) {
        val library = testLibrary(testDatabase())
        val opened = mutableListOf<ChannelRoute>()
        setContent {
            TestHost(library, shell = testShell(expanded = true, openChannel = { opened += it })) {
                ChannelListDialog(listOf(ChannelTarget("rss", CreatorRef("a", "Alpha")), ChannelTarget("rss", CreatorRef("b", "Beta"))), onDismiss = {})
            }
        }
        waitUntil { onAllNodesWithText("Alpha").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Beta").assertExists()
        onNodeWithText("Alpha").performClick()
        waitUntil { opened.isNotEmpty() }
        assertEquals("a", opened.single().creatorId)
    }
}
