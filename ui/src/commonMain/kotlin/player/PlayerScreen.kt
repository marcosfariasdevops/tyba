package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.foundation.layout.size
import io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.ui.OnScrim
import io.gitlab.marcosfariasdev.tyba.ui.Scrim
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.ui.reduceMotion
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.expandIn
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.text.style.TextAlign
import io.gitlab.marcosfariasdev.tyba.ui.rememberBranded
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.Sizes
import io.gitlab.marcosfariasdev.tyba.ui.Avatar
import io.gitlab.marcosfariasdev.tyba.ui.compactCount
import io.gitlab.marcosfariasdev.tyba.ui.categoryLabelOrSourceName
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Crop169
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.TextButton
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.IconToggleButton
import androidx.compose.material.icons.filled.ClosedCaptionOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.originalAudioOf
import io.gitlab.marcosfariasdev.tyba.core.player.showsMusicPlayer
import io.gitlab.marcosfariasdev.tyba.core.player.audioLabelsOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.core.player.commentsMode
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.SpeakerNotesOff
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.segmentColors
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerNotice
import io.gitlab.marcosfariasdev.tyba.core.player.SPEEDS
import io.gitlab.marcosfariasdev.tyba.core.player.audioLanguagesOf
import io.gitlab.marcosfariasdev.tyba.core.player.qualityChoices
import io.gitlab.marcosfariasdev.tyba.ui.creatorLink
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerEngine
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import io.gitlab.marcosfariasdev.tyba.core.library.GestureSettings
import io.gitlab.marcosfariasdev.tyba.core.library.gestures
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private enum class Menu { Settings, Speed, Quality, Audio, Subtitles, Translate, Comments }

