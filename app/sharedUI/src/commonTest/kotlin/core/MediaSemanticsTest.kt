package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.NoMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.channels
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_media_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_watched
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MediaSemanticsTest : UiTest() {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }
    private val item = PlayItem("s", "i1", ContentType.VIDEO, "Title", "u", creatorId = "c", creatorName = "Channel", durationSeconds = 754)

    private fun ComposeUiTest.checkCard(stack: NavState, played: () -> Boolean) {
        val card = onNodeWithContentDescription("Title, Channel, 12:34")
        card.assertExists()
        assertEquals(Role.Button, card.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        val actions = card.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val channel = actions.single { it.label == s(CoreRes.string.channel_open) }
        runOnUiThread { channel.action() }
        assertEquals(1, stack.channels.size)
        assertTrue(actions.any { it.label == s(CoreRes.string.a11y_media_more) })
        onAllNodesWithText("Title").assertCountEquals(0)
        onNodeWithContentDescription(s(CoreRes.string.common_more)).assertExists()
        card.performClick()
        assertTrue(played())
    }

    @Test
    fun cardIsOneNode() = runComposeUiTest {
        val stack = NavState()
        var played = false
        setContent { TestHost(testGraph(), shell = testShell(stack = stack)) { MediaCard(MediaItemUi(item), NoMenu, { played = true }, meta = "Channel") } }
        checkCard(stack) { played }
    }

    @Test
    fun rowIsOneNode() = runComposeUiTest {
        val stack = NavState()
        var played = false
        setContent { TestHost(testGraph(), shell = testShell(stack = stack)) { MediaRow(MediaItemUi(item), NoMenu, { played = true }, meta = "Channel") } }
        checkCard(stack) { played }
    }

    @Test
    fun descriptionHasWatchedAndDownloaded() = runComposeUiTest {
        setContent { TestHost(testGraph()) { MediaCard(MediaItemUi(item, ItemStatus(watched = true, downloaded = true)), NoMenu, {}) } }
        onNode(hasContentDescription("Title, Channel, 12:34, ${s(CoreRes.string.media_watched)}, ${s(CoreRes.string.dlmenu_badge)}")).assertExists()
    }

    @Test
    fun headings() = runComposeUiTest {
        setContent {
            TestHost(testGraph()) {
                SectionHeader("Section")
                AppBar("Screen", onBack = {})
            }
        }
        for (t in listOf("Section", "Screen")) assertTrue(onNodeWithText(t).fetchSemanticsNode().config.contains(SemanticsProperties.Heading), t)
    }
}
