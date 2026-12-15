package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.ui.test.v2.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ItemStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_media_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_more
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlmenu_badge
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.media_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.ChannelRoute
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MediaSemanticsTest {
    private fun s(r: org.jetbrains.compose.resources.StringResource) = runBlocking { getString(r) }
    private val item = PlayItem("s", "i1", ContentType.VIDEO, "Title", "u", creatorId = "c", creatorName = "Channel", durationSeconds = 754)

    private fun ComposeUiTest.checkCard(opened: MutableList<ChannelRoute>, played: () -> Boolean) {
        val card = onNodeWithContentDescription("Title, Channel, 12:34")
        card.assertExists()
        assertEquals(Role.Button, card.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        val actions = card.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val channel = actions.single { it.label == s(Res.string.channel_open) }
        runOnUiThread { channel.action() }
        assertEquals(1, opened.size)
        assertTrue(actions.any { it.label == s(Res.string.a11y_media_more) })
        onAllNodesWithText("Title").assertCountEquals(0)
        onNodeWithContentDescription(s(Res.string.common_more)).assertExists()
        card.performClick()
        assertTrue(played())
    }

    @Test
    fun cardIsOneNode() = runComposeUiTest {
        val opened = mutableListOf<ChannelRoute>()
        var played = false
        setContent { TestHost(testGraph(), shell = testShell(openChannel = { opened += it })) { MediaCard(MediaItemUi(item), NoMenu, { played = true }, meta = "Channel") } }
        checkCard(opened) { played }
    }

    @Test
    fun rowIsOneNode() = runComposeUiTest {
        val opened = mutableListOf<ChannelRoute>()
        var played = false
        setContent { TestHost(testGraph(), shell = testShell(openChannel = { opened += it })) { MediaRow(MediaItemUi(item), NoMenu, { played = true }, meta = "Channel") } }
        checkCard(opened) { played }
    }

    @Test
    fun descriptionHasWatchedAndDownloaded() = runComposeUiTest {
        setContent { TestHost(testGraph()) { MediaCard(MediaItemUi(item, ItemStatus(watched = true, downloaded = true)), NoMenu, {}) } }
        onNode(hasContentDescription("Title, Channel, 12:34, ${s(Res.string.media_watched)}, ${s(Res.string.dlmenu_badge)}")).assertExists()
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