@Composable
fun PlayerScreen(player: PlayerUi, onCollapse: () -> Unit) {
    val reduce = reduceMotion()
    val controller = player.controller
    val platform = player.platform
    val engine = platform.engine
    val np by controller.nowPlaying.collectAsState()
    val es by engine.state.collectAsState()
    val fullscreen by platform.fullscreen.collectAsState()
    val inPip by platform.inPictureInPicture.collectAsState()
    val gestures by remember(player.library) { player.library.gestures() }.collectAsState(GestureSettings())
    var dragVolume by remember { mutableStateOf<Float?>(null) }
    var theater by remember { mutableStateOf(false) }
    var panelOpen by rememberSaveable { mutableStateOf(true) }
    var showStats by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    // why: a screen reader or keyboard focus in progress must not lose its control to the auto-hide
    var controlsFocused by remember { mutableStateOf(false) }
    var interaction by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf<Menu?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val playing = es.playing
    val commentsMode by remember(player.library) { player.library.commentsMode() }.collectAsState(CommentsMode.PANEL)
    val comments = rememberCommentsUi(player.library, np, commentsMode, es.positionMillis)

    fun poke() { interaction++ }
    fun collapse() { if (fullscreen) platform.setFullscreen(false) else onCollapse() }
    fun shoot() {
        scope.launch {
            val where = platform.screenshot()
            snackbar.showSnackbar(
                if (where != null) getString(Res.string.player_screenshot_saved, where) else getString(Res.string.player_screenshot_failed),
            )
        }
    }

    val translated = stringResource(Res.string.player_subtitles_translated, "%s")
    SideEffect { controller.translatedLabel = { translated.replace("%s", displayLanguage(it)) } }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(interaction, playing, menu, controlsFocused) {
        controlsVisible = true
        if (playing && menu == null && !controlsFocused) { delay(3000); controlsVisible = false }
    }
    LaunchedEffect(Unit) {
        controller.notices.collect { n ->
            scope.launch {
                when (n) {
                    is PlayerNotice.Skipped -> {
                        val r = snackbar.showSnackbar(getString(Res.string.player_skipped, getString(segmentLabel(n.segment.category))), getString(Res.string.player_undo))
                        if (r == SnackbarResult.ActionPerformed) controller.undoSkip(n.segment)
                    }
                    is PlayerNotice.AskSkip -> {
                        val r = snackbar.showSnackbar(
                            getString(Res.string.player_ask_skip, getString(segmentLabel(n.segment.category))),
                            getString(Res.string.player_skip), duration = SnackbarDuration.Long,
                        )
                        if (r == SnackbarResult.ActionPerformed) controller.acceptSkip(n.segment)
                    }
                    is PlayerNotice.Failed -> if (controller.nowPlaying.value?.error != n.message) snackbar.showSnackbar(shortError(n.message))
                }
            }
        }
    }

    val keys = Modifier
        .focusRequester(focus)
        .focusable()
        .onPreviewKeyEvent { e ->
            poke()
            if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { collapse(); true } else false
        }
        .playerShortcuts { a ->
            when (a) {
                PlayerAction.TogglePlay -> controller.togglePlay()
                is PlayerAction.SeekBy -> controller.seekBy(a.millis)
                is PlayerAction.SeekToFraction -> controller.seekToFraction(a.fraction)
                is PlayerAction.Volume -> engine.setVolume((es.volume + a.delta).coerceIn(0f, 1f))
                PlayerAction.ToggleMute -> engine.setMuted(!es.muted)
                PlayerAction.ToggleFullscreen -> platform.setFullscreen(!fullscreen)
                PlayerAction.ToggleTheater -> theater = !theater
                PlayerAction.ToggleSubtitles -> controller.toggleSubtitles()
                is PlayerAction.FrameStep -> if (!playing) engine.frameStep(a.forward)
                is PlayerAction.Speed -> controller.stepSpeed(a.up)
                PlayerAction.Next -> scope.launch { controller.next() }
                PlayerAction.Previous -> scope.launch { controller.previous() }
                PlayerAction.Screenshot -> shoot()
                PlayerAction.ToggleStats -> showStats = !showStats
            }
        }

    if (inPip) {
        platform.VideoSurface(Modifier.fillMaxSize())
        return
    }


    val actionsHost = remember(player) { PlayerActionsHost(player, scope, snackbar) }

    CompositionLocalProvider(LocalPlayerActions provides actionsHost) { Box(keys.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val sideBySide = maxWidth > Sizes.playerSideWindow
            val boxW = maxWidth
            val boxH = maxHeight
            val n = np
            if (n != null && !fullscreen && n.showsMusicPlayer) {
                MusicPlayer(player, n, es, ::collapse)
                return@BoxWithConstraints
            }
            val drawVideo: @Composable (Modifier) -> Unit = { m ->
                Box(
                    m.background(Color.Black)
                        .pointerInput(Unit) {
                            awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); poke() } }
                        }
                        .playerGestures(
                            gestures, fullscreen, platform::setFullscreen,
                            onVolumeByHeightFraction = { f ->
                                val v = ((dragVolume ?: if (es.muted) 0f else es.volume) + f).coerceIn(0f, 1f)
                                dragVolume = v
                                engine.setMuted(false)
                                engine.setVolume(v)
                            },
                            onVolumeEnd = { dragVolume = null },
                        )
                        .pointerInput(Unit) { detectTapGestures { if (controlsVisible && playing) controlsVisible = false else poke() } },
                ) {
                    // why: with no video track the last frame would stay frozen on screen, so audio-only shows the cover and says so
                    if (n?.audioOnly == true) AudioOnlyCover(n, Modifier.fillMaxSize())
                    else platform.VideoSurface(Modifier.fillMaxSize())
                    if (n != null && comments.mode == CommentsMode.OVERLAY && (comments.track != null || comments.chat != null)) {
                        CommentsOverlay(comments.track, comments.chat, es, Modifier.fillMaxSize())
                    }
                    dragVolume?.let { VolumeBadge(it, Modifier.align(Alignment.CenterEnd).padding(Spacing.lg)) }
                    if (n != null) {
                        if (showStats) StatsOverlay(es.stats, Modifier.align(Alignment.TopStart).padding(8.dp))
                    }
                    AnimatedVisibility(
                        controlsVisible || !playing, Modifier.fillMaxSize(),
                        enter = if (reduce) EnterTransition.None else fadeIn() + expandIn(),
                        exit = if (reduce) ExitTransition.None else shrinkOut() + fadeOut(),
                    ) {
                        if (n != null) Controls(
                            n, es, comments, sideBySide, fullscreen, n.error != null, menu, { menu = it }, theater, panelOpen,
                            onCollapse = ::collapse, onTheater = { theater = !theater },
                            onFullscreen = { platform.setFullscreen(!fullscreen) },
                            onPanel = { panelOpen = !panelOpen },
                            onShoot = ::shoot, onStats = { showStats = !showStats }, onFocusWithin = { controlsFocused = it }, controller = controller, engine = engine, scope = scope,
                        )
                    }
                    // why: drawn over the controls' scrim, so a slow open or seek never looks like a frozen frame
                    if (n != null && n.error == null && (n.loading || es.buffering)) LoadingIndicator(Modifier.align(Alignment.Center))
                    n?.error?.let { err ->
                        Column(
                            Modifier.align(Alignment.Center).widthIn(max = 480.dp)
                                .padding(horizontal = Spacing.lg, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            if (n.item.membersOnly) {
                                Icon(Icons.Default.Lock, null, tint = Color.White)
                                Text(stringResource(Res.string.members_only_player), style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text(
                                    shortError(err), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f),
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                )
                            } else Text(shortError(err), color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            Button({ controller.open(n.item) }) { Text(stringResource(Res.string.player_retry)) }
                        }
                    }
                }
            }
            // why: the layout branches below are different call sites; movable content moves the one VideoSurface instead of disposing and recreating mpv's view
            val latest = rememberUpdatedState(drawVideo)
            val video = remember { movableContentOf<Modifier> { m -> latest.value(m) } }
            when {
                fullscreen -> video(Modifier.fillMaxSize())
                sideBySide && !theater && panelOpen -> {
                    val v = playerVideoSize(boxW - Sizes.sidePanel, boxH)
                    // why: the video stops growing at 70% of the height; the side panel takes the width it leaves and the details keep the video's width
                    val panelW = (boxW - v.width).coerceAtMost(Sizes.sidePanelMax)
                    Row(Modifier.fillMaxSize(), Arrangement.Center) {
                        Column(Modifier.width(v.width).verticalScroll(rememberScrollState())) {
                            video(Modifier.size(v))
                            if (n != null) Details(n, es.positionMillis, controller::seekTo)
                        }
                        if (n != null) SidePanel(player, n, comments, es.positionMillis, es.durationMillis, controller::seekTo, Modifier.width(panelW).fillMaxHeight(), panelThumbnail(panelW))
                    }
                }
                else -> {
                    val v = playerVideoSize(boxW, boxH)
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                        video(Modifier.size(v))
                        Column(Modifier.width(v.width)) {
                            if (n != null) Details(n, es.positionMillis, controller::seekTo)
                            if (panelOpen && n != null) SidePanel(player, n, comments, es.positionMillis, es.durationMillis, controller::seekTo, Modifier.fillMaxWidth().heightIn(max = 480.dp), panelThumbnail(v.width))
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    } }
}

@Composable
private fun Controls(
    n: io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying,
    es: io.gitlab.marcosfariasdev.tyba.core.player.EngineState,
    comments: CommentsUi,
    wide: Boolean,
    fullscreen: Boolean,
    failed: Boolean,
    menu: Menu?,
    setMenu: (Menu?) -> Unit,
    theater: Boolean,
    panelOpen: Boolean,
    onCollapse: () -> Unit,
    onTheater: () -> Unit,
    onFullscreen: () -> Unit,
    onPanel: () -> Unit,
    onShoot: () -> Unit,
    onStats: () -> Unit,
    onFocusWithin: (Boolean) -> Unit,
    controller: io.gitlab.marcosfariasdev.tyba.core.player.PlayerController,
    engine: PlayerEngine,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    val chapters = n.detail?.chapters.orEmpty()
    val library = LocalPlayerUi.current.library
    val segmentColors by remember(library) { library.segmentColors() }.collectAsState(emptyMap())
    val live = n.live || es.live
    val loop by controller.loop.collectAsState()
    val original = n.streams?.let(::originalAudioOf)
    val audioLabels = n.streams?.let(::audioLabelsOf).orEmpty()
    val audio = n.streams?.let(::audioLanguagesOf).orEmpty()
        .ifEmpty { es.audioTracks.map { it.language } }
        .map { lang ->
            val label = audioLabels[lang]
                ?: if (lang != null && lang == original && n.streams?.streams?.any { it.original } == true) stringResource(Res.string.player_audio_original, languageLabel(lang))
                else languageLabel(lang)
            AudioOption(lang.orEmpty(), label)
        }
    val translations = n.streams?.takeIf { s -> s.subtitles.any { it.translateUrl != null } }?.translations.orEmpty()
    val heights = qualityChoices(n, es)
    val qualityLabel = when (val q = n.quality) {
        Quality.Auto -> stringResource(Res.string.pickers_auto)
        is Quality.Max -> "${heights.filter { it <= q.height }.maxOrNull() ?: q.height}p"
    }
    CompositionLocalWhite {
        BoxWithConstraints(Modifier.fillMaxSize().semantics { isTraversalGroup = true }.onFocusChanged { onFocusWithin(it.hasFocus) }) {
            // why: speed, quality and theater sit on the bar when it has room; on a narrow bar the pickers move up beside the title
            val narrow = maxWidth < 560.dp
            val roomy = maxWidth >= 760.dp
            val showVolume = maxWidth >= 400.dp
            val volumeSlider = maxWidth >= 860.dp
            val pickers: @Composable () -> Unit = {
                if (es.subtitleTracks.isNotEmpty() || translations.isNotEmpty()) Box {
                    IconButton({ setMenu(Menu.Subtitles) }) {
                        Icon(if (es.selectedSubtitle != null) Icons.Default.ClosedCaption else Icons.Default.ClosedCaptionOff, stringResource(Res.string.player_subtitles))
                    }
                    SubtitleMenu(
                        menu == Menu.Subtitles, { setMenu(null) }, es.subtitleTracks, es.selectedSubtitle, controller::selectSubtitle,
                        onTranslate = if (translations.isEmpty()) null else ({ setMenu(Menu.Translate) }),
                    )
                    TranslateMenu(menu == Menu.Translate, { setMenu(null) }, translations, n.subtitleTranslation, controller::translateSubtitles)
                }
                if (comments.available) Box {
                    IconButton({ setMenu(Menu.Comments) }) {
                        Icon(
                            if (comments.mode == CommentsMode.OFF) Icons.Default.SpeakerNotesOff else Icons.AutoMirrored.Filled.Comment,
                            stringResource(Res.string.player_comments),
                        )
                    }
                    CommentsMenu(menu == Menu.Comments, { setMenu(null) }, comments.mode) { saveCommentsMode(scope, library, it) }
                }
                if (audio.size >= 2) Box {
                    IconButton({ setMenu(Menu.Audio) }) { Icon(Icons.Default.RecordVoiceOver, stringResource(Res.string.player_audio_language)) }
                    AudioMenu(menu == Menu.Audio, { setMenu(null) }, audio, n.audioLanguage.orEmpty()) {
                        controller.setAudioLanguage(it.id.ifEmpty { null })
                    }
                }
                if (roomy && !live) Box {
                    val speed = stringResource(Res.string.player_speed)
                    TextButton({ setMenu(Menu.Speed) }, Modifier.semantics { contentDescription = speed }) {
                        Text("${es.speed.toString().removeSuffix(".0")}×", maxLines = 1)
                    }
                    SpeedMenu(menu == Menu.Speed, { setMenu(null) }, SPEEDS, es.speed, controller::setSpeed)
                }
                if (roomy && !n.audioOnly) Box {
                    val quality = stringResource(Res.string.player_quality)
                    TextButton({ setMenu(Menu.Quality) }, Modifier.semantics { contentDescription = quality }) { Text(qualityLabel, maxLines = 1) }
                    QualityMenu(menu == Menu.Quality, { setMenu(null) }, heights, n.quality, controller::setQuality)
                }
                Box {
                    IconButton({ setMenu(Menu.Settings) }) { Icon(Icons.Default.Settings, stringResource(Res.string.player_settings)) }
                    DropdownMenu(menu == Menu.Settings, { setMenu(null) }) {
                        if (!roomy && !live) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_speed)) },
                            onClick = { setMenu(Menu.Speed) },
                            leadingIcon = { Icon(Icons.Default.Speed, null) },
                            trailingIcon = { Text("${es.speed}x") },
                        )
                        if (!roomy) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_quality)) },
                            onClick = { setMenu(Menu.Quality) },
                            leadingIcon = { Icon(Icons.Default.HighQuality, null) },
                            trailingIcon = { Text(qualityLabel) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_audio_only)) },
                            onClick = { controller.setAudioOnly(!n.audioOnly) },
                            leadingIcon = { Icon(Icons.Default.Headphones, null) },
                            trailingIcon = { Checkbox(n.audioOnly, null) },
                        )
                        if (!live) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_loop)) },
                            onClick = { controller.setLoop(!loop) },
                            leadingIcon = { Icon(Icons.Default.Repeat, null) },
                            trailingIcon = { Checkbox(loop, null) },
                        )
                        if (wide && !fullscreen && !roomy) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_theater)) },
                            onClick = { onTheater(); setMenu(null) },
                            leadingIcon = { Icon(Icons.Default.Crop169, null) },
                            trailingIcon = { Checkbox(theater, null) },
                        )
                        if (!n.audioOnly) DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_screenshot)) },
                            onClick = { onShoot(); setMenu(null) },
                            leadingIcon = { Icon(Icons.Default.PhotoCamera, null) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.player_stats)) },
                            onClick = { onStats(); setMenu(null) },
                            leadingIcon = { Icon(Icons.Default.Info, null) },
                        )
                    }
                    if (!roomy && !live) SpeedMenu(menu == Menu.Speed, { setMenu(null) }, SPEEDS, es.speed, controller::setSpeed)
                    if (!roomy) QualityMenu(menu == Menu.Quality, { setMenu(null) }, heights, n.quality, controller::setQuality)
                }
                if (wide && !fullscreen && roomy) IconToggleButton(theater, { onTheater() }) {
                    Icon(Icons.Default.Crop169, stringResource(Res.string.player_theater))
                }
            }
            Row(
                Modifier.align(Alignment.TopStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0x99000000), Color.Transparent))),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onCollapse) { Icon(Icons.Default.KeyboardArrowDown, stringResource(Res.string.player_collapse)) }
                Text(rememberBranded(n.item).title, Modifier.weight(1f).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (fullscreen) PlayerActions(n, compact = true)
                if (narrow && !failed) pickers()
            }
            if (!failed) Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xB3000000))))
                    .padding(start = 8.dp, end = 8.dp, top = 32.dp),
            ) {
                SeekBar(
                    es.positionMillis, es.durationMillis, es.bufferedMillis, chapters, n.segments,
                    onSeek = controller::seekTo, seekableStartMillis = es.seekableStartMillis, segmentColors = segmentColors,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ scope.launch { controller.previous() } }) { Icon(Icons.Default.SkipPrevious, stringResource(Res.string.player_previous)) }
                    IconButton({ controller.togglePlay() }) {
                        if (es.playing) Icon(Icons.Default.Pause, stringResource(Res.string.player_pause))
                        else Icon(Icons.Default.PlayArrow, stringResource(Res.string.player_play))
                    }
                    IconButton({ scope.launch { controller.next() } }) { Icon(Icons.Default.SkipNext, stringResource(Res.string.player_next)) }
                    if (showVolume) VolumeControl(es, engine, slider = volumeSlider)
                    if (live) {
                        FilterChip(es.atLiveEdge, { controller.goLive() }, { Text(stringResource(Res.string.player_live)) }, Modifier.padding(start = 8.dp))
                    } else {
                        Text(formatTime(es.positionMillis) + " / " + formatTime(es.durationMillis ?: 0), Modifier.padding(start = 8.dp), maxLines = 1)
                    }
                    chapterAt(es.positionMillis, chapters)?.let {
                        Text(it.title, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } ?: Spacer(Modifier.weight(1f))
                    if (!narrow) pickers()
                    IconButton(onPanel) {
                        Icon(
                            Icons.AutoMirrored.Filled.QueueMusic,
                            stringResource(if (panelOpen) Res.string.player_queue_hide else Res.string.player_queue_show),
                        )
                    }
                    IconButton(onFullscreen) {
                        if (fullscreen) Icon(Icons.Default.FullscreenExit, stringResource(Res.string.player_exit_fullscreen))
                        else Icon(Icons.Default.Fullscreen, stringResource(Res.string.player_fullscreen))
                    }
                }
            }
        }
    }
}

