package io.gitlab.marcosfariasdev.tyba.ui

import kotlinx.coroutines.delay
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.AnimatedVisibility
import io.gitlab.marcosfariasdev.tyba.ui.player.AudioOnlyBadge
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.round
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.player.MiniPlayerAnchor
import io.gitlab.marcosfariasdev.tyba.core.player.MiniPlayerAnchorPref
import io.gitlab.marcosfariasdev.tyba.core.player.MiniPlayerArea
import io.gitlab.marcosfariasdev.tyba.core.player.MiniPlayerSpot
import io.gitlab.marcosfariasdev.tyba.core.player.nearest
import io.gitlab.marcosfariasdev.tyba.core.player.snackbarLift
import io.gitlab.marcosfariasdev.tyba.core.player.spot
import io.gitlab.marcosfariasdev.tyba.ui.resources.miniplayer_move_bottom_left
import io.gitlab.marcosfariasdev.tyba.ui.resources.miniplayer_move_bottom_right
import io.gitlab.marcosfariasdev.tyba.ui.resources.miniplayer_move_middle_left
import io.gitlab.marcosfariasdev.tyba.ui.resources.miniplayer_move_middle_right
import io.gitlab.marcosfariasdev.tyba.ui.resources.miniplayer_move_top_left
import io.gitlab.marcosfariasdev.tyba.ui.resources.miniplayer_move_top_right
import org.jetbrains.compose.resources.StringResource
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.IntRect
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.ui.player.PlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.player.SeekBar
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** The undecorated desktop window's frame controls; null on Android and when the window keeps its system frame. */
interface WindowControls {
    /** Compose state: reading it recomposes when the window is maximized or restored. */
    val maximized: Boolean
    fun minimize()
    fun toggleMaximize()
    fun close()
    /** Drag moves the window, double-click toggles maximize; children that consume the press (buttons, fields) keep working. */
    @Composable fun DragArea(modifier: Modifier, content: @Composable () -> Unit)
}

internal val LocalWindowControls = staticCompositionLocalOf<WindowControls?> { null }

@Composable
private fun WindowButtons(controls: WindowControls) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    IconAction(Icons.Default.Remove, stringResource(Res.string.shell_minimize), controls::minimize, tint = tint)
    if (controls.maximized) IconAction(Icons.Default.FilterNone, stringResource(Res.string.shell_restore), controls::toggleMaximize, tint = tint)
    else IconAction(Icons.Default.CropSquare, stringResource(Res.string.shell_maximize), controls::toggleMaximize, tint = tint)
    IconAction(Icons.Default.Close, stringResource(Res.string.shell_close), controls::close, tint = tint)
}

/** The title bar where there is no header: the rail and bottom-bar layouts, and over the expanded player's side panel. */
@Composable
internal fun WindowTitleBar(modifier: Modifier = Modifier, onHome: (() -> Unit)? = null) {
    val controls = LocalWindowControls.current ?: return
    val c = MaterialTheme.colorScheme
    controls.DragArea(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(40.dp).background(c.surfaceContainer).padding(horizontal = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Wordmark(MaterialTheme.typography.titleMedium, onHome)
            Spacer(Modifier.weight(1f))
            WindowButtons(controls)
        }
    }
}

private val TOP_EDGE = 6.dp
private val TOP_BAR_LINGER = 700.milliseconds

/** Over a video that reaches the window's top: the title bar slides down while the pointer is at the top edge or on the bar. */
@Composable
internal fun TopEdgeTitleBar(modifier: Modifier = Modifier) {
    LocalWindowControls.current ?: return
    var hot by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(hot) { if (hot) shown = true else { delay(TOP_BAR_LINGER); shown = false } }
    Box(
        modifier.fillMaxWidth().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    when (awaitPointerEvent().type) {
                        PointerEventType.Enter, PointerEventType.Move -> hot = true
                        PointerEventType.Exit -> hot = false
                    }
                }
            }
        },
    ) {
        Spacer(Modifier.fillMaxWidth().height(TOP_EDGE))
        AnimatedVisibility(shown, enter = slideInVertically { -it }, exit = slideOutVertically { -it }) {
            Surface(shadowElevation = 6.dp) { WindowTitleBar() }
        }
    }
}

private const val NAME_TAPS = 5
private val NAME_TAP_GAP = 600.milliseconds

