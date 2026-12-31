package io.gitlab.marcosfariasdev.tyba.sharedui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SubtitlesOff
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_ai_source
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_audio
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_audio_is_original
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_chapters
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_options
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_speed
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_background
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_count
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_delay
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_delay_less
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_delay_more
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_delay_reset
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_in_use
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_numbered
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_sample
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_size
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitle_style
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_subtitles_translate
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_tracks
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_tracks_edit
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_tracks_other
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_tracks_yours
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.player_volume_boost_value
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ControlState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleAppearance
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Track
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguageFlag
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sliderAt
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_collapsed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_expanded
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_subtitles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val PANEL_WIDE = 720.dp
private val PANEL = 400.dp
private val PANEL_HEIGHT = 536.dp

/** The least height a panel has over the bar; with less it covers the bar, as on a phone on its side. */
private val PANEL_LEAST = 340.dp

/** Two lists of tracks stand side by side from this width; under it a choice at the top swaps them. */
private val TWO_LISTS = 560.dp

/** The panel's content, by the button that opened it. */
class HudPanels(
    val tracks: TrackLists,
    val subtitles: SubtitleStyle,
    val speed: Float,
    val onSpeed: (Float) -> Unit,
    val options: PlayerOptionGroups,
    /** The chapters and the queue, in fullscreen and theater, where no side panel has them. */
    val chapters: (@Composable (Modifier) -> Unit)?,
    val queue: @Composable (Modifier) -> Unit,
)

/** The audio and the subtitles to pick from, and what the panel leads to. */
class TrackLists(
    val c: ControlState,
    val subtitle: String?,
    val audio: String?,
    val onSubtitle: (String?) -> Unit,
    /** Uses the subtitles that AI makes, from the language the person named where the source does not say it. */
    val onAiSubtitles: (from: String?) -> Unit,
    val onAudio: (AudioChoice) -> Unit,
    /** Opens the machine-translation languages; null when the source offers none. */
    val onTranslate: (() -> Unit)?,
    val onLanguages: () -> Unit,
) {
    private val byAi = c.ai?.selected == true

    /** Whether the subtitle [track] of what plays is in use, or none is for null. */
    fun uses(track: Track?): Boolean = !byAi && subtitle == track?.id
}

/** The look and the timing of the subtitles, and what changes them. */
class SubtitleStyle(
    val appearance: SubtitleAppearance,
    val delayMillis: Long,
    val delayRange: LongRange,
    val onScale: (Float) -> Unit,
    val onBgAlpha: (Float) -> Unit,
    val onDelay: (Long) -> Unit,
)

/** The name of the audio and subtitles button and panel, by what [c] has. */
internal fun tracksLabel(c: ControlState): StringResource = when {
    !c.audioMenu -> CoreRes.string.player_subtitles
    !c.subtitlesMenu -> PlayerRes.string.player_audio
    else -> PlayerRes.string.player_tracks
}

/** Whether the tab is a list of what plays, which the side panel has outside fullscreen and theater. */
val PlayerDrawerTab.isList: Boolean get() = this == PlayerDrawerTab.CHAPTERS || this == PlayerDrawerTab.QUEUE