@Composable
private fun VolumeBadge(volume: Float, modifier: Modifier) {
    Row(
        modifier.background(Color(0x99000000), MaterialTheme.shapes.medium).padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(if (volume == 0f) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, null, tint = Color.White)
        Text("${(volume * 100).roundToInt()}%", color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun VolumeControl(es: io.gitlab.marcosfariasdev.tyba.core.player.EngineState, engine: PlayerEngine, slider: Boolean) {
    IconButton({ engine.setMuted(!es.muted) }) {
        if (es.muted || es.volume == 0f) Icon(Icons.AutoMirrored.Filled.VolumeOff, stringResource(Res.string.player_unmute))
        else Icon(Icons.AutoMirrored.Filled.VolumeUp, stringResource(Res.string.player_mute))
    }
    if (slider) {
        val label = stringResource(Res.string.player_volume)
        Slider(
            if (es.muted) 0f else es.volume,
            { engine.setMuted(false); engine.setVolume(it) },
            Modifier.width(96.dp).semantics { contentDescription = label },
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
        )
    }
}

@Composable
private fun CompositionLocalWhite(content: @Composable () -> Unit) =
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides Color.White,
        content = content,
    )

@Composable
private fun Details(
    n: io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying,
    position: Long,
    onSeek: (Long) -> Unit,
) {
    var expanded by remember(n.item) { mutableStateOf(false) }
    Column(Modifier.padding(16.dp)) {
        Text(rememberBranded(n.item).title, style = MaterialTheme.typography.titleLarge)
        partLabel(n)?.let { Text("$it · ${n.part?.title.orEmpty()}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        PlayerActions(n, compact = false, Modifier.padding(vertical = 8.dp))
        val openChannel = creatorLink(n.item)
        n.item.creatorName?.let {
            Row(Modifier.padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Avatar(it, null, Sizes.avatar)
                Text(
                    it,
                    Modifier.padding(start = Spacing.md).let { m -> if (openChannel == null) m else m.clickable(onClickLabel = stringResource(Res.string.channel_open), onClick = openChannel) },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (openChannel == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                )
            }
        }
        val meta = listOfNotNull(
            n.detail?.views?.let { stringResource(Res.string.player_views, compactCount(it)) },
            n.detail?.category?.let { categoryLabelOrSourceName(it) },
        ).joinToString(" · ")
        if (meta.isNotEmpty()) Text(meta, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        n.detail?.description?.takeIf { it.isNotBlank() }?.let {
            Column(Modifier.fillMaxWidth().padding(top = Spacing.md).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(Spacing.md)) {
                Text(it, maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
                TextButton({ expanded = !expanded }) {
                    Text(stringResource(if (expanded) Res.string.player_show_less else Res.string.player_show_more))
                }
            }
        }
    }
}

private fun shortError(s: String) = s.lineSequence().first().trim().take(160)

@Composable
private fun AudioOnlyCover(n: NowPlaying, modifier: Modifier) {
    Box(modifier) {
        AsyncImage(rememberBranded(n.item).thumbnail, null, Modifier.matchParentSize(), contentScale = ContentScale.Fit, alpha = 0.6f)
        AudioOnlyBadge(Modifier.align(Alignment.TopCenter).padding(top = 64.dp))
    }
}

/** A "headphones · Audio only" chip, shown wherever the player draws the cover instead of the video. */
@Composable
internal fun AudioOnlyBadge(modifier: Modifier = Modifier, label: Boolean = true) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(Scrim).padding(horizontal = if (label) 12.dp else 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val text = stringResource(Res.string.player_audio_only)
        Icon(Icons.Default.Headphones, if (label) null else text, Modifier.size(if (label) 18.dp else 14.dp), tint = OnScrim)
        if (label) Text(text, color = OnScrim, style = MaterialTheme.typography.labelLarge)
    }
}
