@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.PaneExpansionAnchor
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.LocalizedText
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_bookmark
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_muted
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_next_in_queue
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_options
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_play_video
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_playing_from
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_queue_open
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_repeat
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_shuffle
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.audio_shuffled
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ab_loop_clear
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_collapse
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_live
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_mute
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_next
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_pause
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_previous
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_skip_back_10
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_skip_forward_10
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_skip_silence
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_sleep_timer
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_speed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_stats
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_time_duration
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_time_ends_at
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_time_remaining
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_time_show_duration
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_time_show_remaining
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_unmute
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume_boost_value
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.GestureSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.DownloadOffer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AbLoop
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.EngineState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OptionRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SleepState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.controlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.offersPicture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.waitsForMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.upNext
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BackHandler
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeekBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneAnchors
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SidePaneScaffold
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleLanguageActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TitleWithAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslateAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchSessionChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLink
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatEndsAt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatRemainingTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.formatTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneDirective
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.playingMasked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCardText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPerform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberTitleLanguage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sliderAt
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.Backdrop
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.DetailArt
import io.gitlab.marcosfariasdev.tyba.sharedui.detail.backdropColour
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_up_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_together
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

/** What the audio page asks of the screen that shows it; a page drawn alone needs only [onCollapse]. */
class AudioPlayerEvents(
    val onCollapse: () -> Unit,
    val onBookmark: () -> Unit = {},
    val onStats: () -> Unit = {},
    val onCommentsMode: (CommentsMode) -> Unit = {},
    /** The panel was dragged to this step of its widths, the narrowest first. */
    val onPanelWidth: (Int) -> Unit = {},
)

/** How far the cover's colour reaches down the page. */
private val BACKDROP = 560.dp

private val COVER_MAX = 480.dp

/** The smallest cover of a page that has to scroll. */
private val COVER_MIN = 160.dp

/** What the cover leaves on both sides of it together. */
private val COVER_SIDES = 72.dp
private val COLUMN_MAX = 600.dp

/** The peek of the queue's sheet: its handle and what plays next; a window that is short keeps the handle and one line. */
private val PEEK = 112.dp
private val PEEK_SHORT = 80.dp
private val SHORT = 640.dp
private const val SHEET_FRACTION = 0.9f

/** The queue's sheet, which peeks when the page opens and is never away. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberQueueSheetState(): SheetState = rememberBottomSheetState(SheetValue.PartiallyExpanded, setOf(SheetValue.PartiallyExpanded, SheetValue.Expanded))

/** What a control of the page has open beside it: the playback options at one of their rows, or the volume. */
private enum class AudioMenu { SPEED, SLEEP, VOLUME }

/**
 * The page of what only sounds (docs/player.md): music, podcasts and audiobooks. The cover over a backdrop of its colour, the title, the seek bar, the
 * transport and the tools as chips; the panel with the queue is beside it on a window with room for two panes and a bottom sheet on any other.
 *
 * [sheet] is that sheet, which the screen closes on Escape. [failure] draws what went wrong with the item in place of its controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayer(
    player: PlayerUi,
    n: NowPlaying,
    es: EngineState,
    queue: PlayerQueue,
    events: AudioPlayerEvents,
    modifier: Modifier = Modifier,
    data: AudioPanelData = AudioPanelData(
        CommentsUi(false, false, CommentsMode.OFF, null, null),
        PlayerBookmarks(emptyList(), {}, { _, _ -> }, {}),
        PartsDone(emptyMap(), emptyMap()) { _, _, _ -> },
        PlayerChannel(emptyList()),
    ),
    segmentColors: Map<SegmentCategory, Long> = emptyMap(),
    titleLanguages: TitleLanguageActions? = null,
    kept: List<String> = emptyList(),
    gestures: GestureSettings = GestureSettings(),
    showStats: Boolean = false,
    panelWidth: Int = 0,
    titleBar: Boolean = false,
    sheet: SheetState = rememberQueueSheetState(),
    failure: @Composable () -> Unit = {},
) {
    val window = currentWindowAdaptiveInfoV2()
    val directive = paneDirective(window)
    val beside = audioPanelBeside(window, directive)
    val framed = !window.compactHeight && !window.compactWidth
    val titleLanguage = rememberTitleLanguage(titleLanguages, n.item.source, n.item.itemId, n.detail?.item, n.detail, kept)
    val ai = rememberPlayingTexts(n, titleLanguage)
    val text = ai.over(titleLanguage.text, rememberBranded(n.item).title)
    val translate = if (ai.offers(titleLanguage)) (@Composable { TranslateAction(ai, titleLanguage) }) else null
    val page = @Composable { inner: PaddingValues -> AudioPage(player, n, es, queue, events, data, segmentColors, text, translate, gestures, showStats, inner, failure) }
    var tab by rememberSaveable { mutableStateOf<AudioTab?>(null) }
    val panel = @Composable { m: Modifier -> AudioPanel(player, n, es, queue, data, text, tab, { tab = it }, m) }
    Column(modifier.fillMaxSize().background(if (framed) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface)) {
        if (titleBar) {
            WindowButtonStrip()
        } else if (framed) {
            Spacer(Modifier.height(Spacing.sm))
        }
        val inset = if (framed) Modifier.padding(start = Spacing.sm, end = Spacing.sm, bottom = if (beside) Spacing.sm else 0.dp) else Modifier
        if (beside) {
            BesidePanel(directive, panelWidth, events.onPanelWidth, Modifier.weight(1f).then(inset), page, panel)
        } else {
            QueueSheet(sheet, n, queue, framed, Modifier.weight(1f).then(inset), page, panel)
        }
    }
}

/** Whether the audio page has its panel beside the player; else it is in the sheet, as on a phone in landscape, which has the width of two panes but not their height. */
fun audioPanelBeside(window: WindowAdaptiveInfo, directive: PaneScaffoldDirective): Boolean = directive.maxHorizontalPartitions > 1 && !window.compactHeight

