package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.UpNext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.creatorChannels
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SurfaceOff
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.menuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.testItemActions
import io.gitlab.marcosfariasdev.tyba.sharedui.testLinkEvents
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

internal const val EPISODE_TEXT = "The lamplighter meets the baker, and the street goes dark."

// why: a fixed day long past, so the fact reads the same date on every run
private const val AIRED = 1_600_000_000_000L

private val episode = Item("v", ContentType.VIDEO, "The Bakery", "https://h/v", creator = CreatorRef("UC1", "Ada Inkwell"), durationSeconds = 1_325, publishedAtMillis = AIRED)

/** An episode whose source gave everything an About can state. */
internal fun richPlaying(live: Boolean = false, type: ContentType = ContentType.VIDEO) = NowPlaying(
    PlayItem("t.ext", "v", type, "The Bakery", "https://h/v", creatorId = "UC1", creatorName = "Ada Inkwell", durationSeconds = 1_325, entry = EntryRef("s1", "Lantern Street", section = 2, number = 5.0)),
    loading = false,
    live = live,
    detail = Detail(episode.copy(type = type), description = EPISODE_TEXT, views = 12_000, likes = 340, category = "Drama", narrators = listOf("Bo Reader")),
)

/** An item whose source gave a title and nothing else. */
internal fun sparsePlaying(type: ContentType = ContentType.VIDEO) = NowPlaying(PlayItem("t.ext", "z", type, "Untitled", ""), loading = false, detail = Detail(Item("z", type, "Untitled", "")))

/** [content] with the actions the player gives its parts, over [graph]; the source is called "Fixture Tube" and [upNext] is what it relates to the item. */
@Composable
internal fun PlayerActionsTestHost(graph: TestGraph, upNext: UpNext = UpNext(emptyList(), false), content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val actions = remember(graph) { testItemActions(graph) }
    val links = remember(graph) { testLinkEvents(graph) }
    val host = PlayerActionsHost({}, { 0L }, { WatchControls.None }, scope, notices, remember(actions) { actions.menuEvents() }, links, actions::player, upNext = { upNext }, sourceName = { "Fixture Tube" })
    CompositionLocalProvider(LocalPlayerActions provides host, content = content)
}

/** The video page under the title for [n], with no comments below, so its details are open. */
@Composable
internal fun OpenVideoDetails(graph: TestGraph, n: NowPlaying) = PlayerActionsTestHost(graph) {
    val page = rememberScrollState()
    val targets: List<ChannelTarget> = channelTargets(n.item.source, n.item.creatorChannels())
    Column(Modifier.fillMaxSize().verticalScroll(page).padding(horizontal = 16.dp)) {
        VideoDetails(n, CommentsUi(false, false, CommentsMode.OFF, null, null, belowOff = SurfaceOff.GLOBAL_SWITCH), PlayerChannel(emptyList(), targets), {}, { _, _, _ -> }, {}, page)
    }
}

/** The queue of a player that holds nothing else to play. */
internal fun emptyQueue() = PlayerQueue(emptyList(), {}, {}, {}, { _, _ -> }, {}, { _, _ -> })