/** The tyba wordmark: a tap goes home, [NAME_TAPS] quick taps tell where the name comes from. */
@Composable
internal fun Wordmark(style: TextStyle, onHome: (() -> Unit)?) {
    val text = @Composable { m: Modifier -> Text(stringResource(Res.string.shell_wordmark), m, style = style, fontWeight = FontWeight.Black, color = MaterialTheme.colorScheme.primary) }
    if (onHome == null) return text(Modifier)
    var taps by remember { mutableStateOf(0) }
    var last by remember { mutableStateOf(TimeSource.Monotonic.markNow()) }
    var meaning by remember { mutableStateOf(false) }
    text(Modifier.clickable(onClickLabel = stringResource(Res.string.nav_feed)) {
        taps = if (last.elapsedNow() <= NAME_TAP_GAP) taps + 1 else 1
        last = TimeSource.Monotonic.markNow()
        if (taps == 1) onHome()
        if (taps >= NAME_TAPS) { taps = 0; meaning = true }
    })
    if (meaning) AlertDialog(
        onDismissRequest = { meaning = false },
        confirmButton = { ConfirmButton(stringResource(Res.string.shell_name_close), Icons.Default.Close, { meaning = false }) },
        title = { Text(stringResource(Res.string.shell_name_title)) },
        text = { Text(stringResource(Res.string.shell_name_meaning)) },
    )
}

internal class NavEntry(val label: String, val icon: @Composable () -> Unit, val selected: Boolean, val onClick: () -> Unit)