/** The player and the panel as two cards, with the panel at the step it was last dragged to, here or beside a video. */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun BesidePanel(directive: PaneScaffoldDirective, panelWidth: Int, onPanelWidth: (Int) -> Unit, modifier: Modifier, page: @Composable (PaddingValues) -> Unit, panel: @Composable (Modifier) -> Unit) {
    val saved = panelWidth.coerceIn(AudioPaneAnchors.indices)
    val expansion = rememberPaneExpansionState(keyProvider = BothPanes, anchors = AudioPaneAnchors, initialAnchoredIndex = saved)
    val savedNow by rememberUpdatedState(saved)
    val onWidth by rememberUpdatedState(onPanelWidth)
    var settledPx by remember { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(0) }
    LaunchedEffect(expansion) {
        snapshotFlow { expansion.currentAnchor }.collect { a ->
            // why: a window being resized clamps the pane to another anchor, which is not a drag to remember
            if (widthPx > 0 && (settledPx == 0 || widthPx == settledPx)) AudioPaneAnchors.indexOf(a).takeIf { it >= 0 && it != savedNow }?.let { onWidth(it) }
        }
    }
    SidePaneScaffold(
        directive = directive,
        value = BothPanes,
        tag = "player",
        sideTag = null,
        modifier = modifier.onSizeChanged { widthPx = it.width },
        sideModifier = { Modifier.preferredWidth(PANEL) },
        expansion = expansion,
        preferredAnchor = AudioPaneAnchors[saved],
        onSettledWidth = { settledPx = it },
        main = { Surface(Modifier.fillMaxSize(), shape = MaterialTheme.shapes.large) { page(PaddingValues()) } },
        side = { Surface(Modifier.fillMaxSize(), shape = MaterialTheme.shapes.large) { panel(Modifier.fillMaxSize()) } },
    )
}

private val PANEL = 424.dp

// why: a queue's row has its handle and its menu, so the first of the video panel's steps would cut the length off
private val AudioPaneAnchors = listOf(PaneExpansionAnchor.Offset.fromEnd(PANEL)) + SidePaneAnchors.drop(1)

private val BothPanes = ThreePaneScaffoldValue(PaneAdaptedValue.Expanded, PaneAdaptedValue.Expanded, PaneAdaptedValue.Hidden)

/** The player with the queue's sheet over its foot: what plays next while it peeks, the whole panel once it is up. Back closes it before the player. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSheet(sheet: SheetState, n: NowPlaying, queue: PlayerQueue, framed: Boolean, modifier: Modifier, page: @Composable (PaddingValues) -> Unit, panel: @Composable (Modifier) -> Unit) {
    val scope = rememberCoroutineScope()
    val open = sheet.targetValue == SheetValue.Expanded
    BackHandler(enabled = open) { scope.launch { sheet.partialExpand() } }
    // why: the control that opened or closed the sheet leaves with it, and with no focus the keyboard would reach neither the sheet nor the player
    val focus = remember { FocusRequester() }
    var was by remember { mutableStateOf(open) }
    SideEffect(open) {
        if (open != was) focus.requestFocus()
        was = open
    }
    BoxWithConstraints(modifier) {
        val full = maxHeight * SHEET_FRACTION
        // why: what plays next grows with the font, and so does the peek that shows it
        val grown = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
        val brief = maxHeight < SHORT
        val peek = if (brief) PEEK_SHORT * grown else PEEK * grown
        BottomSheetScaffold(
            sheetContent = {
                Column(Modifier.focusRequester(focus).focusTarget().height((full - SHEET_HANDLE).coerceAtLeast(0.dp)).testTag("audio-sheet")) {
                    if (open) panel(Modifier.fillMaxSize()) else NextUp(n, queue, short = brief) { scope.launch { sheet.expand() } }
                }
            },
            scaffoldState = rememberBottomSheetScaffoldState(sheet),
            sheetPeekHeight = peek,
            sheetContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            sheetDragHandle = {
                // why: Material's handle pads itself to 48dp, which would leave the peek no room for what plays next
                Box(Modifier.height(SHEET_HANDLE), Alignment.Center) { BottomSheetDefaults.DragHandle(Modifier.wrapContentHeight(unbounded = true)) }
            },
            containerColor = Color.Transparent,
        ) {
            Surface(Modifier.fillMaxSize(), shape = if (framed) MaterialTheme.shapes.large.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize) else RectangleShape) { page(PaddingValues(bottom = peek)) }
        }
    }
}

private val SHEET_HANDLE = 28.dp

/** The title of what plays next, and whether it is from the queue. */
private class NextPlay(val title: String, val queued: Boolean = false)

