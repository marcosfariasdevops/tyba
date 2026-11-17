package io.gitlab.marcosfariasdev.tyba.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Crop169
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadChoice
import io.gitlab.marcosfariasdev.tyba.core.download.chooseDownload
import io.gitlab.marcosfariasdev.tyba.core.library.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.core.library.removeFromQueue
import io.gitlab.marcosfariasdev.tyba.core.library.toPlayItem
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerAction
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerNotice
import io.gitlab.marcosfariasdev.tyba.core.player.SPEEDS
import io.gitlab.marcosfariasdev.tyba.core.player.audioLanguagesOf
import io.gitlab.marcosfariasdev.tyba.core.player.qualityChoices
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private enum class Menu { Speed, Quality, Audio, Subtitles }

@Composable
fun PlayerScreen(player: PlayerUi, onCollapse: () -> Unit) {
    val controller = player.controller
    val platform = player.platform
    val engine = platform.engine
    val np by controller.nowPlaying.collectAsState()
    val es by engine.state.collectAsState()
    val fullscreen by platform.fullscreen.collectAsState()
    val inPip by platform.inPictureInPicture.collectAsState()
    var theater by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var interaction by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf<Menu?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val downloads by player.downloads.downloads().collectAsState(emptyList())
    val focus = remember { FocusRequester() }
    val playing = es.playing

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

    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(interaction, playing, menu) {
        controlsVisible = true
        if (playing && menu == null) { delay(3000); controlsVisible = false }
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
                    is PlayerNotice.Failed -> snackbar.showSnackbar(n.message)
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
                PlayerAction.ToggleSubtitles -> engine.selectSubtitle(if (es.selectedSubtitle != null) null else es.subtitleTracks.firstOrNull()?.id)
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

    val queue: @Composable (Modifier) -> Unit = { m ->
        QueuePanel(
            player.library,
            onPlay = { scope.launch { player.library.removeFromQueue(it.id); controller.open(it.toPlayItem()) } },
            modifier = m,
        )
    }

    Box(keys.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 840.dp
            val n = np
            val video: @Composable (Modifier) -> Unit = { m ->
                Box(
                    m.background(Color.Black)
                        .pointerInput(Unit) {
                            awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); poke() } }
                        }
                        .pointerInput(Unit) { detectTapGestures { if (controlsVisible && playing) controlsVisible = false else poke() } },
                ) {
                    platform.VideoSurface(Modifier.fillMaxSize())
                    if (n != null) {
                        if (showStats) StatsOverlay(es.stats, Modifier.align(Alignment.TopStart).padding(8.dp))
                        if (n.loading || es.buffering) CircularProgressIndicator(Modifier.align(Alignment.Center))
                        n.error?.let { err ->
                            Column(Modifier.align(Alignment.Center).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(err, color = Color.White)
                                Button({ controller.open(n.item) }) { Text(stringResource(Res.string.player_retry)) }
                            }
                        }
                    }
                    AnimatedVisibility(controlsVisible || !playing, Modifier.fillMaxSize()) {
                        if (n != null) Controls(
                            n, es, wide, fullscreen, menu, { menu = it }, theater,
                            onCollapse = ::collapse, onShoot = ::shoot,
                            onStats = { showStats = !showStats }, onTheater = { theater = !theater },
                            onFullscreen = { platform.setFullscreen(!fullscreen) },
                            onSubtitle = engine::selectSubtitle, controller = controller, scope = scope,
                            player = player, downloads = downloads, snackbar = snackbar,
                        )
                    }
                }
            }
            when {
                fullscreen -> video(Modifier.fillMaxSize())
                wide && !theater -> Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        video(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                        if (n != null) Details(n, es.positionMillis, controller::seekTo)
                    }
                    queue(Modifier.width(360.dp).fillMaxSize())
                }
                else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    video(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    if (n != null) Details(n, es.positionMillis, controller::seekTo)
                    queue(Modifier.fillMaxWidth().heightIn(max = 480.dp))
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun Controls(
    n: io.gitlab.marcosfariasdev.tyba.core.player.NowPlaying,
    es: io.gitlab.marcosfariasdev.tyba.core.player.EngineState,
    wide: Boolean,
    fullscreen: Boolean,
    menu: Menu?,
    setMenu: (Menu?) -> Unit,
    theater: Boolean,
    onCollapse: () -> Unit,
    onShoot: () -> Unit,
    onStats: () -> Unit,
    onTheater: () -> Unit,
    onFullscreen: () -> Unit,
    onSubtitle: (String?) -> Unit,
    controller: io.gitlab.marcosfariasdev.tyba.core.player.PlayerController,
    scope: kotlinx.coroutines.CoroutineScope,
    player: PlayerUi,
    downloads: List<io.gitlab.marcosfariasdev.tyba.core.library.DownloadEntry>,
    snackbar: SnackbarHostState,
) {
    val scrim = Color(0x80000000)
    val chapters = n.detail?.chapters.orEmpty()
    val audio = n.streams?.let(::audioLanguagesOf).orEmpty()
        .ifEmpty { es.audioTracks.map { it.language } }
        .map { AudioOption(it.orEmpty(), languageLabel(it)) }
    CompositionLocalWhite {
        Column(Modifier.fillMaxSize().background(scrim), Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onCollapse) { Icon(Icons.Default.KeyboardArrowDown, stringResource(Res.string.player_collapse)) }
                Text(n.item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) {
                IconButton({ scope.launch { controller.previous() } }) { Icon(Icons.Default.SkipPrevious, stringResource(Res.string.player_previous)) }
                IconButton({ controller.togglePlay() }) {
                    if (es.playing) Icon(Icons.Default.Pause, stringResource(Res.string.player_pause))
                    else Icon(Icons.Default.PlayArrow, stringResource(Res.string.player_play))
                }
                IconButton({ scope.launch { controller.next() } }) { Icon(Icons.Default.SkipNext, stringResource(Res.string.player_next)) }
            }
            Column(Modifier.padding(horizontal = 8.dp)) {
                SeekBar(
                    es.positionMillis, es.durationMillis, es.bufferedMillis, chapters, n.segments,
                    onSeek = controller::seekTo, seekableStartMillis = es.seekableStartMillis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (n.live || es.live) {
                        FilterChip(es.atLiveEdge, { controller.goLive() }, { Text(stringResource(Res.string.player_live)) })
                    } else {
                        Text(formatTime(es.positionMillis) + " / " + formatTime(es.durationMillis ?: 0))
                    }
                    chapterAt(es.positionMillis, chapters)?.let { Text(it.title, Modifier.padding(start = 12.dp), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                Row(Modifier.fillMaxWidth(), Arrangement.End, Alignment.CenterVertically) {
                    if (!(n.live || es.live)) Box {
                        IconButton({ setMenu(Menu.Speed) }) { Icon(Icons.Default.Speed, stringResource(Res.string.player_speed)) }
                        SpeedMenu(menu == Menu.Speed, { setMenu(null) }, SPEEDS, es.speed, controller::setSpeed)
                    }
                    Box {
                        IconButton({ setMenu(Menu.Quality) }) { Icon(Icons.Default.HighQuality, stringResource(Res.string.player_quality)) }
                        QualityMenu(menu == Menu.Quality, { setMenu(null) }, qualityChoices(n, es), n.quality, controller::setQuality)
                    }
                    if (audio.size >= 2) Box {
                        IconButton({ setMenu(Menu.Audio) }) { Icon(Icons.Default.Audiotrack, stringResource(Res.string.player_audio)) }
                        AudioMenu(menu == Menu.Audio, { setMenu(null) }, audio, n.audioLanguage.orEmpty()) {
                            controller.setAudioLanguage(it.id.ifEmpty { null })
                        }
                    }
                    if (es.subtitleTracks.isNotEmpty()) Box {
                        IconButton({ setMenu(Menu.Subtitles) }) { Icon(Icons.Default.ClosedCaption, stringResource(Res.string.player_subtitles)) }
                        SubtitleMenu(menu == Menu.Subtitles, { setMenu(null) }, es.subtitleTracks, es.selectedSubtitle, onSubtitle)
                    }
                    IconToggleButton(n.audioOnly, { controller.setAudioOnly(it) }) { Icon(Icons.Default.Headphones, stringResource(Res.string.player_audio_only)) }
                    if (!n.live) {
                        val status = downloads.firstOrNull { it.source == n.item.source && it.itemId == n.item.itemId }?.status
                        val unavailable = n.streams?.let {
                            chooseDownload(it, n.item.type, null, n.audioOnly, null, player.downloads.supportsManifests)
                        } is DownloadChoice.Unavailable
                        when {
                            n.offline || status == DownloadStatus.DONE ->
                                IconButton({}, enabled = false) { Icon(Icons.Default.DownloadDone, stringResource(Res.string.player_downloaded)) }
                            status == DownloadStatus.QUEUED || status == DownloadStatus.RUNNING ->
                                IconButton({}, enabled = false) { Icon(Icons.Default.Downloading, stringResource(Res.string.player_downloading)) }
                            unavailable ->
                                IconButton({}, enabled = false) { Icon(Icons.Default.Download, stringResource(Res.string.player_download_unavailable)) }
                            else -> IconButton({
                                scope.launch {
                                    player.downloads.download(n.item, audioOnly = n.audioOnly)
                                    snackbar.showSnackbar(getString(Res.string.player_download_added))
                                }
                            }) { Icon(Icons.Default.Download, stringResource(Res.string.player_download)) }
                        }
                    }
                    if (!n.audioOnly) IconButton(onShoot) { Icon(Icons.Default.PhotoCamera, stringResource(Res.string.player_screenshot)) }
                    IconButton(onStats) { Icon(Icons.Default.Info, stringResource(Res.string.player_stats)) }
                    if (wide && !fullscreen) IconButton(onTheater) { Icon(Icons.Default.Crop169, stringResource(Res.string.player_theater)) }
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
    val chapters = n.detail?.chapters.orEmpty()
    val current = chapterAt(position, chapters)
    Column(Modifier.padding(16.dp)) {
        Text(n.item.title, style = MaterialTheme.typography.titleLarge)
        n.item.creatorName?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        n.detail?.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, Modifier.padding(top = 8.dp), maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
            TextButton({ expanded = !expanded }) {
                Text(stringResource(if (expanded) Res.string.player_show_less else Res.string.player_show_more))
            }
        }
        if (chapters.isNotEmpty()) {
            Text(stringResource(Res.string.player_chapters), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            chapters.forEach { c ->
                val on = c == current
                Row(
                    Modifier.fillMaxWidth().clickable { onSeek((c.startSeconds * 1000).toLong()) }.padding(vertical = 6.dp),
                ) {
                    Text(formatTime((c.startSeconds * 1000).toLong()), Modifier.width(64.dp), color = if (on) MaterialTheme.colorScheme.primary else Color.Unspecified)
                    Text(c.title, color = if (on) MaterialTheme.colorScheme.primary else Color.Unspecified)
                }
            }
        }
    }
}
