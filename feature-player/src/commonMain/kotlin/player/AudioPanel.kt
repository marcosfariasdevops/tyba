package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_about
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_all_comments
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_comments
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_read_by
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_through
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiTitleChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalQueueFeedback
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.queueBounce
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHidden
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailAboutContent
import org.jetbrains.compose.resources.stringResource

/** The tabs of the audio page's panel, in their order; [panel] is the tab of the video's panel that has the same contents. */
enum class AudioTab(val panel: PanelTab?) {
    QUEUE(PanelTab.QUEUE),
    TRANSCRIPT(PanelTab.TRANSCRIPT),
    PARTS(PanelTab.PARTS),
    CHAPTERS(PanelTab.CHAPTERS),
    ABOUT(null),
    UP_NEXT(PanelTab.UP_NEXT),
    COMMENTS(null),
    CHAT(PanelTab.CHAT),
    BOOKMARKS(PanelTab.BOOKMARKS),
}

/** The tabs for an item whose [filled] ones have something; the queue is always there and says when it is empty. */
fun audioTabs(filled: Set<PanelTab>, comments: Boolean): List<AudioTab> = AudioTab.entries.filter {
    when (it) {
        AudioTab.QUEUE, AudioTab.ABOUT -> true
        AudioTab.COMMENTS -> comments
        else -> it.panel in filled
    }
}

/** The tab to show: [picked] while it is there, else what plays next: the parts of a book, the queue, then the related items; else the queue. */
fun shownAudioTab(tabs: List<AudioTab>, picked: AudioTab?, queued: Boolean): AudioTab = picked?.takeIf { it in tabs }
    ?: AudioTab.QUEUE.takeIf { queued }
    ?: listOf(AudioTab.PARTS, AudioTab.UP_NEXT).firstOrNull { it in tabs }
    ?: AudioTab.QUEUE

/** What the panel shows besides the item and the queue; a page that draws the player alone leaves them out. */
class AudioPanelData(
    val comments: CommentsUi,
    val bookmarks: PlayerBookmarks,
    val done: PartsDone,
    val channel: PlayerChannel,
)

/**
 * The audio page's panel (docs/player.md): the queue, the transcript, the chapters, the About and what else the item has, one at a time under a row of
 * chips. It is beside the player on a window with room and in the bottom sheet on any other. [picked] is the tab last pressed, which the page holds, as
 * the panel goes when its sheet closes.
 */
@Composable
fun AudioPanel(
    player: PlayerUi,
    n: NowPlaying,
    es: EngineState,
    queue: PlayerQueue,
    data: AudioPanelData,
    titleLanguage: TitleLanguageUi,
    ai: AiTexts,
    picked: AudioTab?,
    onPick: (AudioTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val host = LocalPlayerActions.current
    val upNext = host.upNext()
    val related = upNext.items.withoutHidden({ n.item.source }, { it.contentRating }, { it.creator?.id })
    val feedback = LocalQueueFeedback.current
    val controller = player.controller
    val comments = data.comments
    val filled = setOfNotNull(
        PanelTab.PARTS.takeIf { partPosition(n) != null || showsEntries(n) },
        PanelTab.CHAPTERS.takeIf { n.chapters.isNotEmpty() },
        PanelTab.TRANSCRIPT.takeIf { n.transcript.isNotEmpty() },
        PanelTab.UP_NEXT.takeIf { related.isNotEmpty() && !upNext.hidden },
        // why: there is no picture to draw them over here, so Over the video has them in the panel too
        PanelTab.CHAT.takeIf { comments.available && comments.mode != CommentsMode.OFF },
        PanelTab.BOOKMARKS.takeIf { data.bookmarks.list.isNotEmpty() },
    )
    val tabs = audioTabs(filled, comments.below != null)
    val shown = shownAudioTab(tabs, picked, queue.entries.isNotEmpty())
    val leftSeconds = rememberUpdatedState(es.durationMillis?.takeIf { !n.live }?.let { (it - es.positionMillis).coerceAtLeast(0) / 1000 })
    val covers = remember { CoverRows(leftSeconds) }
    // why: the panel's rows line up with its chips, whatever margin the window's grids have
    CompositionLocalProvider(LocalGridMargin provides Spacing.gutter) {
        BoxWithConstraints(modifier.testTag("player-panel")) {
            val thumbnail = panelThumbnail(maxWidth)
            Column(Modifier.semantics { isTraversalGroup = true }) {
                ChipTabs(
                    tabs.map { ChipTab(audioTabLabel(it, n, timed = PanelTab.CHAT in filled && !n.live), Modifier.testTag("audio-tab-${it.name.lowercase()}"), if (it == AudioTab.QUEUE) Modifier.queueBounce(feedback.tabPulse) else Modifier) },
                    tabs.indexOf(shown),
                    { onPick(tabs[it]) },
                    Modifier.padding(vertical = Spacing.sm),
                    PaddingValues(horizontal = Spacing.lg),
                )
                val content = Modifier.weight(1f)
                when (shown) {
                    AudioTab.QUEUE -> QueuePanel(queue, host.menu, content, playing = n.item, covers = covers)
                    AudioTab.ABOUT -> AudioAbout(player, n, data.channel, titleLanguage, ai, content)
                    AudioTab.COMMENTS -> Box(content) { CommentsSheet(n, comments, controller::seekTo, controller::useCommentChapters, controller::clearCommentChapters) }
                    else -> shown.panel?.let { PanelContent(it, player, n, comments, es.positionMillis, es.durationMillis, controller::seekTo, data.bookmarks, queue, data.done, content, thumbnail) }
                }
            }
        }
    }
}

@Composable
private fun audioTabLabel(tab: AudioTab, n: NowPlaying, timed: Boolean): String = stringResource(
    when (tab) {
        AudioTab.ABOUT -> PlayerRes.string.audio_about

        // why: the time-synced comments have a tab of the same name
        AudioTab.COMMENTS -> if (timed) PlayerRes.string.audio_all_comments else PlayerRes.string.player_comments

        else -> tab.panel?.let { tabLabel(it, n) } ?: PlayerRes.string.audio_about
    },
)

/** Its actions, where it is from with Follow, and what the source states about it, the same About as the video page's. */
@Composable
private fun AudioAbout(player: PlayerUi, n: NowPlaying, channel: PlayerChannel, titleLanguage: TitleLanguageUi, ai: AiTexts, modifier: Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg).padding(top = Spacing.sm, bottom = Spacing.lg).testTag("audio-about")) {
        PlayerActions(n, compact = false)
        SourceLine(n, channel, compact = true, Modifier.padding(top = Spacing.sm))
        ai.title?.let { AiTitleChip(it) }
        if (titleLanguage.visible && !ai.listsLanguages) TitleLanguageChip(titleLanguage)
        n.relay?.let { Text(stringResource(PlayerRes.string.player_through, it.deviceName), Modifier.testTag("player-through"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        // why: docs/library.md, who reads an audiobook sits next to its author
        n.narrators.takeIf { it.isNotEmpty() }?.let { names ->
            Text(stringResource(PlayerRes.string.player_read_by, names.joinToString(", ")), Modifier.testTag("details-narrators"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showsAbout(n)) DetailAboutContent(playerDetail(n, player.controller::seekTo, ai.over(titleLanguage.text, rememberBranded(n.item).title), ai.description), titled = false, Modifier.padding(top = Spacing.md))
    }
}