/**
 * What plays after [n], as autoplay picks it: the next part, the queue, the next entry, then what the source relates to it. What the content gate hides is
 * left out and the title of what it blurs is masked, as in the panel's lists. Null when nothing plays next.
 */
@Composable
private fun nextPlay(n: NowPlaying, queue: PlayerQueue): NextPlay? {
    val gate = LocalContentGate.current
    val source = n.item.source
    val related = LocalPlayerActions.current.upNext()
    val part = partPosition(n)?.let { n.parts.getOrNull((n.partIndex ?: -1) + 1) }
    val queued = queue.entries.upNext().firstOrNull { gate.visibility(it) != ContentVisibility.HIDE }
    val entry = n.takeIf(::showsEntries)?.let { it.entries.drop((it.entryIndex ?: -1) + 1) }?.firstOrNull { gate.shows(source, it.contentRating, it.creator?.id) }
    if (part != null) return NextPlay(part.title)
    val after = entry ?: related.items.takeIf { !related.hidden }?.firstOrNull { gate.shows(source, it.contentRating, it.creator?.id) }
    val item = queued?.toPlayItem() ?: after?.toPlayItem(source) ?: return null
    val title = rememberCardText(item, item.title, after?.textLanguage?.takeIf { queued == null }).title
    val named = if (queued == null && entry != null) numberedTitle(entry.entry?.number, title) else title
    val blurred = (if (queued != null) gate.visibility(queued) else gate.visibility(source, item.contentRating, item.creatorId)) == ContentVisibility.BLUR
    return NextPlay(if (blurred) named.masked() else named, queued = queued != null)
}