/**
 * The one panel over the video, showing [tab]: a card at the end of the picture over the control bar, or a bottom sheet with [sheet]. [inset] is the space
 * the bar, [bar] tall, keeps from the picture's edge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.HudPanel(tab: PlayerDrawerTab?, panels: HudPanels, sheet: Boolean, maxWidth: Dp, maxHeight: Dp, inset: Dp, bar: Dp, onTab: (PlayerDrawerTab) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val shown = tab?.let { if (it == PlayerDrawerTab.CHAPTERS && panels.chapters == null) PlayerDrawerTab.QUEUE else it }
    if (sheet) {
        if (shown == null) return
        // why: half a sheet would cut its lists short under a small video
        ModalBottomSheet(onClose, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)), containerColor = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface) {
            PanelContent(shown, panels, onTab, onClose = null, onDone = onClose, wide = false, Modifier.fillMaxWidth().testTag("player-hud-drawer"))
        }
        return
    }
    val reduce = reduceMotion()
    val over = maxHeight - inset * 2 - bar - Spacing.sm
    val height = minOf(PANEL_HEIGHT, if (over < PANEL_LEAST) maxHeight - HUD_INSET * 2 else over)
    val room = maxWidth - inset * 2
    // why: a panel that leaves keeps what it showed until it is gone
    var last by remember { mutableStateOf(PlayerDrawerTab.OPTIONS) }
    if (shown != null) last = shown
    val lists = panels.tracks.c.audioMenu && panels.tracks.c.subtitlesMenu && room >= TWO_LISTS
    AnimatedVisibility(
        shown != null,
        modifier.align(Alignment.BottomEnd).padding(end = inset, bottom = if (over < PANEL_LEAST) HUD_INSET else inset + bar + Spacing.sm),
        enter = if (reduce) EnterTransition.None else fadeIn() + slideInHorizontally { it / 8 },
        exit = if (reduce) ExitTransition.None else slideOutHorizontally { it / 8 } + fadeOut(),
    ) {
        val wide = last == PlayerDrawerTab.TRACKS && lists
        Surface(
            Modifier.width(minOf(room, if (wide) PANEL_WIDE else PANEL)).heightIn(max = height).testTag("player-hud-drawer").pointerHoverIcon(PointerIcon.Default).pointerInput(Unit) { detectTapGestures {} },
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shadowElevation = 6.dp,
        ) { PanelContent(last, panels, onTab, onClose, onDone = onClose, wide) }
    }
}

/** [onClose]: the panel has a Close button of its own; a sheet is dragged or tapped away. */
@Composable
private fun PanelContent(tab: PlayerDrawerTab, panels: HudPanels, onTab: (PlayerDrawerTab) -> Unit, onClose: (() -> Unit)?, onDone: () -> Unit, wide: Boolean, modifier: Modifier = Modifier) {
    Column(modifier) {
        when (tab) {
            PlayerDrawerTab.TRACKS -> TracksPanel(panels.tracks, panels.subtitles, wide, onClose)

            PlayerDrawerTab.SPEED -> {
                PanelHeader(stringResource(PlayerRes.string.player_speed), onClose)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.sm).padding(bottom = Spacing.lg)) { ExpressiveSpeedPanel(panels.speed, panels.onSpeed) }
            }

            PlayerDrawerTab.OPTIONS -> OptionsPanel(panels.options, onClose, onDone)

            PlayerDrawerTab.CHAPTERS, PlayerDrawerTab.QUEUE -> {
                val tabs = listOfNotNull(PlayerDrawerTab.CHAPTERS.takeIf { panels.chapters != null }, PlayerDrawerTab.QUEUE)
                Row(Modifier.fillMaxWidth().padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    ChipTabs(
                        tabs.map { ChipTab(stringResource(if (it == PlayerDrawerTab.CHAPTERS) PlayerRes.string.player_chapters else CoreRes.string.queue_title), Modifier.testTag("hud-drawer-tab-${it.name.lowercase()}")) },
                        selected = tabs.indexOf(tab).coerceAtLeast(0),
                        onSelect = { onTab(tabs[it]) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = Spacing.sm),
                    )
                    CloseButton(onClose)
                }
                val list = panels.chapters.takeIf { tab == PlayerDrawerTab.CHAPTERS } ?: panels.queue
                list(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun CloseButton(onClose: (() -> Unit)?) {
    if (onClose != null) IconAction(Icons.Default.Close, stringResource(CoreRes.string.common_close), onClose)
}

/** A panel's title, after a way back when it is a page of another one, and its Close button. */
@Composable
private fun PanelHeader(title: String, onClose: (() -> Unit)?, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = if (onBack == null) TITLE_INSET else Spacing.sm, end = Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (onBack != null) IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back), onBack)
    Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    actions()
    CloseButton(onClose)
}

/** A list's edge, and the title and labels over it, which line up with the rows' content. */
private val LIST_INSET = 20.dp
private val TITLE_INSET = 36.dp

@Composable
private fun ColumnScope.TracksPanel(lists: TrackLists, style: SubtitleStyle, wide: Boolean, onClose: (() -> Unit)?) {
    var styling by remember { mutableStateOf(false) }
    var audioPicked by remember { mutableStateOf(false) }
    val c = lists.c
    // why: the next episode may have only one of the two
    val audio = c.audioMenu && (!c.subtitlesMenu || audioPicked)
    val tune = @Composable {
        if (c.subtitlesMenu) IconAction(Icons.Default.Tune, stringResource(PlayerRes.string.player_subtitle_style), { styling = true }, Modifier.testTag("hud-subtitle-style"))
    }
    if (styling) {
        PanelHeader(stringResource(PlayerRes.string.player_subtitle_style), onClose, onBack = { styling = false })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = LIST_INSET).padding(bottom = Spacing.lg)) { SubtitleStylePanel(style) }
        return
    }
    if (wide) {
        TwoLists(lists, tune, onClose)
        return
    }
    if (c.audioMenu && c.subtitlesMenu) {
        Row(Modifier.fillMaxWidth().padding(start = LIST_INSET, end = Spacing.md, top = Spacing.md, bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                ListButton(!audio, stringResource(CoreRes.string.player_subtitles), ButtonGroupDefaults.connectedLeadingButtonShapes()) { audioPicked = false }
                ListButton(audio, stringResource(PlayerRes.string.player_audio), ButtonGroupDefaults.connectedTrailingButtonShapes()) { audioPicked = true }
            }
            tune()
            CloseButton(onClose)
        }
    } else {
        PanelHeader(stringResource(tracksLabel(c)), onClose) { tune() }
    }
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = LIST_INSET)) { if (audio) AudioList(lists) else SubtitleList(lists) }
    Row(Modifier.fillMaxWidth().padding(horizontal = LIST_INSET, vertical = Spacing.md), Arrangement.spacedBy(Spacing.sm)) {
        if (!audio) TranslateButton(lists.onTranslate)
        LanguagesButton(lists.onLanguages)
    }
}