@Composable
internal fun TopNavShell(
    entries: List<NavEntry>,
    settings: NavEntry,
    library: Library,
    search: BrowseSession,
    onSearch: (String) -> Unit,
    onFeed: () -> Unit,
    onHome: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // why: the header outlives every screen, so changing tab drops the field's focus and with it the scope panel
    LaunchedEffect(entries.indexOfFirst { it.selected }) { search.closeSuggestions(); focusManager.clearFocus() }
    LaunchedEffect(search.focusTick) { if (search.focusTick > 0) focus.requestFocus() }
    val ctrlKFocusesSearch = Modifier.onPreviewKeyEvent {
        val shortcut = it.type == KeyEventType.KeyDown && it.key == Key.K && (it.isCtrlPressed || it.isMetaPressed)
        if (shortcut) focus.requestFocus()
        shortcut
    }
    Box(Modifier.fillMaxSize().then(ctrlKFocusesSearch)) {
        Column(Modifier.fillMaxSize()) {
            Header(entries, settings, library, search, onSearch, onFeed, onHome, focus)
            content(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Header(entries: List<NavEntry>, settings: NavEntry, library: Library, search: BrowseSession, onSearch: (String) -> Unit, onFeed: () -> Unit, onHome: () -> Unit, focus: FocusRequester) {
    val controls = LocalWindowControls.current
    if (controls == null) HeaderRow(entries, settings, library, search, onSearch, onFeed, onHome, focus, null)
    else controls.DragArea(Modifier.fillMaxWidth()) { HeaderRow(entries, settings, library, search, onSearch, onFeed, onHome, focus, controls) }
}

@Composable
private fun HeaderRow(entries: List<NavEntry>, settings: NavEntry, library: Library, search: BrowseSession, onSearch: (String) -> Unit, onFeed: () -> Unit, onHome: () -> Unit, focus: FocusRequester, controls: WindowControls?) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.semantics { isTraversalGroup = true }.fillMaxWidth().background(c.surfaceContainer).height(Sizes.header).padding(horizontal = Spacing.xl),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Wordmark(MaterialTheme.typography.headlineSmall, onHome)
        Spacer(Modifier.width(Spacing.xxl))
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            entries.forEachIndexed { i, e ->
                ToggleButton(
                    e.selected, { e.onClick() }, Modifier.semantics { role = Role.Tab },
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                ) {
                    e.icon()
                    Spacer(Modifier.width(Spacing.sm))
                    Text(e.label, maxLines = 1)
                }
            }
        }
        Box(Modifier.weight(1f).padding(start = Spacing.xl), Alignment.CenterEnd) {
            SearchField(library, search, onSearch, onFeed, focus, Modifier.widthIn(max = Sizes.headerSearch).fillMaxWidth())
        }
        Spacer(Modifier.width(Spacing.sm))
        IconAction(Icons.Default.Settings, settings.label, settings.onClick, tint = if (settings.selected) c.primary else c.onSurfaceVariant)
        if (controls != null) {
            Spacer(Modifier.width(Spacing.sm))
            WindowButtons(controls)
        }
    }
}

@Composable
private fun SearchField(library: Library, search: BrowseSession, onSearch: (String) -> Unit, onFeed: () -> Unit, focus: FocusRequester, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val ss = rememberSearchSources(library)
    val keys = ss.sources.map { it.key }
    val query = search.query
    var bounds by remember { mutableStateOf<IntRect?>(null) }
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    fun pick(q: String) {
        search.closeSuggestions()
        search.submitText(q, ss.trigger, ss.keys, onFeed, onSearch)
    }
    fun submit() {
        if (query.isNotBlank()) pick(query.trim())
    }
    val hint = stringResource(Res.string.shell_search_hint)
    BasicTextField(
        query, { search.onType(it, ss.trigger, ss.keys, keys) },
        modifier.height(48.dp).trackBounds { bounds = it }.semantics { contentDescription = hint }.focusRequester(focus).onFocusChanged { if (it.isFocused && !focused) search.offer(keys); focused = it.isFocused }.onPreviewKeyEvent {
            val escape = it.type == KeyEventType.KeyDown && it.key == Key.Escape && focused
            if (escape) { search.closeSuggestions(); focusManager.clearFocus() }
            escape || search.suggestionKey(it, ::pick)
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
        cursorBrush = SolidColor(c.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { submit() }),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxSize().background(c.surfaceContainerHigh, CircleShape).padding(horizontal = Spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchScopeLead(search.sources, ss.sources, ss.icons, ss.names, query.isNotEmpty()) { Icon(Icons.Default.Search, null, tint = c.onSurfaceVariant) }
                Spacer(Modifier.width(Spacing.md))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(stringResource(Res.string.shell_search_hint), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                    field()
                }
                if (query.isNotEmpty()) IconAction(Icons.Default.Delete, stringResource(Res.string.search_clear), { search.clear(keepOpen = focused) }, tint = c.onSurfaceVariant)
                else Text(
                    stringResource(Res.string.shell_search_shortcut),
                    Modifier.border(1.dp, c.outlineVariant, MaterialTheme.shapes.small).padding(horizontal = 6.dp, vertical = 2.dp),
                    color = c.onSurfaceVariant, style = MaterialTheme.typography.labelSmall,
                )
                SearchScopePanel(search, ss, bounds, ::pick)
            }
        },
    )
}

/** The mini-player as a card over the content: the top-bar and rail layouts. It snaps to one of six anchors; drag it, or use the screen reader actions. */
@Composable
internal fun FloatingPlayer(player: PlayerUi, modifier: Modifier) {
    if (player.expanded) return
    val np = player.controller.nowPlaying.collectAsState().value ?: return
    val st by player.platform.engine.state.collectAsState()
    val scope = rememberCoroutineScope()
    val shape = MaterialTheme.shapes.extraLarge
    val anchorPref = rememberPref(player.library, MiniPlayerAnchorPref)
    val anchor = anchorPref.value
    val reduce = reduceMotion()
    val density = LocalDensity.current
    DisposableEffect(Unit) { onDispose { player.floatingLift = 0.dp } }
    BoxWithConstraints(modifier.fillMaxSize()) {
        var card by remember { mutableStateOf(IntSize.Zero) }
        val area = MiniPlayerArea(
            constraints.maxWidth, constraints.maxHeight, card.width, card.height,
            with(density) { Spacing.xl.roundToPx() }, with(density) { Sizes.header.roundToPx() },
        )
        val target = area.spot(anchor)
        val position = remember { Animatable(Offset(target.x.toFloat(), target.y.toFloat()), Offset.VectorConverter) }
        var dragging by remember { mutableStateOf(false) }
        suspend fun settle(s: MiniPlayerSpot) {
            val to = Offset(s.x.toFloat(), s.y.toFloat())
            if (reduce || card == IntSize.Zero) position.snapTo(to) else position.animateTo(to, spring(stiffness = Spring.StiffnessMediumLow))
        }
        LaunchedEffect(target, card) { if (!dragging) settle(target) }
        LaunchedEffect(anchor, area) {
            player.floatingLift = with(density) { area.snackbarLift(anchor, Sizes.snackbarMax.roundToPx().coerceAtMost(area.width)).toDp() }
        }
        if (dragging) for (a in MiniPlayerAnchor.entries) {
            val s = area.spot(a)
            Box(Modifier.offset { IntOffset(s.x, s.y) }.size(with(density) { card.width.toDp() }, with(density) { card.height.toDp() }).border(2.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), shape))
        }
        val labels = MiniPlayerAnchor.entries.map { it to stringResource(it.moveLabel()) }
        val open = stringResource(Res.string.shell_open_player)
        val loading = stringResource(Res.string.a11y_sr_loading)
        Surface(
            Modifier
                .offset { position.value.round() }
                .graphicsLayer { alpha = if (card == IntSize.Zero) 0f else 1f }
                .onSizeChanged { card = it }
                .semantics {
                    isTraversalGroup = true
                    customActions = labels.map { (a, label) -> CustomAccessibilityAction(label) { anchorPref.set(a); true } }
                }
                .width(Sizes.floatingPlayer)
                .shadow(if (dragging) 24.dp else 12.dp, shape),
            shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            // why: mpv's video is a heavyweight GL canvas that takes every pointer event over it, so on desktop only the title row and the rest of the card start a drag, and a tap there opens the player
            Column(
                Modifier
                    .pointerInput(area, reduce) {
                        detectDragGestures(
                            onDragStart = { dragging = true },
                            onDrag = { change, delta -> change.consume(); scope.launch { position.snapTo(position.value + Offset(delta.x, delta.y)) } },
                            onDragEnd = {
                                val to = area.nearest(position.value.x, position.value.y)
                                anchorPref.set(to)
                                scope.launch { settle(area.spot(to)); dragging = false }
                            },
                            onDragCancel = { scope.launch { settle(area.spot(anchor)); dragging = false } },
                        )
                    }
                    .clickable(onClickLabel = open) { player.expanded = true },
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
                    // why: the desktop renderer needs a composed surface to keep drawing video
                    if (!np.audioOnly) player.platform.VideoSurface(Modifier.matchParentSize().mediaCorrection())
                    else AsyncImage(rememberBranded(np.item).thumbnail, null, Modifier.matchParentSize().mediaCorrection(), contentScale = ContentScale.Crop)
                    // fixed scrim so the white controls read on bright frames; the audio badge has its own Scrim background
                    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(56.dp).testTag("floating-player-scrim").background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))))
                    if (np.audioOnly) AudioOnlyBadge(Modifier.align(Alignment.BottomStart).padding(Spacing.sm))
                    ScrimIcon(Icons.Default.Close, stringResource(Res.string.miniplayer_close), { scope.launch { player.controller.close() } }, Modifier.align(Alignment.TopEnd))
                }
                if (!np.live) SeekBar(st.positionMillis, st.durationMillis, st.bufferedMillis, emptyList(), emptyList(), player.controller::seekTo, compact = true)
                Row(Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(rememberBranded(np.item).title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        np.item.creatorName?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    FilledIconButton({ player.controller.togglePlay() }, Modifier.size(48.dp)) {
                        if (st.buffering) LoadingIndicator(Modifier.size(24.dp).semantics { contentDescription = loading })
                        else if (st.playing) Icon(Icons.Default.Pause, stringResource(Res.string.miniplayer_pause))
                        else Icon(Icons.Default.PlayArrow, stringResource(Res.string.miniplayer_play))
                    }
                    IconAction(Icons.Default.SkipNext, stringResource(Res.string.miniplayer_next), { scope.launch { player.controller.next() } })
                    IconAction(Icons.Default.KeyboardArrowUp, open, { player.expanded = true })
                }
            }
        }
    }
}

private fun MiniPlayerAnchor.moveLabel(): StringResource = when (this) {
    MiniPlayerAnchor.TOP_LEFT -> Res.string.miniplayer_move_top_left
    MiniPlayerAnchor.TOP_RIGHT -> Res.string.miniplayer_move_top_right
    MiniPlayerAnchor.MIDDLE_LEFT -> Res.string.miniplayer_move_middle_left
    MiniPlayerAnchor.MIDDLE_RIGHT -> Res.string.miniplayer_move_middle_right
    MiniPlayerAnchor.BOTTOM_LEFT -> Res.string.miniplayer_move_bottom_left
    MiniPlayerAnchor.BOTTOM_RIGHT -> Res.string.miniplayer_move_bottom_right
}

/** White icon button with a soft dark shadow copy beneath it, for controls drawn over the picture. */
@Composable
private fun ScrimIcon(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        Icon(icon, null, Modifier.align(Alignment.Center).offset(1.dp, 1.dp).clearAndSetSemantics {}, tint = Color.Black.copy(alpha = 0.5f))
        IconAction(icon, label, onClick, tint = OnScrim)
    }
}