@Composable
private fun NextUp(n: NowPlaying, queue: PlayerQueue, short: Boolean, onOpen: () -> Unit) {
    val next = nextPlay(n, queue)
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(PlayerRes.string.audio_queue_open), role = Role.Button, onClick = onOpen).padding(horizontal = Spacing.xl).heightIn(min = if (short) Sizes.touchTarget else PEEK - SHEET_HANDLE).testTag("audio-next"),
        verticalAlignment = if (short) Alignment.CenterVertically else Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            if (!short) {
                Text(
                    stringResource(if (next?.queued == true) PlayerRes.string.audio_next_in_queue else CoreRes.string.queue_up_next),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
            }
            Text(
                next?.title ?: stringResource(CoreRes.string.queue_empty),
                Modifier.padding(top = if (short) 0.dp else Spacing.sm),
                style = if (next == null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                // why: the empty queue's line is a sentence, which a phone does not hold in one
                maxLines = if (next == null && !short) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(Icons.AutoMirrored.Filled.QueueMusic, null, Modifier.padding(start = Spacing.lg, top = if (short) 0.dp else Spacing.md), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The player itself; its backdrop also fills [contentPadding], which only insets what is on it. A window too short for the cover over the controls has them side by side, and what still does not fit scrolls. */
@Composable
private fun AudioPage(
    player: PlayerUi,
    n: NowPlaying,
    es: EngineState,
    queue: PlayerQueue,
    events: AudioPlayerEvents,
    data: AudioPanelData,
    segmentColors: Map<SegmentCategory, Long>,
    text: LocalizedText?,
    translate: (@Composable () -> Unit)?,
    gestures: GestureSettings,
    showStats: Boolean,
    contentPadding: PaddingValues,
    failure: @Composable () -> Unit,
) {
    // why: the player is no list of stored rows, wherever its item was opened from
    val blurred = LocalContentGate.current.visibility(n.item.source, n.item.contentRating, n.item.creatorId) != ContentVisibility.SHOW
    val candidates = rememberThumbnailCandidates(n.item, CardShape.SQUARE)
    var loaded by remember(n.item.source, n.item.itemId) { mutableStateOf<String?>(null) }
    val colour = backdropColour(remember(candidates, n.item.type) { DetailArt.Cover(candidates, n.item.type, CardShape.SQUARE) }, n.item.source, blurred, loaded)
    val scroll = rememberScrollState()
    val scrolledToTop by remember(scroll) { derivedStateOf { scroll.value == 0 } }
    val cover = @Composable { m: Modifier, atTop: Boolean ->
        // why: the cover scrolls with a page taller than its window, so it takes only the swipe that collapses, and not while there is page above to scroll back to
        val swipes = gestures.copy(off = gestures.off + Gesture.SWIPE_UP_FULLSCREEN + setOfNotNull(Gesture.SWIPE_DOWN_MINIMIZE.takeIf { !atTop }))
        Box(m.testTag("audio-cover").playerGestures(swipes, fullscreen = false, setFullscreen = {}, onMinimize = events.onCollapse, onVolumeByHeightFraction = {}, onBrightnessByHeightFraction = {}, onLevelEnd = {})) {
            Thumbnail(
                candidates, n.item.type, Modifier.fillMaxSize(), shape = MaterialTheme.shapes.extraLarge, aspect = CardShape.SQUARE.aspect, itemSource = n.item.source, decorative = true,
                blurred = blurred, typeBadge = false, onLoaded = { loaded = it },
            )
            if (n.error == null && waitsForMedia(n, es)) {
                val arrival = n.arriving?.arrival?.collectAsStateWithLifecycle()?.value
                if (arrival == null) {
                    ContainedLoadingIndicator(Modifier.align(Alignment.Center).testTag("player-spinner"))
                } else {
                    ArrivalStatus(arrival, started = !n.loading && es.started, Modifier.align(Alignment.Center))
                }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Backdrop(colour, BACKDROP)
        BoxWithConstraints(Modifier.padding(contentPadding).fillMaxSize()) {
            val wide = paneSizeClass(maxWidth).atLeastMedium
            val low = wide && maxHeight < LOW
            Column {
                AudioHeader(player, n, es, data, events, wide)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val room = maxHeight
                    // why: the transport's targets need the width on the narrowest phones
                    val side = if (maxWidth < NARROW) Spacing.md else Spacing.xl
                    val coverMax = minOf(room - Spacing.lg, maxWidth * LOW_COVER)
                    val controls = @Composable { m: Modifier ->
                        Column(m.widthIn(max = COLUMN_MAX).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Titles(n, text, translate, wide && !low)
                            if (n.error != null) failure() else Controls(player, n, es, queue, data, segmentColors, events, wide)
                        }
                    }
                    if (low) {
                        Row(Modifier.fillMaxSize().padding(horizontal = Spacing.xl), Arrangement.spacedBy(Spacing.xl), Alignment.CenterVertically) {
                            // why: beside the controls the cover does not scroll, whatever was scrolled before the window turned
                            cover(Modifier.size(coverMax), true)
                            Column(Modifier.weight(1f).heightIn(max = room).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) { controls(Modifier) }
                        }
                    } else {
                        CoverOverControls(room, Modifier.verticalScroll(scroll), cover = { cover(Modifier, scrolledToTop) }) { controls(Modifier.padding(horizontal = side)) }
                    }
                }
            }
            if (showStats) StatsOverlay(es.stats, Modifier.align(Alignment.TopStart).padding(top = HEADER, start = Spacing.lg))
        }
    }
}

/** Below this height the cover goes beside the controls, and takes this much of the width at most. */
private val LOW = 440.dp
private const val LOW_COVER = 0.36f

/** Under this width the controls keep less room at their sides. */
private val NARROW = 344.dp

private val HEADER = 64.dp

/** The cover as large as the controls under it leave room for in [height], so they stay in sight; when even the smallest does not fit, the page is taller. */
@Composable
private fun CoverOverControls(height: Dp, modifier: Modifier, cover: @Composable () -> Unit, controls: @Composable () -> Unit) = Layout(
    listOf(cover, controls),
    modifier.fillMaxWidth(),
) { (covers, below), c ->
    val foot = below.map { it.measure(Constraints(maxWidth = c.maxWidth)) }
    val footHeight = foot.sumOf { it.height }
    val top = Spacing.sm.roundToPx()
    val widest = (c.maxWidth - COVER_SIDES.roundToPx()).coerceAtLeast(0)
    val side = (height.roundToPx() - top - footHeight).coerceAtMost(COVER_MAX.roundToPx()).coerceAtLeast(COVER_MIN.roundToPx()).coerceAtMost(widest)
    val art = covers.map { it.measure(Constraints.fixed(side, side)) }
    val used = top + side + footHeight
    val total = maxOf(used, height.roundToPx())
    layout(c.maxWidth, total) {
        val y = (total - used) / 2 + top
        art.forEach { it.place((c.maxWidth - side) / 2, y) }
        foot.forEach { it.place((c.maxWidth - it.width) / 2, y + side) }
    }
}

/** Collapse, where the item is from, and the item's menu with the playback options; a watch session's chip is under them. */
@Composable
private fun AudioHeader(player: PlayerUi, n: NowPlaying, es: EngineState, data: AudioPanelData, events: AudioPlayerEvents, wide: Boolean) {
    val host = LocalPlayerActions.current
    val together = host.together()
    val from = rememberBranded(n.item).creatorName ?: host.sourceName()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().heightIn(min = HEADER).padding(horizontal = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.Default.KeyboardArrowDown, stringResource(PlayerRes.string.player_collapse), events.onCollapse)
            Text(
                from?.let { if (wide) stringResource(PlayerRes.string.audio_playing_from, it) else it }.orEmpty(),
                Modifier.weight(1f).padding(horizontal = Spacing.sm).testTag("audio-from"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            PageMenu(player, n, es, data, events, wide)
        }
        WatchSessionChip(together)
    }
}

@Composable
private fun PageMenu(player: PlayerUi, n: NowPlaying, es: EngineState, data: AudioPanelData, events: AudioPlayerEvents, wide: Boolean) = Box {
    val host = LocalPlayerActions.current
    val controller = player.controller
    var menu by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more_options), { menu = true }, Modifier.testTag("audio-more"))
    val watch = host.together().start(n.item, position = host.positionMillis)
    val perform = rememberPerform(host.menu.perform, n.item, host.notices, host.scope, {})
    // why: the item menu offers only a fresh download, and the page has no button that tries a failed one again
    val retry = rememberOffered(n).firstNotNullOfOrNull { a -> (a as? ItemOffer.Download)?.takeIf { it.offer == DownloadOffer.RETRY } }
    ItemMenu(
        menu,
        { menu = false },
        n.item,
        host.menu,
        extra = listOfNotNull(
            ItemAction(stringResource(PlayerRes.string.audio_options), Icons.Default.Tune) { options = true },
            retry?.let { ItemAction(stringResource(CoreRes.string.dlmenu_download), Icons.Default.Download) { perform(it) } },
            retry?.let { otherFormatRetry(n, it, perform) },
            ItemAction(stringResource(PlayerRes.string.player_previous), Icons.Default.SkipPrevious) { controller.perform(PlayerAction.Previous) },
            ItemAction(stringResource(PlayerRes.string.player_next), Icons.Default.SkipNext) { controller.perform(PlayerAction.Next) },
            if (offersPicture(n)) ItemAction(stringResource(PlayerRes.string.audio_play_video), Icons.Default.Videocam) { controller.setAudioOnly(false) } else null,
            watch?.let { ItemAction(stringResource(CoreRes.string.watch_together), Icons.Default.Group, onClick = it) },
        ),
        blurred = playingMasked(n),
    )
    if (options) AudioOptions(player, n, es, data, events, sheet = !wide, start = null) { options = false }
}

/** The title and who made it, which leads to their page; a part of a book or an album says which one it is. */
@Composable
private fun Titles(n: NowPlaying, text: LocalizedText?, translate: (@Composable () -> Unit)?, large: Boolean) {
    val style = if (large) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall
    val creator = rememberBranded(n.item).creatorName
    val open = creatorLink(n.item.copy(entry = n.entryRef ?: n.item.entry))
    TitleWithAction(style, translate, Modifier.padding(top = if (large) 28.dp else Spacing.xl)) { m ->
        Text(
            playingTitle(n, text),
            m.semantics { heading() },
            style = style.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (creator != null) {
        val link = if (open == null) {
            Modifier.padding(vertical = Spacing.xs)
        } else {
            val label = stringResource(if ((n.entryRef ?: n.item.entry) == null) CoreRes.string.channel_open else CoreRes.string.series_open)
            Modifier.tightened().clip(MaterialTheme.shapes.small).clickable(onClickLabel = label, role = Role.Button, onClick = open).heightIn(min = Sizes.touchTarget).wrapContentHeight().padding(horizontal = Spacing.sm)
        }
        Text(
            creator,
            Modifier.testTag("audio-creator").then(link),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            color = if (open == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    partLabel(n)?.let { label ->
        Text(
            listOfNotNull(label, n.part?.title).joinToString(" · "),
            Modifier.testTag("audio-part"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Controls(player: PlayerUi, n: NowPlaying, es: EngineState, queue: PlayerQueue, data: AudioPanelData, segmentColors: Map<SegmentCategory, Long>, events: AudioPlayerEvents, wide: Boolean) {
    val controller = player.controller
    val c = controller.controls.collectAsStateWithLifecycle().value ?: controlState(n, es)
    val loop by controller.abLoop.collectAsStateWithLifecycle()
    val sleep by controller.sleepTimer.state.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf<AudioMenu?>(null) }
    val options = @Composable { at: AudioMenu -> if (menu == at) AudioOptions(player, n, es, data, events, sheet = !wide, start = at) { menu = null } }
    SeekBar(
        es.positionMillis,
        es.durationMillis,
        es.bufferedMillis,
        n.chapters,
        n.segments,
        controller::seekTo,
        Modifier.padding(top = Spacing.md),
        seekableStartMillis = es.seekableStartMillis,
        segmentColors = segmentColors,
        marks = data.bookmarks.list.map { it.positionMillis },
        comments = if (c.live) emptyList() else rememberTimedBelow(data.comments),
        loopStartMillis = loop.startMillis,
        loopEndMillis = loop.endMillis,
        source = n.item.source,
        large = true,
    )
    Times(es, c.live, controller::goLive)
    Transport(n, es, c.live, queue, controller, sleep, onSleep = { menu = AudioMenu.SLEEP }) { options(AudioMenu.SLEEP) }
    Chips(n, c, loop, sleep, controller, events.onBookmark, wide, onMenu = { menu = it }, volumeOpen = menu == AudioMenu.VOLUME, onDismiss = { menu = null }) { options(AudioMenu.SPEED) }
}

/** The position, and the time left, which a press swaps with the length and, where there is room for it, when it ends; a live item has its chip there. */
@Composable
private fun Times(es: EngineState, live: Boolean, onLive: () -> Unit) {
    var length by rememberSaveable { mutableStateOf(false) }
    val style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // why: the row is as tall as the frame has it, and the button in it reaches down beside the transport, which is centred and leaves its place free
    Row(Modifier.fillMaxWidth().height(if (live) Sizes.touchTarget else TIMES).wrapContentHeight(Alignment.Top, unbounded = true).height(Sizes.touchTarget), verticalAlignment = if (live) Alignment.CenterVertically else Alignment.Top) {
        Text(formatTime(es.positionMillis), Modifier.testTag("audio-position"), style = style, color = muted, maxLines = 1)
        if (live) {
            Spacer(Modifier.weight(1f))
            FilterChip(es.atLiveEdge, onLive, { Text(stringResource(PlayerRes.string.player_live)) })
            return@Row
        }
        val duration = es.durationMillis ?: return@Row
        val total = formatTime(duration)
        val ending = formatEndsAt(es.positionMillis, duration, es.speed)?.let { "$total · ${stringResource(PlayerRes.string.player_time_ends_at, it)}" }
        val mode = stringResource(if (length) PlayerRes.string.player_time_duration else PlayerRes.string.player_time_remaining)
        val measurer = rememberTextMeasurer()
        BoxWithConstraints(Modifier.weight(1f), Alignment.TopEnd) {
            // why: a cut time reads as another one, so when the item ends goes whole where there is no room for it
            val fits = ending != null && measurer.measure(ending, style, softWrap = false, maxLines = 1).size.width <= constraints.maxWidth
            val end = if (!length) formatRemainingTime(es.positionMillis, duration) else ending.takeIf { fits } ?: total
            Box(
                Modifier.sizeIn(minWidth = Sizes.touchTarget, minHeight = Sizes.touchTarget).clip(MaterialTheme.shapes.small)
                    .clickable(onClickLabel = stringResource(if (length) PlayerRes.string.player_time_show_remaining else PlayerRes.string.player_time_show_duration), role = Role.Button) { length = !length }
                    .semantics { stateDescription = mode }
                    .testTag("audio-time-end"),
                contentAlignment = Alignment.TopEnd,
            ) { Text(end, style = style, color = muted, softWrap = false, maxLines = 1) }
        }
    }
}

private val TIMES = 36.dp
private val PLAY = DpSize(88.dp, 80.dp)
private val STEP = 56.dp
private val TRANSPORT_MAX = 344.dp

/**
 * Shuffle, Back 10 s, Play, Forward 10 s and the sleep timer. A track is short and has another after it, so music has Previous and Next where speech
 * has the skips; speech has them in the page's menu.
 */
@Composable
private fun Transport(n: NowPlaying, es: EngineState, live: Boolean, queue: PlayerQueue, controller: PlayerController, sleep: SleepState, onSleep: () -> Unit, sleepMenu: @Composable () -> Unit) {
    val speech = isSpeech(n.item.type)
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val shuffled = stringResource(PlayerRes.string.audio_shuffled)
    val undo = stringResource(CoreRes.string.player_undo)
    Row(Modifier.widthIn(max = TRANSPORT_MAX).fillMaxWidth().testTag("audio-transport"), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        IconAction(
            Icons.Default.Shuffle,
            stringResource(PlayerRes.string.audio_shuffle),
            {
                scope.launch {
                    val before = queue.onShuffle()
                    notices.showLatest("shuffle", shuffled, undo) { queue.onOrder(before) }
                }
            },
            enabled = queue.entries.upNext().size > 1,
        )
        when {
            !speech -> Step(Icons.Default.SkipPrevious, stringResource(PlayerRes.string.player_previous)) { controller.perform(PlayerAction.Previous) }
            live -> Spacer(Modifier.size(STEP))
            else -> Step(Icons.Default.Replay10, stringResource(PlayerRes.string.player_skip_back_10)) { controller.perform(PlayerAction.SeekBy(-SEEK_STEP_MS)) }
        }
        val label = stringResource(if (es.playing) PlayerRes.string.player_pause else CoreRes.string.player_play)
        Tip(label) {
            FilledIconButton(controller::togglePlay, Modifier.size(PLAY).testTag("audio-play-pause"), shape = MaterialTheme.shapes.extraLarge) {
                Icon(if (es.playing) Icons.Default.Pause else Icons.Default.PlayArrow, label, Modifier.size(36.dp))
            }
        }
        when {
            !speech -> Step(Icons.Default.SkipNext, stringResource(PlayerRes.string.player_next)) { controller.perform(PlayerAction.Next) }
            live -> Spacer(Modifier.size(STEP))
            else -> Step(Icons.Default.Forward10, stringResource(PlayerRes.string.player_skip_forward_10)) { controller.perform(PlayerAction.SeekBy(SEEK_STEP_MS)) }
        }
        Box {
            val state = sleepTimerLabel(sleep, n.item.type == ContentType.AUDIOBOOK)
            IconAction(
                Icons.Outlined.Bedtime,
                stringResource(PlayerRes.string.player_sleep_timer),
                onSleep,
                Modifier.semantics { stateDescription = state },
                tint = if (sleep == SleepState.Off) LocalContentColor.current else MaterialTheme.colorScheme.primary,
            )
            sleepMenu()
        }
    }
}

private fun isSpeech(type: ContentType) = type == ContentType.PODCAST || type == ContentType.AUDIOBOOK

@Composable
private fun Step(icon: ImageVector, label: String, onClick: () -> Unit) = Tip(label) {
    FilledIconButton(
        onClick,
        Modifier.size(STEP),
        colors = IconButtonDefaults.filledIconButtonColors(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurface),
    ) { Icon(icon, label) }
}

/** The tools as chips, on as many lines as they need. The sleep timer and the A-B loop have one while they are on. */
@Composable
private fun Chips(
    n: NowPlaying,
    c: ControlState,
    loop: AbLoop,
    sleep: SleepState,
    controller: PlayerController,
    onBookmark: () -> Unit,
    wide: Boolean,
    onMenu: (AudioMenu) -> Unit,
    volumeOpen: Boolean,
    onDismiss: () -> Unit,
    speedMenu: @Composable () -> Unit,
) {
    val toggles = controller.options.collectAsStateWithLifecycle().value.orEmpty().filterIsInstance<OptionRow.Toggle>()
    FlowRow(Modifier.padding(top = Spacing.xl, bottom = 20.dp).testTag("audio-chips"), Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally)) {
        if (c.speedMenu) {
            Box {
                val speed = stringResource(PlayerRes.string.player_speed)
                AssistChip({ onMenu(AudioMenu.SPEED) }, { Text(c.speedLabel) }, Modifier.testTag("audio-speed").semantics { contentDescription = "$speed, ${c.speedLabel}" })
                speedMenu()
            }
        }
        if (!isSpeech(n.item.type)) toggles.firstOrNull { it.id == OptionId.LOOP }?.let { ToggleChip(it.on, stringResource(PlayerRes.string.audio_repeat)) { controller.perform(it.command) } }
        toggles.firstOrNull { it.id == OptionId.SKIP_SILENCE }?.let { ToggleChip(it.on, stringResource(PlayerRes.string.player_skip_silence)) { controller.perform(it.command) } }
        if (!c.live) AssistChip(onBookmark, { Text(stringResource(PlayerRes.string.audio_bookmark)) }, Modifier.testTag("audio-bookmark"))
        // why: a phone has its volume keys, and the slider in Playback options
        if (wide) {
            val muted = stringResource(PlayerRes.string.audio_muted)
            Box {
                AssistChip({ onMenu(AudioMenu.VOLUME) }, { Text(stringResource(PlayerRes.string.player_volume)) }, Modifier.testTag("audio-volume").semantics { if (c.muted) stateDescription = muted }, leadingIcon = if (c.muted) ({ Icon(Icons.AutoMirrored.Filled.VolumeOff, null, Modifier.size(AssistChipDefaults.IconSize)) }) else null)
                DropdownMenu(volumeOpen, onDismiss) { VolumePanel(c, controller, Modifier.width(VOLUME)) }
            }
        }
        if (sleep != SleepState.Off) {
            val timer = stringResource(PlayerRes.string.player_sleep_timer)
            val left = sleepTimerLabel(sleep, n.item.type == ContentType.AUDIOBOOK)
            FilterChip(true, { onMenu(AudioMenu.SLEEP) }, { Text(left) }, Modifier.testTag("audio-sleep").semantics { contentDescription = "$timer, $left" }, leadingIcon = { Icon(Icons.Default.Bedtime, null, Modifier.size(FilterChipDefaults.IconSize)) })
        }
        if (loop.startMillis != null) {
            val clear = stringResource(PlayerRes.string.player_ab_loop_clear)
            val span = abLoopLabel(loop)
            FilterChip(true, controller::clearAbLoop, { Text(span) }, Modifier.testTag("audio-loop").semantics { contentDescription = "$clear, $span" }, leadingIcon = { Icon(Icons.Default.Close, null, Modifier.size(FilterChipDefaults.IconSize)) })
        }
    }
}

private val VOLUME = 280.dp

@Composable
private fun ToggleChip(on: Boolean, label: String, onClick: () -> Unit) = FilterChip(on, onClick, { Text(label) }, leadingIcon = if (on) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null)

/** Mute and the volume. */
@Composable
private fun VolumePanel(c: ControlState, controller: PlayerController, modifier: Modifier = Modifier) {
    val volume = stringResource(PlayerRes.string.player_volume)
    Row(modifier.fillMaxWidth().padding(start = Spacing.xs, end = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
        IconAction(if (c.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, stringResource(if (c.muted) PlayerRes.string.player_unmute else PlayerRes.string.player_mute), controller::toggleMute)
        Slider(sliderAt(c.volume), controller::setVolume, Modifier.weight(1f).semantics { contentDescription = volume })
    }
}

/** How the comments show on a page with no picture to draw them over: in the panel, whichever of the two the setting is. */
private fun CommentsMode.withoutPicture() = if (this == CommentsMode.OVERLAY) CommentsMode.PANEL else this

/** The settings of the playback that applies to sound, open on the row [start] names. */
@Composable
private fun AudioOptions(player: PlayerUi, n: NowPlaying, es: EngineState, data: AudioPanelData, events: AudioPlayerEvents, sheet: Boolean, start: AudioMenu?, onDismiss: () -> Unit) {
    val controller = player.controller
    val c = controller.controls.collectAsStateWithLifecycle().value ?: controlState(n, es)
    val loop by controller.abLoop.collectAsStateWithLifecycle()
    val sleep by controller.sleepTimer.state.collectAsStateWithLifecycle()
    val options = controller.options.collectAsStateWithLifecycle().value.orEmpty()
    val audiobook = n.item.type == ContentType.AUDIOBOOK
    val menus = options.filterIsInstance<OptionRow.Menu>().associateBy { it.id }
    val speed = menus[OptionId.SPEED]?.let { speedOption(it, c, es, controller) }
    val timer = menus[OptionId.SLEEP_TIMER]?.let { choicesOption(it, audiobook, controller, sleepTimerLabel(sleep, audiobook)) }
    val volume = if (sheet) OptRow.CustomSub(Icons.AutoMirrored.Filled.VolumeUp, stringResource(PlayerRes.string.player_volume), stringResource(PlayerRes.string.player_volume_boost_value, (c.volume * 100f).roundToInt())) { VolumePanel(c, controller) } else null
    val rows = listOfNotNull(
        speed,
        menus[OptionId.AUDIO_LANGUAGE]?.let { choicesOption(it, audiobook, controller) },
        if (data.comments.available) commentsOption(data.comments.mode.withoutPicture(), events.onCommentsMode, CommentsMode.entries - CommentsMode.OVERLAY) else null,
        timer,
        volume,
        volumeBoostOption(c, controller),
        if (c.live) null else abLoopOption(loop, es, controller),
        OptRow.Divider,
    ) + options.filterIsInstance<OptionRow.Toggle>().filter { it.id != OptionId.AUDIO_ONLY }.map { toggleOption(it, controller) } + listOf(
        OptRow.Divider,
        OptRow.Act(Icons.Default.Info, stringResource(PlayerRes.string.player_stats), events.onStats),
    )
    PlayerOptions(
        true,
        onDismiss,
        sheet,
        rows,
        start = if (start == AudioMenu.SPEED) {
            speed
        } else if (start == AudioMenu.SLEEP) {
            timer
        } else {
            null
        },
    )
}