/** Audio and subtitles side by side, for a panel with room for both. */
@Composable
private fun ColumnScope.TwoLists(lists: TrackLists, tune: @Composable () -> Unit, onClose: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(end = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(PlayerRes.string.player_audio), Modifier.weight(1f).padding(start = TITLE_INSET).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.weight(1f).padding(start = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(CoreRes.string.player_subtitles), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            tune()
            CloseButton(onClose)
        }
    }
    Row(Modifier.weight(1f, fill = false).padding(horizontal = LIST_INSET), Arrangement.spacedBy(Spacing.lg)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { AudioList(lists) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { SubtitleList(lists) }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = LIST_INSET, vertical = Spacing.md), Arrangement.spacedBy(Spacing.lg)) {
        Box(Modifier.weight(1f)) { LanguagesButton(lists.onLanguages) }
        Box(Modifier.weight(1f)) { TranslateButton(lists.onTranslate) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RowScope.ListButton(on: Boolean, label: String, shapes: ToggleButtonShapes, onPick: () -> Unit) = ToggleButton(
    on,
    { onPick() },
    Modifier.weight(1f).heightIn(min = Sizes.touchTarget).semantics { role = Role.RadioButton },
    shapes = shapes,
    colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest, contentColor = MaterialTheme.colorScheme.onSurface),
) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }

@Composable
private fun TranslateButton(onTranslate: (() -> Unit)?) {
    if (onTranslate == null) return
    FilledTonalButton(onTranslate) {
        Icon(Icons.Default.Translate, null, Modifier.size(18.dp))
        Text(stringResource(PlayerRes.string.player_subtitles_translate), Modifier.padding(start = Spacing.sm))
    }
}

@Composable
private fun LanguagesButton(onLanguages: () -> Unit) = FilledTonalButton(onLanguages, colors = ButtonDefaults.filledTonalButtonColors(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface)) { Text(stringResource(PlayerRes.string.player_tracks_edit)) }

/** The room of a language's flag before its name. */
internal val FlagWidth = 27.dp

/** One track of a list: its language's name after the flag, and a [note] where the source says more. */
private class TrackRow(val language: String?, val title: String, val note: String?, val selected: Boolean, val pick: () -> Unit)

@Composable
private fun AudioList(lists: TrackLists) {
    val original = stringResource(PlayerRes.string.player_audio_is_original)
    val rows = lists.c.audio.map { a ->
        val name = trackName(a.language, a.label)
        TrackRow(a.language, name, a.label?.takeIf { it != name } ?: original.takeIf { a.original }, a.id == lists.audio) { lists.onAudio(a) }
    }
    ByLanguage(lists.c, rows)
}

@Composable
private fun SubtitleList(lists: TrackLists) {
    TrackGroup(null, listOf(TrackRow(null, stringResource(CoreRes.string.common_off), null, lists.uses(null)) { lists.onSubtitle(null) }), off = true)
    val ai = lists.c.ai
    if (ai?.providerId != null) AiSubtitleRow(ai, lists.onAiSubtitles)
    val named = lists.c.subtitles.map { it to trackName(it.language, it.label) }
    val (yours, others) = named.partition { lists.c.reads(it.first.language) }
    val split = yours.isNotEmpty() && others.isNotEmpty()
    SubtitleSection(PlayerRes.string.player_tracks_yours.takeIf { split }, yours, lists)
    SubtitleSection(PlayerRes.string.player_tracks_other.takeIf { split }, others, lists)
    if (ai != null) TranslateWithRow(ai)
}

/** One side of the subtitles, by language: a language with one track is a row, one with several is a group of its own that opens and closes. */
@Composable
private fun SubtitleSection(label: StringResource?, tracks: List<Pair<Track, String>>, lists: TrackLists) {
    if (tracks.isEmpty()) return
    if (label != null) GroupLabel(stringResource(label))
    val source = if (lists.c.ai?.providerId != null) stringResource(PlayerRes.string.player_ai_source) else null
    // why: rows of one track each that follow one another share a segmented list, as Material draws an expandable item as its own
    val runs = mutableListOf<MutableList<List<Pair<Track, String>>>>()
    tracks.groupBy { it.second }.values.forEach { language ->
        val last = runs.lastOrNull()
        if (language.size == 1 && last != null && last.first().size == 1) last.add(language) else runs.add(mutableListOf(language))
    }
    Column(Modifier.padding(bottom = Spacing.md), Arrangement.spacedBy(Spacing.sm)) {
        runs.forEach { run ->
            if (run.first().size == 1) {
                TrackSegments(
                    run.map { (only) ->
                        val (track, name) = only
                        TrackRow(track.language, name, track.label?.takeIf { it != name } ?: source, lists.uses(track)) { lists.onSubtitle(track.id) }
                    },
                )
            } else {
                val name = run.first().first().second
                // why: a list of groups is keyed by language, so what one was opened to does not move to another when tracks arrive
                key(name) { SubtitleGroup(run.first().map { it.first }, name, lists) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SubtitleGroup(tracks: List<Track>, name: String, lists: TrackLists) {
    val language = tracks.first().language
    val open = lists.c.openSubtitleGroups && lists.c.reads(language)
    var expanded by rememberSaveable(open) { mutableStateOf(open) }
    val rows = tracks.mapIndexed { i, track ->
        val label = track.label?.takeIf { it != name }
        val title = when {
            label == null -> stringResource(PlayerRes.string.player_subtitle_numbered, i + 1)
            tracks.count { it.label == label } > 1 -> "$label ${i + 1}"
            else -> label
        }
        TrackRow(null, title, null, lists.uses(track)) { lists.onSubtitle(track.id) }
    }
    val count = pluralStringResource(PlayerRes.plurals.player_subtitle_count, tracks.size, tracks.size)
    val inUse = rows.firstOrNull { it.selected }?.takeIf { !expanded }
    val note = inUse?.let { stringResource(PlayerRes.string.player_subtitle_in_use, count, it.title) } ?: count
    val state = stringResource(if (expanded) CoreRes.string.common_expanded else CoreRes.string.common_collapsed)
    val shown = 1 + if (expanded) rows.size else 0
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        SegmentedListItem(
            onClick = { expanded = !expanded },
            shapes = rowShapes(0, shown),
            modifier = Modifier.fillMaxWidth().semantics { stateDescription = state },
            leadingContent = { Box(Modifier.width(FlagWidth), Alignment.Center) { LanguageFlag(language, height = 18.dp) } },
            trailingContent = { Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null) },
            supportingContent = { Text(note) },
            colors = rowColors(highlighted = inUse != null),
        ) { Text(name) }
        AnimatedVisibility(
            expanded,
            enter = expandVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
            exit = shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
        ) {
            Column(Modifier.selectableGroup(), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                // why: an empty leading slot keeps a track's name under its language's
                rows.forEachIndexed { i, row -> TrackItem(row, rowShapes(i + 1, rows.size + 1)) { Spacer(Modifier.width(FlagWidth)) } }
            }
        }
    }
}

/** The language's own name; a track of no known language goes by its [label]. */
@Composable
private fun trackName(language: String?, label: String?): String = if (language.isNullOrBlank()) label ?: languageLabel(null) else languageName(language)

/** The tracks in the languages the user reads, then the others; one list without a label when all are on one side. */
@Composable
private fun ByLanguage(c: ControlState, rows: List<TrackRow>) {
    val (yours, others) = rows.partition { c.reads(it.language) }
    val split = yours.isNotEmpty() && others.isNotEmpty()
    TrackGroup(PlayerRes.string.player_tracks_yours.takeIf { split }, yours)
    TrackGroup(PlayerRes.string.player_tracks_other.takeIf { split }, others)
}

@Composable
private fun TrackGroup(label: StringResource?, rows: List<TrackRow>, off: Boolean = false) {
    if (rows.isEmpty()) return
    if (label != null) GroupLabel(stringResource(label))
    Box(Modifier.padding(bottom = Spacing.md)) { TrackSegments(rows, off) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TrackSegments(rows: List<TrackRow>, off: Boolean = false) {
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { i, row ->
            TrackItem(row, rowShapes(i, rows.size)) {
                Box(Modifier.width(FlagWidth), Alignment.Center) { if (off) Icon(Icons.Default.SubtitlesOff, null) else LanguageFlag(row.language, height = 18.dp) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TrackItem(row: TrackRow, shapes: ListItemShapes, leading: @Composable () -> Unit) {
    SegmentedListItem(
        row.selected,
        row.pick,
        shapes,
        Modifier.fillMaxWidth(),
        leadingContent = leading,
        trailingContent = if (row.selected) ({ Icon(Icons.Default.Check, null) }) else null,
        supportingContent = row.note?.let { { Text(it) } },
        colors = rowColors(),
    ) { Text(row.title) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rowColors(highlighted: Boolean = false) = if (highlighted) {
    val on = MaterialTheme.colorScheme.onSecondaryContainer
    ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = on, supportingContentColor = on, trailingContentColor = on)
} else {
    ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
}

// why: Material gives a list of one its small corners, as if it had neighbours
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun rowShapes(index: Int, count: Int) = if (count == 1) ListItemDefaults.shapes(shape = MaterialTheme.shapes.large) else ListItemDefaults.segmentedShapes(index, count)

/** Material's segmented row leaves 4dp less after its icon than the plain one the switches use. */
private val LEAD = Modifier.padding(end = 4.dp)

@Composable
private fun GroupLabel(text: String) = Text(text, Modifier.padding(start = Spacing.lg, bottom = Spacing.sm).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

/** The options by what they change: [tiles] at the top, then the [groups]. */
class PlayerOptionGroups(val tiles: List<OptionTile>, val groups: List<OptionGroup>)

/** An action or, with [on], a switch the panel shows as a tile. */
class OptionTile(val icon: ImageVector, val label: String, val on: Boolean? = null, val run: () -> Unit)

class OptionGroup(val title: String, val rows: List<OptRow>)

@Composable
private fun ColumnScope.OptionsPanel(options: PlayerOptionGroups, onClose: (() -> Unit)?, onDone: () -> Unit) {
    var sub by remember { mutableStateOf<String?>(null) }
    // why: kept by its label, so an open page follows the value it changes
    val page = options.groups.flatMap { it.rows }.filterIsInstance<OptRow.Drillable>().firstOrNull { it.label == sub }
    // why: a sheet needs no title over its tiles, it was opened from the button that names it
    if (page != null || onClose != null) PanelHeader(page?.label ?: stringResource(PlayerRes.string.player_options), onClose, onBack = page?.let { { sub = null } })
    // why: a page starts at its top, and the way back finds the options where they were
    val place = rememberScrollState()
    val scroll = if (page == null) place else key(page.label) { rememberScrollState() }
    Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(bottom = Spacing.lg)) {
        if (page != null) {
            PlayerOptionPage(page, onDone)
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(horizontal = LIST_INSET).padding(bottom = Spacing.lg), Arrangement.spacedBy(Spacing.sm)) {
                options.tiles.forEach { Tile(it, onDone) }
            }
            options.groups.filter { it.rows.isNotEmpty() }.forEach { group ->
                Column(Modifier.padding(horizontal = LIST_INSET).padding(bottom = Spacing.md)) {
                    GroupLabel(group.title)
                    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) { group.rows.forEachIndexed { i, row -> OptionItem(row, i, group.rows.size, onDone) { sub = it.label } } }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Tile(tile: OptionTile, onDone: () -> Unit) {
    val on = tile.on == true
    val click = if (tile.on == null) {
        Modifier.clickable(role = Role.Button) {
            onDone()
            tile.run()
        }
    } else {
        Modifier.toggleable(on, role = Role.Switch) { tile.run() }
    }
    Surface(
        Modifier.weight(1f).fillMaxHeight(),
        shape = if (on) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.large,
        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
    ) {
        Column(click.heightIn(min = 72.dp).padding(horizontal = Spacing.xs, vertical = Spacing.md), Arrangement.spacedBy(Spacing.xs, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Icon(tile.icon, null)
            Text(tile.label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun OptionItem(row: OptRow, index: Int, count: Int, onDone: () -> Unit, onOpen: (OptRow.Drillable) -> Unit) {
    val shapes = rowShapes(index, count)
    val whole = Modifier.fillMaxWidth()
    when (row) {
        is OptRow.Drillable -> SegmentedListItem(
            { onOpen(row) },
            shapes,
            whole,
            leadingContent = { Icon(row.icon, null, LEAD) },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(row.value, style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                }
            },
            colors = rowColors(),
        ) { Text(row.label) }

        // why: Material's checked list item announces a checkbox, and this row is a switch
        is OptRow.Toggle -> ListItem(
            whole.clip(shapes.shape).toggleable(row.on, role = Role.Switch) { row.flip() },
            leadingContent = { Icon(row.icon, null) },
            trailingContent = { Switch(row.on, null) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) { Text(row.label) }

        is OptRow.Act -> SegmentedListItem(
            {
                onDone()
                row.run()
            },
            shapes,
            whole,
            leadingContent = { Icon(row.icon, null, LEAD) },
            colors = rowColors(),
        ) { Text(row.label) }

        OptRow.Divider -> Unit
    }
}

private const val DELAY_STEP_MS = 250L
private const val STYLE_STEP = 0.05f
private val SCALES = 0.5f..2f

/** The subtitles' size, background and timing under a line that shows them. */
@Composable
private fun SubtitleStylePanel(style: SubtitleStyle) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
    val look = style.appearance
    // why: a bright ground shows what the background is for
    Box(Modifier.fillMaxWidth().height(96.dp).clip(MaterialTheme.shapes.large).background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.tertiary))).testTag("sub-preview"), Alignment.Center) {
        Text(
            stringResource(PlayerRes.string.player_subtitle_sample),
            Modifier.background(Color.Black.copy(alpha = look.backgroundAlpha), MaterialTheme.shapes.extraSmall).padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            color = Color.White,
            fontSize = MaterialTheme.typography.bodyLarge.fontSize * look.scale,
            lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * look.scale,
            maxLines = 1,
        )
    }
    StyleSlider(stringResource(PlayerRes.string.player_subtitle_size), look.scale, SCALES, "sub-scale", style.onScale)
    StyleSlider(stringResource(PlayerRes.string.player_subtitle_background), look.backgroundAlpha, 0f..1f, "sub-bg", style.onBgAlpha)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.xs), Alignment.CenterVertically) {
        val range = style.delayRange
        val step = { by: Long -> style.onDelay((style.delayMillis + by).coerceIn(range.first, range.last)) }
        Text(stringResource(PlayerRes.string.player_subtitle_delay), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        if (style.delayMillis != 0L) TextButton({ style.onDelay(0L) }, Modifier.testTag("sub-delay-reset")) { Text(stringResource(PlayerRes.string.player_subtitle_delay_reset)) }
        FilledTonalIconButton({ step(-DELAY_STEP_MS) }, Modifier.testTag("sub-delay-minus"), enabled = style.delayMillis > range.first) { Icon(Icons.Default.Remove, stringResource(PlayerRes.string.player_subtitle_delay_less)) }
        Text(formatDelaySeconds(style.delayMillis), Modifier.widthIn(min = 64.dp).testTag("sub-delay-readout"), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
        FilledTonalIconButton({ step(DELAY_STEP_MS) }, Modifier.testTag("sub-delay-plus"), enabled = style.delayMillis < range.last) { Icon(Icons.Default.Add, stringResource(PlayerRes.string.player_subtitle_delay_more)) }
    }
}

/** A share of [range], shown as a percentage and set in steps of 5. */
@Composable
private fun StyleSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, tag: String, onValue: (Float) -> Unit) = Column {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        Text(stringResource(PlayerRes.string.player_volume_boost_value, (value * 100f).roundToInt()), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
    }
    Slider(
        // why: an arrow key moves a slider by one step, and by a hundredth of the range without them, which the rounding would undo
        sliderAt(value.coerceIn(range), range, ((range.endInclusive - range.start) / STYLE_STEP).roundToInt() - 1),
        { onValue((it / STYLE_STEP).roundToInt() * STYLE_STEP) },
        Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = label },
        colors = SliderDefaults.colors(activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
    )
}
